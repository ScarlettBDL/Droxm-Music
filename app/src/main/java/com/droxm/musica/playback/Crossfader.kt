package com.droxm.musica.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.droxm.musica.data.PlayLog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Funde el final de un tema con el principio del siguiente.
 *
 * Un ExoPlayer solo no puede mezclar dos temas, así que unos segundos antes se prepara un
 * segundo reproductor con la cola del tema actual. Al llegar el momento, ese sigue con el que
 * termina (bajando) y el principal salta al siguiente (subiendo): la notificación y la app
 * siempre miran al principal.
 */
class Crossfader(
    private val player: ExoPlayer,
    private val createTail: () -> ExoPlayer,
    private val seconds: () -> Int,
) {
    private var tail: ExoPlayer? = null
    private var tailItem: String? = null
    private var fadeStartedAt = 0L
    private var fadeMs = 0L
    private var played = 0L
    private var expected: String? = null

    fun start(scope: CoroutineScope) {
        scope.launch {
            while (isActive) {
                step()
                delay(if (tail == null) 500L else 60L)
            }
        }
    }

    private fun step() {
        if (fadeStartedAt > 0L) fade() else watch()
    }

    /** Espera a que el tema se acerque al final. */
    private fun watch() {
        val length = seconds() * 1000L
        val item = player.currentMediaItem
        val duration = player.duration
        if (hold || length <= 0 || item == null || duration == C.TIME_UNSET || duration < length * 3 ||
            !player.isPlaying || player.repeatMode == Player.REPEAT_MODE_ONE || !player.hasNextMediaItem()
        ) {
            release()
            return
        }
        val from = duration - length
        val position = player.currentPosition
        if (tail != null && tailItem != item.mediaId) release()
        // Muy lejos todavía, o el usuario saltó más allá del punto: que termine solo.
        if (position < from - PREPARE_MS || position > from + LATE_MS) {
            release()
            return
        }
        val ready = tail ?: prepare(item, from)
        if (position >= from && ready.playbackState == Player.STATE_READY) {
            expected = player.getMediaItemAt(player.nextMediaItemIndex).mediaId
            fadeMs = length
            played = 0L
            fadeStartedAt = System.currentTimeMillis()
            ready.playbackParameters = player.playbackParameters
            ready.play()
            player.volume = 0f
            player.seekToNextMediaItem()
        }
    }

    private fun prepare(item: MediaItem, from: Long): ExoPlayer {
        val next = createTail()
        next.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                PlayLog.w("fundido", "falló: ${error.errorCodeName}")
                stop()
            }
        })
        next.setMediaItem(item, from)
        next.playWhenReady = false
        next.prepare()
        tail = next
        tailItem = item.mediaId
        return next
    }

    private fun fade() {
        val ending = tail ?: return stop()
        // Pausa, salto o cambio de tema en el medio: se corta el fundido.
        if (!player.playWhenReady || player.currentMediaItem?.mediaId != expected) return stop()
        // Mientras el siguiente todavía carga, el que termina sigue a todo volumen.
        if (!player.isPlaying) {
            if (System.currentTimeMillis() - fadeStartedAt > fadeMs) stop()
            return
        }
        played = player.currentPosition
        val progress = (played.toFloat() / fadeMs).coerceIn(0f, 1f)
        if (progress >= 1f || ending.playbackState == Player.STATE_ENDED && progress > 0.5f) return stop()
        val angle = progress * (PI.toFloat() / 2)
        // Curvas de igual potencia: el volumen total no se hunde en el medio.
        player.volume = sin(angle)
        ending.volume = cos(angle)
    }

    /** Vuelve todo a la normalidad. */
    fun stop() {
        fadeStartedAt = 0L
        expected = null
        player.volume = 1f
        release()
    }

    private fun release() {
        tail?.release()
        tail = null
        tailItem = null
    }

    companion object {
        /** El temporizador "al terminar la canción" necesita oírla entera: no se funde. */
        @Volatile
        var hold = false


        /** Cuánto antes del fundido se prepara el segundo reproductor. */
        private const val PREPARE_MS = 6_000L

        /** Si ya se pasó por más de esto del punto de inicio, no se funde. */
        private const val LATE_MS = 1_500L
    }
}
