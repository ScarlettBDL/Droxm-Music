package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.droxm.musica.Load
import com.droxm.musica.data.ExplorePage

private val Shortcuts = listOf(
    "Lanzamientos" to "FEmusic_new_releases",
    "Rankings" to "FEmusic_charts",
)

/** Novedades, tendencias y las categorías por género y estado de ánimo. */
@Composable
fun ExploreScreen(
    state: Load<ExplorePage>,
    accountName: String?,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: CatalogActions,
    onAccount: () -> Unit,
    onLoad: () -> Unit,
    onRetry: () -> Unit,
) {
    LaunchedEffect(accountName) { onLoad() }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            ScreenHeader(tr("Explorar"), accountName, onAccount)
            Spacer(Modifier.height(8.dp))
            Pills<Pair<String, String>?>(
                Shortcuts, selected = null,
                label = { tr(it?.first.orEmpty()) },
                onSelect = { shortcut -> shortcut?.let { actions.openPage(it.second, null) } },
            )
        }
        val page = state.data
        if (page != null) {
            shelfItems(page.shelves, actions)
            page.moods.forEach { section ->
                item { SectionTitle(section.title) }
                moodGrid(section.moods, actions)
            }
        }
        loadStatus(state.loading, state.error, onRetry)
    }
}
