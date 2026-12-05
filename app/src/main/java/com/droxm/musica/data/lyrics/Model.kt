package com.droxm.musica.data.lyrics

/** Qué tan fina es la sincronización de una letra. */
enum class Sync { NONE, LINE, WORD }

enum class Alignment { MAIN, OTHER }

class LyricWord(val text: String, val startMs: Long, val endMs: Long? = null)

class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val sungUntilMs: Long? = null,
    val alignment: Alignment = Alignment.MAIN,
)

class LyricsResult(val source: String, val lines: List<LyricLine>, val sync: Sync)

/** Lo que se sabe de la grabación a la que se le busca letra. */
class LyricsTrack(
    val key: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0,
    /** Identificador de YouTube, si la canción viene de ahí. */
    val videoId: String? = null,
    val isrc: String? = null,
)

/** Cada fuente de letras implementa esto; el repositorio no sabe nada de sus detalles. */
interface LyricsProvider {
    val id: String
    val name: String
    val description: String
    /** Si puede entregar tiempos por palabra o sílaba (y no solo por línea). */
    val wordSync: Boolean
    /** Devuelve null si no tiene la letra; los errores los maneja el repositorio. */
    suspend fun search(track: LyricsTrack): LyricsResult?
}
