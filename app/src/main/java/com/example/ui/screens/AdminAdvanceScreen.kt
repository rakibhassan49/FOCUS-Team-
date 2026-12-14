package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.model.AppSettings
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.model.SchoolTipReadReceipt
import com.example.data.model.UserProfile
import com.example.data.repository.UserAndTeamRepository
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.components.ProfileAvatar
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class AdminSection {
    GRID, TIPS, BOOKS, MONTH, UPDATE, USERS
}

private enum class AdminTipSubSection {
    MENU, ADD, ALL_TIPS, PUBLISHED, SEEN_BY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAdvanceScreen(
    isAdmin: Boolean,
    books: List<SchoolBook>,
    tips: List<SchoolTip> = emptyList(),
    tipReadReceiptsByTipId: Map<String, List<SchoolTipReadReceipt>> = emptyMap(),
    isLoadingTipReceipts: Boolean = false,
    allUsers: List<UserProfile> = emptyList(),
    currentCycleEndDay: Int,
    currentAppSettings: AppSettings = AppSettings(),
    onAddTip: (title: String, details: String, publishDateBdt: String, onDone: () -> Unit) -> Unit = { _, _, _, _ -> },
    onUpdateTip: (tip: SchoolTip, title: String, details: String, publishDateBdt: String, onDone: () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onDeleteTip: (SchoolTip) -> Unit = {},
    onLoadTipReadReceipts: () -> Unit = {},
    onSaveBook: (SchoolBook?, String, String, String, String, List<Map<String, Any>>, () -> Unit) -> Unit,
    onUpdateCycleEndDay: (Int) -> Unit = {},
    onUpdateCycleEndDate: (LocalDate) -> Unit = { onUpdateCycleEndDay(it.dayOfMonth.coerceIn(1, 28)) },
    onPublishAppUpdate: (
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        releaseNotes: String,
        liveNoticeBanner: String,
        mandatoryUpdate: Boolean
    ) -> Unit = { _, _, _, _, _, _ -> },
    onInspectUserDashboard: (UserProfile) -> Unit = {},
    onDeleteUser: (UserProfile) -> Unit = {},
    onBack: () -> Unit
) {
    var section by remember { mutableStateOf(AdminSection.GRID) }
    var tipSubSection by remember { mutableStateOf(AdminTipSubSection.MENU) }
    var selectedTipDetail by remember { mutableStateOf<SchoolTip?>(null) }
    var editingTip by remember { mutableStateOf<SchoolTip?>(null) }
    var deletingTip by remember { mutableStateOf<SchoolTip?>(null) }
    var selectedSeenTip by remember { mutableStateOf<SchoolTip?>(null) }
    var editingBook by remember { mutableStateOf<SchoolBook?>(null) }
    var showBookForm by remember { mutableStateOf(false) }

    fun handleBack() {
        when {
            showBookForm -> {
                showBookForm = false
                editingBook = null
            }
            section == AdminSection.TIPS && selectedSeenTip != null -> {
                selectedSeenTip = null
            }
            section == AdminSection.TIPS && tipSubSection != AdminTipSubSection.MENU -> {
                tipSubSection = AdminTipSubSection.MENU
            }
            section != AdminSection.GRID -> section = AdminSection.GRID
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    selectedTipDetail?.let { tip ->
        val todayIso = BangladeshTime.todayIso()
        val isPub = tip.isEffectivelyPublished(todayIso)
        AlertDialog(
            onDismissRequest = { selectedTipDetail = null },
            title = { Text(tip.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statusText = if (isPub) {
                        "প্রকাশিত: ${tip.publishedAtBdt.ifBlank { BangladeshTime.formatDisplayDate(tip.resolvedPublishDateBdt()) }}"
                    } else {
                        "নির্ধারিত তারিখ: ${BangladeshTime.formatDisplayDate(tip.resolvedPublishDateBdt())}"
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (isPub) FocusIncomeGreen else FocusOrange).copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPub) FocusIncomeGreen else FocusOrange,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    HorizontalDivider()
                    Text(tip.details, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = { selectedTipDetail = null }) {
                    Text("বন্ধ করুন")
                }
            },
            modifier = Modifier.testTag("admin_tip_detail_dialog")
        )
    }

    editingTip?.let { tip ->
        val todayIso = BangladeshTime.todayIso()
        val initialDateIso = tip.resolvedPublishDateBdt().ifBlank { todayIso }
        var editTitle by remember(tip.id) { mutableStateOf(tip.title) }
        var editDetails by remember(tip.id) { mutableStateOf(tip.details) }
        var editDateIso by remember(tip.id) { mutableStateOf(initialDateIso) }
        var showEditDatePicker by remember { mutableStateOf(false) }

        if (showEditDatePicker) {
            val initDate = BangladeshTime.parseIsoDate(editDateIso) ?: BangladeshTime.todayDate()
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = initDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            )
            DatePickerDialog(
                onDismissRequest = { showEditDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val chosen = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            editDateIso = chosen.toString()
                        }
                        showEditDatePicker = false
                    }) { Text("নির্বাচন করুন") }
                },
                dismissButton = {
                    TextButton(onClick = { showEditDatePicker = false }) { Text("বাতিল") }
                }
            ) {
                DatePicker(state = pickerState)
            }
        }

        Dialog(
            onDismissRequest = { editingTip = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 460.dp)
                    .testTag("admin_tip_edit_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "টিপস এডিট করুন",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FocusOutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("টিপসের শিরোনাম") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_tip_edit_title")
                    )
                    FocusOutlinedTextField(
                        value = editDetails,
                        onValueChange = { editDetails = it },
                        label = { Text("বিস্তারিত") },
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_tip_edit_details")
                    )
                    OutlinedButton(
                        onClick = { showEditDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("শুরুর তারিখ: ${BangladeshTime.formatDisplayDate(editDateIso)}")
                    }
                    Text(
                        text = "ভিন্ন ভিন্ন ব্যবহারকারীর কাছে একেক দিন পর্যায়ক্রমে এই টিপস পৌঁছাবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { editingTip = null }) {
                            Text("বাতিল")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (editTitle.isNotBlank() && editDetails.isNotBlank()) {
                                    onUpdateTip(tip, editTitle, editDetails, editDateIso) {
                                        editingTip = null
                                    }
                                }
                            },
                            enabled = editTitle.isNotBlank() && editDetails.isNotBlank(),
                            modifier = Modifier.testTag("admin_tip_edit_save")
                        ) {
                            Text("আপডেট করুন")
                        }
                    }
                }
            }
        }
    }

    deletingTip?.let { tip ->
        AlertDialog(
            onDismissRequest = { deletingTip = null },
            title = { Text("টিপস মুছে ফেলুন", fontWeight = FontWeight.Bold) },
            text = {
                Text("আপনি কি \"${tip.title}\" টিপসটি স্থায়ীভাবে মুছে ফেলতে চান?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTip(tip)
                        deletingTip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                    modifier = Modifier.testTag("admin_tip_delete_confirm")
                ) {
                    Text("মুছে ফেলুন", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTip = null }) {
                    Text("বাতিল")
                }
            },
            modifier = Modifier.testTag("admin_tip_delete_dialog")
        )
    }

    val topTitle = when {
        showBookForm -> "বই সংরক্ষণ"
        section == AdminSection.TIPS -> when (tipSubSection) {
            AdminTipSubSection.MENU -> "টিপস যুক্ত করুন"
            AdminTipSubSection.ADD -> "নতুন টিপস যুক্ত করুন"
            AdminTipSubSection.ALL_TIPS -> "সকল টিপস"
            AdminTipSubSection.PUBLISHED -> "প্রকাশিত টিপস"
            AdminTipSubSection.SEEN_BY -> selectedSeenTip?.title ?: "টিপস দেখা হয়েছে"
        }
        section == AdminSection.BOOKS -> "বই ম্যানেজমেন্ট"
        section == AdminSection.MONTH -> "তারিখ (মাসের চক্র)"
        section == AdminSection.UPDATE -> "অ্যাপ আপডেট ও ভার্সন"
        section == AdminSection.USERS -> "ব্যবহারকারী তালিকা"
        else -> "অ্যাডভান্স (এডমিন)"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(topTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = ::handleBack) {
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
            if (!isAdmin) {
                BoxEmptyMessage("এই সেকশনে শুধুমাত্র অনুমোদিত অ্যাডমিন প্রবেশ করতে পারবেন।")
                return@Column
            }

            if (showBookForm) {
                AdminBookEditor(
                    existing = editingBook,
                    onSave = { title, author, coverUrl, desc, chapters ->
                        onSaveBook(editingBook, title, author, coverUrl, desc, chapters) {
                            showBookForm = false
                            editingBook = null
                        }
                    }
                )
                return@Column
            }

            when (section) {
                AdminSection.GRID -> {
                    val todayIso = BangladeshTime.todayIso()
                    val (_, activeEnd) = remember(currentAppSettings, currentCycleEndDay) {
                        BangladeshTime.currentCycleRange(currentAppSettings)
                    }
                    val dateTileValue = BangladeshTime.formatDisplayDate(activeEnd.toString())

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "টিপস যুক্ত করুন",
                                value = "${BangladeshTime.toBengaliDigits(tips.count { it.isEffectivelyPublished(todayIso) }.toString())} / ${BangladeshTime.toBengaliDigits(tips.size.toString())}",
                                icon = Icons.Filled.Lightbulb,
                                tint = FocusOrange,
                                onClick = {
                                    tipSubSection = AdminTipSubSection.MENU
                                    selectedSeenTip = null
                                    section = AdminSection.TIPS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tile_tips")
                            )
                            DashboardMetricTile(
                                title = "বই",
                                value = "${BangladeshTime.toBengaliDigits(books.size.toString())} টি",
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                tint = FocusPurple,
                                onClick = { section = AdminSection.BOOKS },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tile_books")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "তারিখ",
                                value = dateTileValue,
                                icon = Icons.Filled.CalendarMonth,
                                tint = FocusIndigo,
                                onClick = { section = AdminSection.MONTH },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tile_month")
                            )
                            DashboardMetricTile(
                                title = "অ্যাপ আপডেট",
                                value = "v${currentAppSettings.latestVersionName.ifBlank { BuildConfig.VERSION_NAME }}",
                                icon = Icons.Filled.SystemUpdate,
                                tint = FocusIncomeGreen,
                                onClick = { section = AdminSection.UPDATE },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tile_update")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashboardMetricTile(
                                title = "ব্যবহারকারী",
                                value = "${BangladeshTime.toBengaliDigits(allUsers.size.toString())} জন",
                                icon = Icons.Filled.People,
                                tint = FocusCyan,
                                onClick = { section = AdminSection.USERS },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tile_users")
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                AdminSection.TIPS -> {
                    val todayIso = BangladeshTime.todayIso()
                    val publishedTips = remember(tips, todayIso) {
                        tips.filter { it.isEffectivelyPublished(todayIso) }
                    }

                    when (tipSubSection) {
                        AdminTipSubSection.MENU -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    DashboardMetricTile(
                                        title = "যুক্ত করুন",
                                        value = "নতুন টিপস",
                                        icon = Icons.Filled.Add,
                                        tint = FocusIndigo,
                                        onClick = { tipSubSection = AdminTipSubSection.ADD },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_tips_menu_add")
                                    )
                                    DashboardMetricTile(
                                        title = "সকল টিপস",
                                        value = "${BangladeshTime.toBengaliDigits(tips.size.toString())} টি",
                                        icon = Icons.AutoMirrored.Filled.ListAlt,
                                        tint = FocusOrange,
                                        onClick = { tipSubSection = AdminTipSubSection.ALL_TIPS },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_tips_menu_all")
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    DashboardMetricTile(
                                        title = "প্রকাশিত",
                                        value = "${BangladeshTime.toBengaliDigits(publishedTips.size.toString())} টি",
                                        icon = Icons.Filled.CheckCircle,
                                        tint = FocusIncomeGreen,
                                        onClick = { tipSubSection = AdminTipSubSection.PUBLISHED },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_tips_menu_published")
                                    )
                                    DashboardMetricTile(
                                        title = "দেখা হয়েছে",
                                        value = "ভিউয়ার তালিকা",
                                        icon = Icons.Filled.Visibility,
                                        tint = FocusPurple,
                                        onClick = {
                                            onLoadTipReadReceipts()
                                            selectedSeenTip = null
                                            tipSubSection = AdminTipSubSection.SEEN_BY
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_tips_menu_seen")
                                    )
                                }
                            }
                        }

                        AdminTipSubSection.ADD -> {
                            var title by remember { mutableStateOf("") }
                            var details by remember { mutableStateOf("") }
                            var publishDateIso by remember { mutableStateOf(todayIso) }
                            var showTipDatePicker by remember { mutableStateOf(false) }

                            if (showTipDatePicker) {
                                val initDate = BangladeshTime.parseIsoDate(publishDateIso) ?: BangladeshTime.todayDate()
                                val pickerState = rememberDatePickerState(
                                    initialSelectedDateMillis = initDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                                )
                                DatePickerDialog(
                                    onDismissRequest = { showTipDatePicker = false },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            pickerState.selectedDateMillis?.let { ms ->
                                                val chosen = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                                                val todayDate = BangladeshTime.todayDate()
                                                publishDateIso = if (chosen.isBefore(todayDate)) {
                                                    todayDate.toString()
                                                } else {
                                                    chosen.toString()
                                                }
                                            }
                                            showTipDatePicker = false
                                        }) { Text("নির্বাচন করুন") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showTipDatePicker = false }) { Text("বাতিল") }
                                    }
                                ) {
                                    DatePicker(state = pickerState)
                                }
                            }

                            val isScheduledFuture = publishDateIso > todayIso
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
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
                                            text = "নতুন টিপস ও প্রকাশের তারিখ",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        FocusOutlinedTextField(
                                            value = title,
                                            onValueChange = { title = it },
                                            label = { Text("টিপসের শিরোনাম") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("admin_tip_title")
                                        )
                                        FocusOutlinedTextField(
                                            value = details,
                                            onValueChange = { details = it },
                                            label = { Text("বিস্তারিত") },
                                            minLines = 4,
                                            maxLines = 8,
                                            modifier = Modifier.fillMaxWidth().testTag("admin_tip_details")
                                        )
                                        OutlinedButton(
                                            onClick = { showTipDatePicker = true },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_tip_date_picker_button")
                                        ) {
                                            Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "বিতরণ শুরুর তারিখ: ${BangladeshTime.formatDisplayDate(publishDateIso)}" +
                                                    if (isScheduledFuture) " (শিডিউলড)" else " (পর্যায়ক্রমে শুরু)"
                                            )
                                        }
                                        Text(
                                            text = if (isScheduledFuture) {
                                                "ভবিষ্যৎ তারিখ নির্ধারিত — ${BangladeshTime.formatDisplayDate(publishDateIso)} থেকে প্রতিটি ব্যবহারকারীর কাছে ভিন্ন ভিন্ন দিনে পৌঁছাবে।"
                                            } else {
                                                "নতুন টিপস যুক্ত করলে তা একই দিনে সকল ব্যবহারকারীর কাছে যাবে না — প্রতিটি ব্যবহারকারীর কাছে একেক দিন পর্যায়ক্রমে পৌঁছাবে।"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FocusOrange
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (title.isNotBlank() && details.isNotBlank()) {
                                            onAddTip(title, details, publishDateIso) {
                                                title = ""
                                                details = ""
                                                tipSubSection = AdminTipSubSection.MENU
                                            }
                                        }
                                    },
                                    enabled = title.isNotBlank() && details.isNotBlank(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("admin_tip_submit_button")
                                ) {
                                    Text(
                                        text = if (isScheduledFuture) "টিপস শিডিউল করুন" else "টিপস প্রকাশ করুন",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        AdminTipSubSection.ALL_TIPS -> {
                            if (tips.isEmpty()) {
                                BoxEmptyMessage("এখনো কোনো টিপস যুক্ত করা হয়নি")
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(tips, key = { it.id }) { tip ->
                                        val isPub = tip.isEffectivelyPublished(todayIso)
                                        val totalScheduled = tip.userDeliveryDates.size
                                        val deliveredSoFar = tip.deliveredUsersCount(todayIso)
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedTipDetail = tip }
                                                .testTag("admin_all_tip_${tip.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(tip.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        text = "শুরুর তারিখ: ${BangladeshTime.formatDisplayDate(tip.resolvedPublishDateBdt())}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (tip.staggerPerUser && totalScheduled > 0) {
                                                        Text(
                                                            text = "ভিন্ন দিনে বিতরণ: ${BangladeshTime.toBengaliDigits(deliveredSoFar.toString())}/${BangladeshTime.toBengaliDigits(totalScheduled.toString())} জন",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = FocusIndigo,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = (if (isPub) FocusIncomeGreen else FocusOrange).copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = if (isPub) "চলমান" else "অপেক্ষমাণ",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isPub) FocusIncomeGreen else FocusOrange,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { editingTip = tip },
                                                        modifier = Modifier.testTag("admin_tip_edit_${tip.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Edit,
                                                            contentDescription = "টিপস এডিট করুন",
                                                            tint = FocusIndigo
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { deletingTip = tip },
                                                        modifier = Modifier.testTag("admin_tip_delete_${tip.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Delete,
                                                            contentDescription = "টিপস ডিলিট করুন",
                                                            tint = FocusDangerRed
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AdminTipSubSection.PUBLISHED -> {
                            if (publishedTips.isEmpty()) {
                                BoxEmptyMessage("এখনো কোনো টিপস প্রকাশিত হয়নি")
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(publishedTips, key = { it.id }) { tip ->
                                        val timeLabel = tip.publishedAtBdt.ifBlank {
                                            BangladeshTime.formatDisplayDate(tip.resolvedPublishDateBdt())
                                        }
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedTipDetail = tip }
                                                .testTag("admin_published_tip_${tip.id}")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(tip.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "প্রকাশিত: $timeLabel",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FocusIncomeGreen,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = tip.details,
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
                        }

                        AdminTipSubSection.SEEN_BY -> {
                            LaunchedEffect(Unit) {
                                onLoadTipReadReceipts()
                            }
                            if (isLoadingTipReceipts && tipReadReceiptsByTipId.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            } else if (selectedSeenTip != null) {
                                val tip = selectedSeenTip!!
                                val receipts = tipReadReceiptsByTipId[tip.id].orEmpty()
                                if (receipts.isEmpty()) {
                                    BoxEmptyMessage("এই টিপসটি এখনো কেউ নোটিফিকেশন থেকে দেখেনি")
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        item {
                                            Text(
                                                text = "মোট দেখেছেন: ${BangladeshTime.toBengaliDigits(receipts.size.toString())} জন",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusPurple
                                            )
                                        }
                                        items(receipts, key = { "${it.tipId}_${it.uid}" }) { rec ->
                                            Card(
                                                shape = RoundedCornerShape(14.dp),
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Text(rec.userName.ifBlank { "ব্যবহারকারী" }, fontWeight = FontWeight.Bold)
                                                    val contactLine = listOf(rec.email, rec.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                                    if (contactLine.isNotBlank()) {
                                                        Text(
                                                            text = contactLine,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = "দেখেছেন: ${rec.seenAtBdt}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FocusIncomeGreen,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (publishedTips.isEmpty()) {
                                BoxEmptyMessage("এখনো কোনো প্রকাশিত টিপস নেই")
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(publishedTips, key = { it.id }) { tip ->
                                        val viewers = tipReadReceiptsByTipId[tip.id].orEmpty()
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedSeenTip = tip }
                                                .testTag("admin_seen_tip_${tip.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(tip.title, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        text = "প্রকাশিত: ${tip.publishedAtBdt.ifBlank { BangladeshTime.formatDisplayDate(tip.resolvedPublishDateBdt()) }}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = FocusPurple.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = "দেখেছে ${BangladeshTime.toBengaliDigits(viewers.size.toString())} জন",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FocusPurple,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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

                AdminSection.BOOKS -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Button(
                                onClick = {
                                    editingBook = null
                                    showBookForm = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FocusPurple),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White)
                                Text(" নতুন বই যুক্ত করুন", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        items(books, key = { it.id }) { book ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    editingBook = book
                                    showBookForm = true
                                }
                            ) {
                                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(book.title, fontWeight = FontWeight.Bold)
                                        Text("${book.author} • অধ্যায়: ${BangladeshTime.toBengaliDigits(book.chapters.size.toString())}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("সম্পাদনা", color = FocusIndigo, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AdminSection.MONTH -> {
                    val (activeStart, activeEnd) = remember(currentAppSettings, currentCycleEndDay) {
                        BangladeshTime.currentCycleRange(currentAppSettings)
                    }
                    var selectedEndDate by remember(activeEnd) { mutableStateOf(activeEnd) }
                    var showEndDatePicker by remember { mutableStateOf(false) }
                    val cycleHistory = remember(currentAppSettings.cycleHistory) {
                        currentAppSettings.parsedCycleHistory().reversed()
                    }
                    val prevSavedEnd = remember(currentAppSettings.currentCycleEndDateBdt) {
                        BangladeshTime.parseIsoDate(currentAppSettings.currentCycleEndDateBdt)
                    }

                    if (showEndDatePicker) {
                        val pickerState = rememberDatePickerState(
                            initialSelectedDateMillis = selectedEndDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        )
                        DatePickerDialog(
                            onDismissRequest = { showEndDatePicker = false },
                            confirmButton = {
                                TextButton(onClick = {
                                    pickerState.selectedDateMillis?.let { ms ->
                                        selectedEndDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                                    }
                                    showEndDatePicker = false
                                }) { Text("নির্বাচন করুন") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showEndDatePicker = false }) { Text("বাতিল") }
                            }
                        ) {
                            DatePicker(state = pickerState)
                        }
                    }

                    val previewStart = if (prevSavedEnd != null && !selectedEndDate.isBefore(prevSavedEnd.plusDays(10L))) {
                        prevSavedEnd.plusDays(1L)
                    } else {
                        activeStart
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("ব্যবসায়িক মাসের শেষ তারিখ নির্ধারণ (BDT)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "চলতি ব্যবসায়িক মাস: ${BangladeshTime.formatDisplayDate(activeStart.toString())} — ${BangladeshTime.formatDisplayDate(activeEnd.toString())}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = FocusIncomeGreen
                                    )
                                    OutlinedButton(
                                        onClick = { showEndDatePicker = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_cycle_date_picker_button")
                                    ) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("নতুন শেষ তারিখ: ${BangladeshTime.formatDisplayDate(selectedEndDate.toString())}")
                                    }
                                    Text(
                                        text = if (previewStart != activeStart) {
                                            "নতুন মাস ${BangladeshTime.formatDisplayDate(previewStart.toString())} থেকে ${BangladeshTime.formatDisplayDate(selectedEndDate.toString())} পর্যন্ত চলবে (আগের মাসের শেষ তারিখের পরের দিন থেকে স্বয়ংক্রিয়ভাবে শুরু)।"
                                        } else {
                                            "কার্যকর মেয়াদ: ${BangladeshTime.formatDisplayDate(previewStart.toString())} থেকে ${BangladeshTime.formatDisplayDate(selectedEndDate.toString())} পর্যন্ত।"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { onUpdateCycleEndDate(selectedEndDate) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("admin_cycle_date_save_button")
                                    ) {
                                        Text("শেষ তারিখ আপডেট করুন", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (cycleHistory.isNotEmpty()) {
                            item {
                                Text(
                                    text = "পূর্ববর্তী ব্যবসায়িক মাসের ইতিহাস",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(cycleHistory, key = { "${it.startDateBdt}_${it.endDateBdt}" }) { entry ->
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
                                        Text(
                                            text = "${BangladeshTime.formatDisplayDate(entry.startDateBdt)} — ${BangladeshTime.formatDisplayDate(entry.endDateBdt)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "সম্পন্ন",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FocusIndigo,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AdminSection.UPDATE -> {
                    val currentLatestCode = maxOf(currentAppSettings.latestVersionCode, BuildConfig.VERSION_CODE.toLong())
                    val currentLatestName = currentAppSettings.latestVersionName.ifBlank { BuildConfig.VERSION_NAME }
                    val previousCode = currentAppSettings.previousVersionCode.takeIf { it > 0L } ?: BuildConfig.VERSION_CODE.toLong()
                    val previousName = currentAppSettings.previousVersionName.ifBlank { BuildConfig.VERSION_NAME }

                    var versionCodeStr by remember(currentAppSettings.latestVersionCode) {
                        mutableStateOf(currentLatestCode.toString())
                    }
                    var versionNameStr by remember(currentAppSettings.latestVersionName) {
                        mutableStateOf(currentLatestName)
                    }
                    var updateUrlStr by remember(currentAppSettings.updateUrl) {
                        mutableStateOf(currentAppSettings.resolvedUpdateUrl())
                    }
                    var releaseNotesStr by remember(currentAppSettings.releaseNotes) {
                        mutableStateOf(currentAppSettings.releaseNotes)
                    }
                    var liveNoticeStr by remember(currentAppSettings.liveNoticeBanner) {
                        mutableStateOf(currentAppSettings.liveNoticeBanner)
                    }
                    var mandatoryUpdate by remember(currentAppSettings.mandatoryUpdate) {
                        mutableStateOf(currentAppSettings.mandatoryUpdate)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "অ্যাপ আপডেট ও সরাসরি APK রিলিজ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("পূর্ববর্তী ভার্সন", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = "v$previousName (${BangladeshTime.toBengaliDigits(previousCode.toString())})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = FocusIncomeGreen.copy(alpha = 0.14f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("সর্বশেষ প্রকাশিত ভার্সন", style = MaterialTheme.typography.labelSmall, color = FocusIncomeGreen)
                                            Text(
                                                text = "v$currentLatestName (${BangladeshTime.toBengaliDigits(currentLatestCode.toString())})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusIncomeGreen
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "আপডেট প্রকাশ করলে সকল ব্যবহারকারীর কাছে তাৎক্ষণিক নোটিফিকেশন যাবে (অ্যাপ বন্ধ থাকলেও) এবং মেনুবারের 'আপডেট করুন' বাটন দিয়ে অটো-ডাউনলোড ও ইনস্টল হবে।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FocusOutlinedTextField(
                                    value = versionCodeStr,
                                    onValueChange = { raw ->
                                        versionCodeStr = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
                                    },
                                    label = { Text("নতুন ভার্সন কোড") },
                                    supportingText = { Text("ইনস্টলড ভার্সন কোড: ${BangladeshTime.toBengaliDigits(BuildConfig.VERSION_CODE.toString())}") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_ver_code")
                                )
                                FocusOutlinedTextField(
                                    value = versionNameStr,
                                    onValueChange = { versionNameStr = it },
                                    label = { Text("নতুন ভার্সন নাম") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_ver_name")
                                )
                                FocusOutlinedTextField(
                                    value = updateUrlStr,
                                    onValueChange = { updateUrlStr = it },
                                    label = { Text("ডিরেক্ট ডাউনলোড লিংক (APK)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_url")
                                )
                                FocusOutlinedTextField(
                                    value = releaseNotesStr,
                                    onValueChange = { releaseNotesStr = it },
                                    label = { Text("নতুন আপডেটে কী কী এসেছে (নোটিফিকেশনে দেখাবে)") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_update_notes")
                                )
                                FocusOutlinedTextField(
                                    value = liveNoticeStr,
                                    onValueChange = { liveNoticeStr = it },
                                    label = { Text("লাইভ নোটিশ ব্যানার (ঐচ্ছিক)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (mandatoryUpdate) FocusDangerRed.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(0.5.dp, if (mandatoryUpdate) FocusDangerRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                            Text(
                                                text = "বাধ্যতামূলক",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (mandatoryUpdate) FocusDangerRed else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "চালু করলে আপডেট না হওয়া পর্যন্ত দিনে ২-৩ বার নোটিফিকেশন যাবে এবং ৭ দিনের মধ্যে আপডেট না করলে অ্যাপ লক হয়ে আপডেট করতে বলবে।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = mandatoryUpdate,
                                            onCheckedChange = { mandatoryUpdate = it },
                                            modifier = Modifier.testTag("admin_update_mandatory_switch")
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        val codeNum = versionCodeStr.toLongOrNull()?.coerceAtLeast(1L)
                                            ?: BuildConfig.VERSION_CODE.toLong()
                                        onPublishAppUpdate(
                                            codeNum,
                                            versionNameStr.ifBlank { BuildConfig.VERSION_NAME },
                                            updateUrlStr.ifBlank { AppSettings.DEFAULT_APP_UPDATE_URL },
                                            releaseNotesStr,
                                            liveNoticeStr,
                                            mandatoryUpdate
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("admin_publish_update_button")
                                ) {
                                    Text("আপডেট লিংক ও নোটিফিকেশন প্রকাশ করুন", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AdminSection.USERS -> {
                    var userQuery by remember { mutableStateOf("") }
                    var userPendingDelete by remember { mutableStateOf<UserProfile?>(null) }

                    userPendingDelete?.let { target ->
                        AlertDialog(
                            onDismissRequest = { userPendingDelete = null },
                            title = { Text("ব্যবহারকারী ডিলিট নিশ্চিতকরণ") },
                            text = {
                                Text("আপনি কি নিশ্চিতভাবে \"${target.name}\" (${target.email.ifBlank { target.leaderCode }})-এর একাউন্ট ও সকল তথ্য স্থায়ীভাবে ডিলিট করতে চান?")
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        onDeleteUser(target)
                                        userPendingDelete = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusDangerRed),
                                    modifier = Modifier.testTag("admin_confirm_delete_user_button")
                                ) {
                                    Text("ডিলিট করুন", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { userPendingDelete = null }) {
                                    Text("বাতিল")
                                }
                            }
                        )
                    }

                    val filteredUsers = remember(allUsers, userQuery) {
                        val q = userQuery.trim()
                        if (q.isEmpty()) allUsers
                        else allUsers.filter { u ->
                            u.name.contains(q, ignoreCase = true) ||
                                u.email.contains(q, ignoreCase = true) ||
                                u.phone.contains(q, ignoreCase = true) ||
                                u.leaderCode.contains(q, ignoreCase = true) ||
                                u.designation.contains(q, ignoreCase = true)
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        FocusOutlinedTextField(
                            value = userQuery,
                            onValueChange = { userQuery = it },
                            label = { Text("নাম, ইমেইল, মোবাইল বা লিডার কোড দিয়ে খুঁজুন") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("admin_users_search_input")
                        )
                        if (filteredUsers.isEmpty()) {
                            BoxEmptyMessage("কোনো ব্যবহারকারী পাওয়া যায়নি")
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredUsers, key = { it.uid }) { user ->
                                    val isRootAdmin = user.email.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_user_card_${user.uid}")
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
                                                    photoUrl = user.photoUrl,
                                                    name = user.name,
                                                    size = 46.dp
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = user.name.ifBlank { "ব্যবহারকারী" },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (user.email.isNotBlank()) {
                                                        Text(
                                                            text = user.email,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Text(
                                                        text = buildString {
                                                            append(user.designation.ifBlank { "FA" })
                                                            if (user.phone.isNotBlank()) append(" • ${user.phone}")
                                                            append(" • কোড: ${BangladeshTime.toBengaliDigits(user.leaderCode)}")
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FocusIndigo
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = (if (user.isActive) FocusIncomeGreen else FocusOrange).copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = if (user.isActive) "সক্রিয়" else "অপেক্ষমাণ",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (user.isActive) FocusIncomeGreen else FocusOrange,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onInspectUserDashboard(user) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("admin_user_dashboard_${user.uid}")
                                                ) {
                                                    Icon(Icons.Filled.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("ড্যাশবোর্ড দেখুন", maxLines = 1)
                                                }
                                                if (!isRootAdmin) {
                                                    OutlinedButton(
                                                        onClick = { userPendingDelete = user },
                                                        shape = RoundedCornerShape(12.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("admin_user_delete_${user.uid}")
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = null, tint = FocusDangerRed, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("ডিলিট করুন", color = FocusDangerRed, maxLines = 1)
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
            }
        }
    }
}

@Composable
private fun AdminBookEditor(
    existing: SchoolBook?,
    onSave: (String, String, String, String, List<Map<String, Any>>) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var author by remember { mutableStateOf(existing?.author.orEmpty()) }
    var coverUrl by remember { mutableStateOf(existing?.coverUrl.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }

    val chapters = remember {
        mutableStateListOf<Pair<String, String>>().apply {
            existing?.chapters?.forEach {
                add(((it["title"] as? String).orEmpty()) to ((it["content"] as? String).orEmpty()))
            }
            if (isEmpty()) add("" to "")
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) coverUrl = uri.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                    text = "বইয়ের তথ্য",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FocusOutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("বইয়ের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FocusOutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("লেখকের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Text(if (coverUrl.isBlank()) " কভার ছবি নির্বাচন করুন" else " কভার ছবি নির্বাচিত হয়েছে")
                }
                FocusOutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("বইয়ের বিবরণ") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
            }
        }
        Text("অধ্যায় সমূহ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

        chapters.forEachIndexed { idx, (chTitle, chBody) ->
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("অধ্যায় ${BangladeshTime.toBengaliDigits((idx + 1).toString())}", fontWeight = FontWeight.Bold)
                        if (chapters.size > 1) {
                            IconButton(onClick = { chapters.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "অধ্যায় মুছুন", tint = FocusDangerRed)
                            }
                        }
                    }
                    FocusOutlinedTextField(
                        value = chTitle,
                        onValueChange = { chapters[idx] = it to chBody },
                        label = { Text("অধ্যায়ের শিরোনাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FocusOutlinedTextField(
                        value = chBody,
                        onValueChange = { chapters[idx] = chTitle to it },
                        label = { Text("অধ্যায়ের বিষয়বস্তু") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        OutlinedButton(onClick = { chapters.add("" to "") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(" আরো অধ্যায় যুক্ত করুন")
        }

        Button(
            onClick = {
                if (title.isNotBlank()) {
                    val mapped = chapters
                        .filter { it.first.isNotBlank() || it.second.isNotBlank() }
                        .mapIndexed { idx, pair ->
                            mapOf(
                                "index" to (idx + 1),
                                "title" to pair.first.ifBlank { "অধ্যায় ${BangladeshTime.toBengaliDigits((idx + 1).toString())}" },
                                "content" to pair.second
                            )
                        }
                    onSave(title, author, coverUrl, description, mapped)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("বই সংরক্ষণ করুন", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
