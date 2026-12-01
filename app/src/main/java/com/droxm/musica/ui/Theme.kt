package com.droxm.musica.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFFFA4B64),
    onPrimary = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF8E8E93),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerLow = Color(0xFF161618),
    surfaceContainerHigh = Color(0xFF242426),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color.White,
)

/** Fondo de las barras flotantes. */
val GlassColor = Color(0xF2161618)
val GlassBorder = Color(0x1FFFFFFF)

@Composable
fun MusicTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = Colors) {
        // Define el color de texto e íconos por defecto; sin esto Compose usa negro.
        Surface(
            Modifier.fillMaxSize(),
            color = Colors.background,
            contentColor = Colors.onBackground,
            content = content,
        )
    }
