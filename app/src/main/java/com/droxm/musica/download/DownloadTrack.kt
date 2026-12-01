// Adaptado de BitChord (https://github.com/kushagrasinghx/BitChord, commit 2135620), GPL-3.0.
package com.droxm.musica.download

/** Los datos que hacen falta para descargar y etiquetar un tema online. */
data class DownloadTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
)

/** Pide la carátula a un tamaño mayor que el que trae la fila de búsqueda. */
fun DownloadTrack.artworkAt(px: Int): String? = thumbnailUrl?.artworkAt(px)

private val SIZE_HINT = Regex("""[=/-]w\d+-h\d+""")
private val SQUARE_HINT = Regex("""=s\d+""")

internal fun String.artworkAt(px: Int): String =
    replace(SIZE_HINT, "=w$px-h$px").replace(SQUARE_HINT, "=s$px")
