package com.flixora.app.data

interface ContentProvider {
 val id:String
 val displayName:String
 suspend fun search(query:String):List<MediaItem>
 suspend fun details(item:MediaItem):MediaItem
 suspend fun resources(item:MediaItem,season:Int?=null,episode:Int?=null):List<PlaybackResource>
}
data class ProviderDescriptor(val id:String,val displayName:String,val endpointVerified:Boolean)
object ProviderRegistry {
 // Candidate endpoint hosts recovered from the supplied reference package; verify live protocol before enabling.
 val endpointFamilies = listOf("https://api.inmoviebox.com","https://api3.aoneroom.com","https://api4.aoneroom.com","https://api4sg.aoneroom.com","https://api5.aoneroom.com","https://api6.aoneroom.com","https://h5-api.aoneroom.com","https://movieboxhd.net","https://play.watchcdn1.space")
 val providers = listOf(ProviderDescriptor("moviebox","MovieBox",false),ProviderDescriptor("movielinkbd","MovieLinkBD",false),ProviderDescriptor("hdhub4u","HDHub4u",false),ProviderDescriptor("hubdrive","Hubdrive",false),ProviderDescriptor("pixeldrain","Pixeldrain",false))
}
