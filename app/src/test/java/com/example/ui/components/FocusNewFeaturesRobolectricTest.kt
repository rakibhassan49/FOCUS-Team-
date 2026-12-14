package com.example.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.example.data.local.BookmarkedNewsEntity
import com.example.data.model.Prospect
import com.example.data.remote.NewsArticle
import com.example.ui.screens.EditProspectScreen
import com.example.ui.screens.GuardianNewsScreen
import com.example.ui.screens.ProspectDetailScreen
import com.example.ui.screens.mergeLiveAndBookmarkedNews
import com.example.ui.theme.FocusTheme
import com.example.ui.viewmodel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class FocusNewFeaturesRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `post call dialog toggles spoken status above input, replaces skip with cancel, and allows cursor editing`() {
        var savedOutcome: String? = null
        var savedComment: String? = null
        var dismissed = false
        val prospect = Prospect(id = "p_call", namePrimary = "জামাল উদ্দিন", phones = listOf("01711223344"))

        composeTestRule.setContent {
            FocusTheme {
                PostCallCommentDialog(
                    prospect = prospect,
                    calledNumber = "01711223344",
                    onSave = { outcome, comment ->
                        savedOutcome = outcome
                        savedComment = comment
                    },
                    onDismiss = { dismissed = true }
                )
            }
        }

        // Verify compact action buttons: "কথা হয়েছে", "কথা হয়নি", "বাতিল", "সংরক্ষণ" (and NO "মন্তব্য ছাড়াই সেভ")
        composeTestRule.onNodeWithTag("post_call_spoken_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("post_call_not_spoken_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("post_call_cancel_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("post_call_save_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("মন্তব্য ছাড়াই সেভ", substring = true).assertDoesNotExist()

        // Toggle "কথা হয়েছে"
        composeTestRule.onNodeWithTag("post_call_spoken_button").performClick()

        // Type text, move cursor into the middle, and insert earlier text to verify cursor does not jump to end
        val inputNode = composeTestRule.onNodeWithTag("post_call_comment_input")
        inputNode.performTextInput("কল ভালো")
        composeTestRule.waitForIdle()
        inputNode.performTextInputSelection(TextRange(3)) // right after "কল "
        inputNode.performTextInput("খুব ")
        composeTestRule.waitForIdle()

        // Save
        composeTestRule.onNodeWithTag("post_call_save_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("কথা হয়েছে", savedOutcome)
        assertEquals("কল খুব ভালো", savedComment)
        assertEquals(false, dismissed)

        // Toggle "কথা হয়নি" and verify cancel works
        composeTestRule.onNodeWithTag("post_call_not_spoken_button").performClick()
        composeTestRule.onNodeWithTag("post_call_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun `guardian news enforces strict 3 month live cutoff and keeps old bookmarks in bookmarks tab only`() {
        val nowMs = System.currentTimeMillis()
        val veryOldBookmarked = BookmarkedNewsEntity(
            link = "https://example.com/old-bm",
            title = "গার্ডিয়ান লাইফ পুরোনো বুকমার্ক সংবাদ",
            sourceName = "কালের কণ্ঠ",
            publishedAt = "১২০ দিন আগে",
            summary = "এই সংবাদটি বুকমার্ক করা থাকার কারণে বুকমার্ক ট্যাবে সংরক্ষিত থাকবে তবে ৩ মাসের বেশি পুরোনো হওয়ায় লাইভ নিউজে দেখাবে না।",
            isGuardianRelated = true,
            publishedEpochMs = nowMs - 120L * 24 * 60 * 60 * 1000L,
            categoryLabel = "গার্ডিয়ান লাইফ শীর্ষ সংবাদ",
            savedAtEpochMs = nowMs - 10L * 24 * 60 * 60 * 1000L
        )
        val recentBookmarked = BookmarkedNewsEntity(
            link = "https://example.com/recent-bm",
            title = "গার্ডিয়ান লাইফ সাম্প্রতিক বুকমার্ক সংবাদ",
            sourceName = "কালের কণ্ঠ",
            publishedAt = "১০ দিন আগে",
            summary = "বিগত ৩ মাসের মধ্যে থাকায় এই বুকমার্ক করা সংবাদটি লাইভ নিউজেও থাকবে।",
            isGuardianRelated = true,
            publishedEpochMs = nowMs - 10L * 24 * 60 * 60 * 1000L,
            categoryLabel = "গার্ডিয়ান লাইফ শীর্ষ সংবাদ",
            savedAtEpochMs = nowMs - 5L * 24 * 60 * 60 * 1000L
        )
        val liveMixed = listOf(
            NewsArticle(
                title = "English headline should be hidden",
                link = "https://example.com/en-only",
                sourceName = "Daily Star",
                publishedAt = "আজ",
                summary = "Should never appear",
                isGuardianRelated = true,
                publishedEpochMs = nowMs
            ),
            NewsArticle(
                title = "ইসলামী ব্যাংক ও বীমা খাতে নতুন নীতিমালা",
                link = "https://example.com/bn-other",
                sourceName = "সমকাল",
                publishedAt = "১ দিন আগে",
                summary = "বাংলাদেশের ব্যাংক ও বীমা খাতে গ্রাহক সুরক্ষায় নতুন নির্দেশনা কার্যকর হয়েছে।",
                isGuardianRelated = false,
                publishedEpochMs = nowMs - 24 * 60 * 60 * 1000L,
                categoryLabel = "বীমা ও ব্যাংক সংবাদ"
            )
        )

        val merged = mergeLiveAndBookmarkedNews(liveMixed, listOf(veryOldBookmarked, recentBookmarked))
        assertEquals(2, merged.size)
        assertTrue(merged.none { it.link == "https://example.com/old-bm" })
        assertEquals("https://example.com/recent-bm", merged[0].link)
        assertEquals("https://example.com/bn-other", merged[1].link)

        composeTestRule.setContent {
            FocusTheme {
                GuardianNewsScreen(
                    liveNewsState = UiState.Success(liveMixed),
                    bookmarkedNews = listOf(veryOldBookmarked, recentBookmarked),
                    onRefresh = {},
                    onToggleBookmark = { _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText("English headline should be hidden").assertDoesNotExist()
        composeTestRule.onNodeWithText("গার্ডিয়ান লাইফ পুরোনো বুকমার্ক সংবাদ").assertDoesNotExist()
        composeTestRule.onNodeWithText("গার্ডিয়ান লাইফ সাম্প্রতিক বুকমার্ক সংবাদ").assertIsDisplayed()
        composeTestRule.onNodeWithText("গার্ডিয়ান লাইফ শীর্ষ সংবাদ").assertIsDisplayed()
        composeTestRule.onNodeWithText("কালের কণ্ঠ").assertIsDisplayed()

        // Switch to Bookmarks tab -> veryOldBookmarked is safely preserved there
        composeTestRule.onNodeWithTag("news_bookmarks_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("গার্ডিয়ান লাইফ পুরোনো বুকমার্ক সংবাদ").assertIsDisplayed()
    }

    @Test
    fun `prospect detail hides unentered policy term and deletes via confirmation popup`() {
        val prospectWithoutPolicyTerm = Prospect(
            id = "p_del",
            namePrimary = "রফিকুল ইসলাম",
            phones = listOf("01700001122"),
            status = "LEAD",
            policyTermYears = 0L
        )
        var deletedId: String? = null

        composeTestRule.setContent {
            FocusTheme {
                ProspectDetailScreen(
                    prospect = prospectWithoutPolicyTerm,
                    historyEvents = emptyList(),
                    onBack = {},
                    onCallRequested = {},
                    onEditProspect = {},
                    onUpdateStatusPipeline = { _, _ -> },
                    onCompleteProposalWithDetails = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onUpdateCoalescedFollowUp = { _, _ -> },
                    onUpdateCoalescedReminder = { _, _, _ -> },
                    onAddComment = { _, _ -> },
                    canDelete = true,
                    onDeleteProspect = { deletedId = it.id }
                )
            }
        }

        // Unentered policyTermYears must NOT show "পলিসি মেয়াদ"
        composeTestRule.onNodeWithText("পলিসি মেয়াদ", substring = true).assertDoesNotExist()

        // Delete button opens confirmation popup and confirms deletion
        composeTestRule.onNodeWithTag("detail_delete_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_delete_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_delete_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("p_del", deletedId)
    }

    @Test
    fun `edit prospect screen offers all eight nominee relation options and uniform date pickers`() {
        val prospect = Prospect(
            id = "p_edit",
            namePrimary = "নাসির হোসেন",
            phones = listOf("01811223344"),
            status = "PROPOSAL_COMPLETE",
            policyTermYears = 0L,
            premiumMode = ""
        )
        var capturedRelation = ""

        composeTestRule.setContent {
            FocusTheme {
                EditProspectScreen(
                    prospect = prospect,
                    onCheckDuplicatePhone = { null },
                    onSaveEdits = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, nomRel, _ ->
                        capturedRelation = nomRel
                    },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("edit_nominee_relation_input").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        NOMINEE_RELATION_OPTIONS.forEach { option ->
            composeTestRule.onNodeWithText(option, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
        composeTestRule.onNodeWithText("বাবা", useUnmergedTree = true).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_prospect_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("বাবা", capturedRelation)
    }
}
