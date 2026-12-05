package com.droxm.musica.data.lyrics

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class PolicyFake(
    override val id: String,
    private val result: LyricsResult? = null,
    override val deferred: Boolean = false,
    override val available: Boolean = true,
) : LyricsProvider {
    override val name = id
    override val description = ""
    override val wordSync = false
    var calls = 0
    var seenIsrc: String? = null

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        calls++
        seenIsrc = track.isrc
        return result
    }
}

private class PolicyIdentifier(private val isrc: String?, private val delayMs: Long = 0) : LyricsProvider, RecordingIdentifier {
    override val id = "ident"
    override val name = "ident"
    override val description = ""
    override val wordSync = false
    var identifies = 0
    override suspend fun search(track: LyricsTrack): LyricsResult? = null
    override suspend fun identify(track: LyricsTrack): String? {
        identifies++
        delay(delayMs)
        return isrc
    }
}

private fun res(source: String, sync: Sync) = LyricsResult(source, listOf(LyricLine(0, "x")), sync)
private val song = LyricsTrack("k", "t", "a")

class PolicyTest {
    private fun repo(vararg p: LyricsProvider) = LyricsRepository({ p.toList() }, { false }, timeoutMs = 2_000, identifyTimeoutMs = 300)

    @Test fun laFuenteDeUltimoRecursoSoloSeConsultaSiNoHayNada() = runBlocking {
        val good = PolicyFake("a", res("a", Sync.LINE))
        val last = PolicyFake("g", res("g", Sync.NONE), deferred = true)
        assertEquals("a", repo(good, last).find(song)?.source)
        assertEquals(0, last.calls)

        val empty = PolicyFake("a", null)
        val last2 = PolicyFake("g", res("g", Sync.NONE), deferred = true)
        assertEquals("g", repo(empty, last2).find(song.copy(key = "k2"))?.source)
        assertEquals(1, last2.calls)
    }

    @Test fun unaFuenteNoDisponibleNoRecibeSolicitudes() = runBlocking {
        val hidden = PolicyFake("h", res("h", Sync.WORD), available = false)
        assertNull(repo(hidden).find(song))
        assertEquals(0, hidden.calls)
    }

    @Test fun elIsrcIdentificadoSePasaAlasDemasYSeRecuerda() = runBlocking {
        val ident = PolicyIdentifier("US123")
        val other = PolicyFake("a", res("a", Sync.LINE))
        val r = repo(ident, other)
        r.find(song)
        assertEquals("US123", other.seenIsrc)
        assertEquals(1, ident.identifies)
    }

    @Test fun siElIsrcYaSeConoceNoSeBuscaDeNuevo() = runBlocking {
        val ident = PolicyIdentifier("OTRO")
        val other = PolicyFake("a", res("a", Sync.LINE))
        repo(ident, other).find(song.copy(isrc = "YA"))
        assertEquals("YA", other.seenIsrc)
        assertEquals(0, ident.identifies)
    }

    @Test fun laIdentificacionLentaNoDemoraLaBusqueda() = runBlocking {
        val ident = PolicyIdentifier("LATE", delayMs = 5_000)
        val other = PolicyFake("a", res("a", Sync.LINE))
        val started = System.currentTimeMillis()
        assertEquals("a", repo(ident, other).find(song)?.source)
        assertEquals(null, other.seenIsrc)
        assertTrue(System.currentTimeMillis() - started < 3_000)
    }
}

class SharedDownloadsTest {
    @Test fun dosPedidosDelMismoDocumentoBajanUnaVez() = runBlocking {
        SharedDownloads.clear()
        val loads = AtomicInteger()
        val loader: suspend (String, Map<String, String>) -> String? = { _, _ -> loads.incrementAndGet(); delay(100); "doc" }
        val a = async { SharedDownloads.fetch("u1", loader = loader) }
        val b = async { SharedDownloads.fetch("u1", loader = loader) }
        assertEquals("doc", a.await())
        assertEquals("doc", b.await())
        assertEquals(1, loads.get())
    }

    @Test fun cancelarAUnoNoInterrumpeLaDescargaDelOtro() = runBlocking {
        SharedDownloads.clear()
        val loads = AtomicInteger()
        val loader: suspend (String, Map<String, String>) -> String? = { _, _ -> loads.incrementAndGet(); delay(200); "doc" }
        val a = async { SharedDownloads.fetch("u2", loader = loader) }
        delay(30)
        val b = async { SharedDownloads.fetch("u2", loader = loader) }
        delay(30)
        a.cancelAndJoin()
        assertEquals("doc", b.await())
        assertEquals(1, loads.get())
    }

    @Test fun losFallosNoSeGuardan() = runBlocking {
        SharedDownloads.clear()
        val loads = AtomicInteger()
        val loader: suspend (String, Map<String, String>) -> String? = { _, _ -> loads.incrementAndGet(); null }
        assertNull(SharedDownloads.fetch("u3", loader = loader))
        assertNull(SharedDownloads.fetch("u3", loader = loader))
        assertEquals(2, loads.get())
    }
}
