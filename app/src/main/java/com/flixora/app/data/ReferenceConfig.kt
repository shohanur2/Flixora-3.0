package com.flixora.app.data

data class ReferenceConfig(
 val latestVersionCode:Int=0,
 val latestVersionName:String="",
 val forceUpdate:Boolean=false,
 val maintenanceMode:Boolean=false,
 val defaultSource:String="",
 val homeLayoutOrder:List<String> = emptyList(),
 val hiddenHomeSections:List<String> = emptyList(),
 val hotPatch:HotPatchConfig=HotPatchConfig()
)
data class HotPatchConfig(
 val movieBoxHosts:List<String> = emptyList(),
 val movieBoxH5SecHeader:String="",
 val movieBoxThiefHeader:String="",
 val hdHub4uDomain:String="",
 val movieLinkBdDomain:String="",
 val ffmpegAudioMode:String="auto",
 val enableTrailerButton:Boolean=true,
 val enableSceneGallery:Boolean=true,
 val enableEpisodeBadges:Boolean=true
)
