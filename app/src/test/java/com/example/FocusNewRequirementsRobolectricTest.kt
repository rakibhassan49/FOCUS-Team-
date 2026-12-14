package com.example

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BookmarkedNewsEntity
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.SchoolTip
import com.example.data.model.SchoolTipReadReceipt
import com.example.data.model.UserProfile
import com.example.domain.backup.BackupBundle
import com.example.domain.backup.FocusBackupManager
import com.example.domain.policy.PolicyDetailField
import com.example.domain.policy.PolicySearchResult
import com.example.domain.time.BangladeshTime
import com.example.domain.update.ApkDownloadState
import com.example.domain.update.MandatoryUpdateEvaluation
import com.example.ui.components.ApkUpdateProgressDialog
import com.example.ui.components.MandatoryUpdateGateScreen
import com.example.ui.components.NotificationDetailDialog
import com.example.ui.components.RightMenuDrawerSheet
import com.example.ui.screens.AdminAdvanceScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.theme.FocusTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class FocusNewRequirementsRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `drawer update button reads update now and triggers direct update callback`() {
        var clickedUpdate = false

        composeTestRule.setContent {
            FocusTheme {
                RightMenuDrawerSheet(
                    currentRoute = "home",
                    isAdmin = false,
                    hasPendingAppUpdate = true,
                    onNavigate = {},
                    onCheckUpdate = { clickedUpdate = true },
                    onSignOut = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_update_app")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("আপডেট করুন", substring = true)
            .performClick()
        assertTrue(clickedUpdate)
    }

    @Test
    fun `notification detail dialog shows content and performs second step navigation on tap`() {
        var navigatedTargetRoute: String? = null
        val notif = NotificationItem(
            id = "n_tip_1",
            senderName = "অ্যাডমিন করিম",
            type = "SCHOOL_TIP",
            title = "নতুন টিপস: সফল ফলোআপ",
            body = "প্রতিদিন সকাল ১০টার মধ্যে চেক-ইন করুন।",
            targetRoute = "school_tip",
            targetId = "tip_1"
        )

        composeTestRule.setContent {
            FocusTheme {
                NotificationDetailDialog(
                    notification = notif,
                    onNavigateToTarget = { navigatedTargetRoute = it.targetRoute },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notif_detail_popup_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("নতুন টিপস: সফল ফলোআপ").assertIsDisplayed()
        composeTestRule.onNodeWithText("প্রেরক: অ্যাডমিন করিম").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notif_detail_popup_card").performClick()
        assertEquals("school_tip", navigatedTargetRoute)
    }

    @Test
    fun `apk update progress dialog displays downloading permission and installing states`() {
        val settings = AppSettings(
            latestVersionCode = 5L,
            latestVersionName = "2.2",
            releaseNotes = "অটো আপডেট যোগ হয়েছে",
            mandatoryUpdate = true
        )
        val eval = MandatoryUpdateEvaluation(
            isUpdatePending = true,
            isMandatory = true,
            isHardLocked = false,
            remainingDays = 5,
            announcedAtMs = 1_790_000_000_000L
        )
        var currentState: ApkDownloadState by mutableStateOf(
            ApkDownloadState.Downloading(5_000_000L, 10_000_000L, 50)
        )

        composeTestRule.setContent {
            FocusTheme {
                ApkUpdateProgressDialog(
                    appSettings = settings,
                    downloadState = currentState,
                    currentVersionName = "1.0",
                    mandatoryEval = eval,
                    onStartDownload = {},
                    onOpenInstallPermission = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("apk_update_downloading_box").assertIsDisplayed()
        composeTestRule.onNodeWithText("৫০%", substring = true).assertIsDisplayed()

        currentState = ApkDownloadState.AwaitingInstallPermission("/tmp/update.apk", "2.2")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("apk_update_permission_box").assertIsDisplayed()

        currentState = ApkDownloadState.Installing("ইনস্টল শুরু হচ্ছে...")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("apk_update_installing_box").assertIsDisplayed()
    }

    @Test
    fun `mandatory update lock screen renders after seven day expiration`() {
        val settings = AppSettings(
            latestVersionCode = 8L,
            latestVersionName = "3.0",
            releaseNotes = "জরুরি নিরাপত্তা আপডেট",
            mandatoryUpdate = true
        )
        val eval = MandatoryUpdateEvaluation(
            isUpdatePending = true,
            isMandatory = true,
            isHardLocked = true,
            remainingDays = 0,
            announcedAtMs = 1_780_000_000_000L
        )
        var started = false

        composeTestRule.setContent {
            FocusTheme {
                MandatoryUpdateGateScreen(
                    appSettings = settings,
                    downloadState = ApkDownloadState.Idle,
                    currentVersionName = "1.0",
                    mandatoryEval = eval,
                    onStartDownload = { started = true },
                    onOpenInstallPermission = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mandatory_update_lock_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("জরুরি অ্যাপ আপডেট প্রয়োজন").assertIsDisplayed()
        composeTestRule.onNodeWithTag("apk_update_start_download_btn").performClick()
        assertTrue(started)
    }

    @Test
    fun `admin tips submenu shows two by two grid and viewer read receipts`() {
        val todayIso = BangladeshTime.todayIso()
        val tips = listOf(
            SchoolTip(
                id = "tip_pub",
                title = "প্রকাশিত টিপস ১",
                details = "সফল বিক্রয়ের কৌশল",
                publishDateBdt = todayIso,
                isPublished = true,
                publishedAtBdt = "আজ"
            ),
            SchoolTip(
                id = "tip_sched",
                title = "ভবিষ্যৎ টিপস",
                details = "আগামী সপ্তাহের টিপস",
                publishDateBdt = "2099-01-01",
                isPublished = false
            )
        )
        val receipts = mapOf(
            "tip_pub" to listOf(
                SchoolTipReadReceipt(
                    tipId = "tip_pub",
                    uid = "u_reader",
                    userName = "জাহিদ হাসান",
                    email = "zahid@example.com",
                    phone = "01711112222",
                    seenAtBdt = "১২/১২/২০২৬, সকাল ১০:৩০"
                )
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                AdminAdvanceScreen(
                    isAdmin = true,
                    books = emptyList(),
                    tips = tips,
                    tipReadReceiptsByTipId = receipts,
                    allUsers = emptyList(),
                    currentCycleEndDay = 15,
                    onSaveBook = { _, _, _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tile_tips").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tips_menu_add").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_tips_menu_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_tips_menu_published").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_tips_menu_seen").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_seen_tip_tip_pub").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("জাহিদ হাসান").assertIsDisplayed()
    }

    @Test
    fun `admin all tips supports edit dialog update and delete confirmation`() {
        val todayIso = BangladeshTime.todayIso()
        val tip = SchoolTip(
            id = "tip_ed_1",
            title = "প্রাথমিক টিপস",
            details = "পুরনো বিস্তারিত তথ্য",
            publishDateBdt = todayIso,
            isPublished = true,
            staggerPerUser = true,
            userDeliveryDates = mapOf("u1" to todayIso, "u2" to "2099-01-01")
        )
        var updatedTitle: String? = null
        var deletedTipId: String? = null

        composeTestRule.setContent {
            FocusTheme {
                AdminAdvanceScreen(
                    isAdmin = true,
                    books = emptyList(),
                    tips = listOf(tip),
                    allUsers = emptyList(),
                    currentCycleEndDay = 15,
                    onSaveBook = { _, _, _, _, _, _, _ -> },
                    onUpdateTip = { _, newTitle, _, _, onDone ->
                        updatedTitle = newTitle
                        onDone()
                    },
                    onDeleteTip = { deletedTipId = it.id },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tile_tips").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tips_menu_all").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_all_tip_tip_ed_1").assertIsDisplayed()

        // Edit tip
        composeTestRule.onNodeWithTag("admin_tip_edit_tip_ed_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tip_edit_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_tip_edit_title").performTextInput(" আপডেট")
        composeTestRule.onNodeWithTag("admin_tip_edit_save").performClick()
        composeTestRule.waitForIdle()
        assertEquals("প্রাথমিক টিপস আপডেট", updatedTitle)

        // Delete tip
        composeTestRule.onNodeWithTag("admin_tip_delete_tip_ed_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tip_delete_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_tip_delete_confirm").performClick()
        composeTestRule.waitForIdle()
        assertEquals("tip_ed_1", deletedTipId)
    }

    @Test
    fun `admin app update form prefills default github url and submits mandatory toggle`() {
        var publishedMandatory: Boolean? = null

        composeTestRule.setContent {
            FocusTheme {
                AdminAdvanceScreen(
                    isAdmin = true,
                    books = emptyList(),
                    currentCycleEndDay = 15,
                    currentAppSettings = AppSettings(
                        latestVersionCode = 2L,
                        latestVersionName = "2.0",
                        previousVersionCode = 1L,
                        previousVersionName = "1.0",
                        updateUrl = AppSettings.DEFAULT_APP_UPDATE_URL
                    ),
                    onSaveBook = { _, _, _, _, _, _, _ -> },
                    onPublishAppUpdate = { _, _, _, _, _, mandatory ->
                        publishedMandatory = mandatory
                    },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tile_update").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_update_url").assertTextContains(AppSettings.DEFAULT_APP_UPDATE_URL, substring = true)
        composeTestRule.onNodeWithTag("admin_update_mandatory_switch").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("admin_publish_update_button").performScrollTo().performClick()
        assertEquals(true, publishedMandatory)
    }

    @Test
    fun `admin users directory supports search dashboard inspect and delete confirm`() {
        val users = listOf(
            UserProfile(
                id = "u_dir_1",
                uid = "u_dir_1",
                name = "কামাল উদ্দিন",
                email = "kamal@example.com",
                phone = "01812345678",
                leaderCode = "10002",
                designation = "UM",
                isActive = true
            )
        )
        var inspectedUid: String? = null
        var deletedUid: String? = null

        composeTestRule.setContent {
            FocusTheme {
                AdminAdvanceScreen(
                    isAdmin = true,
                    books = emptyList(),
                    allUsers = users,
                    currentCycleEndDay = 15,
                    onSaveBook = { _, _, _, _, _, _, _ -> },
                    onInspectUserDashboard = { inspectedUid = it.uid },
                    onDeleteUser = { deletedUid = it.uid },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_tile_users").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_users_search_input").performTextInput("কামাল")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_user_dashboard_u_dir_1").performClick()
        assertEquals("u_dir_1", inspectedUid)
        composeTestRule.onNodeWithTag("admin_user_delete_u_dir_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_confirm_delete_user_button").performClick()
        assertEquals("u_dir_1", deletedUid)
    }

    @Test
    fun `profile settings widget selector shows three styles and widget layouts have transparent backgrounds`() {
        composeTestRule.setContent {
            FocusTheme {
                ProfileSettingsScreen(
                    customRoutes = listOf("profile"),
                    isAdmin = false,
                    onUpdateCustomRoutes = {},
                    onResetDefault = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_widget_style_classic").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_widget_style_compact").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_widget_live_preview").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_widget_style_challenge").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val inflater = LayoutInflater.from(ctx)
        listOf(
            R.layout.focus_widget_layout,
            R.layout.focus_widget_compact_layout,
            R.layout.focus_widget_challenge_layout
        ).forEach { layoutId ->
            val root = inflater.inflate(layoutId, null)
            assertNotNull(root)
            val bg = root.background as? ColorDrawable
            assertNotNull("Expected ColorDrawable background on widget layout $layoutId", bg)
            assertEquals("Widget root must be fully transparent", Color.TRANSPARENT, bg!!.color)
            assertNotNull(root.findViewById(R.id.widget_headline))
            assertNotNull(root.findViewById(R.id.widget_today_work))
            assertNotNull(root.findViewById(R.id.widget_checkin_btn_container))
        }
    }

    @Test
    fun `backupManager round-trips full user bundle cleanly`() {
        val nowMs = 1_796_000_000_000L
        val bundle = BackupBundle(
            exportedAtEpochMs = nowMs,
            exportedAtBdt = "১২/১২/২০২৬, সকাল ১০:০০",
            ownerUid = "uid_alpha",
            userProfile = UserProfile(
                id = "uid_alpha",
                uid = "uid_alpha",
                name = "সাদিকুর রহমান",
                designation = "UM",
                leaderCode = "10005",
                isActive = true
            ),
            customBottomNavRoutes = listOf("team", "profile"),
            prospects = listOf(
                Prospect(
                    id = "p_orig_1",
                    ownerUid = "uid_alpha",
                    namePrimary = "আব্দুল করিম",
                    phones = listOf("01711223344"),
                    normalizedPhones = listOf("01711223344"),
                    createdDateBdt = "2026-12-10"
                )
            ),
            prospectHistories = mapOf(
                "p_orig_1" to listOf(
                    ProspectHistoryEvent(
                        id = "h_orig_1",
                        ownerUid = "uid_alpha",
                        eventType = "CALL",
                        description = "ফোনে কথা হয়েছে",
                        createdAtBdt = "১২/১২/২০২৬",
                        createdAt = Timestamp(Date(nowMs))
                    )
                )
            ),
            activityLogs = listOf(
                ActivityLog(
                    id = "a_orig_1",
                    actorUid = "uid_alpha",
                    prospectOwnerUid = "uid_alpha",
                    prospectId = "p_orig_1",
                    type = "CALL",
                    dateBdt = "2026-12-12",
                    note = "কথা হয়েছে",
                    createdAt = Timestamp(Date(nowMs))
                )
            ),
            attendanceRecords = listOf(
                AttendanceRecord(
                    id = "uid_alpha_2026-12-12",
                    uid = "uid_alpha",
                    dateBdt = "2026-12-12",
                    monthKey = "2026-12",
                    isCheckedIn = false,
                    totalMinutes = 120L
                )
            ),
            policySearchHistory = listOf(
                PolicySearchResult(
                    companyNameBn = "গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড",
                    companyNameEn = "Guardian Life Insurance Limited",
                    policyNumber = "123456",
                    dobIso = "1995-05-05",
                    holderName = "মোঃ হাসিব",
                    policyStatus = "Inforce",
                    fields = listOf(PolicyDetailField("স্ট্যাটাস", "Inforce")),
                    fetchedAtBdt = "১২/১২/২০২৬"
                )
            ),
            bookmarkedNews = listOf(
                BookmarkedNewsEntity(
                    link = "https://prothomalo.com/news-1",
                    title = "গার্ডিয়ান লাইফ সংবাদ",
                    sourceName = "প্রথম আলো",
                    publishedAt = "১২/১২/২০২৬",
                    summary = "সংক্ষিপ্ত",
                    isGuardianRelated = true,
                    savedAtEpochMs = nowMs
                )
            )
        )

        val json = FocusBackupManager.encodeBackupJson(bundle)
        val decodedRes = FocusBackupManager.decodeBackupJson(json)
        assertTrue(decodedRes.isSuccess)
        val decoded = decodedRes.getOrThrow()

        assertEquals("uid_alpha", decoded.ownerUid)
        assertEquals("সাদিকুর রহমান", decoded.userProfile?.name)
        assertEquals("10005", decoded.userProfile?.leaderCode)
        assertEquals(listOf("team", "profile"), decoded.customBottomNavRoutes)
        assertEquals(1, decoded.prospects.size)
        assertEquals("p_orig_1", decoded.prospects.first().id)
        assertEquals(1, decoded.prospectHistories["p_orig_1"]?.size)
        assertEquals(1, decoded.activityLogs.size)
        assertEquals(1, decoded.attendanceRecords.size)
        assertEquals(1, decoded.policySearchHistory.size)
        assertEquals(1, decoded.bookmarkedNews.size)
    }
}
