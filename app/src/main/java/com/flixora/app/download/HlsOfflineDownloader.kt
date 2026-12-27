package com.flixora.app.download

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI

/**
 * Offline HLS VOD downloader.
 * Supports a single media rendition and clear/AES-128 segments.
 * DRM/SAMPLE-AES, live playlists and separate audio rendition groups are rejected.
 */
object HlsOfflineDownloader {
    data class ResultFile(val playlist: File, val bytes: Long)

    suspend fun download(
        client: OkHttpClient,
        sourceUrl: String,
        headers: Map<String, String>,
        directory: File,
        isStopped: () -> Boolean,
        onProgress: suspend (Int, Long, Long) -> Unit
    ): ResultFile {
        directory.mkdirs()
        fun request(url: String, range: String? = null): okhttp3.Response {
            val req = Request.Builder().url(url).apply {
                headers.forEach { (key, value) -> header(key, value) }
                if (range != null) header("Range", range)
            }.build()
            return client.newCall(req).execute()
        }
        fun readText(url: String): Pair<String, String> = request(url).use { response ->
            if (!response.isSuccessful) throw java.io.IOException("Playlist request failed (HTTP ${response.code})")
            response.body?.string().orEmpty() to response.request.url.toString()
        }
        fun resolve(base: String, value: String): String = URI(base).resolve(value.trim()).toString()
        fun downloadFile(url: String, target: File, range: String? = null): Long {
            if (target.exists() && target.length() > 0) return target.length()
            val temp = File(target.parentFile, target.name + ".part")
            request(url, range).use { response ->
                if (!response.isSuccessful) throw java.io.IOException("Segment request failed (HTTP ${response.code})")
                val body = response.body ?: throw java.io.IOException("Empty segment response")
                body.byteStream().use { input ->
                    FileOutputStream(temp, false).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (isStopped()) throw InterruptedException("Download stopped")
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                        }
                    }
                }
            }
            if (temp.length() == 0L) throw java.io.IOException("Empty media segment")
            if (!temp.renameTo(target)) throw java.io.IOException("Could not save media segment")
            return target.length()
        }

        var (playlistText, playlistUrl) = readText(sourceUrl)
        val masterLines = playlistText.lines()
        val variantIndexes = masterLines.indices.filter { masterLines[it].startsWith("#EXT-X-STREAM-INF", true) }
        if (variantIndexes.isNotEmpty()) {
            val audioGroups = masterLines.filter { it.startsWith("#EXT-X-MEDIA:", true) && it.contains("TYPE=AUDIO", true) && Regex("URI=").containsMatchIn(it) }
            check(audioGroups.isEmpty()) { "This HLS stream uses a separate audio rendition not supported by offline mode yet" }
            val variant = variantIndexes.mapNotNull { index ->
                val uri = masterLines.drop(index + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: return@mapNotNull null
                val bandwidth = Regex("BANDWIDTH=(\\d+)").find(masterLines[index])?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                bandwidth to uri
            }.maxByOrNull { it.first } ?: error("No HLS variant found")
            val (variantText, variantUrl) = readText(resolve(playlistUrl, variant.second))
            playlistText = variantText
            playlistUrl = variantUrl
        }

        val lines = playlistText.lines()
        check(lines.none { it.startsWith("#EXT-X-SESSION-KEY:", true) }) { "Session-key DRM is not supported for offline playback" }
        check(lines.any { it.trim() == "#EXT-X-ENDLIST" }) { "Live HLS playlists cannot be saved for offline playback" }
        check(lines.none { it.contains("METHOD=SAMPLE-AES", true) || it.contains("METHOD=SAMPLE-AES-CTR", true) }) {
            "DRM/SAMPLE-AES HLS is not supported for offline playback"
        }
        val segmentLines = lines.count { it.isNotBlank() && !it.startsWith("#") }
        check(segmentLines > 0) { "No HLS media segments found" }

        var totalBytes = 0L
        var completedSegments = 0
        var keyIndex = 0
        var initIndex = 0
        var segmentIndex = 0
        var pendingRange: String? = null
        var previousRangeEnd = 0L
        val rewritten = mutableListOf<String>()
        for (line in lines) {
            if (isStopped()) throw InterruptedException("Download stopped")
            when {
                line.startsWith("#EXT-X-KEY:", true) -> {
                    val method = Regex("METHOD=([^,]+)", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1).orEmpty()
                    if (method.equals("NONE", true)) {
                        rewritten += line
                    } else {
                        check(method.equals("AES-128", true)) { "Unsupported HLS encryption method: $method" }
                        val uri = Regex("URI=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1)
                            ?: error("Encrypted HLS key URI is missing")
                        val keyFile = File(directory, "key_${keyIndex++}.bin")
                        totalBytes += downloadFile(resolve(playlistUrl, uri), keyFile)
                        rewritten += line.replace(uri, keyFile.name)
                    }
                }
                line.startsWith("#EXT-X-MAP:", true) -> {
                    val uri = Regex("URI=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1)
                        ?: error("HLS initialization segment URI is missing")
                    val initFile = File(directory, "init_${initIndex++}.mp4")
                    totalBytes += downloadFile(resolve(playlistUrl, uri), initFile)
                    rewritten += line.replace(uri, initFile.name)
                }
                line.startsWith("#EXT-X-BYTERANGE:", true) -> {
                    pendingRange = line.substringAfter(':').trim()
                }
                line.isNotBlank() && !line.startsWith("#") -> {
                    val segmentUrl = resolve(playlistUrl, line)
                    val suffix = runCatching { URI(segmentUrl).path.substringAfterLast('.', "ts").take(8) }.getOrDefault("ts")
                    val segmentFile = File(directory, "segment_%05d.%s".format(segmentIndex++, suffix))
                    val range = pendingRange?.let { spec ->
                        val parts = spec.split("@")
                        val length = parts[0].toLongOrNull() ?: error("Invalid HLS byte range")
                        val offset = parts.getOrNull(1)?.toLongOrNull() ?: previousRangeEnd
                        previousRangeEnd = offset + length
                        "bytes=$offset-${offset + length - 1}"
                    }
                    pendingRange = null
                    val bytes = downloadFile(segmentUrl, segmentFile, range)
                    totalBytes += bytes
                    completedSegments++
                    onProgress((completedSegments * 100 / segmentLines).coerceIn(0, 99), totalBytes, segmentLines.toLong())
                    rewritten += segmentFile.name
                }
                else -> if (!line.startsWith("#EXT-X-BYTERANGE:", true)) rewritten += line
            }
        }
        val output = File(directory, "offline.m3u8")
        output.writeText(rewritten.joinToString("\n"))
        onProgress(100, totalBytes, segmentLines.toLong())
        return ResultFile(output, totalBytes)
    }
}
