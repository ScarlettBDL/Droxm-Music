package com.droxm.musica.data.lyrics

import org.json.JSONObject

/**
 * Clave de la API de Better Lyrics. El endpoint de QQ responde 401 sin ella, así que la fuente
 * queda oculta del menú hasta que se configure: `PortatoConfig.apiKey = "..."`.
 * https://docs.betterlyrics.org/docs/providers
 */
object PortatoConfig {
    @Volatile
    var apiKey: String = ""
}

/** BetterLyrics Portato: QQ Music en QRC, con tiempos por palabra. */
class PortatoProvider : LyricsProvider {
    override val id = "betterlyrics-portato"
    override val name = "BetterLyrics Portato"
    override val description = "QQ Music con tiempos por palabra (requiere clave de Better Lyrics)"
    override val wordSync = true
    override val available: Boolean get() = PortatoConfig.apiKey.isNotBlank()

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val url = buildString {
            append("https://api.betterlyrics.org/qq/getLyrics?s=").append(enc(cleanTitle(track.title)))
            append("&a=").append(enc(track.artist))
            if (track.album.isNotBlank()) append("&al=").append(enc(track.album))
            if (track.durationMs > 0) append("&d=").append(track.durationMs / 1000)
        }
        val body = LyricsHttp.get(url, mapOf("X-API-Key" to PortatoConfig.apiKey)) ?: return null
        val qrc = runCatching { JSONObject(body).optString("lyrics") }.getOrNull() ?: return null
        return Qrc.parse(name, qrc)
    }
}

/** Lee QRC (QQ Music): cada línea `[inicio,duración]` y cada palabra con `(inicio,duración)`. */
internal object Qrc {
    private val LINE = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val WORD = Regex("""\((\d+),(\d+)\)""")
    private val HEADER = Regex("""^\[[a-zA-Z]+:.*]$""")
    private val CREDIT = Regex("""(?i)^(lyrics|composed|arranged|producer|written|music)\s*by\s*[:：]|作词|作曲|编曲|制作人""")
    private val SINGER = Regex("""^[^:：]{1,40}[:：]$""")

    fun parse(source: String, xml: String): LyricsResult? {
        val body = content(xml) ?: return null
        val lines = mutableListOf<LyricLine>()
        for (raw in body.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || HEADER.matches(line)) continue
            val match = LINE.find(line) ?: continue
            val (startText, durationText, rest) = match.destructured
            val start = startText.toLongOrNull() ?: continue
            val duration = durationText.toLongOrNull() ?: 0
            val words = words(rest)
            val text = if (words.isNotEmpty()) Syllables.lineText(words) else rest.trim()
            if (text.isEmpty() || CREDIT.containsMatchIn(text.take(40))) continue
            if (SINGER.matches(text)) continue
            lines += LyricLine(start, text, words, if (duration > 0) start + duration else null)
        }
        if (lines.isEmpty()) return null
        val sorted = lines.sortedBy { it.timeMs }
        val sync = if (sorted.any { it.words.isNotEmpty() }) Sync.WORD else Sync.LINE
        return LyricsResult(source, sorted, sync)
    }

    private fun words(rest: String): List<LyricWord> {
        val tokens = WORD.findAll(rest).toList()
        if (tokens.isEmpty()) return emptyList()
        val syllables = mutableListOf<Syl>()
        var textStart = 0
        for (token in tokens) {
            val text = rest.substring(textStart, token.range.first)
            textStart = token.range.last + 1
            if (text.isEmpty()) continue
            val (startText, durationText) = token.destructured
            val start = startText.toLongOrNull() ?: continue
            val duration = durationText.toLongOrNull() ?: 0
            syllables += Syl(text, start, if (duration > 0) start + duration else null)
        }
        return Syllables.combine(syllables)
    }

    /** El cuerpo vive en el atributo `LyricContent` del XML, con saltos y comillas escapados. */
    private fun content(xml: String): String? {
        val key = "LyricContent=\""
        val start = xml.indexOf(key)
        if (start < 0) return xml.takeIf { LINE.containsMatchIn(it) }
        val from = start + key.length
        val end = xml.indexOf('"', from)
        if (end < 0) return null
        return Entities.unescape(xml.substring(from, end))
    }
}
