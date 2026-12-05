package com.droxm.musica.data.lyrics

import com.droxm.musica.auth.Session
import com.droxm.musica.data.Prefs

/** Catálogo de fuentes de letras y la configuración efectiva (orden y activación). */
object Lyrics {
    private var session: () -> Session? = { null }

    /**
     * Todas las fuentes que existen, en su prioridad de fábrica. Agregar una nueva es registrarla acá.
     * Las que no se pudieron verificar o no tienen acceso legítimo quedan ocultas: no se consultan.
     */
    private val catalog: List<LyricsProvider> by lazy {
        listOf(
            UnavailableProvider("lrcred", "lrc.red", "Sin endpoint verificado"),
            UnavailableProvider("binilyrics", "BiniLyrics", "Sin endpoint verificado"),
            BetterLyricsProvider(),
            UnavailableProvider("betterlyrics-portato", "BetterLyrics Portato", "Sin endpoint verificado"),
            LyricsPlusProvider(),
            UnavailableProvider("unison", "Unison", "Sin endpoint verificado"),
            YouTubeCaptionsProvider { session() },
            YouTubeMusicLyricsProvider { session() },
            KuGouProvider(),
            LrcLibProvider(),
            UnavailableProvider("genius", "Genius", "Solo con acceso oficial; no se extrae su texto"),
        )
    }

    /** Las fuentes visibles, en el orden de fábrica. */
    val all: List<LyricsProvider> get() = catalog.filter { it.available }

    fun init(session: () -> Session?) {
        this.session = session
    }

    /** Fuentes activas, en el orden que eligió el usuario. */
    fun effective(): List<LyricsProvider> {
        val disabled = Prefs.lyricsDisabled.value
        return ordered().filter { it.id !in disabled }
    }

    /**
     * Todas las fuentes visibles en el orden del usuario. De una configuración vieja se descartan
     * las ocultas o inexistentes y las nuevas se acomodan donde les toca respecto al orden de fábrica.
     */
    fun ordered(): List<LyricsProvider> {
        val visible = all
        val byId = visible.associateBy { it.id }
        return mergeOrder(Prefs.lyricsOrder.value, visible.map { it.id }).mapNotNull { byId[it] }
    }

    val repository: LyricsRepository by lazy {
        LyricsRepository({ effective() }, { Prefs.lyricsAdvanced.value })
    }
}

/**
 * Combina el orden guardado con el de fábrica: quita lo que ya no existe y mete cada fuente nueva
 * justo después de la que la precede en el orden de fábrica.
 */
internal fun mergeOrder(saved: List<String>, defaults: List<String>): List<String> {
    val result = saved.filter { it in defaults }.distinct().toMutableList()
    defaults.forEachIndexed { index, id ->
        if (id in result) return@forEachIndexed
        val previous = (index - 1 downTo 0).map { defaults[it] }.firstOrNull { it in result }
        result.add(if (previous == null) 0 else result.indexOf(previous) + 1, id)
    }
    return result
}
