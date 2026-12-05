package com.droxm.musica.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
    Box(modifier, contentAlignment = Alignment.Center) {
        val result = lyrics.result
        when {
            lyrics.songId != song.id || lyrics.loading ->
                CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp, trackColor = Color(0x33FFFFFF))
            result == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No encontré la letra de este tema.", color = Color(0xB3FFFFFF), fontSize = 16.sp)
                Text(
                    "Reintentar",
                    Modifier.padding(top = 14.dp).clickable { vm.retryLyrics(song) }.padding(12.dp),
                    color = Color.White, fontWeight = FontWeight.SemiBold,
                )
            }
            else -> LyricsList(result, state.positionMs, scrollHint) { vm.seekTo(it) }
        }
    }
}

@Composable
private fun LyricsList(
    result: LyricsResult, positionMs: Long,
    scrollHint: androidx.compose.ui.input.nestedscroll.NestedScrollConnection?, onSeek: (Long) -> Unit,
) {
    val lines = result.lines
    val synced = result.sync != Sync.NONE
    val active = if (synced) lines.indexOfLast { it.timeMs <= positionMs + 150 } else -1
    val listState = rememberLazyListState()
    LaunchedEffect(active, lines) {
        if (active >= 0) {
            val third = listState.layoutInfo.viewportSize.height / 3
            listState.animateScrollToItem(active, -third)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().let { if (scrollHint != null) it.nestedScroll(scrollHint) else it }, listState, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 120.dp)) {
        itemsIndexed(lines) { index, line ->
            if (line.text.isBlank()) Spacer(Modifier.height(18.dp)) else LyricRow(line, index == active, synced, positionMs, onSeek)
        }
        item {
            Text(
                "Letra: ${result.source}",
                Modifier.padding(top = 28.dp), fontSize = 12.sp, color = Dimmed,
            )
        }
    }
}

@Composable
private fun LyricRow(line: LyricLine, isActive: Boolean, synced: Boolean, positionMs: Long, onSeek: (Long) -> Unit) {
    val alpha by animateFloatAsState(if (!synced || isActive) 1f else 0.38f, tween(300), label = "lyricAlpha")
    val text = if (isActive && line.words.isNotEmpty()) {
        buildAnnotatedString {
            line.words.forEach { word ->
                withStyle(SpanStyle(color = if (positionMs >= word.startMs) Color.White else Dimmed)) { append(word.text) }
            }
        }
    } else buildAnnotatedString { append(line.text) }
    Text(
        text,
        Modifier.fillMaxWidth()
            .let {
                if (synced) it.clickable(remember { MutableInteractionSource() }, null) { onSeek(line.timeMs) } else it
            }
            .padding(vertical = 8.dp),
        color = Color.White.copy(alpha = if (synced) alpha else 0.92f),
        fontSize = if (synced) 26.sp else 20.sp,
        lineHeight = if (synced) 32.sp else 28.sp,
        fontWeight = if (synced) FontWeight.Bold else FontWeight.Medium,
        textAlign = if (line.alignment == VoiceAlignment.OTHER) TextAlign.End else TextAlign.Start,
    )
}
