package com.flixora.app.download

import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.flixora.app.data.FlixoraStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.Proxy
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class DownloadWorker(context: android.content.Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: "video"
        val headersJson = inputData.getString(KEY_HEADERS).orEmpty()
        val store = FlixoraStore(applicationContext)
        val workId = id.toString()
        val headers = runCatching {
            val json = JSONObject(headersJson)
            buildMap { val keys = json.keys(); while (keys.hasNext()) { val key = keys.next(); put(key, json.getString(key)) } }
        }.getOrDefault(emptyMap())
        val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "video" }
        val directory = applicationContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: return@withContext Result.failure(workDataOf(KEY_ERROR to "Storage unavailable"))
        if (!directory.exists()) directory.mkdirs()
        val stableKey = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }
        val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS).callTimeout(0, TimeUnit.MILLISECONDS).build()

        suspend fun saveHls(playlistUrl: String): Result {
            val hlsDirectory = File(directory, "$safeName-$stableKey.hls")
            val hls = HlsOfflineDownloader.download(
                client, playlistUrl, headers, hlsDirectory, { isStopped }
            ) { percent, bytes, segmentCount ->
                setProgress(workDataOf(KEY_DOWNLOADED to bytes, KEY_TOTAL to segmentCount, KEY_PROGRESS to percent))
                store.updateDownload(workId, "downloading", percent)
            }
            store.updateDownload(workId, "completed", 100, hls.playlist.absolutePath)
            return Result.success(workDataOf(
                KEY_FILE_PATH to hls.playlist.absolutePath,
                KEY_DOWNLOADED to hls.bytes,
                KEY_PROGRESS to 100,
                KEY_FORMAT to "hls"
            ))
        }

        try {
            store.updateDownload(workId, "downloading", 0)
            if (url.substringBefore('?').endsWith(".m3u8", true) || url.contains(".m3u8?", true)) {
                return@withContext saveHls(url)
            }

            val extensionHint = url.substringBefore('?').substringAfterLast('.', "").lowercase()
            val targetExtension = if (extensionHint == "mp4") "mp4" else "media"
            val target = File(directory, "$safeName-$stableKey.$targetExtension")
            if (target.exists() && target.length() > 0) {
                store.updateDownload(workId, "completed", 100, target.absolutePath)
                return@withContext Result.success(workDataOf(KEY_FILE_PATH to target.absolutePath, KEY_DOWNLOADED to target.length(), KEY_PROGRESS to 100))
            }
            val partial = File(directory, "$safeName-$stableKey.part")
            val offset = if (partial.exists()) partial.length() else 0L
            val request = Request.Builder().url(url).apply {
                headers.forEach { (key, value) -> header(key, value) }
                if (offset > 0) header("Range", "bytes=$offset-")
            }.build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val message = "HTTP ${response.code}"
                    if (runAttemptCount < 3) {
                        store.updateDownload(workId, "retrying", 0, error = message)
                        return@withContext Result.retry()
                    }
                    store.updateDownload(workId, "failed", 0, error = message)
                    return@withContext Result.failure(workDataOf(KEY_ERROR to message))
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("mpegurl", true)) {
                    val redirectedUrl = response.request.url.toString()
                    response.close()
                    return@withContext saveHls(redirectedUrl)
                }
                val append = offset > 0 && response.code == 206
                val body = response.body ?: return@withContext Result.retry()
                val total = body.contentLength().let { if (it > 0) it + if (append) offset else 0 else -1L }
                var downloaded = if (append) offset else 0L
                body.byteStream().use { input ->
                    FileOutputStream(partial, append).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                        var lastReport = 0L
                        while (true) {
                            if (isStopped) {
                                store.updateDownload(workId, "paused", if (total > 0) (downloaded * 100 / total).toInt() else 0)
                                return@withContext Result.failure()
                            }
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (downloaded - lastReport >= 1024 * 1024) {
                                val percent = if (total > 0) (downloaded * 100 / total).toInt().coerceIn(0, 99) else 0
                                setProgress(workDataOf(KEY_DOWNLOADED to downloaded, KEY_TOTAL to total, KEY_PROGRESS to percent))
                                store.updateDownload(workId, "downloading", percent)
                                lastReport = downloaded
                            }
                        }
                    }
                }
                if (partial.length() == 0L) {
                    store.updateDownload(workId, "failed", 0, error = "Empty media response")
                    return@withContext Result.retry()
                }
                if (!partial.renameTo(target)) {
                    store.updateDownload(workId, "failed", 0, error = "Could not save file")
                    return@withContext Result.failure()
                }
                store.updateDownload(workId, "completed", 100, target.absolutePath)
                Result.success(workDataOf(KEY_FILE_PATH to target.absolutePath, KEY_DOWNLOADED to downloaded, KEY_PROGRESS to 100))
            }
        } catch (e: InterruptedException) {
            store.updateDownload(workId, "paused", 0, error = "Download paused")
            Result.failure()
        } catch (e: Exception) {
            if (isStopped) {
                store.updateDownload(workId, "paused", 0, error = "Download paused")
                Result.failure()
            } else if (e is IllegalStateException || e is IllegalArgumentException) {
                store.updateDownload(workId, "failed", 0, error = e.message ?: "Unsupported media format")
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Unsupported media format")))
            } else {
                store.updateDownload(workId, "retrying", 0, error = e.message)
                if (runAttemptCount < 3) Result.retry()
                else {
                    store.updateDownload(workId, "failed", 0, error = e.message ?: "Download failed")
                    Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Download failed")))
                }
            }
        }
    }

    companion object {
        const val KEY_URL = "source_url"
        const val KEY_TITLE = "title"
        const val KEY_HEADERS = "headers_json"
        const val KEY_DOWNLOADED = "downloaded_bytes"
        const val KEY_TOTAL = "total_bytes"
        const val KEY_PROGRESS = "progress"
        const val KEY_FILE_PATH = "file_path"
        const val KEY_ERROR = "error"
        const val KEY_FORMAT = "format"
    }
}
