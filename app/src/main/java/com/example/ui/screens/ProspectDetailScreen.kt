package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.policy.DobInputHelper
import com.example.domain.school.GuardianCatalog
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.NOMINEE_RELATION_OPTIONS
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusStatusCustomer
import com.example.ui.theme.FocusStatusLead
import com.example.ui.theme.FocusStatusTeamMember
import com.example.ui.theme.FocusWarningAmber
import com.example.ui.viewmodel.FocusViewModel
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProspectDetailScreen(
    prospect: Prospect?,
    historyEvents: List<ProspectHistoryEvent>,
    onBack: () -> Unit,
    onCallRequested: (Prospect) -> Unit,
    onEditProspect: (Prospect) -> Unit,
    onUpdateStatusPipeline: (Prospect, String) -> Unit,
    onCompleteProposalWithDetails: (
        prospect: Prospect,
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
    onUpdateCoalescedFollowUp: (Prospect, String) -> Unit,
    onUpdateCoalescedReminder: (Prospect, Int, String) -> Unit,
    onAddComment: (Prospect, String) -> Unit,
    canDelete: Boolean = true,
    onDeleteProspect: (Prospect) -> Unit = {},
    onDeleteProspectWithChoice: ((Prospect, Boolean) -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showAddCommentDialog by remember { mutableStateOf(false) }
    var showProposalCompleteDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var pendingDeleteProspect by remember { mutableStateOf<Prospect?>(null) }

    val deleteContactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val target = pendingDeleteProspect
        pendingDeleteProspect = null
        if (target != null) {
            val allGranted = results.values.all { it }
            val callback = onDeleteProspectWithChoice
            if (callback != null) {
                callback(target, allGranted)
            } else {
                onDeleteProspect(target)
            }
        }
    }

    if (prospect == null) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("প্রস্পেক্ট বিস্তারিত") },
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

    val reminderOptions = listOf(
        3 to "৩ দিন",
        7 to "৭ দিন",
        15 to "১৫ দিন",
        30 to "১ মাস",
        90 to "৩ মাস",
        180 to "৬ মাস"
    )
    val currentReminderLabel = reminderOptions.firstOrNull { it.first == prospect.reminderIntervalDays.toInt() }?.second ?: "৩ দিন"

    val statusColor = detailStatusColor(prospect.status)
    val nextStage = nextPipelineStatus(prospect.status)

    // 10-Field Proposal Complete Popup Dialog (shown ONLY when advancing to PROPOSAL_COMPLETE)
    if (showProposalCompleteDialog) {
        ProposalCompleteDialog(
            prospect = prospect,
            onConfirm = { policyNo, holderName, policyName, premium, mode, term, holderDob, nomName, nomRel, nomDob ->
                showProposalCompleteDialog = false
                onCompleteProposalWithDetails(
                    prospect,
                    policyNo,
                    holderName,
                    policyName,
                    premium,
                    mode,
                    term,
                    holderDob,
                    nomName,
                    nomRel,
                    nomDob
                )
            },
            onDismiss = { showProposalCompleteDialog = false }
        )
    }

    if (showAddCommentDialog) {
        var newComment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCommentDialog = false },
            title = { Text("নতুন মন্তব্য যুক্ত করুন") },
            text = {
                FocusOutlinedTextField(
                    value = newComment,
                    onValueChange = { newComment = it },
                    label = { Text("মন্তব্য লিখুন") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newComment.isNotBlank()) {
                        onAddComment(prospect, newComment)
                        showAddCommentDialog = false
                    }
                }) { Text("যুক্ত করুন") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCommentDialog = false }) { Text("বাতিল") }
            }
        )
    }

    if (showDeleteConfirmDialog) {
        var deleteContactsToo by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("প্রস্পেক্ট মুছে ফেলবেন?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "আপনি কি \"${prospect.namePrimary}\" কে শুধু প্রস্পেক্ট তালিকা থেকে ডিলেট করতে চান, নাকি ফোনের কন্টাক্ট লিস্ট থেকেও ডিলেট করতে চান?"
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (!deleteContactsToo) FocusIndigo.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (!deleteContactsToo) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteContactsToo = false }
                            .testTag("detail_delete_only_prospect_option")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = !deleteContactsToo,
                                onClick = { deleteContactsToo = false }
                            )
                            Text(
                                text = "শুধু প্রস্পেক্ট ডিলেট করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (!deleteContactsToo) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (deleteContactsToo) FocusDangerRed.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (deleteContactsToo) FocusDangerRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteContactsToo = true }
                            .testTag("detail_delete_with_contact_option")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = deleteContactsToo,
                                onClick = { deleteContactsToo = true }
                            )
                            Text(
                                text = "প্রস্পেক্ট ও কন্টাক্ট লিস্ট থেকেও ডিলেট করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (deleteContactsToo) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        val choiceCallback = onDeleteProspectWithChoice
                        if (deleteContactsToo && !PhoneContactsSyncManager.hasContactsPermission(context)) {
                            pendingDeleteProspect = prospect
                            deleteContactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
                        } else if (choiceCallback != null) {
                            choiceCallback(prospect, deleteContactsToo)
                        } else {
                            onDeleteProspect(prospect)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("detail_delete_confirm_button")
                ) {
                    Text("ডিলেট করুন", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier.testTag("detail_delete_cancel_button")
                ) {
                    Text("বাতিল")
                }
            },
            modifier = Modifier.testTag("detail_delete_confirm_dialog")
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("প্রস্পেক্ট বিস্তারিত") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    if (canDelete) {
                        IconButton(
                            onClick = { showDeleteConfirmDialog = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "প্রস্পেক্ট ডিলেট করুন",
                                tint = FocusDangerRed
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = { onEditProspect(prospect) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("detail_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "তথ্য সম্পাদনা করুন",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("এডিট", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Identity + Next-Status Action Button
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prospect.namePrimary,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (prospect.nameSecondary.isNotBlank()) {
                                Text(
                                    text = prospect.nameSecondary.trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("detail_current_status_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = FocusViewModel.statusLabelBn(prospect.status),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                        }
                    }

                    // Next-Status Step Button (LEAD -> PLAN_SHOWN -> PROPOSAL_COMPLETE -> CUSTOMER -> TEAM_MEMBER) + Occupation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (nextStage != null) {
                            val (nextCode, nextLabel) = nextStage
                            val nextBtnColor = detailStatusColor(nextCode)
                            Button(
                                onClick = {
                                    if (nextCode == "PROPOSAL_COMPLETE") {
                                        showProposalCompleteDialog = true
                                    } else {
                                        onUpdateStatusPipeline(prospect, nextCode)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = nextBtnColor),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("detail_next_status_button")
                            ) {
                                Text(
                                    text = nextLabel,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "পরবর্তী ধাপ: $nextLabel",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FocusStatusTeamMember.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, FocusStatusTeamMember.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("detail_pipeline_completed_badge")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = FocusStatusTeamMember,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "টিম মেম্বার সম্পন্ন",
                                        color = FocusStatusTeamMember,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (prospect.occupation.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusIndigo.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.25f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Work,
                                            contentDescription = null,
                                            tint = FocusIndigo,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "পেশা",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FocusIndigo,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = prospect.occupation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (prospect.occupationDetail.isNotBlank()) {
                                        Text(
                                            text = prospect.occupationDetail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Follow-Up Date + Reminder Interval Dropdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FocusOutlinedDatePickerField(
                            label = "ফলোআপ তারিখ",
                            isoDate = prospect.followUpDateBdt,
                            onClick = {
                                val today = BangladeshTime.todayDate()
                                val init = BangladeshTime.parseIsoDate(prospect.followUpDateBdt) ?: today.plusDays(1)
                                val dialog = DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        val newIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                        if (newIso != prospect.followUpDateBdt) {
                                            onUpdateCoalescedFollowUp(prospect, newIso)
                                        }
                                    },
                                    init.year,
                                    init.monthValue - 1,
                                    init.dayOfMonth
                                )
                                dialog.datePicker.minDate = BangladeshTime.nowEpochMs()
                                dialog.show()
                            },
                            modifier = Modifier.weight(1f),
                            fieldTestTag = "detail_followup_date_picker"
                        )

                        FocusOutlinedDropdownField(
                            label = "রিমাইন্ডার",
                            value = currentReminderLabel,
                            options = reminderOptions.map { it.second },
                            onOptionSelected = { label ->
                                val selectedDays = reminderOptions.firstOrNull { it.second == label }?.first
                                if (selectedDays != null && selectedDays != prospect.reminderIntervalDays.toInt()) {
                                    onUpdateCoalescedReminder(prospect, selectedDays, label)
                                }
                            },
                            fieldTestTag = "detail_reminder_dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Phone Numbers
                    val phones = prospect.phones.ifEmpty { prospect.normalizedPhones }
                    if (phones.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("মোবাইল নাম্বার", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            phones.forEach { phone ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = BdPhoneUtils.formatDisplay(phone, displayBengali = true),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    OutlinedButton(onClick = { onCallRequested(prospect) }) {
                                        Icon(Icons.Filled.Call, contentDescription = null, tint = FocusIncomeGreen, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("কল করুন", color = FocusIncomeGreen)
                                    }
                                }
                            }
                        }
                    }

                    // Highlighted Last Comment if present
                    if (prospect.lastComment.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FocusWarningAmber.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, FocusWarningAmber.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Comment,
                                    contentDescription = "সর্বশেষ মন্তব্য",
                                    tint = FocusWarningAmber,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "সর্বশেষ মন্তব্য",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusWarningAmber
                                    )
                                    Text(
                                        text = prospect.lastComment.trim(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Additional Entered Details (General + All 10 Proposal/Policy/Nominee Fields)
            val infoRows = buildList {
                if (prospect.age > 0) add("বয়স" to "${BangladeshTime.toBengaliDigits(prospect.age.toString())} বছর")
                if (prospect.address.isNotBlank()) add("ঠিকানা" to prospect.address)
                if (prospect.visitType.isNotBlank()) {
                    val vt = if (prospect.visitType == "অন্যান্য" && prospect.visitTypeOther.isNotBlank()) {
                        "অন্যান্য (${prospect.visitTypeOther})"
                    } else prospect.visitType
                    add("পরিদর্শনের ধরন" to vt)
                }
                if (prospect.visitArea.isNotBlank()) add("পরিদর্শনের এলাকা" to prospect.visitArea)
                if (prospect.meetingPlace.isNotBlank()) add("সাক্ষাতের স্থান" to prospect.meetingPlace)

                // Policy & Nominee Details
                if (prospect.policyNumber.isNotBlank()) add("পলিসি নাম্বার" to prospect.policyNumber)
                if (prospect.policyHolderName.isNotBlank()) add("পলিসি হোল্ডার নাম" to prospect.policyHolderName)
                if (prospect.policyName.isNotBlank()) add("পলিসির নাম" to prospect.policyName)
                if (prospect.policyPremium > 0.0) add("প্রিমিয়ামের পরিমাণ" to BangladeshTime.formatBdCurrency(prospect.policyPremium))
                if (prospect.premiumMode.isNotBlank()) add("প্রিমিয়ামের ধরণ" to prospect.premiumMode)
                if (prospect.policyTermYears > 0) add("পলিসি মেয়াদ" to "${BangladeshTime.toBengaliDigits(prospect.policyTermYears.toString())} বছর")
                if (prospect.policyHolderDobBdt.isNotBlank()) add("পলিসি হোল্ডারের জন্ম তারিখ" to BangladeshTime.formatDisplayDate(prospect.policyHolderDobBdt))
                if (prospect.nomineeName.isNotBlank()) add("নমিনির নাম" to prospect.nomineeName)
                if (prospect.nomineeRelation.isNotBlank()) add("নমিনির সাথে সম্পর্ক" to prospect.nomineeRelation)
                if (prospect.nomineeDobBdt.isNotBlank()) add("নমিনির জন্ম তারিখ" to BangladeshTime.formatDisplayDate(prospect.nomineeDobBdt))
                if (prospect.commissionEarned > 0.0) add("অর্জিত কমিশন" to BangladeshTime.formatBdCurrency(prospect.commissionEarned))

                if (prospect.lastCallAtBdt.isNotBlank()) add("সর্বশেষ কল" to prospect.lastCallAtBdt)
            }

            if (infoRows.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("বিস্তারিত তথ্য", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        infoRows.forEachIndexed { idx, (label, value) ->
                            Column {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                            if (idx < infoRows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }
                }
            }

            // History Section with '+' Icon to Add Comment
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ইতিহাস", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(
                            onClick = { showAddCommentDialog = true },
                            modifier = Modifier.testTag("detail_add_history_comment")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "নতুন মন্তব্য যুক্ত করুন", tint = FocusIndigo)
                        }
                    }

                    if (historyEvents.isEmpty()) {
                        Text(
                            text = "কোনো ইতিহাস পাওয়া যায়নি।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        historyEvents.forEach { ev ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(ev.description, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${ev.actorName} • ${ev.createdAtBdt}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposalCompleteDialog(
    prospect: Prospect,
    onConfirm: (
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
    onDismiss: () -> Unit
) {
    var policyNumber by remember(prospect.id) { mutableStateOf(prospect.policyNumber) }
    var policyHolderName by remember(prospect.id) {
        mutableStateOf(prospect.policyHolderName.ifBlank { prospect.namePrimary })
    }
    var policyName by remember(prospect.id) { mutableStateOf(prospect.policyName) }
    var planMenuExpanded by remember { mutableStateOf(false) }

    var premiumInput by remember(prospect.id) {
        mutableStateOf(
            if (prospect.policyPremium > 0.0) {
                BangladeshTime.formatBdInputDigits(prospect.policyPremium.toLong().toString())
            } else ""
        )
    }

    val premiumModes = listOf("বার্ষিক", "ষাণ্মাসিক", "ত্রৈমাসিক", "মাসিক", "এককালীন")
    var premiumMode by remember(prospect.id) { mutableStateOf(prospect.premiumMode) }

    var termInput by remember(prospect.id) {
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 660.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "প্রপোজাল কমপ্লিট তথ্য",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "পলিসি তথ্য",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo
                    )

                    FocusOutlinedTextField(
                        value = policyNumber,
                        onValueChange = { incoming ->
                            policyNumber = incoming.filter { it in '0'..'9' || it in '০'..'৯' }
                        },
                        label = { Text("১. পলিসি নাম্বার") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_policy_number_input")
                    )

                    FocusOutlinedTextField(
                        value = policyHolderName,
                        onValueChange = { policyHolderName = it },
                        label = { Text("২. পলিসি হোল্ডার নাম") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_holder_name_input")
                    )

                    ExposedDropdownMenuBox(
                        expanded = planMenuExpanded,
                        onExpandedChange = { planMenuExpanded = !planMenuExpanded }
                    ) {
                        FocusOutlinedTextField(
                            value = policyName,
                            onValueChange = { policyName = it },
                            label = { Text("৩. পলিসির নাম") },
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planMenuExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryEditable)
                                .testTag("proposal_policy_name_input")
                        )
                        ExposedDropdownMenu(
                            expanded = planMenuExpanded,
                            onDismissRequest = { planMenuExpanded = false }
                        ) {
                            GuardianCatalog.guardianPlans.forEach { plan ->
                                DropdownMenuItem(
                                    text = { Text(plan.nameBn, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        policyName = plan.planNumber
                                        planMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    FocusOutlinedTextField(
                        value = premiumInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                            premiumInput = BangladeshTime.formatBdInputDigits(clean)
                        },
                        label = { Text("৪. প্রিমিয়ামের পরিমাণ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_premium_input")
                    )

                    FocusOutlinedDropdownField(
                        label = "৫. প্রিমিয়ামের ধরণ",
                        value = premiumMode,
                        options = premiumModes,
                        onOptionSelected = { premiumMode = it },
                        fieldTestTag = "proposal_premium_mode_dropdown",
                        modifier = Modifier.fillMaxWidth()
                    )

                    FocusOutlinedTextField(
                        value = termInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(2)
                            termInput = BangladeshTime.toBengaliDigits(clean)
                        },
                        label = { Text("৬. পলিসি মেয়াদ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_term_input")
                    )

                    FocusOutlinedTextField(
                        value = policyHolderDobInput,
                        onValueChange = { incoming ->
                            policyHolderDobInput = DobInputHelper.formatDobTypingInput(policyHolderDobInput, incoming)
                            dobError = null
                        },
                        label = { Text("৭. পলিসি হোল্ডারের জন্ম তারিখ") },
                        placeholder = { Text("দিন/মাস/সাল") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = policyHolderDobInput.length >= 10 &&
                            DobInputHelper.parseDobInputToIso(policyHolderDobInput) == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_holder_dob_input")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Text(
                        text = "নমিনির তথ্য",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo
                    )

                    FocusOutlinedTextField(
                        value = nomineeName,
                        onValueChange = { nomineeName = it },
                        label = { Text("৮. নমিনির নাম") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_nominee_name_input")
                    )

                    FocusOutlinedDropdownField(
                        label = "৯. নমিনির সাথে সম্পর্ক",
                        value = nomineeRelation,
                        options = NOMINEE_RELATION_OPTIONS,
                        onOptionSelected = { nomineeRelation = it },
                        fieldTestTag = "proposal_nominee_relation_input",
                        modifier = Modifier.fillMaxWidth()
                    )

                    FocusOutlinedTextField(
                        value = nomineeDobInput,
                        onValueChange = { incoming ->
                            nomineeDobInput = DobInputHelper.formatDobTypingInput(nomineeDobInput, incoming)
                            dobError = null
                        },
                        label = { Text("১০. নমিনির জন্ম তারিখ") },
                        placeholder = { Text("দিন/মাস/সাল") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = nomineeDobInput.length >= 10 &&
                            DobInputHelper.parseDobInputToIso(nomineeDobInput) == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proposal_nominee_dob_input")
                    )

                    if (dobError != null) {
                        Text(
                            text = dobError!!,
                            color = FocusDangerRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("বাতিল") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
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
                            val prem = BangladeshTime.toEnglishDigits(premiumInput).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
                            val term = BangladeshTime.toEnglishDigits(termInput).filter { it.isDigit() }.toIntOrNull() ?: 0
                            onConfirm(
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
                        },
                        modifier = Modifier.testTag("proposal_submit_button")
                    ) {
                        Text("সংরক্ষণ করুন")
                    }
                }
            }
        }
    }
}

fun nextPipelineStatus(currentStatus: String): Pair<String, String>? = when (currentStatus) {
    "LEAD", "" -> "PLAN_SHOWN" to "প্ল্যান শো"
    "PLAN_SHOWN" -> "PROPOSAL_COMPLETE" to "প্রপোজাল কমপ্লিট"
    "PROPOSAL_COMPLETE" -> "CUSTOMER" to "কাস্টমার"
    "CUSTOMER" -> "TEAM_MEMBER" to "টিম মেম্বার"
    else -> null
}

private fun detailStatusColor(status: String): Color = when (status) {
    "PLAN_SHOWN" -> FocusIndigo
    "PROPOSAL_COMPLETE" -> FocusOrange
    "CUSTOMER" -> FocusStatusCustomer
    "TEAM_MEMBER" -> FocusStatusTeamMember
    else -> FocusStatusLead
}
