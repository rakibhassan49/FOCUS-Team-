package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class DirectLeaderInfo(
    val uid: String = "",
    val name: String = "",
    val designation: String = "UM",
    val phone: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "name" to name,
        "designation" to designation,
        "phone" to phone
    )
}

@IgnoreExtraProperties
data class TargetConfig(
    val period: String = "DAILY", // DAILY, WEEKLY, MONTHLY, YEARLY
    val invite: Int = 5,
    val followUp: Int = 5,
    val planShow: Int = 3,
    val proposalComplete: Int = 2,
    val policySell: Int = 1,
    val trainingMeeting: Int = 1,
    val bookReadingMinutes: Int = 30
) {
    fun toMap(): Map<String, Any> = mapOf(
        "period" to period,
        "invite" to invite,
        "followUp" to followUp,
        "planShow" to planShow,
        "proposalComplete" to proposalComplete,
        "policySell" to policySell,
        "trainingMeeting" to trainingMeeting,
        "bookReadingMinutes" to bookReadingMinutes
    )
}

@IgnoreExtraProperties
data class ChallengeConfig(
    @get:PropertyName("isActive")
    @field:PropertyName("isActive")
    val isActive: Boolean = false,
    val mode: String = "STANDARD_90", // STANDARD_90, CUSTOM
    val startDateBdt: String = "",
    val durationDays: Int = 90,
    val createdByUid: String = "",
    val createdByName: String = "",
    val assignedByLeader: Boolean = false,
    val startedAtBdt: String = "",
    val phase1Prospects: Int = 900,
    val phase2Prospects: Int = 600,
    val phase3Prospects: Int = 300,
    val phase1PlanShow: Int = 90,
    val phase2PlanShow: Int = 120,
    val phase3PlanShow: Int = 150,
    val phase1Proposal: Int = 30,
    val phase2Proposal: Int = 60,
    val phase3Proposal: Int = 90,
    val phase1Customer: Int = 10,
    val phase2Customer: Int = 20,
    val phase3Customer: Int = 30,
    val phase1TeamMember: Int = 3,
    val phase2TeamMember: Int = 5,
    val phase3TeamMember: Int = 7
) {
    val totalProspects: Int get() = phase1Prospects + phase2Prospects + phase3Prospects
    val totalPlanShow: Int get() = phase1PlanShow + phase2PlanShow + phase3PlanShow
    val totalProposal: Int get() = phase1Proposal + phase2Proposal + phase3Proposal
    val totalCustomer: Int get() = phase1Customer + phase2Customer + phase3Customer
    val totalTeamMember: Int get() = phase1TeamMember + phase2TeamMember + phase3TeamMember

    fun toMap(): Map<String, Any> = mapOf(
        "isActive" to isActive,
        "mode" to mode,
        "startDateBdt" to startDateBdt,
        "durationDays" to durationDays,
        "createdByUid" to createdByUid,
        "createdByName" to createdByName,
        "assignedByLeader" to assignedByLeader,
        "startedAtBdt" to startedAtBdt,
        "phase1Prospects" to phase1Prospects,
        "phase2Prospects" to phase2Prospects,
        "phase3Prospects" to phase3Prospects,
        "phase1PlanShow" to phase1PlanShow,
        "phase2PlanShow" to phase2PlanShow,
        "phase3PlanShow" to phase3PlanShow,
        "phase1Proposal" to phase1Proposal,
        "phase2Proposal" to phase2Proposal,
        "phase3Proposal" to phase3Proposal,
        "phase1Customer" to phase1Customer,
        "phase2Customer" to phase2Customer,
        "phase3Customer" to phase3Customer,
        "phase1TeamMember" to phase1TeamMember,
        "phase2TeamMember" to phase2TeamMember,
        "phase3TeamMember" to phase3TeamMember
    )
}

@IgnoreExtraProperties
data class ChallengeStats(
    val bestProgressPct: Double = 0.0,
    val trophyEarned: Boolean = false,
    val completedChallengesCount: Int = 0,
    val qualifyingChallengesCount: Int = 0,
    val toggleCount30d: Int = 0,
    val startStopHistory: List<String> = emptyList(),
    val lastEndedKey: String = "",
    val lastResultSummaryBn: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "bestProgressPct" to bestProgressPct,
        "trophyEarned" to trophyEarned,
        "completedChallengesCount" to completedChallengesCount,
        "qualifyingChallengesCount" to qualifyingChallengesCount,
        "toggleCount30d" to toggleCount30d,
        "startStopHistory" to startStopHistory.takeLast(30),
        "lastEndedKey" to lastEndedKey,
        "lastResultSummaryBn" to lastResultSummaryBn.take(300)
    )
}

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val name: String = "",
    val designation: String = "FA",
    val branch: String = "",
    val email: String = "",
    val phone: String = "",
    val memberIdNumber: String = "",
    val about: String = "",
    val photoUrl: String = "",
    val leaderCode: String = "",
    val joinedLeaderCode: String = "",
    val uplineUid: String = "",
    val ancestorUids: List<String> = emptyList(),
    val directLeaders: List<Map<String, Any>> = emptyList(),
    @get:PropertyName("isActive")
    @field:PropertyName("isActive")
    val isActive: Boolean = false,
    val joiningDateBdt: String = "",
    val customTargets: Map<String, Any> = TargetConfig().toMap(),
    val activeChallenge: Map<String, Any> = emptyMap(),
    val challengeStats: Map<String, Any> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedTargetConfig(): TargetConfig {
        val m = customTargets
        return TargetConfig(
            period = (m["period"] as? String) ?: "DAILY",
            invite = (m["invite"] as? Number)?.toInt() ?: 5,
            followUp = (m["followUp"] as? Number)?.toInt() ?: 5,
            planShow = (m["planShow"] as? Number)?.toInt() ?: 3,
            proposalComplete = (m["proposalComplete"] as? Number)?.toInt() ?: 2,
            policySell = (m["policySell"] as? Number)?.toInt() ?: 1,
            trainingMeeting = (m["trainingMeeting"] as? Number)?.toInt() ?: 1,
            bookReadingMinutes = (m["bookReadingMinutes"] as? Number)?.toInt() ?: 30
        )
    }

    fun parsedChallengeConfig(): ChallengeConfig {
        val m = activeChallenge
        if (m.isEmpty()) return ChallengeConfig(isActive = false)
        return ChallengeConfig(
            isActive = (m["isActive"] as? Boolean) ?: false,
            mode = (m["mode"] as? String) ?: "STANDARD_90",
            startDateBdt = (m["startDateBdt"] as? String).orEmpty(),
            durationDays = ((m["durationDays"] as? Number)?.toInt() ?: 90).coerceIn(1, 365),
            createdByUid = (m["createdByUid"] as? String).orEmpty(),
            createdByName = (m["createdByName"] as? String).orEmpty(),
            assignedByLeader = (m["assignedByLeader"] as? Boolean) ?: false,
            startedAtBdt = (m["startedAtBdt"] as? String).orEmpty(),
            phase1Prospects = ((m["phase1Prospects"] as? Number)?.toInt() ?: 900).coerceAtLeast(0),
            phase2Prospects = ((m["phase2Prospects"] as? Number)?.toInt() ?: 600).coerceAtLeast(0),
            phase3Prospects = ((m["phase3Prospects"] as? Number)?.toInt() ?: 300).coerceAtLeast(0),
            phase1PlanShow = ((m["phase1PlanShow"] as? Number)?.toInt() ?: 90).coerceAtLeast(0),
            phase2PlanShow = ((m["phase2PlanShow"] as? Number)?.toInt() ?: 120).coerceAtLeast(0),
            phase3PlanShow = ((m["phase3PlanShow"] as? Number)?.toInt() ?: 150).coerceAtLeast(0),
            phase1Proposal = ((m["phase1Proposal"] as? Number)?.toInt() ?: 30).coerceAtLeast(0),
            phase2Proposal = ((m["phase2Proposal"] as? Number)?.toInt() ?: 60).coerceAtLeast(0),
            phase3Proposal = ((m["phase3Proposal"] as? Number)?.toInt() ?: 90).coerceAtLeast(0),
            phase1Customer = ((m["phase1Customer"] as? Number)?.toInt() ?: 10).coerceAtLeast(0),
            phase2Customer = ((m["phase2Customer"] as? Number)?.toInt() ?: 20).coerceAtLeast(0),
            phase3Customer = ((m["phase3Customer"] as? Number)?.toInt() ?: 30).coerceAtLeast(0),
            phase1TeamMember = ((m["phase1TeamMember"] as? Number)?.toInt() ?: 3).coerceAtLeast(0),
            phase2TeamMember = ((m["phase2TeamMember"] as? Number)?.toInt() ?: 5).coerceAtLeast(0),
            phase3TeamMember = ((m["phase3TeamMember"] as? Number)?.toInt() ?: 7).coerceAtLeast(0)
        )
    }

    fun parsedChallengeStats(): ChallengeStats {
        val m = challengeStats
        if (m.isEmpty()) return ChallengeStats()
        val bestPct = (m["bestProgressPct"] as? Number)?.toDouble()?.coerceIn(0.0, 100.0) ?: 0.0
        val earned = ((m["trophyEarned"] as? Boolean) ?: false) && bestPct > 85.0
        val rawHistory = (m["startStopHistory"] as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        return ChallengeStats(
            bestProgressPct = bestPct,
            trophyEarned = earned,
            completedChallengesCount = ((m["completedChallengesCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            qualifyingChallengesCount = ((m["qualifyingChallengesCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            toggleCount30d = ((m["toggleCount30d"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            startStopHistory = rawHistory,
            lastEndedKey = (m["lastEndedKey"] as? String).orEmpty(),
            lastResultSummaryBn = (m["lastResultSummaryBn"] as? String).orEmpty()
        )
    }

    fun parsedDirectLeaders(): List<DirectLeaderInfo> {
        return directLeaders.take(3).map { m ->
            DirectLeaderInfo(
                uid = (m["uid"] as? String).orEmpty(),
                name = (m["name"] as? String).orEmpty(),
                designation = (m["designation"] as? String) ?: "UM",
                phone = (m["phone"] as? String).orEmpty()
            )
        }.filter { it.name.isNotBlank() }
    }
}

@IgnoreExtraProperties
data class LeaderCodeMapping(
    @DocumentId val id: String = "",
    val code: String = "",
    val leaderUid: String = "",
    val leaderName: String = "",
    val leaderDesignation: String = "FA",
    val leaderPhone: String = "",
    val branch: String = "",
    val ancestorUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Prospect(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ancestorUids: List<String> = emptyList(),
    val namePrimary: String = "",
    val nameSecondary: String = "",
    val phones: List<String> = emptyList(),
    val normalizedPhones: List<String> = emptyList(),
    val occupation: String = "",
    val occupationDetail: String = "",
    val status: String = "LEAD", // LEAD, CUSTOMER, TEAM_MEMBER
    val age: Long = 0L,
    val followUpDateBdt: String = "",
    val reminderIntervalDays: Long = 3L,
    val address: String = "",
    val visitType: String = "",
    val visitTypeOther: String = "",
    val visitArea: String = "",
    val meetingPlace: String = "",
    val lastComment: String = "",
    val lastCallAtBdt: String = "",
    val lastCallDateBdt: String = "",
    val lastCallEpochMs: Long = 0L,
    val lastCommentDateBdt: String = "",
    val planShownCount: Long = 0L,
    val proposalCompletedCount: Long = 0L,
    val policyNumber: String = "",
    val policyHolderName: String = "",
    val policyName: String = "",
    val policyPremium: Double = 0.0,
    val premiumMode: String = "",
    val policyTermYears: Long = 0L,
    val policyHolderDobBdt: String = "",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val nomineeDobBdt: String = "",
    val commissionEarned: Double = 0.0,
    val convertedDateBdt: String = "",
    val createdDateBdt: String = "",
    val createdMonthKey: String = "",
    val lastUpdatedByUid: String = "",
    val lastUpdatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ProspectHistoryEvent(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ancestorUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val eventType: String = "",
    val description: String = "",
    val createdAtBdt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PhoneRegistryEntry(
    @DocumentId val id: String = "",
    val normalizedPhone: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val prospectId: String = "",
    val createdDateBdt: String = "",
    val status: String = "LEAD",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val dateBdt: String = "",
    val monthKey: String = "",
    val ancestorUids: List<String> = emptyList(),
    val sessions: List<Map<String, Any>> = emptyList(),
    @get:PropertyName("isCheckedIn")
    @field:PropertyName("isCheckedIn")
    val isCheckedIn: Boolean = false,
    val activeCheckInMs: Long = 0L,
    val totalMinutes: Long = 0L,
    val firstCheckInTimeBdt: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val prospectOwnerUid: String = "",
    val prospectId: String = "",
    val ancestorUids: List<String> = emptyList(),
    val type: String = "CALL", // CALL, INVITE, TRAINING, BOOK_READING
    val dateBdt: String = "",
    val minutes: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val type: String = "SYSTEM",
    val title: String = "",
    val body: String = "",
    val targetRoute: String = "",
    val targetId: String = "",
    @get:PropertyName("isRead")
    @field:PropertyName("isRead")
    val isRead: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastSenderUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val recipientUid: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val status: String = "SENT", // SENT, DELIVERED, READ
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class InventoryExtraField(
    val label: String = "",
    val value: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "label" to label.trim().take(120),
        "value" to value.trim().take(240)
    )
}

internal fun parseExtraFieldsList(
    rawList: List<Map<String, Any>>,
    legacyLabel: String,
    legacyValue: String
): List<InventoryExtraField> {
    val parsed = rawList.mapNotNull { entry ->
        val label = (entry["label"] as? String).orEmpty().trim()
        val value = (entry["value"] as? String).orEmpty().trim()
        if (label.isBlank() && value.isBlank()) null
        else InventoryExtraField(label = label.ifBlank { "অতিরিক্ত তথ্য" }, value = value)
    }
    if (parsed.isNotEmpty()) return parsed
    return if (legacyLabel.isNotBlank() || legacyValue.isNotBlank()) {
        listOf(
            InventoryExtraField(
                label = legacyLabel.trim().ifBlank { "অতিরিক্ত তথ্য" },
                value = legacyValue.trim()
            )
        )
    } else {
        emptyList()
    }
}

@IgnoreExtraProperties
data class InventoryStock(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val serialNumbers: List<String> = emptyList(),
    val remainingSerials: List<String> = emptyList(),
    val totalQuantity: Long = 0L,
    val remainingQuantity: Long = 0L,
    val unitPrice: Double = 0.0,
    val extraFieldLabel: String = "",
    val extraFieldValue: String = "",
    val extraFields: List<Map<String, Any>> = emptyList(),
    val createdAtBdt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedExtraFields(): List<InventoryExtraField> =
        parseExtraFieldsList(extraFields, extraFieldLabel, extraFieldValue)
}

@IgnoreExtraProperties
data class InventoryDistribution(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val stockId: String = "",
    val itemName: String = "",
    val recipientUid: String = "",
    val recipientName: String = "",
    val serialNumbers: List<String> = emptyList(),
    val quantity: Long = 0L,
    val unitPrice: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double = 0.0,
    val extraFieldLabel: String = "",
    val extraFieldValue: String = "",
    val extraFields: List<Map<String, Any>> = emptyList(),
    val distributedAtBdt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedExtraFields(): List<InventoryExtraField> =
        parseExtraFieldsList(extraFields, extraFieldLabel, extraFieldValue)
}

@IgnoreExtraProperties
data class InventoryPayment(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val recipientUid: String = "",
    val recipientName: String = "",
    val amountPaid: Double = 0.0,
    val allocations: List<Map<String, Any>> = emptyList(),
    val paidAtBdt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SchoolTip(
    @DocumentId val id: String = "",
    val title: String = "",
    val details: String = "",
    val createdByUid: String = "",
    val publishDateBdt: String = "",
    @get:PropertyName("isPublished")
    @field:PropertyName("isPublished")
    val isPublished: Boolean = true,
    val publishedAtMs: Long = 0L,
    val publishedAtBdt: String = "",
    val staggerPerUser: Boolean = false,
    val userDeliveryDates: Map<String, String> = emptyMap(),
    val notifiedUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedPublishDateBdt(): String {
        if (publishDateBdt.length == 10) return publishDateBdt
        val epoch = when {
            publishedAtMs > 0L -> publishedAtMs
            createdAt != null -> createdAt.toDate().time
            else -> 0L
        }
        if (epoch > 0L) {
            return java.time.Instant.ofEpochMilli(epoch)
                .atZone(java.time.ZoneId.of("Asia/Dhaka"))
                .toLocalDate()
                .toString()
        }
        return ""
    }

    fun deliveryDateForUser(uid: String): String {
        val baseIso = resolvedPublishDateBdt()
        if (!staggerPerUser || uid.isBlank()) return baseIso
        val assigned = userDeliveryDates[uid]?.trim().orEmpty()
        if (assigned.length == 10) return assigned

        val baseDate = runCatching {
            if (baseIso.length == 10) java.time.LocalDate.parse(baseIso) else null
        }.getOrNull() ?: java.time.LocalDate.now(java.time.ZoneId.of("Asia/Dhaka"))
        val seed = id.ifBlank { "${title.trim()}_$baseIso" }
        val minOffset = if (userDeliveryDates.isNotEmpty()) 1 else 0
        val span = 14
        val offset = minOffset + (stablePositiveMod("$seed:$uid", span))
        return baseDate.plusDays(offset.toLong()).toString()
    }

    fun isDeliveredToUser(uid: String, todayIso: String): Boolean {
        if (!staggerPerUser) return isEffectivelyPublished(todayIso)
        val userDate = deliveryDateForUser(uid)
        return userDate.length == 10 && userDate <= todayIso
    }

    fun deliveredUsersCount(todayIso: String): Int {
        if (!staggerPerUser) return 0
        return userDeliveryDates.values.count { it.length == 10 && it <= todayIso }
    }

    fun isEffectivelyPublished(todayIso: String): Boolean {
        if (staggerPerUser) {
            if (userDeliveryDates.isNotEmpty()) {
                return userDeliveryDates.values.any { it.length == 10 && it <= todayIso }
            }
            val date = resolvedPublishDateBdt()
            return date.length == 10 && date <= todayIso
        }
        val date = resolvedPublishDateBdt()
        return if (date.length == 10) {
            isPublished || date <= todayIso
        } else {
            isPublished
        }
    }

    companion object {
        private fun stableHashBytes(input: String): ByteArray =
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))

        private fun stablePositiveMod(input: String, mod: Int): Int {
            if (mod <= 1) return 0
            val bytes = stableHashBytes(input)
            val raw = ((bytes[0].toInt() and 0x7F) shl 24) or
                ((bytes[1].toInt() and 0xFF) shl 16) or
                ((bytes[2].toInt() and 0xFF) shl 8) or
                (bytes[3].toInt() and 0xFF)
            return raw % mod
        }

        private fun stableSortKey(seed: String, uid: String): String {
            val bytes = stableHashBytes("$seed:$uid")
            return bytes.take(8).joinToString("") { "%02x".format(it) } + "_$uid"
        }

        /**
         * Assigns each user a distinct staggered BDT delivery date starting from [baseDateIso]
         * so a newly added tip is never delivered to every user on the same day.
         */
        fun buildStaggeredDeliveryDates(
            tipSeed: String,
            baseDateIso: String,
            recipientUids: List<String>,
            maxSpreadDays: Int = 30
        ): Map<String, String> {
            val cleanUids = recipientUids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanUids.isEmpty()) return emptyMap()
            val baseDate = runCatching {
                if (baseDateIso.length == 10) java.time.LocalDate.parse(baseDateIso) else null
            }.getOrNull() ?: java.time.LocalDate.now(java.time.ZoneId.of("Asia/Dhaka"))

            val ordered = cleanUids.sortedBy { uid -> stableSortKey(tipSeed, uid) }
            val spread = maxSpreadDays.coerceAtLeast(1)
            val result = linkedMapOf<String, String>()
            ordered.forEachIndexed { idx, uid ->
                val dayOffset = (idx % spread).toLong()
                result[uid] = baseDate.plusDays(dayOffset).toString()
            }
            return result
        }
    }
}

@IgnoreExtraProperties
data class SchoolTipReadReceipt(
    @DocumentId val id: String = "",
    val tipId: String = "",
    val uid: String = "",
    val userName: String = "",
    val email: String = "",
    val phone: String = "",
    val seenAtBdt: String = "",
    val seenAtMs: Long = 0L
)

@IgnoreExtraProperties
data class SchoolBook(
    @DocumentId val id: String = "",
    val title: String = "",
    val author: String = "",
    val coverUrl: String = "",
    val description: String = "",
    val chapters: List<Map<String, Any>> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class BusinessCycleEntry(
    val startDateBdt: String = "",
    val endDateBdt: String = "",
    val monthKey: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "startDateBdt" to startDateBdt,
        "endDateBdt" to endDateBdt,
        "monthKey" to monthKey
    )
}

@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "",
    val cycleEndDay: Long = 15L,
    val currentCycleStartDateBdt: String = "",
    val currentCycleEndDateBdt: String = "",
    val cycleHistory: List<Map<String, Any>> = emptyList(),
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0",
    val previousVersionCode: Long = 1L,
    val previousVersionName: String = "1.0",
    val updateUrl: String = DEFAULT_APP_UPDATE_URL,
    val releaseNotes: String = "",
    val liveNoticeBanner: String = "",
    val mandatoryUpdate: Boolean = false,
    val updateAnnouncedAtMs: Long = 0L,
    val updateReleaseNonce: Long = 0L,
    val configSyncVersion: Long = 1L,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedCycleHistory(): List<BusinessCycleEntry> =
        cycleHistory.mapNotNull { m ->
            val s = (m["startDateBdt"] as? String).orEmpty().trim()
            val e = (m["endDateBdt"] as? String).orEmpty().trim()
            val k = (m["monthKey"] as? String).orEmpty().trim()
            if (s.length == 10 && e.length == 10) {
                BusinessCycleEntry(
                    startDateBdt = s,
                    endDateBdt = e,
                    monthKey = k.ifBlank { e.take(7) }
                )
            } else {
                null
            }
        }

    fun resolvedUpdateUrl(): String =
        updateUrl.trim().ifBlank { DEFAULT_APP_UPDATE_URL }

    companion object {
        const val DEFAULT_APP_UPDATE_URL =
            "https://github.com/rakibhassan49/FOCUS/releases/download/v1.0.0/FOCUS.apk"
    }
}

@IgnoreExtraProperties
data class UserDirectoryEntry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val name: String = "",
    val designation: String = "FA",
    val branch: String = "",
    val leaderCode: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String = "",
    @get:PropertyName("isActive")
    @field:PropertyName("isActive")
    val isActive: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class TeamMeeting(
    @DocumentId val id: String = "",
    val title: String = "",
    val meetingType: String = "MEETING", // MEETING, TRAINING
    val description: String = "",
    val dateBdt: String = "",
    val timeBdt: String = "",
    val startTime24: String = "",
    val placeOrLink: String = "",
    val audienceType: String = "MY_TEAM", // MY_TEAM, ALL_USERS, SELECTED
    val organizerUid: String = "",
    val organizerName: String = "",
    val organizerDesignation: String = "FA",
    val invitedUids: List<String> = emptyList(),
    val participantUids: List<String> = emptyList(),
    val joinedUids: List<String> = emptyList(),
    val joinedNames: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
