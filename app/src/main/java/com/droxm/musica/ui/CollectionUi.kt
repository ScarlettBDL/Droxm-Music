package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.data.Song

/** Lo que está abierto en una lista: el buscador y la selección para descargar. */
class CollectionState {
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    var selecting by mutableStateOf(false)
    var selected by mutableStateOf(emptySet<Long>())

    fun toggleSearch() {
        searching = !searching
        query = ""
    }

    fun toggle(id: Long) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun stopSelecting() {
        selecting = false
        selected = emptySet()
    }

    fun matches(title: String, artist: String): Boolean {
        val needle = query.trim()
        return needle.isEmpty() || title.contains(needle, true) || artist.contains(needle, true)
    }
}

@Composable
fun rememberCollectionState(key: Any?): CollectionState = remember(key) { CollectionState() }

/** Solo lo que viene de YouTube Music se puede descargar: lo local ya está en el teléfono. */
private val Song.downloadable: Boolean get() = uri.scheme == "droxm-stream"

private fun Song.artists(): List<String> = artist.split(", ").filter { it.isNotBlank() }

private val Song.albumName: String? get() = album.takeIf { it.isNotBlank() && it != "Online" }

/**
 * Barra de una playlist o álbum: agregar, aleatorio, reproducir (al centro), buscar y más.
 * [ownPlaylist] indica que la lista ya es del usuario: ahí el "+" sirve para traer música.
 */
@Composable
fun CollectionBar(
    songs: List<Song>,
    title: String,
    ownPlaylist: Boolean,
    state: CollectionState,
    actions: SongActions,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundAction(Icons.Rounded.Add, tr("Agregar")) { adding = true }
        RoundAction(Icons.Rounded.Shuffle, tr("Aleatorio"), onClick = onShuffle)
        RoundAction(Icons.Rounded.PlayArrow, tr("Reproducir"), filled = true, onClick = onPlay)
        RoundAction(
            if (state.searching) Icons.Rounded.SearchOff else Icons.Rounded.Search,
            tr("Buscar en la lista"),
        ) { state.toggleSearch() }
        RoundAction(Icons.Rounded.MoreHoriz, tr("Más opciones")) { more = true }
    }
    if (state.searching) {
        OutlinedTextField(
            state.query, { state.query = it },
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp),
            placeholder = { Text(tr("Buscar en esta lista")) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton({ state.query = "" }) { Icon(Icons.Rounded.Close, tr("Borrar")) }
                }
            },
            singleLine = true,
        )
    }

    if (adding) AddDialog(songs, title, ownPlaylist, actions) { adding = false }
    if (more) MoreDialog(songs, title.takeUnless { ownPlaylist }, state, actions) { more = false }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (filled) Color.White else Color(0x24FFFFFF))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(24.dp), tint = if (filled) Color.Black else Color.White)
    }
}

@Composable
private fun DialogTitle(text: String, onBack: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack == null) 22.dp else 8.dp, end = 20.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.Rounded.ChevronLeft, tr("Volver")) }
        }
        Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AddDialog(
    songs: List<Song>,
    title: String,
    ownPlaylist: Boolean,
    actions: SongActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    fun done(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        onDismiss()
    }
    GlassDialog(onDismiss) {
        DialogTitle(tr("Agregar"))
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
            if (ownPlaylist) {
                GlassRow(Icons.Rounded.Search, tr("Buscar playlists y álbumes")) {
                    onDismiss()
                    actions.findMore()
                }
                Text(
                    tr("Abrí la playlist o el álbum que quieras y tocá + para sumarlo acá."),
                    Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                    fontSize = 13.sp, color = Color(0x99FFFFFF),
                )
            } else {
                GlassRow(Icons.Rounded.LibraryAdd, tr("Guardar en mis playlists")) {
                    actions.savePlaylist(title, songs)
                    done(tr("Guardada en Biblioteca > Local"))
                }
                actions.playlists.forEach { playlist ->
                    GlassRow(Icons.AutoMirrored.Rounded.QueueMusic, tr("Sumar a %s", playlist.name)) {
                        actions.addAllToPlaylist(playlist, songs)
                        done(tr("Agregadas a %s", playlist.name))
                    }
                }
            }
        }
    }
}

/** Cuántas se van a bajar de verdad: las que ya están en el teléfono no cuentan. */
private fun downloadMessage(list: List<Song>): String {
    val fresh = list.count { !com.droxm.musica.data.Downloads.isSaved(it.uri.lastPathSegment.orEmpty()) }
    return when (fresh) {
        0 -> tr("Ya estaban descargadas")
        1 -> tr("Descargando 1 canción")
        else -> tr("Descargando %s canciones", fresh)
    }
}

private enum class MorePage { MAIN, DOWNLOAD, ARTIST, ALBUM }

@Composable
private fun MoreDialog(
    songs: List<Song>,
    collection: String?,
    state: CollectionState,
    actions: SongActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var page by remember { mutableStateOf(MorePage.MAIN) }
    val online = songs.filter { it.downloadable }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun download(list: List<Song>) {
        val message = downloadMessage(list)
        actions.downloadAll(list, collection, songs)
        toast(message)
        onDismiss()
    }

    GlassDialog(onDismiss) {
        BackHandler(enabled = page != MorePage.MAIN) {
            page = if (page == MorePage.DOWNLOAD) MorePage.MAIN else MorePage.DOWNLOAD
        }
        when (page) {
            MorePage.MAIN -> DialogTitle(tr("Opciones"))
            MorePage.DOWNLOAD -> DialogTitle(tr("Descargar")) { page = MorePage.MAIN }
            MorePage.ARTIST -> DialogTitle(tr("De un artista")) { page = MorePage.DOWNLOAD }
            MorePage.ALBUM -> DialogTitle(tr("De un álbum")) { page = MorePage.DOWNLOAD }
        }
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
            when (page) {
                MorePage.MAIN -> {
                    GlassRow(Icons.AutoMirrored.Rounded.PlaylistPlay, tr("Reproducir después")) {
                        actions.playNextAll(songs)
                        toast(tr("Suenan a continuación"))
                        onDismiss()
                    }
                    GlassRow(Icons.AutoMirrored.Rounded.QueueMusic, tr("Agregar a la cola")) {
                        actions.addAllToQueue(songs)
                        toast(tr("Agregadas a la cola"))
                        onDismiss()
                    }
                    if (online.isNotEmpty()) {
                        GlassRow(Icons.Rounded.Download, tr("Descargar")) { page = MorePage.DOWNLOAD }
                    }
                }
                MorePage.DOWNLOAD -> {
                    GlassRow(Icons.Rounded.Download, tr("Todas las canciones (%s)", online.size)) { download(online) }
                    GlassRow(Icons.Rounded.Person, tr("De un artista")) { page = MorePage.ARTIST }
                    GlassRow(Icons.Rounded.Album, tr("De un álbum")) { page = MorePage.ALBUM }
                    GlassRow(Icons.Rounded.Checklist, tr("Elegir canciones")) {
                        state.selected = emptySet()
                        state.selecting = true
                        onDismiss()
                    }
                }
                MorePage.ARTIST -> {
                    val names = remember(online) {
                        online.flatMap { it.artists() }.groupingBy { it }.eachCount()
                            .entries.sortedByDescending { it.value }
                    }
                    names.forEach { (name, count) ->
                        GlassRow(Icons.Rounded.Person, "$name ($count)") {
                            download(online.filter { name in it.artists() })
                        }
                    }
                }
                MorePage.ALBUM -> {
                    val albums = remember(online) {
                        online.mapNotNull { it.albumName }.groupingBy { it }.eachCount()
                            .entries.sortedByDescending { it.value }
                    }
                    if (albums.isEmpty()) {
                        Text(tr("Estas canciones no traen el dato del álbum."), Modifier.padding(22.dp))
                    }
                    albums.forEach { (name, count) ->
                        GlassRow(Icons.Rounded.Album, "$name ($count)") {
                            download(online.filter { it.albumName == name })
                        }
                    }
                }
            }
        }
    }
}

/** Fila con casilla, para elegir qué descargar. */
@Composable
fun SelectableRow(song: Song, subtitle: String, state: CollectionState) {
    val enabled = song.downloadable
    TrackRow(
        song.artwork, song.title, subtitle, onClick = { if (enabled) state.toggle(song.id) },
        downloaded = isDownloaded(song.uri.takeIf { enabled }?.lastPathSegment),
    ) {
        Checkbox(
            checked = song.id in state.selected,
            onCheckedChange = { state.toggle(song.id) },
            enabled = enabled,
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}

/** Barra fija de abajo mientras se eligen canciones. */
@Composable
fun SelectionBar(
    songs: List<Song>,
    collection: String?,
    state: CollectionState,
    actions: SongActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    BackHandler { state.stopSelecting() }
    val online = songs.filter { it.downloadable }.distinctBy { it.id }
    val chosen = online.filter { it.id in state.selected }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clip(CircleShape)
            .background(Color(0xFF17171B))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton({ state.stopSelecting() }) { Icon(Icons.Rounded.Close, tr("Cancelar")) }
        TextButton({
            state.selected = if (chosen.size == online.size) emptySet() else online.map { it.id }.toSet()
        }) { Text(if (chosen.size == online.size) tr("Ninguna") else tr("Todas")) }
        Spacer(Modifier.weight(1f))
        Button(
            {
                val message = downloadMessage(chosen)
                actions.downloadAll(chosen, collection, songs)
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                state.stopSelecting()
            },
            enabled = chosen.isNotEmpty(),
        ) { Text(tr("Descargar (%s)", chosen.size)) }
    }
}
