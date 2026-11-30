@file:OptIn(ExperimentalMaterial3Api::class)

package com.droxm.musica.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.droxm.musica.data.Song
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val Dim = Color(0x99FFFFFF)

@Composable
fun MiniPlayer(song: Song, state: PlayerState, vm: MusicViewModel, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(GlassColor)
            .border(1.dp, GlassBorder, CircleShape)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.artwork, Modifier.size(40.dp))
        TitleBlock(song.title, song.artist, Modifier.weight(1f).padding(horizontal = 12.dp))
        IconButton(vm::togglePlay) {
            Icon(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (state.isPlaying) "Pausar" else "Reproducir",
                Modifier.size(32.dp),
            )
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
    var showQueue by remember { mutableStateOf(false) }
    val duration = state.durationMs.coerceAtLeast(1).toFloat()
    val position = drag?.let { (it * duration).toLong() } ?: state.positionMs

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Deslizar hacia abajo cierra; además evita que los toques pasen a la pantalla de atrás.
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total > 120.dp.toPx()) onClose() },
                ) { _, amount -> total += amount }
            }
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Backdrop(song)

        BoxWithConstraints(Modifier.fillMaxSize()) {
            // En pantallas bajas o apaisadas la carátula se achica para que entren los controles.
            val artHeight = minOf(maxWidth, maxHeight * 0.48f)
            AsyncImage(
                song.artwork, null,
                Modifier
                    .fillMaxWidth()
                    .height(artHeight)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // La parte de abajo se funde con el fondo.
                        drawRect(
                            Brush.verticalGradient(0.68f to Color.Black, 1f to Color.Transparent),
                            blendMode = BlendMode.DstIn,
                        )
                    },
                contentScale = ContentScale.Crop,
            )
        }

        Column(
            Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.clickable(onClickLabel = "Cerrar", onClick = onClose).padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                Box(Modifier.size(48.dp, 6.dp).clip(CircleShape).background(Color(0xCCFFFFFF)))
            }
            if (from.isNotEmpty()) {
                Text(
                    "Reproduciendo desde $from",
                    Modifier.padding(horizontal = 24.dp),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))

            Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            song.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontSize = 20.sp, color = Dim,
                        )
                    }
                    IconButton(
                        { vm.toggleFavorite(song.id) },
                        Modifier.clip(CircleShape).background(Color(0x22FFFFFF)),
                    ) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    SongMenu(
                        song, isFavorite, actions,
                        Modifier.clip(CircleShape).background(Color(0x22FFFFFF)),
                        horizontal = true, tint = Color.White,
                    )
                }
                Spacer(Modifier.height(20.dp))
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

            Spacer(Modifier.weight(0.6f))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                TransportButton(Icons.Rounded.FastRewind, "Anterior", 56.dp, vm::previous)
                TransportButton(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (state.isPlaying) "Pausar" else "Reproducir",
                    68.dp, vm::togglePlay,
                )
                TransportButton(Icons.Rounded.FastForward, "Siguiente", 56.dp, vm::next)
            }
            Spacer(Modifier.weight(0.6f))

            VolumeRow()
            Spacer(Modifier.height(12.dp))
            BottomActions(
                state = state,
                vm = vm,
                onArtist = { actions.openArtist(song.artist) },
                onQueue = { showQueue = true },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showQueue) {
        ModalBottomSheet({ showQueue = false }) {
            val byId = remember(library) { library.associateBy { it.id } }
            SectionTitle("En cola")
            LazyColumn(Modifier.fillMaxWidth()) {
                items(queue, key = { it.index }) { entry ->
                    byId[entry.songId]?.let { item ->
                        TrackRow(
                            item.artwork, item.title, item.artist,
                            onClick = { vm.playAt(entry.index) },
                            isCurrent = item.id == state.currentId,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fondo desenfocado: la carátula pedida a muy baja resolución y estirada.
 * Así funciona en cualquier versión (Modifier.blur recién existe desde Android 12).
 */
@Composable
private fun Backdrop(song: Song) {
    val context = LocalContext.current
    val tiny = remember(song.artwork) {
        ImageRequest.Builder(context).data(song.artwork).size(8).allowHardware(false).build()
    }
    AsyncImage(tiny, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Color(0x66000000)))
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
private fun BottomActions(state: PlayerState, vm: MusicViewModel, onArtist: () -> Unit, onQueue: () -> Unit) {
    val context = LocalContext.current
    val device = outputName(context)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton(vm::toggleShuffle) {
            Icon(Icons.Rounded.Shuffle, "Aleatorio", tint = activeTint(state.shuffle))
        }
        IconButton(vm::cycleRepeat) {
            Icon(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                "Repetir",
                tint = activeTint(state.repeatMode != Player.REPEAT_MODE_OFF),
            )
        }
        Row(
            Modifier.clip(CircleShape).background(Color(0x22FFFFFF)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton({ openBluetoothSettings(context) }, Modifier.width(64.dp)) {
                Icon(Icons.Rounded.Headphones, "Salida de audio")
            }
            Box(Modifier.size(1.dp, 28.dp).background(Color(0x33FFFFFF)))
            IconButton(onArtist, Modifier.width(64.dp)) { Icon(Icons.Rounded.Person, "Ir al artista") }
        }
        IconButton(onQueue) {
            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, "Cola de reproducción", tint = Dim)
        }
    }
    Text(device, Modifier.padding(top = 8.dp), fontSize = 12.sp, color = Dim, textAlign = TextAlign.Center)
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

private fun activeTint(active: Boolean): Color = if (active) Color.White else Color(0x66FFFFFF)
