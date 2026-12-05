package com.droxm.musica.data.lyrics

import com.droxm.musica.auth.Session
import com.droxm.musica.data.YouTubeMusic
import org.json.JSONObject

/** Subtítulos temporizados del video exacto que suena (solo los hechos a mano, no los automáticos). */
class YouTubeCaptionsProvider(private val session: () -> Session?) : LyricsProvider {
    override val id = "ytcaptions"
    override val name = "Subtítulos de YouTube"
    override val description = "Subtítulos con tiempos del video que suena, si tiene"
    override val wordSync = false

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val videoId = track.videoId ?: return null
        val player = YouTubeMusic.request("player", session()) {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val url = Captions.pickTrackUrl(player) ?: return null
        val body = LyricsHttp.get("$url&fmt=json3") ?: return null
        return Captions.parseJson3(name, body)
    }
}

internal object Captions {
    /** La URL del primer subtítulo manual (los automáticos suelen ser mala letra). */
    fun pickTrackUrl(player: JSONObject): String? {
        val tracks = player.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks") ?: return null
        for (i in 0 until tracks.length()) {
            val item = tracks.optJSONObject(i) ?: continue
            if (item.optString("kind") == "asr") continue
            val url = item.optString("baseUrl")
            if (url.isNotBlank()) return url
        }
        return null
    }

    fun parseJson3(source: String, body: String): LyricsResult? {
        val events = runCatching { JSONObject(body).optJSONArray("events") }.getOrNull() ?: return null
        val lines = mutableListOf<LyricLine>()
        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val segs = event.optJSONArray("segs") ?: continue
            val text = (0 until segs.length()).joinToString("") { segs.optJSONObject(it)?.optString("utf8").orEmpty() }
                .replace('\n', ' ').trim()
            if (text.isBlank()) continue
            val start = event.optLong("tStartMs", -1)
            if (start < 0) continue
            val duration = event.optLong("dDurationMs", 0)
            lines += LyricLine(start, text, sungUntilMs = if (duration > 0) start + duration else null)
        }
        return if (lines.isEmpty()) null else LyricsResult(source, lines.sortedBy { it.timeMs }, Sync.LINE)
    }
}
