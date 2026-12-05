package com.droxm.musica.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

/**
 * Busca la letra en todas las fuentes activas a la vez, pero decide por el orden de prioridad
 * del usuario (no por quién responde primero). Una letra con tiempos siempre gana a una sin tiempos.
 */
class LyricsRepository(
    private val providers: () -> List<LyricsProvider>,
    private val preferAdvanced: () -> Boolean,
    private val timeoutMs: Long = 9_000,
) {
    /** Caché corta en memoria; no se guardan coincidencias dudosas en disco. */
    private val cache = object : LinkedHashMap<String, LyricsResult>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsResult>?) = size > 40
    }

    suspend fun find(track: LyricsTrack): LyricsResult? {
        synchronized(cache) { cache[track.key] }?.let { return it }
        val found = search(track)
        if (found != null) synchronized(cache) { cache[track.key] = found }
        return found
    }

    private suspend fun search(track: LyricsTrack): LyricsResult? = coroutineScope {
        // Las fuentes desactivadas no están en esta lista: no reciben ninguna consulta.
        val ordered = providers()
        if (ordered.isEmpty()) return@coroutineScope null
        val jobs = ordered.map { provider ->
            async(Dispatchers.IO) {
                try {
                    withTimeout(timeoutMs) { provider.search(track) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null // un fallo de una fuente no frena a las demás
                }
            }
        }
        var line: LyricsResult? = null
        var plain: LyricsResult? = null
        for (job in jobs) {
            val result = job.await() ?: continue
            if (result.lines.isEmpty()) continue
            when (result.sync) {
                Sync.WORD -> {
                    jobs.forEach { it.cancel() }
                    return@coroutineScope result
                }
                Sync.LINE -> {
                    if (!preferAdvanced()) {
                        jobs.forEach { it.cancel() }
                        return@coroutineScope result
                    }
                    if (line == null) line = result
                }
                Sync.NONE -> if (plain == null) plain = result
            }
        }
        line ?: plain
    }
}
