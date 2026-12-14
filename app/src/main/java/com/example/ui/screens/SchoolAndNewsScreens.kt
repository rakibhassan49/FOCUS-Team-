package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.local.BookmarkedNewsEntity
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.remote.NewsArticle
import com.example.data.remote.RssNewsService
import com.example.domain.school.GuardianCatalog
import com.example.domain.school.InsurancePlan
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import com.example.ui.viewmodel.UiState

private enum class SchoolTab {
    GRID, PLANS, TIPS, BOOKS, MANUAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolScreen(
    tips: List<SchoolTip>,
    books: List<SchoolBook>,
    initialTipId: String? = null,
    onConsumeInitialTip: () -> Unit = {},
    onRecordReadingSeconds: (Long) -> Unit = {},
    onBack: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var activeStartMs by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    var isForeground by remember { mutableStateOf(true) }

    fun flushElapsedReading() {
        if (!isForeground || activeStartMs <= 0L) return
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val deltaSec = ((nowElapsed - activeStartMs).coerceAtLeast(0L)) / 1000L
        activeStartMs = nowElapsed
        if (deltaSec > 0L) {
            onRecordReadingSeconds(deltaSec)
        }
    }

    LaunchedEffect(isForeground) {
        if (isForeground) {
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                flushElapsedReading()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        activeStartMs = android.os.SystemClock.elapsedRealtime()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    activeStartMs = android.os.SystemClock.elapsedRealtime()
                    isForeground = true
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    flushElapsedReading()
                    isForeground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            flushElapsedReading()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var activeTab by remember { mutableStateOf(SchoolTab.GRID) }
    var selectedPlan by remember { mutableStateOf<InsurancePlan?>(null) }
    var selectedTip by remember { mutableStateOf<SchoolTip?>(null) }
    var selectedBook by remember { mutableStateOf<SchoolBook?>(null) }
    var selectedChapter by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(initialTipId, tips) {
        val tipId = initialTipId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val match = tips.firstOrNull { it.id == tipId }
        activeTab = SchoolTab.TIPS
        if (match != null) {
            selectedTip = match
            onConsumeInitialTip()
        } else if (tips.isNotEmpty()) {
            onConsumeInitialTip()
        }
    }

    fun handleBack() {
        when {
            selectedChapter != null -> selectedChapter = null
            selectedBook != null -> selectedBook = null
            selectedTip != null -> selectedTip = null
            selectedPlan != null -> selectedPlan = null
            activeTab != SchoolTab.GRID -> activeTab = SchoolTab.GRID
            else -> onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    if (activeTab == SchoolTab.MANUAL &&
        selectedPlan == null &&
        selectedTip == null &&
        selectedBook == null &&
        selectedChapter == null
    ) {
        BimaManualScreen(
            onBack = { activeTab = SchoolTab.GRID }
        )
        return
    }

    val title = when {
        selectedChapter != null -> selectedChapter!!.first
        selectedBook != null -> selectedBook!!.title
        selectedTip != null -> selectedTip!!.title
        selectedPlan != null -> selectedPlan!!.nameBn
        else -> when (activeTab) {
            SchoolTab.GRID -> "স্কুল (প্রশিক্ষণ ও প্ল্যান)"
            SchoolTab.PLANS -> "গার্ডিয়ান লাইফ প্ল্যান সমূহ"
            SchoolTab.TIPS -> "টিপস"
            SchoolTab.BOOKS -> "বইয়ের তাক"
            SchoolTab.MANUAL -> "বীমা ম্যানুয়াল"
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(title) },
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
                .padding(innerPadding)
        ) {
            if (selectedPlan != null) {
                val p = selectedPlan!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${p.planNumber} • ${p.categoryBn}", style = MaterialTheme.typography.labelLarge, color = FocusIndigo)
                            Text(p.nameBn, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(p.englishTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("মেয়াদ: ${p.termSummaryBn} • বয়স: ${p.entryAgeRange}", style = MaterialTheme.typography.bodySmall)
                            Text("${p.minSumAssuredOrPremiumBn} • প্রদান পদ্ধতি: ${p.paymentModesBn}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = FocusIndigo)
                            Text(p.summaryBn, style = MaterialTheme.typography.bodyMedium)
                            HorizontalDivider()
                            Text("মূল সুবিধাসমূহ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FocusIncomeGreen)
                            p.benefitsBn.forEach { b -> Text("• $b", style = MaterialTheme.typography.bodyMedium) }
                            if (p.conditionsBn.isNotEmpty()) {
                                HorizontalDivider()
                                Text("প্ল্যানের শর্তসমূহ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FocusPurple)
                                p.conditionsBn.forEach { c -> Text("• $c", style = MaterialTheme.typography.bodyMedium) }
                            }
                            if (p.ridersBn.isNotEmpty()) {
                                HorizontalDivider()
                                Text("সহযোগী বীমা (Riders)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = FocusOrange)
                                p.ridersBn.forEach { r -> Text("• $r", style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                    }
                }
                return@Column
            }

            if (selectedTip != null) {
                val tip = selectedTip!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(tip.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            HorizontalDivider()
                            Text(tip.details, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                return@Column
            }

            if (selectedChapter != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(selectedChapter!!.first, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            HorizontalDivider()
                            Text(selectedChapter!!.second, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                return@Column
            }

            if (selectedBook != null) {
                val book = selectedBook!!
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(book.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("লেখক: ${book.author}", style = MaterialTheme.typography.bodySmall, color = FocusIndigo)
                                if (book.description.isNotBlank()) {
                                    Text(book.description, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    item {
                        Text("অধ্যায় সমূহ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    items(book.chapters) { ch ->
                        val chTitle = (ch["title"] as? String).orEmpty()
                        val chBody = (ch["content"] as? String).orEmpty()
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth().clickable { selectedChapter = chTitle to chBody }
                        ) {
                            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(chTitle, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("পড়ুন ›", color = FocusIndigo, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                return@Column
            }

            when (activeTab) {
                SchoolTab.GRID -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DashboardMetricTile(
                                title = "প্ল্যান সমূহ",
                                value = "${BangladeshTime.toBengaliDigits(GuardianCatalog.guardianPlans.size.toString())} টি",
                                icon = Icons.Filled.Policy,
                                tint = FocusIndigo,
                                onClick = { activeTab = SchoolTab.PLANS },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("school_tile_plans")
                            )
                            DashboardMetricTile(
                                title = "টিপস",
                                value = "${BangladeshTime.toBengaliDigits(tips.size.toString())} টি",
                                icon = Icons.Filled.Lightbulb,
                                tint = FocusOrange,
                                onClick = { activeTab = SchoolTab.TIPS },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("school_tile_tips")
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DashboardMetricTile(
                                title = "বই",
                                value = "${BangladeshTime.toBengaliDigits(books.size.toString())} টি",
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                tint = FocusPurple,
                                onClick = { activeTab = SchoolTab.BOOKS },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("school_tile_books")
                            )
                            DashboardMetricTile(
                                title = "বীমা ম্যানুয়াল",
                                value = "${BangladeshTime.toBengaliDigits(com.example.domain.school.BimaManualCatalog.VOLUMES.size.toString())} খন্ড",
                                icon = Icons.AutoMirrored.Filled.LibraryBooks,
                                tint = FocusIncomeGreen,
                                onClick = { activeTab = SchoolTab.MANUAL },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("school_tile_manual")
                            )
                        }
                    }
                }

                SchoolTab.PLANS -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(GuardianCatalog.guardianPlans, key = { it.id }) { plan ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth().clickable { selectedPlan = plan }
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${plan.planNumber} • ${plan.categoryBn}", style = MaterialTheme.typography.labelSmall, color = FocusIndigo)
                                    Text(plan.nameBn, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(plan.summaryBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                        }
                    }
                }

                SchoolTab.TIPS -> {
                    if (tips.isEmpty()) {
                        BoxEmptyMessage("অ্যাডমিন এখনো কোনো টিপস যুক্ত করেননি")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(tips, key = { it.id }) { tip ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth().clickable { selectedTip = tip }
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(tip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(tip.details, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                SchoolTab.BOOKS -> {
                    if (books.isEmpty()) {
                        BoxEmptyMessage("বইয়ের তাকে এখনো কোনো বই যুক্ত হয়নি")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(books, key = { it.id }) { book ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth().clickable { selectedBook = book }
                                ) {
                                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (book.coverUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = book.coverUrl,
                                                contentDescription = book.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp))
                                            )
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = FocusPurple.copy(alpha = 0.14f),
                                                modifier = Modifier.size(64.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = FocusPurple, modifier = Modifier.padding(16.dp))
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(book.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("অধ্যায়: ${BangladeshTime.toBengaliDigits(book.chapters.size.toString())} টি", style = MaterialTheme.typography.labelSmall, color = FocusIndigo)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SchoolTab.MANUAL -> Unit
            }
        }
    }
}

fun mergeLiveAndBookmarkedNews(
    liveArticles: List<NewsArticle>,
    bookmarkedNews: List<BookmarkedNewsEntity>,
    threeMonthCutoffMs: Long = java.time.ZonedDateTime.now(BangladeshTime.BD_ZONE)
        .minusMonths(3)
        .toInstant()
        .toEpochMilli()
): List<NewsArticle> {
    val liveBengali = liveArticles.filter {
        RssNewsService.isEligibleBangladeshBengaliNews(it) &&
            (it.publishedEpochMs == 0L || it.publishedEpochMs >= threeMonthCutoffMs)
    }
    val liveLinks = liveBengali.mapTo(HashSet()) { it.link }
    val retainedBookmarked = bookmarkedNews
        .asSequence()
        .filter {
            it.link.isNotBlank() &&
                it.link !in liveLinks &&
                RssNewsService.isStrictBengaliHeadline(it.title) &&
                (it.publishedEpochMs == 0L || it.publishedEpochMs >= threeMonthCutoffMs)
        }
        .map { item ->
            val draft = NewsArticle(
                title = item.title,
                link = item.link,
                sourceName = item.sourceName,
                publishedAt = item.publishedAt,
                summary = item.summary,
                isGuardianRelated = item.isGuardianRelated,
                publishedEpochMs = item.publishedEpochMs,
                categoryLabel = item.categoryLabel,
                priorityRank = if (item.isGuardianRelated) 0 else 2
            )
            val cat = RssNewsService.classifyCategory(draft)
            draft.copy(
                isGuardianRelated = (cat == com.example.data.remote.NewsTopicCategory.GUARDIAN),
                priorityRank = cat.ordinal
            )
        }
        .filter { RssNewsService.isEligibleBangladeshBengaliNews(it) }
        .toList()

    return RssNewsService.deduplicateSameEventStories(liveBengali + retainedBookmarked)
        .sortedWith(
            compareBy<NewsArticle> {
                if (RssNewsService.classifyCategory(it) == com.example.data.remote.NewsTopicCategory.GUARDIAN) 0 else 1
            }
                .thenByDescending { if (it.publishedEpochMs > 0L) it.publishedEpochMs else Long.MIN_VALUE }
                .thenBy { RssNewsService.trustedOutletPriority(it.sourceName, it.link) }
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardianNewsScreen(
    liveNewsState: UiState<List<NewsArticle>>,
    bookmarkedNews: List<BookmarkedNewsEntity>,
    onRefresh: () -> Unit,
    onToggleBookmark: (NewsArticle, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showBookmarksOnly by remember { mutableStateOf(false) }

    BackHandler {
        if (showBookmarksOnly) showBookmarksOnly = false else onBack()
    }

    val bookmarkedLinks = remember(bookmarkedNews) { bookmarkedNews.map { it.link }.toSet() }
    val sortedBookmarks = remember(bookmarkedNews) {
        bookmarkedNews
            .map { item ->
                val draft = NewsArticle(
                    title = item.title,
                    link = item.link,
                    sourceName = item.sourceName,
                    publishedAt = item.publishedAt,
                    summary = item.summary,
                    isGuardianRelated = item.isGuardianRelated,
                    publishedEpochMs = item.publishedEpochMs,
                    categoryLabel = item.categoryLabel,
                    priorityRank = if (item.isGuardianRelated) 0 else 2
                )
                val cat = RssNewsService.classifyCategory(draft)
                item to (cat == com.example.data.remote.NewsTopicCategory.GUARDIAN)
            }
            .filter { (item, _) ->
                RssNewsService.isStrictBengaliHeadline(item.title) &&
                    RssNewsService.isTrustedNewsSource(item.sourceName, item.link)
            }
            .sortedWith(
                compareByDescending<Pair<BookmarkedNewsEntity, Boolean>> { it.second }
                    .thenByDescending { if (it.first.publishedEpochMs > 0L) it.first.publishedEpochMs else Long.MIN_VALUE }
            )
            .map { it.first }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(if (showBookmarksOnly) "সংরক্ষিত বুকমার্ক" else "গার্ডিয়ান নিউজ") },
                navigationIcon = {
                    IconButton(onClick = { if (showBookmarksOnly) showBookmarksOnly = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showBookmarksOnly = !showBookmarksOnly },
                        modifier = Modifier.testTag("news_bookmarks_toggle")
                    ) {
                        Icon(
                            Icons.Filled.Bookmarks,
                            contentDescription = "বুকমার্ক",
                            tint = if (showBookmarksOnly) FocusOrange else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (!showBookmarksOnly) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "রিফ্রেশ")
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
            if (!showBookmarksOnly) {
                Surface(
                    color = FocusOrange.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "বাংলাদেশের বাংলা সংবাদ • গার্ডিয়ান লাইফ সবার উপরে • সর্বশেষ খবর শীর্ষে",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusOrange,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            if (showBookmarksOnly) {
                if (sortedBookmarks.isEmpty()) {
                    BoxEmptyMessage("কোনো বুকমার্ক করা সংবাদ নেই")
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(sortedBookmarks, key = { it.link }) { item ->
                            val draft = NewsArticle(
                                title = item.title,
                                link = item.link,
                                sourceName = item.sourceName,
                                publishedAt = item.publishedAt,
                                summary = item.summary,
                                isGuardianRelated = item.isGuardianRelated,
                                publishedEpochMs = item.publishedEpochMs,
                                categoryLabel = item.categoryLabel
                            )
                            val cat = RssNewsService.classifyCategory(draft)
                            val article = draft.copy(
                                isGuardianRelated = (cat == com.example.data.remote.NewsTopicCategory.GUARDIAN),
                                priorityRank = cat.ordinal
                            )
                            NewsArticleCard(
                                article = article,
                                isBookmarked = true,
                                onToggleBookmark = { onToggleBookmark(article, true) },
                                onOpenLink = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.link)))
                                    }
                                }
                            )
                        }
                    }
                }
                return@Column
            }

            when (liveNewsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    if (sortedBookmarks.isNotEmpty()) {
                        val retained = remember(sortedBookmarks) {
                            mergeLiveAndBookmarkedNews(emptyList(), sortedBookmarks)
                        }
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(retained, key = { it.link }) { article ->
                                NewsArticleCard(
                                    article = article,
                                    isBookmarked = true,
                                    onToggleBookmark = { onToggleBookmark(article, true) },
                                    onOpenLink = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.link)))
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(liveNewsState.message)
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onRefresh) { Text("আবার চেষ্টা করুন") }
                        }
                    }
                }
                is UiState.Success -> {
                    val articles = remember(liveNewsState.data, bookmarkedNews) {
                        mergeLiveAndBookmarkedNews(liveNewsState.data, bookmarkedNews)
                    }
                    if (articles.isEmpty()) {
                        BoxEmptyMessage("বিগত ৩ মাসের মধ্যে বাংলাদেশের কোনো বাংলা সংবাদ পাওয়া যায়নি")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.testTag("guardian_news_list")
                        ) {
                            items(articles, key = { it.link }) { article ->
                                val isBm = article.link in bookmarkedLinks
                                NewsArticleCard(
                                    article = article,
                                    isBookmarked = isBm,
                                    onToggleBookmark = { onToggleBookmark(article, isBm) },
                                    onOpenLink = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.link)))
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
}

@Composable
private fun NewsArticleCard(
    article: NewsArticle,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onOpenLink: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenLink)
            .testTag("news_article_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Newspaper / Source Name badge in GREEN + Publication Date beside it
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = FocusIncomeGreen.copy(alpha = 0.14f),
                        modifier = Modifier.testTag("news_source_badge")
                    ) {
                        Text(
                            text = article.sourceName.ifBlank { "সংবাদ মাধ্যম" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = FocusIncomeGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (article.publishedAt.isNotBlank()) {
                        Text(
                            text = article.publishedAt,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.testTag("news_bookmark_button")
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "বুকমার্ক",
                        tint = if (isBookmarked) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (article.categoryLabel.isNotBlank() || article.isGuardianRelated) {
                val badgeLabel = if (article.isGuardianRelated) {
                    "গার্ডিয়ান লাইফ শীর্ষ সংবাদ"
                } else {
                    article.categoryLabel.ifBlank { "বীমা ও ব্যাংক সংবাদ" }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (article.isGuardianRelated) FocusOrange.copy(alpha = 0.15f) else FocusCyan.copy(alpha = 0.13f),
                    modifier = if (article.isGuardianRelated) Modifier.testTag("news_guardian_badge") else Modifier
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (article.isGuardianRelated) FocusOrange else FocusCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = article.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (article.summary.isNotBlank()) {
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("news_summary_text")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("মূল সংবাদ পড়ুন", style = MaterialTheme.typography.labelSmall, color = FocusIndigo, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(14.dp))
            }
        }
    }
}
