package com.droxm.musica.data.lyrics

import org.json.JSONObject

/**
 * BiniLyrics: buscador de binimum.org que cruza varios catálogos y devuelve, por cada coincidencia,
 * la dirección del TTML ya generado. https://lyrics.binimum.org/developers
 */
class BiniLyricsProvider : LyricsProvider {
    override val id = "binilyrics"
    override val name = "BiniLyrics"
    override val description = "Busca en varios catálogos y entrega TTML con tiempos"
    override val wordSync = true

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val url = buildString {
            append("https://lyrics-api.binimum.org/getLyrics?")
            val isrc = track.isrc?.takeIf { it.isNotBlank() }
            if (isrc != null) {
                append("isrc=").append(enc(isrc))
            } else {
                append("track=").append(enc(cleanTitle(track.title)))
                append("&artist=").append(enc(track.artist))
            }
        }
        val body = LyricsHttp.get(url) ?: return null
        val lyricsUrl = BiniLyrics.pick(body, track) ?: return null
        val payload = LyricsHttp.get(lyricsUrl) ?: return null
        return Ttml.result(name, payload) ?: BetterLyricsProvider.parse(name, payload)
    }
}

internal object BiniLyrics {
    /** La URL del resultado que mejor encaja: mismo ISRC, o título y duración parecidos. */
    fun pick(json: String, track: LyricsTrack): String? {
        val results = runCatching { JSONObject(json).optJSONArray("results") }.getOrNull() ?: return null
        val wanted = norm(cleanTitle(track.title))
        val isrc = track.isrc?.uppercase()?.replace("-", "")?.takeIf { it.isNotBlank() }
        var bestScore = 0
        var bestUrl: String? = null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val url = item.optString("lyricsUrl").takeIf { it.isNotBlank() } ?: continue
            val sameIsrc = isrc != null && item.optString("isrc").uppercase().replace("-", "") == isrc
            val score = if (sameIsrc) 3 else titleScore(wanted, norm(item.optString("track_name")))
            if (score == 0 || score <= bestScore) continue
            if (!durationFits(item.optDouble("duration", 0.0), track.durationMs)) continue
            bestScore = score
            bestUrl = url
        }
        return bestUrl
    }
}
