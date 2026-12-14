package com.example.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.example.data.model.TeamMeeting
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedDatePickerField
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.FocusOutlinedTimePickerField
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

private data class InvitableMemberOption(
    val uid: String,
    val name: String,
    val designation: String,
    val branch: String,
    val isInOwnTeam: Boolean
)

private val MEETING_URL_REGEX = Regex(
    pattern = """((?:https?://|www\.)\S+|(?:meet\.google\.com|zoom\.us|us\d+web\.zoom\.us|teams\.microsoft\.com|meet\.jit\.si)/\S+)""",
    option = RegexOption.IGNORE_CASE
)

internal fun containsMeetingUrl(text: String): Boolean =
    MEETING_URL_REGEX.containsMatchIn(text.trim())

private fun normalizeMeetingUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('.', ',', ';', ')', ']')
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

@Composable
fun TeamMeetingsSection(
    currentUser: UserProfile?,
    teamMembers: List<UserProfile>,
    allDirectoryUsers: List<UserDirectoryEntry>,
    meetings: List<TeamMeeting>,
    isAdmin: Boolean = false,
    isCreatingMeeting: Boolean = false,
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
    ) -> Unit,
    onJoinMeeting: (String) -> Unit,
    onDeleteMeeting: (TeamMeeting) -> Unit = {}
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var currentNowBdt by remember { mutableStateOf(BangladeshTime.nowZoned()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            currentNowBdt = BangladeshTime.nowZoned()
        }
    }

    val currentUid = currentUser?.uid.orEmpty()
    val ownLeaderCount = remember(currentUser, currentUid) {
        if (currentUser == null) 0
        else buildSet {
            addAll(currentUser.ancestorUids)
            if (currentUser.uplineUid.isNotBlank()) add(currentUser.uplineUid)
            currentUser.parsedDirectLeaders().forEach { if (it.uid.isNotBlank()) add(it.uid) }
        }.count { it.isNotBlank() && it != currentUid }
    }

    if (showCreateDialog) {
        val invitableOptions = remember(teamMembers, allDirectoryUsers, currentUid) {
            val teamUids = teamMembers.mapTo(HashSet()) { it.uid }
            val byUid = linkedMapOf<String, InvitableMemberOption>()
            teamMembers.filter { it.uid.isNotBlank() && it.uid != currentUid }.forEach { m ->
                byUid[m.uid] = InvitableMemberOption(
                    uid = m.uid,
                    name = m.name,
                    designation = m.designation,
                    branch = m.branch,
                    isInOwnTeam = true
                )
            }
            allDirectoryUsers.filter { it.uid.isNotBlank() && it.uid != currentUid }.forEach { u ->
                if (!byUid.containsKey(u.uid)) {
                    byUid[u.uid] = InvitableMemberOption(
                        uid = u.uid,
                        name = u.name,
                        designation = u.designation,
                        branch = u.branch,
                        isInOwnTeam = u.uid in teamUids
                    )
                }
            }
            byUid.values.toList()
        }

        CreateMeetingFormView(
            invitableOptions = invitableOptions,
            ownTeamCount = teamMembers.count { it.uid != currentUid },
            ownLeaderCount = ownLeaderCount,
            isSubmitting = isCreatingMeeting,
            onDismiss = { if (!isCreatingMeeting) showCreateDialog = false },
            onSubmit = { title, type, desc, dateIso, timeBn, start24, place, audience, selectedUids ->
                onCreateMeeting(
                    title,
                    type,
                    desc,
                    dateIso,
                    timeBn,
                    start24,
                    place,
                    audience,
                    selectedUids
                ) {
                    showCreateDialog = false
                }
            }
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("team_create_meeting_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("নতুন মিটিং / ট্রেনিং", fontWeight = FontWeight.Bold)
            }
        }

        item {
            Text(
                text = "মিটিং ও ট্রেনিং তালিকা (${BangladeshTime.toBengaliDigits(meetings.size.toString())})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (meetings.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideoCall,
                            contentDescription = null,
                            tint = FocusIndigo.copy(alpha = 0.65f),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "এখনো কোনো মিটিং বা ট্রেনিং নির্ধারিত নেই",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(meetings, key = { it.id }) { meeting ->
                val isJoined = currentUid.isNotBlank() && currentUid in meeting.joinedUids
                val canDelete = currentUid.isNotBlank() && (meeting.organizerUid == currentUid || isAdmin)
                val joinWindow = remember(meeting.dateBdt, meeting.startTime24, meeting.timeBdt, currentNowBdt) {
                    BangladeshTime.evaluateMeetingJoinWindow(
                        dateBdt = meeting.dateBdt,
                        startTime24 = meeting.startTime24,
                        timeBdt = meeting.timeBdt,
                        now = currentNowBdt
                    )
                }
                TeamMeetingCard(
                    meeting = meeting,
                    isJoined = isJoined,
                    canDelete = canDelete,
                    joinWindow = joinWindow,
                    onJoinClick = { onJoinMeeting(meeting.id) },
                    onDeleteConfirm = { onDeleteMeeting(meeting) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TeamMeetingCard(
    meeting: TeamMeeting,
    isJoined: Boolean,
    canDelete: Boolean,
    joinWindow: BangladeshTime.MeetingJoinWindowStatus,
    onJoinClick: () -> Unit,
    onDeleteConfirm: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val typeLabel = if (meeting.meetingType == "TRAINING") "ট্রেনিং" else "মিটিং"
    val typeTint = if (meeting.meetingType == "TRAINING") FocusPurple else FocusIndigo
    val audienceLabel = when (meeting.audienceType) {
        "ALL_USERS" -> "সকলেই"
        "TEAM_AND_LEADERS" -> "টিম মেম্বার এবং টিম লিডার"
        "SELECTED" -> "নির্বাচিত সদস্য (${BangladeshTime.toBengaliDigits(meeting.invitedUids.size.toString())} জন)"
        else -> "টিম মেম্বার"
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("মিটিং / ট্রেনিং মুছে ফেলবেন?") },
            text = {
                Text("\"${meeting.title}\" তালিকা থেকে স্থায়ীভাবে মুছে ফেলা হবে।")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteConfirm()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("meeting_delete_confirm_button")
                ) {
                    Text("মুছে ফেলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.8.dp, typeTint.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (canDelete) {
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = { showDeleteConfirmDialog = true }
                    )
                } else {
                    Modifier
                }
            )
            .testTag("meeting_card_${meeting.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = typeTint.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = typeTint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = FocusCyan.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = audienceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = FocusCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = meeting.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "আয়োজক: ${meeting.organizerName} (${meeting.organizerDesignation})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = FocusOrange,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${BangladeshTime.formatDisplayDate(meeting.dateBdt)} • ${meeting.timeBdt}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (meeting.placeOrLink.isNotBlank()) {
                val hasUrl = remember(meeting.placeOrLink) { containsMeetingUrl(meeting.placeOrLink) }
                val annotatedPlace = remember(meeting.placeOrLink, hasUrl) {
                    if (!hasUrl) {
                        AnnotatedString(meeting.placeOrLink)
                    } else {
                        buildAnnotatedString {
                            var cursor = 0
                            MEETING_URL_REGEX.findAll(meeting.placeOrLink).forEach { m ->
                                if (m.range.first > cursor) {
                                    append(meeting.placeOrLink.substring(cursor, m.range.first))
                                }
                                val displayUrl = m.value
                                val normalized = normalizeMeetingUrl(displayUrl)
                                withLink(
                                    LinkAnnotation.Url(
                                        url = normalized,
                                        styles = TextLinkStyles(
                                            style = SpanStyle(
                                                color = FocusIndigo,
                                                fontWeight = FontWeight.SemiBold,
                                                textDecoration = TextDecoration.Underline
                                            )
                                        ),
                                        linkInteractionListener = {
                                            runCatching { uriHandler.openUri(normalized) }
                                        }
                                    )
                                ) {
                                    append(displayUrl)
                                }
                                cursor = m.range.last + 1
                            }
                            if (cursor < meeting.placeOrLink.length) {
                                append(meeting.placeOrLink.substring(cursor))
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = if (hasUrl) {
                        Modifier
                            .clickable {
                                val firstMatch = MEETING_URL_REGEX.find(meeting.placeOrLink)?.value
                                if (firstMatch != null) {
                                    runCatching { uriHandler.openUri(normalizeMeetingUrl(firstMatch)) }
                                }
                            }
                            .testTag("meeting_link_${meeting.id}")
                    } else {
                        Modifier
                    }
                ) {
                    Icon(
                        imageVector = if (hasUrl) Icons.Filled.Link else Icons.Filled.LocationOn,
                        contentDescription = if (hasUrl) "মিটিং লিংক খুলুন" else null,
                        tint = FocusIndigo,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = annotatedPlace,
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusIndigo
                    )
                }
            }

            if (meeting.description.isNotBlank()) {
                Text(
                    text = meeting.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val joinedCountBn = BangladeshTime.toBengaliDigits(meeting.joinedUids.size.toString())
                    Text(
                        text = "অংশগ্রহণ করেছেন: $joinedCountBn জন",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (meeting.joinedUids.isNotEmpty()) FocusIncomeGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (meeting.joinedNames.isNotEmpty()) {
                        Text(
                            text = meeting.joinedNames.joinToString(", "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isJoined) {
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("joined_meeting_${meeting.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = FocusIncomeGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("জয়েন সম্পন্ন", color = FocusIncomeGreen)
                    }
                } else {
                    Button(
                        onClick = onJoinClick,
                        enabled = joinWindow.canJoin,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                        modifier = Modifier.testTag("join_meeting_${meeting.id}")
                    ) {
                        Text("জয়েন করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!isJoined && !joinWindow.canJoin && joinWindow.reasonBn.isNotBlank()) {
                Text(
                    text = joinWindow.reasonBn,
                    style = MaterialTheme.typography.labelSmall,
                    color = FocusOrange,
                    modifier = Modifier.testTag("meeting_wait_notice_${meeting.id}")
                )
            }
        }
    }
}

@Composable
private fun CreateMeetingFormView(
    invitableOptions: List<InvitableMemberOption>,
    ownTeamCount: Int,
    ownLeaderCount: Int,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        meetingType: String,
        description: String,
        dateBdt: String,
        timeBdt: String,
        startTime24: String,
        placeOrLink: String,
        audienceType: String,
        selectedUids: List<String>
    ) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val nowBdt = remember { BangladeshTime.nowZoned() }
    var meetingType by remember { mutableStateOf("MEETING") }
    var title by remember { mutableStateOf("") }
    var dateBdt by remember { mutableStateOf(BangladeshTime.todayIso()) }
    var hour24 by remember { mutableStateOf((nowBdt.hour + 1) % 24) }
    var minute by remember { mutableStateOf(0) }
    var placeOrLink by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var audienceType by remember { mutableStateOf("MY_TEAM") }
    var memberFilter by remember { mutableStateOf("") }
    val selectedUids = remember { mutableStateListOf<String>() }
    var validationError by remember { mutableStateOf<String?>(null) }
    var localSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(isSubmitting) {
        if (!isSubmitting) {
            localSubmitting = false
        }
    }

    val submitBusy = isSubmitting || localSubmitting

    val startTime24 = remember(hour24, minute) {
        "${hour24.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }
    val timeDisplayBn = remember(hour24, minute) {
        val zoned = ZonedDateTime.of(
            BangladeshTime.todayDate(),
            LocalTime.of(hour24.coerceIn(0, 23), minute.coerceIn(0, 59)),
            BangladeshTime.BD_ZONE
        )
        BangladeshTime.formatZonedTimeBn(zoned)
    }

    val typeOptions = listOf("MEETING" to "মিটিং", "TRAINING" to "ট্রেনিং")
    val audienceOptions = listOf(
        "MY_TEAM" to "টিম মেম্বার",
        "TEAM_AND_LEADERS" to "টিম মেম্বার এবং টিম লিডার",
        "ALL_USERS" to "সকলেই",
        "SELECTED" to "নির্বাচিত সদস্য"
    )

    val filteredMembers = remember(invitableOptions, memberFilter) {
        val q = memberFilter.trim()
        if (q.isEmpty()) invitableOptions
        else invitableOptions.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.designation.contains(q, ignoreCase = true) ||
                it.branch.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "নতুন মিটিং / ট্রেনিং তৈরি",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FocusOutlinedDropdownField(
                    label = "ধরন",
                    value = typeOptions.firstOrNull { it.first == meetingType }?.second ?: "মিটিং",
                    options = typeOptions.map { it.second },
                    onOptionSelected = { label ->
                        meetingType = typeOptions.firstOrNull { it.second == label }?.first ?: "MEETING"
                    },
                    fieldTestTag = "meeting_type_dropdown",
                    modifier = Modifier.fillMaxWidth()
                )

                FocusOutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        validationError = null
                    },
                    label = { Text("শিরোনাম") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meeting_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FocusOutlinedDatePickerField(
                        label = "তারিখ",
                        isoDate = dateBdt,
                        onClick = {
                            val initial = BangladeshTime.parseIsoDate(dateBdt) ?: BangladeshTime.todayDate()
                            val dialog = DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    dateBdt = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                },
                                initial.year,
                                initial.monthValue - 1,
                                initial.dayOfMonth
                            )
                            dialog.datePicker.minDate = BangladeshTime.nowEpochMs() - 86_400_000L
                            dialog.show()
                        },
                        fieldTestTag = "meeting_date_picker",
                        modifier = Modifier.weight(1f)
                    )

                    FocusOutlinedTimePickerField(
                        label = "সময়",
                        timeDisplay = timeDisplayBn,
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    hour24 = h
                                    minute = m
                                },
                                hour24,
                                minute,
                                false
                            ).show()
                        },
                        fieldTestTag = "meeting_time_picker",
                        modifier = Modifier.weight(1f)
                    )
                }

                FocusOutlinedTextField(
                    value = placeOrLink,
                    onValueChange = { placeOrLink = it },
                    label = { Text("স্থান / মিটিং লিংক") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meeting_place_input")
                )

                FocusOutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("বিস্তারিত বিবরণ") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meeting_description_input")
                )

                FocusOutlinedDropdownField(
                    label = "কাকে আমন্ত্রণ পাঠাবেন",
                    value = audienceOptions.firstOrNull { it.first == audienceType }?.second ?: "টিম মেম্বার",
                    options = audienceOptions.map { it.second },
                    onOptionSelected = { label ->
                        audienceType = audienceOptions.firstOrNull { it.second == label }?.first ?: "MY_TEAM"
                        validationError = null
                    },
                    fieldTestTag = "meeting_audience_dropdown",
                    modifier = Modifier.fillMaxWidth()
                )

                when (audienceType) {
                    "MY_TEAM" -> {
                        Text(
                            text = "আপনার টিমের ${BangladeshTime.toBengaliDigits(ownTeamCount.toString())} জন সদস্যকে নোটিফিকেশন পাঠানো হবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    "TEAM_AND_LEADERS" -> {
                        val totalCount = ownTeamCount + ownLeaderCount
                        Text(
                            text = "আপনার টিম মেম্বার ও টিম লিডারদের (${BangladeshTime.toBengaliDigits(totalCount.toString())} জন) আমন্ত্রণ ও নোটিফিকেশন পাঠানো হবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    "ALL_USERS" -> {
                        Text(
                            text = "অ্যাপস ব্যবহারকারী সকলেই এই মিটিংয়ের আমন্ত্রণ ও নোটিফিকেশন পাবেন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    "SELECTED" -> {
                        FocusOutlinedTextField(
                            value = memberFilter,
                            onValueChange = { memberFilter = it },
                            label = { Text("সদস্য খুঁজুন") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                        ) {
                            if (filteredMembers.isEmpty()) {
                                Text(
                                    text = "নির্বাচনযোগ্য কোনো সদস্য পাওয়া যায়নি",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            } else {
                                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                    filteredMembers.forEach { member ->
                                        val checked = member.uid in selectedUids
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (checked) selectedUids.remove(member.uid)
                                                    else selectedUids.add(member.uid)
                                                    validationError = null
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                .testTag("select_member_${member.uid}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { isChecked ->
                                                    if (isChecked) {
                                                        if (member.uid !in selectedUids) selectedUids.add(member.uid)
                                                    } else {
                                                        selectedUids.remove(member.uid)
                                                    }
                                                    validationError = null
                                                }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = member.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(member.designation)
                                                        if (member.isInOwnTeam) append(" • নিজের টিম")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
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

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !submitBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("বাতিল")
                    }
                    Button(
                        onClick = {
                            if (submitBusy) return@Button
                            val cleanTitle = title.trim()
                            if (cleanTitle.isEmpty()) {
                                validationError = "মিটিং বা ট্রেনিংয়ের শিরোনাম লিখুন"
                                return@Button
                            }
                            if (audienceType == "SELECTED" && selectedUids.isEmpty()) {
                                validationError = "অন্তত একজন সদস্য নির্বাচন করুন"
                                return@Button
                            }
                            localSubmitting = true
                            onSubmit(
                                cleanTitle,
                                meetingType,
                                description,
                                dateBdt,
                                timeDisplayBn,
                                startTime24,
                                placeOrLink,
                                audienceType,
                                selectedUids.toList()
                            )
                        },
                        enabled = !submitBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("submit_meeting_button")
                    ) {
                        if (submitBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("প্রকাশ করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
