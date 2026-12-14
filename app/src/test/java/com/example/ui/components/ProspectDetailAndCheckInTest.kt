package com.example.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.cbs.Designation
import com.example.domain.time.BangladeshTime
import com.example.ui.screens.AddProspectScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProspectDetailScreen
import com.example.ui.theme.FocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ProspectDetailAndCheckInTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `detail screen next status pipeline progresses sequentially with 10-field proposal dialog and no customer popup`() {
        var currentProspect by mutableStateOf(
            Prospect(
                id = "p1",
                namePrimary = "কামাল হাসান",
                phones = listOf("01711223344"),
                normalizedPhones = listOf("01711223344"),
                occupation = "চাকরী",
                status = "LEAD"
            )
        )
        var capturedProposalNumber = ""
        var capturedHolderName = ""
        var capturedPolicyName = ""
        var capturedPremium = 0.0
        var capturedNomineeName = ""
        var directTransitions = mutableListOf<String>()

        composeTestRule.setContent {
            FocusTheme {
                ProspectDetailScreen(
                    prospect = currentProspect,
                    historyEvents = emptyList(),
                    onBack = {},
                    onCallRequested = {},
                    onEditProspect = {},
                    onUpdateStatusPipeline = { _, nextStatus ->
                        directTransitions.add(nextStatus)
                        currentProspect = currentProspect.copy(status = nextStatus)
                    },
                    onCompleteProposalWithDetails = { _, pNo, hName, pName, prem, mode, term, _, nName, nRel, _ ->
                        capturedProposalNumber = pNo
                        capturedHolderName = hName
                        capturedPolicyName = pName
                        capturedPremium = prem
                        capturedNomineeName = nName
                        currentProspect = currentProspect.copy(
                            status = "PROPOSAL_COMPLETE",
                            policyNumber = pNo,
                            policyHolderName = hName,
                            policyName = pName,
                            policyPremium = prem,
                            premiumMode = mode,
                            policyTermYears = term.toLong(),
                            nomineeName = nName,
                            nomineeRelation = nRel
                        )
                    },
                    onUpdateCoalescedFollowUp = { _, _ -> },
                    onUpdateCoalescedReminder = { _, _, _ -> },
                    onAddComment = { _, _ -> }
                )
            }
        }

        // LEAD -> shows next button "প্ল্যান শো"
        composeTestRule.onNodeWithTag("detail_status_dropdown").assertDoesNotExist()
        composeTestRule.onNodeWithTag("detail_next_status_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("প্ল্যান শো", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_next_status_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("PLAN_SHOWN"), directTransitions)

        // PLAN_SHOWN -> shows next button "প্রপোজাল কমপ্লিট", click opens 10-field popup
        composeTestRule.onNodeWithText("প্রপোজাল কমপ্লিট", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_next_status_button").performClick()
        composeTestRule.waitForIdle()

        // Policy number accepts digits only (letters/symbols filtered out)
        composeTestRule.onNodeWithTag("proposal_policy_number_input").performScrollTo().performTextInput("GLIL-9988")
        composeTestRule.onNodeWithTag("proposal_holder_name_input").performScrollTo().performTextReplacement("কামাল হাসান")
        composeTestRule.onNodeWithTag("proposal_policy_name_input").performScrollTo().performTextInput("Guardian Prabriddhi")
        composeTestRule.onNodeWithTag("proposal_premium_input").performScrollTo().performTextInput("50000")
        composeTestRule.onNodeWithTag("proposal_holder_dob_input").performScrollTo().performTextInput("16101996")
        composeTestRule.onNodeWithTag("proposal_nominee_name_input").performScrollTo().performTextInput("সালমা বেগম")
        composeTestRule.onNodeWithTag("proposal_nominee_relation_input").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("স্ত্রী", useUnmergedTree = true).performClick()
        composeTestRule.onNodeWithTag("proposal_nominee_dob_input").performScrollTo().performTextInput("01022000")
        composeTestRule.onNodeWithTag("proposal_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("9988", capturedProposalNumber)
        assertEquals("কামাল হাসান", capturedHolderName)
        assertEquals("Guardian Prabriddhi", capturedPolicyName)
        assertEquals(50000.0, capturedPremium, 0.01)
        assertEquals("সালমা বেগম", capturedNomineeName)

        // PROPOSAL_COMPLETE -> shows next button "কাস্টমার", advances directly with NO popup
        composeTestRule.onNodeWithText("কাস্টমার", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_next_status_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("PLAN_SHOWN", "CUSTOMER"), directTransitions)
        composeTestRule.onNodeWithTag("proposal_submit_button").assertDoesNotExist()

        // CUSTOMER -> shows next button "টিম মেম্বার", advances directly with NO popup
        composeTestRule.onNodeWithText("টিম মেম্বার", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_next_status_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("PLAN_SHOWN", "CUSTOMER", "TEAM_MEMBER"), directTransitions)

        // TEAM_MEMBER -> shows pipeline completed badge
        composeTestRule.onNodeWithTag("detail_pipeline_completed_badge").assertIsDisplayed()
    }

    @Test
    fun `detail screen hides plan show and proposal counts, uses icon-only delete button, and shows history chronologically`() {
        val t1 = com.google.firebase.Timestamp(java.util.Date(1_700_000_000_000L))
        val t2 = com.google.firebase.Timestamp(java.util.Date(1_700_000_060_000L))
        val events = listOf(
            com.example.data.model.ProspectHistoryEvent(
                id = "h1",
                actorName = "আরিফ",
                actorRole = "FA",
                eventType = "CREATED",
                description = "প্রথম ধাপ: প্রস্পেক্ট যুক্ত করা হয়েছে",
                createdAtBdt = "১৬/১০/২০২৬, ১০:০০",
                createdAt = t1
            ),
            com.example.data.model.ProspectHistoryEvent(
                id = "h2",
                actorName = "আরিফ",
                actorRole = "FA",
                eventType = "STATUS",
                description = "দ্বিতীয় ধাপ: প্ল্যান শো সম্পন্ন",
                createdAtBdt = "১৬/১০/২০২৬, ১০:০১",
                createdAt = t2
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                ProspectDetailScreen(
                    prospect = Prospect(
                        id = "p2",
                        namePrimary = "রফিকুল ইসলাম",
                        phones = listOf("01711223344"),
                        normalizedPhones = listOf("01711223344"),
                        status = "PLAN_SHOWN",
                        planShownCount = 1L,
                        proposalCompletedCount = 1L
                    ),
                    historyEvents = events,
                    canDelete = true,
                    onBack = {},
                    onCallRequested = {},
                    onEditProspect = {},
                    onUpdateStatusPipeline = { _, _ -> },
                    onCompleteProposalWithDetails = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onUpdateCoalescedFollowUp = { _, _ -> },
                    onUpdateCoalescedReminder = { _, _, _ -> },
                    onAddComment = { _, _ -> }
                )
            }
        }

        // Icon-only delete button (no "ডিলেট" label)
        composeTestRule.onNodeWithTag("detail_delete_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("ডিলেট").assertDoesNotExist()

        // Hidden plan show & proposal complete count rows
        composeTestRule.onNodeWithText("প্ল্যান শো সংখ্যা").assertDoesNotExist()
        composeTestRule.onNodeWithText("প্রপোজাল কমপ্লিট সংখ্যা").assertDoesNotExist()

        // Chronological order: h1 appears above h2
        val b1 = composeTestRule.onNodeWithText("প্রথম ধাপ: প্রস্পেক্ট যুক্ত করা হয়েছে").performScrollTo().getBoundsInRoot()
        val b2 = composeTestRule.onNodeWithText("দ্বিতীয় ধাপ: প্ল্যান শো সম্পন্ন").performScrollTo().getBoundsInRoot()
        assertTrue("Oldest event h1 must appear above newer event h2", b1.top < b2.top)
    }

    @Test
    fun `round checkin button toggles check in and remains anchored at bottom across route switches`() {
        var toggleCount = 0
        var routeState by mutableStateOf("home")

        composeTestRule.setContent {
            var attendanceState by remember { mutableStateOf<AttendanceRecord?>(null) }
            FocusTheme {
                DraggableCheckInOverlay(
                    currentRoute = routeState,
                    attendance = attendanceState,
                    onToggleCheckIn = {
                        toggleCount += 1
                        attendanceState = if (toggleCount % 2 == 1) {
                            AttendanceRecord(uid = "u1", isCheckedIn = true, totalMinutes = 0L)
                        } else {
                            AttendanceRecord(uid = "u1", isCheckedIn = false, totalMinutes = 5L)
                        }
                    }
                )
            }
        }

        val initialBounds = composeTestRule.onNodeWithTag("draggable_checkin_fab").getBoundsInRoot()
        assertTrue("Initial FAB top should be in bottom half: ${initialBounds.top}", initialBounds.top.value > 500f)
        composeTestRule.onNodeWithText("চেক ইন").assertIsDisplayed()

        // First click -> Check In
        composeTestRule.onNodeWithTag("draggable_checkin_fab").performClick()
        assertEquals(1, toggleCount)
        composeTestRule.mainClock.advanceTimeBy(1000L)
        composeTestRule.onNodeWithText("চেক আউট").assertIsDisplayed()

        // Navigate away from Home (FAB hides) and return to Home (must NOT flash at top!)
        routeState = "dashboard"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("draggable_checkin_fab").assertDoesNotExist()

        routeState = "home"
        composeTestRule.waitForIdle()
        val returnedBounds = composeTestRule.onNodeWithTag("draggable_checkin_fab").getBoundsInRoot()
        assertTrue(
            "Returned FAB top (${returnedBounds.top}) must match bottom position (${initialBounds.top})",
            abs(returnedBounds.top.value - initialBounds.top.value) < 4f
        )

        // Second click -> Check Out
        composeTestRule.onNodeWithTag("draggable_checkin_fab").performClick()
        assertEquals(2, toggleCount)
        composeTestRule.mainClock.advanceTimeBy(1000L)
        composeTestRule.onNodeWithText("চেক ইন").assertIsDisplayed()
    }

    @Test
    fun `add prospect screen shows clean labels and side by side visit fields`() {
        composeTestRule.setContent {
            FocusTheme {
                AddProspectScreen(
                    onCheckDuplicatePhone = { null },
                    onSaveProspect = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText("নাম").assertIsDisplayed()
        composeTestRule.onNodeWithText("মোবাইল নাম্বার").assertIsDisplayed()
        composeTestRule.onNodeWithText("যেকোনো একটি বাধ্যতামূলক", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("বাধ্যতামূলক", substring = true).assertDoesNotExist()

        val visitTypeBounds = composeTestRule.onNodeWithTag("add_visit_type_dropdown").getBoundsInRoot()
        val visitAreaBounds = composeTestRule.onNodeWithTag("add_visit_area_dropdown").getBoundsInRoot()
        assertTrue(
            "Visit type and visit area must be side by side on same row (top diff < 8dp)",
            abs(visitTypeBounds.top.value - visitAreaBounds.top.value) < 8f
        )
        assertTrue(
            "Visit area should be to the right of visit type",
            visitAreaBounds.left > visitTypeBounds.right
        )
    }

    @Test
    fun `compact calculator puts results under premium input and arranges year plus term in 3x3 grid without percentages`() {
        composeTestRule.setContent {
            FocusTheme {
                CalculatorScreen(
                    userDesignation = Designation.FA,
                    onBack = {}
                )
            }
        }

        // Order check: Split Input (85% premium / 15% policy count) -> Result Card -> Commission Year (1x3) -> Policy Term (2x3)
        val inputBounds = composeTestRule.onNodeWithTag("calc_premium_input").getBoundsInRoot()
        val policyCountBounds = composeTestRule.onNodeWithTag("calc_policy_count_input").getBoundsInRoot()
        val resultBounds = composeTestRule.onNodeWithTag("calc_result_card").getBoundsInRoot()
        val y1Bounds = composeTestRule.onNodeWithTag("calc_year_YEAR_1").getBoundsInRoot()
        val y2Bounds = composeTestRule.onNodeWithTag("calc_year_YEAR_2").getBoundsInRoot()
        val y3Bounds = composeTestRule.onNodeWithTag("calc_year_YEAR_3_PLUS").getBoundsInRoot()
        val t1Bounds = composeTestRule.onNodeWithTag("calc_term_TERM_3_6").getBoundsInRoot()
        val t2Bounds = composeTestRule.onNodeWithTag("calc_term_TERM_7_9").getBoundsInRoot()
        val t3Bounds = composeTestRule.onNodeWithTag("calc_term_TERM_10_11").getBoundsInRoot()
        val t4Bounds = composeTestRule.onNodeWithTag("calc_term_TERM_12_14").getBoundsInRoot()
        val t5Bounds = composeTestRule.onNodeWithTag("calc_term_TERM_15_19").getBoundsInRoot()
        val t6Bounds = composeTestRule.onNodeWithTag("calc_term_TERM_20_PLUS").getBoundsInRoot()

        assertTrue("Policy count input must be to the right of premium input", policyCountBounds.left > inputBounds.right)
        assertTrue("Premium input (~85%) must be at least 4x wider than policy count input (~15%)", (inputBounds.right.value - inputBounds.left.value) > 4f * (policyCountBounds.right.value - policyCountBounds.left.value))
        assertTrue("Grid buttons should be compact (<= 42dp)", (y1Bounds.bottom.value - y1Bounds.top.value) <= 42f)
        assertTrue("Result card must be directly below premium input", resultBounds.top >= inputBounds.bottom)
        assertTrue("Commission year row must be below result card", y1Bounds.top >= resultBounds.bottom)
        assertTrue("Policy term grid must be below commission year row", t1Bounds.top >= y1Bounds.bottom)

        // 3x3 equal grid alignment assertions
        assertTrue(abs(y1Bounds.top.value - y2Bounds.top.value) < 4f)
        assertTrue(abs(y2Bounds.top.value - y3Bounds.top.value) < 4f)
        assertTrue(abs(t1Bounds.top.value - t2Bounds.top.value) < 4f)
        assertTrue(abs(t2Bounds.top.value - t3Bounds.top.value) < 4f)
        assertTrue(t4Bounds.top > t1Bounds.bottom)
        assertTrue(abs(t4Bounds.top.value - t5Bounds.top.value) < 4f)
        assertTrue(abs(t5Bounds.top.value - t6Bounds.top.value) < 4f)

        // No percentage on Policy Term buttons
        composeTestRule.onNodeWithText("৩-৬ বছর").assertIsDisplayed()
        composeTestRule.onNodeWithText("২০+ বছর").assertIsDisplayed()
        composeTestRule.onNodeWithText("%)", substring = true).assertDoesNotExist()

        // Initially 0 -> Quarterly bonus row hidden, core rows displayed
        composeTestRule.onNodeWithTag("calc_net_commission").assertIsDisplayed()
        composeTestRule.onNodeWithTag("calc_business_allowance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("calc_mobile_bill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("calc_quarterly_bonus").assertDoesNotExist()

        // Enter 125000 (default 1 policy) -> allowance is 3,000৳ & quarterly bonus 5,000৳ appears
        composeTestRule.onNodeWithTag("calc_premium_input").performTextInput("125000")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("calc_quarterly_bonus").assertIsDisplayed()
        composeTestRule.onNodeWithTag("calc_business_allowance").assertTextContains("৩,০০০৳", substring = true)

        // Change policy count to 2 -> CBS allowance jumps from 3,000৳ to 6,000৳ (FYCP >= 80k & BC >= 2)
        composeTestRule.onNodeWithTag("calc_policy_count_input").performTextInput("2")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("calc_business_allowance").assertTextContains("৬,০০০৳", substring = true)
        composeTestRule.onNodeWithTag("calc_mobile_bill").assertTextContains("৫০০৳", substring = true)

        // Change policy count to 0 -> CBS allowance & mobile bill drop to 0৳
        composeTestRule.onNodeWithTag("calc_policy_count_input").performTextReplacement("0")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("calc_business_allowance").assertTextContains("০৳", substring = true)
        composeTestRule.onNodeWithTag("calc_mobile_bill").assertTextContains("০৳", substring = true)

        // Enter 20000 with 1 policy -> Not eligible for quarterly bonus, row hides again
        composeTestRule.onNodeWithTag("calc_policy_count_input").performTextReplacement("1")
        composeTestRule.onNodeWithTag("calc_premium_input").performTextReplacement("20000")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("calc_quarterly_bonus").assertDoesNotExist()
    }

    @Test
    fun `inactive profile auto-activates without hint text and reveals own leader code while hiding input`() {
        var userState by mutableStateOf(
            UserProfile(
                uid = "u_locked",
                name = "নতুন সদস্য",
                email = "member@example.com",
                leaderCode = "10001",
                isActive = false
            )
        )
        var autoTriggeredCode = ""
        var masterTriggeredCode = ""
        var signedOut = false

        composeTestRule.setContent {
            FocusTheme {
                ProfileScreen(
                    user = userState,
                    ownProspects = emptyList(),
                    activityLogs = emptyList(),
                    onActivateLeaderCode = { code ->
                        masterTriggeredCode = code
                        if (code == "7242626") {
                            userState = userState.copy(isActive = true, joinedLeaderCode = "7242626")
                        }
                    },
                    onAutoActivateLeaderCode = { code ->
                        autoTriggeredCode = code
                    },
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onLogActivity = { _, _ -> },
                    onSignOut = { signedOut = true },
                    onBack = {}
                )
            }
        }

        // Before activation: inactive, own leader code hidden, unwanted hint text absent
        composeTestRule.onNodeWithText("অ্যাকাউন্ট স্ট্যাটাস: নিষ্ক্রিয়").assertIsDisplayed()
        composeTestRule.onNodeWithText("অ্যাকাউন্ট সক্রিয় করতে লিডার কোড", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("profile_own_leader_code_badge").assertDoesNotExist()

        // Typing 10000 triggers auto-activation without needing to tap button
        composeTestRule.onNodeWithTag("profile_leader_code_input").performTextInput("10000")
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        assertEquals("10000", autoTriggeredCode)

        // Sign out button works while inactive
        composeTestRule.onNodeWithTag("profile_signout_button").performClick()
        assertTrue(signedOut)

        // Typing Master Code 7242626 automatically activates immediately -> hides input & reveals own code
        composeTestRule.onNodeWithTag("profile_leader_code_input").performTextReplacement("7242626")
        composeTestRule.waitForIdle()
        assertEquals("7242626", masterTriggeredCode)

        composeTestRule.onNodeWithText("অ্যাকাউন্ট স্ট্যাটাস: সক্রিয়").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_leader_code_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("profile_activate_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("profile_own_leader_code_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("লিডার কোড: 10001").assertIsDisplayed()
    }

    @Test
    fun `each newly added prospect counts as exact one invite in profile daily target`() {
        val todayIso = BangladeshTime.todayIso()
        val activeUser = UserProfile(
            uid = "u_active",
            name = "সক্রিয় সদস্য",
            email = "active@example.com",
            leaderCode = "10000",
            isActive = true
        )
        var prospectsState by mutableStateOf<List<Prospect>>(emptyList())
        var logsState by mutableStateOf<List<ActivityLog>>(emptyList())

        composeTestRule.setContent {
            FocusTheme {
                ProfileScreen(
                    user = activeUser,
                    ownProspects = prospectsState,
                    activityLogs = logsState,
                    onActivateLeaderCode = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onLogActivity = { _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("profile_target_invite_value")
            .assertIsDisplayed()
            .assertTextEquals("০ / ৫ জন")

        // Adding 1 new prospect (even with accompanying Firestore INVITE activity log) counts strictly as 1 invite
        prospectsState = listOf(
            Prospect(id = "p1", namePrimary = "প্রথম প্রস্পেক্ট", createdDateBdt = todayIso)
        )
        logsState = listOf(
            ActivityLog(id = "log1", actorUid = "u_active", prospectId = "p1", type = "INVITE", dateBdt = todayIso)
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_target_invite_value")
            .assertTextEquals("১ / ৫ জন")

        // Adding 2nd new prospect increments invite to 2
        prospectsState = prospectsState + Prospect(
            id = "p2",
            namePrimary = "দ্বিতীয় প্রস্পেক্ট",
            createdDateBdt = todayIso
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_target_invite_value")
            .assertTextEquals("২ / ৫ জন")
    }
}
