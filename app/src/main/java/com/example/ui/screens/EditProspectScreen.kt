package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PhoneRegistryEntry
import com.example.data.model.Prospect
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.policy.DobInputHelper
import com.example.domain.school.GuardianCatalog
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.NOMINEE_RELATION_OPTIONS
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIndigo
import com.example.ui.viewmodel.FocusViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditProspectScreen(
    prospect: Prospect?,
    onCheckDuplicatePhone: suspend (String) -> PhoneRegistryEntry?,
    onSaveEdits: (
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String
    ) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    if (prospect == null) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("প্রস্পেক্ট তথ্য সম্পাদনা") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                        }
                    }
                )
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("তথ্য লোড হচ্ছে...")
            }
        }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var nameField1 by remember(prospect.id) { mutableStateOf(prospect.namePrimary) }
    var nameField2 by remember(prospect.id) { mutableStateOf(prospect.nameSecondary) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val initialPhones = remember(prospect.id) {
        (prospect.phones.ifEmpty { prospect.normalizedPhones }).ifEmpty { listOf("") }
    }
    val phoneInputs = remember(prospect.id) {
        mutableStateListOf<String>().apply { addAll(initialPhones) }
    }
    var duplicateEntry by remember { mutableStateOf<PhoneRegistryEntry?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val occupations = listOf("চাকরী", "ব্যাবসা", "গৃহিণী", "হস্তশিল্প", "কৃষিকাজ", "উদ্যোক্তা", "অন্যান্য")
    var occupation by remember(prospect.id) { mutableStateOf(prospect.occupation) }
    var occupationExpanded by remember { mutableStateOf(false) }
    var occupationDetail by remember(prospect.id) { mutableStateOf(prospect.occupationDetail) }

    val statusOptions = listOf(
        "LEAD" to "লিড",
        "PLAN_SHOWN" to "প্ল্যান শো",
        "PROPOSAL_COMPLETE" to "প্রপোজাল কমপ্লিট",
        "CUSTOMER" to "কাস্টমার",
        "TEAM_MEMBER" to "টিম মেম্বার"
    )
    var status by remember(prospect.id) {
        mutableStateOf(prospect.status.ifBlank { "LEAD" })
    }
    var statusExpanded by remember { mutableStateOf(false) }

    // All 10 Proposal / Policy / Nominee fields
    var policyNumber by remember(prospect.id) { mutableStateOf(prospect.policyNumber) }
    var policyHolderName by remember(prospect.id) { mutableStateOf(prospect.policyHolderName) }
    var policyName by remember(prospect.id) { mutableStateOf(prospect.policyName) }
    var policyNameExpanded by remember { mutableStateOf(false) }
    var policyPremiumInput by remember(prospect.id) {
        mutableStateOf(
            if (prospect.policyPremium > 0.0) {
                BangladeshTime.formatBdInputDigits(prospect.policyPremium.toLong().toString())
            } else ""
        )
    }
    val premiumModes = listOf("বার্ষিক", "ষাণ্মাসিক", "ত্রৈমাসিক", "মাসিক", "এককালীন")
    var premiumMode by remember(prospect.id) {
        mutableStateOf(prospect.premiumMode)
    }
    var policyTermInput by remember(prospect.id) {
        mutableStateOf(
            if (prospect.policyTermYears > 0) {
                BangladeshTime.toBengaliDigits(prospect.policyTermYears.toString())
            } else ""
        )
    }
    var policyHolderDobInput by remember(prospect.id) {
        mutableStateOf(DobInputHelper.formatIsoToDobInput(prospect.policyHolderDobBdt, useBengaliDigits = true))
    }
    var nomineeName by remember(prospect.id) { mutableStateOf(prospect.nomineeName) }
    var nomineeRelation by remember(prospect.id) { mutableStateOf(prospect.nomineeRelation) }
    var nomineeDobInput by remember(prospect.id) {
        mutableStateOf(DobInputHelper.formatIsoToDobInput(prospect.nomineeDobBdt, useBengaliDigits = true))
    }
    var dobError by remember { mutableStateOf<String?>(null) }

    val hasAnyPolicyData = remember(prospect) {
        prospect.policyNumber.isNotBlank() ||
            prospect.policyHolderName.isNotBlank() ||
            prospect.policyName.isNotBlank() ||
            prospect.policyPremium > 0.0 ||
            prospect.premiumMode.isNotBlank() ||
            prospect.policyTermYears > 0 ||
            prospect.policyHolderDobBdt.isNotBlank() ||
            prospect.nomineeName.isNotBlank() ||
            prospect.nomineeRelation.isNotBlank() ||
            prospect.nomineeDobBdt.isNotBlank()
    }

    var ageText by remember(prospect.id) {
        mutableStateOf(if (prospect.age > 0) BangladeshTime.toBengaliDigits(prospect.age.toString()) else "")
    }
    var agePopupMessage by remember { mutableStateOf<String?>(null) }
    var ageFieldHadFocus by remember { mutableStateOf(false) }

    var followUpDateIso by remember(prospect.id) { mutableStateOf(prospect.followUpDateBdt) }

    val reminderOptions = listOf(
        3 to "৩ দিন",
        7 to "৭ দিন",
        15 to "১৫ দিন",
        30 to "১ মাস",
        90 to "৩ মাস",
        180 to "৬ মাস"
    )
    var reminderDays by remember(prospect.id) {
        mutableIntStateOf(prospect.reminderIntervalDays.toInt().takeIf { it > 0 } ?: 3)
    }

    var address by remember(prospect.id) { mutableStateOf(prospect.address) }

    val visitTypes = listOf("সরাসরি", "অপরিচিত", "মোবাইলে", "পূর্ব পরিচিত", "অন্যান্য")
    var visitType by remember(prospect.id) { mutableStateOf(prospect.visitType) }
    var visitTypeOther by remember(prospect.id) { mutableStateOf(prospect.visitTypeOther) }

    val visitAreas = listOf("গ্রাম/ মহল্লা", "থানা/জেলা শহর", "অভিজাত এলাকা", "বানিজ্যিক এলাকা", "অফিস পাড়া", "দোকান/রাস্তা")
    var visitArea by remember(prospect.id) { mutableStateOf(prospect.visitArea) }

    var meetingPlace by remember(prospect.id) { mutableStateOf(prospect.meetingPlace) }
    var lastComment by remember(prospect.id) { mutableStateOf(prospect.lastComment) }

    fun evaluateAgePopup(rawAge: String, onFocusLost: Boolean) {
        val clean = BangladeshTime.toEnglishDigits(rawAge).filter { it.isDigit() }
        if (clean.isEmpty()) return
        val firstDigit = clean.first().digitToInt()
        if (clean.length == 1) {
            when {
                firstDigit == 0 -> agePopupMessage = "এই প্রস্পেক্ট এর বয়স কম (১৮ বছরের কম), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
                firstDigit >= 6 -> agePopupMessage = "এই প্রস্পেক্ট এর বয়স বেশি (৫৫ বছরের বেশি), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
                onFocusLost && firstDigit in 1..5 -> {
                    agePopupMessage = "এই প্রস্পেক্ট এর বয়স কম (১৮ বছরের কম), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
                }
            }
        } else {
            val ageVal = clean.toIntOrNull() ?: return
            if (ageVal < 18) {
                agePopupMessage = "এই প্রস্পেক্ট এর বয়স কম (${BangladeshTime.toBengaliDigits(ageVal.toString())} বছর), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
            } else if (ageVal > 55) {
                agePopupMessage = "এই প্রস্পেক্ট এর বয়স বেশি (${BangladeshTime.toBengaliDigits(ageVal.toString())} বছর), তাই ওনার জন্য পলিসি করা সম্ভব নয়।"
            }
        }
    }

    @Composable
    fun Modifier.bringIntoViewOnFocus(): Modifier {
        val requester = remember { BringIntoViewRequester() }
        return this
            .bringIntoViewRequester(requester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    scope.launch { requester.bringIntoView() }
                }
            }
    }

    duplicateEntry?.let { dup ->
        AlertDialog(
            onDismissRequest = { duplicateEntry = null },
            title = { Text("প্রস্পেক্ট আগে থেকেই বিদ্যমান") },
            text = {
                Text(
                    "এই মোবাইল নাম্বার আগে থেকে ${dup.ownerName} ব্যবহার করছেন।\n" +
                        "যুক্ত করার তারিখ: ${BangladeshTime.formatDisplayDate(dup.createdDateBdt)}\n" +
                        "স্ট্যাটাস: ${FocusViewModel.statusLabelBn(dup.status)}"
                )
            },
            confirmButton = {
                Button(onClick = { duplicateEntry = null }) { Text("ঠিক আছে") }
            }
        )
    }

    agePopupMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { agePopupMessage = null },
            title = { Text("বয়স সতর্কতা") },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = { agePopupMessage = null }) { Text("বুঝেছি") }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("প্রস্পেক্ট তথ্য সম্পাদনা") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .verticalScroll(scrollState)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1: Identity & Contact Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusOutlinedTextField(
                            value = nameField1,
                            onValueChange = { input ->
                                val s2 = BdPhoneUtils.detectScript(nameField2)
                                val sIn = BdPhoneUtils.detectScript(input)
                                if (s2 == BdPhoneUtils.ScriptType.BENGALI && sIn == BdPhoneUtils.ScriptType.BENGALI) {
                                    nameError = "দ্বিতীয় ঘরে বাংলা থাকলে প্রথম ঘরে ইংরেজি লিখুন"
                                } else if (s2 == BdPhoneUtils.ScriptType.ENGLISH && sIn == BdPhoneUtils.ScriptType.ENGLISH) {
                                    nameError = "দ্বিতীয় ঘরে ইংরেজি থাকলে প্রথম ঘরে বাংলা লিখুন"
                                } else {
                                    nameError = null
                                    nameField1 = input
                                }
                            },
                            label = { Text("নাম") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .testTag("edit_name_1")
                        )
                        FocusOutlinedTextField(
                            value = nameField2,
                            onValueChange = { input ->
                                val s1 = BdPhoneUtils.detectScript(nameField1)
                                val sIn = BdPhoneUtils.detectScript(input)
                                if (s1 == BdPhoneUtils.ScriptType.BENGALI && sIn == BdPhoneUtils.ScriptType.BENGALI) {
                                    nameError = "প্রথম ঘরে বাংলা থাকায় এখানে অবশ্যই ইংরেজি লিখতে হবে"
                                } else if (s1 == BdPhoneUtils.ScriptType.ENGLISH && sIn == BdPhoneUtils.ScriptType.ENGLISH) {
                                    nameError = "প্রথম ঘরে ইংরেজি থাকায় এখানে অবশ্যই বাংলা লিখতে হবে"
                                } else {
                                    nameError = null
                                    nameField2 = input
                                }
                            },
                            label = { Text("নাম (অন্য ভাষা)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .testTag("edit_name_2")
                        )
                    }
                    if (nameError != null) {
                        Text(nameError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    // Mobile Numbers (Edit / Add / Remove)
                    phoneInputs.forEachIndexed { idx, value ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FocusOutlinedTextField(
                                value = value,
                                onValueChange = { raw ->
                                    val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() || it == '+' }
                                    phoneInputs[idx] = clean
                                    phoneError = null
                                },
                                label = {
                                    Text(
                                        if (idx == 0) "মোবাইল নাম্বার"
                                        else "মোবাইল নাম্বার ${BangladeshTime.toBengaliDigits((idx + 1).toString())}"
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_phone_$idx")
                            )
                            if (phoneInputs.size > 1) {
                                IconButton(
                                    onClick = { phoneInputs.removeAt(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "নাম্বার মুছুন", tint = FocusDangerRed)
                                }
                            }
                        }
                    }
                    if (phoneInputs.size < 5) {
                        OutlinedButton(
                            onClick = { phoneInputs.add("") },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("আরেকটি নাম্বার যুক্ত করুন")
                        }
                    }
                    if (phoneError != null) {
                        Text(phoneError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    // Occupation & Status Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusOutlinedDropdownField(
                            label = "পেশা",
                            value = occupation,
                            options = occupations,
                            onOptionSelected = { item ->
                                occupation = item
                                if (item !in listOf("চাকরী", "ব্যাবসা", "অন্যান্য")) {
                                    occupationDetail = ""
                                }
                            },
                            fieldTestTag = "edit_occupation_dropdown",
                            modifier = Modifier.weight(1f)
                        )

                        FocusOutlinedDropdownField(
                            label = "স্ট্যাটাস",
                            value = statusOptions.firstOrNull { it.first == status }?.second ?: "লিড",
                            options = statusOptions.map { it.second },
                            onOptionSelected = { label ->
                                status = statusOptions.firstOrNull { it.second == label }?.first ?: "LEAD"
                            },
                            fieldTestTag = "edit_status_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Conditional Occupation Detail
                    if (occupation in listOf("চাকরী", "ব্যাবসা", "অন্যান্য") || occupationDetail.isNotBlank()) {
                        val detailLabel = when (occupation) {
                            "চাকরী" -> "প্রতিষ্ঠান ও পদবী"
                            "ব্যাবসা" -> "ব্যবসার ধরন ও নাম"
                            else -> "পেশার বিবরণ"
                        }
                        FocusOutlinedTextField(
                            value = occupationDetail,
                            onValueChange = { occupationDetail = it },
                            label = { Text(detailLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("edit_occupation_detail_input")
                        )
                    }
                }
            }

            // Section 2: Editable 10 Policy & Nominee Fields Card
            if (status in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER") || hasAnyPolicyData) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "পলিসি ও নমিনির তথ্য",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusOutlinedTextField(
                                value = policyNumber,
                                onValueChange = { incoming ->
                                    policyNumber = incoming.filter { it in '0'..'9' || it in '০'..'৯' }
                                },
                                label = { Text("পলিসি নাম্বার") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_number_input")
                            )
                            FocusOutlinedTextField(
                                value = policyHolderName,
                                onValueChange = { policyHolderName = it },
                                label = { Text("পলিসি হোল্ডার নাম") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_holder_name_input")
                            )
                        }

                        ExposedDropdownMenuBox(
                            expanded = policyNameExpanded,
                            onExpandedChange = { policyNameExpanded = !policyNameExpanded }
                        ) {
                            FocusOutlinedTextField(
                                value = policyName,
                                onValueChange = { policyName = it },
                                label = { Text("পলিসির নাম") },
                                singleLine = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = policyNameExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_name_input")
                            )
                            ExposedDropdownMenu(
                                expanded = policyNameExpanded,
                                onDismissRequest = { policyNameExpanded = false }
                            ) {
                                GuardianCatalog.guardianPlans.forEach { plan ->
                                    DropdownMenuItem(
                                        text = { Text(plan.nameBn, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = {
                                            policyName = plan.planNumber
                                            policyNameExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusOutlinedTextField(
                                value = policyPremiumInput,
                                onValueChange = { raw ->
                                    val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                                    policyPremiumInput = BangladeshTime.formatBdInputDigits(clean)
                                },
                                label = { Text("প্রিমিয়াম") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_premium_input")
                            )
                            FocusOutlinedDropdownField(
                                label = "প্রিমিয়ামের ধরণ",
                                value = premiumMode,
                                options = premiumModes,
                                onOptionSelected = { premiumMode = it },
                                fieldTestTag = "edit_premium_mode_dropdown",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FocusOutlinedTextField(
                                value = policyTermInput,
                                onValueChange = { raw ->
                                    val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(2)
                                    policyTermInput = BangladeshTime.toBengaliDigits(clean)
                                },
                                label = { Text("মেয়াদ") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_policy_term_input")
                            )
                            FocusOutlinedTextField(
                                value = policyHolderDobInput,
                                onValueChange = { incoming ->
                                    policyHolderDobInput = DobInputHelper.formatDobTypingInput(policyHolderDobInput, incoming)
                                    dobError = null
                                },
                                label = { Text("হোল্ডারের জন্ম তারিখ") },
                                placeholder = { Text("দিন/মাস/সাল") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                isError = policyHolderDobInput.length >= 10 &&
                                    DobInputHelper.parseDobInputToIso(policyHolderDobInput) == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_holder_dob_input")
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusOutlinedTextField(
                                value = nomineeName,
                                onValueChange = { nomineeName = it },
                                label = { Text("নমিনির নাম") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .bringIntoViewOnFocus()
                                    .testTag("edit_nominee_name_input")
                            )
                            FocusOutlinedDropdownField(
                                label = "নমিনির সাথে সম্পর্ক",
                                value = nomineeRelation,
                                options = NOMINEE_RELATION_OPTIONS,
                                onOptionSelected = { nomineeRelation = it },
                                fieldTestTag = "edit_nominee_relation_input",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        FocusOutlinedTextField(
                            value = nomineeDobInput,
                            onValueChange = { incoming ->
                                nomineeDobInput = DobInputHelper.formatDobTypingInput(nomineeDobInput, incoming)
                                dobError = null
                            },
                            label = { Text("নমিনির জন্ম তারিখ") },
                            placeholder = { Text("দিন/মাস/সাল") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = nomineeDobInput.length >= 10 &&
                                DobInputHelper.parseDobInputToIso(nomineeDobInput) == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("edit_nominee_dob_input")
                        )
                        if (dobError != null) {
                            Text(dobError!!, color = FocusDangerRed, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Section 3: Follow-up & Meeting Details Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "সাক্ষাৎ ও ফলোআপ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Age & Follow-Up Date Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusOutlinedTextField(
                            value = ageText,
                            onValueChange = { raw ->
                                val asciiDigits = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(3)
                                ageText = BangladeshTime.toBengaliDigits(asciiDigits)
                                evaluateAgePopup(asciiDigits, onFocusLost = false)
                            },
                            label = { Text("বয়স") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .bringIntoViewOnFocus()
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        ageFieldHadFocus = true
                                    } else if (ageFieldHadFocus) {
                                        ageFieldHadFocus = false
                                        evaluateAgePopup(ageText, onFocusLost = true)
                                    }
                                }
                                .testTag("edit_age_input")
                        )

                        FocusOutlinedDatePickerField(
                            label = "ফলোআপ তারিখ",
                            isoDate = followUpDateIso,
                            onClick = {
                                val today = BangladeshTime.todayDate()
                                val initial = BangladeshTime.parseIsoDate(followUpDateIso) ?: today.plusDays(1)
                                val dialog = DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        followUpDateIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                    },
                                    initial.year,
                                    initial.monthValue - 1,
                                    initial.dayOfMonth
                                )
                                dialog.datePicker.minDate = BangladeshTime.nowEpochMs()
                                dialog.show()
                            },
                            onClear = { followUpDateIso = "" },
                            fieldTestTag = "edit_followup_date_button",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Reminder Interval Dropdown
                    FocusOutlinedDropdownField(
                        label = "রিমাইন্ডার",
                        value = reminderOptions.firstOrNull { it.first == reminderDays }?.second ?: "৩ দিন",
                        options = reminderOptions.map { it.second },
                        onOptionSelected = { label ->
                            reminderDays = reminderOptions.firstOrNull { it.second == label }?.first ?: 3
                        },
                        fieldTestTag = "edit_reminder_dropdown",
                        modifier = Modifier.fillMaxWidth()
                    )

                    FocusOutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("ঠিকানা") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("edit_address_input")
                    )

                    // Visit Type & Visit Area Side-by-Side
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusOutlinedDropdownField(
                            label = "পরিদর্শনের ধরন",
                            value = visitType,
                            options = visitTypes,
                            onOptionSelected = { item ->
                                visitType = item
                                if (item != "অন্যান্য") visitTypeOther = ""
                            },
                            fieldTestTag = "edit_visit_type_dropdown",
                            modifier = Modifier.weight(1f)
                        )

                        FocusOutlinedDropdownField(
                            label = "পরিদর্শনের এলাকা",
                            value = visitArea,
                            options = visitAreas,
                            onOptionSelected = { visitArea = it },
                            fieldTestTag = "edit_visit_area_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (visitType == "অন্যান্য" || visitTypeOther.isNotBlank()) {
                        FocusOutlinedTextField(
                            value = visitTypeOther,
                            onValueChange = { visitTypeOther = it },
                            label = { Text("অন্যান্য পরিদর্শনের বিবরণ") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                        )
                    }

                    FocusOutlinedTextField(
                        value = meetingPlace,
                        onValueChange = { meetingPlace = it },
                        label = { Text("সাক্ষাতের স্থান") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("edit_meeting_place_input")
                    )

                    FocusOutlinedTextField(
                        value = lastComment,
                        onValueChange = { lastComment = it },
                        label = { Text("সর্বশেষ মন্তব্য") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("edit_comment_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    val dualError = BdPhoneUtils.validateDualNames(nameField1, nameField2)
                    if (dualError != null) {
                        nameError = dualError
                        return@Button
                    }
                    val parsedHolderDob = if (policyHolderDobInput.isBlank()) "" else {
                        DobInputHelper.parseDobInputToIso(policyHolderDobInput) ?: run {
                            dobError = "পলিসি হোল্ডারের সঠিক জন্ম তারিখ লিখুন (যেমন: ১৬/১০/১৯৯৬)"
                            return@Button
                        }
                    }
                    val parsedNomineeDob = if (nomineeDobInput.isBlank()) "" else {
                        DobInputHelper.parseDobInputToIso(nomineeDobInput) ?: run {
                            dobError = "নমিনির সঠিক জন্ম তারিখ লিখুন (যেমন: ১৬/১০/১৯৯৬)"
                            return@Button
                        }
                    }
                    dobError = null
                    val validPhones = phoneInputs.map { it.trim() }.filter { it.isNotBlank() }
                    val normPhones = validPhones.map { BdPhoneUtils.normalize(it) }.distinct()
                    if (validPhones.isEmpty() || normPhones.any { !BdPhoneUtils.isValidBdMobile(it) }) {
                        phoneError = "কমপক্ষে একটি সঠিক ১১ সংখ্যার মোবাইল নাম্বার (০১XXX-XXXXXX) লিখুন"
                        return@Button
                    }

                    val prem = BangladeshTime.toEnglishDigits(policyPremiumInput).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                    val term = BangladeshTime.toEnglishDigits(policyTermInput).filter { it.isDigit() }.toIntOrNull() ?: 0

                    val primaryName = nameField1.trim().ifBlank { nameField2.trim() }
                    val secondaryName = if (nameField1.isNotBlank() && nameField2.isNotBlank()) nameField2.trim() else ""
                    val ageNum = BangladeshTime.toEnglishDigits(ageText).toIntOrNull() ?: 0
                    val existingNormSet = prospect.normalizedPhones.toSet()

                    scope.launch {
                        for (norm in normPhones) {
                            if (norm !in existingNormSet) {
                                val dup = onCheckDuplicatePhone(norm)
                                if (dup != null && dup.prospectId != prospect.id) {
                                    duplicateEntry = dup
                                    return@launch
                                }
                            }
                        }
                        onSaveEdits(
                            prospect,
                            primaryName,
                            secondaryName,
                            validPhones,
                            normPhones,
                            occupation,
                            occupationDetail,
                            status,
                            ageNum,
                            followUpDateIso,
                            reminderDays,
                            address,
                            visitType,
                            visitTypeOther,
                            visitArea,
                            meetingPlace,
                            lastComment,
                            policyNumber.trim(),
                            policyHolderName.trim(),
                            policyName.trim(),
                            prem,
                            premiumMode,
                            term,
                            parsedHolderDob,
                            nomineeName.trim(),
                            nomineeRelation.trim(),
                            parsedNomineeDob
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("edit_prospect_save_button")
            ) {
                Text("পরিবর্তন সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
