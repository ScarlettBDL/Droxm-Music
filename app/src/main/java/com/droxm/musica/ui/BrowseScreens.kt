package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
    fun playlist(id: String) = "pl:$id"
    fun offline(id: String) = "off:$id"
    const val PAGE = "page:"
    /** Una página online; [key] sale de `pageKey`. */
    fun page(key: String) = PAGE + key

    /** [online]: temas de YouTube Music marcados como favoritos; [playlists]: las propias. */
    fun songs(
        detail: String, all: List<Song>, favorites: Set<Long>,
        online: List<Song> = emptyList(),
        playlists: List<com.droxm.musica.data.Playlist> = emptyList(),
    ): List<Song> {
        val key = detail.substringAfter(':')
        return when (detail.substringBefore(':')) {
            "fav" -> (all + online).filter { it.id in favorites }.distinctBy { it.id }
            "off" -> emptyList()
            "pl" -> playlists.firstOrNull { it.id == key }?.songs.orEmpty()
            "artist" -> all.filter { it.artist == key }
            "album" -> all.filter { it.artwork.toString() == key }
            else -> all
        }
    }

    fun title(detail: String, songs: List<Song>): String = when (detail.substringBefore(':')) {
        "fav" -> tr("Favoritos")
        "artist" -> detail.substringAfter(':')
        "album" -> songs.firstOrNull()?.album?.ifEmpty { null } ?: tr("Álbum")
        else -> tr("Canciones")
    }
}

enum class LibrarySource(val label: String) { ONLINE("YouTube Music"), LOCAL("Local"), OFFLINE("Offline") }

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
    offline: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
    local: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    LaunchedEffect(accountName, source) { if (source == LibrarySource.ONLINE) onLoadOnline() }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            ScreenHeader(tr("Biblioteca"), accountName, onAccount)
            Spacer(Modifier.height(8.dp))
            Pills(LibrarySource.entries, source, { tr(it.label) }, onSource)
            Spacer(Modifier.height(8.dp))
        }
        if (source == LibrarySource.LOCAL) {
            local()
        } else if (source == LibrarySource.OFFLINE) {
            offline()
        } else if (accountName == null) {
            item {
                SignInBanner(onAccount)
                Message(tr("Iniciá sesión para ver tus playlists, álbumes y artistas guardados."))
            }
        } else {
            shelfItems(online.data.orEmpty(), actions)
            loadStatus(online.loading, online.error, onRetryOnline)
            // Sin internet no hay biblioteca online: se muestra directamente lo descargado.
            if (online.error != null && online.data.isNullOrEmpty()) offline()
        }
    }
}

