// Adaptado de BitChord (https://github.com/kushagrasinghx/BitChord, commit 2135620), GPL-3.0.
package com.droxm.musica.download

/**
 * Campo propio para las letras con tiempos (formato A2), guardado al lado del
 * campo estándar. Se conserva el nombre original para poder leer archivos que
 * ya lo tengan.
 */
const val WORD_LYRICS_FIELD = "BITCHORD_LYRICS"

/** Lo que [MediaTagger] puede incrustar como letras. */
internal object LyricsTag {
    class Embeddable(val plain: String?, val enhanced: String?)
}
