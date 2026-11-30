// Adaptado de BitChord (https://github.com/kushagrasinghx/BitChord, commit 2135620), GPL-3.0.
package com.droxm.musica.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest

/** Sesión de YouTube Music capturada del navegador interno. */
data class Session(
    val cookie: String,
    /** `SESSION_INDEX`: cuál de las cuentas de Google de la cookie. */
    val authUser: String?,
    /** Identidad (canal) elegida; va como `context.user.onBehalfOfUser`. */
    val dataSyncId: String?,
    val name: String = "",
)

/**
 * Guarda la sesión cifrada. Si el Keystore del equipo no funciona, la sesión dura
 * solo mientras la app esté abierta: nunca se escribe en texto plano.
 */
class AuthStore(context: Context) {
    private val prefs: SharedPreferences? = open(context.applicationContext)

    fun load(): Session? {
        val p = prefs ?: return null
        val cookie = p.getString("cookie", null)?.takeIf(::hasApiSid) ?: return null
        return Session(
            cookie,
            p.getString("authUser", null),
            p.getString("dataSyncId", null),
            p.getString("name", null).orEmpty(),
        )
    }

    fun save(session: Session) {
        prefs?.edit()
            ?.putString("cookie", session.cookie)
            ?.putString("authUser", session.authUser)
            ?.putString("dataSyncId", session.dataSyncId)
            ?.putString("name", session.name)
            ?.apply()
    }

    fun clear() {
        prefs?.edit()?.clear()?.apply()
    }

    private fun open(context: Context): SharedPreferences? {
        fun create() = EncryptedSharedPreferences.create(
            context,
            FILE,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        // Si el archivo quedó ilegible para la clave actual, se recrea una vez.
        return runCatching { create() }
            .recoverCatching {
                context.deleteSharedPreferences(FILE)
                create()
            }
            .getOrNull()
    }

    companion object {
        private const val FILE = "youtube_session"
        private val API_SID_NAMES = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")

        private fun cookieValue(header: String, name: String): String? =
            header.split(';').firstNotNullOfOrNull { entry ->
                if (entry.substringBefore('=').trim() != name) null
                else entry.substringAfter('=', "").trim().ifEmpty { null }
            }

        private fun apiSid(header: String) = API_SID_NAMES.firstNotNullOfOrNull { cookieValue(header, it) }

        /** Compara el nombre exacto: sin ese secreto no se puede firmar ningún pedido. */
        fun hasApiSid(header: String): Boolean = apiSid(header) != null

        /** Valor del encabezado Authorization que pide YouTube junto con la cookie. */
        fun authorization(cookie: String, origin: String): String? {
            val sid = apiSid(cookie) ?: return null
            val timestamp = System.currentTimeMillis() / 1000
            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$timestamp $sid $origin".toByteArray())
                .joinToString("") { "%02x".format(it) }
            return "SAPISIDHASH ${timestamp}_$digest"
        }

        /** `DATASYNC_ID` suele venir como `cuenta||identidad`; sirve la segunda si existe. */
        fun normalizeDataSyncId(raw: String?): String? {
            val value = raw?.takeIf { it.isNotBlank() } ?: return null
            if (!value.contains("||")) return value
            return value.substringAfter("||").ifBlank { value.substringBefore("||").ifBlank { null } }
        }
    }
}
