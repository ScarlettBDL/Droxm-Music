package com.droxm.musica.data.lyrics

/** Un fragmento temporizado tal como lo entrega la fuente (puede ser una sílaba o una palabra). */
class Syl(val text: String, val startMs: Long, val endMs: Long?)

object Syllables {
    /**
     * Junta sílabas en palabras. Respeta los espacios de la fuente: una palabra termina cuando
     * un fragmento termina o el siguiente empieza con un espacio; no se parte por cada marca de tiempo.
     * Cada palabra conserva el inicio de su primera sílaba y el final de su última.
     */
    fun combine(syllables: List<Syl>): List<LyricWord> {
        val words = mutableListOf<LyricWord>()
        var text = StringBuilder()
        var start = 0L
        var end: Long? = null

        fun flush() {
            if (text.isNotBlank()) words += LyricWord(text.toString(), start, end)
            text = StringBuilder()
            end = null
        }

        for (s in syllables) {
            val t = s.text
            if (t.isBlank()) {
                if (text.isNotEmpty()) {
                    text.append(' ')
                    flush()
                }
                continue
            }
            if (t.first().isWhitespace() && text.isNotEmpty()) {
                text.append(' ')
                flush()
            }
            if (text.isEmpty()) start = s.startMs
            text.append(t.trim())
            end = s.endMs ?: end
            if (t.last().isWhitespace()) {
                text.append(' ')
                flush()
            }
        }
        flush()
        return words
    }

    fun lineText(words: List<LyricWord>): String = words.joinToString("") { it.text }.trim()
}
