package com.droxm.musica.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONObject

/**
 * Los datos (título, artista, carátula) de los temas online que ya pasaron por el reproductor.
 * La caché de audio solo guarda bytes por videoId; con esto la sección Offline puede mostrarlos
 * como cualquier otro tema, aunque no haya conexión.
 */
object OfflineIndex {
    class Entry(
        val title: String,
        val artist: String,
        val album: String,
        val artwork: String,
        val durationMs: Long,
        val lastPlayed: Long,
    )

    data class State(val songs: List<Song> = emptyList(), val bytes: Long = 0L)

    private val entries = LinkedHashMap<String, Entry>()
    private var file: File? = null
    private val writer = Executors.newSingleThreadExecutor()

    fun init(context: Context) {
        synchronized(entries) {
            if (file != null) return
            val f = File(context.applicationContext.filesDir, "offline_index.json")
            file = f
            runCatching {
                if (f.exists()) {
                    val root = JSONObject(f.readText())
                    root.keys().forEach { id ->
                        val o = root.getJSONObject(id)
                        entries[id] = Entry(
                            o.optString("t"), o.optString("a"), o.optString("al"),
                            o.optString("img"), o.optLong("d"), o.optLong("at"),
                        )
                    }
                }
            }
        }
    }

    /** Id negativo y estable: distingue los temas online de los locales de MediaStore. */
    fun songId(videoId: String): Long {
        val hash = videoId.hashCode().toLong()
        return if (hash < 0) hash else -hash - 1
    }

    fun remember(videoId: String, title: String, artist: String, album: String, artwork: String) {
        if (title.isBlank()) return
        synchronized(entries) {
            val old = entries[videoId]
            entries[videoId] = Entry(title, artist, album, artwork, old?.durationMs ?: 0L, System.currentTimeMillis())
            save()
        }
    }

    fun setDuration(videoId: String, durationMs: Long) {
        if (durationMs <= 0) return
        synchronized(entries) {
            val old = entries[videoId] ?: return
            if (old.durationMs == durationMs) return
            entries[videoId] = Entry(old.title, old.artist, old.album, old.artwork, durationMs, old.lastPlayed)
            save()
        }
    }

    /** Se llama con [entries] tomado. Escribe en otro hilo, en orden. */
    private fun save() {
        val target = file ?: return
        val root = JSONObject()
        entries.forEach { (id, e) ->
            root.put(
                id,
                JSONObject().put("t", e.title).put("a", e.artist).put("al", e.album)
                    .put("img", e.artwork).put("d", e.durationMs).put("at", e.lastPlayed),
            )
        }
        val text = root.toString()
        writer.execute { runCatching { target.writeText(text) } }
    }

    /** Los temas que están enteros en la caché, el último escuchado primero. */
    fun load(context: Context): State {
        init(context)
        val cache = AudioCache.get(context)
        val known = synchronized(entries) { entries.toMap() }
        var bytes = 0L
        val found = runCatching { cache.keys.toList() }.getOrDefault(emptyList()).mapNotNull { key ->
            val entry = known[key] ?: return@mapNotNull null
            val length = AudioCache.completeLength(cache, key)
            if (length <= 0) return@mapNotNull null
            bytes += length
            entry to Song(
                id = songId(key),
                title = entry.title,
                artist = entry.artist.ifBlank { "YouTube Music" },
                album = entry.album.ifBlank { "Online" },
                durationMs = entry.durationMs,
                uri = Uri.parse("droxm-stream:///$key"),
                artwork = entry.artwork.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: Uri.EMPTY,
                addedAt = 0,
            )
        }
        return State(found.sortedByDescending { it.first.lastPlayed }.map { it.second }, bytes)
    }

    /** Borra todo el audio guardado y su índice. */
    fun clear(context: Context) {
        init(context)
        val cache = AudioCache.get(context)
        runCatching { cache.keys.toList() }.getOrDefault(emptyList()).forEach { key ->
            runCatching { cache.removeResource(key) }
        }
        synchronized(entries) {
            entries.clear()
            save()
        }
    }
}
