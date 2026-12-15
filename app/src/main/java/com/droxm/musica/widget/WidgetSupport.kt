package com.droxm.musica.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.imageLoader
import coil.request.ImageRequest
import com.droxm.musica.data.PlayLog
import com.droxm.musica.playback.PlaybackService

/** La carátula chica para un widget o un acceso directo; null si no se pudo cargar. */
suspend fun coverBitmap(context: Context, artwork: Uri?, size: Int = 256): Bitmap? {
    if (artwork == null || artwork == Uri.EMPTY) return null
    val request = ImageRequest.Builder(context).data(artwork).size(size).allowHardware(false).build()
    return (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
}

/**
 * Se conecta al reproductor desde un botón de widget, hace [block] y suelta la conexión. Si el
 * servicio no estaba vivo, la conexión lo arranca.
 */
fun BroadcastReceiver.withPlayer(context: Context, block: (MediaController) -> Unit) =
    connectPlayer(context, goAsync(), block)

/** Igual que [withPlayer], para quien ya pidió [pending] porque antes tenía que buscar algo. */
fun connectPlayer(context: Context, pending: BroadcastReceiver.PendingResult, block: (MediaController) -> Unit) {
    val app = context.applicationContext
    val future = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()
    future.addListener({
        runCatching { block(future.get()) }.onFailure { PlayLog.w("widget", "falló: ${it.message}") }
        // Un momento para que la orden llegue antes de desconectar.
        Handler(Looper.getMainLooper()).postDelayed({
            MediaController.releaseFuture(future)
            pending.finish()
        }, 1_500)
    }, ContextCompat.getMainExecutor(app))
}
