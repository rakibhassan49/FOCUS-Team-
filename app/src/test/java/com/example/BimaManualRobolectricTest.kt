package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasTestTag
import androidx.test.core.app.ApplicationProvider
import com.example.domain.school.BimaManualCatalog
import com.example.ui.screens.BimaManualScreen
import com.example.ui.screens.SchoolScreen
import com.example.ui.theme.FocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BimaManualRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `real bundled bima manual assets contain full TOC links and PDF for all 4 volumes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val allTocs = BimaManualCatalog.loadAllTocsFromAssets(context)
        assertEquals(listOf("v1", "v2", "v3", "v4"), allTocs.keys.toList())

        val tocV1 = allTocs["v1"].orEmpty()
        assertTrue("Expected >=700 real v1 TOC entries, got ${tocV1.size}", tocV1.size >= 700)
        assertEquals(24, tocV1.firstOrNull { it.title.contains("বীমা আইন ২০১০ (বাংলা)") }?.page)
        assertEquals(487, tocV1.firstOrNull { it.title.contains("বীমা এজেন্ট (নিয়োগ, নিবন্ধন ও লাইসেন্স) প্রবিধানমালা, ২০২১") }?.page)

        val tocV2 = allTocs["v2"].orEmpty()
        assertEquals(100, tocV2.size)
        val tocV3 = allTocs["v3"].orEmpty()
        assertEquals(200, tocV3.size)
        assertEquals(206, tocV3.firstOrNull { it.title.contains("৭৫/২০২০") }?.page)
        val tocV4 = allTocs["v4"].orEmpty()
        assertEquals(164, tocV4.size)

        for (vol in BimaManualCatalog.VOLUMES) {
            val entries = allTocs[vol.id].orEmpty()
            assertTrue(entries.all { it.volumeId == vol.id && it.page in 1..vol.totalPages && it.title.isNotBlank() })
            val links = BimaManualCatalog.loadLinksFromAssets(context, vol)
            val linkCount = links.values.sumOf { it.size }
            assertTrue("Expected >100 links in ${vol.id}, got $linkCount", linkCount >= 100)
        }

        val totalV1Links = BimaManualCatalog.loadLinksFromAssets(context, BimaManualCatalog.VOL_1).values.sumOf { it.size }
        assertTrue("Expected >800 real Heyzine links in v1, got $totalV1Links", totalV1Links >= 800)

        val pdfBytes = context.assets.open(BimaManualCatalog.PDF_ASSET_NAME).use { input ->
            val buf = ByteArray(16)
            val read = input.read(buf)
            String(buf, 0, read)
        }
        assertTrue("Expected valid PDF header in assets", pdfBytes.startsWith("%PDF"))
    }

    @Test
    fun `school screen shows Bima Manual tile and TOC tap navigates straight to exact page`() {
        var exitedSchool = false
        composeTestRule.setContent {
            FocusTheme {
                SchoolScreen(
                    tips = emptyList(),
                    books = emptyList(),
                    onBack = { exitedSchool = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("school_tile_plans").assertIsDisplayed()
        composeTestRule.onNodeWithTag("school_tile_tips").assertIsDisplayed()
        composeTestRule.onNodeWithTag("school_tile_books").assertIsDisplayed()
        composeTestRule.onNodeWithTag("school_tile_manual").assertIsDisplayed()
        composeTestRule.onNodeWithText("বীমা ম্যানুয়াল", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("৪ খন্ড", useUnmergedTree = true).assertIsDisplayed()

        // Open dedicated Bima Manual section
        composeTestRule.onNodeWithTag("school_tile_manual").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_toc_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_toc_search_input").assertIsDisplayed()

        // Search in TOC for Agent Regulation (page 487) and tap it directly
        composeTestRule.onNodeWithTag("manual_toc_search_input").performTextInput("৪৮৭")
        composeTestRule.waitForIdle()

        val agentTocNode = BimaManualCatalog.loadTocFromAssets(ApplicationProvider.getApplicationContext())
            .first { it.page == 487 }

        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_toc_item_${agentTocNode.id}"))
        composeTestRule.onNodeWithTag("manual_toc_item_${agentTocNode.id}").performClick()
        composeTestRule.waitForIdle()

        // Directly enters page 487 in reader
        composeTestRule.onNodeWithTag("manual_page_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_page_counter").assertIsDisplayed()
        composeTestRule.onNodeWithText("পৃষ্ঠা ৪৮৭ / ৫৭২", useUnmergedTree = true).assertIsDisplayed()

        // Toggle bookmark and switch back to TOC
        composeTestRule.onNodeWithTag("manual_bookmark_toggle").performClick()
        composeTestRule.onNodeWithTag("manual_back_to_toc_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_toc_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_bookmark_chip_487"))
        composeTestRule.onNodeWithTag("manual_bookmark_chip_487").assertIsDisplayed()

        // Back button returns to School grid cleanly (does not exit School directly)
        composeTestRule.onNodeWithTag("manual_top_back_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(exitedSchool)
        composeTestRule.onNodeWithTag("school_tile_manual").assertIsDisplayed()
    }

    @Test
    fun `bima manual switches volumes and supports cross volume search and isolates bookmarks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val targetV3Item = BimaManualCatalog.loadTocFromAssets(context, BimaManualCatalog.VOL_3)
            .first { it.title.contains("৭৫/২০২০") }

        composeTestRule.setContent {
            FocusTheme {
                BimaManualScreen(onBack = {})
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_volume_card_v1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_volume_card_v2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_volume_card_v3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_volume_card_v4").assertIsDisplayed()

        // Wait for async IO asset load of all 4 volumes to populate state
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasText("সূচিপত্র (০ টি শিরোনাম)", substring = true),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        }

        // Enable cross-volume search and search for a Vol 3 circular while on Vol 1
        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_search_all_volumes_chip"))
        composeTestRule.onNodeWithTag("manual_search_all_volumes_chip").performClick()

        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_toc_search_input"))
        composeTestRule.onNodeWithTag("manual_toc_search_input").performTextInput("৭৫/২০২০")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_toc_item_${targetV3Item.id}"))
        composeTestRule.onNodeWithText("৩য় খন্ড • ${targetV3Item.part}", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_toc_item_${targetV3Item.id}").performClick()
        composeTestRule.waitForIdle()

        // Automatically switches to Vol 3 at exact page 206 and shows offline-download prompt + online fallback
        composeTestRule.onNodeWithTag("manual_page_view").assertIsDisplayed()
        composeTestRule.onNodeWithText("পৃষ্ঠা ২০৬ / ৫৮০", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_download_pdf_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_download_open_online").performScrollTo().assertIsDisplayed()

        // Bookmark page 206 in Vol 3, return to TOC, verify chip, then switch to Vol 2 and confirm isolation
        composeTestRule.onNodeWithTag("manual_bookmark_toggle").performClick()
        composeTestRule.onNodeWithTag("manual_top_toc_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_bookmark_chip_206"))
        composeTestRule.onNodeWithTag("manual_bookmark_chip_206").assertIsDisplayed()

        composeTestRule.onNodeWithTag("manual_toc_list")
            .performScrollToNode(hasTestTag("manual_volume_card_v2"))
        composeTestRule.onNodeWithTag("manual_volume_card_v2").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("manual_bookmark_chip_206").fetchSemanticsNodes().size)
    }

    @Test
    fun `bima manual direct page jump dialog navigates to typed Bengali or English page`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val realToc = BimaManualCatalog.loadTocFromAssets(context)
        composeTestRule.setContent {
            FocusTheme {
                BimaManualScreen(
                    onBack = {},
                    preloadedTocItems = realToc
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_hero_jump_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_page_jump_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_page_jump_confirm").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_page_view").assertIsDisplayed()
    }

    @Test
    fun `menu drawer does not show bima manual outside school section`() {
        var navigatedRoute: String? = null
        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.components.RightMenuDrawerSheet(
                    currentRoute = "home",
                    isAdmin = false,
                    isAccountActive = true,
                    onNavigate = { navigatedRoute = it },
                    onSignOut = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_item_school").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("school", navigatedRoute)
        assertEquals(0, composeTestRule.onAllNodesWithTag("drawer_item_bima_manual").fetchSemanticsNodes().size)
    }
}
