package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FocusRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun createAndObserveOwnProspects_authenticatedOwner_succeeds() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val userRepo = UserAndTeamRepository(firestore)
        val prospectRepo = ProspectRepository(firestore)

        val profile = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(uid, ALICE_EMAIL, "Alice Agent", null)
        }
        val randomPhone = "017${Random.nextInt(10000000, 99999999)}"
        val createResult = withTimeout(TIMEOUT_MS) {
            prospectRepo.createProspect(
                owner = profile,
                namePrimary = "করিম উদ্দিন",
                nameSecondary = "Karim Uddin",
                phones = listOf(randomPhone),
                normalizedPhones = listOf(randomPhone),
                occupation = "ব্যাবসা",
                status = "LEAD",
                age = 32,
                followUpDateBdt = "2026-11-16",
                address = "ঢাকা",
                visitType = "সরাসরি",
                visitTypeOther = "",
                visitArea = "থানা/জেলা শহর",
                meetingPlace = "অফিস",
                comment = "প্রাথমিক আলোচনা",
                cycleEndDay = 15
            )
        }
        assertTrue(createResult.isSuccess)
        val id = createResult.getOrThrow()

        val list = withTimeout(FLOW_TIMEOUT_MS) {
            prospectRepo.observeOwnProspects(uid).first { it.any { p -> p.id == id } }
        }
        assertTrue(list.any { it.id == id && it.namePrimary == "করিম উদ্দিন" })
    }

    @Test
    fun observeOwnProspects_crossUserIsolation_blocksUnauthorizedRead() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val userRepo = UserAndTeamRepository(firestore)
        val prospectRepo = ProspectRepository(firestore)

        val aliceProfile = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(aliceUid, ALICE_EMAIL, "Alice", null)
        }
        val randomPhone = "018${Random.nextInt(10000000, 99999999)}"
        val prospectId = withTimeout(TIMEOUT_MS) {
            prospectRepo.createProspect(
                owner = aliceProfile,
                namePrimary = "রহিম",
                nameSecondary = "Rahim",
                phones = listOf(randomPhone),
                normalizedPhones = listOf(randomPhone),
                occupation = "চাকরী",
                status = "LEAD",
                age = 28,
                followUpDateBdt = "2026-11-16",
                address = "",
                visitType = "সরাসরি",
                visitTypeOther = "",
                visitArea = "অফিস পাড়া",
                meetingPlace = "",
                comment = "",
                cycleEndDay = 15
            ).getOrThrow()
        }

        // Bob tries to observe Alice's prospects directly -> PERMISSION_DENIED
        signInTestUser(BOB_EMAIL)
        var captured: Exception? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                prospectRepo.observeOwnProspects(aliceUid).first()
            }
        } catch (e: Exception) {
            captured = e
        }
        val fsEx = captured?.unwrapFirestoreException()
        assertNotNull("Expected PERMISSION_DENIED for cross-user prospect query, prospectId=$prospectId", fsEx)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
    }

    @Test
    fun observeOwnProspects_unauthenticated_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val prospectRepo = ProspectRepository(firestore)
        var captured: Exception? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                prospectRepo.observeOwnProspects("some_uid").first()
            }
        } catch (e: Exception) {
            captured = e
        }
        val fsEx = captured?.unwrapFirestoreException()
        assertNotNull("Expected PERMISSION_DENIED when unauthenticated", fsEx)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
    }

    @Test
    fun addTip_nonAdminUser_failsWithPermissionDenied() = runBlocking {
        val bobUid = signInTestUser(BOB_EMAIL)
        val invRepo = InventoryAndSchoolRepository(firestore)
        val result = withTimeout(TIMEOUT_MS) {
            invRepo.addTip(admin = null, adminUid = bobUid, title = "Unauthorized Tip", details = "Should fail")
        }
        assertTrue(result.isFailure)
        val fsEx = result.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
    }

    @Test
    fun leaderCodeActivation_linksDownlineToUpline() = runBlocking {
        val leaderUid = signInTestUser(LEADER_EMAIL)
        val userRepo = UserAndTeamRepository(firestore)
        val leader = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(leaderUid, LEADER_EMAIL, "Leader Hasan", null)
        }
        val leaderActivateResult = withTimeout(TIMEOUT_MS) {
            userRepo.activateWithLeaderCode(leader, UserAndTeamRepository.MASTER_ACTIVATION_CODE)
        }
        assertTrue(leaderActivateResult.isSuccess)
        val activeLeader = withTimeout(FLOW_TIMEOUT_MS) {
            userRepo.observeCurrentUser(leaderUid).first { it != null && it.isActive }
        }!!

        val memberUid = signInTestUser(MEMBER_EMAIL)
        val member = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(memberUid, MEMBER_EMAIL, "Member Karim", null)
        }

        val activateResult = withTimeout(TIMEOUT_MS) {
            userRepo.activateWithLeaderCode(member, activeLeader.leaderCode)
        }
        assertTrue(activateResult.isSuccess)
    }

    @Test
    fun createAndJoinMeeting_authenticatedUsers_succeeds() = runBlocking {
        val orgUid = signInTestUser(ALICE_EMAIL)
        val userRepo = UserAndTeamRepository(firestore)
        val opsRepo = OpsAndChatRepository(firestore)
        val organizer = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(orgUid, ALICE_EMAIL, "Organizer Alice", null)
        }

        val memberUid = signInTestUser(BOB_EMAIL)
        val member = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(memberUid, BOB_EMAIL, "Member Bob", null)
        }

        signInTestUser(ALICE_EMAIL)
        val meetingId = withTimeout(TIMEOUT_MS) {
            opsRepo.createMeeting(
                organizer = organizer,
                title = "টিম ট্রেনিং সেশন",
                meetingType = "TRAINING",
                description = "অফলাইন ও অনলাইন আলোচনা",
                dateBdt = "2026-12-06",
                timeBdt = "সকাল ১০:০০",
                startTime24 = "10:00",
                placeOrLink = "ঢাকা অফিস",
                audienceType = "SELECTED",
                recipientUids = listOf(memberUid)
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val joined = withTimeout(TIMEOUT_MS) {
            opsRepo.joinMeeting(meetingId, member).getOrThrow()
        }
        assertTrue(joined)
        val secondJoin = withTimeout(TIMEOUT_MS) {
            opsRepo.joinMeeting(meetingId, member).getOrThrow()
        }
        assertTrue(!secondJoin)

        // Non-organizer cannot delete meeting; organizer can delete meeting
        val bobDelete = withTimeout(TIMEOUT_MS) {
            opsRepo.deleteMeeting(meetingId)
        }
        assertTrue(bobDelete.isFailure)

        signInTestUser(ALICE_EMAIL)
        val aliceDelete = withTimeout(TIMEOUT_MS) {
            opsRepo.deleteMeeting(meetingId)
        }
        assertTrue(aliceDelete.isSuccess)
    }

    @Test
    fun meetingTeamAndLeadersAudience_and15MinuteJoinWindow_workWithFirestoreRules() = runBlocking {
        val orgUid = signInTestUser(ALICE_EMAIL)
        val userRepo = UserAndTeamRepository(firestore)
        val opsRepo = OpsAndChatRepository(firestore)
        val organizer = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(orgUid, ALICE_EMAIL, "Leader Alice", null)
        }
        val memberUid = signInTestUser(BOB_EMAIL)
        val member = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(memberUid, BOB_EMAIL, "Member Bob", null)
        }

        signInTestUser(ALICE_EMAIL)
        val nowPlusTwoHours = com.example.domain.time.BangladeshTime.nowZoned().plusHours(2)
        val futureDateIso = com.example.domain.time.BangladeshTime.formatDateIso(nowPlusTwoHours.toLocalDate())
        val futureTime24 = "${nowPlusTwoHours.hour.toString().padStart(2, '0')}:${nowPlusTwoHours.minute.toString().padStart(2, '0')}"

        val futureMeetingId = withTimeout(TIMEOUT_MS) {
            opsRepo.createMeeting(
                organizer = organizer,
                title = "টিম ও লিডার মিটিং",
                meetingType = "MEETING",
                description = "গুরুত্বপূর্ণ আলোচনা",
                dateBdt = futureDateIso,
                timeBdt = com.example.domain.time.BangladeshTime.formatZonedTimeBn(nowPlusTwoHours),
                startTime24 = futureTime24,
                placeOrLink = "https://meet.google.com/team-sync",
                audienceType = "TEAM_AND_LEADERS",
                recipientUids = listOf(memberUid)
            ).getOrThrow()
        }

        // Joining > 15 min before start fails cleanly
        signInTestUser(BOB_EMAIL)
        val earlyJoinRes = withTimeout(TIMEOUT_MS) {
            opsRepo.joinMeeting(futureMeetingId, member)
        }
        assertTrue(earlyJoinRes.isFailure)
        assertTrue(earlyJoinRes.exceptionOrNull()?.message.orEmpty().contains("১৫ মিনিট আগে"))
    }

    @Test
    fun inventoryMultiExtraFields_stockDeletePreservesDistributions_distDeleteRemovesPayment_andPaymentDeleteRestoresBalance() = runBlocking {
        val ownerUid = signInTestUser(ALICE_EMAIL)
        val invRepo = InventoryAndSchoolRepository(firestore)

        // 1. Add stock with multiple extra fields
        val addRes = withTimeout(TIMEOUT_MS) {
            invRepo.addStock(
                ownerUid = ownerUid,
                name = "গাইড বই",
                serialNumbers = emptyList(),
                quantity = 10,
                unitPrice = 200.0,
                extraFields = listOf(
                    com.example.data.model.InventoryExtraField("সংস্করণ", "২০২৬"),
                    com.example.data.model.InventoryExtraField("ব্যাচ", "প্রথম")
                )
            )
        }
        assertTrue("addStock failed: ${addRes.exceptionOrNull()}", addRes.isSuccess)
        val stock = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeStock(ownerUid).first { it.any { s -> s.name == "গাইড বই" } }
        }.first { it.name == "গাইড বই" }
        assertEquals(2, stock.parsedExtraFields().size)

        // 2. Distribute 3 units (600৳) to recipient R1
        val distRes1 = withTimeout(TIMEOUT_MS) {
            invRepo.distributeStock(
                ownerUid = ownerUid,
                stock = stock,
                recipientUid = "rec_1",
                recipientName = "রহিম",
                distributedSerials = emptyList(),
                manualQuantity = 3,
                extraFields = stock.parsedExtraFields()
            )
        }
        assertTrue("distributeStock failed: ${distRes1.exceptionOrNull()}", distRes1.isSuccess)
        val dist1 = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeDistributions(ownerUid).first { it.any { d -> d.stockId == stock.id } }
        }.first { it.stockId == stock.id }

        // 3. Delete remaining stock -> distribution MUST still remain!
        val delStockRes = withTimeout(TIMEOUT_MS) {
            invRepo.deleteStock(stock.id)
        }
        assertTrue("deleteStock failed: ${delStockRes.exceptionOrNull()}", delStockRes.isSuccess)
        val stocksAfter = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeStock(ownerUid).first { list -> list.none { it.id == stock.id } }
        }
        assertTrue(stocksAfter.none { it.id == stock.id })
        val distsStillPresent = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeDistributions(ownerUid).first()
        }
        assertTrue(distsStillPresent.any { it.id == dist1.id && it.totalAmount == 600.0 })

        // 4. Record payment 400৳ -> deletePayment -> balance restores back to 600৳
        val payRes = withTimeout(TIMEOUT_MS) {
            invRepo.recordRecipientPayment(ownerUid, "rec_1", "রহিম", listOf(dist1), 400.0)
        }
        assertTrue("recordPayment failed: ${payRes.exceptionOrNull()}", payRes.isSuccess)
        val pay1 = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observePayments(ownerUid).first { it.isNotEmpty() }
        }.first()
        val distPaid = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeDistributions(ownerUid).first { list ->
                list.firstOrNull { it.id == dist1.id }?.paidAmount == 400.0
            }
        }.first { it.id == dist1.id }

        val delPayRes = withTimeout(TIMEOUT_MS) {
            invRepo.deletePayment(pay1, listOf(distPaid))
        }
        assertTrue("deletePayment failed: ${delPayRes.exceptionOrNull()}", delPayRes.isSuccess)
        val distRestored = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeDistributions(ownerUid).first { list ->
                list.firstOrNull { it.id == dist1.id }?.remainingAmount == 600.0
            }
        }.first { it.id == dist1.id }
        assertEquals(0.0, distRestored.paidAmount, 0.01)

        // 5. Record another payment 600৳ then delete the distribution -> associated payment MUST be deleted too!
        withTimeout(TIMEOUT_MS) {
            invRepo.recordRecipientPayment(ownerUid, "rec_1", "রহিম", listOf(distRestored), 600.0).getOrThrow()
        }
        val paymentsBeforeDelDist = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observePayments(ownerUid).first { it.isNotEmpty() }
        }
        val allDistsBeforeDel = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeDistributions(ownerUid).first()
        }
        val targetDist = allDistsBeforeDel.first { it.id == dist1.id }
        val delDistRes = withTimeout(TIMEOUT_MS) {
            invRepo.deleteDistribution(targetDist, paymentsBeforeDelDist, allDistsBeforeDel)
        }
        assertTrue("deleteDistribution failed: ${delDistRes.exceptionOrNull()}", delDistRes.isSuccess)
        val paymentsAfterDelDist = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observePayments(ownerUid).first { it.isEmpty() }
        }
        assertTrue(paymentsAfterDelDist.isEmpty())
    }

    @Test
    fun challengeUpdate_allowsOwnerAndUplineAncestor_blocksUnrelatedUser() = runBlocking {
        val leaderUid = signInTestUser(LEADER_EMAIL)
        val userRepo = UserAndTeamRepository(firestore)
        val leader = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(leaderUid, LEADER_EMAIL, "Leader Hasan", null)
        }
        withTimeout(TIMEOUT_MS) {
            userRepo.activateWithLeaderCode(leader, UserAndTeamRepository.MASTER_ACTIVATION_CODE).getOrThrow()
        }
        val activeLeader = withTimeout(FLOW_TIMEOUT_MS) {
            userRepo.observeCurrentUser(leaderUid).first { it != null && it.isActive }
        }!!

        val memberUid = signInTestUser(MEMBER_EMAIL)
        val member = withTimeout(TIMEOUT_MS) {
            userRepo.ensureUserProfile(memberUid, MEMBER_EMAIL, "Member Karim", null)
        }
        withTimeout(TIMEOUT_MS) {
            userRepo.activateWithLeaderCode(member, activeLeader.leaderCode).getOrThrow()
        }

        // Member starts self 90-day challenge -> allowed
        val selfCfg = com.example.domain.challenge.ChallengeEngine.createStandard90Config(
            startDateBdt = com.example.domain.challenge.ChallengeEngine.defaultStartDateIso(),
            createdByUid = memberUid,
            createdByName = "Member Karim",
            assignedByLeader = false
        )
        val selfRes = withTimeout(TIMEOUT_MS) {
            userRepo.updateUserChallenge(memberUid, selfCfg)
        }
        assertTrue("Self challenge update failed: ${selfRes.exceptionOrNull()}", selfRes.isSuccess)

        // Upline leader sets custom challenge for member -> allowed via ancestorUids
        signInTestUser(LEADER_EMAIL)
        val leaderCfg = selfCfg.copy(
            mode = com.example.domain.challenge.ChallengeEngine.MODE_CUSTOM,
            durationDays = 45,
            createdByUid = leaderUid,
            createdByName = "Leader Hasan",
            assignedByLeader = true
        )
        val leaderStats = com.example.data.model.ChallengeStats(
            bestProgressPct = 90.0,
            trophyEarned = true,
            completedChallengesCount = 1,
            qualifyingChallengesCount = 1,
            toggleCount30d = 1
        )
        val uplineRes = withTimeout(TIMEOUT_MS) {
            userRepo.updateUserChallenge(memberUid, leaderCfg, leaderStats)
        }
        assertTrue("Upline challenge update failed: ${uplineRes.exceptionOrNull()}", uplineRes.isSuccess)

        // Member updates own challengeStats (golden trophy award) -> allowed
        signInTestUser(MEMBER_EMAIL)
        val ownStatsRes = withTimeout(TIMEOUT_MS) {
            userRepo.updateUserChallengeStats(
                memberUid,
                leaderStats.copy(bestProgressPct = 94.5, trophyEarned = true)
            )
        }
        assertTrue("Member challengeStats update failed: ${ownStatsRes.exceptionOrNull()}", ownStatsRes.isSuccess)

        // Unrelated user (Bob) cannot modify Member's challenge or challengeStats -> PERMISSION_DENIED
        signInTestUser(BOB_EMAIL)
        val bobUid = auth.currentUser!!.uid
        userRepo.ensureUserProfile(bobUid, BOB_EMAIL, "Bob Outsider", null)
        val unauthorizedRes = withTimeout(TIMEOUT_MS) {
            userRepo.updateUserChallenge(memberUid, leaderCfg)
        }
        assertTrue(unauthorizedRes.isFailure)
        val fsEx = unauthorizedRes.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)

        val unauthorizedStatsRes = withTimeout(TIMEOUT_MS) {
            userRepo.updateUserChallengeStats(memberUid, leaderStats)
        }
        assertTrue(unauthorizedStatsRes.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            unauthorizedStatsRes.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
    }

    private companion object {
        const val ALICE_EMAIL = "alice_focus@test.com"
        const val BOB_EMAIL = "bob_focus@test.com"
        const val LEADER_EMAIL = "leader_focus@test.com"
        const val MEMBER_EMAIL = "member_focus@test.com"
        const val TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 4000L
    }
}
