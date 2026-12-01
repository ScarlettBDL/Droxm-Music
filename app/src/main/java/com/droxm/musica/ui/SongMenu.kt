@file:OptIn(ExperimentalMaterial3Api::class)

package com.droxm.musica.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.data.Song

class SongActions(
    val toggleFavorite: (Song) -> Unit,
    val playNext: (Song) -> Unit,
    val openArtist: (String) -> Unit,
    val openAlbum: (Song) -> Unit,
)

/** Los temas online usan ids negativos: no están en la biblioteca del teléfono. */
val Song.isLocal: Boolean get() = id > 0

/** Botón de tres puntos que abre las opciones de un tema. */
@Composable
fun SongMenu(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    var open by remember(song.id) { mutableStateOf(false) }
    IconButton({ open = true }, modifier) {
        Icon(
            if (horizontal) Icons.Rounded.MoreHoriz else Icons.Rounded.MoreVert,
            "Más opciones",
            tint = tint,
        )
    }
    if (open) SongSheet(song, isFavorite, actions) { open = false }
}

/** Fila de un tema: se toca para reproducir y se mantiene apretada para ver las opciones. */
@Composable
fun SongRow(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    onClick: () -> Unit,
    isCurrent: Boolean = false,
) {
    var held by remember(song.id) { mutableStateOf(false) }
    TrackRow(
        song.artwork, song.title, song.artist,
        onClick = onClick,
        onLongClick = { held = true },
        isCurrent = isCurrent,
    ) { SongMenu(song, isFavorite, actions) }
    if (held) SongSheet(song, isFavorite, actions) { held = false }
}

/** Panel inferior con el tema arriba y una acción por fila. */
@Composable
fun SongSheet(song: Song, isFavorite: Boolean, actions: SongActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(song.artwork, Modifier.size(52.dp))
                TitleBlock(song.title, song.artist, Modifier.weight(1f).padding(start = 14.dp))
            }
            HorizontalDivider(Modifier.padding(top = 6.dp), 0.5.dp, GlassBorder)

            @Composable
            fun row(icon: ImageVector, label: String, action: () -> Unit) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            action()
                        }
                        .padding(horizontal = 22.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, Modifier.size(22.dp))
                    Text(label, Modifier.padding(start = 18.dp), fontSize = 16.sp)
                }
            }

            row(Icons.AutoMirrored.Rounded.PlaylistPlay, "Reproducir a continuación") { actions.playNext(song) }
            // Favoritos, artista y álbum solo existen para la música del teléfono.
            if (song.isLocal) {
                row(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                ) { actions.toggleFavorite(song) }
                row(Icons.Rounded.Person, "Ir al artista") { actions.openArtist(song.artist) }
                row(Icons.Rounded.Album, "Ir al álbum") { actions.openAlbum(song) }
            }
        }
    }
}
