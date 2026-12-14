package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.data.OfflineIndex
import com.droxm.musica.data.Playlist
import com.droxm.musica.data.Song

/**
 * Los temas online que el reproductor ya bajó entero a la caché: se ven y se tocan igual que
 * cualquier otro tema, y suenan sin conexión.
 */
fun LazyListScope.offlineSection(
    state: OfflineIndex.State,
    favorites: Set<Long>,
    filter: String,
    currentId: Long?,
    actions: SongActions,
    playlists: List<Playlist>,
    onOpen: (String) -> Unit,
    onFilter: (String) -> Unit,
    onClear: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
) {
    if (playlists.isNotEmpty()) {
        item { SectionTitle(tr("Playlists descargadas")) }
        items(playlists, key = { "offpl-${it.id}" }) { playlist ->
            LocalLink(playlist.name, playlist.songs.size, playlist.songs.firstOrNull()?.artwork) {
                onOpen(Detail.offline(playlist.id))
            }
        }
        item { SectionTitle(tr("Canciones")) }
    }
    if (state.songs.isEmpty()) {
        item {
            Message(
                tr("Todavía no hay temas guardados. Los temas que descargás o escuchás completos quedan acá y suenan sin conexión."),
            )
        }
        return
    }
    val size = "%.0f MB".format(state.bytes / (1024.0 * 1024.0))
    val count = state.songs.size
    item {
        Text(
            "${if (count == 1) tr("1 canción") else tr("%s canciones", count)}",
            Modifier.padding(horizontal = 20.dp),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        var confirm by rememberSaveable { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button({ onPlay(state.songs, 0, "Offline") }) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(4.dp))
                Text(tr("Reproducir"))
            }
            FilledTonalButton({
                val shuffled = state.songs.shuffled()
                onPlay(shuffled, 0, "Offline")
            }) {
                Icon(Icons.Rounded.Shuffle, null)
                Spacer(Modifier.width(4.dp))
                Text(tr("Aleatorio"))
            }
            Spacer(Modifier.weight(1f))
            IconButton({ confirm = true }) { Icon(Icons.Rounded.DeleteSweep, tr("Vaciar")) }
        }
        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text(tr("¿Vaciar Offline?")) },
                text = { Text(tr("Se borra el audio guardado al escuchar (%s). Las descargas no se tocan.", size)) },
                confirmButton = {
                    TextButton({ confirm = false; onClear() }) { Text(tr("Vaciar")) }
                },
                dismissButton = { TextButton({ confirm = false }) { Text(tr("Cancelar")) } },
            )
        }
        OutlinedTextField(
            filter, onFilter,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            placeholder = { Text(tr("Buscar en Offline")) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (filter.isNotEmpty()) IconButton({ onFilter("") }) { Icon(Icons.Rounded.Close, tr("Borrar")) }
            },
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
    }
    val needle = filter.trim()
    val shown = if (needle.isEmpty()) state.songs else state.songs.filter {
        it.title.contains(needle, true) || it.artist.contains(needle, true) || it.album.contains(needle, true)
    }
    if (shown.isEmpty()) item { Message(tr("No hay resultados en Offline.")) }
    items(shown, key = { "off-${it.id}" }) { song ->
        SongRow(
            song, song.id in favorites, actions,
            onClick = { onPlay(shown, shown.indexOf(song), "Offline") },
            isCurrent = song.id == currentId,
        )
    }
}
