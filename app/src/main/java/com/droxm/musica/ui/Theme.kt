package com.droxm.musica.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
fun MusicTheme(content: @Composable () -> Unit) {
    val index by com.droxm.musica.data.Prefs.accent.collectAsStateWithLifecycle()
    val accent = com.droxm.musica.data.Prefs.ACCENTS[index.coerceIn(0, com.droxm.musica.data.Prefs.ACCENTS.lastIndex)].color
    val scheme = remember(accent) {
        Colors.copy(primary = accent, onPrimary = if (accent.luminance() > 0.6f) Color.Black else Color.White)
    }
    MaterialTheme(colorScheme = scheme) {
        // Define el color de texto e íconos por defecto; sin esto Compose usa negro.
        Surface(
            Modifier.fillMaxSize(),
            color = Colors.background,
            contentColor = Colors.onBackground,
            content = content,
        )
    }
}
