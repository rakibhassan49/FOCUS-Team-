package com.example.domain.behavior

import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.domain.challenge.ChallengeIntelligenceReport
import com.example.domain.time.BangladeshTime
import com.google.firebase.Timestamp
import java.time.Instant
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

data class DailyBehaviorRecord(
    val dateIso: String,
    val checkInMinuteOfDay: Int? = null,
    val checkOutMinuteOfDay: Int? = null,
    val isCurrentlyCheckedIn: Boolean = false,
    val newProspects: Int = 0,
    val followUps: Int = 0,
    val planShown: Int = 0,
    val proposalComplete: Int = 0,
    val policySales: Int = 0,
    val trainingMeetings: Int = 0,
    val bookReadingMinutes: Int = 0,
    val diaryWritten: Boolean? = null,
    val wasAutoClosedAt9Pm: Boolean = false
) {
    fun hasAnySignal(): Boolean =
        checkInMinuteOfDay != null ||
            checkOutMinuteOfDay != null ||
            isCurrentlyCheckedIn ||
            newProspects > 0 ||
            followUps > 0 ||
            planShown > 0 ||
            proposalComplete > 0 ||
            policySales > 0 ||
            trainingMeetings > 0 ||
            bookReadingMinutes > 0 ||
            diaryWritten != null ||
            wasAutoClosedAt9Pm
}

data class YesterdayReportMetric(
    val key: String,
    val labelBn: String,
    val valueBn: String
)

data class YesterdayBriefReport(
    val dateIso: String,
    val items: List<YesterdayReportMetric>
)

data class LearnedHabitProfile(
    val typicalCheckInMinute: Int?,
    val typicalCheckOutMinute: Int?,
    val avgNewProspects: Double,
    val expectedNewProspects: Int,
    val avgFollowUps: Double,
    val expectedFollowUps: Int,
    val avgPlanShown: Double,
    val expectedPlanShown: Int,
    val avgProposalComplete: Double,
    val expectedProposalComplete: Int,
    val learnedDaysCount: Int
)

data class TriggeredCoachAlert(
    val alertKey: String,
    val notification: NotificationItem,
    val isForLeader: Boolean = false,
    val leaderAlertType: String = "COACH_LEADER_REPORT"
)

/**
 * Pure Bangladesh-Time (Asia/Dhaka) behavioral learning & coaching engine.
 * Learns daily check-in time, check-out time, new prospects, follow-ups,
 * plan shows, proposal completions, diary consistency, and challenge pace.
 * Strictly active users only (inactive users never receive notifications/motivations).
 */
object UserBehaviorCoach {

    const val CHECKIN_GRACE_MINUTES = 15
    const val CHECKOUT_GRACE_MINUTES = 15
    const val DEFAULT_NORMAL_CHECKOUT_MINUTE = 1020 // 5:00 PM BDT
    const val CHECKOUT_REPEAT_INTERVAL_MINUTES = 30
    const val PRE_MIDNIGHT_URGENT_START_MINUTE = 1380 // 11:00 PM BDT
    const val PRE_MIDNIGHT_URGENT_INTERVAL_MINUTES = 15
    const val TYPE_BEHAVIOR_COACH = "BEHAVIOR_COACH"

    const val KEY_LATE_CHECKIN = "LATE_CHECKIN"
    const val KEY_CHECKIN_ESC_0900 = "CHECKIN_ESC_0900"
    const val KEY_CHECKIN_ESC_1000 = "CHECKIN_ESC_1000"
    const val KEY_CHECKIN_ESC_1100 = "CHECKIN_ESC_1100"
    const val KEY_CHECKIN_ESC_1200_LEADER = "CHECKIN_ESC_1200_LEADER"
    const val KEY_LATE_CHECKOUT = "LATE_CHECKOUT"
    const val KEY_CHECKOUT_REPEAT_PREFIX = "CHECKOUT_REPEAT_"
    const val KEY_CHECKOUT_URGENT_PREFIX = "CHECKOUT_URGENT_"
    const val KEY_REPEATED_FORGOT_CHECKOUT = "REPEATED_FORGOT_CHECKOUT"
    const val KEY_MORNING_YESTERDAY_SUMMARY = "MORNING_YESTERDAY_SUMMARY"
    const val KEY_MORNING_COMBINED_COACH = "MORNING_COMBINED_COACH"
    const val KEY_YESTERDAY_DIARY_REMINDER = "YESTERDAY_DIARY_REMINDER"
    const val KEY_CHALLENGE_MOTIVATION = "CHALLENGE_MOTIVATION"
    const val KEY_CHALLENGE_LEADER_REPORT = "CHALLENGE_LEADER_REPORT"
    const val KEY_YESTERDAY_PROSPECT = "YESTERDAY_PROSPECT"
    const val KEY_YESTERDAY_FOLLOWUP = "YESTERDAY_FOLLOWUP"
    const val KEY_YESTERDAY_PLAN_SHOW = "YESTERDAY_PLAN_SHOW"
    const val KEY_YESTERDAY_PROPOSAL = "YESTERDAY_PROPOSAL"
    const val KEY_CHECKOUT_SUMMARY = "CHECKOUT_SUMMARY"

    const val MSG_MOTIVATION_1 = "কাজের প্রতি গুরুত্ব আরো বাড়ান, সফল হতে পরিশ্রম অবশ্যই জরুরী"
    const val MSG_MOTIVATION_2 = "সফল হতে পরিশ্রমের বিপরীত কিছু নেই তাই বেশি বেশি পরিশ্রম করুন এবং সফলতা অর্জন করুন"
    const val MSG_DIARY_YES_FEEDBACK = "আশা রাখছি আপনি শীঘ্রই সফল হবেন"
    const val MSG_DIARY_NO_FEEDBACK = "সফল হওয়ার জন্য নিজের কাজে গুরুত্ব দেওয়া প্রয়োজন তাই প্রতিদিন কাজের রিপোর্ট অবশ্যই ডাইরিতে লিখবেন"
    const val MSG_YESTERDAY_DIARY_REMINDER = "গতকালের কাজের রিপোর্ট ডাইরিতে লিখেছেন কি না লিখলে এখনই লিখে ফেলুন"
    const val MSG_REPEATED_FORGOT_CHECKOUT = "আপনি চেক আউট করেন না এটি ঠিক নয় কাজ শেষে অবশ্যই চেক আউট করবেন"

    fun currentMinuteOfDayBdt(nowEpochMs: Long = System.currentTimeMillis()): Int {
        val zdt = Instant.ofEpochMilli(nowEpochMs).atZone(BangladeshTime.BD_ZONE)
        return zdt.hour * 60 + zdt.minute
    }

    fun epochMsToMinuteOfDayBdt(epochMs: Long): Int {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(BangladeshTime.BD_ZONE)
        return zdt.hour * 60 + zdt.minute
    }

    fun formatMinuteBn(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour24 = clamped / 60
        val min = clamped % 60
        val period = when (hour24) {
            in 4..11 -> "সকাল"
            in 12..15 -> "দুপুর"
            in 16..17 -> "বিকাল"
            in 18..19 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val hStr = BangladeshTime.toBengaliDigits(hour12.toString())
        val mStr = BangladeshTime.toBengaliDigits(min.toString().padStart(2, '0'))
        return "$period $hStr:$mStr"
    }

    /**
     * Picks a deterministic pseudo-random minute-of-day for the diary reminder:
     * morning (9:30–10:45), noon (1:00–2:30 PM), evening (6:00–7:30 PM), or
     * 30 minutes before the user's learned typical check-out time.
     */
    fun diaryReminderSlotMinute(
        uid: String,
        todayIso: String,
        typicalCheckOutMinute: Int?
    ): Int {
        val hash = abs("$uid|$todayIso|diary_slot".hashCode())
        return when (hash % 4) {
            0 -> 570 + (hash % 75) // 9:30 AM - 10:45 AM
            1 -> 780 + (hash % 90) // 1:00 PM - 2:30 PM
            2 -> 1080 + (hash % 90) // 6:00 PM - 7:30 PM
            else -> ((typicalCheckOutMinute ?: 1020) - 30).coerceIn(540, 1260)
        }
    }

    /**
     * Picks a deterministic pseudo-random minute-of-day (10:30 AM – 7:30 PM BDT)
     * for challenge shortfall motivational alerts.
     */
    fun motivationSlotMinute(uid: String, todayIso: String): Int {
        val hash = abs("$uid|$todayIso|challenge_motiv".hashCode())
        return 630 + (hash % 540) // 10:30 AM - 7:30 PM BDT
    }

    fun learnProfile(records: Collection<DailyBehaviorRecord>): LearnedHabitProfile {
        val recentActive = records
            .filter { it.hasAnySignal() }
            .sortedByDescending { it.dateIso }
            .take(30)

        if (recentActive.isEmpty()) {
            return LearnedHabitProfile(
                typicalCheckInMinute = null,
                typicalCheckOutMinute = null,
                avgNewProspects = 0.0,
                expectedNewProspects = 0,
                avgFollowUps = 0.0,
                expectedFollowUps = 0,
                avgPlanShown = 0.0,
                expectedPlanShown = 0,
                avgProposalComplete = 0.0,
                expectedProposalComplete = 0,
                learnedDaysCount = 0
            )
        }

        val checkInSamples = recentActive.mapNotNull { it.checkInMinuteOfDay }.take(14)
        val checkOutSamples = recentActive.mapNotNull { it.checkOutMinuteOfDay }.take(14)

        val avgProspects = recentActive.map { it.newProspects }.average()
        val avgFollowUps = recentActive.map { it.followUps }.average()
        val avgPlanShow = recentActive.map { it.planShown }.average()
        val avgProposals = recentActive.map { it.proposalComplete }.average()

        return LearnedHabitProfile(
            typicalCheckInMinute = medianInt(checkInSamples),
            typicalCheckOutMinute = medianInt(checkOutSamples),
            avgNewProspects = avgProspects,
            expectedNewProspects = avgProspects.roundToInt(),
            avgFollowUps = avgFollowUps,
            expectedFollowUps = avgFollowUps.roundToInt(),
            avgPlanShown = avgPlanShow,
            expectedPlanShown = avgPlanShow.roundToInt(),
            avgProposalComplete = avgProposals,
            expectedProposalComplete = avgProposals.roundToInt(),
            learnedDaysCount = recentActive.size
        )
    }

    private fun medianInt(values: List<Int>): Int? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2
        }
    }

    fun mergeHistoricalData(
        existing: Map<String, DailyBehaviorRecord>,
        prospects: List<Prospect>,
        activityLogs: List<ActivityLog>,
        attendanceRecords: List<AttendanceRecord>,
        todayAttendance: AttendanceRecord?,
        todayIso: String = BangladeshTime.todayIso()
    ): Map<String, DailyBehaviorRecord> {
        val out = existing.toMutableMap()

        val createdByDate = prospects
            .filter { it.createdDateBdt.length == 10 }
            .groupingBy { it.createdDateBdt }
            .eachCount()

        val planByDate = activityLogs
            .filter { it.type == "PLAN_SHOWN" && it.dateBdt.length == 10 }
            .groupingBy { it.dateBdt }
            .eachCount()

        val proposalByDate = activityLogs
            .filter { it.type == "PROPOSAL_COMPLETE" && it.dateBdt.length == 10 }
            .groupingBy { it.dateBdt }
            .eachCount()

        val policySalesByDate = prospects
            .filter {
                (it.status == "CUSTOMER" || it.status == "TEAM_MEMBER") &&
                    it.convertedDateBdt.length == 10
            }
            .groupingBy { it.convertedDateBdt }
            .eachCount()

        val trainingMeetingsByDate = activityLogs
            .filter {
                (it.type == "TRAINING" || it.type == "MEETING") &&
                    it.dateBdt.length == 10
            }
            .groupingBy { it.dateBdt }
            .eachCount()

        val bookReadingByDate = activityLogs
            .filter { it.type == "BOOK_READING" && it.dateBdt.length == 10 }
            .groupBy { it.dateBdt }
            .mapValues { (_, logs) -> logs.sumOf { it.minutes.toInt().coerceAtLeast(0) } }

        val callLogsByDate = activityLogs
            .filter { it.type == "CALL" && it.dateBdt.length == 10 }
            .groupBy { it.dateBdt }
        val prospectCallsByDate = prospects
            .filter { it.lastCallDateBdt.length == 10 }
            .groupBy { it.lastCallDateBdt }

        val attendanceByDate = mutableMapOf<String, AttendanceRecord>()
        attendanceRecords.forEach { rec ->
            if (rec.dateBdt.length == 10) attendanceByDate[rec.dateBdt] = rec
        }
        if (todayAttendance != null && todayAttendance.dateBdt.length == 10) {
            attendanceByDate[todayAttendance.dateBdt] = todayAttendance
        }

        val allDates = (out.keys +
            createdByDate.keys +
            planByDate.keys +
            proposalByDate.keys +
            policySalesByDate.keys +
            trainingMeetingsByDate.keys +
            bookReadingByDate.keys +
            callLogsByDate.keys +
            prospectCallsByDate.keys +
            attendanceByDate.keys).toSet()

        for (dateIso in allDates) {
            val prev = out[dateIso] ?: DailyBehaviorRecord(dateIso = dateIso)
            val att = attendanceByDate[dateIso]

            var checkInMin = prev.checkInMinuteOfDay
            var checkOutMin = prev.checkOutMinuteOfDay
            var activeCheckIn = prev.isCurrentlyCheckedIn
            var autoClosed = prev.wasAutoClosedAt9Pm

            if (att != null) {
                val earliestSessionIn = att.sessions
                    .mapNotNull { (it["checkInMs"] as? Number)?.toLong() }
                    .minOrNull()
                val latestSessionOut = att.sessions
                    .mapNotNull { (it["checkOutMs"] as? Number)?.toLong() }
                    .maxOrNull()
                if (att.sessions.any { (it["autoClosedAt9Pm"] as? Boolean) == true }) {
                    autoClosed = true
                }

                val resolvedInMs = when {
                    earliestSessionIn != null && att.activeCheckInMs > 0L ->
                        minOf(earliestSessionIn, att.activeCheckInMs)
                    earliestSessionIn != null -> earliestSessionIn
                    att.activeCheckInMs > 0L -> att.activeCheckInMs
                    else -> null
                }
                if (resolvedInMs != null && checkInMin == null) {
                    checkInMin = epochMsToMinuteOfDayBdt(resolvedInMs)
                }
                if (latestSessionOut != null && !att.isCheckedIn) {
                    checkOutMin = maxOf(checkOutMin ?: 0, epochMsToMinuteOfDayBdt(latestSessionOut))
                }
                if (dateIso == todayIso) {
                    activeCheckIn = att.isCheckedIn
                    if (att.isCheckedIn && att.activeCheckInMs > 0L && checkInMin == null) {
                        checkInMin = epochMsToMinuteOfDayBdt(att.activeCheckInMs)
                    }
                } else {
                    activeCheckIn = false
                }
            }

            val logCallIds = callLogsByDate[dateIso].orEmpty()
                .map { it.prospectId.ifBlank { it.id } }
            val prospectCallIds = prospectCallsByDate[dateIso].orEmpty()
                .map { it.id }
            val inferredFollowUps = (logCallIds + prospectCallIds).toSet().size

            val merged = prev.copy(
                checkInMinuteOfDay = checkInMin,
                checkOutMinuteOfDay = checkOutMin,
                isCurrentlyCheckedIn = activeCheckIn,
                newProspects = maxOf(prev.newProspects, createdByDate[dateIso] ?: 0),
                followUps = maxOf(prev.followUps, inferredFollowUps),
                planShown = maxOf(prev.planShown, planByDate[dateIso] ?: 0),
                proposalComplete = maxOf(prev.proposalComplete, proposalByDate[dateIso] ?: 0),
                policySales = maxOf(prev.policySales, policySalesByDate[dateIso] ?: 0),
                trainingMeetings = maxOf(prev.trainingMeetings, trainingMeetingsByDate[dateIso] ?: 0),
                bookReadingMinutes = maxOf(prev.bookReadingMinutes, bookReadingByDate[dateIso] ?: 0),
                diaryWritten = prev.diaryWritten,
                wasAutoClosedAt9Pm = autoClosed
            )
            if (merged.hasAnySignal()) {
                out[dateIso] = merged
            }
        }
        return out
    }

    /**
     * Builds yesterday's brief report strictly omitting any activity not performed (count/minutes == 0).
     */
    fun buildYesterdayBriefReport(record: DailyBehaviorRecord): YesterdayBriefReport {
        val items = buildList {
            if (record.newProspects > 0) {
                add(
                    YesterdayReportMetric(
                        key = "new_prospects",
                        labelBn = "গতকালের নতুন প্রস্পেক্ট",
                        valueBn = "${BangladeshTime.toBengaliDigits(record.newProspects.toString())}টি"
                    )
                )
            }
            if (record.followUps > 0) {
                add(
                    YesterdayReportMetric(
                        key = "follow_ups",
                        labelBn = "ফলোআপ",
                        valueBn = "${BangladeshTime.toBengaliDigits(record.followUps.toString())}টি"
                    )
                )
            }
            if (record.planShown > 0) {
                add(
                    YesterdayReportMetric(
                        key = "plan_shown",
                        labelBn = "প্ল্যান শো",
                        valueBn = "${BangladeshTime.toBengaliDigits(record.planShown.toString())}টি"
                    )
                )
            }
            if (record.proposalComplete > 0) {
                add(
                    YesterdayReportMetric(
                        key = "proposals",
                        labelBn = "প্রপোজাল",
                        valueBn = "${BangladeshTime.toBengaliDigits(record.proposalComplete.toString())}টি"
                    )
                )
            }
            if (record.policySales > 0) {
                add(
                    YesterdayReportMetric(
                        key = "policy_sales",
                        labelBn = "পলিসি সেল",
                        valueBn = "${BangladeshTime.toBengaliDigits(record.policySales.toString())}টি"
                    )
                )
            }
            if (record.trainingMeetings > 0) {
                add(
                    YesterdayReportMetric(
                        key = "training_meetings",
                        labelBn = "ট্রেনিং বা মিটিং",
                        valueBn = "${BangladeshTime.toBengaliDigits(record.trainingMeetings.toString())}টি"
                    )
                )
            }
            if (record.bookReadingMinutes > 0) {
                add(
                    YesterdayReportMetric(
                        key = "book_reading",
                        labelBn = "বই পড়া",
                        valueBn = BangladeshTime.formatDurationBn(record.bookReadingMinutes.toLong())
                    )
                )
            }
        }
        return YesterdayBriefReport(dateIso = record.dateIso, items = items)
    }

    /**
     * Evaluates all coaching, fixed escalation, diary, and challenge intelligence alerts at [nowEpochMs].
     * Strictly gated on [isActive] == true; inactive users receive zero notifications.
     */
    fun evaluateNotifications(
        uid: String,
        userName: String,
        recordsByDate: Map<String, DailyBehaviorRecord>,
        alreadyTriggeredKeysToday: Set<String>,
        todayIso: String = BangladeshTime.todayIso(),
        nowMinuteOfDay: Int = currentMinuteOfDayBdt(),
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        isActive: Boolean = true,
        challengeActiveToday: Boolean = false,
        challengeActiveYesterday: Boolean = false,
        challengeIntelligence: ChallengeIntelligenceReport? = null
    ): List<TriggeredCoachAlert> {
        if (uid.isBlank() || !isActive) return emptyList()
        val cleanName = userName.trim().ifBlank { "সদস্য" }
        val todayDate = BangladeshTime.parseIsoDate(todayIso) ?: BangladeshTime.todayDate()
        val yesterdayIso = todayDate.minusDays(1).toString()

        val todayRecord = recordsByDate[todayIso]
        val hasCheckedInToday = todayRecord?.checkInMinuteOfDay != null || todayRecord?.isCurrentlyCheckedIn == true

        val priorToTodayProfile = learnProfile(recordsByDate.values.filter { it.dateIso < todayIso })
        val alerts = mutableListOf<TriggeredCoachAlert>()

        fun makeAlert(
            key: String,
            title: String,
            body: String,
            targetRoute: String,
            isForLeader: Boolean = false,
            leaderAlertType: String = "COACH_LEADER_REPORT"
        ): TriggeredCoachAlert = TriggeredCoachAlert(
            alertKey = key,
            notification = NotificationItem(
                id = "coach_${todayIso}_${key}_${uid}",
                recipientUid = uid,
                senderUid = "focus_coach",
                senderName = "FOCUS কোচ",
                type = if (isForLeader) leaderAlertType else TYPE_BEHAVIOR_COACH,
                title = title,
                body = body,
                targetRoute = targetRoute,
                targetId = key,
                isRead = false,
                createdAt = Timestamp(Date(nowEpochMs))
            ),
            isForLeader = isForLeader,
            leaderAlertType = leaderAlertType
        )

        // 1. Learned Missed Check-In Reminder (15 min after user's usual check-in time)
        val typicalIn = priorToTodayProfile.typicalCheckInMinute
        if (!hasCheckedInToday && typicalIn != null && KEY_LATE_CHECKIN !in alreadyTriggeredKeysToday) {
            val triggerMin = typicalIn + CHECKIN_GRACE_MINUTES
            if (nowMinuteOfDay >= triggerMin && nowMinuteOfDay <= triggerMin + 360) {
                alerts += makeAlert(
                    key = KEY_LATE_CHECKIN,
                    title = "চেক-ইন রিমাইন্ডার",
                    body = "$cleanName, আপনি এখনো কাজ শুরু করেন নাই দ্রুত কাজ শুরু করুন এবং সফল হন",
                    targetRoute = "home"
                )
            }
        }

        // 1b. Fixed Hourly Escalation Chain (9 AM, 10 AM, 11 AM, and 12 PM Upline Leader Report in BDT)
        if (!hasCheckedInToday) {
            if (nowMinuteOfDay >= 540 && KEY_CHECKIN_ESC_0900 !in alreadyTriggeredKeysToday) {
                alerts += makeAlert(
                    key = KEY_CHECKIN_ESC_0900,
                    title = "সকালের কাজের রিমাইন্ডার",
                    body = "দ্রুত চেক ইন করুন এবং কাজ শুরু করুন",
                    targetRoute = "home"
                )
            }
            if (nowMinuteOfDay >= 600 && KEY_CHECKIN_ESC_1000 !in alreadyTriggeredKeysToday) {
                alerts += makeAlert(
                    key = KEY_CHECKIN_ESC_1000,
                    title = "চেক-ইন জরুরি তাগিদ",
                    body = "সময় চলে যাচ্ছে দ্রুত চেক ইন করুন এবং কাজ শুরু করুন",
                    targetRoute = "home"
                )
            }
            if (nowMinuteOfDay >= 660 && KEY_CHECKIN_ESC_1100 !in alreadyTriggeredKeysToday) {
                alerts += makeAlert(
                    key = KEY_CHECKIN_ESC_1100,
                    title = "কাজ শুরুর সতর্কতা",
                    body = "আপনি কাজ শুরু করছেন না সফল হতে কাজ করা খুবই জরুরী",
                    targetRoute = "home"
                )
            }
            if (nowMinuteOfDay >= 720 && KEY_CHECKIN_ESC_1200_LEADER !in alreadyTriggeredKeysToday) {
                alerts += makeAlert(
                    key = KEY_CHECKIN_ESC_1200_LEADER,
                    title = "টিম মেম্বার চেক-ইন অ্যালার্ট",
                    body = "আপনার টিম মেম্বার $cleanName এখনো কাজ শুরু করে নাই দ্রুত তার সঙ্গে যোগাযোগ করুন",
                    targetRoute = "team",
                    isForLeader = true,
                    leaderAlertType = "CHECKIN_ESCALATION"
                )
            }
        }

        // 2. Late Check-Out Reminder + Dynamic Pre-Midnight Escalation (30-min intervals, 15-min after 11 PM BDT)
        val baseNormalOut = priorToTodayProfile.typicalCheckOutMinute ?: DEFAULT_NORMAL_CHECKOUT_MINUTE
        val triggerOutStart = (baseNormalOut + CHECKOUT_GRACE_MINUTES).coerceAtMost(PRE_MIDNIGHT_URGENT_START_MINUTE - 1)
        if (todayRecord?.isCurrentlyCheckedIn == true && nowMinuteOfDay >= triggerOutStart) {
            if (nowMinuteOfDay >= PRE_MIDNIGHT_URGENT_START_MINUTE) {
                // 11:00 PM BDT onward -> notify every 15 minutes (23:00, 23:15, 23:30, 23:45)
                val urgentSlot = listOf(1425, 1410, 1395, 1380).firstOrNull { nowMinuteOfDay >= it }
                if (urgentSlot != null) {
                    val urgentKey = "$KEY_CHECKOUT_URGENT_PREFIX$urgentSlot"
                    if (urgentKey !in alreadyTriggeredKeysToday) {
                        alerts += makeAlert(
                            key = urgentKey,
                            title = "জরুরি চেক-আউট — রাত ১২টার আগে",
                            body = "$cleanName, এখন ${formatMinuteBn(nowMinuteOfDay)} বাজে! রাত ১২টার আগে অবশ্যই চেক আউট সম্পন্ন করুন।",
                            targetRoute = "home"
                        )
                    }
                }
            } else if (KEY_LATE_CHECKOUT !in alreadyTriggeredKeysToday) {
                val habitText = if (priorToTodayProfile.typicalCheckOutMinute != null) {
                    "$cleanName, সাধারণত ${formatMinuteBn(baseNormalOut)}-এর দিকে আপনি চেক আউট করেন। আজকের কাজ শেষ হলে চেক আউট করে দিন।"
                } else {
                    "$cleanName, স্বাভাবিক চেক-আউট সময় পেরিয়ে গেছে। আজকের কাজ শেষ হলে রাত ১২টার আগেই চেক আউট করে দিন।"
                }
                alerts += makeAlert(
                    key = KEY_LATE_CHECKOUT,
                    title = "চেক-আউট রিমাইন্ডার",
                    body = habitText,
                    targetRoute = "home"
                )
            } else {
                // Between initial grace and 11:00 PM BDT -> repeat every 30 minutes while still checked in
                val stepsSinceStart = (nowMinuteOfDay - triggerOutStart) / CHECKOUT_REPEAT_INTERVAL_MINUTES
                if (stepsSinceStart >= 1) {
                    val slotMin = triggerOutStart + stepsSinceStart * CHECKOUT_REPEAT_INTERVAL_MINUTES
                    val repeatKey = "$KEY_CHECKOUT_REPEAT_PREFIX$slotMin"
                    if (repeatKey !in alreadyTriggeredKeysToday) {
                        alerts += makeAlert(
                            key = repeatKey,
                            title = "চেক-আউট তাগিদ",
                            body = "$cleanName, এখন ${formatMinuteBn(nowMinuteOfDay)} — আপনি এখনো চেক আউট করেননি। রাত ১২টার আগে অবশ্যই চেক আউট করুন।",
                            targetRoute = "home"
                        )
                    }
                }
            }
        }

        // 2b. Repeated Forgot-to-Check-Out Alert (> 1 past day auto-closed or left unclosed, triggered upon check-in)
        val forgotCheckOutCount = recordsByDate.values
            .filter { it.dateIso < todayIso }
            .sortedByDescending { it.dateIso }
            .take(14)
            .count { rec ->
                rec.wasAutoClosedAt9Pm || (rec.checkInMinuteOfDay != null && rec.checkOutMinuteOfDay == null)
            }
        if (todayRecord?.isCurrentlyCheckedIn == true &&
            forgotCheckOutCount >= 2 &&
            KEY_REPEATED_FORGOT_CHECKOUT !in alreadyTriggeredKeysToday
        ) {
            alerts += makeAlert(
                key = KEY_REPEATED_FORGOT_CHECKOUT,
                title = "চেক-আউট সতর্কতা",
                body = MSG_REPEATED_FORGOT_CHECKOUT,
                targetRoute = "home"
            )
        }

        val yesterdayRecord = recordsByDate[yesterdayIso] ?: DailyBehaviorRecord(dateIso = yesterdayIso)
        val yesterdayReport = buildYesterdayBriefReport(yesterdayRecord)

        // 3. After Check-In Today -> Filtered Yesterday Brief Summary (popup) + Combined Morning Coach (Prospect, Follow-up, Plan Show)
        if (hasCheckedInToday) {
            val checkInMin = todayRecord?.checkInMinuteOfDay
            if (checkInMin != null &&
                nowMinuteOfDay >= checkInMin &&
                yesterdayReport.items.isNotEmpty() &&
                KEY_MORNING_YESTERDAY_SUMMARY !in alreadyTriggeredKeysToday
            ) {
                val itemsSummaryText = yesterdayReport.items.joinToString(", ") {
                    "${it.labelBn}: ${it.valueBn}"
                }
                alerts += makeAlert(
                    key = KEY_MORNING_YESTERDAY_SUMMARY,
                    title = "গতকালের সংক্ষিপ্ত রিপোর্ট",
                    body = "$cleanName, গতকাল আপনার সম্পন্ন কাজ — $itemsSummaryText। পপআপে বিস্তারিত দেখতে ট্যাপ করুন।",
                    targetRoute = "yesterday_report"
                ).let { a ->
                    a.copy(notification = a.notification.copy(targetId = yesterdayIso))
                }
            }

            val baselineBeforeYesterday = learnProfile(recordsByDate.values.filter { it.dateIso < yesterdayIso })

            val includeProspect = baselineBeforeYesterday.expectedNewProspects > 0 || yesterdayRecord.newProspects > 0
            val includeFollowUp = baselineBeforeYesterday.expectedFollowUps > 0 || yesterdayRecord.followUps > 0
            val includePlanShow = baselineBeforeYesterday.expectedPlanShown > 0 || yesterdayRecord.planShown > 0

            if ((includeProspect || includeFollowUp || includePlanShow) &&
                KEY_MORNING_COMBINED_COACH !in alreadyTriggeredKeysToday
            ) {
                val parts = mutableListOf<String>()
                var anyBehind = false

                if (includeProspect) {
                    val y = yesterdayRecord.newProspects
                    val exp = baselineBeforeYesterday.expectedNewProspects
                    val yBn = BangladeshTime.toBengaliDigits(y.toString())
                    val expBn = BangladeshTime.toBengaliDigits(exp.toString())
                    if (exp > 0 && y < exp) {
                        anyBehind = true
                        parts += "নতুন প্রস্পেক্ট (গতকাল ${yBn}টি / লক্ষ্য ${expBn}টি)"
                    } else {
                        parts += "নতুন প্রস্পেক্ট (${yBn}টি)"
                    }
                }
                if (includeFollowUp) {
                    val y = yesterdayRecord.followUps
                    val exp = baselineBeforeYesterday.expectedFollowUps
                    val yBn = BangladeshTime.toBengaliDigits(y.toString())
                    val expBn = BangladeshTime.toBengaliDigits(exp.toString())
                    if (exp > 0 && y < exp) {
                        anyBehind = true
                        parts += "ফলোআপ (গতকাল ${yBn}টি / লক্ষ্য ${expBn}টি)"
                    } else {
                        parts += "ফলোআপ (${yBn}টি)"
                    }
                }
                if (includePlanShow) {
                    val y = yesterdayRecord.planShown
                    val exp = baselineBeforeYesterday.expectedPlanShown
                    val yBn = BangladeshTime.toBengaliDigits(y.toString())
                    val expBn = BangladeshTime.toBengaliDigits(exp.toString())
                    if (exp > 0 && y < exp) {
                        anyBehind = true
                        parts += "প্ল্যান শো (গতকাল ${yBn}টি / লক্ষ্য ${expBn}টি)"
                    } else {
                        parts += "প্ল্যান শো (${yBn}টি)"
                    }
                }

                val combinedTitle = if (anyBehind) {
                    "সকালের লক্ষ্য — প্রস্পেক্ট, ফলোআপ ও প্ল্যান শো"
                } else {
                    "সকালের কাজের ধারা — প্রস্পেক্ট, ফলোআপ ও প্ল্যান শো"
                }
                val closing = if (anyBehind) {
                    "আজকে বেশি বেশি কাজ করুন এবং গতকালের ঘাটতি ক্ষতিপূরণ করুন।"
                } else {
                    "চমৎকার গতি বজায় রেখে আজকের কাজে এগিয়ে চলুন।"
                }
                alerts += makeAlert(
                    key = KEY_MORNING_COMBINED_COACH,
                    title = combinedTitle,
                    body = "$cleanName, ${parts.joinToString(" • ")}। $closing",
                    targetRoute = "home"
                )
            }

            if (baselineBeforeYesterday.expectedProposalComplete > 0 &&
                KEY_YESTERDAY_PROPOSAL !in alreadyTriggeredKeysToday
            ) {
                val y = yesterdayRecord.proposalComplete
                val exp = baselineBeforeYesterday.expectedProposalComplete
                val yBn = BangladeshTime.toBengaliDigits(y.toString())
                val expBn = BangladeshTime.toBengaliDigits(exp.toString())
                val (title, body) = if (y < exp) {
                    "প্রপোজাল কমপ্লিট মোটিভেশন" to
                        "$cleanName, আপনি গতকাল স্বাভাবিক পরিমাণে প্রপোজাল কমপ্লিট করেননি (গতকাল ${yBn}টি, স্বাভাবিক ${expBn}টি)। আজকে আরও উদ্যোগী হয়ে কাজ করুন এবং গতকালের ক্ষতিপূরণ করুন।"
                } else {
                    "অভিনন্দন — প্রপোজাল কমপ্লিট" to
                        "$cleanName, দারুণ! গতকাল আপনি ${yBn}টি প্রপোজাল কমপ্লিট করে লক্ষ্য পূরণ করেছেন। আজও সাফল্যের ধারা ধরে রাখুন।"
                }
                alerts += makeAlert(KEY_YESTERDAY_PROPOSAL, title, body, "home")
            }
        }

        // 3b. Yesterday Diary Missed Reminder (when challenge was active yesterday & diary wasn't marked written)
        if ((challengeActiveYesterday || challengeActiveToday) &&
            yesterdayRecord.diaryWritten != true &&
            KEY_YESTERDAY_DIARY_REMINDER !in alreadyTriggeredKeysToday
        ) {
            val slotMin = diaryReminderSlotMinute(uid, todayIso, priorToTodayProfile.typicalCheckOutMinute)
            if (nowMinuteOfDay >= slotMin) {
                alerts += makeAlert(
                    key = KEY_YESTERDAY_DIARY_REMINDER,
                    title = "কাজের ডাইরি রিমাইন্ডার",
                    body = MSG_YESTERDAY_DIARY_REMINDER,
                    targetRoute = "challenge"
                )
            }
        }

        // 3c. Intelligent Challenge Motivation & Upline Reporting
        if (challengeIntelligence != null && challengeActiveToday) {
            if (challengeIntelligence.isBehindPace &&
                KEY_CHALLENGE_MOTIVATION !in alreadyTriggeredKeysToday
            ) {
                val motMin = motivationSlotMinute(uid, todayIso)
                if (nowMinuteOfDay >= motMin) {
                    val motBody = if (abs(todayDate.dayOfYear) % 2 == 0) MSG_MOTIVATION_1 else MSG_MOTIVATION_2
                    alerts += makeAlert(
                        key = KEY_CHALLENGE_MOTIVATION,
                        title = "চ্যালেঞ্জ মোটিভেশন",
                        body = motBody,
                        targetRoute = "challenge"
                    )
                }
            }
            if (challengeIntelligence.shouldReportToLeader &&
                KEY_CHALLENGE_LEADER_REPORT !in alreadyTriggeredKeysToday
            ) {
                alerts += makeAlert(
                    key = KEY_CHALLENGE_LEADER_REPORT,
                    title = "চ্যালেঞ্জ অগ্রগতি রিপোর্ট",
                    body = challengeIntelligence.leaderReportMessageBn,
                    targetRoute = "challenge",
                    isForLeader = true,
                    leaderAlertType = "CHALLENGE_BEHAVIOR_REPORT"
                )
            }
        }

        // 4. End-of-Day Check-Out Coaching Summary
        if (todayRecord != null &&
            !todayRecord.isCurrentlyCheckedIn &&
            todayRecord.checkOutMinuteOfDay != null &&
            KEY_CHECKOUT_SUMMARY !in alreadyTriggeredKeysToday
        ) {
            val pBn = BangladeshTime.toBengaliDigits(todayRecord.newProspects.toString())
            val fBn = BangladeshTime.toBengaliDigits(todayRecord.followUps.toString())
            val plBn = BangladeshTime.toBengaliDigits(todayRecord.planShown.toString())
            val prBn = BangladeshTime.toBengaliDigits(todayRecord.proposalComplete.toString())
            alerts += makeAlert(
                key = KEY_CHECKOUT_SUMMARY,
                title = "আজকের কাজের মূল্যায়ন ও চেক-আউট",
                body = "$cleanName, চেক-আউট সম্পন্ন হয়েছে! আজ প্রস্পেক্ট ${pBn}টি, ফলোআপ ${fBn}টি, প্ল্যান শো ${plBn}টি ও প্রপোজাল ${prBn}টি করেছেন। আগামীকাল আরও ভালো শুরুর প্রস্তুতি নিন।",
                targetRoute = "dashboard"
            )
        }

        return alerts
    }
}
