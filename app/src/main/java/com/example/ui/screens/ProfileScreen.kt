package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.ChallengeConfig
import com.example.data.model.ChallengeStats
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.cbs.Designation
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.challenge.ChallengeLifecycleState
import com.example.domain.followup.FollowUpLogic
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import com.example.data.repository.UserAndTeamRepository
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.PhotoCropZoomDialog
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.placeSimPhoneCall
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusProspectYellow50
import com.example.ui.theme.FocusProspectYellowText
import com.example.ui.viewmodel.FocusViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(
    user: UserProfile?,
    ownProspects: List<Prospect>,
    activityLogs: List<ActivityLog>,
    uplineProfiles: List<UserProfile> = emptyList(),
    onActivateLeaderCode: (String) -> Unit,
    onAutoActivateLeaderCode: (String) -> Unit = onActivateLeaderCode,
    onUpdateProfile: (
        name: String,
        designation: String,
        phone: String,
        branch: String,
        memberIdNumber: String,
        about: String,
        photoUrl: String
    ) -> Unit,
    onLogActivity: (type: String, minutes: Long) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
    onSignOut: (() -> Unit)? = null,
    onBack: () -> Unit,
    teamProspects: List<Prospect> = emptyList(),
    teamActivityLogs: List<ActivityLog> = emptyList(),
    downlines: List<UserProfile> = emptyList(),
    onOpenChallenge: () -> Unit = {},
    appSettings: com.example.data.model.AppSettings? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var leaderCodeInput by remember { mutableStateOf("") }
    var lastAutoTriggeredCode by remember { mutableStateOf("") }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(leaderCodeInput, user?.isActive) {
        if (user == null || user.isActive) return@LaunchedEffect
        val cleanCode = leaderCodeInput.trim()
        if (cleanCode.length < 4) {
            lastAutoTriggeredCode = ""
            return@LaunchedEffect
        }
        if (cleanCode == UserAndTeamRepository.MASTER_ACTIVATION_CODE) {
            if (lastAutoTriggeredCode != cleanCode) {
                lastAutoTriggeredCode = cleanCode
                onActivateLeaderCode(cleanCode)
            }
        } else if (cleanCode.length >= 5 && cleanCode != lastAutoTriggeredCode) {
            val waitMs = if (UserAndTeamRepository.MASTER_ACTIVATION_CODE.startsWith(cleanCode)) 600L else 250L
            delay(waitMs)
            lastAutoTriggeredCode = cleanCode
            onAutoActivateLeaderCode(cleanCode)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    pendingCropUri?.let { uri ->
        PhotoCropZoomDialog(
            imageUri = uri,
            onConfirmBase64 = { base64Photo ->
                pendingCropUri = null
                if (user != null) {
                    onUpdateProfile(
                        user.name,
                        user.designation,
                        user.phone,
                        user.branch,
                        user.memberIdNumber,
                        user.about,
                        base64Photo
                    )
                }
            },
            onDismiss = { pendingCropUri = null }
        )
    }

    val todayIso = BangladeshTime.todayIso()
    val todayDate = BangladeshTime.todayDate()

    // Today's income calculations (strictly BDT today)
    val todayCommission = remember(ownProspects, todayIso) {
        ownProspects.filter { it.convertedDateBdt == todayIso }.sumOf { it.commissionEarned }
    }
    val todayNewProspectIncome = remember(ownProspects, todayIso) {
        ownProspects.count { it.createdDateBdt == todayIso } * 250.0
    }

    // Target calculations respecting targetConfig.period (DAILY / WEEKLY / MONTHLY / YEARLY) in BDT
    val targetConfig = remember(user) { user?.parsedTargetConfig() ?: com.example.data.model.TargetConfig() }
    val inPeriod: (String) -> Boolean = remember(targetConfig.period, todayIso, todayDate, appSettings) {
        { iso ->
            val d = BangladeshTime.parseIsoDate(iso)
            if (d == null) {
                false
            } else {
                when (targetConfig.period) {
                    "WEEKLY" -> !d.isBefore(todayDate.minusDays(6)) && !d.isAfter(todayDate)
                    "MONTHLY" -> if (appSettings != null) {
                        BangladeshTime.isDateInCurrentCycle(iso, appSettings)
                    } else {
                        BangladeshTime.isDateInCurrentCycle(iso)
                    }
                    "YEARLY" -> d.year == todayDate.year
                    else -> iso == todayIso
                }
            }
        }
    }
    val todayFollowUpTotal = remember(ownProspects, todayDate) {
        ownProspects.count { FollowUpLogic.evaluate(it, todayDate).isDueToday }
    }
    val todayFollowUpDone = remember(ownProspects, todayDate) {
        ownProspects.count { FollowUpLogic.evaluate(it, todayDate).isCompletedToday }
    }
    val followUpTarget = maxOf(targetConfig.followUp, todayFollowUpTotal)
    val prospectInviteCount = remember(ownProspects, inPeriod) {
        ownProspects.count { inPeriod(it.createdDateBdt) }
    }
    val manualInviteCount = remember(activityLogs, inPeriod) {
        activityLogs.count { it.type == "INVITE" && it.prospectId.isBlank() && inPeriod(it.dateBdt) }
    }
    val inviteDone = prospectInviteCount + manualInviteCount
    val planShowDone = remember(activityLogs, inPeriod) {
        activityLogs
            .filter { it.type == "PLAN_SHOWN" && inPeriod(it.dateBdt) }
            .distinctBy { it.prospectId.ifBlank { it.id } }
            .size
    }
    val proposalCompleteDone = remember(activityLogs, inPeriod) {
        activityLogs
            .filter { it.type == "PROPOSAL_COMPLETE" && inPeriod(it.dateBdt) }
            .distinctBy { it.prospectId.ifBlank { it.id } }
            .size
    }
    val policySellDone = remember(ownProspects, inPeriod) {
        ownProspects
            .filter { inPeriod(it.convertedDateBdt) && (it.status == "CUSTOMER" || it.status == "TEAM_MEMBER") }
            .distinctBy { it.id.ifBlank { it.hashCode().toString() } }
            .size
    }
    val trainingDone = remember(activityLogs, inPeriod) {
        activityLogs.count { it.type == "TRAINING" && inPeriod(it.dateBdt) }
    }
    val bookMinutesDone = remember(activityLogs, inPeriod) {
        activityLogs.filter { it.type == "BOOK_READING" && inPeriod(it.dateBdt) }.sumOf { it.minutes.toInt() }
    }

    val combinedChallengeProspects = remember(ownProspects, teamProspects) {
        (ownProspects + teamProspects).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
    }
    val combinedChallengeLogs = remember(activityLogs, teamActivityLogs) {
        (activityLogs + teamActivityLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
    }
    val activeChallengeSnapshot = remember(
        user,
        combinedChallengeProspects,
        combinedChallengeLogs,
        downlines,
        todayDate
    ) {
        val uid = user?.uid.orEmpty()
        if (uid.isBlank()) null
        else ChallengeEngine.evaluate(
            config = user?.parsedChallengeConfig() ?: ChallengeConfig(),
            targetUid = uid,
            allProspects = combinedChallengeProspects,
            allActivityLogs = combinedChallengeLogs,
            allDownlines = downlines,
            todayDate = todayDate
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("প্রোফাইল") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("profile_settings_button")
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "সেটিংস",
                            tint = FocusIndigo
                        )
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
        ) {
            // Profile Header Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("profile_avatar_picker"),
                            contentAlignment = Alignment.Center
                        ) {
                            ProfileAvatar(
                                photoUrl = user?.photoUrl,
                                name = user?.name.orEmpty(),
                                size = 72.dp
                            )
                            Surface(
                                shape = CircleShape,
                                color = FocusIndigo,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                            ) {
                                Icon(
                                    Icons.Filled.CameraAlt,
                                    contentDescription = "ছবি পরিবর্তন",
                                    tint = Color.White,
                                    modifier = Modifier.padding(4.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user?.name ?: "নাম লোড হচ্ছে...",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${user?.designation ?: "FA"} • ${user?.branch?.ifBlank { "শাখা নির্ধারিত নয়" } ?: ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = user?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isActive = user?.isActive == true
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isActive) FocusIncomeGreen.copy(alpha = 0.14f) else FocusDangerRed.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (isActive) "অ্যাকাউন্ট স্ট্যাটাস: সক্রিয়" else "অ্যাকাউন্ট স্ট্যাটাস: নিষ্ক্রিয়",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isActive) FocusIncomeGreen else FocusDangerRed,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        if (user?.isActive == true) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = FocusIndigo.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("profile_own_leader_code_badge")
                            ) {
                                Text(
                                    text = "লিডার কোড: ${user.leaderCode}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIndigo,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    val isChallengeRunning = activeChallengeSnapshot?.lifecycleState == ChallengeLifecycleState.RUNNING
                    val challengeStats = remember(user) { user?.parsedChallengeStats() ?: ChallengeStats() }
                    val hasGoldenTrophy = challengeStats.trophyEarned && challengeStats.bestProgressPct > 85.0
                    if (isChallengeRunning || hasGoldenTrophy) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isChallengeRunning) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = FocusIncomeGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .semantics(mergeDescendants = true) {}
                                        .testTag("profile_challenge_running_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "চ্যালেঞ্জ চলমান",
                                            tint = FocusIncomeGreen,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "চ্যালেঞ্জ চলমান",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusIncomeGreen
                                        )
                                    }
                                }
                            }
                            if (hasGoldenTrophy) {
                                val pctText = if (challengeStats.bestProgressPct % 1.0 == 0.0) {
                                    BangladeshTime.toBengaliDigits(challengeStats.bestProgressPct.toInt().toString())
                                } else {
                                    BangladeshTime.toBengaliDigits(
                                        String.format(java.util.Locale.US, "%.1f", challengeStats.bestProgressPct)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFFFF8E1),
                                    border = BorderStroke(1.dp, Color(0xFFFFB300)),
                                    modifier = Modifier
                                        .semantics(mergeDescendants = true) {}
                                        .testTag("profile_challenge_golden_trophy")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.EmojiEvents,
                                            contentDescription = "গোল্ডেন ট্রফি",
                                            tint = Color(0xFFFFA000),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "গোল্ডেন ট্রফি ($pctText%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF8D5600)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Inactive User -> Leader Code Activation Box inside Profile
                    if (user != null && !user.isActive) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FocusOutlinedTextField(
                                    value = leaderCodeInput,
                                    onValueChange = { raw ->
                                        leaderCodeInput = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                                    },
                                    label = { Text("লিডার কোড") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_leader_code_input")
                                )
                                Button(
                                    onClick = { onActivateLeaderCode(leaderCodeInput) },
                                    enabled = leaderCodeInput.length >= 4,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("profile_activate_button")
                                ) {
                                    Text("সক্রিয় করুন")
                                }
                            }
                            if (onSignOut != null) {
                                OutlinedButton(
                                    onClick = onSignOut,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("profile_signout_button")
                                ) {
                                    Text("অন্য অ্যাকাউন্টে সাইন আউট", color = FocusDangerRed)
                                }
                            }
                        }
                    }
                }
            }

            // Tabs: টার্গেট & প্রোফাইল
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("টার্গেট", fontWeight = FontWeight.SemiBold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("প্রোফাইল", fontWeight = FontWeight.SemiBold) }
                )
            }

            if (selectedTab == 0) {
                // TARGET TAB
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Today's Income Dual-Color Progress Bar
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("আজকের ইনকাম", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                            val totalForBar = (todayCommission + todayNewProspectIncome).coerceAtLeast(1.0)
                            val greenFraction = (todayCommission / totalForBar).toFloat().coerceIn(0f, 1f)
                            val yellowFraction = (todayNewProspectIncome / totalForBar).toFloat().coerceIn(0f, 1f)

                            // Same single progress bar showing Green (Commission) + 50%-transparent Yellow (250 BDT/prospect)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                if (todayCommission > 0.0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(greenFraction.coerceAtLeast(0.01f))
                                            .height(18.dp)
                                            .background(FocusIncomeGreen)
                                    )
                                }
                                if (todayNewProspectIncome > 0.0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(yellowFraction.coerceAtLeast(0.01f))
                                            .height(18.dp)
                                            .background(FocusProspectYellow50)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "কমিশন: ${BangladeshTime.formatBdCurrency(todayCommission)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIncomeGreen
                                )
                                Text(
                                    text = "নতুন প্রস্পেক্ট: ${BangladeshTime.formatBdCurrency(todayNewProspectIncome)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusProspectYellowText.copy(alpha = 0.50f)
                                )
                            }
                        }
                    }

                    if (activeChallengeSnapshot != null) {
                        ChallengeReportSummaryCard(
                            snapshot = activeChallengeSnapshot,
                            onOpenChallenge = onOpenChallenge
                        )
                    } else {
                        // Daily Targets Section (shown only when no Challenge is active)
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.testTag("profile_default_targets_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "${FocusViewModel.periodLabelBn(targetConfig.period)} টার্গেট",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                TargetProgressRow(
                                    title = "ইনভাইট",
                                    done = inviteDone,
                                    target = targetConfig.invite,
                                    unit = "জন",
                                    valueTag = "profile_target_invite_value"
                                )
                                TargetProgressRow("ফলোআপ", todayFollowUpDone, followUpTarget, "জন")
                                TargetProgressRow("প্ল্যান শো", planShowDone, targetConfig.planShow, "টি")
                                TargetProgressRow("প্রপোজাল কমপ্লিট", proposalCompleteDone, targetConfig.proposalComplete, "টি")
                                TargetProgressRow("পলিসি সেল", policySellDone, targetConfig.policySell, "টি")
                                TargetProgressRow(
                                    title = "ট্রেনিং বা মিটিং",
                                    done = trainingDone,
                                    target = targetConfig.trainingMeeting,
                                    unit = "টি",
                                    valueTag = "profile_target_training_value"
                                )
                                TargetProgressRow(
                                    title = "বই পড়া",
                                    done = bookMinutesDone,
                                    target = targetConfig.bookReadingMinutes,
                                    unit = "মিনিট",
                                    valueTag = "profile_target_book_value"
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenChallenge,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_start_challenge_cta")
                        ) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("৯০ দিনের চ্যালেঞ্জ শুরু করুন", color = FocusIndigo, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // PROFILE TAB (Up to 3 Team Leaders + Personal Info Edit with IME safe scrolling)
                val leaders = user?.parsedDirectLeaders().orEmpty()
                var editName by remember(user?.uid, user?.name) { mutableStateOf(user?.name.orEmpty()) }
                var editDesig by remember(user?.uid, user?.designation) { mutableStateOf(user?.designation ?: "FA") }
                var editPhone by remember(user?.uid, user?.phone) { mutableStateOf(user?.phone.orEmpty()) }
                var editBranch by remember(user?.uid, user?.branch) { mutableStateOf(user?.branch.orEmpty()) }
                var editIdNum by remember(user?.uid, user?.memberIdNumber) { mutableStateOf(user?.memberIdNumber.orEmpty()) }
                var editAbout by remember(user?.uid, user?.about) { mutableStateOf(user?.about.orEmpty()) }

                @Composable
                fun Modifier.bringIntoViewOnFocus(): Modifier {
                    val requester = remember { BringIntoViewRequester() }
                    return this
                        .bringIntoViewRequester(requester)
                        .onFocusChanged { if (it.isFocused) scope.launch { requester.bringIntoView() } }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (leaders.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("টিম লিডার (আপলাইন)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                leaders.take(3).forEach { leader ->
                                    val liveLeaderPhoto = uplineProfiles.firstOrNull { it.uid == leader.uid }?.photoUrl
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ProfileAvatar(
                                                photoUrl = liveLeaderPhoto,
                                                name = leader.name,
                                                size = 44.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(leader.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "${leader.designation} • ${BdPhoneUtils.formatDisplay(leader.phone)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (leader.phone.isNotBlank()) {
                                                IconButton(onClick = {
                                                    placeSimPhoneCall(context, leader.phone, false)
                                                }) {
                                                    Icon(Icons.Filled.Call, contentDescription = "লিডারকে কল", tint = FocusIncomeGreen)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("ব্যক্তিগত তথ্য", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FocusOutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("নাম") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus()
                            )
                            FocusOutlinedDropdownField(
                                label = "পদবী",
                                value = Designation.fromCode(editDesig).labelBn,
                                options = Designation.entries.map { it.labelBn },
                                onOptionSelected = { selectedLabel ->
                                    editDesig = Designation.entries.firstOrNull { it.labelBn == selectedLabel }?.code ?: "FA"
                                },
                                fieldTestTag = "profile_designation_dropdown",
                                modifier = Modifier.fillMaxWidth()
                            )
                            FocusOutlinedTextField(
                                value = editPhone,
                                onValueChange = { editPhone = BdPhoneUtils.formatStrictTypingInput(it) },
                                label = { Text("মোবাইল নাম্বার") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus()
                            )
                            FocusOutlinedTextField(
                                value = editBranch,
                                onValueChange = { editBranch = it },
                                label = { Text("শাখা") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus()
                            )
                            FocusOutlinedTextField(
                                value = editIdNum,
                                onValueChange = { editIdNum = it },
                                label = { Text("আইডি নাম্বার") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus()
                            )
                            FocusOutlinedTextField(
                                value = editAbout,
                                onValueChange = { editAbout = it },
                                label = { Text("নিজের সম্পর্কে") },
                                minLines = 3,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus()
                                    .testTag("profile_about_input")
                            )
                            Button(
                                onClick = {
                                    onUpdateProfile(
                                        editName,
                                        editDesig,
                                        editPhone,
                                        editBranch,
                                        editIdNum,
                                        editAbout,
                                        user?.photoUrl.orEmpty()
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("profile_save_button")
                            ) {
                                Text("প্রোফাইল সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TargetProgressRow(
    title: String,
    done: Int,
    target: Int,
    unit: String,
    valueTag: String? = null
) {
    val safeTarget = target.coerceAtLeast(1)
    val progress = (done.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = "${BangladeshTime.toBengaliDigits(done.toString())} / ${BangladeshTime.toBengaliDigits(safeTarget.toString())} $unit",
                style = MaterialTheme.typography.labelMedium,
                color = if (done >= safeTarget) FocusIncomeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = if (done >= safeTarget) FocusIncomeGreen else FocusIndigo,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
        )
    }
}
