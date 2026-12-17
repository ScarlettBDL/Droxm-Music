package com.droxm.musica

import com.droxm.musica.ui.Detail
import com.droxm.musica.data.Link
import com.droxm.musica.data.Links
import com.droxm.musica.i18n.I18n
import com.droxm.musica.i18n.tr
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.droxm.musica.auth.AuthStore
import com.droxm.musica.data.CatalogPage
import com.droxm.musica.data.artistName
import com.droxm.musica.data.toSong
import com.droxm.musica.auth.Session
import com.droxm.musica.download.DownloadTrack
import com.droxm.musica.data.Catalog
import com.droxm.musica.data.Downloads
import com.droxm.musica.data.PlayerMemory
import com.droxm.musica.data.lyrics.Lyrics
import com.droxm.musica.data.lyrics.LyricsResult
import com.droxm.musica.data.lyrics.LyricsTrack
import com.droxm.musica.data.Playlist
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.toSong
import com.droxm.musica.data.toMediaItem
import com.droxm.musica.data.History
import com.droxm.musica.data.SearchHistory
import com.droxm.musica.data.OnlineSong
import com.droxm.musica.data.StreamResolver
import com.droxm.musica.data.YouTubeMusic
import com.droxm.musica.data.LocalLibrary
import com.droxm.musica.data.Song
import com.droxm.musica.playback.DownloadService
import com.droxm.musica.playback.PlaybackService
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val currentId: Long? = null,
    val isPlaying: Boolean = false,
    /** Cargando: resolviendo el tema, llenando el búfer o saltando a otra posición. */
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val currentIndex: Int = 0,
    val autoplay: Boolean = false,
    val speed: Float = 1f,
)

/**
 * Traducción y letras latinas de la letra abierta. Los botones quedan encendidos entre temas;
 * los textos se piden para cada letra nueva. [translation] y [roman] van alineados con las líneas de [source].
 */
data class LyricsExtras(
    val translate: Boolean = false,
    val roman: Boolean = false,
    val source: LyricsResult? = null,
    val translation: List<String>? = null,
    val romanText: List<String>? = null,
    val busy: Boolean = false,
    val error: String? = null,
)

/** La letra del tema [songId]: cargando, encontrada o inexistente. */
/** [forced] es la fuente elegida a mano para este tema; null = automático según las prioridades. */
data class LyricsState(val songId: Long = 0, val loading: Boolean = false, val result: LyricsResult? = null, val forced: String? = null)

/** Temporizador para dormir: a una hora fija o al terminar el tema que suena. */
data class SleepState(val endsAt: Long? = null, val afterTrack: Boolean = false) {
    val active: Boolean get() = endsAt != null || afterTrack
}

data class AccountItem(val key: String, val name: String, val active: Boolean)

data class AccountState(
    /** Nombre de la cuenta conectada; null sin sesión. */
    val name: String? = null,
    val verifying: Boolean = false,
    val error: String? = null,
    /** Todas las cuentas guardadas, para cambiar entre ellas. */
    val accounts: List<AccountItem> = emptyList(),
)

data class LibraryState(
    val loading: Boolean = true,
    val songs: List<Song> = emptyList(),
    val favorites: Set<Long> = emptySet(),
    val error: String? = null,
    val history: List<Long> = emptyList(),
)

data class QueueEntry(val index: Int, val songId: Long)

class MusicViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = LocalLibrary(app)
    private val memory = PlayerMemory(app)

    private val historyStore = History(app)

    private val _library = MutableStateFlow(
        LibraryState(favorites = UserLists.also { it.init(app) }.favorites.value, history = historyStore.load())
    )
    val library = _library.asStateFlow()
    val playlists = UserLists.playlists
    private val _lyrics = MutableStateFlow(LyricsState())
    val lyrics = _lyrics.asStateFlow()
    private var lyricsJob: Job? = null
    private val _extras = MutableStateFlow(LyricsExtras())
    val lyricsExtras = _extras.asStateFlow()
    private var extrasJob: Job? = null
    private val _sleep = MutableStateFlow(SleepState())
    val sleep = _sleep.asStateFlow()
    private var sleepJob: Job? = null
    /** Temas online marcados como favoritos (los locales salen de la biblioteca). */
    val savedSongs = UserLists.saved
    private val _player = MutableStateFlow(PlayerState())
    val player = _player.asStateFlow()
    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue = _queue.asStateFlow()
    /** Temas online ya usados en la cola, para poder dibujarlos como cualquier otro. */
    private val _offline = MutableStateFlow(com.droxm.musica.data.OfflineIndex.State())

    /** Los temas online que ya están enteros en la caché de audio. */
    val offline = _offline.asStateFlow()

    private val _onlineSongs = MutableStateFlow<Map<Long, Song>>(emptyMap())
    val onlineSongs = _onlineSongs.asStateFlow()

    private val _route = MutableStateFlow<String?>(null)

    /** Pantalla pedida desde fuera de la app; la interfaz la abre y avisa con [routeOpened]. */
    val route = _route.asStateFlow()
    fun openRoute(route: String) { _route.value = route }
    fun routeOpened() { _route.value = null }

    /** Abre lo que llega por un link o por "Compartir": un tema suena; lo demás abre su página. */
    fun openLink(text: String) {
        when (val link = Links.parse(text)) {
            null -> toast(tr("Ese link no es de YouTube Music"))
            is Link.Page -> openRoute(Detail.PAGE + pageKey(link.browseId, null))
            is Link.Song -> viewModelScope.launch {
                val item = runCatching { Catalog.song(link.videoId, session) }.getOrNull()?.toOnlineSong()
                if (item == null) toast(tr("No se pudo abrir el link"))
                // Si la app recién arranca, el reproductor puede no estar conectado todavía.
                else controllerFuture.addListener({ playOnline(listOf(item), 0) }, ContextCompat.getMainExecutor(getApplication()))
            }
        }
    }

    private fun toast(text: String) =
        android.widget.Toast.makeText(getApplication(), text, android.widget.Toast.LENGTH_SHORT).show()

    fun deleteDownload(song: Song) {
        val videoId = song.uri.lastPathSegment ?: return
        viewModelScope.launch {
            if (!Downloads.delete(getApplication(), videoId)) {
                android.widget.Toast.makeText(
                    getApplication(), tr("No se pudo borrar el archivo"), android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            refreshOffline()
        }
    }

    fun retryDownload(videoId: String) {
        Downloads.retry(getApplication(), videoId)
        startDownloadService()
    }

    private val authStore = AuthStore(app)
    private var session: Session? = authStore.load()
    private val _account = MutableStateFlow(AccountState(name = session?.name))
    private fun publishAccounts() {
        val active = session?.key
        _account.update { state ->
            state.copy(
                name = session?.name,
                accounts = authStore.loadAll().map { AccountItem(it.key, it.name.ifBlank { tr("Cuenta") }, it.key == active) },
            )
        }
    }
    val account = _account.asStateFlow()
    private var loginJob: Job? = null

    private val images = app.imageLoader

    private val recordOpened: (String, CatalogPage) -> Unit = { key, page ->
        com.droxm.musica.data.RecentLists.record(
            app,
            com.droxm.musica.data.RecentLists.Entry(key, page.title, page.artworkUrl.orEmpty(), page.subtitle),
        )
    }

    val catalog = CatalogStore(viewModelScope, SearchHistory(app), { session }, recordOpened) { urls ->
        coroutineScope {
            urls.map { url ->
                async {
                    // Solo al disco: al dibujar se lee de ahí, sin esperar a la red.
                    images.execute(
                        ImageRequest.Builder(app).data(url)
                            .memoryCachePolicy(CachePolicy.DISABLED).build()
                    )
                }
            }.awaitAll()
        }
    }

    private val settings = app.getSharedPreferences("player", Application.MODE_PRIVATE)
    private var autoplay = settings.getBoolean("autoplay", false)

    private var controller: MediaController? = null
    private val controllerFuture = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync()
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
                syncQueue()
            }
            extendQueue()
            if (_sleep.value.afterTrack && events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                player.pause()
                _sleep.value = SleepState()
                com.droxm.musica.playback.Crossfader.hold = false
            }
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                )
            ) rememberQueue()
        }
    }

    init {
        // Los widgets de playlist siguen los cambios de nombre, carátula o borrado.
        viewModelScope.launch {
            UserLists.playlists.collect { com.droxm.musica.widget.PlaylistWidget.updateAll(app) }
        }
    }

    init {
        Catalog.init(app.cacheDir)
        // El inicio y explorar arrancan a cargar apenas se abre la app.
        catalog.loadHome()
        catalog.loadExplore()
    }

    init {
        Downloads.init(app)
        com.droxm.musica.data.OfflineLists.init(app)
        com.droxm.musica.data.PlayLog.init(app)
        com.droxm.musica.data.PoToken.init(app)
        com.droxm.musica.data.Solver.init(app)
        com.droxm.musica.data.OfflineIndex.init(app)
        StreamResolver.session = session
        controllerFuture.addListener({
            runCatching { controllerFuture.get() }
                .onSuccess {
                    controller = it
                    it.addListener(listener)
                    restoreQueue(it)
                    sync()
                    syncQueue()
                }
                .onFailure { e -> _library.update { it.copy(error = tr("No se pudo iniciar el reproductor: %s", e.message)) } }
        }, ContextCompat.getMainExecutor(app))

        publishAccounts()
        Lyrics.init { session }
        viewModelScope.launch { UserLists.favorites.collect { f -> _library.update { it.copy(favorites = f) } } }
        viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                if (controller?.isPlaying == true && ++ticks % 10 == 0) rememberQueue()
                if (controller?.isPlaying == true || controller?.playbackState == Player.STATE_BUFFERING) sync()
                delay(500)
            }
        }
    }

    /** Guarda la cola y el punto en que iba, para recuperarlos si la app se cierra. */
    private fun rememberQueue() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        val songs = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).toSong() }
        if (songs.isEmpty() || songs.size != c.mediaItemCount) return
        // Una cola enorme no hace falta entera: alcanza con lo que rodea al tema actual.
        val from = (c.currentMediaItemIndex - 20).coerceAtLeast(0)
        val part = songs.drop(from).take(120)
        memory.save(part, c.currentMediaItemIndex - from, c.currentPosition.coerceAtLeast(0))
    }

    /** Si el reproductor arrancó vacío, vuelve a poner lo último que sonaba, en pausa. */
    private fun restoreQueue(c: MediaController) {
        if (c.mediaItemCount > 0) {
            // Ya sonaba (por ejemplo, desde un widget): se anotan los temas para poder dibujarlos.
            (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).toSong() }.forEach(::register)
            return
        }
        val saved = memory.load() ?: return
        _onlineSongs.update { known -> known + saved.songs.associateBy { it.id } }
        c.setMediaItems(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs)
    }

    private fun sync() {
        val c = controller ?: return
        _player.value = PlayerState(
            currentId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0), // TIME_UNSET es negativo
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            currentIndex = c.currentMediaItemIndex,
            autoplay = autoplay,
            speed = c.playbackParameters.speed,
        )
        if (c.isPlaying) _player.value.currentId?.takeIf { it > 0 }?.let(::remember)
    }

    /** La cola en el orden real de reproducción (respeta el modo aleatorio). */
    private fun syncQueue() {
        val c = controller ?: return
        val timeline = c.currentTimeline
        _queue.value = buildList {
            var i = timeline.getFirstWindowIndex(c.shuffleModeEnabled)
            while (i != C.INDEX_UNSET) {
                c.getMediaItemAt(i).mediaId.toLongOrNull()?.let { add(QueueEntry(i, it)) }
                i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
            }
        }
    }

    private fun remember(id: Long) {
        val old = _library.value.history
        if (old.firstOrNull() == id) return
        val history = (listOf(id) + (old - id)).take(60)
        _library.update { it.copy(history = history) }
        historyStore.save(history)
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount) c.moveMediaItem(from, to)
    }

    fun toggleAutoplay() {
        autoplay = !autoplay
        settings.edit().putBoolean("autoplay", autoplay).apply()
        sync()
        extendQueue()
    }

    /** Con reproducción infinita, al llegar al último tema agrega más de la biblioteca. */
    private fun extendQueue() {
        val c = controller ?: return
        if (!autoplay || c.mediaItemCount == 0 || c.repeatMode != Player.REPEAT_MODE_OFF) return
        if (c.nextMediaItemIndex != C.INDEX_UNSET) return
        // La música del teléfono no se mezcla con una cola online.
        val currentIsLocal = (c.currentMediaItem?.mediaId?.toLongOrNull() ?: 0) > 0
        if (!currentIsLocal) return
        val queued = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).mediaId.toLongOrNull() }.toSet()
        val songs = _library.value.songs
        val artist = c.currentMediaItem?.mediaMetadata?.artist?.toString()
        val unused = songs.filter { it.id !in queued }
        // Cuando ya sonó todo, vuelve a usar la biblioteca menos el tema actual.
        val pool = unused.ifEmpty { songs.filter { it.id.toString() != c.currentMediaItem?.mediaId } }
        val (sameArtist, others) = pool.shuffled().partition { it.artist == artist }
        val more = (sameArtist.take(3) + others).take(10)
        if (more.isNotEmpty()) c.addMediaItems(more.map { it.toMediaItem() })
    }

    /** Prueba la sesión contra YouTube Music y recién entonces la guarda. */
    fun signIn(captured: Session, onSuccess: () -> Unit) {
        loginJob?.cancel()
        _account.update { it.copy(verifying = true, error = null) }
        loginJob = viewModelScope.launch {
            try {
                val verified = captured.copy(name = YouTubeMusic.accountName(captured))
                session = verified
                authStore.save(verified)
                StreamResolver.session = verified
                StreamResolver.forget()
                _account.value = AccountState(name = verified.name)
                publishAccounts()
                catalog.reset()
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _account.update {
                    it.copy(verifying = false, error = tr("No se pudo verificar la cuenta. (%s)", e.message))
                }
            }
        }
    }

    fun cancelSignIn() {
        loginJob?.cancel()
        _account.update { it.copy(verifying = false, error = null) }
    }

    /** Cierra la sesión de una cuenta (por defecto la activa) y pasa a otra si queda alguna. */
    fun signOut(key: String? = session?.key) {
        loginJob?.cancel()
        if (key == null) return
        val wasActive = key == session?.key
        authStore.remove(key)
        if (wasActive) {
            val next = authStore.loadAll().firstOrNull()
            if (next != null) activate(next) else {
                session = null
                StreamResolver.session = null
                StreamResolver.forget()
                _account.value = AccountState()
                catalog.reset()
            }
        }
        publishAccounts()
    }

    fun switchAccount(key: String) {
        if (key == session?.key) return
        authStore.loadAll().firstOrNull { it.key == key }?.let(::activate)
    }

    private fun activate(next: Session) {
        session = next
        authStore.activate(next.key)
        StreamResolver.session = next
        StreamResolver.forget()
        _account.update { it.copy(name = next.name, verifying = false, error = null) }
        publishAccounts()
        catalog.reset()
    }

    fun playAt(index: Int) {
        val c = controller ?: return
        c.seekToDefaultPosition(index)
        c.play()
    }

    fun playNext(song: Song) {
        val c = controller ?: return
        register(song)
        if (c.mediaItemCount == 0) {
            play(listOf(song), 0)
        } else {
            c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
        }
    }

    fun playNextAll(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        songs.forEach(::register)
        if (c.mediaItemCount == 0) play(songs, 0)
        else c.addMediaItems(c.currentMediaItemIndex + 1, songs.map { it.toMediaItem() })
    }

    fun addAllToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        songs.forEach(::register)
        if (c.mediaItemCount == 0) play(songs, 0) else c.addMediaItems(songs.map { it.toMediaItem() })
    }

    fun savePlaylist(name: String, songs: List<Song>) {
        songs.forEach(::register)
        UserLists.createPlaylist(name, songs)
    }

    fun addAllToPlaylist(playlist: Playlist, songs: List<Song>) {
        songs.forEach(::register)
        UserLists.addAllToPlaylist(playlist.id, songs)
    }

    /**
     * Encola varias descargas; lo que ya está en el teléfono se saltea. [collection] y [all] son
     * la playlist o el álbum de donde salen, para poder abrirlos después en Offline.
     */
    fun downloadSongs(songs: List<Song>, collection: String?, all: List<Song>) {
        val context = getApplication<Application>()
        com.droxm.musica.data.OfflineLists.remember(context, songs, collection, all)
        songs.forEach { song ->
            val videoId = song.uri.takeIf { it.scheme == "droxm-stream" }?.lastPathSegment ?: return@forEach
            Downloads.enqueue(
                context,
                DownloadTrack(
                    videoId = videoId,
                    title = song.title,
                    artist = song.artist,
                    album = song.album.takeIf { it.isNotBlank() && it != "Online" },
                    thumbnailUrl = song.artwork.toString().ifEmpty { null },
                ),
            )
        }
        startDownloadService()
    }

    private fun startDownloadService() {
        val context = getApplication<Application>()
        if (!Downloads.busy()) return
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }

    fun loadLibrary() {
        viewModelScope.launch {
            _library.update { it.copy(loading = true, error = null) }
            runCatching { repository.load() }
                .onSuccess { songs -> _library.update { it.copy(loading = false, songs = songs) } }
                .onFailure { e -> _library.update { it.copy(loading = false, error = e.message) } }
        }
    }

    /** La lista visible pasa a ser la cola, arrancando en [index]. */
    fun play(queue: List<Song>, index: Int) {
        val c = controller ?: return
        queue.forEach(::register)
        c.setMediaItems(queue.map { it.toMediaItem() }, index, 0L)
        c.prepare()
        c.play()
    }

    /** Reproduce resultados online dentro de la app, sin abrir YouTube Music. */
    fun playOnline(results: List<OnlineSong>, index: Int) {
        if (results.isEmpty() || index !in results.indices) return
        val songs = results.map { it.toSong() }
        _onlineSongs.update { known -> known + songs.associateBy { it.id } }
        play(songs, index)
    }

    fun playNextOnline(result: OnlineSong) {
        val song = result.toSong()
        _onlineSongs.update { known -> known + (song.id to song) }
        playNext(song)
    }

    /** Encola la descarga y arranca el servicio que la mantiene viva. */
    fun downloadOnline(song: OnlineSong) {
        val context = getApplication<Application>()
        Downloads.enqueue(context, song.toDownloadTrack())
        // Si ya estaba descargada, no hay nada que mantener vivo.
        startDownloadService()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun toggleFavorite(song: Song) {
        register(song)
        UserLists.toggleFavorite(song)
    }

    /** Los temas que no son de la biblioteca hay que recordarlos para poder dibujarlos. */
    private fun register(song: Song) {
        if (song.id < 0) _onlineSongs.update { known -> known + (song.id to song) }
    }

    fun addToQueue(song: Song) {
        val c = controller ?: return
        register(song)
        if (c.mediaItemCount == 0) play(listOf(song), 0) else c.addMediaItem(song.toMediaItem())
    }

    fun createPlaylist(name: String, first: Song? = null) {
        first?.let(::register)
        UserLists.createPlaylist(name, first)
    }

    fun addToPlaylist(playlist: Playlist, song: Song) {
        register(song)
        UserLists.addToPlaylist(playlist.id, song)
    }

    fun deletePlaylist(id: String) = UserLists.deletePlaylist(id)

    fun removeFromPlaylist(id: String, songId: Long) = UserLists.removeFromPlaylist(id, songId)

    /** La cola entera pasa a ser una playlist propia. */
    fun saveQueueAsPlaylist(name: String) {
        val c = controller ?: return
        val songs = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).toSong() }
        songs.forEach(::register)
        UserLists.createPlaylist(name, songs)
    }

    /** Deja solo el tema que suena. */
    fun clearQueue() {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        if (index < c.mediaItemCount - 1) c.removeMediaItems(index + 1, c.mediaItemCount)
        if (index > 0) c.removeMediaItems(0, index)
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        sync()
    }

    fun setSleep(minutes: Int?, afterTrack: Boolean = false) {
        com.droxm.musica.playback.Crossfader.hold = afterTrack
        sleepJob?.cancel()
        when {
            afterTrack -> _sleep.value = SleepState(afterTrack = true)
            minutes == null -> _sleep.value = SleepState()
            else -> {
                _sleep.value = SleepState(endsAt = System.currentTimeMillis() + minutes * 60_000L)
                sleepJob = viewModelScope.launch {
                    delay(minutes * 60_000L)
                    controller?.pause()
                    _sleep.value = SleepState()
                }
            }
        }
    }

    /** Busca la letra del tema en las fuentes activas (ver Ajustes → Letras). */
    fun loadLyrics(song: Song) {
        if (_lyrics.value.songId == song.id) return
        fetchLyrics(song, null)
    }

    private fun fetchLyrics(song: Song, forced: String?) {
        lyricsJob?.cancel()
        _lyrics.value = LyricsState(song.id, loading = true, forced = forced)
        val online = song.id < 0
        val track = LyricsTrack(
            key = if (online) song.uri.lastPathSegment.orEmpty() else "${song.title}|${song.artist}",
            title = song.title,
            artist = song.artist,
            album = song.album.takeIf { it != "Online" }.orEmpty(),
            durationMs = song.durationMs.takeIf { it > 0 } ?: controller?.duration?.takeIf { it > 0 } ?: 0L,
            videoId = if (online) song.uri.lastPathSegment else null,
        )
        lyricsJob = viewModelScope.launch {
            val result = runCatching {
                if (forced == null) Lyrics.repository.find(track)
                else Lyrics.all.firstOrNull { it.id == forced }?.let { provider ->
                    kotlinx.coroutines.withTimeout(9_000) { provider.search(track) }
                }?.takeIf { it.lines.isNotEmpty() }
            }.getOrNull()
            _lyrics.value = LyricsState(song.id, false, result, forced)
            refreshExtras()
        }
    }

    fun toggleTranslation() {
        _extras.update { it.copy(translate = !it.translate, error = null) }
        refreshExtras()
    }

    fun toggleRoman() {
        _extras.update { it.copy(roman = !it.roman, error = null) }
        refreshExtras()
    }

    /** Pide lo que falta (traducción o letras latinas) para la letra que está abierta. */
    private fun refreshExtras() {
        val result = _lyrics.value.result ?: return
        val now = _extras.value
        val fresh = now.source === result
        val needT = now.translate && !(fresh && now.translation != null)
        val needR = now.roman && !(fresh && now.romanText != null)
        if (!needT && !needR) return
        extrasJob?.cancel()
        _extras.update {
            if (fresh) it.copy(busy = true, error = null)
            else it.copy(source = result, translation = null, romanText = null, busy = true, error = null)
        }
        val target = I18n.language
        extrasJob = viewModelScope.launch {
            val texts = result.lines.map { it.text }
            var failed = false
            if (needT) {
                val t = runCatching { com.droxm.musica.data.lyrics.LyricsTranslate.translate(texts, target) }.getOrNull()
                if (t == null) failed = true
                _extras.update { if (it.source === result) it.copy(translation = t) else it }
            }
            if (needR) {
                val r = runCatching { com.droxm.musica.data.lyrics.LyricsTranslate.romanize(texts) }.getOrNull()
                _extras.update { if (it.source === result) it.copy(romanText = r) else it }
            }
            _extras.update {
                if (it.source !== result) it
                else it.copy(busy = false, error = if (failed) tr("No pude traducir: sin conexión o sin respuesta") else null)
            }
        }
    }

    /** Pide la letra a una fuente puntual (o null para volver al automático) solo para este tema. */
    fun chooseLyricsSource(song: Song, providerId: String?) = fetchLyrics(song, providerId)

    fun retryLyrics(song: Song) = fetchLyrics(song, _lyrics.value.forced)

    fun clearPlayHistory() {
        historyStore.save(emptyList())
        _library.update { it.copy(history = emptyList()) }
    }

    /** Cambia el idioma de la app; lo guardado del catálogo estaba en el anterior. */
    fun setLanguage(code: String) {
        I18n.choose(code)
        Catalog.clearCache()
        refreshCatalog()
    }

    /** Vuelve a pedir lo que depende de la preferencia de ocultar videos. */
    fun refreshCatalog() {
        catalog.reset()
        catalog.loadHome()
        catalog.loadExplore()
    }

    fun clearCaches() {
        images.diskCache?.clear()
        images.memoryCache?.clear()
        Catalog.clearCache()
    }

    fun refreshOffline() {
        viewModelScope.launch {
            val state = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val context = getApplication<Application>()
                val cached = com.droxm.musica.data.OfflineIndex.load(context)
                // Primero lo descargado (si el archivo sigue ahí), después lo que quedó en caché.
                val downloaded = com.droxm.musica.data.OfflineLists.state.value.songs.filter { (videoId, _) ->
                    Downloads.savedUri(videoId)
                        ?.let { com.droxm.musica.download.DownloadStore.exists(context, Uri.parse(it)) } == true
                }.values
                cached.copy(songs = (downloaded + cached.songs).distinctBy { it.id })
            }
            _offline.value = state
            // Para que el reproductor pueda dibujar el tema actual aunque venga de acá.
            _onlineSongs.update { known -> known + state.songs.associateBy { it.id } }
        }
    }

    fun clearOffline() {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.droxm.musica.data.OfflineIndex.clear(getApplication())
            }
            refreshOffline()
        }
    }

    fun cacheBytes(): Long = (images.diskCache?.size ?: 0L) + Catalog.cacheBytes()

    /** Pasa un resultado online a [Song], para usarlo en el menú y en la cola. */
    fun asSong(result: OnlineSong): Song = result.toSong()

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
    }

    private fun OnlineSong.toDownloadTrack(): DownloadTrack = DownloadTrack(
        videoId = videoId,
        title = title,
        artist = artistName,
        album = album,
        thumbnailUrl = artworkUrl,
    )
}
