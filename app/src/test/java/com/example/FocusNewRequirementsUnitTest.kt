package com.example

import com.example.data.local.BookmarkedNewsEntity
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.BusinessCycleEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.SchoolTip
import com.example.data.model.UserProfile
import com.example.data.remote.NewsArticle
import com.example.data.remote.RssNewsService
import com.example.domain.backup.BackupBundle
import com.example.domain.backup.FocusBackupManager
import com.example.domain.dashboard.MonthlyReportCalculator
import com.example.domain.policy.PolicyDetailField
import com.example.domain.policy.PolicySearchResult
import com.example.domain.time.BangladeshTime
import com.example.domain.update.ApkUpdateManager
import com.example.domain.widget.FocusWidgetEvaluator
import com.example.domain.widget.FocusWidgetSnapshot
import com.example.domain.widget.WidgetThemeMode
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Date

class FocusNewRequirementsUnitTest {

    @Test
    fun businessCycleResolution_usesExactClosingDateAndContinuesFromNextDay() {
        val history = listOf(
            BusinessCycleEntry(
                startDateBdt = "2026-10-16",
                endDateBdt = "2026-11-18",
                monthKey = "2026-11"
            )
        )
        val settings = AppSettings(
            cycleEndDay = 15L,
            currentCycleStartDateBdt = "2026-11-19",
            currentCycleEndDateBdt = "2026-12-20",
            cycleHistory = history.map { it.toMap() }
        )

        // Past closed cycle resolves strictly from history
        val (histStart, histEnd) = BangladeshTime.currentCycleRange(settings, LocalDate.of(2026, 11, 18))
        assertEquals(LocalDate.of(2026, 10, 16), histStart)
        assertEquals(LocalDate.of(2026, 11, 18), histEnd)

        // Active custom closing cycle resolves 2026-11-19 -> 2026-12-20
        val (curStart, curEnd) = BangladeshTime.currentCycleRange(settings, LocalDate.of(2026, 12, 19))
        assertEquals(LocalDate.of(2026, 11, 19), curStart)
        assertEquals(LocalDate.of(2026, 12, 20), curEnd)

        // Day immediately after closing (2026-12-21) automatically begins next cycle
        val (nextStart, nextEnd) = BangladeshTime.currentCycleRange(settings, LocalDate.of(2026, 12, 21))
        assertEquals(LocalDate.of(2026, 12, 21), nextStart)
        assertEquals(LocalDate.of(2027, 1, 15), nextEnd)

        // MonthlyReportCalculator builds continuous non-overlapping GLIL cycles
        val months = MonthlyReportCalculator.buildAvailableGlilMonths(
            appStartDate = LocalDate.of(2026, 10, 20),
            cycleEndDay = 15,
            todayDate = LocalDate.of(2026, 12, 19),
            currentCycleStartDateBdt = settings.currentCycleStartDateBdt,
            currentCycleEndDateBdt = settings.currentCycleEndDateBdt,
            cycleHistory = history
        )
        assertEquals(2, months.size)
        assertEquals(LocalDate.of(2026, 11, 19), months[0].cycleStart)
        assertEquals(LocalDate.of(2026, 12, 20), months[0].cycleEnd)
        assertEquals(LocalDate.of(2026, 10, 16), months[1].cycleStart)
        assertEquals(LocalDate.of(2026, 11, 18), months[1].cycleEnd)

        val prev = MonthlyReportCalculator.previousGlilCycle(
            cycle = months[0],
            cycleEndDay = 15,
            cycleHistory = history,
            currentCycleStartDateBdt = settings.currentCycleStartDateBdt,
            currentCycleEndDateBdt = settings.currentCycleEndDateBdt
        )
        assertEquals(LocalDate.of(2026, 10, 16), prev.cycleStart)
        assertEquals(LocalDate.of(2026, 11, 18), prev.cycleEnd)
    }

    @Test
    fun apkUpdateManager_evaluatesSevenDayMandatoryLockAndDailyThreeSlotNotifications() {
        val announcedMs = 1_790_000_000_000L
        val settings = AppSettings(
            latestVersionCode = 12L,
            latestVersionName = "2.5",
            previousVersionCode = 11L,
            previousVersionName = "2.4",
            updateUrl = AppSettings.DEFAULT_APP_UPDATE_URL,
            releaseNotes = "নতুন ড্যাশবোর্ড ও দ্রুত আপডেট",
            mandatoryUpdate = true,
            updateAnnouncedAtMs = announcedMs,
            updateReleaseNonce = 5L
        )

        // Day 2 (< 7 days): pending & mandatory, NOT hard locked yet
        val day2Ms = announcedMs + 2L * 24L * 60L * 60L * 1000L
        val evalDay2 = ApkUpdateManager.evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = 11L,
            completedReleaseNonce = 4L,
            nowMs = day2Ms
        )
        assertTrue(evalDay2.isUpdatePending)
        assertTrue(evalDay2.isMandatory)
        assertFalse(evalDay2.isHardLocked)
        assertEquals(5, evalDay2.remainingDays)

        // Day 7 (>= SEVEN_DAYS_MILLIS): hard locked
        val day7Ms = announcedMs + ApkUpdateManager.SEVEN_DAYS_MILLIS
        val evalDay7 = ApkUpdateManager.evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = 11L,
            completedReleaseNonce = 4L,
            nowMs = day7Ms
        )
        assertTrue(evalDay7.isUpdatePending)
        assertTrue(evalDay7.isHardLocked)
        assertEquals(0, evalDay7.remainingDays)

        // Already completed release nonce clears pending state when on matching version
        val evalDone = ApkUpdateManager.evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = 12L,
            completedReleaseNonce = 5L,
            nowMs = day7Ms
        )
        assertFalse(evalDone.isUpdatePending)
        assertFalse(evalDone.isHardLocked)

        // Immediate notification on new releaseNonce + first BDT slot (9:30 AM = 570m)
        val (firstNotifs, meta1) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = 4L,
            firedMandatorySlotsToday = emptySet(),
            todayIso = "2026-12-12",
            nowMinuteBdt = 570,
            nowMs = day2Ms
        )
        assertEquals(2, firstNotifs.size)
        assertEquals("app_update", firstNotifs[0].targetRoute)
        assertTrue(firstNotifs[0].body.contains("নতুন ড্যাশবোর্ড ও দ্রুত আপডেট"))
        assertEquals(5L, meta1.lastNotifiedNonce)
        assertTrue("2026-12-12_slot_0" in meta1.firedSlotsToday)

        // Same slot at 11:00 AM does NOT duplicate
        val (dupNotifs, _) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = meta1.lastNotifiedNonce,
            firedMandatorySlotsToday = meta1.firedSlotsToday,
            todayIso = "2026-12-12",
            nowMinuteBdt = 660,
            nowMs = day2Ms
        )
        assertTrue(dupNotifs.isEmpty())

        // Afternoon BDT slot (14:30 = 870m) and Night BDT slot (20:30 = 1230m) fire cleanly
        val (slot1Notifs, meta2) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = meta1.lastNotifiedNonce,
            firedMandatorySlotsToday = meta1.firedSlotsToday,
            todayIso = "2026-12-12",
            nowMinuteBdt = 870,
            nowMs = day2Ms
        )
        assertEquals(1, slot1Notifs.size)
        assertTrue("2026-12-12_slot_1" in meta2.firedSlotsToday)

        val (slot2Notifs, meta3) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = 11L,
            completedNonce = 4L,
            lastNotifiedNonce = meta2.lastNotifiedNonce,
            firedMandatorySlotsToday = meta2.firedSlotsToday,
            todayIso = "2026-12-12",
            nowMinuteBdt = 1230,
            nowMs = day2Ms
        )
        assertEquals(1, slot2Notifs.size)
        assertTrue("2026-12-12_slot_2" in meta3.firedSlotsToday)
    }

    @Test
    fun schoolTipVisibility_hidesFutureScheduledTipsUntilDateArrives() {
        val futureTip = SchoolTip(
            id = "t_future",
            title = "ভবিষ্যতের টিপস",
            details = "নির্ধারিত তারিখে প্রকাশিত হবে",
            publishDateBdt = "2026-12-20",
            isPublished = false
        )
        assertFalse(futureTip.isEffectivelyPublished("2026-12-12"))
        assertFalse(futureTip.isEffectivelyPublished("2026-12-19"))
        assertTrue(futureTip.isEffectivelyPublished("2026-12-20"))
        assertTrue(futureTip.isEffectivelyPublished("2026-12-25"))

        val legacyTip = SchoolTip(
            id = "t_legacy",
            title = "পুরনো টিপস",
            details = "আগে প্রকাশিত",
            publishDateBdt = "",
            isPublished = true,
            publishedAtMs = BangladeshTime.epochMsForDateAndTime("2026-12-01", 10, 0)
        )
        assertEquals("2026-12-01", legacyTip.resolvedPublishDateBdt())
        assertTrue(legacyTip.isEffectivelyPublished("2026-12-12"))
    }

    @Test
    fun guardianNewsSorting_ordersGuardianNewestFirstThenInsuranceBankNewestFirst() {
        val now = 1_800_000_000_000L
        val cutoff = now - 60L * 24 * 60 * 60 * 1000L

        val articles = listOf(
            NewsArticle(
                title = "বাংলাদেশ ব্যাংক নতুন ঋণ নীতিমালা প্রকাশ করেছে",
                link = "https://prothomalo.com/bank-new",
                sourceName = "প্রথম আলো",
                publishedAt = "1d",
                summary = "নতুন ব্যাংক সংবাদ",
                isGuardianRelated = false,
                publishedEpochMs = now - 1_000L,
                priorityRank = 2
            ),
            NewsArticle(
                title = "বীমা খাতের দাবি নিষ্পত্তি বৃদ্ধি পেয়েছে",
                link = "https://insurancenews24.com/ins-older",
                sourceName = "ইন্স্যুরেন্স নিউজ ২৪",
                publishedAt = "4d",
                summary = "বীমা খাতের খবর",
                isGuardianRelated = false,
                publishedEpochMs = now - 40_000L,
                priorityRank = 1
            ),
            NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের পুরনো বার্ষিক সভা",
                link = "https://prothomalo.com/guardian-old",
                sourceName = "প্রথম আলো",
                publishedAt = "10d",
                summary = "গার্ডিয়ান লাইফ সংবাদ",
                isGuardianRelated = true,
                publishedEpochMs = now - 100_000L,
                priorityRank = 0
            ),
            NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের সর্বশেষ ডিজিটাল পুরস্কার",
                link = "https://jugantor.com/guardian-newest",
                sourceName = "যুগান্তর",
                publishedAt = "1h",
                summary = "গার্ডিয়ান লাইফ সর্বশেষ খবর",
                isGuardianRelated = true,
                publishedEpochMs = now - 500L,
                priorityRank = 0
            ),
            NewsArticle(
                title = "ব্যাংক ও বীমা খাতের তারিখবিহীন পুরনো সংবাদ",
                link = "https://samakal.com/undated",
                sourceName = "সমকাল",
                publishedAt = "",
                summary = "তারিখ নেই",
                isGuardianRelated = false,
                publishedEpochMs = 0L,
                priorityRank = 1
            )
        )

        val sorted = RssNewsService.sortAndLimitMonthlyOrLatest20(articles, cutoffMs = cutoff)
        assertEquals(5, sorted.size)
        // Guardian newest must come BEFORE Guardian older even if source tier differs
        assertEquals("https://jugantor.com/guardian-newest", sorted[0].link)
        assertEquals("https://prothomalo.com/guardian-old", sorted[1].link)
        // Next must be newer Insurance/Bank regardless of Bank vs Insurance
        assertEquals("https://prothomalo.com/bank-new", sorted[2].link)
        assertEquals("https://insurancenews24.com/ins-older", sorted[3].link)
        // Undated 0L pushed to bottom
        assertEquals("https://samakal.com/undated", sorted[4].link)

        val svc = RssNewsService()
        assertTrue(svc.parsePubDateEpochMs("Fri, 11 Dec 2026 10:30:00 +0600") > 0L)
        assertTrue(svc.parsePubDateEpochMs("2026-12-11T10:30:00Z") > 0L)
        assertTrue(svc.parsePubDateEpochMs("2026-12-11 14:20:00") > 0L)
        assertTrue(svc.parsePubDateEpochMs("2026-12-11") > 0L)
        assertEquals(0L, svc.parsePubDateEpochMs(""))
    }

    @Test
    fun widgetEvaluator_computesTransparentHeadlineAndAccentColorsAcrossModes() {
        val todayDate = LocalDate.of(2026, 12, 12)
        val todayIso = todayDate.toString()

        val morningNormal = FocusWidgetSnapshot(
            uid = "u1",
            userName = "হাসান",
            isActiveUser = true,
            snapshotDateIso = todayIso,
            hasRunningChallenge = false,
            todayProspectsDone = 4,
            todayProspectsTarget = 10,
            isCurrentlyCheckedIn = true,
            hasCheckedInToday = true,
            normalCheckInMinuteBdt = 540
        )
        val normalApp = FocusWidgetEvaluator.evaluateAppearance(
            snapshot = morningNormal,
            nowBdt = ZonedDateTime.of(todayDate, LocalTime.of(10, 0), BangladeshTime.BD_ZONE)
        )
        assertEquals(WidgetThemeMode.NORMAL, normalApp.themeMode)
        assertEquals(0xFFFFFFFF.toInt(), normalApp.transparentHeadlineColorInt)
        assertEquals(0xFFE3F2FD.toInt(), normalApp.transparentAccentColorInt)

        val missedOrange = morningNormal.copy(isCurrentlyCheckedIn = false, hasCheckedInToday = false)
        val orangeApp = FocusWidgetEvaluator.evaluateAppearance(
            snapshot = missedOrange,
            nowBdt = ZonedDateTime.of(todayDate, LocalTime.of(11, 0), BangladeshTime.BD_ZONE)
        )
        assertEquals(WidgetThemeMode.MISSED_CHECKIN_ORANGE, orangeApp.themeMode)
        assertEquals(0xFFFFB74D.toInt(), orangeApp.transparentAccentColorInt)

        val eveningRed = morningNormal.copy(todayProspectsDone = 2)
        val redApp = FocusWidgetEvaluator.evaluateAppearance(
            snapshot = eveningRed,
            nowBdt = ZonedDateTime.of(todayDate, LocalTime.of(19, 30), BangladeshTime.BD_ZONE)
        )
        assertEquals(WidgetThemeMode.EVENING_SHORTFALL_RED, redApp.themeMode)
        assertTrue(redApp.redIntensityFraction > 0.7f)
        assertNotEquals(0xFFE3F2FD.toInt(), redApp.transparentAccentColorInt)
    }

    @Test
    fun schoolTipStaggeredDelivery_assignsDifferentUsersToDifferentDaysWithoutSameDayBroadcast() {
        val users = listOf("u_alpha", "u_beta", "u_gamma", "u_delta", "u_epsilon")
        val baseDate = "2026-12-13"
        val schedule = SchoolTip.buildStaggeredDeliveryDates(
            tipSeed = "tip_stagger_101",
            baseDateIso = baseDate,
            recipientUids = users
        )

        assertEquals(users.size, schedule.size)
        // Must spread users across multiple distinct BDT dates rather than delivering to all on baseDate
        val distinctDates = schedule.values.toSet()
        assertEquals(users.size, distinctDates.size)
        assertEquals(1, schedule.values.count { it == baseDate })

        val staggeredTip = SchoolTip(
            id = "tip_stagger_101",
            title = "পর্যায়ক্রমিক টিপস",
            details = "ভিন্ন ভিন্ন দিনে ভিন্ন ব্যবহারকারী পাবেন",
            publishDateBdt = baseDate,
            isPublished = false,
            staggerPerUser = true,
            userDeliveryDates = schedule
        )

        // Day 0: only 1 user receives it, NOT everyone
        val day0Delivered = users.filter { staggeredTip.isDeliveredToUser(it, "2026-12-13") }
        assertEquals(1, day0Delivered.size)
        assertEquals(1, staggeredTip.deliveredUsersCount("2026-12-13"))

        // Day 2: cumulatively 3 users have received it
        assertEquals(3, staggeredTip.deliveredUsersCount("2026-12-15"))

        // By Day 4: all 5 users have received it
        assertEquals(5, staggeredTip.deliveredUsersCount("2026-12-17"))
        assertTrue(users.all { staggeredTip.isDeliveredToUser(it, "2026-12-17") })
    }

    @Test
    fun rssNewsService_filtersForeignAsianetVeerGuardianAndNonTopicAndPinsGuardianTop() {
        val now = 1_800_000_000_000L
        val cutoff = now - 90L * 24 * 60 * 60 * 1000L

        val pool = listOf(
            // Foreign Indian military article mentioning "Guardian" -> MUST be dropped
            NewsArticle(
                title = "বীর গার্ডিয়ান ২০২৬: যোধপুরের আকাশে তেজস ওড়ালেন ভারত ও জাপানের বায়ুসেনা প্রধান",
                link = "https://bangla.asianetnews.com/veer-guardian",
                sourceName = "Asianet News Bangla",
                publishedAt = "আজ",
                summary = "ভারতের যোধপুরে বিমান মহড়া",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 0
            ),
            // Foreign BBC outlet -> MUST be dropped
            NewsArticle(
                title = "বৈশ্বিক ব্যাংকিং ব্যবস্থায় নতুন চাপ তৈরি হয়েছে",
                link = "https://www.bbc.com/bengali/articles/bank",
                sourceName = "বিবিসি বাংলা",
                publishedAt = "আজ",
                summary = "লন্ডনের ব্যাংক খাতের খবর",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 2
            ),
            // Trusted BD portal but off-topic (no insurance/bank keywords) -> MUST be dropped
            NewsArticle(
                title = "একাত্তরের পোস্টকার্ড: যুদ্ধদিনের টুকরো গল্প",
                link = "https://www.prothomalo.com/bangladesh/1",
                sourceName = "প্রথম আলো",
                publishedAt = "আজ",
                summary = "মুক্তিযুদ্ধের ইতিহাস বিষয়ক প্রতিবেদন",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 1
            ),
            // Newer BD Banking article -> must appear AFTER Guardian Life articles
            NewsArticle(
                title = "বাংলাদেশ ব্যাংক নতুন মুদ্রানীতি ও সুদহার ঘোষণা করেছে",
                link = "https://bonikbarta.net/bank-newest",
                sourceName = "বণিক বার্তা",
                publishedAt = "১ ঘণ্টা",
                summary = "বাংলাদেশের ব্যাংক খাতের সর্বশেষ খবর",
                isGuardianRelated = false,
                publishedEpochMs = now - 1_000L,
                priorityRank = 2
            ),
            // Real BD Guardian Life headline WITHOUT "লাইফ ইন্স্যুরেন্স" exact two words -> MUST BE KEPT & TOP!
            NewsArticle(
                title = "৩ মাসে ৫৬ হাজার বিমা দাবি পরিশোধ করেছে গার্ডিয়ান",
                link = "https://deshprotikhon.com/guardian-claim",
                sourceName = "দৈনিক দেশ প্রতিক্ষণ",
                publishedAt = "২ দিন",
                summary = "গ্রাহক সুরক্ষায় গার্ডিয়ানের বিমা দাবি নিষ্পত্তি বেড়েছে",
                isGuardianRelated = true,
                publishedEpochMs = now - 20_000L,
                priorityRank = 0
            ),
            // Older BD Guardian Life headline -> stays under newer Guardian Life, above Bank/Insurance
            NewsArticle(
                title = "সঞ্চয়ের সঙ্গে ইন্স্যুরেন্স সুরক্ষা দিতে গার্ডিয়ান ও সিদীপের নতুন স্কিম",
                link = "https://www.dhakapost.com/guardian-scheme",
                sourceName = "ঢাকা পোস্ট",
                publishedAt = "৫ দিন",
                summary = "বাংলাদেশে গার্ডিয়ান ও সিদীপের যৌথ বিমা প্রকল্প",
                isGuardianRelated = true,
                publishedEpochMs = now - 50_000L,
                priorityRank = 0
            )
        )

        val curated = RssNewsService.sortAndLimitMonthlyOrLatest20(pool, cutoffMs = cutoff)
        assertEquals(3, curated.size)
        // Guardian Life strictly on top, sorted newest-first
        assertEquals("https://deshprotikhon.com/guardian-claim", curated[0].link)
        assertTrue(curated[0].isGuardianRelated)
        assertEquals("https://www.dhakapost.com/guardian-scheme", curated[1].link)
        assertTrue(curated[1].isGuardianRelated)
        // BD Bank news follows below Guardian Life
        assertEquals("https://bonikbarta.net/bank-newest", curated[2].link)
        assertFalse(curated[2].isGuardianRelated)
    }
}
