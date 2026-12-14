package com.example.widget

import android.content.Context
import com.example.domain.widget.FocusWidgetSnapshot
import org.json.JSONArray
import org.json.JSONObject

object FocusWidgetStateStore {

    private const val PREFS_NAME = "focus_home_widget_v1"
    private const val KEY_SNAPSHOT = "snapshot_json"

    @Synchronized
    fun save(context: Context, snapshot: FocusWidgetSnapshot) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("uid", snapshot.uid)
            put("userName", snapshot.userName)
            put("ancestorUids", JSONArray().apply { snapshot.ancestorUids.forEach { put(it) } })
            put("isActiveUser", snapshot.isActiveUser)
            put("cycleEndDay", snapshot.cycleEndDay)
            put("snapshotDateIso", snapshot.snapshotDateIso)
            put("hasRunningChallenge", snapshot.hasRunningChallenge)
            put("challengeDayNumber", snapshot.challengeDayNumber)
            put("challengeDurationDays", snapshot.challengeDurationDays)
            put("challengeOverallPct", snapshot.challengeOverallPct)
            put("todayProspectsDone", snapshot.todayProspectsDone)
            put("todayProspectsTarget", snapshot.todayProspectsTarget)
            put("todayPlanShowsDone", snapshot.todayPlanShowsDone)
            put("todayPlanShowsTarget", snapshot.todayPlanShowsTarget)
            put("todayProposalsDone", snapshot.todayProposalsDone)
            put("todayProposalsTarget", snapshot.todayProposalsTarget)
            put("isCurrentlyCheckedIn", snapshot.isCurrentlyCheckedIn)
            put("hasCheckedInToday", snapshot.hasCheckedInToday)
            put("normalCheckInMinuteBdt", snapshot.normalCheckInMinuteBdt)
        }
        prefs.edit().putString(KEY_SNAPSHOT, obj.toString()).apply()
    }

    @Synchronized
    fun load(context: Context): FocusWidgetSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SNAPSHOT, null).orEmpty()
        if (raw.isBlank()) return FocusWidgetSnapshot()
        return runCatching {
            val o = JSONObject(raw)
            val ancArr = o.optJSONArray("ancestorUids")
            val ancestors = buildList {
                if (ancArr != null) {
                    for (i in 0 until ancArr.length()) {
                        ancArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
            FocusWidgetSnapshot(
                uid = o.optString("uid"),
                userName = o.optString("userName"),
                ancestorUids = ancestors,
                isActiveUser = o.optBoolean("isActiveUser", false),
                cycleEndDay = o.optInt("cycleEndDay", 15),
                snapshotDateIso = o.optString("snapshotDateIso"),
                hasRunningChallenge = o.optBoolean("hasRunningChallenge", false),
                challengeDayNumber = o.optInt("challengeDayNumber", 0),
                challengeDurationDays = o.optInt("challengeDurationDays", 90),
                challengeOverallPct = o.optDouble("challengeOverallPct", 0.0),
                todayProspectsDone = o.optInt("todayProspectsDone", 0),
                todayProspectsTarget = o.optInt("todayProspectsTarget", 10),
                todayPlanShowsDone = o.optInt("todayPlanShowsDone", 0),
                todayPlanShowsTarget = o.optInt("todayPlanShowsTarget", 0),
                todayProposalsDone = o.optInt("todayProposalsDone", 0),
                todayProposalsTarget = o.optInt("todayProposalsTarget", 0),
                isCurrentlyCheckedIn = o.optBoolean("isCurrentlyCheckedIn", false),
                hasCheckedInToday = o.optBoolean("hasCheckedInToday", false),
                normalCheckInMinuteBdt = o.optInt("normalCheckInMinuteBdt", 540)
            )
        }.getOrDefault(FocusWidgetSnapshot())
    }

    @Synchronized
    fun clear(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_SNAPSHOT).apply()
    }
}
