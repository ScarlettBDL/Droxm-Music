package com.droxm.musica.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.droxm.musica.MainActivity
import com.droxm.musica.data.StreamResolver
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Mantiene la música sonando en segundo plano; Media3 genera la notificación. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Los temas online llegan como `droxm-stream:///<videoId>` y se cambian
        // por la URL real recién cuando ExoPlayer pide los bytes. Así la cola
        // puede tener decenas de resultados sin resolverlos todos de antemano.
        val resolver = object : ResolvingDataSource.Resolver {
            override fun resolveDataSpec(dataSpec: DataSpec): DataSpec = resolveStream(dataSpec)
        }
        val chunked = DataSource.Factory { ChunkedDataSource(DefaultDataSource.Factory(this).createDataSource()) }
        val resolving = ResolvingDataSource.Factory(chunked, resolver)
        val mediaSourceFactory = DefaultMediaSourceFactory(resolving)

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        // Si googlevideo rechaza la URL (vence o la identidad se frena), se
        // resuelve de nuevo y se reintenta el mismo tema una sola vez.
        player.addListener(object : Player.Listener {
            private var retriedId: String? = null

            override fun onPlayerError(error: PlaybackException) {
                val id = player.currentMediaItem?.mediaId
                val cause = generateSequence(error.cause) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                val refused = cause != null && cause.responseCode in setOf(403, 404, 410)
                val network = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                if ((refused || network) && id != null && id != retriedId) {
                    retriedId = id
                    StreamResolver.forget()
                    player.prepare()
                    player.play()
                }
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                if (item?.mediaId != retriedId) retriedId = null
            }
        })
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(openApp)
            .setCallback(RestoreUri)
            .build()
    }

    /** Cambia el marcador por la URL de audio y los encabezados que exige googlevideo. */
    private fun resolveStream(spec: DataSpec): DataSpec {
        if (spec.uri.scheme != STREAM_SCHEME) return spec
        val videoId = spec.uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: spec.uri.host?.takeIf { it.isNotBlank() }
        if (videoId.isNullOrBlank()) return spec
        val stream = StreamResolver.resolveBlocking(videoId)
        return spec.buildUpon()
            .setUri(Uri.parse(stream.url))
            .setHttpRequestHeaders(stream.headers)
            .build()
    }

    /** Reconstruye la URI de cada tema al llegar desde el controller. */
    private object RestoreUri : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList()
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player ?: return
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        /** Esquema propio para los temas que todavía no tienen URL. */
        const val STREAM_SCHEME = "droxm-stream"
    }
}
