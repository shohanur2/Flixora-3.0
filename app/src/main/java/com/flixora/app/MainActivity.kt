package com.flixora.app

import android.os.Bundle
import java.io.File
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import coil.Coil
import coil.ImageLoader
import okhttp3.OkHttpClient
import java.net.Proxy
import com.flixora.app.data.*
import com.flixora.app.download.DownloadManager
import com.flixora.app.player.PlayerEngine
import com.flixora.app.ui.FlixoraTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Bg = Color(0xFF080A10)
private val Panel = Color(0xFF111827)
private val Navy = Color(0xFF17233B)
private val Blue = Color(0xFF65B8F2)
private val Muted = Color(0xFF9AA5B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Coil.setImageLoader(ImageLoader.Builder(this).okHttpClient { OkHttpClient.Builder().proxy(Proxy.NO_PROXY).build() }.build())
        window.statusBarColor = android.graphics.Color.rgb(8, 10, 16)
        window.navigationBarColor = android.graphics.Color.rgb(8, 10, 16)
        setContent { FlixoraTheme { CineNovaApp() } }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CineNovaApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { MovieBoxRepository(context) }
    val playerPrefs = remember { context.getSharedPreferences("player_settings", android.content.Context.MODE_PRIVATE) }
    var tab by remember { mutableStateOf("Home") }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Trending") }
    var selected by remember { mutableStateOf<MediaItem?>(null) }
    var homeItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var searchItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var savedItems by remember { mutableStateOf(repo.store.saved()) }
    var historyItems by remember { mutableStateOf(repo.store.history()) }
    var downloadItems by remember { mutableStateOf(repo.store.downloads()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var seasonData by remember { mutableStateOf<JSONObject?>(null) }
    var season by remember { mutableIntStateOf(1) }
    var episode by remember { mutableIntStateOf(1) }
    var streamOptions by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var subtitleOptions by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var showSourcePicker by remember { mutableStateOf(false) }
    var busyPlayback by remember { mutableStateOf(false) }
    var selectedSubtitle by remember { mutableIntStateOf(0) }
    var apiTestStatus by remember { mutableStateOf("Not tested on this device") }
    var apiTesting by remember { mutableStateOf(false) }

    fun refreshLibrary() {
        savedItems = repo.store.saved()
        historyItems = repo.store.history()
        downloadItems = repo.store.downloads()
    }

    LaunchedEffect(Unit) {
        loading = true
        runCatching { repo.home() }
            .onSuccess { homeItems = it; error = if (it.isEmpty()) "No titles returned by the content service." else "" }
            .onFailure { error = it.message ?: "Unable to load live catalogue." }
        loading = false
    }

    LaunchedEffect(query, tab) {
        if (tab == "Explore" && query.trim().length >= 2) {
            delay(450)
            loading = true
            runCatching { repo.search(query.trim()) }
                .onSuccess { searchItems = it; error = "" }
                .onFailure { error = it.message ?: "Search failed." }
            loading = false
        } else if (query.isBlank()) searchItems = emptyList()
    }

    LaunchedEffect(tab) {
        if (tab == "Vault") {
            while (true) {
                refreshLibrary()
                delay(1200)
            }
        }
    }

    LaunchedEffect(selected?.id) {
        detail = null
        seasonData = null
        if (selected != null) {
            loading = true
            runCatching { repo.details(selected!!.id) }
                .onSuccess { detail = it.optJSONObject("data") ?: it }
                .onFailure { error = it.message ?: "Could not load title details." }
            runCatching { repo.seasons(selected!!.id) }
                .onSuccess { seasonData = it.optJSONObject("data") ?: it }
            loading = false
        }
    }

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            if (selected == null) NavigationBar(containerColor = Color(0xF20D111A), tonalElevation = 0.dp) {
                listOf("Home", "Explore", "Vault", "Me").forEach { t ->
                    val icon = when (t) {
                        "Home" -> Icons.Default.Home
                        "Explore" -> Icons.Default.Explore
                        "Vault" -> Icons.Default.Bookmark
                        else -> Icons.Default.Person
                    }
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t; selected = null; error = ""; refreshLibrary() },
                        icon = { Icon(icon, null) },
                        label = { Text(t, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White, selectedTextColor = Color.White,
                            indicatorColor = Color(0xFF26364F), unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { pad ->
        when {
            selected != null -> DetailScreen(
                item = selected!!, detail = detail, seasonData = seasonData,
                season = season, episode = episode,
                onSeason = { season = it; episode = 1 },
                onEpisode = { episode = it },
                saved = repo.store.isSaved(selected!!.id),
                onSave = {
                    if (repo.store.isSaved(selected!!.id)) repo.store.unsave(selected!!.id) else repo.store.save(selected!!)
                    refreshLibrary()
                },
                loading = loading,
                onBack = { selected = null; refreshLibrary() },
                onPlay = {
                    val item = selected!!
                    scope.launch {
                        busyPlayback = true
                        error = ""
                        runCatching {
                            streamOptions = repo.streams(item.id, if (item.kind == "Movie") 0 else season, if (item.kind == "Movie") 0 else episode)
                            subtitleOptions = repo.subtitles(item.id, if (item.kind == "Movie") null else season, if (item.kind == "Movie") null else episode, item.title)
                        }.onSuccess {
                            if (streamOptions.isEmpty()) error = "No playable source was returned for this title or episode."
                            else { selectedSubtitle = subtitleOptions.indexOfFirst { s -> s.optString("lan") == "en" }.let { if (it < 0) 0 else it }; showSourcePicker = true }
                        }.onFailure { error = it.message ?: "Could not resolve playback resources." }
                        busyPlayback = false
                    }
                },
                onDownload = { stream ->
                    val url = stream.optString("url")
                    runCatching {
                        require(url.startsWith("https://") || url.startsWith("http://")) { "No downloadable media URL was returned." }
                        val headers = repo.api.mediaHeaders(url, stream)
                        val id = DownloadManager.enqueue(context, selected!!.title, url, headers).toString()
                        repo.store.addDownload(id, selected!!, url, headers)
                        refreshLibrary()
                        Toast.makeText(context, "Download queued", Toast.LENGTH_SHORT).show()
                    }.onFailure { Toast.makeText(context, it.message ?: "Download failed", Toast.LENGTH_LONG).show() }
                },
                busyPlayback = busyPlayback,
                error = error
            )
            tab == "Home" -> HomeScreen(
                Modifier.padding(pad), homeItems, loading, error, category,
                onCategory = { category = it }, onOpen = { selected = it; season = 1; episode = 1 },
                onRefresh = { scope.launch { loading = true; runCatching { repo.home() }.onSuccess { homeItems = it }.onFailure { error = it.message ?: "Refresh failed" }; loading = false } },
                history = historyItems,
                onPlay = { item ->
                    scope.launch {
                        busyPlayback = true
                        error = ""
                        runCatching {
                            val streams = repo.streams(item.id, if (item.kind == "Movie") 0 else 1, if (item.kind == "Movie") 0 else 1)
                            check(streams.isNotEmpty()) { "No playable video is available for this title." }
                            val stream = streams.first()
                            val url = stream.optString("url")
                            val quality = stream.optString("resolutions", stream.optString("resolution", "Auto"))
                            val resource = PlaybackResource("moviebox", "MovieBox", quality, url, headers = repo.api.mediaHeaders(url, stream))
                            PlayerEngine.launch(context, resource, item.title, item, if (item.kind == "Movie") 0 else 1, if (item.kind == "Movie") 0 else 1)
                        }.onFailure { error = it.message ?: "Could not start playback." }
                        busyPlayback = false
                    }
                }
            )
            tab == "Explore" -> ExploreScreen(
                Modifier.padding(pad), query, { query = it }, searchItems, loading, error,
                onOpen = { selected = it; season = 1; episode = 1 }
            )
            tab == "Vault" -> VaultScreen(
                Modifier.padding(pad), savedItems, downloadItems,
                onOpen = { selected = it; season = 1; episode = 1 },
                onCancel = { id ->
                    runCatching { DownloadManager.cancel(context, java.util.UUID.fromString(id)) }
                    downloadItems.firstOrNull { it.workId == id }?.localPath?.let { path ->
                        val file = File(path)
                        if (file.isDirectory) file.deleteRecursively()
                        else if (file.extension.equals("m3u8", true)) file.parentFile?.deleteRecursively()
                        else file.delete()
                    }
                    repo.store.removeDownload(id)
                    refreshLibrary()
                },
                onPause = { id ->
                    val entry = downloadItems.firstOrNull { it.workId == id }
                    runCatching { DownloadManager.cancel(context, java.util.UUID.fromString(id)) }
                    repo.store.updateDownload(id, "paused", entry?.progress ?: 0, error = "Paused by user")
                    refreshLibrary()
                },
                onPlay = { entry ->
                    val path = entry.localPath
                    if (entry.status == "completed" && !path.isNullOrBlank() && File(path).exists()) {
                        PlayerEngine.launch(context, PlaybackResource("offline", "Offline", "Downloaded", android.net.Uri.fromFile(File(path)).toString()), entry.title)
                    } else Toast.makeText(context, "This download is not ready to play.", Toast.LENGTH_SHORT).show()
                },
                onRetry = { entry ->
                    val requestHeaders = runCatching {
                        val json = JSONObject(entry.headersJson)
                        buildMap { val keys = json.keys(); while (keys.hasNext()) { val key = keys.next(); put(key, json.getString(key)) } }
                    }.getOrDefault(emptyMap())
                    val newId = DownloadManager.enqueue(context, entry.title, entry.url, requestHeaders).toString()
                    repo.store.removeDownload(entry.workId)
                    repo.store.addDownload(newId, MediaItem(entry.title, "Movie", "", "", "", entry.subjectId), entry.url, requestHeaders)
                    refreshLibrary()
                }
            )
            else -> ProfileScreen(
                Modifier.padding(pad), historyItems, playerPrefs,
                onOpen = { selected = it; season = 1; episode = 1 },
                onClearHistory = { repo.store.clearHistory(); refreshLibrary() },
                apiTestStatus = apiTestStatus,
                apiTesting = apiTesting,
                onTestConnection = {
                    scope.launch {
                        apiTesting = true
                        apiTestStatus = "Checking visitor session and live catalogue…"
                        runCatching { repo.api.visitorLogin(true); repo.home() }
                            .onSuccess { apiTestStatus = "Connected • ${it.size} live titles received" }
                            .onFailure { apiTestStatus = "Connection failed • ${it.message ?: "Unknown error"}" }
                        apiTesting = false
                    }
                }
            )
        }
    }

    if (showSourcePicker && selected != null) {
        AlertDialog(
            onDismissRequest = { showSourcePicker = false },
            containerColor = Panel,
            title = { Text("Playback options", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                    Text("Choose quality", color = Blue, fontWeight = FontWeight.Bold)
                    streamOptions.forEach { stream ->
                        val quality = stream.optString("resolutions", stream.optString("resolution", "Auto"))
                        val format = stream.optString("format", "video")
                        TextButton(onClick = {
                            showSourcePicker = false
                            val sub = subtitleOptions.getOrNull(selectedSubtitle)
                            val track = if (sub == null) emptyList() else listOf(SubtitleTrack(
                                sub.optString("lan", sub.optString("language", "und")),
                                sub.optString("url"), if (sub.optString("url").substringBefore("?").endsWith(".vtt", true)) "vtt" else "srt"
                            ))
                            val resource = PlaybackResource("moviebox", "MovieBox", quality, stream.optString("url"), headers = repo.api.mediaHeaders(stream.optString("url"), stream), subtitles = track)
                            PlayerEngine.launch(context, resource, selected!!.title, selected!!, if (selected!!.kind == "Movie") 0 else season, if (selected!!.kind == "Movie") 0 else episode)
                        }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayArrow, null, tint = Blue)
                            Text("  $quality  •  $format", color = Color.White)
                        }
                    }
                    if (subtitleOptions.isNotEmpty()) {
                        Divider(color = Color(0xFF34435D), modifier = Modifier.padding(vertical = 8.dp))
                        Text("Subtitles", color = Blue, fontWeight = FontWeight.Bold)
                        subtitleOptions.forEachIndexed { index, subtitle ->
                            Row(Modifier.fillMaxWidth().clickable { selectedSubtitle = index }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selectedSubtitle == index, onClick = { selectedSubtitle = index }, colors = RadioButtonDefaults.colors(selectedColor = Blue))
                                Text(subtitle.optString("lanName", subtitle.optString("lan", "Subtitle")), color = Color.White)
                            }
                        }
                    } else Text("No external subtitles found for this source.", color = Muted)
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { streamOptions.firstOrNull()?.let { stream ->
                        val url = stream.optString("url")
                        if (url.startsWith("https://") || url.startsWith("http://")) {
                            val headers = repo.api.mediaHeaders(url, stream)
                            val work = DownloadManager.enqueue(context, selected!!.title, url, headers).toString()
                            repo.store.addDownload(work, selected!!, url, headers); refreshLibrary()
                            Toast.makeText(context, "Download queued", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, "This source has no downloadable URL.", Toast.LENGTH_LONG).show()
                    } }) { Icon(Icons.Default.Download, null, tint = Blue); Text("  Download selected source", color = Color.White) }
                }
            },
            confirmButton = { TextButton(onClick = { showSourcePicker = false }) { Text("Close", color = Blue) } }
        )
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier, items: List<MediaItem>, loading: Boolean, error: String, category: String,
    onCategory: (String) -> Unit, onOpen: (MediaItem) -> Unit, onRefresh: () -> Unit,
    history: List<HistoryEntry>, onPlay: (MediaItem) -> Unit
) {
    val visibleItems = when (category) {
        "Movies" -> items.filter { it.kind.equals("Movie", true) }
        "Series" -> items.filter { it.kind.equals("Series", true) }
        "Anime" -> items.filter { it.kind.equals("Anime", true) }
        "Bangla" -> items.filter { it.genre.contains("Bangla", true) || it.title.contains("Bangla", true) }
        "Action", "Drama" -> items.filter { it.genre.contains(category, true) }
        else -> items
    }
    Column(modifier.fillMaxSize().background(Bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Navy), contentAlignment = Alignment.Center) {
                Text("N", color = Blue, fontSize = 29.sp, fontWeight = FontWeight.Black)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("FLIXORA", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Discover something great", color = Muted, fontSize = 12.sp)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh", tint = Blue) }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            items(listOf("Trending", "Movies", "Series", "Anime", "Bangla", "Action", "Drama")) { c ->
                FilterChip(selected = category == c, onClick = { onCategory(c) }, label = { Text(c) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.White, selectedLabelColor = Bg, containerColor = Navy, labelColor = Color.White),
                    shape = RoundedCornerShape(24.dp))
            }
        }
        when {
            loading && items.isEmpty() -> LoadingState("Connecting to live catalogue…")
            visibleItems.isEmpty() -> EmptyState(if (error.isNotBlank()) error else "No titles in this category.", "Choose another category or refresh")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(visibleItems.take(6)) { hero ->
                            Box(Modifier.width(330.dp).height(340.dp).clip(RoundedCornerShape(26.dp)).background(Navy)) {
                                val heroImage = hero.backdropUrl.ifBlank { hero.posterUrl }
                                if (heroImage.isNotBlank()) AsyncImage(heroImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE050810)))))
                                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                                    Text("FEATURED", color = Blue, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                    Text(hero.title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    Text("${hero.year}  •  ${hero.kind}", color = Color(0xFFD5DCE7), modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                                    Button(onClick = { onPlay(hero) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Bg), shape = RoundedCornerShape(24.dp)) {
                                        Icon(Icons.Default.PlayArrow, null); Text("  Play Now")
                                    }
                                }
                                Box(Modifier.fillMaxSize().clickable { onPlay(hero) })
                                Button(onClick = { onPlay(hero) }, modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Bg), shape = CircleShape) {
                                    Icon(Icons.Default.PlayArrow, "Play")
                                }
                            }
                        }
                    }
                }
                if (history.isNotEmpty()) item {
                    SectionTitle("Continue Watching", "Your playback history")
                    PosterRow(history.map { it.item }, onOpen)
                }
                item { SectionTitle("Latest & Trending", "Live MovieBox catalogue"); PosterRow(visibleItems.take(12), onOpen) }
                item { SectionTitle("Popular Movies", null); PosterRow(visibleItems.filter { it.kind == "Movie" }.take(12), onOpen) }
                item { SectionTitle("Popular Series", null); PosterRow(visibleItems.filter { it.kind != "Movie" }.take(12), onOpen) }
            }
        }
    }
}

@Composable
private fun ExploreScreen(modifier: Modifier, query: String, onQuery: (String) -> Unit, results: List<MediaItem>, loading: Boolean, error: String, onOpen: (MediaItem) -> Unit) {
    Column(modifier.fillMaxSize().background(Bg).padding(horizontal = 18.dp)) {
        Text("Explore", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
        OutlinedTextField(value = query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            placeholder = { Text("Search movies, series, anime…", color = Muted) }, leadingIcon = { Icon(Icons.Default.Search, null, tint = Blue) },
            singleLine = true, shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue, unfocusedBorderColor = Color(0xFF34435D), focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Blue))
        when {
            loading -> LoadingState("Searching MovieBox…")
            query.length < 2 -> EmptyState("Search the live catalogue", "Enter at least two characters")
            results.isEmpty() -> EmptyState(error.ifBlank { "No matching titles found." }, "Try another title")
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(results) { item -> MediaListRow(item, onClick = { onOpen(item) }) }
            }
        }
    }
}

@Composable
private fun DetailScreen(
    item: MediaItem, detail: JSONObject?, seasonData: JSONObject?, season: Int, episode: Int,
    onSeason: (Int) -> Unit, onEpisode: (Int) -> Unit, saved: Boolean, onSave: () -> Unit,
    loading: Boolean, onBack: () -> Unit, onPlay: () -> Unit, onDownload: (JSONObject) -> Unit,
    busyPlayback: Boolean, error: String
) {
    val data = detail ?: JSONObject()
    val title = data.optString("title", item.title)
    val poster = jsonString(data, "cover", "coverUrl", "image", "poster", "subjectCover").ifBlank { item.posterUrl }
    val description = jsonString(data, "description", "introduction", "overview", "content").ifBlank { item.overview }
    val releaseYear = jsonString(data, "releaseDate", "year").ifBlank { item.year }
    val genre = jsonString(data, "genre", "category").ifBlank { item.genre }
    val seasons = seasonData?.optJSONArray("seasons") ?: seasonData?.optJSONArray("list") ?: JSONArray()
    val selectedSeason = (0 until seasons.length()).mapNotNull { seasons.optJSONObject(it) }.firstOrNull { it.optInt("se", it.optInt("season", 0)) == season }
    val maxEpisodes = selectedSeason?.let { it.optInt("maxEp", it.optInt("episodeCount", 1)).coerceAtLeast(1) } ?: 1
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) }
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onSave) { Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Save", tint = Blue) }
        }
        Box(Modifier.fillMaxWidth().height(310.dp).padding(horizontal = 18.dp).clip(RoundedCornerShape(24.dp)).background(Navy)) {
            if (poster.isNotBlank()) AsyncImage(poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE9080A10)))))
            Text("MOVIEBOX", Modifier.align(Alignment.BottomStart).padding(18.dp), color = Blue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        }
        Column(Modifier.padding(20.dp)) {
            Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("$releaseYear  •  ${item.kind}  •  $genre",
                color = Muted, modifier = Modifier.padding(top = 7.dp))
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlay, enabled = !busyPlayback && !loading, modifier = Modifier.weight(1f).height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Bg), shape = RoundedCornerShape(28.dp)) {
                    if (busyPlayback) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.PlayArrow, null)
                    Text("  Watch Now", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onSave, modifier = Modifier.height(54.dp), shape = RoundedCornerShape(28.dp)) {
                    Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null, tint = Blue)
                }
            }
            if (item.kind != "Movie" && seasons.length() > 0) {
                Text("Seasons", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0 until seasons.length()).mapNotNull { seasons.optJSONObject(it) }) { s ->
                        val n = s.optInt("se", s.optInt("season", 1))
                        FilterChip(selected = season == n, onClick = { onSeason(n) }, label = { Text("Season $n") })
                    }
                }
                Text("Episode", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    items((1..maxEpisodes).toList()) { ep ->
                        FilterChip(selected = episode == ep, onClick = { onEpisode(ep) }, label = { Text("EP $ep") })
                    }
                }
            }
            Text("Overview", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp))
            Text(description.ifBlank { "No synopsis was supplied by the content provider." }, color = Muted, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp), color = Blue)
            if (error.isNotBlank()) Text(error, color = Color(0xFFFF9D9D), modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun VaultScreen(modifier: Modifier, saved: List<MediaItem>, downloads: List<DownloadEntry>, onOpen: (MediaItem) -> Unit, onCancel: (String) -> Unit, onPause: (String) -> Unit, onPlay: (DownloadEntry) -> Unit, onRetry: (DownloadEntry) -> Unit) {
    Column(modifier.fillMaxSize().background(Bg).padding(horizontal = 18.dp)) {
        Text("Vault", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 16.dp))
        Text("Saved titles", color = Blue, fontWeight = FontWeight.Bold)
        if (saved.isEmpty()) Text("Your saved titles will appear here.", color = Muted, modifier = Modifier.padding(vertical = 14.dp))
        else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 12.dp)) { items(saved) { PosterCard(it, onOpen) } }
        Divider(color = Color(0xFF26364F), modifier = Modifier.padding(vertical = 12.dp))
        Text("Downloads", color = Blue, fontWeight = FontWeight.Bold)
        if (downloads.isEmpty()) Text("No downloads yet.", color = Muted, modifier = Modifier.padding(vertical = 14.dp))
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 30.dp)) {
            items(downloads) { d ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Download, null, tint = Blue)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(d.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${d.status}  •  ${d.progress}%", color = Muted, fontSize = 12.sp)
                        if (!d.errorMessage.isNullOrBlank()) Text(d.errorMessage, color = Color(0xFFFF9D9D), fontSize = 10.sp, maxLines = 2)
                        LinearProgressIndicator(progress = { d.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = Blue)
                    }
                    if (d.status in listOf("queued", "downloading", "retrying")) IconButton(onClick = { onPause(d.workId) }) { Icon(Icons.Default.Pause, "Pause", tint = Blue) }
                    if (d.status == "completed") IconButton(onClick = { onPlay(d) }) { Icon(Icons.Default.PlayArrow, "Play offline", tint = Blue) }
                    if (d.status in listOf("failed", "paused", "unsupported")) IconButton(onClick = { onRetry(d) }) { Icon(Icons.Default.Refresh, "Resume / retry", tint = Blue) }
                    IconButton(onClick = { onCancel(d.workId) }) { Icon(Icons.Default.Close, "Remove", tint = Muted) }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    modifier: Modifier,
    history: List<HistoryEntry>,
    prefs: android.content.SharedPreferences,
    onOpen: (MediaItem) -> Unit,
    onClearHistory: () -> Unit,
    apiTestStatus: String,
    apiTesting: Boolean,
    onTestConnection: () -> Unit
) {
    var resumePlayback by remember { mutableStateOf(prefs.getBoolean("resume_playback", true)) }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("default_speed", 1f)) }
    var subtitleLanguage by remember { mutableStateOf(prefs.getString("subtitle_language", "").orEmpty()) }
    val lastPlaybackCheck = prefs.getString("last_playback_check", "No playback test recorded on this device").orEmpty()
    Column(modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Me", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(vertical = 22.dp).clip(RoundedCornerShape(20.dp)).background(Panel).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp).clip(CircleShape).background(Navy), contentAlignment = Alignment.Center) { Icon(Icons.Default.Person, null, tint = Blue, modifier = Modifier.size(30.dp)) }
            Column(Modifier.padding(start = 14.dp)) {
                Text("Guest profile", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Flixora 3.0 • Local library", color = Muted, fontSize = 12.sp)
            }
        }
        Text("Device connection test", color = Blue, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(apiTestStatus, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        Button(onClick = onTestConnection, enabled = !apiTesting, colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(14.dp)) {
            if (apiTesting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Blue)
            else Icon(Icons.Default.Wifi, null, tint = Blue)
            Text("  Test MovieBox connection", color = Color.White)
        }
        Text("Last playback check", color = Blue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
        Text(lastPlaybackCheck, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        Text("Player settings", color = Blue, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Resume playback", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Continue from the last watched position", color = Muted, fontSize = 11.sp)
            }
            Switch(checked = resumePlayback, onCheckedChange = {
                resumePlayback = it
                prefs.edit().putBoolean("resume_playback", it).apply()
            })
        }
        Text("Default playback speed • " + String.format(java.util.Locale.US, "%.2fx", speed), color = Color.White, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                FilterChip(selected = speed == value, onClick = {
                    speed = value
                    prefs.edit().putFloat("default_speed", value).apply()
                }, label = { Text("${value}x") })
            }
        }
        OutlinedTextField(
            value = subtitleLanguage,
            onValueChange = {
                subtitleLanguage = it
                prefs.edit().putString("subtitle_language", it.trim()).apply()
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Preferred subtitle language") },
            placeholder = { Text("e.g. en, bn") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue, unfocusedBorderColor = Color(0xFF34435D), focusedTextColor = Color.White, unfocusedTextColor = Color.White)
        )
        Divider(color = Color(0xFF26364F), modifier = Modifier.padding(vertical = 18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Watch History", color = Blue, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClearHistory, enabled = history.isNotEmpty()) { Text("Clear", color = Blue) }
        }
        if (history.isEmpty()) Text("Your watch history will appear after playback.", color = Muted, modifier = Modifier.padding(top = 12.dp))
        else history.forEach { entry ->
            MediaListRow(entry.item, onClick = { onOpen(entry.item) }, subtitle = "${entry.positionMs / 60000} min watched")
            Spacer(Modifier.height(9.dp))
        }
    }
}

@Composable
private fun PosterRow(items: List<MediaItem>, onOpen: (MediaItem) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(items) { PosterCard(it, onOpen) } }
}
@Composable
private fun PosterCard(item: MediaItem, onOpen: (MediaItem) -> Unit) {
    Column(Modifier.width(138.dp).clickable { onOpen(item) }) {
        Box(Modifier.fillMaxWidth().height(205.dp).clip(RoundedCornerShape(17.dp)).background(Brush.verticalGradient(listOf(Color(0xFF34415A), Panel)))) {
            if (item.posterUrl.isNotBlank()) AsyncImage(item.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.Movie, null, tint = Muted, modifier = Modifier.align(Alignment.Center).size(40.dp))
        }
        Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
        Text("${item.year}  •  ${item.kind}", color = Muted, fontSize = 11.sp)
    }
}
@Composable
private fun MediaListRow(item: MediaItem, onClick: () -> Unit, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).clickable { onClick() }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(item.posterUrl.takeIf { it.isNotBlank() }, null, Modifier.size(72.dp, 94.dp).clip(RoundedCornerShape(11.dp)).background(Navy), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text(subtitle ?: "${item.year}  •  ${item.kind}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
        Icon(Icons.Default.ChevronRight, null, tint = Muted)
    }
}
@Composable
private fun SectionTitle(title: String, subtitle: String?) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}
@Composable
private fun LoadingState(message: String) {
    Column(Modifier.fillMaxWidth().padding(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Blue); Text(message, color = Muted, modifier = Modifier.padding(top = 12.dp))
    }
}
@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.CloudOff, null, tint = Muted, modifier = Modifier.size(40.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Text(subtitle, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
    }
}
private fun jsonString(obj: JSONObject, vararg keys: String): String {
    for (key in keys) {
        val value = obj.opt(key)
        if (value is String && value.isNotBlank() && value != "null") return value
        if (value is JSONObject) {
            val nested = value.optString("url").ifBlank { value.optString("src") }
            if (nested.isNotBlank()) return nested
        }
    }
    return ""
}
