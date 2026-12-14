package com.example.data.repository

import com.example.data.model.AppSettings
import com.example.data.model.InventoryDistribution
import com.example.data.model.InventoryPayment
import com.example.data.model.InventoryStock
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.remote.FirestoreOfflineHelper.awaitOfflineSafe
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.domain.inventory.DistributionBalanceItem
import com.example.domain.inventory.InventoryPaymentAllocator
import com.example.domain.time.BangladeshTime
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class InventoryAndSchoolRepository(
    private val db: FirebaseFirestore,
    private val isOnline: () -> Boolean = { true }
) {

    // --- Inventory ---

    fun observeStock(uid: String): Flow<List<InventoryStock>> =
        db.collection("inventory_stock")
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(InventoryStock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "inventory_stock")
                throw error
            }

    fun observeDistributions(uid: String): Flow<List<InventoryDistribution>> =
        db.collection("inventory_distributions")
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(InventoryDistribution::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "inventory_distributions")
                throw error
            }

    fun observePayments(uid: String): Flow<List<InventoryPayment>> =
        db.collection("inventory_payments")
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(InventoryPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "inventory_payments")
                throw error
            }

    suspend fun addStock(
        ownerUid: String,
        name: String,
        serialNumbers: List<String>,
        quantity: Int,
        unitPrice: Double,
        extraFields: List<com.example.data.model.InventoryExtraField>
    ): Result<Unit> {
        return try {
            val docRef = db.collection("inventory_stock").document()
            val finalQty = if (serialNumbers.isNotEmpty()) serialNumbers.size else quantity.coerceAtLeast(1)
            val cleanExtras = extraFields
                .filter { it.label.isNotBlank() || it.value.isNotBlank() }
                .take(20)
                .map {
                    com.example.data.model.InventoryExtraField(
                        label = it.label.trim().ifBlank { "অতিরিক্ত তথ্য" },
                        value = it.value.trim()
                    )
                }
            val firstExtra = cleanExtras.firstOrNull()
            docRef.set(
                mapOf(
                    "ownerUid" to ownerUid,
                    "name" to name.trim(),
                    "serialNumbers" to serialNumbers.take(500),
                    "remainingSerials" to serialNumbers.take(500),
                    "totalQuantity" to finalQty,
                    "remainingQuantity" to finalQty,
                    "unitPrice" to unitPrice.coerceAtLeast(0.0),
                    "extraFieldLabel" to (firstExtra?.label ?: ""),
                    "extraFieldValue" to (firstExtra?.value ?: ""),
                    "extraFields" to cleanExtras.map { it.toMap() },
                    "createdAtBdt" to BangladeshTime.formatNowDateTimeBn(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "inventory_stock")
            Result.failure(e)
        }
    }

    suspend fun distributeStock(
        ownerUid: String,
        stock: InventoryStock,
        recipientUid: String,
        recipientName: String,
        distributedSerials: List<String>,
        manualQuantity: Int,
        extraFields: List<com.example.data.model.InventoryExtraField>
    ): Result<Unit> {
        val qty = if (stock.serialNumbers.isNotEmpty()) distributedSerials.size else manualQuantity
        if (qty <= 0 || qty > stock.remainingQuantity) {
            return Result.failure(IllegalArgumentException("পর্যাপ্ত স্টক নেই"))
        }
        if (stock.serialNumbers.isNotEmpty() && distributedSerials.any { it !in stock.remainingSerials }) {
            return Result.failure(IllegalArgumentException("নির্বাচিত সিরিয়াল নাম্বার স্টকে নেই"))
        }

        val totalAmount = stock.unitPrice * qty
        val remainingQty = stock.remainingQuantity - qty
        val remainingSerials = if (stock.serialNumbers.isNotEmpty()) {
            stock.remainingSerials.filterNot { it in distributedSerials }
        } else {
            emptyList()
        }
        val cleanExtras = extraFields
            .filter { it.label.isNotBlank() || it.value.isNotBlank() }
            .take(20)
            .map {
                com.example.data.model.InventoryExtraField(
                    label = it.label.trim().ifBlank { "অতিরিক্ত তথ্য" },
                    value = it.value.trim()
                )
            }
        val firstExtra = cleanExtras.firstOrNull()

        return try {
            val distRef = db.collection("inventory_distributions").document()
            val stockRef = db.collection("inventory_stock").document(stock.id)
            val batch = db.batch()
            batch.set(
                distRef,
                mapOf(
                    "ownerUid" to ownerUid,
                    "stockId" to stock.id,
                    "itemName" to stock.name,
                    "recipientUid" to recipientUid,
                    "recipientName" to recipientName,
                    "serialNumbers" to distributedSerials.take(500),
                    "quantity" to qty,
                    "unitPrice" to stock.unitPrice,
                    "totalAmount" to totalAmount,
                    "paidAmount" to 0.0,
                    "remainingAmount" to totalAmount,
                    "extraFieldLabel" to (firstExtra?.label ?: ""),
                    "extraFieldValue" to (firstExtra?.value ?: ""),
                    "extraFields" to cleanExtras.map { it.toMap() },
                    "distributedAtBdt" to BangladeshTime.formatNowDateTimeBn(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                stockRef,
                mapOf(
                    "remainingQuantity" to remainingQty,
                    "remainingSerials" to remainingSerials,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "inventory_distributions")
            Result.failure(e)
        }
    }

    suspend fun recordRecipientPayment(
        ownerUid: String,
        recipientUid: String,
        recipientName: String,
        unpaidDistributions: List<InventoryDistribution>,
        paymentAmount: Double,
        hasAnyDistributions: Boolean = unpaidDistributions.isNotEmpty()
    ): Result<Unit> {
        if (paymentAmount <= 0.0) {
            return Result.failure(IllegalArgumentException("সঠিক টাকার পরিমাণ লিখুন"))
        }
        val items = unpaidDistributions.map {
            DistributionBalanceItem(
                distributionId = it.id,
                itemName = it.itemName,
                totalAmount = it.totalAmount,
                paidAmount = it.paidAmount,
                remainingAmount = it.remainingAmount
            )
        }
        val (allocations, _) = InventoryPaymentAllocator.allocateLowestRemainingFirst(items, paymentAmount)
        if (allocations.isEmpty() && !hasAnyDistributions) {
            return Result.failure(IllegalArgumentException("পরিশোধযোগ্য কোনো বিতরণ ফাইল নেই"))
        }

        return try {
            val batch = db.batch()
            for (alloc in allocations) {
                val distRef = db.collection("inventory_distributions").document(alloc.distributionId)
                batch.update(
                    distRef,
                    mapOf(
                        "paidAmount" to alloc.newPaidAmount,
                        "remainingAmount" to alloc.newRemainingAmount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val payRef = db.collection("inventory_payments").document()
            batch.set(
                payRef,
                mapOf(
                    "ownerUid" to ownerUid,
                    "recipientUid" to recipientUid,
                    "recipientName" to recipientName,
                    "amountPaid" to paymentAmount,
                    "allocations" to allocations.map {
                        mapOf(
                            "distributionId" to it.distributionId,
                            "itemName" to it.itemName,
                            "appliedAmount" to it.appliedAmount
                        )
                    },
                    "paidAtBdt" to BangladeshTime.formatNowDateTimeBn(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "inventory_payments")
            Result.failure(e)
        }
    }

    /**
     * Deletes ONLY the remaining stock entry; previously created distributions and payments stay untouched.
     */
    suspend fun deleteStock(stockId: String): Result<Unit> {
        if (stockId.isBlank()) {
            return Result.failure(IllegalArgumentException("স্টক আইডি পাওয়া যায়নি"))
        }
        return try {
            db.collection("inventory_stock").document(stockId).delete().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "inventory_stock/$stockId")
            Result.failure(e)
        }
    }

    /**
     * Deletes a distribution and removes or adjusts any associated payment allocations so the deleted
     * distribution's monetary figures are completely excluded from payment totals and histories.
     */
    suspend fun deleteDistribution(
        distribution: InventoryDistribution,
        allPayments: List<InventoryPayment>,
        allDistributions: List<InventoryDistribution>
    ): Result<Unit> {
        if (distribution.id.isBlank()) {
            return Result.failure(IllegalArgumentException("বিতরণ আইডি পাওয়া যায়নি"))
        }
        return try {
            val batch = db.batch()
            batch.delete(db.collection("inventory_distributions").document(distribution.id))

            val recipientOtherDistCount = allDistributions.count {
                it.recipientUid == distribution.recipientUid && it.id != distribution.id
            }

            allPayments.filter { it.id.isNotBlank() }.forEach { payment ->
                val matchedAllocs = payment.allocations.filter { alloc ->
                    (alloc["distributionId"] as? String) == distribution.id
                }
                if (matchedAllocs.isNotEmpty()) {
                    val subtracted = matchedAllocs.sumOf { (it["appliedAmount"] as? Number)?.toDouble() ?: 0.0 }
                    val remainingAllocs = payment.allocations.filterNot { alloc ->
                        (alloc["distributionId"] as? String) == distribution.id
                    }
                    val newPaidAmount = (payment.amountPaid - subtracted).coerceAtLeast(0.0)
                    val payRef = db.collection("inventory_payments").document(payment.id)
                    if (remainingAllocs.isEmpty() || newPaidAmount <= 0.01) {
                        batch.delete(payRef)
                    } else {
                        batch.update(
                            payRef,
                            mapOf(
                                "amountPaid" to newPaidAmount,
                                "allocations" to remainingAllocs
                            )
                        )
                    }
                } else if (
                    payment.allocations.isEmpty() &&
                    payment.recipientUid == distribution.recipientUid &&
                    recipientOtherDistCount == 0
                ) {
                    batch.delete(db.collection("inventory_payments").document(payment.id))
                }
            }

            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "inventory_distributions/${distribution.id}")
            Result.failure(e)
        }
    }

    /**
     * Deletes a recorded payment and restores the allocated paid/remaining balances on affected distributions.
     */
    suspend fun deletePayment(
        payment: InventoryPayment,
        distributions: List<InventoryDistribution>
    ): Result<Unit> {
        if (payment.id.isBlank()) {
            return Result.failure(IllegalArgumentException("পেমেন্ট আইডি পাওয়া যায়নি"))
        }
        return try {
            val batch = db.batch()
            val distById = distributions.associateBy { it.id }
            val appliedByDistId = mutableMapOf<String, Double>()
            payment.allocations.forEach { alloc ->
                val distId = (alloc["distributionId"] as? String).orEmpty()
                val applied = (alloc["appliedAmount"] as? Number)?.toDouble() ?: 0.0
                if (distId.isNotBlank() && applied > 0.0) {
                    appliedByDistId[distId] = (appliedByDistId[distId] ?: 0.0) + applied
                }
            }
            appliedByDistId.forEach { (distId, applied) ->
                val dist = distById[distId]
                if (dist != null) {
                    val newPaid = (dist.paidAmount - applied).coerceAtLeast(0.0)
                    val newRem = (dist.totalAmount - newPaid).coerceAtLeast(0.0)
                    batch.update(
                        db.collection("inventory_distributions").document(distId),
                        mapOf(
                            "paidAmount" to newPaid,
                            "remainingAmount" to newRem,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.delete(db.collection("inventory_payments").document(payment.id))
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "inventory_payments/${payment.id}")
            Result.failure(e)
        }
    }

    // --- School & Admin Config ---

    private fun DocumentSnapshot.toSchoolTipSafe(): SchoolTip? {
        if (!exists()) return null
        val obj = toObject(SchoolTip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        val pubFlag = getBoolean("isPublished") ?: getBoolean("published") ?: obj.isPublished
        return obj.copy(isPublished = pubFlag)
    }

    fun observeTips(): Flow<List<SchoolTip>> =
        db.collection("school_tips")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toSchoolTipSafe() }
                    .sortedByDescending {
                        maxOf(it.publishedAtMs, it.createdAt?.toDate()?.time ?: 0L)
                    }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "school_tips")
                throw error
            }

    fun observeReadsForTip(tipId: String): Flow<List<com.example.data.model.SchoolTipReadReceipt>> {
        if (tipId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("school_tips").document(tipId).collection("reads")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    com.example.data.model.SchoolTipReadReceipt::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.seenAtMs }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "school_tips/$tipId/reads")
                emit(emptyList())
            }
    }

    suspend fun fetchAllTipReadReceiptsOnce(
        tipIds: List<String>
    ): Map<String, List<com.example.data.model.SchoolTipReadReceipt>> {
        if (tipIds.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, List<com.example.data.model.SchoolTipReadReceipt>>()
        for (tipId in tipIds.take(40)) {
            val reads = runCatching {
                db.collection("school_tips").document(tipId).collection("reads").get().await()
                    .toObjects(
                        com.example.data.model.SchoolTipReadReceipt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    .sortedByDescending { it.seenAtMs }
            }.getOrDefault(emptyList())
            result[tipId] = reads
        }
        return result
    }

    suspend fun recordTipViewedFromNotification(
        tipId: String,
        viewer: com.example.data.model.UserProfile
    ): Result<Unit> {
        if (tipId.isBlank() || viewer.uid.isBlank()) return Result.success(Unit)
        return try {
            val nowMs = BangladeshTime.nowEpochMs()
            db.collection("school_tips").document(tipId)
                .collection("reads").document(viewer.uid)
                .set(
                    mapOf(
                        "tipId" to tipId,
                        "uid" to viewer.uid,
                        "userName" to viewer.name.trim().ifBlank { "ব্যবহারকারী" }.take(120),
                        "email" to viewer.email.trim().take(160),
                        "phone" to viewer.phone.trim().take(40),
                        "seenAtBdt" to BangladeshTime.formatEpochDateTimeBn(nowMs),
                        "seenAtMs" to nowMs
                    )
                ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "school_tips/$tipId/reads/${viewer.uid}")
            Result.failure(e)
        }
    }

    fun observeBooks(): Flow<List<SchoolBook>> =
        db.collection("school_books")
            .snapshots()
            .map { snap ->
                snap.toObjects(SchoolBook::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "school_books")
                throw error
            }

    fun observeAppSettings(): Flow<AppSettings> =
        db.collection("app_config").document("global")
            .snapshots()
            .map { snap ->
                val obj = snap.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                obj?.copy(updateUrl = obj.resolvedUpdateUrl()) ?: AppSettings(cycleEndDay = 15L)
            }
            .catch { error ->
                logFlowError(error, OperationType.GET, "app_config/global")
                emit(AppSettings(cycleEndDay = 15L))
            }

    private suspend fun fetchDirectoryRecipientUids(excludeUid: String): List<String> {
        val dirUids = runCatching {
            db.collection("user_directory").get().await()
                .documents.mapNotNull { doc ->
                    val uid = doc.getString("uid").orEmpty().ifBlank { doc.id }
                    val active = doc.getBoolean("isActive") ?: true
                    uid.takeIf { active && it.isNotBlank() && it != excludeUid }
                }
        }.getOrDefault(emptyList())
        return dirUids.distinct()
    }

    suspend fun addTip(
        admin: com.example.data.model.UserProfile?,
        adminUid: String,
        title: String,
        details: String,
        publishDateBdt: String = BangladeshTime.todayIso(),
        recipientUids: List<String> = emptyList()
    ): Result<String> {
        return try {
            val cleanTitle = title.trim()
            val cleanDetails = details.trim()
            if (cleanTitle.isBlank() || cleanDetails.isBlank()) {
                return Result.failure(IllegalArgumentException("টিপসের শিরোনাম এবং বিস্তারিত লিখুন"))
            }
            val todayIso = BangladeshTime.todayIso()
            val targetDate = publishDateBdt.takeIf { it.length == 10 } ?: todayIso

            val rawRecipients = recipientUids
                .filter { it.isNotBlank() && it != adminUid }
                .distinct()
                .ifEmpty { fetchDirectoryRecipientUids(adminUid) }

            val docRef = db.collection("school_tips").document()
            val scheduleMap = SchoolTip.buildStaggeredDeliveryDates(
                tipSeed = docRef.id,
                baseDateIso = targetDate,
                recipientUids = rawRecipients
            )
            val dueTodayUids = scheduleMap
                .filterValues { date -> date.length == 10 && date <= todayIso }
                .keys
                .toList()
            val anyDeliveredNow = dueTodayUids.isNotEmpty()
            val nowMs = if (anyDeliveredNow) BangladeshTime.nowEpochMs() else 0L
            val nowBdt = if (anyDeliveredNow) BangladeshTime.formatEpochDateTimeBn(nowMs) else ""

            docRef.set(
                mapOf(
                    "title" to cleanTitle,
                    "details" to cleanDetails,
                    "createdByUid" to adminUid,
                    "publishDateBdt" to targetDate,
                    "isPublished" to anyDeliveredNow,
                    "publishedAtMs" to nowMs,
                    "publishedAtBdt" to nowBdt,
                    "staggerPerUser" to true,
                    "userDeliveryDates" to scheduleMap,
                    "notifiedUids" to dueTodayUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)

            if (dueTodayUids.isNotEmpty()) {
                dispatchTipNotifications(
                    tipId = docRef.id,
                    title = cleanTitle,
                    details = cleanDetails,
                    senderUid = adminUid,
                    senderName = admin?.name?.ifBlank { "অ্যাডমিন" } ?: "অ্যাডমিন",
                    recipientUids = dueTodayUids
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "school_tips")
            Result.failure(e)
        }
    }

    suspend fun updateTip(
        tip: SchoolTip,
        title: String,
        details: String,
        publishDateBdt: String,
        recipientUids: List<String> = emptyList(),
        admin: com.example.data.model.UserProfile? = null,
        adminUid: String = tip.createdByUid
    ): Result<Unit> {
        if (tip.id.isBlank()) {
            return Result.failure(IllegalArgumentException("টিপস আইডি পাওয়া যায়নি"))
        }
        val cleanTitle = title.trim()
        val cleanDetails = details.trim()
        if (cleanTitle.isBlank() || cleanDetails.isBlank()) {
            return Result.failure(IllegalArgumentException("টিপসের শিরোনাম এবং বিস্তারিত লিখুন"))
        }
        return try {
            val todayIso = BangladeshTime.todayIso()
            val targetDate = publishDateBdt.takeIf { it.length == 10 } ?: tip.resolvedPublishDateBdt().ifBlank { todayIso }
            val dateChanged = targetDate != tip.resolvedPublishDateBdt()

            val knownUids = (recipientUids + tip.userDeliveryDates.keys)
                .filter { it.isNotBlank() && it != adminUid }
                .distinct()
                .ifEmpty { fetchDirectoryRecipientUids(adminUid) }

            val updatedSchedule = if (tip.staggerPerUser || tip.userDeliveryDates.isNotEmpty() || dateChanged) {
                if (dateChanged || tip.userDeliveryDates.isEmpty()) {
                    SchoolTip.buildStaggeredDeliveryDates(
                        tipSeed = tip.id,
                        baseDateIso = targetDate,
                        recipientUids = knownUids
                    )
                } else {
                    val missingUids = knownUids.filter { it !in tip.userDeliveryDates }
                    if (missingUids.isEmpty()) {
                        tip.userDeliveryDates
                    } else {
                        val existing = tip.userDeliveryDates.toMutableMap()
                        val extra = SchoolTip.buildStaggeredDeliveryDates(
                            tipSeed = "${tip.id}_extra",
                            baseDateIso = maxOf(targetDate, todayIso),
                            recipientUids = missingUids
                        )
                        existing.putAll(extra)
                        existing
                    }
                }
            } else {
                emptyMap()
            }

            val updatedStagger = tip.staggerPerUser || updatedSchedule.isNotEmpty()
            val existingNotified = if (dateChanged) emptyList() else tip.notifiedUids
            val dueTodayNewUids = if (updatedStagger) {
                updatedSchedule
                    .filter { (uid, date) -> date.length == 10 && date <= todayIso && uid !in existingNotified }
                    .keys
                    .toList()
            } else if (targetDate <= todayIso) {
                knownUids.filter { it !in existingNotified }
            } else {
                emptyList()
            }

            val anyDeliveredNow = if (updatedStagger) {
                updatedSchedule.values.any { it.length == 10 && it <= todayIso }
            } else {
                targetDate <= todayIso
            }
            val nowMs = if (anyDeliveredNow) {
                tip.publishedAtMs.takeIf { it > 0L && !dateChanged } ?: BangladeshTime.nowEpochMs()
            } else {
                0L
            }
            val nowBdt = if (anyDeliveredNow) {
                tip.publishedAtBdt.takeIf { it.isNotBlank() && !dateChanged } ?: BangladeshTime.formatEpochDateTimeBn(nowMs)
            } else {
                ""
            }
            val mergedNotified = (existingNotified + dueTodayNewUids).distinct().take(500)

            db.collection("school_tips").document(tip.id).update(
                mapOf(
                    "title" to cleanTitle,
                    "details" to cleanDetails,
                    "publishDateBdt" to targetDate,
                    "isPublished" to anyDeliveredNow,
                    "publishedAtMs" to nowMs,
                    "publishedAtBdt" to nowBdt,
                    "staggerPerUser" to updatedStagger,
                    "userDeliveryDates" to updatedSchedule,
                    "notifiedUids" to mergedNotified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)

            if (dueTodayNewUids.isNotEmpty() && adminUid.isNotBlank()) {
                dispatchTipNotifications(
                    tipId = tip.id,
                    title = cleanTitle,
                    details = cleanDetails,
                    senderUid = adminUid,
                    senderName = admin?.name?.ifBlank { "অ্যাডমিন" } ?: "অ্যাডমিন",
                    recipientUids = dueTodayNewUids
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "school_tips/${tip.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteTip(tipId: String): Result<Unit> {
        if (tipId.isBlank()) {
            return Result.failure(IllegalArgumentException("টিপস আইডি পাওয়া যায়নি"))
        }
        return try {
            val readsSnap = runCatching {
                db.collection("school_tips").document(tipId).collection("reads").get().await()
            }.getOrNull()
            if (readsSnap != null && !readsSnap.isEmpty) {
                readsSnap.documents.chunked(350).forEach { chunk ->
                    runCatching {
                        val batch = db.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().awaitOfflineSafe(isOnline)
                    }
                }
            }
            db.collection("school_tips").document(tipId).delete().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "school_tips/$tipId")
            Result.failure(e)
        }
    }

    suspend fun publishDueTipsNow(
        admin: com.example.data.model.UserProfile,
        tips: List<SchoolTip>,
        recipientUids: List<String>
    ) {
        val todayIso = BangladeshTime.todayIso()
        val cleanAllRecipients = recipientUids.filter { it.isNotBlank() && it != admin.uid }.distinct()
        for (tip in tips) {
            if (tip.id.isBlank()) continue
            if (tip.staggerPerUser) {
                val schedule = tip.userDeliveryDates.toMutableMap()
                val missing = cleanAllRecipients.filter { it !in schedule }
                if (missing.isNotEmpty()) {
                    val baseForNew = BangladeshTime.todayDate().plusDays(1L).toString()
                    val extra = SchoolTip.buildStaggeredDeliveryDates(
                        tipSeed = "${tip.id}_late_${missing.size}",
                        baseDateIso = baseForNew,
                        recipientUids = missing
                    )
                    schedule.putAll(extra)
                }
                val dueUids = schedule
                    .filter { (uid, date) ->
                        date.length == 10 && date <= todayIso && uid !in tip.notifiedUids
                    }
                    .keys
                    .toList()
                val scheduleChanged = schedule.size != tip.userDeliveryDates.size
                if (dueUids.isEmpty() && !scheduleChanged) continue

                val nowMs = tip.publishedAtMs.takeIf { it > 0L } ?: BangladeshTime.nowEpochMs()
                val nowBdt = tip.publishedAtBdt.takeIf { it.isNotBlank() } ?: BangladeshTime.formatEpochDateTimeBn(nowMs)
                val anyDelivered = schedule.values.any { it.length == 10 && it <= todayIso }
                val mergedNotified = (tip.notifiedUids + dueUids).distinct().take(500)

                runCatching {
                    db.collection("school_tips").document(tip.id).update(
                        mapOf(
                            "isPublished" to anyDelivered,
                            "publishedAtMs" to if (anyDelivered) nowMs else tip.publishedAtMs,
                            "publishedAtBdt" to if (anyDelivered) nowBdt else tip.publishedAtBdt,
                            "userDeliveryDates" to schedule,
                            "notifiedUids" to mergedNotified,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitOfflineSafe(isOnline)
                    if (dueUids.isNotEmpty()) {
                        dispatchTipNotifications(
                            tipId = tip.id,
                            title = tip.title,
                            details = tip.details,
                            senderUid = admin.uid,
                            senderName = admin.name.ifBlank { "অ্যাডমিন" },
                            recipientUids = dueUids
                        )
                    }
                }
            } else if (!tip.isPublished && tip.publishDateBdt.length == 10 && tip.publishDateBdt <= todayIso) {
                val nowMs = BangladeshTime.nowEpochMs()
                val nowBdt = BangladeshTime.formatEpochDateTimeBn(nowMs)
                runCatching {
                    db.collection("school_tips").document(tip.id).update(
                        mapOf(
                            "isPublished" to true,
                            "publishedAtMs" to nowMs,
                            "publishedAtBdt" to nowBdt,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitOfflineSafe(isOnline)
                    if (cleanAllRecipients.isNotEmpty()) {
                        dispatchTipNotifications(
                            tipId = tip.id,
                            title = tip.title,
                            details = tip.details,
                            senderUid = admin.uid,
                            senderName = admin.name.ifBlank { "অ্যাডমিন" },
                            recipientUids = cleanAllRecipients
                        )
                    }
                }
            }
        }
    }

    private fun buildDeterministicTipNotifId(tipId: String, targetUid: String): String? {
        val raw = "tip_${tipId}_$targetUid"
        return if (raw.length in 1..128 && raw.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) raw else null
    }

    private suspend fun dispatchTipNotifications(
        tipId: String,
        title: String,
        details: String,
        senderUid: String,
        senderName: String,
        recipientUids: List<String>
    ) {
        val cleanRecipients = recipientUids.filter { it.isNotBlank() }.distinct()
        cleanRecipients.chunked(350).forEach { chunk ->
            runCatching {
                val batch = db.batch()
                chunk.forEach { targetUid ->
                    val deterministicId = buildDeterministicTipNotifId(tipId, targetUid)
                    val notifRef = if (deterministicId != null) {
                        db.collection("notifications").document(deterministicId)
                    } else {
                        db.collection("notifications").document()
                    }
                    batch.set(
                        notifRef,
                        mapOf(
                            "recipientUid" to targetUid,
                            "senderUid" to senderUid,
                            "senderName" to senderName,
                            "type" to "SCHOOL_TIP",
                            "title" to "নতুন টিপস: ${title.take(120)}".take(150),
                            "body" to details.take(260),
                            "targetRoute" to "school_tip",
                            "targetId" to tipId,
                            "isRead" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().awaitOfflineSafe(isOnline)
            }
        }
    }

    suspend fun addOrUpdateBook(
        adminUid: String,
        existingBook: SchoolBook?,
        title: String,
        author: String,
        coverUrl: String,
        description: String,
        chapters: List<Map<String, Any>>
    ): Result<Unit> {
        return try {
            if (existingBook == null) {
                val docRef = db.collection("school_books").document()
                docRef.set(
                    mapOf(
                        "title" to title.trim(),
                        "author" to author.trim(),
                        "coverUrl" to coverUrl,
                        "description" to description.trim(),
                        "chapters" to chapters,
                        "createdByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitOfflineSafe(isOnline)
            } else {
                val docRef = db.collection("school_books").document(existingBook.id)
                docRef.update(
                    mapOf(
                        "title" to title.trim(),
                        "author" to author.trim(),
                        "coverUrl" to coverUrl,
                        "description" to description.trim(),
                        "chapters" to chapters,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitOfflineSafe(isOnline)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "school_books")
            Result.failure(e)
        }
    }

    suspend fun updateBusinessCycleEndDate(
        adminUid: String,
        currentSettings: AppSettings,
        newEndDate: java.time.LocalDate
    ): Result<Unit> {
        return try {
            val (activeStart, activeEnd) = BangladeshTime.currentCycleRange(currentSettings)
            val prevSavedEnd = BangladeshTime.parseIsoDate(currentSettings.currentCycleEndDateBdt)
            val existingHistory = currentSettings.parsedCycleHistory().toMutableList()

            val nextStart: java.time.LocalDate
            if (prevSavedEnd != null && !newEndDate.isBefore(prevSavedEnd.plusDays(10L))) {
                val prevStart = BangladeshTime.parseIsoDate(currentSettings.currentCycleStartDateBdt) ?: activeStart
                val closedEntry = com.example.data.model.BusinessCycleEntry(
                    startDateBdt = prevStart.toString(),
                    endDateBdt = prevSavedEnd.toString(),
                    monthKey = "${prevSavedEnd.year}-${prevSavedEnd.monthValue.toString().padStart(2, '0')}"
                )
                if (existingHistory.none { it.startDateBdt == closedEntry.startDateBdt }) {
                    existingHistory.add(closedEntry)
                }
                nextStart = prevSavedEnd.plusDays(1L)
            } else {
                nextStart = BangladeshTime.parseIsoDate(currentSettings.currentCycleStartDateBdt) ?: activeStart
                if (newEndDate.isBefore(nextStart)) {
                    return Result.failure(IllegalArgumentException("শেষ তারিখ শুরুর তারিখ (${BangladeshTime.formatDisplayDate(nextStart.toString())}) এর আগে হতে পারবে না"))
                }
            }

            db.collection("app_config").document("global").set(
                mapOf(
                    "cycleEndDay" to newEndDate.dayOfMonth.coerceIn(1, 28),
                    "currentCycleStartDateBdt" to nextStart.toString(),
                    "currentCycleEndDateBdt" to newEndDate.toString(),
                    "cycleHistory" to existingHistory.takeLast(60).map { it.toMap() },
                    "updatedByUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/global")
            Result.failure(e)
        }
    }

    suspend fun updateCycleEndDay(adminUid: String, endDay: Int): Result<Unit> {
        val clamped = endDay.coerceIn(1, 28)
        return try {
            db.collection("app_config").document("global").set(
                mapOf(
                    "cycleEndDay" to clamped,
                    "updatedByUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/global")
            Result.failure(e)
        }
    }

    suspend fun updateAppUpdateConfig(
        admin: com.example.data.model.UserProfile?,
        adminUid: String,
        currentSettings: AppSettings,
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        releaseNotes: String,
        liveNoticeBanner: String,
        mandatoryUpdate: Boolean,
        recipientUids: List<String> = emptyList()
    ): Result<Unit> {
        return try {
            val nowMs = BangladeshTime.nowEpochMs()
            val cleanUrl = updateUrl.trim().ifBlank { AppSettings.DEFAULT_APP_UPDATE_URL }
            val cleanNotes = releaseNotes.trim()
            val cleanVerName = latestVersionName.trim().ifBlank { "1.0" }
            val safeLatestCode = latestVersionCode.coerceAtLeast(1L)

            val prevCode = if (safeLatestCode > currentSettings.latestVersionCode && currentSettings.latestVersionCode > 0L) {
                currentSettings.latestVersionCode
            } else {
                currentSettings.previousVersionCode.coerceAtLeast(1L)
            }
            val prevName = if (safeLatestCode > currentSettings.latestVersionCode && currentSettings.latestVersionName.isNotBlank()) {
                currentSettings.latestVersionName
            } else {
                currentSettings.previousVersionName.ifBlank { currentSettings.latestVersionName.ifBlank { "1.0" } }
            }

            val nextReleaseNonce = currentSettings.updateReleaseNonce + 1L
            val nextSync = currentSettings.configSyncVersion + 1L

            db.collection("app_config").document("global").set(
                mapOf(
                    "cycleEndDay" to currentSettings.cycleEndDay.coerceIn(1L, 28L),
                    "currentCycleStartDateBdt" to currentSettings.currentCycleStartDateBdt,
                    "currentCycleEndDateBdt" to currentSettings.currentCycleEndDateBdt,
                    "cycleHistory" to currentSettings.cycleHistory,
                    "latestVersionCode" to safeLatestCode,
                    "latestVersionName" to cleanVerName,
                    "previousVersionCode" to prevCode,
                    "previousVersionName" to prevName,
                    "updateUrl" to cleanUrl,
                    "releaseNotes" to cleanNotes,
                    "liveNoticeBanner" to liveNoticeBanner.trim(),
                    "mandatoryUpdate" to mandatoryUpdate,
                    "updateAnnouncedAtMs" to nowMs,
                    "updateReleaseNonce" to nextReleaseNonce,
                    "configSyncVersion" to nextSync,
                    "updatedByUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)

            val cleanRecipients = recipientUids.filter { it.isNotBlank() }.distinct()
            if (cleanRecipients.isNotEmpty()) {
                val bodyText = buildString {
                    append("নতুন ভার্সন: $cleanVerName")
                    if (cleanNotes.isNotBlank()) {
                        append("\nনতুন আপডেটে যা এসেছে: $cleanNotes")
                    }
                    if (mandatoryUpdate) {
                        append("\nএই আপডেটটি বাধ্যতামূলক — ৭ দিনের মধ্যে আপডেট সম্পন্ন করুন।")
                    }
                }.take(490)
                val senderName = admin?.name?.ifBlank { "অ্যাডমিন" } ?: "অ্যাডমিন"
                cleanRecipients.chunked(350).forEach { chunk ->
                    runCatching {
                        val batch = db.batch()
                        chunk.forEach { targetUid ->
                            val notifRef = db.collection("notifications").document()
                            batch.set(
                                notifRef,
                                mapOf(
                                    "recipientUid" to targetUid,
                                    "senderUid" to adminUid,
                                    "senderName" to senderName,
                                    "type" to "APP_UPDATE",
                                    "title" to "অ্যাপস এর নতুন আপডেট এসেছে। শীঘ্রই আপডেট করুন।",
                                    "body" to bodyText,
                                    "targetRoute" to "app_update",
                                    "targetId" to nextReleaseNonce.toString(),
                                    "isRead" to false,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        batch.commit().awaitOfflineSafe(isOnline)
                    }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/global")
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
