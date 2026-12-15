package com.droxm.musica.data.lyrics

import org.json.JSONObject

/**
 * lrc.red: catálogo abierto de casi 30 millones de temas. Cada grabación vive en su ISRC y la
 * letra se publica como TTML (con tiempos por palabra) o LRC. https://lrc.red/api
 */
class LrcRedProvider : LyricsProvider {
    override val id = "lrcred"
    override val name = "lrc.red"
    override val description = "Letras en TTML con tiempos por palabra de un catálogo abierto"
    override val wordSync = true

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val isrc = track.isrc?.takeIf { it.isNotBlank() } ?: run {
            val query = "${track.artist} ${cleanTitle(track.title)}".trim()
            val body = LyricsHttp.get("https://lrc.red/search.json?q=${enc(query)}") ?: return null
            LrcRed.pickIsrc(body, cleanTitle(track.title), track.durationMs)
        } ?: return null
        val ttml = LyricsHttp.get("https://lrc.red/s/$isrc.ttml") ?: return null
        return Ttml.result(name, ttml)
    }
}

internal object LrcRed {
    /** El ISRC del resultado cuyo título coincide y, si se conoce la duración, además encaja. */
    fun pickIsrc(json: String, title: String, durationMs: Long): String? {
        val hits = runCatching { JSONObject(json).optJSONArray("hits") }.getOrNull() ?: return null
        val wanted = norm(title)
        var bestScore = 0
        var bestIsrc: String? = null
        for (i in 0 until hits.length()) {
            val hit = hits.optJSONObject(i) ?: continue
            val isrc = hit.optString("isrc").takeIf { it.isNotBlank() } ?: continue
            val score = titleScore(wanted, norm(hit.optString("title")))
            if (score == 0 || score <= bestScore) continue
            if (!durationFits(hit.optDouble("duration", 0.0), durationMs)) continue
            bestScore = score
            bestIsrc = isrc
        }
        return bestIsrc
    }
}
