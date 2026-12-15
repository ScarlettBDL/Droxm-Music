package com.droxm.musica.data.lyrics

import org.json.JSONObject

/**
 * Unison: base comunitaria de letras sincronizadas que alimenta Better Lyrics. Se consulta por
 * video, ISRC o canción y artista; la respuesta trae la letra en TTML, LRC o texto.
 * https://docs.betterlyrics.org/unison
 */
class UnisonProvider : LyricsProvider {
    override val id = "unison"
    override val name = "Unison"
    override val description = "Base comunitaria de letras, con tiempos ricos cuando los hay"
    override val wordSync = true

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val url = buildString {
            append("https://unison.betterlyrics.org/lyrics?")
            val videoId = track.videoId?.takeIf { it.isNotBlank() }
            val isrc = track.isrc?.takeIf { it.isNotBlank() }
            when {
                videoId != null -> append("v=").append(enc(videoId))
                isrc != null -> append("isrc=").append(enc(isrc))
                else -> {
                    append("song=").append(enc(cleanTitle(track.title)))
                    append("&artist=").append(enc(track.artist))
                    if (track.album.isNotBlank()) append("&album=").append(enc(track.album))
                    if (track.durationMs > 0) append("&duration=").append(track.durationMs / 1000)
                }
            }
        }
        val body = LyricsHttp.get(url) ?: return null
        return UnisonJson.parse(name, body)
    }
}

internal object UnisonJson {
    /** Respuesta envuelta como { success, data }; `data.format` dice cómo leer `data.lyrics`. */
    fun parse(source: String, body: String): LyricsResult? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!root.optBoolean("success")) return null
        val data = root.optJSONObject("data") ?: return null
        val text = data.optString("lyrics")
        if (text.isBlank()) return null
        return when (data.optString("format").lowercase()) {
            "ttml" -> Ttml.result(source, text)
            "lrc" -> Lrc.parse(text).takeIf { it.isNotEmpty() }?.let { LyricsResult(source, it, Sync.LINE) }
            else -> Lrc.plain(text).takeIf { it.isNotEmpty() }?.let { LyricsResult(source, it, Sync.NONE) }
        }
    }
}
