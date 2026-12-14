@file:OptIn(ExperimentalMaterial3Api::class)

package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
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
    val openArtist: (Song) -> Unit,
    val openAlbum: (Song) -> Unit,
    val addToQueue: (Song) -> Unit,
    val playlists: List<com.droxm.musica.data.Playlist>,
    val addToPlaylist: (com.droxm.musica.data.Playlist, Song) -> Unit,
    val createPlaylist: (name: String, first: Song?) -> Unit,
    val playNextAll: (List<Song>) -> Unit,
    val addAllToQueue: (List<Song>) -> Unit,
    val savePlaylist: (name: String, songs: List<Song>) -> Unit,
    val addAllToPlaylist: (com.droxm.musica.data.Playlist, List<Song>) -> Unit,
    /** Descarga [chosen]; [collection] es la lista de la que salen (null si ya es del usuario). */
    val downloadAll: (chosen: List<Song>, collection: String?, all: List<Song>) -> Unit,
    val deleteDownload: (Song) -> Unit,
    /** Lleva a la búsqueda para traer playlists o álbumes. */
    val findMore: () -> Unit,
)

/** Los temas online usan ids negativos: no están en la biblioteca del teléfono. */
val Song.isLocal: Boolean get() = id > 0

val Song.artistAndDuration: String
    get() = if (durationMs > 0) "$artist • ${formatTime(durationMs)}" else artist

/** Botón de tres puntos que abre las opciones de un tema. */
@Composable
fun SongMenu(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onRemove: (() -> Unit)? = null,
) {
    var open by remember(song.id) { mutableStateOf(false) }
    IconButton({ open = true }, modifier) {
        Icon(
            if (horizontal) Icons.Rounded.MoreHoriz else Icons.Rounded.MoreVert,
            tr("Más opciones"),
            tint = tint,
        )
    }
    if (open) SongSheet(song, isFavorite, actions, onRemove) { open = false }
}

/** Fila de un tema: se toca para reproducir y se mantiene apretada para ver las opciones. */
@Composable
fun SongRow(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    onClick: () -> Unit,
    isCurrent: Boolean = false,
    onRemove: (() -> Unit)? = null,
) {
    var held by remember(song.id) { mutableStateOf(false) }
    TrackRow(
        song.artwork, song.title, song.artistAndDuration,
        onClick = onClick,
        onLongClick = { held = true },
        isCurrent = isCurrent,
        downloaded = isDownloaded(song.uri.takeIf { it.scheme == "droxm-stream" }?.lastPathSegment),
    ) { SongMenu(song, isFavorite, actions, onRemove = onRemove) }
    if (held) SongSheet(song, isFavorite, actions, onRemove) { held = false }
}
