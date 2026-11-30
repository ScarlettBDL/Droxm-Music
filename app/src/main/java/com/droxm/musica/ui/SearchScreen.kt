package com.droxm.musica.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.droxm.musica.SearchState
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
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
) {
    var online by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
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
            Spacer(Modifier.height(72.dp))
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
                FilterChip(online, { online = true }, { Text("YouTube Music") })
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
            item { Message("No hay resultados en YouTube Music.") }
        }
        items(state.results, key = { it.videoId }) { song ->
            TrackRow(song.artworkUrl, song.title, song.subtitle, onClick = { openInYouTubeMusic(context, song) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew, "Abrir en YouTube Music",
                    Modifier.padding(horizontal = 12.dp).size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun openInYouTubeMusic(context: Context, song: OnlineSong) {
    val uri = Uri.parse("https://music.youtube.com/watch")
        .buildUpon().appendQueryParameter("v", song.videoId).build()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No hay una app para abrir el enlace.", Toast.LENGTH_SHORT).show()
    }
}
