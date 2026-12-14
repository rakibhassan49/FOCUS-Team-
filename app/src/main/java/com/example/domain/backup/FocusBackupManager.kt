package com.example.domain.backup

import com.example.data.local.BookmarkedNewsEntity
import com.example.data.local.OfflineJsonCache
import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.UserProfile
import com.example.domain.policy.PolicySearchResult
import com.example.domain.time.BangladeshTime
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

data class BackupSummary(
    val schemaVersion: Int,
    val exportedAtBdt: String,
    val exportedAtEpochMs: Long,
    val ownerUid: String,
    val ownerName: String,
    val prospectCount: Int,
    val historyEventCount: Int,
    val callAndActivityLogCount: Int,
    val attendanceCount: Int,
    val policySearchCount: Int,
    val bookmarkCount: Int
)

data class BackupBundle(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long,
    val exportedAtBdt: String,
    val ownerUid: String,
    val userProfile: UserProfile?,
    val customBottomNavRoutes: List<String>,
    val prospects: List<Prospect>,
    val prospectHistories: Map<String, List<ProspectHistoryEvent>>,
    val activityLogs: List<ActivityLog>,
    val attendanceRecords: List<AttendanceRecord>,
    val behaviorCoachJson: JSONObject? = null,
    val policySearchHistory: List<PolicySearchResult> = emptyList(),
    val bookmarkedNews: List<BookmarkedNewsEntity> = emptyList()
) {
    fun toSummary(): BackupSummary = BackupSummary(
        schemaVersion = schemaVersion,
        exportedAtBdt = exportedAtBdt,
        exportedAtEpochMs = exportedAtEpochMs,
        ownerUid = ownerUid,
        ownerName = userProfile?.name.orEmpty(),
        prospectCount = prospects.size,
        historyEventCount = prospectHistories.values.sumOf { it.size },
        callAndActivityLogCount = activityLogs.size,
        attendanceCount = attendanceRecords.size,
        policySearchCount = policySearchHistory.size,
        bookmarkCount = bookmarkedNews.size
    )

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

object FocusBackupManager {
    private const val APP_ID_VALUE = "FOCUS"

    fun encodeBackupJson(bundle: BackupBundle): String {
        val root = JSONObject().apply {
            put("appId", APP_ID_VALUE)
            put("schemaVersion", bundle.schemaVersion)
            put("exportedAtEpochMs", bundle.exportedAtEpochMs)
            put("exportedAtBdt", bundle.exportedAtBdt)
            put("ownerUid", bundle.ownerUid)

            if (bundle.userProfile != null) {
                val arr = JSONArray(OfflineJsonCache.encodeUsers(listOf(bundle.userProfile)))
                if (arr.length() > 0) {
                    put("userProfile", arr.getJSONObject(0))
                }
            }

            put("settings", JSONObject().apply {
                put("customBottomNavRoutes", JSONArray().apply {
                    bundle.customBottomNavRoutes.forEach { put(it) }
                })
            })

            val sanitizedProspects = bundle.prospects.map { p ->
                p.copy(
                    planShownCount = p.planShownCount.coerceIn(0L, 1L),
                    proposalCompletedCount = p.proposalCompletedCount.coerceIn(0L, 1L)
                )
            }
            put("prospects", JSONArray(OfflineJsonCache.encodeProspects(sanitizedProspects)))

            val historyArr = JSONArray()
            bundle.prospectHistories.forEach { (prospectId, events) ->
                val sortedEvents = events.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                val eventsJson = JSONArray()
                sortedEvents.forEach { ev ->
                    eventsJson.put(
                        JSONObject().apply {
                            put("id", ev.id)
                            put("ownerUid", ev.ownerUid)
                            put("ancestorUids", JSONArray().apply { ev.ancestorUids.forEach { put(it) } })
                            put("actorUid", ev.actorUid)
                            put("actorName", ev.actorName)
                            put("actorRole", ev.actorRole)
                            put("eventType", ev.eventType)
                            put("description", ev.description)
                            put("createdAtBdt", ev.createdAtBdt)
                            put("createdAtMs", ev.createdAt?.toDate()?.time ?: 0L)
                        }
                    )
                }
                historyArr.put(
                    JSONObject().apply {
                        put("prospectId", prospectId)
                        put("events", eventsJson)
                    }
                )
            }
            put("prospectHistories", historyArr)

            val activityArr = JSONArray()
            bundle.activityLogs.forEach { log ->
                activityArr.put(
                    JSONObject().apply {
                        put("id", log.id)
                        put("actorUid", log.actorUid)
                        put("prospectOwnerUid", log.prospectOwnerUid)
                        put("prospectId", log.prospectId)
                        put("ancestorUids", JSONArray().apply { log.ancestorUids.forEach { put(it) } })
                        put("type", log.type)
                        put("dateBdt", log.dateBdt)
                        put("minutes", log.minutes)
                        put("note", log.note)
                        put("createdAtMs", log.createdAt?.toDate()?.time ?: 0L)
                    }
                )
            }
            put("activityLogs", activityArr)

            put("attendanceRecords", JSONArray(OfflineJsonCache.encodeAttendanceList(bundle.attendanceRecords)))

            if (bundle.behaviorCoachJson != null) {
                put("behaviorCoach", bundle.behaviorCoachJson)
            }

            put(
                "policySearchHistory",
                JSONArray(OfflineJsonCache.encodePolicySearchHistory(bundle.policySearchHistory))
            )

            val bookmarkArr = JSONArray()
            bundle.bookmarkedNews.forEach { b ->
                bookmarkArr.put(
                    JSONObject().apply {
                        put("link", b.link)
                        put("title", b.title)
                        put("sourceName", b.sourceName)
                        put("publishedAt", b.publishedAt)
                        put("summary", b.summary)
                        put("isGuardianRelated", b.isGuardianRelated)
                        put("savedAtEpochMs", b.savedAtEpochMs)
                        put("publishedEpochMs", b.publishedEpochMs)
                        put("categoryLabel", b.categoryLabel)
                    }
                )
            }
            put("bookmarkedNews", bookmarkArr)
        }
        return root.toString(2)
    }

    fun decodeBackupJson(rawJson: String): Result<BackupBundle> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("ব্যাকআপ ফাইলটি খালি।"))
        }
        return runCatching {
            val root = JSONObject(trimmed)
            val appId = root.optString("appId")
            if (appId != APP_ID_VALUE) {
                throw IllegalArgumentException("এটি সঠিক FOCUS ব্যাকআপ ফাইল নয়।")
            }
            val schemaVersion = root.optInt("schemaVersion", 0)
            if (schemaVersion < 1) {
                throw IllegalArgumentException("ব্যাকআপ ফাইলের ভার্সন সমর্থিত নয়।")
            }

            val exportedAtEpochMs = root.optLong("exportedAtEpochMs", BangladeshTime.nowEpochMs())
            val exportedAtBdt = root.optString("exportedAtBdt").ifBlank {
                BangladeshTime.formatEpochDateTimeBn(exportedAtEpochMs)
            }
            val ownerUid = root.optString("ownerUid")

            val profileObj = root.optJSONObject("userProfile")
            val userProfile = profileObj?.let {
                OfflineJsonCache.decodeUsers(JSONArray().apply { put(it) }.toString()).firstOrNull()
            }

            val settingsObj = root.optJSONObject("settings")
            val customRoutes = buildList {
                val arr = settingsObj?.optJSONArray("customBottomNavRoutes")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val r = arr.optString(i).trim()
                        if (r.isNotBlank()) add(r)
                    }
                }
            }

            val prospectsRaw = root.optJSONArray("prospects")?.toString() ?: "[]"
            val prospects = OfflineJsonCache.decodeProspects(prospectsRaw).map { p ->
                p.copy(
                    planShownCount = p.planShownCount.coerceIn(0L, 1L),
                    proposalCompletedCount = p.proposalCompletedCount.coerceIn(0L, 1L)
                )
            }

            val histories = linkedMapOf<String, List<ProspectHistoryEvent>>()
            val histArr = root.optJSONArray("prospectHistories") ?: JSONArray()
            for (i in 0 until histArr.length()) {
                val item = histArr.optJSONObject(i) ?: continue
                val pid = item.optString("prospectId")
                if (pid.isBlank()) continue
                val evArr = item.optJSONArray("events") ?: JSONArray()
                val events = buildList {
                    for (j in 0 until evArr.length()) {
                        val o = evArr.optJSONObject(j) ?: continue
                        val tsMs = o.optLong("createdAtMs", 0L)
                        add(
                            ProspectHistoryEvent(
                                id = o.optString("id"),
                                ownerUid = o.optString("ownerUid"),
                                ancestorUids = jsonArrayToStringList(o.optJSONArray("ancestorUids")),
                                actorUid = o.optString("actorUid"),
                                actorName = o.optString("actorName"),
                                actorRole = o.optString("actorRole"),
                                eventType = o.optString("eventType"),
                                description = o.optString("description"),
                                createdAtBdt = o.optString("createdAtBdt"),
                                createdAt = if (tsMs > 0L) Timestamp(Date(tsMs)) else null
                            )
                        )
                    }
                }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                histories[pid] = events
            }

            val actArr = root.optJSONArray("activityLogs") ?: JSONArray()
            val activityLogs = buildList {
                for (i in 0 until actArr.length()) {
                    val o = actArr.optJSONObject(i) ?: continue
                    val tsMs = o.optLong("createdAtMs", 0L)
                    add(
                        ActivityLog(
                            id = o.optString("id"),
                            actorUid = o.optString("actorUid"),
                            prospectOwnerUid = o.optString("prospectOwnerUid"),
                            prospectId = o.optString("prospectId"),
                            ancestorUids = jsonArrayToStringList(o.optJSONArray("ancestorUids")),
                            type = o.optString("type"),
                            dateBdt = o.optString("dateBdt"),
                            minutes = o.optLong("minutes", 0L),
                            note = o.optString("note"),
                            createdAt = if (tsMs > 0L) Timestamp(Date(tsMs)) else null
                        )
                    )
                }
            }

            val attRaw = root.optJSONArray("attendanceRecords")?.toString() ?: "[]"
            val attendanceRecords = OfflineJsonCache.decodeAttendanceList(attRaw)

            val behaviorCoachJson = root.optJSONObject("behaviorCoach")

            val policyRaw = root.optJSONArray("policySearchHistory")?.toString() ?: "[]"
            val policySearchHistory = OfflineJsonCache.decodePolicySearchHistory(policyRaw)

            val bookmarkArr = root.optJSONArray("bookmarkedNews") ?: JSONArray()
            val bookmarkedNews = buildList {
                for (i in 0 until bookmarkArr.length()) {
                    val o = bookmarkArr.optJSONObject(i) ?: continue
                    val link = o.optString("link")
                    if (link.isBlank()) continue
                    add(
                        BookmarkedNewsEntity(
                            link = link,
                            title = o.optString("title"),
                            sourceName = o.optString("sourceName"),
                            publishedAt = o.optString("publishedAt"),
                            summary = o.optString("summary"),
                            isGuardianRelated = o.optBoolean("isGuardianRelated", false),
                            savedAtEpochMs = o.optLong("savedAtEpochMs", 0L),
                            publishedEpochMs = o.optLong("publishedEpochMs", 0L),
                            categoryLabel = o.optString("categoryLabel")
                        )
                    )
                }
            }

            BackupBundle(
                schemaVersion = schemaVersion,
                exportedAtEpochMs = exportedAtEpochMs,
                exportedAtBdt = exportedAtBdt,
                ownerUid = ownerUid,
                userProfile = userProfile,
                customBottomNavRoutes = customRoutes,
                prospects = prospects,
                prospectHistories = histories,
                activityLogs = activityLogs,
                attendanceRecords = attendanceRecords,
                behaviorCoachJson = behaviorCoachJson,
                policySearchHistory = policySearchHistory,
                bookmarkedNews = bookmarkedNews
            )
        }
    }

    private fun jsonArrayToStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                add(arr.optString(i))
            }
        }
    }
}
