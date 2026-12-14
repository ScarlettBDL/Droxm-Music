package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import android.widget.Toast
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.droxm.musica.data.Playlist
import com.droxm.musica.data.Song

private val GlassShape = RoundedCornerShape(30.dp)
private val Pink = Color(0xFFFF5C7A)

/**
 * Tarjeta de vidrio: lo de atrás se desenfoca (Android 12 o más), la carátula tiñe el panel
 * y un borde claro marca el canto, como el vidrio líquido de iOS.
 */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    tint: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                window.setDimAmount(0.28f)
                if (Build.VERSION.SDK_INT >= 31) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                    window.attributes = window.attributes.also { it.blurBehindRadius = 36 }
                }
            }
        }
        val haptics = LocalHapticFeedback.current
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (com.droxm.musica.data.Prefs.haptics.value) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            shown = true
        }
        val t by animateFloatAsState(
            if (shown) 1f else 0f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "glassIn",
        )
        val context = LocalContext.current
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(
                Modifier
                    .padding(horizontal = 22.dp)
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val scale = 0.86f + 0.14f * t
                        scaleX = scale
                        scaleY = scale
                        alpha = t.coerceIn(0f, 1f)
                    }
                    .clip(GlassShape)
                    .background(Color(0xFF17171B)),
            ) {
                if (tint != null) {
                    AsyncImage(
                        remember(tint) {
                            ImageRequest.Builder(context).data(tint).size(128).allowHardware(false)
                                .transformations(SoftBlur).build()
                        },
                        null, Modifier.matchParentSize().graphicsLayer { alpha = 0.8f },
                        contentScale = ContentScale.Crop,
                    )
                }
                // Brillo del vidrio: más claro arriba a la izquierda, sombra suave al fondo.
                Box(
                    Modifier.matchParentSize().background(
                        Brush.linearGradient(listOf(Color(0x38FFFFFF), Color(0x0AFFFFFF), Color(0x40000000)))
                    )
                )
                Box(Modifier.matchParentSize().background(Color(0x40000000)))
                Column(content = content)
                Box(
                    Modifier.matchParentSize().border(
                        1.2.dp,
                        Brush.linearGradient(listOf(Color(0xA6FFFFFF), Color(0x14FFFFFF), Color(0x59FFFFFF))),
                        GlassShape,
                    )
                )
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Color.White, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Color(0x2EFFFFFF))
                .border(0.8.dp, Color(0x40FFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(26.dp), tint = tint) }
        Text(
            label, Modifier.padding(top = 6.dp), fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun GlassRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x24FFFFFF)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp))
        }
        Text(label, Modifier.padding(start = 14.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SourceRow(title: String, subtitle: String, selected: Boolean, badge: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color(0x26FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                if (badge != null) {
                    Text(
                        badge,
                        Modifier.padding(start = 8.dp).clip(CircleShape).background(Color(0x2EFFFFFF))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (subtitle.isNotBlank()) {
                Text(subtitle, Modifier.padding(top = 2.dp), fontSize = 12.sp, color = Color(0x99FFFFFF), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) Icon(Icons.Rounded.Check, tr("Elegida"), Modifier.padding(start = 12.dp).size(22.dp), tint = Pink)
    }
}

/** De qué fuente sale la letra: automático (por prioridad) o una puntual. Mismo vidrio que el menú de un tema. */
@Composable
fun LyricsSourceSheet(
    song: Song,
    forced: String?,
    current: String?,
    providers: List<com.droxm.musica.data.lyrics.LyricsProvider>,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassDialog(onDismiss, tint = song.artwork) {
        Text(
            tr("Fuente de la letra"),
            Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 6.dp),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xB3FFFFFF),
        )
        Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
            SourceRow(
                tr("Automático"),
                if (current != null) tr("Según tu orden de prioridad · ahora: %s", tr(current)) else tr("Según tu orden de prioridad"),
                forced == null,
            ) { onPick(null) }
            providers.forEach { provider ->
                SourceRow(
                    tr(provider.name), tr(provider.description), forced == provider.id,
                    badge = if (provider.wordSync) tr("Por palabra") else null,
                ) { onPick(provider.id) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** El menú que se abre al mantener apretado un tema (o con los tres puntos). */
@Composable
fun SongSheet(
    song: Song,
    isFavorite: Boolean,
    actions: SongActions,
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    fun done(message: String, action: () -> Unit) {
        onDismiss()
        action()
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    var page by remember { mutableStateOf("menu") }
    GlassDialog(onDismiss, tint = song.artwork) {
        AnimatedContent(
            page,
            transitionSpec = {
                val forward = targetState != "menu"
                (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { if (forward) it / 5 else -it / 5 })
                    .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { if (forward) -it / 6 else it / 6 })
            },
            label = "glassPage",
        ) { current ->
            if (current == "menu") {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(song.artwork, Modifier.size(58.dp), corner = 12.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(song.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, fontSize = 14.sp, color = Color(0xB3FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        QuickAction(Icons.AutoMirrored.Rounded.PlaylistPlay, tr("Siguiente"), Modifier.weight(1f)) {
                            done(tr("Suena a continuación")) { actions.playNext(song) }
                        }
                        QuickAction(Icons.AutoMirrored.Rounded.QueueMusic, tr("A la cola"), Modifier.weight(1f)) {
                            done(tr("Agregada a la cola")) { actions.addToQueue(song) }
                        }
                        QuickAction(Icons.AutoMirrored.Rounded.PlaylistAdd, tr("Playlist"), Modifier.weight(1f)) { page = "playlists" }
                        QuickAction(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (isFavorite) tr("Quitar") else tr("Favorita"),
                            Modifier.weight(1f),
                            tint = if (isFavorite) Pink else Color.White,
                        ) {
                            done(if (isFavorite) tr("Quitada de favoritos") else tr("Agregada a favoritos")) { actions.toggleFavorite(song) }
                        }
                    }
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().height(0.8.dp).background(Color(0x33FFFFFF)))
                    GlassRow(Icons.Rounded.Person, tr("Ir al artista")) { onDismiss(); actions.openArtist(song) }
                    if (song.isLocal) GlassRow(Icons.Rounded.Album, tr("Ir al álbum")) { onDismiss(); actions.openAlbum(song) }
                    GlassRow(Icons.Rounded.Share, tr("Compartir")) {
                        onDismiss()
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                        if (song.isLocal) {
                            send.setType("audio/*").putExtra(android.content.Intent.EXTRA_STREAM, song.uri)
                                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } else {
                            send.setType("text/plain").putExtra(
                                android.content.Intent.EXTRA_TEXT,
                                "${song.title} — ${song.artist}\nhttps://music.youtube.com/watch?v=${song.uri.lastPathSegment}",
                            )
                        }
                        runCatching {
                            context.startActivity(android.content.Intent.createChooser(send, tr("Compartir")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                    val videoId = song.uri.takeIf { it.scheme == "droxm-stream" }?.lastPathSegment
                    if (videoId != null) {
                        if (isDownloaded(videoId)) {
                            GlassRow(Icons.Rounded.Delete, tr("Borrar descarga")) {
                                onDismiss()
                                actions.deleteDownload(song)
                            }
                        } else {
                            GlassRow(Icons.Rounded.Download, tr("Descargar")) {
                                done(tr("Descargando 1 canción")) { actions.downloadAll(listOf(song), null, listOf(song)) }
                            }
                        }
                    }
                    if (onRemove != null) {
                        GlassRow(Icons.Rounded.RemoveCircleOutline, tr("Quitar de esta playlist")) { onDismiss(); onRemove() }
                    }
                }
            } else {
                PlaylistPicker(
                    song, actions.playlists,
                    onBack = { page = "menu" },
                    onPick = { playlist -> done(tr("Agregada a %s", playlist.name)) { actions.addToPlaylist(playlist, song) } },
                    onCreate = { name -> done(tr("Playlist creada")) { actions.createPlaylist(name, song) } },
                )
            }
        }
    }
}

@Composable
private fun PlaylistPicker(
    song: Song,
    playlists: List<Playlist>,
    onBack: () -> Unit,
    onPick: (Playlist) -> Unit,
    onCreate: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(playlists.isEmpty()) }
    var name by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Volver"))
            }
            Text(tr("Agregar a una playlist"), Modifier.padding(start = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (creating) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0x26FFFFFF))
                        .border(0.8.dp, Color(0x40FFFFFF), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (name.isEmpty()) Text(tr("Nombre de la playlist"), color = Color(0x80FFFFFF), fontSize = 16.sp)
                    BasicTextField(
                        name, { name = it.take(60) },
                        Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onCreate(name) }),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.clip(CircleShape).background(if (name.isBlank()) Color(0x26FFFFFF) else Color.White)
                        .clickable(enabled = name.isNotBlank()) { onCreate(name) }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                ) { Text(tr("Crear"), color = if (name.isBlank()) Color(0x80FFFFFF) else Color.Black, fontWeight = FontWeight.SemiBold) }
            }
        } else {
            GlassRow(Icons.Rounded.Add, tr("Nueva playlist")) { creating = true }
        }
        playlists.forEach { playlist ->
            val already = playlist.songs.any { it.id == song.id }
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !already) { onPick(playlist) }.padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(playlist.songs.firstOrNull()?.artwork, Modifier.size(44.dp), corner = 8.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(playlist.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (already) tr("Ya está en esta playlist") else if (playlist.songs.size == 1) tr("1 canción") else tr("%s canciones", playlist.songs.size),
                        fontSize = 12.sp, color = Color(0x99FFFFFF),
                    )
                }
                if (already) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp))
            }
        }
    }
}

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** Velocidad y temporizador para dormir; se usa en el reproductor y en los ajustes. */
@Composable
fun SpeedAndSleep(vm: com.droxm.musica.MusicViewModel, sleep: com.droxm.musica.SleepState, speed: Float) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(tr("Velocidad"), Modifier.padding(horizontal = 22.dp, vertical = 8.dp), fontSize = 14.sp, color = Color(0xB3FFFFFF))
        val speedNames = SPEEDS.map { if (it == 1f) tr("Normal") else "${it}x".replace(".0x", "x") }
        Pills(
            speedNames.indices.toList(),
            SPEEDS.indexOfFirst { it == speed }.coerceAtLeast(0),
            { speedNames[it] },
            onSelect = { vm.setSpeed(SPEEDS[it]) },
        )
        Text(
            if (sleep.active) tr("Temporizador: activo") else tr("Temporizador para dormir"),
            Modifier.padding(horizontal = 22.dp, vertical = 8.dp).padding(top = 6.dp),
            fontSize = 14.sp, color = Color(0xB3FFFFFF),
        )
        val options = listOf(tr("Apagado"), "15 min", "30 min", "45 min", "1 h", tr("Fin del tema"))
        val selected = when {
            sleep.afterTrack -> 5
            sleep.endsAt == null -> 0
            else -> {
                val left = (sleep.endsAt - System.currentTimeMillis()) / 60_000
                when { left > 45 -> 4; left > 30 -> 3; left > 15 -> 2; else -> 1 }
            }
        }
        Pills(options.indices.toList(), selected, { options[it] }, onSelect = { i ->
            when (i) {
                0 -> vm.setSleep(null)
                1 -> vm.setSleep(15)
                2 -> vm.setSleep(30)
                3 -> vm.setSleep(45)
                4 -> vm.setSleep(60)
                else -> vm.setSleep(null, afterTrack = true)
            }
        })
    }
}

@Composable
fun PlayerOptionsSheet(vm: com.droxm.musica.MusicViewModel, sleep: com.droxm.musica.SleepState, onDismiss: () -> Unit) {
    val state by vm.player.collectAsStateWithLifecycle()
    GlassDialog(onDismiss) {
        Text(tr("Reproducción"), Modifier.padding(start = 22.dp, top = 22.dp, bottom = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        SpeedAndSleep(vm, sleep, state.speed)
        Spacer(Modifier.height(14.dp))
    }
}
