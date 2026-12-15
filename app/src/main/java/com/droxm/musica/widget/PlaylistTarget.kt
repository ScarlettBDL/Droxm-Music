package com.droxm.musica.widget

import android.content.Context
import com.droxm.musica.auth.AuthStore
import com.droxm.musica.data.Catalog
import com.droxm.musica.data.LocalLibrary
import com.droxm.musica.data.OfflineLists
import com.droxm.musica.data.Prefs
import com.droxm.musica.data.Song
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.songsJson
import com.droxm.musica.data.songsOf
import com.droxm.musica.data.toSong
import com.droxm.musica.ui.Detail
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * La lista que muestra un widget. [id] es la clave de la página (online), el id de la playlist
 * (propia o descargada) o nada (favoritos).
 */
data class PlaylistTarget(val kind: Kind, val id: String, val title: String, val artwork: String) {
    enum class Kind { ONLINE, OWN, DOWNLOADED, FAVORITES }

    /** La pantalla que abre al tocar el widget. */
    val route: String
        get() = when (kind) {
            Kind.ONLINE -> Detail.page(id)
            Kind.OWN -> Detail.playlist(id)
            Kind.DOWNLOADED -> Detail.offline(id)
            Kind.FAVORITES -> Detail.FAVORITES
        }

    fun encode(): String =
        JSONObject().put("kind", kind.name).put("id", id).put("title", title).put("art", artwork).toString()

    companion object {
        fun decode(text: String): PlaylistTarget? {
            // La primera versión del widget guardaba solo el id de una playlist propia.
            if (!text.startsWith("{")) return PlaylistTarget(Kind.OWN, text, "", "")
            return runCatching {
                val o = JSONObject(text)
                PlaylistTarget(Kind.valueOf(o.getString("kind")), o.getString("id"), o.getString("title"), o.optString("art"))
            }.getOrNull()
        }
    }
}

/** Lo que hace falta antes de leer listas cuando la app no está abierta. */
fun prepareLists(context: Context) {
    Prefs.init(context.applicationContext)
    UserLists.init(context)
    OfflineLists.init(context)
    Catalog.init(context.applicationContext.cacheDir)
}

private fun cacheFile(context: Context, widget: Int) = File(context.filesDir, "widget_$widget.json")

fun cachedSongs(context: Context, widget: Int): List<Song> = runCatching {
    songsOf(JSONArray(cacheFile(context, widget).readText()))
}.getOrDefault(emptyList())

fun forgetSongs(context: Context, widget: Int) {
    cacheFile(context, widget).delete()
}

/** Los temas de [target]. De las online trae hasta [pages] tandas y las deja guardadas. */
suspend fun targetSongs(context: Context, widget: Int, target: PlaylistTarget, pages: Int = 30): List<Song> =
    withContext(Dispatchers.IO) {
        when (target.kind) {
            PlaylistTarget.Kind.OWN -> UserLists.playlists.value.firstOrNull { it.id == target.id }?.songs.orEmpty()
            PlaylistTarget.Kind.DOWNLOADED -> OfflineLists.state.value.let { state ->
                state.collections.firstOrNull { it.id == target.id }?.songs.orEmpty()
                    .map { state.songs[it.uri.lastPathSegment] ?: it }
            }
            PlaylistTarget.Kind.FAVORITES -> {
                // Sin permiso para leer la música quedan solo los favoritos online.
                val local = runCatching { LocalLibrary(context).load() }.getOrDefault(emptyList())
                val liked = UserLists.favorites.value
                (local + UserLists.saved.value).filter { it.id in liked }.distinctBy { it.id }
            }
            PlaylistTarget.Kind.ONLINE -> {
                val session = AuthStore(context).load()
                val songs = mutableListOf<Song>()
                runCatching {
                    val page = Catalog.page(
                        target.id.substringBefore('\n'), target.id.substringAfter('\n').ifEmpty { null }, session,
                    )
                    songs += page.tracks.mapNotNull { it.toOnlineSong()?.toSong() }
                    var token = page.continuation
                    var round = 1
                    while (token != null && round++ < pages) {
                        val (tracks, next) = Catalog.moreTracks(token, session)
                        if (tracks.isEmpty()) break
                        songs += tracks.mapNotNull { it.toOnlineSong()?.toSong() }
                        token = next
                    }
                }
                // Si la red falla a mitad, no se pisa una lista guardada más completa.
                val saved = cachedSongs(context, widget)
                if (songs.isEmpty() || (pages > 1 && songs.size < saved.size / 2)) saved
                else songs.also { if (pages > 1) cacheFile(context, widget).writeText(songsJson(it).toString()) }
            }
        }
    }
