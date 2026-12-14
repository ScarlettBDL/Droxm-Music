package com.droxm.musica.playback

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Manda los temas online por [stream] (con caché) y todo lo demás por [other]. Un tema online
 * ya descargado ([local] devuelve su archivo) se lee del teléfono, sin tocar la red.
 */
class RoutingDataSource(
    private val stream: DataSource,
    private val other: DataSource,
    private val local: (Uri) -> Uri?,
) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        stream.addTransferListener(transferListener)
        other.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val isStream = dataSpec.uri.scheme == PlaybackService.STREAM_SCHEME
        val file = if (isStream) local(dataSpec.uri) else null
        val target = if (isStream && file == null) stream else other
        active = target
        return target.open(if (file == null) dataSpec else dataSpec.buildUpon().setUri(file).build())
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active?.read(buffer, offset, length) ?: -1

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }
}
