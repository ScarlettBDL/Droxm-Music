package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.droxm.musica.data.Song

/**
 * Página de un artista, un álbum o una lista. El artista lleva la imagen de borde a borde;
 * el resto, una carátula centrada.
 */
@Composable
fun DetailScreen(
    detail: String,
    songs: List<Song>,
    favorites: Set<Long>,
    currentId: Long?,
    contentPadding: PaddingValues,
    actions: SongActions,
    onBack: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
    titleOverride: String? = null,
    onDelete: (() -> Unit)? = null,
    onRemoveSong: ((Song) -> Unit)? = null,
    /** Solo en las playlists propias: la playlist y cómo cambiarla. */
    editing: com.droxm.musica.data.Playlist? = null,
    onRename: (String) -> Unit = {},
    onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
) {
    val title = titleOverride ?: Detail.title(detail, songs)
    val listState = rememberLazyListState()
    val isArtist = detail.startsWith("artist:")
    val isAlbum = detail.startsWith("album:")
    // Una lista abierta desde Offline: solo se escucha, no se edita ni se vuelve a descargar.
    val isOffline = detail.startsWith("off:")
    val collapsed by rememberScrolledPast(listState, 260.dp)

    // Solo los álbumes y artistas muestran a quién pertenecen.
    val credit = if (!isAlbum) null else songs.map { it.artist }.distinct().let {
        if (it.size == 1) it.first() else tr("Varios artistas")
    }
    val count = if (songs.size == 1) tr("1 canción") else tr("%s canciones", songs.size)
    val minutes = songs.sumOf { it.durationMs } / 60_000
    val meta = if (minutes > 0) "$count · $minutes min" else count

    val collection = rememberCollectionState(detail)
    val shown = songs.filter { collection.matches(it.title, it.artist) }
    var reordering by androidx.compose.runtime.saveable.rememberSaveable(detail) { androidx.compose.runtime.mutableStateOf(false) }
    var renaming by androidx.compose.runtime.remember(detail) { androidx.compose.runtime.mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val export = rememberPlaylistExport(listOfNotNull(editing))
    if (renaming && editing != null) {
        NewPlaylistDialog(
            onCreate = { renaming = false; onRename(it) },
            onDismiss = { renaming = false },
            initial = editing.name,
            title = tr("Renombrar playlist"),
            confirm = tr("Guardar"),
        )
    }
    androidx.activity.compose.BackHandler(enabled = reordering) { reordering = false }

    val playAll = { onPlay(songs, 0, title) }
    val playShuffled = { onPlay(songs.shuffled(), 0, title) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            item {
                if (isArtist) {
                    BleedHeader(songs.firstOrNull()?.artwork, title, meta)
                } else {
                    SleeveHeader(
                        songs.firstOrNull()?.artwork, title, credit, meta,
                        onCredit = songs.firstOrNull()
                            ?.takeIf { credit == it.artist }
                            ?.let { song -> { actions.openArtist(song) } },
                    )
                }
                if (!isArtist && !isOffline && (songs.isNotEmpty() || detail.startsWith("pl:"))) {
                    CollectionBar(
                        songs, title, detail.startsWith("pl:"), collection, actions,
                        onPlay = { if (songs.isNotEmpty()) playAll() },
                        onShuffle = { if (songs.isNotEmpty()) playShuffled() },
                    )
                } else if (songs.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ActionPill(Icons.Rounded.PlayArrow, tr("Reproducir"), true, playAll, Modifier.weight(1f))
                        ActionPill(Icons.Rounded.Shuffle, tr("Aleatorio"), false, playShuffled, Modifier.weight(1f))
                    }
                }
            }
            if (editing != null) {
                item {
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        TextButton({ renaming = true }) { Text(tr("Renombrar")) }
                        if (songs.size > 1) {
                            TextButton({ reordering = !reordering }) {
                                Text(if (reordering) tr("Listo") else tr("Reordenar"))
                            }
                        }
                        if (songs.isNotEmpty()) TextButton(export) { Text(tr("Exportar")) }
                        TextButton({
                            scope.launch {
                                if (!com.droxm.musica.widget.pinPlaylist(context, editing)) {
                                    android.widget.Toast.makeText(
                                        context, tr("Tu launcher no permite accesos directos"),
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }) { Text(tr("Al inicio")) }
                    }
                }
            }
            if (songs.isEmpty()) item { Message(tr("Esta lista está vacía.")) }
            if (onDelete != null) {
                item {
                    TextButton(onDelete, Modifier.padding(horizontal = 12.dp)) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isOffline) tr("Quitar de Offline") else tr("Eliminar playlist"))
                    }
                }
            }
            itemsIndexed(if (reordering) songs else shown, key = { _, song -> song.id }) { index, song ->
                if (reordering) {
                    ReorderRow(song, index, songs.lastIndex, onMove)
                } else if (collection.selecting) {
                    SelectableRow(song, song.artistAndDuration, collection)
                } else {
                    SongRow(
                        song, song.id in favorites, actions,
                        onClick = { onPlay(songs, songs.indexOf(song), title) },
                        isCurrent = song.id == currentId,
                        onRemove = onRemoveSong?.let { remove -> { remove(song) } },
                    )
                }
            }
            if (songs.isNotEmpty() && shown.isEmpty()) item { Message(tr("No hay coincidencias en esta lista.")) }
        }
        CollapsingBar(title, collapsed, onBack = onBack)
        if (collection.selecting) {
            SelectionBar(
                songs, title.takeUnless { detail.startsWith("pl:") }, collection, actions,
                Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding()),
            )
        }
    }
}

@Composable
fun SleeveHeader(
    artwork: Any?,
    title: String,
    credit: String?,
    meta: String,
    onCredit: (() -> Unit)?,
) {
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(
            artwork,
            Modifier
                .widthIn(max = 260.dp)
                .fillMaxWidth(0.66f)
                .aspectRatio(1f)
                .shadow(24.dp, RoundedCornerShape(12.dp)),
            corner = 12.dp,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            title,
            Modifier.padding(horizontal = 24.dp),
            fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (credit != null) {
            Text(
                credit,
                Modifier
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .then(if (onCredit != null) Modifier.clickable(onClick = onCredit) else Modifier),
                fontSize = 19.sp, color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            meta,
            Modifier.padding(top = 4.dp),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun BleedHeader(artwork: Any?, title: String, meta: String) {
    Box(Modifier.fillMaxWidth().aspectRatio(1.05f)) {
        AsyncImage(
            artwork, null,
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0.45f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                },
            contentScale = ContentScale.Crop,
        )
        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(meta, fontSize = 13.sp, color = Color(0xB3FFFFFF))
        }
    }
}

/** Botón en forma de píldora; [filled] marca la acción principal. */
@Composable
fun ActionPill(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = if (filled) Color.Black else Color.White
    Row(
        modifier
            .height(50.dp)
            .clip(CircleShape)
            .background(if (filled) Color.White else Color(0x24FFFFFF))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = content)
        Spacer(Modifier.width(8.dp))
        Text(label, color = content, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Fila con manija para arrastrar; el botón la manda al principio sin arrastrar toda la lista. */
@Composable
private fun ReorderRow(song: Song, index: Int, last: Int, onMove: (from: Int, to: Int) -> Unit) {
    var offset by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var height by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(1) }
    val position by androidx.compose.runtime.rememberUpdatedState(index)
    val end by androidx.compose.runtime.rememberUpdatedState(last)
    val move by androidx.compose.runtime.rememberUpdatedState(onMove)
    Row(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { height = it.height }
            .zIndex(if (offset != 0f) 1f else 0f)
            .graphicsLayer { translationY = offset }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.DragHandle, tr("Arrastrar para reordenar"),
            Modifier
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            val target = (position + kotlin.math.round(offset / height).toInt()).coerceIn(0, end)
                            offset = 0f
                            if (target != position) move(position, target)
                        },
                        onDragCancel = { offset = 0f },
                    ) { change, amount ->
                        change.consume()
                        offset += amount
                    }
                }
                .padding(8.dp),
        )
        Artwork(song.artwork, Modifier.padding(start = 4.dp).size(44.dp))
        TitleBlock(song.title, song.artist, Modifier.weight(1f).padding(horizontal = 12.dp))
        IconButton({ onMove(index, 0) }, enabled = index > 0) {
            Icon(Icons.Rounded.VerticalAlignTop, tr("Mover al principio"))
        }
    }
}
