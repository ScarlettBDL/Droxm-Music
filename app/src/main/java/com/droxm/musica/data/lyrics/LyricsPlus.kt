package com.droxm.musica.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import org.json.JSONObject

/** Servidores espejo de LyricsPlus. Configurables; el que funcionó por última vez se prueba primero. */
object LyricsPlusConfig {
    @Volatile
    var mirrors: List<String> = listOf(
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus.binimum.org",
        "https://lyricsplus-seven.vercel.app",
    )

    @Volatile
    var sources = "apple,lyricsplus,musixmatch,spotify,musixmatch-word"

    @Volatile
    internal var lastGood: String? = null

    /** Los espejos con el último que funcionó primero. */
    fun ordered(): List<String> {
        val all = mirrors
        val last = lastGood
        return if (last != null && last in all) listOf(last) + all.filter { it != last } else all
    }
}

/** LyricsPlus: agrega Apple Music, QQ Music y Musixmatch; puede dar tiempos por sílaba. Sin verificar contra el servicio real. */
class LyricsPlusProvider : LyricsProvider {
    override val id = "lyricsplus"
    override val name = "LyricsPlus"
    override val description = "Agrega varios catálogos, con tiempos por sílaba cuando hay"
    override val wordSync = true

    override suspend fun search(track: LyricsTrack): LyricsResult? = coroutineScope {
        val path = buildString {
            append("/v2/lyrics/get?title=").append(enc(cleanTitle(track.title)))
            append("&artist=").append(enc(track.artist))
            if (track.album.isNotBlank()) append("&album=").append(enc(track.album))
            if (track.durationMs > 0) append("&duration=").append(track.durationMs / 1000)
            append("&source=").append(enc(LyricsPlusConfig.sources))
        }
        // Todos los espejos a la vez; gana el primero que traiga letra usable, no la primera respuesta HTTP.
        val jobs = LyricsPlusConfig.ordered().map { mirror ->
            mirror to async(Dispatchers.IO) {
                try {
                    LyricsHttp.get(mirror + path)?.let { LyricsPlusJson.parse(name, it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        }
        val winner = firstUsable(jobs.map { it.second })
        if (winner != null) {
            jobs.firstOrNull { it.second === winner.first }?.let { LyricsPlusConfig.lastGood = it.first }
            jobs.forEach { it.second.cancel() }
        }
        winner?.second
    }
}

/** Espera varios resultados a la vez y devuelve el primero que no sea nulo (con quién lo dio). */
internal suspend fun <T : Any> firstUsable(jobs: List<Deferred<T?>>): Pair<Deferred<T?>, T>? {
    val pending = jobs.toMutableList()
    while (pending.isNotEmpty()) {
        val (done, value) = select<Pair<Deferred<T?>, T?>> {
            pending.forEach { job -> job.onAwait { job to it } }
        }
        pending.remove(done)
        if (value != null) return done to value
    }
    return null
}

object LyricsPlusJson {
    fun parse(source: String, body: String): LyricsResult? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val array = root.optJSONArray("lyrics") ?: return null
        val singers = mutableListOf<String>()
        val lines = mutableListOf<LyricLine>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val time = item.optLong("time", -1)
            if (time < 0) continue
            val duration = item.optLong("duration", 0)
            val syllabus = item.optJSONArray("syllabus")
            val syllables = mutableListOf<Syl>()
            val backSyllables = mutableListOf<Syl>()
            // Algunas fuentes marcan como "de fondo" la línea entera o ciertas sílabas.
            val wholeBacking = item.optBoolean("isBackground", false) || item.optBoolean("background", false)
            if (syllabus != null) {
                for (j in 0 until syllabus.length()) {
                    val s = syllabus.optJSONObject(j) ?: continue
                    val start = s.optLong("time", time)
                    val syl = Syl(s.optString("text"), start, if (s.has("duration")) start + s.optLong("duration") else null)
                    if (!wholeBacking && (s.optBoolean("isBackground", false) || s.optBoolean("background", false))) backSyllables += syl
                    else syllables += syl
                }
            }
            val words = Syllables.combine(syllables)
            val text = if (words.isNotEmpty()) Syllables.lineText(words) else item.optString("text").replace('\n', ' ').trim()
            val singer = item.optJSONObject("element")?.optString("singer")?.takeIf { it.isNotBlank() }
            if (singer != null && singer !in singers) singers += singer
            val alignment = if (singer != null && singers.indexOf(singer) > 0) Alignment.OTHER else Alignment.MAIN
            if (text.isNotBlank()) {
                lines += LyricLine(time, text, words, if (duration > 0) time + duration else null, alignment, backing = wholeBacking)
            }
            if (backSyllables.isNotEmpty()) {
                val bgWords = Syllables.combine(backSyllables)
                val bgText = Syllables.lineText(bgWords).removePrefix("(").removeSuffix(")").trim()
                if (bgText.isNotEmpty()) {
                    lines += LyricLine(backSyllables.first().startMs, bgText, bgWords, bgWords.lastOrNull()?.endMs, alignment, backing = true)
                }
            }
        }
        if (lines.isEmpty()) return null
        // Sin ningún tiempo real no hay sincronización que mostrar: se entrega como texto.
        if (lines.none { it.timeMs > 0 }) return LyricsResult(source, lines, Sync.NONE)
        val sorted = lines.sortedBy { it.timeMs }
        val sync = if (sorted.any { it.words.isNotEmpty() }) Sync.WORD else Sync.LINE
        return LyricsResult(source, if (sync == Sync.WORD) BackingVocals.byOverlap(sorted) else sorted, sync)
    }
}
