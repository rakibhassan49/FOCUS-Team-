package com.example.data.repository

import android.util.Log
import com.example.data.local.ActivityLogOfflineDao
import com.example.data.local.ActivityLogOfflineEntity
import com.example.data.local.ClientOfflineDao
import com.example.data.local.ClientOfflineEntity
import com.example.data.local.FollowUpTaskDao
import com.example.data.local.FollowUpTaskEntity
import com.example.data.local.ProspectHistoryOfflineDao
import com.example.data.local.ProspectHistoryOfflineEntity
import com.example.data.local.SyncStatus
import com.example.data.local.UserProfileOfflineDao
import com.example.data.local.UserProfileOfflineEntity
import com.example.data.model.ActivityLog
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.UserProfile
import com.example.domain.followup.FollowUpLogic
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Mirrors remote Firestore clients, history, activity logs, user profile & derived follow-up tasks
 * into Room, preserves all unsynced local mutations offline (including creates, edits, calls,
 * comments, deletes, profile edits), and reliably pushes queued mutations to Firestore on reconnect.
 */
class OfflineClientSyncRepository(
    private val clientDao: ClientOfflineDao,
    private val followUpTaskDao: FollowUpTaskDao,
    private val prospectRepo: ProspectRepository,
    private val historyDao: ProspectHistoryOfflineDao? = null,
    private val activityLogDao: ActivityLogOfflineDao? = null,
    private val userProfileDao: UserProfileOfflineDao? = null,
    private val userRepo: UserAndTeamRepository? = null,
    private val opsRepo: OpsAndChatRepository? = null
) {

    fun observeOfflineClients(ownerUid: String): Flow<List<Prospect>> =
        clientDao.observeByOwner(ownerUid).map { list -> list.map { it.toProspect() } }

    fun observeOfflineClientEntities(ownerUid: String): Flow<List<ClientOfflineEntity>> =
        clientDao.observeByOwner(ownerUid)

    fun observePendingDeleteIds(ownerUid: String): Flow<Set<String>> =
        clientDao.observePendingDeleteIds(ownerUid).map { it.toSet() }

    suspend fun markHistorySynced(id: String) {
        historyDao?.markSynced(id)
    }

    suspend fun markActivityLogSynced(id: String) {
        activityLogDao?.markSynced(id)
    }

    fun observeOfflineFollowUpTasks(ownerUid: String): Flow<List<FollowUpTaskEntity>> =
        followUpTaskDao.observeByOwner(ownerUid)

    fun observeLocalProfile(uid: String): Flow<UserProfileOfflineEntity?> =
        userProfileDao?.observeByUid(uid) ?: flowOf(null)

    suspend fun getLocalProfileOnce(uid: String): UserProfileOfflineEntity? =
        userProfileDao?.getByUidOnce(uid)

    fun observeLocalProspectHistory(prospectId: String): Flow<List<ProspectHistoryEvent>> =
        historyDao?.observeByProspect(prospectId)?.map { list ->
            list.map { it.toProspectHistoryEvent() }
        } ?: flowOf(emptyList())

    fun observeLocalActivityLogs(uid: String): Flow<List<ActivityLog>> =
        activityLogDao?.observeByActor(uid)?.map { list ->
            list.map { it.toActivityLog() }
        } ?: flowOf(emptyList())

    suspend fun getAllOwnClientsOnce(ownerUid: String): List<Prospect> =
        clientDao.getByOwnerOnce(ownerUid).map { it.toProspect() }

    suspend fun getAllHistoryOnce(ownerUid: String): List<ProspectHistoryOfflineEntity> =
        historyDao?.getByOwnerOnce(ownerUid).orEmpty()

    suspend fun getAllActivityLogsOnce(actorUid: String): List<ActivityLog> =
        activityLogDao?.getByActorOnce(actorUid)?.map { it.toActivityLog() }.orEmpty()

    fun observePendingSyncCount(ownerUid: String): Flow<Int> {
        val clientsFlow = clientDao.observePendingCount(ownerUid)
        val historyFlow = historyDao?.observePendingCount(ownerUid) ?: flowOf(0)
        val activityFlow = activityLogDao?.observePendingCount(ownerUid) ?: flowOf(0)
        val profileFlow = userProfileDao?.observePendingCount(ownerUid) ?: flowOf(0)
        return combine(clientsFlow, historyFlow, activityFlow, profileFlow) { c, h, a, p ->
            c + h + a + p
        }
    }

    suspend fun mirrorRemoteProfileToRoom(user: UserProfile, isAdmin: Boolean) {
        val dao = userProfileDao ?: return
        val existing = dao.getByUidOnce(user.uid)
        if (existing != null && existing.pendingProfileSync) {
            // Preserve local offline profile edits until synced to Firestore
            if (isAdmin && !existing.isAdmin) {
                dao.upsert(existing.copy(isAdmin = true))
            }
            return
        }
        dao.upsert(
            UserProfileOfflineEntity.fromUserProfile(
                user = user,
                isAdmin = isAdmin || (existing?.isAdmin == true),
                pendingProfileSync = false,
                updatedAtEpochMs = BangladeshTime.nowEpochMs()
            )
        )
    }

    suspend fun saveLocalProfile(
        user: UserProfile,
        isAdmin: Boolean,
        pendingSync: Boolean
    ) {
        userProfileDao?.upsert(
            UserProfileOfflineEntity.fromUserProfile(
                user = user,
                isAdmin = isAdmin,
                pendingProfileSync = pendingSync,
                updatedAtEpochMs = BangladeshTime.nowEpochMs()
            )
        )
    }

    suspend fun markLocalProfileSynced(uid: String) {
        userProfileDao?.markProfileSynced(uid, BangladeshTime.nowEpochMs())
    }

    suspend fun mirrorRemoteClientsToRoom(ownerUid: String, remoteProspects: List<Prospect>) {
        if (ownerUid.isBlank()) return
        val nowMs = BangladeshTime.nowEpochMs()
        val existingById = clientDao.getByOwnerOnce(ownerUid).associateBy { it.id }

        val clientEntities = remoteProspects.mapNotNull { p ->
            if (p.id.isBlank()) return@mapNotNull null
            val existing = existingById[p.id]
            // Preserve local uncommitted mutations (including PENDING_DELETE) until sync finishes
            if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
                existing
            } else {
                ClientOfflineEntity.fromProspect(p, SyncStatus.SYNCED, nowMs)
            }
        }
        if (clientEntities.isNotEmpty()) {
            clientDao.upsertAll(clientEntities)
        }

        val pendingDeleteIds = existingById.values
            .filter { it.syncStatus == SyncStatus.PENDING_DELETE }
            .mapTo(HashSet()) { it.id }

        val todayDate = BangladeshTime.todayDate()
        val taskEntities = remoteProspects.mapNotNull { p ->
            if (p.id.isBlank() || p.id in pendingDeleteIds) return@mapNotNull null
            val eval = FollowUpLogic.evaluate(p, todayDate)
            val dueIso = p.followUpDateBdt.ifBlank { p.createdDateBdt }
            FollowUpTaskEntity(
                taskId = p.id,
                prospectId = p.id,
                ownerUid = p.ownerUid,
                clientName = p.namePrimary,
                dueDateBdt = dueIso,
                reminderIntervalDays = p.reminderIntervalDays,
                isCompleted = eval.isCompletedToday,
                completedDateBdt = if (eval.isCompletedToday) BangladeshTime.todayIso() else "",
                notes = p.lastComment,
                syncStatus = SyncStatus.SYNCED,
                updatedAtEpochMs = nowMs
            )
        }
        if (taskEntities.isNotEmpty()) {
            followUpTaskDao.upsertAll(taskEntities)
        }
    }

    suspend fun mirrorRemoteHistoryToRoom(prospectId: String, remoteEvents: List<ProspectHistoryEvent>) {
        val dao = historyDao ?: return
        if (prospectId.isBlank() || remoteEvents.isEmpty()) return
        val nowMs = BangladeshTime.nowEpochMs()
        val pendingIds = dao.getPendingAllOnce()
            .filter { it.prospectId == prospectId }
            .mapTo(HashSet()) { it.id }
        val toInsert = remoteEvents.mapNotNull { ev ->
            if (ev.id.isBlank() || ev.id in pendingIds) return@mapNotNull null
            ProspectHistoryOfflineEntity.fromEvent(
                prospectId = prospectId,
                event = ev,
                syncStatus = SyncStatus.SYNCED,
                fallbackEpochMs = nowMs
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertAll(toInsert)
        }
    }

    suspend fun saveLocalHistoryEvent(
        prospectId: String,
        event: ProspectHistoryEvent,
        syncStatus: String = SyncStatus.PENDING_CREATE
    ) {
        val dao = historyDao ?: return
        val nowMs = BangladeshTime.nowEpochMs()
        dao.upsert(
            ProspectHistoryOfflineEntity.fromEvent(
                prospectId = prospectId,
                event = event,
                syncStatus = syncStatus,
                fallbackEpochMs = nowMs
            )
        )
    }

    suspend fun mirrorRemoteActivityLogsToRoom(actorUid: String, remoteLogs: List<ActivityLog>) {
        val dao = activityLogDao ?: return
        if (actorUid.isBlank() || remoteLogs.isEmpty()) return
        val nowMs = BangladeshTime.nowEpochMs()
        val pendingIds = dao.getPendingOnce().mapTo(HashSet()) { it.id }
        val toInsert = remoteLogs.mapNotNull { log ->
            if (log.id.isBlank() || log.id in pendingIds) return@mapNotNull null
            ActivityLogOfflineEntity.fromActivityLog(
                log = log,
                syncStatus = SyncStatus.SYNCED,
                fallbackEpochMs = nowMs
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertAll(toInsert)
        }
    }

    suspend fun saveLocalActivityLog(
        log: ActivityLog,
        syncStatus: String = SyncStatus.PENDING_CREATE
    ) {
        val dao = activityLogDao ?: return
        dao.upsert(
            ActivityLogOfflineEntity.fromActivityLog(
                log = log,
                syncStatus = syncStatus,
                fallbackEpochMs = BangladeshTime.nowEpochMs()
            )
        )
    }

    suspend fun saveLocalMutation(
        prospect: Prospect,
        isNew: Boolean
    ) {
        val nowMs = BangladeshTime.nowEpochMs()
        val status = if (isNew) SyncStatus.PENDING_CREATE else SyncStatus.PENDING_UPDATE
        clientDao.upsert(ClientOfflineEntity.fromProspect(prospect, status, nowMs))

        val todayDate = BangladeshTime.todayDate()
        val eval = FollowUpLogic.evaluate(prospect, todayDate)
        followUpTaskDao.upsert(
            FollowUpTaskEntity(
                taskId = prospect.id,
                prospectId = prospect.id,
                ownerUid = prospect.ownerUid,
                clientName = prospect.namePrimary,
                dueDateBdt = prospect.followUpDateBdt.ifBlank { prospect.createdDateBdt },
                reminderIntervalDays = prospect.reminderIntervalDays,
                isCompleted = eval.isCompletedToday,
                completedDateBdt = if (eval.isCompletedToday) BangladeshTime.todayIso() else "",
                notes = prospect.lastComment,
                syncStatus = status,
                updatedAtEpochMs = nowMs
            )
        )
    }

    suspend fun markClientSynced(prospectId: String) {
        val nowMs = BangladeshTime.nowEpochMs()
        clientDao.markSynced(prospectId, nowMs)
        followUpTaskDao.markSynced(prospectId, nowMs)
    }

    suspend fun markClientDeletedOffline(prospectId: String) {
        if (prospectId.startsWith("offline_")) {
            deleteLocalClient(prospectId)
        } else {
            val nowMs = BangladeshTime.nowEpochMs()
            clientDao.markPendingDelete(prospectId, nowMs)
            followUpTaskDao.deleteByProspectId(prospectId)
        }
    }

    suspend fun deleteLocalClient(prospectId: String) {
        clientDao.deleteById(prospectId)
        followUpTaskDao.deleteByProspectId(prospectId)
        historyDao?.deleteByProspectId(prospectId)
        activityLogDao?.deleteByProspectId(prospectId)
    }

    suspend fun syncPendingToFirestore(
        actor: UserProfile?,
        cycleEndDay: Int,
        isAdmin: Boolean = false
    ): Int {
        var syncedCount = 0
        val nowMs = BangladeshTime.nowEpochMs()

        // 1. Sync pending profile edits / offline master-code activation
        val localProfile = actor?.let { userProfileDao?.getByUidOnce(it.uid) }
        var effectiveActor = actor
        if (localProfile != null && localProfile.pendingProfileSync && userRepo != null) {
            try {
                val pUser = localProfile.toUserProfile()
                if (pUser.isActive && actor?.isActive != true &&
                    pUser.joinedLeaderCode == UserAndTeamRepository.MASTER_ACTIVATION_CODE
                ) {
                    userRepo.activateWithLeaderCode(pUser, UserAndTeamRepository.MASTER_ACTIVATION_CODE)
                }
                val profRes = userRepo.updateProfile(
                    uid = pUser.uid,
                    leaderCode = pUser.leaderCode,
                    name = pUser.name,
                    designation = pUser.designation,
                    phone = pUser.phone,
                    branch = pUser.branch,
                    memberIdNumber = pUser.memberIdNumber,
                    about = pUser.about,
                    photoUrl = pUser.photoUrl,
                    isActive = pUser.isActive
                )
                if (profRes.isSuccess) {
                    if (pUser.customTargets.isNotEmpty()) {
                        userRepo.updateDownlineTargets(
                            targetUid = pUser.uid,
                            config = pUser.parsedTargetConfig()
                        )
                    }
                    if (pUser.activeChallenge.isNotEmpty() || pUser.challengeStats.isNotEmpty()) {
                        userRepo.updateUserChallenge(
                            targetUid = pUser.uid,
                            config = pUser.parsedChallengeConfig(),
                            challengeStats = if (pUser.challengeStats.isNotEmpty()) pUser.parsedChallengeStats() else null
                        )
                    }
                    userProfileDao?.markProfileSynced(pUser.uid, nowMs)
                    effectiveActor = pUser
                    syncedCount++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfflineSync", "Failed syncing offline profile", e)
            }
        }

        if (effectiveActor == null) return syncedCount

        // 2. Sync pending clients (CREATE, UPDATE, DELETE)
        val pendingClients = clientDao.getPendingSyncOnce()
        for (item in pendingClients) {
            try {
                val p = item.toProspect()
                when (item.syncStatus) {
                    SyncStatus.PENDING_DELETE -> {
                        val res = prospectRepo.deleteProspect(
                            prospect = p,
                            actor = effectiveActor,
                            isAdmin = isAdmin
                        )
                        if (res.isSuccess) {
                            deleteLocalClient(item.id)
                            syncedCount++
                        }
                    }

                    SyncStatus.PENDING_CREATE -> {
                        val res = prospectRepo.createProspect(
                            owner = effectiveActor,
                            namePrimary = p.namePrimary,
                            nameSecondary = p.nameSecondary,
                            phones = p.phones,
                            normalizedPhones = p.normalizedPhones,
                            occupation = p.occupation,
                            occupationDetail = p.occupationDetail,
                            status = p.status,
                            age = p.age.toInt(),
                            followUpDateBdt = p.followUpDateBdt,
                            address = p.address,
                            visitType = p.visitType,
                            visitTypeOther = p.visitTypeOther,
                            visitArea = p.visitArea,
                            meetingPlace = p.meetingPlace,
                            comment = p.lastComment,
                            cycleEndDay = cycleEndDay
                        )
                        val newId = res.getOrNull()
                        if (res.isSuccess && !newId.isNullOrBlank()) {
                            // Push any post-creation offline edits (policy, call, counts, reminder)
                            val hasExtendedUpdates = p.reminderIntervalDays != 3L ||
                                p.planShownCount > 0L ||
                                p.proposalCompletedCount > 0L ||
                                p.lastCallEpochMs > 0L ||
                                p.policyPremium > 0.0 ||
                                p.policyTermYears > 0L ||
                                p.policyNumber.isNotBlank() ||
                                p.policyHolderName.isNotBlank() ||
                                p.policyName.isNotBlank() ||
                                p.nomineeName.isNotBlank() ||
                                p.convertedDateBdt.isNotBlank()

                            if (hasExtendedUpdates) {
                                val extendedUpdates = buildFullUpdateMap(p)
                                prospectRepo.updateProspectFields(
                                    prospect = p.copy(id = newId),
                                    actor = effectiveActor,
                                    updates = extendedUpdates
                                )
                            }

                            // prospectRepo.createProspect already creates initial CREATED history & INVITE log;
                            // mark those initial local records synced before remapping follow-up offline events.
                            historyDao?.let { hDao ->
                                hDao.getPendingAllOnce()
                                    .filter { it.prospectId == item.id && it.eventType == "CREATED" }
                                    .forEach { hDao.markSynced(it.id) }
                                hDao.remapProspectId(item.id, newId)
                            }
                            activityLogDao?.let { aDao ->
                                aDao.getPendingOnce()
                                    .filter { it.prospectId == item.id && it.type == "INVITE" }
                                    .forEach { aDao.markSynced(it.id) }
                                aDao.remapProspectId(item.id, newId)
                            }

                            clientDao.deleteById(item.id)
                            followUpTaskDao.deleteByProspectId(item.id)
                            syncedCount++
                        }
                    }

                    else -> { // PENDING_UPDATE
                        val resolved = if (p.id.startsWith("r_") || p.id.startsWith("restored_")) {
                            prospectRepo.upsertRestoredProspect(effectiveActor, p, cycleEndDay).isSuccess
                        } else {
                            val updates = buildFullUpdateMap(p)
                            val res = prospectRepo.updateProspectFields(
                                prospect = p,
                                actor = effectiveActor,
                                updates = updates
                            )
                            if (res.isSuccess) true
                            else prospectRepo.upsertRestoredProspect(effectiveActor, p, cycleEndDay).isSuccess
                        }
                        if (resolved) {
                            clientDao.markSynced(item.id, nowMs)
                            followUpTaskDao.markSynced(item.id, nowMs)
                            syncedCount++
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfflineSync", "Failed syncing offline client ${item.id}", e)
            }
        }

        // 3. Sync pending local history notes (excluding un-synced offline_ prospects)
        val pendingHistory = historyDao?.getPendingAllOnce().orEmpty()
        for (h in pendingHistory) {
            if (h.prospectId.startsWith("offline_")) continue
            try {
                val targetProspect = clientDao.getByIdOnce(h.prospectId)?.toProspect()
                    ?: Prospect(id = h.prospectId, ownerUid = h.ownerUid, ancestorUids = effectiveActor.ancestorUids)
                val res = prospectRepo.addHistoryNote(
                    prospect = targetProspect,
                    actor = effectiveActor,
                    eventType = h.eventType,
                    description = h.description,
                    alsoUpdateLastComment = null,
                    historyCreatedAtMs = h.createdAtEpochMs,
                    historyCreatedAtBdtOverride = h.createdAtBdt,
                    historyDocId = h.id.takeIf { it.isNotBlank() }
                )
                if (res.isSuccess) {
                    historyDao?.markSynced(h.id)
                    syncedCount++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfflineSync", "Failed syncing offline history ${h.id}", e)
            }
        }

        // 4. Sync pending local activity logs
        if (opsRepo != null) {
            val pendingLogs = activityLogDao?.getPendingOnce().orEmpty()
            for (log in pendingLogs) {
                if (log.prospectId.startsWith("offline_")) continue
                try {
                    val res = opsRepo.logActivity(
                        actor = effectiveActor,
                        type = log.type,
                        prospectOwnerUid = log.prospectOwnerUid,
                        prospectId = log.prospectId,
                        ancestorUids = ClientOfflineEntity.decodeStringList(log.ancestorUidsJson),
                        minutes = log.minutes,
                        note = log.note,
                        dateBdt = log.dateBdt,
                        docId = log.id.takeIf { it.isNotBlank() },
                        createdAtMsOverride = log.createdAtEpochMs.takeIf { it > 0L }
                    )
                    if (res.isSuccess) {
                        activityLogDao?.markSynced(log.id)
                        syncedCount++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("OfflineSync", "Failed syncing offline activity ${log.id}", e)
                }
            }
        }

        return syncedCount
    }

    private fun buildFullUpdateMap(p: Prospect): Map<String, Any> = mapOf(
        "namePrimary" to p.namePrimary,
        "nameSecondary" to p.nameSecondary,
        "phones" to p.phones,
        "normalizedPhones" to p.normalizedPhones,
        "occupation" to p.occupation,
        "occupationDetail" to p.occupationDetail,
        "status" to p.status,
        "age" to p.age,
        "followUpDateBdt" to p.followUpDateBdt,
        "reminderIntervalDays" to p.reminderIntervalDays,
        "address" to p.address,
        "visitType" to p.visitType,
        "visitTypeOther" to p.visitTypeOther,
        "visitArea" to p.visitArea,
        "meetingPlace" to p.meetingPlace,
        "lastComment" to p.lastComment,
        "lastCommentDateBdt" to p.lastCommentDateBdt,
        "lastCallAtBdt" to p.lastCallAtBdt,
        "lastCallDateBdt" to p.lastCallDateBdt,
        "lastCallEpochMs" to p.lastCallEpochMs,
        "planShownCount" to p.planShownCount,
        "proposalCompletedCount" to p.proposalCompletedCount,
        "policyNumber" to p.policyNumber,
        "policyHolderName" to p.policyHolderName,
        "policyName" to p.policyName,
        "policyPremium" to p.policyPremium,
        "premiumMode" to p.premiumMode,
        "policyTermYears" to p.policyTermYears,
        "policyHolderDobBdt" to p.policyHolderDobBdt,
        "nomineeName" to p.nomineeName,
        "nomineeRelation" to p.nomineeRelation,
        "nomineeDobBdt" to p.nomineeDobBdt,
        "commissionEarned" to p.commissionEarned,
        "convertedDateBdt" to p.convertedDateBdt
    )
}
