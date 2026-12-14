package com.example.domain.contacts

import android.Manifest
import android.content.ContentProviderOperation
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.model.Prospect
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class ContactSyncData(
    val prospectId: String,
    val namePrimary: String,
    val nameSecondary: String,
    val phones: List<String>,
    val normalizedPhones: List<String>,
    val occupation: String,
    val occupationDetail: String,
    val age: Int
) {
    fun fullOccupation(): String =
        listOf(occupation.trim(), occupationDetail.trim())
            .filter { it.isNotBlank() }
            .joinToString(" — ")

    fun distinctNormalizedPhones(): List<String> =
        (normalizedPhones + phones)
            .map { BdPhoneUtils.normalize(it) }
            .filter { it.isNotBlank() }
            .distinct()

    fun distinctDisplayPhones(): List<String> {
        val seen = HashSet<String>()
        val result = mutableListOf<String>()
        (phones + normalizedPhones).forEach { raw ->
            val trimmed = raw.trim()
            val norm = BdPhoneUtils.normalize(trimmed)
            val key = norm.ifBlank { trimmed }
            if (key.isNotBlank() && seen.add(key)) {
                val formatted = if (norm.length == 11) BdPhoneUtils.formatDisplay(norm, displayBengali = false) else trimmed
                result.add(formatted.ifBlank { trimmed })
            }
        }
        return result
    }

    fun signature(): String = listOf(
        namePrimary.trim(),
        nameSecondary.trim(),
        distinctNormalizedPhones().joinToString(","),
        fullOccupation(),
        age.toString()
    ).joinToString("|")
}

object PhoneContactsSyncManager {

    private const val PREFS_NAME = "focus_contacts_sync_v1"
    private const val KEY_RAW_ID_PREFIX = "raw_id_"
    private const val KEY_SIG_PREFIX = "sig_"
    private const val KEY_OWNED_RAW_PREFIX = "owned_raw_"

    private val syncMutex = Mutex()
    private val recentlyDeletedProspectIds = ConcurrentHashMap.newKeySet<String>()

    private data class RawContactMeta(
        val id: Long,
        val deleted: Boolean,
        val accountType: String?
    )

    internal fun isReadOnlyThirdPartyAccount(accountType: String?): Boolean {
        val raw = accountType?.trim()?.lowercase().orEmpty()
        if (raw.isBlank()) return false
        val readOnlyMarkers = listOf(
            "whatsapp",
            "telegram",
            "viber",
            "facebook",
            "messenger",
            "imo",
            "truecaller",
            "securesms",
            "skype",
            "snapchat",
            "tachyon",
            "duo",
            "linkedin",
            "botim",
            "bip",
            "wechat",
            "tencent",
            "line.android",
            ".sim",
            "sim.",
            "adn"
        )
        return raw == "sim" || readOnlyMarkers.any { raw.contains(it) }
    }

    fun markProspectDeletedLocally(prospectId: String) {
        if (prospectId.isNotBlank()) {
            recentlyDeletedProspectIds.add(prospectId)
        }
    }

    fun clearProspectDeletedMarker(prospectId: String) {
        if (prospectId.isNotBlank()) {
            recentlyDeletedProspectIds.remove(prospectId)
        }
    }

    fun requiredPermissions(): Array<String> = arrayOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS
    )

    fun hasContactsPermission(context: Context): Boolean {
        val readOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val writeOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        return readOk && writeOk
    }

    fun toSyncData(prospect: Prospect): ContactSyncData = ContactSyncData(
        prospectId = prospect.id,
        namePrimary = prospect.namePrimary.trim(),
        nameSecondary = prospect.nameSecondary.trim(),
        phones = prospect.phones,
        normalizedPhones = prospect.normalizedPhones,
        occupation = prospect.occupation,
        occupationDetail = prospect.occupationDetail,
        age = prospect.age.toInt()
    )

    fun buildContactNote(data: ContactSyncData): String {
        val lines = mutableListOf<String>()
        if (data.nameSecondary.isNotBlank()) {
            lines += "অন্য ভাষায় নাম: ${data.nameSecondary.trim()}"
        }
        val occ = data.fullOccupation()
        if (occ.isNotBlank()) {
            lines += "পেশা: $occ"
        }
        if (data.age > 0) {
            lines += "বয়স: ${BangladeshTime.toBengaliDigits(data.age.toString())} বছর"
        }
        lines += "FOCUS প্রস্পেক্ট"
        return lines.joinToString("\n")
    }

    /**
     * Builds atomic batch operations to insert a brand-new contact into Android ContactsContract
     * with Primary Name, Other-Language Name (if present), Mobile Numbers, Occupation, and Age.
     */
    fun buildInsertOperations(data: ContactSyncData): ArrayList<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        ops += ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
            .build()

        // 1. Primary Name + Phonetic Other-Language Name
        val nameOp = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
            )
            .withValue(
                ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                data.namePrimary.trim()
            )
            .withValue(
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                data.namePrimary.trim()
            )
        if (data.nameSecondary.isNotBlank()) {
            nameOp.withValue(
                ContactsContract.CommonDataKinds.StructuredName.PHONETIC_GIVEN_NAME,
                data.nameSecondary.trim()
            )
        }
        ops += nameOp.build()

        // 2. Other-Language Name (Nickname / Other Name) if present
        if (data.nameSecondary.isNotBlank()) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE
                )
                .withValue(
                    ContactsContract.CommonDataKinds.Nickname.NAME,
                    data.nameSecondary.trim()
                )
                .withValue(
                    ContactsContract.CommonDataKinds.Nickname.TYPE,
                    ContactsContract.CommonDataKinds.Nickname.TYPE_OTHER_NAME
                )
                .build()
        }

        // 3. Mobile Numbers
        data.distinctDisplayPhones().forEachIndexed { idx, phone ->
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                .withValue(
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    if (idx == 0) {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    } else {
                        ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                    }
                )
                .build()
        }

        // 4. Occupation (Organization Job Title)
        val occ = data.fullOccupation()
        if (occ.isNotBlank()) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, occ)
                .withValue(
                    ContactsContract.CommonDataKinds.Organization.TYPE,
                    ContactsContract.CommonDataKinds.Organization.TYPE_WORK
                )
                .build()
        }

        // 5. Age + structured summary in Note
        val noteText = buildContactNote(data)
        if (noteText.isNotBlank()) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Note.NOTE, noteText)
                .build()
        }

        return ops
    }

    /**
     * Builds batch operations to update an existing RawContact managed by FOCUS.
     */
    fun buildUpdateOperations(rawContactId: Long, data: ContactSyncData): ArrayList<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        val mimeTypesToReplace = listOf(
            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
        )
        mimeTypesToReplace.forEach { mime ->
            ops += ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId.toString(), mime)
                )
                .build()
        }

        val nameOp = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
            .withValue(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
            )
            .withValue(
                ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                data.namePrimary.trim()
            )
            .withValue(
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                data.namePrimary.trim()
            )
        if (data.nameSecondary.isNotBlank()) {
            nameOp.withValue(
                ContactsContract.CommonDataKinds.StructuredName.PHONETIC_GIVEN_NAME,
                data.nameSecondary.trim()
            )
        }
        ops += nameOp.build()

        if (data.nameSecondary.isNotBlank()) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Nickname.NAME, data.nameSecondary.trim())
                .withValue(
                    ContactsContract.CommonDataKinds.Nickname.TYPE,
                    ContactsContract.CommonDataKinds.Nickname.TYPE_OTHER_NAME
                )
                .build()
        }

        data.distinctDisplayPhones().forEachIndexed { idx, phone ->
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                .withValue(
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    if (idx == 0) {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    } else {
                        ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                    }
                )
                .build()
        }

        val occ = data.fullOccupation()
        if (occ.isNotBlank()) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, occ)
                .withValue(
                    ContactsContract.CommonDataKinds.Organization.TYPE,
                    ContactsContract.CommonDataKinds.Organization.TYPE_WORK
                )
                .build()
        }

        val noteText = buildContactNote(data)
        if (noteText.isNotBlank()) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Note.NOTE, noteText)
                .build()
        }
        return ops
    }

    /**
     * Enriches an existing non-FOCUS writable contact (e.g. a phone number manually saved by user earlier)
     * with missing FOCUS metadata (other-language name, occupation, age/summary note) without overwriting user's photo/email.
     */
    private fun enrichNonFocusContact(context: Context, rawContactId: Long, data: ContactSyncData): Boolean {
        val existingMimes = hashSetOf<String>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.MIMETYPE),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                arrayOf(rawContactId.toString()),
                null
            )?.use { c ->
                val idx = c.getColumnIndex(ContactsContract.Data.MIMETYPE)
                if (idx >= 0) {
                    while (c.moveToNext()) {
                        c.getString(idx)?.let { existingMimes.add(it) }
                    }
                }
            }
        }
        val ops = ArrayList<ContentProviderOperation>()
        if (data.nameSecondary.isNotBlank() &&
            ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE !in existingMimes
        ) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Nickname.NAME, data.nameSecondary.trim())
                .withValue(
                    ContactsContract.CommonDataKinds.Nickname.TYPE,
                    ContactsContract.CommonDataKinds.Nickname.TYPE_OTHER_NAME
                )
                .build()
        }
        val occ = data.fullOccupation()
        if (occ.isNotBlank() &&
            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE !in existingMimes
        ) {
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, occ)
                .withValue(
                    ContactsContract.CommonDataKinds.Organization.TYPE,
                    ContactsContract.CommonDataKinds.Organization.TYPE_WORK
                )
                .build()
        }
        val noteText = buildContactNote(data)
        if (noteText.isNotBlank()) {
            ops += ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                )
                .build()
            ops += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Note.NOTE, noteText)
                .build()
        }
        if (ops.isEmpty()) return true
        return runCatching {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        }.getOrDefault(false)
    }

    suspend fun upsertProspectContact(
        context: Context,
        prospect: Prospect
    ): Boolean = upsertContactData(context, toSyncData(prospect))

    suspend fun upsertContactData(
        context: Context,
        data: ContactSyncData
    ): Boolean = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        clearProspectDeletedMarker(data.prospectId)
        if (!hasContactsPermission(appCtx)) return@withContext false
        if (data.namePrimary.isBlank() || data.distinctDisplayPhones().isEmpty()) return@withContext false

        syncMutex.withLock {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val sig = data.signature()
            val savedSig = if (data.prospectId.isNotBlank()) {
                prefs.getString("${KEY_SIG_PREFIX}${data.prospectId}", null)
            } else null

            val mappedRawId = if (data.prospectId.isNotBlank()) {
                prefs.getLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", -1L).takeIf { it > 0L }
            } else null

            val rawMeta = loadRawContactMetaMap(appCtx)
            fun isWritableValid(rawId: Long): Boolean {
                val meta = rawMeta[rawId]
                return if (meta != null) !meta.deleted && !isReadOnlyThirdPartyAccount(meta.accountType)
                else rawContactExists(appCtx, rawId)
            }

            if (mappedRawId != null && savedSig == sig && isWritableValid(mappedRawId)) {
                return@withLock true
            }

            val existingRawId = mappedRawId?.takeIf(::isWritableValid)
                ?: findWritableRawContactIdByPhones(appCtx, data.distinctNormalizedPhones(), rawMeta)

            return@withLock runCatching {
                if (existingRawId != null) {
                    val isFocusOwned = prefs.getBoolean("${KEY_OWNED_RAW_PREFIX}$existingRawId", false)
                    val updatedOk = if (isFocusOwned || mappedRawId == existingRawId) {
                        val ops = buildUpdateOperations(existingRawId, data)
                        runCatching {
                            appCtx.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                            true
                        }.getOrDefault(false)
                    } else {
                        enrichNonFocusContact(appCtx, existingRawId, data)
                    }
                    if (!updatedOk) {
                        // Fallback: insert a dedicated clean local contact if existing account rejected edits
                        insertNewContactAndRecord(appCtx, prefs, data, sig)
                    } else {
                        if (data.prospectId.isNotBlank()) {
                            prefs.edit()
                                .putLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", existingRawId)
                                .putString("${KEY_SIG_PREFIX}${data.prospectId}", sig)
                                .apply()
                        }
                        true
                    }
                } else {
                    insertNewContactAndRecord(appCtx, prefs, data, sig)
                }
            }.getOrDefault(false)
        }
    }

    private fun insertNewContactAndRecord(
        appCtx: Context,
        prefs: android.content.SharedPreferences,
        data: ContactSyncData,
        sig: String
    ): Boolean {
        val ops = buildInsertOperations(data)
        val results = appCtx.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val insertedRawId = results.firstOrNull()?.uri?.lastPathSegment?.toLongOrNull()
        val editor = prefs.edit()
        if (insertedRawId != null && insertedRawId > 0L) {
            editor.putBoolean("${KEY_OWNED_RAW_PREFIX}$insertedRawId", true)
            if (data.prospectId.isNotBlank()) {
                editor.putLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", insertedRawId)
                editor.putString("${KEY_SIG_PREFIX}${data.prospectId}", sig)
            }
        } else if (data.prospectId.isNotBlank()) {
            editor.putString("${KEY_SIG_PREFIX}${data.prospectId}", sig)
        }
        editor.apply()
        return true
    }

    suspend fun syncAllProspects(
        context: Context,
        prospects: List<Prospect>
    ): Int = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (!hasContactsPermission(appCtx) || prospects.isEmpty()) return@withContext 0
        var syncedCount = 0
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        syncMutex.withLock {
            val rawMeta = loadRawContactMetaMap(appCtx)
            // Build index ONLY of active writable contacts (excludes WhatsApp/Telegram/SIM/Deleted!)
            val phoneToRawId = loadWritableContactPhoneIndex(appCtx, rawMeta)
            fun isWritableValid(rawId: Long): Boolean {
                val meta = rawMeta[rawId]
                return if (meta != null) !meta.deleted && !isReadOnlyThirdPartyAccount(meta.accountType)
                else rawContactExists(appCtx, rawId)
            }

            for (prospect in prospects) {
                if (prospect.id.isNotBlank() && prospect.id in recentlyDeletedProspectIds) continue
                val data = toSyncData(prospect)
                if (data.namePrimary.isBlank() || data.distinctDisplayPhones().isEmpty()) continue
                val sig = data.signature()
                val savedSig = if (data.prospectId.isNotBlank()) {
                    prefs.getString("${KEY_SIG_PREFIX}${data.prospectId}", null)
                } else null
                val mappedRawId = if (data.prospectId.isNotBlank()) {
                    prefs.getLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", -1L).takeIf { it > 0L }
                } else null

                if (mappedRawId != null && savedSig == sig && isWritableValid(mappedRawId)) {
                    continue
                }

                val matchByPhone = data.distinctNormalizedPhones().firstNotNullOfOrNull { phoneToRawId[it] }
                val existingId = mappedRawId?.takeIf(::isWritableValid) ?: matchByPhone

                if (existingId != null) {
                    val isFocusOwned = prefs.getBoolean("${KEY_OWNED_RAW_PREFIX}$existingId", false)
                    val modifiedOk = if (isFocusOwned || mappedRawId == existingId) {
                        runCatching {
                            appCtx.contentResolver.applyBatch(
                                ContactsContract.AUTHORITY,
                                buildUpdateOperations(existingId, data)
                            )
                            true
                        }.getOrDefault(false)
                    } else if (savedSig != sig) {
                        enrichNonFocusContact(appCtx, existingId, data)
                    } else {
                        true
                    }

                    if (modifiedOk) {
                        if (data.prospectId.isNotBlank()) {
                            prefs.edit()
                                .putLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", existingId)
                                .putString("${KEY_SIG_PREFIX}${data.prospectId}", sig)
                                .apply()
                        }
                        if (savedSig != sig) syncedCount++
                    } else {
                        val fallbackInserted = runCatching {
                            insertNewContactAndRecord(appCtx, prefs, data, sig)
                        }.getOrDefault(false)
                        if (fallbackInserted) {
                            val newId = if (data.prospectId.isNotBlank()) {
                                prefs.getLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", -1L)
                            } else -1L
                            if (newId > 0L) {
                                data.distinctNormalizedPhones().forEach { norm -> phoneToRawId[norm] = newId }
                            }
                            syncedCount++
                        }
                    }
                } else {
                    val inserted = runCatching {
                        insertNewContactAndRecord(appCtx, prefs, data, sig)
                    }.getOrDefault(false)
                    if (inserted) {
                        val newId = if (data.prospectId.isNotBlank()) {
                            prefs.getLong("${KEY_RAW_ID_PREFIX}${data.prospectId}", -1L)
                        } else -1L
                        if (newId > 0L) {
                            data.distinctNormalizedPhones().forEach { norm -> phoneToRawId[norm] = newId }
                        }
                        syncedCount++
                    }
                }
            }
        }
        syncedCount
    }

    suspend fun deleteProspectContact(
        context: Context,
        prospect: Prospect
    ): Boolean = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        markProspectDeletedLocally(prospect.id)
        if (!hasContactsPermission(appCtx)) return@withContext false

        syncMutex.withLock {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val idsToDelete = linkedSetOf<Long>()
            if (prospect.id.isNotBlank()) {
                prefs.getLong("${KEY_RAW_ID_PREFIX}${prospect.id}", -1L)
                    .takeIf { it > 0L }
                    ?.let { idsToDelete.add(it) }
            }
            val rawMeta = loadRawContactMetaMap(appCtx)
            val norms = toSyncData(prospect).distinctNormalizedPhones()
            if (norms.isNotEmpty()) {
                idsToDelete.addAll(findAllDeletableRawContactIdsByPhones(appCtx, norms, rawMeta))
            }

            var deletedAny = false
            idsToDelete.forEach { rawId ->
                runCatching {
                    val rows = appCtx.contentResolver.delete(
                        ContactsContract.RawContacts.CONTENT_URI,
                        "${ContactsContract.RawContacts._ID} = ?",
                        arrayOf(rawId.toString())
                    )
                    if (rows > 0) deletedAny = true
                }
                prefs.edit().remove("${KEY_OWNED_RAW_PREFIX}$rawId").apply()
            }
            if (prospect.id.isNotBlank()) {
                prefs.edit()
                    .remove("${KEY_RAW_ID_PREFIX}${prospect.id}")
                    .remove("${KEY_SIG_PREFIX}${prospect.id}")
                    .apply()
            }
            deletedAny
        }
    }

    private fun loadRawContactMetaMap(context: Context): Map<Long, RawContactMeta> {
        val map = mutableMapOf<Long, RawContactMeta>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts._ID,
                    ContactsContract.RawContacts.DELETED,
                    ContactsContract.RawContacts.ACCOUNT_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                val delIdx = cursor.getColumnIndex(ContactsContract.RawContacts.DELETED)
                val accIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                if (idIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val deleted = if (delIdx >= 0) cursor.getInt(delIdx) != 0 else false
                        val accType = if (accIdx >= 0) cursor.getString(accIdx) else null
                        if (id > 0L) {
                            map[id] = RawContactMeta(id = id, deleted = deleted, accountType = accType)
                        }
                    }
                }
            }
        }
        return map
    }

    private fun rawContactExists(context: Context, rawContactId: Long): Boolean {
        return runCatching {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts._ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(rawContactId.toString()),
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    private fun findWritableRawContactIdByPhones(
        context: Context,
        normalizedPhones: List<String>,
        rawMeta: Map<Long, RawContactMeta>
    ): Long? = findAllDeletableRawContactIdsByPhones(context, normalizedPhones, rawMeta).firstOrNull()

    private fun findAllDeletableRawContactIdsByPhones(
        context: Context,
        normalizedPhones: List<String>,
        rawMeta: Map<Long, RawContactMeta>
    ): List<Long> {
        if (normalizedPhones.isEmpty()) return emptyList()
        val targetSet = normalizedPhones.toSet()
        val matched = linkedSetOf<Long>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val rawIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (rawIdx >= 0 && numIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val rawId = cursor.getLong(rawIdx)
                        val meta = rawMeta[rawId]
                        if (meta != null && (meta.deleted || isReadOnlyThirdPartyAccount(meta.accountType))) {
                            continue
                        }
                        val norm = BdPhoneUtils.normalize(cursor.getString(numIdx).orEmpty())
                        if (rawId > 0L && norm in targetSet) {
                            matched.add(rawId)
                        }
                    }
                }
            }
        }
        return matched.toList()
    }

    private fun loadWritableContactPhoneIndex(
        context: Context,
        rawMeta: Map<Long, RawContactMeta>
    ): MutableMap<String, Long> {
        val index = mutableMapOf<String, Long>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val rawIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (rawIdx >= 0 && numIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val rawId = cursor.getLong(rawIdx)
                        val meta = rawMeta[rawId]
                        if (meta != null && (meta.deleted || isReadOnlyThirdPartyAccount(meta.accountType))) {
                            continue
                        }
                        val norm = BdPhoneUtils.normalize(cursor.getString(numIdx).orEmpty())
                        if (rawId > 0L && norm.isNotBlank() && norm !in index) {
                            index[norm] = rawId
                        }
                    }
                }
            }
        }
        return index
    }
}
