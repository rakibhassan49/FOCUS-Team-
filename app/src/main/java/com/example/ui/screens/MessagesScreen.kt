package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.UserProfile
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.ProfileAvatar
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusReadTickGreen
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    currentUser: UserProfile?,
    teamMembers: List<UserProfile>,
    chatThreads: List<ChatThread>,
    searchQuery: String,
    initialTargetUid: String?,
    observeMessages: (String) -> Flow<List<ChatMessage>>,
    onSendMessage: (String, String) -> Unit,
    onMarkDelivered: (String, List<ChatMessage>) -> Unit,
    onMarkRead: (String, List<ChatMessage>) -> Unit,
    onBack: () -> Unit
) {
    var activePartner by remember(initialTargetUid, teamMembers) {
        mutableStateOf(
            if (!initialTargetUid.isNullOrBlank()) {
                teamMembers.firstOrNull { it.uid == initialTargetUid }
            } else null
        )
    }

    if (activePartner != null) {
        val partner = activePartner!!
        BackHandler { activePartner = null }
        val messages by remember(partner.uid) { observeMessages(partner.uid) }
            .collectAsState(initial = emptyList())
        var inputText by remember { mutableStateOf("") }
        val listState = rememberLazyListState()

        LaunchedEffect(messages) {
            if (messages.isNotEmpty()) {
                onMarkDelivered(partner.uid, messages)
                onMarkRead(partner.uid, messages)
                listState.animateScrollToItem(messages.lastIndex)
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileAvatar(
                                photoUrl = partner.photoUrl,
                                name = partner.name,
                                size = 38.dp
                            )
                            Column {
                                Text(partner.name, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${partner.designation} • ${partner.branch.ifBlank { "FOCUS টিম" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { activePartner = null }) {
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
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isMine = msg.senderUid == currentUser?.uid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isMine) FocusIndigo else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        text = msg.text,
                                        color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Row(
                                        modifier = Modifier.align(Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val timeMs = msg.createdAt?.toDate()?.time ?: 0L
                                        if (timeMs > 0L) {
                                            Text(
                                                text = BangladeshTime.formatZonedTimeBn(BangladeshTime.epochToZoned(timeMs)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isMine) Color.White.copy(alpha = 0.75f)
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isMine) {
                                            when (msg.status) {
                                                "READ" -> Icon(
                                                    Icons.Filled.DoneAll,
                                                    contentDescription = "পড়া হয়েছে",
                                                    tint = FocusReadTickGreen,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                "DELIVERED" -> Icon(
                                                    Icons.Filled.DoneAll,
                                                    contentDescription = "ডেলিভারি হয়েছে",
                                                    tint = Color.White.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                else -> Icon(
                                                    Icons.Filled.Done,
                                                    contentDescription = "পাঠানো হয়েছে",
                                                    tint = Color.White.copy(alpha = 0.75f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FocusOutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("মেসেজ") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(partner.uid, inputText)
                                inputText = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(FocusIndigo)
                            .testTag("chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "পাঠান", tint = Color.White)
                    }
                }
            }
        }
        return
    }

    BackHandler(onBack = onBack)

    // Team Member Contact List filtered by Header Search Bar
    val filteredMembers = remember(teamMembers, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) teamMembers
        else teamMembers.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.designation.contains(q, ignoreCase = true) ||
                it.branch.contains(q, ignoreCase = true)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("মেসেজ") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (filteredMembers.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "কোনো টিম মেম্বার পাওয়া যায়নি",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "টিম মেম্বার আপনার লিডার কোড দিয়ে যুক্ত হলে এখানে তাদের সাথে সরাসরি চ্যাট করতে পারবেন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredMembers, key = { it.uid }) { member ->
                    val thread = chatThreads.firstOrNull { member.uid in it.participantUids }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activePartner = member }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProfileAvatar(
                                photoUrl = member.photoUrl,
                                name = member.name,
                                size = 48.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = thread?.lastMessage?.ifBlank { "${member.designation} • মেসেজ পাঠাতে ট্যাপ করুন" }
                                        ?: "${member.designation} • মেসেজ পাঠাতে ট্যাপ করুন",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
