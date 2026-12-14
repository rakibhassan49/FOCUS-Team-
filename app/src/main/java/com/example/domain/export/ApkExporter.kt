package com.example.domain.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ApkExporter {

    private const val EXPORT_FILENAME = "FOCUS.apk"

    /**
     * Copies the installed signed APK to the device's Downloads folder (or external files on older APIs)
     * so the user can easily locate, keep offline backup, or install/share it.
     */
    suspend fun saveApkToDownloads(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceApk = File(context.applicationInfo.sourceDir)
            require(sourceApk.exists()) { "APK ফাইল পাওয়া যায়নি" }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, EXPORT_FILENAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FOCUS")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("ডাউনলোড ফোল্ডারে ফাইল তৈরি করা যায়নি")
                resolver.openOutputStream(uri)?.use { out ->
                    sourceApk.inputStream().use { input -> input.copyTo(out) }
                } ?: error("ফাইল লেখা সম্ভব হয়নি")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Downloads/FOCUS/$EXPORT_FILENAME ফোল্ডারে সংরক্ষিত হয়েছে"
            } else {
                val destDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "FOCUS")
                if (!destDir.exists()) destDir.mkdirs()
                val destFile = File(destDir, EXPORT_FILENAME)
                sourceApk.copyTo(destFile, overwrite = true)
                "${destFile.absolutePath}-এ সংরক্ষিত হয়েছে"
            }
        }
    }

    /**
     * Prepares the signed APK in FileProvider cache and opens Android's share sheet
     * so the user can share/download FOCUS.apk directly.
     */
    fun shareApk(context: Context): Result<Unit> {
        return runCatching {
            val sourceApk = File(context.applicationInfo.sourceDir)
            require(sourceApk.exists()) { "APK ফাইল পাওয়া যায়নি" }

            val exportDir = File(context.cacheDir, "exports")
            if (!exportDir.exists()) exportDir.mkdirs()
            val exportFile = File(exportDir, EXPORT_FILENAME)
            sourceApk.copyTo(exportFile, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "FOCUS Android App (APK)")
                putExtra(Intent.EXTRA_TEXT, "FOCUS অ্যাপটি ইনস্টল করতে সংযুক্ত APK ফাইলটি ডাউনলোড করুন।")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "FOCUS APK শেয়ার / ডাউনলোড করুন").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
