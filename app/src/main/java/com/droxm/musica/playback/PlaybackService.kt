package com.droxm.musica.playback

import com.droxm.musica.i18n.tr
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.toSong
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.droxm.musica.MainActivity
import com.droxm.musica.widget.PlayerWidget
import com.droxm.musica.data.AudioCache
import com.droxm.musica.data.Downloads
import com.droxm.musica.download.DownloadStore
import com.droxm.musica.data.Http
import com.droxm.musica.data.OfflineIndex
import com.droxm.musica.data.PlayLog
import com.droxm.musica.data.StreamResolver
import java.util.concurrent.Executors
import com.droxm.musica.data.PlayerMemory
import com.droxm.musica.data.toMediaItem
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Mantiene la música sonando en segundo plano; Media3 genera la notificación.
 * Es una MediaLibraryService (aunque no expone biblioteca) porque Android solo deja la tarjeta
 * para reanudar, con la app ya cerrada, a los servicios de este tipo.
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private var audioCache: SimpleCache? = null
    private var streamFactory: CacheDataSource.Factory? = null
    private val prefetcher = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var memoryJob: kotlinx.coroutines.Job? = null
    private var crossfader: Crossfader? = null

    @Volatile
    private var prefetching: CacheWriter? = null

    /** Guarda los datos del tema online para poder listarlo en Offline cuando esté completo. */
    private fun remember(item: MediaItem?) {
        val uri = item?.localConfiguration?.uri ?: return
        if (uri.scheme != STREAM_SCHEME) return
        val id = uri.lastPathSegment ?: return
        val meta = item.mediaMetadata
        OfflineIndex.remember(
            id,
            meta.title?.toString().orEmpty(),
            meta.artist?.toString().orEmpty(),
            meta.albumTitle?.toString().orEmpty(),
            meta.artworkUri?.toString().orEmpty(),
        )
    }

    /** Baja entero el tema que sigue a la caché, así empieza sin esperar. */
    private fun prefetchNext(player: Player) {
        val factory = streamFactory ?: return
        val next = player.nextMediaItemIndex
        if (next == C.INDEX_UNSET) return
        val upcoming = player.getMediaItemAt(next)
        val uri = upcoming.localConfiguration?.uri ?: return
        if (uri.scheme != STREAM_SCHEME || downloadedFile(uri) != null) return
        remember(upcoming)
        prefetching?.cancel()
        prefetcher.execute {
            val writer = CacheWriter(factory.createDataSource(), DataSpec(uri), null, null)
            prefetching = writer
            try {
                writer.cache()
                PlayLog.w("prefetch", "listo ${uri.lastPathSegment}")
            } catch (e: Exception) {
                PlayLog.w("prefetch", "falló ${uri.lastPathSegment}: ${e.javaClass.simpleName}: ${e.message}")
                // cancelado o sin red: el reproductor lo pide de nuevo si lo necesita
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        PlayLog.init(this)
        com.droxm.musica.data.ExitLog.record(this)
        PlayLog.w("servicio", "creado")
        // Si el cierre es un fallo de la app, queda escrito antes de que el proceso muera.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            PlayLog.w("FALLO", "${thread.name}: ${error.javaClass.name}: ${error.message}\n" + error.stackTrace.take(12).joinToString("\n") { "    $it" })
            previous?.uncaughtException(thread, error)
        }
        com.droxm.musica.data.MemLog.log(this, "memoria al crear")
        com.droxm.musica.data.PoToken.init(this)
        com.droxm.musica.data.Solver.init(this)
        // El servicio puede arrancar sin que se abra la app: sin esto iría sin cuenta.
        if (StreamResolver.session == null) {
            StreamResolver.session = com.droxm.musica.auth.AuthStore(this).load()
        }
        OfflineIndex.init(this)
        Downloads.init(this)
        UserLists.init(this)
        com.droxm.musica.data.Prefs.init(this)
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
        // Mismo cliente HTTP que usa el descargador (conexiones reutilizadas).
        val network = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(Http.client))
        val resolving = ResolvingDataSource.Factory(
            DataSource.Factory { ChunkedDataSource(network.createDataSource()) },
            resolver,
        )
        // Caché en disco por videoId: reproduce de nuevo y salta sin volver a bajar,
        // y la siguiente canción se precarga y arranca al instante.
        val store = AudioCache.get(this)
        audioCache = store
        val cached = CacheDataSource.Factory()
            .setCache(store)
            .setUpstreamDataSourceFactory(resolving)
            .setCacheKeyFactory(KEYS)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        streamFactory = cached
        val routed = DataSource.Factory {
            RoutingDataSource(cached.createDataSource(), network.createDataSource(), ::downloadedFile)
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(routed)

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .setWakeMode(C.WAKE_MODE_NETWORK) // también retiene el wifi: sin esto la red se duerme con la pantalla apagada
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        player.skipSilenceEnabled = com.droxm.musica.data.Prefs.skipSilence.value
        player.audioSessionId = AudioEffects.sessionId(this)
        AudioEffects.open(this)
        // Cada 30 s anota la memoria mientras el servicio vive (y suena algo o está en pausa).
        memoryJob = scope.launch(Dispatchers.Default) {
            while (true) {
                delay(30_000)
                com.droxm.musica.data.MemLog.log(this@PlaybackService)
            }
        }
        // Cada 10 s guarda cola y posición desde el propio servicio (no depende de que la pantalla esté viva).
        scope.launch {
            while (true) {
                delay(10_000)
                if (player.isPlaying) saveResume(player)
            }
        }
        scope.launch { com.droxm.musica.data.Prefs.skipSilence.collect { player.skipSilenceEnabled = it } }
        // Si el tema llega como itag 18 (audio + video), el video se descarta.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        player.addListener(object : Player.Listener {
            private var retriedId: String? = null
            private var retries = 0

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                PlayLog.w("player", "sonando=$isPlaying")
                saveResume(player) // también al pausar: se reanuda en el punto exacto
                // Si el sistema mata el proceso mientras sonaba, esto permite retomar solo.
                resumePrefs().edit().putBoolean("wasPlaying", isPlaying || player.playWhenReady && player.playbackState == Player.STATE_BUFFERING).apply()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                PlayLog.w("player", "quiere sonar=$playWhenReady motivo=$reason")
                updateWidget(player)
            }

            override fun onPlaybackStateChanged(state: Int) {
                val name = when (state) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    else -> "ENDED"
                }
                if (state == Player.STATE_READY) {
                    player.currentMediaItem?.localConfiguration?.uri?.takeIf { it.scheme == STREAM_SCHEME }
                        ?.lastPathSegment?.let { OfflineIndex.setDuration(it, player.duration) }
                }
                PlayLog.w("player", "$name pos=${player.currentPosition} buf=${player.bufferedPosition} dur=${player.duration}")
            }

            override fun onPlayerError(error: PlaybackException) {
                val chain = generateSequence<Throwable>(error) { it.cause }
                    .joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message}" }
                PlayLog.w("player", "ERROR ${error.errorCodeName} pos=${player.currentPosition} $chain")
                val item = player.currentMediaItem ?: return
                val id = item.mediaId
                if (id != retriedId) {
                    retriedId = id
                    retries = 0
                }
                val uri = item.localConfiguration?.uri
                if (uri?.scheme != STREAM_SCHEME || retries >= MAX_RETRIES) return
                retries++
                // Lo cacheado puede venir de otro formato que el que se resuelva
                // ahora: se descarta y se arranca limpio desde donde estaba.
                StreamResolver.forget()
                uri?.lastPathSegment?.let { runCatching { store.removeResource(it) } }
                val at = player.currentPosition
                player.prepare()
                player.seekTo(at)
                player.play()
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                PlayLog.w("player", "tema ${item?.localConfiguration?.uri?.lastPathSegment} razón=$reason")
                remember(item)
                saveResume(player)
                prefetchNext(player)
                refreshButtons()
                updateWidget(player)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                refreshButtons()
                updateWidget(player)
            }
        })
        // Segundo reproductor, solo para el final del tema durante el fundido: sin foco de
        // audio (lo maneja el principal) y con un búfer chico para no gastar memoria.
        crossfader = Crossfader(player, {
            ExoPlayer.Builder(this)
                .setAudioAttributes(attributes, false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(
                    androidx.media3.exoplayer.DefaultLoadControl.Builder()
                        .setBufferDurationsMs(15_000, 15_000, 500, 1_000)
                        .build(),
                )
                .build().also { tail ->
                    // Misma sesión: el ecualizador también afecta el final que se funde.
                    tail.audioSessionId = player.audioSessionId
                    tail.skipSilenceEnabled = player.skipSilenceEnabled
                    tail.trackSelectionParameters = player.trackSelectionParameters
                }
        }, { com.droxm.musica.data.Prefs.crossfade.value }).also { it.start(scope) }
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaLibrarySession.Builder(this, player, Controls).setSessionActivity(openApp)
            .build()
        refreshButtons()
        // El corazón de la notificación sigue a los favoritos aunque se cambien desde la app.
        scope.launch {
            UserLists.favorites.collect {
                refreshButtons()
                updateWidget(player)
            }
        }
    }

    private fun updateWidget(player: Player) {
        val meta = player.currentMediaItem?.mediaMetadata ?: return
        val id = player.currentMediaItem?.mediaId?.toLongOrNull()
        PlayerWidget.show(
            this, meta.title?.toString().orEmpty(), meta.artist?.toString().orEmpty(),
            meta.artworkUri, player.playWhenReady,
            shuffle = player.shuffleModeEnabled,
            favorite = id != null && id in UserLists.favorites.value,
        )
    }

    /** Corazón y aleatorio junto a los controles de la notificación. */
    private fun refreshButtons() {
        val active = session ?: return
        val player = active.player
        val id = player.currentMediaItem?.mediaId?.toLongOrNull()
        val favorite = id != null && id in UserLists.favorites.value
        val heart = CommandButton.Builder(
            if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (favorite) tr("Quitar de favoritos") else tr("Agregar a favoritos"))
            .setSessionCommand(SessionCommand(CMD_FAVORITE, Bundle.EMPTY))
            .build()
        val shuffle = CommandButton.Builder(
            if (player.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName(if (player.shuffleModeEnabled) tr("Aleatorio activado") else tr("Aleatorio"))
            .setSessionCommand(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
            .build()
        active.setCustomLayout(ImmutableList.of(heart, shuffle))
    }

    /** El archivo descargado de un tema online, si sigue en el teléfono. */
    private fun downloadedFile(uri: Uri): Uri? {
        val videoId = uri.lastPathSegment ?: return null
        val file = Downloads.savedUri(videoId)?.let(Uri::parse) ?: return null
        return file.takeIf { DownloadStore.exists(this, it) }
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

    /** Reconstruye la URI de cada tema y atiende los botones propios de la notificación. */
    private val Controls = object : MediaLibrarySession.Callback {
        // Solo registro: deja constancia de qué se pidió justo antes de un cierre.
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int {
            PlayLog.w("sesión", "comando $playerCommand de ${controller.packageName} (sonando=${session.player.isPlaying}, estado=${session.player.playbackState})")
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }

        override fun onConnect(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            PlayLog.w("sesión", "conecta ${controller.packageName}")
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.accept(
                commands, Player.Commands.Builder().addAllCommands().build(),
            )
        }

        override fun onCustomCommand(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val player = mediaSession.player
            when (customCommand.customAction) {
                CMD_FAVORITE -> player.currentMediaItem?.toSong()?.let(UserLists::toggleFavorite)
                CMD_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /**
         * El play de la tarjeta de "reanudar" (o de unos auriculares) con la app cerrada llega acá,
         * con el servicio recién creado y la cola vacía: se vuelve a la última cola, en el mismo punto.
         * La tarjeta depende además del MediaButtonReceiver declarado en el manifiesto.
         */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val saved = PlayerMemory(this@PlaybackService).load()
            if (saved == null) {
                PlayLog.w("sesión", "retomar: no hay cola guardada")
                return Futures.immediateFailedFuture(UnsupportedOperationException("no hay cola guardada"))
            }
            PlayLog.w("sesión", "retomar: ${saved.songs.size} temas, índice ${saved.index}, pos ${saved.positionMs}")
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs),
            )
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList()
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    private fun resumePrefs() = getSharedPreferences("resume", MODE_PRIVATE)

    /** Guarda lo que suena (una ventana alrededor del tema actual) para retomarlo si el sistema mata el proceso. */
    private fun saveResume(player: Player) {
        runCatching {
            if (player.mediaItemCount == 0) return
            val all = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toSong() }
            if (all.isEmpty() || all.size != player.mediaItemCount) return
            val from = (player.currentMediaItemIndex - 20).coerceAtLeast(0)
            PlayerMemory(this).save(all.drop(from).take(120), player.currentMediaItemIndex - from, player.currentPosition.coerceAtLeast(0))
        }
    }

    /** El sistema reinició el servicio tras matarlo mientras sonaba: se vuelve a poner la cola y se sigue. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            val player = session?.player
            if (player != null && player.mediaItemCount == 0 && resumePrefs().getBoolean("wasPlaying", false)) {
                val saved = PlayerMemory(this).load()
                if (saved != null) {
                    PlayLog.w("servicio", "reinicio tras cierre del sistema: retomo ${saved.songs.size} temas en #${saved.index}")
                    runCatching {
                        player.setMediaItems(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs)
                        player.prepare()
                        player.play()
                    }.onFailure { PlayLog.w("servicio", "no pude retomar: ${it.message}") }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player ?: return
        PlayLog.w("servicio", "app quitada de recientes (sonando=${player.isPlaying})")
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            resumePrefs().edit().putBoolean("wasPlaying", false).apply()
            stopSelf()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        PlayLog.w("sistema", "pide liberar memoria: ${com.droxm.musica.data.MemLog.trimName(level)}")
        com.droxm.musica.data.MemLog.log(this)
        // Con la pantalla oculta no hace falta guardar carátulas en memoria.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { coil.Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onDestroy() {
        // Cierre ordenado (no un kill del sistema): no hay que retomar solo.
        resumePrefs().edit().putBoolean("wasPlaying", false).apply()
        com.droxm.musica.data.MemLog.log(this, "memoria al destruir")
        memoryJob?.cancel()
        crossfader?.stop()
        AudioEffects.close(this)
        PlayerWidget.paused(this)
        PlayLog.w("servicio", "destruido (sonando=${session?.player?.isPlaying})")
        session?.run {
            player.release()
            release()
        }
        session = null
        prefetching?.cancel()
        scope.cancel()
        prefetcher.shutdownNow()
        audioCache = null // la caché es del proceso: sigue abierta para la sección Offline
        super.onDestroy()
    }

    companion object {
        /** Esquema propio para los temas que todavía no tienen URL. */
        const val STREAM_SCHEME = "droxm-stream"
        private const val CMD_FAVORITE = "droxm.favorite"
        private const val CMD_SHUFFLE = "droxm.shuffle"
        private const val MAX_RETRIES = 3

        private val KEYS = CacheKeyFactory { spec ->
            spec.key ?: spec.uri.lastPathSegment?.takeIf { spec.uri.scheme == STREAM_SCHEME }
                ?: spec.uri.toString()
        }
    }
}
