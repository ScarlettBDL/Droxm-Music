package com.droxm.musica.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droxm.musica.MusicViewModel
import com.droxm.musica.data.DownloadState
import com.droxm.musica.data.Downloads
import com.droxm.musica.data.OfflineLists
import com.droxm.musica.data.Song
import com.droxm.musica.i18n.tr

/** La cola (con cancelar y reintentar) y lo que ya está en el teléfono (con borrar). */
@Composable
fun DownloadsScreen(
    vm: MusicViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, from: String) -> Unit,
) {
    val active by Downloads.active.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val waiting by Downloads.waiting.collectAsStateWithLifecycle()
    val offline by OfflineLists.state.collectAsStateWithLifecycle()
    val pending = active.entries.filter { it.value !is DownloadState.Done }
    val done = offline.songs.filterKeys { it in saved }.values.sortedBy { it.title.lowercase() }
    var deleting by remember { mutableStateOf<List<Song>?>(null) }
    val downloadsTitle = tr("Descargas")

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Volver")) }
                Text(downloadsTitle, Modifier.padding(start = 4.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (pending.isNotEmpty()) {
            item {
                SectionTitle(if (waiting) tr("Esperando wifi") else tr("En curso")) {
                    TextButton({ Downloads.cancelAll() }) { Text(tr("Cancelar todo")) }
                }
            }
            items(pending, key = { "active-${it.key}" }) { (videoId, state) ->
                val track = Downloads.trackOf(videoId)
                val status = when (state) {
                    is DownloadState.Running -> "${(state.fraction * 100).toInt()} %"
                    is DownloadState.Failed -> state.reason
                    else -> tr("En cola")
                }
                Column {
                    TrackRow(track?.thumbnailUrl, track?.title ?: videoId, status, onClick = {}) {
                        Row {
                            if (state is DownloadState.Failed) {
                                IconButton({ vm.retryDownload(videoId) }) { Icon(Icons.Rounded.Refresh, tr("Reintentar")) }
                            }
                            IconButton({ Downloads.cancel(videoId) }) { Icon(Icons.Rounded.Close, tr("Cancelar")) }
                        }
                    }
                    if (state is DownloadState.Running) {
                        LinearProgressIndicator(
                            progress = { state.fraction },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
        if (done.isNotEmpty()) {
            item {
                SectionTitle(tr("Descargadas (%s)", done.size)) {
                    TextButton({ deleting = done }) { Text(tr("Borrar todas")) }
                }
            }
            items(done, key = { "done-${it.id}" }) { song ->
                TrackRow(
                    song.artwork, song.title, song.artistAndDuration,
                    onClick = { onPlay(done, done.indexOf(song), downloadsTitle) },
                ) {
                    IconButton({ deleting = listOf(song) }) { Icon(Icons.Rounded.Delete, tr("Borrar descarga")) }
                }
            }
        }
        if (pending.isEmpty() && done.isEmpty()) item { Message(tr("Todavía no descargaste nada.")) }
    }

    deleting?.let { songs ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr("¿Borrar del teléfono?")) },
            text = { Text(songs.singleOrNull()?.title ?: tr("%s canciones", songs.size)) },
            confirmButton = {
                TextButton({
                    songs.forEach(vm::deleteDownload)
                    deleting = null
                }) { Text(tr("Borrar")) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(tr("Cancelar")) } },
        )
    }
}
