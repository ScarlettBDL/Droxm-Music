package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.droxm.musica.HomeState
import java.time.LocalTime

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..12 -> tr("Buen día")
    in 13..19 -> tr("Buenas tardes")
    else -> tr("Buenas noches")
}

/** El inicio de YouTube Music: personalizado si hay cuenta. */
@Composable
fun HomeScreen(
    state: HomeState,
    accountName: String?,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: CatalogActions,
    onAccount: () -> Unit,
    onLoad: () -> Unit,
    onRefresh: () -> Unit,
    onMore: () -> Unit,
) {
    // Se vuelve a pedir si quedó vacío, por ejemplo después de cambiar de cuenta.
    LaunchedEffect(accountName) { onLoad() }
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 1 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, state.continuation) { if (nearEnd) onMore() }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            ScreenHeader(greeting(), accountName, onAccount) {
                if (accountName != null) {
                    IconButton({ actions.openPage("FEmusic_history", null) }) {
                        Icon(Icons.Rounded.History, tr("Historial"))
                    }
                }
                IconButton(onRefresh) { Icon(Icons.Rounded.Refresh, tr("Actualizar")) }
            }
            if (accountName == null) SignInBanner(onAccount)
        }
        shelfItems(state.shelves, actions)
        loadStatus(state.loading || state.loadingMore, state.error, onRefresh)
        if (!state.loading && state.error == null && state.shelves.isEmpty()) {
            item { Message(tr("No llegó contenido para mostrar.")) { Button(onRefresh) { Text(tr("Reintentar")) } } }
        }
    }
}
