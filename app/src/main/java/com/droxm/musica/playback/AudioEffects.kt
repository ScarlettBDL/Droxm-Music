package com.droxm.musica.playback

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.AudioEffect

/**
 * Sesión de audio fija de la app. Anunciarla deja que los efectos del teléfono (ecualizador,
 * Dolby Atmos y similares) se enganchen a lo que suena.
 */
object AudioEffects {
    private var id = 0

    fun sessionId(context: Context): Int {
        if (id <= 0) id = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        return id
    }

    fun open(context: Context) = announce(context, AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)

    fun close(context: Context) = announce(context, AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)

    private fun announce(context: Context, action: String) = context.sendBroadcast(extras(context, Intent(action)))

    /** El panel de ecualizador o efectos que traiga el teléfono. */
    fun panel(context: Context): Intent =
        extras(context, Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL))

    private fun extras(context: Context, intent: Intent) = intent
        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId(context))
        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
}
