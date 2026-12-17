package com.droxm.musica.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinksTest {
    @Test
    fun songs() {
        assertEquals(Link.Song("abc_-1"), Links.parse("https://music.youtube.com/watch?v=abc_-1&list=RDAMVM"))
        assertEquals(Link.Song("abc"), Links.parse("Tema — Artista\nhttps://youtu.be/abc?si=xyz"))
    }

    @Test
    fun pages() {
        assertEquals(Link.Page("VLOLAK5uy_1"), Links.parse("https://music.youtube.com/playlist?list=OLAK5uy_1"))
        assertEquals(Link.Page("UC123"), Links.parse("https://music.youtube.com/channel/UC123"))
        assertEquals(Link.Page("MPREb_1"), Links.parse("https://music.youtube.com/browse/MPREb_1"))
    }

    @Test
    fun others() {
        assertNull(Links.parse("https://example.com/watch?v=abc"))
        assertNull(Links.parse("https://music.youtube.com/"))
        assertNull(Links.parse("sin link"))
    }
}
