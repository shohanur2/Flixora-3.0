package com.flixora.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class MovieBoxRepository(context: Context) {
    val api = MovieBoxApi(context)
    val store = FlixoraStore(context)

    suspend fun home(): List<MediaItem> {
        val response = runCatching { api.home() }.getOrElse { api.trending() }
        val found = LinkedHashMap<String, MediaItem>()
        collectSubjects(response, found)
        if (found.isEmpty()) collectSubjects(api.trending(), found)
        return found.values.toList()
    }
    suspend fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        val response = api.search(query)
        val found = LinkedHashMap<String, MediaItem>()
        collectSubjects(response, found)
        return found.values.toList()
    }
    suspend fun details(id: String): JSONObject = api.details(id)
    suspend fun seasons(id: String): JSONObject = api.seasons(id)
    suspend fun resources(id: String, season: Int? = null, episode: Int? = null) = api.resources(id, season, episode)
    suspend fun streams(id: String, season: Int = 0, episode: Int = 0) = api.playableResources(id, season, episode)
    suspend fun subtitles(id: String, season: Int? = null, episode: Int? = null, query: String? = null) = api.subtitles(id, season, episode, query)

    private fun collectSubjects(value: Any?, out: LinkedHashMap<String, MediaItem>) {
        when (value) {
            is JSONObject -> {
                val id = firstString(value, "subjectId", "id")
                val title = firstString(value, "title", "name", "subjectName")
                if (id.isNotBlank() && title.isNotBlank()) {
                    val poster = firstString(value, "cover", "coverUrl", "image", "poster", "thumbnail", "subjectCover")
                    val backdrop = firstString(value, "landscapeCover", "backdrop", "backdropUrl", "banner", "bannerUrl", "horizontalCover", "coverHorizontal")
                    val kind = when (value.optInt("subjectType", 1)) { 2 -> "Series"; 8 -> "Anime"; else -> "Movie" }
                    out.putIfAbsent(id, MediaItem(title, kind, firstString(value, "releaseDate", "year"), firstString(value, "genre", "category"), poster, id, firstString(value, "description", "introduction", "overview"), backdropUrl = backdrop))
                }
                val keys = value.keys()
                while (keys.hasNext()) collectSubjects(value.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until value.length()) collectSubjects(value.opt(i), out)
        }
    }
    private fun firstString(o: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = o.opt(key)
            when (value) {
                is String -> if (value.isNotBlank() && value != "null") return value
                is Number -> if (value.toString().isNotBlank()) return value.toString()
                is JSONObject -> {
                    val nested = firstString(value, "url", "path", "src")
                    if (nested.isNotBlank()) return nested
                }
            }
        }
        return ""
    }
}
