package com.flixora.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Content access is handled by the Build 836 SparkBoxCore JNI pipeline.
 * The CineNova UI, Media3 player and player controls remain in the app layer.
 * SparkBoxCore obtains anonymous guest tokens from response headers; it does
 * not perform visitor-login or require an account.
 */
class MovieBoxRepository(context: Context) {
    val api = MovieBoxApi(context)
    val store = FlixoraStore(context)
    private val app = context.applicationContext
    private val homePrefs = app.getSharedPreferences("flixora_home_cache", Context.MODE_PRIVATE)
    private val knownItems = ConcurrentHashMap<String, MediaItem>()
    private val subtitleCache = ConcurrentHashMap<String, List<JSONObject>>()

    private fun requireSuccess(raw: String): JSONObject {
        val envelope = JSONObject(raw)
        check(envelope.optBoolean("ok")) {
            envelope.optString("error").ifBlank { "Content service request failed" }
        }
        return envelope
    }

    suspend fun cachedHome(): List<MediaItem> = withContext(Dispatchers.IO) {
        val raw = homePrefs.getString("home_response", null) ?: return@withContext emptyList()
        runCatching { parseSubjects(JSONObject(raw)) }.getOrDefault(emptyList())
    }

    suspend fun home(): List<MediaItem> = withContext(Dispatchers.IO) {
        val raw = SparkBoxNative.home()
        val envelope = requireSuccess(raw)
        val items = parseSubjects(envelope)
        check(items.isNotEmpty()) { "The content service returned an empty Home feed." }
        homePrefs.edit().putString("home_response", envelope.toString()).apply()
        items
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val envelope = requireSuccess(SparkBoxNative.search(query.trim(), 1, 30))
        parseSubjects(envelope)
    }

    suspend fun details(id: String): JSONObject = withContext(Dispatchers.IO) {
        val item = knownItems[id] ?: MediaItem("", "Movie", "", "", "", id)
        val envelope = requireSuccess(SparkBoxNative.detailRich(itemJson(item).toString()))
        val data = envelope.optJSONObject("data") ?: JSONObject()
        val richItem = data.optJSONObject("item") ?: data
        JSONObject().put("data", richItem)
    }

    suspend fun seasons(id: String): JSONObject = withContext(Dispatchers.IO) {
        val envelope = requireSuccess(SparkBoxNative.seasons(id))
        val seasons = envelope.optJSONArray("data") ?: JSONArray()
        JSONObject().put("data", JSONObject().put("seasons", seasons))
    }

    suspend fun resources(id: String, season: Int? = null, episode: Int? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val streams = streams(id, season ?: 0, episode ?: 0)
            JSONObject().put("data", JSONObject().put("list", JSONArray(streams)))
        }

    suspend fun streams(id: String, season: Int = 0, episode: Int = 0): List<JSONObject> =
        withContext(Dispatchers.IO) {
            val item = knownItems[id] ?: MediaItem("", "Movie", "", "", "", id)
            val detailEnvelope = requireSuccess(SparkBoxNative.playDetail(itemJson(item).toString()))
            val detail = detailEnvelope.optJSONObject("data")
                ?: throw IllegalStateException("The content service returned invalid playback details.")
            val result = requireSuccess(
                SparkBoxNative.streams(detail.toString(), season, episode, item.kind.equals("Series", true) || item.kind.equals("Anime", true))
            ).optJSONObject("data") ?: JSONObject()

            val rawSubtitles = result.optJSONArray("subtitles") ?: JSONArray()
            val subtitles = buildList {
                for (i in 0 until rawSubtitles.length()) {
                    val track = rawSubtitles.optJSONObject(i) ?: continue
                    val url = track.optString("url")
                    if (url.isBlank()) continue
                    val label = track.optString("label", "und")
                    add(JSONObject()
                        .put("lan", label.lowercase())
                        .put("lanName", label)
                        .put("url", url)
                        .put("format", if (url.substringBefore('?').endsWith(".vtt", true)) "vtt" else "srt"))
                }
            }
            subtitleCache[cacheKey(id, season, episode)] = subtitles

            val links = result.optJSONArray("links") ?: JSONArray()
            buildList {
                for (i in 0 until links.length()) {
                    val link = links.optJSONObject(i) ?: continue
                    val url = link.optString("url")
                    if (!url.startsWith("http")) continue
                    val quality = link.optInt("quality")
                    val headers = link.optJSONObject("headers") ?: JSONObject()
                    add(JSONObject()
                        .put("url", url)
                        .put("resolutions", quality.toString())
                        .put("resolution", quality.toString())
                        .put("quality", quality)
                        .put("kind", link.optString("kind"))
                        .put("label", link.optString("label"))
                        .put("headers", headers))
                }
            }
        }

    suspend fun subtitles(
        id: String,
        season: Int? = null,
        episode: Int? = null,
        query: String? = null
    ): List<JSONObject> = withContext(Dispatchers.IO) {
        val key = cacheKey(id, season ?: 0, episode ?: 0)
        subtitleCache[key] ?: run {
            streams(id, season ?: 0, episode ?: 0)
            subtitleCache[key].orEmpty()
        }
    }

    private fun cacheKey(id: String, season: Int, episode: Int) = "$id:$season:$episode"

    private fun itemJson(item: MediaItem) = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("isSeries", item.kind.equals("Series", true) || item.kind.equals("Anime", true))
        put("detailPath", item.detailPath)
        put("cover", item.posterUrl)
        put("backdrop", item.backdropUrl)
        put("rating", "")
        put("year", item.year)
        put("genre", item.genre)
        put("country", "")
        put("description", item.overview)
        put("durationMin", 0)
        put("subjectType", item.subjectType)
    }

    private fun parseSubjects(value: Any?): List<MediaItem> {
        val found = LinkedHashMap<String, MediaItem>()
        collectSubjects(value, found)
        found.values.forEach { knownItems[it.id] = it }
        return found.values.toList()
    }

    private fun collectSubjects(value: Any?, out: LinkedHashMap<String, MediaItem>) {
        when (value) {
            is JSONObject -> {
                val id = firstString(value, "subjectId", "id")
                val title = firstString(value, "title", "name", "subjectName")
                if (id.isNotBlank() && title.isNotBlank()) {
                    val subjectType = value.optInt("subjectType", if (value.optBoolean("isSeries")) 2 else 1)
                    val kind = when (subjectType) { 2 -> "Series"; 8 -> "Anime"; else -> "Movie" }
                    val poster = firstString(value, "cover", "coverUrl", "image", "poster", "thumbnail", "subjectCover")
                    val backdrop = firstString(value, "backdrop", "landscapeCover", "backdropUrl", "banner", "bannerUrl", "horizontalCover", "coverHorizontal")
                    out.putIfAbsent(
                        id,
                        MediaItem(
                            title = title,
                            kind = kind,
                            year = firstString(value, "releaseDate", "year"),
                            genre = firstString(value, "genre", "category"),
                            posterUrl = poster,
                            id = id,
                            overview = firstString(value, "description", "introduction", "overview"),
                            backdropUrl = backdrop,
                            detailPath = firstString(value, "detailPath", "detail_path"),
                            subjectType = subjectType
                        )
                    )
                }
                val keys = value.keys()
                while (keys.hasNext()) collectSubjects(value.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until value.length()) collectSubjects(value.opt(i), out)
        }
    }

    private fun firstString(o: JSONObject, vararg keys: String): String {
        for (key in keys) {
            when (val value = o.opt(key)) {
                is String -> if (value.isNotBlank() && value != "null") return value
                is Number -> return value.toString()
                is JSONObject -> {
                    val nested = firstString(value, "url", "path", "src")
                    if (nested.isNotBlank()) return nested
                }
            }
        }
        return ""
    }
}
