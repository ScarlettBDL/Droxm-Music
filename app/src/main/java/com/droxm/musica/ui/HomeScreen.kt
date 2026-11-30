package com.droxm.musica.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.droxm.musica.data.Song
import java.time.LocalDate
import kotlin.random.Random

/** Una lista armada automáticamente a partir de la biblioteca. */
private data class AutoList(val name: String, val detail: String, val songs: List<Song>)

/** [seed] primero, después temas del mismo artista y al final el resto, mezclado. */
fun mixFor(seed: Song, all: List<Song>): List<Song> {
    val (sameArtist, others) = all.filter { it.id != seed.id }.shuffled().partition { it.artist == seed.artist }
    return (listOf(seed) + sameArtist + others).take(30)
}

@Composable
fun HomeScreen(
    songs: List<Song>,
    history: List<Long>,
    favorites: Set<Long>,
    currentId: Long?,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: SongActions,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
    onRefresh: () -> Unit,
    accountName: String?,
    onAccount: () -> Unit,
) {
    val byId = remember(songs) { songs.associateBy { it.id } }
    // Sin historial todavía, se muestran los últimos agregados.
    val played = remember(byId, history) { history.mapNotNull(byId::get).take(16) }
    val recents = remember(songs, played) {
        played.ifEmpty { songs.sortedByDescending { it.addedAt }.take(16) }
    }
    // Se calculan una vez por escaneo para que las tarjetas no salten al escuchar música.
    val seeds = remember(songs) {
        songs.shuffled(Random(LocalDate.now().toEpochDay())).distinctBy { it.artist }.take(10)
    }
    val unheard = remember(songs) {
        songs.filter { it.id !in history }.shuffled(Random(LocalDate.now().toEpochDay())).take(30)
    }
    val collections = listOf(
        AutoList("Favoritos", "Tus temas con corazón", songs.filter { it.id in favorites }),
        AutoList("Para descubrir", "Todavía sin escuchar", unheard),
        AutoList("Agregados hace poco", "Lo último en tu teléfono", songs.sortedByDescending { it.addedAt }.take(30)),
    ).filter { it.songs.isNotEmpty() }
    var asGrid by rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        item {
            Column {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), Arrangement.End) {
                    IconButton(onRefresh) { Icon(Icons.Rounded.Refresh, "Volver a escanear") }
                    IconButton(onAccount) {
                        if (accountName.isNullOrEmpty()) {
                            Icon(Icons.Rounded.AccountCircle, "Iniciar sesión")
                        } else {
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF00695C)),
                                contentAlignment = Alignment.Center,
                            ) { Text(accountName.take(1).uppercase()) }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                ScreenTitle("Escuchar ahora")
            }
        }
        item {
            SectionTitle(if (played.isEmpty()) "Agregados hace poco" else "Recientes") {
                IconButton({ asGrid = !asGrid }) {
                    Icon(
                        if (asGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        "Cambiar vista",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (asGrid) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(recents, key = { it.id }) { song ->
                        AlbumCard(
                            song.artwork, song.title, song.artist,
                            onClick = { onPlay(recents, recents.indexOf(song), "Recientes") },
                            modifier = Modifier.width(150.dp),
                            isCurrent = song.id == currentId,
                        )
                    }
                }
            } else {
                // Columnas de cuatro filas que se pasan de costado; la siguiente asoma.
                BoxWithConstraints {
                    val columnWidth = if (recents.size > 4) maxWidth * 0.93f else maxWidth
                    LazyRow {
                        items(recents.chunked(4), key = { it.first().id }) { column ->
                            Column(Modifier.width(columnWidth)) {
                                column.forEach { song ->
                                    TrackRow(
                                        song.artwork, song.title, song.artist,
                                        onClick = { onPlay(recents, recents.indexOf(song), "Recientes") },
                                        isCurrent = song.id == currentId,
                                    ) { SongMenu(song, song.id in favorites, actions) }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("Mixes de canciones")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(seeds, key = { it.id }) { song ->
                    AlbumCard(
                        song.artwork, song.title, song.artist,
                        onClick = { onPlay(mixFor(song, songs), 0, "Mix de ${song.title}") },
                        modifier = Modifier.width(164.dp),
                        isCurrent = song.id == currentId,
                    )
                }
            }
        }
        item {
            SectionTitle("Nuevos descubrimientos y los favoritos de siempre")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(collections, key = { it.name }) { collection ->
                    AlbumCard(
                        collection.songs.first().artwork, collection.name, collection.detail,
                        onClick = { onPlay(collection.songs, 0, collection.name) },
                        modifier = Modifier.width(164.dp),
                    )
                }
            }
        }
    }
}
