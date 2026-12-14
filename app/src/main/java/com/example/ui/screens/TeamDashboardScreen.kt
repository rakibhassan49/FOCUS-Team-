package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.ChallengeConfig
import com.example.data.model.Prospect
import com.example.data.model.TargetConfig
import com.example.data.model.TeamMeeting
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.domain.followup.FollowUpLogic
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.UnifiedProspectCard
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import com.example.ui.viewmodel.FocusViewModel
import kotlinx.coroutines.flow.Flow

private enum class TeamSectionView {
    GRID,
    MEMBERS,
    PROSPECTS,
    NEW_PROSPECTS,
    CUSTOMERS,
    CONVERSION,
    ATTENDANCE,
    FOLLOWUP,
    CALLS,
    MEETINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamDashboardScreen(
    currentUser: UserProfile?,
    allDownlines: List<UserProfile>,
    teamProspects: List<Prospect>,
    teamAttendance: List<AttendanceRecord>,
    teamActivityLogs: List<ActivityLog>,
    cycleEndDay: Int,
    searchQuery: String,
    observeMemberAttendance: (String) -> Flow<List<AttendanceRecord>>,
    onProspectClick: (Prospect) -> Unit,
    onCallRequested: (Prospect) -> Unit,
    onSendAttendanceNudge: (UserProfile) -> Unit,
    onUpdateDownlineTargets: (String, TargetConfig) -> Unit,
    onBack: () -> Unit,
    allDirectoryUsers: List<UserDirectoryEntry> = emptyList(),
    meetings: List<TeamMeeting> = emptyList(),
    onCreateMeeting: (
        title: String,
        meetingType: String,
        description: String,
        dateBdt: String,
        timeBdt: String,
        startTime24: String,
        placeOrLink: String,
        audienceType: String,
        selectedRecipientUids: List<String>,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onJoinMeeting: (String) -> Unit = {},
    onDeleteMeeting: (TeamMeeting) -> Unit = {},
    isAdmin: Boolean = false,
    isCreatingMeeting: Boolean = false,
    initialSectionIsMeetings: Boolean = false,
    onAssignDownlineChallenge: (String, ChallengeConfig) -> Unit = { _, _ -> },
    onStopDownlineChallenge: (String) -> Unit = {},
    appSettings: com.example.data.model.AppSettings? = null
) {
    val resolvedSettings = remember(appSettings, cycleEndDay) {
        appSettings ?: com.example.data.model.AppSettings(cycleEndDay = cycleEndDay.toLong())
    }
    // Recursive stack: each item is Pair(inspectedLeader, activeSectionInsideThatLeader)
    val leaderStack = remember(currentUser?.uid) {
        mutableStateListOf<UserProfile>().apply {
            if (currentUser != null) add(currentUser)
        }
    }
    var activeSection by remember(initialSectionIsMeetings) {
        mutableStateOf(if (initialSectionIsMeetings) TeamSectionView.MEETINGS else TeamSectionView.GRID)
    }
    var selectedMemberForDrill by remember { mutableStateOf<UserProfile?>(null) }
    var selectedAttendanceMember by remember { mutableStateOf<UserProfile?>(null) }
    var showTargetEditorFor by remember { mutableStateOf<UserProfile?>(null) }
    var showChallengeEditorFor by remember { mutableStateOf<UserProfile?>(null) }

    val inspectedLeader = leaderStack.lastOrNull() ?: currentUser
    val isRoot = leaderStack.size <= 1

    fun handleBack() {
        when {
            selectedAttendanceMember != null -> selectedAttendanceMember = null
            selectedMemberForDrill != null -> selectedMemberForDrill = null
            activeSection != TeamSectionView.GRID -> activeSection = TeamSectionView.GRID
            leaderStack.size > 1 -> {
                leaderStack.removeAt(leaderStack.lastIndex)
                activeSection = TeamSectionView.GRID
            }
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    // Target Editor Dialog for Leader updating a downline member's Daily/Weekly/Monthly/Yearly targets
    showTargetEditorFor?.let { targetMember ->
        val existing = targetMember.parsedTargetConfig()
        var period by remember { mutableStateOf(existing.period) }
        var inviteStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.invite.toString())) }
        var followUpStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.followUp.toString())) }
        var planShowStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.planShow.toString())) }
        var proposalStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.proposalComplete.toString())) }
        var sellStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.policySell.toString())) }
        var trainingStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.trainingMeeting.toString())) }
        var bookMinStr by remember { mutableStateOf(BangladeshTime.toBengaliDigits(existing.bookReadingMinutes.toString())) }

        fun parseIntBn(raw: String, fallback: Int): Int =
            BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }.toIntOrNull() ?: fallback

        AlertDialog(
            onDismissRequest = { showTargetEditorFor = null },
            title = { Text("${targetMember.name}-এর টার্গেট সেট করুন") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val periodOptions = listOf(
                        "DAILY" to "দৈনিক",
                        "WEEKLY" to "সাপ্তাহিক",
                        "MONTHLY" to "মাসিক",
                        "YEARLY" to "বাৎসরিক"
                    )
                    FocusOutlinedDropdownField(
                        label = "টার্গেটের ধরন",
                        value = periodOptions.firstOrNull { it.first == period }?.second ?: "দৈনিক",
                        options = periodOptions.map { it.second },
                        onOptionSelected = { selectedLabel ->
                            period = periodOptions.firstOrNull { it.second == selectedLabel }?.first ?: "DAILY"
                        },
                        fieldTestTag = "team_target_period_dropdown",
                        modifier = Modifier.fillMaxWidth()
                    )
                    TargetNumberInput("ইনভাইট", inviteStr) { inviteStr = it }
                    TargetNumberInput("ফলোআপ", followUpStr) { followUpStr = it }
                    TargetNumberInput("প্ল্যান শো", planShowStr) { planShowStr = it }
                    TargetNumberInput("প্রপোজাল কমপ্লিট", proposalStr) { proposalStr = it }
                    TargetNumberInput("পলিসি সেল", sellStr) { sellStr = it }
                    TargetNumberInput("ট্রেনিং বা মিটিং", trainingStr) { trainingStr = it }
                    TargetNumberInput("বই পড়া", bookMinStr) { bookMinStr = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cfg = TargetConfig(
                        period = period,
                        invite = parseIntBn(inviteStr, existing.invite),
                        followUp = parseIntBn(followUpStr, existing.followUp),
                        planShow = parseIntBn(planShowStr, existing.planShow),
                        proposalComplete = parseIntBn(proposalStr, existing.proposalComplete),
                        policySell = parseIntBn(sellStr, existing.policySell),
                        trainingMeeting = parseIntBn(trainingStr, existing.trainingMeeting),
                        bookReadingMinutes = parseIntBn(bookMinStr, existing.bookReadingMinutes)
                    )
                    onUpdateDownlineTargets(targetMember.uid, cfg)
                    showTargetEditorFor = null
                }) { Text("সংরক্ষণ") }
            },
            dismissButton = {
                TextButton(onClick = { showTargetEditorFor = null }) { Text("বাতিল") }
            }
        )
    }

    showChallengeEditorFor?.let { targetMember ->
        TeamLeaderChallengeDialog(
            member = targetMember,
            onConfirm = { cfg ->
                onAssignDownlineChallenge(targetMember.uid, cfg)
                showChallengeEditorFor = null
            },
            onStopChallenge = {
                onStopDownlineChallenge(targetMember.uid)
                showChallengeEditorFor = null
            },
            onDismiss = { showChallengeEditorFor = null }
        )
    }

    val leaderUid = inspectedLeader?.uid.orEmpty()
    // All members whose ancestor chain includes inspectedLeader
    val subtreeMembers = remember(allDownlines, leaderUid) {
        allDownlines.filter { leaderUid in it.ancestorUids }
    }
    val directDownlines = remember(allDownlines, leaderUid) {
        allDownlines.filter { it.uplineUid == leaderUid }
    }
    val subtreeMemberUids = remember(subtreeMembers) { subtreeMembers.map { it.uid }.toSet() }
    val scopedProspects = remember(teamProspects, subtreeMemberUids, inspectedLeader, isRoot) {
        if (isRoot) teamProspects
        else teamProspects.filter { it.ownerUid == leaderUid || it.ownerUid in subtreeMemberUids }
    }

    val todayIso = BangladeshTime.todayIso()
    val todayDate = BangladeshTime.todayDate()

    val newProspectsCycle = remember(scopedProspects, resolvedSettings) {
        scopedProspects.filter { BangladeshTime.isDateInCurrentCycle(it.createdDateBdt, resolvedSettings) }
    }
    val customersList = remember(scopedProspects) {
        scopedProspects.filter { it.status == "CUSTOMER" }
    }
    val convertedTotal = remember(scopedProspects) {
        scopedProspects.count { it.status == "CUSTOMER" || it.status == "TEAM_MEMBER" }
    }
    val conversionRate = if (scopedProspects.isEmpty()) 0.0
    else (convertedTotal.toDouble() / scopedProspects.size.toDouble()) * 100.0

    val todayFollowUpProspects = remember(scopedProspects, todayDate) {
        scopedProspects.filter { FollowUpLogic.evaluate(it, todayDate).isDueToday }
    }
    val todayCalls = remember(teamActivityLogs, subtreeMemberUids, leaderUid, todayIso, isRoot) {
        teamActivityLogs.filter {
            it.type == "CALL" && it.dateBdt == todayIso &&
                (isRoot || it.actorUid == leaderUid || it.actorUid in subtreeMemberUids)
        }
    }
    val todayAttendanceMap = remember(teamAttendance, todayIso) {
        teamAttendance.filter { it.dateBdt == todayIso }.associateBy { it.uid }
    }
    val presentMembersToday = remember(subtreeMembers, todayAttendanceMap) {
        subtreeMembers.filter { todayAttendanceMap.containsKey(it.uid) }
    }
    val absentMembersToday = remember(subtreeMembers, todayAttendanceMap) {
        subtreeMembers.filterNot { todayAttendanceMap.containsKey(it.uid) }
    }

    val topTitle = when {
        selectedAttendanceMember != null -> "${selectedAttendanceMember!!.name} — উপস্থিতি"
        selectedMemberForDrill != null -> selectedMemberForDrill!!.name
        activeSection != TeamSectionView.GRID -> when (activeSection) {
            TeamSectionView.MEMBERS -> "টিম মেম্বার"
            TeamSectionView.PROSPECTS -> "টিম প্রস্পেক্ট"
            TeamSectionView.NEW_PROSPECTS -> "নতুন প্রস্পেক্ট"
            TeamSectionView.CUSTOMERS -> "কাস্টমার"
            TeamSectionView.CONVERSION -> "কনভার্শন রেট"
            TeamSectionView.ATTENDANCE -> "আজকের উপস্থিতি"
            TeamSectionView.FOLLOWUP -> "আজকের ফলোআপ"
            TeamSectionView.CALLS -> "আজকের কল"
            TeamSectionView.MEETINGS -> "টিম মিটিং ও ট্রেনিং"
            else -> "টিম"
        }
        !isRoot -> "${inspectedLeader?.name} (টিম)"
        else -> "টিম ড্যাশবোর্ড"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(topTitle) },
                navigationIcon = {
                    IconButton(onClick = ::handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    if (!isRoot && inspectedLeader != null && selectedMemberForDrill == null && activeSection == TeamSectionView.GRID) {
                        IconButton(onClick = { showTargetEditorFor = inspectedLeader }) {
                            Icon(Icons.Filled.Edit, contentDescription = "টার্গেট পরিবর্তন করুন")
                        }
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
            // Attendance Member Monthly Detail View
            if (selectedAttendanceMember != null) {
                MemberMonthlyAttendanceDetail(
                    member = selectedAttendanceMember!!,
                    appSettings = resolvedSettings,
                    observeAttendance = observeMemberAttendance
                )
                return@Column
            }

            // Member-Specific Prospect List Drill-Down
            if (selectedMemberForDrill != null) {
                val member = selectedMemberForDrill!!
                val list = remember(scopedProspects, activeSection, member.uid, todayDate, resolvedSettings) {
                    val base = scopedProspects.filter { it.ownerUid == member.uid }
                    when (activeSection) {
                        TeamSectionView.NEW_PROSPECTS -> base.filter {
                            BangladeshTime.isDateInCurrentCycle(it.createdDateBdt, resolvedSettings)
                        }
                        TeamSectionView.CUSTOMERS -> base.filter { it.status == "CUSTOMER" }
                        TeamSectionView.FOLLOWUP -> base.filter { FollowUpLogic.evaluate(it, todayDate).isDueToday }
                        else -> base
                    }
                }
                if (list.isEmpty()) {
                    BoxEmptyMessage("এই মেম্বারের কোনো তথ্য পাওয়া যায়নি")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(list, key = { it.id }) { prospect ->
                            UnifiedProspectCard(
                                prospect = prospect,
                                isFollowUpCompletedToday = FollowUpLogic.evaluate(prospect, todayDate).isCompletedToday,
                                onCardClick = { onProspectClick(prospect) },
                                onCallRequested = onCallRequested
                            )
                        }
                    }
                }
                return@Column
            }

            when (activeSection) {
                TeamSectionView.GRID -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // When inspecting a downline leader recursively, show their profile summary + target button!
                        if (!isRoot && inspectedLeader != null) {
                            item {
                                MemberProfileHeaderCard(
                                    member = inspectedLeader,
                                    onEditTargets = { showTargetEditorFor = inspectedLeader },
                                    onEditChallenge = { showChallengeEditorFor = inspectedLeader }
                                )
                            }
                        }

                        item {
                            Text(
                                text = if (isRoot) "টিম সারসংক্ষেপ" else "${inspectedLeader?.name}-এর টিম ড্যাশবোর্ড",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // 2x2 Grid Rows
                        item {
                            TeamGridRow(
                                leftTitle = "টিম মেম্বার",
                                leftValue = BangladeshTime.toBengaliDigits(subtreeMembers.size.toString()),
                                leftIcon = Icons.Filled.Group,
                                leftTint = FocusIndigo,
                                onLeftClick = { activeSection = TeamSectionView.MEMBERS },
                                rightTitle = "প্রস্পেক্ট",
                                rightValue = BangladeshTime.toBengaliDigits(scopedProspects.size.toString()),
                                rightIcon = Icons.Filled.PersonAdd,
                                rightTint = FocusCyan,
                                onRightClick = { activeSection = TeamSectionView.PROSPECTS }
                            )
                        }
                        item {
                            TeamGridRow(
                                leftTitle = "নতুন প্রস্পেক্ট",
                                leftValue = BangladeshTime.toBengaliDigits(newProspectsCycle.size.toString()),
                                leftIcon = Icons.AutoMirrored.Filled.TrendingUp,
                                leftTint = FocusIncomeGreen,
                                onLeftClick = { activeSection = TeamSectionView.NEW_PROSPECTS },
                                rightTitle = "কাস্টমার",
                                rightValue = BangladeshTime.toBengaliDigits(customersList.size.toString()),
                                rightIcon = Icons.Filled.VerifiedUser,
                                rightTint = FocusPurple,
                                onRightClick = { activeSection = TeamSectionView.CUSTOMERS }
                            )
                        }
                        item {
                            val pctText = "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", conversionRate))}%"
                            TeamGridRow(
                                leftTitle = "কনভার্শন রেট",
                                leftValue = pctText,
                                leftIcon = Icons.Filled.Percent,
                                leftTint = FocusOrange,
                                onLeftClick = { activeSection = TeamSectionView.CONVERSION },
                                rightTitle = "উপস্থিতি",
                                rightValue = "${BangladeshTime.toBengaliDigits(presentMembersToday.size.toString())} / ${BangladeshTime.toBengaliDigits(subtreeMembers.size.toString())}",
                                rightIcon = Icons.Filled.EventAvailable,
                                rightTint = FocusIncomeGreen,
                                onRightClick = { activeSection = TeamSectionView.ATTENDANCE }
                            )
                        }
                        item {
                            TeamGridRow(
                                leftTitle = "ফলোআপ",
                                leftValue = BangladeshTime.toBengaliDigits(todayFollowUpProspects.size.toString()),
                                leftIcon = Icons.Filled.CheckCircle,
                                leftTint = FocusIndigo,
                                onLeftClick = { activeSection = TeamSectionView.FOLLOWUP },
                                rightTitle = "কল",
                                rightValue = BangladeshTime.toBengaliDigits(todayCalls.size.toString()),
                                rightIcon = Icons.AutoMirrored.Filled.PhoneCallback,
                                rightTint = FocusOrange,
                                onRightClick = { activeSection = TeamSectionView.CALLS }
                            )
                        }
                        item {
                            DashboardMetricTile(
                                title = "মিটিং ও ট্রেনিং",
                                value = "${BangladeshTime.toBengaliDigits(meetings.size.toString())} টি",
                                icon = Icons.Filled.VideoCall,
                                tint = FocusPurple,
                                onClick = { activeSection = TeamSectionView.MEETINGS },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("team_meetings_tile")
                            )
                        }
                    }
                }

                TeamSectionView.MEMBERS -> {
                    val membersToShow = remember(directDownlines, searchQuery) {
                        val q = searchQuery.trim()
                        if (q.isEmpty()) directDownlines
                        else directDownlines.filter { it.name.contains(q, true) || it.designation.contains(q, true) }
                    }
                    if (membersToShow.isEmpty()) {
                        BoxEmptyMessage("কোনো ডাউনলাইন টিম মেম্বার পাওয়া যায়নি")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(membersToShow, key = { it.uid }) { member ->
                                val subCount = allDownlines.count { member.uid in it.ancestorUids }
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            leaderStack.add(member)
                                            activeSection = TeamSectionView.GRID
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ProfileAvatar(
                                            photoUrl = member.photoUrl,
                                            name = member.name,
                                            size = 44.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(member.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${member.designation} • ${member.branch.ifBlank { "শাখা নির্ধারিত নয়" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = FocusIndigo.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = "টিম: ${BangladeshTime.toBengaliDigits(subCount.toString())} জন",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = FocusIndigo,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                TeamSectionView.PROSPECTS,
                TeamSectionView.NEW_PROSPECTS,
                TeamSectionView.CUSTOMERS,
                TeamSectionView.FOLLOWUP,
                TeamSectionView.CONVERSION,
                TeamSectionView.CALLS -> {
                    val listMembers = remember(subtreeMembers, searchQuery) {
                        val q = searchQuery.trim()
                        if (q.isEmpty()) subtreeMembers
                        else subtreeMembers.filter { it.name.contains(q, true) }
                    }
                    if (listMembers.isEmpty()) {
                        BoxEmptyMessage("কোনো টিম মেম্বার নেই")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(listMembers, key = { it.uid }) { member ->
                                val memberProspects = scopedProspects.filter { it.ownerUid == member.uid }
                                val metricText = when (activeSection) {
                                    TeamSectionView.PROSPECTS -> "${BangladeshTime.toBengaliDigits(memberProspects.size.toString())} টি"
                                    TeamSectionView.NEW_PROSPECTS -> {
                                        val c = memberProspects.count { BangladeshTime.isDateInCurrentCycle(it.createdDateBdt, resolvedSettings) }
                                        "${BangladeshTime.toBengaliDigits(c.toString())} টি"
                                    }
                                    TeamSectionView.CUSTOMERS -> {
                                        val c = memberProspects.count { it.status == "CUSTOMER" }
                                        "${BangladeshTime.toBengaliDigits(c.toString())} জন"
                                    }
                                    TeamSectionView.FOLLOWUP -> {
                                        val c = memberProspects.count { FollowUpLogic.evaluate(it, todayDate).isDueToday }
                                        "${BangladeshTime.toBengaliDigits(c.toString())} টি"
                                    }
                                    TeamSectionView.CONVERSION -> {
                                        val conv = memberProspects.count { it.status == "CUSTOMER" || it.status == "TEAM_MEMBER" }
                                        val pct = if (memberProspects.isEmpty()) 0.0 else conv * 100.0 / memberProspects.size
                                        "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", pct))}%"
                                    }
                                    TeamSectionView.CALLS -> {
                                        val c = teamActivityLogs.count { it.actorUid == member.uid && it.type == "CALL" && it.dateBdt == todayIso }
                                        "${BangladeshTime.toBengaliDigits(c.toString())} বার"
                                    }
                                    else -> ""
                                }

                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (activeSection in listOf(
                                                    TeamSectionView.PROSPECTS,
                                                    TeamSectionView.NEW_PROSPECTS,
                                                    TeamSectionView.CUSTOMERS,
                                                    TeamSectionView.FOLLOWUP
                                                )
                                            ) {
                                                selectedMemberForDrill = member
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ProfileAvatar(
                                            photoUrl = member.photoUrl,
                                            name = member.name,
                                            size = 40.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(member.designation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            text = metricText,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusIndigo
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                TeamSectionView.ATTENDANCE -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = "আজকে চেক-ইন করেছে (${BangladeshTime.toBengaliDigits(presentMembersToday.size.toString())} জন)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusIncomeGreen
                            )
                        }
                        items(presentMembersToday, key = { "present_${it.uid}" }) { member ->
                            val rec = todayAttendanceMap[member.uid]
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedAttendanceMember = member }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileAvatar(
                                        photoUrl = member.photoUrl,
                                        name = member.name,
                                        size = 40.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "চেক-ইন: ${rec?.firstCheckInTimeBdt.orEmpty()} • মোট: ${BangladeshTime.formatDurationBn(rec?.totalMinutes ?: 0L)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FocusIncomeGreen
                                        )
                                    }
                                    Text("বিস্তারিত ›", color = FocusIndigo, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "আজকে চেক-ইন করেনি (${BangladeshTime.toBengaliDigits(absentMembersToday.size.toString())} জন)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusDangerRed
                            )
                        }
                        items(absentMembersToday, key = { "absent_${it.uid}" }) { member ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedAttendanceMember = member }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileAvatar(
                                        photoUrl = member.photoUrl,
                                        name = member.name,
                                        size = 40.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("এখনো চেক-ইন করেননি", style = MaterialTheme.typography.bodySmall, color = FocusDangerRed)
                                    }
                                    IconButton(
                                        onClick = { onSendAttendanceNudge(member) },
                                        modifier = Modifier.testTag("nudge_${member.uid}")
                                    ) {
                                        Icon(
                                            Icons.Filled.NotificationsActive,
                                            contentDescription = "রিমাইন্ডার নোটিফিকেশন পাঠান",
                                            tint = FocusOrange
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                TeamSectionView.MEETINGS -> {
                    TeamMeetingsSection(
                        currentUser = currentUser,
                        teamMembers = subtreeMembers,
                        allDirectoryUsers = allDirectoryUsers,
                        meetings = meetings,
                        isAdmin = isAdmin,
                        isCreatingMeeting = isCreatingMeeting,
                        onCreateMeeting = onCreateMeeting,
                        onJoinMeeting = onJoinMeeting,
                        onDeleteMeeting = onDeleteMeeting
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberProfileHeaderCard(
    member: UserProfile,
    onEditTargets: () -> Unit,
    onEditChallenge: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(
                    photoUrl = member.photoUrl,
                    name = member.name,
                    size = 52.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(member.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${member.designation} • ${member.branch.ifBlank { "শাখা নির্ধারিত নয়" }}", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEditTargets,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("টার্গেট")
                }
                OutlinedButton(
                    onClick = onEditChallenge,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("team_member_challenge_button_${member.uid}")
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("চ্যালেঞ্জ", color = FocusIndigo)
                }
            }
            Text("ইমেইল: ${member.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("লিডার কোড: ${member.leaderCode} • জয়েনিং: ${BangladeshTime.formatDisplayDate(member.joiningDateBdt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MemberMonthlyAttendanceDetail(
    member: UserProfile,
    appSettings: com.example.data.model.AppSettings,
    observeAttendance: (String) -> Flow<List<AttendanceRecord>>
) {
    val records by remember(member.uid) { observeAttendance(member.uid) }.collectAsState(initial = emptyList())
    val currentMonthKey = BangladeshTime.currentMonthKey(appSettings)
    val monthRecords = remember(records, currentMonthKey) {
        records.filter { it.monthKey == currentMonthKey }
    }
    val recordByDate = remember(monthRecords) { monthRecords.associateBy { it.dateBdt } }

    val (cycleStart, cycleEnd) = remember(appSettings) { BangladeshTime.currentCycleRange(appSettings) }
    val today = BangladeshTime.todayDate()
    val effectiveEnd = if (today.isBefore(cycleEnd)) today else cycleEnd

    val allDates = remember(cycleStart, effectiveEnd) {
        val list = mutableListOf<java.time.LocalDate>()
        var cursor = cycleStart
        while (!cursor.isAfter(effectiveEnd)) {
            list.add(cursor)
            cursor = cursor.plusDays(1)
        }
        list.reversed()
    }
    val presentCount = monthRecords.size
    val absentCount = (allDates.size - presentCount).coerceAtLeast(0)
    val totalMinutes = monthRecords.sumOf { it.totalMinutes }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("চলতি মাসের উপস্থিতি সারসংক্ষেপ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("উপস্থিত দিন", style = MaterialTheme.typography.bodyMedium)
                        Text("${BangladeshTime.toBengaliDigits(presentCount.toString())} দিন", color = FocusIncomeGreen, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("অনুপস্থিত দিন", style = MaterialTheme.typography.bodyMedium)
                        Text("${BangladeshTime.toBengaliDigits(absentCount.toString())} দিন", color = FocusDangerRed, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("মোট কর্মঘণ্টা", style = MaterialTheme.typography.bodyMedium)
                        Text(BangladeshTime.formatDurationBn(totalMinutes), color = FocusIndigo, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(allDates, key = { BangladeshTime.formatDateIso(it) }) { date ->
            val iso = BangladeshTime.formatDateIso(date)
            val rec = recordByDate[iso]
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(BangladeshTime.formatDisplayDate(iso), fontWeight = FontWeight.SemiBold)
                        if (rec != null) {
                            Text(
                                text = "চেক-ইন: ${rec.firstCheckInTimeBdt} • ${BangladeshTime.formatDurationBn(rec.totalMinutes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (rec != null) FocusIncomeGreen.copy(alpha = 0.14f) else FocusDangerRed.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (rec != null) "উপস্থিত" else "অনুপস্থিত",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (rec != null) FocusIncomeGreen else FocusDangerRed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamGridRow(
    leftTitle: String,
    leftValue: String,
    leftIcon: ImageVector,
    leftTint: Color,
    onLeftClick: () -> Unit,
    rightTitle: String,
    rightValue: String,
    rightIcon: ImageVector,
    rightTint: Color,
    onRightClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DashboardMetricTile(
            title = leftTitle,
            value = leftValue,
            icon = leftIcon,
            tint = leftTint,
            onClick = onLeftClick,
            modifier = Modifier.weight(1f)
        )
        DashboardMetricTile(
            title = rightTitle,
            value = rightValue,
            icon = rightIcon,
            tint = rightTint,
            onClick = onRightClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun DashboardMetricTile(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tint.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TargetNumberInput(label: String, value: String, onValueChange: (String) -> Unit) {
    FocusOutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val digits = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
            onValueChange(BangladeshTime.toBengaliDigits(digits))
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun BoxEmptyMessage(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
