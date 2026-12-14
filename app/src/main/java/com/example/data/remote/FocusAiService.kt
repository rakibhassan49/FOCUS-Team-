package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class FocusAiService(
    private val apiKeyProvider: () -> String = { resolveConfiguredApiKey() },
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val endpointOverride: List<AiEndpoint>? = null
) {

    enum class ProviderFlavor {
        VERTEX_EXPRESS,
        AI_STUDIO
    }

    data class AiEndpoint(
        val flavor: ProviderFlavor,
        val baseUrl: String,
        val model: String
    ) {
        fun unaryUrl(): String = when (flavor) {
            ProviderFlavor.VERTEX_EXPRESS ->
                "$baseUrl/publishers/google/models/$model:generateContent"
            ProviderFlavor.AI_STUDIO ->
                "$baseUrl/models/$model:generateContent"
        }

        fun streamUrl(): String = when (flavor) {
            ProviderFlavor.VERTEX_EXPRESS ->
                "$baseUrl/publishers/google/models/$model:streamGenerateContent?alt=sse"
            ProviderFlavor.AI_STUDIO ->
                "$baseUrl/models/$model:streamGenerateContent?alt=sse"
        }
    }

    companion object {
        private const val TAG = "FocusAiService"
        private const val PLACEHOLDER_API_KEY = "YOUR_GEMINI_API_KEY_HERE"
        private const val PRIMARY_MODEL = "gemini-3.8-flash"
        private const val FALLBACK_MODEL = "gemini-2.5-flash"
        private const val VERTEX_EXPRESS_BASE = "https://aiplatform.googleapis.com/v1"
        private const val AI_STUDIO_BASE = "https://generativelanguage.googleapis.com/v1beta"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun resolveConfiguredApiKey(rawKey: String = BuildConfig.GEMINI_API_KEY): String {
            val trimmed = rawKey.trim()
            if (trimmed.isBlank() || trimmed == PLACEHOLDER_API_KEY || trimmed.startsWith("YOUR_")) {
                return ""
            }
            return trimmed
        }

        fun candidateEndpointsForKey(apiKey: String): List<AiEndpoint> {
            val isVertexExpressStyle = apiKey.startsWith("AQ.")
            return if (isVertexExpressStyle) {
                listOf(
                    AiEndpoint(ProviderFlavor.VERTEX_EXPRESS, VERTEX_EXPRESS_BASE, PRIMARY_MODEL),
                    AiEndpoint(ProviderFlavor.AI_STUDIO, AI_STUDIO_BASE, PRIMARY_MODEL),
                    AiEndpoint(ProviderFlavor.VERTEX_EXPRESS, VERTEX_EXPRESS_BASE, FALLBACK_MODEL),
                    AiEndpoint(ProviderFlavor.AI_STUDIO, AI_STUDIO_BASE, FALLBACK_MODEL)
                )
            } else {
                listOf(
                    AiEndpoint(ProviderFlavor.AI_STUDIO, AI_STUDIO_BASE, PRIMARY_MODEL),
                    AiEndpoint(ProviderFlavor.VERTEX_EXPRESS, VERTEX_EXPRESS_BASE, PRIMARY_MODEL),
                    AiEndpoint(ProviderFlavor.AI_STUDIO, AI_STUDIO_BASE, FALLBACK_MODEL),
                    AiEndpoint(ProviderFlavor.VERTEX_EXPRESS, VERTEX_EXPRESS_BASE, FALLBACK_MODEL)
                )
            }
        }
    }

    private fun requireApiKey(): String {
        val key = apiKeyProvider().trim()
        if (key.isBlank() || key == PLACEHOLDER_API_KEY || key.startsWith("YOUR_")) {
            throw IllegalStateException(
                "AI API Key কনফিগার করা নেই। AI Studio-এর Secrets প্যানেলে GEMINI_API_KEY যুক্ত করে অ্যাপ রিবিল্ড করুন।"
            )
        }
        return key
    }

    private fun buildReportRequestBody(taskPrompt: String): String {
        val systemInstructionText =
            "আপনি FOCUS অ্যাপের একজন সিনিয়র গার্ডিয়ান লাইফ ইন্স্যুরেন্স বিজনেস অ্যানালিস্ট ও কোচ। " +
                "সর্বদা স্পষ্ট, প্রাকৃতিক ও পেশাদার বাংলায় উত্তর দিন। " +
                "সমস্ত হিসাব, তারিখ ও সুপারিশ বাংলাদেশ সময় (BDT, UTC+6) এবং প্রদত্ত বাস্তব ডাটার উপর ভিত্তি করে লিখুন। " +
                "কোনো বানানো তথ্য দেবেন না; কেবল প্রদত্ত ডাটা বিশ্লেষণ করে বাস্তবসম্মত রিপোর্ট ও করণীয় দিন।"

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstructionText))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", taskPrompt)))
                )
            )
        }.toString()
    }

    private fun buildNewsTranslationRequestBody(prompt: String): String {
        val articleSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("index", JSONObject().put("type", "INTEGER"))
                    .put("titleBn", JSONObject().put("type", "STRING"))
                    .put("summaryBn", JSONObject().put("type", "STRING"))
                    .put("categoryBn", JSONObject().put("type", "STRING"))
            )
            .put("required", JSONArray().put("index").put("titleBn").put("summaryBn"))

        val rootSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put(
                    "articles",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("items", articleSchema)
                )
            )
            .put("required", JSONArray().put("articles"))

        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", rootSchema)
            )
        }.toString()
    }

    private fun extractCandidateText(rawJson: String): String {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val content = first.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val text = part.optString("text")
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun extractApiErrorMessage(code: Int, errorBody: String): String {
        val parsed = runCatching {
            val root = JSONObject(errorBody)
            root.optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return if (parsed.isNotBlank()) "HTTP $code: $parsed" else "HTTP $code"
    }

    private fun isRetryableEndpointError(httpCode: Int): Boolean =
        httpCode == 400 || httpCode == 401 || httpCode == 403 || httpCode == 404

    /**
     * Enriches short RSS summaries into clear multi-sentence Bengali without altering authentic Bengali headlines.
     */
    suspend fun translateAndEnrichNews(articles: List<NewsArticle>): Result<List<NewsArticle>> {
        if (articles.isEmpty()) return Result.success(emptyList())
        return try {
            val apiKey = requireApiKey()
            val indexedCandidates = articles.take(20).withIndex()
                .filter { (_, a) -> !RssNewsService.isStrictBengaliHeadline(a.title) || a.summary.length < 150 }
            if (indexedCandidates.isEmpty()) return Result.success(articles)

            val payload = JSONArray().apply {
                indexedCandidates.forEach { (idx, a) ->
                    put(
                        JSONObject().apply {
                            put("index", idx)
                            put("source", a.sourceName)
                            put("title", a.title)
                            put("rawSummary", a.summary)
                            put("isGuardian", a.isGuardianRelated)
                        }
                    )
                }
            }

            val prompt = """
                নিচের বাংলাদেশের গার্ডিয়ান লাইফ ইন্স্যুরেন্স, বীমা এবং ব্যাংক খাতের সংবাদগুলোর জন্য শুদ্ধ বাংলা বিবরণ দিন:
                ১. যদি মূল শিরোনাম বাংলায় থাকে তবে titleBn হুবহু মূল শিরোনামই রাখুন।
                ২. প্রতিটি summaryBn অবশ্যই ৪ থেকে ৬ বাক্যের তথ্যবহুল ও বাস্তবসম্মত বাংলা সারসংক্ষেপ হবে যাতে মূল ঘটনা ও প্রতিষ্ঠান স্পষ্ট থাকে।
                ৩. কখনো ভারত বা অন্য দেশের খবর বানাবেন না; প্রদত্ত তথ্যের মধ্যেই সীমাবদ্ধ থাকুন।
                সংবাদ তালিকা:
                $payload
            """.trimIndent()

            val requestJson = buildNewsTranslationRequestBody(prompt)
            val endpoints = endpointOverride ?: candidateEndpointsForKey(apiKey)

            val jsonText = withContext(Dispatchers.IO) {
                withTimeout(60_000L) {
                    var lastError: Exception? = null
                    for ((idx, endpoint) in endpoints.withIndex()) {
                        val request = Request.Builder()
                            .url(endpoint.unaryUrl())
                            .addHeader("Content-Type", "application/json; charset=utf-8")
                            .addHeader("x-goog-api-key", apiKey)
                            .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                            .build()

                        httpClient.newCall(request).execute().use { response ->
                            val rawBody = response.body?.string().orEmpty()
                            if (response.isSuccessful) {
                                return@withTimeout extractCandidateText(rawBody).trim()
                            }
                            val errMsg = extractApiErrorMessage(response.code, rawBody)
                            Log.w(TAG, "News AI endpoint ${endpoint.unaryUrl()} failed: $errMsg")
                            lastError = IOException(errMsg)
                            val hasMore = idx < endpoints.lastIndex
                            if (!hasMore || !isRetryableEndpointError(response.code)) {
                                throw lastError!!
                            }
                        }
                    }
                    throw lastError ?: IOException("AI সংবাদ অনুবাদ ব্যর্থ হয়েছে")
                }
            }

            if (jsonText.isBlank()) return Result.success(articles)

            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("articles") ?: return Result.success(articles)
            val enrichedMap = mutableMapOf<Int, Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val idx = item.optInt("index", -1)
                if (idx in 0 until articles.size) {
                    val tBn = item.optString("titleBn").trim()
                    val sBn = item.optString("summaryBn").trim()
                    enrichedMap[idx] = Pair(tBn, sBn)
                }
            }

            val merged = articles.mapIndexed { idx, orig ->
                val tr = enrichedMap[idx]
                if (tr != null) {
                    val safeTitle = if (RssNewsService.isStrictBengaliHeadline(orig.title)) {
                        orig.title
                    } else {
                        tr.first.takeIf { RssNewsService.isStrictBengaliHeadline(it) } ?: orig.title
                    }
                    val safeSummary = if (RssNewsService.containsBengaliScript(tr.second) && tr.second.length > orig.summary.length) {
                        tr.second
                    } else {
                        orig.summary
                    }
                    orig.copy(
                        title = safeTitle,
                        summary = safeSummary
                    )
                } else {
                    orig
                }
            }
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "News translation timed out", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.w(TAG, "News translation failed; keeping RSS text", e)
            Result.failure(e)
        }
    }

    fun generateBusinessReportStream(
        contextSnapshot: String,
        userQuestion: String? = null
    ): Flow<String> = flow {
        val apiKey = requireApiKey()
        val taskPrompt = if (userQuestion.isNullOrBlank()) {
            """
            নিচের বাস্তব অ্যাপ ডাটা বিশ্লেষণ করে বাংলাদেশ সময় (BDT) অনুযায়ী একটি পূর্ণাঙ্গ বাংলা বিজনেস রিপোর্ট ও করণীয় পরামর্শ তৈরি করুন:

            রিপোর্টে অবশ্যই নিচের অংশগুলো রাখুন:
            ১. **সারসংক্ষেপ ও পারফরম্যান্স স্কোর**: প্রস্পেক্ট, ফলোআপ, কনভার্শন রেট, আয় ও কর্মঘণ্টার মূল্যায়ন।
            ২. **আজকের অগ্রাধিকার ফলোআপ ও লিড অ্যাকশন**: কোন কোন ক্ষেত্র বা লিডের উপর আজ জোর দিতে হবে।
            ৩. **CBS আয় ও বোনাস বিশ্লেষণ**: চলতি মাসের কমিশন, বেতন ও ত্রৈমাসিক/বাৎসরিক লক্ষ্যমাত্রা বাড়ানোর বাস্তব উপায়।
            ৪. **টিম ও ইনভেন্টরি সতর্কতা** (যদি টিম মেম্বার বা বকেয়া থাকে): অনুপস্থিতি, পারফরম্যান্স ও বকেয়া আদায়ের পরামর্শ।
            ৫. **আগামী ৭ দিনের কার্যকর পরিকল্পনা**: প্রতিদিন করার মতো সুনির্দিষ্ট ৩টি পদক্ষেপ।

            বাস্তব ডাটা স্ন্যাপশট:
            $contextSnapshot
            """.trimIndent()
        } else {
            """
            ব্যবহারকারীর প্রশ্ন: $userQuestion

            নিচের বাস্তব অ্যাপ ডাটার ভিত্তিতে সুনির্দিষ্ট, সঠিক ও কার্যকর বাংলা উত্তর দিন:
            $contextSnapshot
            """.trimIndent()
        }

        val requestJson = buildReportRequestBody(taskPrompt)
        val endpoints = endpointOverride ?: candidateEndpointsForKey(apiKey)

        withTimeout(60_000L) {
            var lastError: Exception? = null
            var completed = false

            for ((idx, endpoint) in endpoints.withIndex()) {
                val request = Request.Builder()
                    .url(endpoint.streamUrl())
                    .addHeader("Content-Type", "application/json; charset=utf-8")
                    .addHeader("Accept", "text/event-stream")
                    .addHeader("x-goog-api-key", apiKey)
                    .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        val errMsg = extractApiErrorMessage(response.code, errBody)
                        Log.w(TAG, "Stream AI endpoint ${endpoint.streamUrl()} failed: $errMsg")
                        lastError = IOException(errMsg)
                        val hasMore = idx < endpoints.lastIndex
                        if (!hasMore || !isRetryableEndpointError(response.code)) {
                            throw lastError!!
                        }
                        return@use
                    }

                    val body = response.body ?: throw IOException("সার্ভার থেকে খালি উত্তর এসেছে")
                    val accumulated = StringBuilder()
                    val reader = body.charStream().buffered()
                    val nonSseBuffer = StringBuilder()

                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("data:")) {
                            val payload = line.removePrefix("data:").trim()
                            if (payload.isEmpty() || payload == "[DONE]") continue
                            val chunkText = runCatching { extractCandidateText(payload) }.getOrDefault("")
                            if (chunkText.isNotEmpty()) {
                                accumulated.append(chunkText)
                                emit(accumulated.toString())
                            }
                        } else if (accumulated.isEmpty() && line.isNotBlank()) {
                            nonSseBuffer.append(line).append('\n')
                        }
                    }

                    // Fallback if proxy/endpoint returned a non-SSE JSON object or JSON array
                    if (accumulated.isEmpty() && nonSseBuffer.isNotBlank()) {
                        val raw = nonSseBuffer.toString().trim()
                        if (raw.startsWith("[")) {
                            val arr = JSONArray(raw)
                            for (i in 0 until arr.length()) {
                                val text = runCatching {
                                    extractCandidateText(arr.getJSONObject(i).toString())
                                }.getOrDefault("")
                                if (text.isNotEmpty()) accumulated.append(text)
                            }
                        } else if (raw.startsWith("{")) {
                            accumulated.append(runCatching { extractCandidateText(raw) }.getOrDefault(""))
                        }
                        if (accumulated.isNotEmpty()) {
                            emit(accumulated.toString())
                        }
                    }

                    if (accumulated.isBlank()) {
                        throw IOException("AI মডেল থেকে কোনো টেক্সট পাওয়া যায়নি")
                    }
                    completed = true
                }

                if (completed) break
            }

            if (!completed) {
                throw lastError ?: IOException("AI রিপোর্ট তৈরি করা যায়নি")
            }
        }
    }.flowOn(Dispatchers.IO).catch { error ->
        if (error is CancellationException && error !is TimeoutCancellationException) throw error
        Log.e(TAG, "AI report generation failed", error)
        throw error
    }
}
