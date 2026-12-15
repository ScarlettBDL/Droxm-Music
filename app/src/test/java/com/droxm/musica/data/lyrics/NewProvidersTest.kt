package com.droxm.musica.data.lyrics

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NormTest {
    @Test fun titulosComparablesEntreCatalogos() {
        assertEquals("bohemian rhapsody", norm("Bohemian Rhapsody (Remastered 2011)"))
        assertEquals("cancion", norm("Canción"))
        assertEquals(2, titleScore("bohemian rhapsody", "bohemian rhapsody"))
        assertEquals(1, titleScore("bohemian rhapsody", "bohemian"))
        assertEquals(0, titleScore("bohemian rhapsody", "otra cosa"))
    }

    @Test fun duracionSinDatosNoFiltra() {
        assertTrue(durationFits(200.0, 0))
        assertTrue(durationFits(200.0, 201_500))
        assertTrue(!durationFits(200.0, 210_000))
    }
}

class LrcRedTest {
    private val hits = """{"hits":[
        {"isrc":"AAA","title":"Song (Remastered 2011)","duration":200.5},
        {"isrc":"BBB","title":"Song (Live)","duration":210}]}"""

    @Test fun eligePorTituloYDuracion() {
        assertEquals("AAA", LrcRed.pickIsrc(hits, "Song", 200_800))
        assertEquals("BBB", LrcRed.pickIsrc(hits, "Song", 210_000))
    }

    @Test fun sinCoincidenciaNoAdivina() {
        assertNull(LrcRed.pickIsrc(hits, "Otra canción", 200_000))
        assertNull(LrcRed.pickIsrc("{}", "Song", 0))
        assertNull(LrcRed.pickIsrc("no json", "Song", 0))
    }
}

class BiniLyricsTest {
    private val results = """{"results":[
        {"isrc":"GB1","track_name":"Bohemian Rhapsody","duration":357,"lyricsUrl":"https://x/1.ttml"},
        {"isrc":"GB2","track_name":"Bohemian Rhapsody (Live)","duration":147,"lyricsUrl":"https://x/2.ttml"}]}"""

    @Test fun eligePorDuracionYPorIsrc() {
        val byDuration = LyricsTrack("k", "Bohemian Rhapsody", "Queen", durationMs = 356_000)
        assertEquals("https://x/1.ttml", BiniLyrics.pick(results, byDuration))
        val byIsrc = LyricsTrack("k", "Bohemian Rhapsody", "Queen", isrc = "GB2")
        assertEquals("https://x/2.ttml", BiniLyrics.pick(results, byIsrc))
    }

    @Test fun sinResultadosEsNulo() {
        assertNull(BiniLyrics.pick("""{"results":[]}""", LyricsTrack("k", "X", "Y")))
        assertNull(BiniLyrics.pick("{", LyricsTrack("k", "X", "Y")))
    }
}

class UnisonTest {
    private val ttml = """<tt><body><div><p begin="1s" end="2s">Hola</p></div></body></tt>"""

    private fun body(format: String, lyrics: String): String =
        JSONObject().put("success", true)
            .put("data", JSONObject().put("format", format).put("lyrics", lyrics))
            .toString()

    @Test fun leeElFormatoQueAnuncia() {
        assertEquals(Sync.LINE, UnisonJson.parse("u", body("ttml", ttml))?.sync)
        assertEquals("Hola", UnisonJson.parse("u", body("ttml", ttml))?.lines?.first()?.text)
        assertEquals(Sync.LINE, UnisonJson.parse("u", body("lrc", "[00:01.00]Hola"))?.sync)
        assertEquals(Sync.NONE, UnisonJson.parse("u", body("plain", "Hola\nMundo"))?.sync)
    }

    @Test fun sinExitoOFormatoRotoEsNulo() {
        assertNull(UnisonJson.parse("u", """{"success":false,"error":"Not found"}"""))
        assertNull(UnisonJson.parse("u", """{"success":true}"""))
        assertNull(UnisonJson.parse("u", body("plain", " ")))
        assertNull(UnisonJson.parse("u", "no json"))
    }
}

class GeniusTest {
    private val search = """{"response":{"sections":[
        {"type":"top_hit","hits":[{"type":"song","result":{"url":"https://genius.com/otra","title":"Otra","primary_artist":{"name":"Alguien"}}}]},
        {"type":"song","hits":[
          {"type":"song","result":{"url":"https://genius.com/Queen-bohemian-rhapsody-lyrics","title":"Bohemian Rhapsody","primary_artist":{"name":"Queen"}}},
          {"type":"song","result":{"url":"https://genius.com/otra-version","title":"Bohemian Rhapsody","primary_artist":{"name":"Otro"}}}]}]}}"""

    @Test fun eligeLaCancionConMejorTituloYArtista() {
        val track = LyricsTrack("k", "Bohemian Rhapsody", "Queen")
        assertEquals("https://genius.com/Queen-bohemian-rhapsody-lyrics", Genius.pickSong(search, track))
        assertNull(Genius.pickSong(search, LyricsTrack("k", "Nada Que Ver", "Nadie")))
    }

    @Test fun sacaLaLetraYDescartaLosWidgetsYLasSecciones() {
        val html = """<div class="Lyrics__Root"><div data-lyrics-container="true" class="c">""" +
            """<div data-exclude-from-selection="true" class="h"><div><span>Translations</span></div></div>""" +
            """Line one<br/>Line &amp; two<br/>[Chorus]<br/>It&#39;s me<br/></div></div>"""
        val lines = Genius.extract(html).map { it.text }
        assertEquals(listOf("Line one", "Line & two", "It's me"), lines)
    }

    @Test fun paginaSinLetraDevuelveVacio() {
        assertTrue(Genius.extract("<html><body>nada</body></html>").isEmpty())
    }

    @Test fun entidadesDeHtml() {
        assertEquals("A & B <c> \"d\" 'e' ñ", Entities.unescape("A &amp; B &lt;c&gt; &quot;d&quot; &#39;e&#39; &ntilde;"))
    }
}

class TtmlFallbackTest {
    @Test fun ttmLsinTiemposSeEntregaComoTexto() {
        val plain = """<tt><body><div><p>Uno</p><p>Dos</p></div></body></tt>"""
        val result = Ttml.result("x", plain)!!
        assertEquals(Sync.NONE, result.sync)
        assertEquals(listOf("Uno", "Dos"), result.lines.map { it.text })
    }

    @Test fun ttmLconTiemposSigueSincronizado() {
        val xml = """<tt><body><div><p begin="1s" end="2s">Hola</p></div></body></tt>"""
        assertEquals(Sync.LINE, Ttml.result("x", xml)?.sync)
        assertNull(Ttml.result("x", "no es xml"))
    }
}

class QrcTest {
    private val qrc = """<?xml version="1.0" encoding="utf-8"?>
<QrcInfos><LyricInfo><Lyric_1 LyricType="1" LyricContent="[ti:Wanderlust]
[ar:The Weeknd]
[offset:0]
[5767,324]Wanderlust (5767,109)- (5876,106)The (5982,109)Weeknd(6091,0)
[6091,2858]Lyrics (6091,125)by：(6216,117)QUENNEVILLE
[12765,752]The (12765,487)Weeknd：(13252,265)
[20000,1000]Let (20000,300)it (20300,300)come (20600,400)
"/></LyricInfo></QrcInfos>"""

    @Test fun leePalabrasYSaltaCreditosYPrefijos() {
        val result = Qrc.parse("qq", qrc)!!
        assertEquals(Sync.WORD, result.sync)
        assertEquals(listOf("Wanderlust - The Weeknd", "Let it come"), result.lines.map { it.text })
        assertEquals(listOf("Let ", "it ", "come"), result.lines[1].words.map { it.text })
        assertEquals(20_000L, result.lines[1].words.first().startMs)
    }

    @Test fun sinLetraEsNulo() {
        assertNull(Qrc.parse("qq", """<QrcInfos><LyricInfo><Lyric_1 LyricContent="[ti:Solo]"/></LyricInfo></QrcInfos>"""))
        assertNull(Qrc.parse("qq", "basura"))
    }
}
