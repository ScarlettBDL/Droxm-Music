package com.droxm.musica.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.droxm.musica.R
import com.droxm.musica.i18n.tr
import kotlinx.coroutines.delay

private const val STEPS = 4

private fun ignoresBattery(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

private fun notificationsOn(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED)

/**
 * Pantalla de bienvenida de la primera vez: presenta la app, pide el permiso de segundo plano
 * y el de notificaciones, y exige iniciar sesión (sin cuenta la reproducción falla).
 */
@Composable
fun Welcome(signedInAs: String?, onLogin: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var batteryOk by remember { mutableStateOf(ignoresBattery(context)) }
    var notificationsOk by remember { mutableStateOf(notificationsOn(context)) }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }

    // Al volver de los ajustes del sistema se relee el estado.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        batteryOk = ignoresBattery(context)
        notificationsOk = notificationsOn(context)
    }
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        batteryOk = ignoresBattery(context)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsOk = notificationsOn(context)
    }

    fun askBattery() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        runCatching { batteryLauncher.launch(direct) }.onFailure {
            runCatching { batteryLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotifications) {
            askedNotifications = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Ya se negó una vez (o está apagado en el sistema): solo queda el ajuste.
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }
    }

    BackHandler { if (step > 0) step-- }

    val glow by animateColorAsState(
        listOf(MaterialTheme.colorScheme.primary, Color(0xFFFF9F0A), Color(0xFF3D8BFF), Color(0xFF1FC8B4))[step],
        tween(900), label = "glow",
    )

    val drift by rememberInfiniteTransition(label = "drift").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "t",
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF08080B))
            // Que los toques no pasen a la app de atrás.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .drawBehind { drawGlows(glow, drift) },
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp, vertical = 20.dp)) {
            AnimatedContent(
                step,
                Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState > initialState
                    (fadeIn(tween(520, 120)) + slideInHorizontally(tween(560, easing = FastOutSlowInEasing)) { if (forward) it / 3 else -it / 3 })
                        .togetherWith(
                            fadeOut(tween(260)) + slideOutHorizontally(tween(560, easing = FastOutSlowInEasing)) { if (forward) -it / 3 else it / 3 },
                        )
                },
                label = "step",
            ) { page ->
                when (page) {
                    0 -> Page(
                        null, tr("Bienvenido a Droxm Music"),
                        tr("Escuchá YouTube Music con descargas, letras, modo offline y widgets, en una app simple."),
                    )
                    1 -> Page(
                        Icons.Rounded.BatteryChargingFull, tr("Que la música no se corte"),
                        tr("Para que siga sonando con la pantalla apagada, Droxm Music necesita permiso para funcionar en segundo plano."),
                    )
                    2 -> Page(
                        Icons.Rounded.Notifications, tr("Controlá todo desde la notificación"),
                        tr("Con las notificaciones podés pausar, cambiar de tema y seguir el avance de tus descargas."),
                    )
                    else -> Page(
                        Icons.Rounded.Person, tr("Conectá tu cuenta"),
                        tr("Droxm Music necesita una cuenta de YouTube Music para reproducir. Sin iniciar sesión, las canciones fallan."),
                    )
                }
            }

            Dots(step)
            Spacer(Modifier.height(20.dp))
            // Zona de botones: cambia con cada paso, pero siempre ocupa el mismo alto.
            Column(Modifier.fillMaxWidth().height(116.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (step) {
                    0 -> Primary(tr("Empezar")) { step = 1 }
                    1 -> Permission(batteryOk, tr("Permitir segundo plano"), ::askBattery, { step = 2 })
                    2 -> Permission(notificationsOk, tr("Permitir notificaciones"), ::askNotifications, { step = 3 })
                    else -> if (signedInAs != null) {
                        Granted(tr("Cuenta conectada: %s", signedInAs))
                        Primary(tr("Entrar"), onFinish)
                    } else {
                        Primary(tr("Iniciar sesión"), onLogin)
                    }
                }
            }
        }
    }
}

/** Dos resplandores de color; [t] (0 a 1) los hace flotar despacio de un lado a otro. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlows(color: Color, t: Float) {
    val a = Offset(size.width * (0.15f + 0.3f * t), size.height * (0.12f + 0.12f * t))
    val b = Offset(size.width * (0.95f - 0.35f * t), size.height * (0.88f - 0.1f * t))
    drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.36f), Color.Transparent), a, size.width * 0.95f))
    drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.2f), Color.Transparent), b, size.width * 0.85f))
}

@Composable
private fun Page(icon: ImageVector?, title: String, text: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Reveal(0) { Hero(icon) }
        Spacer(Modifier.height(36.dp))
        Reveal(160) {
            Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 34.sp)
        }
        Spacer(Modifier.height(14.dp))
        Reveal(300) {
            Text(
                text, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
                color = Color(0xB3FFFFFF),
            )
        }
    }
}

/** El logo (primer paso) o el ícono del paso, en un círculo de vidrio que respira. */
@Composable
private fun Hero(icon: ImageVector?) {
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        1f, 1.05f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scale",
    )
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Box(
        Modifier.size(176.dp).scale(pop.value * breathe).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0x2EFFFFFF), Color(0x0FFFFFFF))))
            .border(1.dp, Brush.linearGradient(listOf(Color(0x80FFFFFF), Color(0x14FFFFFF))), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon == null) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(160.dp))
        } else {
            Icon(icon, null, Modifier.size(76.dp), tint = Color.White)
        }
    }
}

/** Aparece desplazándose un poco hacia arriba, [delayMs] después de entrar el paso. */
@Composable
private fun Reveal(delayMs: Int, content: @Composable () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        t.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer { alpha = t.value; translationY = (1f - t.value) * 30.dp.toPx() }) { content() }
}

@Composable
private fun Dots(step: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        repeat(STEPS) { i ->
            val width by animateDpAsState(if (i == step) 26.dp else 8.dp, spring(Spring.DampingRatioLowBouncy), label = "dot")
            val color by animateColorAsState(
                if (i <= step) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF), tween(400), label = "dotColor",
            )
            Box(Modifier.height(8.dp).width(width).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun Primary(label: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(54.dp)) { Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Granted(label: String) {
    Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF34C759)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = Color.Black)
        }
        Text(label, Modifier.padding(start = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** Un paso de permiso: si ya está dado muestra el tilde y sigue; si no, el botón (u omitir). */
@Composable
private fun Permission(granted: Boolean, action: String, onAsk: () -> Unit, onNext: () -> Unit) {
    if (granted) {
        Granted(tr("Permitido"))
        Primary(tr("Siguiente"), onNext)
    } else {
        Primary(action, onAsk)
        TextButton(onNext, Modifier.padding(top = 4.dp)) { Text(tr("Omitir"), color = Color(0x99FFFFFF)) }
    }
}
