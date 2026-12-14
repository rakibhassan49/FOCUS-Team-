package com.example.domain.school

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.json.JSONArray

data class BimaManualVolume(
    val id: String,
    val shortLabelBn: String,
    val title: String,
    val subtitle: String,
    val totalPages: Int,
    val flipbookUrl: String,
    val pdfAssetName: String?,
    val pdfDownloadUrl: String,
    val approxSizeLabelBn: String,
    val tocAssetName: String,
    val linksAssetName: String,
    val partFilters: List<String>,
    val indexPage: Int
)

data class BimaManualTocItem(
    val id: String,
    val volumeId: String = "v1",
    val part: String,
    val level: Int,
    val parentId: String?,
    val title: String,
    val subtitle: String,
    val page: Int
)

data class BimaManualPageLink(
    val page: Int,
    val targetPage: Int,
    val leftNorm: Float,
    val topNorm: Float,
    val widthNorm: Float,
    val heightNorm: Float
)

data class BimaManualBookmark(
    val page: Int,
    val title: String
)

private data class RawTocJsonItem(
    val id: String = "",
    val volumeId: String = "",
    val part: String = "",
    val level: Int = 0,
    val parentId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val page: Int = 1
)

private data class RawLinkJsonItem(
    val p: Int = 1,
    val t: Int = 1,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val w: Double = 0.0,
    val h: Double = 0.0
)

object BimaManualCatalog {
    const val FLIPBOOK_URL = "https://heyzine.com/flip-book/0fade119b3.html"
    const val MANUAL_TITLE = "বীমা ম্যানুয়াল (১ম খন্ড)"
    const val MANUAL_SUBTITLE = "দ্বিতীয় সংস্করণঃ ২০২৫ • বীমা উন্নয়ন ও নিয়ন্ত্রণ কর্তৃপক্ষ (IDRA)"
    const val TOTAL_PAGES = 572
    const val PDF_ASSET_NAME = "bima_manual.pdf"
    const val TOC_ASSET_NAME = "bima_manual_toc.json"
    const val LINKS_ASSET_NAME = "bima_manual_links.json"

    val VOL_1 = BimaManualVolume(
        id = "v1",
        shortLabelBn = "১ম খন্ড",
        title = "বীমা ম্যানুয়াল (১ম খন্ড)",
        subtitle = "দ্বিতীয় সংস্করণঃ ২০২৫ • বীমা আইন, বিধি ও প্রবিধানমালা",
        totalPages = 572,
        flipbookUrl = "https://heyzine.com/flip-book/0fade119b3.html",
        pdfAssetName = "bima_manual.pdf",
        pdfDownloadUrl = "",
        approxSizeLabelBn = "অফলাইন সংযুক্ত (১৭ MB)",
        tocAssetName = "bima_manual_toc.json",
        linksAssetName = "bima_manual_links.json",
        partFilters = listOf("সবগুলো", "আইন", "বিধিমালা", "প্রবিধানমালা", "প্রারম্ভিক ও নির্ঘণ্ট"),
        indexPage = 564
    )

    val VOL_2 = BimaManualVolume(
        id = "v2",
        shortLabelBn = "২য় খন্ড",
        title = "বীমা ম্যানুয়াল (২য় খন্ড)",
        subtitle = "দ্বিতীয় সংস্করণঃ ২০২৫ • DOS & DON'TS, সার্কুলার (২০১১–২০) ও জাতীয় বীমা নীতি",
        totalPages = 557,
        flipbookUrl = "https://heyzine.com/flip-book/0ab08eb7e9.html",
        pdfAssetName = null,
        pdfDownloadUrl = "https://cdnm.heyzine.com/files/uploaded/0ab08eb7e9b9f9758c367ed354fb966c7389839a-9.pdf",
        approxSizeLabelBn = "৬৪ MB (অফলাইন সেভযোগ্য)",
        tocAssetName = "bima_manual_toc_v2.json",
        linksAssetName = "bima_manual_links_v2.json",
        partFilters = listOf("সবগুলো", "DOS & DON'TS", "সার্কুলার", "জাতীয় বীমা নীতি", "প্রারম্ভিক ও নির্ঘণ্ট"),
        indexPage = 555
    )

    val VOL_3 = BimaManualVolume(
        id = "v3",
        shortLabelBn = "৩য় খন্ড",
        title = "বীমা ম্যানুয়াল (৩য় খন্ড)",
        subtitle = "প্রথম সংস্করণঃ ২০২৫ • গাইডলাইন, সার্কুলার (২০০৩–২৬) ও পত্র নির্দেশনা",
        totalPages = 580,
        flipbookUrl = "https://heyzine.com/flip-book/7303163882.html",
        pdfAssetName = null,
        pdfDownloadUrl = "https://cdnm.heyzine.com/files/uploaded/v3/7303163882d7d56453c0dcdb30ff166be1b6f242-7.pdf",
        approxSizeLabelBn = "১০০ MB (অফলাইন সেভযোগ্য)",
        tocAssetName = "bima_manual_toc_v3.json",
        linksAssetName = "bima_manual_links_v3.json",
        partFilters = listOf("সবগুলো", "নীতিমালা", "সার্কুলার", "নির্দেশনা", "প্রারম্ভিক ও নির্ঘণ্ট"),
        indexPage = 577
    )

    val VOL_4 = BimaManualVolume(
        id = "v4",
        shortLabelBn = "৪র্থ খন্ড",
        title = "বীমা ম্যানুয়াল (৪র্থ খন্ড)",
        subtitle = "প্রথম সংস্করণঃ ২০২৫ • মোটর, এমআইএসসি ও বিবিধ সার্কুলার (১৯৭৩–২০১০)",
        totalPages = 326,
        flipbookUrl = "https://heyzine.com/flip-book/82b697dd08.html",
        pdfAssetName = null,
        pdfDownloadUrl = "https://cdnm.heyzine.com/files/uploaded/82b697dd088ec0808224b7bf5dcf9ee670507cf0-2.pdf",
        approxSizeLabelBn = "১০৫ MB (অফলাইন সেভযোগ্য)",
        tocAssetName = "bima_manual_toc_v4.json",
        linksAssetName = "bima_manual_links_v4.json",
        partFilters = listOf("সবগুলো", "মোটর সার্কুলার", "বিবিধ সার্কুলার", "প্রারম্ভিক ও নির্ঘণ্ট"),
        indexPage = 323
    )

    val VOLUMES = listOf(VOL_1, VOL_2, VOL_3, VOL_4)
    val TOTAL_ALL_PAGES: Int = VOLUMES.sumOf { it.totalPages }

    fun volumeById(volumeId: String): BimaManualVolume =
        VOLUMES.firstOrNull { it.id == volumeId } ?: VOL_1

    private const val PREFS_NAME = "bima_manual_prefs"
    private const val KEY_LAST_PAGE = "last_read_page"
    private const val KEY_BOOKMARKS = "bookmarks_json"
    private const val KEY_SELECTED_VOLUME = "selected_volume_id"

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val PART_FILTERS = VOL_1.partFilters

    fun parseTocJson(
        rawJson: String,
        defaultVolumeId: String = "v1",
        maxPages: Int = volumeById(defaultVolumeId).totalPages
    ): List<BimaManualTocItem> {
        if (rawJson.isBlank()) return emptyList()
        val type = Types.newParameterizedType(List::class.java, RawTocJsonItem::class.java)
        val adapter = moshi.adapter<List<RawTocJsonItem>>(type)
        val rawList = adapter.fromJson(rawJson).orEmpty()
        return rawList.map { item ->
            val vid = item.volumeId.ifBlank { defaultVolumeId }
            BimaManualTocItem(
                id = item.id,
                volumeId = vid,
                part = item.part,
                level = item.level,
                parentId = item.parentId?.takeIf { it.isNotBlank() },
                title = item.title,
                subtitle = item.subtitle,
                page = item.page.coerceIn(1, maxPages)
            )
        }
    }

    fun parseLinksJson(
        rawJson: String,
        maxPages: Int = TOTAL_PAGES
    ): Map<Int, List<BimaManualPageLink>> {
        if (rawJson.isBlank()) return emptyMap()
        val type = Types.newParameterizedType(List::class.java, RawLinkJsonItem::class.java)
        val adapter = moshi.adapter<List<RawLinkJsonItem>>(type)
        val rawList = adapter.fromJson(rawJson).orEmpty()
        val grouped = HashMap<Int, MutableList<BimaManualPageLink>>()
        for (obj in rawList) {
            val link = BimaManualPageLink(
                page = obj.p.coerceIn(1, maxPages),
                targetPage = obj.t.coerceIn(1, maxPages),
                leftNorm = obj.x.toFloat(),
                topNorm = obj.y.toFloat(),
                widthNorm = obj.w.toFloat(),
                heightNorm = obj.h.toFloat()
            )
            grouped.getOrPut(link.page) { mutableListOf() }.add(link)
        }
        return grouped
    }

    fun loadTocFromAssets(context: Context): List<BimaManualTocItem> =
        loadTocFromAssets(context, VOL_1)

    fun loadTocFromAssets(context: Context, volume: BimaManualVolume): List<BimaManualTocItem> = runCatching {
        context.assets.open(volume.tocAssetName).bufferedReader().use {
            parseTocJson(it.readText(), defaultVolumeId = volume.id, maxPages = volume.totalPages)
        }
    }.getOrDefault(emptyList())

    fun loadAllTocsFromAssets(context: Context): Map<String, List<BimaManualTocItem>> =
        VOLUMES.associate { vol -> vol.id to loadTocFromAssets(context, vol) }

    fun loadLinksFromAssets(context: Context): Map<Int, List<BimaManualPageLink>> =
        loadLinksFromAssets(context, VOL_1)

    fun loadLinksFromAssets(context: Context, volume: BimaManualVolume): Map<Int, List<BimaManualPageLink>> = runCatching {
        context.assets.open(volume.linksAssetName).bufferedReader().use {
            parseLinksJson(it.readText(), maxPages = volume.totalPages)
        }
    }.getOrDefault(emptyMap())

    fun toAsciiDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch in '০'..'৯') {
                sb.append(('0'.code + (ch.code - '০'.code)).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun matchesPartFilter(itemPart: String, selectedPart: String): Boolean = when (selectedPart) {
        "সবগুলো" -> true
        "প্রারম্ভিক ও নির্ঘণ্ট" -> itemPart == "প্রারম্ভিক" || itemPart == "নির্ঘণ্ট"
        else -> itemPart == selectedPart
    }

    fun buildChildCountMap(items: List<BimaManualTocItem>): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (item in items) {
            val pid = item.parentId ?: continue
            counts[pid] = (counts[pid] ?: 0) + 1
        }
        return counts
    }

    fun visibleTocItems(
        allItems: List<BimaManualTocItem>,
        selectedPart: String,
        query: String,
        expandedIds: Set<String>
    ): List<BimaManualTocItem> {
        val partFiltered = allItems.filter { matchesPartFilter(it.part, selectedPart) }
        val trimmedQuery = query.trim()
        if (trimmedQuery.isNotEmpty()) {
            return filterByQuery(partFiltered, trimmedQuery)
        }

        val visible = ArrayList<BimaManualTocItem>(partFiltered.size)
        val shownIds = HashSet<String>(partFiltered.size)
        for (item in partFiltered) {
            val pid = item.parentId
            val shouldShow = pid == null || (pid in expandedIds && pid in shownIds)
            if (shouldShow) {
                visible.add(item)
                shownIds.add(item.id)
            }
        }
        return visible
    }

    fun searchAllVolumes(
        tocsByVolume: Map<String, List<BimaManualTocItem>>,
        query: String
    ): List<BimaManualTocItem> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return emptyList()
        val combined = VOLUMES.flatMap { vol -> tocsByVolume[vol.id].orEmpty() }
        return filterByQuery(combined, trimmedQuery)
    }

    private fun filterByQuery(items: List<BimaManualTocItem>, trimmedQuery: String): List<BimaManualTocItem> {
        val qLower = trimmedQuery.lowercase()
        val qDigits = toAsciiDigits(qLower)
        val parsedTargetPage = qDigits.toIntOrNull()
        return items.filter { item ->
            item.title.lowercase().contains(qLower) ||
                item.subtitle.lowercase().contains(qLower) ||
                toAsciiDigits(item.title.lowercase()).contains(qDigits) ||
                (parsedTargetPage != null && item.page == parsedTargetPage) ||
                item.page.toString().contains(qDigits)
        }
    }

    fun resolveSectionForPage(allItems: List<BimaManualTocItem>, page: Int): BimaManualTocItem? {
        if (allItems.isEmpty()) return null
        val candidates = allItems.filter { it.page <= page }
        if (candidates.isEmpty()) return allItems.first()
        val maxPage = candidates.maxOf { it.page }
        val onExactPage = candidates.filter { it.page == maxPage }
        return onExactPage.minByOrNull { it.level } ?: candidates.last()
    }

    fun findTappedLinkTarget(
        linksForPage: List<BimaManualPageLink>,
        normX: Float,
        normY: Float
    ): Int? {
        if (linksForPage.isEmpty()) return null
        val match = linksForPage.firstOrNull { link ->
            val left = (link.leftNorm - 0.01f).coerceAtLeast(0f)
            val right = (link.leftNorm + link.widthNorm + 0.01f).coerceAtMost(1f)
            val top = (link.topNorm - 0.004f).coerceAtLeast(0f)
            val bottom = (link.topNorm + link.heightNorm + 0.004f).coerceAtMost(1f)
            normX in left..right && normY in top..bottom
        }
        return match?.targetPage
    }

    fun getSelectedVolumeId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SELECTED_VOLUME, "v1").orEmpty()
        return if (VOLUMES.any { it.id == saved }) saved else "v1"
    }

    fun saveSelectedVolumeId(context: Context, volumeId: String) {
        if (VOLUMES.none { it.id == volumeId }) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_VOLUME, volumeId)
            .apply()
    }

    fun getLastReadPage(context: Context, volumeId: String = "v1"): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val vol = volumeById(volumeId)
        val scopedKey = "${KEY_LAST_PAGE}_${vol.id}"
        val raw = if (prefs.contains(scopedKey) || vol.id != "v1") {
            prefs.getInt(scopedKey, 0)
        } else {
            prefs.getInt(KEY_LAST_PAGE, 0)
        }
        return raw.coerceIn(0, vol.totalPages)
    }

    fun saveLastReadPage(context: Context, page: Int) =
        saveLastReadPage(context, "v1", page)

    fun saveLastReadPage(context: Context, volumeId: String, page: Int) {
        val vol = volumeById(volumeId)
        val clamped = page.coerceIn(1, vol.totalPages)
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("${KEY_LAST_PAGE}_${vol.id}", clamped)
        if (vol.id == "v1") {
            editor.putInt(KEY_LAST_PAGE, clamped)
        }
        editor.apply()
    }

    fun getBookmarks(context: Context, volumeId: String = "v1"): List<BimaManualBookmark> = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val vol = volumeById(volumeId)
        val scopedKey = "${KEY_BOOKMARKS}_${vol.id}"
        val raw = when {
            prefs.contains(scopedKey) -> prefs.getString(scopedKey, "[]").orEmpty()
            vol.id == "v1" -> prefs.getString(KEY_BOOKMARKS, "[]").orEmpty()
            else -> "[]"
        }
        val arr = JSONArray(raw)
        val out = ArrayList<BimaManualBookmark>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val pg = o.getInt("p").coerceIn(1, vol.totalPages)
            val t = o.optString("t", "পৃষ্ঠা $pg")
            out.add(BimaManualBookmark(page = pg, title = t))
        }
        out.sortedBy { it.page }
    }.getOrDefault(emptyList())

    fun toggleBookmark(context: Context, page: Int, title: String): List<BimaManualBookmark> =
        toggleBookmark(context, "v1", page, title)

    fun toggleBookmark(
        context: Context,
        volumeId: String,
        page: Int,
        title: String
    ): List<BimaManualBookmark> {
        val vol = volumeById(volumeId)
        val clamped = page.coerceIn(1, vol.totalPages)
        val current = getBookmarks(context, vol.id).toMutableList()
        val existingIdx = current.indexOfFirst { it.page == clamped }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            current.add(BimaManualBookmark(page = clamped, title = title.ifBlank { "পৃষ্ঠা $clamped" }))
        }
        val sorted = current.sortedBy { it.page }
        val arr = JSONArray()
        sorted.forEach { bm ->
            val obj = org.json.JSONObject()
            obj.put("p", bm.page)
            obj.put("t", bm.title)
            arr.put(obj)
        }
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("${KEY_BOOKMARKS}_${vol.id}", arr.toString())
        if (vol.id == "v1") {
            editor.putString(KEY_BOOKMARKS, arr.toString())
        }
        editor.apply()
        return sorted
    }
}
