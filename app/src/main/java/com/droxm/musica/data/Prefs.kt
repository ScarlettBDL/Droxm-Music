package com.droxm.musica.data

import com.droxm.musica.i18n.I18n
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

    private val _onboarded = MutableStateFlow(true)

    /** La pantalla de bienvenida ya se completó. Arranca en true para no parpadear antes de leerlo. */
    val onboarded: StateFlow<Boolean> = _onboarded.asStateFlow()

    private val _wifiOnly = MutableStateFlow(false)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    private val _crossfade = MutableStateFlow(0)
    /** Segundos de fundido entre temas; 0 lo desactiva. */
    val crossfade: StateFlow<Int> = _crossfade.asStateFlow()

    /** Orden de las fuentes de letras elegido por el usuario (vacío = el de fábrica). */
    private val _lyricsOrder = MutableStateFlow<List<String>>(emptyList())
    val lyricsOrder: StateFlow<List<String>> = _lyricsOrder.asStateFlow()
    private val _lyricsDisabled = MutableStateFlow<Set<String>>(emptySet())
    val lyricsDisabled: StateFlow<Set<String>> = _lyricsDisabled.asStateFlow()
    private val _lyricsAdvanced = MutableStateFlow(true)
    val lyricsAdvanced: StateFlow<Boolean> = _lyricsAdvanced.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        I18n.load(p)
        _accent.value = p.getInt("accent", 0).coerceIn(0, ACCENTS.lastIndex)
        _backdrop.value = Backdrop.entries.getOrElse(p.getInt("backdrop", 0)) { Backdrop.MIRROR }
        _hideVideos.value = p.getBoolean("hideVideos", true)
        _hiResArt.value = p.getBoolean("hiResArt", true)
        _haptics.value = p.getBoolean("haptics", true)
        _skipSilence.value = p.getBoolean("skipSilence", false)
        _onboarded.value = p.getBoolean("onboarded", false)
        _wifiOnly.value = p.getBoolean("wifiOnly", false)
        _crossfade.value = p.getInt("crossfade", 0)
        _lyricsOrder.value = p.getString("lyricsOrder", "").orEmpty().split(',').filter { it.isNotBlank() }
        _lyricsDisabled.value = p.getString("lyricsDisabled", "").orEmpty().split(',').filter { it.isNotBlank() }.toSet()
        _lyricsAdvanced.value = p.getBoolean("lyricsAdvanced", true)
    }

    fun setLyricsOrder(ids: List<String>) { _lyricsOrder.value = ids; prefs?.edit()?.putString("lyricsOrder", ids.joinToString(","))?.apply() }
    fun setLyricsEnabled(id: String, on: Boolean) {
        _lyricsDisabled.value = if (on) _lyricsDisabled.value - id else _lyricsDisabled.value + id
        prefs?.edit()?.putString("lyricsDisabled", _lyricsDisabled.value.joinToString(","))?.apply()
    }
    fun setLyricsAdvanced(on: Boolean) { _lyricsAdvanced.value = on; prefs?.edit()?.putBoolean("lyricsAdvanced", on)?.apply() }

    fun setAccent(index: Int) { _accent.value = index; prefs?.edit()?.putInt("accent", index)?.apply() }
    fun setBackdrop(value: Backdrop) { _backdrop.value = value; prefs?.edit()?.putInt("backdrop", value.ordinal)?.apply() }
    fun setHideVideos(on: Boolean) { _hideVideos.value = on; prefs?.edit()?.putBoolean("hideVideos", on)?.apply() }
    fun setHiResArt(on: Boolean) { _hiResArt.value = on; prefs?.edit()?.putBoolean("hiResArt", on)?.apply() }
    fun setHaptics(on: Boolean) { _haptics.value = on; prefs?.edit()?.putBoolean("haptics", on)?.apply() }
    fun setOnboarded(done: Boolean) { _onboarded.value = done; prefs?.edit()?.putBoolean("onboarded", done)?.apply() }
    fun setWifiOnly(on: Boolean) { _wifiOnly.value = on; prefs?.edit()?.putBoolean("wifiOnly", on)?.apply() }
    fun setCrossfade(seconds: Int) { _crossfade.value = seconds; prefs?.edit()?.putInt("crossfade", seconds)?.apply() }
    fun setSkipSilence(on: Boolean) { _skipSilence.value = on; prefs?.edit()?.putBoolean("skipSilence", on)?.apply() }
}
