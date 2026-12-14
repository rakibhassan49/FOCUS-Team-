package com.example.data.local

import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.ChatThread
import com.example.data.model.InventoryDistribution
import com.example.data.model.InventoryPayment
import com.example.data.model.InventoryStock
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.model.TeamMeeting
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.domain.policy.IDRA_PORTAL_URL
import com.example.domain.policy.PolicyDetailField
import com.example.domain.policy.PolicyPaymentTable
import com.example.domain.policy.PolicySearchResult
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/**
 * Pure org.json offline serializer/deserializer for read-only / multi-user mirror caches
 * stored in Room (`offline_json_cache`) so cold offline launches render instantaneously.
 */
object OfflineJsonCache {

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) {
            add(optString(i))
        }
    }

    private fun List<String>.toJsonArray(): JSONArray = JSONArray().apply {
        forEach { put(it) }
    }

    private fun JSONObject.toMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        keys().forEach { key ->
            val v = opt(key)
            if (v != null && v != JSONObject.NULL) {
                map[key] = when (v) {
                    is JSONObject -> v.toMap()
                    is JSONArray -> buildList<Any> {
                        for (i in 0 until v.length()) {
                            val elem = v.opt(i)
                            if (elem != null && elem != JSONObject.NULL) {
                                add(if (elem is JSONObject) elem.toMap() else elem)
                            }
                        }
                    }
                    else -> v
                }
            }
        }
        return map
    }

    private fun mapToJson(map: Map<String, Any>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) ->
            when (v) {
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    put(k, mapToJson(v as Map<String, Any>))
                }
                is List<*> -> put(k, JSONArray().apply {
                    v.forEach { elem ->
                        if (elem is Map<*, *>) {
                            @Suppress("UNCHECKED_CAST")
                            put(mapToJson(elem as Map<String, Any>))
                        } else {
                            put(elem)
                        }
                    }
                })
                else -> put(k, v)
            }
        }
    }

    private fun JSONArray.toMapList(): List<Map<String, Any>> = buildList {
        for (i in 0 until length()) {
            optJSONObject(i)?.let { add(it.toMap()) }
        }
    }

    private fun List<Map<String, Any>>.toJsonMapArray(): JSONArray = JSONArray().apply {
        forEach { put(mapToJson(it)) }
    }

    private fun timestampFromMs(ms: Long): Timestamp? =
        if (ms > 0L) Timestamp(Date(ms)) else null

    // --- UserProfile list ---

    fun encodeUsers(users: List<UserProfile>): String = JSONArray().apply {
        users.forEach { u ->
            put(JSONObject().apply {
                put("id", u.id)
                put("uid", u.uid)
                put("name", u.name)
                put("designation", u.designation)
                put("branch", u.branch)
                put("email", u.email)
                put("phone", u.phone)
                put("memberIdNumber", u.memberIdNumber)
                put("about", u.about)
                put("photoUrl", u.photoUrl)
                put("leaderCode", u.leaderCode)
                put("joinedLeaderCode", u.joinedLeaderCode)
                put("uplineUid", u.uplineUid)
                put("ancestorUids", u.ancestorUids.toJsonArray())
                put("directLeaders", u.directLeaders.toJsonMapArray())
                put("isActive", u.isActive)
                put("joiningDateBdt", u.joiningDateBdt)
                put("customTargets", mapToJson(u.customTargets))
                put("activeChallenge", mapToJson(u.activeChallenge))
                put("challengeStats", mapToJson(u.challengeStats))
            })
        }
    }.toString()

    fun decodeUsers(json: String): List<UserProfile> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    UserProfile(
                        id = o.optString("id"),
                        uid = o.optString("uid"),
                        name = o.optString("name"),
                        designation = o.optString("designation", "FA"),
                        branch = o.optString("branch"),
                        email = o.optString("email"),
                        phone = o.optString("phone"),
                        memberIdNumber = o.optString("memberIdNumber"),
                        about = o.optString("about"),
                        photoUrl = o.optString("photoUrl"),
                        leaderCode = o.optString("leaderCode"),
                        joinedLeaderCode = o.optString("joinedLeaderCode"),
                        uplineUid = o.optString("uplineUid"),
                        ancestorUids = o.optJSONArray("ancestorUids")?.toStringList().orEmpty(),
                        directLeaders = o.optJSONArray("directLeaders")?.toMapList().orEmpty(),
                        isActive = o.optBoolean("isActive", false),
                        joiningDateBdt = o.optString("joiningDateBdt"),
                        customTargets = o.optJSONObject("customTargets")?.toMap().orEmpty(),
                        activeChallenge = o.optJSONObject("activeChallenge")?.toMap().orEmpty(),
                        challengeStats = o.optJSONObject("challengeStats")?.toMap().orEmpty()
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- Prospect list ---

    fun encodeProspects(list: List<Prospect>): String = JSONArray().apply {
        list.forEach { p ->
            put(JSONObject().apply {
                put("id", p.id)
                put("ownerUid", p.ownerUid)
                put("ownerName", p.ownerName)
                put("ancestorUids", p.ancestorUids.toJsonArray())
                put("namePrimary", p.namePrimary)
                put("nameSecondary", p.nameSecondary)
                put("phones", p.phones.toJsonArray())
                put("normalizedPhones", p.normalizedPhones.toJsonArray())
                put("occupation", p.occupation)
                put("occupationDetail", p.occupationDetail)
                put("status", p.status)
                put("age", p.age)
                put("followUpDateBdt", p.followUpDateBdt)
                put("reminderIntervalDays", p.reminderIntervalDays)
                put("address", p.address)
                put("visitType", p.visitType)
                put("visitTypeOther", p.visitTypeOther)
                put("visitArea", p.visitArea)
                put("meetingPlace", p.meetingPlace)
                put("lastComment", p.lastComment)
                put("lastCallAtBdt", p.lastCallAtBdt)
                put("lastCallDateBdt", p.lastCallDateBdt)
                put("lastCallEpochMs", p.lastCallEpochMs)
                put("lastCommentDateBdt", p.lastCommentDateBdt)
                put("planShownCount", p.planShownCount)
                put("proposalCompletedCount", p.proposalCompletedCount)
                put("policyNumber", p.policyNumber)
                put("policyHolderName", p.policyHolderName)
                put("policyName", p.policyName)
                put("policyPremium", p.policyPremium)
                put("premiumMode", p.premiumMode)
                put("policyTermYears", p.policyTermYears)
                put("policyHolderDobBdt", p.policyHolderDobBdt)
                put("nomineeName", p.nomineeName)
                put("nomineeRelation", p.nomineeRelation)
                put("nomineeDobBdt", p.nomineeDobBdt)
                put("commissionEarned", p.commissionEarned)
                put("convertedDateBdt", p.convertedDateBdt)
                put("createdDateBdt", p.createdDateBdt)
                put("createdMonthKey", p.createdMonthKey)
                put("lastUpdatedByUid", p.lastUpdatedByUid)
                put("lastUpdatedByName", p.lastUpdatedByName)
            })
        }
    }.toString()

    fun decodeProspects(json: String): List<Prospect> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    Prospect(
                        id = o.optString("id"),
                        ownerUid = o.optString("ownerUid"),
                        ownerName = o.optString("ownerName"),
                        ancestorUids = o.optJSONArray("ancestorUids")?.toStringList().orEmpty(),
                        namePrimary = o.optString("namePrimary"),
                        nameSecondary = o.optString("nameSecondary"),
                        phones = o.optJSONArray("phones")?.toStringList().orEmpty(),
                        normalizedPhones = o.optJSONArray("normalizedPhones")?.toStringList().orEmpty(),
                        occupation = o.optString("occupation"),
                        occupationDetail = o.optString("occupationDetail"),
                        status = o.optString("status", "LEAD"),
                        age = o.optLong("age", 0L),
                        followUpDateBdt = o.optString("followUpDateBdt"),
                        reminderIntervalDays = o.optLong("reminderIntervalDays", 3L),
                        address = o.optString("address"),
                        visitType = o.optString("visitType"),
                        visitTypeOther = o.optString("visitTypeOther"),
                        visitArea = o.optString("visitArea"),
                        meetingPlace = o.optString("meetingPlace"),
                        lastComment = o.optString("lastComment"),
                        lastCallAtBdt = o.optString("lastCallAtBdt"),
                        lastCallDateBdt = o.optString("lastCallDateBdt"),
                        lastCallEpochMs = o.optLong("lastCallEpochMs", 0L),
                        lastCommentDateBdt = o.optString("lastCommentDateBdt"),
                        planShownCount = o.optLong("planShownCount", 0L),
                        proposalCompletedCount = o.optLong("proposalCompletedCount", 0L),
                        policyNumber = o.optString("policyNumber"),
                        policyHolderName = o.optString("policyHolderName"),
                        policyName = o.optString("policyName"),
                        policyPremium = o.optDouble("policyPremium", 0.0),
                        premiumMode = o.optString("premiumMode"),
                        policyTermYears = o.optLong("policyTermYears", 0L),
                        policyHolderDobBdt = o.optString("policyHolderDobBdt"),
                        nomineeName = o.optString("nomineeName"),
                        nomineeRelation = o.optString("nomineeRelation"),
                        nomineeDobBdt = o.optString("nomineeDobBdt"),
                        commissionEarned = o.optDouble("commissionEarned", 0.0),
                        convertedDateBdt = o.optString("convertedDateBdt"),
                        createdDateBdt = o.optString("createdDateBdt"),
                        createdMonthKey = o.optString("createdMonthKey"),
                        lastUpdatedByUid = o.optString("lastUpdatedByUid"),
                        lastUpdatedByName = o.optString("lastUpdatedByName")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- AttendanceRecord list ---

    fun encodeAttendanceList(list: List<AttendanceRecord>): String = JSONArray().apply {
        list.forEach { a ->
            put(JSONObject().apply {
                put("id", a.id)
                put("uid", a.uid)
                put("dateBdt", a.dateBdt)
                put("monthKey", a.monthKey)
                put("ancestorUids", a.ancestorUids.toJsonArray())
                put("sessions", a.sessions.toJsonMapArray())
                put("isCheckedIn", a.isCheckedIn)
                put("activeCheckInMs", a.activeCheckInMs)
                put("totalMinutes", a.totalMinutes)
                put("firstCheckInTimeBdt", a.firstCheckInTimeBdt)
            })
        }
    }.toString()

    fun decodeAttendanceList(json: String): List<AttendanceRecord> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    AttendanceRecord(
                        id = o.optString("id"),
                        uid = o.optString("uid"),
                        dateBdt = o.optString("dateBdt"),
                        monthKey = o.optString("monthKey"),
                        ancestorUids = o.optJSONArray("ancestorUids")?.toStringList().orEmpty(),
                        sessions = o.optJSONArray("sessions")?.toMapList().orEmpty(),
                        isCheckedIn = o.optBoolean("isCheckedIn", false),
                        activeCheckInMs = o.optLong("activeCheckInMs", 0L),
                        totalMinutes = o.optLong("totalMinutes", 0L),
                        firstCheckInTimeBdt = o.optString("firstCheckInTimeBdt")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- NotificationItem list ---

    fun encodeNotifications(list: List<NotificationItem>): String = JSONArray().apply {
        list.forEach { n ->
            put(JSONObject().apply {
                put("id", n.id)
                put("recipientUid", n.recipientUid)
                put("senderUid", n.senderUid)
                put("senderName", n.senderName)
                put("type", n.type)
                put("title", n.title)
                put("body", n.body)
                put("targetRoute", n.targetRoute)
                put("targetId", n.targetId)
                put("isRead", n.isRead)
                put("createdAtMs", n.createdAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeNotifications(json: String): List<NotificationItem> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    NotificationItem(
                        id = o.optString("id"),
                        recipientUid = o.optString("recipientUid"),
                        senderUid = o.optString("senderUid"),
                        senderName = o.optString("senderName"),
                        type = o.optString("type", "SYSTEM"),
                        title = o.optString("title"),
                        body = o.optString("body"),
                        targetRoute = o.optString("targetRoute"),
                        targetId = o.optString("targetId"),
                        isRead = o.optBoolean("isRead", false),
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- ChatThread list ---

    fun encodeChatThreads(list: List<ChatThread>): String = JSONArray().apply {
        list.forEach { t ->
            put(JSONObject().apply {
                put("id", t.id)
                put("participantUids", t.participantUids.toJsonArray())
                put("lastMessage", t.lastMessage)
                put("lastSenderUid", t.lastSenderUid)
                put("updatedAtMs", t.updatedAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeChatThreads(json: String): List<ChatThread> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ChatThread(
                        id = o.optString("id"),
                        participantUids = o.optJSONArray("participantUids")?.toStringList().orEmpty(),
                        lastMessage = o.optString("lastMessage"),
                        lastSenderUid = o.optString("lastSenderUid"),
                        updatedAt = timestampFromMs(o.optLong("updatedAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- Inventory ---

    fun encodeInventoryStocks(list: List<InventoryStock>): String = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().apply {
                put("id", s.id)
                put("ownerUid", s.ownerUid)
                put("name", s.name)
                put("serialNumbers", s.serialNumbers.toJsonArray())
                put("remainingSerials", s.remainingSerials.toJsonArray())
                put("totalQuantity", s.totalQuantity)
                put("remainingQuantity", s.remainingQuantity)
                put("unitPrice", s.unitPrice)
                put("extraFieldLabel", s.extraFieldLabel)
                put("extraFieldValue", s.extraFieldValue)
                put("extraFields", s.extraFields.toJsonMapArray())
                put("createdAtBdt", s.createdAtBdt)
                put("createdAtMs", s.createdAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeInventoryStocks(json: String): List<InventoryStock> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    InventoryStock(
                        id = o.optString("id"),
                        ownerUid = o.optString("ownerUid"),
                        name = o.optString("name"),
                        serialNumbers = o.optJSONArray("serialNumbers")?.toStringList().orEmpty(),
                        remainingSerials = o.optJSONArray("remainingSerials")?.toStringList().orEmpty(),
                        totalQuantity = o.optLong("totalQuantity", 0L),
                        remainingQuantity = o.optLong("remainingQuantity", 0L),
                        unitPrice = o.optDouble("unitPrice", 0.0),
                        extraFieldLabel = o.optString("extraFieldLabel"),
                        extraFieldValue = o.optString("extraFieldValue"),
                        extraFields = o.optJSONArray("extraFields")?.toMapList().orEmpty(),
                        createdAtBdt = o.optString("createdAtBdt"),
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeInventoryDistributions(list: List<InventoryDistribution>): String = JSONArray().apply {
        list.forEach { d ->
            put(JSONObject().apply {
                put("id", d.id)
                put("ownerUid", d.ownerUid)
                put("stockId", d.stockId)
                put("itemName", d.itemName)
                put("recipientUid", d.recipientUid)
                put("recipientName", d.recipientName)
                put("serialNumbers", d.serialNumbers.toJsonArray())
                put("quantity", d.quantity)
                put("unitPrice", d.unitPrice)
                put("totalAmount", d.totalAmount)
                put("paidAmount", d.paidAmount)
                put("remainingAmount", d.remainingAmount)
                put("extraFieldLabel", d.extraFieldLabel)
                put("extraFieldValue", d.extraFieldValue)
                put("extraFields", d.extraFields.toJsonMapArray())
                put("distributedAtBdt", d.distributedAtBdt)
                put("createdAtMs", d.createdAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeInventoryDistributions(json: String): List<InventoryDistribution> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    InventoryDistribution(
                        id = o.optString("id"),
                        ownerUid = o.optString("ownerUid"),
                        stockId = o.optString("stockId"),
                        itemName = o.optString("itemName"),
                        recipientUid = o.optString("recipientUid"),
                        recipientName = o.optString("recipientName"),
                        serialNumbers = o.optJSONArray("serialNumbers")?.toStringList().orEmpty(),
                        quantity = o.optLong("quantity", 0L),
                        unitPrice = o.optDouble("unitPrice", 0.0),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        paidAmount = o.optDouble("paidAmount", 0.0),
                        remainingAmount = o.optDouble("remainingAmount", 0.0),
                        extraFieldLabel = o.optString("extraFieldLabel"),
                        extraFieldValue = o.optString("extraFieldValue"),
                        extraFields = o.optJSONArray("extraFields")?.toMapList().orEmpty(),
                        distributedAtBdt = o.optString("distributedAtBdt"),
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeInventoryPayments(list: List<InventoryPayment>): String = JSONArray().apply {
        list.forEach { p ->
            put(JSONObject().apply {
                put("id", p.id)
                put("ownerUid", p.ownerUid)
                put("recipientUid", p.recipientUid)
                put("recipientName", p.recipientName)
                put("amountPaid", p.amountPaid)
                put("allocations", p.allocations.toJsonMapArray())
                put("paidAtBdt", p.paidAtBdt)
                put("createdAtMs", p.createdAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeInventoryPayments(json: String): List<InventoryPayment> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    InventoryPayment(
                        id = o.optString("id"),
                        ownerUid = o.optString("ownerUid"),
                        recipientUid = o.optString("recipientUid"),
                        recipientName = o.optString("recipientName"),
                        amountPaid = o.optDouble("amountPaid", 0.0),
                        allocations = o.optJSONArray("allocations")?.toMapList().orEmpty(),
                        paidAtBdt = o.optString("paidAtBdt"),
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- School ---

    fun encodeSchoolTips(list: List<SchoolTip>): String = JSONArray().apply {
        list.forEach { t ->
            put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("details", t.details)
                put("createdByUid", t.createdByUid)
                put("publishDateBdt", t.publishDateBdt)
                put("isPublished", t.isPublished)
                put("publishedAtMs", t.publishedAtMs)
                put("publishedAtBdt", t.publishedAtBdt)
                put("staggerPerUser", t.staggerPerUser)
                put("userDeliveryDates", JSONObject().apply {
                    t.userDeliveryDates.forEach { (k, v) -> put(k, v) }
                })
                put("notifiedUids", JSONArray().apply {
                    t.notifiedUids.forEach { put(it) }
                })
                put("createdAtMs", t.createdAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeSchoolTips(json: String): List<SchoolTip> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val datesObj = o.optJSONObject("userDeliveryDates")
                val deliveryMap = linkedMapOf<String, String>()
                if (datesObj != null) {
                    val keys = datesObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = datesObj.optString(k)
                        if (k.isNotBlank() && v.isNotBlank()) deliveryMap[k] = v
                    }
                }
                val notifiedArr = o.optJSONArray("notifiedUids")
                val notifiedList = buildList {
                    if (notifiedArr != null) {
                        for (j in 0 until notifiedArr.length()) {
                            val item = notifiedArr.optString(j)
                            if (item.isNotBlank()) add(item)
                        }
                    }
                }
                add(
                    SchoolTip(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        details = o.optString("details"),
                        createdByUid = o.optString("createdByUid"),
                        publishDateBdt = o.optString("publishDateBdt"),
                        isPublished = o.optBoolean("isPublished", true),
                        publishedAtMs = o.optLong("publishedAtMs", 0L),
                        publishedAtBdt = o.optString("publishedAtBdt"),
                        staggerPerUser = o.optBoolean("staggerPerUser", false),
                        userDeliveryDates = deliveryMap,
                        notifiedUids = notifiedList,
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeSchoolBooks(list: List<SchoolBook>): String = JSONArray().apply {
        list.forEach { b ->
            put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("author", b.author)
                put("coverUrl", b.coverUrl)
                put("description", b.description)
                put("chapters", b.chapters.toJsonMapArray())
                put("createdByUid", b.createdByUid)
                put("createdAtMs", b.createdAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeSchoolBooks(json: String): List<SchoolBook> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SchoolBook(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        author = o.optString("author"),
                        coverUrl = o.optString("coverUrl"),
                        description = o.optString("description"),
                        chapters = o.optJSONArray("chapters")?.toMapList().orEmpty(),
                        createdByUid = o.optString("createdByUid"),
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- AppSettings ---

    fun encodeAppSettings(s: AppSettings): String = JSONObject().apply {
        put("id", s.id)
        put("cycleEndDay", s.cycleEndDay)
        put("currentCycleStartDateBdt", s.currentCycleStartDateBdt)
        put("currentCycleEndDateBdt", s.currentCycleEndDateBdt)
        put("cycleHistory", s.cycleHistory.toJsonMapArray())
        put("latestVersionCode", s.latestVersionCode)
        put("latestVersionName", s.latestVersionName)
        put("previousVersionCode", s.previousVersionCode)
        put("previousVersionName", s.previousVersionName)
        put("updateUrl", s.updateUrl)
        put("releaseNotes", s.releaseNotes)
        put("liveNoticeBanner", s.liveNoticeBanner)
        put("mandatoryUpdate", s.mandatoryUpdate)
        put("updateAnnouncedAtMs", s.updateAnnouncedAtMs)
        put("updateReleaseNonce", s.updateReleaseNonce)
        put("configSyncVersion", s.configSyncVersion)
        put("updatedByUid", s.updatedByUid)
    }.toString()

    fun decodeAppSettings(json: String): AppSettings? = runCatching {
        val o = JSONObject(json)
        AppSettings(
            id = o.optString("id"),
            cycleEndDay = o.optLong("cycleEndDay", 15L),
            currentCycleStartDateBdt = o.optString("currentCycleStartDateBdt"),
            currentCycleEndDateBdt = o.optString("currentCycleEndDateBdt"),
            cycleHistory = o.optJSONArray("cycleHistory")?.toMapList().orEmpty(),
            latestVersionCode = o.optLong("latestVersionCode", 1L),
            latestVersionName = o.optString("latestVersionName", "1.0"),
            previousVersionCode = o.optLong("previousVersionCode", 1L),
            previousVersionName = o.optString("previousVersionName", "1.0"),
            updateUrl = o.optString("updateUrl").ifBlank { AppSettings.DEFAULT_APP_UPDATE_URL },
            releaseNotes = o.optString("releaseNotes"),
            liveNoticeBanner = o.optString("liveNoticeBanner"),
            mandatoryUpdate = o.optBoolean("mandatoryUpdate", false),
            updateAnnouncedAtMs = o.optLong("updateAnnouncedAtMs", 0L),
            updateReleaseNonce = o.optLong("updateReleaseNonce", 0L),
            configSyncVersion = o.optLong("configSyncVersion", 1L),
            updatedByUid = o.optString("updatedByUid")
        )
    }.getOrNull()

    // --- UserDirectoryEntry list ---

    fun encodeUserDirectory(list: List<UserDirectoryEntry>): String = JSONArray().apply {
        list.forEach { u ->
            put(JSONObject().apply {
                put("id", u.id)
                put("uid", u.uid)
                put("name", u.name)
                put("designation", u.designation)
                put("branch", u.branch)
                put("leaderCode", u.leaderCode)
                put("email", u.email)
                put("phone", u.phone)
                put("photoUrl", u.photoUrl)
                put("isActive", u.isActive)
            })
        }
    }.toString()

    fun decodeUserDirectory(json: String): List<UserDirectoryEntry> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    UserDirectoryEntry(
                        id = o.optString("id"),
                        uid = o.optString("uid"),
                        name = o.optString("name"),
                        designation = o.optString("designation", "FA"),
                        branch = o.optString("branch"),
                        leaderCode = o.optString("leaderCode"),
                        email = o.optString("email"),
                        phone = o.optString("phone"),
                        photoUrl = o.optString("photoUrl"),
                        isActive = o.optBoolean("isActive", false)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- TeamMeeting list ---

    fun encodeTeamMeetings(list: List<TeamMeeting>): String = JSONArray().apply {
        list.forEach { m ->
            put(JSONObject().apply {
                put("id", m.id)
                put("title", m.title)
                put("meetingType", m.meetingType)
                put("description", m.description)
                put("dateBdt", m.dateBdt)
                put("timeBdt", m.timeBdt)
                put("startTime24", m.startTime24)
                put("placeOrLink", m.placeOrLink)
                put("audienceType", m.audienceType)
                put("organizerUid", m.organizerUid)
                put("organizerName", m.organizerName)
                put("organizerDesignation", m.organizerDesignation)
                put("invitedUids", m.invitedUids.toJsonArray())
                put("participantUids", m.participantUids.toJsonArray())
                put("joinedUids", m.joinedUids.toJsonArray())
                put("joinedNames", m.joinedNames.toJsonArray())
                put("createdAtMs", m.createdAt?.toDate()?.time ?: 0L)
                put("updatedAtMs", m.updatedAt?.toDate()?.time ?: 0L)
            })
        }
    }.toString()

    fun decodeTeamMeetings(json: String): List<TeamMeeting> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    TeamMeeting(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        meetingType = o.optString("meetingType", "MEETING"),
                        description = o.optString("description"),
                        dateBdt = o.optString("dateBdt"),
                        timeBdt = o.optString("timeBdt"),
                        startTime24 = o.optString("startTime24"),
                        placeOrLink = o.optString("placeOrLink"),
                        audienceType = o.optString("audienceType", "MY_TEAM"),
                        organizerUid = o.optString("organizerUid"),
                        organizerName = o.optString("organizerName"),
                        organizerDesignation = o.optString("organizerDesignation", "FA"),
                        invitedUids = o.optJSONArray("invitedUids")?.toStringList().orEmpty(),
                        participantUids = o.optJSONArray("participantUids")?.toStringList().orEmpty(),
                        joinedUids = o.optJSONArray("joinedUids")?.toStringList().orEmpty(),
                        joinedNames = o.optJSONArray("joinedNames")?.toStringList().orEmpty(),
                        createdAt = timestampFromMs(o.optLong("createdAtMs", 0L)),
                        updatedAt = timestampFromMs(o.optLong("updatedAtMs", 0L))
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    // --- PolicySearchResult history ---

    fun encodePolicySearchHistory(list: List<PolicySearchResult>): String = JSONArray().apply {
        list.take(10).forEach { r ->
            put(JSONObject().apply {
                put("companyNameBn", r.companyNameBn)
                put("companyNameEn", r.companyNameEn)
                put("policyNumber", r.policyNumber)
                put("dobIso", r.dobIso)
                put("holderName", r.holderName)
                put("policyStatus", r.policyStatus)
                put("rawSummary", r.rawSummary)
                put("fetchedAtBdt", r.fetchedAtBdt)
                put("fetchedAtEpochMs", r.fetchedAtEpochMs)
                put("sourceUrl", r.sourceUrl)
                put("fields", JSONArray().apply {
                    r.fields.forEach { f ->
                        put(JSONObject().apply {
                            put("label", f.label)
                            put("value", f.value)
                        })
                    }
                })
                put("paymentFields", JSONArray().apply {
                    r.paymentFields.forEach { f ->
                        put(JSONObject().apply {
                            put("label", f.label)
                            put("value", f.value)
                        })
                    }
                })
                put("paymentTables", JSONArray().apply {
                    r.paymentTables.forEach { tbl ->
                        put(JSONObject().apply {
                            put("title", tbl.title)
                            put("headers", tbl.headers.toJsonArray())
                            put("rows", JSONArray().apply {
                                tbl.rows.forEach { row -> put(row.toJsonArray()) }
                            })
                            put("receiptDetails", JSONArray().apply {
                                tbl.receiptDetails.forEach { det ->
                                    put(JSONObject().apply {
                                        put("rowIndex", det.rowIndex)
                                        put("receiptNumber", det.receiptNumber)
                                        put("date", det.date)
                                        put("amount", det.amount)
                                        put("rawText", det.rawText)
                                        put("actionHref", det.actionHref)
                                        put("serialNo", det.serialNo)
                                        put("officeName", det.officeName)
                                        put("policyNumber", det.policyNumber)
                                        put("orNumber", det.orNumber)
                                        put("receiptDate", det.receiptDate)
                                        put("installmentNo", det.installmentNo)
                                        put("holderName", det.holderName)
                                        put("holderAddress", det.holderAddress)
                                        put("riskDate", det.riskDate)
                                        put("planAndTerm", det.planAndTerm)
                                        put("dueDate", det.dueDate)
                                        put("sumAssured", det.sumAssured)
                                        put("paymentMode", det.paymentMode)
                                        put("premiumRate", det.premiumRate)
                                        put("bmPrNo", det.bmPrNo)
                                        put("bmPrDate", det.bmPrDate)
                                        put("nextDueDate", det.nextDueDate)
                                        put("adjustedInstallments", det.adjustedInstallments)
                                        put("totalPremium", det.totalPremium)
                                        put("lateFee", det.lateFee)
                                        put("otherFee", det.otherFee)
                                        put("grandTotal", det.grandTotal)
                                        put("companyName", det.companyName)
                                        put("companyEmail", det.companyEmail)
                                        put("companyWeb", det.companyWeb)
                                        put("companyLogoUrl", det.companyLogoUrl)
                                        put("qrPayload", det.qrPayload)
                                        put("fields", JSONArray().apply {
                                            det.fields.forEach { f ->
                                                put(JSONObject().apply {
                                                    put("label", f.label)
                                                    put("value", f.value)
                                                })
                                            }
                                        })
                                    })
                                }
                            })
                        })
                    }
                })
            })
        }
    }.toString()

    fun decodePolicySearchHistory(json: String): List<PolicySearchResult> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                fun parseFieldList(arrOpt: JSONArray?): List<PolicyDetailField> {
                    if (arrOpt == null) return emptyList()
                    return buildList {
                        for (j in 0 until arrOpt.length()) {
                            val f = arrOpt.optJSONObject(j) ?: continue
                            val label = f.optString("label")
                            val value = f.optString("value")
                            if (label.isNotBlank() && value.isNotBlank()) {
                                add(PolicyDetailField(label = label, value = value))
                            }
                        }
                    }
                }
                val fields = parseFieldList(o.optJSONArray("fields"))
                val paymentFields = parseFieldList(o.optJSONArray("paymentFields"))
                val tablesArr = o.optJSONArray("paymentTables") ?: JSONArray()
                val paymentTables = buildList {
                    for (t in 0 until tablesArr.length()) {
                        val to = tablesArr.optJSONObject(t) ?: continue
                        val title = to.optString("title")
                        val headers = to.optJSONArray("headers")?.toStringList().orEmpty()
                        val rowsArr = to.optJSONArray("rows") ?: JSONArray()
                        val rows = buildList {
                            for (r in 0 until rowsArr.length()) {
                                rowsArr.optJSONArray(r)?.let { add(it.toStringList()) }
                            }
                        }
                        val detailsArr = to.optJSONArray("receiptDetails") ?: JSONArray()
                        val receiptDetails = buildList {
                            for (d in 0 until detailsArr.length()) {
                                val doObj = detailsArr.optJSONObject(d) ?: continue
                                add(
                                    com.example.domain.policy.PolicyReceiptDetail(
                                        rowIndex = doObj.optInt("rowIndex", d),
                                        receiptNumber = doObj.optString("receiptNumber"),
                                        date = doObj.optString("date"),
                                        amount = doObj.optString("amount"),
                                        fields = parseFieldList(doObj.optJSONArray("fields")),
                                        rawText = doObj.optString("rawText"),
                                        actionHref = doObj.optString("actionHref"),
                                        serialNo = doObj.optString("serialNo"),
                                        officeName = doObj.optString("officeName"),
                                        policyNumber = doObj.optString("policyNumber"),
                                        orNumber = doObj.optString("orNumber"),
                                        receiptDate = doObj.optString("receiptDate"),
                                        installmentNo = doObj.optString("installmentNo"),
                                        holderName = doObj.optString("holderName"),
                                        holderAddress = doObj.optString("holderAddress"),
                                        riskDate = doObj.optString("riskDate"),
                                        planAndTerm = doObj.optString("planAndTerm"),
                                        dueDate = doObj.optString("dueDate"),
                                        sumAssured = doObj.optString("sumAssured"),
                                        paymentMode = doObj.optString("paymentMode"),
                                        premiumRate = doObj.optString("premiumRate"),
                                        bmPrNo = doObj.optString("bmPrNo"),
                                        bmPrDate = doObj.optString("bmPrDate"),
                                        nextDueDate = doObj.optString("nextDueDate"),
                                        adjustedInstallments = doObj.optString("adjustedInstallments"),
                                        totalPremium = doObj.optString("totalPremium"),
                                        lateFee = doObj.optString("lateFee"),
                                        otherFee = doObj.optString("otherFee"),
                                        grandTotal = doObj.optString("grandTotal"),
                                        companyName = doObj.optString("companyName"),
                                        companyEmail = doObj.optString("companyEmail"),
                                        companyWeb = doObj.optString("companyWeb"),
                                        companyLogoUrl = doObj.optString("companyLogoUrl"),
                                        qrPayload = doObj.optString("qrPayload")
                                    )
                                )
                            }
                        }
                        if (rows.isNotEmpty() || receiptDetails.isNotEmpty()) {
                            add(
                                PolicyPaymentTable(
                                    title = title,
                                    headers = headers,
                                    rows = rows,
                                    receiptDetails = receiptDetails
                                )
                            )
                        }
                    }
                }
                add(
                    PolicySearchResult(
                        companyNameBn = o.optString("companyNameBn"),
                        companyNameEn = o.optString("companyNameEn"),
                        policyNumber = o.optString("policyNumber"),
                        dobIso = o.optString("dobIso"),
                        holderName = o.optString("holderName"),
                        policyStatus = o.optString("policyStatus"),
                        fields = fields,
                        paymentFields = paymentFields,
                        paymentTables = paymentTables,
                        rawSummary = o.optString("rawSummary"),
                        fetchedAtBdt = o.optString("fetchedAtBdt"),
                        fetchedAtEpochMs = o.optLong("fetchedAtEpochMs", 0L),
                        sourceUrl = o.optString("sourceUrl", IDRA_PORTAL_URL)
                    )
                )
            }
        }.take(10)
    }.getOrDefault(emptyList())
}
