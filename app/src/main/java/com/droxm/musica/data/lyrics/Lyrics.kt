package com.droxm.musica.data.lyrics

import com.droxm.musica.auth.Session
import com.droxm.musica.data.Prefs

/** Catálogo de fuentes de letras y la configuración efectiva (orden y activación). */
object Lyrics {
    private var session: () -> Session? = { null }

    /** Todas las fuentes que existen. Agregar una nueva es registrarla acá. */
    private val catalog: List<LyricsProvider> by lazy {
        listOf(LrcLibProvider(), YouTubeMusicLyricsProvider { session() })
    }

    val all: List<LyricsProvider> get() = catalog

    fun init(session: () -> Session?) {
        this.session = session
    }

    /** Fuentes activas, en el orden que eligió el usuario. */
    fun effective(): List<LyricsProvider> {
        val disabled = Prefs.lyricsDisabled.value
        return ordered().filter { it.id !in disabled }
    }

    /** Todas las fuentes en el orden del usuario; las nuevas van al final respetando el orden de fábrica. */
    fun ordered(): List<LyricsProvider> {
        val saved = Prefs.lyricsOrder.value
        val known = catalog.associateBy { it.id }
        val byUser = saved.mapNotNull { known[it] }
        return byUser + catalog.filter { it.id !in saved }
    }

    val repository: LyricsRepository by lazy {
        LyricsRepository({ effective() }, { Prefs.lyricsAdvanced.value })
    }
}
