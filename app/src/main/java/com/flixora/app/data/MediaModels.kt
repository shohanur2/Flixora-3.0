package com.flixora.app.data

data class MediaItem(val title:String,val kind:String,val year:String,val genre:String,val posterUrl:String,val id:String="",val overview:String="",val seasons:List<Season> = emptyList(),val backdropUrl:String="",val detailPath:String="",val subjectType:Int=1)
data class Season(val number:Int,val episodes:List<Episode>)
data class Episode(val number:Int,val title:String,val id:String="")
data class PlaybackResource(val providerId:String,val label:String,val quality:String,val url:String,val headers:Map<String,String> = emptyMap(),val subtitles:List<SubtitleTrack> = emptyList())
data class SubtitleTrack(val language:String,val url:String,val format:String="srt")
