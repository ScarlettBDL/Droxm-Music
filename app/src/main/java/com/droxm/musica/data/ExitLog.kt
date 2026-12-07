package com.droxm.musica.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/**
 * Anota en el registro por qué terminó el proceso las últimas veces (memoria, ahorro de batería,
 * cierre del usuario...). Así, si la app muere en segundo plano, el registro compartido dice la causa.
 */
object ExitLog {
    private var done = false

    fun record(context: Context) {
        if (done || Build.VERSION.SDK_INT < 30) return
        done = true
        runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 4).forEach { info ->
                val reason = when (info.reason) {
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "poca memoria del sistema"
                    ApplicationExitInfo.REASON_USER_REQUESTED -> "cerrada por el usuario"
                    ApplicationExitInfo.REASON_USER_STOPPED -> "detenida a la fuerza"
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "uso excesivo de recursos"
                    ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "fallo (crash)"
                    ApplicationExitInfo.REASON_ANR -> "no respondía (ANR)"
                    ApplicationExitInfo.REASON_SIGNALED -> "señal del sistema (${info.status})"
                    ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "murió una dependencia"
                    ApplicationExitInfo.REASON_OTHER -> "otro motivo del sistema"
                    else -> "código ${info.reason}"
                }
                PlayLog.w("proceso", "terminó hace ${(System.currentTimeMillis() - info.timestamp) / 60_000} min: $reason · ${info.description.orEmpty()} · importancia ${info.importance} · estado ${info.status} · RAM ${info.pss / 1024} MB (rss ${info.rss / 1024} MB)")
            }
        }
    }
}
