// Filtros de búsqueda y secciones tomados de BitChord (https://github.com/kushagrasinghx/BitChord), GPL-3.0.
package com.droxm.musica.data

import com.droxm.musica.auth.Session
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class ItemKind { SONG, ALBUM, PLAYLIST, ARTIST, OTHER }

/** Cualquier cosa del catálogo que se pueda mostrar en una fila o una tarjeta. */
data class CatalogItem(
    val kind: ItemKind,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    /** Solo en canciones y videos. */
    val videoId: String? = null,
    /** Solo en lo que abre una página. */
    val browseId: String? = null,
    val params: String? = null,
    val album: String? = null,
) {
    val key: String get() = videoId ?: "$browseId|$params|$title"

    fun toOnlineSong(): OnlineSong? =
        videoId?.let { OnlineSong(it, title, subtitle, artworkUrl, album) }
}

data class Shelf(
    val title: String,
    val items: List<CatalogItem>,
    /** Se dibuja como filas en vez de tarjetas. */
    val asList: Boolean = false,
    val caption: String = "",
    /** Página con la lista completa, si la hay. */
    val moreId: String? = null,
    val moreParams: String? = null,
)

data class Feed(val shelves: List<Shelf>, val continuation: String? = null)

data class Mood(val title: String, val browseId: String, val params: String?, val color: Long)

data class MoodSection(val title: String, val moods: List<Mood>)

data class ExplorePage(val shelves: List<Shelf>, val moods: List<MoodSection>)

/** Una página de artista, álbum, playlist o categoría. */
data class CatalogPage(
    val title: String,
    val subtitle: String,
    val detail: String,
    val artworkUrl: String?,
    val isArtist: Boolean,
    val description: String,
    /** Los temas de un álbum o playlist; en artistas van como un estante más. */
    val tracks: List<CatalogItem>,
    val shelves: List<Shelf>,
    /** Para pedir el resto de una playlist larga. */
    val continuation: String? = null,
)

enum class SearchFilter(val label: String, val params: String?) {
    ALL("Todo", null),
    SONGS("Canciones", "EgWKAQIIAWoKEAkQChAFEAMQBA=="),
    ALBUMS("Álbumes", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
    ARTISTS("Artistas", "EgWKAQIgAWoKEAkQChAFEAMQBA=="),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAkQChAFEAMQBA=="),
    VIDEOS("Videos", "EgWKAQIQAWoKEAkQChAFEAMQBA=="),
}

/** Lectura del catálogo de YouTube Music. Solo trae datos para mostrar en pantalla. */
object Catalog {
    private suspend fun call(
        path: String,
        session: Session?,
        fill: JSONObject.() -> Unit,
    ): JSONObject = withContext(Dispatchers.IO) {
        YouTubeMusic.request(path, session, fill)
    }

    private var dir: java.io.File? = null

    /** Carpeta donde se guardan las últimas respuestas, para abrir al instante. */
    fun init(cacheDir: java.io.File) {
        dir = java.io.File(cacheDir, "catalog").apply { mkdirs() }
    }

    private fun cacheFile(id: String, params: String?, session: Session?): java.io.File? {
        val owner = (session?.dataSyncId ?: session?.name ?: "anon").hashCode().toString(16)
        return dir?.let { java.io.File(it, "${owner}_${(id + params.orEmpty()).hashCode().toString(16)}.json") }
    }

    private suspend fun readCache(id: String, params: String?, session: Session?, maxAgeMs: Long): JSONObject? =
        withContext(Dispatchers.IO) {
            val file = cacheFile(id, params, session) ?: return@withContext null
            if (!file.exists() || (maxAgeMs > 0 && System.currentTimeMillis() - file.lastModified() > maxAgeMs)) {
                return@withContext null
            }
            try { JSONObject(file.readText()) } catch (e: Exception) { null }
        }

    /** Con [maxAgeMs] > 0 se usa lo guardado si es más nuevo que eso; con 0 siempre se pide de nuevo. */
    private suspend fun browse(
        id: String,
        params: String?,
        session: Session?,
        maxAgeMs: Long = 0,
    ): JSONObject {
        if (maxAgeMs > 0) readCache(id, params, session, maxAgeMs)?.let { return it }
        val response = call("browse", session) {
            put("browseId", id)
            if (params != null) put("params", params)
        }
        withContext(Dispatchers.IO) {
            try { cacheFile(id, params, session)?.writeText(response.toString()) } catch (e: Exception) { }
        }
        return response
    }

    /** Lo último guardado del inicio, aunque sea viejo; null si no hay. */
    suspend fun cachedHome(session: Session?): Feed? =
        readCache("FEmusic_home", null, session, 0)?.let {
            CatalogParser.feed(it).let { feed -> feed.copy(shelves = feed.shelves.withoutVideos()) }
        }

    suspend fun cachedExplore(session: Session?): ExplorePage? {
        val main = readCache("FEmusic_explore", null, session, 0) ?: return null
        val moods = readCache("FEmusic_moods_and_genres", null, session, 0)
            ?.let { runCatching { CatalogParser.moods(it) }.getOrNull() }.orEmpty()
        return ExplorePage(CatalogParser.feed(main).shelves.withoutVideos(), moods)
    }

    /**
     * Los estantes de videos traen miniaturas que sube cualquiera y que no se pueden
     * revisar una por una; esos estantes no se muestran en el inicio ni en explorar.
     */
    private val VIDEO_SHELF = Regex("v[iíé]deo|वीडियो|動画|ビデオ|视频", RegexOption.IGNORE_CASE)

    private fun List<Shelf>.withoutVideos() =
        if (!Prefs.hideVideos.value) this else filterNot { VIDEO_SHELF.containsMatchIn(it.title) }

    /** Borra las respuestas guardadas del catálogo. */
    fun clearCache() {
        dir?.listFiles()?.forEach { it.delete() }
    }

    fun forget(id: String, session: Session?) {
        cacheFile(id, null, session)?.delete()
    }

    fun cacheBytes(): Long = dir?.listFiles()?.sumOf { it.length() } ?: 0L

    suspend fun home(session: Session?): Feed =
        CatalogParser.feed(browse("FEmusic_home", null, session)).let { it.copy(shelves = it.shelves.withoutVideos()) }

    suspend fun more(token: String, session: Session?): Feed {
        val encoded = URLEncoder.encode(token, "UTF-8")
        return CatalogParser.feed(
            call("browse?ctoken=$encoded&continuation=$encoded&type=next", session) {
                put("continuation", token)
            }
        ).let { it.copy(shelves = it.shelves.withoutVideos()) }
    }

    suspend fun explore(session: Session?): ExplorePage {
        val main = CatalogParser.feed(browse("FEmusic_explore", null, session)).shelves.withoutVideos()
        // Si falla la grilla de categorías, el resto de la página igual sirve.
        val moods = runCatching {
            CatalogParser.moods(browse("FEmusic_moods_and_genres", null, session))
        }.getOrDefault(emptyList())
        return ExplorePage(main, moods)
    }

    suspend fun shelves(browseId: String, session: Session?): List<Shelf> =
        CatalogParser.feed(browse(browseId, null, session, maxAgeMs = 5 * 60_000)).shelves

    suspend fun page(browseId: String, params: String?, session: Session?): CatalogPage =
        // En la biblioteca los artistas llevan el prefijo "MPLA"; la página real es la del canal.
        browseId.removePrefix("MPLA").let { id -> CatalogParser.page(browse(id, params, session, maxAgeMs = 15 * 60_000), id) }

    /** La tanda siguiente de canciones de una playlist. */
    suspend fun moreTracks(token: String, session: Session?): Pair<List<CatalogItem>, String?> {
        val encoded = URLEncoder.encode(token, "UTF-8")
        return CatalogParser.moreTracks(
            call("browse?ctoken=$encoded&continuation=$encoded&type=next", session) {
                put("continuation", token)
            }
        )
    }

    suspend fun search(query: String, filter: SearchFilter, session: Session?): List<Shelf> {
        val response = call("search", session) {
            put("query", query)
            if (filter.params != null) put("params", filter.params)
        }
        return CatalogParser.search(response, filter)
    }

    /** Un tema suelto a partir de su id, para los links que llegan de afuera. */
    suspend fun song(videoId: String, session: Session?): CatalogItem? =
        CatalogParser.watchSong(call("next", session) { put("videoId", videoId) }, videoId)

    /** Pone o saca el "me gusta" de la cuenta. Falla con excepción si YouTube no lo acepta. */
    fun rate(videoId: String, liked: Boolean, session: Session) {
        YouTubeMusic.request(if (liked) "like/like" else "like/removelike", session) {
            put("target", JSONObject().put("videoId", videoId))
        }
    }

    suspend fun suggestions(input: String, session: Session?): List<String> =
        CatalogParser.suggestions(
            call("music/get_search_suggestions", session) { put("input", input) }
        )
}
