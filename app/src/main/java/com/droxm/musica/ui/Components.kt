package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import com.droxm.musica.data.Downloads
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.droxm.musica.data.Song

/** Carátula con una nota de fondo, visible si el tema no tiene imagen. */
/** Pide la misma carátula de YouTube a otro tamaño; lo que no es de YouTube queda igual. */
fun highRes(model: Any?, px: Int): Any? {
    val text = model?.toString() ?: return model
    val size = Regex("=w\\d+-h\\d+")
    return if (text.startsWith("http") && size.containsMatchIn(text)) text.replace(size, "=w$px-h$px") else model
}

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
        AsyncImage(
            ImageRequest.Builder(LocalContext.current).data(model).crossfade(180).build(),
            null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
        )
    }
}

/** Indicador que va sobre la carátula del tema que está cargado en el reproductor. */
@Composable
fun NowPlayingBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.BarChart, tr("Sonando"), tint = Color.White)
    }
}

/** Título y subtítulo de una línea cada uno. */
@Composable
fun TitleBlock(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    downloaded: Boolean = false,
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Va antes del artista para que no lo tape el recorte de un nombre largo.
            if (downloaded) {
                Icon(
                    Icons.Rounded.CheckCircle, tr("Descargada"),
                    Modifier.padding(end = 5.dp).size(15.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Si el tema de YouTube Music ya se bajó a la carpeta Droxm. */
@Composable
fun isDownloaded(videoId: String?): Boolean {
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    return videoId != null && videoId in saved
}

/** Fila de lista: carátula, textos y un elemento opcional al final. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    artwork: Any?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    downloaded: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 20.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(artwork, Modifier.size(50.dp))
            if (isCurrent) NowPlayingBadge(Modifier.size(28.dp))
        }
        TitleBlock(title, subtitle, Modifier.weight(1f).padding(horizontal = 12.dp), isCurrent, downloaded)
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
