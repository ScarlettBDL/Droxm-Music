package com.droxm.musica.data.lyrics

import java.util.Base64
import kotlin.math.abs
import org.json.JSONObject

/** KuGou: letras con tiempos por línea; aporta cobertura en catálogos no anglófonos. */
class KuGouProvider : LyricsProvider {
    override val id = "kugou"
    override val name = "KuGou"
    override val description = "Letras con tiempos por línea; buena cobertura de música no anglófona"
    override val wordSync = false

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        val keyword = "${track.artist} - ${cleanTitle(track.title)}".trim()
        val songs = LyricsHttp.get("https://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=${enc(keyword)}&page=1&pagesize=8")
            ?: return null
        val hash = KuGou.pickHash(songs, track.durationMs) ?: return null
        val durationParam = if (track.durationMs > 0) "&duration=${track.durationMs}" else ""
        val found = LyricsHttp.get("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${enc(keyword)}$durationParam&hash=$hash")
            ?: return null
        val (lyricId, accessKey) = KuGou.pickCandidate(found) ?: return null
        val download = LyricsHttp.get("https://lyrics.kugou.com/download?ver=1&client=pc&id=$lyricId&accesskey=$accessKey&fmt=lrc&charset=utf8")
            ?: return null
        val lrc = KuGou.decode(download) ?: return null
        val lines = Lrc.parse(lrc)
        return if (lines.isEmpty()) null else LyricsResult(name, lines, Sync.LINE)
    }
}

internal object KuGou {
    /** Elige el hash del tema cuya duración coincide (si se conoce la duración). */
    fun pickHash(json: String, durationMs: Long): String? {
        val info = runCatching { JSONObject(json).optJSONObject("data")?.optJSONArray("info") }.getOrNull() ?: return null
        for (i in 0 until info.length()) {
            val item = info.optJSONObject(i) ?: continue
            val hash = item.optString("hash").takeIf { it.isNotBlank() } ?: continue
            if (durationMs <= 0) return hash
            val seconds = item.optLong("duration", 0)
            if (seconds > 0 && abs(seconds * 1000 - durationMs) < 4_000) return hash
        }
        return null
    }

    /** (id, accesskey) del primer candidato de letra. */
    fun pickCandidate(json: String): Pair<String, String>? {
        val candidates = runCatching { JSONObject(json).optJSONArray("candidates") }.getOrNull() ?: return null
        for (i in 0 until candidates.length()) {
            val item = candidates.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val key = item.optString("accesskey")
            if (id.isNotBlank() && key.isNotBlank()) return id to key
        }
        return null
    }

    /** El contenido llega en base64. */
    fun decode(json: String): String? = runCatching {
        val content = JSONObject(json).optString("content")
        if (content.isBlank()) null else String(Base64.getDecoder().decode(content.trim()), Charsets.UTF_8).removePrefix("﻿")
    }.getOrNull()
}
