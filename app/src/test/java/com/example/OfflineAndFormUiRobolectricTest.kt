package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ActivityLogOfflineEntity
import com.example.data.local.ClientOfflineEntity
import com.example.data.local.FocusDatabase
import com.example.data.local.OfflineCacheEntity
import com.example.data.local.OfflineJsonCache
import com.example.data.local.ProspectHistoryOfflineEntity
import com.example.data.local.SyncStatus
import com.example.data.local.UserProfileOfflineEntity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.InventoryDistribution
import com.example.data.model.InventoryPayment
import com.example.data.model.InventoryStock
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.TeamMeeting
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusCommandHeader
import com.example.ui.components.FocusOutlinedDropdownField
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.screens.AddProspectScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProspectDetailScreen
import com.example.ui.screens.TeamDashboardScreen
import com.example.ui.theme.FocusTheme
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class OfflineAndFormUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `header anchors notification dropdown menu under bell icon and shows offline pending count`() {
        var expanded by mutableStateOf(false)
        var markedAllRead = false
        var deletedAll = false
        var clickedItemId: String? = null

        val notifications = listOf(
            NotificationItem(
                id = "n1",
                recipientUid = "u1",
                title = "নতুন ফলোআপ রিমাইন্ডার",
                body = "জামাল উদ্দিনকে আজ কল করুন",
                isRead = false
            ),
            NotificationItem(
                id = "n2",
                recipientUid = "u1",
                title = "টার্গেট আপডেট",
                body = "আজকের রিপোর্ট সম্পূর্ণ",
                isRead = true
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                FocusCommandHeader(
                    monthlyCommission = 12500.0,
                    unreadNotificationCount = 1,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isOnline = false,
                    pendingSyncCount = 3,
                    notifications = notifications,
                    isNotificationMenuExpanded = expanded,
                    onDismissNotificationMenu = { expanded = false },
                    onMarkAllNotificationsRead = { markedAllRead = true },
                    onDeleteAllNotifications = { deletedAll = true },
                    onNotificationItemClick = { clickedItemId = it.id },
                    onSearchToggle = {},
                    onSearchQueryChange = {},
                    onLogoClick = {},
                    onCommissionClick = {},
                    onNotificationClick = { expanded = !expanded },
                    onMenuClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("offline_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("৩টি তথ্য অপেক্ষমাণ", substring = true).assertIsDisplayed()

        // Tap notification icon -> anchored DropdownMenu opens
        composeTestRule.onNodeWithTag("header_notification_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("notif_anchor_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notif_mark_all_read").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(markedAllRead)

        composeTestRule.onNodeWithTag("notif_delete_all").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(deletedAll)

        composeTestRule.onNodeWithTag("notif_item_n1").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("n1", clickedItemId)
        assertFalse(expanded)
    }

    @Test
    fun `add prospect screen uses standardized floating labels and zero filler placeholders`() {
        composeTestRule.setContent {
            FocusTheme {
                AddProspectScreen(
                    onCheckDuplicatePhone = { null },
                    onSaveProspect = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("নাম", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("নাম (অন্য ভাষা)", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("মোবাইল নাম্বার", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("নাম (১)", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("নাম্বার ১", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("বয়স", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // Verify filler placeholders are absent
        composeTestRule.onNodeWithText("০১XXX-XXXXXX", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("বাছাই করুন").assertDoesNotExist()
        composeTestRule.onNodeWithText("তারিখ বাছুন").assertDoesNotExist()
        composeTestRule.onNodeWithText("নির্ধারণ করুন").assertDoesNotExist()
    }

    @Test
    fun `prospect detail screen renders standardized followup date and reminder dropdown labels`() {
        val prospect = Prospect(
            id = "p_form_1",
            namePrimary = "কামরুল হাসান",
            phones = listOf("01712345678"),
            status = "LEAD",
            reminderIntervalDays = 3L
        )

        composeTestRule.setContent {
            FocusTheme {
                ProspectDetailScreen(
                    prospect = prospect,
                    historyEvents = emptyList(),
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

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_followup_date_picker").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_reminder_dropdown").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ফলোআপ তারিখ", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("রিমাইন্ডার", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("নির্ধারণ করুন").assertDoesNotExist()
        composeTestRule.onNodeWithText("বাছাই করুন").assertDoesNotExist()
    }

    @Test
    fun `profile screen uses clean leader code label and standardized designation dropdown`() {
        val inactiveUser = UserProfile(
            id = "u_off",
            uid = "u_off",
            name = "তানভীর আহমেদ",
            designation = "FA",
            isActive = false
        )

        composeTestRule.setContent {
            FocusTheme {
                ProfileScreen(
                    user = inactiveUser,
                    ownProspects = emptyList(),
                    activityLogs = emptyList(),
                    onActivateLeaderCode = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onLogActivity = { _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_leader_code_input").assertIsDisplayed()
        composeTestRule.onNodeWithText("লিডার কোড", useUnmergedTree = true).assertIsDisplayed()

        // Switch to Profile tab ("প্রোফাইল")
        composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("প্রোফাইল") and androidx.compose.ui.test.hasClickAction())[0]
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_designation_dropdown").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("পদবী", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("বাছাই করুন").assertDoesNotExist()
    }

    @Test
    fun `offline json cache and room v5 database round-trip and track pending offline mutations`() {
        runBlocking {
        val users = listOf(
            UserProfile(
                id = "u1",
                uid = "u1",
                name = "মাহমুদ হাসান",
                designation = "UM",
                leaderCode = "10000",
                isActive = true
            )
        )
        val decodedUsers = OfflineJsonCache.decodeUsers(OfflineJsonCache.encodeUsers(users))
        assertEquals(1, decodedUsers.size)
        assertEquals("10000", decodedUsers.first().leaderCode)
        assertTrue(decodedUsers.first().isActive)

        val settings = AppSettings(
            id = "global",
            cycleEndDay = 15L,
            latestVersionCode = 5L,
            latestVersionName = "2.1",
            liveNoticeBanner = "জরুরি নোটিশ"
        )
        val decodedSettings = OfflineJsonCache.decodeAppSettings(OfflineJsonCache.encodeAppSettings(settings))
        assertNotNull(decodedSettings)
        assertEquals(5L, decodedSettings!!.latestVersionCode)
        assertEquals("জরুরি নোটিশ", decodedSettings.liveNoticeBanner)

        val attendance = listOf(
            AttendanceRecord(
                id = "u1_2026-12-04",
                uid = "u1",
                dateBdt = "2026-12-04",
                monthKey = "2026-12",
                isCheckedIn = true,
                totalMinutes = 95L
            )
        )
        val decodedAttendance = OfflineJsonCache.decodeAttendanceList(OfflineJsonCache.encodeAttendanceList(attendance))
        assertEquals(1, decodedAttendance.size)
        assertEquals(95L, decodedAttendance.first().totalMinutes)

        // Room v5 in-memory verification
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FocusDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val clientDao = db.clientOfflineDao()
            val profileDao = db.userProfileOfflineDao()
            val historyDao = db.prospectHistoryOfflineDao()
            val activityDao = db.activityLogOfflineDao()
            val cacheDao = db.offlineCacheDao()

            val prospect = Prospect(
                id = "offline_12345",
                ownerUid = "u1",
                ownerName = "মাহমুদ হাসান",
                namePrimary = "সাদিকুর রহমান",
                phones = listOf("01711000001"),
                normalizedPhones = listOf("01711000001"),
                status = "LEAD"
            )
            clientDao.upsert(ClientOfflineEntity.fromProspect(prospect, SyncStatus.PENDING_CREATE, 1000L))
            assertEquals(1, clientDao.observePendingCount("u1").first())
            assertEquals(1, clientDao.observeByOwner("u1").first().size)

            // Mark pending delete -> hidden from observeByOwner, appears in observePendingDeleteIds
            clientDao.markPendingDelete("offline_12345", 2000L)
            assertEquals(0, clientDao.observeByOwner("u1").first().size)
            assertEquals(listOf("offline_12345"), clientDao.observePendingDeleteIds("u1").first())
            assertEquals(1, clientDao.observePendingCount("u1").first())

            // Offline profile persistence & pending flag
            profileDao.upsert(
                UserProfileOfflineEntity.fromUserProfile(
                    users.first(),
                    isAdmin = true,
                    pendingProfileSync = true,
                    updatedAtEpochMs = 3000L
                )
            )
            assertEquals(1, profileDao.observePendingCount("u1").first())
            profileDao.markProfileSynced("u1", 4000L)
            assertEquals(0, profileDao.observePendingCount("u1").first())

            // History & activity offline ID remapping
            historyDao.upsert(
                ProspectHistoryOfflineEntity(
                    id = "offline_hist_1",
                    prospectId = "offline_12345",
                    ownerUid = "u1",
                    ancestorUidsJson = "[]",
                    actorUid = "u1",
                    actorName = "মাহমুদ হাসান",
                    actorRole = "UM",
                    eventType = "COMMENT",
                    description = "অফলাইন মন্তব্য",
                    createdAtBdt = "০৪-১২-২০২৬",
                    createdAtEpochMs = 5000L,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
            historyDao.remapProspectId("offline_12345", "cloud_999")
            val remappedHistory = historyDao.observeByProspect("cloud_999").first()
            assertEquals(1, remappedHistory.size)
            assertEquals("অফলাইন মন্তব্য", remappedHistory.first().description)

            activityDao.upsert(
                ActivityLogOfflineEntity(
                    id = "offline_act_1",
                    actorUid = "u1",
                    prospectOwnerUid = "u1",
                    prospectId = "offline_12345",
                    ancestorUidsJson = "[]",
                    type = "INVITE",
                    dateBdt = "2026-12-04",
                    minutes = 0L,
                    note = "নতুন ইনভাইট",
                    createdAtEpochMs = 5000L,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
            assertEquals(1, activityDao.observePendingCount("u1").first())

            cacheDao.upsert(OfflineCacheEntity("app_settings", OfflineJsonCache.encodeAppSettings(settings), 6000L))
            val cachedSettingsJson = cacheDao.getByKeyOnce("app_settings")?.jsonPayload.orEmpty()
            assertEquals("2.1", OfflineJsonCache.decodeAppSettings(cachedSettingsJson)?.latestVersionName)
        } finally {
            db.close()
        }
        }
    }

    @Test
    fun `empty FocusOutlinedTextField and Dropdown always float label in top border notch`() {
        composeTestRule.setContent {
            FocusTheme {
                Column(modifier = Modifier.padding(16.dp)) {
                    FocusOutlinedTextField(
                        value = "",
                        onValueChange = {},
                        label = { Text("শিরোনাম") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_outlined_field")
                    )
                    FocusOutlinedDropdownField(
                        label = "ধরন",
                        value = "",
                        options = listOf("মিটিং", "ট্রেনিং"),
                        onOptionSelected = {},
                        fieldTestTag = "empty_dropdown_field",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val fieldBounds = composeTestRule.onNodeWithTag("empty_outlined_field").fetchSemanticsNode().boundsInRoot
        val labelBounds = composeTestRule.onNodeWithText("শিরোনাম", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected empty field label to float on top border (label.top=${labelBounds.top}, field.top=${fieldBounds.top})",
            labelBounds.top <= fieldBounds.top + (fieldBounds.height * 0.35f)
        )

        val dropBounds = composeTestRule.onNodeWithTag("empty_dropdown_field").fetchSemanticsNode().boundsInRoot
        val dropLabelBounds = composeTestRule.onNodeWithText("ধরন", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected empty dropdown label to float on top border",
            dropLabelBounds.top <= dropBounds.top + (dropBounds.height * 0.35f)
        )
    }

    @Test
    fun `profile targets hide all manual plus buttons and show automatic totals`() {
        val activeUser = UserProfile(
            id = "u_active",
            uid = "u_active",
            name = "নাদিম মাহমুদ",
            designation = "FA",
            leaderCode = "10000",
            isActive = true
        )
        val today = BangladeshTime.todayIso()
        val autoLogs = listOf(
            ActivityLog(id = "a1", actorUid = "u_active", type = "TRAINING", dateBdt = today),
            ActivityLog(id = "a2", actorUid = "u_active", type = "BOOK_READING", dateBdt = today, minutes = 12L)
        )

        composeTestRule.setContent {
            FocusTheme {
                ProfileScreen(
                    user = activeUser,
                    ownProspects = listOf(Prospect(id = "p1", ownerUid = "u_active", createdDateBdt = today)),
                    activityLogs = autoLogs,
                    onActivateLeaderCode = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("যোগ করুন").assertDoesNotExist()
        composeTestRule.onNodeWithTag("profile_target_invite_value").assertTextContains("১", substring = true)
        composeTestRule.onNodeWithTag("profile_target_training_value").assertTextContains("১", substring = true)
        composeTestRule.onNodeWithTag("profile_target_book_value").assertTextContains("১২", substring = true)
    }

    @Test
    fun `team meetings section displays team members creates meetings for audiences and handles join`() {
        val leader = UserProfile(id = "u_ldr", uid = "u_ldr", name = "লিডার করিম", designation = "AM", isActive = true)
        val member1 = UserProfile(id = "u_m1", uid = "u_m1", name = "সদস্য রাশেদ", designation = "FA", uplineUid = "u_ldr", ancestorUids = listOf("u_ldr"), isActive = true)
        val directory = listOf(
            UserDirectoryEntry(uid = "u_m1", name = "সদস্য রাশেদ", designation = "FA", isActive = true),
            UserDirectoryEntry(uid = "u_ext", name = "বাহিরের নাসির", designation = "UM", isActive = true)
        )
        val meeting = TeamMeeting(
            id = "m_1",
            title = "সাপ্তাহিক টিম মিটিং",
            meetingType = "MEETING",
            dateBdt = "2026-12-06",
            timeBdt = "সকাল ১০:০০",
            audienceType = "MY_TEAM",
            organizerUid = "u_ldr",
            organizerName = "লিডার করিম",
            organizerDesignation = "AM",
            participantUids = listOf("u_ldr", "u_m1")
        )

        var joinedId: String? = null
        var createdTitle: String? = null
        var createdAudience: String? = null

        composeTestRule.setContent {
            FocusTheme {
                TeamDashboardScreen(
                    currentUser = leader,
                    allDownlines = listOf(member1),
                    teamProspects = emptyList(),
                    teamAttendance = emptyList(),
                    teamActivityLogs = emptyList(),
                    cycleEndDay = 15,
                    searchQuery = "",
                    observeMemberAttendance = { emptyFlow() },
                    onProspectClick = {},
                    onCallRequested = {},
                    onSendAttendanceNudge = {},
                    onUpdateDownlineTargets = { _, _ -> },
                    onBack = {},
                    allDirectoryUsers = directory,
                    meetings = listOf(meeting),
                    onCreateMeeting = { title, _, _, _, _, _, _, audience, _, onDone ->
                        createdTitle = title
                        createdAudience = audience
                        onDone()
                    },
                    onJoinMeeting = { joinedId = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("team_meetings_tile").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // টিমের সকল সদস্য section must be hidden; meeting card & Join button displayed
        composeTestRule.onNodeWithText("টিমের সকল সদস্য", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("সাপ্তাহিক টিম মিটিং").assertIsDisplayed()
        composeTestRule.onNodeWithTag("join_meeting_m_1").performClick()
        assertEquals("m_1", joinedId)

        // Open Create Meeting dialog & verify all 4 audience choices
        composeTestRule.onNodeWithTag("team_create_meeting_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("meeting_title_input").performTextInput("নতুন প্রশিক্ষণ")
        composeTestRule.onNodeWithTag("meeting_audience_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(
            2,
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("টিম মেম্বার")).fetchSemanticsNodes().size
        )
        composeTestRule.onNodeWithText("টিম মেম্বার এবং টিম লিডার").assertIsDisplayed()
        composeTestRule.onNodeWithText("নির্বাচিত সদস্য").assertIsDisplayed()
        composeTestRule.onNodeWithText("সকলেই").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("submit_meeting_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("নতুন প্রশিক্ষণ", createdTitle)
        assertEquals("ALL_USERS", createdAudience)
    }

    @Test
    fun `notification dropdown quick join button triggers meeting join directly`() {
        var expanded by mutableStateOf(true)
        var joinedMeetingId: String? = null
        val meetingNotif = NotificationItem(
            id = "nm1",
            recipientUid = "u1",
            type = "MEETING",
            title = "নতুন মিটিং আমন্ত্রণ",
            body = "সকাল ১০টায় জয়েন করুন",
            targetRoute = "meeting",
            targetId = "m_notif_1",
            isRead = false
        )

        composeTestRule.setContent {
            FocusTheme {
                FocusCommandHeader(
                    monthlyCommission = 0.0,
                    unreadNotificationCount = 1,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isOnline = true,
                    pendingSyncCount = 0,
                    notifications = listOf(meetingNotif),
                    isNotificationMenuExpanded = expanded,
                    onDismissNotificationMenu = { expanded = false },
                    onQuickJoinMeetingNotification = { joinedMeetingId = it.targetId },
                    onSearchToggle = {},
                    onSearchQueryChange = {},
                    onLogoClick = {},
                    onCommissionClick = {},
                    onNotificationClick = { expanded = !expanded },
                    onMenuClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notif_join_meeting_m_notif_1").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("m_notif_1", joinedMeetingId)
        assertFalse(expanded)
    }

    @Test
    fun `right drawer shows policy search entry and PolicySearchScreen uses Bengali dropdown shows saved result on recent tap and re-searches via button`() {
        var navigatedRoute: String? = null
        val searchedCalls = mutableListOf<Triple<String, String, String>>()
        var collectedAfterVerify = false
        var dismissedVerify = false

        var currentUiState by mutableStateOf<com.example.domain.policy.PolicySearchUiState>(
            com.example.domain.policy.PolicySearchUiState.Idle
        )
        var showDrawerOnly by mutableStateOf(true)

        val sampleResult = com.example.domain.policy.PolicySearchResult(
            companyNameBn = "গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড",
            companyNameEn = "Guardian Life Insurance Limited",
            policyNumber = "900112233",
            dobIso = "1996-10-16",
            holderName = "মোঃ হাসিবুল ইসলাম",
            policyStatus = "Inforce",
            fields = listOf(
                com.example.domain.policy.PolicyDetailField("বীমা অঙ্ক (Sum Assured)", "300000"),
                com.example.domain.policy.PolicyDetailField("প্রিমিয়াম", "14500")
            ),
            paymentFields = listOf(
                com.example.domain.policy.PolicyDetailField("প্রিমিয়াম", "14500")
            ),
            paymentTables = listOf(
                com.example.domain.policy.PolicyPaymentTable(
                    title = "পেমেন্ট ও জমার তথ্য",
                    headers = listOf("তারিখ", "রসিদ নং", "পরিমাণ"),
                    rows = listOf(listOf("2026-10-10", "MR-1029", "14500"))
                )
            ),
            fetchedAtBdt = "১২/১১/২০২৬, বিকাল ০৪:১৫"
        )

        val twelveRecents = listOf(sampleResult) + (1..11).map { idx ->
            sampleResult.copy(
                policyNumber = "9001122${33 + idx}",
                holderName = "পলিসিহোল্ডার #$idx"
            )
        }

        composeTestRule.setContent {
            FocusTheme {
                if (showDrawerOnly) {
                    com.example.ui.components.RightMenuDrawerSheet(
                        currentRoute = "home",
                        isAdmin = false,
                        onNavigate = { navigatedRoute = it },
                        onSignOut = {}
                    )
                } else {
                    com.example.ui.screens.PolicySearchScreen(
                        companies = com.example.domain.policy.IdraInsuranceCatalog.DEFAULT_COMPANIES,
                        uiState = currentUiState,
                        recentSearches = twelveRecents,
                        isOnline = true,
                        onSearch = { c, p, d ->
                            searchedCalls.add(Triple(c.id, p, d))
                        },
                        onCollectVerificationResult = { collectedAfterVerify = true },
                        onDismissVerification = { dismissedVerify = true },
                        onSelectRecentSearch = { currentUiState = com.example.domain.policy.PolicySearchUiState.Success(it) },
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_item_policy_search").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("policy_search", navigatedRoute)

        showDrawerOnly = false
        composeTestRule.waitForIdle()

        // Header info banner must NOT be shown
        composeTestRule.onNodeWithText("আইডিআরএ লাইভ পলিসি অনুসন্ধান").assertDoesNotExist()

        // Default company must be Bengali only (no English Guardian text in dropdown)
        composeTestRule.onNodeWithTag("policy_search_company_dropdown")
            .assertTextContains("গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড", substring = true)
        composeTestRule.onNodeWithText("Guardian Life Insurance Limited", substring = true).assertDoesNotExist()

        // Recent search list strictly shows only latest 10 items (item #11 and #12 are omitted)
        composeTestRule.onNodeWithTag("policy_recent_item_900112233").assertExists()
        composeTestRule.onNodeWithTag("policy_recent_item_900112242").assertExists()
        composeTestRule.onNodeWithTag("policy_recent_item_900112243").assertDoesNotExist()
        composeTestRule.onNodeWithTag("policy_recent_item_900112244").assertDoesNotExist()

        // Direct DOB text entry auto-inserts '/' and submits exact ISO date
        composeTestRule.onNodeWithTag("policy_search_number_input").performTextInput("887766")
        composeTestRule.onNodeWithTag("policy_search_dob_input").performTextInput("১৬১০১৯৯৬")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("policy_search_dob_input")
            .assertTextContains("১৬/১০/১৯৯৬", substring = true)
        composeTestRule.onNodeWithTag("policy_search_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(Triple("guardian_life", "887766", "1996-10-16"), searchedCalls.last())
        assertEquals(1, searchedCalls.size)

        // Tap recent search card -> immediately shows saved result card WITHOUT firing live search yet
        composeTestRule.onNodeWithTag("policy_recent_item_900112233").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, searchedCalls.size)
        composeTestRule.onNodeWithTag("policy_search_result_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_payment_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_result_action_row").performScrollTo().assertIsDisplayed()

        // 3x3 single-row side-by-side layout with exact labels: "পলিসি", "পেমেন্ট", "আবারও অনুসন্ধান"
        val policyBtnNode = composeTestRule.onNodeWithTag("policy_download_jpeg_button").assertIsDisplayed()
        val paymentBtnNode = composeTestRule.onNodeWithTag("policy_download_payment_jpeg_button").assertIsDisplayed()
        val researchBtnNode = composeTestRule.onNodeWithTag("policy_result_research_button").assertIsDisplayed()
        policyBtnNode.assertTextContains("পলিসি", substring = true)
        paymentBtnNode.assertTextContains("পেমেন্ট", substring = true)
        researchBtnNode.assertTextContains("আবারও অনুসন্ধান", substring = true)

        val policyBounds = policyBtnNode.getBoundsInRoot()
        val paymentBounds = paymentBtnNode.getBoundsInRoot()
        val researchBounds = researchBtnNode.getBoundsInRoot()
        assertTrue("Expected policy & payment buttons on same row", kotlin.math.abs(policyBounds.top.value - paymentBounds.top.value) < 4f)
        assertTrue("Expected payment & re-search buttons on same row", kotlin.math.abs(paymentBounds.top.value - researchBounds.top.value) < 4f)
        assertTrue("Expected left-to-right 3-column order", policyBounds.left < paymentBounds.left && paymentBounds.left < researchBounds.left)

        // Dedicated "আবারও অনুসন্ধান" button inside result card triggers live re-search
        researchBtnNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, searchedCalls.size)
        assertEquals(Triple("guardian_life", "900112233", "1996-10-16"), searchedCalls.last())

        // Dedicated refresh button on recent card also triggers live re-search
        composeTestRule.onNodeWithTag("policy_recent_research_900112233").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(3, searchedCalls.size)
        assertEquals(Triple("guardian_life", "900112233", "1996-10-16"), searchedCalls.last())

        // Trigger NeedsVerification -> interactive verification dialog displays with collect button
        currentUiState = com.example.domain.policy.PolicySearchUiState.NeedsVerification(
            "আইডিআরএ পোর্টালে ক্যাপচা যাচাই প্রয়োজন।"
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("policy_verification_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_verification_collect_button").performClick()
        assertTrue(collectedAfterVerify)
        composeTestRule.onNodeWithTag("policy_verification_cancel_button").performClick()
        assertTrue(dismissedVerify)

        // Switching to another company works and submits recent prefilled fields
        currentUiState = com.example.domain.policy.PolicySearchUiState.Idle
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("policy_search_company_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("জীবন বীমা কর্পোরেশন", substring = true).assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("policy_search_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(Triple("jiban_bima", "900112233", "1996-10-16"), searchedCalls.last())
    }

    @Test
    fun `idraResultParser extracts paymentTables merges results caps 10 recents in cache and exports landscape JPEGs`() {
        runBlocking {
            val query = com.example.domain.policy.PolicySearchQuery(
                company = com.example.domain.policy.IdraInsuranceCatalog.GUARDIAN_LIFE,
                policyNumber = "GL123456",
                dobIso = "1992-05-10"
            )

            val apiSuccess = """
                {
                  "success": true,
                  "data": {
                    "policyNumber": "GL123456",
                    "policyHolderName": "মোঃ করিম উদ্দিন",
                    "policyStatus": "Inforce",
                    "sumAssured": "500000",
                    "premiumAmount": "12500",
                    "nextDueDate": "2026-12-30",
                    "paymentHistory": [
                      {"receiptNo": "PR-001", "paymentDate": "2026-06-15", "amount": "12500", "status": "Paid"},
                      {"receiptNo": "PR-002", "paymentDate": "2026-09-15", "amount": "12500", "status": "Paid"}
                    ]
                  }
                }
            """.trimIndent()

            val foundOutcome = com.example.domain.policy.IdraResultParser.parseApiJson(
                jsonText = apiSuccess,
                query = query,
                fetchedAtBdt = "১০/১১/২০২৬, সকাল ১০:০০",
                fetchedAtEpochMs = 1762747200000L
            )
            assertTrue(foundOutcome is com.example.domain.policy.IdraPortalParseOutcome.Found)
            val result = (foundOutcome as com.example.domain.policy.IdraPortalParseOutcome.Found).result
            assertEquals("মোঃ করিম উদ্দিন", result.holderName)
            assertEquals("Inforce", result.policyStatus)
            assertEquals("GL123456", result.policyNumber)
            assertTrue(result.fields.any { it.label == "বীমা অঙ্ক (Sum Assured)" && it.value == "500000" })
            assertTrue(result.hasPaymentInfo)
            assertEquals(1, result.paymentTables.size)
            assertEquals(2, result.paymentTables.first().rows.size)

            // Merge with extra DOM details preserves both fields & tables
            val extraDom = com.example.domain.policy.PolicySearchResult(
                companyNameBn = result.companyNameBn,
                companyNameEn = result.companyNameEn,
                policyNumber = result.policyNumber,
                dobIso = result.dobIso,
                holderName = result.holderName,
                policyStatus = result.policyStatus,
                fields = listOf(com.example.domain.policy.PolicyDetailField("নমিনি", "সালমা আক্তার")),
                fetchedAtBdt = result.fetchedAtBdt,
                fetchedAtEpochMs = result.fetchedAtEpochMs
            )
            val merged = com.example.domain.policy.IdraResultParser.mergeFoundResults(listOf(result, extraDom))
            assertTrue(merged.fields.any { it.label == "নমিনি" && it.value == "সালমা আক্তার" })
            assertEquals(1, merged.paymentTables.size)

            // Offline cache preserves paymentFields & paymentTables and enforces 10-item cap
            val twelveMerged = (1..12).map { idx ->
                merged.copy(policyNumber = "GL12345$idx", holderName = "সদস্য $idx")
            }
            val encoded = OfflineJsonCache.encodePolicySearchHistory(twelveMerged)
            val decoded = OfflineJsonCache.decodePolicySearchHistory(encoded)
            assertEquals(10, decoded.size)
            assertEquals("সদস্য 1", decoded.first().holderName)
            assertEquals("সদস্য 10", decoded.last().holderName)
            assertEquals(merged.fields.size, decoded.first().fields.size)
            assertEquals(merged.paymentTables.size, decoded.first().paymentTables.size)
            assertEquals(2, decoded.first().paymentTables.first().rows.size)

            // Landscape JPEG bitmap rendering strictly satisfies width > height
            val policyBitmap = com.example.domain.policy.PolicyJpegExporter.renderLandscapePolicyBitmap(
                result = merged,
                paymentOnly = false
            )
            assertTrue(
                "Expected landscape policy bitmap width > height, got ${policyBitmap.width}x${policyBitmap.height}",
                policyBitmap.width > policyBitmap.height
            )

            val paymentBitmap = com.example.domain.policy.PolicyJpegExporter.renderLandscapePolicyBitmap(
                result = merged,
                paymentOnly = true
            )
            assertTrue(
                "Expected landscape payment bitmap width > height, got ${paymentBitmap.width}x${paymentBitmap.height}",
                paymentBitmap.width > paymentBitmap.height
            )

            val context = ApplicationProvider.getApplicationContext<Context>()
            val exportedPolicy = com.example.domain.policy.PolicyJpegExporter.exportPolicyJpeg(context, merged)
            assertTrue("Expected policy JPEG export success: ${exportedPolicy.exceptionOrNull()}", exportedPolicy.isSuccess)
            assertTrue(exportedPolicy.getOrThrow().widthPx > exportedPolicy.getOrThrow().heightPx)

            val exportedPayment = com.example.domain.policy.PolicyJpegExporter.exportPaymentJpeg(context, merged)
            assertTrue("Expected payment JPEG export success: ${exportedPayment.exceptionOrNull()}", exportedPayment.isSuccess)
            assertTrue(exportedPayment.getOrThrow().widthPx > exportedPayment.getOrThrow().heightPx)

            val apiNotFound = """{"success": false, "message": "No record found for this policy"}"""
            val emptyOutcome = com.example.domain.policy.IdraResultParser.parseApiJson(apiNotFound, query)
            assertTrue(emptyOutcome is com.example.domain.policy.IdraPortalParseOutcome.NotFound)

            val domCaptcha = """{"pairs": [], "errorText": "", "hasCaptcha": true, "hasOtpInput": false, "visibleText": "Please solve captcha"}"""
            val captchaOutcome = com.example.domain.policy.IdraResultParser.parseDomSnapshot(domCaptcha, query)
            assertTrue(captchaOutcome is com.example.domain.policy.IdraPortalParseOutcome.NeedsVerification)
        }
    }

    @Test
    fun `profile header shows settings icon and ProfileSettingsScreen customizes 3 to 5 bottom bar items`() {
        var openedSettings = false
        var showSettingsScreen by mutableStateOf(false)
        var customRoutes by mutableStateOf(listOf("profile"))

        composeTestRule.setContent {
            FocusTheme {
                if (!showSettingsScreen) {
                    com.example.ui.screens.ProfileScreen(
                        user = UserProfile(
                            uid = "u1",
                            name = "আরিফ হোসেন",
                            designation = "FA"
                        ),
                        ownProspects = emptyList(),
                        activityLogs = emptyList(),
                        onActivateLeaderCode = {},
                        onUpdateProfile = { _, _, _, _, _, _, _ -> },
                        onOpenSettings = { openedSettings = true },
                        onBack = {}
                    )
                } else {
                    com.example.ui.screens.ProfileSettingsScreen(
                        customRoutes = customRoutes,
                        isAdmin = false,
                        onUpdateCustomRoutes = { customRoutes = it },
                        onResetDefault = { customRoutes = com.example.domain.navigation.BottomNavConfig.DEFAULT_CUSTOM_ROUTES },
                        onBack = { showSettingsScreen = false }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_settings_button").assertIsDisplayed().performClick()
        assertTrue(openedSettings)

        showSettingsScreen = true
        composeTestRule.waitForIdle()

        // Slots 1 & 2 are fixed inside preview bar
        composeTestRule.onNodeWithTag("settings_fixed_slot_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_fixed_slot_add_prospect").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_custom_slot_0").assertIsDisplayed()

        // Obsolete labels are removed
        composeTestRule.onNodeWithText("স্থায়ী বাটন (পরিবর্তনযোগ্য নয়)").assertDoesNotExist()
        composeTestRule.onNodeWithText("মেনু থেকে বাটন যোগ করুন (সর্বোচ্চ ৫টি)").assertDoesNotExist()

        // Tapping profile slot when only 3 buttons exist shows destination picker without remove button
        composeTestRule.onNodeWithTag("settings_custom_slot_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_remove_slot_0").assertDoesNotExist()
        composeTestRule.onNodeWithText("বন্ধ করুন").performClick()
        composeTestRule.waitForIdle()

        // Add 4th button via '+' icon inside bar: policy_search
        composeTestRule.onNodeWithTag("settings_add_bottom_slot_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_menu_pick_policy_search").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("profile", "policy_search"), customRoutes)

        // Add 5th button via '+' icon: team -> '+' disappears at max 5
        composeTestRule.onNodeWithTag("settings_add_bottom_slot_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_menu_pick_team").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("profile", "policy_search", "team"), customRoutes)
        composeTestRule.onNodeWithTag("settings_add_bottom_slot_button").assertDoesNotExist()

        // Tap slot 1 (policy_search) and remove it -> back to 4 total items and '+' reappears
        composeTestRule.onNodeWithTag("settings_custom_slot_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_remove_slot_1").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("profile", "team"), customRoutes)
        composeTestRule.onNodeWithTag("settings_add_bottom_slot_button").assertIsDisplayed()

        // Reset button next to header restores default 3-button layout
        composeTestRule.onNodeWithTag("settings_reset_bottom_nav_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("profile"), customRoutes)

        // Backup & Restore card and actions are visible
        composeTestRule.onNodeWithTag("settings_backup_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_create_backup_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_restore_backup_button").assertIsDisplayed()
    }

    @Test
    fun `inactive user drawer marks non-calculator and non-policy-search options locked while allowing calculator and policy search`() {
        val clickedRoutes = mutableListOf<String>()
        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.components.RightMenuDrawerSheet(
                    currentRoute = "profile",
                    isAdmin = false,
                    isAccountActive = false,
                    onNavigate = { clickedRoutes.add(it) },
                    onSignOut = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Calculator & Policy Search must NOT show lock badges
        composeTestRule.onNodeWithTag("drawer_lock_calculator", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("drawer_lock_policy_search", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("drawer_lock_profile", useUnmergedTree = true).assertDoesNotExist()

        // Locked items like team, dashboard, school must show lock badge
        composeTestRule.onNodeWithTag("drawer_item_team").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("drawer_lock_team", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("drawer_item_calculator").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("drawer_item_policy_search").performScrollTo().performClick()
        assertEquals(listOf("calculator", "policy_search"), clickedRoutes)
    }

    @Test
    fun `profile targets strictly cap plan show, proposal complete, and policy sale to 1 per unique prospect`() {
        val todayIso = BangladeshTime.todayIso()
        val activeUser = UserProfile(
            uid = "u1",
            name = "তারেক রহমান",
            email = "tarek@example.com",
            leaderCode = "10000",
            isActive = true
        )
        // Even if prospect counts or activity logs contain > 1 entries for the same prospect,
        // a single prospect contributes at most 1 Plan Show, 1 Proposal Complete, and 1 Policy Sale.
        val singleProspect = Prospect(
            id = "p_single",
            ownerUid = "u1",
            namePrimary = "রহিম উদ্দিন",
            status = "CUSTOMER",
            planShownCount = 4L,
            proposalCompletedCount = 3L,
            createdDateBdt = todayIso,
            convertedDateBdt = todayIso
        )
        val duplicateLogs = listOf(
            ActivityLog(id = "l1", actorUid = "u1", prospectId = "p_single", type = "PLAN_SHOWN", dateBdt = todayIso),
            ActivityLog(id = "l2", actorUid = "u1", prospectId = "p_single", type = "PLAN_SHOWN", dateBdt = todayIso),
            ActivityLog(id = "l3", actorUid = "u1", prospectId = "p_single", type = "PROPOSAL_COMPLETE", dateBdt = todayIso),
            ActivityLog(id = "l4", actorUid = "u1", prospectId = "p_single", type = "PROPOSAL_COMPLETE", dateBdt = todayIso)
        )

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.ProfileScreen(
                    user = activeUser,
                    ownProspects = listOf(singleProspect),
                    activityLogs = duplicateLogs,
                    onActivateLeaderCode = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("১ / ৫ জন").assertIsDisplayed()
        composeTestRule.onNodeWithText("১ / ২ টি").assertIsDisplayed()
        composeTestRule.onNodeWithText("১ / ১ টি").assertIsDisplayed()
        composeTestRule.onNodeWithText("১ / ৩ টি").assertIsDisplayed()
    }

    @Test
    fun `edit prospect screen filters policy number to digits only and formats DOB with auto slash`() {
        var savedPolicyNo = ""
        var savedHolderDob = ""
        val sample = Prospect(
            id = "p_edit",
            ownerUid = "u1",
            namePrimary = "নাজমুল হক",
            phones = listOf("01711223344"),
            normalizedPhones = listOf("01711223344"),
            status = "PROPOSAL_COMPLETE"
        )

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.EditProspectScreen(
                    prospect = sample,
                    onCheckDuplicatePhone = { null },
                    onSaveEdits = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, policyNo, _, _, _, _, _, holderDob, _, _, _ ->
                        savedPolicyNo = policyNo
                        savedHolderDob = holderDob
                    },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("edit_policy_number_input").performScrollTo().performTextInput("AB-123456")
        composeTestRule.onNodeWithTag("edit_holder_dob_input").performScrollTo().performTextInput("16101996")
        composeTestRule.onNodeWithTag("edit_prospect_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("123456", savedPolicyNo)
        assertEquals("1996-10-16", savedHolderDob)
    }

    @Test
    fun `FocusBackupManager round-trips complete user data and clamps caps`() {
        val bundle = com.example.domain.backup.BackupBundle(
            exportedAtEpochMs = 1_796_500_000_000L,
            exportedAtBdt = "০৬/১২/২০২৬, ২০:০০",
            ownerUid = "uid_123",
            userProfile = UserProfile(
                uid = "uid_123",
                name = "করিম উদ্দিন",
                designation = "UM",
                branch = "ঢাকা",
                leaderCode = "10005",
                isActive = true,
                customTargets = com.example.data.model.TargetConfig(invite = 8).toMap()
            ),
            customBottomNavRoutes = listOf("profile", "policy_search", "team"),
            prospects = listOf(
                Prospect(
                    id = "p_1",
                    ownerUid = "uid_123",
                    namePrimary = "সাদিকুর রহমান",
                    phones = listOf("01711000111"),
                    normalizedPhones = listOf("01711000111"),
                    status = "CUSTOMER",
                    planShownCount = 5L,
                    proposalCompletedCount = 4L
                )
            ),
            prospectHistories = mapOf(
                "p_1" to listOf(
                    com.example.data.model.ProspectHistoryEvent(
                        id = "h_2",
                        ownerUid = "uid_123",
                        eventType = "STATUS",
                        description = "দ্বিতীয় ধাপ",
                        createdAtBdt = "০৬/১২/২০২৬, ১০:১০",
                        createdAt = com.google.firebase.Timestamp(java.util.Date(1_796_400_100_000L))
                    ),
                    com.example.data.model.ProspectHistoryEvent(
                        id = "h_1",
                        ownerUid = "uid_123",
                        eventType = "CREATED",
                        description = "প্রথম ধাপ",
                        createdAtBdt = "০৬/১২/২০২৬, ১০:০০",
                        createdAt = com.google.firebase.Timestamp(java.util.Date(1_796_400_000_000L))
                    )
                )
            ),
            activityLogs = listOf(
                ActivityLog(
                    id = "a_1",
                    actorUid = "uid_123",
                    prospectOwnerUid = "uid_123",
                    prospectId = "p_1",
                    type = "CALL",
                    dateBdt = "2026-12-06",
                    note = "ফোন করা হয়েছে"
                )
            ),
            attendanceRecords = listOf(
                AttendanceRecord(
                    id = "uid_123_2026-12-06",
                    uid = "uid_123",
                    dateBdt = "2026-12-06",
                    monthKey = "2026-12",
                    totalMinutes = 120L
                )
            ),
            behaviorCoachJson = org.json.JSONObject().apply { put("streak", 7) },
            policySearchHistory = listOf(
                com.example.domain.policy.PolicySearchResult(
                    companyNameBn = "গার্ডিয়ান লাইফ",
                    companyNameEn = "Guardian Life",
                    policyNumber = "123456",
                    dobIso = "1996-10-16",
                    holderName = "সাদিকুর রহমান",
                    policyStatus = "Active",
                    fields = listOf(com.example.domain.policy.PolicyDetailField("পলিসি", "123456"))
                )
            ),
            bookmarkedNews = listOf(
                com.example.data.local.BookmarkedNewsEntity(
                    link = "https://example.com/news/1",
                    title = "বীমা সংবাদ",
                    sourceName = "প্রথম আলো",
                    publishedAt = "আজ",
                    summary = "সারাংশ",
                    isGuardianRelated = true,
                    savedAtEpochMs = 1_796_500_000_000L
                )
            )
        )

        val json = com.example.domain.backup.FocusBackupManager.encodeBackupJson(bundle)
        val decodedRes = com.example.domain.backup.FocusBackupManager.decodeBackupJson(json)
        assertTrue(decodedRes.isSuccess)

        val decoded = decodedRes.getOrThrow()
        assertEquals("uid_123", decoded.ownerUid)
        assertEquals("করিম উদ্দিন", decoded.userProfile?.name)
        assertEquals(listOf("profile", "policy_search", "team"), decoded.customBottomNavRoutes)
        assertEquals(1, decoded.prospects.size)
        assertEquals(1L, decoded.prospects.first().planShownCount)
        assertEquals(1L, decoded.prospects.first().proposalCompletedCount)
        assertEquals(listOf("h_1", "h_2"), decoded.prospectHistories["p_1"]?.map { it.id })
        assertEquals(1, decoded.activityLogs.size)
        assertEquals(1, decoded.attendanceRecords.size)
        assertEquals(7, decoded.behaviorCoachJson?.optInt("streak"))
        assertEquals(1, decoded.policySearchHistory.size)
        assertEquals(1, decoded.bookmarkedNews.size)

        assertTrue(com.example.domain.backup.FocusBackupManager.decodeBackupJson("").isFailure)
        assertTrue(com.example.domain.backup.FocusBackupManager.decodeBackupJson("""{"appId":"OTHER"}""").isFailure)
    }

    @Test
    fun `meeting join window allows joining only 15 mins before start in BDT and supports long-press delete and links`() {
        val startBdt = java.time.ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, BangladeshTime.ZONE_DHAKA)
        val tooEarly = startBdt.minusMinutes(20)
        val exactOpen = startBdt.minusMinutes(15)
        val afterOpen = startBdt.minusMinutes(10)

        val statusEarly = BangladeshTime.evaluateMeetingJoinWindow("2026-12-10", "10:00", "সকাল ১০:০০", tooEarly)
        assertTrue(!statusEarly.canJoin)
        assertTrue(statusEarly.reasonBn.contains("১৫ মিনিট আগে"))

        val statusExact = BangladeshTime.evaluateMeetingJoinWindow("2026-12-10", "10:00", "সকাল ১০:০০", exactOpen)
        assertTrue(statusExact.canJoin)

        val statusAfter = BangladeshTime.evaluateMeetingJoinWindow("2026-12-10", "", "সকাল ১০:০০", afterOpen)
        assertTrue(statusAfter.canJoin)

        val nowPlusTwoHours = BangladeshTime.nowZoned().plusHours(2)
        val futureDateIso = BangladeshTime.formatDateIso(nowPlusTwoHours.toLocalDate())
        val futureTime24 = "${nowPlusTwoHours.hour.toString().padStart(2, '0')}:${nowPlusTwoHours.minute.toString().padStart(2, '0')}"

        val organizer = UserProfile(id = "u_org", uid = "u_org", name = "আয়োজক হামিদ", designation = "BM", isActive = true)
        val futureMeeting = TeamMeeting(
            id = "m_future",
            title = "ভবিষ্যৎ মিটিং",
            meetingType = "MEETING",
            dateBdt = futureDateIso,
            timeBdt = BangladeshTime.formatZonedTimeBn(nowPlusTwoHours),
            startTime24 = futureTime24,
            placeOrLink = "https://meet.google.com/abc-defg-hij",
            audienceType = "TEAM_AND_LEADERS",
            organizerUid = "u_org",
            organizerName = "আয়োজক হামিদ",
            organizerDesignation = "BM",
            participantUids = listOf("u_org")
        )
        var deletedMeetingId: String? = null

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.TeamMeetingsSection(
                    currentUser = organizer,
                    teamMembers = emptyList(),
                    allDirectoryUsers = emptyList(),
                    meetings = listOf(futureMeeting),
                    isAdmin = false,
                    onCreateMeeting = { _, _, _, _, _, _, _, _, _, _ -> },
                    onJoinMeeting = {},
                    onDeleteMeeting = { deletedMeetingId = it.id }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("টিম মেম্বার এবং টিম লিডার").assertIsDisplayed()
        composeTestRule.onNodeWithTag("meeting_link_m_future").assertIsDisplayed()
        composeTestRule.onNodeWithTag("join_meeting_m_future").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("meeting_wait_notice_m_future", useUnmergedTree = true).assertIsDisplayed()

        // Long press opens confirm delete dialog for organizer
        composeTestRule.onNodeWithTag("meeting_card_m_future")
            .performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("meeting_delete_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("m_future", deletedMeetingId)
    }

    @Test
    fun `inventory supports multiple extra fields, long-press deletes, and interactive recipient and payer reports`() {
        val leader = UserProfile(uid = "u_ldr", name = "লিডার", designation = "AM", isActive = true)
        val stock1 = InventoryStock(
            id = "st_1",
            ownerUid = "u_ldr",
            name = "অফিস প্যাড",
            totalQuantity = 10,
            remainingQuantity = 5,
            unitPrice = 100.0,
            extraFields = listOf(
                mapOf("label" to "রঙ", "value" to "নীল"),
                mapOf("label" to "সাইজ", "value" to "A4")
            ),
            createdAtBdt = "০৫/১২/২০২৬, সকাল ১০:০০"
        )
        val dist1 = InventoryDistribution(
            id = "d_1",
            ownerUid = "u_ldr",
            stockId = "st_1",
            itemName = "অফিস প্যাড",
            recipientUid = "u_r1",
            recipientName = "রাশেদ",
            quantity = 2,
            unitPrice = 100.0,
            totalAmount = 200.0,
            paidAmount = 200.0,
            remainingAmount = 0.0,
            extraFields = listOf(mapOf("label" to "রঙ", "value" to "নীল")),
            distributedAtBdt = "০৬/১২/২০২৬, সকাল ১১:০০"
        )
        val payment1 = InventoryPayment(
            id = "pay_1",
            ownerUid = "u_ldr",
            recipientUid = "u_r1",
            recipientName = "রাশেদ",
            amountPaid = 300.0, // 100 excess!
            allocations = listOf(mapOf("distributionId" to "d_1", "itemName" to "অফিস প্যাড", "appliedAmount" to 200.0)),
            paidAtBdt = "০৬/১২/২০২৬, দুপুর ২:০০"
        )

        var addedExtras: List<com.example.data.model.InventoryExtraField> = emptyList()
        var deletedStockId: String? = null

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.InventoryScreen(
                    currentUser = leader,
                    teamMembers = emptyList(),
                    stockList = listOf(stock1),
                    distributions = listOf(dist1),
                    payments = listOf(payment1),
                    onAddStock = { _, _, _, _, extras, onDone ->
                        addedExtras = extras
                        onDone()
                    },
                    onDistributeStock = { _, _, _, _, _, _, onDone -> onDone() },
                    onRecordPayment = { _, _, _, _ -> },
                    onDeleteStock = { deletedStockId = it.id },
                    onBack = {}
                )
            }
        }

        // Navigate to Report -> বিতরণ মূল্য -> রাশেদ -> verifies excess (বেশি আছে)
        composeTestRule.onNodeWithText("রিপোর্ট").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("বিতরণ মূল্য").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("report_dist_recipient_u_r1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("কত টাকা বেশি আছে").assertIsDisplayed()
        composeTestRule.onNodeWithText("১০০৳", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("রঙ: নীল").assertIsDisplayed()

        // Go back to Report Grid -> জমা -> রাশেদ -> date history
        composeTestRule.onNodeWithContentDescription("ফিরে যান").performClick()
        composeTestRule.onNodeWithContentDescription("ফিরে যান").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("জমা").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("report_payer_u_r1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inv_payment_card_pay_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("০৬/১২/২০২৬, দুপুর ২:০০").assertIsDisplayed()

        // Navigate back to Inventory Grid -> স্টক -> long press delete + Add multi extra fields
        composeTestRule.onNodeWithContentDescription("ফিরে যান").performClick()
        composeTestRule.onNodeWithContentDescription("ফিরে যান").performClick()
        composeTestRule.onNodeWithContentDescription("ফিরে যান").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("স্টক").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("সাইজ: A4").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inv_stock_card_st_1").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inv_confirm_delete_stock").performClick()
        composeTestRule.waitForIdle()
        assertEquals("st_1", deletedStockId)

        composeTestRule.onNodeWithTag("inv_add_stock_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stock_name_input").performTextInput("ব্যাগ")
        composeTestRule.onNodeWithText("পরিমাণ").performTextInput("3")
        composeTestRule.onNodeWithTag("inv_extra_label_0").performScrollTo().performTextInput("রঙ")
        composeTestRule.onNodeWithTag("inv_extra_value_0").performScrollTo().performTextInput("কালো")
        composeTestRule.onNodeWithTag("inv_add_extra_field_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inv_extra_label_1").performScrollTo().performTextInput("কোড")
        composeTestRule.onNodeWithTag("inv_extra_value_1").performScrollTo().performTextInput("B-12")
        composeTestRule.onNodeWithTag("stock_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, addedExtras.size)
        assertEquals("B-12", addedExtras[1].value)
    }

    @Test
    fun `policy search receipt view button triggers detail popup and preserves receiptDetails in cache and JPEG`() {
        val sampleResult = com.example.domain.policy.PolicySearchResult(
            companyNameBn = "গার্ডিয়ান লাইফ",
            companyNameEn = "Guardian Life",
            policyNumber = "GL987654",
            dobIso = "1996-10-16",
            holderName = "সাইফুল ইসলাম",
            policyStatus = "Inforce",
            fields = listOf(
                com.example.domain.policy.PolicyDetailField("পলিসিহোল্ডারের নাম", "সাইফুল ইসলাম")
            ),
            paymentTables = listOf(
                com.example.domain.policy.PolicyPaymentTable(
                    title = "পেমেন্ট ও জমার তথ্য",
                    headers = listOf("রিসিপ্ট নাম্বার", "তারিখ", "অ্যামাউন্ট", "তথ্য পাস"),
                    rows = listOf(listOf("RCP-991", "16/10/2026", "15000", "ভিউ")),
                    receiptDetails = listOf(
                        com.example.domain.policy.PolicyReceiptDetail(
                            rowIndex = 0,
                            receiptNumber = "RCP-991",
                            date = "16/10/2026",
                            amount = "15000",
                            fields = listOf(
                                com.example.domain.policy.PolicyDetailField("রিসিপ্ট নাম্বার", "RCP-991"),
                                com.example.domain.policy.PolicyDetailField("পেমেন্ট মাধ্যম", "bKash")
                            ),
                            actionHref = "/receipt/991"
                        )
                    )
                )
            )
        )

        var viewedTableIdx = -1
        var viewedRowIdx = -1
        var activeDetail by mutableStateOf<com.example.domain.policy.PolicyReceiptDetail?>(null)

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.PolicySearchScreen(
                    companies = com.example.domain.policy.IdraInsuranceCatalog.DEFAULT_COMPANIES,
                    uiState = com.example.domain.policy.PolicySearchUiState.Success(sampleResult),
                    recentSearches = emptyList(),
                    isOnline = true,
                    onSearch = { _, _, _ -> },
                    selectedReceiptDetail = activeDetail,
                    onViewReceiptDetail = { tIdx, rIdx ->
                        viewedTableIdx = tIdx
                        viewedRowIdx = rIdx
                        activeDetail = sampleResult.paymentTables[tIdx].receiptDetails[rIdx]
                    },
                    onDismissReceiptDetail = { activeDetail = null },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("policy_receipt_view_0_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, viewedTableIdx)
        assertEquals(0, viewedRowIdx)
        composeTestRule.onNodeWithTag("policy_receipt_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("bKash").performScrollTo().assertIsDisplayed()

        // Verify OfflineJsonCache round-trip & landscape payment JPEG with receipt details
        val encoded = OfflineJsonCache.encodePolicySearchHistory(listOf(sampleResult))
        val decoded = OfflineJsonCache.decodePolicySearchHistory(encoded)
        assertEquals(1, decoded.first().paymentTables.first().receiptDetails.size)
        assertEquals("bKash", decoded.first().paymentTables.first().receiptDetails.first().fields[1].value)

        val paymentBitmap = com.example.domain.policy.PolicyJpegExporter.renderLandscapePolicyBitmap(
            result = sampleResult,
            paymentOnly = true
        )
        assertTrue(paymentBitmap.width > paymentBitmap.height)
    }

    @Test
    fun `challenge drawer entry exists and ChallengeScreen supports self 90-day start and leader custom challenge`() {
        val leader = UserProfile(uid = "u_leader", name = "লিডার করিম", designation = "UM", isActive = true)
        val member = UserProfile(uid = "u_mem", name = "সদস্য রফিক", designation = "FA", uplineUid = "u_leader", ancestorUids = listOf("u_leader"), isActive = true)
        var startedStartIso: String? = null
        var assignedConfig: com.example.data.model.ChallengeConfig? = null

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.ChallengeScreen(
                    currentUser = leader,
                    downlines = listOf(member),
                    ownProspects = emptyList(),
                    teamProspects = emptyList(),
                    ownActivityLogs = emptyList(),
                    teamActivityLogs = emptyList(),
                    onStartSelfChallenge = { startedStartIso = it },
                    onStopSelfChallenge = {},
                    onAssignDownlineChallenge = { _, cfg -> assignedConfig = cfg },
                    onStopDownlineChallenge = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Default start date is tomorrow in BDT & 90 days badge is shown
        composeTestRule.onNodeWithTag("challenge_self_duration_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("challenge_self_start_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(com.example.domain.challenge.ChallengeEngine.defaultStartDateIso(), startedStartIso)

        // Switch to Team Member Challenge tab and assign a custom challenge
        composeTestRule.onNodeWithTag("challenge_tab_team").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_assign_btn_u_mem").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("leader_challenge_mode_custom").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("leader_challenge_duration_input").performTextReplacement("60")
        composeTestRule.onNodeWithTag("leader_challenge_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(com.example.domain.challenge.ChallengeEngine.MODE_CUSTOM, assignedConfig?.mode)
        assertEquals(60, assignedConfig?.durationDays)
        assertTrue(assignedConfig?.assignedByLeader == true)

        // Verify OfflineJsonCache preserves activeChallenge cleanly across JSON round-trip
        val stdConfig = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = com.example.domain.challenge.ChallengeEngine.defaultStartDateIso(),
            createdByUid = "u_leader",
            createdByName = "লিডার করিম"
        )
        val encoded = OfflineJsonCache.encodeUsers(listOf(leader.copy(activeChallenge = stdConfig.toMap())))
        val decoded = OfflineJsonCache.decodeUsers(encoded)
        val parsed = decoded.first().parsedChallengeConfig()
        assertTrue(parsed.isActive)
        assertEquals(1800, parsed.totalProspects)
        assertEquals(15, parsed.totalTeamMember)
    }

    @Test
    fun `profile screen hides default targets card and shows challenge report card when challenge is active`() {
        val activeChallenge = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = BangladeshTime.todayIso(),
            createdByUid = "u_p1",
            createdByName = "নাবিল"
        )
        var userState by mutableStateOf(
            UserProfile(
                uid = "u_p1",
                name = "নাবিল",
                designation = "FA",
                isActive = true,
                activeChallenge = emptyMap()
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.ProfileScreen(
                    user = userState,
                    ownProspects = emptyList(),
                    activityLogs = emptyList(),
                    onActivateLeaderCode = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onBack = {},
                    onOpenChallenge = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Without challenge -> default targets card visible, challenge card absent
        composeTestRule.onNodeWithTag("profile_default_targets_card").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("profile_challenge_report_card").assertCountEquals(0)

        // Activate challenge -> default targets card hidden, daily target box & "বিস্তারিত রিপোর্ট দেখুন" visible!
        userState = userState.copy(activeChallenge = activeChallenge.toMap())
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("profile_default_targets_card").assertCountEquals(0)
        composeTestRule.onNodeWithTag("profile_challenge_report_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_challenge_current_day_badge").performScrollTo().assertTextContains("আজ চ্যালেঞ্জের ১ম দিন", substring = true)
        composeTestRule.onNodeWithTag("profile_challenge_daily_targets_box").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_open_challenge_button").performScrollTo().assertTextContains("বিস্তারিত রিপোর্ট দেখুন", substring = true)
    }

    @Test
    fun `right menu drawer displays challenge entry with active day badge and ChallengeScreen shows current day headline`() {
        val activeCfg = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = BangladeshTime.todayIso(),
            createdByUid = "u_c1",
            createdByName = "নাবিল"
        )
        val badge = com.example.domain.challenge.ChallengeEngine.currentDayShortBadgeBn(activeCfg)
        var navigatedRoute: String? = null

        composeTestRule.setContent {
            FocusTheme {
                Column {
                    com.example.ui.components.RightMenuDrawerSheet(
                        currentRoute = "home",
                        isAdmin = false,
                        isAccountActive = true,
                        challengeDayBadge = badge,
                        onNavigate = { navigatedRoute = it },
                        onSignOut = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_item_challenge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("drawer_item_challenge").assertTextContains("১ম দিন", substring = true)
        composeTestRule.onNodeWithTag("drawer_challenge_day_badge", useUnmergedTree = true).assertTextContains("১ম দিন", substring = true)
        composeTestRule.onNodeWithTag("drawer_item_challenge").performClick()
        assertEquals("challenge", navigatedRoute)
    }

    @Test
    fun `active ChallengeScreen displays prominent current day banner and interactive 1d 7d 1m total past-day graphs`() {
        // Started 5 days ago in BDT -> today is 6th day, 5 past days completed (partial month < 30 days)
        val today = BangladeshTime.todayDate()
        val fiveDaysAgo = today.minusDays(5L)
        val fiveDaysAgoIso = BangladeshTime.formatDateIso(fiveDaysAgo)
        val day1Iso = BangladeshTime.formatDateIso(fiveDaysAgo)
        val day5Iso = BangladeshTime.formatDateIso(today.minusDays(1L))
        val todayIso = BangladeshTime.formatDateIso(today)

        val activeCfg = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = fiveDaysAgoIso,
            createdByUid = "u_c2",
            createdByName = "করিম"
        )
        val activeUser = UserProfile(
            uid = "u_c2",
            name = "করিম",
            designation = "FA",
            isActive = true,
            activeChallenge = activeCfg.toMap()
        )
        val prospects = listOf(
            Prospect(id = "p_d1", ownerUid = "u_c2", status = "PROSPECT", createdDateBdt = day1Iso),
            Prospect(id = "p_d5", ownerUid = "u_c2", status = "CUSTOMER", createdDateBdt = day5Iso, convertedDateBdt = day5Iso),
            Prospect(id = "p_today_excl", ownerUid = "u_c2", status = "PROSPECT", createdDateBdt = todayIso)
        )

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.ChallengeScreen(
                    currentUser = activeUser,
                    downlines = emptyList(),
                    ownProspects = prospects,
                    teamProspects = emptyList(),
                    ownActivityLogs = emptyList(),
                    teamActivityLogs = emptyList(),
                    onStartSelfChallenge = {},
                    onStopSelfChallenge = {},
                    onAssignDownlineChallenge = { _, _ -> },
                    onStopDownlineChallenge = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_current_day_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("challenge_current_day_badge").assertTextContains("আজ চ্যালেঞ্জের ৬ষ্ঠ দিন", substring = true)
        composeTestRule.onNodeWithTag("challenge_today_title").assertTextContains("৬ষ্ঠ দিন", substring = true)

        // Scroll to Graph Report Card and verify 1d / 7d / 1m / all filters + partial month caption
        composeTestRule.onNodeWithTag("challenge_active_report_list")
            .performScrollToNode(hasTestTag("challenge_graph_report_card"))
        composeTestRule.onNodeWithTag("challenge_report_graph_canvas").assertIsDisplayed()

        // Switch to এক মাস -> since only 5 past days exist (< 30), shows all 5 days with partial month note
        composeTestRule.onNodeWithTag("challenge_graph_range_one_month").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_graph_range_caption").assertTextContains("১ মাস পূর্ণ না হওয়ায়", substring = true)

        // Switch to একদিন -> shows single latest past day chart (only past day 5, not today!)
        composeTestRule.onNodeWithTag("challenge_graph_range_one_day").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_graph_range_caption").assertTextContains("৫ম দিন", substring = true)
        composeTestRule.onNodeWithTag("challenge_graph_total_prospects").assertTextContains("১ / ৩০ টি", substring = true)

        // Switch to সর্বমোট -> excludes today's p_today_excl, so total past prospects == 2
        composeTestRule.onNodeWithTag("challenge_graph_range_all_total").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_graph_total_prospects").assertTextContains("২ / ১৫০ টি", substring = true)

        // Scroll to Past Daily Inspector & pick 1st past day via chip
        composeTestRule.onNodeWithTag("challenge_active_report_list")
            .performScrollToNode(hasTestTag("challenge_past_daily_report_card"))
        composeTestRule.onNodeWithTag("challenge_past_day_chip_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_past_day_prospects").assertTextContains("১ / ৩০ টি", substring = true)

        // Scroll to Completed Months section -> shows empty message since 1st month hasn't ended yet
        composeTestRule.onNodeWithTag("challenge_active_report_list")
            .performScrollToNode(hasTestTag("challenge_completed_months_section"))
        composeTestRule.onNodeWithTag("challenge_completed_months_empty").assertIsDisplayed()
    }

    @Test
    fun `policy search hides payment section and button when absent and renders exact receipt sheet when present`() {
        val noPayResult = com.example.domain.policy.PolicySearchResult(
            companyNameBn = "গার্ডিয়ান লাইফ",
            companyNameEn = "Guardian Life Insurance Limited",
            policyNumber = "452918",
            dobIso = "1996-10-16",
            holderName = "মোঃ রাকিব",
            policyStatus = "Lapsed",
            fields = listOf(
                com.example.domain.policy.PolicyDetailField("পলিসি নাম্বার", "452918"),
                com.example.domain.policy.PolicyDetailField("পরিশোধিত প্রিমিয়াম", "BDT 6,079.00")
            ),
            paymentFields = emptyList(),
            paymentTables = emptyList()
        )
        assertFalse(noPayResult.hasPaymentInfo)

        var currentUiState by mutableStateOf<com.example.domain.policy.PolicySearchUiState>(
            com.example.domain.policy.PolicySearchUiState.Success(noPayResult)
        )
        var activeReceipt by mutableStateOf<com.example.domain.policy.PolicyReceiptDetail?>(null)

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.PolicySearchScreen(
                    companies = com.example.domain.policy.IdraInsuranceCatalog.DEFAULT_COMPANIES,
                    uiState = currentUiState,
                    recentSearches = emptyList(),
                    isOnline = true,
                    onSearch = { _, _, _ -> },
                    selectedReceiptDetail = activeReceipt,
                    onViewReceiptDetail = { tIdx, rIdx ->
                        val res = (currentUiState as? com.example.domain.policy.PolicySearchUiState.Success)?.result
                        activeReceipt = res?.paymentTables?.getOrNull(tIdx)?.receiptDetails?.firstOrNull { it.rowIndex == rIdx }
                    },
                    onDismissReceiptDetail = { activeReceipt = null },
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("policy_search_result_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_payment_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("policy_download_payment_jpeg_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("policy_download_jpeg_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_result_research_button").assertIsDisplayed()

        // Verify exportPaymentJpeg fails cleanly when no payment info exists
        val context = ApplicationProvider.getApplicationContext<Context>()
        val noPayExport = runBlocking {
            com.example.domain.policy.PolicyJpegExporter.exportPaymentJpeg(context, noPayResult)
        }
        assertTrue(noPayExport.isFailure)

        // Now switch to a policy WITH full structured Guardian receipt
        val officialReceipt = com.example.domain.policy.PolicyReceiptDetail(
            rowIndex = 0,
            receiptNumber = "2261115095321",
            date = "15-11-2026",
            amount = "20,154.00",
            officeName = "Dhulivita Area Office",
            policyNumber = "543324",
            orNumber = "2261115095321",
            receiptDate = "15-11-2026",
            installmentNo = "1 - 1 F",
            holderName = "NAZMA KHATUN",
            holderAddress = "VIIL: PALASHBARI, PO: ASHULIA, PS: SAVAR, DIS: DHAKA.",
            riskDate = "15-11-2026",
            planAndTerm = "(04 - 12)",
            sumAssured = "184,000.00",
            paymentMode = "Yly",
            premiumRate = "20,154.00",
            bmPrNo = "2261115095321",
            nextDueDate = "28-10-2027",
            adjustedInstallments = "1",
            totalPremium = "20,154.00",
            grandTotal = "20,154.00",
            companyName = "Guardian Life Insurance Limited",
            companyEmail = "guardian@idra.org.bd",
            companyWeb = "www.guardianlife.com.bd",
            actionHref = "https://e-service.idra.org.bd/customer-portal/life-receipt/52883896"
        )
        val withReceiptResult = com.example.domain.policy.PolicySearchResult(
            companyNameBn = "গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড",
            companyNameEn = "Guardian Life Insurance Limited",
            policyNumber = "543324",
            dobIso = "1988-01-01",
            holderName = "NAZMA KHATUN",
            policyStatus = "Inforce",
            fields = listOf(com.example.domain.policy.PolicyDetailField("পলিসি নাম্বার", "543324")),
            paymentTables = listOf(
                com.example.domain.policy.PolicyPaymentTable(
                    title = "পেমেন্ট ও জমার তথ্য",
                    headers = listOf("রিসিপ্ট নাম্বার", "তারিখ", "অ্যামাউন্ট", "তথ্য পাস"),
                    rows = listOf(listOf("2261115095321", "15-11-2026", "20,154.00", "ভিউ")),
                    receiptDetails = listOf(officialReceipt)
                )
            )
        )
        assertTrue(withReceiptResult.hasPaymentInfo)
        currentUiState = com.example.domain.policy.PolicySearchUiState.Success(withReceiptResult)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("policy_payment_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_download_payment_jpeg_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("policy_receipt_view_0_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("policy_receipt_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("premium_receipt_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("প্রিমিয়াম রশিদ").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dhulivita Area Office").assertIsDisplayed()
        composeTestRule.onNodeWithText("বাৎসরিক").assertIsDisplayed()
        composeTestRule.onNodeWithText("(বিশ হাজার এক শত চুয়ান্ন টাকা মাত্র)").assertIsDisplayed()

        val receiptExport = runBlocking {
            com.example.domain.policy.PolicyJpegExporter.exportReceiptJpeg(context, withReceiptResult, officialReceipt)
        }
        assertTrue("Expected receipt JPEG export success: ${receiptExport.exceptionOrNull()}", receiptExport.isSuccess)
        assertTrue(receiptExport.getOrThrow().widthPx > receiptExport.getOrThrow().heightPx)
    }

    @Test
    fun `idraParser excludes empty 452918 placeholder row and parses authentic IDRA receipt HTML`() {
        val query452918 = com.example.domain.policy.PolicySearchQuery(
            company = com.example.domain.policy.IdraInsuranceCatalog.GUARDIAN_LIFE,
            policyNumber = "452918",
            dobIso = "1996-10-16"
        )
        val domJson452918 = """
            {
              "pairs": [
                {"label": "Policy No", "value": "452918"},
                {"label": "Policy Holder", "value": "মোঃ রাকিব"},
                {"label": "Paid Installments", "value": "1"},
                {"label": "Paid Premium", "value": "BDT 6,079.00"}
              ],
              "tables": [
                {
                  "title": "পেমেন্ট ও জমার তথ্য",
                  "headers": ["ক্রমিক", "রিসিপ্ট নং", "তারিখ", "পরিমাণ", "স্ট্যাটাস", "তথ্য পাস"],
                  "rows": [
                    ["কোনো পেমেন্ট তথ্য পাওয়া যায়নি।"]
                  ]
                }
              ],
              "errorText": "",
              "hasCaptcha": false,
              "hasOtpInput": false,
              "visibleText": "Policy No 452918 কোনো পেমেন্ট তথ্য পাওয়া যায়নি।"
            }
        """.trimIndent()
        val parsed452918 = com.example.domain.policy.IdraResultParser.parseDomSnapshot(domJson452918, query452918)
        assertTrue(parsed452918 is com.example.domain.policy.IdraPortalParseOutcome.Found)
        val res452918 = (parsed452918 as com.example.domain.policy.IdraPortalParseOutcome.Found).result
        assertFalse(res452918.hasPaymentInfo)
        assertTrue(res452918.paymentTables.isEmpty())

        val receiptHtml = """
            <div class="company-header">
              <img src="/uploads/company_logo/company_1777545460_69f330f441390.png" alt="Logo"/>
              <h2>Guardian Life Insurance Limited</h2>
              <p>Email: guardian@idra.org.bd Web: www.guardianlife.com.bd</p>
            </div>
            <table class="meta-table">
              <tr><td>Serial No</td><td>:</td><td></td></tr>
              <tr><td>Office</td><td>:</td><td>Dhulivita Area Office</td></tr>
              <tr><td>Policy No</td><td>:</td><td>543324</td></tr>
              <tr><td>OR No</td><td>:</td><td>2261115095321</td></tr>
              <tr><td>Date</td><td>:</td><td>15-11-2026</td></tr>
              <tr><td>Installment No</td><td>:</td><td>1 - 1 F</td></tr>
            </table>
            <table class="policy-table">
              <tr>
                <th>Name & Address</th>
                <th>Risk Date</th>
                <th>Plan & Term</th>
                <th>Due Date</th>
              </tr>
              <tr>
                <td rowspan="3">NAZMA KHATUN<br/>VIIL: PALASHBARI, PO: ASHULIA, PS: SAVAR, DIS: DHAKA.</td>
                <td>15-11-2026</td>
                <td>(04 - 12)</td>
                <td></td>
              </tr>
              <tr>
                <th>Sum Assured</th>
                <th>Mode</th>
                <th>Premium</th>
              </tr>
              <tr>
                <td>184,000.00</td>
                <td>Yly</td>
                <td>20,154.00</td>
              </tr>
            </table>
            <table class="amount-table">
              <tr>
                <td>BM/PR No</td><td>:</td><td>2261115095321</td>
                <td>Adjusted Installments</td><td>:</td><td>1</td>
              </tr>
              <tr>
                <td>Next Due Date</td><td>:</td><td>28-10-2027</td>
                <td>Total Premium</td><td>:</td><td>20,154.00</td>
              </tr>
              <tr>
                <td></td><td></td><td></td>
                <td>Grand Total</td><td>:</td><td>20,154.00</td>
              </tr>
            </table>
        """.trimIndent()
        val parsedReceipt = com.example.domain.policy.IdraResultParser.parseReceiptDetailFromHtml(
            html = receiptHtml,
            rowIndex = 0,
            headers = listOf("রিসিপ্ট নাম্বার", "তারিখ", "অ্যামাউন্ট"),
            rowCells = listOf("2261115095321", "15-11-2026", "20,154.00"),
            actionHref = "https://e-service.idra.org.bd/customer-portal/life-receipt/52883896"
        )
        assertNotNull(parsedReceipt)
        assertEquals("Dhulivita Area Office", parsedReceipt!!.officeName)
        assertEquals("543324", parsedReceipt.policyNumber)
        assertEquals("2261115095321", parsedReceipt.orNumber)
        assertEquals("1 - 1 F", parsedReceipt.installmentNo)
        assertEquals("NAZMA KHATUN", parsedReceipt.holderName)
        assertTrue(parsedReceipt.holderAddress.contains("PALASHBARI"))
        assertEquals("184,000.00", parsedReceipt.sumAssured)
        assertEquals("Yly", parsedReceipt.paymentMode)
        assertEquals("28-10-2027", parsedReceipt.nextDueDate)
        assertEquals("20,154.00", parsedReceipt.grandTotal)
    }

    @Test
    fun `profile screen displays running challenge badge and golden trophy strictly above 85 percent`() {
        val activeChallenge = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = BangladeshTime.todayIso(),
            createdByUid = "u_trophy",
            createdByName = "নাবিল"
        )
        var userState by mutableStateOf(
            UserProfile(
                uid = "u_trophy",
                name = "নাবিল",
                designation = "FA",
                isActive = true,
                activeChallenge = activeChallenge.toMap(),
                challengeStats = com.example.data.model.ChallengeStats(
                    bestProgressPct = 85.0,
                    trophyEarned = false
                ).toMap()
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                ProfileScreen(
                    user = userState,
                    ownProspects = emptyList(),
                    activityLogs = emptyList(),
                    onActivateLeaderCode = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onBack = {},
                    onOpenChallenge = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Running challenge badge visible; 85.0% does NOT earn Golden Trophy
        composeTestRule.onNodeWithTag("profile_challenge_running_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_challenge_running_badge").assertTextContains("চ্যালেঞ্জ চলমান", substring = true)
        composeTestRule.onAllNodesWithTag("profile_challenge_golden_trophy").assertCountEquals(0)

        // After completing > 85% (e.g. 88.5%) -> lifetime Golden Trophy badge renders on Profile
        userState = userState.copy(
            activeChallenge = emptyMap(),
            challengeStats = com.example.data.model.ChallengeStats(
                bestProgressPct = 88.5,
                trophyEarned = true,
                completedChallengesCount = 1,
                qualifyingChallengesCount = 1
            ).toMap()
        )
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("profile_challenge_running_badge").assertCountEquals(0)
        composeTestRule.onNodeWithTag("profile_challenge_golden_trophy").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_challenge_golden_trophy").assertTextContains("৮৮.৫%", substring = true)
    }

    @Test
    fun `challenge screen displays dual progress bars, intelligence card, carryover notice, and compact stop icon`() {
        val today = BangladeshTime.todayDate()
        val twoDaysAgoIso = BangladeshTime.formatDateIso(today.minusDays(2L))
        val stdCfg = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = twoDaysAgoIso,
            createdByUid = "u_intel",
            createdByName = "তারেক"
        )
        val user = UserProfile(
            uid = "u_intel",
            name = "তারেক",
            designation = "FA",
            isActive = true,
            activeChallenge = stdCfg.toMap(),
            challengeStats = com.example.data.model.ChallengeStats(
                startStopHistory = listOf(
                    "START|${twoDaysAgoIso}|SELF",
                    "STOP|${twoDaysAgoIso}|1%",
                    "START|${twoDaysAgoIso}|SELF"
                ),
                toggleCount30d = 3
            ).toMap()
        )
        var stopped = false

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.ChallengeScreen(
                    currentUser = user,
                    downlines = emptyList(),
                    ownProspects = emptyList(),
                    teamProspects = emptyList(),
                    ownActivityLogs = emptyList(),
                    teamActivityLogs = emptyList(),
                    onStartSelfChallenge = {},
                    onStopSelfChallenge = { stopped = true },
                    onAssignDownlineChallenge = { _, _ -> },
                    onStopDownlineChallenge = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Hero card: days summary + second success % bar + compact icon stop button
        composeTestRule.onNodeWithTag("challenge_days_progress_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("challenge_success_progress_text").assertTextContains("সাফল্যের অগ্রগতি", substring = true)
        composeTestRule.onNodeWithTag("challenge_success_progress_bar").assertIsDisplayed()

        // Carryover note in today's target card
        composeTestRule.onNodeWithTag("challenge_active_report_list")
            .performScrollToNode(hasTestTag("challenge_today_carryover_note"))
        composeTestRule.onNodeWithTag("challenge_today_carryover_note").assertIsDisplayed()

        // Intelligence card with repeated toggle warning
        composeTestRule.onNodeWithTag("challenge_active_report_list")
            .performScrollToNode(hasTestTag("challenge_intelligence_card"))
        composeTestRule.onNodeWithTag("challenge_intelligence_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("challenge_intelligence_toggle_warning").assertIsDisplayed()

        // Scroll back up to stop icon and confirm dialog
        composeTestRule.onNodeWithTag("challenge_active_report_list")
            .performScrollToNode(hasTestTag("challenge_active_hero_card"))
        composeTestRule.onNodeWithTag("challenge_self_stop_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("challenge_confirm_stop_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(stopped)
    }

    @Test
    fun `offline json cache and room v7 preserve UserProfile challengeStats cleanly`() {
        runBlocking {
            val stats = com.example.data.model.ChallengeStats(
                bestProgressPct = 92.4,
                trophyEarned = true,
                completedChallengesCount = 2,
                qualifyingChallengesCount = 1,
                toggleCount30d = 1,
                startStopHistory = listOf("START|2026-09-01|SELF", "DONE|2026-11-30|92.4%"),
                lastEndedKey = "2026-09-01_90_DONE",
                lastResultSummaryBn = "সফলভাবে সম্পন্ন"
            )
            val user = UserProfile(
                uid = "u_room7",
                name = "হাসিবুল",
                isActive = true,
                challengeStats = stats.toMap()
            )
            val decoded = OfflineJsonCache.decodeUsers(OfflineJsonCache.encodeUsers(listOf(user))).first().parsedChallengeStats()
            assertTrue(decoded.trophyEarned)
            assertEquals(92.4, decoded.bestProgressPct, 0.01)
            assertEquals(2, decoded.startStopHistory.size)

            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = Room.inMemoryDatabaseBuilder(context, FocusDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val dao = db.userProfileOfflineDao()
                dao.upsert(UserProfileOfflineEntity.fromUserProfile(user, isAdmin = false, pendingProfileSync = false, updatedAtEpochMs = 1000L))
                val restoredStats = dao.observeByUid("u_room7").first()!!.toUserProfile().parsedChallengeStats()
                assertTrue(restoredStats.trophyEarned)
                assertEquals(92.4, restoredStats.bestProgressPct, 0.01)
                assertEquals(2, restoredStats.startStopHistory.size)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `phoneContactsSyncManager encodes primary name other-language name phones occupation and age cleanly`() {
        val prospect = Prospect(
            id = "p_sync_1",
            namePrimary = "কামরুল হাসান",
            nameSecondary = "Kamrul Hasan",
            phones = listOf("01712345678", "01812345678"),
            normalizedPhones = listOf("01712345678", "01812345678"),
            occupation = "ব্যাংকার",
            occupationDetail = "ব্রাঞ্চ ম্যানেজার",
            age = 34L
        )
        val data = com.example.domain.contacts.PhoneContactsSyncManager.toSyncData(prospect)
        val note = com.example.domain.contacts.PhoneContactsSyncManager.buildContactNote(data)
        assertTrue(note.contains("Kamrul Hasan"))
        assertTrue(note.contains("ব্যাংকার — ব্রাঞ্চ ম্যানেজার"))
        assertTrue(note.contains("৩৪"))

        val insertOps = com.example.domain.contacts.PhoneContactsSyncManager.buildInsertOperations(data)
        // RawContacts insert + StructuredName + Nickname(other-lang) + 2 Phones + Organization + Note = 7 ops
        assertEquals(7, insertOps.size)

        val updateOps = com.example.domain.contacts.PhoneContactsSyncManager.buildUpdateOperations(99L, data)
        assertTrue(updateOps.size >= 11)
    }

    @Test
    fun `prospect detail delete dialog lets user choose prospect-only vs contact-list deletion`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
            android.Manifest.permission.READ_CONTACTS,
            android.Manifest.permission.WRITE_CONTACTS
        )

        val prospect = Prospect(
            id = "p_del_1",
            ownerUid = "u_1",
            namePrimary = "মাহফুজ আহমেদ",
            nameSecondary = "Mahfuz",
            phones = listOf("01700001122"),
            occupation = "ব্যবসায়ী",
            age = 40L
        )
        val recordedChoices = mutableListOf<Boolean>()

        composeTestRule.setContent {
            FocusTheme {
                ProspectDetailScreen(
                    prospect = prospect,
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
                    onDeleteProspectWithChoice = { _, deleteContactsToo ->
                        recordedChoices += deleteContactsToo
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        // 1. Open delete dialog -> default is Prospect-only
        composeTestRule.onNodeWithTag("detail_delete_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_delete_only_prospect_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_delete_with_contact_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_delete_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(false), recordedChoices)

        // 2. Re-open and choose Prospect + Contact list deletion
        composeTestRule.onNodeWithTag("detail_delete_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_delete_with_contact_option").performClick()
        composeTestRule.onNodeWithTag("detail_delete_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(false, true), recordedChoices)
    }

    @Test
    fun `home widget state store persists snapshots and FocusStatusWidgetProvider renders RemoteViews cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val todayIso = BangladeshTime.todayIso()
        val snap = com.example.domain.widget.FocusWidgetSnapshot(
            uid = "u_widget",
            userName = "তানভীর",
            isActiveUser = true,
            snapshotDateIso = todayIso,
            hasRunningChallenge = true,
            challengeDayNumber = 12,
            challengeDurationDays = 90,
            challengeOverallPct = 62.0,
            todayProspectsDone = 8,
            todayProspectsTarget = 20,
            todayPlanShowsDone = 2,
            todayPlanShowsTarget = 3,
            todayProposalsDone = 1,
            todayProposalsTarget = 2,
            isCurrentlyCheckedIn = false,
            hasCheckedInToday = false,
            normalCheckInMinuteBdt = 540
        )
        com.example.widget.FocusWidgetStateStore.save(context, snap)
        val loaded = com.example.widget.FocusWidgetStateStore.load(context)
        assertEquals(snap, loaded)

        val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
        val nowEvening = java.time.ZonedDateTime.of(
            BangladeshTime.todayDate(),
            java.time.LocalTime.of(19, 30),
            BangladeshTime.BD_ZONE
        )
        com.example.widget.FocusStatusWidgetProvider.updateSingleWidget(
            context = context,
            appWidgetManager = appWidgetManager,
            appWidgetId = 101,
            snapshot = loaded,
            nowBdt = nowEvening
        )

        com.example.widget.FocusWidgetStateStore.clear(context)
        assertEquals("", com.example.widget.FocusWidgetStateStore.load(context).uid)
    }

    @Test
    fun `phoneContactsSyncManager ignores WhatsApp read-only raw contacts updates edited contacts and honors deletion guard`() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            org.robolectric.Shadows.shadowOf(app).grantPermissions(
                android.Manifest.permission.READ_CONTACTS,
                android.Manifest.permission.WRITE_CONTACTS
            )
            // Register a lightweight in-memory ContactsContract ContentProvider for real sync testing
            val rawRows = mutableListOf<Triple<Long, Int, String?>>() // id, deleted, accountType
            val dataRows = mutableListOf<android.content.ContentValues>()
            var nextRawId = 100L
            // Seed a pre-existing WhatsApp read-only contact & a deleted raw contact with the same phone
            rawRows += Triple(50L, 0, "com.whatsapp")
            dataRows += android.content.ContentValues().apply {
                put(android.provider.ContactsContract.Data.RAW_CONTACT_ID, 50L)
                put(android.provider.ContactsContract.Data.MIMETYPE, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                put(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER, "01711223344")
            }
            rawRows += Triple(51L, 1, null)
            dataRows += android.content.ContentValues().apply {
                put(android.provider.ContactsContract.Data.RAW_CONTACT_ID, 51L)
                put(android.provider.ContactsContract.Data.MIMETYPE, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                put(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER, "01711223344")
            }

            val fakeProvider = object : android.content.ContentProvider() {
                override fun onCreate(): Boolean = true
                override fun getType(uri: android.net.Uri): String? = null
                override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
                override fun bulkInsert(uri: android.net.Uri, values: Array<out android.content.ContentValues>): Int = 0
                override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
                override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?): Int {
                    if (uri == android.provider.ContactsContract.RawContacts.CONTENT_URI) {
                        val targetId = selectionArgs?.firstOrNull()?.toLongOrNull() ?: return 0
                        val before = rawRows.size
                        rawRows.removeAll { it.first == targetId }
                        dataRows.removeAll { it.getAsLong(android.provider.ContactsContract.Data.RAW_CONTACT_ID) == targetId }
                        return if (rawRows.size < before) 1 else 0
                    }
                    if (uri == android.provider.ContactsContract.Data.CONTENT_URI && selectionArgs != null && selectionArgs.size >= 2) {
                        val targetId = selectionArgs[0].toLongOrNull() ?: return 0
                        val mime = selectionArgs[1]
                        val before = dataRows.size
                        dataRows.removeAll {
                            it.getAsLong(android.provider.ContactsContract.Data.RAW_CONTACT_ID) == targetId &&
                                it.getAsString(android.provider.ContactsContract.Data.MIMETYPE) == mime
                        }
                        return before - dataRows.size
                    }
                    return 0
                }
                override fun query(
                    uri: android.net.Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?
                ): android.database.Cursor {
                    return if (uri == android.provider.ContactsContract.RawContacts.CONTENT_URI) {
                        val cursor = android.database.MatrixCursor(
                            arrayOf(
                                android.provider.ContactsContract.RawContacts._ID,
                                android.provider.ContactsContract.RawContacts.DELETED,
                                android.provider.ContactsContract.RawContacts.ACCOUNT_TYPE
                            )
                        )
                        val filterId = selectionArgs?.firstOrNull()?.toLongOrNull()
                        rawRows.filter { filterId == null || (it.first == filterId && it.second == 0) }
                            .forEach { cursor.addRow(arrayOf<Any?>(it.first, it.second, it.third)) }
                        cursor
                    } else {
                        val cursor = android.database.MatrixCursor(
                            arrayOf(
                                android.provider.ContactsContract.Data.RAW_CONTACT_ID,
                                android.provider.ContactsContract.Data.MIMETYPE,
                                android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                                android.provider.ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME
                            )
                        )
                        dataRows.forEach { cv ->
                            cursor.addRow(
                                arrayOf(
                                    cv.getAsLong(android.provider.ContactsContract.Data.RAW_CONTACT_ID),
                                    cv.getAsString(android.provider.ContactsContract.Data.MIMETYPE),
                                    cv.getAsString(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                                    cv.getAsString(android.provider.ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME)
                                )
                            )
                        }
                        cursor
                    }
                }
                override fun applyBatch(operations: ArrayList<android.content.ContentProviderOperation>): Array<android.content.ContentProviderResult> {
                    val results = ArrayList<android.content.ContentProviderResult>()
                    var lastCreatedId = 0L
                    for (op in operations) {
                        val uri = op.uri
                        if (op.isInsert && uri == android.provider.ContactsContract.RawContacts.CONTENT_URI) {
                            lastCreatedId = ++nextRawId
                            rawRows += Triple(lastCreatedId, 0, null)
                            results += android.content.ContentProviderResult(
                                android.net.Uri.withAppendedPath(uri, lastCreatedId.toString())
                            )
                        } else if (op.isInsert && uri == android.provider.ContactsContract.Data.CONTENT_URI) {
                            val cv = android.content.ContentValues()
                            val vals = op.resolveValueBackReferences(
                                results.toTypedArray(),
                                results.size
                            )
                            cv.putAll(vals)
                            if (!cv.containsKey(android.provider.ContactsContract.Data.RAW_CONTACT_ID)) {
                                cv.put(android.provider.ContactsContract.Data.RAW_CONTACT_ID, lastCreatedId)
                            }
                            dataRows += cv
                            results += android.content.ContentProviderResult(uri)
                        } else if (op.isDelete) {
                            val count = delete(uri, null, null)
                            results += android.content.ContentProviderResult(count)
                        } else {
                            results += android.content.ContentProviderResult(0)
                        }
                    }
                    return results.toTypedArray()
                }
            }
            org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(
                android.provider.ContactsContract.AUTHORITY,
                fakeProvider
            )

            val prospect = Prospect(
                id = "p_real_1",
                namePrimary = "মোঃ রফিকুল ইসলাম",
                nameSecondary = "Rafiqul Islam",
                phones = listOf("01711223344"),
                normalizedPhones = listOf("01711223344"),
                occupation = "ব্যবসা",
                age = 36L
            )
            val synced = com.example.domain.contacts.PhoneContactsSyncManager.syncAllProspects(app, listOf(prospect))
            assertEquals(1, synced)
            // Must create a brand-new writable rawContact (ID 101), NOT skip because of WhatsApp (50) or deleted (51)!
            assertTrue(rawRows.any { it.first == 101L && it.second == 0 })
            assertTrue(dataRows.any {
                it.getAsLong(android.provider.ContactsContract.Data.RAW_CONTACT_ID) == 101L &&
                    it.getAsString(android.provider.ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME) == "মোঃ রফিকুল ইসলাম"
            })

            // Now delete from contacts -> removes rawContact 101 cleanly while leaving WhatsApp row untouched, and guards against immediate re-sync
            val deletedOk = com.example.domain.contacts.PhoneContactsSyncManager.deleteProspectContact(app, prospect)
            assertTrue(deletedOk)
            assertTrue(rawRows.none { it.first == 101L })
            assertEquals(0, com.example.domain.contacts.PhoneContactsSyncManager.syncAllProspects(app, listOf(prospect)))
        }
    }

    @Test
    fun `profileSettingsScreen renders home widget and auto contacts sync card and triggers sync`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
            android.Manifest.permission.READ_CONTACTS,
            android.Manifest.permission.WRITE_CONTACTS
        )
        var syncInvoked = false
        val messages = mutableListOf<String>()

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.ProfileSettingsScreen(
                    customRoutes = listOf("profile"),
                    isAdmin = false,
                    onUpdateCustomRoutes = {},
                    onResetDefault = {},
                    onBack = {},
                    prospectCount = 5,
                    onSyncAllContactsNow = {
                        syncInvoked = true
                        5
                    },
                    onShowMessage = { messages += it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_widget_contacts_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_pin_widget_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_sync_contacts_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(syncInvoked)
        assertTrue(messages.any { it.contains("৫টি প্রস্পেক্ট") })
    }

    @Test
    fun `notification dropdown deletes individual card and yesterday brief report popup hides zero items`() {
        var expanded by mutableStateOf(true)
        var deletedItemId: String? = null
        var showYesterdayPopup by mutableStateOf(false)

        val notifs = listOf(
            NotificationItem(id = "n_del_1", recipientUid = "u1", title = "প্রথম বার্তা", body = "বিস্তারিত ১", isRead = false),
            NotificationItem(id = "n_del_2", recipientUid = "u1", title = "দ্বিতীয় বার্তা", body = "বিস্তারিত ২", isRead = false)
        )
        val report = com.example.domain.behavior.YesterdayBriefReport(
            dateIso = "2026-12-09",
            items = listOf(
                com.example.domain.behavior.YesterdayReportMetric("new_prospects", "নতুন প্রস্পেক্ট", "৪ জন"),
                com.example.domain.behavior.YesterdayReportMetric("follow_ups", "ফলোআপ", "২ টি")
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                FocusCommandHeader(
                    monthlyCommission = 0.0,
                    unreadNotificationCount = 2,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isOnline = true,
                    pendingSyncCount = 0,
                    notifications = notifs,
                    isNotificationMenuExpanded = expanded,
                    onDismissNotificationMenu = { expanded = false },
                    onDeleteNotification = { deletedItemId = it.id },
                    onSearchToggle = {},
                    onSearchQueryChange = {},
                    onLogoClick = {},
                    onCommissionClick = {},
                    onNotificationClick = {},
                    onMenuClick = {}
                )
                if (showYesterdayPopup) {
                    com.example.ui.components.YesterdayBriefReportDialog(
                        report = report,
                        onDismiss = { showYesterdayPopup = false }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notif_delete_n_del_1").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("n_del_1", deletedItemId)

        showYesterdayPopup = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("yesterday_brief_report_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("নতুন প্রস্পেক্ট").assertIsDisplayed()
        composeTestRule.onNodeWithText("ফলোআপ").assertIsDisplayed()
        composeTestRule.onNodeWithText("পলিসি সেল").assertDoesNotExist()
    }

    @Test
    fun `personal dashboard monthly report displays glil months past days and hides zero bonuses`() {
        val today = BangladeshTime.todayDate()
        val yesterdayIso = BangladeshTime.formatDateIso(today.minusDays(1))
        val user = UserProfile(
            uid = "u_dash_ui",
            name = "নাঈম ইসলাম",
            designation = "FA",
            joiningDateBdt = yesterdayIso,
            isActive = true
        )
        val prospects = listOf(
            Prospect(
                id = "p_yest",
                ownerUid = "u_dash_ui",
                createdDateBdt = yesterdayIso,
                convertedDateBdt = yesterdayIso,
                status = "CUSTOMER",
                policyPremium = 20000.0,
                commissionEarned = 8000.0
            )
        )

        composeTestRule.setContent {
            FocusTheme {
                com.example.ui.screens.PersonalDashboardScreen(
                    currentUser = user,
                    ownProspects = prospects,
                    ownActivityLogs = emptyList(),
                    cycleEndDay = 15,
                    onProspectClick = {},
                    onCallRequested = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_grid_list")
            .performScrollToNode(hasTestTag("dashboard_tile_monthly_report"))
        composeTestRule.onNodeWithTag("dashboard_tile_monthly_report").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("monthly_report_container").assertIsDisplayed()
        composeTestRule.onNodeWithTag("monthly_report_container")
            .performScrollToNode(hasTestTag("monthly_metric_prospects"))
        composeTestRule.onNodeWithTag("monthly_metric_prospects").assertIsDisplayed()
        composeTestRule.onNodeWithTag("monthly_report_container")
            .performScrollToNode(hasTestTag("monthly_metric_commission"))
        composeTestRule.onNodeWithTag("monthly_metric_commission").assertIsDisplayed()
        // Quarterly & yearly bonus are 0 -> strictly hidden
        composeTestRule.onNodeWithTag("monthly_metric_quarterly_bonus").assertDoesNotExist()
        composeTestRule.onNodeWithTag("monthly_metric_yearly_bonus").assertDoesNotExist()

        // Switch to Past Day mode -> only yesterday exists (never today/future)
        composeTestRule.onNodeWithTag("monthly_report_container")
            .performScrollToNode(hasTestTag("monthly_report_mode_day"))
        composeTestRule.onNodeWithTag("monthly_report_mode_day").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("monthly_report_container")
            .performScrollToNode(hasTestTag("monthly_report_day_selector"))
        composeTestRule.onNodeWithTag("past_day_chip_$yesterdayIso").assertIsDisplayed()
        val todayIso = BangladeshTime.formatDateIso(today)
        composeTestRule.onNodeWithTag("past_day_chip_$todayIso").assertDoesNotExist()
    }

    @Test
    fun `autonomous background autoStart schedules jobs without manual approval prompts or nag banners`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Boot/unlock receiver arms background JobScheduler sync + local coach watchdog automatically
        com.example.domain.notifications.NotificationBootReceiver().onReceive(
            context,
            android.content.Intent(android.content.Intent.ACTION_USER_UNLOCKED)
        )
        val scheduler = context.getSystemService(android.app.job.JobScheduler::class.java)
        val pendingIds = scheduler.allPendingJobs.map { it.id }.toSet()
        assertTrue(com.example.domain.notifications.FocusNotificationHelper.JOB_ID in pendingIds)
        assertTrue(com.example.domain.notifications.FocusNotificationHelper.JOB_ID_COACH_LOCAL in pendingIds)

        composeTestRule.setContent {
            FocusTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.components.FocusCommandHeader(
                        monthlyCommission = 0.0,
                        unreadNotificationCount = 1,
                        isSearchExpanded = false,
                        searchQuery = "",
                        notifications = listOf(
                            com.example.data.model.NotificationItem(
                                id = "n_auto_1",
                                title = "চেক-ইন রিমাইন্ডার",
                                body = "কাজ শুরু করুন",
                                isRead = false
                            )
                        ),
                        isNotificationMenuExpanded = true,
                        onSearchToggle = {},
                        onSearchQueryChange = {},
                        onLogoClick = {},
                        onCommissionClick = {},
                        onNotificationClick = {},
                        onMenuClick = {}
                    )
                    com.example.ui.screens.ProfileSettingsScreen(
                        customRoutes = listOf("profile"),
                        isAdmin = false,
                        onUpdateCustomRoutes = {},
                        onResetDefault = {},
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Notification bell dropdown must NOT show manual OEM auto-start approval nag
        composeTestRule.onNodeWithTag("notif_autostart_prompt").assertDoesNotExist()

        // Settings screen auto-start card confirms automatic zero-approval activation
        composeTestRule.onNodeWithTag("settings_autostart_status_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_open_autostart_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_open_battery_button").assertDoesNotExist()
    }
}
