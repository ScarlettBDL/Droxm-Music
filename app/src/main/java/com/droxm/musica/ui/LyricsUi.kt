package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import com.droxm.musica.LyricsExtras
import com.droxm.musica.data.lyrics.LyricsTranslate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.droxm.musica.data.lyrics.Lyrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droxm.musica.MusicViewModel
import com.droxm.musica.PlayerState
import com.droxm.musica.data.Song
import com.droxm.musica.data.lyrics.Alignment as VoiceAlignment
import com.droxm.musica.data.lyrics.LyricLine
import com.droxm.musica.data.lyrics.LyricsResult
import com.droxm.musica.data.lyrics.Sync

private val Dimmed = Color(0x61FFFFFF)

/** La letra del tema que suena: con tiempos se resalta la línea actual; sin tiempos se muestra tal cual. */
@Composable
fun LyricsPanel(
    song: Song, state: PlayerState, vm: MusicViewModel, modifier: Modifier = Modifier,
    scrollHint: androidx.compose.ui.input.nestedscroll.NestedScrollConnection? = null,
) {
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    LaunchedEffect(song.id) { vm.loadLyrics(song) }
    val extras by vm.lyricsExtras.collectAsStateWithLifecycle()
    Box(modifier, contentAlignment = Alignment.Center) {
        val result = lyrics.result
        when {
            lyrics.songId != song.id || lyrics.loading ->
                CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp, trackColor = Color(0x33FFFFFF))
            result == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("No encontré la letra de este tema."), color = Color(0xB3FFFFFF), fontSize = 16.sp)
                Text(
                    tr("Reintentar"),
                    Modifier.padding(top = 14.dp).clickable { vm.retryLyrics(song) }.padding(12.dp),
                    color = Color.White, fontWeight = FontWeight.SemiBold,
                )
            }
            else -> {
                // Con traducción (o letras latinas) esa va en primer plano y el original queda chico debajo.
                val view = remember(result, extras) { LyricsView.of(result, extras) }
                val canRoman = remember(result) { LyricsTranslate.needsRoman(result.lines.map { it.text }) }
                LyricsList(view.result, view.secondary, state.positionMs, state.isPlaying, scrollHint) { vm.seekTo(it) }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canRoman) {
                        LyricsToolButton(Icons.Rounded.Language, tr("Pasar a letras latinas"), extras.roman, extras.busy && extras.roman, vm::toggleRoman)
                    } else Spacer(Modifier.size(46.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        extras.error?.let {
                            Text(it, Modifier.padding(horizontal = 8.dp), fontSize = 11.sp, color = Color(0xB3FFFFFF), textAlign = TextAlign.Center)
                        }
                    }
                    LyricsToolButton(Icons.Rounded.Translate, tr("Traducir la letra"), extras.translate, extras.busy && extras.translate, vm::toggleTranslation)
                }
            }
        }
    }
}

/** Qué se dibuja: la letra a mostrar en grande y, por línea, el texto chico de abajo. */
private class LyricsView(val result: LyricsResult, val secondary: List<String?>) {
    companion object {
        fun of(result: LyricsResult, extras: LyricsExtras): LyricsView {
            val fresh = extras.source === result
            val translation = extras.translation.takeIf { extras.translate && fresh }
            val roman = extras.romanText.takeIf { extras.roman && fresh }
            val originals = result.lines.map { it.text }
            return when {
                translation != null -> LyricsView(
                    LyricsResult(result.source, LyricsTranslate.timed(result, translation), result.sync),
                    originals.indices.map { roman?.getOrNull(it) ?: originals[it] },
                )
                roman != null -> LyricsView(
                    LyricsResult(result.source, LyricsTranslate.timed(result, roman), result.sync),
                    originals,
                )
                else -> LyricsView(result, emptyList())
            }
        }
    }
}

@Composable
private fun LyricsToolButton(icon: ImageVector, label: String, on: Boolean, busy: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape)
            .background(if (on) Color(0x4DFFFFFF) else Color(0x26FFFFFF))
            .border(0.8.dp, Color(if (on) 0x80FFFFFF else 0x33FFFFFF), CircleShape)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp, trackColor = Color(0x33FFFFFF))
        else Icon(icon, label, Modifier.size(24.dp), tint = Color.White)
    }
}

@Composable
private fun LyricsList(
    result: LyricsResult, secondary: List<String?>, positionMs: Long, playing: Boolean,
    scrollHint: androidx.compose.ui.input.nestedscroll.NestedScrollConnection?, onSeek: (Long) -> Unit,
) {
    val lines = result.lines
    val synced = result.sync != Sync.NONE
    // Reloj propio entre dos avisos del reproductor, para que el pintado de las palabras sea fluido.
    var clock by remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, playing) {
        clock = positionMs
        if (playing) {
            val base = System.nanoTime()
            while (isActive) {
                withFrameNanos { }
                clock = positionMs + (System.nanoTime() - base) / 1_000_000
            }
        }
    }
    val active = if (synced) lines.indexOfLast { it.timeMs <= positionMs + 150 } else -1
    val listState = rememberLazyListState()
    LaunchedEffect(active, lines) {
        if (active >= 0) {
            // Quedan dos líneas anteriores a la vista, la actual y el resto debajo.
            var target = active
            var left = 2
            while (target > 0 && left > 0) {
                target--
                if (lines[target].text.isNotBlank()) left--
            }
            listState.animateScrollToItem(target, 0)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().let { if (scrollHint != null) it.nestedScroll(scrollHint) else it }, listState, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 120.dp)) {
        itemsIndexed(lines) { index, line ->
            if (line.text.isBlank()) Spacer(Modifier.height(18.dp)) else LyricRow(
                line, secondary.getOrNull(index)?.takeIf { it.isNotBlank() && it != line.text },
                index, kotlin.math.abs(index - active), index == active, synced, clock, onSeek,
            )
        }
        item {
            Text(
                tr("Letra: %s", tr(result.source)),
                Modifier.padding(top = 28.dp), fontSize = 12.sp, color = Dimmed,
            )
        }
    }
}

/** Lo que una fila muestra; si cambia (traducción, letras latinas) el texto se renueva con animación. */
private data class RowContent(val text: String, val secondary: String?)

@Composable
private fun LyricRow(
    line: LyricLine, secondary: String?, index: Int, distance: Int,
    isActive: Boolean, synced: Boolean, positionMs: Long, onSeek: (Long) -> Unit,
) {
    val alpha by animateFloatAsState(if (!synced || isActive) 1f else 0.38f, tween(450), label = "lyricAlpha")
    val scale by animateFloatAsState(if (synced && !isActive) 0.94f else 1f, tween(450), label = "lyricScale")
    // Al aparecer cada línea entra con un fundido, una tras otra.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(minOf(index, 10) * 45L); shown = true }
    val entry by animateFloatAsState(if (shown) 1f else 0f, tween(500), label = "lyricEntry")
    val other = line.alignment == VoiceAlignment.OTHER
    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                scaleX = scale; scaleY = scale
                transformOrigin = TransformOrigin(if (other) 1f else 0f, 0.5f)
                translationY = (1f - entry) * 24f
            }
            .alpha(entry)
            .let {
                if (synced) it.clickable(remember { MutableInteractionSource() }, null) { onSeek(line.timeMs) } else it
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = if (other) Alignment.End else Alignment.Start,
    ) {
        // Cascada: las líneas cercanas a la actual cambian primero y las lejanas después.
        val wait = distance.coerceAtMost(8) * 55
        AnimatedContent(
            RowContent(line.text, secondary),
            Modifier.fillMaxWidth(),
            transitionSpec = {
                (fadeIn(tween(480, wait, FastOutSlowInEasing)) + slideInVertically(tween(480, wait, FastOutSlowInEasing)) { it / 2 })
                    .togetherWith(fadeOut(tween(260, wait)) + slideOutVertically(tween(320, wait, FastOutSlowInEasing)) { -it / 3 })
                    .using(SizeTransform(clip = false) { _, _ -> tween(420, wait, FastOutSlowInEasing) })
            },
            label = "lyricSwap",
        ) { content ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = if (other) Alignment.End else Alignment.Start) {
                val painting = isActive && line.words.isNotEmpty() && content.text == line.text
                val text = if (painting) {
                    buildAnnotatedString {
                        line.words.forEachIndexed { i, word ->
                            val end = word.endMs ?: line.words.getOrNull(i + 1)?.startMs ?: (word.startMs + 400)
                            val p = ((positionMs - word.startMs).toFloat() / (end - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                            // La palabra que se está pintando brilla un poco hasta quedar completa.
                            val glow = if (p <= 0f || p >= 1f) 0f else 0.85f * (1f - p * p)
                            val shadow = if (glow > 0f) Shadow(Color.White.copy(alpha = glow), Offset.Zero, 22f) else null
                            withStyle(SpanStyle(color = lerp(Dimmed, Color.White, p), shadow = shadow)) { append(word.text) }
                        }
                    }
                } else buildAnnotatedString { append(content.text) }
                Text(
                    text,
                    Modifier.fillMaxWidth(),
                    color = Color.White.copy(alpha = if (synced) alpha else 0.92f),
                    fontSize = if (synced) 26.sp else 20.sp,
                    lineHeight = if (synced) 32.sp else 28.sp,
                    fontWeight = if (synced) FontWeight.Bold else FontWeight.Medium,
                    textAlign = if (other) TextAlign.End else TextAlign.Start,
                )
                if (content.secondary != null) {
                    Text(
                        content.secondary,
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        color = Color.White.copy(alpha = if (!synced || isActive) 0.62f else 0.3f),
                        fontSize = if (synced) 15.sp else 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = if (other) TextAlign.End else TextAlign.Start,
                    )
                }
            }
        }
    }
}

/** "Letra" con una raya debajo, a la izquierda; al tocarlo se elige de qué fuente sale la letra. */
@Composable
fun LyricsSourceTab(song: Song, vm: MusicViewModel) {
    var open by remember { mutableStateOf(false) }
    val setOpen = { v: Boolean -> open = v }
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val current = lyrics.result?.source
    // 14 dp de aquí + 14 dp de relleno del botón: el texto cae en el margen de 28 dp del título.
    Box(Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, bottom = 4.dp), contentAlignment = Alignment.CenterStart) {
        Column(
            Modifier
                .width(IntrinsicSize.Max)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = tr("Cambiar de proveedor de letra")) { setOpen(true) }
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (current != null) tr("Letra · %s", tr(current)) else tr("Letra"),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            )
            Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White))
        }
        if (open) {
            LyricsSourceSheet(
                song = song,
                forced = lyrics.forced,
                current = current,
                providers = Lyrics.ordered(),
                onPick = { id ->
                    setOpen(false)
                    if (id != lyrics.forced) vm.chooseLyricsSource(song, id)
                },
                onDismiss = { setOpen(false) },
            )
        }
    }
}
