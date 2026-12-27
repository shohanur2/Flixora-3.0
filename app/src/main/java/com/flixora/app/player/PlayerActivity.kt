package com.flixora.app.player

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@UnstableApi
class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView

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
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(playerView, FrameLayout.LayoutParams(-1, -1))
        })

        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "Playback source unavailable", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        @Suppress("DEPRECATION")
        val headers = intent.getSerializableExtra(EXTRA_HEADERS) as? HashMap<String, String> ?: hashMapOf()
        val userAgent = headers.remove("User-Agent") ?: "FLIXORA/3.0 Android"
        val dataSource = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(headers)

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
                            .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT).build()
                    ))
                }
                exo.setMediaItem(mediaBuilder.build())
                val resume = getSharedPreferences("playback_resume", MODE_PRIVATE)
                    .getLong(intent.getStringExtra(EXTRA_SUBJECT_ID).orEmpty(), 0L)
                if (resume > 5_000L) exo.seekTo(resume)
                exo.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Toast.makeText(this@PlayerActivity, "Unable to play this source", Toast.LENGTH_LONG).show()
                    }
                })
                exo.setSeekBackIncrementMs(10_000L)
                exo.setSeekForwardIncrementMs(10_000L)
                exo.prepare()
                exo.playWhenReady = true
            }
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