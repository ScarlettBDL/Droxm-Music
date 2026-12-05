package com.droxm.musica.data

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * La caché de audio en disco, una sola por proceso (SimpleCache no admite dos sobre la misma carpeta).
 * La usa el reproductor para guardar lo que suena y la sección Offline para saber qué temas están completos.
 */
object AudioCache {
    const val MAX_BYTES = 3L * 1024 * 1024 * 1024

    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "audio2"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also { cache = it }
    }

    /** Largo del tema si está entero en la caché; -1 si falta algo o no se conoce. */
    fun completeLength(cache: SimpleCache, key: String): Long {
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        return if (length > 0 && cache.isCached(key, 0, length)) length else -1L
    }
}
