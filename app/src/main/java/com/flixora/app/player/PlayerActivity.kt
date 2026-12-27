package com.flixora.app.player

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Toast
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.net.Proxy
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@UnstableApi
class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private var screenLocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = intent.getStringExtra(EXTRA_TITLE) ?: "FLIXORA"
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        playerView = PlayerView(this).apply {
            useController = true
            controllerAutoShow = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            keepScreenOn = true
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(playerView, FrameLayout.LayoutParams(-1, -1))
        }
        val topControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(8, 8, 8, 8)
            setBackgroundColor(0x99080A10.toInt())
        }
        fun menuButton(label: String, action: (Button) -> Unit) {
            val button = Button(this).apply {
                text = label
                textSize = 11f
                isAllCaps = false
                setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(0xFF17233B.toInt())
                setOnClickListener { action(this) }
            }
            topControls.addView(button, LinearLayout.LayoutParams(-2, -2).apply { setMargins(4, 4, 4, 4) })
        }
        menuButton("Speed") { anchor ->
            PopupMenu(this, anchor).apply {
                listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                    menu.add(String.format(java.util.Locale.US, "%.2gx", speed)).setOnMenuItemClickListener {
                        player?.playbackParameters = PlaybackParameters(speed)
                        true
                    }
                }
                show()
            }
        }
        menuButton("Audio") { anchor -> showTrackMenu(anchor, C.TRACK_TYPE_AUDIO) }
        menuButton("Subtitles") { anchor -> showTrackMenu(anchor, C.TRACK_TYPE_TEXT) }
        menuButton("−10s") { _ -> player?.let { it.seekTo((it.currentPosition - 10_000L).coerceAtLeast(0L)) } }
        menuButton("+10s") { _ -> player?.let { exo -> exo.seekTo(if (exo.duration > 0) (exo.currentPosition + 10_000L).coerceAtMost(exo.duration) else exo.currentPosition + 10_000L) } }
        val gestureLayer = View(this).apply { setBackgroundColor(android.graphics.Color.TRANSPARENT) }
        root.addView(gestureLayer, FrameLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.58f).toInt(), Gravity.CENTER))
        root.addView(topControls, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            topMargin = (8 * resources.displayMetrics.density).toInt()
            marginEnd = (8 * resources.displayMetrics.density).toInt()
        })
        val lockOverlay = TextView(this).apply {
            text = "SCREEN LOCKED  •  TAP TO UNLOCK"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(0xCC080A10.toInt())
            visibility = View.GONE
            setOnClickListener {
                screenLocked = false
                visibility = View.GONE
                topControls.visibility = View.VISIBLE
            }
        }
        root.addView(lockOverlay, FrameLayout.LayoutParams(-1, -1))
        menuButton("Lock") {
            screenLocked = true
            lockOverlay.visibility = View.VISIBLE
            topControls.visibility = View.GONE
        }
        setContentView(root)

        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        var startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        var startBrightness = 0.5f
        var startPosition = 0L
        var gestureMode = 0
        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(event: MotionEvent): Boolean {
                startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                startBrightness = window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f
                startPosition = player?.currentPosition ?: 0L
                gestureMode = 0
                return true
            }
            override fun onScroll(first: MotionEvent?, current: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                val origin = first ?: return false
                if (screenLocked) return true
                val dx = origin.x - current.x
                val dy = origin.y - current.y
                if (gestureMode == 0) gestureMode = when {
                    kotlin.math.abs(dx) > kotlin.math.abs(dy) -> 1
                    origin.x < resources.displayMetrics.widthPixels / 2f -> 2
                    else -> 3
                }
                when (gestureMode) {
                    1 -> player?.let { exo ->
                        val duration = exo.duration
                        if (duration > 0) exo.seekTo((startPosition + dx / resources.displayMetrics.widthPixels * duration).toLong().coerceIn(0L, duration))
                    }
                    2 -> {
                        val attributes = window.attributes
                        attributes.screenBrightness = (startBrightness + dy / resources.displayMetrics.heightPixels).coerceIn(0.05f, 1f)
                        window.attributes = attributes
                    }
                    3 -> {
                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val value = (startVolume + dy / resources.displayMetrics.heightPixels * max).toInt().coerceIn(0, max)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                    }
                }
                return true
            }
            override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
                playerView.showController()
                return true
            }
        })
        gestureLayer.setOnTouchListener { _, event -> if (screenLocked) true else gestures.onTouchEvent(event) }

        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "Playback source unavailable", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        @Suppress("DEPRECATION")
        val headers = intent.getSerializableExtra(EXTRA_HEADERS) as? HashMap<String, String> ?: hashMapOf()
        val userAgent = headers.remove("User-Agent") ?: "FLIXORA/3.0 Android"
        val httpFactory = OkHttpDataSource.Factory(OkHttpClient.Builder().proxy(Proxy.NO_PROXY).build())
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(headers)
        val dataSource = DefaultDataSource.Factory(this, httpFactory)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSource))
            .build().also { exo ->
                playerView.player = exo
                val mediaBuilder = MediaItem.Builder().setUri(url)
                val subtitleUrl = intent.getStringExtra(EXTRA_SUBTITLE_URL)
                if (!subtitleUrl.isNullOrBlank()) {
                    val language = intent.getStringExtra(EXTRA_SUBTITLE_LANGUAGE) ?: "und"
                    val mime = if (subtitleUrl.substringBefore('?').endsWith(".vtt", true))
                        MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
                    mediaBuilder.setSubtitleConfigurations(listOf(
                        MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(subtitleUrl))
                            .setMimeType(mime).setLanguage(language)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
                    ))
                }
                exo.setMediaItem(mediaBuilder.build())
                val prefs = getSharedPreferences("player_settings", MODE_PRIVATE)
                exo.playbackParameters = PlaybackParameters(prefs.getFloat("default_speed", 1f))
                val subtitleLanguage = prefs.getString("subtitle_language", "").orEmpty()
                if (subtitleLanguage.isNotBlank()) {
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setPreferredTextLanguage(subtitleLanguage).build()
                }
                val resume = if (prefs.getBoolean("resume_playback", true)) getSharedPreferences("playback_resume", MODE_PRIVATE)
                    .getLong(intent.getStringExtra(EXTRA_SUBJECT_ID).orEmpty(), 0L) else 0L
                if (resume > 5_000L) exo.seekTo(resume)
                exo.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            getSharedPreferences("player_settings", MODE_PRIVATE).edit()
                                .putString("last_playback_check", "Playback started successfully").apply()
                        }
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        getSharedPreferences("player_settings", MODE_PRIVATE).edit()
                            .putString("last_playback_check", "Playback failed: ${error.errorCodeName}").apply()
                        Toast.makeText(this@PlayerActivity, "Unable to play this source", Toast.LENGTH_LONG).show()
                    }
                })
                exo.prepare()
                exo.playWhenReady = true
            }
    }

    private fun showTrackMenu(anchor: View, type: Int) {
        val exo = player ?: return
        val popup = PopupMenu(this, anchor)
        if (type == C.TRACK_TYPE_TEXT) {
            popup.menu.add("Subtitles off").setOnMenuItemClickListener {
                exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                true
            }
        }
        val groups = exo.currentTracks.groups.filter { it.type == type }
        var added = false
        groups.forEach { group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val language = format.language?.takeIf { it.isNotBlank() } ?: "und"
                val label = format.label?.takeIf { it.isNotBlank() } ?: language
                popup.menu.add(label).setOnMenuItemClickListener {
                    val builder = exo.trackSelectionParameters.buildUpon()
                    if (type == C.TRACK_TYPE_AUDIO) builder.setPreferredAudioLanguage(language)
                    else builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(language)
                    exo.trackSelectionParameters = builder.build()
                    true
                }
                added = true
            }
        }
        if (!added) popup.menu.add("No tracks available").isEnabled = false
        popup.show()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
            )
        }
    }

    override fun onPause() {
        super.onPause()
        player?.let { exo ->
            val id = intent.getStringExtra(EXTRA_SUBJECT_ID).orEmpty()
            if (id.isNotBlank()) {
                getSharedPreferences("playback_resume", MODE_PRIVATE).edit().putLong(id, exo.currentPosition).apply()
                val item = com.flixora.app.data.MediaItem(
                    intent.getStringExtra(EXTRA_TITLE) ?: "Untitled",
                    intent.getStringExtra(EXTRA_KIND) ?: "Movie",
                    intent.getStringExtra(EXTRA_YEAR) ?: "", "",
                    intent.getStringExtra(EXTRA_POSTER) ?: "", id
                )
                com.flixora.app.data.FlixoraStore(this).recordProgress(
                    item, exo.currentPosition, exo.duration.coerceAtLeast(0L),
                    intent.getIntExtra(EXTRA_SEASON, 0), intent.getIntExtra(EXTRA_EPISODE, 0)
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) return
        playerView.player = null
        player?.release()
        player = null
    }

    companion object {
        const val EXTRA_URL = "com.flixora.player.URL"
        const val EXTRA_HEADERS = "com.flixora.player.HEADERS"
        const val EXTRA_TITLE = "com.flixora.player.TITLE"
        const val EXTRA_SUBTITLE_URL = "com.flixora.player.SUBTITLE_URL"
        const val EXTRA_SUBTITLE_LANGUAGE = "com.flixora.player.SUBTITLE_LANGUAGE"
        const val EXTRA_SUBJECT_ID = "com.flixora.player.SUBJECT_ID"
        const val EXTRA_POSTER = "com.flixora.player.POSTER"
        const val EXTRA_KIND = "com.flixora.player.KIND"
        const val EXTRA_YEAR = "com.flixora.player.YEAR"
        const val EXTRA_SEASON = "com.flixora.player.SEASON"
        const val EXTRA_EPISODE = "com.flixora.player.EPISODE"
    }
}
