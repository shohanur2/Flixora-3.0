package com.flixora.app.ui
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
private val cineNovaColors=darkColorScheme(primary=Color(0xFF65B8F2),secondary=Color(0xFF8BA9D8),tertiary=Color(0xFFE17D9D),background=Color(0xFF080A10),surface=Color(0xFF111827),onPrimary=Color(0xFF07111D),onBackground=Color(0xFFF4F6FA),onSurface=Color(0xFFF4F6FA))
@Composable fun FlixoraTheme(content:@Composable ()->Unit){MaterialTheme(colorScheme=cineNovaColors,content=content)}
