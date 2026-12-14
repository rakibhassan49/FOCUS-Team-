package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.school.BimaManualCatalog
import com.example.domain.school.BimaManualPageLink
import com.example.domain.school.BimaManualPdfManager
import com.example.domain.school.BimaManualTocItem
import com.example.domain.school.BimaManualVolume
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class ManualViewMode {
    TOC,
    READER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BimaManualScreen(
    onBack: () -> Unit,
    preloadedTocItems: List<BimaManualTocItem>? = null
) {
    val context = LocalContext.current

    var selectedVolume by remember {
        mutableStateOf(BimaManualCatalog.volumeById(BimaManualCatalog.getSelectedVolumeId(context)))
    }
    var tocsByVolume by remember(preloadedTocItems) {
        mutableStateOf<Map<String, List<BimaManualTocItem>>>(
            if (preloadedTocItems != null) {
                mapOf("v1" to preloadedTocItems)
            } else {
                emptyMap()
            }
        )
    }
    var linksByPage by remember { mutableStateOf<Map<Int, List<BimaManualPageLink>>>(emptyMap()) }
    var lastReadPage by remember {
        mutableIntStateOf(BimaManualCatalog.getLastReadPage(context, selectedVolume.id))
    }
    var bookmarks by remember {
        mutableStateOf(BimaManualCatalog.getBookmarks(context, selectedVolume.id))
    }
    var cacheRefreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(preloadedTocItems) {
        if (preloadedTocItems == null) {
            tocsByVolume = withContext(Dispatchers.IO) {
                BimaManualCatalog.loadAllTocsFromAssets(context)
            }
        }
    }

    LaunchedEffect(selectedVolume.id) {
        BimaManualCatalog.saveSelectedVolumeId(context, selectedVolume.id)
        lastReadPage = BimaManualCatalog.getLastReadPage(context, selectedVolume.id)
        bookmarks = BimaManualCatalog.getBookmarks(context, selectedVolume.id)
        linksByPage = withContext(Dispatchers.IO) {
            BimaManualCatalog.loadLinksFromAssets(context, selectedVolume)
        }
    }

    var viewMode by remember { mutableStateOf(ManualViewMode.TOC) }
    var currentPage by remember { mutableIntStateOf(1) }
    var selectedPart by remember { mutableStateOf("সবগুলো") }
    var searchQuery by remember { mutableStateOf("") }
    var searchAllVolumes by remember { mutableStateOf(false) }
    var expandedIds by remember { mutableStateOf(setOf<String>()) }
    var showPageJumpDialog by remember { mutableStateOf(false) }

    val activeTocItems = remember(tocsByVolume, selectedVolume.id) {
        tocsByVolume[selectedVolume.id].orEmpty()
    }

    fun selectVolume(volume: BimaManualVolume) {
        if (selectedVolume.id == volume.id) return
        selectedVolume = volume
        selectedPart = "সবগুলো"
        expandedIds = emptySet()
        currentPage = 1
    }

    fun openPage(targetPage: Int, volumeId: String = selectedVolume.id) {
        val targetVolume = BimaManualCatalog.volumeById(volumeId)
        if (selectedVolume.id != targetVolume.id) {
            selectedVolume = targetVolume
            selectedPart = "সবগুলো"
            expandedIds = emptySet()
            BimaManualCatalog.saveSelectedVolumeId(context, targetVolume.id)
            bookmarks = BimaManualCatalog.getBookmarks(context, targetVolume.id)
        }
        val clamped = targetPage.coerceIn(1, targetVolume.totalPages)
        currentPage = clamped
        lastReadPage = clamped
        BimaManualCatalog.saveLastReadPage(context, targetVolume.id, clamped)
        viewMode = ManualViewMode.READER
    }

    fun handleBack() {
        if (viewMode == ManualViewMode.READER) {
            viewMode = ManualViewMode.TOC
        } else {
            onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    val childCounts = remember(activeTocItems) {
        BimaManualCatalog.buildChildCountMap(activeTocItems)
    }

    val isCrossVolumeSearch = searchAllVolumes && searchQuery.isNotBlank()
    val visibleItems = remember(
        activeTocItems,
        tocsByVolume,
        selectedPart,
        searchQuery,
        expandedIds,
        isCrossVolumeSearch
    ) {
        if (isCrossVolumeSearch) {
            BimaManualCatalog.searchAllVolumes(tocsByVolume, searchQuery)
        } else {
            BimaManualCatalog.visibleTocItems(
                allItems = activeTocItems,
                selectedPart = selectedPart,
                query = searchQuery,
                expandedIds = expandedIds
            )
        }
    }

    val activeSection = remember(activeTocItems, currentPage) {
        BimaManualCatalog.resolveSectionForPage(activeTocItems, currentPage)
    }
    val activeSectionTitle = activeSection?.title ?: selectedVolume.title
    val isCurrentBookmarked = remember(bookmarks, currentPage) {
        bookmarks.any { it.page == currentPage }
    }
    val cachedStatusByVolume = remember(cacheRefreshTick, selectedVolume.id) {
        BimaManualCatalog.VOLUMES.associate { vol ->
            vol.id to (vol.pdfAssetName != null || BimaManualPdfManager.isVolumeCachedOffline(context, vol))
        }
    }

    if (showPageJumpDialog) {
        PageJumpDialog(
            volume = selectedVolume,
            currentPage = currentPage,
            onDismiss = { showPageJumpDialog = false },
            onJumpToPage = { page ->
                showPageJumpDialog = false
                openPage(page)
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = if (viewMode == ManualViewMode.TOC) {
                            "${selectedVolume.shortLabelBn} • সূচিপত্র"
                        } else {
                            "পৃষ্ঠা ${BangladeshTime.toBengaliDigits(currentPage.toString())} • ${selectedVolume.shortLabelBn}"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = ::handleBack,
                        modifier = Modifier.testTag("manual_top_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    if (viewMode == ManualViewMode.READER) {
                        IconButton(
                            onClick = {
                                bookmarks = BimaManualCatalog.toggleBookmark(
                                    context = context,
                                    volumeId = selectedVolume.id,
                                    page = currentPage,
                                    title = activeSectionTitle
                                )
                            },
                            modifier = Modifier.testTag("manual_bookmark_toggle")
                        ) {
                            Icon(
                                imageVector = if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "বুকমার্ক",
                                tint = if (isCurrentBookmarked) FocusOrange else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { viewMode = ManualViewMode.TOC },
                            modifier = Modifier.testTag("manual_top_toc_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = "সূচিপত্র")
                        }
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(selectedVolume.flipbookUrl))
                                )
                            }
                        },
                        modifier = Modifier.testTag("manual_open_online_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "অনলাইন ফ্লিপবুক")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (viewMode == ManualViewMode.READER) {
                BimaManualPageReader(
                    volume = selectedVolume,
                    currentPage = currentPage,
                    activeSectionTitle = activeSectionTitle,
                    linksForPage = linksByPage[currentPage].orEmpty(),
                    onSelectPage = { p -> openPage(p) },
                    onOpenToc = { viewMode = ManualViewMode.TOC },
                    onOpenPageJumpDialog = { showPageJumpDialog = true },
                    onOpenOnlineFlipbook = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(selectedVolume.flipbookUrl))
                            )
                        }
                    },
                    onCacheChanged = { cacheRefreshTick += 1 }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("manual_toc_list")
                ) {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("manual_volume_selector")
                        ) {
                            items(BimaManualCatalog.VOLUMES, key = { it.id }) { vol ->
                                VolumeSelectorCard(
                                    volume = vol,
                                    selected = vol.id == selectedVolume.id,
                                    isOfflineReady = cachedStatusByVolume[vol.id] == true,
                                    onClick = { selectVolume(vol) }
                                )
                            }
                        }
                    }

                    item {
                        ManualHeroCard(
                            volume = selectedVolume,
                            isOfflineReady = cachedStatusByVolume[selectedVolume.id] == true,
                            onOpenPage = { p -> openPage(p) },
                            onOpenPageJumpDialog = { showPageJumpDialog = true },
                            onDeleteCachedPdf = {
                                if (BimaManualPdfManager.deleteCachedPdf(context, selectedVolume)) {
                                    cacheRefreshTick += 1
                                }
                            }
                        )
                    }

                    if (lastReadPage > 0) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = FocusIncomeGreen.copy(alpha = 0.12f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openPage(lastReadPage) }
                                    .testTag("manual_resume_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = FocusIncomeGreen)
                                        Column {
                                            Text(
                                                text = "${selectedVolume.shortLabelBn}: সর্বশেষ পঠিত পৃষ্ঠা থেকে পড়ুন",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = FocusIncomeGreen
                                            )
                                            Text(
                                                text = "পৃষ্ঠা ${BangladeshTime.toBengaliDigits(lastReadPage.toString())}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = FocusIncomeGreen)
                                }
                            }
                        }
                    }

                    if (bookmarks.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${selectedVolume.shortLabelBn} • সংরক্ষিত বুকমার্ক",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusOrange
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(bookmarks, key = { "${selectedVolume.id}_${it.page}" }) { bm ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = FocusOrange.copy(alpha = 0.12f),
                                            modifier = Modifier
                                                .clickable { openPage(bm.page) }
                                                .testTag("manual_bookmark_chip_${bm.page}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Bookmark,
                                                    contentDescription = null,
                                                    tint = FocusOrange,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "পৃ. ${BangladeshTime.toBengaliDigits(bm.page.toString())}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FocusOrange
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("সূচিপত্রে খুঁজুন (যেমন: এজেন্ট, ব্যাংকাস্যুরেন্স, মোটর বা পৃষ্ঠা নং)") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "মুছুন")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_toc_search_input")
                        )
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = searchAllVolumes,
                                    onClick = { searchAllVolumes = !searchAllVolumes },
                                    label = { Text("সকল খন্ডে খুঁজুন", fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.testTag("manual_search_all_volumes_chip")
                                )
                            }
                            if (!isCrossVolumeSearch) {
                                items(selectedVolume.partFilters) { part ->
                                    FilterChip(
                                        selected = selectedPart == part,
                                        onClick = { selectedPart = part },
                                        label = { Text(part, fontWeight = FontWeight.SemiBold) },
                                        modifier = Modifier.testTag("manual_part_chip_$part")
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isCrossVolumeSearch) {
                                    "সকল খন্ডে ফলাফল (${BangladeshTime.toBengaliDigits(visibleItems.size.toString())} টি)"
                                } else {
                                    "সূচিপত্র (${BangladeshTime.toBengaliDigits(visibleItems.size.toString())} টি শিরোনাম)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ট্যাপ করলেই সরাসরি সেই পেজে যাবে",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (visibleItems.isEmpty()) {
                        item {
                            BoxEmptyMessage("খোঁজা শব্দ অনুযায়ী সূচিপত্রে কিছু পাওয়া যায়নি")
                        }
                    } else {
                        items(visibleItems, key = { "${it.volumeId}_${it.id}" }) { item ->
                            val hasChildren = !isCrossVolumeSearch && (childCounts[item.id] ?: 0) > 0 && searchQuery.isBlank()
                            val isExpanded = item.id in expandedIds
                            TocEntryRow(
                                item = item,
                                showVolumeBadge = isCrossVolumeSearch,
                                childCount = childCounts[item.id] ?: 0,
                                hasChildren = hasChildren,
                                isExpanded = isExpanded,
                                onOpenPage = { openPage(item.page, item.volumeId) },
                                onToggleExpand = {
                                    expandedIds = if (isExpanded) {
                                        expandedIds - item.id
                                    } else {
                                        expandedIds + item.id
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeSelectorCard(
    volume: BimaManualVolume,
    selected: Boolean,
    isOfflineReady: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (selected) FocusIndigo else MaterialTheme.colorScheme.surface
    val titleColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (selected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    val statusColor = when {
        selected -> Color.White
        isOfflineReady -> FocusIncomeGreen
        else -> FocusIndigo
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 3.dp else 0.dp),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("manual_volume_card_${volume.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = volume.shortLabelBn,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor
                )
                Icon(
                    imageVector = if (isOfflineReady) Icons.Filled.CheckCircle else Icons.Filled.CloudDownload,
                    contentDescription = if (isOfflineReady) "অফলাইন প্রস্তুত" else "ডাউনলোডযোগ্য",
                    tint = statusColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = "${BangladeshTime.toBengaliDigits(volume.totalPages.toString())} পৃষ্ঠা",
                style = MaterialTheme.typography.labelSmall,
                color = subColor
            )
        }
    }
}

@Composable
private fun ManualHeroCard(
    volume: BimaManualVolume,
    isOfflineReady: Boolean,
    onOpenPage: (Int) -> Unit,
    onOpenPageJumpDialog: () -> Unit,
    onDeleteCachedPdf: () -> Unit
) {
    val gradientColors = when (volume.id) {
        "v1" -> listOf(FocusIndigo, FocusPurple.copy(alpha = 0.92f))
        "v2" -> listOf(Color(0xFF00695C), FocusIndigo)
        "v3" -> listOf(Color(0xFF1565C0), FocusCyan.copy(alpha = 0.9f))
        else -> listOf(Color(0xFF2E7D32), Color(0xFF00796B))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = gradientColors))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = volume.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = volume.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                    if (volume.pdfAssetName == null && isOfflineReady) {
                        IconButton(
                            onClick = onDeleteCachedPdf,
                            modifier = Modifier.testTag("manual_delete_cached_pdf")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "সংরক্ষিত PDF মুছুন",
                                tint = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
                Text(
                    text = if (isOfflineReady) {
                        "মোট ${BangladeshTime.toBengaliDigits(volume.totalPages.toString())} পৃষ্ঠা • অফলাইন পঠন প্রস্তুত"
                    } else {
                        "মোট ${BangladeshTime.toBengaliDigits(volume.totalPages.toString())} পৃষ্ঠা • সূচিপত্র অফলাইন, PDF সাইজ ${volume.approxSizeLabelBn}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        HeroShortcutPill("প্রচ্ছদ (১)") { onOpenPage(1) }
                    }
                    item {
                        HeroShortcutPill("ভূমিকা (২)") { onOpenPage(2) }
                    }
                    item {
                        HeroShortcutPill("মূল সূচী (৩)") { onOpenPage(3) }
                    }
                    item {
                        HeroShortcutPill("নির্ঘণ্ট (${BangladeshTime.toBengaliDigits(volume.indexPage.toString())})") {
                            onOpenPage(volume.indexPage)
                        }
                    }
                    item {
                        HeroShortcutPill("পৃষ্ঠায় যান", tag = "manual_hero_jump_button", onClick = onOpenPageJumpDialog)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroShortcutPill(
    label: String,
    tag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.2f),
        modifier = Modifier
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun TocEntryRow(
    item: BimaManualTocItem,
    showVolumeBadge: Boolean,
    childCount: Int,
    hasChildren: Boolean,
    isExpanded: Boolean,
    onOpenPage: () -> Unit,
    onToggleExpand: () -> Unit
) {
    val startPad = if (showVolumeBadge) 0.dp else when (item.level) {
        0 -> 0.dp
        1 -> 12.dp
        else -> 24.dp
    }
    val accentColor = when (item.part) {
        "আইন", "নীতিমালা" -> FocusIndigo
        "বিধিমালা", "জাতীয় বীমা নীতি", "DOS & DON'TS" -> FocusIncomeGreen
        "প্রবিধানমালা", "নির্দেশনা", "মোটর সার্কুলার" -> FocusPurple
        "নির্ঘণ্ট" -> FocusOrange
        else -> FocusCyan
    }
    val cardColor = when {
        showVolumeBadge -> MaterialTheme.colorScheme.surface
        item.level == 0 -> MaterialTheme.colorScheme.surface
        item.level == 1 -> accentColor.copy(alpha = 0.06f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val volBadge = if (showVolumeBadge) BimaManualCatalog.volumeById(item.volumeId).shortLabelBn else ""

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (item.level == 0 || showVolumeBadge) 2.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startPad)
            .clickable(onClick = onOpenPage)
            .testTag("manual_toc_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (item.level == 0) 34.dp else 22.dp)
                    .background(accentColor, RoundedCornerShape(2.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (showVolumeBadge) {
                    Text(
                        text = "$volBadge • ${item.part}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                Text(
                    text = item.title,
                    style = when {
                        showVolumeBadge -> MaterialTheme.typography.bodyMedium
                        item.level == 0 -> MaterialTheme.typography.titleSmall
                        item.level == 1 -> MaterialTheme.typography.bodyMedium
                        else -> MaterialTheme.typography.bodySmall
                    },
                    fontWeight = when {
                        item.level == 0 -> FontWeight.Bold
                        item.level == 1 || showVolumeBadge -> FontWeight.SemiBold
                        else -> FontWeight.Medium
                    }
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "পৃ. ${BangladeshTime.toBengaliDigits(item.page.toString())}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            if (hasChildren) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("manual_toc_expand_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (isExpanded) "উপ-অধ্যায় গুটিয়ে রাখুন" else "উপ-অধ্যায় দেখুন ($childCount টি)"
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PageJumpDialog(
    volume: BimaManualVolume,
    currentPage: Int,
    onDismiss: () -> Unit,
    onJumpToPage: (Int) -> Unit
) {
    var pageInput by remember(volume.id, currentPage) { mutableStateOf(currentPage.toString()) }
    val parsed = BimaManualCatalog.toAsciiDigits(pageInput.trim()).toIntOrNull()
    val isValid = parsed != null && parsed in 1..volume.totalPages

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "${volume.shortLabelBn}: পৃষ্ঠায় যান (১–${BangladeshTime.toBengaliDigits(volume.totalPages.toString())})"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "বাংলা বা ইংরেজি সংখ্যায় পৃষ্ঠা নম্বর লিখুন",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it },
                    singleLine = true,
                    label = { Text("পৃষ্ঠা নম্বর") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { if (parsed != null && parsed in 1..volume.totalPages) onJumpToPage(parsed) }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_page_jump_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (parsed != null) onJumpToPage(parsed) },
                enabled = isValid,
                modifier = Modifier.testTag("manual_page_jump_confirm")
            ) {
                Text("যান")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}
