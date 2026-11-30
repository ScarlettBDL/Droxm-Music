package com.droxm.musica.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.droxm.musica.data.Song

/** Listas que se abren por encima de una pestaña. Se guardan como texto "tipo:clave". */
object Detail {
    const val ALL = "all:"
    const val FAVORITES = "fav:"
    fun artist(name: String) = "artist:$name"
    fun album(song: Song) = "album:${song.artwork}"

    fun songs(detail: String, all: List<Song>, favorites: Set<Long>): List<Song> {
        val key = detail.substringAfter(':')
        return when (detail.substringBefore(':')) {
            "fav" -> all.filter { it.id in favorites }
            "artist" -> all.filter { it.artist == key }
            "album" -> all.filter { it.artwork.toString() == key }
            else -> all
        }
    }

    fun title(detail: String, songs: List<Song>): String = when (detail.substringBefore(':')) {
        "fav" -> "Favoritos"
        "artist" -> detail.substringAfter(':')
        "album" -> songs.firstOrNull()?.album?.ifEmpty { null } ?: "Álbum"
        else -> "Canciones"
    }
}

/** Álbumes de la biblioteca, en una grilla de dos columnas. */
@Composable
fun ExploreScreen(
    songs: List<Song>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
) {
    val albums = remember(songs) {
        songs.distinctBy { it.artwork }.sortedBy { it.album.lowercase() }.chunked(2)
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            Spacer(Modifier.height(72.dp))
            ScreenTitle("Explorar")
            SectionTitle("Álbumes")
        }
        if (albums.isEmpty()) item { Message("No encontré música en el celular.") }
        items(albums, key = { it.first().id }) { pair ->
            Row(
                Modifier.padding(horizontal = 20.dp).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pair.forEach { song ->
                    AlbumCard(
                        song.artwork, song.album.ifEmpty { "Sin álbum" }, song.artist,
                        onClick = { onOpen(Detail.album(song)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun LibraryScreen(
    songs: List<Song>,
    favorites: Set<Long>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
) {
    val artists = remember(songs) {
        songs.groupBy { it.artist }.toSortedMap(String.CASE_INSENSITIVE_ORDER).entries.toList()
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            Spacer(Modifier.height(72.dp))
            ScreenTitle("Biblioteca")
            Spacer(Modifier.height(16.dp))
            LibraryLink("Canciones", songs.size, songs.firstOrNull()?.artwork) { onOpen(Detail.ALL) }
            val liked = songs.filter { it.id in favorites }
            LibraryLink("Favoritos", liked.size, liked.firstOrNull()?.artwork) { onOpen(Detail.FAVORITES) }
            SectionTitle("Artistas")
        }
        items(artists, key = { it.key }) { (name, tracks) ->
            LibraryLink(name, tracks.size, tracks.first().artwork) { onOpen(Detail.artist(name)) }
        }
    }
}

@Composable
private fun LibraryLink(title: String, count: Int, artwork: Any?, onClick: () -> Unit) {
    TrackRow(artwork, title, if (count == 1) "1 canción" else "$count canciones", onClick) {
        Icon(
            Icons.Rounded.ChevronRight, null,
            Modifier.padding(end = 12.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun DetailScreen(
    title: String,
    songs: List<Song>,
    favorites: Set<Long>,
    currentId: Long?,
    contentPadding: PaddingValues,
    actions: SongActions,
    onBack: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            IconButton(onBack, Modifier.padding(8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver")
            }
            ScreenTitle(title)
            Spacer(Modifier.height(16.dp))
        }
        if (songs.isEmpty()) item { Message("Esta lista está vacía.") }
        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
            TrackRow(
                song.artwork, song.title, song.artist,
                onClick = { onPlay(songs, index, title) },
                isCurrent = song.id == currentId,
            ) { SongMenu(song, song.id in favorites, actions) }
        }
    }
}
