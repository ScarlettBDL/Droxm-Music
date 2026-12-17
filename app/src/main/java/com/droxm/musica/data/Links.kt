package com.droxm.musica.data

import java.net.URI
import java.net.URLDecoder

/** Qué abre un link de YouTube Music que llega de afuera. */
sealed interface Link {
    data class Song(val videoId: String) : Link
    /** Playlist, álbum o artista. */
    data class Page(val browseId: String) : Link
}

object Links {
    private val URL = Regex("""https?://\S+""")
    private val ID = Regex("[A-Za-z0-9_-]+")
    private val HOSTS = setOf("music.youtube.com", "youtube.com", "www.youtube.com", "m.youtube.com")

    /** Busca el primer link reconocido en [text] (al compartir suele venir con título delante). */
    fun parse(text: String): Link? = URL.findAll(text).firstNotNullOfOrNull { one(it.value) }

    private fun one(url: String): Link? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val path = uri.path.orEmpty().trim('/').split('/')
        val query = uri.rawQuery.orEmpty().split('&').associate {
            it.substringBefore('=') to runCatching { URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }.getOrDefault("")
        }
        fun id(value: String?) = value?.takeIf { ID.matches(it) }
        if (host == "youtu.be") return id(path.first())?.let { Link.Song(it) }
        if (host !in HOSTS) return null
        return when (path.first()) {
            "watch" -> id(query["v"])?.let { Link.Song(it) }
            "shorts" -> id(path.getOrNull(1))?.let { Link.Song(it) }
            "playlist" -> id(query["list"])?.let { Link.Page("VL" + it.removePrefix("VL")) }
            "browse", "channel" -> id(path.getOrNull(1))?.let { Link.Page(it) }
            else -> null
        }
    }
}
