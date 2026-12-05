package com.droxm.musica.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AccentColor(val name: String, val color: Color)

/** Cómo se dibuja el fondo del reproductor. */
enum class Backdrop(val label: String) {
    MIRROR("Reflejo"),
    COVER("Carátula"),
    DARK("Oscuro"),
}

/** Preferencias de la app. Se leen desde la pantalla y desde el servicio de reproducción. */
object Prefs {
    val ACCENTS = listOf(
        AccentColor("Coral", Color(0xFFFA4B64)),
        AccentColor("Violeta", Color(0xFF9B6BFF)),
        AccentColor("Azul", Color(0xFF3D8BFF)),
        AccentColor("Turquesa", Color(0xFF1FC8B4)),
        AccentColor("Verde", Color(0xFF4CD964)),
        AccentColor("Naranja", Color(0xFFFF9F0A)),
        AccentColor("Rosa", Color(0xFFFF5FA8)),
        AccentColor("Blanco", Color(0xFFEDEDED)),
    )

    private var prefs: SharedPreferences? = null

    private val _accent = MutableStateFlow(0)
    val accent: StateFlow<Int> = _accent.asStateFlow()
    private val _backdrop = MutableStateFlow(Backdrop.MIRROR)
    val backdrop: StateFlow<Backdrop> = _backdrop.asStateFlow()
    private val _hideVideos = MutableStateFlow(true)
    val hideVideos: StateFlow<Boolean> = _hideVideos.asStateFlow()
    private val _hiResArt = MutableStateFlow(true)
    val hiResArt: StateFlow<Boolean> = _hiResArt.asStateFlow()
    private val _haptics = MutableStateFlow(true)
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()
    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        _accent.value = p.getInt("accent", 0).coerceIn(0, ACCENTS.lastIndex)
        _backdrop.value = Backdrop.entries.getOrElse(p.getInt("backdrop", 0)) { Backdrop.MIRROR }
        _hideVideos.value = p.getBoolean("hideVideos", true)
        _hiResArt.value = p.getBoolean("hiResArt", true)
        _haptics.value = p.getBoolean("haptics", true)
        _skipSilence.value = p.getBoolean("skipSilence", false)
    }

    fun setAccent(index: Int) { _accent.value = index; prefs?.edit()?.putInt("accent", index)?.apply() }
    fun setBackdrop(value: Backdrop) { _backdrop.value = value; prefs?.edit()?.putInt("backdrop", value.ordinal)?.apply() }
    fun setHideVideos(on: Boolean) { _hideVideos.value = on; prefs?.edit()?.putBoolean("hideVideos", on)?.apply() }
    fun setHiResArt(on: Boolean) { _hiResArt.value = on; prefs?.edit()?.putBoolean("hiResArt", on)?.apply() }
    fun setHaptics(on: Boolean) { _haptics.value = on; prefs?.edit()?.putBoolean("haptics", on)?.apply() }
    fun setSkipSilence(on: Boolean) { _skipSilence.value = on; prefs?.edit()?.putBoolean("skipSilence", on)?.apply() }
}
