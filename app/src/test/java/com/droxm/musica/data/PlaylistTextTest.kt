package com.droxm.musica.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistTextTest {
    private val songs = listOf(
        PlaylistEntry("Ruta", "Uno, dos", "Ana \"La\" Paz", "Disco", 185, "dQw4w9WgXcQ"),
        PlaylistEntry("Noche", "Tres - cuatro", "Beto", "", 0, "abcdefghijk"),
    )

    @Test
    fun csvGoesAndComesBack() {
        assertEquals(songs, PlaylistText.parse(PlaylistText.toCsv(songs), "x").entries)
    }

    @Test
    fun txtKeepsNamesAndLinks() {
        val back = PlaylistText.parse(PlaylistText.toTxt(songs), "x").entries
        assertEquals(songs.map { listOf(it.playlist, it.artist, it.title, it.videoId) },
            back.map { listOf(it.playlist, it.artist, it.title, it.videoId) })
    }

    @Test
    fun linesWithoutALinkAreCounted() {
        val parsed = PlaylistText.parse("https://youtu.be/dQw4w9WgXcQ\nsin enlace\n", "Mía")
        assertEquals(1, parsed.skipped)
        assertEquals("Mía", parsed.entries.single().playlist)
    }
}
