package com.flixora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flixora.app.data.MediaItem
import com.flixora.app.data.ProviderRegistry
import com.flixora.app.ui.FlixoraTheme

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{FlixoraTheme{Root()}}}
}
@Composable private fun Root(){
 var tab by remember{mutableStateOf("Home")};var chosen by remember{mutableStateOf<MediaItem?>(null)}
 val tabs=listOf("Home","Search","Saved","Downloads","Me")
 Scaffold(containerColor=Color(0xFF080808),bottomBar={NavigationBar(containerColor=Color(0xFF101010)){tabs.forEach{t->
  val ico=when(t){"Home"->Icons.Default.Home;"Search"->Icons.Default.Search;"Saved"->Icons.Default.Bookmark;"Downloads"->Icons.Default.Download;else->Icons.Default.Person}
  NavigationBarItem(selected=tab==t,onClick={tab=t;chosen=null},icon={Icon(ico,null)},label={Text(t,fontSize=10.sp)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Color(0xFFFFC857),selectedTextColor=Color(0xFFFFC857),indicatorColor=Color(0xFF332817),unselectedIconColor=Color.Gray,unselectedTextColor=Color.Gray))
 }}}){pad->Box(Modifier.fillMaxSize().padding(pad)){when{
  chosen!=null->Detail(chosen!!,{chosen=null})
  tab=="Home"->Home{chosen=it}
  tab=="Search"->Search()
  tab=="Saved"->Empty("Saved","Your saved titles will appear here")
  tab=="Downloads"->Empty("Downloads","Your downloads will appear here")
  else->Empty("Me","Profile and app settings")
 }}}
}
private val samples=listOf(MediaItem("The Last Horizon","Movie","2026","Action • Sci-Fi",""),MediaItem("Blue Echo","Series","2026","Drama • Mystery",""),MediaItem("Shadow Protocol","Movie","2025","Thriller",""))
@Composable private fun Home(open:(MediaItem)->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).background(Color(0xFF080808))){
  Row(Modifier.fillMaxWidth().padding(20.dp),verticalAlignment=Alignment.CenterVertically){Text("FLIXORA",color=Color(0xFFFFC857),fontSize=25.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp);Spacer(Modifier.weight(1f));Icon(Icons.Default.Cast,null,tint=Color.White);Spacer(Modifier.width(16.dp));Icon(Icons.Default.NotificationsNone,null,tint=Color.White)}
  Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).background(Color(0xFF17130D),RoundedCornerShape(22.dp)).padding(20.dp)){
   Text("STREAM YOUR WORLD",color=Color(0xFFFFC857),fontSize=11.sp,fontWeight=FontWeight.Bold)
   Text("Discover your next\nfavourite story.",color=Color.White,fontSize=29.sp,lineHeight=34.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=12.dp))
   Button(onClick={open(samples.first())},colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFC857),contentColor=Color.Black)){Icon(Icons.Default.PlayArrow,null);Text("  Watch now")}
  }
  Spacer(Modifier.height(24.dp))
  listOf("New Releases","Trending Now","Movies","Web Series","Continue Watching").forEach{section->
   Text(section,color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=18.dp))
   LazyRow(contentPadding=PaddingValues(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){items(samples){m->
    Column(Modifier.width(132.dp).clickable{open(m)}){
     Box(Modifier.fillMaxWidth().height(184.dp).background(Color(0xFF252525),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.Movie,null,tint=Color.Gray,modifier=Modifier.size(42.dp))}
     Text(m.title,color=Color.White,fontWeight=FontWeight.SemiBold,maxLines=1);Text("${m.year} • ${m.kind}",color=Color.Gray,fontSize=11.sp)
    }
   }};Spacer(Modifier.height(20.dp))
  }
 }
}
@Composable private fun Search(){
 var q by remember{mutableStateOf("")}
 Column(Modifier.fillMaxSize().background(Color(0xFF080808)).padding(18.dp)){
  Text("Search",color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold)
  OutlinedTextField(q,{q=it},Modifier.fillMaxWidth().padding(top=16.dp),placeholder={Text("Searching Flixora")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true)
  Text("Content providers",color=Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=20.dp))
  ProviderRegistry.providers.forEach{Text(it.displayName,color=Color.LightGray,modifier=Modifier.padding(vertical=8.dp))}
 }
}
@Composable private fun Detail(m:MediaItem,back:()->Unit){
 Column(Modifier.fillMaxSize().background(Color(0xFF080808)).verticalScroll(rememberScrollState())){
  Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.ArrowBack,"Back",tint=Color.White,modifier=Modifier.clickable{back()});Text(m.title,color=Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=16.dp))}
  Box(Modifier.fillMaxWidth().height(250.dp).padding(horizontal=16.dp).background(Color(0xFF242424),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.Movie,null,tint=Color.Gray,modifier=Modifier.size(60.dp))}
  Column(Modifier.padding(20.dp)){Text(m.title,color=Color.White,fontSize=27.sp,fontWeight=FontWeight.Bold);Text("${m.year} • ${m.kind} • ${m.genre}",color=Color.Gray);Button(onClick={},modifier=Modifier.fillMaxWidth().padding(top=18.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFC857),contentColor=Color.Black)){Icon(Icons.Default.PlayArrow,null);Text("  Play")};Text("Overview",color=Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=18.dp));Text(m.overview.ifBlank{"Details, seasons, episodes and playback resources."},color=Color.LightGray)}
 }
}
@Composable private fun Empty(title:String,sub:String){Column(Modifier.fillMaxSize().background(Color(0xFF080808)),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text(title,color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold);Text(sub,color=Color.Gray,modifier=Modifier.padding(12.dp))}}
