package com.droxm.musica.data

import android.app.ActivityManager
import android.content.Context
import android.os.Debug

/** Memoria RAM de la app y del sistema, anotada en el registro para saber si el cierre fue por memoria. */
object MemLog {
    private fun mb(kb: Long) = "${kb / 1024} MB"

    /** Una línea con lo que usa la app (PSS = lo que realmente ocupa en RAM) y cómo está el sistema. */
    fun snapshot(context: Context): String = runCatching {
        val info = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        fun stat(key: String) = info.getMemoryStat(key)?.toLongOrNull() ?: 0L
        val runtime = Runtime.getRuntime()
        val heapUsed = (runtime.totalMemory() - runtime.freeMemory()) / 1024
        val heapMax = runtime.maxMemory() / 1024
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val system = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
        "app ${mb(info.totalPss.toLong())} (java ${mb(stat("summary.java-heap"))}, nativa ${mb(stat("summary.native-heap"))}, " +
            "gráficos ${mb(stat("summary.graphics"))}, código ${mb(stat("summary.code"))}) · " +
            "heap java ${mb(heapUsed)}/${mb(heapMax)} · " +
            "sistema libre ${system.availMem / 1024 / 1024}/${system.totalMem / 1024 / 1024} MB, " +
            "umbral ${system.threshold / 1024 / 1024} MB, memoria baja: ${if (system.lowMemory) "SÍ" else "no"}"
    }.getOrElse { "no se pudo leer la memoria: ${it.message}" }

    fun log(context: Context, tag: String = "memoria") = PlayLog.w(tag, snapshot(context))

    fun trimName(level: Int) = when (level) {
        android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
        android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
        android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
        android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
        android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
        android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE -> "MODERATE"
        android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
        else -> "nivel $level"
    }
}
