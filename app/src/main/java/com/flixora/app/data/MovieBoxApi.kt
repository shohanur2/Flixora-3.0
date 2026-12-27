package com.flixora.app.data

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import android.util.Base64

/**
 * Signed MovieBox BFF client. Request signing and visitor login follow the
 * currently documented mobile BFF protocol. Tokens/device identity are cached
 * locally; upstream responses remain dynamic JSON to tolerate schema changes.
 */
class MovieBoxApi(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("moviebox_session", Context.MODE_PRIVATE)
    private val cookieCache = mutableMapOf<String, List<Cookie>>()
    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(cookieCache) {
                val old = cookieCache[url.host].orEmpty().filterNot { existing ->
                    cookies.any { it.name == existing.name && it.path == existing.path }
                }
                val merged = old + cookies
                cookieCache[url.host] = merged
                prefs.edit().putString("cookies_${url.host}", JSONArray().apply {
                    merged.forEach { put(it.toString()) }
                }.toString()).apply()
            }
        }
        override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(cookieCache) {
            val cached = cookieCache[url.host] ?: run {
                val stored = JSONArray(prefs.getString("cookies_${url.host}", "[]"))
                val parsed = buildList {
                    for (i in 0 until stored.length()) Cookie.parse(url, stored.optString(i))?.let { add(it) }
                }
                cookieCache[url.host] = parsed
                parsed
            }
            cached.filter { it.matches(url) }
        }
    }
    private val http = OkHttpClient.Builder()
        // Bypass any device/Wi-Fi configured HTTP proxy; MovieBox is contacted directly.
        .proxy(Proxy.NO_PROXY)
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    // Rotate across known MovieBox mobile API gateways on DNS/edge failures.
    private val apiHosts = listOf(
        "api7.aoneroom.com",
        "api8.aoneroom.com",
        "api.inmoviebox.com",
        "api.aoneroom.com",
        "api6.aoneroom.com",
        "api5.aoneroom.com",
        "api4.aoneroom.com",
        "api3.aoneroom.com",
        "api6sg.aoneroom.com",
        "api4sg.aoneroom.com"
    )
    @Volatile private var activeApiHost = prefs.getString("active_api_host", null)
        ?.takeIf { it in apiHosts } ?: apiHosts.first()
    private val packageName = "com.community.oneroom"
    private val versionName = "4.0.02"
    private val versionCode = 50020126
    private val deviceId by lazy { prefs.getString("device_id", null) ?: UUID.randomUUID().toString().replace("-", "").also { prefs.edit().putString("device_id", it).apply() } }
    private val gaid by lazy { prefs.getString("gaid", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("gaid", it).apply() } }
    private val userAgent by lazy { "$packageName/$versionCode (Linux; U; Android ${android.os.Build.VERSION.RELEASE}; en_US; ${android.os.Build.MODEL}; Build/${android.os.Build.ID}; Cronet/135.0.7012.3)" }
    private val clientInfo by lazy {
        JSONObject().apply {
            put("package_name", packageName); put("version_name", versionName); put("version_code", versionCode)
            put("os", "android"); put("os_version", android.os.Build.VERSION.RELEASE)
            put("install_ch", "ps"); put("install_store", "ps"); put("device_id", deviceId)
            put("gaid", gaid); put("brand", android.os.Build.BRAND); put("model", android.os.Build.MODEL)
            put("system_language", Locale.getDefault().language); put("net", "NETWORK_WIFI")
            put("region", Locale.getDefault().country.ifBlank { "US" }); put("timezone", java.util.TimeZone.getDefault().id)
            put("sp_code", "40401"); put("X-Play-Mode", "2")
        }.toString()
    }

    suspend fun visitorLogin(force: Boolean = false): String = withContext(Dispatchers.IO) {
        if (!force) prefs.getString("visitor_token", null)?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val response = send("POST", "/wefeed-mobile-bff/user-api/visitor-login", "{}", null)
        val token = response.optJSONObject("data")?.optString("token").orEmpty()
        check(token.isNotBlank()) { "MovieBox visitor session did not return a token" }
        prefs.edit().putString("visitor_token", token).apply()
        token
    }

    suspend fun get(path: String): JSONObject = requestWithSession("GET", path, null)
    suspend fun post(path: String, body: JSONObject): JSONObject = requestWithSession("POST", path, body.toString())

    private suspend fun requestWithSession(method: String, path: String, body: String?): JSONObject = withContext(Dispatchers.IO) {
        var token = visitorLogin()
        var result = send(method, path, body, token)
        val code = result.optInt("code", 0)
        if (code == 441 || code == 401) {
            token = visitorLogin(true)
            result = send(method, path, body, token)
        }
        val finalCode = result.optInt("code", 0)
        val errorMessage = result.optString("message")
        check(finalCode == 0 || !result.has("code")) { "MovieBox API error ($finalCode): $errorMessage" }
        result
    }

    private fun send(method: String, path: String, body: String?, token: String?): JSONObject {
        val orderedHosts = listOf(activeApiHost) + apiHosts.filterNot { it == activeApiHost }
        val failures = mutableListOf<String>()
        for (host in orderedHosts) {
            val baseUrl = "https://$host$path".toHttpUrl()
            // The tab feed's host hint must match the gateway currently being tried.
            val url = if (baseUrl.encodedPath.endsWith("/tab-operating")) {
                baseUrl.newBuilder().setQueryParameter("host", host).build().toString()
            } else baseUrl.toString()
            val ts = System.currentTimeMillis().toString()
            val signed = signature(method, url, body, ts)
            val requestBody = body?.toRequestBody("application/json".toMediaType())
            val builder = Request.Builder().url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("x-client-token", "$ts,${md5(ts.reversed())}")
                .header("x-tr-signature", "$ts|2|$signed")
                .header("x-client-info", clientInfo)
                .header("x-client-status", "0")
            if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
            if (method == "POST") builder.post(requestBody ?: "{}".toRequestBody("application/json".toMediaType())) else builder.get()
            try {
                val response = http.newCall(builder.build()).execute()
                val status = response.code
                val text = response.use { it.body?.string().orEmpty() }
                if (status == 404 || status == 407 || status == 502 || status == 503 || status == 504) {
                    failures += "$host HTTP $status: ${text.take(100)}"
                    continue
                }
                check(status in 200..299) { "MovieBox HTTP $status: ${text.take(180)}" }
                activeApiHost = host
                prefs.edit().putString("active_api_host", host).apply()
                return JSONObject(text)
            } catch (e: java.net.UnknownHostException) {
                failures += "$host DNS lookup failed"
            } catch (e: java.io.IOException) {
                failures += "$host network error: ${e.message.orEmpty().take(100)}"
            }
        }
        throw java.io.IOException("All MovieBox gateways failed: " + failures.joinToString("; "))
    }

    private fun signature(method: String, fullUrl: String, body: String?, timestamp: String): String {
        val parsed = fullUrl.toHttpUrl()
        val pairs = parsed.queryParameterNames.sorted().flatMap { key ->
            parsed.queryParameterValues(key).map { value -> "$key=$value" }
        }.joinToString("&")
        val resource = parsed.encodedPath + if (pairs.isNotEmpty()) "?$pairs" else ""
        val bytes = body?.toByteArray(Charsets.UTF_8)
        val bodyHash = if (bytes == null || bytes.isEmpty()) "" else md5(bytes.copyOfRange(0, minOf(bytes.size, 102400)))
        val length = if (bytes == null || bytes.isEmpty()) "" else bytes.size.toString()
        val canonical = listOf(method.uppercase(), "application/json", "application/json", length, timestamp, bodyHash, resource).joinToString("\n")
        val key = Base64.decode("76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O", Base64.DEFAULT)
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(key, "HmacMD5"))
        return Base64.encodeToString(mac.doFinal(canonical.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun md5(value: String): String = md5(value.toByteArray(Charsets.UTF_8))
    private fun md5(value: ByteArray): String = MessageDigest.getInstance("MD5").digest(value).joinToString("") { "%02x".format(it) }

    fun mediaHeaders(url: String, stream: JSONObject? = null): Map<String, String> {
        val parsed = url.toHttpUrl()
        val cookieParts = cookieJar.loadForRequest(parsed).map { "${it.name}=${it.value}" }.toMutableList()
        val signCookie = stream?.optString("signCookie").orEmpty()
        if (signCookie.isNotBlank()) cookieParts.add("signCookie=$signCookie")
        val nativeHeaders = stream?.optJSONObject("headers") ?: JSONObject()
        return buildMap {
            put("User-Agent", nativeHeaders.optString("User-Agent").ifBlank { userAgent })
            val keys = nativeHeaders.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = nativeHeaders.optString(key)
                if (key.isNotBlank() && value.isNotBlank()) put(key, value)
            }
            if (cookieParts.isNotEmpty()) put("Cookie", cookieParts.distinct().joinToString("; "))
        }
    }

    suspend fun home(tabId: Int = 0): JSONObject = get("/wefeed-mobile-bff/tab-operating?page=1&tabId=$tabId&version=&host=$activeApiHost")
    suspend fun trending(page: Int = 1): JSONObject = post("/wefeed-mobile-bff/subject-api/trending/v2", JSONObject().put("page", page).put("perPage", 20))
    suspend fun search(query: String, page: Int = 1, type: Int = 0): JSONObject =
        post("/wefeed-mobile-bff/subject-api/search/v2", JSONObject().put("page", page).put("perPage", 20).put("keyword", query).put("type", type))
    suspend fun details(subjectId: String): JSONObject = get("/wefeed-mobile-bff/subject-api/get?subjectId=$subjectId")
    suspend fun seasons(subjectId: String): JSONObject = get("/wefeed-mobile-bff/subject-api/season-info?subjectId=$subjectId")
    suspend fun resources(subjectId: String, season: Int? = null, episode: Int? = null): JSONObject {
        val path = if (season != null && episode != null)
            "/wefeed-mobile-bff/subject-api/resource/v2?subjectId=$subjectId&se=$season&epFrom=$episode&epTo=$episode&page=1&perPage=30"
        else "/wefeed-mobile-bff/subject-api/resource?subjectId=$subjectId&page=1&perPage=30"
        return get(path)
    }
    suspend fun subtitles(subjectId: String, season: Int? = null, episode: Int? = null, query: String? = null): List<JSONObject> {
        val catalogue = resources(subjectId, season, episode).optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
        val result = linkedMapOf<String, JSONObject>()
        for (i in 0 until catalogue.length()) {
            val rid = catalogue.optJSONObject(i)?.optString("resourceId").orEmpty()
            if (rid.isBlank()) continue
            runCatching {
                val caps = get("/wefeed-mobile-bff/subject-api/get-ext-captions?subjectId=$subjectId&resourceId=$rid")
                    .optJSONObject("data")?.optJSONArray("extCaptions") ?: JSONArray()
                for (j in 0 until caps.length()) caps.optJSONObject(j)?.let { cap ->
                    val language = cap.optString("lan")
                    if (language.isNotBlank() && !result.containsKey(language)) result[language] = JSONObject(cap.toString()).put("resourceId", rid)
                }
            }
        }
        if (!query.isNullOrBlank()) {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            runCatching { get("/wefeed-mobile-bff/subject-api/subtitle-search?q=$encoded") }.getOrNull()?.let { search ->
                val data = search.optJSONObject("data")
                val candidates = data?.optJSONArray("list") ?: data?.optJSONArray("subtitles") ?: data?.optJSONArray("items") ?: JSONArray()
                for (i in 0 until candidates.length()) {
                    val candidate = candidates.optJSONObject(i) ?: continue
                    val url = candidate.optString("url", candidate.optString("downloadUrl"))
                    val language = candidate.optString("lan", candidate.optString("language", "und"))
                    if (url.startsWith("https://") && !result.containsKey(language)) {
                        result[language] = JSONObject()
                            .put("lan", language)
                            .put("lanName", candidate.optString("lanName", candidate.optString("languageName", language)))
                            .put("url", url)
                            .put("id", candidate.optString("id"))
                    }
                }
            }
        }
        return result.values.sortedBy { if (it.optString("lan") == "en") 0 else 1 }
    }
    suspend fun playableResources(subjectId: String, season: Int = 0, episode: Int = 0): List<JSONObject> {
        val first = get("/wefeed-mobile-bff/ugc/video/first-by-subject?subjectId=$subjectId").optJSONObject("data") ?: return emptyList()
        val ugcId = first.optString("ugcVideoId")
        if (ugcId.isBlank() || ugcId == "0") return emptyList()
        val items = if (season > 0 && episode > 0) {
            val collectionId = first.optJSONObject("belongToCollection")?.optString("collectionId").orEmpty()
            val all = if (collectionId.isNotBlank()) get("/wefeed-mobile-bff/ugc/collection/download-list?collectionId=$collectionId&page=1&perPage=100")
                .optJSONObject("data")?.optJSONArray("items") ?: JSONArray() else JSONArray()
            val matched = JSONArray()
            val pattern = Regex("(?i)(?:s\\s*0*$season\\s*e\\s*0*$episode|season\\s*$season.*episode\\s*$episode|episode\\s*0*$episode)")
            for (i in 0 until all.length()) {
                val entry = all.optJSONObject(i) ?: continue
                val label = entry.optString("epTitle") + " " + entry.optString("title")
                val numericMatch = entry.optInt("se", -1) == season && entry.optInt("ep", -1) == episode
                if (numericMatch || pattern.containsMatchIn(label)) matched.put(entry)
            }
            matched
        } else JSONArray()
        if (season > 0 && episode > 0 && items.length() == 0) return emptyList()
        val download = if (season > 0 && episode > 0) items else get("/wefeed-mobile-bff/ugc/video/download?ugcVideoId=$ugcId")
            .optJSONObject("data")?.optJSONArray("items") ?: JSONArray()
        val streams = mutableListOf<JSONObject>()
        for (i in 0 until download.length()) {
            val entry = download.optJSONObject(i) ?: continue
            val renditions = entry.optJSONArray("resources") ?: continue
            for (j in 0 until renditions.length()) renditions.optJSONObject(j)?.let { stream ->
                val host = runCatching { stream.optString("url").toHttpUrl().host }.getOrDefault("")
                val duration = stream.optLong("duration", 0L)
                if (stream.optString("url").startsWith("https://") &&
                    !host.endsWith("macdn.aoneroom.com") &&
                    !(duration in 1L..119L)) streams += stream
            }
        }
        return streams.distinctBy { it.optString("url") }.sortedByDescending { it.optString("resolutions").toIntOrNull() ?: 0 }
    }

    
}
