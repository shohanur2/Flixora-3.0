package com.flixora.app.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.flixora.app.data.PlaybackResource

@UnstableApi
object PlayerEngine {
 fun create(context:Context):ExoPlayer = ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true))).build()
 fun play(player:ExoPlayer,resource:PlaybackResource) {
  val item=MediaItem.Builder().setUri(resource.url).apply {
   resource.subtitles.forEach { s -> addSubtitleConfiguration(MediaItem.SubtitleConfiguration.Builder(Uri.parse(s.url)).setMimeType(if(s.format.equals("vtt",true)) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP).setLanguage(s.language).build()) }
  }.build()
  player.setMediaItem(item); player.prepare(); player.playWhenReady=true
 }
}
