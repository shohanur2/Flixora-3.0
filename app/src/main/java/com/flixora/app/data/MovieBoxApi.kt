package com.flixora.app.data

import android.content.Context
import org.json.JSONObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Player request-header adapter only.
 * Catalogue, details, seasons and stream resolution use the anonymous
 * Build 836 SparkBoxCore JNI client; no visitor-login/account session exists.
 */
class MovieBoxApi(context: Context) {
    private val userAgent = "FLIXORA/3.0 Android"

    fun mediaHeaders(url: String, stream: JSONObject? = null): Map<String, String> {
        url.toHttpUrl()
        val sourceHeaders = stream?.optJSONObject("headers") ?: JSONObject()
        var hasUserAgent = false
        return buildMap {
            val keys = sourceHeaders.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = sourceHeaders.optString(key)
                if (key.equals("User-Agent", true)) hasUserAgent = true
                if (key.isNotBlank() && value.isNotBlank()) put(key, value)
            }
            if (!hasUserAgent) put("User-Agent", userAgent)
        }
    }
}
