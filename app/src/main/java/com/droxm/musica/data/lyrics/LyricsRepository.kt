package com.droxm.musica.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Busca la letra en todas las fuentes activas a la vez, pero decide por el orden de prioridad
 * del usuario (no por quién responde primero). Una letra con tiempos siempre gana a una sin tiempos.
 */
class LyricsRepository(
    private val providers: () -> List<LyricsProvider>,
    private val preferAdvanced: () -> Boolean,
    private val timeoutMs: Long = 9_000,
    private val identifyTimeoutMs: Long = 2_500,
    maxConcurrent: Int = 6,
) {
    private val gate = Semaphore(maxConcurrent)

    /** Caché corta en memoria; no se guardan coincidencias dudosas en disco. */
    private val cache = object : LinkedHashMap<String, LyricsResult>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsResult>?) = size > 40
    }

    /** Relación tema → ISRC descubierto, acotada y en memoria (LRU). */
    private val isrcs = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 100
    }

    suspend fun find(track: LyricsTrack): LyricsResult? {
        synchronized(cache) { cache[track.key] }?.let { return it }
        val found = search(track)
        if (found != null) synchronized(cache) { cache[track.key] = found }
        return found
    }

    private suspend fun search(track: LyricsTrack): LyricsResult? = coroutineScope {
        // Las fuentes desactivadas no están en esta lista: no reciben ninguna consulta, ni para identificar.
        val enabled = providers().filter { it.available }
        if (enabled.isEmpty()) return@coroutineScope null
        val prepared = identify(track, enabled)

        fun start(provider: LyricsProvider): Deferred<LyricsResult?> = async(Dispatchers.IO) {
            gate.withPermit { run(provider, prepared) }
        }

        val jobs = enabled.filter { !it.deferred }.map { start(it) }
        var best = pick(jobs)

        // Las fuentes de último recurso solo se consultan si no apareció nada útil.
        if (best == null) {
            val late = enabled.filter { it.deferred }.map { start(it) }
            best = pick(late)
        }
        best
    }

    private suspend fun run(provider: LyricsProvider, track: LyricsTrack): LyricsResult? = try {
        withTimeout(timeoutMs) { provider.search(track) }?.takeIf { it.lines.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null // un fallo de una fuente no frena a las demás
    }

    /** Recorre los resultados en orden de prioridad; cancela lo que sobra al decidir. */
    private suspend fun pick(jobs: List<Deferred<LyricsResult?>>): LyricsResult? {
        var line: LyricsResult? = null
        var plain: LyricsResult? = null
        for (job in jobs) {
            val result = job.await() ?: continue
            when (result.sync) {
                Sync.WORD -> {
                    jobs.forEach { it.cancel() }
                    return result
                }
                Sync.LINE -> {
                    if (!preferAdvanced()) {
                        jobs.forEach { it.cancel() }
                        return result
                    }
                    if (line == null) line = result
                }
                Sync.NONE -> if (plain == null) plain = result
            }
        }
        return line ?: plain
    }

    /**
     * Si alguna fuente activa sabe identificar la grabación, se le pide el ISRC (con un tiempo
     * corto: una identificación perfecta no debe demorar la letra) para que las demás busquen con él.
     */
    private suspend fun identify(track: LyricsTrack, enabled: List<LyricsProvider>): LyricsTrack {
        if (track.isrc != null) return track
        synchronized(isrcs) { isrcs[track.key] }?.let { return track.copy(isrc = it) }
        val identifiers = enabled.filterIsInstance<RecordingIdentifier>()
        if (identifiers.isEmpty()) return track
        val isrc = withTimeoutOrNull(identifyTimeoutMs) {
            var found: String? = null
            for (identifier in identifiers) {
                found = try {
                    identifier.identify(track)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (found != null) break
            }
            found
        } ?: return track
        synchronized(isrcs) { isrcs[track.key] = isrc }
        return track.copy(isrc = isrc)
    }
}
