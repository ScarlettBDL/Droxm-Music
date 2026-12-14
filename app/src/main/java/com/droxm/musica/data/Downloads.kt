// Gestor de descargas: cola, progreso y persistencia.
// Reutiliza Downloader, DownloadStore y MediaTagger del paquete Music (BitChord, GPL-3.0).
package com.droxm.musica.data

import com.droxm.musica.i18n.tr
import android.content.Context
import android.net.Uri
import android.util.Log
import com.droxm.musica.download.DownloadStore
import com.droxm.musica.download.DownloadTrack
import com.droxm.musica.download.Downloader
import com.droxm.musica.download.MediaTagger
import java.io.File
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DownloadState {
    data object Queued : DownloadState
    data class Running(val fraction: Float) : DownloadState
    data object Done : DownloadState
    data class Failed(val reason: String) : DownloadState
}

/**
 * Descarga en segundo plano lo que se pide desde la búsqueda online.
 *
 * Los archivos van a `Music/Droxm` (visible para cualquier reproductor) y se
 * etiquetan con título, artista, álbum y carátula. La cola vive en memoria; lo
 * ya descargado se recuerda en preferencias para no bajar dos veces lo mismo.
 */
object Downloads {
    private const val TAG = "Droxm"
    private const val PREFS = "downloads"
    private const val MAX_ATTEMPTS = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<DownloadTrack>(Channel.UNLIMITED)
    private val cancelled = Collections.synchronizedSet(mutableSetOf<String>())
    private var started = false
    private var appContext: Context? = null

    private val _active = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val active: StateFlow<Map<String, DownloadState>> = _active.asStateFlow()

    private val _saved = MutableStateFlow<Map<String, String>>(emptyMap())
    val saved: StateFlow<Map<String, String>> = _saved.asStateFlow()

    fun init(context: Context) {
        PlayLog.init(context)
        if (appContext == null) {
            appContext = context.applicationContext
            _saved.value = readSaved(context.applicationContext)
        }
    }

    fun isSaved(videoId: String): Boolean = _saved.value.containsKey(videoId)
    fun savedUri(videoId: String): String? = _saved.value[videoId]

    fun enqueue(context: Context, track: DownloadTrack) {
        init(context)
        val known = _saved.value[track.videoId]
        if (known != null) {
            val uri = runCatching { Uri.parse(known) }.getOrNull()
            if (uri != null && DownloadStore.exists(context, uri)) return
            // El archivo ya no está (lo borró el usuario o el sistema): se olvida.
            _saved.update { it - track.videoId }
            writeSaved(context, _saved.value)
        }
        val current = _active.value[track.videoId]
        if (current is DownloadState.Queued || current is DownloadState.Running) return
        cancelled.remove(track.videoId)
        // Con la cola vacía empieza una tanda nueva: se olvidan los resultados de la anterior.
        if (!busy()) _active.value = emptyMap()
        _active.update { it + (track.videoId to DownloadState.Queued) }
        queue.trySend(track)
        startWorker()
    }

    fun cancel(videoId: String) {
        cancelled.add(videoId)
        _active.update { it - videoId }
    }

    fun dismiss(videoId: String) {
        _active.update { it - videoId }
    }

    suspend fun delete(context: Context, videoId: String): Boolean = withContext(Dispatchers.IO) {
        val uri = _saved.value[videoId]?.let(Uri::parse) ?: return@withContext false
        val deleted = DownloadStore.delete(context, uri)
        if (deleted) {
            _saved.update { it - videoId }
            writeSaved(context, _saved.value)
            _active.update { it - videoId }
        }
        deleted
    }

    /** ¿Queda algo por bajar? El servicio lo usa para saber cuándo retirarse. */
    fun busy(): Boolean = _active.value.values.any {
        it is DownloadState.Queued || it is DownloadState.Running
    }

    private fun startWorker() {
        synchronized(this) {
            if (started) return
            started = true
            scope.launch {
                for (track in queue) {
                    if (cancelled.remove(track.videoId)) {
                        _active.update { it - track.videoId }
                        continue
                    }
                    download(track)
                }
            }
        }
    }

    /**
     * Primero se baja a un archivo temporal de la app y recién cuando está entero se copia a
     * `Music/Droxm`. Así el tipo que se le declara a MediaStore es el del audio que llegó de
     * verdad, y un intento cortado se puede repetir desde cero.
     */
    private suspend fun download(track: DownloadTrack) {
        val context = appContext ?: return
        val temp = File(context.cacheDir, "download-${track.videoId}.part")
        var pending: DownloadStore.Pending? = null
        try {
            _active.update { it + (track.videoId to DownloadState.Running(0f)) }
            PlayLog.w("descarga", "${track.videoId} empieza")
            val stream = fetchWithRetries(track, temp)
            if (stream == null) {
                _active.update { it - track.videoId }
                return
            }
            val extension = stream.extension
            val name = DownloadStore.fileNameFor(track, extension)
            val already = DownloadStore.existing(context, name)
                ?.takeIf { DownloadStore.exists(context, it) }
            if (already != null) {
                finish(context, track, already)
                return
            }

            // Se etiqueta antes de publicar la fila: MediaStore extrae los metadatos al dejar de
            // estar pendiente. Si falla, se guarda igual, solo que sin etiquetas.
            val artwork = runCatching { MediaTagger.artworkFor(context, track) }.getOrNull()
            runCatching {
                MediaTagger.embed(context, Uri.fromFile(temp), track, extension, lyrics = null, artwork = artwork)
            }.onFailure { PlayLog.w("descarga", "${track.videoId} sin etiquetas: ${it.message}") }

            // El último recurso de YouTube es un MP4 con video ("video/mp4"), y la colección de
            // audio de Android lo rechaza: se guarda como audio/mp4 (el video nunca se muestra).
            val mimeType = if (stream.isMuxed) "audio/mp4" else stream.mediaType
            val destination = DownloadStore.begin(context, name, mimeType)
            pending = destination
            destination.openStream().use { sink -> temp.inputStream().use { it.copyTo(sink) } }
            val uri = destination.commit()
            pending = null
            finish(context, track, uri)
        } catch (e: CancellationException) {
            pending?.abort()
            _active.update { it - track.videoId }
            throw e
        } catch (e: Exception) {
            pending?.abort()
            Log.w(TAG, "no se pudo descargar ${track.videoId}: ${e.message}")
            PlayLog.w("descarga", "${track.videoId} falló: ${e.javaClass.simpleName}: ${e.message}")
            _active.update {
                it + (track.videoId to DownloadState.Failed(e.message ?: tr("Error de descarga")))
            }
        } finally {
            temp.delete()
        }
    }

    /** @return lo que quedó en [temp], o null si se canceló en el camino. */
    private suspend fun fetchWithRetries(track: DownloadTrack, temp: File): ResolvedStream? {
        var attempt = 1
        while (true) {
            if (cancelled.contains(track.videoId)) return null
            // Si no se puede ni resolver, insistir no cambia nada: el error sale directo.
            val stream = StreamResolver.resolve(track.videoId)
            try {
                var percent = 0
                temp.outputStream().use { sink ->
                    Downloader.fetch(
                        videoId = track.videoId,
                        stream = stream,
                        maxKbps = stream.kbps,
                        requireM4a = stream.extension == "m4a",
                        sink = sink,
                    ) { written, total ->
                        val now = if (total > 0) (written * 100 / total).toInt().coerceIn(0, 100) else 0
                        if (now > percent) {
                            percent = now
                            _active.update { it + (track.videoId to DownloadState.Running(now / 100f)) }
                        }
                    }
                }
                return if (cancelled.contains(track.videoId)) null else stream
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlayLog.w("descarga", "${track.videoId} intento $attempt: ${e.message}")
                if (attempt >= MAX_ATTEMPTS) throw e
                attempt++
                StreamResolver.forget()
            }
        }
    }

    private fun finish(context: Context, track: DownloadTrack, uri: Uri) {
        _saved.update { it + (track.videoId to uri.toString()) }
        writeSaved(context, _saved.value)
        _active.update { it + (track.videoId to DownloadState.Done) }
        PlayLog.w("descarga", "${track.videoId} guardada")
        // Copia propia de la carátula para que la lista offline se vea sin internet.
        runCatching {
            MediaTagger.cacheArtwork(context, track.thumbnailUrl)
                ?.let { OfflineLists.setArtwork(context, track.videoId, it) }
        }
    }

    private fun readSaved(context: Context): Map<String, String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (key, value) ->
            val uri = value as? String ?: return@mapNotNull null
            if (uri.isBlank()) null else key to uri
        }.toMap()

    private fun writeSaved(context: Context, map: Map<String, String>) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        editor.clear()
        map.forEach { (key, value) -> editor.putString(key, value) }
        editor.apply()
    }
}
