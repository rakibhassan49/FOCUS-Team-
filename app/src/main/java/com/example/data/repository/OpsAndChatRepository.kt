package com.example.data.repository

import com.example.data.local.AttendanceLocalStore
import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.NotificationItem
import com.example.data.model.TeamMeeting
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreOfflineHelper.awaitOfflineSafe
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.domain.attendance.AttendanceLogic
import com.example.domain.time.BangladeshTime
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class OpsAndChatRepository(
    private val db: FirebaseFirestore,
    private val isOnline: () -> Boolean = { true },
    private val localStore: AttendanceLocalStore? = null
) {

    private fun DocumentSnapshot.toAttendanceSafe(): AttendanceRecord? {
        if (!exists()) return null
        val obj = toObject(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return null
        val checkedIn = getBoolean("isCheckedIn") ?: getBoolean("checkedIn") ?: obj.isCheckedIn
        return obj.copy(isCheckedIn = checkedIn)
    }

    private fun DocumentSnapshot.toNotificationSafe(): NotificationItem? {
        if (!exists()) return null
        val obj = toObject(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return null
        val readFlag = getBoolean("isRead") ?: getBoolean("read") ?: obj.isRead
        return obj.copy(isRead = readFlag)
    }

    // --- Attendance (Bangladesh Time Check-In / Check-Out accumulation) ---

    fun observeTodayAttendance(uid: String): Flow<AttendanceRecord?> {
        val todayIso = BangladeshTime.todayIso()
        val docId = "${uid}_$todayIso"
        val remoteFlow = db.collection("attendance").document(docId)
            .snapshots()
            .map { snap -> snap.toAttendanceSafe() }
            .catch { error ->
                logFlowError(error, OperationType.GET, "attendance/$docId")
                emit(null)
            }

        val localFlow = localStore?.observeAttendance(uid) ?: return remoteFlow
        return combine(remoteFlow, localFlow) { remote, local ->
            val currentDay = BangladeshTime.todayIso()
            val localToday = local?.takeIf { it.dateBdt == currentDay }
            val remoteToday = remote?.takeIf { it.dateBdt == currentDay }
            when {
                remoteToday != null && localToday != null -> {
                    // Prefer whichever reflects more sessions or active state if server hasn't caught up yet
                    if (localToday.sessions.size > remoteToday.sessions.size) localToday
                    else if (localToday.isCheckedIn && !remoteToday.isCheckedIn && localToday.activeCheckInMs > 0L && remoteToday.sessions.size <= localToday.sessions.size) localToday
                    else remoteToday
                }
                remoteToday != null -> remoteToday
                else -> localToday
            }
        }
    }

    /**
     * Never auto-checks out any active session on the current BDT date (before 12:00 AM midnight).
     * Any open attendance record from a past BDT date (< todayIso) is settled from activeCheckInMs
     * until 9:00 PM (21:00 BDT) of that day.
     */
    suspend fun settleUnclosedPastAttendance(user: UserProfile, cycleEndDay: Int) {
        val todayIso = BangladeshTime.todayIso()
        // 1. Settle local DataStore copy if it's from a past day and still open
        val settledLocal = localStore?.settleIfPastDay(user.uid, todayIso)
        if (settledLocal != null) {
            runCatching {
                val monthKey = settledLocal.monthKey.ifBlank {
                    BangladeshTime.currentMonthKey(
                        cycleEndDay,
                        BangladeshTime.parseIsoDate(settledLocal.dateBdt) ?: BangladeshTime.todayDate()
                    )
                }
                db.collection("attendance").document("${user.uid}_${settledLocal.dateBdt}").set(
                    mapOf(
                        "uid" to user.uid,
                        "dateBdt" to settledLocal.dateBdt,
                        "monthKey" to monthKey,
                        "ancestorUids" to user.ancestorUids,
                        "sessions" to settledLocal.sessions,
                        "isCheckedIn" to false,
                        "activeCheckInMs" to 0L,
                        "totalMinutes" to settledLocal.totalMinutes,
                        "firstCheckInTimeBdt" to settledLocal.firstCheckInTimeBdt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitOfflineSafe(isOnline)
            }
        }

        // 2. Check Firestore for any open past-day attendance docs (< todayIso)
        runCatching {
            val col = db.collection("attendance")
            val snap = if (isOnline()) {
                runCatching { col.whereEqualTo("uid", user.uid).whereEqualTo("isCheckedIn", true).get().await() }
                    .getOrElse { col.whereEqualTo("uid", user.uid).whereEqualTo("isCheckedIn", true).get(Source.CACHE).await() }
            } else {
                col.whereEqualTo("uid", user.uid).whereEqualTo("isCheckedIn", true).get(Source.CACHE).await()
            }
            for (doc in snap.documents) {
                val rec = doc.toAttendanceSafe() ?: continue
                val settled = AttendanceLogic.settleAtNinePmIfPastDay(rec, todayIso) ?: continue
                val docDate = BangladeshTime.parseIsoDate(settled.dateBdt) ?: continue
                val monthKey = settled.monthKey.ifBlank { BangladeshTime.currentMonthKey(cycleEndDay, docDate) }
                db.collection("attendance").document(doc.id).set(
                    mapOf(
                        "uid" to user.uid,
                        "dateBdt" to settled.dateBdt,
                        "monthKey" to monthKey,
                        "ancestorUids" to user.ancestorUids,
                        "sessions" to settled.sessions,
                        "isCheckedIn" to false,
                        "activeCheckInMs" to 0L,
                        "totalMinutes" to settled.totalMinutes,
                        "firstCheckInTimeBdt" to settled.firstCheckInTimeBdt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitOfflineSafe(isOnline)
            }
        }
    }

    fun observeTeamAttendance(leaderUid: String): Flow<List<AttendanceRecord>> =
        db.collection("attendance")
            .whereArrayContains("ancestorUids", leaderUid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toAttendanceSafe() }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "attendance")
                throw error
            }

    fun observeMemberAttendance(memberUid: String): Flow<List<AttendanceRecord>> =
        db.collection("attendance")
            .whereEqualTo("uid", memberUid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toAttendanceSafe() }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "attendance")
                throw error
            }

    suspend fun toggleCheckInOut(
        user: UserProfile,
        cycleEndDay: Int,
        knownAttendance: AttendanceRecord? = null
    ): Result<Boolean> {
        val todayIso = BangladeshTime.todayIso()
        val monthKey = BangladeshTime.currentMonthKey(cycleEndDay)
        val nowMs = BangladeshTime.nowEpochMs()
        val nowTimeBn = BangladeshTime.formatNowTimeBn()
        val docId = "${user.uid}_$todayIso"
        val docRef = db.collection("attendance").document(docId)

        return try {
            val existing = knownAttendance?.takeIf { it.dateBdt == todayIso }
                ?: localStore?.getAttendanceOnce(user.uid)?.takeIf { it.dateBdt == todayIso }
                ?: run {
                    val snap = if (isOnline()) {
                        runCatching { docRef.get(Source.CACHE).await() }
                            .getOrNull()?.takeIf { it.exists() }
                            ?: runCatching { docRef.get().await() }.getOrNull()
                    } else {
                        runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
                    }
                    snap?.toAttendanceSafe()
                }

            if (existing == null || !existing.isCheckedIn) {
                val prevSessions = existing?.sessions.orEmpty()
                val prevTotal = existing?.totalMinutes ?: 0L
                val firstTime = existing?.firstCheckInTimeBdt?.ifBlank { nowTimeBn } ?: nowTimeBn
                val newLocalRecord = AttendanceRecord(
                    id = docId,
                    uid = user.uid,
                    dateBdt = todayIso,
                    monthKey = monthKey,
                    ancestorUids = user.ancestorUids,
                    sessions = prevSessions,
                    isCheckedIn = true,
                    activeCheckInMs = nowMs,
                    totalMinutes = prevTotal,
                    firstCheckInTimeBdt = firstTime
                )
                localStore?.saveAttendance(user.uid, newLocalRecord)

                val payload = mapOf(
                    "uid" to user.uid,
                    "dateBdt" to todayIso,
                    "monthKey" to monthKey,
                    "ancestorUids" to user.ancestorUids,
                    "sessions" to prevSessions,
                    "isCheckedIn" to true,
                    "activeCheckInMs" to nowMs,
                    "totalMinutes" to prevTotal,
                    "firstCheckInTimeBdt" to firstTime,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).awaitOfflineSafe(isOnline)
                Result.success(true)
            } else {
                // Checking out manually before midnight: compute exact elapsed minutes from activeCheckInMs to nowMs
                val startMs = existing.activeCheckInMs.takeIf { it > 0L } ?: nowMs
                val elapsedMinutes = ((nowMs - startMs).coerceAtLeast(0L) / 60_000L)
                val updatedSessions = existing.sessions + mapOf(
                    "checkInMs" to startMs,
                    "checkOutMs" to nowMs,
                    "minutes" to elapsedMinutes
                )
                val newTotal = existing.totalMinutes + elapsedMinutes
                val updatedLocal = AttendanceRecord(
                    id = docId,
                    uid = user.uid,
                    dateBdt = todayIso,
                    monthKey = monthKey,
                    ancestorUids = user.ancestorUids,
                    sessions = updatedSessions,
                    isCheckedIn = false,
                    activeCheckInMs = 0L,
                    totalMinutes = newTotal,
                    firstCheckInTimeBdt = existing.firstCheckInTimeBdt.ifBlank { nowTimeBn }
                )
                localStore?.saveAttendance(user.uid, updatedLocal)

                val payload = mapOf(
                    "uid" to user.uid,
                    "dateBdt" to todayIso,
                    "monthKey" to monthKey,
                    "ancestorUids" to user.ancestorUids,
                    "sessions" to updatedSessions,
                    "isCheckedIn" to false,
                    "activeCheckInMs" to 0L,
                    "totalMinutes" to newTotal,
                    "firstCheckInTimeBdt" to existing.firstCheckInTimeBdt.ifBlank { nowTimeBn },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).awaitOfflineSafe(isOnline)
                Result.success(false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun restoreAttendanceRecord(
        user: UserProfile,
        record: AttendanceRecord,
        cycleEndDay: Int
    ): Result<Unit> {
        if (record.dateBdt.length != 10) {
            return Result.failure(IllegalArgumentException("Invalid attendance date"))
        }
        val todayIso = BangladeshTime.todayIso()
        val parsedDate = BangladeshTime.parseIsoDate(record.dateBdt)
        val monthKey = record.monthKey.ifBlank {
            if (parsedDate != null) BangladeshTime.currentMonthKey(cycleEndDay, parsedDate)
            else BangladeshTime.currentMonthKey(cycleEndDay)
        }
        val normalizedRecord = record.copy(
            id = "${user.uid}_${record.dateBdt}",
            uid = user.uid,
            monthKey = monthKey,
            ancestorUids = user.ancestorUids,
            isCheckedIn = if (record.dateBdt == todayIso) record.isCheckedIn else false,
            activeCheckInMs = if (record.dateBdt == todayIso && record.isCheckedIn) record.activeCheckInMs else 0L
        )
        if (normalizedRecord.dateBdt == todayIso) {
            localStore?.saveAttendance(user.uid, normalizedRecord)
        }
        if (!isOnline()) return Result.success(Unit)
        return try {
            db.collection("attendance").document(normalizedRecord.id).set(
                mapOf(
                    "uid" to user.uid,
                    "dateBdt" to normalizedRecord.dateBdt,
                    "monthKey" to monthKey,
                    "ancestorUids" to user.ancestorUids,
                    "sessions" to normalizedRecord.sessions,
                    "isCheckedIn" to normalizedRecord.isCheckedIn,
                    "activeCheckInMs" to normalizedRecord.activeCheckInMs,
                    "totalMinutes" to normalizedRecord.totalMinutes.coerceAtLeast(0L),
                    "firstCheckInTimeBdt" to normalizedRecord.firstCheckInTimeBdt.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "attendance/${normalizedRecord.id}")
            Result.failure(e)
        }
    }

    // --- Activity Logs (Calls, Invites, Training, Book Reading) ---

    fun observeOwnActivityLogs(uid: String): Flow<List<ActivityLog>> =
        db.collection("activity_logs")
            .whereEqualTo("actorUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "activity_logs")
                throw error
            }

    fun observeTeamActivityLogs(leaderUid: String): Flow<List<ActivityLog>> =
        db.collection("activity_logs")
            .whereArrayContains("ancestorUids", leaderUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "activity_logs")
                throw error
            }

    suspend fun logActivity(
        actor: UserProfile,
        type: String,
        prospectOwnerUid: String = actor.uid,
        prospectId: String = "",
        ancestorUids: List<String> = actor.ancestorUids,
        minutes: Long = 0L,
        note: String = "",
        dateBdt: String = BangladeshTime.todayIso(),
        docId: String? = null,
        createdAtMsOverride: Long? = null
    ): Result<Unit> {
        return try {
            val col = db.collection("activity_logs")
            val docRef = if (!docId.isNullOrBlank()) col.document(docId) else col.document()
            val tsValue: Any = createdAtMsOverride
                ?.takeIf { it > 0L }
                ?.let { ms ->
                    com.google.firebase.Timestamp(java.util.Date(minOf(ms, System.currentTimeMillis())))
                }
                ?: FieldValue.serverTimestamp()
            docRef.set(
                mapOf(
                    "actorUid" to actor.uid,
                    "prospectOwnerUid" to prospectOwnerUid,
                    "prospectId" to prospectId,
                    "ancestorUids" to ancestorUids,
                    "type" to type,
                    "dateBdt" to dateBdt.ifBlank { BangladeshTime.todayIso() },
                    "minutes" to minutes,
                    "note" to note.take(300),
                    "createdAt" to tsValue
                )
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "activity_logs")
            Result.failure(e)
        }
    }

    // --- Notifications ---

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> =
        db.collection("notifications")
            .whereEqualTo("recipientUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toNotificationSafe() }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "notifications")
                throw error
            }

    suspend fun sendNotification(
        recipientUid: String,
        sender: UserProfile,
        type: String,
        title: String,
        body: String,
        targetRoute: String = "",
        targetId: String = ""
    ): Result<Unit> {
        return try {
            val docRef = db.collection("notifications").document()
            docRef.set(
                mapOf(
                    "recipientUid" to recipientUid,
                    "senderUid" to sender.uid,
                    "senderName" to sender.name,
                    "type" to type,
                    "title" to title.take(150),
                    "body" to body.take(500),
                    "targetRoute" to targetRoute,
                    "targetId" to targetId,
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String) {
        try {
            db.collection("notifications").document(notifId).update("isRead", true).awaitOfflineSafe(isOnline)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notifId")
        }
    }

    suspend fun markAllNotificationsRead(items: List<NotificationItem>) {
        val unread = items.filter { !it.isRead }
        if (unread.isEmpty()) return
        try {
            val batch = db.batch()
            unread.forEach { item ->
                batch.update(db.collection("notifications").document(item.id), "isRead", true)
            }
            batch.commit().awaitOfflineSafe(isOnline)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
        }
    }

    suspend fun deleteNotification(notifId: String) {
        if (notifId.isBlank()) return
        try {
            db.collection("notifications").document(notifId).delete().awaitOfflineSafe(isOnline)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "notifications/$notifId")
        }
    }

    suspend fun deleteAllNotifications(items: List<NotificationItem>) {
        if (items.isEmpty()) return
        try {
            val batch = db.batch()
            items.forEach { item ->
                batch.delete(db.collection("notifications").document(item.id))
            }
            batch.commit().awaitOfflineSafe(isOnline)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "notifications")
        }
    }

    // --- Real-Time Messaging ---

    fun threadIdFor(uidA: String, uidB: String): String {
        val pair = listOf(uidA, uidB).sorted()
        return "${pair[0]}_${pair[1]}"
    }

    fun observeThreads(uid: String): Flow<List<ChatThread>> =
        db.collection("chats")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "chats")
                throw error
            }

    fun observeMessages(threadId: String, currentUid: String): Flow<List<ChatMessage>> =
        db.collection("chats").document(threadId).collection("messages")
            .whereArrayContains("participantUids", currentUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "chats/$threadId/messages")
                throw error
            }

    suspend fun sendMessage(
        sender: UserProfile,
        recipientUid: String,
        text: String
    ): Result<Unit> {
        val clean = text.trim()
        if (clean.isEmpty()) return Result.success(Unit)
        val threadId = threadIdFor(sender.uid, recipientUid)
        val participants = listOf(sender.uid, recipientUid).sorted()
        val threadRef = db.collection("chats").document(threadId)
        val msgRef = threadRef.collection("messages").document()

        return try {
            val batch = db.batch()
            batch.set(
                threadRef,
                mapOf(
                    "participantUids" to participants,
                    "lastMessage" to clean.take(1000),
                    "lastSenderUid" to sender.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            batch.set(
                msgRef,
                mapOf(
                    "senderUid" to sender.uid,
                    "recipientUid" to recipientUid,
                    "participantUids" to participants,
                    "text" to clean.take(2000),
                    "status" to "SENT",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            // Send notification so recipient gets notified immediately with deep link to Message section
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                mapOf(
                    "recipientUid" to recipientUid,
                    "senderUid" to sender.uid,
                    "senderName" to sender.name,
                    "type" to "MESSAGE",
                    "title" to "${sender.name} থেকে নতুন মেসেজ",
                    "body" to clean.take(200),
                    "targetRoute" to "messages",
                    "targetId" to sender.uid,
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitOfflineSafe(isOnline)
            // Only upgrade SENT -> DELIVERED if currently online and server-synced
            if (isOnline()) {
                runCatching {
                    msgRef.update("status", "DELIVERED").await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$threadId/messages")
            Result.failure(e)
        }
    }

    suspend fun markIncomingMessagesAsRead(threadId: String, currentUid: String, messages: List<ChatMessage>) {
        val toRead = messages.filter { it.recipientUid == currentUid && it.status != "READ" && it.id.isNotBlank() }
        if (toRead.isEmpty()) return
        try {
            val batch = db.batch()
            val col = db.collection("chats").document(threadId).collection("messages")
            toRead.forEach { msg ->
                batch.update(col.document(msg.id), "status", "READ")
            }
            batch.commit().awaitOfflineSafe(isOnline)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$threadId/messages")
        }
    }

    suspend fun markIncomingMessagesAsDelivered(threadId: String, currentUid: String, messages: List<ChatMessage>) {
        if (!isOnline()) return
        val toDeliver = messages.filter { it.recipientUid == currentUid && it.status == "SENT" && it.id.isNotBlank() }
        if (toDeliver.isEmpty()) return
        try {
            val batch = db.batch()
            val col = db.collection("chats").document(threadId).collection("messages")
            toDeliver.forEach { msg ->
                batch.update(col.document(msg.id), "status", "DELIVERED")
            }
            batch.commit().awaitOfflineSafe(isOnline)
        } catch (_: Exception) {
            // Best-effort delivery receipt upgrade
        }
    }

    // --- Team Meetings & Training Invitations ---

    fun observeMeetings(uid: String): Flow<List<TeamMeeting>> {
        val targetedFlow = db.collection("meetings")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TeamMeeting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "meetings")
                emit(emptyList())
            }
        val allUsersFlow = db.collection("meetings")
            .whereEqualTo("audienceType", "ALL_USERS")
            .snapshots()
            .map { snap ->
                snap.toObjects(TeamMeeting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "meetings")
                emit(emptyList())
            }
        return combine(targetedFlow, allUsersFlow) { targeted, publicAll ->
            (targeted + publicAll)
                .groupBy { it.id }
                .values
                .map { group -> group.maxByOrNull { it.joinedUids.size } ?: group.first() }
                .sortedWith(
                    compareByDescending<TeamMeeting> { it.dateBdt }
                        .thenByDescending { it.startTime24 }
                        .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                )
        }
    }

    suspend fun createMeeting(
        organizer: UserProfile,
        title: String,
        meetingType: String,
        description: String,
        dateBdt: String,
        timeBdt: String,
        startTime24: String,
        placeOrLink: String,
        audienceType: String,
        recipientUids: List<String>
    ): Result<String> {
        val cleanTitle = title.trim().take(160)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("মিটিং বা ট্রেনিংয়ের শিরোনাম লিখুন"))
        }
        val cleanType = if (meetingType == "TRAINING") "TRAINING" else "MEETING"
        val cleanAudience = when (audienceType) {
            "ALL_USERS", "SELECTED", "TEAM_AND_LEADERS" -> audienceType
            else -> "MY_TEAM"
        }
        val invited = recipientUids.filter { it.isNotBlank() && it != organizer.uid }.distinct().take(499)
        val participants = (listOf(organizer.uid) + invited).distinct().take(500)
        val meetingRef = db.collection("meetings").document()
        val meetingId = meetingRef.id
        val safeDesig = organizer.designation.takeIf { it in listOf("FA", "UM", "BM", "AM") } ?: "FA"

        val meetingPayload = mapOf(
            "title" to cleanTitle,
            "meetingType" to cleanType,
            "description" to description.trim().take(1000),
            "dateBdt" to dateBdt,
            "timeBdt" to timeBdt.trim().take(40),
            "startTime24" to startTime24.trim().take(10),
            "placeOrLink" to placeOrLink.trim().take(300),
            "audienceType" to cleanAudience,
            "organizerUid" to organizer.uid,
            "organizerName" to organizer.name.trim().ifBlank { "টিম লিডার" }.take(120),
            "organizerDesignation" to safeDesig,
            "invitedUids" to invited,
            "participantUids" to participants,
            "joinedUids" to emptyList<String>(),
            "joinedNames" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val notifTitle = if (cleanType == "TRAINING") {
            "নতুন ট্রেনিং আমন্ত্রণ: $cleanTitle"
        } else {
            "নতুন মিটিং আমন্ত্রণ: $cleanTitle"
        }.take(150)

        val notifBody = buildString {
            append("${organizer.name}: ${BangladeshTime.formatDisplayDate(dateBdt)} • ${timeBdt.trim()}")
            if (placeOrLink.isNotBlank()) append(" • ${placeOrLink.trim()}")
            append(" — জয়েন করতে ট্যাপ করুন")
        }.take(500)

        return try {
            val firstBatch = db.batch()
            firstBatch.set(meetingRef, meetingPayload)
            val firstChunk = invited.take(350)
            firstChunk.forEach { targetUid ->
                val notifRef = db.collection("notifications").document()
                firstBatch.set(
                    notifRef,
                    mapOf(
                        "recipientUid" to targetUid,
                        "senderUid" to organizer.uid,
                        "senderName" to organizer.name,
                        "type" to "MEETING",
                        "title" to notifTitle,
                        "body" to notifBody,
                        "targetRoute" to "meeting",
                        "targetId" to meetingId,
                        "isRead" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            firstBatch.commit().awaitOfflineSafe(isOnline)

            val remaining = invited.drop(350)
            remaining.chunked(400).forEach { chunk ->
                val nextBatch = db.batch()
                chunk.forEach { targetUid ->
                    val notifRef = db.collection("notifications").document()
                    nextBatch.set(
                        notifRef,
                        mapOf(
                            "recipientUid" to targetUid,
                            "senderUid" to organizer.uid,
                            "senderName" to organizer.name,
                            "type" to "MEETING",
                            "title" to notifTitle,
                            "body" to notifBody,
                            "targetRoute" to "meeting",
                            "targetId" to meetingId,
                            "isRead" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                nextBatch.commit().awaitOfflineSafe(isOnline)
            }
            Result.success(meetingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "meetings/$meetingId")
            Result.failure(e)
        }
    }

    suspend fun joinMeeting(
        meetingId: String,
        user: UserProfile,
        knownMeeting: TeamMeeting? = null
    ): Result<Boolean> {
        if (meetingId.isBlank()) {
            return Result.failure(IllegalArgumentException("মিটিং আইডি সঠিক নয়"))
        }
        knownMeeting?.let { known ->
            val window = BangladeshTime.evaluateMeetingJoinWindow(
                dateBdt = known.dateBdt,
                startTime24 = known.startTime24,
                timeBdt = known.timeBdt
            )
            if (!window.canJoin) {
                return Result.failure(IllegalStateException(window.reasonBn))
            }
        }
        val meetingRef = db.collection("meetings").document(meetingId)
        val cleanName = user.name.trim().ifBlank { "সদস্য" }.take(120)

        return try {
            val newlyJoined = if (isOnline()) {
                db.runTransaction { tx ->
                    val snap = tx.get(meetingRef)
                    if (!snap.exists()) {
                        throw IllegalStateException("মিটিংটি পাওয়া যায়নি")
                    }
                    val dateBdt = snap.getString("dateBdt").orEmpty()
                    val startTime24 = snap.getString("startTime24").orEmpty()
                    val timeBdt = snap.getString("timeBdt").orEmpty()
                    val window = BangladeshTime.evaluateMeetingJoinWindow(dateBdt, startTime24, timeBdt)
                    if (!window.canJoin) {
                        throw IllegalStateException(window.reasonBn)
                    }
                    val existingUids = (snap.get("joinedUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    if (user.uid in existingUids) {
                        false
                    } else {
                        val existingNames = (snap.get("joinedNames") as? List<*>)
                            ?.filterIsInstance<String>()
                            .orEmpty()
                        tx.update(
                            meetingRef,
                            mapOf(
                                "joinedUids" to (existingUids + user.uid).distinct().take(500),
                                "joinedNames" to (existingNames + cleanName).take(500),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }
                }.await()
            } else {
                val base = knownMeeting
                    ?: runCatching { meetingRef.get(Source.CACHE).await().toObject(TeamMeeting::class.java) }.getOrNull()
                if (base != null) {
                    val window = BangladeshTime.evaluateMeetingJoinWindow(
                        dateBdt = base.dateBdt,
                        startTime24 = base.startTime24,
                        timeBdt = base.timeBdt
                    )
                    if (!window.canJoin) {
                        return Result.failure(IllegalStateException(window.reasonBn))
                    }
                }
                if (base != null && user.uid in base.joinedUids) {
                    false
                } else {
                    val nextUids = ((base?.joinedUids ?: emptyList()) + user.uid).distinct().take(500)
                    val nextNames = ((base?.joinedNames ?: emptyList()) + cleanName).take(500)
                    meetingRef.update(
                        mapOf(
                            "joinedUids" to nextUids,
                            "joinedNames" to nextNames,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitOfflineSafe(isOnline)
                    true
                }
            }
            Result.success(newlyJoined)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "meetings/$meetingId")
            Result.failure(e)
        }
    }

    suspend fun deleteMeeting(meetingId: String): Result<Unit> {
        if (meetingId.isBlank()) {
            return Result.failure(IllegalArgumentException("মিটিং আইডি সঠিক নয়"))
        }
        return try {
            db.collection("meetings").document(meetingId).delete().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "meetings/$meetingId")
            Result.failure(e)
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        handleFirestoreError(firestoreError ?: error, op, path)
    }
}
