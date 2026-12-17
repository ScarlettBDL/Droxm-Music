package com.droxm.musica.data.lyrics

/** Detección de coros cuando la fuente no los marca ni los pone entre paréntesis. */
object BackingVocals {
    /**
     * Con tiempos por palabra, una línea que empieza mientras la anterior (de la misma voz) todavía
     * se canta, y que no se extiende mucho más allá, suena a la vez que ella: es un coro.
     * Las segundas voces de un dúo (otra alineación) se dejan como están.
     */
    fun byOverlap(lines: List<LyricLine>): List<LyricLine> {
        var main: LyricLine? = null
        var mainEnd = 0L
        return lines.map { line ->
            val previous = main
            val words = line.words
            val overlaps = previous != null && !line.backing && words.isNotEmpty() &&
                line.alignment == previous.alignment &&
                line.timeMs >= previous.timeMs &&
                line.timeMs < mainEnd - OVERLAP_MS &&
                (words.lastOrNull()?.endMs ?: (line.timeMs + 1_000)) <= mainEnd + TAIL_MS
            if (overlaps) {
                LyricLine(line.timeMs, line.text.removePrefix("(").removeSuffix(")").trim(), words, line.sungUntilMs, line.alignment, backing = true)
            } else {
                if (!line.backing) {
                    main = line
                    mainEnd = line.sungUntilMs ?: line.words.lastOrNull()?.endMs ?: line.timeMs
                }
                line
            }
        }
    }

    private const val OVERLAP_MS = 300L
    private const val TAIL_MS = 1_500L
}
