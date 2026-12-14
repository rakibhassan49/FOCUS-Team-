package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LinearProgressIndicator
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.backup.BackupSummary
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.navigation.BottomNavOption
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.widget.FocusChallengeWidgetProvider
import com.example.widget.FocusCompactWidgetProvider
import com.example.widget.FocusStatusWidgetProvider
import com.example.widget.WidgetStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    customRoutes: List<String>,
    isAdmin: Boolean,
    onUpdateCustomRoutes: (List<String>) -> Unit,
    onResetDefault: () -> Unit,
    onBack: () -> Unit,
    prospectCount: Int = 0,
    activityLogCount: Int = 0,
    attendanceCount: Int = 0,
    lastBackupAtBdt: String = "",
    onBuildBackupJson: (suspend () -> String)? = null,
    onInspectBackupJson: ((String) -> Result<BackupSummary>)? = null,
    onRestoreBackupJson: (suspend (String) -> Result<BackupSummary>)? = null,
    onSyncAllContactsNow: (suspend () -> Int)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val sanitizedCustom = remember(customRoutes, isAdmin) {
        BottomNavConfig.sanitizeCustomRoutes(customRoutes, isAdmin)
    }
    val resolvedOptions = remember(sanitizedCustom, isAdmin) {
        BottomNavConfig.resolveOptions(sanitizedCustom, isAdmin)
    }
    val availableMenuOptions = remember(isAdmin) {
        BottomNavConfig.selectableOptions(isAdmin)
    }
    val customOptionsMap = remember(availableMenuOptions) {
        availableMenuOptions.associateBy { it.route }
    }

    // null = closed; -1 = adding new slot via '+'; >= 0 = editing existing custom slot index
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    var backupBusy by remember { mutableStateOf(false) }
    var contactsSyncBusy by remember { mutableStateOf(false) }
    var permRevision by remember { mutableIntStateOf(0) }
    var selectedWidgetStyle by remember { mutableStateOf(WidgetStyle.CLASSIC) }
    var showWidgetGuideDialog by remember { mutableStateOf(false) }
    var pendingRestoreRawJson by remember { mutableStateOf<String?>(null) }
    var pendingRestoreSummary by remember { mutableStateOf<BackupSummary?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permRevision += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permRevision += 1
        if (results.values.all { it }) {
            scope.launch {
                contactsSyncBusy = true
                val synced = onSyncAllContactsNow?.invoke() ?: 0
                contactsSyncBusy = false
                onShowMessage(
                    if (synced > 0) {
                        "${BangladeshTime.toBengaliDigits(synced.toString())}টি প্রস্পেক্ট ফোনের কন্টাক্ট লিস্টে সেভ হয়েছে"
                    } else {
                        "সকল প্রস্পেক্ট ফোনের কন্টাক্ট লিস্টে সিঙ্ক রয়েছে"
                    }
                )
            }
        } else {
            onShowMessage("প্রস্পেক্ট কন্টাক্টে সেভ করতে কন্টাক্ট অনুমতি দেওয়া প্রয়োজন")
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null || onBuildBackupJson == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
            try {
                val jsonText = onBuildBackupJson()
                val writeOk = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(jsonText.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: throw IllegalStateException("ফাইলে লেখা যায়নি")
                    }
                }
                if (writeOk.isSuccess) {
                    onShowMessage("সম্পূর্ণ ব্যাকআপ সফলভাবে সংরক্ষণ হয়েছে")
                } else {
                    onShowMessage("ব্যাকআপ সংরক্ষণে সমস্যা হয়েছে: ${writeOk.exceptionOrNull()?.message.orEmpty()}")
                }
            } catch (e: Exception) {
                onShowMessage("ব্যাকআপ তৈরি ব্যর্থ হয়েছে: ${e.message.orEmpty()}")
            } finally {
                backupBusy = false
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null || onInspectBackupJson == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
            try {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: throw IllegalStateException("ফাইল পড়া যায়নি")
                    }
                }
                val rawText = readResult.getOrElse { err ->
                    onShowMessage("ফাইল পড়তে সমস্যা হয়েছে: ${err.message.orEmpty()}")
                    return@launch
                }
                val parsed = onInspectBackupJson(rawText)
                if (parsed.isSuccess) {
                    pendingRestoreRawJson = rawText
                    pendingRestoreSummary = parsed.getOrThrow()
                } else {
                    onShowMessage(parsed.exceptionOrNull()?.message ?: "সঠিক ব্যাকআপ ফাইল নয়")
                }
            } finally {
                backupBusy = false
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("প্রোফাইল সেটিংস", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Card 1: Inline Bottom Navigation Customization
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = FocusIndigo.copy(alpha = 0.14f)
                                ) {
                                    Icon(
                                        Icons.Filled.Settings,
                                        contentDescription = null,
                                        tint = FocusIndigo,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "বটম নেভিগেশন কাস্টমাইজেশন",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "৩ থেকে ৫টি বাটন (${BangladeshTime.toBengaliDigits(resolvedOptions.size.toString())}টি সক্রিয়)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            OutlinedButton(
                                onClick = onResetDefault,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_reset_bottom_nav_button")
                            ) {
                                Icon(
                                    Icons.Filled.RestartAlt,
                                    contentDescription = "রিসেট",
                                    tint = FocusIndigo,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "রিসেট",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FocusIndigo
                                )
                            }
                        }

                        // Interactive Bottom Navigation Bar
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_bottom_preview")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Fixed Slots: হোম, যুক্ত করুন
                                BottomNavConfig.FIXED_OPTIONS.forEach { fixedOpt ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .padding(horizontal = 2.dp, vertical = 6.dp)
                                            .testTag("settings_fixed_slot_${fixedOpt.route}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = fixedOpt.icon,
                                                contentDescription = fixedOpt.label,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = fixedOpt.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Customizable Slots (Slot 3 = প্রোফাইল by default, plus up to 2 extra slots)
                                sanitizedCustom.forEachIndexed { idx, routeKey ->
                                    val opt = customOptionsMap[routeKey] ?: BottomNavOption(
                                        route = routeKey,
                                        label = routeKey,
                                        icon = Icons.Filled.Settings
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 60.dp)
                                            .clickable { editingSlotIndex = idx }
                                            .testTag("settings_custom_slot_$idx")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(FocusIndigo.copy(alpha = 0.14f))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = opt.icon,
                                                    contentDescription = "${opt.label} পরিবর্তন করুন",
                                                    tint = FocusIndigo,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = opt.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FocusIndigo,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = null,
                                                    tint = FocusIndigo,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // '+' Slot shown directly in bar while total buttons < 5
                                if (sanitizedCustom.size < BottomNavConfig.MAX_CUSTOM_ITEMS) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = FocusIncomeGreen.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .weight(0.75f)
                                            .heightIn(min = 60.dp)
                                            .clickable { editingSlotIndex = -1 }
                                            .testTag("settings_add_bottom_slot_button")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = "নতুন বাটন যোগ করুন",
                                                tint = FocusIncomeGreen,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Text(
                                                text = "যোগ",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusIncomeGreen,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "যেকোনো কাস্টম বাটনে ট্যাপ করে মেনু পরিবর্তন, অবস্থান বদল বা সরিয়ে ফেলতে পারবেন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Card 2: Complete Offline + Online Backup & Restore
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.4f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_backup_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusIncomeGreen.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    Icons.Filled.Backup,
                                    contentDescription = null,
                                    tint = FocusIncomeGreen,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ব্যাকআপ এবং রিস্টোর",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "অফলাইন ও অনলাইনের সকল প্রস্পেক্ট, কল, ইতিহাস, উপস্থিতি, প্রোফাইল ও সেটিংস সংরক্ষণ করুন",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "বর্তমান তথ্য: প্রস্পেক্ট ${BangladeshTime.toBengaliDigits(prospectCount.toString())}টি • কল ও কার্যক্রম ${BangladeshTime.toBengaliDigits(activityLogCount.toString())}টি • উপস্থিতি ${BangladeshTime.toBengaliDigits(attendanceCount.toString())}দিন",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (lastBackupAtBdt.isNotBlank()) {
                                    Text(
                                        text = "সর্বশেষ ব্যাকআপ: $lastBackupAtBdt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FocusIncomeGreen,
                                        modifier = Modifier.testTag("settings_last_backup_text")
                                    )
                                }
                            }
                        }

                        if (backupBusy) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "প্রক্রিয়া চলছে...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (onBuildBackupJson != null) {
                                        val fileName = "FOCUS_Backup_${BangladeshTime.todayIso()}.json"
                                        createBackupLauncher.launch(fileName)
                                    }
                                },
                                enabled = !backupBusy && onBuildBackupJson != null,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_create_backup_button")
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ব্যাকআপ তৈরি করুন",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (onInspectBackupJson != null && onRestoreBackupJson != null) {
                                        restoreBackupLauncher.launch(
                                            arrayOf("application/json", "text/plain", "*/*")
                                        )
                                    }
                                },
                                enabled = !backupBusy && onInspectBackupJson != null && onRestoreBackupJson != null,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_restore_backup_button")
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "রিস্টোর করুন",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FocusIndigo,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Card 3: Home Screen Widget & Auto Contacts Sync
                val hasContactsPerm = remember(permRevision) {
                    PhoneContactsSyncManager.hasContactsPermission(context)
                }
                val installedWidgetCount = remember(permRevision) {
                    FocusStatusWidgetProvider.getTotalInstalledWidgetCount(context)
                }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.42f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_widget_contacts_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusOrange.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    Icons.Filled.Widgets,
                                    contentDescription = null,
                                    tint = FocusOrange,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "হোম স্ক্রিন উইজেড ও কন্টাক্ট সিঙ্ক",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "ব্যাকগ্রাউন্ডবিহীন স্বচ্ছ ও বোল্ড ৩টি স্টাইল, সরাসরি চেক-ইন এবং অটো কন্টাক্ট সেভ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // 3 Selectable Transparent Bold Widget Styles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val styles = listOf(
                                Triple(WidgetStyle.CLASSIC, "ক্লাসিক (৪×২)", "ব্যাকগ্রাউন্ডহীন বোল্ড"),
                                Triple(WidgetStyle.COMPACT, "কম্প্যাক্ট (৪×১)", "মিনি ১-সারি"),
                                Triple(WidgetStyle.CHALLENGE, "চ্যালেঞ্জ (৪×২)", "প্রগতি বারসহ")
                            )
                            styles.forEach { (style, title, sub) ->
                                val isSelected = selectedWidgetStyle == style
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) FocusIndigo.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .clickable { selectedWidgetStyle = style }
                                        .testTag("settings_widget_style_${style.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) FocusIndigo else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Live Transparent Bold Wallpaper Simulation Preview
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFF0F2027),
                                            Color(0xFF203A43),
                                            Color(0xFF2C5364)
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("settings_widget_live_preview")
                        ) {
                            val shadowStyle = Shadow(
                                color = Color(0xCC000000),
                                offset = Offset(1f, 2f),
                                blurRadius = 4f
                            )
                            when (selectedWidgetStyle) {
                                WidgetStyle.CLASSIC -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "আজকের টার্গেট • ৮০%",
                                                style = MaterialTheme.typography.titleSmall.copy(shadow = shadowStyle),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "আজ বাকি ২ টি প্রস্পেক্ট",
                                                style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF69F0AE),
                                                maxLines = 1
                                            )
                                            LinearProgressIndicator(
                                                progress = { 0.8f },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(4.dp)),
                                                color = Color(0xFF2E7D32),
                                                trackColor = Color.White.copy(alpha = 0.25f)
                                            )
                                            Text(
                                                text = "আজকের কাজ — প্রস্পেক্ট: ৮/১০",
                                                style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF2E7D32)
                                        ) {
                                            Text(
                                                text = "চেক আউট",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                                WidgetStyle.COMPACT -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "আজকের টার্গেট • ৮০%",
                                                style = MaterialTheme.typography.titleSmall.copy(shadow = shadowStyle),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "আজকের কাজ — প্রস্পেক্ট: ৮/১০",
                                                style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFE3F2FD),
                                                maxLines = 1
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF3949AB)
                                        ) {
                                            Text(
                                                text = "চেক ইন",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                            )
                                        }
                                    }
                                }
                                WidgetStyle.CHALLENGE -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            ) {
                                                Text(
                                                    text = "চ্যালেঞ্জ ১২তম দিন • অগ্রগতি ৭৫%",
                                                    style = MaterialTheme.typography.titleSmall.copy(shadow = shadowStyle),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "চ্যালেঞ্জ চলমান • আজ বাকি ২ টি",
                                                    style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF69F0AE),
                                                    maxLines = 1
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = Color(0xFFFB8C00)
                                            ) {
                                                Text(
                                                    text = "চেক ইন",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { 0.75f },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                            color = Color(0xFF69F0AE),
                                            trackColor = Color.White.copy(alpha = 0.25f)
                                        )
                                        Text(
                                            text = "আজকের কাজ — প্রস্পেক্ট: ৮/১০ • প্ল্যান: ২/৩",
                                            style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (installedWidgetCount > 0) {
                                        "উইজেড স্ট্যাটাস: হোম স্ক্রিনে ${BangladeshTime.toBengaliDigits(installedWidgetCount.toString())}টি সক্রিয় আছে"
                                    } else {
                                        "উইজেড স্ট্যাটাস: এখনো হোম স্ক্রিনে যুক্ত করা হয়নি"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (installedWidgetCount > 0) FocusIncomeGreen else FocusOrange,
                                    modifier = Modifier.testTag("settings_widget_status_text")
                                )
                                Text(
                                    text = if (hasContactsPerm) {
                                        "কন্টাক্ট সিঙ্ক: অনুমতি সক্রিয় (মোট ${BangladeshTime.toBengaliDigits(prospectCount.toString())}টি প্রস্পেক্ট)"
                                    } else {
                                        "কন্টাক্ট সিঙ্ক: ফোনে সেভ করতে কন্টাক্ট অনুমতি প্রয়োজন"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasContactsPerm) FocusIndigo else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("settings_contacts_status_text")
                                )
                            }
                        }

                        Button(
                            onClick = {
                                FocusStatusWidgetProvider.refreshAllWidgets(context.applicationContext)
                                val mgr = AppWidgetManager.getInstance(context)
                                val providerCls = when (selectedWidgetStyle) {
                                    WidgetStyle.CLASSIC -> FocusStatusWidgetProvider::class.java
                                    WidgetStyle.COMPACT -> FocusCompactWidgetProvider::class.java
                                    WidgetStyle.CHALLENGE -> FocusChallengeWidgetProvider::class.java
                                }
                                val provider = ComponentName(context, providerCls)
                                val requested = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                    mgr?.isRequestPinAppWidgetSupported == true
                                ) {
                                    runCatching { mgr.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
                                } else {
                                    false
                                }
                                permRevision += 1
                                if (requested) {
                                    onShowMessage("হোম স্ক্রিনে উইজেড যুক্ত করার অনুরোধ পাঠানো হয়েছে")
                                } else {
                                    showWidgetGuideDialog = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_pin_widget_button")
                        ) {
                            Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "হোম স্ক্রিনে উইজেড যুক্ত করুন",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (!PhoneContactsSyncManager.hasContactsPermission(context)) {
                                    contactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
                                } else {
                                    scope.launch {
                                        contactsSyncBusy = true
                                        val synced = onSyncAllContactsNow?.invoke() ?: 0
                                        contactsSyncBusy = false
                                        permRevision += 1
                                        onShowMessage(
                                            if (synced > 0) {
                                                "${BangladeshTime.toBengaliDigits(synced.toString())}টি প্রস্পেক্ট কন্টাক্ট লিস্টে সেভ/আপডেট হয়েছে"
                                            } else {
                                                "সকল প্রস্পেক্ট কন্টাক্ট লিস্টে আপ-টু-ডেট আছে"
                                            }
                                        )
                                    }
                                }
                            },
                            enabled = !contactsSyncBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_sync_contacts_button")
                        ) {
                            Icon(
                                imageVector = if (hasContactsPerm) Icons.Filled.Sync else Icons.Filled.Contacts,
                                contentDescription = null,
                                tint = FocusIncomeGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (contactsSyncBusy) {
                                    "কন্টাক্ট সিঙ্ক হচ্ছে..."
                                } else if (hasContactsPerm) {
                                    "সব প্রস্পেক্ট কন্টাক্টে সেভ ও যাচাই করুন"
                                } else {
                                    "কন্টাক্ট অনুমতি দিন ও সব প্রস্পেক্ট সেভ করুন"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = FocusIncomeGreen
                            )
                        }
                    }
                }

                // Card 4: Automatic Zero-Approval Background Auto-Start Engine
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.4f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_autostart_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FocusIncomeGreen.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = FocusIncomeGreen,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "স্বয়ংক্রিয় অটো-স্টার্ট ও ব্যাকগ্রাউন্ড সিস্টেম",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "অ্যাপ বন্ধ থাকলেও কোনো বাড়তি অনুমোদন ছাড়াই বুট-স্টার্ট, ডোজ-প্রুফ অ্যালার্ম ও ১৫ মিনিটের ওয়াচডগ দিয়ে সময়মতো সব নোটিফিকেশন ও সিঙ্ক নিজে থেকেই চালু থাকে",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FocusIncomeGreen.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "ব্যাকগ্রাউন্ড অটো-স্টার্ট: স্বয়ংক্রিয়ভাবে সক্রিয় ✓ (অনুমোদনের প্রয়োজন নেই)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = FocusIncomeGreen,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("settings_autostart_status_text")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showWidgetGuideDialog) {
        AlertDialog(
            onDismissRequest = { showWidgetGuideDialog = false },
            title = { Text("হোম স্ক্রিনে উইজেড যুক্ত করার নিয়ম", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "১. আপনার ফোনের হোম স্ক্রিনের ফাঁকা জায়গায় কিছুক্ষণ চেপে ধরুন।\n" +
                        "২. নিচে বা উপরে 'Widgets' অপশনে ট্যাপ করুন।\n" +
                        "৩. তালিকা থেকে 'FOCUS' খুঁজে পছন্দের স্টাইল ('FOCUS ক্লাসিক (স্বচ্ছ ও বোল্ড)', 'FOCUS কম্প্যাক্ট মিনি' বা 'FOCUS চ্যালেঞ্জ ও টার্গেট') টেনে হোম স্ক্রিনে বসান।"
                )
            },
            confirmButton = {
                Button(onClick = { showWidgetGuideDialog = false }) {
                    Text("বুঝেছি")
                }
            }
        )
    }

    // Menu Destination Picker & Slot Management Dialog
    editingSlotIndex?.let { targetIdx ->
        val currentRoute = sanitizedCustom.getOrNull(targetIdx)
        val currentLabel = currentRoute?.let { customOptionsMap[it]?.label ?: it }
        AlertDialog(
            onDismissRequest = { editingSlotIndex = null },
            title = {
                Text(
                    text = if (targetIdx == -1) "নতুন বাটন যোগ করুন" else "বাটন পরিবর্তন: ${currentLabel.orEmpty()}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (targetIdx >= 0 && sanitizedCustom.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (targetIdx > 0) {
                                        val updated = sanitizedCustom.toMutableList()
                                        val tmp = updated[targetIdx - 1]
                                        updated[targetIdx - 1] = updated[targetIdx]
                                        updated[targetIdx] = tmp
                                        onUpdateCustomRoutes(updated)
                                        editingSlotIndex = targetIdx - 1
                                    }
                                },
                                enabled = targetIdx > 0,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_move_up_$targetIdx")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("বামে নিন", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    if (targetIdx < sanitizedCustom.lastIndex) {
                                        val updated = sanitizedCustom.toMutableList()
                                        val tmp = updated[targetIdx + 1]
                                        updated[targetIdx + 1] = updated[targetIdx]
                                        updated[targetIdx] = tmp
                                        onUpdateCustomRoutes(updated)
                                        editingSlotIndex = targetIdx + 1
                                    }
                                },
                                enabled = targetIdx < sanitizedCustom.lastIndex,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_move_down_$targetIdx")
                            ) {
                                Text("ডানে নিন", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val updated = sanitizedCustom.toMutableList()
                                if (targetIdx in updated.indices) {
                                    updated.removeAt(targetIdx)
                                    onUpdateCustomRoutes(updated)
                                }
                                editingSlotIndex = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_remove_slot_$targetIdx")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = FocusDangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "বাটনটি সরান",
                                color = FocusDangerRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    }

                    availableMenuOptions.forEach { menuOpt ->
                        val existingIdx = sanitizedCustom.indexOf(menuOpt.route)
                        val isCurrentSlot = targetIdx >= 0 && existingIdx == targetIdx
                        val isUsedElsewhere = existingIdx >= 0 && !isCurrentSlot

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isCurrentSlot -> FocusIndigo.copy(alpha = 0.14f)
                                isUsedElsewhere -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isCurrentSlot) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    val updated = sanitizedCustom.toMutableList()
                                    if (targetIdx == -1) {
                                        if (menuOpt.route !in updated && updated.size < BottomNavConfig.MAX_CUSTOM_ITEMS) {
                                            updated.add(menuOpt.route)
                                            onUpdateCustomRoutes(updated)
                                        }
                                    } else if (targetIdx in updated.indices) {
                                        if (existingIdx >= 0 && existingIdx != targetIdx) {
                                            val oldRoute = updated[targetIdx]
                                            updated[targetIdx] = menuOpt.route
                                            updated[existingIdx] = oldRoute
                                        } else {
                                            updated[targetIdx] = menuOpt.route
                                        }
                                        onUpdateCustomRoutes(updated)
                                    }
                                    editingSlotIndex = null
                                }
                                .testTag("settings_menu_pick_${menuOpt.route}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = menuOpt.icon,
                                        contentDescription = null,
                                        tint = if (isCurrentSlot) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = menuOpt.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrentSlot) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                if (isCurrentSlot) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "নির্বাচিত",
                                        tint = FocusIndigo,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (isUsedElsewhere) {
                                    Text(
                                        text = "যুক্ত আছে",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingSlotIndex = null }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }

    // Backup Restore Preview & Confirmation Dialog
    val restoreSummary = pendingRestoreSummary
    val restoreRaw = pendingRestoreRawJson
    if (restoreSummary != null && restoreRaw != null) {
        AlertDialog(
            onDismissRequest = {
                if (!backupBusy) {
                    pendingRestoreSummary = null
                    pendingRestoreRawJson = null
                }
            },
            modifier = Modifier.testTag("settings_restore_confirm_dialog"),
            title = {
                Text("ব্যাকআপ রিস্টোর নিশ্চিত করুন", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (restoreSummary.ownerName.isNotBlank()) {
                        Text(
                            text = "অ্যাকাউন্ট: ${restoreSummary.ownerName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "ব্যাকআপ সময়: ${restoreSummary.exportedAtBdt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("• প্রস্পেক্ট: ${BangladeshTime.toBengaliDigits(restoreSummary.prospectCount.toString())}টি")
                    Text("• প্রস্পেক্ট ইতিহাস: ${BangladeshTime.toBengaliDigits(restoreSummary.historyEventCount.toString())}টি")
                    Text("• কল ও কার্যক্রম: ${BangladeshTime.toBengaliDigits(restoreSummary.callAndActivityLogCount.toString())}টি")
                    Text("• উপস্থিতি রেকর্ড: ${BangladeshTime.toBengaliDigits(restoreSummary.attendanceCount.toString())}দিন")
                    Text("• পলিসি অনুসন্ধান: ${BangladeshTime.toBengaliDigits(restoreSummary.policySearchCount.toString())}টি")
                    Text("• বুকমার্ক নিউজ: ${BangladeshTime.toBengaliDigits(restoreSummary.bookmarkCount.toString())}টি")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "এই ব্যাকআপের সকল তথ্য বর্তমান অ্যাকাউন্টে যুক্ত ও আপডেট হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusIndigo
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val fn = onRestoreBackupJson ?: return@Button
                        scope.launch {
                            backupBusy = true
                            val result = fn(restoreRaw)
                            backupBusy = false
                            pendingRestoreSummary = null
                            pendingRestoreRawJson = null
                            if (result.isSuccess) {
                                val s = result.getOrThrow()
                                onShowMessage(
                                    "রিস্টোর সম্পন্ন: ${BangladeshTime.toBengaliDigits(s.prospectCount.toString())}টি প্রস্পেক্ট ও সকল তথ্য পুনরুদ্ধার হয়েছে"
                                )
                            } else {
                                onShowMessage(
                                    result.exceptionOrNull()?.message ?: "রিস্টোর করা যায়নি"
                                )
                            }
                        }
                    },
                    enabled = !backupBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                    modifier = Modifier.testTag("settings_confirm_restore_button")
                ) {
                    Text("হ্যাঁ, রিস্টোর করুন")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRestoreSummary = null
                        pendingRestoreRawJson = null
                    },
                    enabled = !backupBusy
                ) {
                    Text("বাতিল")
                }
            }
        )
    }
}
