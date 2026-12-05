package com.droxm.musica.data.lyrics

import com.droxm.musica.data.Http
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import kotlin.coroutines.resume

/**
 * HTTP común de todas las fuentes de letras: un solo cliente (conexiones reutilizadas),
 * tiempos límite, `User-Agent` propio y comprobación del código de respuesta.
 * Cancelar la corrutina cancela el pedido.
 */
object LyricsHttp {
    const val USER_AGENT = "Droxm-Music (https://github.com/ScarlettBDL/Droxm-Music)"

    private val client = Http.client.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    /** El cuerpo de la respuesta, o null si falló, no fue 2xx o vino vacío. */
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String? =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT)
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val text = response.use { r ->
                        if (r.isSuccessful) runCatching { r.body?.string() }.getOrNull() else null
                    }
                    if (continuation.isActive) continuation.resume(text?.takeIf { it.isNotBlank() })
                }
            })
        }
}

/**
 * Descargas compartidas por URL: si dos fuentes piden el mismo documento mientras se busca,
 * se baja una sola vez. La descarga corre en su propio ámbito, así que cancelar a uno de los
 * que esperan no la interrumpe para los demás. Los fallos no se guardan.
 */
object SharedDownloads {
    private class Entry(val download: Deferred<String?>, val at: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = HashMap<String, Entry>()
    private const val KEEP_MS = 60_000L

    suspend fun fetch(
        url: String,
        headers: Map<String, String> = emptyMap(),
        loader: suspend (String, Map<String, String>) -> String? = { u, h -> LyricsHttp.get(u, h) },
    ): String? {
        val download = synchronized(entries) {
            val now = System.currentTimeMillis()
            entries.entries.removeAll { it.value.download.isCompleted && now - it.value.at > KEEP_MS }
            entries.getOrPut(url) { Entry(scope.async { loader(url, headers) }, now) }.download
        }
        val text = download.await()
        if (text == null) synchronized(entries) { if (entries[url]?.download === download) entries.remove(url) }
        return text
    }

    internal fun clear() = synchronized(entries) { entries.clear() }
}
