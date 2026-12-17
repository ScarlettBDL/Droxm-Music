package com.droxm.musica.data.lyrics

/** Lee letras en formato LRC (con tiempos por línea y, si los trae, por palabra). */
object Lrc {
    private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val WHOLE_BACKING = Regex("""\(([^()]{1,60})\)""")
    private val TAIL_BACKING = Regex("""(.*\S)\s*\(([^()]{1,60})\)""")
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
        val ends = mutableListOf<Long>()
        for (raw in text.lineSequence()) {
            val stamps = STAMP.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val body = raw.substring(stamps.last().range.last + 1)
            val words = parseWords(body)
            val plain = WORD.replace(body, "").trim()
            if (plain.isEmpty()) {
                // Una línea vacía con tiempo marca dónde termina lo anterior: sirve para detectar silencios.
                for (stamp in stamps) {
                    val (m, s, f) = stamp.destructured
                    ends += (millis(m, s, f) - offset).coerceAtLeast(0)
                }
                continue
            }
            // "(coro)" solo en la línea, o al final de ella, es una voz de fondo.
            val whole = WHOLE_BACKING.matchEntire(plain)
            val tail = if (whole == null && words.isEmpty()) TAIL_BACKING.matchEntire(plain) else null
            for (stamp in stamps) {
                val (m, s, f) = stamp.destructured
                val start = (millis(m, s, f) - offset).coerceAtLeast(0)
                when {
                    whole != null && lines.any { !it.backing } -> lines += LyricLine(start, whole.groupValues[1].trim(), words, backing = true)
                    tail != null -> {
                        lines += LyricLine(start, tail.groupValues[1].trim(), words)
                        lines += LyricLine(start, tail.groupValues[2].trim(), backing = true)
                    }
                    else -> lines += LyricLine(start, plain, words)
                }
            }
        }
        val sorted = lines.sortedBy { it.timeMs }
        if (ends.isEmpty()) return sorted
        // Cada línea sin fin conocido termina en la primera marca vacía que la sigue (si es antes de la próxima línea).
        return sorted.mapIndexed { i, line ->
            if (line.backing || line.sungUntilMs != null) return@mapIndexed line
            val next = sorted.drop(i + 1).firstOrNull { !it.backing && it.timeMs > line.timeMs }?.timeMs ?: Long.MAX_VALUE
            val end = ends.filter { it > line.timeMs && it < next }.minOrNull() ?: return@mapIndexed line
            LyricLine(line.timeMs, line.text, line.words, end, line.alignment, line.backing)
        }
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
