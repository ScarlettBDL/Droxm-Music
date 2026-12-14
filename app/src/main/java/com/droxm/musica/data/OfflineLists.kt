package com.droxm.musica.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lo que hace falta para mostrar las descargas sin internet: los datos de cada tema pedido y
 * las playlists o álbumes desde los que se descargó. Qué está realmente bajado lo dice
 * [Downloads]; acá solo se guarda cómo mostrarlo.
 */
object OfflineLists {
    data class State(
        val songs: Map<String, Song> = emptyMap(),
        val collections: List<Playlist> = emptyList(),
    )

    private var file: File? = null
    private val disk = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "offline_lists.json")
        file = f
        runCatching {
            if (!f.exists()) return
            val root = JSONObject(f.readText())
            val songs = songsOf(root.getJSONArray("songs")).associateBy { it.uri.lastPathSegment.orEmpty() }
            val array = root.getJSONArray("collections")
            val collections = List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Playlist(o.getString("id"), o.getString("name"), songsOf(o.getJSONArray("songs")))
            }
            _state.value = State(songs, collections)
        }
    }

    /**
     * Anota los temas que se mandaron a descargar. Con [collection], además recuerda la playlist
     * o el álbum entero ([all]); si ya estaba, se le suman los temas nuevos.
     */
    @Synchronized
    fun remember(context: Context, chosen: List<Song>, collection: String?, all: List<Song>) {
        init(context)
        val current = _state.value
        val songs = current.songs.toMutableMap()
        chosen.filter { it.uri.scheme == "droxm-stream" }.forEach { song ->
            val id = song.uri.lastPathSegment ?: return@forEach
            // La carátula ya guardada en el teléfono vale más que la de internet.
            val art = songs[id]?.artwork?.takeIf { it.scheme == "file" }
            songs[id] = if (art == null) song else song.copy(artwork = art)
        }
        var collections = current.collections
        if (collection != null && collection.isNotBlank()) {
            val old = collections.firstOrNull { it.name == collection }
            val merged = (all + old?.songs.orEmpty()).distinctBy { it.id }
            val entry = Playlist(old?.id ?: java.util.UUID.randomUUID().toString(), collection, merged)
            collections = if (old == null) collections + entry else collections.map { if (it.id == old.id) entry else it }
        }
        publish(State(songs, collections))
    }

    @Synchronized
    fun setArtwork(context: Context, videoId: String, artwork: String) {
        init(context)
        val current = _state.value
        val song = current.songs[videoId] ?: return
        publish(current.copy(songs = current.songs + (videoId to song.copy(artwork = Uri.parse(artwork)))))
    }

    /** Quita la lista de Offline; los archivos descargados quedan. */
    @Synchronized
    fun removeCollection(id: String) {
        publish(_state.value.copy(collections = _state.value.collections.filter { it.id != id }))
    }

    private fun publish(next: State) {
        _state.value = next
        val target = file ?: return
        val collections = JSONArray()
        next.collections.forEach {
            collections.put(JSONObject().put("id", it.id).put("name", it.name).put("songs", songsJson(it.songs)))
        }
        val text = JSONObject()
            .put("songs", songsJson(next.songs.values.toList()))
            .put("collections", collections)
            .toString()
        disk.execute { runCatching { target.writeText(text) } }
    }
}
