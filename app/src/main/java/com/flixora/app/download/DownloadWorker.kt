package com.flixora.app.download

import android.content.Context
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
import java.util.concurrent.TimeUnit

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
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
        val extension = if (url.substringBefore('?').endsWith(".mp4", true)) "mp4" else "media"
        val target = File(directory, "$safeName-\${id}.$extension")
        val partial = File(directory, "$safeName-\${id}.part")
        val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS).callTimeout(0, TimeUnit.MILLISECONDS).build()
        try {
            store.updateDownload(workId, "downloading", 0)
            val offset = if (partial.exists()) partial.length() else 0L
            val request = Request.Builder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
                if (offset > 0) header("Range", "bytes=$offset-")
            }.build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    store.updateDownload(workId, "failed", 0)
                    return@withContext Result.retry()
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("mpegurl", true) || url.contains(".m3u8", true)) {
                    store.updateDownload(workId, "unsupported", 0)
                    return@withContext Result.failure(workDataOf(KEY_ERROR to "HLS offline download is not enabled for this source"))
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
                    store.updateDownload(workId, "failed", 0)
                    return@withContext Result.retry()
                }
                if (!partial.renameTo(target)) {
                    store.updateDownload(workId, "failed", 0)
                    return@withContext Result.failure(workDataOf(KEY_ERROR to "Could not save file"))
                }
                store.updateDownload(workId, "completed", 100, target.absolutePath)
                Result.success(workDataOf(KEY_FILE_PATH to target.absolutePath, KEY_DOWNLOADED to downloaded, KEY_PROGRESS to 100))
            }
        } catch (e: Exception) {
            store.updateDownload(workId, "retrying", 0)
            if (runAttemptCount < 3) Result.retry()
            else {
                store.updateDownload(workId, "failed", 0)
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Download failed")))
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
    }
}
