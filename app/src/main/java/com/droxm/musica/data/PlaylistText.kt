package com.droxm.musica.data

/** Una canción tal como se escribe en un archivo CSV o TXT. */
data class PlaylistEntry(
    val playlist: String,
    val title: String,
    val artist: String,
    val album: String,
    val seconds: Long,
    /** Vacío si es un archivo del teléfono: no tiene enlace para compartir. */
    val videoId: String,
)

/** Las playlists en texto plano (CSV y TXT). Sin nada de Android, para poder probarlo. */
object PlaylistText {
    private const val URL = "https://music.youtube.com/watch?v="
    private val LINK = Regex("""https?://\S*?(?:[?&]v=|youtu\.be/)([A-Za-z0-9_-]{11})\S*""")

    data class Parsed(val entries: List<PlaylistEntry>, val skipped: Int)

    fun toCsv(entries: List<PlaylistEntry>): String = buildString {
        append("playlist,title,artist,album,seconds,url\n")
        entries.forEach { e ->
            val url = if (e.videoId.isEmpty()) "" else URL + e.videoId
            append(listOf(e.playlist, e.title, e.artist, e.album, e.seconds.toString(), url).joinToString(",", transform = ::cell))
            append('\n')
        }
    }

    private fun cell(value: String) =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

    fun toTxt(entries: List<PlaylistEntry>): String = buildString {
        entries.groupBy { it.playlist }.forEach { (name, songs) ->
            append("# ").append(name).append('\n')
            songs.forEach { e ->
                append(e.artist).append(" - ").append(e.title)
                if (e.videoId.isNotEmpty()) append(" - ").append(URL).append(e.videoId)
                append('\n')
            }
            append('\n')
        }
    }

    /** Reconoce el CSV de arriba; cualquier otra cosa se lee como texto con un enlace por línea. */
    fun parse(text: String, defaultName: String): Parsed {
        val clean = text.removePrefix("﻿")
        return if (clean.lineSequence().firstOrNull()?.contains("url", true) == true && ',' in clean.lineSequence().first()) {
            parseCsv(clean, defaultName)
        } else {
            parseTxt(clean, defaultName)
        }
    }

    private fun parseCsv(text: String, defaultName: String): Parsed {
        val rows = csvRows(text)
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return Parsed(emptyList(), 0)
        var skipped = 0
        val entries = rows.drop(1).mapNotNull { row ->
            if (row.all { it.isBlank() }) return@mapNotNull null
            fun get(name: String) = row.getOrNull(header.indexOf(name)).orEmpty()
            val id = LINK.find(get("url"))?.groupValues?.get(1)
            if (id == null) {
                skipped++
                return@mapNotNull null
            }
            PlaylistEntry(
                get("playlist").ifBlank { defaultName }, get("title").ifBlank { id }, get("artist"),
                get("album"), get("seconds").toLongOrNull() ?: 0L, id,
            )
        }
        return Parsed(entries, skipped)
    }

    private fun csvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { row.add(cell.toString()); cell.clear() }
                !quoted && c == '\n' -> {
                    row.add(cell.toString()); cell.clear()
                    rows.add(row); row = mutableListOf()
                }
                !quoted && c == '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            rows.add(row)
        }
        return rows
    }

    private fun parseTxt(text: String, defaultName: String): Parsed {
        var name = defaultName
        var skipped = 0
        val entries = text.lines().mapNotNull { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@mapNotNull null
            if (line.startsWith("#")) {
                name = line.trimStart('#').trim().ifEmpty { defaultName }
                return@mapNotNull null
            }
            val link = LINK.find(line)
            if (link == null) {
                skipped++
                return@mapNotNull null
            }
            val id = link.groupValues[1]
            val label = line.removeRange(link.range).trim().trimEnd('-', '|').trim()
            val split = label.indexOf(" - ")
            val artist = if (split < 0) "" else label.substring(0, split)
            val title = if (split < 0) label else label.substring(split + 3)
            PlaylistEntry(name, title.ifEmpty { id }, artist, "", 0L, id)
        }
        return Parsed(entries, skipped)
    }
}
