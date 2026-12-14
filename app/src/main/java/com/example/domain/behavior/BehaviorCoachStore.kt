package com.example.domain.behavior

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.domain.challenge.ChallengeIntelligenceReport
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.time.BangladeshTime
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Date

/**
 * Device-local persistent storage & background alarm scheduler for UserBehaviorCoach.
 * Strictly active accounts only; handles offline/online coaching, diary status,
 * hourly escalation alarms, and upline leader report queueing.
 */
class BehaviorCoachStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _coachNotifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val coachNotifications: StateFlow<List<NotificationItem>> = _coachNotifications.asStateFlow()

    @Synchronized
    fun setActiveAccount(uid: String, userName: String, isActive: Boolean) {
        if (uid.isBlank()) return
        prefs.edit()
            .putString(KEY_ACTIVE_UID, uid)
            .putString("${KEY_USER_NAME_PREFIX}$uid", userName.trim())
            .putBoolean("${KEY_USER_ACTIVE_PREFIX}$uid", isActive)
            .apply()
        reloadFlow(uid)
    }

    @Synchronized
    fun clearActiveAccount() {
        prefs.edit().remove(KEY_ACTIVE_UID).apply()
        _coachNotifications.value = emptyList()
    }

    @Synchronized
    fun reloadFlow(uid: String) {
        val active = prefs.getBoolean("${KEY_USER_ACTIVE_PREFIX}$uid", false)
        _coachNotifications.value = if (active) readNotifications(uid) else emptyList()
    }

    @Synchronized
    fun getTypicalCheckInMinute(uid: String): Int? {
        if (uid.isBlank()) return null
        val todayIso = BangladeshTime.todayIso()
        val records = readRecords(uid).values.filter { it.dateIso < todayIso }
        return UserBehaviorCoach.learnProfile(records).typicalCheckInMinute
    }

    @Synchronized
    fun syncFromAppState(
        uid: String,
        userName: String,
        isActive: Boolean,
        prospects: List<Prospect>,
        activityLogs: List<ActivityLog>,
        attendanceHistory: List<AttendanceRecord>,
        todayAttendance: AttendanceRecord?,
        challengeActiveToday: Boolean = false,
        challengeActiveYesterday: Boolean = false,
        challengeIntelligence: ChallengeIntelligenceReport? = null
    ) {
        if (uid.isBlank()) return
        prefs.edit()
            .putString(KEY_ACTIVE_UID, uid)
            .putString("${KEY_USER_NAME_PREFIX}$uid", userName.trim())
            .putBoolean("${KEY_USER_ACTIVE_PREFIX}$uid", isActive)
            .putBoolean("${KEY_CHALLENGE_ACTIVE_PREFIX}$uid", challengeActiveToday)
            .apply()

        val existing = readRecords(uid)
        val merged = UserBehaviorCoach.mergeHistoricalData(
            existing = existing,
            prospects = prospects,
            activityLogs = activityLogs,
            attendanceRecords = attendanceHistory,
            todayAttendance = todayAttendance
        )
        writeRecords(uid, merged)

        if (isActive) {
            evaluateAndDispatch(
                uid = uid,
                userName = userName,
                isActive = true,
                challengeActiveToday = challengeActiveToday,
                challengeActiveYesterday = challengeActiveYesterday,
                challengeIntelligence = challengeIntelligence
            )
            scheduleTodayAlarms(uid, merged, challengeActiveToday)
        } else {
            _coachNotifications.value = emptyList()
        }
    }

    @Synchronized
    fun recordCheckInEvent(
        uid: String,
        userName: String,
        isActive: Boolean,
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        challengeActiveToday: Boolean = prefs.getBoolean("${KEY_CHALLENGE_ACTIVE_PREFIX}$uid", false)
    ) {
        if (uid.isBlank()) return
        val todayIso = BangladeshTime.todayIso()
        val nowMin = UserBehaviorCoach.epochMsToMinuteOfDayBdt(nowEpochMs)
        val records = readRecords(uid).toMutableMap()
        val prev = records[todayIso] ?: DailyBehaviorRecord(dateIso = todayIso)
        records[todayIso] = prev.copy(
            checkInMinuteOfDay = prev.checkInMinuteOfDay ?: nowMin,
            isCurrentlyCheckedIn = true
        )
        writeRecords(uid, records)
        if (isActive) {
            evaluateAndDispatch(
                uid = uid,
                userName = userName,
                nowEpochMs = nowEpochMs,
                isActive = true,
                challengeActiveToday = challengeActiveToday
            )
            scheduleTodayAlarms(uid, records, challengeActiveToday)
        }
    }

    @Synchronized
    fun recordDiaryWrittenStatus(
        uid: String,
        diaryWritten: Boolean,
        dateIso: String = BangladeshTime.todayIso()
    ) {
        if (uid.isBlank()) return
        val records = readRecords(uid).toMutableMap()
        val prev = records[dateIso] ?: DailyBehaviorRecord(dateIso = dateIso)
        records[dateIso] = prev.copy(diaryWritten = diaryWritten)
        writeRecords(uid, records)
    }

    @Synchronized
    fun recordCheckOutEvent(
        uid: String,
        userName: String,
        isActive: Boolean,
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        challengeActiveToday: Boolean = prefs.getBoolean("${KEY_CHALLENGE_ACTIVE_PREFIX}$uid", false)
    ) {
        if (uid.isBlank()) return
        val todayIso = BangladeshTime.todayIso()
        val nowMin = UserBehaviorCoach.epochMsToMinuteOfDayBdt(nowEpochMs)
        val records = readRecords(uid).toMutableMap()
        val prev = records[todayIso] ?: DailyBehaviorRecord(dateIso = todayIso)
        records[todayIso] = prev.copy(
            checkOutMinuteOfDay = nowMin,
            isCurrentlyCheckedIn = false
        )
        writeRecords(uid, records)
        if (isActive) {
            evaluateAndDispatch(
                uid = uid,
                userName = userName,
                nowEpochMs = nowEpochMs,
                isActive = true,
                challengeActiveToday = challengeActiveToday
            )
            scheduleTodayAlarms(uid, records, challengeActiveToday)
        }
    }

    @Synchronized
    fun recordFollowUpTouch(uid: String, userName: String, isActive: Boolean) {
        if (uid.isBlank()) return
        val todayIso = BangladeshTime.todayIso()
        val records = readRecords(uid).toMutableMap()
        val prev = records[todayIso] ?: DailyBehaviorRecord(dateIso = todayIso)
        records[todayIso] = prev.copy(followUps = prev.followUps + 1)
        writeRecords(uid, records)
        if (isActive) {
            evaluateAndDispatch(uid, userName, isActive = true)
        }
    }

    @Synchronized
    fun getRecordForDate(uid: String, dateIso: String): DailyBehaviorRecord? {
        if (uid.isBlank() || dateIso.length != 10) return null
        return readRecords(uid)[dateIso]
    }

    @Synchronized
    fun armAlarmsForStoredUser() {
        val uid = prefs.getString(KEY_ACTIVE_UID, "").orEmpty()
        if (uid.isBlank()) return
        val isActive = prefs.getBoolean("${KEY_USER_ACTIVE_PREFIX}$uid", false)
        if (!isActive) return
        val challengeActive = prefs.getBoolean("${KEY_CHALLENGE_ACTIVE_PREFIX}$uid", false)
        val records = readRecords(uid)
        scheduleTodayAlarms(uid, records, challengeActive)
    }

    @Synchronized
    fun injectExternalNotifications(uid: String, items: List<NotificationItem>) {
        if (uid.isBlank() || items.isEmpty()) return
        val existingNotifs = readNotifications(uid)
        val existingIds = existingNotifs.mapTo(HashSet()) { it.id }
        val fresh = items.filter { it.id.isNotBlank() && it.id !in existingIds }
        if (fresh.isNotEmpty()) {
            val combined = (fresh + existingNotifs).take(30)
            writeNotifications(uid, combined)
            if (prefs.getString(KEY_ACTIVE_UID, "") == uid) {
                _coachNotifications.value = combined
            }
            FocusNotificationHelper.notifyNewUnread(appContext, fresh)
        }
    }

    @Synchronized
    fun evaluateAndDispatchForStoredUser(nowEpochMs: Long = BangladeshTime.nowEpochMs()): Int {
        val uid = prefs.getString(KEY_ACTIVE_UID, "").orEmpty()
        if (uid.isBlank()) return 0
        val isActive = prefs.getBoolean("${KEY_USER_ACTIVE_PREFIX}$uid", false)
        if (!isActive) return 0
        val userName = prefs.getString("${KEY_USER_NAME_PREFIX}$uid", "").orEmpty()
        val challengeActive = prefs.getBoolean("${KEY_CHALLENGE_ACTIVE_PREFIX}$uid", false)
        val records = readRecords(uid)
        val count = evaluateAndDispatch(
            uid = uid,
            userName = userName,
            nowEpochMs = nowEpochMs,
            isActive = true,
            challengeActiveToday = challengeActive
        )
        val dueUpdateNotifs = runCatching {
            com.example.domain.update.AppUpdateStateStore.consumeDueNotifications(appContext, nowMs = nowEpochMs)
        }.getOrDefault(emptyList())
        if (dueUpdateNotifs.isNotEmpty()) {
            injectExternalNotifications(uid, dueUpdateNotifs)
        }
        scheduleTodayAlarms(uid, records, challengeActive)
        return count + dueUpdateNotifs.size
    }

    @Synchronized
    fun evaluateAndDispatch(
        uid: String,
        userName: String,
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        isActive: Boolean = prefs.getBoolean("${KEY_USER_ACTIVE_PREFIX}$uid", false),
        challengeActiveToday: Boolean = false,
        challengeActiveYesterday: Boolean = false,
        challengeIntelligence: ChallengeIntelligenceReport? = null
    ): Int {
        if (uid.isBlank() || !isActive) {
            _coachNotifications.value = emptyList()
            return 0
        }
        val todayIso = BangladeshTime.todayIso()
        val nowMin = UserBehaviorCoach.currentMinuteOfDayBdt(nowEpochMs)
        val records = readRecords(uid)
        val triggeredKeys = readTriggeredKeys(uid, todayIso)

        val freshAlerts = UserBehaviorCoach.evaluateNotifications(
            uid = uid,
            userName = userName,
            recordsByDate = records,
            alreadyTriggeredKeysToday = triggeredKeys,
            todayIso = todayIso,
            nowMinuteOfDay = nowMin,
            nowEpochMs = nowEpochMs,
            isActive = isActive,
            challengeActiveToday = challengeActiveToday,
            challengeActiveYesterday = challengeActiveYesterday,
            challengeIntelligence = challengeIntelligence
        )
        if (freshAlerts.isEmpty()) {
            reloadFlow(uid)
            return 0
        }

        val updatedKeys = (triggeredKeys + freshAlerts.map { it.alertKey }).toSet()
        writeTriggeredKeys(uid, todayIso, updatedKeys)

        val leaderAlerts = freshAlerts.filter { it.isForLeader }
        if (leaderAlerts.isNotEmpty()) {
            enqueuePendingLeaderAlerts(uid, leaderAlerts)
        }

        val userAlerts = freshAlerts.filterNot { it.isForLeader }
        val existingNotifs = readNotifications(uid)
        val existingIds = existingNotifs.mapTo(HashSet()) { it.id }
        val newNotifs = userAlerts.map { it.notification }.filterNot { it.id in existingIds }
        if (newNotifs.isNotEmpty()) {
            val combined = (newNotifs + existingNotifs).take(30)
            writeNotifications(uid, combined)
            _coachNotifications.value = combined
            FocusNotificationHelper.notifyNewUnread(appContext, newNotifs)
        } else {
            reloadFlow(uid)
        }
        return newNotifs.size
    }

    @Synchronized
    fun consumePendingLeaderAlerts(uid: String): List<TriggeredCoachAlert> {
        if (uid.isBlank()) return emptyList()
        val raw = prefs.getString("${KEY_LEADER_QUEUE_PREFIX}$uid", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        prefs.edit().remove("${KEY_LEADER_QUEUE_PREFIX}$uid").apply()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val key = o.optString("alertKey")
                    val type = o.optString("leaderAlertType", "COACH_LEADER_REPORT")
                    val title = o.optString("title")
                    val body = o.optString("body")
                    val route = o.optString("targetRoute", "team")
                    if (title.isBlank() || body.isBlank()) continue
                    add(
                        TriggeredCoachAlert(
                            alertKey = key,
                            notification = NotificationItem(
                                id = key,
                                recipientUid = "",
                                senderUid = uid,
                                senderName = prefs.getString("${KEY_USER_NAME_PREFIX}$uid", "").orEmpty(),
                                type = type,
                                title = title,
                                body = body,
                                targetRoute = route,
                                targetId = key,
                                isRead = false
                            ),
                            isForLeader = true,
                            leaderAlertType = type
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun enqueuePendingLeaderAlerts(uid: String, alerts: List<TriggeredCoachAlert>) {
        val existingRaw = prefs.getString("${KEY_LEADER_QUEUE_PREFIX}$uid", "").orEmpty()
        val arr = runCatching {
            if (existingRaw.isBlank()) JSONArray() else JSONArray(existingRaw)
        }.getOrElse { JSONArray() }
        val existingKeys = hashSetOf<String>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.optString("alertKey")?.let { existingKeys.add(it) }
        }
        alerts.forEach { a ->
            if (a.alertKey !in existingKeys) {
                arr.put(
                    JSONObject().apply {
                        put("alertKey", a.alertKey)
                        put("leaderAlertType", a.leaderAlertType)
                        put("title", a.notification.title)
                        put("body", a.notification.body)
                        put("targetRoute", a.notification.targetRoute)
                    }
                )
            }
        }
        prefs.edit().putString("${KEY_LEADER_QUEUE_PREFIX}$uid", arr.toString()).apply()
    }

    @Synchronized
    fun markRead(uid: String, notificationId: String) {
        if (uid.isBlank() || notificationId.isBlank()) return
        val updated = readNotifications(uid).map { item ->
            if (item.id == notificationId) item.copy(isRead = true) else item
        }
        writeNotifications(uid, updated)
        _coachNotifications.value = updated
    }

    @Synchronized
    fun markAllRead(uid: String) {
        if (uid.isBlank()) return
        val updated = readNotifications(uid).map { it.copy(isRead = true) }
        writeNotifications(uid, updated)
        _coachNotifications.value = updated
    }

    @Synchronized
    fun deleteNotification(uid: String, notificationId: String) {
        if (uid.isBlank() || notificationId.isBlank()) return
        val updated = readNotifications(uid).filterNot { it.id == notificationId }
        writeNotifications(uid, updated)
        _coachNotifications.value = updated
    }

    @Synchronized
    fun deleteAll(uid: String) {
        if (uid.isBlank()) return
        writeNotifications(uid, emptyList())
        _coachNotifications.value = emptyList()
    }

    @Synchronized
    fun exportForBackup(uid: String): JSONObject {
        val todayIso = BangladeshTime.todayIso()
        val recordsRaw = prefs.getString("${KEY_RECORDS_PREFIX}$uid", "[]").orEmpty().ifBlank { "[]" }
        val notifsRaw = prefs.getString("${KEY_NOTIFS_PREFIX}$uid", "[]").orEmpty().ifBlank { "[]" }
        val triggeredToday = prefs.getString("${KEY_TRIGGERED_PREFIX}${uid}_$todayIso", "").orEmpty()
        return JSONObject().apply {
            put("records", runCatching { JSONArray(recordsRaw) }.getOrElse { JSONArray() })
            put("notifications", runCatching { JSONArray(notifsRaw) }.getOrElse { JSONArray() })
            put("triggeredDateIso", todayIso)
            put("triggeredKeysToday", triggeredToday)
        }
    }

    @Synchronized
    fun restoreFromBackup(uid: String, obj: JSONObject) {
        if (uid.isBlank()) return
        val recordsArr = obj.optJSONArray("records")
        val notifsArr = obj.optJSONArray("notifications")
        val editor = prefs.edit()
        if (recordsArr != null) {
            editor.putString("${KEY_RECORDS_PREFIX}$uid", recordsArr.toString())
        }
        if (notifsArr != null) {
            editor.putString("${KEY_NOTIFS_PREFIX}$uid", notifsArr.toString())
        }
        val trigDate = obj.optString("triggeredDateIso")
        val trigKeys = obj.optString("triggeredKeysToday")
        if (trigDate.length == 10 && trigKeys.isNotBlank()) {
            editor.putString("${KEY_TRIGGERED_PREFIX}${uid}_$trigDate", trigKeys)
        }
        editor.apply()
        reloadFlow(uid)
    }

    private fun scheduleTodayAlarms(
        uid: String,
        records: Map<String, DailyBehaviorRecord>,
        challengeActiveToday: Boolean
    ) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val todayIso = BangladeshTime.todayIso()
        val todayDate = BangladeshTime.parseIsoDate(todayIso) ?: BangladeshTime.todayDate()
        val nowMs = BangladeshTime.nowEpochMs()
        val todayRec = records[todayIso]
        val hasCheckedInToday = todayRec?.checkInMinuteOfDay != null || todayRec?.isCurrentlyCheckedIn == true

        val profile = UserBehaviorCoach.learnProfile(records.values.filter { it.dateIso < todayIso })

        // 1. Learned Check-In reminder
        profile.typicalCheckInMinute?.let { typIn ->
            val targetMin = (typIn + UserBehaviorCoach.CHECKIN_GRACE_MINUTES).coerceIn(0, 1439)
            val triggerTodayMs = minuteToBdtEpochMs(todayDate, targetMin)
            val triggerMs = when {
                !hasCheckedInToday && triggerTodayMs > nowMs -> triggerTodayMs
                else -> minuteToBdtEpochMs(todayDate.plusDays(1), targetMin)
            }
            scheduleAlarmAt(alarmManager, REQUEST_CODE_CHECKIN, uid, triggerMs)
        }

        // 2. Fixed 9:00 AM, 10:00 AM, 11:00 AM, 12:00 PM BDT Check-In escalation alarms
        val escHours = listOf(
            540 to REQUEST_CODE_ESC_0900,
            600 to REQUEST_CODE_ESC_1000,
            660 to REQUEST_CODE_ESC_1100,
            720 to REQUEST_CODE_ESC_1200
        )
        escHours.forEach { (minOfDay, reqCode) ->
            val triggerTodayMs = minuteToBdtEpochMs(todayDate, minOfDay)
            val triggerMs = if (!hasCheckedInToday && triggerTodayMs > nowMs) {
                triggerTodayMs
            } else {
                minuteToBdtEpochMs(todayDate.plusDays(1), minOfDay)
            }
            scheduleAlarmAt(alarmManager, reqCode, uid, triggerMs)
        }

        // 2b. Daily midnight rollover (00:05 AM BDT) & morning pre-arm (08:00 AM BDT) so background alarms never lapse
        val rolloverMs = minuteToBdtEpochMs(todayDate.plusDays(1), 5)
        scheduleAlarmAt(alarmManager, REQUEST_CODE_DAY_ROLLOVER, uid, rolloverMs)
        val morningPreArmToday = minuteToBdtEpochMs(todayDate, 480)
        val morningPreArmMs = if (!hasCheckedInToday && morningPreArmToday > nowMs) {
            morningPreArmToday
        } else {
            minuteToBdtEpochMs(todayDate.plusDays(1), 480)
        }
        scheduleAlarmAt(alarmManager, REQUEST_CODE_MORNING_ARM, uid, morningPreArmMs)

        // 3. Dynamic Check-Out reminders while checked in (30-min cadence + 15-min urgent after 11:00 PM BDT)
        if (todayRec?.isCurrentlyCheckedIn == true) {
            val baseOut = profile.typicalCheckOutMinute ?: UserBehaviorCoach.DEFAULT_NORMAL_CHECKOUT_MINUTE
            val startOutMin = (baseOut + UserBehaviorCoach.CHECKOUT_GRACE_MINUTES)
                .coerceAtMost(UserBehaviorCoach.PRE_MIDNIGHT_URGENT_START_MINUTE - 1)
            val firstOutMs = minuteToBdtEpochMs(todayDate, startOutMin)
            if (firstOutMs > nowMs) {
                scheduleAlarmAt(alarmManager, REQUEST_CODE_CHECKOUT, uid, firstOutMs)
            }

            // 30-min repeat slots up to 10:45 PM BDT
            var repeatSlot = startOutMin + UserBehaviorCoach.CHECKOUT_REPEAT_INTERVAL_MINUTES
            var repeatIdx = 0
            while (repeatSlot < UserBehaviorCoach.PRE_MIDNIGHT_URGENT_START_MINUTE && repeatIdx < 20) {
                val slotMs = minuteToBdtEpochMs(todayDate, repeatSlot)
                if (slotMs > nowMs) {
                    scheduleAlarmAt(alarmManager, REQUEST_CODE_CHECKOUT_REPEAT_BASE + repeatIdx, uid, slotMs)
                }
                repeatSlot += UserBehaviorCoach.CHECKOUT_REPEAT_INTERVAL_MINUTES
                repeatIdx += 1
            }

            // 15-min urgent pre-midnight escalation (11:00 PM, 11:15 PM, 11:30 PM, 11:45 PM BDT)
            val urgentSlots = listOf(1380, 1395, 1410, 1425)
            urgentSlots.forEachIndexed { idx, slotMin ->
                val slotMs = minuteToBdtEpochMs(todayDate, slotMin)
                if (slotMs > nowMs) {
                    scheduleAlarmAt(alarmManager, REQUEST_CODE_CHECKOUT_URGENT_BASE + idx, uid, slotMs)
                }
            }
        }

        // 4. Random-time Diary & Challenge Motivation alarms when challenge active
        if (challengeActiveToday) {
            val diaryMin = UserBehaviorCoach.diaryReminderSlotMinute(uid, todayIso, profile.typicalCheckOutMinute)
            val diaryMs = minuteToBdtEpochMs(todayDate, diaryMin)
            if (diaryMs > nowMs) {
                scheduleAlarmAt(alarmManager, REQUEST_CODE_DIARY, uid, diaryMs)
            }
            val motivMin = UserBehaviorCoach.motivationSlotMinute(uid, todayIso)
            val motivMs = minuteToBdtEpochMs(todayDate, motivMin)
            if (motivMs > nowMs) {
                scheduleAlarmAt(alarmManager, REQUEST_CODE_MOTIVATION, uid, motivMs)
            }
        }

        // 4b. Mandatory App Update 3x daily BDT reminder alarms (9:30 AM, 2:30 PM, 8:30 PM)
        val cachedUpd = runCatching {
            com.example.domain.update.AppUpdateStateStore.loadCachedSettings(appContext)
        }.getOrNull()
        if (cachedUpd != null) {
            val updEval = com.example.domain.update.ApkUpdateManager.evaluateMandatoryUpdate(
                settings = cachedUpd,
                completedReleaseNonce = com.example.domain.update.AppUpdateStateStore.getCompletedNonce(appContext),
                firstObservedPendingMs = com.example.domain.update.AppUpdateStateStore.getFirstObservedPendingMs(appContext),
                nowMs = nowMs
            )
            if (updEval.isUpdatePending && updEval.isMandatory) {
                listOf(570, 870, 1230).forEachIndexed { idx, slotMin ->
                    val slotTodayMs = minuteToBdtEpochMs(todayDate, slotMin)
                    val triggerMs = if (slotTodayMs > nowMs) slotTodayMs else minuteToBdtEpochMs(todayDate.plusDays(1), slotMin)
                    scheduleAlarmAt(alarmManager, REQUEST_CODE_MANDATORY_UPDATE_BASE + idx, uid, triggerMs)
                }
            }
        }

        // 5. Rolling 20-minute Doze-proof background heartbeat (06:00 AM - 11:55 PM BDT)
        val nowMinBdt = UserBehaviorCoach.currentMinuteOfDayBdt(nowMs)
        val nextHeartbeatMs = if (nowMinBdt in 360..1415) {
            nowMs + 20L * 60_000L
        } else if (nowMinBdt < 360) {
            minuteToBdtEpochMs(todayDate, 360)
        } else {
            minuteToBdtEpochMs(todayDate.plusDays(1), 360)
        }
        scheduleAlarmAt(alarmManager, REQUEST_CODE_HEARTBEAT, uid, nextHeartbeatMs)
    }

    private fun scheduleAlarmAt(alarmManager: AlarmManager, requestCode: Int, uid: String, triggerAtMs: Long) {
        val intent = Intent(appContext, BehaviorCoachReceiver::class.java).apply {
            action = ACTION_EVALUATE_COACH
            putExtra(EXTRA_UID, uid)
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun minuteToBdtEpochMs(date: LocalDate, minuteOfDay: Int): Long {
        val time = LocalTime.of((minuteOfDay / 60).coerceIn(0, 23), (minuteOfDay % 60).coerceIn(0, 59))
        return ZonedDateTime.of(date, time, BangladeshTime.BD_ZONE).toInstant().toEpochMilli()
    }

    private fun readRecords(uid: String): Map<String, DailyBehaviorRecord> {
        val raw = prefs.getString("${KEY_RECORDS_PREFIX}$uid", null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = linkedMapOf<String, DailyBehaviorRecord>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val dateIso = o.optString("dateIso", "")
                if (dateIso.length != 10) continue
                map[dateIso] = DailyBehaviorRecord(
                    dateIso = dateIso,
                    checkInMinuteOfDay = if (o.has("checkInMin") && !o.isNull("checkInMin")) o.optInt("checkInMin") else null,
                    checkOutMinuteOfDay = if (o.has("checkOutMin") && !o.isNull("checkOutMin")) o.optInt("checkOutMin") else null,
                    isCurrentlyCheckedIn = o.optBoolean("checkedIn", false),
                    newProspects = o.optInt("prospects", 0),
                    followUps = o.optInt("followUps", 0),
                    planShown = o.optInt("planShown", 0),
                    proposalComplete = o.optInt("proposalComplete", 0),
                    policySales = o.optInt("policySales", 0),
                    trainingMeetings = o.optInt("trainingMeetings", 0),
                    bookReadingMinutes = o.optInt("bookReadingMinutes", 0),
                    diaryWritten = if (o.has("diaryWritten") && !o.isNull("diaryWritten")) o.optBoolean("diaryWritten") else null,
                    wasAutoClosedAt9Pm = o.optBoolean("autoClosedAt9Pm", false)
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun writeRecords(uid: String, map: Map<String, DailyBehaviorRecord>) {
        val capped = map.values
            .sortedByDescending { it.dateIso }
            .take(45)
        val arr = JSONArray()
        capped.forEach { r ->
            val o = JSONObject().apply {
                put("dateIso", r.dateIso)
                if (r.checkInMinuteOfDay != null) put("checkInMin", r.checkInMinuteOfDay)
                if (r.checkOutMinuteOfDay != null) put("checkOutMin", r.checkOutMinuteOfDay)
                put("checkedIn", r.isCurrentlyCheckedIn)
                put("prospects", r.newProspects)
                put("followUps", r.followUps)
                put("planShown", r.planShown)
                put("proposalComplete", r.proposalComplete)
                if (r.policySales > 0) put("policySales", r.policySales)
                if (r.trainingMeetings > 0) put("trainingMeetings", r.trainingMeetings)
                if (r.bookReadingMinutes > 0) put("bookReadingMinutes", r.bookReadingMinutes)
                if (r.diaryWritten != null) put("diaryWritten", r.diaryWritten)
                if (r.wasAutoClosedAt9Pm) put("autoClosedAt9Pm", true)
            }
            arr.put(o)
        }
        prefs.edit().putString("${KEY_RECORDS_PREFIX}$uid", arr.toString()).apply()
    }

    private fun readTriggeredKeys(uid: String, todayIso: String): Set<String> {
        val raw = prefs.getString("${KEY_TRIGGERED_PREFIX}${uid}_$todayIso", "").orEmpty()
        return raw.split(",").filter { it.isNotBlank() }.toHashSet()
    }

    private fun writeTriggeredKeys(uid: String, todayIso: String, keys: Set<String>) {
        prefs.edit()
            .putString("${KEY_TRIGGERED_PREFIX}${uid}_$todayIso", keys.joinToString(","))
            .apply()
    }

    private fun readNotifications(uid: String): List<NotificationItem> {
        val raw = prefs.getString("${KEY_NOTIFS_PREFIX}$uid", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ms = o.optLong("createdAtMs", 0L)
                    add(
                        NotificationItem(
                            id = o.optString("id"),
                            recipientUid = o.optString("recipientUid", uid),
                            senderUid = o.optString("senderUid", "focus_coach"),
                            senderName = o.optString("senderName", "FOCUS কোচ"),
                            type = o.optString("type", UserBehaviorCoach.TYPE_BEHAVIOR_COACH),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            targetRoute = o.optString("targetRoute", "home"),
                            targetId = o.optString("targetId"),
                            isRead = o.optBoolean("isRead", false),
                            createdAt = if (ms > 0L) Timestamp(Date(ms)) else null
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeNotifications(uid: String, items: List<NotificationItem>) {
        val arr = JSONArray()
        items.take(30).forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("recipientUid", n.recipientUid)
                    put("senderUid", n.senderUid)
                    put("senderName", n.senderName)
                    put("type", n.type)
                    put("title", n.title)
                    put("body", n.body)
                    put("targetRoute", n.targetRoute)
                    put("targetId", n.targetId)
                    put("isRead", n.isRead)
                    put("createdAtMs", n.createdAt?.toDate()?.time ?: 0L)
                }
            )
        }
        prefs.edit().putString("${KEY_NOTIFS_PREFIX}$uid", arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "focus_behavior_coach_v1"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_USER_NAME_PREFIX = "user_name_"
        private const val KEY_USER_ACTIVE_PREFIX = "user_active_"
        private const val KEY_CHALLENGE_ACTIVE_PREFIX = "user_challenge_active_"
        private const val KEY_RECORDS_PREFIX = "records_"
        private const val KEY_TRIGGERED_PREFIX = "triggered_"
        private const val KEY_NOTIFS_PREFIX = "notifs_"
        private const val KEY_LEADER_QUEUE_PREFIX = "leader_queue_"

        const val ACTION_EVALUATE_COACH = "com.example.FOCUS_EVALUATE_BEHAVIOR_COACH"
        const val EXTRA_UID = "extra_coach_uid"
        private const val REQUEST_CODE_CHECKIN = 72491
        private const val REQUEST_CODE_CHECKOUT = 72492
        private const val REQUEST_CODE_ESC_0900 = 72493
        private const val REQUEST_CODE_ESC_1000 = 72494
        private const val REQUEST_CODE_ESC_1100 = 72495
        private const val REQUEST_CODE_ESC_1200 = 72496
        private const val REQUEST_CODE_DIARY = 72497
        private const val REQUEST_CODE_MOTIVATION = 72498
        private const val REQUEST_CODE_DAY_ROLLOVER = 72499
        private const val REQUEST_CODE_MORNING_ARM = 72500
        private const val REQUEST_CODE_HEARTBEAT = 72501
        private const val REQUEST_CODE_CHECKOUT_REPEAT_BASE = 72510
        private const val REQUEST_CODE_CHECKOUT_URGENT_BASE = 72550
        private const val REQUEST_CODE_MANDATORY_UPDATE_BASE = 72580
    }
}

class BehaviorCoachReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        val wakeLock = runCatching {
            appCtx.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FOCUS:CoachAlarm")
                ?.apply { acquire(5_000L) }
        }.getOrNull()
        try {
            FocusNotificationHelper.ensureChannel(appCtx)
            FocusNotificationHelper.scheduleBackgroundSync(appCtx)
            BehaviorCoachStore(appCtx).evaluateAndDispatchForStoredUser()
            com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(appCtx)
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}
