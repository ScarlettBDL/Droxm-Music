package com.droxm.musica.data.lyrics

import com.droxm.musica.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/**
 * Traducción y paso a letras latinas de una letra entera.
 * Usa el endpoint web de Google Translate (sin clave, no oficial): se manda la letra de una vez
 * y se cuentan las líneas de vuelta; si no coinciden, se pide línea por línea.
 * La traducción conserva los tiempos de cada línea original (ver [timed]).
 */
object LyricsTranslate {
    private val client = Http.client.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private class Answer(val translated: String, val roman: String?)

    /** Lo que Google devuelve para [text]: la traducción y la transliteración del original. */
    private suspend fun ask(text: String, target: String): Answer? = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("client", "gtx").add("sl", "auto").add("tl", target)
                .add("dt", "t").add("dt", "rm").add("q", text)
                .build()
            val request = Request.Builder().url("https://translate.googleapis.com/translate_a/single")
                .header("User-Agent", LyricsHttp.USER_AGENT).post(body).build()
            val json = client.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                r.body?.string()
            } ?: return@runCatching null
            val segments = JSONArray(json).optJSONArray(0) ?: return@runCatching null
            val translated = StringBuilder()
            var roman: String? = null
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                if (!seg.isNull(0)) translated.append(seg.optString(0))
                // El tramo sin texto lleva la transliteración del original en la posición 3.
                if (seg.isNull(0) && !seg.isNull(3)) roman = (roman ?: "") + seg.optString(3)
            }
            Answer(translated.toString(), roman)
        }.getOrNull()
    }

    /** Pide todas las líneas juntas; devuelve una lista alineada o null si no se pudo alinear. */
    private suspend fun batch(lines: List<String>, target: String): Pair<List<String>?, List<String>?>? {
        val answer = ask(lines.joinToString("\n"), target) ?: return null
        val t = answer.translated.trimEnd('\n').split("\n").takeIf { it.size == lines.size }
        val r = answer.roman?.trimEnd('\n')?.split("\n")?.takeIf { it.size == lines.size }
        return t to r
    }

    private suspend fun perLine(lines: List<String>, target: String): List<Answer?> = coroutineScope {
        val gate = Semaphore(6)
        lines.map { line -> async { gate.withPermit { ask(line, target) } } }.awaitAll()
    }

    /** Traducción de cada línea (null si falló); las líneas vacías quedan vacías. */
    suspend fun translate(lines: List<String>, target: String): List<String>? {
        val idx = lines.indices.filter { lines[it].isNotBlank() }
        if (idx.isEmpty()) return null
        val src = idx.map { lines[it].trim() }
        val aligned = batch(src, target)?.first
            ?: perLine(src, target).let { answers ->
                if (answers.all { it == null }) return null
                answers.mapIndexed { i, a -> a?.translated?.trim()?.ifBlank { null } ?: src[i] }
            }
        val out = MutableList(lines.size) { "" }
        idx.forEachIndexed { k, i -> out[i] = aligned[k].trim() }
        return out
    }

    /** Las líneas pasadas a caracteres latinos (japonés → rōmaji, cirílico → latino, etc.). */
    suspend fun romanize(lines: List<String>): List<String> {
        val idx = lines.indices.filter { lines[it].isNotBlank() && !isLatin(lines[it]) }
        val out = lines.toMutableList()
        if (idx.isEmpty()) return out
        val src = idx.map { lines[it].trim() }
        // Con Google se leen bien los kanji del japonés; sin conexión alcanza ICU (Han → pinyin).
        val fromGoogle = batch(src, "en")?.second
            ?: perLine(src, "en").takeIf { a -> a.any { it?.roman != null } }
                ?.mapIndexed { i, a -> a?.roman?.trim()?.ifBlank { null } ?: icu(src[i]) }
        idx.forEachIndexed { k, i -> out[i] = fromGoogle?.get(k)?.trim()?.ifBlank { null } ?: icu(src[k]) }
        return out
    }

    private fun icu(text: String): String = runCatching {
        android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(text)
    }.getOrDefault(text)

    fun isLatin(text: String): Boolean = text.codePoints().toArray().all { cp ->
        !Character.isLetter(cp) || Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN
    }

    /** Si hay algo para pasar a latino. */
    fun needsRoman(lines: List<String>) = lines.any { it.isNotBlank() && !isLatin(it) }

    /**
     * Convierte [texts] (uno por línea de [source]) en líneas con los mismos tiempos.
     * Las letras con tiempos reciben palabras repartidas en el tramo de cada línea, en proporción
     * al largo, para que se puedan pintar igual que las originales.
     */
    fun timed(source: LyricsResult, texts: List<String>): List<LyricLine> =
        source.lines.mapIndexed { i, line ->
            val text = texts.getOrNull(i)?.takeIf { it.isNotBlank() } ?: line.text
            val words = if (source.sync != Sync.NONE && text.isNotBlank()) {
                val start = line.timeMs
                val end = line.sungUntilMs
                    ?: source.lines.drop(i + 1).firstOrNull { it.text.isNotBlank() }?.timeMs?.minus(80)
                    ?: (start + 4_000)
                spread(text, start, end.coerceAtLeast(start + 400).coerceAtMost(start + 12_000))
            } else emptyList()
            LyricLine(line.timeMs, text, words, line.sungUntilMs, line.alignment, line.backing)
        }

    private fun spread(text: String, start: Long, end: Long): List<LyricWord> {
        val tokens = Regex("""\S+\s*""").findAll(text).map { it.value }.toList()
        if (tokens.isEmpty()) return emptyList()
        val total = tokens.sumOf { it.trim().length.coerceAtLeast(1) }.toDouble()
        var acc = 0.0
        return tokens.map { token ->
            val from = start + ((end - start) * acc / total).toLong()
            acc += token.trim().length.coerceAtLeast(1)
            val to = start + ((end - start) * acc / total).toLong()
            LyricWord(token, from, to)
        }
    }
}
