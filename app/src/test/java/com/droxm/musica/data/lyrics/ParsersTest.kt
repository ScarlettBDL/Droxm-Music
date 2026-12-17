package com.droxm.musica.data.lyrics

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TTML = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata"><body><div>
<p begin="0:01.000" end="0:03.000" ttm:agent="v1"><span begin="0:01.000" end="0:01.500">Hel</span><span begin="0:01.500" end="0:02.000">lo</span> <span begin="0:02.000" end="0:03.000">world</span></p>
<p begin="0:04.000" end="0:05.000" ttm:agent="v2">Solo línea</p>
</div></body></tt>"""

class TtmlTest {
    @Test fun silabasSeJuntanEnPalabrasRespetandoEspacios() {
        val line = Ttml.parse(TTML).first()
        assertEquals("Hello world", line.text)
        assertEquals(listOf("Hello ", "world"), line.words.map { it.text })
        assertEquals(1000L, line.words[0].startMs)
        assertEquals(2000L, line.words[0].endMs)
        assertEquals(2000L, line.words[1].startMs)
        assertEquals(3000L, line.sungUntilMs)
    }

    @Test fun lineaSinSilabasQuedaPorLineaYLaOtraVozVaAparte() {
        val lines = Ttml.parse(TTML)
        assertEquals(2, lines.size)
        assertEquals(Alignment.MAIN, lines[0].alignment)
        assertEquals(Alignment.OTHER, lines[1].alignment)
        assertTrue(lines[1].words.isEmpty())
        assertEquals(Sync.WORD, Ttml.parseResult("x", TTML)?.sync)
    }

    @Test fun soloLineasEsSincronizacionPorLinea() {
        val xml = """<tt><body><div><p begin="1.5s" end="3s">Hola</p></div></body></tt>"""
        val result = Ttml.parseResult("x", xml)
        assertEquals(Sync.LINE, result?.sync)
        assertEquals(1500L, result?.lines?.first()?.timeMs)
    }

    @Test fun xmlInvalidoOSinTiemposDevuelveVacio() {
        assertTrue(Ttml.parse("esto no es xml").isEmpty())
        assertNull(Ttml.parseResult("x", """<tt><body><div><p>sin tiempos</p></div></body></tt>"""))
    }

    @Test fun formatosDeTiempo() {
        assertEquals(83_456L, Ttml.time("1:23.456"))
        assertEquals(3_723_500L, Ttml.time("01:02:03.5"))
        assertEquals(12_500L, Ttml.time("12.5s"))
        assertEquals(800L, Ttml.time("800ms"))
        assertNull(Ttml.time("abc"))
    }

    @Test fun voceBackgroundVaComoOtraLinea() {
        val xml = """<tt xmlns:ttm="x"><body><div><p begin="1s" end="4s"><span begin="1s" end="2s">Main</span> <span ttm:role="x-bg"><span begin="2s" end="3s">(echo)</span></span></p></div></body></tt>"""
        val lines = Ttml.parse(xml)
        assertEquals(2, lines.size)
        assertEquals("Main", lines[0].text)
        assertEquals("echo", lines[1].text)
        assertEquals(true, lines[1].backing)
        assertEquals(false, lines[0].backing)
    }
}

class SyllablesTest {
    @Test fun noPartePalabrasPorCadaMarca() {
        val words = Syllables.combine(listOf(Syl("Be", 0, 100), Syl("au", 100, 200), Syl("ti", 200, 300), Syl("ful ", 300, 400), Syl("day", 400, 500)))
        assertEquals(listOf("Beautiful ", "day"), words.map { it.text })
        assertEquals(0L, words[0].startMs)
        assertEquals(400L, words[0].endMs)
    }

    @Test fun espacioAlPrincipioDelSiguienteCierraLaPalabra() {
        val words = Syllables.combine(listOf(Syl("one", 0, 10), Syl(" two", 10, 20)))
        assertEquals(listOf("one ", "two"), words.map { it.text })
    }
}

class OtherProvidersParsingTest {
    @Test fun betterLyricsAceptaTtmlDirectoYJson() {
        assertEquals(Sync.WORD, BetterLyricsProvider.parse("b", TTML)?.sync)
        val json = org.json.JSONObject().put("ttml", TTML).toString()
        assertEquals(Sync.WORD, BetterLyricsProvider.parse("b", json)?.sync)
        assertNull(BetterLyricsProvider.parse("b", "{}"))
        assertNull(BetterLyricsProvider.parse("b", "basura"))
    }

    @Test fun lyricsPlusPorSilabaYVoces() {
        val json = """{"type":"Word","lyrics":[
          {"time":1000,"duration":2000,"text":"Hello world","syllabus":[{"time":1000,"duration":500,"text":"Hel"},{"time":1500,"duration":500,"text":"lo "},{"time":2000,"duration":1000,"text":"world"}],"element":{"singer":"v1"}},
          {"time":4000,"duration":1000,"text":"Answer","element":{"singer":"v2"}}]}"""
        val result = LyricsPlusJson.parse("lp", json)!!
        assertEquals(Sync.WORD, result.sync)
        assertEquals(listOf("Hello ", "world"), result.lines[0].words.map { it.text })
        assertEquals(Alignment.OTHER, result.lines[1].alignment)
    }

    @Test fun lyricsPlusSilabasDeFondoSonCoro() {
        val json = """{"lyrics":[
          {"time":1000,"duration":3000,"syllabus":[{"time":1000,"duration":1000,"text":"I need "},{"time":2000,"duration":1000,"text":"you "},{"time":3000,"duration":1000,"text":"(need you)","isBackground":true}]}]}"""
        val result = LyricsPlusJson.parse("lp", json)!!
        assertEquals(listOf("I need you", "need you"), result.lines.map { it.text })
        assertEquals(listOf(false, true), result.lines.map { it.backing })
    }

    @Test fun lineaQueSuenaALaVezEsCoroSoloConTiemposPorPalabra() {
        fun line(t: Long, text: String, end: Long, alignment: Alignment = Alignment.MAIN) =
            LyricLine(t, text, listOf(LyricWord(text, t, end)), end, alignment)
        val result = BackingVocals.byOverlap(
            listOf(
                line(1000, "I need you", 5000),
                line(3000, "need you", 5200),          // empieza dentro de la anterior: coro
                line(6000, "otra frase", 8000),
                line(7000, "respuesta", 9000, Alignment.OTHER), // otra voz de un dúo: no es coro
            ),
        )
        assertEquals(listOf(false, true, false, false), result.map { it.backing })
    }

    @Test fun lyricsPlusSinTiemposEsTextoYJsonRotoEsNulo() {
        val plain = """{"lyrics":[{"time":0,"text":"a"},{"time":0,"text":"b"}]}"""
        assertEquals(Sync.NONE, LyricsPlusJson.parse("lp", plain)?.sync)
        assertNull(LyricsPlusJson.parse("lp", "{"))
        assertNull(LyricsPlusJson.parse("lp", """{"lyrics":[]}"""))
    }

    @Test fun kuGouElegidoPorDuracionYDecodificaBase64() {
        val songs = """{"data":{"info":[{"hash":"AAA","duration":300},{"hash":"BBB","duration":200}]}}"""
        assertEquals("BBB", KuGou.pickHash(songs, 200_500))
        assertNull(KuGou.pickHash(songs, 100_000))
        assertEquals("AAA", KuGou.pickHash(songs, 0))
        assertEquals("id1" to "key1", KuGou.pickCandidate("""{"candidates":[{"id":"","accesskey":"x"},{"id":"id1","accesskey":"key1"}]}"""))
        val content = Base64.getEncoder().encodeToString("[00:01.00]Hola".toByteArray())
        assertEquals("[00:01.00]Hola", KuGou.decode("""{"content":"$content"}"""))
        assertNull(KuGou.decode("""{"content":""}"""))
    }

    @Test fun subtitulosJson3YSoloManuales() {
        val body = """{"events":[{"tStartMs":1000,"dDurationMs":1500,"segs":[{"utf8":"Hola "},{"utf8":"mundo"}]},{"tStartMs":0},{"tStartMs":3000,"segs":[{"utf8":"\n"}]}]}"""
        val result = Captions.parseJson3("c", body)!!
        assertEquals(1, result.lines.size)
        assertEquals("Hola mundo", result.lines[0].text)
        assertEquals(2500L, result.lines[0].sungUntilMs)
        val player = org.json.JSONObject("""{"captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[{"kind":"asr","baseUrl":"auto"},{"baseUrl":"manual"}]}}}""")
        assertEquals("manual", Captions.pickTrackUrl(player))
    }
}

class MergeOrderTest {
    private val defaults = listOf("betterlyrics", "lyricsplus", "ytcaptions", "ytmusic", "kugou", "lrclib")

    @Test fun fuentesNuevasVanDondeLesTocaRespetandoElOrdenDeFabrica() {
        assertEquals(defaults, mergeOrder(listOf("ytmusic", "lrclib"), defaults))
    }

    @Test fun seConservaElOrdenDelUsuarioYSeQuitanLasQueYaNoExisten() {
        assertEquals(listOf("c", "a", "b"), mergeOrder(listOf("c", "genius", "a"), listOf("a", "b", "c")))
        assertEquals(defaults, mergeOrder(emptyList(), defaults))
    }
}
