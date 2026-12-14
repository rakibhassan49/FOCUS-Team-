package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ActivityLog
import com.example.data.model.ChallengeConfig
import com.example.data.model.ChallengeStats
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.challenge.ChallengeGraphRange
import com.example.domain.challenge.ChallengeIntelligenceReport
import com.example.domain.challenge.ChallengeLifecycleState
import com.example.domain.challenge.ChallengeMetricCounts
import com.example.domain.challenge.ChallengeMetricType
import com.example.domain.challenge.ChallengePhaseReport
import com.example.domain.challenge.ChallengeReportSnapshot
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.ProfileAvatar
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengeScreen(
    currentUser: UserProfile?,
    downlines: List<UserProfile>,
    ownProspects: List<Prospect>,
    teamProspects: List<Prospect>,
    ownActivityLogs: List<ActivityLog>,
    teamActivityLogs: List<ActivityLog>,
    onStartSelfChallenge: (startDateBdt: String) -> Unit,
    onStopSelfChallenge: () -> Unit,
    onAssignDownlineChallenge: (targetUid: String, config: ChallengeConfig) -> Unit,
    onStopDownlineChallenge: (targetUid: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var assignTargetMember by remember { mutableStateOf<UserProfile?>(null) }

    val combinedProspects = remember(ownProspects, teamProspects) {
        (ownProspects + teamProspects).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
    }
    val combinedLogs = remember(ownActivityLogs, teamActivityLogs) {
        (ownActivityLogs + teamActivityLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
    }

    val todayDate = BangladeshTime.todayDate()
    val mySnapshot = remember(currentUser, combinedProspects, combinedLogs, downlines, todayDate) {
        val uid = currentUser?.uid.orEmpty()
        if (uid.isBlank()) null
        else ChallengeEngine.evaluate(
            config = currentUser?.parsedChallengeConfig() ?: ChallengeConfig(),
            targetUid = uid,
            allProspects = combinedProspects,
            allActivityLogs = combinedLogs,
            allDownlines = downlines,
            todayDate = todayDate
        )
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            title = { Text("চ্যালেঞ্জ বন্ধ করবেন?") },
            text = { Text("চ্যালেঞ্জ বন্ধ করলে প্রোফাইলে পূর্বের সাধারণ টার্গেট প্রদর্শিত হবে।") },
            confirmButton = {
                Button(
                    onClick = {
                        showStopConfirm = false
                        onStopSelfChallenge()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("challenge_confirm_stop_button")
                ) {
                    Text("বন্ধ করুন", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) {
                    Text("না")
                }
            }
        )
    }

    assignTargetMember?.let { member ->
        TeamLeaderChallengeDialog(
            member = member,
            onConfirm = { config ->
                onAssignDownlineChallenge(member.uid, config)
                assignTargetMember = null
            },
            onStopChallenge = {
                onStopDownlineChallenge(member.uid)
                assignTargetMember = null
            },
            onDismiss = { assignTargetMember = null }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("চ্যালেঞ্জ") },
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
                .padding(innerPadding)
        ) {
            if (downlines.isNotEmpty()) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("আমার চ্যালেঞ্জ", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.testTag("challenge_tab_mine")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("টিম মেম্বার চ্যালেঞ্জ", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.testTag("challenge_tab_team")
                    )
                }
            }

            if (selectedTab == 0 || downlines.isEmpty()) {
                if (mySnapshot == null) {
                    // Self-Start 90-Day Challenge Setup View
                    var startDateIso by remember { mutableStateOf(ChallengeEngine.defaultStartDateIso()) }
                    val standardPreview = remember(startDateIso) {
                        ChallengeEngine.createStandard90Config(startDateBdt = startDateIso)
                    }
                    val previewEndIso = remember(startDateIso) {
                        val s = BangladeshTime.parseIsoDate(startDateIso) ?: BangladeshTime.todayDate().plusDays(1L)
                        BangladeshTime.formatDateIso(s.plusDays(89L))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = FocusIndigo.copy(alpha = 0.08f)),
                            border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = FocusIndigo,
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EmojiEvents,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "৯০ দিনের চ্যালেঞ্জ",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusIndigo
                                    )
                                    Text(
                                        text = "নিজের জন্য ৯০ দিনের চ্যালেঞ্জ চালু করুন। চ্যালেঞ্জের প্রতিটি সংখ্যায় আপনার নিজস্ব অর্জনের সাথে টিম মেম্বারদের অর্জনও গণনা হবে।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "সময়কাল নির্ধারণ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                FocusOutlinedDatePickerField(
                                    label = "শুরুর তারিখ (ডিফল্ট: আগামীকাল)",
                                    isoDate = startDateIso,
                                    onClick = {
                                        val initial = BangladeshTime.parseIsoDate(startDateIso)
                                            ?: BangladeshTime.todayDate().plusDays(1L)
                                        val dialog = DatePickerDialog(
                                            context,
                                            { _, y, m, d ->
                                                startDateIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                            },
                                            initial.year,
                                            initial.monthValue - 1,
                                            initial.dayOfMonth
                                        )
                                        dialog.show()
                                    },
                                    fieldTestTag = "challenge_self_start_date_picker",
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "চ্যালেঞ্জের মেয়াদ",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = FocusIncomeGreen.copy(alpha = 0.14f),
                                        modifier = Modifier.testTag("challenge_self_duration_badge")
                                    ) {
                                        Text(
                                            text = "৯০ দিন (${BangladeshTime.formatDisplayDate(startDateIso)} – ${BangladeshTime.formatDisplayDate(previewEndIso)})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusIncomeGreen,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                Button(
                                    onClick = { onStartSelfChallenge(startDateIso) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("challenge_self_start_button")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "৯০ দিনের চ্যালেঞ্জ চালু করুন",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        ChallengeTargetPlanOverviewCard(config = standardPreview)
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                } else {
                    // Active Challenge Report View — Past-day Graphs, Any Past Day, and Completed Past Months
                    val uid = currentUser?.uid.orEmpty()
                    val pastDays = remember(mySnapshot, uid, combinedProspects, combinedLogs, downlines, todayDate) {
                        ChallengeEngine.buildPastDays(
                            snapshot = mySnapshot,
                            targetUid = uid,
                            allProspects = combinedProspects,
                            allActivityLogs = combinedLogs,
                            allDownlines = downlines,
                            todayDate = todayDate
                        )
                    }
                    var selectedRange by remember(uid) { mutableStateOf(ChallengeGraphRange.SEVEN_DAYS) }
                    var selectedMetric by remember(uid) { mutableStateOf(ChallengeMetricType.PROSPECTS) }
                    var selectedPastDayIso by remember(uid, pastDays) {
                        mutableStateOf(pastDays.lastOrNull()?.dateBdt)
                    }
                    val graphReport = remember(
                        mySnapshot,
                        pastDays,
                        selectedRange,
                        uid,
                        combinedProspects,
                        combinedLogs,
                        downlines
                    ) {
                        ChallengeEngine.buildGraphReport(
                            snapshot = mySnapshot,
                            pastDays = pastDays,
                            range = selectedRange,
                            targetUid = uid,
                            allProspects = combinedProspects,
                            allActivityLogs = combinedLogs,
                            allDownlines = downlines
                        )
                    }

                    val stats = remember(currentUser) {
                        currentUser?.parsedChallengeStats() ?: ChallengeStats()
                    }
                    val intelligence = remember(currentUser?.name, mySnapshot, pastDays, stats, todayDate) {
                        ChallengeEngine.analyzeBehavior(
                            userName = currentUser?.name.orEmpty(),
                            snapshot = mySnapshot,
                            pastDays = pastDays,
                            stats = stats,
                            todayDate = todayDate
                        )
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("challenge_active_report_list")
                    ) {
                        item {
                            ChallengeHeroStatusCard(
                                snapshot = mySnapshot,
                                onStopClick = { showStopConfirm = true }
                            )
                        }

                        mySnapshot.dailySnapshot?.let { daily ->
                            item {
                                ChallengeTodayCard(daily = daily)
                            }
                        }

                        item {
                            ChallengeIntelligenceCard(intelligence = intelligence)
                        }

                        item {
                            ChallengeGraphReportCard(
                                graphReport = graphReport,
                                selectedRange = selectedRange,
                                selectedMetric = selectedMetric,
                                selectedPastDayIso = selectedPastDayIso,
                                onSelectRange = { newRange ->
                                    selectedRange = newRange
                                    if (selectedPastDayIso == null) {
                                        selectedPastDayIso = pastDays.lastOrNull()?.dateBdt
                                    }
                                },
                                onSelectMetric = { selectedMetric = it },
                                onSelectPastDay = { day -> selectedPastDayIso = day.dateBdt }
                            )
                        }

                        item {
                            ChallengePastDailyReportCard(
                                pastDays = pastDays,
                                selectedPastDayIso = selectedPastDayIso,
                                onSelectPastDay = { day -> selectedPastDayIso = day.dateBdt }
                            )
                        }

                        item {
                            ChallengeCompletedMonthsCard(
                                snapshot = mySnapshot,
                                completedMonths = graphReport.completedMonths
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            } else {
                // Team Leader View: Start / Customize Challenge for Downline Members
                if (downlines.isEmpty()) {
                    BoxEmptyMessage("কোনো ডাউনলাইন টিম মেম্বার পাওয়া যায়নি")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = FocusPurple.copy(alpha = 0.08f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.Groups, contentDescription = null, tint = FocusPurple)
                                    Text(
                                        text = "টিম লিডার হিসেবে যেকোনো মেম্বারের জন্য ৯০ দিনের স্ট্যান্ডার্ড অথবা কাস্টমাইজড চ্যালেঞ্জ চালু ও নিয়ন্ত্রণ করতে পারবেন।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(downlines, key = { it.uid }) { member ->
                            val memberSnapshot = remember(member, combinedProspects, combinedLogs, downlines, todayDate) {
                                ChallengeEngine.evaluate(
                                    config = member.parsedChallengeConfig(),
                                    targetUid = member.uid,
                                    allProspects = combinedProspects,
                                    allActivityLogs = combinedLogs,
                                    allDownlines = downlines,
                                    todayDate = todayDate
                                )
                            }
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("challenge_member_card_${member.uid}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ProfileAvatar(
                                            photoUrl = member.photoUrl,
                                            name = member.name,
                                            size = 44.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = member.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${member.designation} • ${member.branch.ifBlank { "শাখা নির্ধারিত নয়" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = { assignTargetMember = member },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (memberSnapshot != null) FocusPurple else FocusIndigo
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("challenge_assign_btn_${member.uid}")
                                        ) {
                                            Icon(
                                                imageVector = if (memberSnapshot != null) Icons.Filled.Tune else Icons.Filled.Flag,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (memberSnapshot != null) "পরিবর্তন" else "চালু করুন",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    if (memberSnapshot != null) {
                                        val cfg = memberSnapshot.config
                                        val stateLabel = challengeLifecycleLabelBn(memberSnapshot)
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = FocusIndigo.copy(alpha = 0.08f)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = if (cfg.mode == ChallengeEngine.MODE_CUSTOM) "কাস্টমাইজড (${bnNum(cfg.durationDays)} দিন)" else "৯০ দিনের স্ট্যান্ডার্ড",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FocusIndigo
                                                    )
                                                    Text(
                                                        text = stateLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = FocusIncomeGreen
                                                    )
                                                }
                                                Text(
                                                    text = "সময়কাল: ${BangladeshTime.formatDisplayDate(memberSnapshot.startDateBdt)} – ${BangladeshTime.formatDisplayDate(memberSnapshot.endDateBdt)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "প্রসপেক্ট: ${bnNum(memberSnapshot.totalAchieved.prospects)}/${bnNum(cfg.totalProspects)} • প্ল্যান শো: ${bnNum(memberSnapshot.totalAchieved.planShows)}/${bnNum(cfg.totalPlanShow)} • প্রপোজাল: ${bnNum(memberSnapshot.totalAchieved.proposals)}/${bnNum(cfg.totalProposal)} • কাস্টমার: ${bnNum(memberSnapshot.totalAchieved.customers)}/${bnNum(cfg.totalCustomer)} • মেম্বার: ${bnNum(memberSnapshot.totalAchieved.teamMembers)}/${bnNum(cfg.totalTeamMember)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "বর্তমানে কোনো চ্যালেঞ্জ চালু নেই",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
fun TeamLeaderChallengeDialog(
    member: UserProfile,
    onConfirm: (ChallengeConfig) -> Unit,
    onStopChallenge: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val existing = member.parsedChallengeConfig()
    val defaultTemplate = remember { ChallengeEngine.createStandard90Config() }

    var startDateIso by remember(member.uid) {
        mutableStateOf(
            if (existing.isActive && existing.startDateBdt.isNotBlank()) existing.startDateBdt
            else ChallengeEngine.defaultStartDateIso()
        )
    }
    var selectedMode by remember(member.uid) {
        mutableStateOf(
            if (existing.isActive && existing.mode == ChallengeEngine.MODE_CUSTOM) ChallengeEngine.MODE_CUSTOM
            else ChallengeEngine.MODE_STANDARD_90
        )
    }
    var durationStr by remember(member.uid) {
        val d = if (existing.isActive) existing.durationDays else 90
        mutableStateOf(bnNum(d))
    }

    var p1Pros by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase1Prospects else defaultTemplate.phase1Prospects)) }
    var p2Pros by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase2Prospects else defaultTemplate.phase2Prospects)) }
    var p3Pros by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase3Prospects else defaultTemplate.phase3Prospects)) }

    var p1Plan by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase1PlanShow else defaultTemplate.phase1PlanShow)) }
    var p2Plan by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase2PlanShow else defaultTemplate.phase2PlanShow)) }
    var p3Plan by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase3PlanShow else defaultTemplate.phase3PlanShow)) }

    var p1Prop by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase1Proposal else defaultTemplate.phase1Proposal)) }
    var p2Prop by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase2Proposal else defaultTemplate.phase2Proposal)) }
    var p3Prop by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase3Proposal else defaultTemplate.phase3Proposal)) }

    var p1Cust by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase1Customer else defaultTemplate.phase1Customer)) }
    var p2Cust by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase2Customer else defaultTemplate.phase2Customer)) }
    var p3Cust by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase3Customer else defaultTemplate.phase3Customer)) }

    var p1Mem by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase1TeamMember else defaultTemplate.phase1TeamMember)) }
    var p2Mem by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase2TeamMember else defaultTemplate.phase2TeamMember)) }
    var p3Mem by remember(member.uid) { mutableStateOf(bnNum(if (existing.isActive) existing.phase3TeamMember else defaultTemplate.phase3TeamMember)) }

    fun parseIntBn(raw: String, fallback: Int): Int =
        BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.toIntOrNull() ?: fallback

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 500.dp)
                .testTag("leader_challenge_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${member.name}-এর চ্যালেঞ্জ",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                FocusOutlinedDatePickerField(
                    label = "শুরুর তারিখ (ডিফল্ট: আগামীকাল)",
                    isoDate = startDateIso,
                    onClick = {
                        val initial = BangladeshTime.parseIsoDate(startDateIso)
                            ?: BangladeshTime.todayDate().plusDays(1L)
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                startDateIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                            },
                            initial.year,
                            initial.monthValue - 1,
                            initial.dayOfMonth
                        ).show()
                    },
                    fieldTestTag = "leader_challenge_date_picker",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isStd = selectedMode == ChallengeEngine.MODE_STANDARD_90
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isStd) FocusIndigo else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedMode = ChallengeEngine.MODE_STANDARD_90 }
                            .testTag("leader_challenge_mode_standard")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "৯০ দিনের স্ট্যান্ডার্ড",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isStd) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (!isStd) FocusPurple else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedMode = ChallengeEngine.MODE_CUSTOM }
                            .testTag("leader_challenge_mode_custom")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "কাস্টমাইজড চ্যালেঞ্জ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (!isStd) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (selectedMode == ChallengeEngine.MODE_STANDARD_90) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FocusIndigo.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "স্ট্যান্ডার্ড ৯০ দিনের টার্গেট প্রযোজ্য হবে:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = FocusIndigo
                            )
                            Text("• প্রসপেক্ট: ৯০০ + ৬০০ + ৩০০ = ১,৮০০ টি", style = MaterialTheme.typography.bodySmall)
                            Text("• প্ল্যান শো: ৯০ + ১২০ + ১৫০ = ৩৬০ টি", style = MaterialTheme.typography.bodySmall)
                            Text("• প্রপোজাল কমপ্লিট: ৩০ + ৬০ + ৯০ = ১৮০ টি", style = MaterialTheme.typography.bodySmall)
                            Text("• কাস্টমার: ১০ + ২০ + ৩০ = ৬০ টি", style = MaterialTheme.typography.bodySmall)
                            Text("• টিম মেম্বার: ৩ + ৫ + ৭ = ১৫ জন", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    FocusOutlinedTextField(
                        value = durationStr,
                        onValueChange = { raw ->
                            durationStr = BangladeshTime.toBengaliDigits(
                                BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(3)
                            )
                        },
                        label = { Text("কত দিনের চ্যালেঞ্জ (যেমন: ৯০)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leader_challenge_duration_input")
                    )

                    CustomPhaseMetricRow("প্রসপেক্ট", p1Pros, p2Pros, p3Pros, { p1Pros = it }, { p2Pros = it }, { p3Pros = it }, "pros")
                    CustomPhaseMetricRow("প্ল্যান শো", p1Plan, p2Plan, p3Plan, { p1Plan = it }, { p2Plan = it }, { p3Plan = it }, "plan")
                    CustomPhaseMetricRow("প্রপোজাল কমপ্লিট", p1Prop, p2Prop, p3Prop, { p1Prop = it }, { p2Prop = it }, { p3Prop = it }, "prop")
                    CustomPhaseMetricRow("কাস্টমার", p1Cust, p2Cust, p3Cust, { p1Cust = it }, { p2Cust = it }, { p3Cust = it }, "cust")
                    CustomPhaseMetricRow("টিম মেম্বার", p1Mem, p2Mem, p3Mem, { p1Mem = it }, { p2Mem = it }, { p3Mem = it }, "mem")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (existing.isActive) {
                        TextButton(
                            onClick = onStopChallenge,
                            modifier = Modifier.testTag("leader_challenge_stop_button")
                        ) {
                            Text("বন্ধ করুন", color = FocusDangerRed)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("বাতিল")
                        }
                        Button(
                            onClick = {
                                val cfg = if (selectedMode == ChallengeEngine.MODE_STANDARD_90) {
                                    ChallengeEngine.createStandard90Config(
                                        startDateBdt = startDateIso,
                                        assignedByLeader = true
                                    )
                                } else {
                                    ChallengeConfig(
                                        isActive = true,
                                        mode = ChallengeEngine.MODE_CUSTOM,
                                        startDateBdt = startDateIso,
                                        durationDays = parseIntBn(durationStr, 90).coerceIn(3, 365),
                                        assignedByLeader = true,
                                        startedAtBdt = BangladeshTime.formatNowDateTimeBn(),
                                        phase1Prospects = parseIntBn(p1Pros, 0),
                                        phase2Prospects = parseIntBn(p2Pros, 0),
                                        phase3Prospects = parseIntBn(p3Pros, 0),
                                        phase1PlanShow = parseIntBn(p1Plan, 0),
                                        phase2PlanShow = parseIntBn(p2Plan, 0),
                                        phase3PlanShow = parseIntBn(p3Plan, 0),
                                        phase1Proposal = parseIntBn(p1Prop, 0),
                                        phase2Proposal = parseIntBn(p2Prop, 0),
                                        phase3Proposal = parseIntBn(p3Prop, 0),
                                        phase1Customer = parseIntBn(p1Cust, 0),
                                        phase2Customer = parseIntBn(p2Cust, 0),
                                        phase3Customer = parseIntBn(p3Cust, 0),
                                        phase1TeamMember = parseIntBn(p1Mem, 0),
                                        phase2TeamMember = parseIntBn(p2Mem, 0),
                                        phase3TeamMember = parseIntBn(p3Mem, 0)
                                    )
                                }
                                onConfirm(cfg)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                            modifier = Modifier.testTag("leader_challenge_confirm_button")
                        ) {
                            Text("চালু করুন", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomPhaseMetricRow(
    label: String,
    v1: String,
    v2: String,
    v3: String,
    onV1: (String) -> Unit,
    onV2: (String) -> Unit,
    onV3: (String) -> Unit,
    tagPrefix: String
) {
    fun filterDigits(raw: String): String =
        BangladeshTime.toBengaliDigits(BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.take(5))
    val sum = listOf(v1, v2, v3).sumOf {
        BangladeshTime.toEnglishDigits(it).filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("মোট: ${bnNum(sum)}", style = MaterialTheme.typography.labelMedium, color = FocusIndigo)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FocusOutlinedTextField(
                value = v1,
                onValueChange = { onV1(filterDigits(it)) },
                label = { Text("১ম ধাপ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                minFieldWidth = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("leader_custom_${tagPrefix}_1")
            )
            FocusOutlinedTextField(
                value = v2,
                onValueChange = { onV2(filterDigits(it)) },
                label = { Text("২য় ধাপ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                minFieldWidth = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("leader_custom_${tagPrefix}_2")
            )
            FocusOutlinedTextField(
                value = v3,
                onValueChange = { onV3(filterDigits(it)) },
                label = { Text("৩য় ধাপ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                minFieldWidth = 48.dp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("leader_custom_${tagPrefix}_3")
            )
        }
    }
}

@Composable
private fun ChallengeTargetPlanOverviewCard(config: ChallengeConfig) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "৯০ দিনের ৩ মাস ভিত্তিক টার্গেট",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            ChallengePlanPreviewRow(
                title = "প্রসপেক্ট",
                p1 = "${bnNum(config.phase1Prospects)} (দৈনিক ৩০)",
                p2 = "${bnNum(config.phase2Prospects)} (দৈনিক ২০)",
                p3 = "${bnNum(config.phase3Prospects)} (দৈনিক ১০)",
                total = "${bnNum(config.totalProspects)} টি"
            )
            ChallengePlanPreviewRow(
                title = "প্ল্যান শো",
                p1 = "${bnNum(config.phase1PlanShow)} (দৈনিক ৩)",
                p2 = "${bnNum(config.phase2PlanShow)} (দৈনিক ৪)",
                p3 = "${bnNum(config.phase3PlanShow)} (দৈনিক ৫)",
                total = "${bnNum(config.totalPlanShow)} টি"
            )
            ChallengePlanPreviewRow(
                title = "প্রপোজাল কমপ্লিট",
                p1 = "${bnNum(config.phase1Proposal)} (দৈনিক ১)",
                p2 = "${bnNum(config.phase2Proposal)} (দৈনিক ২)",
                p3 = "${bnNum(config.phase3Proposal)} (দৈনিক ৩)",
                total = "${bnNum(config.totalProposal)} টি"
            )
            ChallengePlanPreviewRow(
                title = "কাস্টমার",
                p1 = "${bnNum(config.phase1Customer)} টি",
                p2 = "${bnNum(config.phase2Customer)} টি",
                p3 = "${bnNum(config.phase3Customer)} টি",
                total = "${bnNum(config.totalCustomer)} টি"
            )
            ChallengePlanPreviewRow(
                title = "টিম মেম্বার",
                p1 = "${bnNum(config.phase1TeamMember)} জন",
                p2 = "${bnNum(config.phase2TeamMember)} জন",
                p3 = "${bnNum(config.phase3TeamMember)} জন",
                total = "${bnNum(config.totalTeamMember)} জন"
            )
        }
    }
}

@Composable
private fun ChallengePlanPreviewRow(
    title: String,
    p1: String,
    p2: String,
    p3: String,
    total: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text("মোট: $total", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = FocusIndigo)
            }
            Text(
                text = "১ম মাস: $p1  •  ২য় মাস: $p2  •  ৩য় মাস: $p3",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChallengeHeroStatusCard(
    snapshot: ChallengeReportSnapshot,
    onStopClick: () -> Unit
) {
    val cfg = snapshot.config
    val progress = (snapshot.currentDayNumber.toFloat() / cfg.durationDays.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = FocusIndigo.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_active_hero_card")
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = FocusIndigo,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.padding(9.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (cfg.mode == ChallengeEngine.MODE_CUSTOM) {
                                "${bnNum(cfg.durationDays)} দিনের কাস্টমাইজড চ্যালেঞ্জ"
                            } else {
                                "৯০ দিনের চ্যালেঞ্জ"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                        Text(
                            text = "${BangladeshTime.formatDisplayDate(snapshot.startDateBdt)} – ${BangladeshTime.formatDisplayDate(snapshot.endDateBdt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when (snapshot.lifecycleState) {
                        ChallengeLifecycleState.UPCOMING -> FocusOrange.copy(alpha = 0.16f)
                        ChallengeLifecycleState.RUNNING -> FocusIncomeGreen.copy(alpha = 0.16f)
                        ChallengeLifecycleState.COMPLETED -> FocusPurple.copy(alpha = 0.16f)
                    }
                ) {
                    Text(
                        text = challengeLifecycleLabelBn(snapshot),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = when (snapshot.lifecycleState) {
                            ChallengeLifecycleState.UPCOMING -> FocusOrange
                            ChallengeLifecycleState.RUNNING -> FocusIncomeGreen
                            ChallengeLifecycleState.COMPLETED -> FocusPurple
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            ChallengeDayHighlightBanner(
                snapshot = snapshot,
                testTag = "challenge_current_day_badge"
            )

            LinearProgressIndicator(
                progress = { progress },
                color = FocusIndigo,
                trackColor = Color.White.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
            )

            val dayProgressSummary = if (snapshot.lifecycleState == ChallengeLifecycleState.UPCOMING) {
                "দিন ভিত্তিক অগ্রগতি: শুরু হতে ${bnNum(snapshot.daysUntilStart)} দিন বাকি"
            } else {
                "দিন ভিত্তিক অগ্রগতি: ${bnNum(snapshot.currentDayNumber)} / ${bnNum(cfg.durationDays)} দিন • বাকি ${bnNum(snapshot.daysRemaining)} দিন"
            }
            Text(
                text = dayProgressSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("challenge_days_progress_text")
            )

            // Overall Challenge Success Progress % Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {}
                        .testTag("challenge_success_progress_text"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "সাফল্যের অগ্রগতি: ${formatPctBn(snapshot.overallProgressPct)}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = FocusIncomeGreen
                    )
                    Text(
                        text = "বাকি: ${formatPctBn(snapshot.remainingProgressPct)}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { (snapshot.overallProgressPct / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = FocusIncomeGreen,
                    trackColor = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .testTag("challenge_success_progress_bar")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (cfg.assignedByLeader && cfg.createdByName.isNotBlank()) {
                        "চালু করেছেন: ${cfg.createdByName} (লিডার)"
                    } else {
                        "নিজে চালু করা হয়েছে"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onStopClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("challenge_self_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.StopCircle,
                        contentDescription = "চ্যালেঞ্জ বন্ধ করুন",
                        tint = FocusDangerRed
                    )
                }
            }
        }
    }
}

@Composable
private fun ChallengeTodayCard(daily: com.example.domain.challenge.ChallengeDailyTarget) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_today_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "আজ চ্যালেঞ্জের ${ChallengeEngine.formatDayOrdinalBn(daily.dayNumber)} দিন • আজকের টার্গেট",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = FocusIncomeGreen,
                modifier = Modifier.testTag("challenge_today_title")
            )
            Text(
                text = "${daily.phaseTitleBn} • ${BangladeshTime.formatDisplayDate(daily.dateBdt)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (daily.hasCarryover) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FocusOrange.copy(alpha = 0.12f),
                    border = BorderStroke(0.5.dp, FocusOrange.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("challenge_today_carryover_note")
                ) {
                    val parts = buildList {
                        if (daily.carryoverProspects > 0) add("প্রসপেক্ট +${bnNum(daily.carryoverProspects)}")
                        if (daily.carryoverPlanShows > 0) add("প্ল্যান শো +${bnNum(daily.carryoverPlanShows)}")
                        if (daily.carryoverProposals > 0) add("প্রপোজাল +${bnNum(daily.carryoverProposals)}")
                    }.joinToString(", ")
                    Text(
                        text = "গত দিনের অপূর্ণ টার্গেট আজকের সাথে যুক্ত হয়েছে ($parts)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusOrange,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
            ChallengeProgressRow(
                title = "প্রসপেক্ট",
                done = daily.achievedToday.prospects,
                target = daily.prospectsTarget,
                ownCount = daily.achievedToday.ownProspects,
                teamCount = daily.achievedToday.teamProspects,
                unit = "টি"
            )
            ChallengeProgressRow(
                title = "প্ল্যান শো",
                done = daily.achievedToday.planShows,
                target = daily.planShowTarget,
                ownCount = daily.achievedToday.ownPlanShows,
                teamCount = daily.achievedToday.teamPlanShows,
                unit = "টি"
            )
            ChallengeProgressRow(
                title = "প্রপোজাল কমপ্লিট",
                done = daily.achievedToday.proposals,
                target = daily.proposalTarget,
                ownCount = daily.achievedToday.ownProposals,
                teamCount = daily.achievedToday.teamProposals,
                unit = "টি"
            )
            if (daily.projectedTomorrowProspects > daily.baseProspectsTarget ||
                daily.projectedTomorrowPlanShows > daily.basePlanShowTarget ||
                daily.projectedTomorrowProposals > daily.baseProposalTarget
            ) {
                Text(
                    text = "আজ বাকি থাকলে আগামীকাল টার্গেট হবে: প্রসপেক্ট ${bnNum(daily.projectedTomorrowProspects)}, প্ল্যান শো ${bnNum(daily.projectedTomorrowPlanShows)}, প্রপোজাল ${bnNum(daily.projectedTomorrowProposals)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChallengeIntelligenceCard(intelligence: ChallengeIntelligenceReport) {
    val accent = when {
        intelligence.isRepeatedToggling || intelligence.isBehindPace -> FocusOrange
        else -> FocusIndigo
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_intelligence_card")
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
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.14f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = "স্মার্ট চ্যালেঞ্জ বিশ্লেষণ",
                            tint = accent,
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "স্মার্ট চ্যালেঞ্জ বিশ্লেষণ ও পরামর্শ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = intelligence.statusSummaryBn,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (intelligence.elapsedDays > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "নিয়মানুবর্তিতা ${formatPctBn(intelligence.adherenceRatePct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (intelligence.isRepeatedToggling) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FocusDangerRed.copy(alpha = 0.10f),
                    border = BorderStroke(0.5.dp, FocusDangerRed.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("challenge_intelligence_toggle_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = FocusDangerRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "সাম্প্রতিক ৩০ দিনে ${bnNum(intelligence.toggleCountRecent)} বার চ্যালেঞ্জ চালু/বন্ধ হয়েছে। স্থিরভাবে লক্ষ্য পূরণের চেষ্টা করুন।",
                            style = MaterialTheme.typography.labelSmall,
                            color = FocusDangerRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (intelligence.elapsedDays > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "বাকি ${bnNum(intelligence.remainingDays)} দিনে লক্ষ্য অর্জনে প্রয়োজনীয় দৈনিক গতি:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "প্রসপেক্ট ${bnNum(intelligence.extraProspectsPerDay)}/দিন • প্ল্যান শো ${bnNum(intelligence.extraPlanShowsPerDay)}/দিন • প্রপোজাল ${bnNum(intelligence.extraProposalsPerDay)}/দিন",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                    }
                }
            }

            intelligence.suggestionsBn.forEach { tip ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (intelligence.isBehindPace) Icons.Filled.Lightbulb else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(15.dp)
                    )
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = FocusIncomeGreen.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = intelligence.motivationBn,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = FocusIncomeGreen,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun formatPctBn(pct: Double): String {
    val rounded = (pct.coerceIn(0.0, 100.0) * 10.0).toInt() / 10.0
    val raw = if (rounded % 1.0 == 0.0) {
        rounded.toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", rounded)
    }
    return BangladeshTime.toBengaliDigits(raw)
}

@Composable
internal fun ChallengePhaseCard(phase: ChallengePhaseReport) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (phase.state == ChallengeLifecycleState.RUNNING) {
            BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.4f))
        } else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                Column {
                    Text(
                        text = "${phase.titleBn} • ${phase.subtitleBn}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${BangladeshTime.formatDisplayDate(phase.startDateBdt)} – ${BangladeshTime.formatDisplayDate(phase.endDateBdt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when (phase.state) {
                        ChallengeLifecycleState.RUNNING -> FocusIncomeGreen.copy(alpha = 0.14f)
                        ChallengeLifecycleState.COMPLETED -> FocusIndigo.copy(alpha = 0.12f)
                        ChallengeLifecycleState.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = when (phase.state) {
                            ChallengeLifecycleState.RUNNING -> "চলমান"
                            ChallengeLifecycleState.COMPLETED -> "সম্পন্ন"
                            ChallengeLifecycleState.UPCOMING -> "আসন্ন"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (phase.state) {
                            ChallengeLifecycleState.RUNNING -> FocusIncomeGreen
                            ChallengeLifecycleState.COMPLETED -> FocusIndigo
                            ChallengeLifecycleState.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "দৈনিক লক্ষ্য: প্রসপেক্ট ${bnNum(phase.dailyProspectTarget)} • প্ল্যান শো ${bnNum(phase.dailyPlanShowTarget)} • প্রপোজাল ${bnNum(phase.dailyProposalTarget)}",
                style = MaterialTheme.typography.labelMedium,
                color = FocusIndigo
            )

            ChallengeMetricsProgressList(
                achieved = phase.achieved,
                targetProspects = phase.targetProspects,
                targetPlanShows = phase.targetPlanShows,
                targetProposals = phase.targetProposals,
                targetCustomers = phase.targetCustomers,
                targetTeamMembers = phase.targetTeamMembers,
                prefixTag = "challenge_phase_${phase.phaseIndex}"
            )
        }
    }
}

@Composable
internal fun ChallengeMetricsProgressList(
    achieved: ChallengeMetricCounts,
    targetProspects: Int,
    targetPlanShows: Int,
    targetProposals: Int,
    targetCustomers: Int,
    targetTeamMembers: Int,
    prefixTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChallengeProgressRow(
            title = "প্রসপেক্ট",
            done = achieved.prospects,
            target = targetProspects,
            ownCount = achieved.ownProspects,
            teamCount = achieved.teamProspects,
            unit = "টি",
            valueTag = "${prefixTag}_prospects"
        )
        ChallengeProgressRow(
            title = "প্ল্যান শো",
            done = achieved.planShows,
            target = targetPlanShows,
            ownCount = achieved.ownPlanShows,
            teamCount = achieved.teamPlanShows,
            unit = "টি",
            valueTag = "${prefixTag}_plan_show"
        )
        ChallengeProgressRow(
            title = "প্রপোজাল কমপ্লিট",
            done = achieved.proposals,
            target = targetProposals,
            ownCount = achieved.ownProposals,
            teamCount = achieved.teamProposals,
            unit = "টি",
            valueTag = "${prefixTag}_proposal"
        )
        ChallengeProgressRow(
            title = "কাস্টমার",
            done = achieved.customers,
            target = targetCustomers,
            ownCount = achieved.ownCustomers,
            teamCount = achieved.teamCustomers,
            unit = "টি",
            valueTag = "${prefixTag}_customer"
        )
        ChallengeProgressRow(
            title = "টিম মেম্বার",
            done = achieved.teamMembers,
            target = targetTeamMembers,
            ownCount = achieved.ownTeamMembers,
            teamCount = achieved.teamTeamMembers,
            unit = "জন",
            valueTag = "${prefixTag}_team_member"
        )
    }
}

@Composable
internal fun ChallengeProgressRow(
    title: String,
    done: Int,
    target: Int,
    ownCount: Int,
    teamCount: Int,
    unit: String,
    valueTag: String? = null
) {
    val safeTarget = target.coerceAtLeast(1)
    val progress = if (target <= 0) 0f else (done.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = "${bnNum(done)} / ${bnNum(target)} $unit",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (target > 0 && done >= target) FocusIncomeGreen else FocusIndigo,
                modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = if (target > 0 && done >= target) FocusIncomeGreen else FocusIndigo,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50))
        )
        Text(
            text = "নিজ: ${bnNum(ownCount)} • টিম: ${bnNum(teamCount)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ChallengeDayHighlightBanner(
    snapshot: ChallengeReportSnapshot,
    testTag: String
) {
    val cfg = snapshot.config
    val accent = when (snapshot.lifecycleState) {
        ChallengeLifecycleState.RUNNING -> FocusIncomeGreen
        ChallengeLifecycleState.UPCOMING -> FocusOrange
        ChallengeLifecycleState.COMPLETED -> FocusPurple
    }
    val remaining = (cfg.durationDays - snapshot.currentDayNumber).coerceAtLeast(0)
    val subline = when (snapshot.lifecycleState) {
        ChallengeLifecycleState.RUNNING -> buildString {
            snapshot.activePhase?.titleBn?.takeIf { it.isNotBlank() }?.let {
                append(it)
                append(" • ")
            }
            append("মোট ${bnNum(cfg.durationDays)} দিনের মধ্যে")
            if (remaining > 0) {
                append(" • আর ${bnNum(remaining)} দিন বাকি")
            } else {
                append(" • আজ শেষ দিন")
            }
        }
        ChallengeLifecycleState.UPCOMING ->
            "শুরুর তারিখ: ${BangladeshTime.formatDisplayDate(snapshot.startDateBdt)} • মেয়াদ: ${bnNum(cfg.durationDays)} দিন"
        ChallengeLifecycleState.COMPLETED ->
            "সময়কাল: ${BangladeshTime.formatDisplayDate(snapshot.startDateBdt)} – ${BangladeshTime.formatDisplayDate(snapshot.endDateBdt)}"
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = ChallengeEngine.currentDayHeadlineBn(snapshot),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = subline,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal fun challengeLifecycleLabelBn(snapshot: ChallengeReportSnapshot): String =
    when (snapshot.lifecycleState) {
        ChallengeLifecycleState.UPCOMING -> "শুরু হতে ${bnNum(snapshot.daysUntilStart)} দিন বাকি"
        ChallengeLifecycleState.RUNNING ->
            "আজ ${ChallengeEngine.formatDayOrdinalBn(snapshot.currentDayNumber)} দিন / ${bnNum(snapshot.config.durationDays)} দিন"
        ChallengeLifecycleState.COMPLETED -> "সম্পন্ন (${bnNum(snapshot.config.durationDays)} দিন)"
    }

internal fun bnNum(v: Int): String = BangladeshTime.toBengaliDigits(v.toString())
