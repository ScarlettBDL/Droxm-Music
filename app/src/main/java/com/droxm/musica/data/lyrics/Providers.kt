package com.droxm.musica.data.lyrics

import com.droxm.musica.auth.Session
import com.droxm.musica.data.YouTubeMusic
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

private const val USER_AGENT = "Droxm-Music (https://github.com/ScarlettBDL/Droxm-Music)"

private fun get(url: String): String? {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 7_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        if (connection.responseCode != 200) null else connection.inputStream.bufferedReader().readText()
    } finally {
        connection.disconnect()
    }
}

private fun enc(text: String) = URLEncoder.encode(text, "UTF-8")

/** "Canción (Official Video)" → "Canción": sirve para un segundo intento de búsqueda. */
internal fun cleanTitle(title: String): String =
    title.replace(Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|remaster|visuali[sz]er|live|clip)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+-\s+(official|remaster).*$""", RegexOption.IGNORE_CASE), "")
        .trim()

/** LRCLIB: base abierta de letras (con tiempos por línea y texto simple). https://lrclib.net */
class LrcLibProvider : LyricsProvider {
    override val id = "lrclib"
    override val name = "LRCLIB"
    override val description = "Letras con tiempos por línea, de una base abierta"
    override val wordSync = false

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val attempts = listOf(track.title, cleanTitle(track.title)).distinct()
        for (title in attempts) {
            val body = get("https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(track.artist)}") ?: continue
            val array = runCatching { JSONArray(body) }.getOrNull() ?: continue
            val entries = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                .filter { !it.optBoolean("instrumental") }
            // Con la duración conocida se descartan las otras ediciones (en vivo, remix...).
            val close = if (track.durationMs > 0) {
                entries.filter { abs(it.optDouble("duration", 0.0) * 1000 - track.durationMs) < 4_000 }
            } else entries
            val pool = close.ifEmpty { if (track.durationMs > 0) emptyList() else entries }
            val synced = pool.firstOrNull { it.optString("syncedLyrics").isNotBlank() }
            if (synced != null) {
                val lines = Lrc.parse(synced.getString("syncedLyrics"))
                if (lines.isNotEmpty()) {
                    val sync = if (lines.any { it.words.isNotEmpty() }) Sync.WORD else Sync.LINE
                    return LyricsResult(name, lines, sync)
                }
            }
            val plain = pool.firstOrNull { it.optString("plainLyrics").isNotBlank() }
            if (plain != null) return LyricsResult(name, Lrc.plain(plain.getString("plainLyrics")), Sync.NONE)
        }
        return null
    }
}

/** La pestaña de letras de YouTube Music, para el video exacto que suena (texto sin tiempos). */
class YouTubeMusicLyricsProvider(private val session: () -> Session?) : LyricsProvider {
    override val id = "ytmusic"
    override val name = "YouTube Music"
    override val description = "Letra de la pestaña \"Letra\" del tema que suena (sin tiempos)"
    override val wordSync = false

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val videoId = track.videoId ?: return null
        val next = YouTubeMusic.request("next", session()) {
            put("videoId", videoId)
            put("isAudioOnly", true)
        }
        val browseId = findLyricsBrowseId(next) ?: return null
        val page = YouTubeMusic.request("browse", session()) { put("browseId", browseId) }
        val text = findDescription(page) ?: return null
        val lines = Lrc.plain(text)
        return if (lines.isEmpty()) null else LyricsResult(name, lines, Sync.NONE)
    }

    private fun findLyricsBrowseId(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val browse = node.optJSONObject("browseEndpoint")
                val page = browse?.optJSONObject("browseEndpointContextSupportedConfigs")
                    ?.optJSONObject("browseEndpointContextMusicConfig")?.optString("pageType")
                if (page == "MUSIC_PAGE_TYPE_TRACK_LYRICS") return browse.optString("browseId").ifBlank { null }
                for (key in node.keys()) findLyricsBrowseId(node.opt(key))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findLyricsBrowseId(node.opt(i))?.let { return it }
        }
        return null
    }

    private fun findDescription(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicDescriptionShelfRenderer")?.optJSONObject("description")
                    ?.optJSONArray("runs")?.let { runs ->
                        val text = (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
                        if (text.isNotBlank()) return text
                    }
                for (key in node.keys()) findDescription(node.opt(key))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findDescription(node.opt(i))?.let { return it }
        }
        return null
    }
}
