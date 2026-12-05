package com.droxm.musica.data.lyrics

import org.json.JSONObject

/** Direcciones de BetterLyrics. Viven acá, aparte de la lógica, para poder cambiarlas sin tocar el resto. */
object BetterLyricsConfig {
    @Volatile
    var endpoint = "https://lyrics-api.boidu.dev/getLyrics"
}

/** BetterLyrics: letras de Apple Music en TTML, con tiempos por palabra o sílaba. */
class BetterLyricsProvider : LyricsProvider {
    override val id = "betterlyrics"
    override val name = "BetterLyrics"
    override val description = "Letras de Apple Music con tiempos por palabra"
    override val wordSync = true

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val url = buildString {
            append(BetterLyricsConfig.endpoint)
            append("?s=").append(enc(cleanTitle(track.title)))
            append("&a=").append(enc(track.artist))
            if (track.durationMs > 0) append("&d=").append(track.durationMs / 1000)
            if (track.album.isNotBlank()) append("&al=").append(enc(track.album))
        }
        val body = SharedDownloads.fetch(url) ?: return null
        return parse(name, body)
    }

    internal companion object {
        /** La respuesta puede ser el TTML directo o un JSON que lo trae en un campo. */
        fun parse(source: String, body: String): LyricsResult? {
            val text = body.trim()
            val ttml = if (text.startsWith("<")) text else runCatching {
                val json = JSONObject(text)
                listOf("ttml", "lyrics", "data").firstNotNullOfOrNull { key ->
                    json.optString(key).takeIf { it.trimStart().startsWith("<") }
                }
            }.getOrNull()
            return ttml?.let { Ttml.parseResult(source, it) }
        }
    }
}
