// Resolutor propio inspirado en BitChord (GPL-3.0): pide el audio a InnerTube.
package com.droxm.musica.data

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
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Un audio ya resuelto: URL directa, tipo, calidad y encabezados que exige googlevideo. */
data class ResolvedStream(
    val url: String,
    val mimeType: String,
    val kbps: Int,
    val contentLength: Long?,
    val clientName: String,
    val userAgent: String,
    val origin: String?,
) {
    val extension: String
        get() = when {
            mimeType.startsWith("audio/mp4") -> "m4a"
            mimeType.startsWith("audio/webm") -> "webm"
            mimeType.startsWith("audio/ogg") -> "ogg"
            else -> "m4a"
        }

    /** Audio + video juntos (itag 18): último recurso cuando el audio solo exige PO token. */
    val isMuxed: Boolean get() = mimeType.startsWith("video/")

    /** El tipo sin el `; codecs=...`, que es lo que acepta MediaStore. */
    val mediaType: String get() = mimeType.substringBefore(';').trim()

    val headers: Map<String, String>
        get() = buildMap {
            put("User-Agent", userAgent)
            origin?.let {
                put("Origin", it)
                put("Referer", "$it/")
            }
        }
}

/**
 * Convierte un `videoId` en una URL que ExoPlayer puede reproducir y que
 * [Downloader][com.droxm.musica.download.Downloader] puede bajar por rangos.
 *
 * Prueba varios clientes de InnerTube (los nativos primero, que no sufren el
 * frenado de los clientes web) y se queda con el primer audio que venga con
 * URL directa. Los resultados se cachean unos minutos porque tanto el
 * reproductor como la descarga resuelven el mismo tema más de una vez.
 */
object StreamResolver {
    /** Sesión activa; se usa para pedir como WEB_REMIX autenticado. */
    @Volatile
    var session: Session? = null

    private const val ORIGIN = "https://music.youtube.com"
    private const val TTL_MS = 60 * 60 * 1000L
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    private data class Client(
        val name: String,
        val version: String,
        val userAgent: String,
        val origin: String?,
        val id: Int,
        val androidSdk: Int? = null,
        val params: String? = null,
    )

    private val ANDROID_MUSIC = Client(
        "ANDROID_MUSIC", "8.39.42",
        "com.google.android.apps.youtube.music/8.39.42 (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip",
        null, 21, 35,
    )
    private val ANDROID_VR = Client(
        "ANDROID_VR", "1.65.10",
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        null, 28, 32,
    )
    private val ANDROID_TESTSUITE = Client(
        "ANDROID_TESTSUITE", "1.9",
        "com.google.android.youtube/1.9 (Linux; U; Android 11) gzip",
        null, 30, 30, "2AMB",
    )
    private val IOS = Client(
        "IOS", "21.26.4",
        "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        null, 5,
    )
    private val ANDROID = Client(
        "ANDROID", "21.26.364",
        "com.google.android.youtube/21.26.364 (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002; Cronet/132.0.6834.79) gzip",
        null, 3, 35,
    )
    private val WEB_REMIX = Client("WEB_REMIX", "1.20250101.01.00", WEB_UA, ORIGIN, 67)
    private val WEB = Client("WEB", "2.20250101.00.00", WEB_UA, "https://www.youtube.com", 1)

    /** Cliente de TV (el `tv_downgraded` de yt-dlp): acepta la cookie y no pide PO token. */
    private val TV = Client(
        "TVHTML5", "5.20260707", "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
        "https://www.youtube.com", 7,
    )

    private class Cached(val stream: ResolvedStream, val at: Long)
    private val cache = ConcurrentHashMap<String, Cached>()

    /** Token de visitante: sin él, YouTube responde "inicia sesión" a muchos videos. */
    @Volatile
    private var visitorId: String? = null

    @Volatile
    private var visitorTried = false
    private val visitorLock = Any()

    fun forget() {
        cache.clear()
        if (visitorId == null) visitorTried = false
    }

    suspend fun resolve(videoId: String): ResolvedStream =
        withContext(Dispatchers.IO) { resolveBlocking(videoId) }

    /**
     * Para guardar en el teléfono: Android no admite WebM en la carpeta Música, así que se sigue
     * probando clientes hasta dar con M4A; después el MP4 con video y recién al final lo demás.
     */
    suspend fun resolveForDownload(videoId: String): ResolvedStream =
        withContext(Dispatchers.IO) { resolveBlocking(videoId, forDownload = true) }

    /** Versión bloqueante: la usa el `ResolvingDataSource` de ExoPlayer. */
    fun resolveBlocking(videoId: String, forDownload: Boolean = false): ResolvedStream {
        cache[videoId]?.let {
            val usable = !forDownload || it.stream.mimeType.startsWith("audio/mp4")
            if (usable && System.currentTimeMillis() - it.at < TTL_MS) return it.stream
        }
        var muxed: ResolvedStream? = null
        var other: ResolvedStream? = null
        blocked[videoId]?.let { if (it.until > System.currentTimeMillis()) throw IOException(it.message) }
        var last: Exception? = null
        // PO tokens: uno para la URL de googlevideo (atado al visitante, o a la cuenta en los
        // clientes web con sesión) y otro atado al video (va en `player`).
        val visitor = visitorId()
        val gvsToken = visitor?.let { PoToken.mint(it) }
        val playerToken = if (gvsToken != null) PoToken.mint(videoId) else null
        PlayLog.w("resolve", "$videoId potoken=${if (gvsToken != null && playerToken != null) "ok" else "no"}")
        val tokens = if (gvsToken != null && playerToken != null) Tokens(visitor, gvsToken, playerToken) else null
        for (client in clients()) {
            val t0 = System.currentTimeMillis()
            try {
                val own = tokens?.takeIf { client !== TV }?.let { forClient(client, it) }
                val options = ask(client, videoId, own)
                if (options.isEmpty()) {
                    PlayLog.w("resolve", "$videoId ${client.name}: sin audio directo (${System.currentTimeMillis() - t0} ms)")
                    demote(client)
                    continue
                }
                var chosen: ResolvedStream? = null
                var answered = false
                for (stream in options) {
                    // Con un repuesto ya anotado de ese tipo, no hace falta probar otro.
                    if (forDownload && !stream.mimeType.startsWith("audio/mp4") &&
                        (if (stream.isMuxed) muxed else other) != null
                    ) continue
                    val ok = probe(stream)
                    PlayLog.w(
                        "resolve",
                        "$videoId ${client.name}: ${stream.mimeType} ${stream.kbps}kbps len=${stream.contentLength} " +
                            "probe=${if (ok) "ok" else "403"} (${System.currentTimeMillis() - t0} ms)",
                    )
                    if (!ok) continue
                    answered = true
                    if (!forDownload || stream.mimeType.startsWith("audio/mp4")) {
                        chosen = stream
                        break
                    }
                    if (stream.isMuxed) muxed = stream else other = stream
                }
                if (chosen != null) {
                    // Lo de una descarga no se guarda: el reproductor podría estar usando otro formato.
                    if (!forDownload) cache[videoId] = Cached(chosen, System.currentTimeMillis())
                    return chosen
                }
                if (!answered && !forDownload) demote(client)
            } catch (e: Exception) {
                PlayLog.w("resolve", "$videoId ${client.name}: ${e.message} (${System.currentTimeMillis() - t0} ms)")
                demote(client)
                // Con sesión, el motivo que vale es el de un cliente con cuenta: los nativos
                // van anónimos y siempre piden confirmar la edad.
                if (session == null || client.origin != null) last = e
            }
        }
        (muxed ?: other)?.let { return it }
        // Ningún cliente dio una URL que sirva: se avisa y se espera un rato antes de volver a golpear a YouTube.
        val message = last?.message?.let { tr("No se pudo obtener el audio: %s", it) } ?: NO_AUDIO_MESSAGE
        // Los reintentos del reproductor repiten este mismo motivo.
        blocked[videoId] = Blocked(System.currentTimeMillis() + BLOCK_MS, message)
        throw IOException(message)
    }

    /** Con sesión, el token de la URL de un cliente web va atado a la cuenta, no al visitante. */
    private fun forClient(client: Client, tokens: Tokens): Tokens {
        val account = session?.dataSyncId
        if (client.origin == null || account == null) return tokens
        val gvs = PoToken.mint(account) ?: return tokens
        return Tokens(tokens.visitor, gvs, tokens.player)
    }

    private fun demote(client: Client) {
        demoted[client.name] = System.currentTimeMillis() + DEMOTE_MS
    }

    private const val PROBE_AT = 1_572_864L

    /**
     * googlevideo corta con 403 los pedidos que pasan del primer MB (y a veces desde el byte 0)
     * cuando la URL exige PO token. Antes de elegir una URL se piden 1 KB del principio y 1 KB
     * lejos del principio (cerca del final si el archivo es chico). Siempre se prueba: un archivo
     * chico o de largo desconocido no es garantía de que funcione.
     */
    private fun probe(stream: ResolvedStream): Boolean {
        val length = stream.contentLength
        val far = if (length != null) minOf(PROBE_AT, maxOf(0L, length - 1024)) else PROBE_AT
        val ok = listOf(0L, far).distinct().all { at ->
            try {
                val request = Request.Builder().url(stream.url)
                    .header("Range", "bytes=$at-${at + 1023}")
                    .apply { stream.headers.forEach { (name, value) -> header(name, value) } }
                    .build()
                Http.client.newCall(request).execute().use { it.code in 200..299 || it.code == 416 }
            } catch (e: IOException) {
                true // sin red no se puede juzgar; que decida el reproductor
            }
        }
        return ok
    }

    /** Temas para los que ningún cliente dio una URL que pasara la prueba: no se reintenta enseguida. */
    private class Blocked(val until: Long, val message: String)
    private val blocked = ConcurrentHashMap<String, Blocked>()
    private const val BLOCK_MS = 45_000L
    private val NO_AUDIO_MESSAGE get() = tr("YouTube no dio un audio que se pueda reproducir")

    /** El cliente que debe acompañar la descarga de bytes de [url]. */
    fun mediaHeadersFor(url: String): Map<String, String> = clientFor(url).let { client ->
        buildMap {
            put("User-Agent", client.userAgent)
            client.origin?.let {
                put("Origin", it)
                put("Referer", "$it/")
            }
        }
    }

    /** Tamaño máximo de rango que googlevideo sirve sin frenar. */
    fun rangeBytesFor(url: String): Long {
        val name = clientNameOf(url)?.uppercase(Locale.ROOT)
        return if (name == "ANDROID_VR" || name?.startsWith("TVHTML5_SIMPLY") == true) {
            512L * 1024
        } else {
            1024L * 1024
        }
    }

    /** googlevideo rechazó la URL: se olvida lo cacheado para que la próxima resuelva de nuevo. */
    fun onPlaybackRefused(url: String, code: Int) {
        cache.clear()
        if (clientNameOf(url) != null) {
            val client = clientFor(url)
            demoted[client.name] = System.currentTimeMillis() + DEMOTE_MS
            if (client.origin != null) Solver.forget()
        }
        // Un visitante marcado como bot es una causa posible; se pide otro.
        visitorId = null
        visitorTried = false
    }

    /** Clientes cuya URL googlevideo rechazó hace poco: van al final un rato. */
    private val demoted = ConcurrentHashMap<String, Long>()
    private const val DEMOTE_MS = 60 * 1000L

    private fun clients(): List<Client> {
        // Con sesión se prueba primero WEB_REMIX (usa la cookie y la calidad de la
        // cuenta); sin sesión arrancan los nativos, que no necesitan PoToken. En
        // ambos casos, si uno falla o devuelve algo que googlevideo rechaza, se
        // sigue con el resto de la lista.
        val list = mutableListOf<Client>()
        if (session != null) {
            list += WEB_REMIX
            list += TV
        }
        list += ANDROID_VR
        list += ANDROID_TESTSUITE
        list += ANDROID_MUSIC
        list += IOS
        list += ANDROID
        list += WEB
        val now = System.currentTimeMillis()
        val (bad, good) = list.partition { (demoted[it.name] ?: 0L) > now }
        return good + bad
    }

    private class Tokens(val visitor: String?, val gvs: String, val player: String)

    private fun ask(client: Client, videoId: String, tokens: Tokens?): List<ResolvedStream> {
        val web = client.origin != null
        val timestamp = if (web) Solver.signatureTimestamp(playerFor(client)) else null
        val body = JSONObject()
            .put("context", context(client, tokens?.visitor))
            .apply {
                tokens?.let {
                    put("serviceIntegrityDimensions", JSONObject().put("poToken", it.player))
                }
            }
            .apply {
                timestamp?.let {
                    val playback = JSONObject().put("signatureTimestamp", it)
                        .put("html5Preference", "HTML5_PREF_WANTS")
                    put("playbackContext", JSONObject().put("contentPlaybackContext", playback))
                }
            }
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .apply { client.params?.let { put("params", it) } }

        // Cada cliente web pregunta en su propio dominio: el origen firmado tiene que coincidir.
        val connection = URL("${client.origin ?: ORIGIN}/youtubei/v1/player?prettyPrint=false")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", client.userAgent)
            connection.setRequestProperty("X-YouTube-Client-Name", client.id.toString())
            connection.setRequestProperty("X-YouTube-Client-Version", versionFor(client))
            connection.setRequestProperty("Accept-Language", "es-AR,es;q=0.9,en;q=0.8")
            visitorId()?.let { connection.setRequestProperty("X-Goog-Visitor-Id", it) }
            client.origin?.let {
                connection.setRequestProperty("Origin", it)
                connection.setRequestProperty("Referer", "$it/")
            }
            // La cookie solo tiene sentido en los clientes web; los nativos
            // autentican de otra forma y no la necesitan para reproducir.
            val active = session
            if (active != null && client.origin != null) {
                connection.setRequestProperty("Cookie", active.cookie)
                connection.setRequestProperty("X-Origin", client.origin)
                connection.setRequestProperty("X-Goog-AuthUser", active.authUser ?: "0")
                AuthStore.authorization(active.cookie, client.origin)
                    ?.let { connection.setRequestProperty("Authorization", it) }
            }
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("HTTP $code")
            return parse(JSONObject(text), videoId, client, tokens?.gvs)
        } finally {
            connection.disconnect()
        }
    }

    private fun context(client: Client, visitorData: String? = null): JSONObject {
        val json = JSONObject()
            .put("clientName", client.name)
            .put("clientVersion", versionFor(client))
            .put("hl", Locale.getDefault().language.ifEmpty { "es" })
            .put("gl", Locale.getDefault().country.takeIf { it.length == 2 } ?: "AR")
            .put("userAgent", client.userAgent)
        visitorData?.let { json.put("visitorData", it) }
        client.androidSdk?.let {
            json.put("androidSdkVersion", it).put("osName", "Android")
                .put("osVersion", if (it == 30) "11" else "15")
        }
        if (client.name == "IOS") json.put("deviceModel", "iPhone16,2")
        val context = JSONObject().put("client", json)
        session?.let { active ->
            // yt-dlp no manda `onBehalfOfUser`; en TV puede hacer que YouTube rechace el pedido.
            if (client.origin != null && client !== TV) {
                active.dataSyncId?.let { context.put("user", JSONObject().put("onBehalfOfUser", it)) }
            }
        }
        return context
    }

    private fun parse(root: JSONObject, videoId: String, client: Client, pot: String?): List<ResolvedStream> {
        val status = root.optJSONObject("playabilityStatus")
        val state = status?.optString("status").orEmpty()
        if (state.isNotEmpty() && state != "OK") {
            val reason = status?.optString("reason").orEmpty()
            throw IOException(reason.ifBlank { state })
        }
        val data = root.optJSONObject("streamingData") ?: return emptyList()
        val formats = mutableListOf<JSONObject>()
        collectFormats(data.optJSONArray("adaptiveFormats"), formats)
        collectFormats(data.optJSONArray("formats"), formats)

        fun withPot(url: String) =
            if (pot == null || url.contains("pot=")) url
            else url + "&pot=" + java.net.URLEncoder.encode(pot, "UTF-8")

        fun stream(format: JSONObject, url: String, mime: String) = ResolvedStream(
            url = withPot(url),
            mimeType = mime,
            kbps = (format.optLong("bitrate") / 1000).toInt(),
            contentLength = format.optString("contentLength").toLongOrNull(),
            clientName = client.name,
            userAgent = client.userAgent,
            origin = client.origin,
        )

        // Se elige por tipo y calidad antes de descifrar: así solo se descifra lo que se va a probar.
        fun mime(format: JSONObject) = format.optString("mimeType")
        fun kbps(format: JSONObject) = (format.optLong("bitrate") / 1000).toInt()
        fun usable(format: JSONObject) =
            format.has("url") || format.has("signatureCipher") || format.has("cipher")

        val audio = formats.filter { mime(it).startsWith("audio/") && usable(it) }
        // M4A primero: se reproduce en cualquier Android y el etiquetado lo
        // entiende. Dentro de ese grupo, la calidad más alta sin pasarse de 256.
        val best = audio.filter { mime(it).startsWith("audio/mp4") && kbps(it) <= 256 }.maxByOrNull(::kbps)
            ?: audio.filter { mime(it).startsWith("audio/mp4") }.maxByOrNull(::kbps)
            ?: audio.maxByOrNull(::kbps)
        val picked = mutableListOf<JSONObject>()
        best?.let { picked += it }
        // El resto del audio, por si el mejor exige PO token y otro no.
        picked += audio.filter { it !== best }.sortedByDescending(::kbps).take(2)
        // Último recurso: itag 18 (360p con audio), que no pide PO token.
        formats.firstOrNull { it.optInt("itag") == 18 && mime(it).startsWith("video/") }?.let { picked += it }

        val urls = if (client.origin != null) {
            Solver.urls(playerFor(client), picked)
        } else {
            picked.map { format -> format.optString("url").takeIf { it.isNotBlank() && it != "null" } }
        }
        val result = picked.zip(urls).mapNotNull { (format, url) ->
            url?.let { stream(format, it, mime(format)) }
        }
        if (result.isEmpty()) {
            PlayLog.w(
                "resolve",
                "$videoId ${client.name}: formatos=${formats.size} con url=${formats.count { it.has("url") }} " +
                    "cifrados=${formats.count { it.has("signatureCipher") || it.has("cipher") }} " +
                    "sabr=${data.has("serverAbrStreamingUrl")}",
            )
        }
        return result
    }

    private fun playerFor(client: Client) = if (client === TV) Solver.TV_PLAYER else Solver.WEB_PLAYER

    private fun collectFormats(array: JSONArray?, out: MutableList<JSONObject>) {
        if (array == null) return
        for (i in 0 until array.length()) array.optJSONObject(i)?.let(out::add)
    }

    private fun clientFor(url: String): Client {
        val name = clientNameOf(url)?.uppercase(Locale.ROOT)
        return when {
            name == null -> WEB
            name.startsWith("ANDROID_MUSIC") -> ANDROID_MUSIC
            name == "ANDROID_VR" -> ANDROID_VR
            name == "ANDROID_TESTSUITE" -> ANDROID_TESTSUITE
            name.startsWith("ANDROID") -> ANDROID
            name.startsWith("IOS") -> IOS
            name == "WEB_REMIX" -> WEB_REMIX
            name == "TVHTML5" -> TV
            name.startsWith("WEB") || name == "MWEB" -> WEB
            else -> IOS
        }
    }

    private fun visitorId(): String? {
        visitorId?.let { return it }
        synchronized(visitorLock) {
            visitorId?.let { return it }
            if (visitorTried) return null
            visitorTried = true
            return fetchVisitorId().also { visitorId = it }
        }
    }

    /**
     * Pide un `visitorData` nuevo. Es un pedido chico (unos 800 bytes) y se
     * hace una sola vez por proceso; el valor se manda como encabezado en cada
     * consulta a `player`.
     */
    private fun fetchVisitorId(): String? = runCatching {
        val body = JSONObject().put(
            "context",
            JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", "WEB")
                    .put("clientVersion", versionFor(WEB))
                    .put("hl", Locale.getDefault().language.ifEmpty { "es" })
                    .put("gl", Locale.getDefault().country.takeIf { it.length == 2 } ?: "AR")
                    .put("userAgent", WEB_UA),
            ),
        )
        val connection = URL("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", WEB_UA)
            connection.setRequestProperty("Origin", "https://www.youtube.com")
            connection.setRequestProperty("Referer", "https://www.youtube.com/")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            if (connection.responseCode !in 200..299) return null
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(text).optJSONObject("responseContext")
                ?.optString("visitorData")
                ?.takeIf { it.isNotBlank() && it != "null" }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun versionFor(client: Client): String {
        if (client.name != "WEB_REMIX" && client.name != "WEB") return client.version
        val day = SimpleDateFormat("yyyyMMdd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        return if (client.name == "WEB_REMIX") "1.$day.01.00" else "2.$day.00.00"
    }

    private fun clientNameOf(url: String): String? =
        runCatching { URL(url).query }.getOrNull()?.let { param(it, "c") }

    private fun param(query: String, key: String): String? =
        query.split('&').firstNotNullOfOrNull { part ->
            val name = part.substringBefore('=')
            if (name == key) part.substringAfter('=', "").ifBlank { null } else null
        }
}
