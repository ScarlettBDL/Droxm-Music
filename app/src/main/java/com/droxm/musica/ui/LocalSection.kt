package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.LibraryState
import com.droxm.musica.data.Song

/**
 * Todo lo que está guardado en el teléfono. El permiso para leer audio se pide
 * recién acá: el resto de la app funciona sin él.
 */
fun LazyListScope.localSection(
    library: LibraryState,
    granted: Boolean,
    filter: String,
    currentId: Long?,
    actions: SongActions,
    playlists: List<com.droxm.musica.data.Playlist>,
    onlineFavorites: List<Song>,
    onNewPlaylist: () -> Unit,
    onFilter: (String) -> Unit,
    onPermission: () -> Unit,
    onSettings: () -> Unit,
    onRescan: () -> Unit,
    onOpen: (String) -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
) {
    // Las playlists propias no dependen del permiso: tienen temas de cualquier origen.
    item {
        SectionTitle(tr("Mis playlists")) {
            if (playlists.isNotEmpty()) {
                val export = rememberPlaylistExport(playlists)
                IconButton(export) { Icon(Icons.Rounded.FileUpload, tr("Exportar")) }
            }
            ImportPlaylistsButton()
            IconButton(onNewPlaylist) { Icon(Icons.Rounded.Add, tr("Nueva playlist")) }
        }
    }
    if (playlists.isEmpty()) {
        item {
            Text(
                tr("Creá una desde el menú de cualquier canción (mantenela apretada) o con el +."),
                Modifier.padding(horizontal = 20.dp), fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    items(playlists, key = { "pl-${it.id}" }) { playlist ->
        LocalLink(playlist.name, playlist.songs.size, playlist.songs.firstOrNull()?.artwork) {
            onOpen(Detail.playlist(playlist.id))
        }
    }
    if (onlineFavorites.isNotEmpty()) {
        item {
            LocalLink(tr("Favoritos de YouTube Music"), onlineFavorites.size, onlineFavorites.first().artwork) {
                onOpen(Detail.FAVORITES)
            }
        }
    }

    if (!granted) {
        item {
            Message(tr("Para mostrar la música de tu celular necesito permiso para leerla.")) {
                Button(onPermission) { Text(tr("Dar permiso")) }
                // Si Android ya no muestra el diálogo, queda activarlo desde Ajustes.
                TextButton(onSettings) { Text(tr("Abrir ajustes")) }
            }
        }
        return
    }
    library.error?.let { error ->
        item { Message(error) { Button(onRescan) { Text(tr("Reintentar")) } } }
    }
    if (library.songs.isEmpty()) {
        item {
            if (library.loading) {
                Message(tr("Buscando música en el celular…"))
            } else {
                Message(tr("No encontré música en el celular.")) {
                    Button(onRescan) { Text(tr("Volver a escanear")) }
                }
            }
        }
        return
    }

    item {
        OutlinedTextField(
            filter, onFilter,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            placeholder = { Text(tr("Buscar en el teléfono")) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (filter.isEmpty()) {
                    IconButton(onRescan) { Icon(Icons.Rounded.Refresh, tr("Volver a escanear")) }
                } else {
                    IconButton({ onFilter("") }) { Icon(Icons.Rounded.Close, tr("Borrar")) }
                }
            },
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
    }

    val needle = filter.trim()
    if (needle.isNotEmpty()) {
        val found = library.songs.filter {
            it.title.contains(needle, true) || it.artist.contains(needle, true) ||
                it.album.contains(needle, true)
        }
        if (found.isEmpty()) item { Message(tr("No hay resultados en el teléfono.")) }
        items(found, key = { it.id }) { song ->
            SongRow(
                song, song.id in library.favorites, actions,
                onClick = { onPlay(found, found.indexOf(song), tr("Música local")) },
                isCurrent = song.id == currentId,
            )
        }
        return
    }

    val liked = (library.songs + onlineFavorites).filter { it.id in library.favorites }.distinctBy { it.id }
    item {
        LocalLink(tr("Canciones"), library.songs.size, library.songs.first().artwork) { onOpen(Detail.ALL) }
        LocalLink(tr("Favoritos"), liked.size, liked.firstOrNull()?.artwork) { onOpen(Detail.FAVORITES) }
    }

    val byId = library.songs.associateBy { it.id }
    val recent = library.history.mapNotNull(byId::get).take(16)
        .ifEmpty { library.songs.sortedByDescending { it.addedAt }.take(16) }
    item {
        SectionTitle(if (library.history.any(byId::containsKey)) tr("Recientes") else tr("Agregados hace poco"))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(recent, key = { it.id }) { song ->
                AlbumCard(
                    song.artwork, song.title, song.artist,
                    onClick = { onPlay(recent, recent.indexOf(song), tr("Recientes")) },
                    modifier = Modifier.width(140.dp),
                    isCurrent = song.id == currentId,
                )
            }
        }
    }

    val albums = library.songs.distinctBy { it.artwork }.sortedBy { it.album.lowercase() }
    item {
        SectionTitle(tr("Álbumes"))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(albums, key = { it.id }) { song ->
                AlbumCard(
                    song.artwork, song.album.ifEmpty { tr("Sin álbum") }, song.artist,
                    onClick = { onOpen(Detail.album(song)) },
                    modifier = Modifier.width(140.dp),
                )
            }
        }
        SectionTitle(tr("Artistas"))
    }

    val artists = library.songs.groupBy { it.artist }
        .toSortedMap(String.CASE_INSENSITIVE_ORDER).entries.toList()
    items(artists, key = { "artist-${it.key}" }) { (name, tracks) ->
        LocalLink(name, tracks.size, tracks.first().artwork) { onOpen(Detail.artist(name)) }
    }
}

@androidx.compose.runtime.Composable
internal fun LocalLink(title: String, count: Int, artwork: Any?, onClick: () -> Unit) {
    TrackRow(artwork, title, if (count == 1) tr("1 canción") else tr("%s canciones", count), onClick) {
        Icon(
            Icons.Rounded.ChevronRight, null,
            Modifier.padding(end = 12.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
