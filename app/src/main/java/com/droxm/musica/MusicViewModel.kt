package com.droxm.musica

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.droxm.musica.data.Favorites
import com.droxm.musica.data.LocalLibrary
import com.droxm.musica.data.Song
import com.droxm.musica.playback.PlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val currentId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
)

data class LibraryState(
    val loading: Boolean = true,
    val songs: List<Song> = emptyList(),
    val favorites: Set<Long> = emptySet(),
    val error: String? = null,
)

class MusicViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = LocalLibrary(app)
    private val favoriteStore = Favorites(app)

    private val _library = MutableStateFlow(LibraryState(favorites = favoriteStore.load()))
    val library = _library.asStateFlow()
    private val _player = MutableStateFlow(PlayerState())
    val player = _player.asStateFlow()

    private var controller: MediaController? = null
    private val controllerFuture = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync()
    }

    init {
        controllerFuture.addListener({
            runCatching { controllerFuture.get() }
                .onSuccess {
                    controller = it
                    it.addListener(listener)
                    sync()
                }
                .onFailure { e -> _library.update { it.copy(error = "No se pudo iniciar el reproductor: ${e.message}") } }
        }, ContextCompat.getMainExecutor(app))

        viewModelScope.launch {
            while (isActive) {
                if (controller?.isPlaying == true) sync()
                delay(500)
            }
        }
    }

    private fun sync() {
        val c = controller ?: return
        _player.value = PlayerState(
            currentId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0), // TIME_UNSET es negativo
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
        )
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
        c.setMediaItems(queue.map { it.toMediaItem() }, index, 0L)
        c.prepare()
        c.play()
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

    fun toggleFavorite(id: Long) {
        _library.update {
            it.copy(favorites = if (id in it.favorites) it.favorites - id else it.favorites + id)
        }
        favoriteStore.save(_library.value.favorites)
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
    }

    private fun Song.toMediaItem() = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artwork)
                .build()
        )
        .build()
}
