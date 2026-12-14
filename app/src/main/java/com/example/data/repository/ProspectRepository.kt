package com.example.data.repository

import com.example.data.model.PhoneRegistryEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreOfflineHelper.awaitOfflineSafe
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.domain.time.BangladeshTime
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ProspectRepository(
    private val db: FirebaseFirestore,
    private val isOnline: () -> Boolean = { true }
) {

    fun observeOwnProspects(uid: String): Flow<List<Prospect>> =
        db.collection("prospects")
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Prospect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "prospects")
                throw error
            }

    fun observeTeamProspects(leaderUid: String): Flow<List<Prospect>> =
        db.collection("prospects")
            .whereArrayContains("ancestorUids", leaderUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Prospect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "prospects")
                throw error
            }

    fun observeProspectById(prospectId: String): Flow<Prospect?> =
        db.collection("prospects").document(prospectId)
            .snapshots()
            .map { snap ->
                snap.toObject(Prospect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.GET, "prospects/$prospectId")
                throw error
            }

    fun observeProspectHistory(
        prospectId: String,
        ownerUid: String,
        viewerUid: String
    ): Flow<List<ProspectHistoryEvent>> {
        val base = db.collection("prospects").document(prospectId).collection("history")
        val query = if (ownerUid == viewerUid) {
            base.whereEqualTo("ownerUid", ownerUid)
        } else {
            base.whereArrayContains("ancestorUids", viewerUid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(
                    ProspectHistoryEvent::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "prospects/$prospectId/history")
                throw error
            }
    }

    suspend fun fetchHistoryOnce(
        prospectId: String,
        ownerUid: String,
        viewerUid: String
    ): List<ProspectHistoryEvent> {
        val base = db.collection("prospects").document(prospectId).collection("history")
        val query = if (ownerUid == viewerUid) {
            base.whereEqualTo("ownerUid", ownerUid)
        } else {
            base.whereArrayContains("ancestorUids", viewerUid)
        }
        return runCatching {
            val snap = if (isOnline()) {
                runCatching { query.get().await() }.getOrElse { query.get(Source.CACHE).await() }
            } else {
                query.get(Source.CACHE).await()
            }
            snap.toObjects(
                ProspectHistoryEvent::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
        }.getOrDefault(emptyList())
    }

    suspend fun findDuplicatePhone(normalizedPhone: String): PhoneRegistryEntry? {
        if (normalizedPhone.length != 11) return null
        val docRef = db.collection("phone_registry").document(normalizedPhone)
        return try {
            val snap = if (isOnline()) {
                runCatching { docRef.get().await() }.getOrElse { docRef.get(Source.CACHE).await() }
            } else {
                docRef.get(Source.CACHE).await()
            }
            if (snap.exists()) {
                snap.toObject(PhoneRegistryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun createProspect(
        owner: UserProfile,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String = "",
        status: String,
        age: Int,
        followUpDateBdt: String,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        comment: String,
        cycleEndDay: Int
    ): Result<String> {
        return try {
            val todayIso = BangladeshTime.todayIso()
            val monthKey = BangladeshTime.currentMonthKey(cycleEndDay)
            val nowBdt = BangladeshTime.formatNowDateTimeBn()
            val docRef = db.collection("prospects").document()

            val initialPlanShownCount = if (status in listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
            val initialProposalCompletedCount = if (status in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
            val initialConvertedDateBdt = if (status == "CUSTOMER" || status == "TEAM_MEMBER") todayIso else ""

            val prospectPayload = mutableMapOf<String, Any>(
                "ownerUid" to owner.uid,
                "ownerName" to owner.name,
                "ancestorUids" to owner.ancestorUids,
                "namePrimary" to namePrimary.trim(),
                "nameSecondary" to nameSecondary.trim(),
                "phones" to phones,
                "normalizedPhones" to normalizedPhones,
                "occupation" to occupation,
                "occupationDetail" to occupationDetail.trim(),
                "status" to status,
                "age" to age,
                "followUpDateBdt" to followUpDateBdt,
                "reminderIntervalDays" to 3,
                "address" to address.trim(),
                "visitType" to visitType,
                "visitTypeOther" to visitTypeOther.trim(),
                "visitArea" to visitArea,
                "meetingPlace" to meetingPlace.trim(),
                "lastComment" to comment.trim(),
                "lastCommentDateBdt" to if (comment.isNotBlank()) todayIso else "",
                "planShownCount" to initialPlanShownCount,
                "proposalCompletedCount" to initialProposalCompletedCount,
                "policyNumber" to "",
                "policyHolderName" to "",
                "policyName" to "",
                "policyPremium" to 0.0,
                "premiumMode" to "",
                "policyTermYears" to 0,
                "policyHolderDobBdt" to "",
                "nomineeName" to "",
                "nomineeRelation" to "",
                "nomineeDobBdt" to "",
                "commissionEarned" to 0.0,
                "convertedDateBdt" to initialConvertedDateBdt,
                "createdDateBdt" to todayIso,
                "createdMonthKey" to monthKey,
                "lastUpdatedByUid" to owner.uid,
                "lastUpdatedByName" to owner.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val historyRef = docRef.collection("history").document()
            val historyPayload = mapOf(
                "ownerUid" to owner.uid,
                "ancestorUids" to owner.ancestorUids,
                "actorUid" to owner.uid,
                "actorName" to owner.name,
                "actorRole" to owner.designation,
                "eventType" to "CREATED",
                "description" to "প্রস্পেক্ট যুক্ত করা হয়েছে ($nowBdt)",
                "createdAtBdt" to nowBdt,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(docRef, prospectPayload)
            batch.set(historyRef, historyPayload)
            for (norm in normalizedPhones.distinct()) {
                val regRef = db.collection("phone_registry").document(norm)
                batch.set(
                    regRef,
                    mapOf(
                        "normalizedPhone" to norm,
                        "ownerUid" to owner.uid,
                        "ownerName" to owner.name,
                        "prospectId" to docRef.id,
                        "createdDateBdt" to todayIso,
                        "status" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val inviteLogRef = db.collection("activity_logs").document()
            batch.set(
                inviteLogRef,
                mapOf(
                    "actorUid" to owner.uid,
                    "prospectOwnerUid" to owner.uid,
                    "prospectId" to docRef.id,
                    "ancestorUids" to owner.ancestorUids,
                    "type" to "INVITE",
                    "dateBdt" to todayIso,
                    "minutes" to 0L,
                    "note" to "নতুন প্রস্পেক্ট যুক্ত: ${namePrimary.trim()}".take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "prospects")
            Result.failure(e)
        }
    }

    suspend fun updateProspectFields(
        prospect: Prospect,
        actor: UserProfile,
        updates: Map<String, Any>,
        historyEventType: String? = null,
        historyDescription: String? = null,
        historyCreatedAtMs: Long? = null,
        historyCreatedAtBdtOverride: String? = null
    ): Result<Unit> {
        return try {
            val docRef = db.collection("prospects").document(prospect.id)
            val fullUpdates = updates.toMutableMap().apply {
                put("lastUpdatedByUid", actor.uid)
                put("lastUpdatedByName", actor.name)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val batch = db.batch()
            batch.update(docRef, fullUpdates)

            val newStatus = updates["status"] as? String
            val updatedNorms = (updates["normalizedPhones"] as? List<*>)
                ?.mapNotNull { it as? String }
                ?.distinct()

            if (updatedNorms != null) {
                val oldNorms = prospect.normalizedPhones.distinct()
                val removed = oldNorms - updatedNorms.toSet()
                val added = updatedNorms - oldNorms.toSet()
                val kept = updatedNorms.intersect(oldNorms.toSet())
                val effectiveStatus = newStatus ?: prospect.status

                if (actor.uid == prospect.ownerUid) {
                    for (oldPhone in removed) {
                        batch.delete(db.collection("phone_registry").document(oldPhone))
                    }
                    for (newPhone in added) {
                        batch.set(
                            db.collection("phone_registry").document(newPhone),
                            mapOf(
                                "normalizedPhone" to newPhone,
                                "ownerUid" to prospect.ownerUid,
                                "ownerName" to prospect.ownerName,
                                "prospectId" to prospect.id,
                                "createdDateBdt" to prospect.createdDateBdt.ifBlank { BangladeshTime.todayIso() },
                                "status" to effectiveStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                if (newStatus != null) {
                    for (norm in kept) {
                        batch.update(
                            db.collection("phone_registry").document(norm),
                            mapOf(
                                "status" to newStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            } else if (newStatus != null) {
                for (norm in prospect.normalizedPhones) {
                    batch.update(
                        db.collection("phone_registry").document(norm),
                        mapOf(
                            "status" to newStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            if (!historyEventType.isNullOrBlank() && !historyDescription.isNullOrBlank()) {
                val nowBdt = historyCreatedAtBdtOverride?.takeIf { it.isNotBlank() }
                    ?: BangladeshTime.formatNowDateTimeBn()
                val actorTag = if (actor.uid != prospect.ownerUid) {
                    "${actor.name} (${actor.designation})"
                } else {
                    actor.name
                }
                val tsValue: Any = historyCreatedAtMs
                    ?.takeIf { it > 0L }
                    ?.let { ms -> com.google.firebase.Timestamp(java.util.Date(minOf(ms, System.currentTimeMillis()))) }
                    ?: FieldValue.serverTimestamp()
                val historyRef = docRef.collection("history").document()
                batch.set(
                    historyRef,
                    mapOf(
                        "ownerUid" to prospect.ownerUid,
                        "ancestorUids" to prospect.ancestorUids,
                        "actorUid" to actor.uid,
                        "actorName" to actorTag,
                        "actorRole" to actor.designation,
                        "eventType" to historyEventType,
                        "description" to historyDescription,
                        "createdAtBdt" to nowBdt,
                        "createdAt" to tsValue
                    )
                )
            }

            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "prospects/${prospect.id}")
            Result.failure(e)
        }
    }

    suspend fun addHistoryNote(
        prospect: Prospect,
        actor: UserProfile,
        eventType: String,
        description: String,
        alsoUpdateLastComment: String? = null,
        historyCreatedAtMs: Long? = null,
        historyCreatedAtBdtOverride: String? = null,
        historyDocId: String? = null
    ): Result<Unit> {
        return try {
            val nowBdt = historyCreatedAtBdtOverride?.takeIf { it.isNotBlank() }
                ?: BangladeshTime.formatNowDateTimeBn()
            val todayIso = BangladeshTime.todayIso()
            val docRef = db.collection("prospects").document(prospect.id)
            val historyRef = if (!historyDocId.isNullOrBlank()) {
                docRef.collection("history").document(historyDocId)
            } else {
                docRef.collection("history").document()
            }
            val actorTag = if (actor.uid != prospect.ownerUid) {
                "${actor.name} (${actor.designation})"
            } else {
                actor.name
            }
            val tsValue: Any = historyCreatedAtMs
                ?.takeIf { it > 0L }
                ?.let { ms -> com.google.firebase.Timestamp(java.util.Date(minOf(ms, System.currentTimeMillis()))) }
                ?: FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                historyRef,
                mapOf(
                    "ownerUid" to prospect.ownerUid,
                    "ancestorUids" to prospect.ancestorUids,
                    "actorUid" to actor.uid,
                    "actorName" to actorTag,
                    "actorRole" to actor.designation,
                    "eventType" to eventType,
                    "description" to description,
                    "createdAtBdt" to nowBdt,
                    "createdAt" to tsValue
                )
            )
            if (alsoUpdateLastComment != null) {
                batch.update(
                    docRef,
                    mapOf(
                        "lastComment" to alsoUpdateLastComment,
                        "lastCommentDateBdt" to todayIso,
                        "lastUpdatedByUid" to actor.uid,
                        "lastUpdatedByName" to actor.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "prospects/${prospect.id}/history")
            Result.failure(e)
        }
    }

    /**
     * Upserts a restored prospect from a local backup into Firestore without overwriting
     * its historical creation/conversion dates or creating duplicate CREATED/INVITE logs.
     */
    suspend fun upsertRestoredProspect(
        owner: UserProfile,
        prospect: Prospect,
        cycleEndDay: Int
    ): Result<String> {
        return try {
            val todayIso = BangladeshTime.todayIso()
            val cleanId = prospect.id.takeIf {
                it.isNotBlank() && !it.startsWith("offline_") && Regex("^[a-zA-Z0-9_\\-]+$").matches(it)
            }
            val docRef = if (cleanId != null) {
                db.collection("prospects").document(cleanId)
            } else {
                db.collection("prospects").document()
            }
            val createdDate = prospect.createdDateBdt.takeIf { it.length == 10 } ?: todayIso
            val monthKey = prospect.createdMonthKey.ifBlank { BangladeshTime.currentMonthKey(cycleEndDay) }
            val phones = prospect.phones.ifEmpty { prospect.normalizedPhones }
            val normPhones = prospect.normalizedPhones.ifEmpty { phones }.distinct()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to owner.uid,
                "ownerName" to owner.name,
                "ancestorUids" to owner.ancestorUids,
                "namePrimary" to prospect.namePrimary.ifBlank { "প্রস্পেক্ট" }.take(120),
                "nameSecondary" to prospect.nameSecondary.take(120),
                "phones" to phones,
                "normalizedPhones" to normPhones,
                "occupation" to prospect.occupation.take(60),
                "occupationDetail" to prospect.occupationDetail.take(150),
                "status" to prospect.status.ifBlank { "LEAD" },
                "age" to prospect.age.coerceIn(0L, 120L),
                "followUpDateBdt" to prospect.followUpDateBdt.take(20),
                "reminderIntervalDays" to prospect.reminderIntervalDays.coerceIn(0L, 365L),
                "address" to prospect.address.take(300),
                "visitType" to prospect.visitType.take(60),
                "visitTypeOther" to prospect.visitTypeOther.take(120),
                "visitArea" to prospect.visitArea.take(80),
                "meetingPlace" to prospect.meetingPlace.take(120),
                "lastComment" to prospect.lastComment.take(500),
                "lastCommentDateBdt" to prospect.lastCommentDateBdt.take(20),
                "lastCallAtBdt" to prospect.lastCallAtBdt.take(40),
                "lastCallDateBdt" to prospect.lastCallDateBdt.take(20),
                "lastCallEpochMs" to prospect.lastCallEpochMs,
                "planShownCount" to prospect.planShownCount.coerceIn(0L, 1L),
                "proposalCompletedCount" to prospect.proposalCompletedCount.coerceIn(0L, 1L),
                "policyNumber" to prospect.policyNumber.take(80),
                "policyHolderName" to prospect.policyHolderName.take(120),
                "policyName" to prospect.policyName.take(120),
                "policyPremium" to prospect.policyPremium.coerceAtLeast(0.0),
                "premiumMode" to prospect.premiumMode.take(40),
                "policyTermYears" to prospect.policyTermYears.coerceIn(0L, 100L),
                "policyHolderDobBdt" to prospect.policyHolderDobBdt.take(25),
                "nomineeName" to prospect.nomineeName.take(120),
                "nomineeRelation" to prospect.nomineeRelation.take(60),
                "nomineeDobBdt" to prospect.nomineeDobBdt.take(25),
                "commissionEarned" to prospect.commissionEarned.coerceAtLeast(0.0),
                "convertedDateBdt" to prospect.convertedDateBdt.take(20),
                "createdDateBdt" to createdDate,
                "createdMonthKey" to monthKey,
                "lastUpdatedByUid" to owner.uid,
                "lastUpdatedByName" to owner.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).awaitOfflineSafe(isOnline)
            for (norm in normPhones) {
                if (norm.length == 11 && norm.startsWith("01")) {
                    val regRef = db.collection("phone_registry").document(norm)
                    val canClaim = if (isOnline()) {
                        val existing = runCatching { regRef.get().await() }.getOrNull()
                        existing == null || !existing.exists() || existing.getString("ownerUid") == owner.uid
                    } else {
                        false
                    }
                    if (canClaim) {
                        runCatching {
                            regRef.set(
                                mapOf(
                                    "normalizedPhone" to norm,
                                    "ownerUid" to owner.uid,
                                    "ownerName" to owner.name,
                                    "prospectId" to docRef.id,
                                    "createdDateBdt" to createdDate,
                                    "status" to prospect.status.ifBlank { "LEAD" },
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).awaitOfflineSafe(isOnline)
                        }
                    }
                }
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "prospects")
            Result.failure(e)
        }
    }

    suspend fun deleteProspect(
        prospect: Prospect,
        actor: UserProfile,
        isAdmin: Boolean = false
    ): Result<Unit> {
        return try {
            val docRef = db.collection("prospects").document(prospect.id)
            val batch = db.batch()
            batch.delete(docRef)
            if (isAdmin || actor.uid == prospect.ownerUid) {
                for (norm in prospect.normalizedPhones.distinct()) {
                    if (norm.length == 11 && norm.startsWith("01")) {
                        batch.delete(db.collection("phone_registry").document(norm))
                    }
                }
            }
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "prospects/${prospect.id}")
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
