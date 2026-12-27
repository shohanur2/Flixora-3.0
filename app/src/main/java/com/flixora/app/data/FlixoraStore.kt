package com.flixora.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject

/** Small on-device library store for favourites, resume points and download records. */
class FlixoraStore(context: Context) : SQLiteOpenHelper(context, "flixora_library.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE saved (subject_id TEXT PRIMARY KEY, title TEXT NOT NULL, poster TEXT, kind TEXT, year TEXT, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE history (subject_id TEXT PRIMARY KEY, title TEXT NOT NULL, poster TEXT, position_ms INTEGER NOT NULL, duration_ms INTEGER NOT NULL, season INTEGER NOT NULL DEFAULT 0, episode INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE downloads (work_id TEXT PRIMARY KEY, subject_id TEXT, title TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL, progress INTEGER NOT NULL DEFAULT 0, local_path TEXT, updated_at INTEGER NOT NULL, headers_json TEXT NOT NULL DEFAULT '{}', error_message TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN headers_json TEXT NOT NULL DEFAULT '{}'")
            db.execSQL("ALTER TABLE downloads ADD COLUMN error_message TEXT")
        }
    }

    fun save(item: MediaItem) {
        writableDatabase.insertWithOnConflict("saved", null, ContentValues().apply {
            put("subject_id", item.id); put("title", item.title); put("poster", item.posterUrl)
            put("kind", item.kind); put("year", item.year); put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun unsave(id: String) { writableDatabase.delete("saved", "subject_id=?", arrayOf(id)) }
    fun isSaved(id: String): Boolean = readableDatabase.rawQuery("SELECT 1 FROM saved WHERE subject_id=?", arrayOf(id)).use { it.moveToFirst() }
    fun saved(): List<MediaItem> = readableDatabase.rawQuery("SELECT subject_id,title,poster,kind,year FROM saved ORDER BY updated_at DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(MediaItem(c.getString(1), c.getString(3) ?: "Movie", c.getString(4) ?: "", "", c.getString(2) ?: "", c.getString(0))) }
    }
    fun recordProgress(item: MediaItem, position: Long, duration: Long, season: Int = 0, episode: Int = 0) {
        writableDatabase.insertWithOnConflict("history", null, ContentValues().apply {
            put("subject_id", item.id); put("title", item.title); put("poster", item.posterUrl)
            put("position_ms", position); put("duration_ms", duration); put("season", season)
            put("episode", episode); put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun history(): List<HistoryEntry> = readableDatabase.rawQuery("SELECT subject_id,title,poster,position_ms,duration_ms,season,episode FROM history ORDER BY updated_at DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(HistoryEntry(MediaItem(c.getString(1), "Movie", "", "", c.getString(2) ?: "", c.getString(0)), c.getLong(3), c.getLong(4), c.getInt(5), c.getInt(6))) }
    }
    fun clearHistory() { writableDatabase.delete("history", null, null) }

    fun addDownload(workId: String, item: MediaItem, url: String, headers: Map<String, String> = emptyMap()) {
        writableDatabase.insertWithOnConflict("downloads", null, ContentValues().apply {
            put("work_id", workId); put("subject_id", item.id); put("title", item.title)
            put("url", url); put("status", "queued"); put("headers_json", JSONObject(headers).toString())
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun updateDownload(workId: String, status: String, progress: Int, localPath: String? = null, error: String? = null) {
        writableDatabase.update("downloads", ContentValues().apply {
            put("status", status); put("progress", progress)
            if (localPath != null) put("local_path", localPath)
            if (error != null) put("error_message", error) else if (status == "completed" || status == "downloading") putNull("error_message")
            put("updated_at", System.currentTimeMillis())
        }, "work_id=?", arrayOf(workId))
    }
    fun removeDownload(workId: String) { writableDatabase.delete("downloads", "work_id=?", arrayOf(workId)) }
    fun downloads(): List<DownloadEntry> = readableDatabase.rawQuery("SELECT work_id,subject_id,title,url,status,progress,local_path,headers_json,error_message FROM downloads ORDER BY updated_at DESC", null).use { c ->
        buildList {
            while (c.moveToNext()) add(DownloadEntry(
                c.getString(0), c.getString(1) ?: "", c.getString(2), c.getString(3),
                c.getString(4), c.getInt(5), c.getString(6), c.getString(7) ?: "{}", c.getString(8)
            ))
        }
    }
}
data class HistoryEntry(val item: MediaItem, val positionMs: Long, val durationMs: Long, val season: Int, val episode: Int)
data class DownloadEntry(
    val workId: String, val subjectId: String, val title: String, val url: String,
    val status: String, val progress: Int, val localPath: String?,
    val headersJson: String = "{}", val errorMessage: String? = null
)
