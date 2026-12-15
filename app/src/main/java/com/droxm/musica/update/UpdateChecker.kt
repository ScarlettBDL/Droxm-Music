package com.droxm.musica.update

import android.content.Context
import com.droxm.musica.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** La última versión publicada en GitHub. */
data class Release(val version: String, val notes: String, val pageUrl: String, val apkUrl: String?)

/** Qué pasó al buscar a mano. */
enum class CheckResult { NEWER, UP_TO_DATE, FAILED }

/**
 * Avisa de versiones nuevas: al abrir la app mira el último release de GitHub, como mucho una
 * vez cada [CHECK_EVERY_MS]. "Recordar más tarde" calla el aviso por [REMIND_MS].
 */
object UpdateChecker {
    /** El repositorio (público) donde se publican los releases. */
    const val REPO = "ScarlettBDL/Droxm-Music"

    private const val CHECK_EVERY_MS = 6 * 60 * 60 * 1000L
    private const val REMIND_MS = 12 * 60 * 60 * 1000L

    private val _available = MutableStateFlow<Release?>(null)

    /** La versión nueva que hay que mostrar; null si no hay o ya se atendió. */
    val available: StateFlow<Release?> = _available.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun installedVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()

    /** Se llama al abrir la app; no hace nada si todavía no toca. */
    suspend fun checkIfDue(context: Context, now: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        if (now < p.getLong("remindUntil", 0)) return
        if (now - p.getLong("lastCheck", 0) < CHECK_EVERY_MS) return
        check(context, now)
    }

    /** Búsqueda a pedido (Ajustes): ignora los plazos y avisa aunque se haya pospuesto. */
    suspend fun checkNow(context: Context): CheckResult {
        prefs(context).edit().remove("remindUntil").apply()
        return check(context, System.currentTimeMillis())
    }

    private suspend fun check(context: Context, now: Long): CheckResult {
        val release = runCatching { fetchLatest() }.getOrNull() ?: return CheckResult.FAILED
        prefs(context).edit().putLong("lastCheck", now).apply()
        return if (isNewer(release.version, installedVersion(context))) {
            _available.value = release
            CheckResult.NEWER
        } else {
            CheckResult.UP_TO_DATE
        }
    }

    /** Cierra el aviso y vuelve a mostrarlo pasadas 12 horas. */
    fun remindLater(context: Context, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("remindUntil", now + REMIND_MS).apply()
        _available.value = null
    }

    /** Cierra el aviso sin posponerlo (se fue a descargar). */
    fun dismiss() {
        _available.value = null
    }

    private suspend fun fetchLatest(): Release = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Droxm-Music")
            .build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("GitHub respondió ${response.code}")
            parseRelease(response.body?.string().orEmpty()) ?: error("Respuesta inesperada")
        }
    }

    /** El release que describe [json] (la respuesta de `releases/latest`), o null si no sirve. */
    fun parseRelease(json: String): Release? = runCatching {
        val o = JSONObject(json)
        val tag = o.getString("tag_name")
        val assets = o.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
            ?.optString("browser_download_url")?.takeIf { it.isNotBlank() }
        Release(
            version = tag.trim().removePrefix("v").removePrefix("V"),
            notes = plainNotes(o.optString("body")),
            pageUrl = o.optString("html_url"),
            apkUrl = apk,
        )
    }.getOrNull()

    /** ¿[latest] es posterior a [current]? Compara los números separados por puntos (1.0.1 > 1.0). */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '+').takeWhile { it.toIntOrNull() != null }.map { it.toInt() }
        val a = parts(latest)
        val b = parts(current)
        if (a.isEmpty() || b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Las notas del release sin la marca de Markdown, para mostrarlas como texto. */
    fun plainNotes(markdown: String): String = markdown.replace("\r", "").lines().joinToString("\n") { line ->
        line.trim()
            .replace(Regex("""^#{1,6}\s*"""), "")
            .replace(Regex("""^[-*+]\s+"""), "• ")
            .replace("**", "").replace("__", "").replace("`", "")
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
    }.replace(Regex("\n{3,}"), "\n\n").trim()
}
