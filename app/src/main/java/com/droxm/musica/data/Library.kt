package com.droxm.musica.data

import com.droxm.musica.i18n.tr
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val artwork: Uri,
    val addedAt: Long,
)

class LocalLibrary(private val context: Context) {
    suspend fun load(): List<Song> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        buildList {
            context.contentResolver.query(
                collection,
                columns,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    add(
                        Song(
                            id = id,
                            title = c.getString(1) ?: tr("Sin título"),
                            artist = c.getString(2)?.takeIf { it != MediaStore.UNKNOWN_STRING }
                                ?: tr("Artista desconocido"),
                            album = c.getString(3) ?: "",
                            durationMs = c.getLong(4),
                            uri = ContentUris.withAppendedId(collection, id),
                            artwork = ContentUris.withAppendedId(
                                Uri.parse("content://media/external/audio/albumart"),
                                c.getLong(5),
                            ),
                            addedAt = c.getLong(6),
                        )
                    )
                }
            }
        }
    }
}

class Favorites(context: Context) {
    private val prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun load(): Set<Long> =
        prefs.getStringSet("ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun save(ids: Set<Long>) {
        prefs.edit().putStringSet("ids", ids.map { it.toString() }.toSet()).apply()
    }
}

/** Últimos temas escuchados, del más nuevo al más viejo. */
class History(context: Context) {
    private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun load(): List<Long> =
        prefs.getString("ids", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    fun save(ids: List<Long>) {
        prefs.edit().putString("ids", ids.joinToString(",")).apply()
    }
}
