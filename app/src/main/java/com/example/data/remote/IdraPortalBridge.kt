package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.policy.IDRA_PORTAL_URL
import com.example.domain.policy.IdraInsuranceCatalog
import com.example.domain.policy.IdraPortalParseOutcome
import com.example.domain.policy.IdraResultParser
import com.example.domain.policy.LifeInsuranceCompany
import com.example.domain.policy.PolicyReceiptDetail
import com.example.domain.policy.PolicySearchQuery
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.resume

interface IdraPortalGateway {
    val discoveredCompanies: StateFlow<List<LifeInsuranceCompany>>
    val isPortalReady: StateFlow<Boolean>

    fun bindHostContext(context: Context)
    fun attachWebView(container: ViewGroup)
    fun detachWebView()
    suspend fun searchPolicy(
        query: PolicySearchQuery,
        onStatusUpdate: (String) -> Unit
    ): IdraPortalParseOutcome

    suspend fun collectResultAfterVerification(
        query: PolicySearchQuery
    ): IdraPortalParseOutcome

    suspend fun fetchReceiptDetail(
        query: PolicySearchQuery,
        tableIndex: Int,
        rowIndex: Int,
        headers: List<String>,
        rowCells: List<String>,
        actionHref: String
    ): Result<PolicyReceiptDetail> = Result.failure(IllegalStateException("পোর্টাল রিসিপ্ট সংযোগ উপলব্ধ নয়"))

    fun release()
}

/**
 * Automates form filling and result extraction against
 * https://e-service.idra.org.bd/customer-portal using an offscreen/re-attachable WebView
 * with JS DOM + fetch/XHR interception. Never emits fabricated/mock policy records.
 */
class IdraPortalWebBridge(
    appContext: Context
) : IdraPortalGateway {

    private val applicationContext = appContext.applicationContext
    private var hostContextRef: WeakReference<Context> = WeakReference(applicationContext)
    private var webView: WebView? = null
    private var currentContainerRef: WeakReference<ViewGroup>? = null
    private val searchMutex = Mutex()

    private val _discoveredCompanies = MutableStateFlow(IdraInsuranceCatalog.DEFAULT_COMPANIES)
    override val discoveredCompanies: StateFlow<List<LifeInsuranceCompany>> = _discoveredCompanies.asStateFlow()

    private val _isPortalReady = MutableStateFlow(false)
    override val isPortalReady: StateFlow<Boolean> = _isPortalReady.asStateFlow()

    private val capturedApiPayloads = CopyOnWriteArrayList<String>()
    private val pendingReceiptFetches = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<String>>()
    private var pageLoadedSignal: CompletableDeferred<Result<Unit>>? = null
    private var postNavDeferred: CompletableDeferred<String>? = null

    override fun bindHostContext(context: Context) {
        hostContextRef = WeakReference(context)
    }

    override fun attachWebView(container: ViewGroup) {
        runCatching {
            val view = ensureWebView(container.context) ?: return
            val existingParent = view.parent as? ViewGroup
            if (existingParent !== container) {
                existingParent?.removeView(view)
                container.removeAllViews()
                container.addView(
                    view,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
            currentContainerRef = WeakReference(container)
        }
    }

    override fun detachWebView() {
        runCatching {
            val view = webView ?: return
            (view.parent as? ViewGroup)?.removeView(view)
            currentContainerRef = null
        }
    }

    override suspend fun searchPolicy(
        query: PolicySearchQuery,
        onStatusUpdate: (String) -> Unit
    ): IdraPortalParseOutcome = searchMutex.withLock {
        val normalizedQuery = query.copy(
            policyNumber = IdraInsuranceCatalog.normalizePolicyNumber(query.policyNumber)
        )
        capturedApiPayloads.clear()

        onStatusUpdate("আইডিআরএ কাস্টমার পোর্টালে সংযুক্ত হচ্ছে...")
        val readyResult = ensurePortalLoaded()
        if (readyResult.isFailure) {
            return@withLock IdraPortalParseOutcome.Error(
                readyResult.exceptionOrNull()?.message
                    ?: "আইডিআরএ পোর্টাল লোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
            )
        }

        // Wait up to 4s for dynamic SPA form inputs/dropdowns to hydrate
        waitForFormHydration(maxWaitMs = 4_000L)
        refreshPortalCompanies()

        onStatusUpdate("পোর্টালে তথ্য পূরণ ও অনুসন্ধান চলছে...")
        val pendingPostNav = CompletableDeferred<String>()
        postNavDeferred = pendingPostNav
        val fillStatusJson = evaluateJs(buildFillAndSubmitScript(normalizedQuery))
        val fillObj = runCatching { JSONObject(fillStatusJson) }.getOrNull()
        val fillState = fillObj?.optString("state").orEmpty()

        when (fillState) {
            "NEEDS_VERIFICATION" -> {
                postNavDeferred = null
                val reason = fillObj?.optString("reason").orEmpty()
                    .ifBlank { "আইডিআরএ পোর্টালে ক্যাপচা বা ওটিপি যাচাই প্রয়োজন। পপআপে সম্পন্ন করুন।" }
                return@withLock IdraPortalParseOutcome.NeedsVerification(reason)
            }
            "FORM_NOT_FOUND" -> {
                postNavDeferred = null
                // Inspect snapshot in case page already rendered a CAPTCHA/WAF/maintenance gate
                val snapshot = evaluateJs(JS_EXTRACT_SNAPSHOT)
                IdraResultParser.parseDomSnapshot(snapshot, normalizedQuery)?.let { return@withLock it }
                return@withLock IdraPortalParseOutcome.NeedsVerification(
                    "পোর্টালের ফরম স্বয়ংক্রিয়ভাবে খোলা যায়নি — যাচাই পপআপে সরাসরি সম্পন্ন করুন।"
                )
            }
        }

        onStatusUpdate("আইডিআরএ পোর্টাল থেকে ফলাফল সংগ্রহ করা হচ্ছে...")
        // Wait for standard POST form navigation (e.g. /customer-portal/life-search) if triggered
        withTimeoutOrNull(4_500L) {
            pendingPostNav.await()
        }
        postNavDeferred = null
        return@withLock pollForOutcome(normalizedQuery, maxWaitMs = 15_000L)
    }

    override suspend fun collectResultAfterVerification(
        query: PolicySearchQuery
    ): IdraPortalParseOutcome = searchMutex.withLock {
        val normalizedQuery = query.copy(
            policyNumber = IdraInsuranceCatalog.normalizePolicyNumber(query.policyNumber)
        )
        val outcome = pollForOutcome(normalizedQuery, maxWaitMs = 6_000L)
        if (outcome is IdraPortalParseOutcome.Error && capturedApiPayloads.isEmpty()) {
            // Try clicking submit one more time if user solved captcha without clicking search
            evaluateJs(JS_CLICK_SUBMIT_ONLY)
            return@withLock pollForOutcome(normalizedQuery, maxWaitMs = 8_000L)
        }
        return@withLock outcome
    }

    override suspend fun fetchReceiptDetail(
        query: PolicySearchQuery,
        tableIndex: Int,
        rowIndex: Int,
        headers: List<String>,
        rowCells: List<String>,
        actionHref: String
    ): Result<PolicyReceiptDetail> = searchMutex.withLock {
        val normalizedQuery = query.copy(
            policyNumber = IdraInsuranceCatalog.normalizePolicyNumber(query.policyNumber)
        )

        // Ensure portal currently holds a result table; if not (e.g. came from cached history), load & submit silently first
        val hasTargetRow = evaluateJs(buildHasReceiptRowScript(tableIndex, rowIndex)) == "1"
        if (!hasTargetRow) {
            val readyResult = ensurePortalLoaded()
            if (readyResult.isFailure) {
                return@withLock Result.failure(
                    readyResult.exceptionOrNull()
                        ?: IllegalStateException("আইডিআরএ পোর্টালে সংযুক্ত হওয়া যায়নি।")
                )
            }
            waitForFormHydration(maxWaitMs = 4_000L)
            capturedApiPayloads.clear()
            val pending = CompletableDeferred<String>()
            postNavDeferred = pending
            evaluateJs(buildFillAndSubmitScript(normalizedQuery))
            withTimeoutOrNull(4_500L) { pending.await() }
            postNavDeferred = null
            pollForOutcome(normalizedQuery, maxWaitMs = 8_000L)
        }

        val directHref = actionHref.ifBlank {
            evaluateJs(buildExtractRowHrefScript(tableIndex, rowIndex, rowCells))
        }.trim()

        // Fast & clean path: fetch the IDRA receipt page HTML via same-origin fetch inside the WebView session
        if (directHref.startsWith("https://", ignoreCase = true)) {
            val reqId = "rcpt_${System.nanoTime()}"
            val deferred = CompletableDeferred<String>()
            pendingReceiptFetches[reqId] = deferred
            evaluateJs(buildFetchReceiptHtmlScript(reqId, directHref))
            val fetchedHtml = withTimeoutOrNull(6_000L) { deferred.await() }.orEmpty()
            pendingReceiptFetches.remove(reqId)
            if (fetchedHtml.isNotBlank()) {
                val parsedHtml = IdraResultParser.parseReceiptDetailFromHtml(
                    html = fetchedHtml,
                    rowIndex = rowIndex,
                    headers = headers,
                    rowCells = rowCells,
                    actionHref = directHref
                )
                if (parsedHtml != null && parsedHtml.hasDetails) {
                    return@withLock Result.success(parsedHtml)
                }
            }
        }

        val initialUrl = withContext(Dispatchers.Main) { webView?.url.orEmpty() }
        val payloadOffset = capturedApiPayloads.size
        val navDeferred = CompletableDeferred<String>()
        postNavDeferred = navDeferred

        val clickStatus = evaluateJs(buildClickReceiptRowScript(tableIndex, rowIndex, rowCells, directHref))
        val navigated = withTimeoutOrNull(3_500L) { navDeferred.await() }
        postNavDeferred = null

        val deadline = System.currentTimeMillis() + 5_000L
        var extracted: PolicyReceiptDetail? = null
        while (System.currentTimeMillis() < deadline && extracted == null) {
            // 1. Check newly captured JSON responses triggered by clicking "View"
            val newPayloads = if (capturedApiPayloads.size > payloadOffset) {
                capturedApiPayloads.subList(payloadOffset, capturedApiPayloads.size).toList()
            } else {
                emptyList()
            }
            for (jsonPayload in newPayloads.reversed()) {
                val parsed = IdraResultParser.parseReceiptDetailFromJson(
                    jsonText = jsonPayload,
                    rowIndex = rowIndex,
                    headers = headers,
                    rowCells = rowCells,
                    actionHref = directHref
                )
                if (parsed != null && parsed.hasDetails) {
                    extracted = parsed
                    break
                }
            }
            if (extracted != null) break

            // 2. Check modal/dialog/drawer or newly loaded receipt page DOM
            val modalJson = evaluateJs(JS_EXTRACT_RECEIPT_MODAL_OR_PAGE)
            val parsedDom = IdraResultParser.parseReceiptDetailFromDomSnapshot(
                domJson = modalJson,
                rowIndex = rowIndex,
                headers = headers,
                rowCells = rowCells,
                actionHref = directHref
            )
            if (parsedDom != null && (parsedDom.hasDetails || navigated != null)) {
                extracted = parsedDom
                break
            }
            delay(300L)
        }

        // Restore results page if View navigated to a separate page, or dismiss modal cleanly
        val afterUrl = withContext(Dispatchers.Main) { webView?.url.orEmpty() }
        if (initialUrl.isNotBlank() && afterUrl.isNotBlank() && afterUrl != initialUrl) {
            withContext(Dispatchers.Main) {
                if (webView?.canGoBack() == true) {
                    webView?.goBack()
                }
            }
        } else {
            evaluateJs(JS_CLOSE_MODAL)
        }

        if (extracted != null && extracted.hasDetails) {
            Result.success(extracted)
        } else if (clickStatus == "NOT_FOUND") {
            Result.failure(IllegalStateException("পোর্টালে এই রিসিপ্টের 'ভিউ' লিংক পাওয়া যায়নি।"))
        } else {
            Result.failure(IllegalStateException("রিসিপ্টের বিস্তারিত তথ্য পোর্টাল থেকে সংগ্রহ করা যায়নি।"))
        }
    }

    private suspend fun pollForOutcome(
        query: PolicySearchQuery,
        maxWaitMs: Long
    ): IdraPortalParseOutcome {
        val deadline = System.currentTimeMillis() + maxWaitMs
        var lastNeedsVerification: IdraPortalParseOutcome.NeedsVerification? = null
        var lastError: IdraPortalParseOutcome? = null

        while (System.currentTimeMillis() < deadline) {
            val nowBdt = BangladeshTime.formatNowDateTimeBn()
            val nowEpoch = BangladeshTime.nowEpochMs()

            // 1. Collect live XHR/fetch JSON captures and merge any multiple responses (e.g. policy + payments)
            val payloads = capturedApiPayloads.toList()
            val foundApiResults = mutableListOf<com.example.domain.policy.PolicySearchResult>()
            var notFoundOutcome: IdraPortalParseOutcome.NotFound? = null
            for (rawPayload in payloads) {
                val parsed = IdraResultParser.parseApiJson(
                    jsonText = rawPayload,
                    query = query,
                    fetchedAtBdt = nowBdt,
                    fetchedAtEpochMs = nowEpoch
                )
                when (parsed) {
                    is IdraPortalParseOutcome.Found -> foundApiResults.add(parsed.result)
                    is IdraPortalParseOutcome.NotFound -> notFoundOutcome = parsed
                    is IdraPortalParseOutcome.NeedsVerification -> lastNeedsVerification = parsed
                    is IdraPortalParseOutcome.Error -> lastError = parsed
                    null -> Unit
                }
            }

            // 2. Inspect DOM snapshot (also extracts multi-row payment tables)
            val snapshotJson = evaluateJs(JS_EXTRACT_SNAPSHOT)
            val domOutcome = IdraResultParser.parseDomSnapshot(
                domJson = snapshotJson,
                query = query,
                fetchedAtBdt = nowBdt,
                fetchedAtEpochMs = nowEpoch
            )

            if (foundApiResults.isNotEmpty()) {
                val allToMerge = foundApiResults.toMutableList()
                if (domOutcome is IdraPortalParseOutcome.Found) {
                    allToMerge.add(domOutcome.result)
                }
                return IdraPortalParseOutcome.Found(IdraResultParser.mergeFoundResults(allToMerge))
            }
            if (notFoundOutcome != null && domOutcome !is IdraPortalParseOutcome.Found) {
                return notFoundOutcome
            }

            when (domOutcome) {
                is IdraPortalParseOutcome.Found,
                is IdraPortalParseOutcome.NotFound -> return domOutcome
                is IdraPortalParseOutcome.NeedsVerification -> {
                    if (System.currentTimeMillis() > deadline - maxWaitMs + 1500L) {
                        return domOutcome
                    }
                    lastNeedsVerification = domOutcome
                }
                is IdraPortalParseOutcome.Error -> lastError = domOutcome
                null -> Unit
            }

            delay(450L)
        }

        return lastNeedsVerification
            ?: lastError
            ?: IdraPortalParseOutcome.Error(
                "আইডিআরএ পোর্টাল থেকে নির্ধারিত সময়ে ফলাফল পাওয়া যায়নি। তথ্য যাচাই করে আবার চেষ্টা করুন।"
            )
    }

    private suspend fun waitForFormHydration(maxWaitMs: Long) {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            val ready = evaluateJs(
                "(function(){ return (document.querySelectorAll('input, select').length >= 2) ? '1' : '0'; })();"
            )
            if (ready == "1") break
            delay(250L)
        }
    }

    private suspend fun ensurePortalLoaded(): Result<Unit> = withContext(Dispatchers.Main) {
        val ctx = hostContextRef.get() ?: applicationContext
        val view = ensureWebView(ctx)
            ?: return@withContext Result.failure(IllegalStateException("WebView চালু করা যায়নি"))

        val currentUrl = view.url.orEmpty().trimEnd('/')
        val basePortalUrl = IDRA_PORTAL_URL.trimEnd('/')
        if (_isPortalReady.value && currentUrl.equals(basePortalUrl, ignoreCase = true)) {
            val hasCleanForm = evaluateJsOnMain(
                view,
                "(function(){ return (document.getElementById('lifeForm') && document.getElementById('lifeDateInput')) ? '1' : '0'; })();"
            )
            if (hasCleanForm == "1") {
                evaluateJsOnMain(view, JS_INSTALL_HOOK)
                return@withContext Result.success(Unit)
            }
        }

        val deferred = CompletableDeferred<Result<Unit>>()
        pageLoadedSignal = deferred
        view.loadUrl(IDRA_PORTAL_URL)

        val completed = withTimeoutOrNull(20_000L) {
            deferred.await()
        }
        completed ?: Result.failure(IllegalStateException("আইডিআরএ পোর্টালে সংযোগ সময়সীমা শেষ হয়েছে।"))
    }

    private suspend fun refreshPortalCompanies() {
        val raw = evaluateJs(JS_READ_COMPANIES)
        if (raw.isBlank() || raw == "null") return
        val livePairs = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val value = obj.optString("value")
                    val label = obj.optString("label")
                    if (label.isNotBlank()) add(value to label)
                }
            }
        }.getOrDefault(emptyList())

        if (livePairs.isNotEmpty()) {
            _discoveredCompanies.value = IdraInsuranceCatalog.mergeWithLivePortalOptions(livePairs)
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun ensureWebView(context: Context): WebView? {
        webView?.let { return it }
        return runCatching {
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                addJavascriptInterface(PortalJsInterface(), "FocusIdraBridge")
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                        return scheme != "https"
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (view != null) {
                            view.evaluateJavascript(JS_INSTALL_HOOK, null)
                        }
                        if (!url.isNullOrBlank() && url.startsWith("https://", ignoreCase = true)) {
                            _isPortalReady.value = true
                            pageLoadedSignal?.complete(Result.success(Unit))
                            postNavDeferred?.complete(url)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            _isPortalReady.value = false
                            pageLoadedSignal?.complete(
                                Result.failure(
                                    IllegalStateException("পোর্টাল লোড ত্রুটি: ${error?.description ?: "সংযোগ ব্যর্থ"}")
                                )
                            )
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: SslErrorHandler?,
                        error: SslError?
                    ) {
                        handler?.cancel()
                        _isPortalReady.value = false
                        pageLoadedSignal?.complete(
                            Result.failure(IllegalStateException("নিরাপদ SSL সংযোগ যাচাই ব্যর্থ হয়েছে।"))
                        )
                    }
                }
            }.also { webView = it }
        }.getOrNull()
    }

    private suspend fun evaluateJs(script: String): String = withContext(Dispatchers.Main) {
        val view = webView ?: return@withContext ""
        evaluateJsOnMain(view, script)
    }

    private suspend fun evaluateJsOnMain(view: WebView, script: String): String =
        withTimeoutOrNull(5_000L) {
            kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                view.evaluateJavascript(script) { raw ->
                    if (cont.isActive) {
                        cont.resume(decodeEvalJsResult(raw))
                    }
                }
            }
        } ?: ""

    private fun decodeEvalJsResult(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        if (raw.startsWith("\"") && raw.endsWith("\"")) {
            return runCatching {
                JSONObject("{\"v\":$raw}").optString("v")
            }.getOrDefault(raw)
        }
        return raw
    }

    override fun release() {
        runCatching {
            val view = webView
            webView = null
            _isPortalReady.value = false
            pageLoadedSignal?.cancel()
            pageLoadedSignal = null
            if (view != null) {
                (view.parent as? ViewGroup)?.removeView(view)
                view.stopLoading()
                view.destroy()
            }
        }
    }

    private inner class PortalJsInterface {
        @JavascriptInterface
        fun onNetworkResponse(url: String, body: String) {
            val clean = body.trim()
            if (clean.startsWith("{") || clean.startsWith("[")) {
                capturedApiPayloads.add(clean)
            }
        }

        @JavascriptInterface
        fun onCompaniesDiscovered(jsonArrayText: String) {
            val pairs = runCatching {
                val arr = JSONArray(jsonArrayText)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val v = obj.optString("value")
                        val l = obj.optString("label")
                        if (l.isNotBlank()) add(v to l)
                    }
                }
            }.getOrDefault(emptyList())
            if (pairs.isNotEmpty()) {
                _discoveredCompanies.value = IdraInsuranceCatalog.mergeWithLivePortalOptions(pairs)
            }
        }

        @JavascriptInterface
        fun onReceiptHtmlFetched(requestId: String, html: String) {
            pendingReceiptFetches.remove(requestId)?.complete(html)
        }
    }

    private fun buildFillAndSubmitScript(query: PolicySearchQuery): String {
        val companyKeywords = JSONArray(
            (query.company.keywords + listOf(query.company.nameEn, query.company.nameBn))
                .filter { it.isNotBlank() }
        ).toString()
        val payload = JSONObject().apply {
            put("portalValue", query.company.portalOptionValue.orEmpty())
            put("companyNameEn", query.company.nameEn)
            put("companyKeywords", JSONArray(companyKeywords))
            put("policyNumber", query.policyNumber)
            put("dobIso", query.dobIso)
            put("dobSlash", IdraInsuranceCatalog.formatDobForPortalDdMmYyyy(query.dobIso))
            put("dobDash", IdraInsuranceCatalog.formatDobForPortalDdMmYyyyDash(query.dobIso))
        }.toString()

        return """
            (function() {
              try {
                var cfg = $payload;
                function isVisible(el) {
                  if (!el) return false;
                  var st = window.getComputedStyle(el);
                  return st && st.display !== 'none' && st.visibility !== 'hidden' && (el.offsetWidth > 0 || el.offsetHeight > 0);
                }
                function setNativeValue(el, val) {
                  if (!el) return;
                  var wasReadOnly = el.hasAttribute && el.hasAttribute('readonly');
                  if (wasReadOnly) { try { el.removeAttribute('readonly'); el.readOnly = false; } catch(e) {} }
                  try { el.focus(); } catch(e) {}
                  var proto = el.tagName === 'SELECT'
                    ? window.HTMLSelectElement.prototype
                    : window.HTMLInputElement.prototype;
                  var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                  if (desc && desc.set) { desc.set.call(el, val); } else { el.value = val; }
                  try {
                    if (typeof InputEvent === 'function') {
                      el.dispatchEvent(new InputEvent('input', { bubbles: true, cancelable: true, data: String(val), inputType: 'insertText' }));
                    } else {
                      el.dispatchEvent(new Event('input', { bubbles: true }));
                    }
                  } catch (e) {
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                  }
                  el.dispatchEvent(new Event('change', { bubbles: true }));
                  el.dispatchEvent(new KeyboardEvent('keyup', { bubbles: true }));
                  el.dispatchEvent(new Event('blur', { bubbles: true }));
                }
                function hintFor(el) {
                  var parts = [
                    el.id || '', el.name || '', el.placeholder || '', el.className || '',
                    el.getAttribute('aria-label') || '',
                    el.getAttribute('formcontrolname') || '',
                    el.getAttribute('data-placeholder') || ''
                  ];
                  if (el.id) {
                    var lbl = document.querySelector('label[for="' + el.id + '"]');
                    if (lbl) parts.push(lbl.innerText || '');
                  }
                  var labelledBy = el.getAttribute('aria-labelledby');
                  if (labelledBy) {
                    var lb = document.getElementById(labelledBy);
                    if (lb) parts.push(lb.innerText || '');
                  }
                  var p = el.closest('.form-group, .mb-3, .mb-2, .form-field, .field, .row, .ant-form-item, .MuiFormControl-root, tr');
                  if (p) {
                    var pls = p.querySelectorAll('label, .form-label, .control-label, .col-form-label, th, dt');
                    for (var pi = 0; pi < pls.length; pi++) {
                      parts.push(pls[pi].innerText || '');
                    }
                  }
                  var walker = el.parentElement;
                  for (var depth = 0; depth < 3 && walker && walker.tagName !== 'FORM' && walker.tagName !== 'BODY'; depth++) {
                    var prev = walker.previousElementSibling;
                    if (prev && (prev.tagName === 'LABEL' || prev.tagName === 'SPAN' || prev.tagName === 'DIV')) {
                      parts.push((prev.innerText || '').slice(0, 80));
                    }
                    walker = walker.parentElement;
                  }
                  return parts.join(' ').toLowerCase();
                }

                // Ensure Life Insurance portal tab & birth_date mode are active on IDRA
                try {
                  if (typeof showPortalTab === 'function') { showPortalTab('life'); }
                  else {
                    var lifeTabBtn = document.getElementById('lifeTab');
                    if (lifeTabBtn) lifeTabBtn.click();
                  }
                } catch (e) {}
                var lifeVerType = document.getElementById('lifeVerificationType');
                if (lifeVerType) {
                  setNativeValue(lifeVerType, 'birth_date');
                  try {
                    if (typeof showLifeVerificationField === 'function') {
                      showLifeVerificationField('birth_date', true);
                    }
                  } catch (e) {}
                }

                var lifeForm = document.getElementById('lifeForm') || document;

                // 1. Company selector (<select id="lifeInsuranceCompany"> + Select2 sync)
                var companyFilled = false;
                var preferredSel = document.getElementById('lifeInsuranceCompany');
                var selects = preferredSel
                  ? [preferredSel].concat(Array.prototype.slice.call(lifeForm.querySelectorAll('select')).filter(function(x){ return x !== preferredSel; }))
                  : Array.prototype.slice.call(lifeForm.querySelectorAll('select'));

                for (var s = 0; s < selects.length; s++) {
                  var sel = selects[s];
                  if (sel.id === 'lifeVerificationType' || sel.id === 'nonLifeInsuranceCompany') continue;
                  if (!sel.options || sel.options.length < 2) continue;
                  var matchedVal = '';
                  for (var o = 0; o < sel.options.length; o++) {
                    var opt = sel.options[o];
                    var txt = ((opt.text || '') + ' ' + (opt.value || '')).toLowerCase();
                    if (cfg.portalValue && opt.value && opt.value.toLowerCase() === cfg.portalValue.toLowerCase()) {
                      matchedVal = opt.value; break;
                    }
                    for (var k = 0; k < cfg.companyKeywords.length; k++) {
                      var kw = (cfg.companyKeywords[k] || '').toLowerCase();
                      if (kw.length >= 3 && txt.indexOf(kw) >= 0) {
                        matchedVal = opt.value; break;
                      }
                    }
                    if (matchedVal) break;
                  }
                  if (matchedVal) {
                    setNativeValue(sel, matchedVal);
                    try {
                      if (window.jQuery && window.jQuery(sel).length) {
                        window.jQuery(sel).val(matchedVal).trigger('change');
                      }
                    } catch (e) {}
                    companyFilled = true;
                    break;
                  }
                }
                if (!companyFilled) {
                  var combo = document.querySelector('[role="combobox"], .ant-select-selector, .select2-selection');
                  if (combo && isVisible(combo)) {
                    combo.click();
                    var options = document.querySelectorAll('[role="option"], .ant-select-item-option, .select2-results__option');
                    for (var co = 0; co < options.length; co++) {
                      var otxt = (options[co].innerText || '').toLowerCase();
                      for (var ck = 0; ck < cfg.companyKeywords.length; ck++) {
                        var ckw = (cfg.companyKeywords[ck] || '').toLowerCase();
                        if (ckw.length >= 3 && otxt.indexOf(ckw) >= 0) {
                          options[co].click();
                          companyFilled = true;
                          break;
                        }
                      }
                      if (companyFilled) break;
                    }
                  }
                }

                // 2. Policy number and DOB inputs inside #lifeForm
                var inputs = Array.prototype.slice.call(lifeForm.querySelectorAll('input'));
                var policyInput = lifeForm.querySelector('input[name="policy_number"]');
                var dobInput = document.getElementById('lifeDateInput') || lifeForm.querySelector('input[name="verification_date"]');
                var captchaInput = null;

                for (var i = 0; i < inputs.length; i++) {
                  var inp = inputs[i];
                  var tp = (inp.type || 'text').toLowerCase();
                  if (tp === 'hidden' || tp === 'submit' || tp === 'button' || tp === 'checkbox' || tp === 'radio') continue;
                  if (!isVisible(inp)) continue;
                  var h = hintFor(inp);
                  // NEVER match verification_date or type="date" as captcha!
                  var isDateLike = tp === 'date' || inp.id === 'lifeDateInput' || inp.name === 'verification_date' ||
                    h.indexOf('birth') >= 0 || h.indexOf('dob') >= 0 || h.indexOf('bdate') >= 0 ||
                    h.indexOf('date') >= 0 || h.indexOf('জন্ম') >= 0 || h.indexOf('তারিখ') >= 0;

                  if (!isDateLike && !captchaInput && (
                    /\bcaptcha\b/i.test(h) || h.indexOf('recaptcha') >= 0 || h.indexOf('hcaptcha') >= 0 ||
                    /\botp\b/i.test(h) || h.indexOf('security code') >= 0
                  )) {
                    captchaInput = inp;
                    continue;
                  }
                  if (!dobInput && isDateLike) {
                    dobInput = inp;
                    continue;
                  }
                  if (!policyInput && (h.indexOf('policy') >= 0 || h.indexOf('পলিসি') >= 0)) {
                    policyInput = inp;
                    continue;
                  }
                }

                if (!policyInput) {
                  for (var j = 0; j < inputs.length; j++) {
                    var cand = inputs[j];
                    var ctp = (cand.type || 'text').toLowerCase();
                    if (!isVisible(cand) || ctp === 'hidden' || ctp === 'submit' || ctp === 'date') continue;
                    if (cand === dobInput || cand === captchaInput) continue;
                    var ch = hintFor(cand);
                    if (ch.indexOf('company') >= 0 || ch.indexOf('insurer') >= 0 || ch.indexOf('search') >= 0) continue;
                    policyInput = cand;
                    break;
                  }
                }

                if (policyInput) {
                  setNativeValue(policyInput, cfg.policyNumber);
                }

                var dobFilled = false;
                if (dobInput) {
                  try { dobInput.required = true; } catch (e) {}
                  var dtp = (dobInput.type || '').toLowerCase();
                  var dph = (dobInput.placeholder || '').toLowerCase();
                  try {
                    if (dobInput._flatpickr && typeof dobInput._flatpickr.setDate === 'function') {
                      dobInput._flatpickr.setDate(cfg.dobIso, true);
                    }
                  } catch (e) {}
                  try {
                    if (window.jQuery && window.jQuery(dobInput).datepicker) {
                      window.jQuery(dobInput).datepicker('setDate', cfg.dobSlash);
                    }
                  } catch (e) {}

                  var candidates = (dtp === 'date' || dph.indexOf('yyyy-mm-dd') >= 0 || dph.indexOf('yyyy/mm/dd') >= 0)
                    ? [cfg.dobIso, cfg.dobSlash, cfg.dobDash]
                    : (dph.indexOf('dd-mm-yyyy') >= 0 ? [cfg.dobDash, cfg.dobSlash, cfg.dobIso] : [cfg.dobSlash, cfg.dobDash, cfg.dobIso]);

                  for (var ci = 0; ci < candidates.length; ci++) {
                    setNativeValue(dobInput, candidates[ci]);
                    if ((dobInput.value || '').trim().length >= 8) {
                      dobFilled = true;
                      break;
                    }
                    // Direct fallback if property descriptor setter didn't trigger date input update
                    try {
                      dobInput.value = candidates[ci];
                      dobInput.setAttribute('value', candidates[ci]);
                      dobInput.dispatchEvent(new Event('input', { bubbles: true }));
                      dobInput.dispatchEvent(new Event('change', { bubbles: true }));
                      if ((dobInput.value || '').trim().length >= 8) {
                        dobFilled = true;
                        break;
                      }
                    } catch (e) {}
                  }
                } else {
                  // Fallback for 3-select DOB (day/month/year dropdowns)
                  var dobParts = cfg.dobIso.split('-');
                  if (dobParts.length === 3) {
                    var yTarget = dobParts[0];
                    var mTarget = String(parseInt(dobParts[1], 10));
                    var dTarget = String(parseInt(dobParts[2], 10));
                    for (var ds = 0; ds < selects.length; ds++) {
                      var dsel = selects[ds];
                      var dh = hintFor(dsel);
                      if (dh.indexOf('day') >= 0 || dh.indexOf('দিন') >= 0) { setNativeValue(dsel, dTarget.length === 1 ? ('0' + dTarget) : dTarget); if (!dsel.value) setNativeValue(dsel, dTarget); dobFilled = true; }
                      else if (dh.indexOf('month') >= 0 || dh.indexOf('মাস') >= 0) { setNativeValue(dsel, mTarget.length === 1 ? ('0' + mTarget) : mTarget); if (!dsel.value) setNativeValue(dsel, mTarget); dobFilled = true; }
                      else if (dh.indexOf('year') >= 0 || dh.indexOf('বছর') >= 0) { setNativeValue(dsel, yTarget); dobFilled = true; }
                    }
                  }
                }

                if (!policyInput && !dobInput && !companyFilled && !dobFilled) {
                  return JSON.stringify({ state: 'FORM_NOT_FOUND' });
                }

                var hasRecaptchaWidget = !!document.querySelector('iframe[src*="recaptcha"], .g-recaptcha, .h-captcha, [data-sitekey]');
                if ((captchaInput && !(captchaInput.value || '').trim()) || hasRecaptchaWidget) {
                  return JSON.stringify({
                    state: 'NEEDS_VERIFICATION',
                    reason: captchaInput
                      ? 'আইডিআরএ পোর্টালে ক্যাপচা/ওটিপি কোড পূরণ করে সাবমিট করুন।'
                      : 'আইডিআরএ পোর্টালে ক্যাপচা যাচাই সম্পন্ন করে সাবমিট করুন।'
                  });
                }

                var btns = Array.prototype.slice.call(lifeForm.querySelectorAll('button, input[type="submit"]'));
                var submitBtn = null;
                for (var b = 0; b < btns.length; b++) {
                  var btn = btns[b];
                  if (!isVisible(btn) || btn.disabled) continue;
                  var btxt = ((btn.innerText || btn.value || '') + ' ' + (btn.type || '')).toLowerCase();
                  if (btxt.indexOf('search') >= 0 || btxt.indexOf('submit') >= 0 || btxt.indexOf('find') >= 0 ||
                      btxt.indexOf('check') >= 0 || btxt.indexOf('অনুসন্ধান') >= 0 || btxt.indexOf('খুঁজুন') >= 0) {
                    submitBtn = btn;
                    break;
                  }
                }
                if (!submitBtn && lifeForm.querySelector) {
                  submitBtn = lifeForm.querySelector('button[type="submit"], input[type="submit"]');
                }
                if (submitBtn) {
                  submitBtn.click();
                  return JSON.stringify({ state: 'SUBMITTED', dobValue: dobInput ? (dobInput.value || '') : '' });
                }
                if (lifeForm && lifeForm.tagName === 'FORM' && typeof lifeForm.submit === 'function') {
                  lifeForm.submit();
                  return JSON.stringify({ state: 'SUBMITTED', dobValue: dobInput ? (dobInput.value || '') : '' });
                }
                return JSON.stringify({ state: 'FILLED_NO_BUTTON', dobValue: dobInput ? (dobInput.value || '') : '' });
              } catch (e) {
                return JSON.stringify({ state: 'JS_ERROR', error: '' + e });
              }
            })();
        """.trimIndent()
    }

    companion object {
        private val JS_INSTALL_HOOK = """
            (function() {
              if (window.__focusHookInstalled) return 'already';
              window.__focusHookInstalled = true;
              if (window.fetch) {
                var origFetch = window.fetch;
                window.fetch = function() {
                  var args = arguments;
                  return origFetch.apply(this, args).then(function(resp) {
                    try {
                      var clone = resp.clone();
                      var reqUrl = (typeof args[0] === 'string') ? args[0] : (args[0] && args[0].url) || '';
                      clone.text().then(function(txt) {
                        if (window.FocusIdraBridge && txt) {
                          window.FocusIdraBridge.onNetworkResponse(reqUrl, txt);
                        }
                      });
                    } catch (e) {}
                    return resp;
                  });
                };
              }
              var origOpen = XMLHttpRequest.prototype.open;
              var origSend = XMLHttpRequest.prototype.send;
              XMLHttpRequest.prototype.open = function(method, url) {
                this.__focusUrl = url || '';
                return origOpen.apply(this, arguments);
              };
              XMLHttpRequest.prototype.send = function() {
                this.addEventListener('load', function() {
                  try {
                    if (window.FocusIdraBridge && this.responseText) {
                      window.FocusIdraBridge.onNetworkResponse(this.__focusUrl || '', this.responseText);
                    }
                  } catch (e) {}
                });
                return origSend.apply(this, arguments);
              };
              return 'installed';
            })();
        """.trimIndent()

        private val JS_READ_COMPANIES = """
            (function() {
              try {
                var out = [];
                var selects = document.querySelectorAll('select');
                for (var s = 0; s < selects.length; s++) {
                  var sel = selects[s];
                  if (!sel.options || sel.options.length < 3) continue;
                  var matchesLife = false;
                  for (var k = 0; k < sel.options.length; k++) {
                    var t = (sel.options[k].text || '').toLowerCase();
                    if (t.indexOf('guardian') >= 0 || t.indexOf('jiban bima') >= 0 || t.indexOf('metlife') >= 0 || t.indexOf('life') >= 0) {
                      matchesLife = true; break;
                    }
                  }
                  if (!matchesLife) continue;
                  for (var o = 0; o < sel.options.length; o++) {
                    var opt = sel.options[o];
                    if ((opt.text || '').trim()) {
                      out.push({ value: opt.value || '', label: (opt.text || '').trim() });
                    }
                  }
                  break;
                }
                if (out.length > 0 && window.FocusIdraBridge) {
                  window.FocusIdraBridge.onCompaniesDiscovered(JSON.stringify(out));
                }
                return JSON.stringify(out);
              } catch (e) {
                return '[]';
              }
            })();
        """.trimIndent()

        private val JS_CLICK_SUBMIT_ONLY = """
            (function() {
              var btn = document.querySelector('form button[type="submit"], form input[type="submit"], button');
              if (btn && !btn.disabled) { btn.click(); return 'clicked'; }
              return 'none';
            })();
        """.trimIndent()

        private fun buildHasReceiptRowScript(tableIndex: Int, rowIndex: Int): String = """
            (function() {
              try {
                var el = document.querySelector('[data-focus-receipt-table="$tableIndex"][data-focus-receipt-row="$rowIndex"]');
                if (el) return '1';
                var tables = Array.prototype.slice.call(document.querySelectorAll('table')).filter(function(t) {
                  return !(t.closest && t.closest('#lifeForm, #nonLifeForm, .header, .nav, .footer'));
                });
                var targetTbl = tables[$tableIndex] || tables[0];
                if (!targetTbl) return '0';
                var rows = targetTbl.querySelectorAll('tbody tr');
                return (rows && rows.length > $rowIndex) ? '1' : '0';
              } catch (e) { return '0'; }
            })();
        """.trimIndent()

        private fun buildFetchReceiptHtmlScript(requestId: String, url: String): String {
            val cfg = JSONObject().apply {
                put("requestId", requestId)
                put("url", url)
            }.toString()
            return """
                (function() {
                  try {
                    var cfg = $cfg;
                    fetch(cfg.url, { credentials: 'include' })
                      .then(function(r) { return r.text(); })
                      .then(function(txt) {
                        if (window.FocusIdraBridge) {
                          window.FocusIdraBridge.onReceiptHtmlFetched(cfg.requestId, txt || '');
                        }
                      })
                      .catch(function() {
                        if (window.FocusIdraBridge) {
                          window.FocusIdraBridge.onReceiptHtmlFetched(cfg.requestId, '');
                        }
                      });
                    return 'started';
                  } catch (e) {
                    return 'err';
                  }
                })();
            """.trimIndent()
        }

        private fun buildExtractRowHrefScript(
            tableIndex: Int,
            rowIndex: Int,
            rowCells: List<String>
        ): String {
            val receiptToken = rowCells.firstOrNull { it.isNotBlank() && !IdraResultParser.isViewActionCell(it) && it.length > 2 }.orEmpty()
            val cfg = JSONObject().apply {
                put("tableIndex", tableIndex)
                put("rowIndex", rowIndex)
                put("receiptToken", receiptToken)
            }.toString()
            return """
                (function() {
                  try {
                    var cfg = $cfg;
                    var tagged = document.querySelector('[data-focus-receipt-table="' + cfg.tableIndex + '"][data-focus-receipt-row="' + cfg.rowIndex + '"]');
                    if (tagged && tagged.href) return tagged.href;
                    var tables = Array.prototype.slice.call(document.querySelectorAll('table')).filter(function(t) {
                      return !(t.closest && t.closest('#lifeForm, #nonLifeForm, .header, .nav, .footer, .info-table'));
                    });
                    var tbl = tables[cfg.tableIndex] || tables[0];
                    if (tbl) {
                      var rows = tbl.querySelectorAll('tbody tr');
                      var row = rows[cfg.rowIndex];
                      if (!row && cfg.receiptToken) {
                        for (var r = 0; r < rows.length; r++) {
                          if ((rows[r].innerText || '').indexOf(cfg.receiptToken) >= 0) { row = rows[r]; break; }
                        }
                      }
                      if (row) {
                        var a = row.querySelector('a[href]');
                        if (a && a.href) return a.href;
                      }
                    }
                    return '';
                  } catch (e) { return ''; }
                })();
            """.trimIndent()
        }

        private fun buildClickReceiptRowScript(
            tableIndex: Int,
            rowIndex: Int,
            rowCells: List<String>,
            actionHref: String
        ): String {
            val receiptToken = rowCells.firstOrNull { it.isNotBlank() && !IdraResultParser.isViewActionCell(it) }.orEmpty()
            val cfg = JSONObject().apply {
                put("tableIndex", tableIndex)
                put("rowIndex", rowIndex)
                put("receiptToken", receiptToken)
                put("actionHref", actionHref)
            }.toString()
            return """
                (function() {
                  try {
                    var cfg = $cfg;
                    function triggerEl(el) {
                      if (!el) return false;
                      if (el.tagName === 'A' && el.getAttribute('target') === '_blank') {
                        el.removeAttribute('target');
                      }
                      if (el.href && el.href.indexOf('https://') === 0) {
                        window.location.href = el.href;
                        return true;
                      }
                      el.click();
                      return true;
                    }
                    var tagged = document.querySelector('[data-focus-receipt-table="' + cfg.tableIndex + '"][data-focus-receipt-row="' + cfg.rowIndex + '"]');
                    if (tagged && triggerEl(tagged)) { return 'CLICKED_TAGGED'; }

                    var tables = Array.prototype.slice.call(document.querySelectorAll('table')).filter(function(t) {
                      return !(t.closest && t.closest('#lifeForm, #nonLifeForm, .header, .nav, .footer, .info-table'));
                    });
                    var tbl = tables[cfg.tableIndex] || tables[0];
                    if (tbl) {
                      var rows = tbl.querySelectorAll('tbody tr');
                      var row = rows[cfg.rowIndex];
                      if (!row && cfg.receiptToken) {
                        for (var r = 0; r < rows.length; r++) {
                          if ((rows[r].innerText || '').indexOf(cfg.receiptToken) >= 0) { row = rows[r]; break; }
                        }
                      }
                      if (row) {
                        var actionEl = row.querySelector('a[href], a, button, [onclick], [data-bs-toggle], [data-toggle], span.view, .btn');
                        if (actionEl && triggerEl(actionEl)) { return 'CLICKED_ROW'; }
                      }
                    }
                    if (cfg.actionHref && cfg.actionHref.indexOf('https://') === 0) {
                      window.location.href = cfg.actionHref;
                      return 'NAVIGATED_HREF';
                    }
                    return 'NOT_FOUND';
                  } catch (e) {
                    return 'ERR:' + e;
                  }
                })();
            """.trimIndent()
        }

        private val JS_CLOSE_MODAL = """
            (function() {
              try {
                var closeBtns = document.querySelectorAll('.modal.show .btn-close, .modal.show .close, .modal.show [data-dismiss="modal"], .modal.show [data-bs-dismiss="modal"], .swal2-close, .swal2-confirm');
                for (var i = 0; i < closeBtns.length; i++) {
                  closeBtns[i].click();
                }
              } catch (e) {}
              return 'ok';
            })();
        """.trimIndent()

        private val JS_EXTRACT_RECEIPT_MODAL_OR_PAGE = """
            (function() {
              try {
                function isVisibleEl(el) {
                  if (!el) return false;
                  var st = window.getComputedStyle(el);
                  return st && st.display !== 'none' && st.visibility !== 'hidden' && (el.offsetWidth > 0 || el.offsetHeight > 0);
                }
                var root = document.querySelector('.modal.show, [role="dialog"]:not([aria-hidden="true"]), .swal2-popup, #receiptModal.show, [id*="receipt" i].show, .receipt-page')
                  || null;
                var scope = root || document.body;
                var isReceiptDom = !!(scope && (scope.querySelector('.receipt-box, .meta-table, .policy-table, .amount-table') || (scope.innerText || '').indexOf('প্রিমিয়াম রসিদ') >= 0));
                var receiptHtml = isReceiptDom ? (document.documentElement ? document.documentElement.outerHTML : scope.innerHTML) : '';
                var pairs = [];
                var seen = {};
                function addPair(k, v) {
                  k = (k || '').trim().replace(/:+$/, '');
                  v = (v || '').trim();
                  if (!k || !v || k.length > 60 || v.length > 300) return;
                  var key = k.toLowerCase() + '|' + v.toLowerCase();
                  if (!seen[key]) { seen[key] = true; pairs.push({ label: k, value: v }); }
                }
                var trs = scope.querySelectorAll('tr');
                for (var r = 0; r < trs.length; r++) {
                  if (!root && trs[r].closest && trs[r].closest('#lifeForm, #nonLifeForm, .header, .nav, .footer')) continue;
                  var ths = trs[r].querySelectorAll('th');
                  var tds = trs[r].querySelectorAll('td');
                  if (ths.length === 1 && tds.length === 1) {
                    addPair(ths[0].innerText, tds[0].innerText);
                  } else if (tds.length === 2 && ths.length === 0) {
                    addPair(tds[0].innerText, tds[1].innerText);
                  } else if (tds.length === 3 && ths.length === 0 && (tds[1].innerText || '').trim() === ':') {
                    addPair(tds[0].innerText, tds[2].innerText);
                  }
                }
                var dts = scope.querySelectorAll('dl dt');
                for (var d = 0; d < dts.length; d++) {
                  var dd = dts[d].nextElementSibling;
                  if (dd && dd.tagName === 'DD') addPair(dts[d].innerText, dd.innerText);
                }
                var blocks = scope.querySelectorAll('.row > div, .detail-item, .info-row, li, p');
                for (var b = 0; b < blocks.length; b++) {
                  var el = blocks[b];
                  if (!isVisibleEl(el)) continue;
                  if (el.children && el.children.length === 2) {
                    addPair(el.children[0].innerText, el.children[1].innerText);
                  } else {
                    var raw = (el.innerText || '').trim();
                    var colonIdx = raw.indexOf(':');
                    if (colonIdx > 1 && colonIdx < 45 && raw.indexOf('\n') < 0) {
                      addPair(raw.slice(0, colonIdx), raw.slice(colonIdx + 1));
                    }
                  }
                }
                var txt = (scope.innerText || '').trim().slice(0, 1500);
                return JSON.stringify({ pairs: pairs, visibleText: txt, fromModal: !!root, receiptHtml: receiptHtml });
              } catch (e) {
                return JSON.stringify({ pairs: [], visibleText: '', fromModal: false, receiptHtml: '' });
              }
            })();
        """.trimIndent()

        private val JS_EXTRACT_SNAPSHOT = """
            (function() {
              try {
                function isVisibleEl(el) {
                  if (!el) return false;
                  var st = window.getComputedStyle(el);
                  return st && st.display !== 'none' && st.visibility !== 'hidden' && (el.offsetWidth > 0 || el.offsetHeight > 0);
                }
                function insideIgnoredZone(el) {
                  return !!(el.closest && el.closest('#lifeForm, #nonLifeForm, .header, .nav, .footer, .bottom-icons'));
                }
                var pairs = [];
                var extractedTables = [];
                var tables = document.querySelectorAll('table');
                var exportedTableIdx = 0;
                for (var t = 0; t < tables.length; t++) {
                  var tbl = tables[t];
                  if (insideIgnoredZone(tbl)) continue;
                  var headCells = Array.prototype.slice.call(tbl.querySelectorAll('thead th, thead td'));
                  var bodyRows = Array.prototype.slice.call(tbl.querySelectorAll('tbody tr'));
                  if (headCells.length > 1 && bodyRows.length > 0) {
                    var tblHeaders = [];
                    for (var hc = 0; hc < headCells.length; hc++) {
                      tblHeaders.push((headCells[hc].innerText || '').trim());
                    }
                    var tblRows = [];
                    var tblRowMeta = [];
                    for (var br = 0; br < bodyRows.length; br++) {
                      var trEl = bodyRows[br];
                      var rowCells = trEl.querySelectorAll('td, th');
                      // Skip colspan empty-state placeholder rows such as "কোনো পেমেন্ট তথ্য পাওয়া যায়নি।"
                      var hasColSpan = false;
                      for (var cs = 0; cs < rowCells.length; cs++) {
                        if ((rowCells[cs].colSpan || 1) > 1) { hasColSpan = true; break; }
                      }
                      var trLower = (trEl.innerText || '').toLowerCase();
                      if (hasColSpan || trLower.indexOf('কোনো পেমেন্ট তথ্য') >= 0 || trLower.indexOf('কোন পেমেন্ট তথ্য') >= 0 || trLower.indexOf('no payment') >= 0 || trLower.indexOf('no record') >= 0) {
                        continue;
                      }
                      var rowArr = [];
                      for (var c = 0; c < Math.min(headCells.length, rowCells.length); c++) {
                        var cellTxt = (rowCells[c].innerText || '').replace('↗', '').trim();
                        rowArr.push(cellTxt);
                        if (br === 0 && bodyRows.length === 1 && tblHeaders[c] && cellTxt && rowCells.length >= 2) {
                          pairs.push({ label: tblHeaders[c], value: cellTxt });
                        }
                      }
                      var actionEl = trEl.querySelector('a[href], a, button, [onclick], [data-bs-toggle], [data-toggle], .btn');
                      var hasViewAction = !!actionEl;
                      var actionHref = '';
                      var inlineFields = [];
                      if (actionEl) {
                        actionEl.setAttribute('data-focus-receipt-table', String(exportedTableIdx));
                        actionEl.setAttribute('data-focus-receipt-row', String(tblRows.length));
                        actionHref = actionEl.href || actionEl.getAttribute('href') || '';
                        if (actionHref && actionHref.charAt(0) === '#') actionHref = '';
                        if (actionEl.dataset) {
                          for (var dk in actionEl.dataset) {
                            if (dk.indexOf('focusReceipt') === 0 || dk === 'bsToggle' || dk === 'toggle' || dk === 'bsTarget' || dk === 'target') continue;
                            var dv = String(actionEl.dataset[dk] || '').trim();
                            if (dv && dv.length <= 200) {
                              inlineFields.push({ label: dk, value: dv });
                            }
                          }
                        }
                      }
                      if (rowArr.length > 0) {
                        tblRows.push(rowArr);
                        tblRowMeta.push({
                          rowIndex: tblRows.length - 1,
                          hasViewAction: hasViewAction,
                          actionHref: actionHref,
                          inlineFields: inlineFields
                        });
                      }
                    }
                    if (tblHeaders.length >= 2 && tblRows.length > 0) {
                      var cap = tbl.querySelector('caption');
                      var prevHead = tbl.previousElementSibling;
                      var tblTitle = (cap && cap.innerText) ? cap.innerText.trim()
                        : (prevHead && (prevHead.tagName.match(/^H[1-6]$/) || prevHead.className.indexOf('title') >= 0) ? (prevHead.innerText || '').trim() : '');
                      extractedTables.push({ title: tblTitle, headers: tblHeaders, rows: tblRows, rowMeta: tblRowMeta });
                      exportedTableIdx++;
                    }
                  }
                  var allRows = tbl.querySelectorAll('tr');
                  for (var r = 0; r < allRows.length; r++) {
                    var ths = allRows[r].querySelectorAll('th');
                    var tds = allRows[r].querySelectorAll('td');
                    if (ths.length === 1 && tds.length === 1) {
                      pairs.push({ label: (ths[0].innerText || '').trim(), value: (tds[0].innerText || '').trim() });
                    } else if (tds.length === 2 && ths.length === 0) {
                      pairs.push({ label: (tds[0].innerText || '').trim(), value: (tds[1].innerText || '').trim() });
                    }
                  }
                }
                var dts = document.querySelectorAll('dl dt');
                for (var d = 0; d < dts.length; d++) {
                  if (insideIgnoredZone(dts[d])) continue;
                  var dd = dts[d].nextElementSibling;
                  if (dd && dd.tagName === 'DD') {
                    pairs.push({ label: (dts[d].innerText || '').trim(), value: (dd.innerText || '').trim() });
                  }
                }
                // Extract non-form card/row key-value blocks (e.g. .info-row, .detail-item, 2-column grid rows)
                var rowBlocks = document.querySelectorAll('.info-row, .detail-row, .detail-item, .policy-row, .policy-info .row > div, .result-card tr, [class*="detail"] li');
                for (var rb = 0; rb < rowBlocks.length; rb++) {
                  var blk = rowBlocks[rb];
                  if (insideIgnoredZone(blk) || !isVisibleEl(blk)) continue;
                  var kids = blk.children;
                  if (kids && kids.length === 2) {
                    var kTxt = (kids[0].innerText || '').trim();
                    var vTxt = (kids[1].innerText || '').trim();
                    if (kTxt && vTxt && kTxt.length <= 60 && vTxt.length <= 200) {
                      pairs.push({ label: kTxt, value: vTxt });
                    }
                  }
                }
                var errEls = document.querySelectorAll('.alert-message, .alert-danger, .error, .error-message, .invalid-feedback, .text-danger, [role="alert"], .ant-message-error, .toast-error');
                var errTexts = [];
                for (var e = 0; e < errEls.length; e++) {
                  if (!isVisibleEl(errEls[e])) continue;
                  var et = (errEls[e].innerText || '').trim();
                  if (et) errTexts.push(et);
                }
                var hasCaptcha = false;
                var capEls = document.querySelectorAll('iframe[src*="recaptcha"], .g-recaptcha, .h-captcha, img[src*="captcha"], input[name*="captcha" i], input[id*="captcha" i]');
                for (var ce = 0; ce < capEls.length; ce++) {
                  if (isVisibleEl(capEls[ce])) { hasCaptcha = true; break; }
                }
                var hasOtpInput = false;
                var otpEls = document.querySelectorAll('.otp-box, input[name*="otp" i], input[id*="otp" i], input[placeholder*="otp" i]');
                for (var oe = 0; oe < otpEls.length; oe++) {
                  if (isVisibleEl(otpEls[oe])) { hasOtpInput = true; break; }
                }
                var visibleText = (document.body && document.body.innerText) ? document.body.innerText.slice(0, 1800) : '';
                return JSON.stringify({
                  pairs: pairs,
                  tables: extractedTables,
                  errorText: errTexts.join(' | '),
                  hasCaptcha: hasCaptcha,
                  hasOtpInput: hasOtpInput,
                  visibleText: visibleText
                });
              } catch (err) {
                return JSON.stringify({ pairs: [], tables: [], errorText: '', hasCaptcha: false, hasOtpInput: false, visibleText: '' });
              }
            })();
        """.trimIndent()
    }
}
