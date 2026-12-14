package com.example.domain.school

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface ManualPdfAvailability {
    data object Checking : ManualPdfAvailability
    data class Ready(val file: File) : ManualPdfAvailability
    data object NeedsDownload : ManualPdfAvailability
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : ManualPdfAvailability
    data class Error(val messageBn: String) : ManualPdfAvailability
}

object BimaManualPdfManager {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun targetFile(context: Context, volume: BimaManualVolume): File {
        val fileName = volume.pdfAssetName ?: "bima_manual_${volume.id}.pdf"
        return File(context.filesDir, fileName)
    }

    fun hasValidPdfHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 1_000_000L) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(5)
                val read = input.read(header)
                read == 5 && String(header, Charsets.US_ASCII) == "%PDF-"
            }
        }.getOrDefault(false)
    }

    fun isVolumeCachedOffline(context: Context, volume: BimaManualVolume): Boolean {
        val file = targetFile(context, volume)
        if (hasValidPdfHeader(file)) return true
        return false
    }

    fun deleteCachedPdf(context: Context, volume: BimaManualVolume): Boolean {
        if (volume.pdfAssetName != null) return false
        val file = targetFile(context, volume)
        val tmp = File(context.filesDir, "${file.name}.part")
        if (tmp.exists()) tmp.delete()
        return if (file.exists()) file.delete() else false
    }

    suspend fun resolveLocalPdf(context: Context, volume: BimaManualVolume): File? = withContext(Dispatchers.IO) {
        val outFile = targetFile(context, volume)
        val bundledAsset = volume.pdfAssetName
        if (bundledAsset != null) {
            val expectedLen = runCatching {
                context.assets.openFd(bundledAsset).use { it.length }
            }.getOrDefault(-1L)
            if (hasValidPdfHeader(outFile) && (expectedLen <= 0L || outFile.length() == expectedLen)) {
                return@withContext outFile
            }
            val tmpFile = File(context.filesDir, "${outFile.name}.part")
            val copied = runCatching {
                if (tmpFile.exists()) tmpFile.delete()
                context.assets.open(bundledAsset).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                if (hasValidPdfHeader(tmpFile)) {
                    if (outFile.exists()) outFile.delete()
                    tmpFile.renameTo(outFile)
                } else {
                    tmpFile.delete()
                    false
                }
            }.getOrDefault(false)
            return@withContext if (copied && hasValidPdfHeader(outFile)) outFile else null
        }

        if (hasValidPdfHeader(outFile)) outFile else null
    }

    suspend fun downloadVolumePdf(
        context: Context,
        volume: BimaManualVolume,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(volume.pdfDownloadUrl.isNotBlank()) { "ডাউনলোড লিংক পাওয়া যায়নি।" }
            val destFile = targetFile(context, volume)
            if (hasValidPdfHeader(destFile)) {
                return@runCatching destFile
            }
            val tmpFile = File(context.filesDir, "${destFile.name}.part")
            if (tmpFile.exists()) tmpFile.delete()

            val request = Request.Builder()
                .url(volume.pdfDownloadUrl)
                .header("User-Agent", "FOCUS-Android-Reader/1.0")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("সার্ভার ত্রুটি (${response.code})")
                }
                val body = response.body ?: throw IllegalStateException("ফাইল খালি পাওয়া গেছে")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastReported = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (downloaded - lastReported >= 256 * 1024L || (totalBytes > 0L && downloaded == totalBytes)) {
                                lastReported = downloaded
                                onProgress(downloaded, totalBytes)
                            }
                        }
                    }
                }
                if (totalBytes > 0L && downloaded < totalBytes) {
                    tmpFile.delete()
                    throw IllegalStateException("ডাউনলোড সম্পূর্ণ হয়নি")
                }
                if (!hasValidPdfHeader(tmpFile)) {
                    tmpFile.delete()
                    throw IllegalStateException("বৈধ PDF ফাইল পাওয়া যায়নি")
                }
                if (destFile.exists()) destFile.delete()
                if (!tmpFile.renameTo(destFile)) {
                    throw IllegalStateException("ডিভাইসে ফাইল সংরক্ষণ করা যায়নি")
                }
                destFile
            }
        }
    }
}
