package com.example.data.repository

import com.example.data.model.ChallengeConfig
import com.example.data.model.DirectLeaderInfo
import com.example.data.model.LeaderCodeMapping
import com.example.data.model.TargetConfig
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreOfflineHelper.awaitOfflineSafe
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class LeaderCodeNotFoundException(message: String = "লিডার কোডটি পাওয়া যায়নি") : IllegalArgumentException(message)

class UserAndTeamRepository(
    private val db: FirebaseFirestore,
    private val isOnline: () -> Boolean = { true }
) {

    private fun DocumentSnapshot.toUserProfileSafe(): UserProfile? {
        if (!exists()) return null
        val obj = toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return null
        val activeFlag = getBoolean("isActive") ?: getBoolean("active") ?: obj.isActive
        val codeStr = getString("leaderCode") ?: obj.leaderCode
        return obj.copy(isActive = activeFlag, leaderCode = codeStr)
    }

    fun observeCurrentUser(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap -> snap.toUserProfileSafe() }
            .catch { error ->
                logFlowError(error, OperationType.GET, "users/$uid")
                throw error
            }

    fun observeDownlines(leaderUid: String): Flow<List<UserProfile>> =
        db.collection("users")
            .whereArrayContains("ancestorUids", leaderUid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toUserProfileSafe() }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "users")
                throw error
            }

    fun observeUsersByUids(uids: List<String>): Flow<List<UserProfile>> {
        val cleanUids = uids.filter { it.isNotBlank() }.distinct().take(3)
        if (cleanUids.isEmpty()) return flowOf(emptyList())
        val flows = cleanUids.map { uid ->
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toUserProfileSafe() }
                .catch { emit(null) }
        }
        return combine(flows) { arr -> arr.filterNotNull() }
    }

    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toUserProfileSafe() }
                    .filter { it.uid.isNotBlank() }
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "users")
                throw error
            }

    private fun DocumentSnapshot.toUserDirectorySafe(): UserDirectoryEntry? {
        if (!exists()) return null
        val obj = toObject(UserDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return null
        val activeFlag = getBoolean("isActive") ?: getBoolean("active") ?: obj.isActive
        return obj.copy(isActive = activeFlag)
    }

    fun observeUserDirectory(): Flow<List<UserDirectoryEntry>> =
        db.collection("user_directory")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toUserDirectorySafe() }
                    .filter { it.uid.isNotBlank() }
                    .sortedBy { it.name }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "user_directory")
                throw error
            }

    private fun buildUserDirectoryPayload(
        uid: String,
        name: String,
        designation: String,
        branch: String,
        leaderCode: String,
        isActive: Boolean,
        email: String = "",
        phone: String = "",
        photoUrl: String = ""
    ): Map<String, Any> = mapOf(
        "uid" to uid,
        "name" to name.trim().ifBlank { "ব্যবহারকারী" }.take(120),
        "designation" to (designation.takeIf { it in VALID_DESIGNATIONS } ?: "FA"),
        "branch" to branch.trim().take(120),
        "leaderCode" to leaderCode.ifBlank { PENDING_LEADER_CODE }.take(32),
        "email" to email.trim().take(160),
        "phone" to phone.trim().take(40),
        "photoUrl" to photoUrl.trim().take(500),
        "isActive" to isActive,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun syncUserDirectoryEntry(user: UserProfile) {
        if (user.uid.isBlank() || !isOnline()) return
        runCatching {
            db.collection("user_directory").document(user.uid).set(
                buildUserDirectoryPayload(
                    uid = user.uid,
                    name = user.name,
                    designation = user.designation,
                    branch = user.branch,
                    leaderCode = user.leaderCode,
                    isActive = user.isActive,
                    email = user.email,
                    phone = user.phone,
                    photoUrl = user.photoUrl
                )
            ).await()
        }
    }

    suspend fun ensureUserProfile(
        uid: String,
        email: String,
        displayName: String?,
        photoUrl: String?
    ): UserProfile {
        val docRef = db.collection("users").document(uid)
        val cachedSnap = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
        val cachedUser = cachedSnap?.toUserProfileSafe()
        if (cachedUser != null) return cachedUser

        val existingSnap = if (isOnline()) {
            runCatching { docRef.get().await() }.getOrNull()
        } else null

        val existingUser = existingSnap?.toUserProfileSafe()
        if (existingUser != null) return existingUser

        val isBootstrapAdmin = email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
        val generatedCode = if (isBootstrapAdmin) {
            allocateSequentialLeaderCode(uid)
        } else {
            PENDING_LEADER_CODE
        }
        val cleanName = displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@").ifBlank { "ব্যবহারকারী" }
        val todayIso = BangladeshTime.todayIso()

        val payload = mapOf(
            "uid" to uid,
            "name" to cleanName,
            "designation" to if (isBootstrapAdmin) "AM" else "FA",
            "branch" to "",
            "email" to email,
            "phone" to "",
            "memberIdNumber" to "",
            "about" to "",
            "photoUrl" to (photoUrl ?: ""),
            "leaderCode" to generatedCode,
            "joinedLeaderCode" to if (isBootstrapAdmin) generatedCode else "",
            "uplineUid" to "",
            "ancestorUids" to emptyList<String>(),
            "directLeaders" to emptyList<Map<String, Any>>(),
            "isActive" to isBootstrapAdmin,
            "joiningDateBdt" to todayIso,
            "customTargets" to TargetConfig().toMap(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val codePayload = mapOf(
            "code" to generatedCode,
            "leaderUid" to uid,
            "leaderName" to cleanName,
            "leaderDesignation" to if (isBootstrapAdmin) "AM" else "FA",
            "leaderPhone" to "",
            "branch" to "",
            "ancestorUids" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp()
        )

        try {
            val batch = db.batch()
            batch.set(docRef, payload)
            batch.set(
                db.collection("user_directory").document(uid),
                buildUserDirectoryPayload(
                    uid = uid,
                    name = cleanName,
                    designation = if (isBootstrapAdmin) "AM" else "FA",
                    branch = "",
                    leaderCode = generatedCode,
                    isActive = isBootstrapAdmin,
                    email = email,
                    phone = "",
                    photoUrl = photoUrl ?: ""
                )
            )
            if (isBootstrapAdmin) {
                batch.set(db.collection("leader_codes").document(generatedCode), codePayload)
            }
            batch.commit().awaitOfflineSafe(isOnline)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }

        return runCatching {
            docRef.get(Source.CACHE).await().toUserProfileSafe()
        }.getOrNull() ?: UserProfile(uid = uid, name = cleanName, email = email, leaderCode = generatedCode, isActive = isBootstrapAdmin)
    }

    /**
     * Permanently preserves any issued sequential leader code (>= 10000) across app reinstalls
     * or reconnects. Only assigns a new sequential code when the account currently holds no permanent code.
     */
    suspend fun syncActiveSerialLeaderCode(user: UserProfile) {
        if (!user.isActive || !isOnline()) return
        runCatching {
            val userRef = db.collection("users").document(user.uid)
            val serverUser = runCatching { userRef.get().await().toUserProfileSafe() }.getOrNull()
            val effectiveUser = serverUser ?: user
            val existingCode = effectiveUser.leaderCode.trim()

            // Permanent lock: once a valid serial code >= 10000 is issued, NEVER overwrite it.
            if (isPermanentSerialLeaderCode(existingCode)) {
                val safeName = effectiveUser.name.trim()
                    .ifBlank { effectiveUser.email.substringBefore("@").ifBlank { "ব্যবহারকারী" } }
                val safeDesig = effectiveUser.designation.takeIf { it in VALID_DESIGNATIONS } ?: "FA"
                val codeRef = db.collection("leader_codes").document(existingCode)
                val codeSnap = runCatching { codeRef.get().await() }.getOrNull()
                if (codeSnap == null || !codeSnap.exists()) {
                    runCatching {
                        codeRef.set(
                            mapOf(
                                "code" to existingCode,
                                "leaderUid" to effectiveUser.uid,
                                "leaderName" to safeName,
                                "leaderDesignation" to safeDesig,
                                "leaderPhone" to effectiveUser.phone,
                                "branch" to effectiveUser.branch,
                                "ancestorUids" to effectiveUser.ancestorUids,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } else if (codeSnap.getString("leaderUid") == effectiveUser.uid) {
                    runCatching {
                        codeRef.update(
                            mapOf(
                                "leaderName" to safeName,
                                "leaderDesignation" to safeDesig,
                                "leaderPhone" to effectiveUser.phone,
                                "branch" to effectiveUser.branch,
                                "ancestorUids" to effectiveUser.ancestorUids
                            )
                        ).await()
                    }
                }
                syncUserDirectoryEntry(effectiveUser)
                return
            }

            val counterRef = db.collection("app_config").document("leader_code_counter")
            val counterSnap = counterRef.get().await()
            val counterNext = if (counterSnap.exists()) {
                (counterSnap.getLong("nextCode") ?: INITIAL_LEADER_CODE).coerceAtLeast(INITIAL_LEADER_CODE)
            } else {
                0L
            }
            val firstCodeSnap = db.collection("leader_codes").document(INITIAL_LEADER_CODE.toString()).get().await()
            val firstOwnerUid = firstCodeSnap.takeIf { it.exists() }?.getString("leaderUid").orEmpty()
            val newCode = if (!firstCodeSnap.exists() || firstOwnerUid == effectiveUser.uid) {
                if (counterNext <= INITIAL_LEADER_CODE) {
                    counterRef.set(mapOf("nextCode" to (INITIAL_LEADER_CODE + 1L))).await()
                }
                INITIAL_LEADER_CODE.toString()
            } else {
                allocateSequentialLeaderCode(effectiveUser.uid)
            }

            val safeName = effectiveUser.name.trim()
                .ifBlank { effectiveUser.email.substringBefore("@").ifBlank { "ব্যবহারকারী" } }
            val safeDesig = effectiveUser.designation.takeIf { it in VALID_DESIGNATIONS } ?: "FA"
            val newCodeRef = db.collection("leader_codes").document(newCode)
            val newCodeSnap = newCodeRef.get().await()

            val batch = db.batch()
            val userUpdates = mutableMapOf<String, Any>(
                "leaderCode" to newCode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (effectiveUser.joinedLeaderCode == effectiveUser.leaderCode && effectiveUser.leaderCode.isNotBlank()) {
                userUpdates["joinedLeaderCode"] = newCode
            }
            batch.update(userRef, userUpdates)

            if (newCodeSnap.exists()) {
                batch.update(
                    newCodeRef,
                    mapOf(
                        "leaderName" to safeName,
                        "leaderDesignation" to safeDesig,
                        "leaderPhone" to effectiveUser.phone,
                        "branch" to effectiveUser.branch,
                        "ancestorUids" to effectiveUser.ancestorUids
                    )
                )
            } else {
                batch.set(
                    newCodeRef,
                    mapOf(
                        "code" to newCode,
                        "leaderUid" to effectiveUser.uid,
                        "leaderName" to safeName,
                        "leaderDesignation" to safeDesig,
                        "leaderPhone" to effectiveUser.phone,
                        "branch" to effectiveUser.branch,
                        "ancestorUids" to effectiveUser.ancestorUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("user_directory").document(effectiveUser.uid),
                buildUserDirectoryPayload(
                    uid = effectiveUser.uid,
                    name = safeName,
                    designation = safeDesig,
                    branch = effectiveUser.branch,
                    leaderCode = newCode,
                    isActive = effectiveUser.isActive,
                    email = effectiveUser.email,
                    phone = effectiveUser.phone,
                    photoUrl = effectiveUser.photoUrl
                )
            )

            batch.commit().await()
        }
    }

    private suspend fun resolveOwnedLeaderCode(currentUser: UserProfile): Pair<String, Boolean> {
        val serverCode = if (isOnline()) {
            runCatching {
                db.collection("users").document(currentUser.uid).get().await().getString("leaderCode").orEmpty()
            }.getOrDefault("")
        } else ""

        val permanentCandidate = when {
            isPermanentSerialLeaderCode(serverCode) -> serverCode.trim()
            isPermanentSerialLeaderCode(currentUser.leaderCode) -> currentUser.leaderCode.trim()
            else -> ""
        }

        if (permanentCandidate.isNotBlank()) {
            if (!isOnline()) return permanentCandidate to false
            val snap = runCatching { db.collection("leader_codes").document(permanentCandidate).get().await() }.getOrNull()
            val owner = snap?.getString("leaderUid").orEmpty()
            if (snap != null && snap.exists()) {
                if (owner.isBlank() || owner == currentUser.uid) {
                    return permanentCandidate to true
                }
            } else {
                return permanentCandidate to false
            }
        }

        var candidate = allocateSequentialLeaderCode(currentUser.uid)
        if (!isOnline()) {
            return candidate to false
        }
        val codeRef = db.collection("leader_codes").document(candidate)
        val snap = runCatching { codeRef.get().await() }.getOrNull()
        if (snap != null && snap.exists()) {
            val owner = snap.getString("leaderUid").orEmpty()
            if (owner.isBlank() || owner == currentUser.uid) {
                return candidate to true
            }
            candidate = allocateSequentialLeaderCode(currentUser.uid)
            val secondSnap = runCatching { db.collection("leader_codes").document(candidate).get().await() }.getOrNull()
            return candidate to (secondSnap?.exists() == true && secondSnap.getString("leaderUid") == currentUser.uid)
        }
        return candidate to false
    }

    suspend fun activateWithLeaderCode(currentUser: UserProfile, enteredCode: String): Result<Unit> {
        val code = BangladeshTime.toEnglishDigits(enteredCode).trim().uppercase()
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException("সঠিক লিডার কোড লিখুন"))
        }
        if (code == currentUser.leaderCode && code != MASTER_ACTIVATION_CODE) {
            return Result.failure(IllegalArgumentException("নিজের লিডার কোড ব্যবহার করা যাবে না"))
        }

        val safeName = currentUser.name.trim().ifBlank { currentUser.email.substringBefore("@").ifBlank { "ব্যবহারকারী" } }
        val safeDesig = currentUser.designation.takeIf { it in VALID_DESIGNATIONS } ?: "FA"
        val userRef = db.collection("users").document(currentUser.uid)

        // Master Activation Code: 7242626
        if (code == MASTER_ACTIVATION_CODE) {
            return try {
                val (myLeaderCode, myCodeDocExists) = resolveOwnedLeaderCode(currentUser)
                val myCodeRef = db.collection("leader_codes").document(myLeaderCode)
                val serverUserExists = if (isOnline()) {
                    runCatching { userRef.get().await().exists() }.getOrDefault(true)
                } else {
                    true
                }

                val batch = db.batch()
                if (serverUserExists) {
                    batch.update(
                        userRef,
                        mapOf(
                            "isActive" to true,
                            "leaderCode" to myLeaderCode,
                            "joinedLeaderCode" to MASTER_ACTIVATION_CODE,
                            "uplineUid" to "",
                            "ancestorUids" to emptyList<String>(),
                            "directLeaders" to emptyList<Map<String, Any>>(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        userRef,
                        mapOf(
                            "uid" to currentUser.uid,
                            "name" to safeName,
                            "designation" to safeDesig,
                            "branch" to currentUser.branch,
                            "email" to currentUser.email,
                            "phone" to currentUser.phone,
                            "memberIdNumber" to currentUser.memberIdNumber,
                            "about" to currentUser.about,
                            "photoUrl" to currentUser.photoUrl,
                            "leaderCode" to myLeaderCode,
                            "joinedLeaderCode" to MASTER_ACTIVATION_CODE,
                            "uplineUid" to "",
                            "ancestorUids" to emptyList<String>(),
                            "directLeaders" to emptyList<Map<String, Any>>(),
                            "isActive" to true,
                            "joiningDateBdt" to currentUser.joiningDateBdt.ifBlank { BangladeshTime.todayIso() },
                            "customTargets" to currentUser.customTargets,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (myCodeDocExists) {
                    batch.update(
                        myCodeRef,
                        mapOf(
                            "leaderName" to safeName,
                            "leaderDesignation" to safeDesig,
                            "leaderPhone" to currentUser.phone,
                            "branch" to currentUser.branch,
                            "ancestorUids" to emptyList<String>()
                        )
                    )
                } else {
                    batch.set(
                        myCodeRef,
                        mapOf(
                            "code" to myLeaderCode,
                            "leaderUid" to currentUser.uid,
                            "leaderName" to safeName,
                            "leaderDesignation" to safeDesig,
                            "leaderPhone" to currentUser.phone,
                            "branch" to currentUser.branch,
                            "ancestorUids" to emptyList<String>(),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.set(
                    db.collection("user_directory").document(currentUser.uid),
                    buildUserDirectoryPayload(
                        uid = currentUser.uid,
                        name = safeName,
                        designation = safeDesig,
                        branch = currentUser.branch,
                        leaderCode = myLeaderCode,
                        isActive = true,
                        email = currentUser.email,
                        phone = currentUser.phone,
                        photoUrl = currentUser.photoUrl
                    )
                )
                batch.commit().awaitOfflineSafe(isOnline)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, userRef.path)
                Result.failure(e)
            }
        }

        if (!isOnline()) {
            return Result.failure(IllegalStateException("ইন্টারনেট সংযোগ ছাড়া নতুন লিডার কোড যাচাই করা যাবে না"))
        }
        return try {
            val codeSnap = db.collection("leader_codes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(LeaderCodeNotFoundException())
            }
            val mapping = codeSnap.toObject(LeaderCodeMapping::class.java)
                ?: return Result.failure(IllegalArgumentException("লিডার কোডের তথ্য সঠিক নয়"))
            if (mapping.leaderUid == currentUser.uid) {
                return Result.failure(IllegalArgumentException("নিজের লিডার কোড ব্যবহার করা যাবে না"))
            }

            val newAncestors = (mapping.ancestorUids + mapping.leaderUid)
                .filter { it.isNotBlank() && it != currentUser.uid }
                .distinct()
                .takeLast(10)
            val directLeaders = mutableListOf<Map<String, Any>>()
            directLeaders.add(
                DirectLeaderInfo(
                    uid = mapping.leaderUid,
                    name = mapping.leaderName,
                    designation = mapping.leaderDesignation,
                    phone = mapping.leaderPhone
                ).toMap()
            )
            val upperUids = mapping.ancestorUids.reversed()
                .filter { it != mapping.leaderUid && it != currentUser.uid }
                .take(2)
            for (upperUid in upperUids) {
                val upperSnap = runCatching { db.collection("users").document(upperUid).get().await() }.getOrNull()
                val upper = upperSnap?.toUserProfileSafe()
                if (upper != null) {
                    directLeaders.add(
                        DirectLeaderInfo(
                            uid = upper.uid,
                            name = upper.name,
                            designation = upper.designation,
                            phone = upper.phone
                        ).toMap()
                    )
                }
            }

            val (myLeaderCode, myCodeDocExists) = resolveOwnedLeaderCode(currentUser)
            if (myLeaderCode == code) {
                return Result.failure(IllegalArgumentException("নিজের লিডার কোড ব্যবহার করা যাবে না"))
            }
            val myCodeRef = db.collection("leader_codes").document(myLeaderCode)
            val serverUserExists = runCatching { userRef.get().await().exists() }.getOrDefault(true)

            val batch = db.batch()
            if (serverUserExists) {
                batch.update(
                    userRef,
                    mapOf(
                        "isActive" to true,
                        "leaderCode" to myLeaderCode,
                        "joinedLeaderCode" to code,
                        "uplineUid" to mapping.leaderUid,
                        "ancestorUids" to newAncestors,
                        "directLeaders" to directLeaders.take(3),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "uid" to currentUser.uid,
                        "name" to safeName,
                        "designation" to safeDesig,
                        "branch" to currentUser.branch,
                        "email" to currentUser.email,
                        "phone" to currentUser.phone,
                        "memberIdNumber" to currentUser.memberIdNumber,
                        "about" to currentUser.about,
                        "photoUrl" to currentUser.photoUrl,
                        "leaderCode" to myLeaderCode,
                        "joinedLeaderCode" to code,
                        "uplineUid" to mapping.leaderUid,
                        "ancestorUids" to newAncestors,
                        "directLeaders" to directLeaders.take(3),
                        "isActive" to true,
                        "joiningDateBdt" to currentUser.joiningDateBdt.ifBlank { BangladeshTime.todayIso() },
                        "customTargets" to currentUser.customTargets,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (myCodeDocExists) {
                batch.update(
                    myCodeRef,
                    mapOf(
                        "leaderName" to safeName,
                        "leaderDesignation" to safeDesig,
                        "leaderPhone" to currentUser.phone,
                        "branch" to currentUser.branch,
                        "ancestorUids" to newAncestors
                    )
                )
            } else {
                batch.set(
                    myCodeRef,
                    mapOf(
                        "code" to myLeaderCode,
                        "leaderUid" to currentUser.uid,
                        "leaderName" to safeName,
                        "leaderDesignation" to safeDesig,
                        "leaderPhone" to currentUser.phone,
                        "branch" to currentUser.branch,
                        "ancestorUids" to newAncestors,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("user_directory").document(currentUser.uid),
                buildUserDirectoryPayload(
                    uid = currentUser.uid,
                    name = safeName,
                    designation = safeDesig,
                    branch = currentUser.branch,
                    leaderCode = myLeaderCode,
                    isActive = true,
                    email = currentUser.email,
                    phone = currentUser.phone,
                    photoUrl = currentUser.photoUrl
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        uid: String,
        leaderCode: String,
        name: String,
        designation: String,
        phone: String,
        branch: String,
        memberIdNumber: String,
        about: String,
        photoUrl: String,
        isActive: Boolean? = null,
        email: String = ""
    ): Result<Unit> {
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "name" to name.trim(),
                    "designation" to designation,
                    "phone" to phone.trim(),
                    "branch" to branch.trim(),
                    "memberIdNumber" to memberIdNumber.trim(),
                    "about" to about.trim(),
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isPermanentSerialLeaderCode(leaderCode)) {
                batch.update(
                    db.collection("leader_codes").document(leaderCode),
                    mapOf(
                        "leaderName" to name.trim(),
                        "leaderDesignation" to designation,
                        "leaderPhone" to phone.trim(),
                        "branch" to branch.trim()
                    )
                )
            }
            if (isActive != null) {
                batch.set(
                    db.collection("user_directory").document(uid),
                    buildUserDirectoryPayload(
                        uid = uid,
                        name = name,
                        designation = designation,
                        branch = branch,
                        leaderCode = leaderCode,
                        isActive = isActive,
                        email = email,
                        phone = phone,
                        photoUrl = photoUrl
                    )
                )
            }
            batch.commit().awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun fetchInspectDataForAdmin(
        targetUid: String
    ): Result<Triple<List<com.example.data.model.Prospect>, List<com.example.data.model.ActivityLog>, List<com.example.data.model.AttendanceRecord>>> {
        return try {
            val prosSnap = db.collection("prospects").whereEqualTo("ownerUid", targetUid).get().await()
            val logsSnap = db.collection("activity_logs").whereEqualTo("actorUid", targetUid).get().await()
            val attSnap = db.collection("attendance").whereEqualTo("uid", targetUid).get().await()
            val prospects = prosSnap.toObjects(
                com.example.data.model.Prospect::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val logs = logsSnap.toObjects(
                com.example.data.model.ActivityLog::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val attendance = attSnap.toObjects(
                com.example.data.model.AttendanceRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(Triple(prospects, logs, attendance))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "admin_inspect/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun deleteUserPermanently(targetUser: UserProfile): Result<Unit> {
        val uid = targetUser.uid.trim()
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("ব্যবহারকারীর আইডি পাওয়া যায়নি"))
        if (targetUser.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("মূল এডমিন একাউন্ট ডিলিট করা যাবে না"))
        }
        return try {
            val refsToDelete = linkedSetOf<com.google.firebase.firestore.DocumentReference>()

            val prosSnap = runCatching { db.collection("prospects").whereEqualTo("ownerUid", uid).get().await() }.getOrNull()
            prosSnap?.documents?.forEach { pDoc ->
                val historySnap = runCatching { pDoc.reference.collection("history").get().await() }.getOrNull()
                historySnap?.documents?.forEach { refsToDelete.add(it.reference) }
                refsToDelete.add(pDoc.reference)
            }

            val regSnap = runCatching { db.collection("phone_registry").whereEqualTo("ownerUid", uid).get().await() }.getOrNull()
            regSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val attSnap = runCatching { db.collection("attendance").whereEqualTo("uid", uid).get().await() }.getOrNull()
            attSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val logsSnap = runCatching { db.collection("activity_logs").whereEqualTo("actorUid", uid).get().await() }.getOrNull()
            logsSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val notifRecSnap = runCatching { db.collection("notifications").whereEqualTo("recipientUid", uid).get().await() }.getOrNull()
            notifRecSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val stockSnap = runCatching { db.collection("inventory_stock").whereEqualTo("ownerUid", uid).get().await() }.getOrNull()
            stockSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val distSnap = runCatching { db.collection("inventory_distributions").whereEqualTo("ownerUid", uid).get().await() }.getOrNull()
            distSnap?.documents?.forEach { refsToDelete.add(it.reference) }

            val paySnap = runCatching { db.collection("inventory_payments").whereEqualTo("ownerUid", uid).get().await() }.getOrNull()
            paySnap?.documents?.forEach { refsToDelete.add(it.reference) }

            if (isPermanentSerialLeaderCode(targetUser.leaderCode)) {
                val codeDoc = runCatching { db.collection("leader_codes").document(targetUser.leaderCode).get().await() }.getOrNull()
                if (codeDoc != null && codeDoc.exists() && codeDoc.getString("leaderUid") == uid) {
                    refsToDelete.add(codeDoc.reference)
                }
            }

            refsToDelete.add(db.collection("user_directory").document(uid))
            refsToDelete.add(db.collection("users").document(uid))

            refsToDelete.toList().chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateDownlineTargets(targetUid: String, config: TargetConfig): Result<Unit> {
        return try {
            db.collection("users").document(targetUid).update(
                mapOf(
                    "customTargets" to config.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun updateUserChallenge(
        targetUid: String,
        config: ChallengeConfig,
        challengeStats: com.example.data.model.ChallengeStats? = null
    ): Result<Unit> {
        return try {
            val payload = mutableMapOf<String, Any>(
                "activeChallenge" to config.toMap(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (challengeStats != null) {
                payload["challengeStats"] = challengeStats.toMap()
            }
            db.collection("users").document(targetUid).update(payload).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun updateUserChallengeStats(
        targetUid: String,
        challengeStats: com.example.data.model.ChallengeStats
    ): Result<Unit> {
        return try {
            db.collection("users").document(targetUid).update(
                mapOf(
                    "challengeStats" to challengeStats.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitOfflineSafe(isOnline)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun isUserAdmin(uid: String, email: String): Boolean {
        if (email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) return true
        return try {
            val docRef = db.collection("admins").document(uid)
            val snap = if (isOnline()) {
                runCatching { docRef.get().await() }.getOrElse { docRef.get(Source.CACHE).await() }
            } else {
                docRef.get(Source.CACHE).await()
            }
            snap.exists()
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun allocateSequentialLeaderCode(uid: String): String {
        if (!isOnline()) {
            return generateFallbackNumericLeaderCode(uid)
        }
        return runCatching {
            val counterRef = db.collection("app_config").document("leader_code_counter")
            db.runTransaction { tx ->
                val snap = tx.get(counterRef)
                var next = if (snap.exists()) {
                    (snap.getLong("nextCode") ?: INITIAL_LEADER_CODE).coerceAtLeast(INITIAL_LEADER_CODE)
                } else {
                    INITIAL_LEADER_CODE
                }
                if (next.toString() == MASTER_ACTIVATION_CODE) {
                    next += 1L
                }
                for (attempt in 0 until 8) {
                    val existingDoc = tx.get(db.collection("leader_codes").document(next.toString()))
                    val existingOwner = existingDoc.getString("leaderUid").orEmpty()
                    if (!existingDoc.exists() || existingOwner == uid) {
                        break
                    }
                    next += 1L
                    if (next.toString() == MASTER_ACTIVATION_CODE) next += 1L
                }
                val afterNext = if ((next + 1L).toString() == MASTER_ACTIVATION_CODE) next + 2L else next + 1L
                tx.set(counterRef, mapOf("nextCode" to afterNext))
                next.toString()
            }.await()
        }.getOrElse {
            generateFallbackNumericLeaderCode(uid)
        }
    }

    internal fun generateFallbackNumericLeaderCode(uid: String): String {
        val offset = abs(uid.hashCode()) % 89999
        val candidate = INITIAL_LEADER_CODE + offset
        return if (candidate.toString() == MASTER_ACTIVATION_CODE) {
            (candidate + 1L).toString()
        } else {
            candidate.toString()
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        handleFirestoreError(firestoreError ?: error, op, path)
    }

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "moshiurrahaman2013@gmail.com"
        const val INITIAL_LEADER_CODE = 10000L
        const val MASTER_ACTIVATION_CODE = "7242626"
        const val PENDING_LEADER_CODE = "0000"
        private val VALID_DESIGNATIONS = setOf("FA", "UM", "BM", "AM")

        fun isPermanentSerialLeaderCode(code: String?): Boolean {
            val trimmed = code?.trim().orEmpty()
            if (trimmed.isBlank() || trimmed == PENDING_LEADER_CODE || trimmed == MASTER_ACTIVATION_CODE) return false
            val num = trimmed.toLongOrNull() ?: return false
            return num >= INITIAL_LEADER_CODE
        }
    }
}
