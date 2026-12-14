package com.example

import com.example.data.model.Prospect
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.Designation
import com.example.domain.cbs.PolicyTermBracket
import com.example.domain.followup.FollowUpLogic
import com.example.domain.inventory.DistributionBalanceItem
import com.example.domain.inventory.InventoryPaymentAllocator
import com.example.domain.inventory.SerialParser
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class FocusDomainUnitTest {

    @Test
    fun bangladeshCurrencyAndDigits_formatsExactSouthAsianCommas() {
        assertEquals("১০,০০,০০০", BangladeshTime.formatBdInputDigits("1000000"))
        assertEquals("২৫০৳", BangladeshTime.formatBdCurrency(250.0))
        assertEquals("01800-000000", BangladeshTime.toEnglishDigits("০১৮০০-০০০০০০"))
    }

    @Test
    fun bangladeshCycleRange_defaultsTo16thThrough15th() {
        val (start1, end1) = BangladeshTime.currentCycleRange(15, LocalDate.of(2026, 11, 10))
        assertEquals(LocalDate.of(2026, 10, 16), start1)
        assertEquals(LocalDate.of(2026, 11, 15), end1)

        val (start2, end2) = BangladeshTime.currentCycleRange(15, LocalDate.of(2026, 11, 16))
        assertEquals(LocalDate.of(2026, 11, 16), start2)
        assertEquals(LocalDate.of(2026, 12, 15), end2)
    }

    @Test
    fun phoneUtils_normalizesAndAutoHyphenatesAfterFifthDigit() {
        assertEquals("01800000000", BdPhoneUtils.normalize("+8801800000000"))
        assertEquals("01800000000", BdPhoneUtils.normalize("০১৮০০-০০০০০০"))
        assertEquals("০১৮০০-০", BdPhoneUtils.formatTypingInput("018000"))
        assertEquals("০১৮০০-০০০০০০", BdPhoneUtils.formatTypingInput("01800000000"))
        assertNotNull(BdPhoneUtils.validateDualNames("রহিম", "করিম"))
        assertNotNull(BdPhoneUtils.validateDualNames("Rahim", "Karim"))
        assertNull(BdPhoneUtils.validateDualNames("রহিম", "Rahim"))
    }

    @Test
    fun cbsCalculator_matchesExactGlilApril2025SlabsAndEligibilityRules() {
        // 1. Regular 12-14 yr: Y1=25%, Y2=10%, Y3+=5%
        // Y1 = 100,000 -> 25,000 | Y2 = 50,000 -> 5,000 | Y3+ = 50,000 -> 2,500 => 32,500 gross
        // 15% tax = 4,875 => net = 27,625
        // Business Support Allowance for FYCP 100,000 with BC=2 -> 6,000 (with BC=1 only -> 3,000!)
        // Mobile Allowance for FYCP >= 30,000 & BC >= 1 -> 500
        val resWith2Bc = CbsCalculator.calculate(
            year1Premium = 100_000.0,
            year2Premium = 50_000.0,
            year3PlusPremium = 50_000.0,
            term = PolicyTermBracket.TERM_12_14,
            newBusinessCount = 2,
            ncpAmount = 100_000.0,
            productiveMonths = 1,
            persistencyRatioPct = 85.0,
            inforcedPoliciesCount = 12,
            designation = Designation.FA
        )
        assertEquals(32_500.0, resWith2Bc.commission, 0.01)
        assertEquals(4_875.0, resWith2Bc.tax, 0.01)
        assertEquals(27_625.0, resWith2Bc.netCommission, 0.01)
        assertEquals(6_000.0, resWith2Bc.businessAllowance, 0.01)
        assertEquals(500.0, resWith2Bc.mobileBill, 0.01)
        assertEquals(34_125.0, resWith2Bc.totalIncome, 0.01)
        // FYCP=100k < 125k -> quarterly bonus 0
        assertEquals(0.0, resWith2Bc.quarterlyBonus, 0.01)
        // 2nd year persistency 85% -> 12.5% of Y2 renewal comm (5,000) = 625
        assertEquals(625.0, resWith2Bc.persistencyBonus, 0.01)
        // 1st year incentive: Y1 comm = 25,000 (>=20k, <50k) with 12 inforced policies -> 10% = 2,500
        assertEquals(2_500.0, resWith2Bc.firstYearIncentiveBonus, 0.01)

        // With BC=1 and FYCP=100,000 -> drops to 40k/1BC tier (3,000) per Rule 9(h)
        assertEquals(3_000.0, CbsCalculator.calculateBusinessAllowance(100_000.0, 1, Designation.FA), 0.01)

        // Guardian Shield / Term cap: 20+ yr normally 35%, capped at 25% for Term Policy
        assertEquals(0.25, CbsCalculator.commissionRate(PolicyTermBracket.TERM_20_PLUS, com.example.domain.cbs.CommissionYear.YEAR_1, isTermOrShieldPolicy = true), 0.001)

        // Single Premium: 10+ yr -> 4.5% commission & 10% counts as FYCP
        assertEquals(22_500.0, 500_000.0 * CbsCalculator.singlePremiumCommissionRate(com.example.domain.cbs.SinglePremiumTermBracket.SP_10_PLUS), 0.01)
        assertEquals(50_000.0, CbsCalculator.calculateFycp(regularFirstYearPremium = 0.0, singlePremium = 500_000.0), 0.01)

        // Quarterly Bonus tiers: 125k+ / 100k NCP / 1 prod month = 5,000; 450k+ / 200k NCP / 2 prod months = 15,000
        assertEquals(5_000.0, CbsCalculator.calculateQuarterlyBonus(125_000.0, 100_000.0, 1), 0.01)
        assertEquals(15_000.0, CbsCalculator.calculateQuarterlyBonus(450_000.0, 200_000.0, 2), 0.01)

        // Rule 9(g): Self FA (higher designation UM/BM/AM) not eligible for monthly allowance or quarterly bonus
        assertEquals(0.0, CbsCalculator.calculateBusinessAllowance(250_000.0, 3, Designation.UM), 0.01)
        assertEquals(0.0, CbsCalculator.calculateQuarterlyBonus(450_000.0, 200_000.0, 2, Designation.BM), 0.01)

        // Group & Health Half-Yearly Eligibility: 6+ policies, 250k+ FYCP, 3+ productive months
        assertTrue(CbsCalculator.isEligibleForGroupAndHealthCoverage(6, 250_000.0, 3))
        assertFalse(CbsCalculator.isEligibleForGroupAndHealthCoverage(5, 300_000.0, 3))
    }

    @Test
    fun guardianCatalog_containsAllBrochurePlansAndRiders() {
        assertEquals(14, com.example.domain.school.GuardianCatalog.guardianPlans.size)
        assertTrue(com.example.domain.school.GuardianCatalog.guardianPlans.any { it.id == "plan_prabriddhi" })
        assertTrue(com.example.domain.school.GuardianCatalog.guardianPlans.any { it.id == "plan_suraksha_single" })
        assertTrue(com.example.domain.school.GuardianCatalog.guardianPlans.any { it.id == "plan_prajanma" })
        assertTrue(com.example.domain.school.GuardianCatalog.guardianPlans.any { it.id == "plan_shield" })
    }

    @Test
    fun followUpLogic_carriesOverDailyAndRetainsCompletedUntilMidnight() {
        val today = LocalDate.of(2026, 11, 15)
        val overdue = Prospect(
            id = "p1",
            followUpDateBdt = "2026-11-12",
            reminderIntervalDays = 3L,
            lastCallDateBdt = "",
            lastCommentDateBdt = ""
        )
        val evalPending = FollowUpLogic.evaluate(overdue, today)
        assertTrue(evalPending.isDueToday)
        assertFalse(evalPending.isCompletedToday)

        val calledToday = overdue.copy(lastCallDateBdt = "2026-11-15")
        val evalDoneToday = FollowUpLogic.evaluate(calledToday, today)
        assertTrue(evalDoneToday.isDueToday)
        assertTrue(evalDoneToday.isCompletedToday)

        val nextDay = FollowUpLogic.evaluate(calledToday, LocalDate.of(2026, 11, 16))
        assertFalse(nextDay.isDueToday)
    }

    @Test
    fun inventorySerialParserAndLowestRemainingAllocator_workAccurately() {
        val rangeSerials = SerialParser.parseSerials("১০০০-১০০৩, ১০১০")
        assertEquals(listOf("1000", "1001", "1002", "1003", "1010"), rangeSerials)

        val files = listOf(
            DistributionBalanceItem("d1", "ব্যাগ", 500.0, 0.0, 500.0),
            DistributionBalanceItem("d2", "প্রপোজাল", 200.0, 0.0, 200.0),
            DistributionBalanceItem("d3", "কলম", 300.0, 0.0, 300.0)
        )
        val (allocs, leftover) = InventoryPaymentAllocator.allocateLowestRemainingFirst(files, 450.0)
        assertEquals(0.0, leftover, 0.01)
        assertEquals(2, allocs.size)
        assertEquals("d2", allocs[0].distributionId)
        assertEquals(0.0, allocs[0].newRemainingAmount, 0.01)
        assertEquals("d3", allocs[1].distributionId)
        assertEquals(250.0, allocs[1].appliedAmount, 0.01)
        assertEquals(50.0, allocs[1].newRemainingAmount, 0.01)
    }

    @Test
    fun strictPhoneTyping_enforcesBd01PrefixAndElevenDigitDashFormat() {
        assertEquals("", BdPhoneUtils.formatStrictTypingInput("5"))
        assertEquals("০", BdPhoneUtils.formatStrictTypingInput("09"))
        assertEquals("০১", BdPhoneUtils.formatStrictTypingInput("01"))
        assertEquals("০১৮০০-০", BdPhoneUtils.formatStrictTypingInput("018000"))
        assertEquals("০১৮০০-০০০০০০", BdPhoneUtils.formatStrictTypingInput("01800000000999"))
        assertEquals("01800000000", BdPhoneUtils.normalize("০১৮০০-০০০০০০"))
    }

    @Test
    fun attendanceLogic_neverClosesTodayBeforeMidnight_andSettlesPastDayAtNinePmBdt() {
        val todayIso = "2026-11-15"
        val checkInTodayMs = BangladeshTime.epochMsForDateAndTime(todayIso, 10, 0)
        val sameDayRecord = com.example.data.model.AttendanceRecord(
            uid = "u1",
            dateBdt = todayIso,
            isCheckedIn = true,
            activeCheckInMs = checkInTodayMs,
            totalMinutes = 0L
        )
        // Before midnight on the same day, must NEVER auto check out
        assertNull(com.example.domain.attendance.AttendanceLogic.settleAtNinePmIfPastDay(sameDayRecord, todayIso))

        // On next day (after 12:00 AM midnight BDT), past open record settles at 9:00 PM (21:00 BDT) -> 11h = 660m
        val settled = com.example.domain.attendance.AttendanceLogic.settleAtNinePmIfPastDay(sameDayRecord, "2026-11-16")
        assertNotNull(settled)
        assertFalse(settled!!.isCheckedIn)
        assertEquals(0L, settled.activeCheckInMs)
        assertEquals(660L, settled.totalMinutes)
    }

    @Test
    fun callReturnTracker_onlyEmitsPendingPopupAfterLeavingAndReturningToApp() {
        val tracker = com.example.ui.components.CallReturnTracker()
        val prospect = Prospect(id = "p9", namePrimary = "হাসান")

        tracker.onCallStarted(prospect, "01711000000")
        // Immediately on click (before leaving app), must NOT trigger popup
        assertNull(tracker.consumePendingOnResume())

        // After leaving app (ON_STOP) and returning (ON_RESUME), triggers exactly once
        tracker.onAppStopped()
        val resumed = tracker.consumePendingOnResume()
        assertNotNull(resumed)
        assertEquals("p9", resumed!!.first.id)
        assertEquals("01711000000", resumed.second)

        // Consumed -> second resume does not re-trigger
        assertNull(tracker.consumePendingOnResume())
    }

    @Test
    fun leaderCodeConstants_startAt10000AndMasterIs7242626() {
        assertEquals(10000L, com.example.data.repository.UserAndTeamRepository.INITIAL_LEADER_CODE)
        assertEquals("7242626", com.example.data.repository.UserAndTeamRepository.MASTER_ACTIVATION_CODE)
    }

    @Test
    fun firestoreBooleanFields_declareExplicitPropertyNameAnnotations() {
        val userField = com.example.data.model.UserProfile::class.java.getDeclaredField("isActive")
        val userAnn = userField.getAnnotation(com.google.firebase.firestore.PropertyName::class.java)
        assertNotNull(userAnn)
        assertEquals("isActive", userAnn!!.value)

        val attField = com.example.data.model.AttendanceRecord::class.java.getDeclaredField("isCheckedIn")
        val attAnn = attField.getAnnotation(com.google.firebase.firestore.PropertyName::class.java)
        assertNotNull(attAnn)
        assertEquals("isCheckedIn", attAnn!!.value)

        val notifField = com.example.data.model.NotificationItem::class.java.getDeclaredField("isRead")
        val notifAnn = notifField.getAnnotation(com.google.firebase.firestore.PropertyName::class.java)
        assertNotNull(notifAnn)
        assertEquals("isRead", notifAnn!!.value)
    }

    @Test
    fun futureDobCheck_rejectsFutureDatesAndAcceptsTodayOrPastInBdt() {
        val today = BangladeshTime.todayDate()
        val tomorrowIso = BangladeshTime.formatDateIso(today.plusDays(1))
        val todayIso = BangladeshTime.formatDateIso(today)
        val pastIso = BangladeshTime.formatDateIso(today.minusYears(25))

        assertTrue(BangladeshTime.isFutureDateBdt(tomorrowIso))
        assertFalse(BangladeshTime.isFutureDateBdt(todayIso))
        assertFalse(BangladeshTime.isFutureDateBdt(pastIso))
        assertFalse(BangladeshTime.isFutureDateBdt(""))
    }

    @Test
    fun defaultProspect_doesNotPrepopulatePolicyTermYears() {
        val prospect = Prospect(id = "p_new", namePrimary = "তারেক")
        assertEquals(0L, prospect.policyTermYears)
        assertEquals("", prospect.premiumMode)
    }

    @Test
    fun rssNewsFilter_keepsOnlyBengaliArticlesOrdersGuardianFirstAndCapsAtOneMonthOrTwenty() {
        val now = 1_800_000_000_000L
        val oneMonthCutoff = now - 30L * 24 * 60 * 60 * 1000L

        val articles = listOf(
            com.example.data.remote.NewsArticle(
                title = "English finance news headline",
                link = "https://example.com/en-1",
                sourceName = "English Daily",
                publishedAt = "1d",
                summary = "English summary",
                isGuardianRelated = true,
                publishedEpochMs = now,
                priorityRank = 1
            ),
            com.example.data.remote.NewsArticle(
                title = "বাংলাদেশ ব্যাংক নতুন সার্কুলার জারি করেছে",
                link = "https://example.com/bn-bank",
                sourceName = "প্রথম আলো",
                publishedAt = "2d",
                summary = "বিস্তারিত বিবরণ",
                isGuardianRelated = false,
                publishedEpochMs = now - 2_000L,
                priorityRank = 2
            ),
            com.example.data.remote.NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের নতুন ডিজিটাল সেবা চালু",
                link = "https://example.com/bn-guardian",
                sourceName = "যুগান্তর",
                publishedAt = "5d",
                summary = "গার্ডিয়ান লাইফ সম্পর্কে বিস্তারিত বাংলা সংবাদ",
                isGuardianRelated = true,
                publishedEpochMs = now - 5_000L,
                priorityRank = 1
            )
        )

        val sorted = com.example.data.remote.RssNewsService.sortAndLimitMonthlyOrLatest20(
            articles = articles,
            cutoffMs = oneMonthCutoff
        )

        assertEquals(2, sorted.size)
        assertTrue(sorted.none { it.link.endsWith("/en-1") })
        assertEquals("https://example.com/bn-guardian", sorted[0].link)
        assertEquals("https://example.com/bn-bank", sorted[1].link)
    }

    @Test
    fun schoolReadingAccumulator_rollsSecondsIntoWholeMinutesSafely() {
        val accumulator = com.example.ui.viewmodel.SchoolReadingAccumulator()
        assertEquals(0L, accumulator.addSeconds(45L))
        assertEquals(45L, accumulator.bufferedSeconds)

        assertEquals(1L, accumulator.addSeconds(25L))
        assertEquals(10L, accumulator.bufferedSeconds)

        assertEquals(2L, accumulator.addSeconds(130L))
        assertEquals(20L, accumulator.bufferedSeconds)

        // Negative deltas are safely clamped to 0
        assertEquals(0L, accumulator.addSeconds(-10L))
        assertEquals(20L, accumulator.bufferedSeconds)
    }

    @Test
    fun notificationPushHelper_deduplicatesAndMaintainsBoundedHistory() {
        val items = listOf(
            com.example.data.model.NotificationItem(id = "n1", title = "A", isRead = false),
            com.example.data.model.NotificationItem(id = "n2", title = "B", isRead = true),
            com.example.data.model.NotificationItem(id = "n3", title = "C", isRead = false),
            com.example.data.model.NotificationItem(id = "", title = "Empty", isRead = false)
        )
        val fresh = com.example.domain.notifications.FocusNotificationHelper.selectNewUnreadToPush(
            notifications = items,
            alreadyPushedIds = setOf("n1")
        )
        assertEquals(listOf("n3"), fresh.map { it.id })

        val merged = com.example.domain.notifications.FocusNotificationHelper.mergeBoundedHistory(
            existing = listOf("n1", "n2"),
            newlyAdded = listOf("n2", "n3", "n4"),
            maxCount = 3
        )
        assertEquals(listOf("n2", "n3", "n4"), merged)
    }

    @Test
    fun idraInsuranceCatalog_defaultsGuardianLifeAndNormalizesInputs() {
        val list = com.example.domain.policy.IdraInsuranceCatalog.DEFAULT_COMPANIES
        assertEquals("guardian_life", list.first().id)
        assertTrue(list.first().nameBn.contains("গার্ডিয়ান লাইফ"))
        assertEquals("গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড", list.first().dropdownLabel)
        assertFalse(list.first().dropdownLabel.contains("Guardian", ignoreCase = true))
        assertTrue(list.any { it.id == "jiban_bima" })
        assertTrue(list.any { it.id == "metlife" })
        assertTrue(list.any { it.id == "shanta_life" })

        assertEquals("10293847", com.example.domain.policy.IdraInsuranceCatalog.normalizePolicyNumber(" ১০২৯৩৮৪৭ "))
        assertEquals("15/08/1990", com.example.domain.policy.IdraInsuranceCatalog.formatDobForPortalDdMmYyyy("1990-08-15"))
        assertTrue(com.example.domain.policy.IdraInsuranceCatalog.isValidNonFutureDob("1990-08-15"))
        assertFalse(com.example.domain.policy.IdraInsuranceCatalog.isValidNonFutureDob("2099-01-01"))

        val merged = com.example.domain.policy.IdraInsuranceCatalog.mergeWithLivePortalOptions(
            listOf(
                "" to "-- Select Company --",
                "14" to "Guardian Life Insurance Limited",
                "99" to "Test Future Life PLC"
            )
        )
        assertEquals("14", merged.first().portalOptionValue)
        assertEquals("গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড", merged.first().dropdownLabel)
        assertTrue(merged.any { it.nameEn == "Test Future Life PLC" })
    }

    @Test
    fun dobInputHelper_autoInsertsSlashesAndParsesBengaliAndEnglishDates() {
        var typed = ""
        for (ch in listOf('১', '৬')) {
            typed = com.example.domain.policy.DobInputHelper.formatDobTypingInput(typed, typed + ch)
        }
        assertEquals("১৬/", typed)

        typed = com.example.domain.policy.DobInputHelper.formatDobTypingInput(typed, typed + "১০")
        assertEquals("১৬/১০/", typed)

        typed = com.example.domain.policy.DobInputHelper.formatDobTypingInput(typed, typed + "১৯৯৬")
        assertEquals("১৬/১০/১৯৯৬", typed)

        // Direct paste / rapid entry
        assertEquals(
            "১৬/১০/১৯৯৬",
            com.example.domain.policy.DobInputHelper.formatDobTypingInput("", "১৬১০১৯৯৬")
        )
        assertEquals(
            "16/10/1996",
            com.example.domain.policy.DobInputHelper.formatDobTypingInput("", "16101996")
        )

        // Backspace over auto-inserted slash removes preceding digit cleanly
        assertEquals(
            "1",
            com.example.domain.policy.DobInputHelper.formatDobTypingInput("16/", "16")
        )

        // Canonical BDT ISO parsing & validation
        assertEquals(
            "1996-10-16",
            com.example.domain.policy.DobInputHelper.parseDobInputToIso("১৬/১০/১৯৯৬")
        )
        assertEquals(
            "1996-10-16",
            com.example.domain.policy.DobInputHelper.parseDobInputToIso("16/10/1996")
        )
        assertEquals(
            "১৬/১০/১৯৯৬",
            com.example.domain.policy.DobInputHelper.formatIsoToDobInput("1996-10-16", useBengaliDigits = true)
        )

        // Reject invalid/incomplete/future dates
        assertNull(com.example.domain.policy.DobInputHelper.parseDobInputToIso("31/02/1996"))
        assertNull(com.example.domain.policy.DobInputHelper.parseDobInputToIso("16/10"))
        assertNull(com.example.domain.policy.DobInputHelper.parseDobInputToIso("01/01/2099"))
    }

    @Test
    fun bottomNavConfig_locksFixedFirstTwoSlotsEnforcesThreeToFiveRangeAndSanitizes() {
        val defaultResolved = com.example.domain.navigation.BottomNavConfig.resolveOptions(emptyList(), isAdmin = false)
        assertEquals(listOf("home", "add_prospect", "profile"), defaultResolved.map { it.route })
        assertTrue(defaultResolved[0].isFixed)
        assertTrue(defaultResolved[1].isFixed)
        assertFalse(defaultResolved[2].isFixed)

        val sanitizedNonAdmin = com.example.domain.navigation.BottomNavConfig.resolveOptions(
            rawCustomRoutes = listOf("home", "add_prospect", "admin", "invalid", "team", "team", "policy_search", "news", "messages"),
            isAdmin = false
        )
        // Strictly fixed 2 + max 3 valid distinct non-admin routes = 5 items total
        assertEquals(
            listOf("home", "add_prospect", "team", "policy_search", "news"),
            sanitizedNonAdmin.map { it.route }
        )

        val sanitizedAdmin = com.example.domain.navigation.BottomNavConfig.resolveOptions(
            rawCustomRoutes = listOf("admin", "policy_search"),
            isAdmin = true
        )
        assertEquals(
            listOf("home", "add_prospect", "admin", "policy_search"),
            sanitizedAdmin.map { it.route }
        )

        val encoded = com.example.domain.navigation.BottomNavConfig.encodeRoutes(listOf("profile", "policy_search"))
        assertEquals(
            listOf("profile", "policy_search"),
            com.example.domain.navigation.BottomNavConfig.decodeRoutes(encoded)
        )
    }

    @Test
    fun inactiveAccessPolicy_allowsOnlyCalculatorPolicySearchAndProfileBeforeActivation() {
        val allowedWhenInactive = listOf("profile", "calculator", "policy_search")
        val blockedWhenInactive = listOf("home", "add_prospect", "dashboard", "team", "messages", "inventory", "school", "bima_manual", "news", "admin", "profile_settings")

        allowedWhenInactive.forEach { route ->
            assertTrue("Expected $route allowed before activation", com.example.domain.navigation.InactiveAccessPolicy.canNavigate(false, route))
        }
        blockedWhenInactive.forEach { route ->
            assertFalse("Expected $route blocked before activation", com.example.domain.navigation.InactiveAccessPolicy.canNavigate(false, route))
            assertTrue("Expected $route unlocked after activation", com.example.domain.navigation.InactiveAccessPolicy.canNavigate(true, route))
        }
    }

    @Test
    fun userBehaviorCoach_learnsCheckInOutAndActivityBaselinesAndGeneratesPersonalizedAlerts() {
        val zone = BangladeshTime.BD_ZONE
        // Historical 4 days: user usually checks in at 7:00 AM (420m), checks out at 5:00 PM (1020m),
        // adds 10 prospects, 6 followups, 3 plan shows, 2 proposal completes.
        val day1 = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = "2026-12-01", checkInMinuteOfDay = 418, checkOutMinuteOfDay = 1020,
            newProspects = 10, followUps = 6, planShown = 3, proposalComplete = 2
        )
        val day2 = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = "2026-12-02", checkInMinuteOfDay = 420, checkOutMinuteOfDay = 1015,
            newProspects = 10, followUps = 6, planShown = 3, proposalComplete = 2
        )
        val day3 = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = "2026-12-03", checkInMinuteOfDay = 422, checkOutMinuteOfDay = 1025,
            newProspects = 10, followUps = 6, planShown = 3, proposalComplete = 2
        )
        // Yesterday (2026-12-05): shortfall across all 4 activity metrics
        val yesterdayShortfall = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = "2026-12-05", checkInMinuteOfDay = 420, checkOutMinuteOfDay = 1020,
            newProspects = 2, followUps = 1, planShown = 0, proposalComplete = 0
        )

        val profile = com.example.domain.behavior.UserBehaviorCoach.learnProfile(listOf(day1, day2, day3))
        assertEquals(420, profile.typicalCheckInMinute)
        assertEquals(1020, profile.typicalCheckOutMinute)
        assertEquals(10, profile.expectedNewProspects)
        assertEquals(6, profile.expectedFollowUps)
        assertEquals(3, profile.expectedPlanShown)
        assertEquals(2, profile.expectedProposalComplete)

        val records = mapOf(
            day1.dateIso to day1,
            day2.dateIso to day2,
            day3.dateIso to day3,
            yesterdayShortfall.dateIso to yesterdayShortfall
        )

        val todayIso = "2026-12-06"
        val todayDate = java.time.LocalDate.parse(todayIso)

        // 1. At 7:05 AM BDT (only 5m after 7:00 AM, inside 15-min grace) -> no late check-in alert yet
        val at705Ms = java.time.ZonedDateTime.of(todayDate, java.time.LocalTime.of(7, 5), zone).toInstant().toEpochMilli()
        val beforeGrace = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = records,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 425,
            nowEpochMs = at705Ms
        )
        assertTrue(beforeGrace.none { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN })

        // 2. At 7:15 AM BDT (15 mins after 7:00 AM) and not checked in -> missed check-in alert with user name
        val at715Ms = java.time.ZonedDateTime.of(todayDate, java.time.LocalTime.of(7, 15), zone).toInstant().toEpochMilli()
        val lateAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = records,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 435,
            nowEpochMs = at715Ms
        )
        val lateIn = lateAlerts.firstOrNull { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN }
        assertNotNull(lateIn)
        assertTrue(lateIn!!.notification.body.contains("করিম আহমেদ"))
        assertTrue(lateIn.notification.body.contains("দ্রুত কাজ শুরু করুন এবং সফল হন"))

        // 3. Re-evaluating same day with KEY_LATE_CHECKIN already triggered -> does not duplicate
        val deduped = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = records,
            alreadyTriggeredKeysToday = setOf(com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN),
            todayIso = todayIso,
            nowMinuteOfDay = 440,
            nowEpochMs = at715Ms
        )
        assertTrue(deduped.none { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN })

        // 4. After user checks in today -> ONE combined morning coach alert (new prospect + followup + plan show),
        // yesterday summary with popup route (omitting zero metrics), and proposal alert if missing
        val recordsWithCheckIn = records + (todayIso to com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = todayIso, checkInMinuteOfDay = 440, isCurrentlyCheckedIn = true
        ))
        val afterCheckInAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = recordsWithCheckIn,
            alreadyTriggeredKeysToday = setOf(com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN),
            todayIso = todayIso,
            nowMinuteOfDay = 440,
            nowEpochMs = at715Ms
        )
        val keys = afterCheckInAlerts.map { it.alertKey }.toSet()
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_MORNING_COMBINED_COACH in keys)
        assertFalse(com.example.domain.behavior.UserBehaviorCoach.KEY_YESTERDAY_PROSPECT in keys)
        assertFalse(com.example.domain.behavior.UserBehaviorCoach.KEY_YESTERDAY_FOLLOWUP in keys)
        assertFalse(com.example.domain.behavior.UserBehaviorCoach.KEY_YESTERDAY_PLAN_SHOW in keys)
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_YESTERDAY_PROPOSAL in keys)
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_MORNING_YESTERDAY_SUMMARY in keys)

        val combinedCoach = afterCheckInAlerts.first { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_MORNING_COMBINED_COACH }
        assertTrue(combinedCoach.notification.body.contains("নতুন প্রস্পেক্ট"))
        assertTrue(combinedCoach.notification.body.contains("ফলোআপ"))
        assertTrue(combinedCoach.notification.body.contains("প্ল্যান শো"))

        val yesterdaySummary = afterCheckInAlerts.first { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_MORNING_YESTERDAY_SUMMARY }
        assertEquals("yesterday_report", yesterdaySummary.notification.targetRoute)
        assertEquals("2026-12-05", yesterdaySummary.notification.targetId)
        assertFalse(yesterdaySummary.notification.body.contains("প্ল্যান শো"))
        assertFalse(yesterdaySummary.notification.body.contains("প্রপোজাল"))

        val briefReport = com.example.domain.behavior.UserBehaviorCoach.buildYesterdayBriefReport(
            yesterdayShortfall.copy(policySales = 1, trainingMeetings = 0, bookReadingMinutes = 15)
        )
        assertEquals(4, briefReport.items.size)
        assertTrue(briefReport.items.any { it.labelBn == "গতকালের নতুন প্রস্পেক্ট" })
        assertTrue(briefReport.items.any { it.labelBn == "ফলোআপ" })
        assertTrue(briefReport.items.any { it.labelBn == "পলিসি সেল" })
        assertTrue(briefReport.items.any { it.labelBn == "বই পড়া" })
        assertFalse(briefReport.items.any { it.labelBn == "প্ল্যান শো" })
        assertFalse(briefReport.items.any { it.labelBn == "ট্রেনিং বা মিটিং" })

        afterCheckInAlerts.forEach { alert ->
            assertTrue("Expected user name in alert: ${alert.notification.body}", alert.notification.body.contains("করিম আহমেদ"))
        }

        // 5. At 5:20 PM (still checked in past 5:00 PM typical check-out + 15m) -> 30-min check-out repeat reminder
        val lateOutAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = recordsWithCheckIn,
            alreadyTriggeredKeysToday = keys + com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN,
            todayIso = todayIso,
            nowMinuteOfDay = 1040,
            nowEpochMs = at715Ms
        )
        val lateOut = lateOutAlerts.firstOrNull {
            it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKOUT ||
                it.alertKey.startsWith(com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKOUT_REPEAT_PREFIX)
        }
        assertNotNull(lateOut)
        assertTrue(lateOut!!.notification.body.contains("করিম আহমেদ"))

        // 5b. After 11:00 PM BDT (23:00 -> minute 1380, 23:15 -> 1395), urgent 15-min cadence triggers before midnight
        val at1100Pm = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = recordsWithCheckIn,
            alreadyTriggeredKeysToday = keys + com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN + lateOut.alertKey,
            todayIso = todayIso,
            nowMinuteOfDay = 1380,
            nowEpochMs = at715Ms
        )
        assertTrue(at1100Pm.any { it.alertKey == "${com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKOUT_URGENT_PREFIX}1380" })

        val at1115Pm = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = recordsWithCheckIn,
            alreadyTriggeredKeysToday = keys + com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN +
                "${com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKOUT_URGENT_PREFIX}1380",
            todayIso = todayIso,
            nowMinuteOfDay = 1395,
            nowEpochMs = at715Ms
        )
        assertTrue(at1115Pm.any { it.alertKey == "${com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKOUT_URGENT_PREFIX}1395" })

        // 6. When user checks out -> end-of-day coaching summary includes user name
        val recordsCheckedOut = records + (todayIso to com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = todayIso, checkInMinuteOfDay = 440, checkOutMinuteOfDay = 1045, isCurrentlyCheckedIn = false,
            newProspects = 5
        ))
        val checkoutAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_karim",
            userName = "করিম আহমেদ",
            recordsByDate = recordsCheckedOut,
            alreadyTriggeredKeysToday = keys + com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKIN + com.example.domain.behavior.UserBehaviorCoach.KEY_LATE_CHECKOUT,
            todayIso = todayIso,
            nowMinuteOfDay = 1045,
            nowEpochMs = at715Ms
        )
        val summaryAlert = checkoutAlerts.firstOrNull { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKOUT_SUMMARY }
        assertNotNull(summaryAlert)
        assertTrue(summaryAlert!!.notification.body.contains("করিম আহমেদ"))
    }

    @Test
    fun challengeEngine_standard90DefaultsStartTomorrowCountOwnAndTeamWithoutDoubleCounting() {
        val today = LocalDate.of(2026, 12, 10)
        assertEquals("2026-12-11", com.example.domain.challenge.ChallengeEngine.defaultStartDateIso(today))

        val std = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = com.example.domain.challenge.ChallengeEngine.defaultStartDateIso(today),
            createdByUid = "u_leader",
            createdByName = "লিডার",
            assignedByLeader = false
        )
        assertEquals(90, std.durationDays)
        assertEquals(900, std.phase1Prospects)
        assertEquals(600, std.phase2Prospects)
        assertEquals(300, std.phase3Prospects)
        assertEquals(1800, std.totalProspects)
        assertEquals(90, std.phase1PlanShow)
        assertEquals(120, std.phase2PlanShow)
        assertEquals(150, std.phase3PlanShow)
        assertEquals(360, std.totalPlanShow)
        assertEquals(30, std.phase1Proposal)
        assertEquals(60, std.phase2Proposal)
        assertEquals(90, std.phase3Proposal)
        assertEquals(180, std.totalProposal)
        assertEquals(10, std.phase1Customer)
        assertEquals(20, std.phase2Customer)
        assertEquals(30, std.phase3Customer)
        assertEquals(60, std.totalCustomer)
        assertEquals(3, std.phase1TeamMember)
        assertEquals(5, std.phase2TeamMember)
        assertEquals(7, std.phase3TeamMember)
        assertEquals(15, std.totalTeamMember)

        val leaderUid = "u_leader"
        val memberUid = "u_member"
        val downlines = listOf(
            com.example.data.model.UserProfile(
                uid = memberUid,
                name = "সাদিক",
                phone = "01711111111",
                uplineUid = leaderUid,
                ancestorUids = listOf(leaderUid),
                joiningDateBdt = "2026-12-11"
            )
        )
        val prospects = listOf(
            Prospect(
                id = "p_own_1",
                ownerUid = leaderUid,
                status = "CUSTOMER",
                createdDateBdt = "2026-12-11",
                convertedDateBdt = "2026-12-11",
                planShownCount = 1,
                proposalCompletedCount = 1
            ),
            Prospect(
                id = "p_team_1",
                ownerUid = memberUid,
                ancestorUids = listOf(leaderUid),
                status = "TEAM_MEMBER",
                normalizedPhones = listOf("01711111111"), // Same phone as joined downline -> must not double count Team Member
                createdDateBdt = "2026-12-12",
                convertedDateBdt = "2026-12-12",
                planShownCount = 1,
                proposalCompletedCount = 0
            ),
            Prospect(
                id = "p_team_2",
                ownerUid = memberUid,
                ancestorUids = listOf(leaderUid),
                status = "TEAM_MEMBER",
                normalizedPhones = listOf("01822222222"), // Distinct phone -> adds 1 Team Member + 1 Customer
                createdDateBdt = "2027-01-15", // Phase 2
                convertedDateBdt = "2027-01-15",
                planShownCount = 0,
                proposalCompletedCount = 0
            )
        )
        val logs = listOf(
            com.example.data.model.ActivityLog(id = "l1", actorUid = leaderUid, prospectOwnerUid = leaderUid, prospectId = "p_own_1", type = "PLAN_SHOWN", dateBdt = "2026-12-11"),
            com.example.data.model.ActivityLog(id = "l2", actorUid = memberUid, prospectOwnerUid = memberUid, ancestorUids = listOf(leaderUid), prospectId = "p_team_1", type = "PLAN_SHOWN", dateBdt = "2026-12-12")
        )

        val evalDay = LocalDate.of(2026, 12, 12)
        val snapshot = com.example.domain.challenge.ChallengeEngine.evaluate(
            config = std,
            targetUid = leaderUid,
            allProspects = prospects,
            allActivityLogs = logs,
            allDownlines = downlines,
            todayDate = evalDay
        )
        assertNotNull(snapshot)
        assertEquals(com.example.domain.challenge.ChallengeLifecycleState.RUNNING, snapshot!!.lifecycleState)
        assertEquals(2, snapshot.currentDayNumber)
        assertEquals("2027-03-10", snapshot.endDateBdt)

        assertEquals(30, snapshot.phases[0].dailyProspectTarget)
        assertEquals(20, snapshot.phases[1].dailyProspectTarget)
        assertEquals(10, snapshot.phases[2].dailyProspectTarget)
        assertEquals(3, snapshot.phases[0].dailyPlanShowTarget)
        assertEquals(4, snapshot.phases[1].dailyPlanShowTarget)
        assertEquals(5, snapshot.phases[2].dailyPlanShowTarget)
        assertEquals(1, snapshot.phases[0].dailyProposalTarget)
        assertEquals(2, snapshot.phases[1].dailyProposalTarget)
        assertEquals(3, snapshot.phases[2].dailyProposalTarget)

        // Totals combine own + downline counts cleanly
        assertEquals(3, snapshot.totalAchieved.prospects)
        assertEquals(1, snapshot.totalAchieved.ownProspects)
        assertEquals(2, snapshot.totalAchieved.teamProspects)
        assertEquals(2, snapshot.totalAchieved.planShows)
        assertEquals(1, snapshot.totalAchieved.proposals)
        assertEquals(3, snapshot.totalAchieved.customers)
        assertEquals(2, snapshot.totalAchieved.teamMembers) // 1 joined downline (deduped with p_team_1) + 1 p_team_2

        // Day ordinals and active challenge headline/badge verification
        assertEquals("১ম", com.example.domain.challenge.ChallengeEngine.formatDayOrdinalBn(1))
        assertEquals("২য়", com.example.domain.challenge.ChallengeEngine.formatDayOrdinalBn(2))
        assertEquals("৩য়", com.example.domain.challenge.ChallengeEngine.formatDayOrdinalBn(3))
        assertEquals("৪র্থ", com.example.domain.challenge.ChallengeEngine.formatDayOrdinalBn(4))
        assertEquals("১৫তম", com.example.domain.challenge.ChallengeEngine.formatDayOrdinalBn(15))
        assertEquals("৯০তম", com.example.domain.challenge.ChallengeEngine.formatDayOrdinalBn(90))
        assertEquals("আজ চ্যালেঞ্জের ২য় দিন", com.example.domain.challenge.ChallengeEngine.currentDayHeadlineBn(snapshot))
        assertEquals("২য় দিন", com.example.domain.challenge.ChallengeEngine.currentDayShortBadgeBn(std, evalDay))
    }

    @Test
    fun challengeGraphAndPastReports_excludeToday_clampPartialMonth_andFilterCompletedMonthsOnly() {
        val leaderUid = "u_leader"
        val startIso = "2026-11-01"
        val std = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = startIso,
            createdByUid = leaderUid,
            createdByName = "লিডার"
        )
        // Evaluate on 2026-12-03 (Day 33 running: Month 1 Nov 1..30 is COMPLETED; Month 2 Dec 1..30 is RUNNING)
        val evalDay = LocalDate.of(2026, 12, 3)
        val prospects = listOf(
            Prospect(id = "p1", ownerUid = leaderUid, status = "PROSPECT", createdDateBdt = "2026-11-01"),
            Prospect(id = "p2", ownerUid = leaderUid, status = "CUSTOMER", createdDateBdt = "2026-12-02", convertedDateBdt = "2026-12-02"),
            // Today's prospect (2026-12-03) MUST NOT appear in past-day reports or graphs
            Prospect(id = "p_today", ownerUid = leaderUid, status = "PROSPECT", createdDateBdt = "2026-12-03")
        )
        val snapshot = com.example.domain.challenge.ChallengeEngine.evaluate(
            config = std,
            targetUid = leaderUid,
            allProspects = prospects,
            allActivityLogs = emptyList(),
            allDownlines = emptyList(),
            todayDate = evalDay
        )!!
        val pastDays = com.example.domain.challenge.ChallengeEngine.buildPastDays(
            snapshot = snapshot,
            targetUid = leaderUid,
            allProspects = prospects,
            allActivityLogs = emptyList(),
            allDownlines = emptyList(),
            todayDate = evalDay
        )
        // Nov 1 through Dec 2 = 32 elapsed past days (today Dec 3 excluded!)
        assertEquals(32, pastDays.size)
        assertEquals("2026-11-01", pastDays.first().dateBdt)
        assertEquals("2026-12-02", pastDays.last().dateBdt)
        assertEquals(1, pastDays.first().achieved.prospects)
        assertEquals(1, pastDays.last().achieved.prospects)

        val oneDayGraph = com.example.domain.challenge.ChallengeEngine.buildGraphReport(
            snapshot, pastDays, com.example.domain.challenge.ChallengeGraphRange.ONE_DAY,
            leaderUid, prospects, emptyList(), emptyList()
        )
        assertEquals(1, oneDayGraph.days.size)
        assertEquals("2026-12-02", oneDayGraph.days.first().dateBdt)
        assertEquals(1, oneDayGraph.totalAchieved.prospects)

        val sevenDayGraph = com.example.domain.challenge.ChallengeEngine.buildGraphReport(
            snapshot, pastDays, com.example.domain.challenge.ChallengeGraphRange.SEVEN_DAYS,
            leaderUid, prospects, emptyList(), emptyList()
        )
        assertEquals(7, sevenDayGraph.days.size)

        val oneMonthGraph = com.example.domain.challenge.ChallengeEngine.buildGraphReport(
            snapshot, pastDays, com.example.domain.challenge.ChallengeGraphRange.ONE_MONTH,
            leaderUid, prospects, emptyList(), emptyList()
        )
        assertEquals(30, oneMonthGraph.days.size)
        assertFalse(oneMonthGraph.isPartialMonth)

        val allTotalGraph = com.example.domain.challenge.ChallengeEngine.buildGraphReport(
            snapshot, pastDays, com.example.domain.challenge.ChallengeGraphRange.ALL_TOTAL,
            leaderUid, prospects, emptyList(), emptyList()
        )
        assertEquals(32, allTotalGraph.days.size)
        // Only p1 and p2 counted (p_today strictly excluded!)
        assertEquals(2, allTotalGraph.totalAchieved.prospects)
        // Only Month 1 (Nov 1..30) is completed! Month 2 & 3 are NOT completed yet
        assertEquals(1, allTotalGraph.completedMonths.size)
        assertEquals(1, allTotalGraph.completedMonths.first().phaseIndex)

        // Check partial month when only 10 past days exist
        val earlyEvalDay = LocalDate.of(2026, 11, 11) // Day 11 today -> 10 past days
        val earlySnap = com.example.domain.challenge.ChallengeEngine.evaluate(
            std, leaderUid, prospects, emptyList(), emptyList(), earlyEvalDay
        )!!
        val earlyPast = com.example.domain.challenge.ChallengeEngine.buildPastDays(
            earlySnap, leaderUid, prospects, emptyList(), emptyList(), earlyEvalDay
        )
        assertEquals(10, earlyPast.size)
        val partialMonth = com.example.domain.challenge.ChallengeEngine.buildGraphReport(
            earlySnap, earlyPast, com.example.domain.challenge.ChallengeGraphRange.ONE_MONTH,
            leaderUid, prospects, emptyList(), emptyList()
        )
        assertEquals(10, partialMonth.days.size)
        assertTrue(partialMonth.isPartialMonth)
        assertEquals(0, partialMonth.completedMonths.size)
    }

    @Test
    fun bengaliReceiptFormatter_formatsWordsDatesAmountsAndModesExactly() {
        assertEquals("বিশ হাজার এক শত চুয়ান্ন টাকা মাত্র", com.example.domain.policy.BengaliReceiptFormatter.amountToBengaliWords("20,154.00"))
        assertEquals("পাঁচ হাজার আট শত একানব্বই টাকা মাত্র", com.example.domain.policy.BengaliReceiptFormatter.amountToBengaliWords("5,891.00"))
        assertEquals("১৫-১১-২০২৬", com.example.domain.policy.BengaliReceiptFormatter.formatDateDdMmYyyyBn("2026-11-15"))
        assertEquals("১৮৪,০০০.০০", com.example.domain.policy.BengaliReceiptFormatter.formatAmountBn("184000"))
        assertEquals("বাৎসরিক", com.example.domain.policy.BengaliReceiptFormatter.formatModeBn("Yly"))
        assertEquals("ষান্মাসিক", com.example.domain.policy.BengaliReceiptFormatter.formatModeBn("Hly"))
    }

    @Test
    fun userBehaviorCoach_gatesInactiveUsers_escalatesHourlyInBdt_detectsForgotCheckout_andCoachesDiaryAndChallenge() {
        val zone = BangladeshTime.BD_ZONE
        val todayIso = "2026-12-08"
        val todayDate = LocalDate.parse(todayIso)

        val autoClosedDay1 = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = "2026-12-05", checkInMinuteOfDay = 540, wasAutoClosedAt9Pm = true
        )
        val autoClosedDay2 = com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = "2026-12-07", checkInMinuteOfDay = 545, newProspects = 2, wasAutoClosedAt9Pm = true
        )
        val records = mapOf(
            autoClosedDay1.dateIso to autoClosedDay1,
            autoClosedDay2.dateIso to autoClosedDay2
        )

        // 1. Inactive user MUST receive zero alerts at all hours
        val at1215Ms = java.time.ZonedDateTime.of(todayDate, java.time.LocalTime.of(12, 15), zone).toInstant().toEpochMilli()
        val inactiveAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_inact",
            userName = "হাসান",
            recordsByDate = records,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 735,
            nowEpochMs = at1215Ms,
            isActive = false
        )
        assertTrue(inactiveAlerts.isEmpty())

        // 2. Active user NOT checked in at 12:15 PM BDT triggers 9AM, 10AM, 11AM + 12PM Leader Escalation
        val escalationAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_act",
            userName = "নাবিল হাসান",
            recordsByDate = records,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 735,
            nowEpochMs = at1215Ms,
            isActive = true
        )
        val escKeys = escalationAlerts.map { it.alertKey }.toSet()
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKIN_ESC_0900 in escKeys)
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKIN_ESC_1000 in escKeys)
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKIN_ESC_1100 in escKeys)
        val leaderEsc = escalationAlerts.firstOrNull {
            it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_CHECKIN_ESC_1200_LEADER
        }
        assertNotNull(leaderEsc)
        assertTrue(leaderEsc!!.isForLeader)
        assertTrue(leaderEsc.notification.body.contains("নাবিল হাসান"))

        // 3. Upon Check-In at 08:30 AM BDT -> morning yesterday summary + repeated forgot-checkout alert
        val checkIn0830Ms = java.time.ZonedDateTime.of(todayDate, java.time.LocalTime.of(8, 30), zone).toInstant().toEpochMilli()
        val checkedInRecords = records + (todayIso to com.example.domain.behavior.DailyBehaviorRecord(
            dateIso = todayIso,
            checkInMinuteOfDay = 510,
            isCurrentlyCheckedIn = true
        ))
        val morningAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_act",
            userName = "নাবিল হাসান",
            recordsByDate = checkedInRecords,
            alreadyTriggeredKeysToday = emptySet(),
            todayIso = todayIso,
            nowMinuteOfDay = 515, // 5 mins after 8:30 AM check-in
            nowEpochMs = checkIn0830Ms,
            isActive = true,
            challengeActiveToday = true,
            challengeActiveYesterday = true
        )
        val morningKeys = morningAlerts.map { it.alertKey }.toSet()
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_MORNING_YESTERDAY_SUMMARY in morningKeys)
        val forgotAlert = morningAlerts.first { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_REPEATED_FORGOT_CHECKOUT }
        assertEquals(com.example.domain.behavior.UserBehaviorCoach.MSG_REPEATED_FORGOT_CHECKOUT, forgotAlert.notification.body)

        // 4. Late in day (>= 22:00 BDT) with missed yesterday diary + behind-pace challenge intelligence
        val intel = com.example.domain.challenge.ChallengeIntelligenceReport(
            adherenceRatePct = 40.0,
            elapsedDays = 4,
            remainingDays = 86,
            missedDaysCount = 3,
            onTrackDaysCount = 1,
            isBehindPace = true,
            isRepeatedToggling = true,
            toggleCountRecent = 4,
            extraProspectsPerDay = 25,
            extraPlanShowsPerDay = 4,
            extraProposalsPerDay = 2,
            statusSummaryBn = "টার্গেট থেকে পিছিয়ে",
            suggestionsBn = listOf("কাজ বাড়ান"),
            motivationBn = "পরিশ্রম করুন",
            shouldReportToLeader = true,
            leaderReportMessageBn = "নাবিল হাসান-এর চ্যালেঞ্জ রিপোর্ট"
        )
        val nightMs = java.time.ZonedDateTime.of(todayDate, java.time.LocalTime.of(22, 0), zone).toInstant().toEpochMilli()
        val lateDayAlerts = com.example.domain.behavior.UserBehaviorCoach.evaluateNotifications(
            uid = "u_act",
            userName = "নাবিল হাসান",
            recordsByDate = checkedInRecords,
            alreadyTriggeredKeysToday = morningKeys,
            todayIso = todayIso,
            nowMinuteOfDay = 1320,
            nowEpochMs = nightMs,
            isActive = true,
            challengeActiveToday = true,
            challengeActiveYesterday = true,
            challengeIntelligence = intel
        )
        val lateKeys = lateDayAlerts.map { it.alertKey }.toSet()
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_YESTERDAY_DIARY_REMINDER in lateKeys)
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_CHALLENGE_MOTIVATION in lateKeys)
        assertTrue(com.example.domain.behavior.UserBehaviorCoach.KEY_CHALLENGE_LEADER_REPORT in lateKeys)
        val diaryNotif = lateDayAlerts.first { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_YESTERDAY_DIARY_REMINDER }
        assertEquals(com.example.domain.behavior.UserBehaviorCoach.MSG_YESTERDAY_DIARY_REMINDER, diaryNotif.notification.body)
        val leaderChallengeReport = lateDayAlerts.first { it.alertKey == com.example.domain.behavior.UserBehaviorCoach.KEY_CHALLENGE_LEADER_REPORT }
        assertTrue(leaderChallengeReport.isForLeader)
    }

    @Test
    fun challengeEngine_carriesOverMissedPastTargets_computesOverallPct_andAwardsTrophyStrictlyOver85Percent() {
        val uid = "u_chal"
        val evalDay = LocalDate.of(2026, 12, 10)
        val startIso = "2026-12-08" // Day 1: Dec 8, Day 2: Dec 9 (past), Day 3: Dec 10 (today)
        val std = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = startIso,
            createdByUid = uid,
            createdByName = "সায়েম"
        )
        val snapshot = com.example.domain.challenge.ChallengeEngine.evaluate(
            config = std,
            targetUid = uid,
            allProspects = emptyList(),
            allActivityLogs = emptyList(),
            allDownlines = emptyList(),
            todayDate = evalDay
        )!!
        // Past 2 days missed (30+30=60 prospects, 3+3=6 planShows, 1+1=2 proposals) carry over into Day 3!
        val daily = snapshot.dailySnapshot!!
        assertTrue(daily.hasCarryover)
        assertEquals(60, daily.carryoverProspects)
        assertEquals(90, daily.prospectsTarget) // 30 base + 60 carryover
        assertEquals(6, daily.carryoverPlanShows)
        assertEquals(9, daily.planShowTarget) // 3 base + 6 carryover
        assertEquals(2, daily.carryoverProposals)
        assertEquals(3, daily.proposalTarget) // 1 base + 2 carryover

        // Historical past days remain unmutated at original 30/day base target
        val pastDays = com.example.domain.challenge.ChallengeEngine.buildPastDays(
            snapshot, uid, emptyList(), emptyList(), emptyList(), evalDay
        )
        assertEquals(2, pastDays.size)
        assertEquals(30, pastDays[0].dailyProspectTarget)
        assertEquals(30, pastDays[1].dailyProspectTarget)

        // Trophy Rule: strictly > 85.0% wins lifetime Golden Trophy; 85.0% exact does NOT
        val custom10 = com.example.data.model.ChallengeConfig(
            isActive = true,
            mode = com.example.domain.challenge.ChallengeEngine.MODE_CUSTOM,
            startDateBdt = "2026-11-01",
            durationDays = 10,
            startedAtBdt = "run_1",
            phase1Prospects = 100, phase2Prospects = 0, phase3Prospects = 0,
            phase1PlanShow = 0, phase2PlanShow = 0, phase3PlanShow = 0,
            phase1Proposal = 0, phase2Proposal = 0, phase3Proposal = 0,
            phase1Customer = 0, phase2Customer = 0, phase3Customer = 0,
            phase1TeamMember = 0, phase2TeamMember = 0, phase3TeamMember = 0
        )
        val prospects85 = (1..85).map { idx ->
            Prospect(id = "p_$idx", ownerUid = uid, createdDateBdt = "2026-11-02")
        }
        val snap85 = com.example.domain.challenge.ChallengeEngine.evaluate(
            config = custom10,
            targetUid = uid,
            allProspects = prospects85,
            allActivityLogs = emptyList(),
            allDownlines = emptyList(),
            todayDate = LocalDate.of(2026, 11, 12)
        )!!
        assertEquals(85.0, snap85.overallProgressPct, 0.01)
        assertEquals(15.0, snap85.remainingProgressPct, 0.01)
        val statsAt85 = com.example.domain.challenge.ChallengeEngine.recordChallengeEndedStats(
            existing = com.example.data.model.ChallengeStats(),
            config = custom10,
            snapshot = snap85,
            wasStoppedEarly = false,
            dateIso = "2026-11-12"
        )
        assertFalse(statsAt85.trophyEarned)
        assertEquals(0, statsAt85.qualifyingChallengesCount)

        // With 86 prospects (> 85%) -> awards trophy permanently even if a later challenge finishes at 20%
        val customRun2 = custom10.copy(startedAtBdt = "run_2")
        val prospects86 = prospects85 + Prospect(id = "p_86", ownerUid = uid, createdDateBdt = "2026-11-03")
        val snap86 = com.example.domain.challenge.ChallengeEngine.evaluate(
            config = customRun2,
            targetUid = uid,
            allProspects = prospects86,
            allActivityLogs = emptyList(),
            allDownlines = emptyList(),
            todayDate = LocalDate.of(2026, 11, 12)
        )!!
        assertEquals(86.0, snap86.overallProgressPct, 0.01)
        val statsAt86 = com.example.domain.challenge.ChallengeEngine.recordChallengeEndedStats(
            existing = statsAt85,
            config = customRun2,
            snapshot = snap86,
            wasStoppedEarly = false,
            dateIso = "2026-11-12"
        )
        assertTrue(statsAt86.trophyEarned)
        assertEquals(86.0, statsAt86.bestProgressPct, 0.01)
        assertEquals(1, statsAt86.qualifyingChallengesCount)

        // Subsequent poor stopped challenge keeps trophyEarned == true and bestProgressPct == 86.0
        val customRun3 = custom10.copy(startedAtBdt = "run_3")
        val statsAfterPoorRun = com.example.domain.challenge.ChallengeEngine.recordChallengeEndedStats(
            existing = statsAt86,
            config = customRun3,
            snapshot = snapshot,
            wasStoppedEarly = true,
            dateIso = "2026-12-10"
        )
        assertTrue(statsAfterPoorRun.trophyEarned)
        assertEquals(86.0, statsAfterPoorRun.bestProgressPct, 0.01)

        // Repeated start-stop toggling triggers behavior warning + leader reporting
        val toggledStats = statsAfterPoorRun.copy(
            startStopHistory = listOf(
                "START|2026-12-01|SELF",
                "STOP|2026-12-03|2%",
                "START|2026-12-05|SELF"
            )
        )
        val intel = com.example.domain.challenge.ChallengeEngine.analyzeBehavior(
            userName = "সায়েম",
            snapshot = snapshot,
            pastDays = pastDays,
            stats = toggledStats,
            todayDate = evalDay
        )
        assertTrue(intel.isRepeatedToggling)
        assertTrue(intel.shouldReportToLeader)
        assertTrue(intel.isBehindPace)
        assertTrue(intel.suggestionsBn.isNotEmpty())
    }

    @Test
    fun rssNewsService_deduplicatesCrossOutletEvents_andEnforcesGuardianMostInsuranceMediumBankFewer() {
        val now = 1_800_000_000_000L
        val oneMonthCutoff = now - 30L * 24 * 60 * 60 * 1000L

        val articles = mutableListOf<com.example.data.remote.NewsArticle>()
        // Duplicate news event across 2 different Bengali newspapers -> must collapse to 1
        articles += com.example.data.remote.NewsArticle(
            title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্স বার্ষিক সম্মেলন ২০২৬ ঢাকায় অনুষ্ঠিত",
            link = "https://outlet-a.example.com/g0",
            sourceName = "প্রথম আলো",
            publishedAt = "আজ",
            summary = "বিস্তারিত",
            isGuardianRelated = true,
            publishedEpochMs = now,
            priorityRank = 0
        )
        articles += com.example.data.remote.NewsArticle(
            title = "ঢাকায় গার্ডিয়ান লাইফ ইন্স্যুরেন্সের বার্ষিক সম্মেলন ২০২৬ অনুষ্ঠিত",
            link = "https://outlet-b.example.com/g0-dup",
            sourceName = "কালের কণ্ঠ",
            publishedAt = "আজ",
            summary = "বিস্তারিত",
            isGuardianRelated = true,
            publishedEpochMs = now - 1000L,
            priorityRank = 0
        )
        val guardianTitles = listOf(
            "গার্ডিয়ান লাইফ চট্টগ্রামে ডিজিটাল গ্রাহক কর্নার চালু",
            "গার্ডিয়ান লাইফের সিলেট শাখায় দ্রুত দাবি নিষ্পত্তি সপ্তাহ",
            "গার্ডিয়ান লাইফ ও বেসরকারি হাসপাতালের মধ্যে স্বাস্থ্য চুক্তি স্বাক্ষর",
            "গার্ডিয়ান লাইফের নতুন মোবাইল অ্যাপ আপডেট প্রকাশিত",
            "গার্ডিয়ান লাইফ খুলনায় কর্মী দক্ষতা উন্নয়ন প্রশিক্ষণ সমাপ্ত",
            "গার্ডিয়ান লাইফের বার্ষিক সাধারণ সভায় লভ্যাংশ ঘোষণা",
            "গার্ডিয়ান লাইফ রাজশাহীতে বিশেষ প্রবীণ সুরক্ষা মেলা",
            "গার্ডিয়ান লাইফের অনলাইন প্রিমিয়াম পেমেন্টে ক্যাশব্যাক অফার",
            "গার্ডিয়ান লাইফ বরিশাল আঞ্চলিক কার্যালয় সম্প্রসারণ",
            "গার্ডিয়ান লাইফের শীর্ষ এজেন্টদের নিয়ে ময়মনসিংহে পুরস্কার বিতরণ",
            "গার্ডিয়ান লাইফ কুমিল্লায় নিরাপদ ভবিষ্যৎ সঞ্চয় সেমিনার",
            "গার্ডিয়ান লাইফের নারী উদ্যোক্তা সহায়তা তহবিল চালু",
            "গার্ডিয়ান লাইফ বগুড়ায় শিক্ষা বীমা পরিকল্পনা উপস্থাপন",
            "গার্ডিয়ান লাইফের ২৪ ঘণ্টা হেল্পলাইন কেন্দ্র আধুনিকায়ন",
            "গার্ডিয়ান লাইফ নারায়ণগঞ্জে কর্পোরেট গ্রুপ কভারেজ প্রদান"
        )
        val insuranceTitles = listOf(
            "জীবন বীমা খাতে প্রযুক্তিগত প্রবৃদ্ধি নিয়ে সেমিনার অনুষ্ঠিত",
            "স্বাস্থ্য ইন্সুরেন্স দাবি পরিশোধে সময়সীমা নির্ধারণ",
            "দেশে ক্ষুদ্র বীমা প্রসারে যৌথ উদ্যোগ ঘোষণা",
            "বীমা কোম্পানির সচ্ছলতা সূচক উন্নয়নে তদারকি বৃদ্ধি",
            "গ্রামীণ জনগোষ্ঠীর জন্য সাশ্রয়ী মেয়াদী পলিসি চালুর প্রস্তাব",
            "বন্ড ও সরকারি সিকিউরিটিজে বীমা তহবিল বিনিয়োগ বৃদ্ধি",
            "নতুন এজেন্ট নিবন্ধন পরীক্ষা অনলাইনে নেওয়ার সিদ্ধান্ত",
            "প্রাকৃতিক দুর্যোগ ঝুঁকি মোকাবেলায় শস্য ইন্সুরেন্স পাইলট প্রকল্প",
            "প্রবাসী কর্মীদের পরিবার সুরক্ষা কভারেজ সম্প্রসারণ আলোচনা",
            "ডিজিটাল কেওয়াইসি যাচাইয়ে গ্রাহক ভোগান্তি কমেছে",
            "সামগ্রিক বীমা পেনিট্রেশন বাড়াতে সচেতনতা মাস ঘোষণা",
            "অগ্নি ও নৌ পরিবহন ইন্সুরেন্স ট্যারিফ কাঠামো হালনাগাদ",
            "গ্রাহক অভিযোগ নিষ্পত্তি পোর্টালের সেবা সহজীকরণ",
            "চিকিৎসা ব্যয় কমাতে সমন্বিত হেলথ প্যাকেজ অনুমোদন",
            "বীমা পেশাজীবীদের আন্তর্জাতিক সার্টিফিকেশন প্রশিক্ষণ শুরু"
        )
        val bankTitles = listOf(
            "বৈদেশিক মুদ্রার রিজার্ভ পরিস্থিতির উন্নতি হয়েছে",
            "কেন্দ্রীয় ব্যাংকের নতুন মুদ্রানীতিতে নীতি সুদহার অপরিবর্তিত",
            "বেসরকারি ব্যাংকগুলোতে আমানত প্রবাহে ইতিবাচক ধারা",
            "রেমিট্যান্স প্রেরণে ডিজিটাল ওয়ালেট সুবিধা সম্প্রসারিত",
            "ক্ষুদ্র ও মাঝারি শিল্পে সহজ শর্তে ঋণ বিতরণ বেড়েছে",
            "বাংলা ব্যাংক ও বাণিজ্যিক ঋণপত্র নিষ্পত্তি প্রক্রিয়া দ্রুততর করা হয়েছে",
            "কার্ড ও এটিএম নিরাপত্তায় দ্বি-স্তর যাচাই বাধ্যতামূলক",
            "সরকারি ট্রেজারি বিলে বিনিয়োগের চাহিদা ঊর্ধ্বমুখী",
            "সবুজ অর্থায়ন তহবিল থেকে পরিবেশবান্ধব প্রকল্পে অর্থায়ন",
            "কৃষি খাতে মৌসুমি ঋণ লক্ষ্যমাত্রা শতভাগ অর্জিত",
            "আন্তঃব্যাংক তাৎক্ষণিক লেনদেনের সীমা বাড়ানো হয়েছে",
            "তারল্য ব্যবস্থাপনায় রেপো নিলাম কাঠামো সংস্কার",
            "রপ্তানিমুখী শিল্পের জন্য স্বল্প সুদে ওয়ার্কিং ক্যাপিটাল",
            "মোবাইল ব্যাংকিং চ্যানেল দিয়ে ইউটিলিটি বিল সংগ্রহ বেড়েছে",
            "পুঁজিবাজার ও মানি মার্কেট সমন্বয় নিয়ে অর্থনৈতিক বৈঠক"
        )
        guardianTitles.forEachIndexed { idx, title ->
            articles += com.example.data.remote.NewsArticle(
                title = title,
                link = "https://example.com/guardian-${idx + 1}",
                sourceName = "যুগান্তর",
                publishedAt = "১ দিন",
                summary = "বাংলা সংবাদ",
                isGuardianRelated = true,
                publishedEpochMs = now - (idx + 1) * 10_000L,
                priorityRank = 0
            )
        }
        insuranceTitles.forEachIndexed { idx, title ->
            articles += com.example.data.remote.NewsArticle(
                title = title,
                link = "https://example.com/ins-${idx + 1}",
                sourceName = "বণিক বার্তা",
                publishedAt = "২ দিন",
                summary = "বীমা সংবাদ",
                isGuardianRelated = false,
                publishedEpochMs = now - (idx + 1) * 20_000L,
                priorityRank = 1
            )
        }
        bankTitles.forEachIndexed { idx, title ->
            articles += com.example.data.remote.NewsArticle(
                title = title,
                link = "https://example.com/bank-${idx + 1}",
                sourceName = "সমকাল",
                publishedAt = "৩ দিন",
                summary = "ব্যাংকিং সংবাদ",
                isGuardianRelated = false,
                publishedEpochMs = now - (idx + 1) * 30_000L,
                priorityRank = 2
            )
        }

        val curated = com.example.data.remote.RssNewsService.sortAndLimitMonthlyOrLatest20(
            articles = articles,
            cutoffMs = oneMonthCutoff
        )
        assertEquals(30, curated.size)
        // Duplicate collapsed (only outlet-a link kept)
        assertEquals(1, curated.count { it.link.contains("g0") })

        val guardianCount = curated.count { com.example.data.remote.RssNewsService.classifyCategory(it) == com.example.data.remote.NewsTopicCategory.GUARDIAN }
        val insuranceCount = curated.count { com.example.data.remote.RssNewsService.classifyCategory(it) == com.example.data.remote.NewsTopicCategory.INSURANCE }
        val bankCount = curated.count { com.example.data.remote.RssNewsService.classifyCategory(it) == com.example.data.remote.NewsTopicCategory.BANK }

        assertTrue("Expected Guardian >= 10, got $guardianCount", guardianCount >= 10)
        assertTrue("Expected Guardian > Insurance > Bank, got G=$guardianCount I=$insuranceCount B=$bankCount",
            guardianCount > insuranceCount && insuranceCount > bankCount && bankCount > 0)
    }

    @Test
    fun focusWidgetEvaluator_handlesChallengeVsDailyMissedCheckInOrangeAndProgressiveEveningRed() {
        val today = LocalDate.of(2026, 12, 8)
        val todayIso = "2026-12-08"
        val zone = BangladeshTime.BD_ZONE

        val challengeSnap = com.example.domain.widget.FocusWidgetSnapshot(
            uid = "u_w1",
            userName = "রিফাত",
            isActiveUser = true,
            snapshotDateIso = todayIso,
            hasRunningChallenge = true,
            challengeDayNumber = 10,
            challengeDurationDays = 90,
            challengeOverallPct = 45.0,
            todayProspectsDone = 4,
            todayProspectsTarget = 20,
            todayPlanShowsDone = 1,
            todayPlanShowsTarget = 3,
            todayProposalsDone = 0,
            todayProposalsTarget = 1,
            isCurrentlyCheckedIn = false,
            hasCheckedInToday = false,
            normalCheckInMinuteBdt = 540 // 9:00 AM BDT
        )

        // 1. At 8:30 AM BDT (before normal check-in) -> NORMAL, shows Challenge progress + Today's work + Check In button
        val morning = ZonedDateTime.of(today, java.time.LocalTime.of(8, 30), zone)
        val morningUi = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(challengeSnap, morning)
        assertEquals(com.example.domain.widget.WidgetThemeMode.NORMAL, morningUi.themeMode)
        assertTrue(morningUi.headlineText.contains("চ্যালেঞ্জ"))
        assertTrue(morningUi.headlineText.contains("৪৫%"))
        assertTrue(morningUi.todayWorkText.contains("আজকের কাজ"))
        assertTrue(morningUi.todayWorkText.contains("প্রস্পেক্ট: ৪/২০"))
        assertEquals("চেক ইন", morningUi.checkButtonText)

        // 2. At 10:00 AM BDT, still not checked in -> ORANGE
        val missedCheckInTime = ZonedDateTime.of(today, java.time.LocalTime.of(10, 0), zone)
        val orangeUi = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(challengeSnap, missedCheckInTime)
        assertEquals(com.example.domain.widget.WidgetThemeMode.MISSED_CHECKIN_ORANGE, orangeUi.themeMode)
        assertEquals(0xFFFB8C00.toInt(), orangeUi.backgroundColorInt)
        assertEquals("চেক ইন", orangeUi.checkButtonText)

        // 3. Once user checks in at 10:05 AM BDT -> returns to NORMAL with "চেক আউট" button
        val checkedInUi = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(
            challengeSnap.copy(isCurrentlyCheckedIn = true, hasCheckedInToday = true),
            missedCheckInTime
        )
        assertEquals(com.example.domain.widget.WidgetThemeMode.NORMAL, checkedInUi.themeMode)
        assertEquals("চেক আউট", checkedInUi.checkButtonText)

        // 4. At 5:59 PM BDT (before 6 PM) with unmet prospects -> NOT Red
        val beforeSixPm = ZonedDateTime.of(today, java.time.LocalTime.of(17, 59), zone)
        val preSixUi = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(
            challengeSnap.copy(isCurrentlyCheckedIn = true, hasCheckedInToday = true, todayProspectsDone = 2),
            beforeSixPm
        )
        assertEquals(com.example.domain.widget.WidgetThemeMode.NORMAL, preSixUi.themeMode)

        // 5. At 6:00 PM BDT with unmet prospects -> Progressive Red (higher remaining = darker crimson)
        val sixPm = ZonedDateTime.of(today, java.time.LocalTime.of(18, 0), zone)
        val mildShortfall = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(
            challengeSnap.copy(isCurrentlyCheckedIn = true, hasCheckedInToday = true, todayProspectsDone = 16, todayProspectsTarget = 20),
            sixPm
        )
        val severeShortfall = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(
            challengeSnap.copy(isCurrentlyCheckedIn = true, hasCheckedInToday = true, todayProspectsDone = 2, todayProspectsTarget = 20),
            sixPm
        )
        assertEquals(com.example.domain.widget.WidgetThemeMode.EVENING_SHORTFALL_RED, mildShortfall.themeMode)
        assertEquals(com.example.domain.widget.WidgetThemeMode.EVENING_SHORTFALL_RED, severeShortfall.themeMode)
        assertTrue(severeShortfall.redIntensityFraction > mildShortfall.redIntensityFraction)
        val severeGreen = (severeShortfall.backgroundColorInt ushr 8) and 0xFF
        val mildGreen = (mildShortfall.backgroundColorInt ushr 8) and 0xFF
        assertTrue(severeGreen < mildGreen)

        // 6. At 7:00 PM BDT when today's prospect target is 100% met (without challenge) -> Normal green met state
        val noChallengeMet = challengeSnap.copy(
            hasRunningChallenge = false,
            todayProspectsDone = 5,
            todayProspectsTarget = 5,
            isCurrentlyCheckedIn = true,
            hasCheckedInToday = true
        )
        val metEveningUi = com.example.domain.widget.FocusWidgetEvaluator.evaluateAppearance(
            noChallengeMet,
            ZonedDateTime.of(today, java.time.LocalTime.of(19, 0), zone)
        )
        assertEquals(com.example.domain.widget.WidgetThemeMode.NORMAL, metEveningUi.themeMode)
        assertTrue(metEveningUi.headlineText.contains("আজকের টার্গেট"))
    }

    @Test
    fun rssNewsService_strictGuardianLifeOnly_blocksUntrusted_andPrioritizesProthomAloAndInsuranceNews24() {
        // Strict Guardian Life detection vs generic The Guardian / Guardian School
        assertTrue(com.example.data.remote.RssNewsService.isGuardianLifeInsurance("গার্ডিয়ান লাইফ ইন্স্যুরেন্স নতুন ডিজিটাল প্ল্যান চালু করেছে"))
        assertTrue(com.example.data.remote.RssNewsService.isGuardianLifeInsurance("Guardian Life Insurance Bangladesh settles record claims"))
        assertFalse(com.example.data.remote.RssNewsService.isGuardianLifeInsurance("দ্য গার্ডিয়ান প্রতিবেদনে বৈশ্বিক অর্থনীতির চিত্র"))
        assertTrue(com.example.data.remote.RssNewsService.isNonLifeGuardianNoise("দ্য গার্ডিয়ান প্রতিবেদনে বৈশ্বিক অর্থনীতির চিত্র"))
        assertTrue(com.example.data.remote.RssNewsService.isNonLifeGuardianNoise("গার্ডিয়ান হাই স্কুলের বার্ষিক ক্রীড়া প্রতিযোগিতা"))

        // Trusted Bangladeshi media validation
        assertTrue(com.example.data.remote.RssNewsService.isTrustedNewsSource("প্রথম আলো", "https://www.prothomalo.com/business/1"))
        assertTrue(com.example.data.remote.RssNewsService.isTrustedNewsSource("ইন্স্যুরেন্স নিউজ ২৪", "https://insurancenews24.com/bn/1"))
        assertTrue(com.example.data.remote.RssNewsService.isTrustedNewsSource("বণিক বার্তা", "https://bonikbarta.net/1"))
        assertFalse(com.example.data.remote.RssNewsService.isTrustedNewsSource("অজানা ব্লগ", "https://myrandomblog.blogspot.com/post"))
        assertFalse(com.example.data.remote.RssNewsService.isTrustedNewsSource("Unknown Portal", "https://unknown-site.xyz/news"))

        // Priority ranking puts Prothom Alo & Insurance News 24 before other outlets inside Guardian category
        val now = 1_800_000_000_000L
        val mixed = listOf(
            com.example.data.remote.NewsArticle(
                title = "দ্য গার্ডিয়ান পত্রিকায় ইউরোপের ফুটবল বিশ্লেষণ",
                link = "https://www.theguardian.com/football/1",
                sourceName = "সমকাল",
                publishedAt = "আজ",
                summary = "খেলাধুলা",
                isGuardianRelated = false,
                publishedEpochMs = now,
                priorityRank = 0
            ),
            com.example.data.remote.NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্স নতুন স্বাস্থ্য বীমা আনলো",
                link = "https://myrandomblog.blogspot.com/guardian",
                sourceName = "অজানা ব্লগ",
                publishedAt = "আজ",
                summary = "ব্লগ",
                isGuardianRelated = true,
                publishedEpochMs = now,
                priorityRank = 0
            ),
            com.example.data.remote.NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের দাবি নিষ্পত্তি বৃদ্ধি পেয়েছে",
                link = "https://www.jugantor.com/economy/1",
                sourceName = "যুগান্তর",
                publishedAt = "আজ",
                summary = "বিস্তারিত",
                isGuardianRelated = true,
                publishedEpochMs = now,
                priorityRank = 0
            ),
            com.example.data.remote.NewsArticle(
                title = "গার্ডিয়ান লাইফ ও ডিজিটাল ব্যাংকিং অংশীদারিত্ব",
                link = "https://insurancenews24.com/guardian-life-partner",
                sourceName = "ইন্স্যুরেন্স নিউজ ২৪",
                publishedAt = "১ ঘণ্টা আগে",
                summary = "বিস্তারিত",
                isGuardianRelated = true,
                publishedEpochMs = now - 3_600_000L,
                priorityRank = 0
            ),
            com.example.data.remote.NewsArticle(
                title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের বার্ষিক সভা ঢাকায়",
                link = "https://www.prothomalo.com/business/guardian-life",
                sourceName = "প্রথম আলো",
                publishedAt = "২ ঘণ্টা আগে",
                summary = "বিস্তারিত",
                isGuardianRelated = true,
                publishedEpochMs = now - 7_200_000L,
                priorityRank = 0
            )
        )

        val curated = com.example.data.remote.RssNewsService.sortAndLimitMonthlyOrLatest20(
            articles = mixed,
            cutoffMs = now - 90L * 24 * 60 * 60 * 1000L
        )
        // Generic "The Guardian" & blogspot rejected
        assertTrue(curated.none { it.link.contains("theguardian.com") })
        assertTrue(curated.none { it.link.contains("blogspot.com") })
        // Latest news strictly appears on top (Jugantor @ now -> Insurance News 24 @ -1h -> Prothom Alo @ -2h)
        assertEquals(3, curated.size)
        assertEquals("যুগান্তর", curated[0].sourceName)
        assertEquals("ইন্স্যুরেন্স নিউজ ২৪", curated[1].sourceName)
        assertEquals("প্রথম আলো", curated[2].sourceName)

        // Strict 3-month cutoff: articles older than 90 days must NEVER appear even if < 10 Guardian stories exist
        val olderThan3Months = now - 100L * 24 * 60 * 60 * 1000L
        val withOldGuardian = mixed + com.example.data.remote.NewsArticle(
            title = "গার্ডিয়ান লাইফ ইন্স্যুরেন্সের পুরোনো সংবাদ",
            link = "https://www.prothomalo.com/business/guardian-old",
            sourceName = "প্রথম আলো",
            publishedAt = "১০০ দিন আগে",
            summary = "পুরোনো সংবাদ",
            isGuardianRelated = true,
            publishedEpochMs = olderThan3Months,
            priorityRank = 0
        )
        val filteredStrict = com.example.data.remote.RssNewsService.sortAndLimitMonthlyOrLatest20(
            articles = withOldGuardian,
            cutoffMs = now - 90L * 24 * 60 * 60 * 1000L
        )
        assertEquals(3, filteredStrict.size)
        assertTrue(filteredStrict.none { it.link.endsWith("guardian-old") })
    }

    @Test
    fun monthlyReportCalculator_enforcesGlilCyclesStartDatesNoFutureAndConditionalBonuses() {
        val today = LocalDate.of(2026, 12, 10)
        val user = com.example.data.model.UserProfile(
            uid = "u_dash",
            name = "সোহেল রানা",
            designation = "FA",
            joiningDateBdt = "2026-11-10"
        )
        val prospects = listOf(
            Prospect(
                id = "p1",
                ownerUid = "u_dash",
                createdDateBdt = "2026-11-12",
                convertedDateBdt = "2026-11-14",
                status = "CUSTOMER",
                policyPremium = 35000.0,
                commissionEarned = 14000.0,
                lastCallDateBdt = "2026-11-12"
            ),
            Prospect(
                id = "p2",
                ownerUid = "u_dash",
                createdDateBdt = "2026-12-08",
                convertedDateBdt = "2026-12-09",
                status = "CUSTOMER",
                policyPremium = 25000.0,
                commissionEarned = 10000.0,
                lastCallDateBdt = "2026-12-08"
            ),
            Prospect(
                id = "p3",
                ownerUid = "u_dash",
                createdDateBdt = "2026-12-09",
                status = "LEAD",
                lastCallDateBdt = "2026-12-09"
            )
        )
        val logs = listOf(
            com.example.data.model.ActivityLog(id = "l1", actorUid = "u_dash", prospectId = "p2", type = "CALL", dateBdt = "2026-12-08"),
            com.example.data.model.ActivityLog(id = "l2", actorUid = "u_dash", prospectId = "p3", type = "CALL", dateBdt = "2026-12-09"),
            com.example.data.model.ActivityLog(id = "l3", actorUid = "u_dash", prospectId = "p3", type = "FOLLOWUP", dateBdt = "2026-12-09")
        )

        val start = com.example.domain.dashboard.MonthlyReportCalculator.resolveAppStartDate(
            currentUser = user,
            ownProspects = prospects,
            ownActivityLogs = logs,
            todayDate = today
        )
        assertEquals(LocalDate.of(2026, 11, 10), start)

        // GLIL cycleEndDay = 15 -> Nov cycle (Oct 16 - Nov 15) and Dec cycle (Nov 16 - Dec 15)
        val months = com.example.domain.dashboard.MonthlyReportCalculator.buildAvailableGlilMonths(start, 15, today)
        assertEquals(2, months.size)
        assertEquals("2026-12", months[0].monthKey)
        assertEquals("2026-11", months[1].monthKey)

        // Past days inside Dec cycle: Nov 16 .. Dec 9 (strictly < Dec 10 today)
        val pastDays = com.example.domain.dashboard.MonthlyReportCalculator.buildSelectablePastDays(months[0], start, today)
        assertTrue(pastDays.isNotEmpty())
        assertEquals(LocalDate.of(2026, 12, 9), pastDays.first())
        assertTrue(pastDays.all { it.isBefore(today) })

        val decSnap = com.example.domain.dashboard.MonthlyReportCalculator.computeMetricsForRange(
            fromDate = months[0].cycleStart,
            toDate = months[0].cycleEnd,
            ownProspects = prospects,
            ownActivityLogs = logs,
            designation = com.example.domain.cbs.Designation.FA,
            todayDate = today,
            includePeriodBonuses = true
        )
        assertEquals(2, decSnap.prospects)
        assertEquals(1, decSnap.customers)
        assertEquals(2, decSnap.calls)
        assertEquals(2, decSnap.followUps)
        assertEquals(50.0, decSnap.conversionRatePct, 0.01)
        assertEquals(10000.0, decSnap.commission, 0.01)
        // Below quarterly/yearly threshold -> both bonuses stay 0.0
        assertEquals(0.0, decSnap.quarterlyBonus, 0.01)
        assertEquals(0.0, decSnap.yearlyBonus, 0.01)

        val novSnap = com.example.domain.dashboard.MonthlyReportCalculator.computeMetricsForRange(
            fromDate = months[1].cycleStart,
            toDate = months[1].cycleEnd,
            ownProspects = prospects,
            ownActivityLogs = logs,
            designation = com.example.domain.cbs.Designation.FA,
            todayDate = today,
            includePeriodBonuses = false
        )
        val cmp = com.example.domain.dashboard.MonthlyReportCalculator.comparePeriods(decSnap, novSnap, "আগের মাসের")
        assertTrue(cmp.prospects.isPositive)
        assertTrue(cmp.commission.isNegative)
    }

    @Test
    fun phoneContactsSyncManager_identifiesReadOnlyThirdPartyAccounts() {
        assertTrue(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount("com.whatsapp"))
        assertTrue(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount("com.whatsapp.w4b"))
        assertTrue(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount("org.telegram.messenger"))
        assertTrue(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount("com.viber.voip"))
        assertTrue(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount("com.android.contacts.sim"))
        assertFalse(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount(null))
        assertFalse(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount(""))
        assertFalse(com.example.domain.contacts.PhoneContactsSyncManager.isReadOnlyThirdPartyAccount("com.google"))
    }

    @Test
    fun bimaManualCatalog_parsesSearchFiltersAndResolvesSectionsAccurately() {
        val sampleToc = """
            [
              {"id":"toc_1","part":"প্রারম্ভিক","level":0,"parentId":null,"title":"বীমা ম্যানুয়াল (প্রথম খন্ড) — প্রচ্ছদ","subtitle":"দ্বিতীয় সংস্করণঃ ২০২৫","page":1},
              {"id":"toc_4","part":"আইন","level":0,"parentId":null,"title":"বীমা আইন ২০১০ (বাংলা)","subtitle":"ধারা ১–১৬০","page":24},
              {"id":"toc_5","part":"আইন","level":1,"parentId":"toc_4","title":"প্রথম অধ্যায়ঃ প্রারম্ভিক","subtitle":"","page":25},
              {"id":"toc_6","part":"আইন","level":2,"parentId":"toc_5","title":"১। সংক্ষিপ্ত শিরোনাম ও প্রবর্তন","subtitle":"","page":25},
              {"id":"toc_700","part":"প্রবিধানমালা","level":0,"parentId":null,"title":"১৮. বীমা এজেন্ট (নিয়োগ, নিবন্ধন ও লাইসেন্স) প্রবিধানমালা, ২০২১","subtitle":"১৪-১১-২০২১","page":487},
              {"id":"toc_742","part":"নির্ঘণ্ট","level":0,"parentId":null,"title":"নির্ঘণ্ট (Indexing)","subtitle":"","page":564}
            ]
        """.trimIndent()

        val items = com.example.domain.school.BimaManualCatalog.parseTocJson(sampleToc)
        assertEquals(6, items.size)

        // Default unexpanded root view shows only level-0 items
        val rootVisible = com.example.domain.school.BimaManualCatalog.visibleTocItems(
            allItems = items,
            selectedPart = "সবগুলো",
            query = "",
            expandedIds = emptySet()
        )
        assertEquals(listOf("toc_1", "toc_4", "toc_700", "toc_742"), rootVisible.map { it.id })

        // Expanding Act reveals its Chapter 1, still hiding Chapter 1's children until Chapter 1 expanded
        val expandedAct = com.example.domain.school.BimaManualCatalog.visibleTocItems(
            allItems = items,
            selectedPart = "আইন",
            query = "",
            expandedIds = setOf("toc_4")
        )
        assertEquals(listOf("toc_4", "toc_5"), expandedAct.map { it.id })

        // Bengali digit query "৪৮৭" matches page 487 directly
        val pageSearch = com.example.domain.school.BimaManualCatalog.visibleTocItems(
            allItems = items,
            selectedPart = "সবগুলো",
            query = "৪৮৭",
            expandedIds = emptySet()
        )
        assertEquals(listOf("toc_700"), pageSearch.map { it.id })

        // Active section resolution
        assertEquals(
            "toc_700",
            com.example.domain.school.BimaManualCatalog.resolveSectionForPage(items, 490)?.id
        )
        assertEquals(
            "toc_4",
            com.example.domain.school.BimaManualCatalog.resolveSectionForPage(items, 24)?.id
        )

        // PDF link hotspot matching
        val links = com.example.domain.school.BimaManualCatalog.parseLinksJson(
            """[{"p":3,"t":24,"x":0.1,"y":0.13,"w":0.8,"h":0.025}]"""
        )
        assertEquals(
            24,
            com.example.domain.school.BimaManualCatalog.findTappedLinkTarget(links[3].orEmpty(), 0.5f, 0.14f)
        )
        assertNull(
            com.example.domain.school.BimaManualCatalog.findTappedLinkTarget(links[3].orEmpty(), 0.5f, 0.60f)
        )
    }

    @Test
    fun bimaManualCatalog_supportsFourVolumesTotaling2035PagesAndCrossVolumeSearch() {
        val volumes = com.example.domain.school.BimaManualCatalog.VOLUMES
        assertEquals(4, volumes.size)
        assertEquals(listOf("v1", "v2", "v3", "v4"), volumes.map { it.id })
        assertEquals(2035, com.example.domain.school.BimaManualCatalog.TOTAL_ALL_PAGES)
        assertEquals("v2", com.example.domain.school.BimaManualCatalog.volumeById("v2").id)
        assertEquals("v1", com.example.domain.school.BimaManualCatalog.volumeById("unknown").id)

        assertTrue(com.example.domain.school.BimaManualCatalog.matchesPartFilter("DOS & DON'TS", "DOS & DON'TS"))
        assertTrue(com.example.domain.school.BimaManualCatalog.matchesPartFilter("জাতীয় বীমা নীতি", "জাতীয় বীমা নীতি"))
        assertTrue(com.example.domain.school.BimaManualCatalog.matchesPartFilter("মোটর সার্কুলার", "মোটর সার্কুলার"))
        assertTrue(com.example.domain.school.BimaManualCatalog.matchesPartFilter("নির্ঘণ্ট", "প্রারম্ভিক ও নির্ঘণ্ট"))
        assertFalse(com.example.domain.school.BimaManualCatalog.matchesPartFilter("নীতিমালা", "মোটর সার্কুলার"))

        val v1Items = com.example.domain.school.BimaManualCatalog.parseTocJson(
            """[{"id":"v1_1","volumeId":"v1","part":"আইন","level":0,"title":"বীমা আইন ২০১০","page":24}]""",
            defaultVolumeId = "v1"
        )
        val v3Items = com.example.domain.school.BimaManualCatalog.parseTocJson(
            """[{"id":"v3_1","volumeId":"v3","part":"সার্কুলার","level":0,"title":"নন-লাইফ ৭৫/২০২০ নির্দেশনা","page":206}]""",
            defaultVolumeId = "v3"
        )
        val v4Items = com.example.domain.school.BimaManualCatalog.parseTocJson(
            """[{"id":"v4_1","volumeId":"v4","part":"মোটর সার্কুলার","level":0,"title":"মোটর বীমা নির্দেশনা ১৯৭৩","page":18}]""",
            defaultVolumeId = "v4"
        )
        val allMap = mapOf("v1" to v1Items, "v3" to v3Items, "v4" to v4Items)

        val directiveHits = com.example.domain.school.BimaManualCatalog.searchAllVolumes(allMap, "নির্দেশনা")
        assertEquals(listOf("v3_1", "v4_1"), directiveHits.map { it.id })

        val blankHits = com.example.domain.school.BimaManualCatalog.searchAllVolumes(allMap, "   ")
        assertTrue(blankHits.isEmpty())
    }
}



