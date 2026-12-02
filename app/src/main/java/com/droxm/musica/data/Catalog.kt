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
) {
    val key: String get() = videoId ?: "$browseId|$params|$title"

    fun toOnlineSong(): OnlineSong? =
        videoId?.let { OnlineSong(it, title, subtitle, artworkUrl) }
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

    private suspend fun browse(id: String, params: String?, session: Session?): JSONObject =
        call("browse", session) {
            put("browseId", id)
            if (params != null) put("params", params)
        }

    /**
     * Los estantes de videos traen miniaturas que sube cualquiera y que no se pueden
     * revisar una por una; esos estantes no se muestran en el inicio ni en explorar.
     */
    private val VIDEO_SHELF = Regex("v[ií]deo", RegexOption.IGNORE_CASE)

    private fun List<Shelf>.withoutVideos() = filterNot { VIDEO_SHELF.containsMatchIn(it.title) }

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
        CatalogParser.feed(browse(browseId, null, session)).shelves

    suspend fun page(browseId: String, params: String?, session: Session?): CatalogPage =
        // En la biblioteca los artistas llevan el prefijo "MPLA"; la página real es la del canal.
        browseId.removePrefix("MPLA").let { id -> CatalogParser.page(browse(id, params, session), id) }

    suspend fun search(query: String, filter: SearchFilter, session: Session?): List<Shelf> {
        val response = call("search", session) {
            put("query", query)
            if (filter.params != null) put("params", filter.params)
        }
        return CatalogParser.search(response, filter)
    }

    suspend fun suggestions(input: String, session: Session?): List<String> =
        CatalogParser.suggestions(
            call("music/get_search_suggestions", session) { put("input", input) }
        )
}
