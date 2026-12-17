package com.droxm.musica.data

import com.droxm.musica.i18n.I18n
import com.droxm.musica.i18n.tr
import org.json.JSONArray
import org.json.JSONObject

/**
 * Traduce las respuestas de InnerTube a los modelos de [Catalog].
 * La envoltura cambia según la página y la cuenta, así que los bloques se buscan
 * a cualquier profundidad en lugar de seguir una ruta fija.
 */
object CatalogParser {
    private const val SEP = "•"
    private val DURATION = Regex("""\d+:\d+(?::\d+)?""")
    private val SHELVES = setOf(
        "musicCarouselShelfRenderer", "musicShelfRenderer",
        "musicPlaylistShelfRenderer", "gridRenderer", "musicCardShelfRenderer",
    )

    /** Los datos del tema [videoId] dentro de la respuesta de "next" (la cola de YouTube). */
    fun watchSong(response: JSONObject, videoId: String): CatalogItem? {
        val row = findAll(response, "playlistPanelVideoRenderer").firstOrNull { it.optString("videoId") == videoId }
            ?: return null
        val title = row.obj("title").text().ifBlank { return null }
        val artist = row.obj("shortBylineText").text()
        val length = row.obj("lengthText").text()
        val subtitle = listOf(artist, length).filter { it.isNotBlank() }.joinToString(" $SEP ")
        return CatalogItem(ItemKind.SONG, title, subtitle, artwork(row), videoId = videoId)
    }

    // ---- utilidades JSON ----------------------------------------------------

    private fun JSONObject?.obj(vararg path: String): JSONObject? =
        path.fold(this) { node, key -> node?.optJSONObject(key) }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONObject?.runs(): List<JSONObject> = this?.optJSONArray("runs").objects()

    private fun JSONObject?.text(): String = runs().joinToString("") { it.optString("text") }

    /** Todos los objetos guardados bajo [key], en orden de aparición. */
    private fun findAll(node: Any?, key: String, out: MutableList<JSONObject> = mutableListOf()): List<JSONObject> {
        when (node) {
            is JSONObject -> node.keys().forEach { name ->
                val child = node.opt(name)
                if (name == key && child is JSONObject) out.add(child) else findAll(child, key, out)
            }
            is JSONArray -> for (i in 0 until node.length()) findAll(node.opt(i), key, out)
        }
        return out
    }

    private fun first(node: Any?, key: String): JSONObject? = findAll(node, key).firstOrNull()

    /** La miniatura más grande, pedida a un tamaño que se vea nítido. */
    private fun artwork(node: Any?, size: Int = 480): String? {
        val list = (node as? JSONObject)?.let { findThumbnails(it) } ?: return null
        val url = list.optJSONObject(list.length() - 1)?.optString("url").orEmpty()
        if (url.isEmpty()) return null
        return url.replace(Regex("=w(\\d+)-h(\\d+)")) { match ->
            val w = match.groupValues[1].toInt().coerceAtLeast(1)
            val h = match.groupValues[2].toInt()
            "=w$size-h${size * h / w}"
        }
    }

    private fun findThumbnails(node: Any?): JSONArray? {
        when (node) {
            is JSONObject -> {
                node.optJSONArray("thumbnails")?.takeIf { it.length() > 0 }?.let { return it }
                node.keys().forEach { name -> findThumbnails(node.opt(name))?.let { return it } }
            }
            is JSONArray -> for (i in 0 until node.length()) findThumbnails(node.opt(i))?.let { return it }
        }
        return null
    }

    private fun pageType(endpoint: JSONObject?): String = endpoint
        .obj("browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig")
        ?.optString("pageType").orEmpty()

    /** Los podcasts usan otro formato de página que la app no muestra. */
    private fun isUnsupported(type: String) = "PODCAST" in type || "NON_MUSIC" in type

    private fun kindOf(type: String): ItemKind = when {
        "ALBUM" in type || "AUDIOBOOK" in type -> ItemKind.ALBUM
        "ARTIST" in type -> ItemKind.ARTIST
        "PLAYLIST" in type -> ItemKind.PLAYLIST
        else -> ItemKind.OTHER
    }

    /**
     * Para canciones arma "Artista • Duración", sin el prefijo "Canción" que trae la
     * búsqueda general. El álbum no se muestra (no entra en pantalla): va aparte, en [songAlbum].
     */
    private fun songSubtitle(runs: List<JSONObject>, fallbackArtist: String = ""): String {
        fun linked(type: String) = runs.filter {
            type in pageType(it.obj("navigationEndpoint", "browseEndpoint"))
        }.map { it.optString("text") }

        val groups = runs.joinToString("") { it.optString("text") }
            .split(SEP).map { it.trim() }.filter { it.isNotEmpty() }
        val duration = groups.lastOrNull { DURATION.matches(it) }
        val artist = linked("ARTIST").joinToString(", ").ifEmpty {
            val plain = groups.filterNot {
                DURATION.matches(it) || it in TYPE_WORDS || COUNT.containsMatchIn(it)
            }
            plain.firstOrNull() ?: fallbackArtist
        }
        return listOfNotNull(artist.ifEmpty { null }, duration).joinToString(" $SEP ")
    }

    private fun songAlbum(runs: List<JSONObject>): String? = runs
        .firstOrNull { "ALBUM" in pageType(it.obj("navigationEndpoint", "browseEndpoint")) }
        ?.optString("text")?.ifEmpty { null }

    // Palabras que YouTube antepone o agrega según el idioma pedido.
    private val VIDEO_WORDS = setOf("Video", "Vídeo", "Vidéo", "वीडियो", "動画", "视频")
    private val TYPE_WORDS = VIDEO_WORDS + setOf(
        "Canción", "Song", "Música", "Titre", "Chanson", "Brano", "Canzone", "गाना", "Lagu", "曲", "歌曲",
    )
    private val EPISODE_WORDS = setOf(
        "Episodio", "Episode", "Episódio", "Épisode", "Folge", "एपिसोड", "エピソード", "单集",
    )
    private val COUNT = Regex(
        """\d.*(\b(plays|views|reproducciones|vistas|visualizaciones|reproduções|visualizações|""" +
            """vues|écoutes|Aufrufe|Wiedergaben|visualizzazioni|riproduzioni|ditonton|diputar)|""" +
            """व्यू|बार देखा गया|बार चलाया गया|回視聴|回再生|次观看|次播放)$""",
        RegexOption.IGNORE_CASE,
    )

    // ---- filas y tarjetas ---------------------------------------------------

    private fun listItem(row: JSONObject, art: String? = null, artist: String = ""): CatalogItem? {
        val columns = row.optJSONArray("flexColumns").objects()
            .map { it.obj("musicResponsiveListItemFlexColumnRenderer", "text") }
        val title = columns.getOrNull(0).text()
        if (title.isBlank()) return null
        val rest = columns.drop(1).flatMap { column ->
            val runs = column.runs()
            if (runs.isEmpty()) emptyList() else runs + JSONObject().put("text", " $SEP ")
        }.dropLast(1)
        val image = artwork(row.obj("thumbnail"), 300) ?: art

        val browse = row.obj("navigationEndpoint", "browseEndpoint")
        if (browse != null) {
            if (isUnsupported(pageType(browse))) return null
            return CatalogItem(
                kindOf(pageType(browse)), title, columns.getOrNull(1).text(), image,
                browseId = browse.optString("browseId").ifEmpty { return null },
                params = browse.optString("params").ifEmpty { null },
            )
        }

        val videoId = row.obj("playlistItemData")?.optString("videoId")?.ifEmpty { null }
            ?: first(row.obj("overlay"), "watchEndpoint")?.optString("videoId")?.ifEmpty { null }
            ?: columns.getOrNull(0).runs().firstOrNull()
                .obj("navigationEndpoint", "watchEndpoint")?.optString("videoId")?.ifEmpty { null }
            ?: return null
        // En los álbumes la duración viene en una columna fija aparte.
        val fixed = row.optJSONArray("fixedColumns").objects().firstOrNull()
            .obj("musicResponsiveListItemFixedColumnRenderer", "text").text()
        var subtitle = songSubtitle(rest, artist)
        if (DURATION.matches(fixed) && !subtitle.contains(fixed)) {
            subtitle = listOf(subtitle, fixed).filter { it.isNotEmpty() }.joinToString(" $SEP ")
        }
        return CatalogItem(ItemKind.SONG, title, subtitle, image, videoId = videoId, album = songAlbum(rest))
    }

    private fun twoRowItem(card: JSONObject): CatalogItem? {
        val title = card.obj("title").text()
        if (title.isBlank()) return null
        val subtitle = card.obj("subtitle")
        val image = artwork(card.obj("thumbnailRenderer"))
        val endpoint = card.obj("navigationEndpoint")
        val videoId = endpoint.obj("watchEndpoint")?.optString("videoId")?.ifEmpty { null }
        if (videoId != null) {
            return CatalogItem(
                ItemKind.SONG, title, songSubtitle(subtitle.runs()), image,
                videoId = videoId, album = songAlbum(subtitle.runs()),
            )
        }
        val browse = endpoint.obj("browseEndpoint") ?: return null
        if (isUnsupported(pageType(browse))) return null
        val id = browse.optString("browseId").ifEmpty { return null }
        return CatalogItem(
            kindOf(pageType(browse)), title, subtitle.text(), image,
            browseId = id, params = browse.optString("params").ifEmpty { null },
        )
    }

    private fun entry(node: JSONObject, art: String? = null, artist: String = ""): CatalogItem? =
        node.obj("musicTwoRowItemRenderer")?.let(::twoRowItem)
            ?: node.obj("musicResponsiveListItemRenderer")?.let { listItem(it, art, artist) }

    // ---- estantes -----------------------------------------------------------

    private fun shelf(type: String, node: JSONObject, art: String?, artist: String): Shelf? {
        if (type == "musicCardShelfRenderer") return topResult(node)
        val children = node.optJSONArray(if (type == "gridRenderer") "items" else "contents").objects()
        val items = children.mapNotNull { entry(it, art, artist) }.distinctBy { it.key }
        if (items.isEmpty()) return null

        val header = node.obj("header", "musicCarouselShelfBasicHeaderRenderer")
        val titleNode = header.obj("title")
            ?: node.obj("header", "gridHeaderRenderer", "title")
            ?: node.obj("title")
        val more = titleNode.runs().firstOrNull().obj("navigationEndpoint", "browseEndpoint")
            ?: node.obj("bottomEndpoint", "browseEndpoint")
        val asList = type == "musicShelfRenderer" || type == "musicPlaylistShelfRenderer" ||
            children.firstOrNull()?.has("musicResponsiveListItemRenderer") == true
        return Shelf(
            title = titleNode.text(),
            items = items,
            asList = asList,
            caption = header.obj("strapline").text(),
            moreId = more?.optString("browseId")?.ifEmpty { null },
            moreParams = more?.optString("params")?.ifEmpty { null },
        )
    }

    /** La tarjeta destacada de la búsqueda general. */
    private fun topResult(card: JSONObject): Shelf? {
        val titleRun = card.obj("title").runs().firstOrNull() ?: return null
        val title = titleRun.optString("text")
        val image = artwork(card.obj("thumbnail"))
        val endpoint = titleRun.obj("navigationEndpoint")
        val videoId = endpoint.obj("watchEndpoint")?.optString("videoId")?.ifEmpty { null }
        val browse = endpoint.obj("browseEndpoint")
        val main = when {
            videoId != null -> CatalogItem(
                ItemKind.SONG, title, songSubtitle(card.obj("subtitle").runs()), image, videoId = videoId,
                album = songAlbum(card.obj("subtitle").runs()),
            )
            browse != null -> CatalogItem(
                kindOf(pageType(browse)), title, card.obj("subtitle").text(), image,
                browseId = browse.optString("browseId").ifEmpty { return null },
            )
            else -> return null
        }
        // Las canciones de la tarjeta de un artista no repiten su nombre.
        val owner = if (main.kind == ItemKind.ARTIST) title else ""
        val extra = card.optJSONArray("contents").objects().mapNotNull { entry(it, artist = owner) }
        return Shelf(tr("Mejor resultado"), (listOf(main) + extra).distinctBy { it.key }, asList = true)
    }

    private fun shelves(node: Any?, art: String? = null, artist: String = ""): List<Shelf> {
        val out = mutableListOf<Shelf>()
        fun walk(current: Any?) {
            when (current) {
                is JSONObject -> current.keys().forEach { name ->
                    val child = current.opt(name)
                    if (name in SHELVES && child is JSONObject) {
                        shelf(name, child, art, artist)?.let(out::add)
                    } else {
                        walk(child)
                    }
                }
                is JSONArray -> for (i in 0 until current.length()) walk(current.opt(i))
            }
        }
        walk(node)
        return out
    }

    private fun continuation(root: JSONObject): String? {
        val list = first(root, "sectionListContinuation") ?: first(root, "sectionListRenderer")
        return list?.optJSONArray("continuations").objects().firstOrNull()
            .obj("nextContinuationData")?.optString("continuation")?.ifEmpty { null }
    }

    fun feed(root: JSONObject): Feed = Feed(shelves(root), continuation(root))

    fun moods(root: JSONObject): List<MoodSection> = findAll(root, "gridRenderer").mapNotNull { grid ->
        val moods = grid.optJSONArray("items").objects().mapNotNull { item ->
            val button = item.obj("musicNavigationButtonRenderer") ?: return@mapNotNull null
            val endpoint = button.obj("clickCommand", "browseEndpoint") ?: return@mapNotNull null
            Mood(
                title = button.obj("buttonText").text(),
                browseId = endpoint.optString("browseId"),
                params = endpoint.optString("params").ifEmpty { null },
                color = button.obj("solid")?.optLong("leftStripeColor") ?: 0xFF555555,
            )
        }
        val title = grid.obj("header", "gridHeaderRenderer", "title").text()
        if (moods.isEmpty()) null else MoodSection(title, moods)
    }

    // ---- páginas ------------------------------------------------------------

    private val LIST_WORDS = Regex("lista de (reproducción|reprodução)", RegexOption.IGNORE_CASE)
    private val VIEW_WORDS = Regex("(de )?(visualizaciones|reproducciones|vistas|views|visualizações|reproduções)", RegexOption.IGNORE_CASE)
    private val HOUR_WORDS = Regex("""\s*\b(horas?|hours?)\b""", RegexOption.IGNORE_CASE)
    private val MINUTE_WORDS = Regex("""\b(minutos?|minutes?)\b""", RegexOption.IGNORE_CASE)
    private val YEAR = Regex("""(19|20)\d\d""")

    /** Acorta la línea de datos de una página para que entre en la pantalla. */
    fun shortDetail(detail: String): String {
        val parts = detail.split(SEP).map { it.trim() }.filter { it.isNotEmpty() }
        val playlist = parts.any { LIST_WORDS.containsMatchIn(it) || it.startsWith("Playlist") }
        return parts
            // El año de una playlist es solo el de su última edición; el de un álbum sí importa.
            .filterNot { playlist && YEAR.matches(it) }
            .joinToString(" $SEP ") { part ->
                var text = part.replace(LIST_WORDS, "Playlist")
                if (VIEW_WORDS.containsMatchIn(text)) text = text.replace(VIEW_WORDS, if (I18n.language == "es") "vistas" else "views").replace(" K ", " k ")
                text.replace(HOUR_WORDS, if (I18n.language == "es") "hs" else " h").replace(MINUTE_WORDS, "min")
            }
    }

    fun page(root: JSONObject, browseId: String): CatalogPage {
        val artistHeader = first(root.obj("header"), "musicImmersiveHeaderRenderer")
            ?: first(root.obj("header"), "musicVisualHeaderRenderer")
        val header = artistHeader
            ?: first(root, "musicResponsiveHeaderRenderer")
            ?: first(root, "musicDetailHeaderRenderer")
            ?: first(root.obj("header"), "musicHeaderRenderer")
        val title = header.obj("title").text()
        val image = artwork(header?.obj("thumbnail") ?: header?.obj("foregroundThumbnail"), 1080)
        val owner = header.obj("straplineTextOne").text()
        val isArtist = artistHeader != null || browseId.startsWith("UC")
        // La lista de "me gusta" trae un texto automático que no aporta nada.
        val description = if (browseId == "VLLM") "" else header.obj("description").text().ifEmpty {
            first(header?.obj("description"), "description").text()
        }

        val contents = root.obj("contents")
        val all = shelves(contents, art = if (isArtist) null else image, artist = owner)
        // En álbumes y playlists, la primera lista de canciones es la página en sí.
        // Las categorías y demás secciones propias de YouTube Music son solo estantes.
        val isSection = browseId.startsWith("FEmusic")
        val trackShelf = if (isArtist || isSection) null else all.firstOrNull { shelf ->
            shelf.asList && shelf.items.all { it.kind == ItemKind.SONG }
        }
        return CatalogPage(
            title = title,
            subtitle = owner,
            detail = shortDetail(
                listOf(header.obj("subtitle").text(), header.obj("secondSubtitle").text())
                    .filter { it.isNotBlank() }.joinToString(" $SEP "),
            ),
            artworkUrl = image,
            isArtist = isArtist,
            description = description,
            // En un álbum las filas no repiten el nombre: se completa con el de la página.
            tracks = trackShelf?.items.orEmpty().map {
                if (browseId.startsWith("MPRE")) it.copy(album = title.ifEmpty { null }) else it
            },
            shelves = all.filter { it !== trackShelf },
            continuation = first(contents, "musicPlaylistShelfRenderer")?.let(::nextTracks),
        )
    }

    /** El pedido de la tanda siguiente viene en una de dos formas, según la respuesta. */
    private fun nextTracks(shelf: JSONObject): String? {
        val items = shelf.optJSONArray("contents") ?: shelf.optJSONArray("continuationItems")
        val last = items.objects().lastOrNull()?.obj("continuationItemRenderer")
        return first(last, "continuationCommand")?.optString("token")?.ifEmpty { null }
            ?: shelf.optJSONArray("continuations").objects().firstOrNull()
                .obj("nextContinuationData")?.optString("continuation")?.ifEmpty { null }
    }

    fun moreTracks(root: JSONObject): Pair<List<CatalogItem>, String?> {
        val block = first(root, "musicPlaylistShelfContinuation")
            ?: first(root, "appendContinuationItemsAction")
            ?: return emptyList<CatalogItem>() to null
        val rows = block.optJSONArray("contents") ?: block.optJSONArray("continuationItems")
        return rows.objects().mapNotNull { entry(it) } to nextTracks(block)
    }

    // ---- búsqueda -----------------------------------------------------------

    fun search(root: JSONObject, filter: SearchFilter): List<Shelf> {
        if (filter != SearchFilter.ALL) {
            val items = shelves(root.obj("contents")).flatMap { it.items }.distinctBy { it.key }
            return if (items.isEmpty()) emptyList() else listOf(Shelf("", items, asList = true))
        }
        val top = first(root, "musicCardShelfRenderer")?.let(::topResult)
        // En "Todo" cada resultado puede venir suelto, sin estante: se juntan todas
        // las filas y se agrupan por tipo.
        val rows = mutableListOf<Pair<String, CatalogItem>>()
        for (row in findAll(root.obj("contents"), "musicResponsiveListItemRenderer")) {
            val type = row.optJSONArray("flexColumns").objects().getOrNull(1)
                .obj("musicResponsiveListItemFlexColumnRenderer", "text")
                .text().substringBefore(SEP).trim()
            if (type in EPISODE_WORDS) continue
            val item = listItem(row) ?: continue
            rows.add(type to item)
        }
        val shown = top?.items.orEmpty().map { it.key }.toSet()
        val rest = rows.filter { it.second.key !in shown }.distinctBy { it.second.key }
        fun group(name: String, match: (String, CatalogItem) -> Boolean): Shelf? {
            val items = rest.filter { match(it.first, it.second) }.map { it.second }
            return if (items.isEmpty()) null else Shelf(name, items, asList = true)
        }
        return listOfNotNull(
            top,
            group(tr("Canciones")) { type, item -> item.kind == ItemKind.SONG && type !in VIDEO_WORDS },
            group(tr("Artistas")) { _, item -> item.kind == ItemKind.ARTIST },
            group(tr("Álbumes")) { _, item -> item.kind == ItemKind.ALBUM },
            group(tr("Playlists")) { _, item -> item.kind == ItemKind.PLAYLIST },
            group(tr("Videos")) { type, item -> item.kind == ItemKind.SONG && type in VIDEO_WORDS },
        )
    }

    fun suggestions(root: JSONObject): List<String> =
        findAll(root, "searchSuggestionRenderer")
            .map { it.obj("suggestion").text() }
            .filter { it.isNotBlank() }
            .distinct()
}
