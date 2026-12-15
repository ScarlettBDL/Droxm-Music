package com.droxm.musica.data

import android.net.Uri

private val DURATION = Regex("""\d+:\d+(?::\d+)?""")

/** La fila trae "Artista • Duración"; se separa acá. */
val OnlineSong.artistName: String
    get() = subtitle.split("•").firstOrNull()?.trim().orEmpty().ifBlank { "YouTube Music" }

private val OnlineSong.durationMs: Long
    get() {
        val text = subtitle.split("•").last().trim().takeIf { DURATION.matches(it) } ?: return 0
        return text.split(":").fold(0L) { total, part -> total * 60 + part.toLong() } * 1000
    }

/** El tema online como lo manejan las listas y el reproductor. El id es negativo y estable. */
fun OnlineSong.toSong(): Song = Song(
    id = OfflineIndex.songId(videoId),
    title = title,
    artist = artistName,
    album = album ?: "Online",
    durationMs = durationMs,
    uri = Uri.parse("droxm-stream:///$videoId"),
    artwork = artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: Uri.EMPTY,
    addedAt = 0,
)
