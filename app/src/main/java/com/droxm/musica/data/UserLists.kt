package com.droxm.musica.data

import com.droxm.musica.i18n.tr
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

data class Playlist(val id: String, val name: String, val songs: List<Song>)

/**
 * Favoritos y playlists propias. Viven en el proceso (los lee tanto la pantalla como la
 * notificación), así que un cambio en un lado se ve enseguida en el otro.
 */
object UserLists {
    private var ready = false
    private lateinit var favoriteStore: Favorites
    private lateinit var dir: File
    private val disk = Executors.newSingleThreadExecutor()

    private val _favorites = MutableStateFlow<Set<Long>>(emptySet())
    val favorites: StateFlow<Set<Long>> = _favorites.asStateFlow()

    /** Copia de los temas online favoritos: no están en el teléfono, así que hay que guardarlos. */
    private val _saved = MutableStateFlow<List<Song>>(emptyList())
    val saved: StateFlow<List<Song>> = _saved.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private lateinit var app: Context
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /** Temas cuyo corazón se tocó desde que se abrió la app: una lista vieja de YouTube no los pisa. */
    private val touched = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    /** Avisa que cambió la lista de "me gusta" de la cuenta. */
    @Volatile
    var onLikedChanged: (() -> Unit)? = null

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        app = context.applicationContext
        favoriteStore = Favorites(app)
        dir = context.applicationContext.filesDir
        _favorites.value = favoriteStore.load()
        _saved.value = readSongs(File(dir, "saved.json"))
        _playlists.value = runCatching {
            val array = JSONArray(File(dir, "playlists.json").takeIf { it.exists() }?.readText() ?: "[]")
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Playlist(o.getString("id"), o.getString("name"), songsOf(o.getJSONArray("songs")))
            }
        }.getOrDefault(emptyList())
        ready = true
    }

    fun toggleFavorite(song: Song) {
        val on = song.id !in _favorites.value
        touched.add(song.id)
        setFavorite(song, on)
        rate(song, on)
    }

    /** En los temas online el corazón es el "me gusta" de la cuenta. */
    private fun rate(song: Song, on: Boolean) {
        val videoId = song.uri.takeIf { it.scheme == "droxm-stream" }?.lastPathSegment ?: return
        val session = StreamResolver.session ?: return
        disk.execute {
            try {
                Catalog.rate(videoId, on, session)
                Catalog.forget("VLLM", session)
                main.post { onLikedChanged?.invoke() }
            } catch (e: Exception) {
                PlayLog.w("favoritos", "no pude guardar el me gusta: ${e.message}")
                main.post {
                    setFavorite(song, !on)
                    android.widget.Toast.makeText(app, tr("No se pudo guardar en tu cuenta"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /**
     * Marca con corazón lo que ya tiene "me gusta" en la cuenta. Con la lista [complete], también
     * saca lo que se quitó desde otro lado (solo lo que había llegado de la cuenta).
     */
    @Synchronized
    fun syncLiked(songs: List<Song>, complete: Boolean) {
        if (songs.isEmpty()) return
        val prefs = app.getSharedPreferences("liked", Context.MODE_PRIVATE)
        val before = prefs.getStringSet("ids", null).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        val now = songs.map { it.id }.toSet()
        val gone = if (complete) before - now - touched else emptySet()
        val added = songs.filter { it.id !in _favorites.value && it.id !in touched }
        prefs.edit().putStringSet("ids", (if (complete) now else before + now).map { it.toString() }.toSet()).apply()
        if (gone.isEmpty() && added.isEmpty()) return
        _favorites.value = _favorites.value - gone + added.map { it.id }
        favoriteStore.save(_favorites.value)
        _saved.value = (added + _saved.value).filter { it.id !in gone }.distinctBy { it.id }
        writeAsync("saved.json", songsJson(_saved.value).toString())
    }

    @Synchronized
    private fun setFavorite(song: Song, on: Boolean) {
        _favorites.value = if (on) _favorites.value + song.id else _favorites.value - song.id
        favoriteStore.save(_favorites.value)
        if (song.id < 0) {
            _saved.value = if (on) listOf(song) + _saved.value.filter { it.id != song.id }
            else _saved.value.filter { it.id != song.id }
            writeAsync("saved.json", songsJson(_saved.value).toString())
        }
    }

    fun createPlaylist(name: String, first: Song? = null): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name.trim().ifBlank { tr("Mi playlist") }, listOfNotNull(first))
        _playlists.value = _playlists.value + playlist
        persistPlaylists()
        return playlist
    }

    fun createPlaylist(name: String, songs: List<Song>): Playlist {
        val playlist = Playlist(
            UUID.randomUUID().toString(), name.trim().ifBlank { tr("Mi playlist") },
            songs.distinctBy { it.id },
        )
        _playlists.value = _playlists.value + playlist
        persistPlaylists()
        return playlist
    }

    fun addToPlaylist(id: String, song: Song) {
        _playlists.value = _playlists.value.map {
            if (it.id != id || it.songs.any { s -> s.id == song.id }) it else it.copy(songs = it.songs + song)
        }
        persistPlaylists()
    }

    fun addAllToPlaylist(id: String, songs: List<Song>) {
        _playlists.value = _playlists.value.map {
            if (it.id != id) it else it.copy(songs = (it.songs + songs).distinctBy { s -> s.id })
        }
        persistPlaylists()
    }

    fun removeFromPlaylist(id: String, songId: Long) {
        _playlists.value = _playlists.value.map {
            if (it.id != id) it else it.copy(songs = it.songs.filter { s -> s.id != songId })
        }
        persistPlaylists()
    }

    fun renamePlaylist(id: String, name: String) {
        if (name.isBlank()) return
        _playlists.value = _playlists.value.map { if (it.id == id) it.copy(name = name.trim()) else it }
        persistPlaylists()
    }

    fun moveInPlaylist(id: String, from: Int, to: Int) {
        _playlists.value = _playlists.value.map {
            if (it.id != id || from !in it.songs.indices) it
            else it.copy(songs = it.songs.toMutableList().apply { add(to.coerceIn(0, it.songs.lastIndex), removeAt(from)) })
        }
        persistPlaylists()
    }

    fun deletePlaylist(id: String) {
        _playlists.value = _playlists.value.filter { it.id != id }
        persistPlaylists()
    }

    private fun persistPlaylists() {
        val array = JSONArray()
        _playlists.value.forEach {
            array.put(
                JSONObject().put("id", it.id).put("name", it.name).put("songs", songsJson(it.songs))
            )
        }
        writeAsync("playlists.json", array.toString())
    }

    private fun writeAsync(name: String, text: String) {
        disk.execute { runCatching { File(dir, name).writeText(text) } }
    }

    private fun readSongs(file: File): List<Song> = runCatching {
        songsOf(JSONArray(file.takeIf { it.exists() }?.readText() ?: "[]"))
    }.getOrDefault(emptyList())
}

fun songsJson(songs: List<Song>): JSONArray = JSONArray().also { array -> songs.forEach { array.put(it.toJson()) } }

fun songsOf(array: JSONArray): List<Song> =
    List(array.length()) { songFromJson(array.getJSONObject(it)) }

fun Song.toJson(): JSONObject = JSONObject()
    .put("id", id).put("title", title).put("artist", artist).put("album", album)
    .put("duration", durationMs).put("uri", uri.toString()).put("art", artwork.toString())
    .put("added", addedAt)

fun songFromJson(o: JSONObject) = Song(
    id = o.getLong("id"),
    title = o.optString("title"),
    artist = o.optString("artist"),
    album = o.optString("album"),
    durationMs = o.optLong("duration"),
    uri = Uri.parse(o.optString("uri")),
    artwork = o.optString("art").takeIf { it.isNotBlank() }?.let(Uri::parse) ?: Uri.EMPTY,
    addedAt = o.optLong("added"),
)

/** El tema como lo espera el reproductor. */
fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artwork)
            .build()
    )
    .build()

/** El tema que está en un [MediaItem] de la cola, con todo lo necesario para volver a armarlo. */
fun MediaItem.toSong(): Song? {
    val id = mediaId.toLongOrNull() ?: return null
    val uri = requestMetadata.mediaUri ?: localConfiguration?.uri ?: return null
    return Song(
        id = id,
        title = mediaMetadata.title?.toString().orEmpty(),
        artist = mediaMetadata.artist?.toString().orEmpty(),
        album = mediaMetadata.albumTitle?.toString().orEmpty(),
        durationMs = 0,
        uri = uri,
        artwork = mediaMetadata.artworkUri ?: Uri.EMPTY,
        addedAt = 0,
    )
}

/** Lo último que sonaba, para que la barra de abajo siga ahí al volver a abrir la app. */
class PlayerMemory(context: Context) {
    private val prefs = context.getSharedPreferences("last_queue", Context.MODE_PRIVATE)

    fun save(songs: List<Song>, index: Int, positionMs: Long) {
        prefs.edit()
            .putString("songs", songsJson(songs).toString())
            .putInt("index", index)
            .putLong("position", positionMs)
            .apply()
    }

    class Saved(val songs: List<Song>, val index: Int, val positionMs: Long)

    fun load(): Saved? = runCatching {
        val songs = songsOf(JSONArray(prefs.getString("songs", null) ?: return null))
        if (songs.isEmpty()) null
        else Saved(songs, prefs.getInt("index", 0).coerceIn(0, songs.lastIndex), prefs.getLong("position", 0))
    }.getOrNull()
}
