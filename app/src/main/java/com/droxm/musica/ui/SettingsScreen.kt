package com.droxm.musica.ui

import com.droxm.musica.i18n.I18n
import com.droxm.musica.i18n.tr
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droxm.musica.AccountState
import com.droxm.musica.MusicViewModel
import com.droxm.musica.data.Backdrop
import com.droxm.musica.data.Prefs

private val CardColor = Color(0xFF1C1C1E)

@Composable
private fun Group(title: String, vararg rows: @Composable () -> Unit) {
    Text(
        title.uppercase(),
        Modifier.padding(start = 36.dp, top = 22.dp, bottom = 8.dp),
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)).background(CardColor)
            .border(BorderStroke(0.8.dp, GlassBorder), RoundedCornerShape(22.dp)),
    ) {
        rows.forEachIndexed { i, row ->
            row()
            if (i < rows.lastIndex) {
                Box(Modifier.padding(start = 64.dp).fillMaxWidth().height(0.5.dp).background(GlassBorder))
            }
        }
    }
}

@Composable
private fun Tile(
    icon: ImageVector,
    color: Color,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(color),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(19.dp), tint = Color.White) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun SwitchTile(
    icon: ImageVector, color: Color, title: String, subtitle: String?, value: Boolean, onChange: (Boolean) -> Unit,
) = Tile(icon, color, title, subtitle, onClick = { onChange(!value) }) { Switch(value, onChange) }

@Composable
private fun Chevron() = Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun SettingsScreen(
    vm: MusicViewModel,
    account: AccountState,
    padding: PaddingValues,
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onDownloads: () -> Unit,
) {
    val context = LocalContext.current
    val accent by Prefs.accent.collectAsStateWithLifecycle()
    val backdrop by Prefs.backdrop.collectAsStateWithLifecycle()
    val hideVideos by Prefs.hideVideos.collectAsStateWithLifecycle()
    val hiRes by Prefs.hiResArt.collectAsStateWithLifecycle()
    val haptics by Prefs.haptics.collectAsStateWithLifecycle()
    val skipSilence by Prefs.skipSilence.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val sleep by vm.sleep.collectAsStateWithLifecycle()
    var cacheTick by remember { mutableIntStateOf(0) }
    val cacheBytes by produceState(0L, cacheTick) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.cacheBytes() } }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Volver"))
            }
            Text(tr("Ajustes"), Modifier.padding(start = 4.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }

        Group(
            tr("Cuenta"),
            {
                Tile(
                    Icons.Rounded.Person, Color(0xFF00897B),
                    account.name ?: tr("Iniciar sesión"),
                    if (account.accounts.size > 1) tr("%s cuentas guardadas", account.accounts.size) else tr("Cuentas de YouTube Music"),
                    onClick = onAccount,
                ) { Chevron() }
            },
        )

        val language = I18n.choice
        Group(
            tr("Idioma"),
            {
                Tile(
                    Icons.Rounded.Language, Color(0xFF30B0C7), tr("Idioma de la app"),
                    tr("También cambia el de los títulos que manda YouTube Music"),
                ) {}
                Pills(
                    listOf("") + I18n.LANGUAGES.keys, language,
                    { I18n.LANGUAGES[it] ?: tr("Automático") }, vm::setLanguage,
                    Modifier.padding(start = 46.dp, bottom = 14.dp),
                )
            },
        )

        Group(
            tr("Apariencia"),
            {
                Tile(Icons.Rounded.Palette, Color(0xFFAF52DE), tr("Color de acento"), tr(Prefs.ACCENTS[accent].name)) {}
                Row(
                    Modifier.fillMaxWidth().padding(start = 62.dp, end = 12.dp, bottom = 14.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Prefs.ACCENTS.forEachIndexed { i, option ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(option.color)
                                .border(if (i == accent) 2.5.dp else 0.dp, Color.White, CircleShape)
                                .clickable { Prefs.setAccent(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (i == accent) {
                                Icon(
                                    Icons.Rounded.Check, tr(option.name), Modifier.size(18.dp),
                                    tint = if (option.color.luminanceCompat() > 0.6f) Color.Black else Color.White,
                                )
                            }
                        }
                    }
                }
            },
            {
                Tile(Icons.Rounded.BlurOn, Color(0xFF0A84FF), tr("Fondo del reproductor"), tr(backdrop.label)) {}
                Row(
                    Modifier.fillMaxWidth().padding(start = 62.dp, end = 12.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Pills(Backdrop.entries, backdrop, { tr(it.label) }, Prefs::setBackdrop, Modifier.padding(0.dp))
                }
            },
            {
                SwitchTile(
                    Icons.Rounded.HighQuality, Color(0xFFFF9F0A), tr("Carátula en alta calidad"),
                    tr("Más nítida en el reproductor; gasta más datos"), hiRes, Prefs::setHiResArt,
                )
            },
            {
                SwitchTile(
                    Icons.Rounded.Vibration, Color(0xFF8E8E93), tr("Vibración"),
                    tr("Al mantener apretada una canción"), haptics, Prefs::setHaptics,
                )
            },
        )

        Group(
            tr("Reproducción"),
            {
                Tile(Icons.Rounded.Speed, Color(0xFF30B0C7), tr("Velocidad y temporizador"), null) {}
                Column(Modifier.padding(start = 40.dp, bottom = 10.dp)) { SpeedAndSleep(vm, sleep, player.speed) }
            },
            {
                // Con resultado esperado: así el panel sabe qué app lo abrió.
                val panel = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                ) {}
                Tile(
                    Icons.Rounded.Equalizer, Color(0xFFFF9500), tr("Ecualizador y efectos"),
                    tr("Usa los del teléfono, como Dolby Atmos si lo tiene"),
                    onClick = {
                        runCatching { panel.launch(com.droxm.musica.playback.AudioEffects.panel(context)) }
                            .onFailure {
                                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) }
                            }
                    },
                ) { Chevron() }
            },
            {
                SwitchTile(
                    Icons.Rounded.FastForward, Color(0xFF34C759), tr("Saltar silencios"),
                    tr("Acorta los silencios dentro de las canciones"), skipSilence, Prefs::setSkipSilence,
                )
            },
            {
                val crossfade by Prefs.crossfade.collectAsStateWithLifecycle()
                Tile(Icons.Rounded.Tune, Color(0xFFAF52DE), tr("Transición suave"), tr("Funde el final de cada canción con la siguiente")) {}
                Column(Modifier.padding(start = 40.dp, bottom = 10.dp)) {
                    Pills(
                        listOf(0, 3, 6, 9, 12), crossfade,
                        { if (it == 0) tr("Desactivado") else "$it s" }, Prefs::setCrossfade, Modifier.padding(0.dp),
                    )
                }
            },
            {
                Tile(
                    Icons.Rounded.Link, Color(0xFF0A84FF), tr("Abrir links de YouTube Music"),
                    tr("Tocá \"Agregar vínculo\" y marcá music.youtube.com"),
                    onClick = {
                        val app = android.net.Uri.parse("package:${context.packageName}")
                        val action = if (android.os.Build.VERSION.SDK_INT >= 31) {
                            android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS
                        } else {
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                        }
                        runCatching { context.startActivity(android.content.Intent(action, app)) }
                    },
                ) { Chevron() }
            },
            {
                // Muchos teléfonos cierran las apps en segundo plano para ahorrar batería; esto la exceptúa.
                val power = remember { context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager }
                var unrestricted by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
                val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                DisposableEffect(lifecycle) {
                    val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            unrestricted = power.isIgnoringBatteryOptimizations(context.packageName)
                        }
                    }
                    lifecycle.addObserver(watcher)
                    onDispose { lifecycle.removeObserver(watcher) }
                }
                Tile(
                    Icons.Rounded.BatteryChargingFull, Color(0xFF34C759), tr("Seguir sonando en segundo plano"),
                    if (unrestricted) tr("Sin límites de batería · activado") else tr("Evita que el sistema cierre la app mientras suena"),
                    onClick = {
                        if (!unrestricted) {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                        .setData(android.net.Uri.parse("package:${context.packageName}")),
                                )
                            }.onFailure {
                                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                            }
                        }
                    },
                ) { if (unrestricted) Icon(Icons.Rounded.Check, null, tint = Color(0xFF34C759)) else Chevron() }
            },
            {
                SwitchTile(
                    Icons.Rounded.AllInclusive, Color(0xFFFF375F), tr("Reproducción infinita"),
                    tr("Al terminar la cola sigue con música del teléfono"), player.autoplay,
                ) { vm.toggleAutoplay() }
            },
        )

        val lyricsOrder by Prefs.lyricsOrder.collectAsStateWithLifecycle()
        val lyricsDisabled by Prefs.lyricsDisabled.collectAsStateWithLifecycle()
        val lyricsAdvanced by Prefs.lyricsAdvanced.collectAsStateWithLifecycle()
        val providers = remember(lyricsOrder) { com.droxm.musica.data.lyrics.Lyrics.ordered() }
        Group(
            tr("Letras"),
            {
                SwitchTile(
                    Icons.Rounded.Lyrics, Color(0xFFFF2D55), tr("Preferir sincronización fina"),
                    tr("Si hay letra por palabra, la elige aunque otra fuente tenga por línea"), lyricsAdvanced,
                    Prefs::setLyricsAdvanced,
                )
            },
            *providers.mapIndexed { i, provider ->
                @Composable {
                    Tile(
                        Icons.Rounded.Source, Color(0xFF5856D6), tr(provider.name),
                        tr(provider.description),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).clickable(enabled = i > 0) {
                                    val ids = providers.map { it.id }.toMutableList()
                                    ids.add(i - 1, ids.removeAt(i))
                                    Prefs.setLyricsOrder(ids)
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp, tr("Subir prioridad"), Modifier.size(22.dp),
                                    tint = if (i > 0) Color.White else Color(0x33FFFFFF),
                                )
                            }
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).clickable(enabled = i < providers.lastIndex) {
                                    val ids = providers.map { it.id }.toMutableList()
                                    ids.add(i + 1, ids.removeAt(i))
                                    Prefs.setLyricsOrder(ids)
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown, tr("Bajar prioridad"), Modifier.size(22.dp),
                                    tint = if (i < providers.lastIndex) Color.White else Color(0x33FFFFFF),
                                )
                            }
                            Switch(provider.id !in lyricsDisabled, { Prefs.setLyricsEnabled(provider.id, it) })
                        }
                    }
                }
            }.toTypedArray(),
            {
                Tile(
                    Icons.Rounded.Info, Color(0xFF8E8E93), tr("Privacidad"),
                    tr("Al ver una letra, el título y el artista se envían a las fuentes activas."),
                )
            },
        )

        Group(
            tr("Contenido"),
            {
                SwitchTile(
                    Icons.Rounded.VideocamOff, Color(0xFFFF453A), tr("Ocultar videos musicales"),
                    tr("Quita esos estantes del inicio y de explorar"), hideVideos,
                ) {
                    Prefs.setHideVideos(it)
                    vm.refreshCatalog()
                }
            },
            {
                Tile(Icons.Rounded.History, Color(0xFF5E5CE6), tr("Borrar historial de reproducción"), null, onClick = {
                    vm.clearPlayHistory()
                    Toast.makeText(context, tr("Historial borrado"), Toast.LENGTH_SHORT).show()
                })
            },
            {
                Tile(Icons.Rounded.SearchOff, Color(0xFF5E5CE6), tr("Borrar búsquedas recientes"), null, onClick = {
                    vm.catalog.clearRecent()
                    Toast.makeText(context, tr("Búsquedas borradas"), Toast.LENGTH_SHORT).show()
                })
            },
        )

        val wifiOnly by Prefs.wifiOnly.collectAsStateWithLifecycle()
        Group(
            tr("Descargas"),
            {
                Tile(Icons.Rounded.Download, Color(0xFF34C759), tr("Ver descargas"), null, onClick = onDownloads) { Chevron() }
            },
            {
                SwitchTile(
                    Icons.Rounded.Wifi, Color(0xFF0A84FF), tr("Descargar solo con wifi"),
                    tr("Con datos móviles las descargas esperan"), wifiOnly, Prefs::setWifiOnly,
                )
            },
        )

        Group(
            tr("Almacenamiento"),
            {
                Tile(
                    Icons.Rounded.DeleteSweep, Color(0xFFFF9500), tr("Vaciar caché de imágenes y catálogo"),
                    tr("Ocupa %s", formatBytes(cacheBytes)),
                    onClick = {
                        vm.clearCaches()
                        cacheTick++
                        Toast.makeText(context, tr("Caché vaciada"), Toast.LENGTH_SHORT).show()
                    },
                )
            },
        )

        Group(
            tr("Acerca de"),
            {
                Tile(Icons.Rounded.Info, Color(0xFF8E8E93), "Droxm Music", if (version.isNotBlank()) tr("Versión %s", version) else null)
            },
            {
                var checking by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                Tile(
                    Icons.Rounded.SystemUpdate, Color(0xFF34C759), tr("Buscar actualizaciones"),
                    if (checking) tr("Buscando…") else null,
                    onClick = {
                        if (!checking) {
                            checking = true
                            scope.launch {
                                val result = com.droxm.musica.update.UpdateChecker.checkNow(context)
                                checking = false
                                when (result) {
                                    com.droxm.musica.update.CheckResult.UP_TO_DATE ->
                                        android.widget.Toast.makeText(context, tr("Ya tenés la última versión"), android.widget.Toast.LENGTH_SHORT).show()
                                    com.droxm.musica.update.CheckResult.FAILED ->
                                        android.widget.Toast.makeText(context, tr("No se pudo buscar actualizaciones. Revisá la conexión."), android.widget.Toast.LENGTH_SHORT).show()
                                    com.droxm.musica.update.CheckResult.NEWER -> Unit
                                }
                            }
                        }
                    },
                )
            },
            {
                Tile(Icons.Rounded.BugReport, Color(0xFF8E8E93), tr("Compartir registro"), tr("Para revisar fallos de reproducción"), onClick = {
                    val log = "Ahora: ${com.droxm.musica.data.MemLog.snapshot(context)}\n\n" +
                        com.droxm.musica.data.PlayLog.tail().ifBlank { tr("(registro vacío)") }
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log),
                            tr("Compartir registro"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Chevron() }
            },
            {
                Tile(Icons.Rounded.RestartAlt, Color(0xFF8E8E93), tr("Reiniciar registro"), tr("Borra los datos viejos y empieza de cero"), onClick = {
                    com.droxm.musica.data.PlayLog.clear()
                    com.droxm.musica.data.MemLog.log(context)
                    android.widget.Toast.makeText(context, tr("Registro reiniciado"), android.widget.Toast.LENGTH_SHORT).show()
                })
            },
        )
    }
}

private fun Color.luminanceCompat(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "%.1f MB".format(bytes / 1024f / 1024f)
}
