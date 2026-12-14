package com.droxm.musica.i18n

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Idiomas de la app. El texto en español es la clave; cada idioma tiene su archivo con las
 * traducciones. Para sumar uno: crear su mapa y agregarlo en [LANGUAGES] y [TABLES].
 */
object I18n {
    /** Código y nombre de cada idioma, tal como se ve en Ajustes. */
    val LANGUAGES = linkedMapOf(
        "es" to "Español", "en" to "English", "pt" to "Português", "fr" to "Français", "de" to "Deutsch",
        "it" to "Italiano", "hi" to "हिन्दी", "id" to "Bahasa Indonesia", "ja" to "日本語", "zh" to "中文（简体）",
    )

    internal val TABLES = mapOf(
        "en" to English, "pt" to Portuguese, "fr" to French, "de" to German, "it" to Italian,
        "hi" to Hindi, "id" to Indonesian, "ja" to Japanese, "zh" to Chinese,
    )

    private var prefs: SharedPreferences? = null

    /** Lo elegido por el usuario; vacío sigue al teléfono. Es estado: la pantalla se redibuja sola. */
    var choice by mutableStateOf("")
        private set

    /** El idioma en uso. Si el del teléfono no está disponible, inglés. */
    val language: String
        get() = choice.ifEmpty { phoneLanguage().takeIf { it in LANGUAGES } ?: "en" }

    /** El código que se le pide a YouTube: el chino necesita además la región. */
    val youtube: String get() = if (language == "zh") "zh-CN" else language

    /** Android todavía puede llamar "in" al indonesio, el código viejo. */
    private fun phoneLanguage() = Locale.getDefault().language.let { if (it == "in") "id" else it }

    fun load(settings: SharedPreferences) {
        prefs = settings
        choice = settings.getString("language", "").orEmpty()
    }

    fun choose(code: String) {
        choice = code
        prefs?.edit()?.putString("language", code)?.apply()
    }
}

/** Traduce [text]; con [args], reemplaza cada %s. Sin traducción queda el español. */
fun tr(text: String, vararg args: Any?): String {
    val translated = I18n.TABLES[I18n.language]?.get(text) ?: text
    return if (args.isEmpty()) translated else translated.format(*args)
}
