package com.droxm.musica.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import coil.imageLoader
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.zIndex
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.rememberCoroutineScope
import coil.transform.Transformation
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.droxm.musica.MusicViewModel
import com.droxm.musica.PlayerState
import com.droxm.musica.QueueEntry
import com.droxm.musica.data.Backdrop
import com.droxm.musica.data.Prefs
import com.droxm.musica.data.Song
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val Dim = Color(0x99FFFFFF)

@Composable
fun MiniPlayer(song: Song, state: PlayerState, vm: MusicViewModel, onOpen: () -> Unit) {
    val open by rememberUpdatedState(onOpen)
    val progressColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
    Row(
        Modifier
            .fillMaxWidth()
            .swipeToSkip(onNext = vm::next, onPrevious = vm::previous)
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -32.dp.toPx()) open() },
                ) { change, amount ->
                    change.consume()
                    total += amount
                }
            }
            .clip(CircleShape)
            .background(GlassColor)
            .drawBehind {
                // El avance del tema como un relleno suave que crece de izquierda a derecha.
                val fraction = if (state.durationMs > 0) state.positionMs / state.durationMs.toFloat() else 0f
                drawRect(
                    progressColor,
                    size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
                )
            }
            .border(1.dp, GlassBorder, CircleShape)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.artwork, Modifier.size(40.dp))
        TitleBlock(song.title, song.artist, Modifier.weight(1f).padding(horizontal = 12.dp))
        IconButton(vm::previous) { Icon(Icons.Rounded.FastRewind, "Anterior", Modifier.size(32.dp)) }
        IconButton(vm::togglePlay) {
            val mode = if (state.buffering) 2 else if (state.isPlaying) 1 else 0
            Crossfade(mode, animationSpec = tween(160), label = "playPause") { m ->
                when (m) {
                    2 -> CircularProgressIndicator(
                        Modifier.size(26.dp).semantics { contentDescription = "Cargando" },
                        strokeWidth = 3.dp,
                    )
                    1 -> Icon(Icons.Rounded.Pause, "Pausar", Modifier.size(32.dp))
                    else -> Icon(Icons.Rounded.PlayArrow, "Reproducir", Modifier.size(32.dp))
                }
            }
        }
        IconButton(vm::next) { Icon(Icons.Rounded.FastForward, "Siguiente", Modifier.size(32.dp)) }
    }
}

@Composable
fun NowPlaying(
    song: Song,
    state: PlayerState,
    queue: List<QueueEntry>,
    library: List<Song>,
    from: String,
    isFavorite: Boolean,
    actions: SongActions,
    vm: MusicViewModel,
    onClose: () -> Unit,
) {
    // Mientras se arrastra, la barra no sigue la posición real.
    var drag by remember(song.id) { mutableStateOf<Float?>(null) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    // Qué muestra el panel que reemplaza a la carátula: la cola o la letra.
    var panel by rememberSaveable { mutableStateOf("queue") }
    var options by remember { mutableStateOf(false) }
    // Con la letra abierta, tras 5 s sin tocar (o al leer hacia abajo) se esconden los controles.
    var immersive by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableStateOf(0L) }
    val lyricsOn = showQueue && panel == "lyrics"
    val hide = immersive && lyricsOn
    LaunchedEffect(lyricsOn, immersive, lastTouch) {
        if (!lyricsOn) immersive = false
        else if (!immersive) {
            delay(5_000)
            immersive = true
        }
    }
    val scrollHint = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y < -6f) immersive = true else if (available.y > 6f) immersive = false
                }
                return Offset.Zero
            }
        }
    }
    var providerMenu by remember { mutableStateOf(false) }
    val sleep by vm.sleep.collectAsStateWithLifecycle()
    if (options) PlayerOptionsSheet(vm, sleep) { options = false }
    // Va después del BackHandler del reproductor, así "atrás" primero cierra la cola.
    BackHandler(enabled = showQueue) { showQueue = false }
    val duration = state.durationMs.coerceAtLeast(1).toFloat()
    val position = drag?.let { (it * duration).toLong() } ?: state.positionMs

    val context = LocalContext.current
    // Al arrastrar hacia abajo el reproductor acompaña al dedo; si se suelta cerca vuelve solo.
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = offset.value }
            .background(Color.Black)
            .pointerInput(Unit) {
                // Mira los toques sin consumirlos: reinicia la cuenta y, con los controles
                // escondidos, un toque en la franja de abajo los trae de vuelta.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = System.nanoTime()
                        if (immersive && event.changes.any { it.pressed && it.position.y > size.height * 0.78f }) {
                            immersive = false
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (offset.value > 140.dp.toPx()) onClose()
                        else scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 400f)) }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f, spring()) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { offset.snapTo((offset.value + amount).coerceAtLeast(0f)) }
                }
            }
            // Evita que los toques pasen a la pantalla de atrás.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Backdrop(song, showQueue)

        Crossfade(showQueue, Modifier.fillMaxSize(), animationSpec = tween(300), label = "queueArt") { queueShown ->
        if (!queueShown) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // En pantallas bajas o apaisadas la carátula se achica para que entren los controles.
                val artHeight = minOf(maxWidth, maxHeight * 0.48f)
                val hiResOn by Prefs.hiResArt.collectAsStateWithLifecycle()
                val hiRes = remember(song.artwork, hiResOn) {
                    ImageRequest.Builder(context).data(highRes(song.artwork, if (hiResOn) 1200 else 544)).crossfade(350).build()
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(artHeight)
                        .swipeToSkip(onNext = vm::next, onPrevious = vm::previous)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // La parte de abajo se funde con el fondo.
                            drawRect(
                                Brush.verticalGradient(
                                    colorStops = Array(17) { k ->
                                        val t = k / 16f
                                        (0.58f + 0.42f * t) to Color.Black.copy(alpha = 1f - smootherStep(t))
                                    },
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                ) {
                    // Primero la chica, que ya está lista; encima, la grande cuando llega.
                    AsyncImage(song.artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    AsyncImage(hiRes, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            // Los controles van anclados abajo; los espacios se achican en pantallas bajas.
            val scale = (maxHeight / 820.dp).coerceIn(0.35f, 1f)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .clickable(onClickLabel = "Cerrar", onClick = onClose)
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                ) {
                    Box(Modifier.size(48.dp, 6.dp).clip(CircleShape).background(Color(0xCCFFFFFF)))
                }

                AnimatedContent(
                    showQueue,
                    Modifier.fillMaxWidth().weight(1f),
                    transitionSpec = {
                        (fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 10 })
                            .togetherWith(fadeOut(tween(150)))
                    },
                    label = "queueContent",
                ) { queueShown ->
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (queueShown) {
                    AnimatedVisibility(
                        !hide,
                        enter = expandVertically(tween(300)) + fadeIn(tween(300)),
                        exit = shrinkVertically(tween(300)) + fadeOut(tween(200)),
                    ) {
                        SongHeader(song, isFavorite, actions, vm, Modifier.padding(horizontal = 28.dp), showArtwork = true)
                    }
                    if (panel == "lyrics") LyricsPanel(song, state, vm, Modifier.fillMaxWidth().weight(1f), scrollHint)
                    else QueueList(queue, library, state, from, vm, Modifier.fillMaxWidth().weight(1f))
                } else {
                    if (from.isNotEmpty()) {
                        Text(
                            "Reproduciendo desde $from",
                            Modifier.padding(horizontal = 24.dp),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    SongHeader(song, isFavorite, actions, vm, Modifier.padding(horizontal = 28.dp))
                }
                }
                }

                AnimatedVisibility(
                    !hide,
                    enter = expandVertically(tween(300)) + fadeIn(tween(300)),
                    exit = shrinkVertically(tween(300)) + fadeOut(tween(200)),
                ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (lyricsOn) {
                    LyricsSourceTab(song, vm, providerMenu) { providerMenu = it }
                }
                // Separación entre el título (o la cola) y la barra de posición.
                Spacer(Modifier.height(if (showQueue) 10.dp else 64.dp * scale))
                Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                    LevelBar(
                        value = drag ?: (state.positionMs / duration),
                        label = "Posición",
                        onChange = { drag = it },
                        onFinished = {
                            drag?.let { vm.seekTo((it * duration).toLong()) }
                            drag = null
                        },
                    )
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text(formatTime(position), fontSize = 12.sp, color = Dim)
                        Text(
                            "-" + formatTime((state.durationMs - position).coerceAtLeast(0)),
                            fontSize = 12.sp, color = Dim,
                        )
                    }
                }

                Spacer(Modifier.height(22.dp * scale))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    TransportButton(Icons.Rounded.FastRewind, "Anterior", 56.dp, vm::previous)
                    PlayButton(state, 68.dp, vm::togglePlay)
                    TransportButton(Icons.Rounded.FastForward, "Siguiente", 56.dp, vm::next)
                }
                Spacer(Modifier.height(36.dp * scale))

                VolumeRow()
                Spacer(Modifier.height(12.dp))
                BottomActions(
                    state = state,
                    vm = vm,
                    queueOpen = showQueue,
                    onArtist = { actions.openArtist(song) },
                    canAutoplay = song.isLocal,
                    onQueue = {
                        if (showQueue && panel == "queue") showQueue = false else { panel = "queue"; showQueue = true }
                    },
                    onLyrics = {
                        if (showQueue && panel == "lyrics") showQueue = false else { panel = "lyrics"; showQueue = true }
                    },
                    lyricsOpen = showQueue && panel == "lyrics",
                    onOptions = { options = true },
                    sleepOn = sleep.active,
                )
                Spacer(Modifier.height(2.dp))
                }
                }
            }
        }
    }
}

/**
 * Deslizar de costado pasa de tema. El elemento acompaña un poco al dedo,
 * como pista, y vuelve a su lugar con un resorte.
 */
@Composable
private fun Modifier.swipeToSkip(onNext: () -> Unit, onPrevious: () -> Unit): Modifier {
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    var dragged by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val offset by animateFloatAsState(
        targetValue = dragged * 0.35f,
        animationSpec = if (dragging) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "swipeOffset",
    )
    return this
        .pointerInput(Unit) {
            val threshold = 72.dp.toPx()
            detectHorizontalDragGestures(
                onDragStart = {
                    dragged = 0f
                    dragging = true
                },
                onDragEnd = {
                    if (dragged <= -threshold) next() else if (dragged >= threshold) previous()
                    dragging = false
                    dragged = 0f
                },
                onDragCancel = {
                    dragging = false
                    dragged = 0f
                },
            ) { change, amount ->
                change.consume()
                dragged += amount
            }
        }
        .graphicsLayer { translationX = offset }
}

/** Título y artista del tema actual, con favorito y menú. */
@Composable
private fun SongHeader(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    vm: MusicViewModel,
    modifier: Modifier = Modifier,
    showArtwork: Boolean = false,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (showArtwork) {
            Artwork(song.artwork, Modifier.size(50.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontSize = if (showArtwork) 17.sp else 22.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontSize = if (showArtwork) 15.sp else 20.sp, color = Dim,
            )
        }
        run {
            IconButton(
                { actions.toggleFavorite(song) },
                Modifier.clip(CircleShape).background(Color(0x22FFFFFF)),
            ) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        SongMenu(
            song, isFavorite, actions,
            Modifier.clip(CircleShape).background(Color(0x22FFFFFF)),
            horizontal = true, tint = Color.White,
        )
    }
}

@Composable
private fun QueueList(
    queue: List<QueueEntry>,
    library: List<Song>,
    state: PlayerState,
    from: String,
    vm: MusicViewModel,
    modifier: Modifier = Modifier,
) {
    val byId = remember(library) { library.associateBy { it.id } }
    val currentPosition = queue.indexOfFirst { it.index == state.currentIndex }
    val current = queue.getOrNull(currentPosition)
    val upNext = if (current == null) emptyList() else queue.drop(currentPosition + 1)
    var saving by remember { mutableStateOf(false) }
    if (saving) {
        NewPlaylistDialog(
            onCreate = { name ->
                saving = false
                vm.saveQueueAsPlaylist(name)
            },
            onDismiss = { saving = false },
        )
    }

    LazyColumn(modifier) {
        item {
            Column(Modifier.padding(horizontal = 28.dp).padding(top = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cola", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    QueueChip(Icons.AutoMirrored.Rounded.PlaylistAdd, "Guardar") { saving = true }
                    Spacer(Modifier.width(8.dp))
                    QueueChip(Icons.Rounded.ClearAll, "Limpiar") { vm.clearQueue() }
                }
                QueueLabel("Reproduciendo")
            }
        }
        if (current != null) {
            byId[current.songId]?.let { song ->
                item {
                    QueueRow(song, onClick = {}, onRemove = { vm.removeFromQueue(current.index) }) {
                        Icon(Icons.Rounded.GraphicEq, "Sonando", Modifier.size(22.dp))
                    }
                }
            }
        }
        item {
            QueueLabel(
                if (from.isEmpty()) "A continuación" else "A continuación de: $from",
                Modifier.padding(horizontal = 28.dp),
            )
        }
        if (upNext.isEmpty()) {
            item { Text("No hay más temas en la cola.", Modifier.padding(horizontal = 28.dp), color = Dim) }
        }
        itemsIndexed(upNext, key = { _, entry -> "${entry.index}-${entry.songId}" }) { position, entry ->
            val song = byId[entry.songId] ?: return@itemsIndexed
            // Con aleatorio activado el orden lo decide el reproductor: no se puede arrastrar.
            QueueRow(
                song,
                // Sin animar la posición: el arrastre ya mueve la fila a mano.
                modifier = Modifier.animateItem(placementSpec = null),
                onClick = { vm.playAt(entry.index) },
                onRemove = { vm.removeFromQueue(entry.index) },
                onDragged = if (state.shuffle) null else { rows ->
                    val target = upNext[(position + rows).coerceIn(0, upNext.lastIndex)]
                    if (target.index != entry.index) vm.moveInQueue(entry.index, target.index)
                },
            )
        }
    }
}

@Composable
private fun QueueChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(Color(0x22FFFFFF)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

@Composable
private fun QueueLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 14.dp, bottom = 8.dp),
        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color(0xB3FFFFFF),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** [onDragged] recibe cuántas filas se movió el tema al soltar la manija. */
@Composable
private fun QueueRow(
    song: Song,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onDragged: ((rows: Int) -> Unit)? = null,
    indicator: (@Composable () -> Unit)? = null,
) {
    var offset by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(1) }
    val dragged by rememberUpdatedState(onDragged)
    Row(
        modifier
            .fillMaxWidth()
            .onSizeChanged { height = it.height }
            .zIndex(if (offset != 0f) 1f else 0f)
            .graphicsLayer { translationY = offset }
            .clickable(onClick = onClick)
            .padding(start = if (onDragged != null) 16.dp else 28.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onDragged != null) {
            Icon(
                Icons.Rounded.DragHandle, "Arrastrar para reordenar",
                Modifier
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                val rows = (offset / height).roundToInt()
                                offset = 0f
                                if (rows != 0) dragged?.invoke(rows)
                            },
                            onDragCancel = { offset = 0f },
                        ) { change, amount ->
                            change.consume()
                            offset += amount
                        }
                    }
                    .padding(8.dp),
                tint = Dim,
            )
            Spacer(Modifier.width(4.dp))
        }
        Artwork(song.artwork, Modifier.size(44.dp))
        TitleBlock(song.title, song.artist, Modifier.weight(1f).padding(horizontal = 12.dp))
        indicator?.invoke()
        IconButton(onRemove) { Icon(Icons.Rounded.Close, "Quitar de la cola", tint = Dim) }
    }
}

/**
 * Fondo desenfocado: la carátula pedida a muy baja resolución y estirada con filtrado
 * suave (sin cuadritos), con más color y un degradado que oscurece abajo para que
 * se lean los controles. Cambia de tema con un fundido.
 * Funciona en cualquier versión (Modifier.blur recién existe desde Android 12).
 */
@Composable
private fun Backdrop(song: Song, showQueue: Boolean) {
    val context = LocalContext.current
    val scrim = Brush.verticalGradient(
        0f to Color.Black.copy(alpha = 0.34f),
        0.55f to Color.Black.copy(alpha = 0.48f),
        1f to Color.Black.copy(alpha = 0.64f),
    )
    val style by Prefs.backdrop.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF121212))) {
        val artHeight = minOf(maxWidth, maxHeight * 0.48f)
        // La carátula arranca a fundirse al 58 % de su alto; el reflejo entra justo desde ahí.
        val top = artHeight * 0.58f
        val boxHeight = maxHeight - top
        val fadeHeight = artHeight * 0.42f
        Crossfade(song.artwork, Modifier.fillMaxSize(), animationSpec = tween(400), label = "backdrop") { art ->
            val soft = remember(art) {
                ImageRequest.Builder(context).data(art).size(128).allowHardware(false)
                    .transformations(SoftBlur).build()
            }
            if (!showQueue && style == Backdrop.DARK) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A1A1E), Color.Black))))
            } else if (showQueue || style == Backdrop.COVER) {
                // Cola abierta: no hay carátula grande, la tapa desenfocada ocupa toda la pantalla.
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High)
                    Box(Modifier.fillMaxSize().background(scrim))
                }
            } else {
                // Debajo de la carátula va la misma imagen dada vuelta y desenfocada, y entre las dos un fundido.
                Box(
                    Modifier
                        .offset(y = top)
                        .fillMaxWidth()
                        .height(boxHeight)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.verticalGradient(
                                    colorStops = Array(17) { k ->
                                        val t = k / 16f
                                        t to Color.Black.copy(alpha = smootherStep(t))
                                    },
                                    startY = 0f,
                                    endY = fadeHeight.toPx(),
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                ) {
                    AsyncImage(
                        soft, null,
                        Modifier.fillMaxSize().graphicsLayer { scaleY = -1f },
                        contentScale = ContentScale.FillBounds,
                        filterQuality = FilterQuality.High,
                    )
                    Box(Modifier.fillMaxSize().background(scrim))
                }
            }
        }
    }
}

internal fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

/**
 * Desenfoque real: achica la carátula y le pasa tres veces un promedio en cajas
 * (parecido a un gaussiano). Al estirarla queda un degradado suave, sin manchas ni cuadritos.
 */
internal object SoftBlur : Transformation {
    private const val WIDTH = 128
    private const val RADIUS = 10
    private const val PASSES = 3

    override val cacheKey = "softBlur:$WIDTH:$RADIUS:$PASSES"

    override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap {
        val source = if (input.config == Bitmap.Config.HARDWARE) input.copy(Bitmap.Config.ARGB_8888, false) else input
        val height = (WIDTH * source.height / source.width.toFloat()).toInt().coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(source, WIDTH, height, true)
        val pixels = IntArray(WIDTH * height)
        small.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, height)
        repeat(PASSES) {
            blur(pixels, WIDTH, height, horizontal = true)
            blur(pixels, WIDTH, height, horizontal = false)
        }
        return Bitmap.createBitmap(pixels, WIDTH, height, Bitmap.Config.ARGB_8888)
    }

    /** Una pasada de promedio por filas o columnas, con los bordes repetidos. */
    private fun blur(pixels: IntArray, width: Int, height: Int, horizontal: Boolean) {
        val lines = if (horizontal) height else width
        val length = if (horizontal) width else height
        val line = IntArray(length)
        val window = RADIUS * 2 + 1
        for (l in 0 until lines) {
            fun at(i: Int) = if (horizontal) l * width + i else i * width + l
            for (i in 0 until length) line[i] = pixels[at(i)]
            var r = 0
            var g = 0
            var b = 0
            for (k in -RADIUS..RADIUS) {
                val p = line[k.coerceIn(0, length - 1)]
                r += p shr 16 and 0xFF
                g += p shr 8 and 0xFF
                b += p and 0xFF
            }
            for (i in 0 until length) {
                pixels[at(i)] = (0xFF shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
                val out = line[(i - RADIUS).coerceIn(0, length - 1)]
                val inn = line[(i + RADIUS + 1).coerceIn(0, length - 1)]
                r += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
                g += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }
}

@Composable
private fun PlayButton(state: PlayerState, size: Dp, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(88.dp)) {
        val mode = if (state.buffering) 2 else if (state.isPlaying) 1 else 0
        Crossfade(mode, animationSpec = tween(180), label = "playMode") { m ->
            when (m) {
                2 -> CircularProgressIndicator(
                    Modifier.size(size * 0.8f).semantics { contentDescription = "Cargando" },
                    color = Color.White, strokeWidth = 4.dp, trackColor = Color(0x33FFFFFF),
                )
                1 -> Icon(Icons.Rounded.Pause, "Pausar", Modifier.size(size), tint = Color.White)
                else -> Icon(Icons.Rounded.PlayArrow, "Reproducir", Modifier.size(size), tint = Color.White)
            }
        }
    }
}

@Composable
private fun TransportButton(icon: ImageVector, label: String, size: Dp, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(88.dp)) {
        Icon(icon, label, Modifier.size(size), tint = Color.White)
    }
}

/** Barra redondeada sin perilla, para la posición y el volumen. [value] va de 0 a 1. */
@Composable
private fun LevelBar(
    value: Float,
    label: String,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinished)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); finish(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { change((it.x / size.width).coerceIn(0f, 1f)); finish() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                ) { event, _ -> change((event.position.x / size.width).coerceIn(0f, 1f)) }
            },
    ) {
        val bar = 7.dp.toPx()
        val top = androidx.compose.ui.geometry.Offset(0f, (size.height - bar) / 2)
        val radius = CornerRadius(bar / 2)
        drawRoundRect(Color(0x40FFFFFF), top, Size(size.width, bar), radius)
        drawRoundRect(Color(0xF2FFFFFF), top, Size(size.width * value.coerceIn(0f, 1f), bar), radius)
    }
}

/** Volumen multimedia del sistema; se relee para reflejar los botones físicos. */
@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    fun read() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
    var drag by remember { mutableStateOf<Float?>(null) }
    var system by remember { mutableFloatStateOf(read()) }
    LaunchedEffect(Unit) {
        while (true) {
            system = read()
            delay(500)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.VolumeDown, null, tint = Dim)
        LevelBar(
            value = drag ?: system,
            label = "Volumen",
            onChange = {
                drag = it
                // Falla si "No molestar" bloquea los cambios de volumen.
                runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0) }
            },
            onFinished = {
                system = read()
                drag = null
            },
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Dim)
    }
}

@Composable
private fun BottomActions(
    state: PlayerState,
    vm: MusicViewModel,
    queueOpen: Boolean,
    onArtist: () -> Unit,
    canAutoplay: Boolean,
    onQueue: () -> Unit,
    onLyrics: () -> Unit,
    lyricsOpen: Boolean,
    onOptions: () -> Unit,
    sleepOn: Boolean,
) {
    val context = LocalContext.current
    val device = outputName(context)
    Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        // Letra a la izquierda, espejo del botón de la cola a la derecha.
        IconButton(
            onLyrics,
            Modifier.clip(CircleShape).background(if (lyricsOpen) Color(0x33FFFFFF) else Color.Transparent),
        ) {
            Icon(Icons.Rounded.Lyrics, "Letra", tint = Color(0xE6FFFFFF))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row(
                Modifier.clip(CircleShape).background(Color(0x22FFFFFF)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (queueOpen) {
                    PillButton(Icons.Rounded.Shuffle, "Aleatorio", state.shuffle, vm::toggleShuffle)
                    PillDivider()
                    PillButton(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne
                        else Icons.Rounded.Repeat,
                        "Repetir",
                        state.repeatMode != Player.REPEAT_MODE_OFF,
                        vm::cycleRepeat,
                    )
                    PillDivider()
                    // La reproducción infinita se arma con la música del teléfono.
                    if (canAutoplay) {
                        PillDivider()
                        PillButton(Icons.Rounded.AllInclusive, "Reproducción infinita", state.autoplay, vm::toggleAutoplay)
                    }
                } else {
                    PillButton(Icons.Rounded.Headphones, "Salida de audio") { openBluetoothSettings(context) }
                    PillDivider()
                    PillButton(Icons.Rounded.Person, "Ir al artista", onClick = onArtist)
                    PillDivider()
                    PillButton(Icons.Rounded.Timer, "Velocidad y temporizador", state.speed != 1f || sleepOn, onOptions)
                }
            }
        }
        IconButton(
            onQueue,
            Modifier.clip(CircleShape).background(if (queueOpen) Color(0x33FFFFFF) else Color.Transparent),
        ) {
            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, "Cola de reproducción", tint = Color(0xE6FFFFFF))
        }
    }
    Text(device, Modifier.padding(top = 14.dp), fontSize = 12.sp, color = Dim, textAlign = TextAlign.Center)
}

/** [active] es null en los botones que no son de encendido y apagado. */
@Composable
private fun PillButton(icon: ImageVector, label: String, active: Boolean? = null, onClick: () -> Unit) {
    IconButton(
        onClick,
        Modifier
            .width(56.dp)
            .background(if (active == true) Color(0x40FFFFFF) else Color.Transparent)
            .semantics { if (active != null) selected = active },
    ) {
        Icon(icon, label, tint = Color.White)
    }
}

@Composable
private fun PillDivider() {
    Box(Modifier.size(1.dp, 28.dp).background(Color(0x33FFFFFF)))
}

/**
 * Nombre de la salida más probable (auriculares si hay conectados).
 * Se llama en cada recomposición, así que sigue las conexiones mientras suena.
 */
private fun outputName(context: Context): String {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val priority = listOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
    )
    val external = priority.firstNotNullOfOrNull { type -> outputs.firstOrNull { it.type == type } }
    return external?.productName?.toString() ?: "Altavoz del teléfono"
}

private fun openBluetoothSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: ActivityNotFoundException) {
    }
}

/** "Letra" con una raya debajo que marca el botón; al tocarlo se elige de qué fuente sale la letra. */
@Composable
private fun LyricsSourceTab(song: Song, vm: MusicViewModel, open: Boolean, setOpen: (Boolean) -> Unit) {
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val current = lyrics.result?.source
    Box(Modifier.padding(bottom = 10.dp)) {
        Column(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = "Cambiar de proveedor de letra") { setOpen(true) }
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (current != null) "Letra · $current" else "Letra",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            )
            Box(Modifier.padding(top = 3.dp).size(34.dp, 3.dp).clip(CircleShape).background(Color.White))
        }
        DropdownMenu(open, { setOpen(false) }) {
            DropdownMenuItem(
                text = { Text(if (lyrics.forced == null) "Automático  ✓" else "Automático") },
                onClick = { setOpen(false); if (lyrics.forced != null) vm.chooseLyricsSource(song, null) },
            )
            com.droxm.musica.data.lyrics.Lyrics.ordered().forEach { provider ->
                DropdownMenuItem(
                    text = { Text(if (lyrics.forced == provider.id) "${provider.name}  ✓" else provider.name) },
                    onClick = { setOpen(false); vm.chooseLyricsSource(song, provider.id) },
                )
            }
        }
    }
}
