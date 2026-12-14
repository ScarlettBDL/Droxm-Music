package com.droxm.musica.playback

import com.droxm.musica.i18n.tr
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.droxm.musica.MainActivity
import com.droxm.musica.data.DownloadState
import com.droxm.musica.data.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Mantiene vivo el proceso mientras la cola de descargas se vacía. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observer: Job? = null

    override fun onCreate() {
        super.onCreate()
        com.droxm.musica.data.Prefs.init(this)
        Downloads.init(this)
        createChannel()
        startForegroundWith(notification(Downloads.active.value))
        observer = scope.launch {
            combine(Downloads.active, Downloads.waiting) { states, _ -> states }.collect { states ->
                if (!Downloads.busy()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    reportFailures(states)
                    stopSelf()
                    return@collect
                }
                val manager = getSystemService(NotificationManager::class.java)
                manager.notify(NOTIFICATION_ID, notification(states))
                // Android descarta las actualizaciones muy seguidas; mientras se espera, el
                // StateFlow junta los cambios y después entrega solo el último.
                delay(400)
            }
        }
    }

    /** Si algo quedó sin bajar, se avisa: antes la notificación desaparecía sin decir nada. */
    private fun reportFailures(states: Map<String, DownloadState>) {
        val failed = states.values.filterIsInstance<DownloadState.Failed>()
        if (failed.isEmpty()) return
        val title =
            if (failed.size == 1) tr("No se pudo descargar 1 canción")
            else tr("No se pudieron descargar %s canciones", failed.size)
        val summary = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(failed.first().reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(failed.first().reason))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(FAILED_ID, summary)
    }

    private fun openApp(): PendingIntent = MainActivity.open(this, MainActivity.ROUTE_DOWNLOADS)

    /** Android 15 limita cuánto puede durar este servicio: al cumplirse hay que soltarlo. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Downloads.cancelAll()
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Downloads.init(this)
        // Cada startForegroundService exige su startForeground, aunque la instancia ya existiera.
        startForegroundWith(notification(Downloads.active.value))
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        observer?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundWith(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    private fun notification(states: Map<String, DownloadState>): Notification {
        val total = states.size
        val finished = states.values.count { it is DownloadState.Done || it is DownloadState.Failed }
        val running = states.values.filterIsInstance<DownloadState.Running>().sumOf { it.fraction.toDouble() }
        // Avance de toda la tanda, no de la canción suelta.
        val percent = if (total == 0) 0 else ((finished + running) * 100 / total).toInt().coerceIn(0, 100)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(tr("Descargando música"))
            .setContentText(
                if (Downloads.waiting.value) tr("Esperando wifi") else tr("%s de %s canciones", finished, total)
            )
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, total == 0)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                tr("Descargas"),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
    }

    private companion object {
        const val CHANNEL = "downloads"
        const val NOTIFICATION_ID = 42
        const val FAILED_ID = 43
    }
}
