package com.droxm.musica.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.droxm.musica.data.Song

/** Carátula con una nota de fondo, visible si el tema no tiene imagen. */
@Composable
fun Artwork(model: Any?, modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(0.5.dp, GlassBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        AsyncImage(model, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Indicador que va sobre la carátula del tema que está cargado en el reproductor. */
@Composable
fun NowPlayingBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.BarChart, "Sonando", tint = Color.White)
    }
}

/** Título y subtítulo de una línea cada uno. */
@Composable
fun TitleBlock(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Column(modifier) {
        Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            subtitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Fila de lista: carátula, textos y un elemento opcional al final. */
@Composable
fun TrackRow(
    artwork: Any?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(artwork, Modifier.size(50.dp))
            if (isCurrent) NowPlayingBadge(Modifier.size(28.dp))
        }
        TitleBlock(title, subtitle, Modifier.weight(1f).padding(horizontal = 12.dp), isCurrent)
        trailing()
    }
}

/** Tarjeta cuadrada grande con textos debajo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumCard(
    artwork: Any?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Column(modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(artwork, Modifier.fillMaxWidth().aspectRatio(1f), corner = 12.dp)
            if (isCurrent) NowPlayingBadge()
        }
        TitleBlock(title, subtitle, Modifier.padding(top = 8.dp), isCurrent)
    }
}

/** Menú de tres puntos de un tema. */
@Composable
fun SongMenu(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, modifier) {
            Icon(
                if (horizontal) Icons.Rounded.MoreHoriz else Icons.Rounded.MoreVert,
                "Más opciones",
                tint = tint,
            )
        }
        DropdownMenu(open, { open = false }) {
            listOf<Pair<String, () -> Unit>>(
                (if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos") to
                    { actions.toggleFavorite(song) },
                "Reproducir a continuación" to { actions.playNext(song) },
                "Ir al artista" to { actions.openArtist(song.artist) },
                "Ir al álbum" to { actions.openAlbum(song) },
            ).forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
            }
        }
    }
}

class SongActions(
    val toggleFavorite: (Song) -> Unit,
    val playNext: (Song) -> Unit,
    val openArtist: (String) -> Unit,
    val openAlbum: (Song) -> Unit,
)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 28.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        trailing()
    }
}

@Composable
fun ScreenTitle(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 20.dp),
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.ExtraBold,
    )
}

@Composable
fun Message(
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        actions()
    }
}

fun formatTime(ms: Long): String {
    val seconds = ms / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
