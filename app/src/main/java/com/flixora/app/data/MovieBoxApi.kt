package com.flixora.app.data

import android.content.Context
import org.json.JSONObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Player request-header adapter only.
 * All catalogue, detail, season and stream resolution now runs through
 * the anonymous Build 836 SparkBoxCore JNI client. No visitor-login call
 * or account session is used by this app.
 */
class MovieBoxApi(context: Context) {
    private val userAgent = "FLIXORA/3.0 Android"

    fun mediaHeaders(url: String, stream: JSONObject? = null): Map<String, String> {
        // Validate the media URL before forwarding source-provided headers.
        url.toHttpUrl()
        val sourceHeaders = stream?.optJSONObject("headers") ?: JSONObject()
        return buildMap {
            val keys = sourceHeaders.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = sourceHeaders.optString(key)
                if (key.isNotBlank() && value.isNotBlank()) put(key, value)
            }
            if (keys.none()) put("User-Agent", userAgent)
            if (keys.asSequence().none { it.equals("User-Agent", true) }) put("User-Agent", userAgent)
        }
    }
}
