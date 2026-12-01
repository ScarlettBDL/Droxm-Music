package com.droxm.musica.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.Load
import com.droxm.musica.data.CatalogPage
import com.droxm.musica.data.ItemKind

/** Página online de un artista, un álbum, una playlist o una categoría. */
@Composable
fun CatalogScreen(
    state: Load<CatalogPage>?,
    contentPadding: PaddingValues,
    actions: CatalogActions,
    onBack: () -> Unit,
    onLoad: () -> Unit,
    onRetry: () -> Unit,
) {
    LaunchedEffect(state == null) { onLoad() }
    val listState = rememberLazyListState()
    val page = state?.data
    val collapsed by rememberScrolledPast(listState, if (page?.artworkUrl == null) 40.dp else 260.dp)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            if (page != null) pageContent(page, actions)
            if (page == null) item { Spacer(Modifier.statusBarsPadding().height(60.dp)) }
            loadStatus(state == null || state.loading, state?.error, onRetry)
        }
        CollapsingBar(page?.title.orEmpty(), collapsed, onBack = onBack)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.pageContent(
    page: CatalogPage,
    actions: CatalogActions,
) {
    // En un artista, "reproducir" usa su estante de canciones principales.
    val playable = page.tracks.ifEmpty {
        if (!page.isArtist) emptyList()
        else page.shelves.firstOrNull { it.asList }?.items.orEmpty()
    }.mapNotNull { it.toOnlineSong() }

    item {
        when {
            page.artworkUrl == null -> Column(Modifier.statusBarsPadding().padding(top = 60.dp)) {
                ScreenTitle(page.title)
            }
            page.isArtist -> BleedHeader(page.artworkUrl, page.title, page.detail)
            else -> SleeveHeader(
                page.artworkUrl, page.title, page.subtitle.ifEmpty { null }, page.detail, onCredit = null,
            )
        }
        if (playable.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ActionPill(
                    Icons.Rounded.PlayArrow, "Reproducir", true,
                    { actions.play(playable, 0, page.title) }, Modifier.weight(1f),
                )
                ActionPill(
                    Icons.Rounded.Shuffle, "Aleatorio", false,
                    { actions.play(playable.shuffled(), 0, page.title) }, Modifier.weight(1f),
                )
            }
        }
    }
    itemsIndexed(page.tracks, key = { index, track -> "$index-${track.key}" }) { _, track ->
        CatalogRow(track, page.tracks, page.title, actions)
    }
    // Las páginas de "ver todo" son una sola grilla: se muestran en dos columnas.
    val only = page.shelves.singleOrNull()
    if (page.tracks.isEmpty() && only != null && only.items.none { it.kind == ItemKind.SONG }) {
        if (only.title.isNotEmpty() && only.title != page.title) item { SectionTitle(only.title) }
        val rows = only.items.chunked(2)
        items(rows.size) { row ->
            Row(
                Modifier.padding(horizontal = 20.dp).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                rows[row].forEach {
                    CatalogCard(it, only.items, page.title, actions, Modifier.weight(1f))
                }
                if (rows[row].size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        shelfItems(page.shelves, actions)
    }
    if (page.description.isNotBlank()) {
        item {
            var open by remember { mutableStateOf(false) }
            SectionTitle("Información")
            TextButton({ open = !open }, Modifier.padding(horizontal = 8.dp)) {
                Text(
                    page.description,
                    maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (page.tracks.isEmpty() && page.shelves.isEmpty()) {
        item { Message("No hay nada para mostrar en esta página.") }
    }
}
