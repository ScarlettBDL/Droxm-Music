// Disposición inspirada en BitChord (https://github.com/kushagrasinghx/BitChord), GPL-3.0.
package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.droxm.musica.data.CatalogItem
import com.droxm.musica.data.ItemKind
import com.droxm.musica.data.Mood
import com.droxm.musica.data.OnlineSong
import com.droxm.musica.data.Shelf

/** Lo que se puede hacer con el catálogo desde cualquier pantalla. */
class CatalogActions(
    val currentVideoId: String?,
    val songActions: SongActions,
    val favorites: Set<Long>,
    val toSong: (OnlineSong) -> com.droxm.musica.data.Song,
    val play: (songs: List<OnlineSong>, index: Int, from: String) -> Unit,
    val playNext: (OnlineSong) -> Unit,
    val openPage: (browseId: String, params: String?) -> Unit,
)

/** Las canciones suenan (con el resto de [siblings] como cola); lo demás abre su página. */
fun CatalogActions.tap(item: CatalogItem, siblings: List<CatalogItem>, from: String) {
    if (item.videoId != null) {
        val songs = siblings.mapNotNull { it.toOnlineSong() }
        val index = songs.indexOfFirst { it.videoId == item.videoId }
        if (index >= 0) play(songs, index, from)
    } else {
        item.browseId?.let { openPage(it, item.params) }
    }
}

/** Encabezado de una pestaña, con la cuenta siempre a la vista. */
@Composable
fun ScreenHeader(
    title: String,
    accountName: String?,
    onAccount: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, Modifier.weight(1f),
            fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
        LocalOpenSettings.current?.let { openSettings ->
            IconButton(openSettings) {
                Icon(Icons.Rounded.Settings, tr("Ajustes"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (accountName == null) {
            Button(onAccount, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text(tr("Iniciar sesión"), maxLines = 1)
            }
        } else {
            AccountButton(accountName, onAccount)
        }
    }
}

@Composable
fun SignInBanner(onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onSignIn)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AccountCircle, null, Modifier.size(38.dp), MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(tr("Conectá tu cuenta"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                tr("Tus playlists y recomendaciones de YouTube Music."),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Fila de selección tipo píldora, desplazable si no entra. */
@Composable
fun <T> Pills(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            val fill by animateColorAsState(
                if (active) Color.White else MaterialTheme.colorScheme.surfaceVariant,
                tween(220), label = "pillFill",
            )
            val ink by animateColorAsState(if (active) Color.Black else Color.White, tween(220), label = "pillInk")
            Text(
                label(option),
                Modifier
                    .clip(CircleShape)
                    .background(fill)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = ink,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Fila de cualquier elemento del catálogo. */
@Composable
fun CatalogRow(
    item: CatalogItem,
    siblings: List<CatalogItem>,
    from: String,
    actions: CatalogActions,
    onTapped: () -> Unit = {},
    /** Si está, el final de la fila es una X que la quita de recientes. */
    onForget: (() -> Unit)? = null,
) {
    val song = item.toOnlineSong()
    var menu by remember(item.key) { mutableStateOf(false) }
    val onClick = {
        onTapped()
        actions.tap(item, siblings, from)
    }
    if (song == null) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                item.artworkUrl, Modifier.size(54.dp),
                corner = if (item.kind == ItemKind.ARTIST) 27.dp else 8.dp,
            )
            TitleBlock(item.title, item.subtitle, Modifier.weight(1f).padding(horizontal = 12.dp))
            if (onForget != null) ForgetButton(onForget)
            else Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        TrackRow(
            item.artworkUrl, item.title, item.subtitle,
            onClick = onClick,
            onLongClick = { menu = true },
            isCurrent = song.videoId == actions.currentVideoId,
            downloaded = isDownloaded(song.videoId),
        ) {
            // En recientes las opciones del tema salen manteniendo apretado.
            if (onForget != null) ForgetButton(onForget)
            else IconButton({ menu = true }) {
                Icon(
                    Icons.Rounded.MoreVert, tr("Más opciones"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (menu) {
                val full = remember(song.videoId) { actions.toSong(song) }
                SongSheet(full, full.id in actions.favorites, actions.songActions) { menu = false }
            }
        }
    }
}

@Composable
private fun ForgetButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(Icons.Rounded.Close, tr("Quitar de recientes"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Tarjeta de un estante: cuadrada, o redonda para artistas. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CatalogCard(
    item: CatalogItem,
    siblings: List<CatalogItem>,
    from: String,
    actions: CatalogActions,
    modifier: Modifier = Modifier,
) {
    val artist = item.kind == ItemKind.ARTIST
    val song = item.toOnlineSong()
    var menu by remember(item.key) { mutableStateOf(false) }
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier.pressScale(press).combinedClickable(
            interactionSource = press,
            indication = null,
            onClick = { actions.tap(item, siblings, from) },
            onLongClick = if (song != null) ({ menu = true }) else null,
        ),
        horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(if (artist) CircleShape else RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                AsyncImage(
                    ImageRequest.Builder(LocalContext.current).data(item.artworkUrl).crossfade(180).build(),
                    null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                )
            }
            if (song != null && song.videoId == actions.currentVideoId) NowPlayingBadge()
        }
        Text(
            item.title,
            Modifier.padding(top = 8.dp),
            fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = if (artist) TextAlign.Center else TextAlign.Start,
        )
        Text(
            item.subtitle,
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (song != null && menu) {
            val full = remember(song.videoId) { actions.toSong(song) }
            SongSheet(full, full.id in actions.favorites, actions.songActions) { menu = false }
        }
    }
}

@Composable
private fun ShelfHeader(shelf: Shelf, actions: CatalogActions) {
    Column {
        if (shelf.caption.isNotEmpty()) {
            Text(
                shelf.caption.uppercase(),
                Modifier.padding(start = 20.dp, top = 20.dp),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(
                start = 20.dp, end = 8.dp,
                top = if (shelf.caption.isEmpty()) 22.dp else 0.dp, bottom = 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                shelf.title, Modifier.weight(1f),
                fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
            )
            val more = shelf.moreId
            if (more != null) {
                TextButton({ actions.openPage(more, shelf.moreParams) }) { Text(tr("Ver todo")) }
            }
        }
    }
}

/**
 * Un estante del inicio, explorar o una página. Las canciones van en columnas de
 * cuatro filas que se pasan de costado; lo demás, en tarjetas.
 */
@Composable
private fun ShelfView(shelf: Shelf, actions: CatalogActions) {
    Column {
        if (shelf.title.isNotEmpty()) ShelfHeader(shelf, actions)
        val songColumns = shelf.asList && shelf.items.all { it.videoId != null }
        if (songColumns) {
            BoxWithConstraints {
                val columnWidth = if (shelf.items.size > 4) maxWidth * 0.93f else maxWidth
                LazyRow {
                    items(shelf.items.chunked(4), key = { it.first().key }) { column ->
                        Column(Modifier.width(columnWidth)) {
                            column.forEach { CatalogRow(it, shelf.items, shelf.title, actions) }
                        }
                    }
                }
            }
        } else if (shelf.asList) {
            shelf.items.forEach { CatalogRow(it, shelf.items, shelf.title, actions) }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(shelf.items, key = { it.key }) {
                    CatalogCard(it, shelf.items, shelf.title, actions, Modifier.width(148.dp))
                }
            }
        }
    }
}

fun LazyListScope.shelfItems(shelves: List<Shelf>, actions: CatalogActions) {
    shelves.forEach { shelf -> item { Box(Modifier.fadeUp()) { ShelfView(shelf, actions) } } }
}

/** Botón de categoría con la franja de color que manda el servidor. */
@Composable
private fun MoodTile(mood: Mood, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier
            .pressScale(press)
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(interactionSource = press, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(Color(mood.color.toInt())))
        Text(
            mood.title,
            Modifier.padding(horizontal = 10.dp),
            fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

fun LazyListScope.moodGrid(moods: List<Mood>, actions: CatalogActions) {
    items(moods.chunked(2)) { pair ->
        Row(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            pair.forEach { mood ->
                MoodTile(mood, { actions.openPage(mood.browseId, mood.params) }, Modifier.weight(1f))
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Entrada suave: sube unos puntos mientras aparece. Se hace una sola vez por elemento,
 * aunque la lista lo saque de pantalla y lo vuelva a traer.
 */
@Composable
fun Modifier.fadeUp(): Modifier {
    var done by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!done) {
            progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            done = true
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 28.dp.toPx()
    }
}

/** Se achica un poco mientras se mantiene apretado. */
@Composable
fun Modifier.pressScale(source: androidx.compose.foundation.interaction.MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = 0.55f, stiffness = 600f), label = "press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Bloque gris que late suavemente mientras llega el contenido. */
@Composable
private fun SkeletonBox(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        0.35f, 0.9f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)))
}

/** Fila de relleno para listas. */
@Composable
fun SkeletonRow() {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBox(Modifier.size(54.dp), RoundedCornerShape(8.dp))
        Column(Modifier.padding(start = 12.dp)) {
            SkeletonBox(Modifier.size(180.dp, 15.dp), RoundedCornerShape(4.dp))
            SkeletonBox(Modifier.padding(top = 8.dp).size(120.dp, 13.dp), RoundedCornerShape(4.dp))
        }
    }
}

/** Estante de relleno: un título y una fila de tarjetas. */
@Composable
fun SkeletonShelf() {
    Column(Modifier.padding(top = 22.dp)) {
        SkeletonBox(Modifier.padding(start = 20.dp, bottom = 12.dp).size(170.dp, 22.dp), RoundedCornerShape(6.dp))
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                Column(Modifier.width(148.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(12.dp))
                    SkeletonBox(Modifier.padding(top = 8.dp).size(110.dp, 14.dp), RoundedCornerShape(4.dp))
                    SkeletonBox(Modifier.padding(top = 6.dp).size(80.dp, 12.dp), RoundedCornerShape(4.dp))
                }
            }
        }
    }
}

/** Indicador de carga o error con botón de reintento, para el pie de una lista. */
fun LazyListScope.loadStatus(loading: Boolean, error: String?, onRetry: () -> Unit) {
    if (loading) {
        item { SkeletonShelf() }
        item { SkeletonShelf() }
    }
    if (error != null) {
        item { Message(error) { Button(onRetry) { Text(tr("Reintentar")) } } }
    }
}

/** La cuenta activa: inicial sobre un degradado, con un aro claro que la despega del fondo. */
@Composable
fun AccountButton(name: String, onClick: () -> Unit) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier
            .padding(start = 6.dp)
            .size(40.dp)
            .pressScale(press)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF1FA593), Color(0xFF00574D))))
            .border(
                1.5.dp,
                Brush.linearGradient(listOf(Color(0xCCFFFFFF), Color(0x33FFFFFF), Color(0x99FFFFFF))),
                CircleShape,
            )
            .clickable(interactionSource = press, indication = null, onClickLabel = tr("Cuentas"), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase().ifEmpty { "♪" },
            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
        )
    }
}
