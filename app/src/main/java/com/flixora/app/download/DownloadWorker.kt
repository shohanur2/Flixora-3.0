package com.flixora.app.download

import android.content.Context
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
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
        val headers = runCatching {
            val json = JSONObject(headersJson)
            buildMap { val keys = json.keys(); while (keys.hasNext()) { val key = keys.next(); put(key, json.getString(key)) } }
        }.getOrDefault(emptyMap())

        val safeName = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "video" }
        val directory = applicationContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: return@withContext Result.failure(workDataOf(KEY_ERROR to "Storage unavailable"))
        if (!directory.exists()) directory.mkdirs()
        val target = File(directory, "$safeName-${id}.media")
        val partial = File(directory, "$safeName-${id}.part")
        try {
            val request = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
            val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS).callTimeout(0, TimeUnit.MILLISECONDS).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.retry()
                val body = response.body ?: return@withContext Result.retry()
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(partial).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                        while (true) {
                            if (isStopped) return@withContext Result.failure()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (total > 0) setProgress(workDataOf(KEY_DOWNLOADED to downloaded, KEY_TOTAL to total))
                        }
                    }
                }
                if (partial.length() == 0L) return@withContext Result.retry()
                if (!partial.renameTo(target)) return@withContext Result.failure(workDataOf(KEY_ERROR to "Could not save file"))
                Result.success(workDataOf(KEY_FILE_PATH to target.absolutePath, KEY_DOWNLOADED to downloaded))
            }
        } catch (e: Exception) {
            partial.delete()
            if (runAttemptCount < 3) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Download failed")))
        }
    }

    companion object {
        const val KEY_URL = "source_url"
        const val KEY_TITLE = "title"
        const val KEY_HEADERS = "headers_json"
        const val KEY_DOWNLOADED = "downloaded_bytes"
        const val KEY_TOTAL = "total_bytes"
        const val KEY_FILE_PATH = "file_path"
        const val KEY_ERROR = "error"
    }
}