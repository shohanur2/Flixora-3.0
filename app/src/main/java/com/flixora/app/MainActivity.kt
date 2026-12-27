package com.flixora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.flixora.app.data.MediaItem
import com.flixora.app.ui.FlixoraTheme

private val Bg=Color(0xFF080A10)
private val Panel=Color(0xFF111827)
private val Navy=Color(0xFF17233B)
private val Blue=Color(0xFF65B8F2)
private val Muted=Color(0xFF9AA5B5)

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  window.statusBarColor=android.graphics.Color.rgb(8,10,16);window.navigationBarColor=android.graphics.Color.rgb(8,10,16)
  setContent{FlixoraTheme{CineNovaApp()}}
 }
}
private val demo=listOf(
 MediaItem("Ramam Raghavam (2026)","Movie","2025","Drama",""),
 MediaItem("Ebenezer (2026)","Movie","2026","Mystery",""),
 MediaItem("Family Full House","Movie","2026","Comedy",""),
 MediaItem("Sacred Jewels","Series","2026","Fantasy","")
)
@Composable private fun CineNovaApp(){
 var tab by remember{mutableStateOf("Home")}
 var query by remember{mutableStateOf("")}
 var category by remember{mutableStateOf("Trending")}
 var chosen by remember{mutableStateOf<MediaItem?>(null)}
 Scaffold(containerColor=Bg,bottomBar={
  NavigationBar(containerColor=Color(0xF20D111A),tonalElevation=0.dp){
   listOf("Home","Explore","Vault","Me").forEach{t->
    val icon=when(t){"Home"->Icons.Default.Home;"Explore"->Icons.Default.Explore;"Vault"->Icons.Default.Download;else->Icons.Default.Person}
    NavigationBarItem(selected=tab==t,onClick={tab=t;chosen=null},icon={Icon(icon,null)},label={Text(t,fontSize=11.sp)},
     colors=NavigationBarItemDefaults.colors(selectedIconColor=Color.White,selectedTextColor=Color.White,indicatorColor=Color(0xFF26364F),unselectedIconColor=Muted,unselectedTextColor=Muted))
   }
  }
 }){pad->
  when{
   chosen!=null->Detail(chosen!!){chosen=null}
   tab=="Home"->Home(Modifier.padding(pad),query,{query=it},category,{category=it}){chosen=it}
   tab=="Explore"->Explore(Modifier.padding(pad),query,{query=it}){chosen=it}
   tab=="Vault"->Simple(Modifier.padding(pad),"Vault","Your saved titles and downloads will appear here.")
   else->Simple(Modifier.padding(pad),"Me","Profile and app settings")
  }
 }
}
@Composable private fun Home(modifier:Modifier,q:String,onQ:(String)->Unit,cat:String,onCat:(String)->Unit,open:(MediaItem)->Unit){
 Column(modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())){
  Row(Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
   Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Navy),contentAlignment=Alignment.Center){Text("N",color=Blue,fontSize=29.sp,fontWeight=FontWeight.Black)}
   Spacer(Modifier.width(12.dp))
   OutlinedTextField(q,onQ,Modifier.weight(1f).height(56.dp),placeholder={Text("Search movies, series, anime, drama...",color=Muted,maxLines=1,overflow=TextOverflow.Ellipsis)},trailingIcon={Icon(Icons.Default.Search,null,tint=Color.White)},singleLine=true,shape=RoundedCornerShape(30.dp),colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Blue,unfocusedBorderColor=Color(0xFF34435D),focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedContainerColor=Navy,unfocusedContainerColor=Navy,cursorColor=Blue))
  }
  LazyRow(contentPadding=PaddingValues(horizontal=22.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)){
   items(listOf("Trending","Bangla","Movies","Series","Anime","Drama","Action")){c->
    FilterChip(selected=cat==c,onClick={onCat(c)},label={Text(c,fontWeight=FontWeight.SemiBold)},shape=RoundedCornerShape(24.dp),
     colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color(0xFFF4F5F8),selectedLabelColor=Color(0xFF111827),containerColor=Navy,labelColor=Color(0xFFD5DCE7)))
   }
  }
  Spacer(Modifier.height(16.dp))
  Featured{open(demo[0])}
  Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.Center){repeat(8){i->Box(Modifier.padding(horizontal=4.dp).size(if(i==0)28.dp else 9.dp,8.dp).clip(CircleShape).background(if(i==0)Color.White else Color(0xFF424650)))}}
  Heading("Latest Releases","Released in the last 7 days")
  Posters(demo,open,true)
  Spacer(Modifier.height(18.dp))
  ContinueCard{open(demo[0])}
  Spacer(Modifier.height(24.dp))
  Heading("Trending Movies",null)
  Posters(demo.reversed(),open)
  Spacer(Modifier.height(18.dp))
  Heading("Popular Series",null)
  Posters(demo.filter{it.kind=="Series"}+demo.take(2),open)
  Spacer(Modifier.height(30.dp))
 }
}
@Composable private fun Featured(onPlay:()->Unit){
 Box(Modifier.fillMaxWidth().padding(horizontal=22.dp).height(390.dp).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFF76603C),Color(0xFF252B38),Color(0xFF090C13))))){
  Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x22000000),Color(0xAA000000)))))
  Surface(Modifier.align(Alignment.TopStart).padding(20.dp),color=Color(0xBB171B22),shape=RoundedCornerShape(20.dp)){Text("●  FEATURED",Modifier.padding(horizontal=13.dp,vertical=7.dp),color=Color.White,fontSize=12.sp,letterSpacing=1.5.sp)}
  Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp)){
   Text("King",color=Color.White,fontSize=38.sp,fontWeight=FontWeight.Bold)
   Text("★ 7.0     2026 • Action",color=Color(0xFFE1E4E9),fontSize=16.sp,modifier=Modifier.padding(top=6.dp,bottom=18.dp))
   Row(verticalAlignment=Alignment.CenterVertically){
    Button(onClick=onPlay,modifier=Modifier.weight(1f).height(58.dp),shape=RoundedCornerShape(32.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFF4F5F8),contentColor=Color(0xFF10131A))){Icon(Icons.Default.PlayArrow,null);Text("  Watch Now",fontSize=18.sp,fontWeight=FontWeight.SemiBold)}
    Spacer(Modifier.width(12.dp))
    IconButton(onClick=onPlay,modifier=Modifier.size(58.dp).border(1.dp,Color(0xFF9AA2AF),CircleShape)){Icon(Icons.Default.BookmarkBorder,null,tint=Color.White)}
   }
  }
 }
}
@Composable private fun Heading(title:String,sub:String?){
 Row(Modifier.fillMaxWidth().padding(horizontal=22.dp),verticalAlignment=Alignment.CenterVertically){
  Box(Modifier.width(5.dp).height(34.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF73C7FF),Color(0xFFDB5C78)))))
  Column(Modifier.padding(start=11.dp).weight(1f)){Text(title,color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold);if(sub!=null)Text(sub,color=Muted,fontSize=13.sp)}
  Text("All  ›",color=Color(0xFFDCE4F0),modifier=Modifier.clip(RoundedCornerShape(22.dp)).background(Navy).clickable{}.padding(horizontal=14.dp,vertical=9.dp))
 }
 Spacer(Modifier.height(13.dp))
}
@Composable private fun Posters(items:List<MediaItem>,open:(MediaItem)->Unit,isNew:Boolean=false){
 LazyRow(contentPadding=PaddingValues(horizontal=22.dp),horizontalArrangement=Arrangement.spacedBy(13.dp)){
  items(items){m->Column(Modifier.width(145.dp).clickable{open(m)}){
   Box(Modifier.fillMaxWidth().height(218.dp).clip(RoundedCornerShape(19.dp)).background(Brush.verticalGradient(listOf(Color(0xFF34415A),Color(0xFF141B29))))){
    if(m.posterUrl.isNotBlank())AsyncImage(m.posterUrl,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) else Icon(Icons.Default.Movie,null,tint=Color(0xFF8794A9),modifier=Modifier.align(Alignment.Center).size(42.dp))
    if(isNew)Surface(Modifier.align(Alignment.TopStart).padding(8.dp),color=Color(0xD91A202B),shape=RoundedCornerShape(18.dp)){Text("● NEW",Modifier.padding(horizontal=9.dp,vertical=5.dp),color=Color.White,fontSize=11.sp)}
   }
   Text(m.title,color=Color.White,fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=8.dp))
   Text(m.year+"   HD",color=Muted,fontSize=12.sp)
  }}
 }
}
@Composable private fun ContinueCard(onClick:()->Unit){
 Column(Modifier.padding(horizontal=22.dp).fillMaxWidth().clip(RoundedCornerShape(27.dp)).background(Brush.linearGradient(listOf(Color(0xFF192C51),Color(0xFF101827)))).border(1.dp,Color(0xFF344A70),RoundedCornerShape(27.dp)).padding(17.dp)){
  Text("▏Continue Watching",color=Color.White,fontSize=21.sp,fontWeight=FontWeight.Bold)
  Spacer(Modifier.height(13.dp))
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF0B1425)).clickable{onClick()}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
   Box(Modifier.size(100.dp,76.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF34415A)),contentAlignment=Alignment.Center){Icon(Icons.Default.PlayCircle,null,tint=Color.White,modifier=Modifier.size(36.dp))}
   Column(Modifier.weight(1f).padding(horizontal=12.dp)){Text("King [Hindi][CAM]",color=Color.White,fontSize=17.sp,fontWeight=FontWeight.SemiBold,maxLines=1);Text("1h 42m left",color=Blue,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=5.dp));Spacer(Modifier.height(10.dp));Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0xFF354054))){Box(Modifier.fillMaxWidth(.48f).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFE14D69),Blue))))}}
   Icon(Icons.Default.PlayCircleFilled,null,tint=Color(0xFFE17D9D),modifier=Modifier.size(45.dp))
  }
 }
}
@Composable private fun Explore(modifier:Modifier,q:String,onQ:(String)->Unit,open:(MediaItem)->Unit){
 Column(modifier.fillMaxSize().background(Bg).padding(20.dp)){Text("Explore",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold);OutlinedTextField(q,onQ,Modifier.fillMaxWidth().padding(top=16.dp),placeholder={Text("Search movies, series, anime...")},singleLine=true);Spacer(Modifier.height(20.dp));Posters(demo,open)}
}
@Composable private fun Detail(item:MediaItem,back:()->Unit){
 Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())){
  Row(Modifier.fillMaxWidth().padding(18.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.ArrowBack,"Back",tint=Color.White,modifier=Modifier.clickable{back()});Text(item.title,color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=18.dp))}
  Box(Modifier.fillMaxWidth().height(300.dp).padding(horizontal=18.dp).clip(RoundedCornerShape(24.dp)).background(Navy),contentAlignment=Alignment.Center){Icon(Icons.Default.Movie,null,tint=Muted,modifier=Modifier.size(65.dp))}
  Column(Modifier.padding(20.dp)){Text(item.title,color=Color.White,fontSize=29.sp,fontWeight=FontWeight.Bold);Text(item.year+" • "+item.kind+" • "+item.genre,color=Muted,modifier=Modifier.padding(top=7.dp));Button(onClick={},Modifier.fillMaxWidth().padding(top=20.dp).height(54.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFF3F4F7),contentColor=Bg)){Icon(Icons.Default.PlayArrow,null);Text("  Play",fontSize=17.sp)};Text("Overview",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=22.dp));Text(item.overview.ifBlank{"Synopsis and available seasons will load from the content service."},color=Muted,modifier=Modifier.padding(top=8.dp))}
 }
}
@Composable private fun Simple(modifier:Modifier,title:String,subtitle:String){Column(modifier.fillMaxSize().background(Bg).padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text(title,color=Color.White,fontSize=27.sp,fontWeight=FontWeight.Bold);Text(subtitle,color=Muted,modifier=Modifier.padding(top=10.dp))}}
