package com.flixora.app.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import org.json.JSONObject

object DownloadManager {
    fun enqueue(context: Context, title: String, url: String, headers: Map<String, String> = emptyMap()): java.util.UUID {
        require(url.startsWith("https://") || url.startsWith("http://")) { "Invalid media URL" }
        val headersJson = JSONObject(headers).toString()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(
                DownloadWorker.KEY_URL to url,
                DownloadWorker.KEY_TITLE to title,
                DownloadWorker.KEY_HEADERS to headersJson
            ))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag("flixora-download")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "download-${request.id}", ExistingWorkPolicy.KEEP, request
        )
        return request.id
    }

    fun cancel(context: Context, workId: java.util.UUID) {
        WorkManager.getInstance(context).cancelWorkById(workId)
    }
}