package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.PhoneMissed
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Close
import com.example.data.model.AppSettings
import com.example.domain.behavior.YesterdayBriefReport
import com.example.domain.navigation.InactiveAccessPolicy
import com.example.domain.update.ApkDownloadState
import com.example.domain.update.MandatoryUpdateEvaluation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange

fun placeSimPhoneCall(context: Context, rawPhone: String, hasCallPermission: Boolean) {
    val cleanNumber = BdPhoneUtils.normalize(rawPhone).ifBlank {
        BangladeshTime.toEnglishDigits(rawPhone).filter { it.isDigit() || it == '+' }
    }
    if (cleanNumber.isBlank()) return
    val action = if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
    val intent = Intent(action, Uri.parse("tel:$cleanNumber")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        // Fallback to ACTION_DIAL if direct call cannot resolve
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanNumber")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

@Composable
fun rememberSimCallDispatcher(
    onCallStarted: (Prospect, String) -> Unit
): (Prospect) -> Unit {
    val context = LocalContext.current
    var pendingCallTarget by remember { mutableStateOf<Pair<Prospect, String>?>(null) }
    var multiNumberProspect by remember { mutableStateOf<Prospect?>(null) }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingCallTarget?.let { (prospect, number) ->
            placeSimPhoneCall(context, number, granted)
            onCallStarted(prospect, number)
            pendingCallTarget = null
        }
    }

    fun startCall(prospect: Prospect, number: String) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            placeSimPhoneCall(context, number, true)
            onCallStarted(prospect, number)
        } else {
            pendingCallTarget = prospect to number
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    multiNumberProspect?.let { prospect ->
        val numbers = prospect.phones.ifEmpty { prospect.normalizedPhones }
        AlertDialog(
            onDismissRequest = { multiNumberProspect = null },
            title = { Text("কোন নাম্বারে কল করবেন?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = prospect.namePrimary,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    numbers.forEach { num ->
                        OutlinedButton(
                            onClick = {
                                multiNumberProspect = null
                                startCall(prospect, num)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, tint = FocusIncomeGreen)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(BdPhoneUtils.formatDisplay(num, displayBengali = true))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { multiNumberProspect = null }) {
                    Text("বাতিল")
                }
            }
        )
    }

    return { prospect ->
        val numbers = prospect.phones.ifEmpty { prospect.normalizedPhones }
        if (numbers.size > 1) {
            multiNumberProspect = prospect
        } else if (numbers.size == 1) {
            startCall(prospect, numbers.first())
        }
    }
}

/**
 * Ensures PostCallCommentDialog appears ONLY after leaving the app for the phone/dialer
 * (ON_STOP) and returning back to the app after the call (ON_RESUME), never immediately on tap.
 */
class CallReturnTracker {
    var awaitingCall: Pair<Prospect, String>? = null
        private set
    var hasLeftAppForCall: Boolean = false
        private set

    fun onCallStarted(prospect: Prospect, phoneNumber: String) {
        awaitingCall = prospect to phoneNumber
        hasLeftAppForCall = false
    }

    fun onAppStopped() {
        if (awaitingCall != null) {
            hasLeftAppForCall = true
        }
    }

    fun consumePendingOnResume(): Pair<Prospect, String>? {
        val target = awaitingCall
        if (target != null && hasLeftAppForCall) {
            awaitingCall = null
            hasLeftAppForCall = false
            return target
        }
        return null
    }
}

@Composable
fun PostCallCommentDialog(
    prospect: Prospect,
    calledNumber: String,
    onSave: (callOutcome: String?, comment: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedOutcome by remember(prospect.id, calledNumber) { mutableStateOf<String?>(null) }
    var comment by remember(prospect.id, calledNumber) { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 400.dp)
                .testTag("post_call_dialog")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = FocusIncomeGreen.copy(alpha = 0.14f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = null,
                            tint = FocusIncomeGreen,
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = prospect.namePrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = BdPhoneUtils.formatDisplay(calledNumber, displayBengali = true),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Two toggleable outcome buttons directly ABOVE the input field
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val spokenSelected = selectedOutcome == "কথা হয়েছে"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (spokenSelected) FocusIncomeGreen else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (spokenSelected) 1.5.dp else 1.dp,
                            color = if (spokenSelected) FocusIncomeGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedOutcome = if (spokenSelected) null else "কথা হয়েছে"
                            }
                            .testTag("post_call_spoken_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (spokenSelected) Color.White else FocusIncomeGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "কথা হয়েছে",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (spokenSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val notSpokenSelected = selectedOutcome == "কথা হয়নি"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (notSpokenSelected) FocusOrange else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (notSpokenSelected) 1.5.dp else 1.dp,
                            color = if (notSpokenSelected) FocusOrange else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedOutcome = if (notSpokenSelected) null else "কথা হয়নি"
                            }
                            .testTag("post_call_not_spoken_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PhoneMissed,
                                contentDescription = null,
                                tint = if (notSpokenSelected) Color.White else FocusOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "কথা হয়নি",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (notSpokenSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FocusOutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("মন্তব্য লিখুন") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_call_comment_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("post_call_cancel_button")
                    ) {
                        Text("বাতিল", fontWeight = FontWeight.Medium)
                    }
                    Button(
                        onClick = { onSave(selectedOutcome, comment) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("post_call_save_button")
                    ) {
                        Text("সংরক্ষণ", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsDialog(
    notifications: List<NotificationItem>,
    onMarkAllRead: () -> Unit,
    onDeleteAll: () -> Unit,
    onDeleteNotification: (NotificationItem) -> Unit = {},
    onNotificationClick: (NotificationItem) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("নোটিফিকেশন", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "বন্ধ করুন")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notif_mark_all_read")
                    ) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("সব পড়া হয়েছে", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onDeleteAll,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notif_delete_all")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = FocusDangerRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("সব ডিলিট", style = MaterialTheme.typography.labelSmall, color = FocusDangerRed)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (notifications.isEmpty()) {
                    Text(
                        text = "কোনো নোটিফিকেশন নেই।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notifications, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (item.isRead) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                else FocusIndigo.copy(alpha = 0.1f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onNotificationClick(item) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = item.body,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteNotification(item) },
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("dialog_notif_delete_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "নোটিফিকেশন ডিলিট",
                                            tint = FocusDangerRed.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
        }
    )
}

@Composable
fun YesterdayBriefReportDialog(
    report: YesterdayBriefReport,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("yesterday_brief_report_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.Summarize,
                contentDescription = null,
                tint = FocusIndigo,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "গতকালের সংক্ষিপ্ত রিপোর্ট",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (report.dateIso.isNotBlank()) {
                    Text(
                        text = BangladeshTime.formatDisplayDate(report.dateIso),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (report.items.isEmpty()) {
                    Text(
                        text = "গতকাল কোনো কার্যক্রম রেকর্ড করা হয়নি।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    report.items.forEach { metric ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(0.5.dp, FocusIndigo.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("yesterday_report_row_${metric.key}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = metric.labelBn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = FocusIncomeGreen.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = metric.valueBn,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusIncomeGreen,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("yesterday_report_close_button")
            ) {
                Text("ঠিক আছে")
            }
        }
    )
}

data class DrawerMenuEntry(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun RightMenuDrawerSheet(
    currentRoute: String,
    isAdmin: Boolean,
    isAccountActive: Boolean = true,
    hasPendingAppUpdate: Boolean = false,
    challengeDayBadge: String? = null,
    onNavigate: (String) -> Unit,
    onCheckUpdate: () -> Unit = {},
    onShareApk: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val items = buildList {
        add(DrawerMenuEntry("home", "হোম", Icons.Filled.Home))
        add(DrawerMenuEntry("add_prospect", "যুক্ত করুন", Icons.Filled.PersonAdd))
        add(DrawerMenuEntry("profile", "প্রোফাইল", Icons.Filled.Person))
        add(DrawerMenuEntry("team", "টিম", Icons.Filled.Groups))
        add(DrawerMenuEntry("dashboard", "ড্যাশবোর্ড", Icons.Filled.Dashboard))
        add(DrawerMenuEntry("challenge", "চ্যালেঞ্জ", Icons.Filled.EmojiEvents))
        add(DrawerMenuEntry("messages", "মেসেজ", Icons.Filled.Mail))
        add(DrawerMenuEntry("calculator", "ক্যালকুলেটর", Icons.Filled.Calculate))
        add(DrawerMenuEntry("policy_search", "পলিসি অনুসন্ধান", Icons.Filled.Policy))
        add(DrawerMenuEntry("inventory", "ইনভেন্টরি", Icons.Filled.Inventory2))
        add(DrawerMenuEntry("school", "স্কুল", Icons.Filled.School))
        add(DrawerMenuEntry("news", "গার্ডিয়ান নিউজ", Icons.Filled.Newspaper))
        if (isAdmin) {
            add(DrawerMenuEntry("admin", "অ্যাডভান্স (এডমিন)", Icons.Filled.AdminPanelSettings))
        }
    }

    Surface(
        modifier = Modifier
            .width(220.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEach { entry ->
                val selected = currentRoute == entry.route
                val locked = !InactiveAccessPolicy.canNavigate(isAccountActive, entry.route)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) FocusIndigo.copy(alpha = 0.12f) else Color.Transparent
                        )
                        .clickable { onNavigate(entry.route) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("drawer_item_${entry.route}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = when {
                            selected -> FocusIndigo
                            locked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            selected -> FocusIndigo
                            locked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!locked && entry.route == "challenge" && !challengeDayBadge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = FocusIncomeGreen.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = challengeDayBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusIncomeGreen,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                    .testTag("drawer_challenge_day_badge")
                            )
                        }
                    }
                    if (locked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "লিডার কোড প্রয়োজন",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .size(14.dp)
                                .testTag("drawer_lock_${entry.route}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = onCheckUpdate,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (hasPendingAppUpdate) 1.5.dp else 1.dp,
                    color = if (hasPendingAppUpdate) FocusOrange else FocusIndigo.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("drawer_update_app")
            ) {
                Icon(
                    Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = if (hasPendingAppUpdate) FocusOrange else FocusIndigo,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "আপডেট করুন",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasPendingAppUpdate) FocusOrange else FocusIndigo,
                    fontWeight = if (hasPendingAppUpdate) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasPendingAppUpdate) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = FocusOrange,
                        modifier = Modifier.size(7.dp)
                    ) {}
                }
            }

            OutlinedButton(
                onClick = onShareApk,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("drawer_share_apk")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = FocusIncomeGreen, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "অ্যাপ শেয়ার (APK)",
                    style = MaterialTheme.typography.labelMedium,
                    color = FocusIncomeGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onSignOut,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
            ) {
                Text(
                    text = "সাইন আউট",
                    style = MaterialTheme.typography.labelMedium,
                    color = FocusDangerRed
                )
            }
        }
    }
}

@Composable
fun NotificationDetailDialog(
    notification: NotificationItem,
    onNavigateToTarget: (NotificationItem) -> Unit,
    onDismiss: () -> Unit
) {
    val actionLabel = when (notification.targetRoute) {
        "yesterday_report" -> "সংক্ষিপ্ত রিপোর্ট দেখুন"
        "school_tip" -> "টিপস পড়ুন"
        "app_update" -> "এখনই আপডেট করুন"
        "meeting" -> "মিটিং বিবরণ দেখুন"
        "messages" -> "মেসেজ খুলুন"
        "add_prospect" -> "প্রসপেক্ট পেজে যান"
        "dashboard" -> "ড্যাশবোর্ড দেখুন"
        "profile" -> "প্রোফাইল খুলুন"
        "challenge" -> "চ্যালেঞ্জ দেখুন"
        else -> "বিস্তারিত পেজে যান"
    }
    val timeLabel = remember(notification.createdAt) {
        val ms = notification.createdAt?.toDate()?.time ?: 0L
        if (ms > 0L) BangladeshTime.formatEpochDateTimeBn(ms) else ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
                .testTag("notif_detail_popup_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = FocusIndigo.copy(alpha = 0.14f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = FocusIndigo,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "নোটিফিকেশন বিবরণ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (timeLabel.isNotBlank()) {
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("notif_detail_popup_close_icon")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "বন্ধ করুন")
                    }
                }

                // Tapping this card immediately performs Step 2 (opens the target section/dialog)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                    ),
                    border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNavigateToTarget(notification) }
                        .testTag("notif_detail_popup_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = notification.title.ifBlank { "বিজ্ঞপ্তি" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (notification.senderName.isNotBlank()) {
                            Text(
                                text = "প্রেরক: ${notification.senderName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FocusIndigo,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (notification.body.isNotBlank()) {
                            Text(
                                text = notification.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "মূল অংশে যেতে এখানে ট্যাপ করুন",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusIndigo
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = FocusIndigo,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_detail_popup_close")
                    ) {
                        Text("বন্ধ করুন")
                    }
                    Button(
                        onClick = { onNavigateToTarget(notification) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_detail_popup_action")
                    ) {
                        Text(actionLabel, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatApkMegabytesBn(bytes: Long): String {
    if (bytes <= 0L) return "০"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    val rounded = String.format(java.util.Locale.US, "%.1f", mb)
    return BangladeshTime.toBengaliDigits(rounded)
}

@Composable
private fun ApkDownloadProgressContent(
    appSettings: AppSettings,
    downloadState: ApkDownloadState,
    currentVersionName: String,
    mandatoryEval: MandatoryUpdateEvaluation,
    onStartDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit
) {
    val latestVer = appSettings.latestVersionName.ifBlank {
        BangladeshTime.toBengaliDigits(appSettings.latestVersionCode.toString())
    }
    val curVer = BangladeshTime.toBengaliDigits(currentVersionName)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = FocusIndigo.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "বর্তমান ভার্সন: v$curVer → নতুন ভার্সন: v$latestVer",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = FocusIndigo
                )
                if (mandatoryEval.isMandatory && mandatoryEval.isUpdatePending) {
                    val dayMsg = if (mandatoryEval.isHardLocked) {
                        "৭ দিনের সময়সীমা শেষ — আপডেট বাধ্যতামূলক"
                    } else {
                        "বাধ্যতামূলক আপডেট • বাকি ${BangladeshTime.toBengaliDigits(mandatoryEval.remainingDays.toString())} দিন"
                    }
                    Text(
                        text = dayMsg,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = FocusDangerRed
                    )
                }
            }
        }

        if (appSettings.releaseNotes.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "নতুন আপডেটে কী কী এসেছে:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = appSettings.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (downloadState) {
            ApkDownloadState.Idle -> {
                Button(
                    onClick = onStartDownload,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("apk_update_start_download_btn")
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ডাউনলোড ও আপডেট করুন", fontWeight = FontWeight.Bold)
                }
            }
            is ApkDownloadState.Downloading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apk_update_downloading_box"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pctText = if (downloadState.percent >= 0 && downloadState.totalBytes > 0L) {
                        "${BangladeshTime.toBengaliDigits(downloadState.percent.toString())}%"
                    } else {
                        "ডাউনলোড হচ্ছে..."
                    }
                    val sizeText = if (downloadState.totalBytes > 0L) {
                        "${formatApkMegabytesBn(downloadState.downloadedBytes)} / ${formatApkMegabytesBn(downloadState.totalBytes)} MB"
                    } else {
                        "${formatApkMegabytesBn(downloadState.downloadedBytes)} MB"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "APK ডাউনলোড হচ্ছে ($pctText)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (downloadState.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { (downloadState.percent.coerceIn(0, 100)) / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
            is ApkDownloadState.AwaitingInstallPermission -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("apk_update_permission_box")
                ) {
                    Text(
                        text = "APK ডাউনলোড সম্পন্ন হয়েছে! স্বয়ংক্রিয় ইনস্টল শুরু করতে 'অজানা অ্যাপস ইনস্টল' অনুমতি দিন।",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusOrange
                    )
                    Button(
                        onClick = onOpenInstallPermission,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FocusOrange),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("apk_update_grant_permission_btn")
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ইনস্টল অনুমতি দিন", fontWeight = FontWeight.Bold)
                    }
                }
            }
            is ApkDownloadState.Installing -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apk_update_installing_box"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = downloadState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = FocusIncomeGreen
                        )
                    }
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }
            is ApkDownloadState.Failed -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = downloadState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusDangerRed
                    )
                    Button(
                        onClick = onStartDownload,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("apk_update_retry_btn")
                    ) {
                        Text("আবার ডাউনলোড করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ApkUpdateProgressDialog(
    appSettings: AppSettings,
    downloadState: ApkDownloadState,
    currentVersionName: String,
    mandatoryEval: MandatoryUpdateEvaluation,
    onStartDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (downloadState !is ApkDownloadState.Downloading) onDismiss()
        },
        modifier = Modifier.testTag("apk_update_progress_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = FocusIndigo,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "অ্যাপ আপডেট করুন",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            ApkDownloadProgressContent(
                appSettings = appSettings,
                downloadState = downloadState,
                currentVersionName = currentVersionName,
                mandatoryEval = mandatoryEval,
                onStartDownload = onStartDownload,
                onOpenInstallPermission = onOpenInstallPermission
            )
        },
        confirmButton = {
            if (downloadState !is ApkDownloadState.Downloading) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("apk_update_dialog_close")
                ) {
                    Text("বন্ধ করুন")
                }
            }
        }
    )
}

@Composable
fun MandatoryUpdateGateScreen(
    appSettings: AppSettings,
    downloadState: ApkDownloadState,
    currentVersionName: String,
    mandatoryEval: MandatoryUpdateEvaluation,
    onStartDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit
) {
    BackHandler(enabled = true) {
        // Non-dismissible until user updates the app after 7-day mandatory deadline
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("mandatory_update_lock_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, FocusDangerRed.copy(alpha = 0.45f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = FocusDangerRed.copy(alpha = 0.14f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "বাধ্যতামূলক আপডেট প্রয়োজন",
                            tint = FocusDangerRed,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Text(
                        text = "জরুরি অ্যাপ আপডেট প্রয়োজন",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = FocusDangerRed
                    )
                    Text(
                        text = "বাধ্যতামূলক আপডেট প্রকাশের ৭ দিন পূর্ণ হয়ে গেছে। আপনার সকল তথ্য নিরাপদ রাখতে এবং অ্যাপ চালু করতে অনুগ্রহ করে এখনই নতুন ভার্সন ডাউনলোড ও আপডেট করুন।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ApkDownloadProgressContent(
                        appSettings = appSettings,
                        downloadState = downloadState,
                        currentVersionName = currentVersionName,
                        mandatoryEval = mandatoryEval,
                        onStartDownload = onStartDownload,
                        onOpenInstallPermission = onOpenInstallPermission
                    )
                }
            }
        }
    }
}

