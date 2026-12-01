package com.droxm.musica.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.droxm.musica.data.StreamResolver

/**
 * Pide el audio de googlevideo por rangos chicos, igual que el descargador.
 *
 * Un pedido abierto (`bytes=0-`) lo frena o lo rechaza con 403, sobre todo con
 * los clientes nativos de InnerTube; por eso el audio se baja pedazo a pedazo.
 * Todo lo que no sea googlevideo (archivos locales, etc.) pasa sin tocar.
 */
class ChunkedDataSource(private val upstream: DataSource) : DataSource {
    private var spec: DataSpec? = null
    private var chunked = false
    private var position = 0L
    private var end = C.LENGTH_UNSET.toLong()
    private var chunkRemaining = 0L
    private var chunkOpen = false
    private var finished = false
    private var url = ""

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val host = dataSpec.uri.host.orEmpty()
        chunked = host.endsWith("googlevideo.com")
        if (!chunked) return upstream.open(dataSpec)

        spec = dataSpec
        url = dataSpec.uri.toString()
        position = dataSpec.position
        finished = false
        chunkOpen = false
        val clen = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0 }
        end = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> position + dataSpec.length
            clen != null -> clen
            else -> C.LENGTH_UNSET.toLong()
        }
        if (end != C.LENGTH_UNSET.toLong() && position >= end) {
            finished = true
            return 0
        }
        openChunk()
        return if (end == C.LENGTH_UNSET.toLong()) C.LENGTH_UNSET.toLong() else end - position
    }

    private fun openChunk() {
        val base = spec ?: return
        val size = StreamResolver.rangeBytesFor(url)
        val wanted = if (end == C.LENGTH_UNSET.toLong()) size else minOf(size, end - position)
        try {
            upstream.open(base.buildUpon().setPosition(position).setLength(wanted).build())
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            // 416: se pidió más allá del final; solo vale si no sabíamos el largo.
            if (e.responseCode == 416 && end == C.LENGTH_UNSET.toLong()) {
                finished = true
                return
            }
            if (e.responseCode in REFUSED) StreamResolver.onPlaybackRefused(url, e.responseCode)
            throw e
        }
        chunkOpen = true
        chunkRemaining = wanted
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!chunked) return upstream.read(buffer, offset, length)
        if (length == 0) return 0
        while (true) {
            if (finished) return C.RESULT_END_OF_INPUT
            if (!chunkOpen) {
                if (end != C.LENGTH_UNSET.toLong() && position >= end) {
                    finished = true
                    return C.RESULT_END_OF_INPUT
                }
                openChunk()
                continue
            }
            val read = upstream.read(buffer, offset, minOf(length.toLong(), chunkRemaining).toInt())
            if (read == C.RESULT_END_OF_INPUT) {
                upstream.close()
                chunkOpen = false
                finished = true
                return C.RESULT_END_OF_INPUT
            }
            position += read
            chunkRemaining -= read
            if (chunkRemaining <= 0L) {
                upstream.close()
                chunkOpen = false
            }
            return read
        }
    }

    override fun getUri(): Uri? = if (chunked) spec?.uri else upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        try {
            upstream.close()
        } finally {
            chunkOpen = false
            spec = null
        }
    }

    private companion object {
        val REFUSED = setOf(403, 404, 410)
    }
}
