package com.droxm.musica.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.droxm.musica.SearchState
import com.droxm.musica.data.DownloadState
import com.droxm.musica.data.OnlineSong
import com.droxm.musica.data.Song

@Composable
fun SearchScreen(
    state: SearchState,
    songs: List<Song>,
    favorites: Set<Long>,
    currentId: Long?,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: SongActions,
    downloads: Map<String, DownloadState>,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
    onPlayOnline: (results: List<OnlineSong>, index: Int, from: String) -> Unit,
    onDownload: (OnlineSong) -> Unit,
) {
    var online by rememberSaveable { mutableStateOf(true) }
    val focus = LocalFocusManager.current
    val needle = state.query.trim()
    val local = remember(songs, needle) {
        if (needle.isEmpty()) emptyList() else songs.filter {
            it.title.contains(needle, true) || it.artist.contains(needle, true) ||
                it.album.contains(needle, true)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            Spacer(Modifier.height(8.dp))
            ScreenTitle("Buscar")
            TextField(
                value = state.query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                placeholder = { Text("Canciones, artistas o álbumes") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton({ onQuery("") }) { Icon(Icons.Rounded.Close, "Borrar búsqueda") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(online, { online = true }, { Text("Online") })
                FilterChip(!online, { online = false }, { Text("En el teléfono") })
            }
            Spacer(Modifier.height(8.dp))
        }
        if (needle.isEmpty()) {
            return@LazyColumn
        }
        if (!online) {
            if (local.isEmpty()) item { Message("No hay resultados en el teléfono.") }
            itemsIndexed(local, key = { _, song -> song.id }) { index, song ->
                TrackRow(
                    song.artwork, song.title, song.artist,
                    onClick = { onPlay(local, index, "Búsqueda") },
                    isCurrent = song.id == currentId,
                ) { SongMenu(song, song.id in favorites, actions) }
            }
            return@LazyColumn
        }
        if (state.loading) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) }
        }
        state.error?.let { error ->
            item { Message(error) { Button(onRetry) { Text("Reintentar") } } }
        }
        if (!state.loading && state.answeredQuery == needle && state.results.isEmpty()) {
            item { Message("No hay resultados online.") }
        }
        itemsIndexed(state.results, key = { _, song -> song.videoId }) { index, song ->
            TrackRow(
                song.artworkUrl, song.title, song.subtitle,
                onClick = { onPlayOnline(state.results, index, "Búsqueda online") },
            ) {
                DownloadButton(downloads[song.videoId]) { onDownload(song) }
            }
        }
    }
}

/** Estado de descarga del tema: bajar, progreso, listo o reintentar. */
@Composable
private fun DownloadButton(state: DownloadState?, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    when (state) {
        is DownloadState.Running -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { state.fraction },
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
            )
        }
        DownloadState.Queued -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        DownloadState.Done -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.DownloadDone, "Descargado", Modifier.size(22.dp), tint = tint)
        }
        is DownloadState.Failed -> IconButton(onClick) {
            Icon(
                Icons.Rounded.Refresh, "Reintentar descarga",
                tint = MaterialTheme.colorScheme.error,
            )
        }
        null -> IconButton(onClick) {
            Icon(Icons.Rounded.Download, "Descargar", tint = tint)
        }
    }
}
