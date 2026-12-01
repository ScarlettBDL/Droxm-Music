// Disposición inspirada en BitChord (https://github.com/kushagrasinghx/BitChord), GPL-3.0.
package com.droxm.musica.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.Load
import com.droxm.musica.SearchState
import com.droxm.musica.data.DownloadState
import com.droxm.musica.data.ExplorePage
import com.droxm.musica.data.OnlineSong
import com.droxm.musica.data.SearchFilter

class SearchActions(
    val setQuery: (String) -> Unit,
    val submit: (String) -> Unit,
    val setFilter: (SearchFilter) -> Unit,
    val retry: () -> Unit,
    val remember: (String) -> Unit,
    val forget: (String) -> Unit,
    val loadExplore: () -> Unit,
    val download: (OnlineSong) -> Unit,
)

/**
 * El campo queda fijo arriba. Vacío muestra las búsquedas recientes y las categorías;
 * con texto, sugerencias mientras se escribe y los resultados separados por tipo.
 */
@Composable
fun SearchScreen(
    state: SearchState,
    explore: Load<ExplorePage>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: CatalogActions,
    search: SearchActions,
    downloads: Map<String, DownloadState>,
) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    // El teclado tapa la barra de pestañas: se cierra al confirmar, tocar o deslizar.
    val dismissKeyboard = {
        keyboard?.hide()
        focus.clearFocus()
    }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) dismissKeyboard() }
    val needle = state.query.trim()
    LaunchedEffect(needle.isEmpty()) { if (needle.isEmpty()) search.loadExplore() }
    // Cada búsqueda o filtro nuevo arranca desde arriba.
    var shownFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.answeredQuery, state.filter) {
        val now = "${state.answeredQuery}|${state.filter}"
        if (shownFor != now) {
            shownFor = now
            listState.scrollToItem(0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchField(
            state.query,
            onChange = search.setQuery,
            onSubmit = {
                dismissKeyboard()
                search.submit(state.query)
            },
            onFocus = { focused = it },
        )
        if (needle.isNotEmpty()) {
            Pills(
                SearchFilter.entries, state.filter, { it.label }, search.setFilter,
                Modifier.padding(bottom = 6.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState, contentPadding = contentPadding) {
            if (needle.isEmpty()) {
                if (state.recent.isNotEmpty()) {
                    item { SectionTitle("Búsquedas recientes") }
                    items(state.recent, key = { "recent-$it" }) { query ->
                        QueryRow(Icons.Rounded.History, query, onClick = {
                            dismissKeyboard()
                            search.submit(query)
                        }) {
                            IconButton({ search.forget(query) }) {
                                Icon(
                                    Icons.Rounded.Close, "Quitar de recientes",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                explore.data?.moods?.forEach { section ->
                    item { SectionTitle(section.title) }
                    moodGrid(section.moods, actions)
                }
                loadStatus(explore.loading, explore.error, search.loadExplore)
                return@LazyColumn
            }
            if (focused) {
                items(state.suggestions.take(4), key = { "suggestion-$it" }) { suggestion ->
                    QueryRow(Icons.Rounded.Search, suggestion, onClick = {
                        dismissKeyboard()
                        search.submit(suggestion)
                    })
                }
            }
            if (state.loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) }
            }
            state.error?.let { error ->
                item { Message(error) { Button(search.retry) { Text("Reintentar") } } }
            }
            if (!state.loading && state.answeredQuery == needle && state.shelves.isEmpty()) {
                item { Message("No encontré resultados.") }
            }
            state.shelves.forEach { shelf ->
                if (shelf.title.isNotEmpty()) item { SectionTitle(shelf.title) }
                items(shelf.items) { item ->
                    CatalogRow(
                        item, shelf.items, "Búsqueda", actions,
                        onTapped = {
                            dismissKeyboard()
                            search.remember(state.query)
                        },
                    ) { song -> DownloadButton(downloads[song.videoId]) { search.download(song) } }
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value, onChange,
            Modifier.weight(1f).padding(horizontal = 10.dp)
                .onFocusChanged { onFocus(it.isFocused) },
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            "Qué querés escuchar",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
        if (value.isNotEmpty()) {
            IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, "Borrar búsqueda") }
        }
    }
}

@Composable
private fun QueryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text, Modifier.weight(1f).padding(horizontal = 14.dp),
            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        trailing()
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
