package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AttendanceRecord
import com.example.domain.attendance.AttendanceLogic
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.attendanceDataStore by preferencesDataStore(name = "focus_attendance_prefs")

class AttendanceLocalStore(private val context: Context) {

    private fun keyDate(uid: String) = stringPreferencesKey("att_date_$uid")
    private fun keyMonth(uid: String) = stringPreferencesKey("att_month_$uid")
    private fun keyCheckedIn(uid: String) = booleanPreferencesKey("att_checked_in_$uid")
    private fun keyActiveStart(uid: String) = longPreferencesKey("att_active_start_$uid")
    private fun keyTotalMinutes(uid: String) = longPreferencesKey("att_total_mins_$uid")
    private fun keyFirstTime(uid: String) = stringPreferencesKey("att_first_time_$uid")
    private fun keySessions(uid: String) = stringPreferencesKey("att_sessions_$uid")

    fun observeAttendance(uid: String): Flow<AttendanceRecord?> =
        context.attendanceDataStore.data.map { prefs -> decodeRecord(uid, prefs) }

    suspend fun getAttendanceOnce(uid: String): AttendanceRecord? {
        val prefs = context.attendanceDataStore.data.first()
        return decodeRecord(uid, prefs)
    }

    suspend fun saveAttendance(uid: String, record: AttendanceRecord) {
        context.attendanceDataStore.edit { prefs ->
            prefs[keyDate(uid)] = record.dateBdt
            prefs[keyMonth(uid)] = record.monthKey
            prefs[keyCheckedIn(uid)] = record.isCheckedIn
            prefs[keyActiveStart(uid)] = record.activeCheckInMs
            prefs[keyTotalMinutes(uid)] = record.totalMinutes
            prefs[keyFirstTime(uid)] = record.firstCheckInTimeBdt
            prefs[keySessions(uid)] = encodeSessions(record.sessions)
        }
    }

    /**
     * Settles an open local attendance record if its date is before todayIso (midnight passed).
     * Returns the settled record if settlement occurred, or null otherwise.
     */
    suspend fun settleIfPastDay(uid: String, todayIso: String = BangladeshTime.todayIso()): AttendanceRecord? {
        val current = getAttendanceOnce(uid) ?: return null
        val settled = AttendanceLogic.settleAtNinePmIfPastDay(current, todayIso) ?: return null
        saveAttendance(uid, settled)
        return settled
    }

    private fun decodeRecord(uid: String, prefs: Preferences): AttendanceRecord? {
        val dateBdt = prefs[keyDate(uid)] ?: return null
        if (dateBdt.isBlank()) return null
        return AttendanceRecord(
            id = "${uid}_$dateBdt",
            uid = uid,
            dateBdt = dateBdt,
            monthKey = prefs[keyMonth(uid)].orEmpty(),
            isCheckedIn = prefs[keyCheckedIn(uid)] ?: false,
            activeCheckInMs = prefs[keyActiveStart(uid)] ?: 0L,
            totalMinutes = prefs[keyTotalMinutes(uid)] ?: 0L,
            firstCheckInTimeBdt = prefs[keyFirstTime(uid)].orEmpty(),
            sessions = decodeSessions(prefs[keySessions(uid)].orEmpty())
        )
    }

    private fun encodeSessions(sessions: List<Map<String, Any>>): String {
        val arr = JSONArray()
        sessions.forEach { map ->
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeSessions(json: String): List<Map<String, Any>> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val map = mutableMapOf<String, Any>()
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        map[k] = obj.get(k)
                    }
                    add(map)
                }
            }
        }.getOrDefault(emptyList())
    }
}
