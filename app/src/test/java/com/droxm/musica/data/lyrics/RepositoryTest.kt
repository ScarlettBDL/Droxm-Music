package com.droxm.musica.data.lyrics

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class Fake(
    override val id: String,
    private val delayMs: Long = 0,
    private val result: LyricsResult? = null,
    private val fail: Boolean = false,
) : LyricsProvider {
    override val name = id
    override val description = ""
    override val wordSync = false
    var calls = 0
    val cancelled = CompletableDeferred<Boolean>()

    override suspend fun search(track: LyricsTrack): LyricsResult? {
        calls++
        try {
            delay(delayMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelled.complete(true)
            throw e
        }
        if (fail) error("boom")
        return result
    }
}

private fun result(source: String, sync: Sync) = LyricsResult(source, listOf(LyricLine(0, "x")), sync)
private val track = LyricsTrack("k", "t", "a")

class RepositoryTest {
    private fun repo(vararg p: LyricsProvider, advanced: Boolean = false) =
        LyricsRepository({ p.toList() }, { advanced }, timeoutMs = 2_000)

    @Test fun elPrioritarioGanaAunqueTarde() = runBlocking {
        val slow = Fake("a", 300, result("a", Sync.LINE))
        val fast = Fake("b", 0, result("b", Sync.LINE))
        assertEquals("a", repo(slow, fast).find(track)?.source)
    }

    @Test fun textoPlanoNoOcultaSincronizada() = runBlocking {
        val plain = Fake("a", 0, result("a", Sync.NONE))
        val synced = Fake("b", 100, result("b", Sync.LINE))
        assertEquals("b", repo(plain, synced).find(track)?.source)
    }

    @Test fun conPreferenciaAvanzadaBuscaPorPalabra() = runBlocking {
        val line = Fake("a", 0, result("a", Sync.LINE))
        val word = Fake("b", 50, result("b", Sync.WORD))
        assertEquals("b", repo(line, word, advanced = true).find(track)?.source)
        assertEquals("a", repo(line, word, advanced = false).find(track)?.source)
    }

    @Test fun conPreferenciaAvanzadaSinPalabraDevuelvePorLinea() = runBlocking {
        val line = Fake("a", 0, result("a", Sync.LINE))
        val none = Fake("b", 0, null)
        assertEquals("a", repo(line, none, advanced = true).find(track)?.source)
    }

    @Test fun todosFallan() = runBlocking {
        assertNull(repo(Fake("a", fail = true), Fake("b", result = null)).find(track))
    }

    @Test fun unFalloNoFrenaALosDemas() = runBlocking {
        val broken = Fake("a", fail = true)
        val ok = Fake("b", 20, result("b", Sync.LINE))
        assertEquals("b", repo(broken, ok).find(track)?.source)
    }

    @Test fun sinFuentesNoBuscaNada() = runBlocking {
        assertNull(repo().find(track))
    }

    @Test fun alElegirSeCancelaLoQueQueda() = runBlocking {
        val first = Fake("a", 0, result("a", Sync.LINE))
        val slow = Fake("b", 5_000, result("b", Sync.WORD))
        assertEquals("a", repo(first, slow).find(track)?.source)
        assertTrue(slow.cancelled.await())
    }

    @Test fun cacheEvitaRepetirLaBusqueda() = runBlocking {
        val p = Fake("a", 0, result("a", Sync.LINE))
        val r = repo(p)
        r.find(track); r.find(track)
        assertEquals(1, p.calls)
    }
}
