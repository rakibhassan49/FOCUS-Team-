package com.example.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.Prospect
import com.example.ui.theme.FocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ProspectCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `full prospect displays all required fields and hides occupationDetail`() {
        val prospect = Prospect(
            id = "p1",
            namePrimary = "রহিম উদ্দিন",
            nameSecondary = "Rahim Uddin",
            phones = listOf("01711223344"),
            normalizedPhones = listOf("01711223344"),
            occupation = "ব্যাবসা",
            occupationDetail = "হার্ডওয়্যার দোকান মালিক",
            status = "LEAD",
            lastCallAtBdt = "০১-১২-২০২৬ ১০:৩০ সকাল",
            lastComment = "আগামী সপ্তাহে প্রিমিয়াম প্ল্যান নিয়ে বসতে চেয়েছেন।"
        )

        var cardClicked = false
        var calledProspectId = ""

        composeTestRule.setContent {
            FocusTheme {
                UnifiedProspectCard(
                    prospect = prospect,
                    isFollowUpCompletedToday = true,
                    onCardClick = { cardClicked = true },
                    onCallRequested = { calledProspectId = it.id }
                )
            }
        }

        composeTestRule.onNodeWithText("রহিম উদ্দিন").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rahim Uddin").assertIsDisplayed()
        composeTestRule.onNodeWithTag("prospect_occupation_badge_p1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("ব্যাবসা", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("হার্ডওয়্যার দোকান মালিক", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("prospect_status_badge_p1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("লিড", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("০১৭১১-২২৩৩৪৪", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("prospect_last_call_p1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("prospect_last_comment_box_p1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("আগামী সপ্তাহে প্রিমিয়াম প্ল্যান নিয়ে বসতে চেয়েছেন।", substring = true, useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("prospect_call_button_p1").performClick()
        assertEquals("p1", calledProspectId)

        composeTestRule.onNodeWithTag("prospect_card_p1").performClick()
        assertTrue(cardClicked)
    }

    @Test
    fun `missing optional fields are completely hidden`() {
        val prospect = Prospect(
            id = "p2",
            namePrimary = "করিম আহমেদ",
            nameSecondary = "",
            phones = listOf("01811000111"),
            normalizedPhones = listOf("01811000111"),
            occupation = "",
            occupationDetail = "",
            status = "CUSTOMER",
            lastCallAtBdt = "",
            lastComment = ""
        )

        composeTestRule.setContent {
            FocusTheme {
                UnifiedProspectCard(
                    prospect = prospect,
                    isFollowUpCompletedToday = false,
                    onCardClick = {},
                    onCallRequested = {}
                )
            }
        }

        composeTestRule.onNodeWithText("করিম আহমেদ").assertIsDisplayed()
        composeTestRule.onNodeWithText("কাস্টমার").assertIsDisplayed()
        composeTestRule.onNodeWithTag("prospect_occupation_badge_p2").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prospect_last_call_p2").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prospect_last_comment_box_p2").assertDoesNotExist()
    }

    @Test
    fun `called today prospect shows today highlight badge while older call does not`() {
        val todayIso = com.example.domain.time.BangladeshTime.todayIso()
        val calledToday = Prospect(
            id = "p_today",
            namePrimary = "তারেক আজিজ",
            phones = listOf("01700112233"),
            status = "LEAD",
            lastCallDateBdt = todayIso,
            lastCallAtBdt = "আজ ১০:০০ সকাল"
        )
        val calledEarlier = Prospect(
            id = "p_old",
            namePrimary = "জসিম উদ্দিন",
            phones = listOf("01800112233"),
            status = "LEAD",
            lastCallDateBdt = "2020-01-01",
            lastCallAtBdt = "০১-০১-২০২০"
        )

        composeTestRule.setContent {
            FocusTheme {
                androidx.compose.foundation.layout.Column {
                    UnifiedProspectCard(
                        prospect = calledToday,
                        onCardClick = {},
                        onCallRequested = {}
                    )
                    UnifiedProspectCard(
                        prospect = calledEarlier,
                        onCardClick = {},
                        onCallRequested = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("prospect_called_today_badge_p_today", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("prospect_called_today_badge_p_old", useUnmergedTree = true).assertDoesNotExist()
    }
}
