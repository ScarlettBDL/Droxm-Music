package com.droxm.musica.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.droxm.musica.Load
import com.droxm.musica.data.Shelf
import com.droxm.musica.data.Song

/** Listas locales que se abren desde "Local". Se guardan como texto "tipo:clave". */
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

enum class LibrarySource(val label: String) { ONLINE("YouTube Music"), LOCAL("Local") }

/**
 * La biblioteca separa la cuenta de YouTube Music de la música del teléfono.
 * Los archivos locales solo aparecen del lado "Local", que dibuja [local].
 */
@Composable
fun LibraryScreen(
    source: LibrarySource,
    onSource: (LibrarySource) -> Unit,
    online: Load<List<Shelf>>,
    accountName: String?,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: CatalogActions,
    onAccount: () -> Unit,
    onLoadOnline: () -> Unit,
    onRetryOnline: () -> Unit,
    local: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    LaunchedEffect(accountName, source) { if (source == LibrarySource.ONLINE) onLoadOnline() }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            ScreenHeader("Biblioteca", accountName, onAccount)
            Spacer(Modifier.height(8.dp))
            Pills(LibrarySource.entries, source, { it.label }, onSource)
            Spacer(Modifier.height(8.dp))
        }
        if (source == LibrarySource.LOCAL) {
            local()
        } else if (accountName == null) {
            item {
                SignInBanner(onAccount)
                Message("Iniciá sesión para ver tus playlists, álbumes y artistas guardados.")
            }
        } else {
            item {
                LinkRow(Icons.Rounded.Favorite, "Canciones que te gustan") { actions.openPage("VLLM", null) }
                LinkRow(Icons.Rounded.History, "Historial") { actions.openPage("FEmusic_history", null) }
            }
            shelfItems(online.data.orEmpty(), actions)
            loadStatus(online.loading, online.error, onRetryOnline)
        }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(Icons.Rounded.ChevronRight, null) },
        modifier = Modifier.padding(horizontal = 4.dp).clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    )
}
