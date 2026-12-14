package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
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
            itemsIndexed(shown, key = { _, song -> song.id }) { _, song ->
                if (collection.selecting) {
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
