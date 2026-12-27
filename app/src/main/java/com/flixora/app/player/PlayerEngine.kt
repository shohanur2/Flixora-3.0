package com.flixora.app.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.flixora.app.data.PlaybackResource
import com.flixora.app.data.MediaItem as AppMediaItem

@UnstableApi
object PlayerEngine {
    fun create(context: Context): ExoPlayer =
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
                )
            ).build()

    fun play(player: ExoPlayer, resource: PlaybackResource) {
        val subtitles = resource.subtitles.map { subtitle ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(if (subtitle.format.equals("vtt", true)) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP)
                .setLanguage(subtitle.language)
                .build()
        }
        val item = MediaItem.Builder().setUri(resource.url).setSubtitleConfigurations(subtitles).build()
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
    }

    fun launch(context: Context, resource: PlaybackResource, title: String = "FLIXORA", historyItem: AppMediaItem? = null, season: Int = 0, episode: Int = 0) {
        val intent = Intent(context, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, resource.url)
            putExtra(PlayerActivity.EXTRA_HEADERS, HashMap(resource.headers))
            putExtra(PlayerActivity.EXTRA_TITLE, title)
            historyItem?.let {
                putExtra(PlayerActivity.EXTRA_SUBJECT_ID, it.id)
                putExtra(PlayerActivity.EXTRA_POSTER, it.posterUrl)
                putExtra(PlayerActivity.EXTRA_KIND, it.kind)
                putExtra(PlayerActivity.EXTRA_YEAR, it.year)
                putExtra(PlayerActivity.EXTRA_SEASON, season)
                putExtra(PlayerActivity.EXTRA_EPISODE, episode)
            }
            resource.subtitles.firstOrNull()?.let {
                putExtra(PlayerActivity.EXTRA_SUBTITLE_URL, it.url)
                putExtra(PlayerActivity.EXTRA_SUBTITLE_LANGUAGE, it.language)
            }
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}