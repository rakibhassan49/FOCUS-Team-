package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.TargetConfig
import com.example.data.model.UserProfile
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

@Entity(tableName = "bookmarked_news")
data class BookmarkedNewsEntity(
    @PrimaryKey val link: String,
    val title: String,
    val sourceName: String,
    val publishedAt: String,
    val summary: String,
    val isGuardianRelated: Boolean,
    val savedAtEpochMs: Long,
    val publishedEpochMs: Long = 0L,
    val categoryLabel: String = ""
)

@Entity(tableName = "cached_news")
data class CachedNewsEntity(
    @PrimaryKey val link: String,
    val title: String,
    val sourceName: String,
    val publishedAt: String,
    val summary: String,
    val isGuardianRelated: Boolean,
    val sortOrder: Int,
    val cachedAtEpochMs: Long,
    val publishedEpochMs: Long = 0L,
    val categoryLabel: String = ""
)

@Entity(tableName = "insurance_clients")
data class ClientOfflineEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val ownerName: String,
    val ancestorUidsJson: String,
    val namePrimary: String,
    val nameSecondary: String,
    val phonesJson: String,
    val normalizedPhonesJson: String,
    val occupation: String,
    val occupationDetail: String,
    val status: String,
    val age: Long,
    val followUpDateBdt: String,
    val reminderIntervalDays: Long,
    val address: String,
    val visitType: String,
    val visitTypeOther: String,
    val visitArea: String,
    val meetingPlace: String,
    val lastComment: String,
    val lastCallAtBdt: String,
    val lastCallDateBdt: String,
    val lastCallEpochMs: Long,
    val lastCommentDateBdt: String,
    val planShownCount: Long,
    val proposalCompletedCount: Long,
    val policyNumber: String = "",
    val policyHolderName: String = "",
    val policyName: String = "",
    val policyPremium: Double,
    val premiumMode: String = "",
    val policyTermYears: Long,
    val policyHolderDobBdt: String = "",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val nomineeDobBdt: String = "",
    val commissionEarned: Double,
    val convertedDateBdt: String,
    val createdDateBdt: String,
    val createdMonthKey: String,
    val lastUpdatedByUid: String,
    val lastUpdatedByName: String,
    val syncStatus: String = SyncStatus.SYNCED,
    val updatedAtEpochMs: Long = 0L
) {
    fun toProspect(): Prospect = Prospect(
        id = id,
        ownerUid = ownerUid,
        ownerName = ownerName,
        ancestorUids = decodeStringList(ancestorUidsJson),
        namePrimary = namePrimary,
        nameSecondary = nameSecondary,
        phones = decodeStringList(phonesJson),
        normalizedPhones = decodeStringList(normalizedPhonesJson),
        occupation = occupation,
        occupationDetail = occupationDetail,
        status = status,
        age = age,
        followUpDateBdt = followUpDateBdt,
        reminderIntervalDays = reminderIntervalDays,
        address = address,
        visitType = visitType,
        visitTypeOther = visitTypeOther,
        visitArea = visitArea,
        meetingPlace = meetingPlace,
        lastComment = lastComment,
        lastCallAtBdt = lastCallAtBdt,
        lastCallDateBdt = lastCallDateBdt,
        lastCallEpochMs = lastCallEpochMs,
        lastCommentDateBdt = lastCommentDateBdt,
        planShownCount = planShownCount,
        proposalCompletedCount = proposalCompletedCount,
        policyNumber = policyNumber,
        policyHolderName = policyHolderName,
        policyName = policyName,
        policyPremium = policyPremium,
        premiumMode = premiumMode,
        policyTermYears = policyTermYears,
        policyHolderDobBdt = policyHolderDobBdt,
        nomineeName = nomineeName,
        nomineeRelation = nomineeRelation,
        nomineeDobBdt = nomineeDobBdt,
        commissionEarned = commissionEarned,
        convertedDateBdt = convertedDateBdt,
        createdDateBdt = createdDateBdt,
        createdMonthKey = createdMonthKey,
        lastUpdatedByUid = lastUpdatedByUid,
        lastUpdatedByName = lastUpdatedByName
    )

    companion object {
        fun encodeStringList(items: List<String>): String =
            JSONArray().apply { items.forEach { put(it) } }.toString()

        fun decodeStringList(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        add(arr.optString(i))
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun fromProspect(
            p: Prospect,
            syncStatus: String = SyncStatus.SYNCED,
            updatedAtEpochMs: Long = System.currentTimeMillis()
        ): ClientOfflineEntity = ClientOfflineEntity(
            id = p.id,
            ownerUid = p.ownerUid,
            ownerName = p.ownerName,
            ancestorUidsJson = encodeStringList(p.ancestorUids),
            namePrimary = p.namePrimary,
            nameSecondary = p.nameSecondary,
            phonesJson = encodeStringList(p.phones),
            normalizedPhonesJson = encodeStringList(p.normalizedPhones),
            occupation = p.occupation,
            occupationDetail = p.occupationDetail,
            status = p.status,
            age = p.age,
            followUpDateBdt = p.followUpDateBdt,
            reminderIntervalDays = p.reminderIntervalDays,
            address = p.address,
            visitType = p.visitType,
            visitTypeOther = p.visitTypeOther,
            visitArea = p.visitArea,
            meetingPlace = p.meetingPlace,
            lastComment = p.lastComment,
            lastCallAtBdt = p.lastCallAtBdt,
            lastCallDateBdt = p.lastCallDateBdt,
            lastCallEpochMs = p.lastCallEpochMs,
            lastCommentDateBdt = p.lastCommentDateBdt,
            planShownCount = p.planShownCount,
            proposalCompletedCount = p.proposalCompletedCount,
            policyNumber = p.policyNumber,
            policyHolderName = p.policyHolderName,
            policyName = p.policyName,
            policyPremium = p.policyPremium,
            premiumMode = p.premiumMode,
            policyTermYears = p.policyTermYears,
            policyHolderDobBdt = p.policyHolderDobBdt,
            nomineeName = p.nomineeName,
            nomineeRelation = p.nomineeRelation,
            nomineeDobBdt = p.nomineeDobBdt,
            commissionEarned = p.commissionEarned,
            convertedDateBdt = p.convertedDateBdt,
            createdDateBdt = p.createdDateBdt,
            createdMonthKey = p.createdMonthKey,
            lastUpdatedByUid = p.lastUpdatedByUid,
            lastUpdatedByName = p.lastUpdatedByName,
            syncStatus = syncStatus,
            updatedAtEpochMs = updatedAtEpochMs
        )
    }
}

@Entity(tableName = "follow_up_tasks")
data class FollowUpTaskEntity(
    @PrimaryKey val taskId: String,
    val prospectId: String,
    val ownerUid: String,
    val clientName: String,
    val dueDateBdt: String,
    val reminderIntervalDays: Long,
    val isCompleted: Boolean,
    val completedDateBdt: String = "",
    val notes: String = "",
    val syncStatus: String = SyncStatus.SYNCED,
    val updatedAtEpochMs: Long = 0L
)

@Entity(tableName = "user_profiles_offline")
data class UserProfileOfflineEntity(
    @PrimaryKey val uid: String,
    val id: String = "",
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
    val ancestorUidsJson: String = "[]",
    val directLeadersJson: String = "[]",
    val isActive: Boolean = false,
    val joiningDateBdt: String = "",
    val customTargetsJson: String = "{}",
    val activeChallengeJson: String = "{}",
    val challengeStatsJson: String = "{}",
    val isAdmin: Boolean = false,
    val pendingProfileSync: Boolean = false,
    val updatedAtEpochMs: Long = 0L
) {
    fun toUserProfile(): UserProfile = UserProfile(
        id = id.ifBlank { uid },
        uid = uid,
        name = name,
        designation = designation,
        branch = branch,
        email = email,
        phone = phone,
        memberIdNumber = memberIdNumber,
        about = about,
        photoUrl = photoUrl,
        leaderCode = leaderCode,
        joinedLeaderCode = joinedLeaderCode,
        uplineUid = uplineUid,
        ancestorUids = ClientOfflineEntity.decodeStringList(ancestorUidsJson),
        directLeaders = decodeDirectLeaders(directLeadersJson),
        isActive = isActive,
        joiningDateBdt = joiningDateBdt,
        customTargets = decodeTargetsMap(customTargetsJson),
        activeChallenge = decodeAnyMap(activeChallengeJson),
        challengeStats = decodeAnyMap(challengeStatsJson)
    )

    companion object {
        fun fromUserProfile(
            user: UserProfile,
            isAdmin: Boolean = false,
            pendingProfileSync: Boolean = false,
            updatedAtEpochMs: Long = System.currentTimeMillis()
        ): UserProfileOfflineEntity = UserProfileOfflineEntity(
            uid = user.uid,
            id = user.id.ifBlank { user.uid },
            name = user.name,
            designation = user.designation,
            branch = user.branch,
            email = user.email,
            phone = user.phone,
            memberIdNumber = user.memberIdNumber,
            about = user.about,
            photoUrl = user.photoUrl,
            leaderCode = user.leaderCode,
            joinedLeaderCode = user.joinedLeaderCode,
            uplineUid = user.uplineUid,
            ancestorUidsJson = ClientOfflineEntity.encodeStringList(user.ancestorUids),
            directLeadersJson = encodeDirectLeaders(user.directLeaders),
            isActive = user.isActive,
            joiningDateBdt = user.joiningDateBdt,
            customTargetsJson = encodeTargetsMap(user.customTargets),
            activeChallengeJson = encodeTargetsMap(user.activeChallenge),
            challengeStatsJson = encodeTargetsMap(user.challengeStats),
            isAdmin = isAdmin,
            pendingProfileSync = pendingProfileSync,
            updatedAtEpochMs = updatedAtEpochMs
        )

        private fun encodeDirectLeaders(list: List<Map<String, Any>>): String {
            val arr = JSONArray()
            list.forEach { m ->
                val obj = JSONObject()
                m.forEach { (k, v) -> obj.put(k, v) }
                arr.put(obj)
            }
            return arr.toString()
        }

        private fun decodeDirectLeaders(json: String): List<Map<String, Any>> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val map = mutableMapOf<String, Any>()
                        obj.keys().forEach { key ->
                            obj.opt(key)?.let { v -> map[key] = v }
                        }
                        add(map)
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun encodeTargetsMap(map: Map<String, Any>): String {
            val obj = JSONObject()
            map.forEach { (k, v) ->
                val encoded: Any = when (v) {
                    is List<*> -> JSONArray().apply { v.forEach { item -> put(item) } }
                    is Map<*, *> -> JSONObject().apply { v.forEach { (mk, mv) -> put(mk.toString(), mv) } }
                    else -> v
                }
                obj.put(k, encoded)
            }
            return obj.toString()
        }

        private fun decodeTargetsMap(json: String): Map<String, Any> {
            if (json.isBlank()) return TargetConfig().toMap()
            return runCatching {
                val obj = JSONObject(json)
                if (obj.length() == 0) return@runCatching TargetConfig().toMap()
                val map = mutableMapOf<String, Any>()
                obj.keys().forEach { key ->
                    val v = obj.opt(key)
                    if (v != null && v != JSONObject.NULL) {
                        map[key] = v
                    }
                }
                map.ifEmpty { TargetConfig().toMap() }
            }.getOrDefault(TargetConfig().toMap())
        }

        private fun decodeAnyMap(json: String): Map<String, Any> {
            if (json.isBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(json)
                if (obj.length() == 0) return@runCatching emptyMap()
                val map = mutableMapOf<String, Any>()
                obj.keys().forEach { key ->
                    val v = obj.opt(key)
                    if (v != null && v != JSONObject.NULL) {
                        map[key] = when (v) {
                            is JSONArray -> buildList {
                                for (i in 0 until v.length()) {
                                    v.opt(i)?.let { item -> add(item) }
                                }
                            }
                            else -> v
                        }
                    }
                }
                map
            }.getOrDefault(emptyMap())
        }
    }
}

@Entity(tableName = "prospect_history_offline")
data class ProspectHistoryOfflineEntity(
    @PrimaryKey val id: String,
    val prospectId: String,
    val ownerUid: String,
    val ancestorUidsJson: String,
    val actorUid: String,
    val actorName: String,
    val actorRole: String,
    val eventType: String,
    val description: String,
    val createdAtBdt: String,
    val createdAtEpochMs: Long,
    val syncStatus: String = SyncStatus.SYNCED
) {
    fun toProspectHistoryEvent(): ProspectHistoryEvent = ProspectHistoryEvent(
        id = id,
        ownerUid = ownerUid,
        ancestorUids = ClientOfflineEntity.decodeStringList(ancestorUidsJson),
        actorUid = actorUid,
        actorName = actorName,
        actorRole = actorRole,
        eventType = eventType,
        description = description,
        createdAtBdt = createdAtBdt,
        createdAt = if (createdAtEpochMs > 0L) Timestamp(Date(createdAtEpochMs)) else null
    )

    companion object {
        fun fromEvent(
            prospectId: String,
            event: ProspectHistoryEvent,
            syncStatus: String = SyncStatus.SYNCED,
            fallbackEpochMs: Long = System.currentTimeMillis()
        ): ProspectHistoryOfflineEntity = ProspectHistoryOfflineEntity(
            id = event.id,
            prospectId = prospectId,
            ownerUid = event.ownerUid,
            ancestorUidsJson = ClientOfflineEntity.encodeStringList(event.ancestorUids),
            actorUid = event.actorUid,
            actorName = event.actorName,
            actorRole = event.actorRole,
            eventType = event.eventType,
            description = event.description,
            createdAtBdt = event.createdAtBdt,
            createdAtEpochMs = event.createdAt?.toDate()?.time ?: fallbackEpochMs,
            syncStatus = syncStatus
        )
    }
}

@Entity(tableName = "activity_logs_offline")
data class ActivityLogOfflineEntity(
    @PrimaryKey val id: String,
    val actorUid: String,
    val prospectOwnerUid: String,
    val prospectId: String,
    val ancestorUidsJson: String,
    val type: String,
    val dateBdt: String,
    val minutes: Long,
    val note: String,
    val createdAtEpochMs: Long,
    val syncStatus: String = SyncStatus.SYNCED
) {
    fun toActivityLog(): com.example.data.model.ActivityLog = com.example.data.model.ActivityLog(
        id = id,
        actorUid = actorUid,
        prospectOwnerUid = prospectOwnerUid,
        prospectId = prospectId,
        ancestorUids = ClientOfflineEntity.decodeStringList(ancestorUidsJson),
        type = type,
        dateBdt = dateBdt,
        minutes = minutes,
        note = note,
        createdAt = if (createdAtEpochMs > 0L) Timestamp(Date(createdAtEpochMs)) else null
    )

    companion object {
        fun fromActivityLog(
            log: com.example.data.model.ActivityLog,
            syncStatus: String = SyncStatus.SYNCED,
            fallbackEpochMs: Long = System.currentTimeMillis()
        ): ActivityLogOfflineEntity = ActivityLogOfflineEntity(
            id = log.id,
            actorUid = log.actorUid,
            prospectOwnerUid = log.prospectOwnerUid,
            prospectId = log.prospectId,
            ancestorUidsJson = ClientOfflineEntity.encodeStringList(log.ancestorUids),
            type = log.type,
            dateBdt = log.dateBdt,
            minutes = log.minutes,
            note = log.note,
            createdAtEpochMs = log.createdAt?.toDate()?.time ?: fallbackEpochMs,
            syncStatus = syncStatus
        )
    }
}

@Entity(tableName = "offline_json_cache")
data class OfflineCacheEntity(
    @PrimaryKey val cacheKey: String,
    val jsonPayload: String,
    val updatedAtEpochMs: Long = 0L
)

object SyncStatus {
    const val SYNCED = "SYNCED"
    const val PENDING_CREATE = "PENDING_CREATE"
    const val PENDING_UPDATE = "PENDING_UPDATE"
    const val PENDING_DELETE = "PENDING_DELETE"
}

@Dao
interface BookmarkedNewsDao {
    @Query("SELECT * FROM bookmarked_news ORDER BY savedAtEpochMs DESC")
    fun observeAll(): Flow<List<BookmarkedNewsEntity>>

    @Query("SELECT * FROM bookmarked_news ORDER BY savedAtEpochMs DESC")
    suspend fun getAllOnce(): List<BookmarkedNewsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: BookmarkedNewsEntity)

    @Query("DELETE FROM bookmarked_news WHERE link = :link")
    suspend fun deleteByLink(link: String)
}

@Dao
interface CachedNewsDao {
    @Query("SELECT * FROM cached_news ORDER BY sortOrder ASC")
    suspend fun getAllOnce(): List<CachedNewsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedNewsEntity>)

    @Query("DELETE FROM cached_news")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<CachedNewsEntity>) {
        clearAll()
        if (items.isNotEmpty()) insertAll(items)
    }
}

@Dao
interface ClientOfflineDao {
    @Query("SELECT * FROM insurance_clients WHERE ownerUid = :ownerUid AND syncStatus != 'PENDING_DELETE' ORDER BY updatedAtEpochMs DESC")
    fun observeByOwner(ownerUid: String): Flow<List<ClientOfflineEntity>>

    @Query("SELECT id FROM insurance_clients WHERE ownerUid = :ownerUid AND syncStatus = 'PENDING_DELETE'")
    fun observePendingDeleteIds(ownerUid: String): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM insurance_clients WHERE ownerUid = :ownerUid AND syncStatus != 'SYNCED'")
    fun observePendingCount(ownerUid: String): Flow<Int>

    @Query("SELECT * FROM insurance_clients WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncOnce(): List<ClientOfflineEntity>

    @Query("SELECT * FROM insurance_clients WHERE ownerUid = :ownerUid")
    suspend fun getByOwnerOnce(ownerUid: String): List<ClientOfflineEntity>

    @Query("SELECT * FROM insurance_clients WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: String): ClientOfflineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(client: ClientOfflineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(clients: List<ClientOfflineEntity>)

    @Query("UPDATE insurance_clients SET syncStatus = 'SYNCED', updatedAtEpochMs = :nowMs WHERE id = :id")
    suspend fun markSynced(id: String, nowMs: Long)

    @Query("UPDATE insurance_clients SET syncStatus = 'PENDING_DELETE', updatedAtEpochMs = :nowMs WHERE id = :id")
    suspend fun markPendingDelete(id: String, nowMs: Long)

    @Query("DELETE FROM insurance_clients WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface UserProfileOfflineDao {
    @Query("SELECT * FROM user_profiles_offline WHERE uid = :uid LIMIT 1")
    fun observeByUid(uid: String): Flow<UserProfileOfflineEntity?>

    @Query("SELECT * FROM user_profiles_offline WHERE uid = :uid LIMIT 1")
    suspend fun getByUidOnce(uid: String): UserProfileOfflineEntity?

    @Query("SELECT COUNT(*) FROM user_profiles_offline WHERE uid = :uid AND pendingProfileSync = 1")
    fun observePendingCount(uid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileOfflineEntity)

    @Query("UPDATE user_profiles_offline SET pendingProfileSync = 0, updatedAtEpochMs = :nowMs WHERE uid = :uid")
    suspend fun markProfileSynced(uid: String, nowMs: Long)
}

@Dao
interface ProspectHistoryOfflineDao {
    @Query("SELECT * FROM prospect_history_offline WHERE prospectId = :prospectId ORDER BY createdAtEpochMs ASC")
    fun observeByProspect(prospectId: String): Flow<List<ProspectHistoryOfflineEntity>>

    @Query("SELECT * FROM prospect_history_offline WHERE ownerUid = :ownerUid ORDER BY createdAtEpochMs ASC")
    suspend fun getByOwnerOnce(ownerUid: String): List<ProspectHistoryOfflineEntity>

    @Query("SELECT * FROM prospect_history_offline WHERE syncStatus != 'SYNCED' ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingAllOnce(): List<ProspectHistoryOfflineEntity>

    @Query("SELECT COUNT(*) FROM prospect_history_offline WHERE ownerUid = :ownerUid AND syncStatus != 'SYNCED'")
    fun observePendingCount(ownerUid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ProspectHistoryOfflineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ProspectHistoryOfflineEntity>)

    @Query("UPDATE prospect_history_offline SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("UPDATE prospect_history_offline SET prospectId = :newProspectId WHERE prospectId = :oldProspectId")
    suspend fun remapProspectId(oldProspectId: String, newProspectId: String)

    @Query("DELETE FROM prospect_history_offline WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM prospect_history_offline WHERE prospectId = :prospectId")
    suspend fun deleteByProspectId(prospectId: String)
}

@Dao
interface ActivityLogOfflineDao {
    @Query("SELECT * FROM activity_logs_offline WHERE actorUid = :actorUid ORDER BY createdAtEpochMs DESC")
    fun observeByActor(actorUid: String): Flow<List<ActivityLogOfflineEntity>>

    @Query("SELECT * FROM activity_logs_offline WHERE actorUid = :actorUid ORDER BY createdAtEpochMs ASC")
    suspend fun getByActorOnce(actorUid: String): List<ActivityLogOfflineEntity>

    @Query("SELECT * FROM activity_logs_offline WHERE syncStatus != 'SYNCED' ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingOnce(): List<ActivityLogOfflineEntity>

    @Query("SELECT COUNT(*) FROM activity_logs_offline WHERE actorUid = :actorUid AND syncStatus != 'SYNCED'")
    fun observePendingCount(actorUid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ActivityLogOfflineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ActivityLogOfflineEntity>)

    @Query("UPDATE activity_logs_offline SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("UPDATE activity_logs_offline SET prospectId = :newProspectId WHERE prospectId = :oldProspectId")
    suspend fun remapProspectId(oldProspectId: String, newProspectId: String)

    @Query("DELETE FROM activity_logs_offline WHERE prospectId = :prospectId")
    suspend fun deleteByProspectId(prospectId: String)
}

@Dao
interface OfflineCacheDao {
    @Query("SELECT * FROM offline_json_cache WHERE cacheKey = :cacheKey LIMIT 1")
    fun observeByKey(cacheKey: String): Flow<OfflineCacheEntity?>

    @Query("SELECT * FROM offline_json_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKeyOnce(cacheKey: String): OfflineCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineCacheEntity)
}

@Dao
interface FollowUpTaskDao {
    @Query("SELECT * FROM follow_up_tasks WHERE ownerUid = :ownerUid ORDER BY dueDateBdt ASC")
    fun observeByOwner(ownerUid: String): Flow<List<FollowUpTaskEntity>>

    @Query("SELECT * FROM follow_up_tasks WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSyncOnce(): List<FollowUpTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: FollowUpTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<FollowUpTaskEntity>)

    @Query("UPDATE follow_up_tasks SET syncStatus = 'SYNCED', updatedAtEpochMs = :nowMs WHERE taskId = :taskId")
    suspend fun markSynced(taskId: String, nowMs: Long)

    @Query("DELETE FROM follow_up_tasks WHERE prospectId = :prospectId")
    suspend fun deleteByProspectId(prospectId: String)
}

@Database(
    entities = [
        BookmarkedNewsEntity::class,
        CachedNewsEntity::class,
        ClientOfflineEntity::class,
        FollowUpTaskEntity::class,
        UserProfileOfflineEntity::class,
        ProspectHistoryOfflineEntity::class,
        ActivityLogOfflineEntity::class,
        OfflineCacheEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun bookmarkedNewsDao(): BookmarkedNewsDao
    abstract fun cachedNewsDao(): CachedNewsDao
    abstract fun clientOfflineDao(): ClientOfflineDao
    abstract fun followUpTaskDao(): FollowUpTaskDao
    abstract fun userProfileOfflineDao(): UserProfileOfflineDao
    abstract fun prospectHistoryOfflineDao(): ProspectHistoryOfflineDao
    abstract fun activityLogOfflineDao(): ActivityLogOfflineDao
    abstract fun offlineCacheDao(): OfflineCacheDao

    companion object {
        @Volatile
        private var INSTANCE: FocusDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_news (
                        link TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        sourceName TEXT NOT NULL,
                        publishedAt TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        isGuardianRelated INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        cachedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarked_news ADD COLUMN publishedEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bookmarked_news ADD COLUMN categoryLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_news ADD COLUMN publishedEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cached_news ADD COLUMN categoryLabel TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS insurance_clients (
                        id TEXT NOT NULL PRIMARY KEY,
                        ownerUid TEXT NOT NULL,
                        ownerName TEXT NOT NULL,
                        ancestorUidsJson TEXT NOT NULL,
                        namePrimary TEXT NOT NULL,
                        nameSecondary TEXT NOT NULL,
                        phonesJson TEXT NOT NULL,
                        normalizedPhonesJson TEXT NOT NULL,
                        occupation TEXT NOT NULL,
                        occupationDetail TEXT NOT NULL,
                        status TEXT NOT NULL,
                        age INTEGER NOT NULL,
                        followUpDateBdt TEXT NOT NULL,
                        reminderIntervalDays INTEGER NOT NULL,
                        address TEXT NOT NULL,
                        visitType TEXT NOT NULL,
                        visitTypeOther TEXT NOT NULL,
                        visitArea TEXT NOT NULL,
                        meetingPlace TEXT NOT NULL,
                        lastComment TEXT NOT NULL,
                        lastCallAtBdt TEXT NOT NULL,
                        lastCallDateBdt TEXT NOT NULL,
                        lastCallEpochMs INTEGER NOT NULL,
                        lastCommentDateBdt TEXT NOT NULL,
                        planShownCount INTEGER NOT NULL,
                        proposalCompletedCount INTEGER NOT NULL,
                        policyPremium REAL NOT NULL,
                        policyTermYears INTEGER NOT NULL,
                        commissionEarned REAL NOT NULL,
                        convertedDateBdt TEXT NOT NULL,
                        createdDateBdt TEXT NOT NULL,
                        createdMonthKey TEXT NOT NULL,
                        lastUpdatedByUid TEXT NOT NULL,
                        lastUpdatedByName TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS follow_up_tasks (
                        taskId TEXT NOT NULL PRIMARY KEY,
                        prospectId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        clientName TEXT NOT NULL,
                        dueDateBdt TEXT NOT NULL,
                        reminderIntervalDays INTEGER NOT NULL,
                        isCompleted INTEGER NOT NULL,
                        completedDateBdt TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN policyNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN policyHolderName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN policyName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN premiumMode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN policyHolderDobBdt TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN nomineeName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN nomineeRelation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE insurance_clients ADD COLUMN nomineeDobBdt TEXT NOT NULL DEFAULT ''")
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_profiles_offline (
                        uid TEXT NOT NULL PRIMARY KEY,
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        designation TEXT NOT NULL,
                        branch TEXT NOT NULL,
                        email TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        memberIdNumber TEXT NOT NULL,
                        about TEXT NOT NULL,
                        photoUrl TEXT NOT NULL,
                        leaderCode TEXT NOT NULL,
                        joinedLeaderCode TEXT NOT NULL,
                        uplineUid TEXT NOT NULL,
                        ancestorUidsJson TEXT NOT NULL,
                        directLeadersJson TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        joiningDateBdt TEXT NOT NULL,
                        customTargetsJson TEXT NOT NULL,
                        isAdmin INTEGER NOT NULL,
                        pendingProfileSync INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS prospect_history_offline (
                        id TEXT NOT NULL PRIMARY KEY,
                        prospectId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        ancestorUidsJson TEXT NOT NULL,
                        actorUid TEXT NOT NULL,
                        actorName TEXT NOT NULL,
                        actorRole TEXT NOT NULL,
                        eventType TEXT NOT NULL,
                        description TEXT NOT NULL,
                        createdAtBdt TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS activity_logs_offline (
                        id TEXT NOT NULL PRIMARY KEY,
                        actorUid TEXT NOT NULL,
                        prospectOwnerUid TEXT NOT NULL,
                        prospectId TEXT NOT NULL,
                        ancestorUidsJson TEXT NOT NULL,
                        type TEXT NOT NULL,
                        dateBdt TEXT NOT NULL,
                        minutes INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS offline_json_cache (
                        cacheKey TEXT NOT NULL PRIMARY KEY,
                        jsonPayload TEXT NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profiles_offline ADD COLUMN activeChallengeJson TEXT NOT NULL DEFAULT '{}'")
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profiles_offline ADD COLUMN challengeStatsJson TEXT NOT NULL DEFAULT '{}'")
            }
        }

        fun getInstance(context: Context): FocusDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FocusDatabase::class.java,
                    "focus_offline_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
