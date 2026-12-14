package com.droxm.musica.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import com.droxm.musica.data.OfflineIndex
import com.droxm.musica.data.Playlist
import com.droxm.musica.data.PlaylistEntry
import com.droxm.musica.data.PlaylistText
import com.droxm.musica.data.Song
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.songsJson
import com.droxm.musica.data.songsOf
import com.droxm.musica.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private enum class FileFormat(val extension: String) { JSON("json"), CSV("csv"), TXT("txt") }

private fun Song.entry(playlist: String) = PlaylistEntry(
    playlist, title, artist, album.takeIf { it != "Online" }.orEmpty(), durationMs / 1000,
    uri.takeIf { it.scheme == "droxm-stream" }?.lastPathSegment.orEmpty(),
)

private fun PlaylistEntry.song() = Song(
    id = OfflineIndex.songId(videoId),
    title = title,
    artist = artist.ifEmpty { "YouTube Music" },
    album = album.ifEmpty { "Online" },
    durationMs = seconds * 1000,
    uri = Uri.parse("droxm-stream:///$videoId"),
    artwork = Uri.parse("https://i.ytimg.com/vi/$videoId/hqdefault.jpg"),
    addedAt = 0,
)

/** JSON es la copia completa; CSV y TXT son para leerlos o llevarlos a otro lado. */
private fun write(format: FileFormat, playlists: List<Playlist>): String {
    if (format == FileFormat.JSON) {
        val array = JSONArray()
        playlists.forEach { array.put(JSONObject().put("name", it.name).put("songs", songsJson(it.songs))) }
        return JSONObject().put("droxm", 1).put("playlists", array).toString(2)
    }
    val entries = playlists.flatMap { list -> list.songs.map { it.entry(list.name) } }
    return if (format == FileFormat.CSV) PlaylistText.toCsv(entries) else PlaylistText.toTxt(entries)
}

/** Crea las playlists del archivo y devuelve el mensaje para mostrar. */
private fun read(text: String): String {
    var skipped = 0
    val found: List<Pair<String, List<Song>>> = if (text.trimStart().startsWith("{")) {
        val array = JSONObject(text).getJSONArray("playlists")
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            o.getString("name") to songsOf(o.getJSONArray("songs"))
        }
    } else {
        val parsed = PlaylistText.parse(text, tr("Mi playlist"))
        skipped = parsed.skipped
        parsed.entries.groupBy { it.playlist }.map { (name, entries) -> name to entries.map { it.song() } }
    }
    if (found.sumOf { it.second.size } == 0) return tr("No encontré canciones en ese archivo")
    found.forEach { (name, songs) -> UserLists.createPlaylist(name, songs) }
    val done = tr("Playlists importadas: %s · canciones: %s", found.size, found.sumOf { it.second.size })
    return if (skipped == 0) done else done + " · " + tr("sin enlace: %s", skipped)
}

private fun toast(context: Context, message: String) =
    Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()

/** Devuelve la función que abre el diálogo de exportar [playlists] a un archivo. */
@Composable
fun rememberPlaylistExport(playlists: List<Playlist>): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var format by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(FileFormat.JSON) }
    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(target, "wt")!!.use {
                        it.write(write(format, playlists).toByteArray())
                    }
                }.isSuccess
            }
            toast(context, if (ok) tr("Archivo guardado") else tr("No se pudo guardar el archivo"))
        }
    }
    if (asking) {
        fun pick(chosen: FileFormat) {
            asking = false
            format = chosen
            val name = playlists.singleOrNull()?.name ?: "Droxm playlists"
            save.launch(name.replace(Regex("""[\\/:*?"<>|]"""), " ") + "." + chosen.extension)
        }
        GlassDialog({ asking = false }) {
            Text(tr("Exportar"), Modifier.padding(22.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            GlassRow(Icons.Rounded.Backup, tr("JSON (copia completa)")) { pick(FileFormat.JSON) }
            GlassRow(Icons.Rounded.TableChart, tr("CSV (planilla)")) { pick(FileFormat.CSV) }
            GlassRow(Icons.Rounded.Description, tr("TXT (texto)")) { pick(FileFormat.TXT) }
        }
    }
    return { asking = true }
}

/** Botón para traer playlists desde un archivo JSON, CSV o TXT. */
@Composable
fun ImportPlaylistsButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(source)!!.bufferedReader().use { it.readText() }
                }.getOrNull()
            }
            val message = text?.let { runCatching { read(it) }.getOrNull() } ?: tr("No se pudo leer el archivo")
            toast(context, message)
        }
    }
    IconButton({ open.launch(arrayOf("*/*")) }) { Icon(Icons.Rounded.FileDownload, tr("Importar")) }
}
