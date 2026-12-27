package com.flixora.app.ui
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
private val colors=darkColorScheme(primary=Color(0xFFFFC857),secondary=Color(0xFFD9A441),background=Color(0xFF080808),surface=Color(0xFF101010),onPrimary=Color.Black)
@Composable fun FlixoraTheme(content:@Composable ()->Unit){MaterialTheme(colorScheme=colors,content=content)}
