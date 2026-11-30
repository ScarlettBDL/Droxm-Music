package com.droxm.musica.data

import com.droxm.musica.auth.AuthStore
import com.droxm.musica.auth.Session
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class OnlineSong(
    val videoId: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
)

/** Búsqueda (con o sin cuenta) en la API interna de YouTube Music. No es oficial: puede cambiar sin aviso. */
object YouTubeMusic {
    private const val ORIGIN = "https://music.youtube.com"
    private const val API = "$ORIGIN/youtubei/v1/"
    /** Filtro "Canciones". */
    private const val SONGS_FILTER = "EgWKAQIIAWoMEA4QChADEAQQCRAF"

    private class HttpError(val code: Int) : IOException("HTTP $code")

    suspend fun searchSongs(query: String, session: Session?): List<OnlineSong> =
        withContext(Dispatchers.IO) {
            fun search(auth: Session?): List<OnlineSong> {
                val body = baseBody(auth).put("query", query).put("params", SONGS_FILTER)
                return parse(JSONObject(post("search", body, auth)))
            }
            try {
                search(session)
            } catch (e: HttpError) {
                // Con la sesión vencida igual se puede buscar sin cuenta.
                if (session != null && (e.code == 401 || e.code == 403)) search(null) else throw e
            }
        }

    /** Sirve para comprobar que la sesión funciona antes de guardarla. */
    suspend fun accountName(session: Session): String = withContext(Dispatchers.IO) {
        val response = JSONObject(post("account/account_menu", baseBody(session), session))
        val headers = mutableListOf<JSONObject>()
        collect(response, "activeAccountHeaderRenderer", headers)
        headers.firstOrNull()?.optJSONObject("accountName")?.optJSONArray("runs")
            ?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
            ?: throw IOException("YouTube no reconoció la sesión")
    }

    private fun baseBody(session: Session?): JSONObject {
        val version = SimpleDateFormat("yyyyMMdd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", "1.$version.01.00")
            .put("hl", Locale.getDefault().language.ifEmpty { "es" })
            .put("gl", Locale.getDefault().country.takeIf { it.length == 2 } ?: "AR")
        val context = JSONObject().put("client", client)
        session?.dataSyncId?.let { context.put("user", JSONObject().put("onBehalfOfUser", it)) }
        return JSONObject().put("context", context)
    }

    private fun post(path: String, body: JSONObject, session: Session?): String {
        val connection = URL("$API$path?prettyPrint=false").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            // La cookie no tiene que viajar a otro lado que no sea esta dirección.
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Origin", ORIGIN)
            if (session != null) {
                connection.setRequestProperty("Cookie", session.cookie)
                connection.setRequestProperty("X-Goog-AuthUser", session.authUser ?: "0")
                AuthStore.authorization(session.cookie, ORIGIN)
                    ?.let { connection.setRequestProperty("Authorization", it) }
            }
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpError(code)
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * La respuesta viene muy anidada y la envoltura cambia seguido, así que se buscan
     * los renderers de cada fila a cualquier profundidad.
     */
    private fun parse(root: JSONObject): List<OnlineSong> {
        val rows = mutableListOf<JSONObject>()
        collect(root, "musicResponsiveListItemRenderer", rows)
        return rows.mapNotNull(::toSong).distinctBy { it.videoId }
    }

    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> node.keys().forEach { name ->
                val child = node.opt(name)
                if (name == key && child is JSONObject) out.add(child) else collect(child, key, out)
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }

    private fun toSong(row: JSONObject): OnlineSong? {
        val videoId = row.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
        if (videoId.isEmpty()) return null
        val title = columnText(row, 0).ifEmpty { return null }
        val thumbnails = row.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val artwork = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url")
        // La miniatura más grande que viene es de 120 px; se pide una más nítida.
        val sharp = artwork?.replace("=w120-h120", "=w226-h226")?.takeIf { it.isNotEmpty() }
        return OnlineSong(videoId, title, columnText(row, 1), sharp)
    }

    private fun columnText(row: JSONObject, index: Int): String {
        val runs = row.optJSONArray("flexColumns")
            ?.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs") ?: return ""
        return (0 until runs.length()).joinToString("") {
            runs.optJSONObject(it)?.optString("text").orEmpty()
        }
    }
}
