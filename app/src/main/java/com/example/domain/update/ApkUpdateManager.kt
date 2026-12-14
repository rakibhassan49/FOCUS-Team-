package com.example.domain.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.model.AppSettings
import com.example.data.model.NotificationItem
import com.example.domain.time.BangladeshTime
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Date
import java.util.concurrent.TimeUnit

sealed class ApkDownloadState {
    data object Idle : ApkDownloadState()
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val percent: Int
    ) : ApkDownloadState()
    data class AwaitingInstallPermission(
        val apkFilePath: String,
        val versionLabel: String
    ) : ApkDownloadState()
    data class Installing(val statusMessage: String) : ApkDownloadState()
    data class Failed(val message: String) : ApkDownloadState()
}

data class MandatoryUpdateEvaluation(
    val isUpdatePending: Boolean,
    val isMandatory: Boolean,
    val isHardLocked: Boolean,
    val remainingDays: Int,
    val announcedAtMs: Long
)

object ApkUpdateManager {
    const val SEVEN_DAYS_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
    private val MANDATORY_REMINDER_MINUTES_BDT = listOf(570, 870, 1230) // 9:30 AM, 2:30 PM, 8:30 PM BDT

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val _downloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val downloadState: StateFlow<ApkDownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var pendingApkFilePath: String? = null

    @Volatile
    private var pendingVersionLabel: String = ""

    @Volatile
    private var pendingReleaseNonce: Long = 0L

    fun evaluateMandatoryUpdate(
        settings: AppSettings,
        currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
        completedReleaseNonce: Long = 0L,
        firstObservedPendingMs: Long = 0L,
        nowMs: Long = BangladeshTime.nowEpochMs()
    ): MandatoryUpdateEvaluation {
        val versionBehind = settings.latestVersionCode > currentVersionCode
        val nonceBehind = settings.updateReleaseNonce > 0L &&
            settings.latestVersionCode >= currentVersionCode &&
            settings.updateReleaseNonce > completedReleaseNonce &&
            settings.updateUrl.isNotBlank()
        val isPending = (versionBehind || nonceBehind) && settings.resolvedUpdateUrl().isNotBlank()

        val anchorMs = when {
            settings.updateAnnouncedAtMs > 0L -> settings.updateAnnouncedAtMs
            firstObservedPendingMs > 0L -> firstObservedPendingMs
            else -> 0L
        }
        val elapsedMs = if (anchorMs > 0L) (nowMs - anchorMs).coerceAtLeast(0L) else 0L
        val hardLocked = isPending && settings.mandatoryUpdate && anchorMs > 0L && elapsedMs >= SEVEN_DAYS_MILLIS
        val remainingDays = if (!isPending || !settings.mandatoryUpdate || anchorMs <= 0L) {
            7
        } else {
            (((SEVEN_DAYS_MILLIS - elapsedMs).coerceAtLeast(0L) + 86_399_999L) / 86_400_000L).toInt()
        }
        return MandatoryUpdateEvaluation(
            isUpdatePending = isPending,
            isMandatory = settings.mandatoryUpdate,
            isHardLocked = hardLocked,
            remainingDays = remainingDays,
            announcedAtMs = anchorMs
        )
    }

    fun resetState() {
        pendingApkFilePath = null
        pendingVersionLabel = ""
        _downloadState.value = ApkDownloadState.Idle
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        downloadUrl: String,
        versionLabel: String,
        releaseNonce: Long = 0L
    ) {
        val appCtx = context.applicationContext
        val cleanUrl = downloadUrl.trim().ifBlank { AppSettings.DEFAULT_APP_UPDATE_URL }
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            _downloadState.value = ApkDownloadState.Failed("সঠিক APK ডাউনলোড লিংক পাওয়া যায়নি।")
            return
        }
        pendingVersionLabel = versionLabel
        pendingReleaseNonce = releaseNonce
        _downloadState.value = ApkDownloadState.Downloading(0L, -1L, 0)

        withContext(Dispatchers.IO) {
            try {
                val updatesDir = File(appCtx.cacheDir, "updates").apply { mkdirs() }
                val targetFile = File(updatesDir, "FOCUS_update.apk")
                val tempFile = File(updatesDir, "FOCUS_update.apk.part")
                if (tempFile.exists()) tempFile.delete()

                val request = Request.Builder()
                    .url(cleanUrl)
                    .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                    .header("User-Agent", "FOCUS-Android-Updater/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _downloadState.value = ApkDownloadState.Failed(
                            "ডাউনলোড ব্যর্থ হয়েছে (কোড: ${BangladeshTime.toBengaliDigits(response.code.toString())})।"
                        )
                        return@withContext
                    }
                    val body = response.body ?: run {
                        _downloadState.value = ApkDownloadState.Failed("সার্ভার থেকে ফাইল পাওয়া যায়নি।")
                        return@withContext
                    }
                    val totalBytes = body.contentLength()
                    var downloaded = 0L
                    var lastPercent = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val pct = if (totalBytes > 0L) {
                                    ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    -1
                                }
                                if (pct != lastPercent || pct < 0) {
                                    lastPercent = pct
                                    _downloadState.value = ApkDownloadState.Downloading(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        percent = pct.coerceAtLeast(0)
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!isValidApkArchive(tempFile)) {
                        tempFile.delete()
                        _downloadState.value = ApkDownloadState.Failed(
                            "ডাউনলোডকৃত ফাইলটি বৈধ APK নয়। সরাসরি APK রিলিজ লিংক যাচাই করুন।"
                        )
                        return@withContext
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                }

                withContext(Dispatchers.Main) {
                    launchPackageInstaller(appCtx, targetFile, versionLabel, releaseNonce)
                }
            } catch (e: Exception) {
                _downloadState.value = ApkDownloadState.Failed(
                    e.message?.take(180) ?: "ডাউনলোডের সময় ত্রুটি হয়েছে। ইন্টারনেট সংযোগ পরীক্ষা করুন।"
                )
            }
        }
    }

    fun resumePendingInstallIfPermitted(context: Context) {
        val path = pendingApkFilePath ?: return
        val file = File(path)
        if (!file.exists()) {
            pendingApkFilePath = null
            _downloadState.value = ApkDownloadState.Idle
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return
        }
        launchPackageInstaller(context.applicationContext, file, pendingVersionLabel, pendingReleaseNonce)
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    private fun launchPackageInstaller(
        context: Context,
        apkFile: File,
        versionLabel: String,
        releaseNonce: Long
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            pendingApkFilePath = apkFile.absolutePath
            pendingVersionLabel = versionLabel
            _downloadState.value = ApkDownloadState.AwaitingInstallPermission(
                apkFilePath = apkFile.absolutePath,
                versionLabel = versionLabel
            )
            return
        }

        _downloadState.value = ApkDownloadState.Installing("ইনস্টল শুরু হচ্ছে...")
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            if (releaseNonce > 0L) {
                AppUpdateStateStore.markCompletedNonce(context, releaseNonce)
            }
            pendingApkFilePath = null
            _downloadState.value = ApkDownloadState.Installing(
                "অ্যান্ড্রয়েড ইনস্টলার খোলা হয়েছে — অনুগ্রহ করে Install বাটনে ট্যাপ করে আপডেট সম্পন্ন করুন।"
            )
        } catch (e: Exception) {
            _downloadState.value = ApkDownloadState.Failed(
                e.message ?: "ইনস্টলার চালু করা যায়নি।"
            )
        }
    }

    private fun isValidApkArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 10_240L) return false
        return runCatching {
            file.inputStream().use { ins ->
                val header = ByteArray(2)
                ins.read(header) == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
            }
        }.getOrDefault(false)
    }

    /**
     * Evaluates whether a newly published app update or 3x/day mandatory reminder notification
     * should be generated right now (both foreground & background/app-closed).
     */
    fun buildDueUpdateNotifications(
        settings: AppSettings,
        currentVersionCode: Long,
        completedNonce: Long,
        lastNotifiedNonce: Long,
        firedMandatorySlotsToday: Set<String>,
        todayIso: String,
        nowMinuteBdt: Int,
        nowMs: Long
    ): Pair<List<NotificationItem>, UpdateNotifDecisionMeta> {
        val eval = evaluateMandatoryUpdate(
            settings = settings,
            currentVersionCode = currentVersionCode,
            completedReleaseNonce = completedNonce,
            nowMs = nowMs
        )
        if (!eval.isUpdatePending) {
            return emptyList<NotificationItem>() to UpdateNotifDecisionMeta(lastNotifiedNonce, emptySet())
        }

        val generated = mutableListOf<NotificationItem>()
        var updatedNotifiedNonce = lastNotifiedNonce
        val newSlots = firedMandatorySlotsToday.toMutableSet()
        val releaseNotesText = settings.releaseNotes.trim()
        val verText = settings.latestVersionName.ifBlank {
            BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
        }

        if (settings.updateReleaseNonce > lastNotifiedNonce && settings.updateReleaseNonce > 0L) {
            val bodyText = buildString {
                append("নতুন ভার্সন: $verText")
                if (releaseNotesText.isNotBlank()) {
                    append("\nনতুন যা এসেছে: $releaseNotesText")
                }
                if (settings.mandatoryUpdate) {
                    append("\n৭ দিনের মধ্যে আপডেট করা বাধ্যতামূলক।")
                }
            }
            generated += NotificationItem(
                id = "upd_release_${settings.updateReleaseNonce}",
                senderUid = "focus_system",
                senderName = "FOCUS আপডেট",
                type = "APP_UPDATE",
                title = "অ্যাপস এর নতুন আপডেট এসেছে। শীঘ্রই আপডেট করুন।",
                body = bodyText,
                targetRoute = "app_update",
                targetId = settings.updateReleaseNonce.toString(),
                isRead = false,
                createdAt = Timestamp(Date(nowMs))
            )
            updatedNotifiedNonce = settings.updateReleaseNonce
        }

        if (settings.mandatoryUpdate) {
            // Up to 3 times per day in BDT (9:30 AM, 2:30 PM, 8:30 PM)
            val currentSlotIdx = MANDATORY_REMINDER_MINUTES_BDT.indexOfLast { nowMinuteBdt >= it }
            if (currentSlotIdx >= 0) {
                val slotKey = "${todayIso}_slot_$currentSlotIdx"
                if (slotKey !in firedMandatorySlotsToday) {
                    val daysBn = BangladeshTime.toBengaliDigits(eval.remainingDays.coerceAtLeast(0).toString())
                    val bodyText = buildString {
                        if (eval.isHardLocked) {
                            append("৭ দিনের সময়সীমা শেষ হয়েছে! অ্যাপ চালু রাখতে এখনই ভার্সন $verText আপডেট করুন।")
                        } else {
                            append("বাধ্যতামূলক আপডেট ($verText) বাকি আছে $daysBn দিন।")
                        }
                        if (releaseNotesText.isNotBlank()) {
                            append("\nনতুন আপডেটে যা আছে: $releaseNotesText")
                        }
                    }
                    generated += NotificationItem(
                        id = "upd_mandatory_${todayIso}_$currentSlotIdx",
                        senderUid = "focus_system",
                        senderName = "FOCUS জরুরি আপডেট",
                        type = "APP_UPDATE_MANDATORY",
                        title = "অ্যাপস এর নতুন আপডেট এসেছে। শীঘ্রই আপডেট করুন।",
                        body = bodyText,
                        targetRoute = "app_update",
                        targetId = settings.updateReleaseNonce.toString(),
                        isRead = false,
                        createdAt = Timestamp(Date(nowMs))
                    )
                    newSlots += slotKey
                }
            }
        }
        return generated to UpdateNotifDecisionMeta(updatedNotifiedNonce, newSlots)
    }
}

data class UpdateNotifDecisionMeta(
    val lastNotifiedNonce: Long,
    val firedSlotsToday: Set<String>
)

object AppUpdateStateStore {
    private const val PREFS_NAME = "focus_app_update_state_v1"
    private const val KEY_LATEST_VER_CODE = "latest_ver_code"
    private const val KEY_LATEST_VER_NAME = "latest_ver_name"
    private const val KEY_UPDATE_URL = "update_url"
    private const val KEY_RELEASE_NOTES = "release_notes"
    private const val KEY_MANDATORY = "mandatory_update"
    private const val KEY_ANNOUNCED_AT_MS = "announced_at_ms"
    private const val KEY_RELEASE_NONCE = "release_nonce"
    private const val KEY_COMPLETED_NONCE = "completed_nonce"
    private const val KEY_LAST_NOTIFIED_NONCE = "last_notified_nonce"
    private const val KEY_FIRST_OBSERVED_PENDING_MS = "first_observed_pending_ms"
    private const val KEY_SLOTS_DATE = "slots_date"
    private const val KEY_SLOTS_CSV = "slots_csv"

    @Synchronized
    fun saveRemoteSettings(context: Context, settings: AppSettings) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingFirstObserved = prefs.getLong(KEY_FIRST_OBSERVED_PENDING_MS, 0L)
        val isPending = settings.latestVersionCode > BuildConfig.VERSION_CODE ||
            (settings.updateReleaseNonce > 0L && settings.updateReleaseNonce > prefs.getLong(KEY_COMPLETED_NONCE, 0L))
        val firstObserved = when {
            !isPending -> 0L
            settings.updateAnnouncedAtMs > 0L -> settings.updateAnnouncedAtMs
            existingFirstObserved > 0L -> existingFirstObserved
            else -> BangladeshTime.nowEpochMs()
        }
        prefs.edit()
            .putLong(KEY_LATEST_VER_CODE, settings.latestVersionCode)
            .putString(KEY_LATEST_VER_NAME, settings.latestVersionName)
            .putString(KEY_UPDATE_URL, settings.resolvedUpdateUrl())
            .putString(KEY_RELEASE_NOTES, settings.releaseNotes)
            .putBoolean(KEY_MANDATORY, settings.mandatoryUpdate)
            .putLong(KEY_ANNOUNCED_AT_MS, settings.updateAnnouncedAtMs)
            .putLong(KEY_RELEASE_NONCE, settings.updateReleaseNonce)
            .putLong(KEY_FIRST_OBSERVED_PENDING_MS, firstObserved)
            .apply()
    }

    @Synchronized
    fun loadCachedSettings(context: Context): AppSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppSettings(
            latestVersionCode = prefs.getLong(KEY_LATEST_VER_CODE, 1L),
            latestVersionName = prefs.getString(KEY_LATEST_VER_NAME, "1.0").orEmpty(),
            updateUrl = prefs.getString(KEY_UPDATE_URL, AppSettings.DEFAULT_APP_UPDATE_URL).orEmpty()
                .ifBlank { AppSettings.DEFAULT_APP_UPDATE_URL },
            releaseNotes = prefs.getString(KEY_RELEASE_NOTES, "").orEmpty(),
            mandatoryUpdate = prefs.getBoolean(KEY_MANDATORY, false),
            updateAnnouncedAtMs = prefs.getLong(KEY_ANNOUNCED_AT_MS, 0L),
            updateReleaseNonce = prefs.getLong(KEY_RELEASE_NONCE, 0L)
        )
    }

    @Synchronized
    fun getCompletedNonce(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_COMPLETED_NONCE, 0L)

    @Synchronized
    fun markCompletedNonce(context: Context, nonce: Long) {
        if (nonce <= 0L) return
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_COMPLETED_NONCE, nonce)
            .apply()
    }

    @Synchronized
    fun getFirstObservedPendingMs(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_FIRST_OBSERVED_PENDING_MS, 0L)

    @Synchronized
    fun consumeDueNotifications(
        context: Context,
        settings: AppSettings = loadCachedSettings(context),
        nowMs: Long = BangladeshTime.nowEpochMs()
    ): List<NotificationItem> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayIso = BangladeshTime.epochToZoned(nowMs).toLocalDate().toString()
        val nowZoned = BangladeshTime.epochToZoned(nowMs)
        val nowMinute = nowZoned.hour * 60 + nowZoned.minute

        val savedDate = prefs.getString(KEY_SLOTS_DATE, "").orEmpty()
        val existingSlots = if (savedDate == todayIso) {
            prefs.getString(KEY_SLOTS_CSV, "").orEmpty().split(",").filter { it.isNotBlank() }.toSet()
        } else {
            emptySet()
        }
        val completedNonce = prefs.getLong(KEY_COMPLETED_NONCE, 0L)
        val lastNotifiedNonce = prefs.getLong(KEY_LAST_NOTIFIED_NONCE, 0L)

        val (notifs, meta) = ApkUpdateManager.buildDueUpdateNotifications(
            settings = settings,
            currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
            completedNonce = completedNonce,
            lastNotifiedNonce = lastNotifiedNonce,
            firedMandatorySlotsToday = existingSlots,
            todayIso = todayIso,
            nowMinuteBdt = nowMinute,
            nowMs = nowMs
        )
        if (meta.lastNotifiedNonce != lastNotifiedNonce || meta.firedSlotsToday != existingSlots || savedDate != todayIso) {
            prefs.edit()
                .putLong(KEY_LAST_NOTIFIED_NONCE, meta.lastNotifiedNonce)
                .putString(KEY_SLOTS_DATE, todayIso)
                .putString(KEY_SLOTS_CSV, meta.firedSlotsToday.joinToString(","))
                .apply()
        }
        return notifs
    }
}
