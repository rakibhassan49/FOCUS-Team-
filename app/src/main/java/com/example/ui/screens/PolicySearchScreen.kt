package com.example.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.policy.DobInputHelper
import com.example.domain.policy.IdraInsuranceCatalog
import com.example.domain.policy.IdraResultParser
import com.example.domain.policy.LifeInsuranceCompany
import com.example.domain.policy.PolicyDetailField
import com.example.domain.policy.PolicyJpegExporter
import com.example.domain.policy.PolicyPaymentTable
import com.example.domain.policy.PolicyReceiptDetail
import com.example.domain.policy.PolicySearchResult
import com.example.domain.policy.PolicySearchUiState
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicySearchScreen(
    companies: List<LifeInsuranceCompany>,
    uiState: PolicySearchUiState,
    recentSearches: List<PolicySearchResult>,
    isOnline: Boolean,
    onBindHostContext: (android.content.Context) -> Unit = {},
    onAttachWebView: (ViewGroup) -> Unit = {},
    onDetachWebView: () -> Unit = {},
    onSearch: (company: LifeInsuranceCompany, policyNumber: String, dobIso: String) -> Unit,
    onCollectVerificationResult: () -> Unit = {},
    onDismissVerification: () -> Unit = {},
    onSelectRecentSearch: (PolicySearchResult) -> Unit = {},
    onClearRecentHistory: () -> Unit = {},
    onResetSearchState: () -> Unit = {},
    onCopiedMessage: (String) -> Unit = {},
    selectedReceiptDetail: PolicyReceiptDetail? = null,
    isLoadingReceiptDetail: Boolean = false,
    onViewReceiptDetail: (tableIndex: Int, rowIndex: Int) -> Unit = { _, _ -> },
    onDismissReceiptDetail: () -> Unit = {},
    onPreparePaymentDownload: (suspend (PolicySearchResult) -> PolicySearchResult)? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val effectiveCompanies = remember(companies) {
        companies.ifEmpty { IdraInsuranceCatalog.DEFAULT_COMPANIES }
    }
    var selectedCompanyId by rememberSaveable { mutableStateOf(IdraInsuranceCatalog.GUARDIAN_LIFE.id) }
    val selectedCompany = remember(effectiveCompanies, selectedCompanyId) {
        effectiveCompanies.firstOrNull { it.id == selectedCompanyId }
            ?: effectiveCompanies.firstOrNull { it.id == IdraInsuranceCatalog.GUARDIAN_LIFE.id }
            ?: effectiveCompanies.first()
    }

    var policyNumberInput by rememberSaveable { mutableStateOf("") }
    var dobTextInput by rememberSaveable { mutableStateOf("") }
    var policyNumberError by remember { mutableStateOf<String?>(null) }
    var dobError by remember { mutableStateOf<String?>(null) }
    var isExportingPolicyJpeg by remember { mutableStateOf(false) }
    var isExportingPaymentJpeg by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        onBindHostContext(context)
    }

    DisposableEffect(Unit) {
        onDispose {
            onDetachWebView()
        }
    }

    fun triggerSearch() {
        focusManager.clearFocus()
        val normalizedPolicy = IdraInsuranceCatalog.normalizePolicyNumber(policyNumberInput)
        val parsedDobIso = DobInputHelper.parseDobInputToIso(dobTextInput)
        var valid = true
        if (normalizedPolicy.isBlank()) {
            policyNumberError = "পলিসি নাম্বার লিখুন"
            valid = false
        } else {
            policyNumberError = null
        }
        if (parsedDobIso == null) {
            dobError = "সঠিক জন্ম তারিখ লিখুন (যেমন: ১৬/১০/১৯৯৬)"
            valid = false
        } else {
            dobError = null
        }
        if (!valid || parsedDobIso == null) return
        onSearch(selectedCompany, normalizedPolicy, parsedDobIso)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("পলিসি অনুসন্ধান", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("policy_search_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "পিছনে যান")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            // Keep portal WebView attached to a 1dp host window while not shown in Verification Popup
            if (uiState !is PolicySearchUiState.NeedsVerification) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            onAttachWebView(this)
                        }
                    },
                    update = { container ->
                        onAttachWebView(container)
                    },
                    modifier = Modifier
                        .size(1.dp)
                        .alpha(0f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isOnline) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FocusOrange.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("policy_search_offline_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.WifiOff,
                                contentDescription = null,
                                tint = FocusOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "আপনি এখন অফলাইনে আছেন। নতুন অনুসন্ধানের জন্য ইন্টারনেট প্রয়োজন; নিচে সংরক্ষিত অনুসন্ধান দেখতে পারবেন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Custom Search Form Card
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val companyOptions = remember(effectiveCompanies) {
                            effectiveCompanies.map { it.dropdownLabel }
                        }
                        FocusOutlinedDropdownField(
                            label = "ইন্সুরেন্স কোম্পানির নাম",
                            value = selectedCompany.dropdownLabel,
                            options = companyOptions,
                            onOptionSelected = { chosenLabel ->
                                effectiveCompanies.firstOrNull { it.dropdownLabel == chosenLabel }?.let {
                                    selectedCompanyId = it.id
                                }
                            },
                            fieldTestTag = "policy_search_company_dropdown",
                            modifier = Modifier.fillMaxWidth()
                        )

                        FocusOutlinedTextField(
                            value = policyNumberInput,
                            onValueChange = { incoming ->
                                policyNumberInput = incoming.filter { it in '0'..'9' || it in '০'..'৯' }
                                if (policyNumberError != null) policyNumberError = null
                            },
                            label = { Text("পলিসি নাম্বার") },
                            placeholder = { Text("পলিসি নাম্বার লিখুন") },
                            singleLine = true,
                            isError = policyNumberError != null,
                            supportingText = policyNumberError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            trailingIcon = if (policyNumberInput.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = {
                                            policyNumberInput = ""
                                            policyNumberError = null
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "পলিসি নাম্বার মুছুন",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("policy_search_number_input")
                        )

                        FocusOutlinedTextField(
                            value = dobTextInput,
                            onValueChange = { incoming ->
                                dobTextInput = DobInputHelper.formatDobTypingInput(dobTextInput, incoming)
                                if (dobError != null) dobError = null
                            },
                            label = { Text("জন্ম তারিখ") },
                            placeholder = { Text("১৬/১০/১৯৯৬") },
                            singleLine = true,
                            isError = dobError != null,
                            supportingText = dobError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { triggerSearch() }
                            ),
                            trailingIcon = if (dobTextInput.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = {
                                            dobTextInput = ""
                                            dobError = null
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "জন্ম তারিখ মুছুন",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("policy_search_dob_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (policyNumberInput.isNotBlank() || dobTextInput.isNotBlank() || uiState !is PolicySearchUiState.Idle) {
                                OutlinedButton(
                                    onClick = {
                                        policyNumberInput = ""
                                        dobTextInput = ""
                                        policyNumberError = null
                                        dobError = null
                                        onResetSearchState()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("policy_search_clear_button")
                                ) {
                                    Text("রিসেট")
                                }
                            }

                            Button(
                                onClick = ::triggerSearch,
                                enabled = uiState !is PolicySearchUiState.Loading,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("policy_search_submit_button")
                            ) {
                                if (uiState is PolicySearchUiState.Loading) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("অনুসন্ধান চলছে...")
                                } else {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("অনুসন্ধান", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Dynamic Result Section
                AnimatedVisibility(
                    visible = uiState !is PolicySearchUiState.Idle,
                    enter = fadeIn(tween(220)) + expandVertically(tween(240)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(200))
                ) {
                    when (uiState) {
                        is PolicySearchUiState.Loading -> {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, FocusCyan.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("policy_search_loading_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = FocusIndigo)
                                    Text(
                                        text = uiState.statusMessageBn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    TextButton(onClick = onResetSearchState) {
                                        Text("বাতিল করুন")
                                    }
                                }
                            }
                        }

                        is PolicySearchUiState.Success -> {
                            PolicyResultCard(
                                result = uiState.result,
                                isExportingPolicyJpeg = isExportingPolicyJpeg,
                                isExportingPaymentJpeg = isExportingPaymentJpeg,
                                onResearch = {
                                    val r = uiState.result
                                    val matchedCompany = effectiveCompanies.firstOrNull {
                                        it.nameEn.equals(r.companyNameEn, ignoreCase = true) ||
                                            it.nameBn.equals(r.companyNameBn, ignoreCase = true)
                                    } ?: selectedCompany
                                    selectedCompanyId = matchedCompany.id
                                    policyNumberInput = r.policyNumber
                                    val resolvedDob = r.dobIso.takeIf { IdraInsuranceCatalog.isValidNonFutureDob(it) }
                                        ?: DobInputHelper.parseDobInputToIso(dobTextInput)
                                    if (!resolvedDob.isNullOrBlank()) {
                                        dobTextInput = DobInputHelper.formatIsoToDobInput(
                                            resolvedDob,
                                            useBengaliDigits = true
                                        )
                                        policyNumberError = null
                                        dobError = null
                                        onSearch(
                                            matchedCompany,
                                            IdraInsuranceCatalog.normalizePolicyNumber(r.policyNumber),
                                            resolvedDob
                                        )
                                    } else {
                                        dobError = "সঠিক জন্ম তারিখ লিখুন (যেমন: ১৬/১০/১৯৯৬)"
                                    }
                                },
                                onCopySummary = {
                                    val summary = buildString {
                                        appendLine(uiState.result.companyNameBn)
                                        appendLine("পলিসি নাম্বার: ${uiState.result.policyNumber}")
                                        if (uiState.result.holderName.isNotBlank()) {
                                            appendLine("পলিসিহোল্ডার: ${uiState.result.holderName}")
                                        }
                                        if (uiState.result.policyStatus.isNotBlank()) {
                                            appendLine("অবস্থা: ${uiState.result.policyStatus}")
                                        }
                                        uiState.result.fields.forEach { f ->
                                            appendLine("${f.label}: ${f.value}")
                                        }
                                        if (uiState.result.paymentTables.isNotEmpty()) {
                                            appendLine()
                                            appendLine("--- পেমেন্ট ও জমার তথ্য ---")
                                            uiState.result.paymentTables.forEach { tbl ->
                                                appendLine(tbl.headers.joinToString(" | "))
                                                tbl.rows.forEach { r ->
                                                    appendLine(r.joinToString(" | "))
                                                }
                                            }
                                        }
                                    }.trim()
                                    clipboardManager.setText(AnnotatedString(summary))
                                    onCopiedMessage("পলিসি তথ্য কপি করা হয়েছে")
                                },
                                onDownloadPolicyJpeg = {
                                    if (!isExportingPolicyJpeg) {
                                        isExportingPolicyJpeg = true
                                        coroutineScope.launch {
                                            val exportRes = PolicyJpegExporter.exportPolicyJpeg(
                                                context = context,
                                                result = uiState.result
                                            )
                                            isExportingPolicyJpeg = false
                                            exportRes.onSuccess { saved ->
                                                onCopiedMessage("পলিসি তথ্য ল্যান্ডস্কেপ JPEG ডাউনলোড হয়েছে: ${saved.displayPath}")
                                            }.onFailure { err ->
                                                onCopiedMessage("পলিসি JPEG সংরক্ষণ ব্যর্থ: ${err.message ?: "ত্রুটি"}")
                                            }
                                        }
                                    }
                                },
                                onDownloadPaymentJpeg = {
                                    if (!isExportingPaymentJpeg) {
                                        isExportingPaymentJpeg = true
                                        coroutineScope.launch {
                                            val prepared = onPreparePaymentDownload?.invoke(uiState.result) ?: uiState.result
                                            val exportRes = PolicyJpegExporter.exportPaymentJpeg(
                                                context = context,
                                                result = prepared
                                            )
                                            isExportingPaymentJpeg = false
                                            exportRes.onSuccess { saved ->
                                                onCopiedMessage("পেমেন্ট তথ্য ল্যান্ডস্কেপ JPEG ডাউনলোড হয়েছে: ${saved.displayPath}")
                                            }.onFailure { err ->
                                                onCopiedMessage("পেমেন্ট JPEG সংরক্ষণ ব্যর্থ: ${err.message ?: "ত্রুটি"}")
                                            }
                                        }
                                    }
                                },
                                onViewReceiptDetail = onViewReceiptDetail
                            )
                        }

                        is PolicySearchUiState.EmptyOrNotFound -> {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("policy_search_empty_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.SearchOff,
                                            contentDescription = null,
                                            tint = FocusOrange
                                        )
                                        Text(
                                            text = "পলিসি তথ্য পাওয়া যায়নি",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = uiState.messageBn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "কোম্পানি: ${uiState.query.company.nameBn} • পলিসি: ${uiState.query.policyNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = ::triggerSearch,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Text("পুনরায় অনুসন্ধান করুন")
                                    }
                                }
                            }
                        }

                        is PolicySearchUiState.Error -> {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("policy_search_error_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.ErrorOutline,
                                            contentDescription = null,
                                            tint = FocusDangerRed
                                        )
                                        Text(
                                            text = "অনুসন্ধান সম্পন্ন হয়নি",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusDangerRed
                                        )
                                    }
                                    Text(
                                        text = uiState.messageBn,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    OutlinedButton(
                                        onClick = ::triggerSearch,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Text("আবার চেষ্টা করুন")
                                    }
                                }
                            }
                        }

                        is PolicySearchUiState.NeedsVerification -> {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                        color = FocusIndigo
                                    )
                                    Text(
                                        text = uiState.reasonBn,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                        PolicySearchUiState.Idle -> Unit
                    }
                }

                // Recent Searches (max 10): tapping displays saved result immediately; dedicated button triggers re-search
                if (recentSearches.isNotEmpty()) {
                    val cappedRecents = remember(recentSearches) { recentSearches.take(10) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.History,
                                    contentDescription = null,
                                    tint = FocusIndigo,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "সাম্প্রতিক অনুসন্ধান",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(onClick = onClearRecentHistory) {
                                Text("ইতিহাস মুছুন")
                            }
                        }

                        cappedRecents.forEach { past ->
                            fun fillFromRecent(): LifeInsuranceCompany {
                                val matchedCompany = effectiveCompanies.firstOrNull {
                                    it.nameEn.equals(past.companyNameEn, ignoreCase = true) ||
                                        it.nameBn.equals(past.companyNameBn, ignoreCase = true)
                                } ?: selectedCompany
                                selectedCompanyId = matchedCompany.id
                                policyNumberInput = past.policyNumber
                                if (past.dobIso.isNotBlank()) {
                                    dobTextInput = DobInputHelper.formatIsoToDobInput(
                                        past.dobIso,
                                        useBengaliDigits = true
                                    )
                                }
                                policyNumberError = null
                                dobError = null
                                return matchedCompany
                            }

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        fillFromRecent()
                                        onSelectRecentSearch(past)
                                    }
                                    .testTag("policy_recent_item_${past.policyNumber}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = past.holderName.ifBlank { "পলিসি #${past.policyNumber}" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${past.companyNameBn} • #${past.policyNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (past.fetchedAtBdt.isNotBlank()) {
                                            Text(
                                                text = "যাচাই: ${past.fetchedAtBdt}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (past.policyStatus.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = FocusIncomeGreen.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = past.policyStatus,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FocusIncomeGreen,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val matchedCompany = fillFromRecent()
                                                val normalizedPolicy = IdraInsuranceCatalog.normalizePolicyNumber(past.policyNumber)
                                                val resolvedDob = past.dobIso.takeIf { IdraInsuranceCatalog.isValidNonFutureDob(it) }
                                                if (normalizedPolicy.isNotBlank() && resolvedDob != null) {
                                                    onSearch(matchedCompany, normalizedPolicy, resolvedDob)
                                                } else {
                                                    onSelectRecentSearch(past)
                                                }
                                            },
                                            modifier = Modifier.testTag("policy_recent_research_${past.policyNumber}")
                                        ) {
                                            Icon(
                                                Icons.Filled.Refresh,
                                                contentDescription = "আবার অনুসন্ধান করুন",
                                                tint = FocusIndigo,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Verification Dialog (CAPTCHA / OTP Interactive Portal Handoff)
    if (uiState is PolicySearchUiState.NeedsVerification) {
        Dialog(
            onDismissRequest = onDismissVerification,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .padding(vertical = 16.dp)
                    .testTag("policy_verification_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = FocusIndigo
                            )
                            Text(
                                text = "আইডিআরএ পোর্টাল যাচাই",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = onDismissVerification) {
                            Icon(Icons.Filled.Close, contentDescription = "বন্ধ করুন")
                        }
                    }

                    Text(
                        text = uiState.reasonBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 340.dp, max = 460.dp)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    onAttachWebView(this)
                                }
                            },
                            update = { container ->
                                onAttachWebView(container)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismissVerification,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("policy_verification_cancel_button")
                        ) {
                            Text("বাতিল")
                        }
                        Button(
                            onClick = onCollectVerificationResult,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("policy_verification_collect_button")
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ফলাফল সংগ্রহ করুন", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // Receipt Detail Popup Dialog (clicking "ভিউ" in পেমেন্ট ও জমার তথ্য)
    if (isLoadingReceiptDetail || selectedReceiptDetail != null) {
        val currentResult = (uiState as? PolicySearchUiState.Success)?.result
        Dialog(
            onDismissRequest = onDismissReceiptDetail,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 16.dp)
                    .testTag("policy_receipt_detail_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.Payments,
                                contentDescription = null,
                                tint = FocusIndigo
                            )
                            Text(
                                text = "রিসিপ্ট বিস্তারিত (পেমেন্ট তথ্য)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = onDismissReceiptDetail,
                            modifier = Modifier.testTag("policy_receipt_dialog_close")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "বন্ধ করুন")
                        }
                    }

                    if (isLoadingReceiptDetail) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = FocusIndigo,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("আইডিআরএ পোর্টাল থেকে রিসিপ্ট তথ্য সংগ্রহ হচ্ছে...")
                        }
                    } else if (selectedReceiptDetail != null) {
                        val det = selectedReceiptDetail
                        PremiumReceiptSheet(
                            receipt = det,
                            policyResult = currentResult
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissReceiptDetail,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("বন্ধ করুন")
                            }
                            if (currentResult != null) {
                                Button(
                                    onClick = {
                                        if (!isExportingPaymentJpeg) {
                                            isExportingPaymentJpeg = true
                                            coroutineScope.launch {
                                                val exportRes = PolicyJpegExporter.exportReceiptJpeg(
                                                    context = context,
                                                    result = currentResult,
                                                    receipt = det
                                                )
                                                isExportingPaymentJpeg = false
                                                exportRes.onSuccess { saved ->
                                                    onCopiedMessage("পেমেন্ট তথ্য ল্যান্ডস্কেপ JPEG ডাউনলোড হয়েছে: ${saved.displayPath}")
                                                }.onFailure { err ->
                                                    onCopiedMessage("পেমেন্ট JPEG সংরক্ষণ ব্যর্থ: ${err.message ?: "ত্রুটি"}")
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isExportingPaymentJpeg,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .height(48.dp)
                                        .testTag("policy_receipt_download_payment_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("পেমেন্ট ডাউনলোড", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicyResultCard(
    result: PolicySearchResult,
    isExportingPolicyJpeg: Boolean,
    isExportingPaymentJpeg: Boolean,
    onResearch: () -> Unit,
    onCopySummary: () -> Unit,
    onDownloadPolicyJpeg: () -> Unit,
    onDownloadPaymentJpeg: () -> Unit,
    onViewReceiptDetail: (tableIndex: Int, rowIndex: Int) -> Unit
) {
    val paymentKeySet = remember(result.paymentFields) {
        result.paymentFields.map { "${it.label}|${it.value}" }.toSet()
    }
    val generalFields = remember(result.fields, paymentKeySet, result.hasPaymentInfo) {
        val nonPay = result.fields.filterNot { "${it.label}|${it.value}" in paymentKeySet }
        if (nonPay.isEmpty() || !result.hasPaymentInfo) result.fields else nonPay
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("policy_search_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = "যাচাইকৃত পলিসি",
                            tint = FocusIncomeGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "আইডিআরএ ফলাফল",
                            style = MaterialTheme.typography.labelMedium,
                            color = FocusIncomeGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = result.holderName.ifBlank { "পলিসি #${result.policyNumber}" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = result.companyNameBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onCopySummary,
                    modifier = Modifier.testTag("policy_result_copy_button")
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "পলিসি তথ্য কপি করুন",
                        tint = FocusIndigo,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = FocusIndigo.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = "পলিসি: ${result.policyNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = FocusIndigo,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (result.policyStatus.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = FocusIncomeGreen.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = result.policyStatus,
                            style = MaterialTheme.typography.labelMedium,
                            color = FocusIncomeGreen,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (generalFields.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                FieldListSection(fields = generalFields)
            }

            if (result.hasPaymentInfo) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FocusIndigo.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("policy_payment_section")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.Payments,
                                contentDescription = null,
                                tint = FocusIndigo,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "পেমেন্ট ও জমার তথ্য",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusIndigo
                            )
                        }

                        if (result.paymentFields.isNotEmpty()) {
                            FieldListSection(fields = result.paymentFields)
                        }

                        result.paymentTables.forEachIndexed { tIdx, table ->
                            PaymentHistoryTableView(
                                tableIndex = tIdx,
                                table = table,
                                onViewReceipt = { rIdx -> onViewReceiptDetail(tIdx, rIdx) }
                            )
                        }
                    }
                }
            }

            // 3-column horizontal action bar matching 3x3 button format: "পলিসি", "পেমেন্ট", "আবারও অনুসন্ধান"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("policy_result_action_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onDownloadPolicyJpeg,
                    enabled = !isExportingPolicyJpeg,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("policy_download_jpeg_button")
                ) {
                    if (isExportingPolicyJpeg) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = "পলিসি ডাউনলোড",
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "পলিসি",
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (result.hasPaymentInfo) {
                    OutlinedButton(
                        onClick = onDownloadPaymentJpeg,
                        enabled = !isExportingPaymentJpeg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FocusIncomeGreen),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("policy_download_payment_jpeg_button")
                    ) {
                        if (isExportingPaymentJpeg) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = FocusIncomeGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Download,
                                    contentDescription = "পেমেন্ট ডাউনলোড",
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "পেমেন্ট",
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onResearch,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FocusIndigo),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("policy_result_research_button")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "আবারও অনুসন্ধান",
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "আবারও অনুসন্ধান",
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (result.fetchedAtBdt.isNotBlank()) {
                Text(
                    text = "আইডিআরএ পোর্টাল থেকে সংগৃহীত • ${result.fetchedAtBdt}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FieldListSection(fields: List<PolicyDetailField>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.forEachIndexed { idx, field ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(0.45f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = field.value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.55f)
                )
            }
            if (idx < fields.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )
            }
        }
    }
}

@Composable
private fun PaymentHistoryTableView(
    tableIndex: Int,
    table: PolicyPaymentTable,
    onViewReceipt: (rowIndex: Int) -> Unit
) {
    val horizScroll = rememberScrollState()
    val hasViewColumn = remember(table) {
        table.headers.any { h ->
            val l = h.lowercase()
            l.contains("তথ্য পাস") || l.contains("ভিউ") || l.contains("view") || l.contains("action")
        } || table.rows.any { row -> row.any { IdraResultParser.isViewActionCell(it) } }
    }
    val hasAnyReceiptRows = remember(table, hasViewColumn) {
        hasViewColumn || table.receiptDetails.isNotEmpty()
    }
    val displayHeaders = remember(table.headers, hasViewColumn, hasAnyReceiptRows) {
        if (!hasViewColumn && hasAnyReceiptRows) table.headers + "তথ্য পাস" else table.headers
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (table.title.isNotBlank() && table.title != "পেমেন্ট ও জমার তথ্য") {
            Text(
                text = table.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(horizScroll)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .background(FocusIndigo.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                displayHeaders.forEach { h ->
                    Text(
                        text = h,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo,
                        modifier = Modifier.width(104.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            table.rows.forEachIndexed { idx, cells ->
                val receiptDetail = table.receiptDetails.firstOrNull { it.rowIndex == idx }
                Row(
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    table.headers.indices.forEach { cIdx ->
                        val cellText = cells.getOrElse(cIdx) { "-" }
                        val headerText = table.headers.getOrElse(cIdx) { "" }.lowercase()
                        val isActionCell = IdraResultParser.isViewActionCell(cellText) ||
                            headerText.contains("তথ্য পাস") || headerText.contains("action")
                        if (isActionCell) {
                            ReceiptViewActionButton(
                                hasDetails = receiptDetail?.hasDetails == true,
                                testTagName = "policy_receipt_view_${tableIndex}_$idx",
                                onClick = { onViewReceipt(idx) },
                                modifier = Modifier.width(104.dp)
                            )
                        } else {
                            Text(
                                text = cellText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.width(104.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!hasViewColumn && hasAnyReceiptRows) {
                        ReceiptViewActionButton(
                            hasDetails = receiptDetail?.hasDetails == true,
                            testTagName = "policy_receipt_view_${tableIndex}_$idx",
                            onClick = { onViewReceipt(idx) },
                            modifier = Modifier.width(104.dp)
                        )
                    }
                }
                if (idx < table.rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
    }
}

@Composable
private fun ReceiptViewActionButton(
    hasDetails: Boolean,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (hasDetails) FocusIncomeGreen.copy(alpha = 0.14f) else FocusIndigo.copy(alpha = 0.14f),
            border = BorderStroke(
                1.dp,
                if (hasDetails) FocusIncomeGreen.copy(alpha = 0.45f) else FocusIndigo.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .clickable(onClick = onClick)
                .testTag(testTagName)
        ) {
            Text(
                text = "ভিউ",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (hasDetails) FocusIncomeGreen else FocusIndigo,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
