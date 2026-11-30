package com.droxm.musica.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.droxm.musica.MusicViewModel
import com.droxm.musica.PlayerState
import com.droxm.musica.data.Song

@Composable
fun MiniPlayer(song: Song, state: PlayerState, vm: MusicViewModel, onOpen: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.clickable(onClick = onOpen)) {
            LinearProgressIndicator(
                progress = {
                    if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
                },
                modifier = Modifier.fillMaxWidth().height(2.dp),
            )
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.artwork, Modifier.size(44.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(vm::togglePlay) {
                    Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play o pausa")
                }
                IconButton(vm::next) { Icon(Icons.Rounded.SkipNext, "Siguiente") }
            }
        }
    }
}

@Composable
fun NowPlaying(
    song: Song,
    state: PlayerState,
    isFavorite: Boolean,
    vm: MusicViewModel,
    onClose: () -> Unit,
) {
    // Mientras se arrastra, el slider no sigue la posición real.
    var drag by remember(song.id) { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1).toFloat()

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth()) {
                IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Cerrar") }
            }
            Spacer(Modifier.height(16.dp))
            Artwork(song.artwork, Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f))
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    )
                    Text(song.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FavoriteButton(isFavorite) { vm.toggleFavorite(song.id) }
            }
            Spacer(Modifier.height(16.dp))
            Slider(
                value = drag ?: state.positionMs.toFloat().coerceIn(0f, duration),
                onValueChange = { drag = it },
                onValueChangeFinished = {
                    drag?.let { vm.seekTo(it.toLong()) }
                    drag = null
                },
                valueRange = 0f..duration,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(drag?.toLong() ?: state.positionMs), style = MaterialTheme.typography.labelMedium)
                Text(formatTime(state.durationMs), style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(vm::toggleShuffle) {
                    Icon(Icons.Rounded.Shuffle, "Aleatorio", tint = activeTint(state.shuffle))
                }
                IconButton(vm::previous) { Icon(Icons.Rounded.SkipPrevious, "Anterior", Modifier.size(36.dp)) }
                FilledIconButton(vm::togglePlay, Modifier.size(72.dp)) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "Play o pausa", Modifier.size(40.dp),
                    )
                }
                IconButton(vm::next) { Icon(Icons.Rounded.SkipNext, "Siguiente", Modifier.size(36.dp)) }
                IconButton(vm::cycleRepeat) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        "Repetir",
                        tint = activeTint(state.repeatMode != Player.REPEAT_MODE_OFF),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun activeTint(active: Boolean): Color =
    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
