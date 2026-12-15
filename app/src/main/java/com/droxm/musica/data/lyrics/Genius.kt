package com.droxm.musica.data.lyrics

import org.json.JSONObject

/**
 * Genius: se lee su página pública y se saca el texto de la letra (sin tiempos). Su buscador y sus
 * páginas bloquean al cliente por defecto, así que se pide con el agente de un navegador.
 * Queda como último recurso: solo se consulta cuando ninguna otra fuente encontró nada.
 */
class GeniusProvider : LyricsProvider {
    override val id = "genius"
    override val name = "Genius"
    override val description = "Letra de Genius, sin tiempos (último recurso)"
    override val wordSync = false
    override val deferred: Boolean get() = true

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val query = "${cleanTitle(track.title)} ${track.artist}".trim()
        val search = LyricsHttp.get("https://genius.com/api/search/multi?q=${enc(query)}", Genius.headers) ?: return null
        val url = Genius.pickSong(search, track) ?: return null
        val page = LyricsHttp.get(url, Genius.headers) ?: return null
        val lines = Genius.extract(page)
        return if (lines.isEmpty()) null else LyricsResult(name, lines, Sync.NONE)
    }
}

internal object Genius {
    val headers = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36",
        "Accept" to "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8",
    )

    private const val CONTAINER = "data-lyrics-container=\"true\""
    private const val EXCLUDED = "data-exclude-from-selection=\"true\""
    private val SECTION = Regex("""^\[[^\]]{1,40}]$""")

    /** La URL de la canción del buscador que mejor coincide con el tema. */
    fun pickSong(json: String, track: LyricsTrack): String? {
        val sections = runCatching { JSONObject(json).optJSONObject("response")?.optJSONArray("sections") }
            .getOrNull() ?: return null
        val wanted = norm(cleanTitle(track.title))
        var bestScore = 0
        var bestUrl: String? = null
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            if (section.optString("type") != "song") continue
            val hits = section.optJSONArray("hits") ?: continue
            for (j in 0 until hits.length()) {
                val result = hits.optJSONObject(j)?.optJSONObject("result") ?: continue
                val url = result.optString("url").takeIf { it.isNotBlank() } ?: continue
                val title = titleScore(wanted, norm(result.optString("title")))
                if (title == 0) continue
                val artist = artistScore(track.artist, result.optJSONObject("primary_artist")?.optString("name").orEmpty())
                val score = title * 2 + artist
                if (score > bestScore) {
                    bestScore = score
                    bestUrl = url
                }
            }
        }
        return bestUrl
    }

    private fun artistScore(wanted: String, candidate: String): Int {
        val a = norm(wanted)
        val b = norm(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0
        return if (a == b) 2 else if (a.contains(b) || b.contains(a)) 1 else 0
    }

    /** La letra de la página como líneas de texto, sin los widgets que Genius mete entre medio. */
    fun extract(html: String): List<LyricLine> {
        val blocks = mutableListOf<String>()
        var pos = 0
        while (true) {
            val marker = html.indexOf(CONTAINER, pos)
            if (marker < 0) break
            val start = divStart(html, marker) ?: break
            val end = divEnd(html, start)
            blocks += stripExcluded(html.substring(start, end))
            pos = end
        }
        if (blocks.isEmpty()) return emptyList()
        val text = blocks.joinToString("\n")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
        return Entities.unescape(text).lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !SECTION.matches(it) }
            .map { LyricLine(0, it) }
            .toList()
    }

    /** Quita los bloques marcados como ajenos a la letra (menús de traducción, botones). */
    private fun stripExcluded(block: String): String {
        var text = block
        while (true) {
            val marker = text.indexOf(EXCLUDED)
            if (marker < 0) return text
            val start = divStart(text, marker) ?: return text
            val end = divEnd(text, start)
            text = text.substring(0, start) + text.substring(end)
        }
    }

    /** La apertura del `<div>` que contiene la marca (`<divide>` no cuenta). */
    private fun divStart(html: String, before: Int): Int? {
        var i = html.lastIndexOf("<div", before)
        while (i >= 0) {
            if (isTagBoundary(html, i + 4)) return i
            i = html.lastIndexOf("<div", i - 1)
        }
        return null
    }

    /** El índice justo después del `</div>` que cierra el `<div>` abierto en `start`. */
    private fun divEnd(html: String, start: Int): Int {
        var depth = 0
        var i = start
        while (i < html.length) {
            val open = tagAt(html, "<div", i)
            val close = tagAt(html, "</div", i)
            val next = when {
                open < 0 -> close
                close < 0 -> open
                else -> minOf(open, close)
            }
            if (next < 0) return html.length
            if (next == open) {
                depth++
                i = open + 4
            } else {
                depth--
                val end = html.indexOf('>', close)
                if (depth <= 0) return if (end < 0) html.length else end + 1
                i = close + 5
            }
        }
        return html.length
    }

    private fun tagAt(html: String, tag: String, from: Int): Int {
        var i = html.indexOf(tag, from, ignoreCase = true)
        while (i >= 0) {
            if (isTagBoundary(html, i + tag.length)) return i
            i = html.indexOf(tag, i + 1, ignoreCase = true)
        }
        return -1
    }

    private fun isTagBoundary(html: String, at: Int): Boolean {
        val next = html.getOrNull(at) ?: return true
        return next == '>' || next == '/' || next.isWhitespace()
    }
}

/** Entidades HTML que aparecen en las letras publicadas en web. */
internal object Entities {
    private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")
    private val NAMED = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "iexcl" to "¡",
        "iquest" to "¿",
        "ntilde" to "ñ",
        "Ntilde" to "Ñ",
        "aacute" to "á",
        "eacute" to "é",
        "iacute" to "í",
        "oacute" to "ó",
        "uacute" to "ú",
        "uuml" to "ü",
        "Aacute" to "Á",
        "Eacute" to "É",
        "Iacute" to "Í",
        "Oacute" to "Ó",
        "Uacute" to "Ú",
        "Uuml" to "Ü",
        "ndash" to "–",
        "mdash" to "—",
        "hellip" to "…",
        "lsquo" to "‘",
        "rsquo" to "’",
        "ldquo" to "“",
        "rdquo" to "”",
    )

    fun unescape(text: String): String = ENTITY.replace(text) { match ->
        val body = match.groupValues[1]
        when {
            body.startsWith("#x", ignoreCase = true) ->
                body.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: match.value
            body.startsWith("#") ->
                body.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: match.value
            else -> NAMED[body] ?: NAMED[body.lowercase()] ?: match.value
        }
    }
}
