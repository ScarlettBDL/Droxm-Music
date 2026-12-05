package com.droxm.musica.data.lyrics

/** Lee letras en formato LRC (con tiempos por línea y, si los trae, por palabra). */
object Lrc {
    private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val OFFSET = Regex("""\[offset:\s*(-?\d+)\s*]""", RegexOption.IGNORE_CASE)

    private fun millis(min: String, sec: String, frac: String): Long {
        val fraction = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return min.toLong() * 60_000 + sec.toLong() * 1000 + fraction
    }

    /** Devuelve las líneas ordenadas; vacío si el texto no trae ningún tiempo. */
    fun parse(text: String): List<LyricLine> {
        val offset = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val lines = mutableListOf<LyricLine>()
        for (raw in text.lineSequence()) {
            val stamps = STAMP.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val body = raw.substring(stamps.last().range.last + 1)
            val words = parseWords(body)
            val plain = WORD.replace(body, "").trim()
            if (plain.isEmpty()) continue
            for (stamp in stamps) {
                val (m, s, f) = stamp.destructured
                val start = (millis(m, s, f) - offset).coerceAtLeast(0)
                lines += LyricLine(start, plain, words)
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun parseWords(body: String): List<LyricWord> {
        val tags = WORD.findAll(body).toList()
        if (tags.isEmpty()) return emptyList()
        val words = mutableListOf<LyricWord>()
        tags.forEachIndexed { i, tag ->
            val end = if (i + 1 < tags.size) tags[i + 1].range.first else body.length
            val chunk = body.substring(tag.range.last + 1, end)
            if (chunk.isBlank()) return@forEachIndexed
            val (m, s, f) = tag.destructured
            val start = millis(m, s, f)
            val next = tags.getOrNull(i + 1)?.destructured?.let { (m2, s2, f2) -> millis(m2, s2, f2) }
            words += LyricWord(chunk, start, next)
        }
        return words
    }

    /** Convierte texto sin tiempos en líneas sueltas, sin inventar sincronización. */
    fun plain(text: String): List<LyricLine> =
        text.lineSequence().map { it.trimEnd() }
            .map { LyricLine(0, it) }
            .toList()
            .dropWhile { it.text.isBlank() }
            .dropLastWhile { it.text.isBlank() }
}
