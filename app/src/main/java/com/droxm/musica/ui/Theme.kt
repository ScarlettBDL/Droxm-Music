package com.droxm.musica.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFFC6F36B),
    onPrimary = Color(0xFF172100),
    background = Color(0xFF0E1013),
    onBackground = Color(0xFFF0F2F4),
    surface = Color(0xFF0E1013),
    onSurface = Color(0xFFF0F2F4),
    surfaceVariant = Color(0xFF1B1F25),
    onSurfaceVariant = Color(0xFF9AA3AF),
    surfaceContainer = Color(0xFF15181D),
    secondaryContainer = Color(0xFF2A3518),
    onSecondaryContainer = Color(0xFFC6F36B),
)

@Composable
fun MusicTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = Colors, content = content)
