package com.droxm.musica.data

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

/** Búsqueda sin cuenta en la API interna de YouTube Music. No es oficial: puede cambiar sin aviso. */
object YouTubeMusic {
    private const val ENDPOINT = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    /** Filtro "Canciones". */
    private const val SONGS_FILTER = "EgWKAQIIAWoMEA4QChADEAQQCRAF"

    suspend fun searchSongs(query: String): List<OnlineSong> = withContext(Dispatchers.IO) {
        parse(JSONObject(post(requestBody(query))))
    }

    private fun requestBody(query: String): String {
        val version = SimpleDateFormat("yyyyMMdd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", "1.$version.01.00")
            .put("hl", Locale.getDefault().language.ifEmpty { "es" })
            .put("gl", Locale.getDefault().country.takeIf { it.length == 2 } ?: "AR")
        return JSONObject()
            .put("context", JSONObject().put("client", client))
            .put("query", query)
            .put("params", SONGS_FILTER)
            .toString()
    }

    private fun post(body: String): String {
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Origin", "https://music.youtube.com")
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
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
