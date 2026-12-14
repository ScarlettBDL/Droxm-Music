package com.droxm.musica.data

import com.droxm.musica.i18n.I18n
import com.droxm.musica.i18n.tr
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
    val album: String? = null,
)

/** Búsqueda (con o sin cuenta) en la API interna de YouTube Music. No es oficial: puede cambiar sin aviso. */
object YouTubeMusic {
    private const val ORIGIN = "https://music.youtube.com"
    private const val API = "$ORIGIN/youtubei/v1/"

    /**
     * Identificador de visita que entrega el servidor. Hay que devolvérselo:
     * sin él, las continuaciones del inicio llegan vacías.
     */
    @Volatile
    private var visitorData: String? = null

    fun forgetVisitor() {
        visitorData = null
    }

    private class HttpError(val code: Int) : IOException("HTTP $code")

    /** Pedido genérico a InnerTube. Con la sesión vencida reintenta sin cuenta. */
    fun request(path: String, session: Session?, fill: JSONObject.() -> Unit): JSONObject {
        fun send(auth: Session?) = JSONObject(post(path, baseBody(auth).apply(fill), auth)).also {
            if (visitorData == null) {
                visitorData = it.optJSONObject("responseContext")?.optString("visitorData")
                    ?.ifEmpty { null }
            }
        }
        return try {
            send(session)
        } catch (e: HttpError) {
            if (session != null && (e.code == 401 || e.code == 403)) send(null) else throw e
        }
    }

    /** Sirve para comprobar que la sesión funciona antes de guardarla. */
    suspend fun accountName(session: Session): String = withContext(Dispatchers.IO) {
        val response = JSONObject(post("account/account_menu", baseBody(session), session))
        val headers = mutableListOf<JSONObject>()
        collect(response, "activeAccountHeaderRenderer", headers)
        headers.firstOrNull()?.optJSONObject("accountName")?.optJSONArray("runs")
            ?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
            ?: throw IOException(tr("YouTube no reconoció la sesión"))
    }

    private fun baseBody(session: Session?): JSONObject {
        val version = SimpleDateFormat("yyyyMMdd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", "1.$version.01.00")
            .put("hl", I18n.language)
            .put("gl", Locale.getDefault().country.takeIf { it.length == 2 } ?: "AR")
        visitorData?.let { client.put("visitorData", it) }
        val context = JSONObject().put("client", client)
        session?.dataSyncId?.let { context.put("user", JSONObject().put("onBehalfOfUser", it)) }
        return JSONObject().put("context", context)
    }

    private fun post(path: String, body: JSONObject, session: Session?): String {
        val query = if ('?' in path) "&" else "?"
        val connection = URL("$API$path${query}prettyPrint=false").openConnection() as HttpURLConnection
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

    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> node.keys().forEach { name ->
                val child = node.opt(name)
                if (name == key && child is JSONObject) out.add(child) else collect(child, key, out)
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }

}
