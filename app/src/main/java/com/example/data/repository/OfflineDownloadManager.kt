package com.example.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class OfflineDownloadManager(context: Context) {

    private val downloadsDir: File = File(context.applicationContext.filesDir, "downloads").apply {
        if (!exists()) mkdirs()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun getTargetFile(malId: Int, episodeNumber: Int): File =
        File(downloadsDir, "anime_${malId}_ep${episodeNumber}.mp4")

    fun localFileExists(path: String): Boolean {
        if (path.isBlank() || path == "pending") return false
        val file = File(path)
        return file.exists() && file.length() > 0L
    }

    fun deleteFile(path: String): Boolean {
        if (path.isBlank()) return false
        val file = File(path)
        return if (file.exists()) file.delete() else false
    }

    fun totalUsedBytes(): Long {
        return downloadsDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    suspend fun downloadEpisode(
        url: String,
        malId: Int,
        episodeNumber: Int,
        onProgress: (percent: Int, bytesDownloaded: Long) -> Unit
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        val target = getTargetFile(malId, episodeNumber)
        val tempFile = File(downloadsDir, "anime_${malId}_ep${episodeNumber}.part")
        try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP ${response.code})")
                    )
                }
                val body = response.body
                    ?: return@withContext Result.failure(IllegalStateException("Empty stream response"))
                val totalLength = body.contentLength()
                var downloaded = 0L
                var lastReported = -1
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalLength > 0) {
                                ((downloaded * 100L) / totalLength).toInt().coerceIn(0, 99)
                            } else {
                                (downloaded / (256 * 1024)).toInt().coerceIn(1, 95)
                            }
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct, downloaded)
                            }
                        }
                        output.flush()
                    }
                }
                if (target.exists()) target.delete()
                if (!tempFile.renameTo(target)) {
                    tempFile.copyTo(target, overwrite = true)
                    tempFile.delete()
                }
                onProgress(100, target.length())
                Result.success(target.absolutePath to target.length())
            }
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }
}
