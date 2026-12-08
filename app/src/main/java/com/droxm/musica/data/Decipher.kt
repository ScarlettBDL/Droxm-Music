package com.droxm.musica.data

import java.net.URLDecoder
import java.net.URLEncoder
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager

/**
 * Los clientes web mandan la URL cifrada (`signatureCipher`) y un parámetro `n` que hay que
 * transformar. Las dos cuentas se hacen con el JavaScript del reproductor, vía NewPipeExtractor.
 * Nada de esto lleva la cookie: solo baja el reproductor público.
 */
object Decipher {
    private object Net : Downloader() {
        override fun execute(request: Request): Response {
            val builder = okhttp3.Request.Builder()
                .url(request.url())
                .method(request.httpMethod(), request.dataToSend()?.toRequestBody())
            request.headers().forEach { (name, values) -> values.forEach { builder.addHeader(name, it) } }
            Http.client.newCall(builder.build()).execute().use {
                return Response(
                    it.code, it.message, it.headers.toMultimap(),
                    it.body?.string(), it.request.url.toString(),
                )
            }
        }
    }

    init {
        NewPipe.init(Net)
    }

    /** Va en el pedido a `player`: sin él la firma que vuelve no coincide con el reproductor. */
    @Synchronized
    fun signatureTimestamp(videoId: String): Int? = try {
        YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId)
    } catch (e: Exception) {
        PlayLog.w("firma", "sin signatureTimestamp: ${e.message}")
        null
    }

    /** La URL lista para pedir, o null si el formato no trae ninguna o no se pudo descifrar. */
    @Synchronized
    fun url(videoId: String, format: JSONObject): String? {
        var url = format.optString("url")
        if (url.isBlank() || url == "null") {
            val cipher = format.optString("signatureCipher").ifBlank { format.optString("cipher") }
            if (cipher.isBlank()) return null
            val parts = cipher.split('&').associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
            val base = parts["url"] ?: return null
            val scrambled = parts["s"] ?: return null
            val signature = try {
                YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, scrambled)
            } catch (e: Exception) {
                PlayLog.w("firma", "no se pudo descifrar: ${e.message}")
                return null
            }
            if (signature.isEmpty()) return null
            url = base + "&" + (parts["sp"] ?: "signature") + "=" + URLEncoder.encode(signature, "UTF-8")
        }
        return try {
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, url)
        } catch (e: Exception) {
            PlayLog.w("firma", "no se pudo transformar n: ${e.message}")
            url // que decida la prueba de la URL
        }
    }

    /** YouTube cambia el reproductor seguido: ante un rechazo se baja de nuevo. */
    @Synchronized
    fun forget() = YoutubeJavaScriptPlayerManager.clearAllCaches()
}
