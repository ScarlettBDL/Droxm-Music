package com.droxm.musica.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.droxm.musica.MainActivity
import com.droxm.musica.data.Playlist
import com.droxm.musica.ui.Detail

/** Pone en la pantalla de inicio un ícono que abre [playlist]. Android pide confirmación. */
suspend fun pinPlaylist(context: Context, playlist: Playlist): Boolean {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
    val cover = coverBitmap(context, playlist.songs.firstOrNull()?.artwork, 432)
    val icon = if (cover == null) {
        IconCompat.createWithResource(context, android.R.drawable.ic_media_play)
    } else {
        val side = minOf(cover.width, cover.height)
        val square = Bitmap.createBitmap(cover, (cover.width - side) / 2, (cover.height - side) / 2, side, side)
        IconCompat.createWithAdaptiveBitmap(square)
    }
    val shortcut = ShortcutInfoCompat.Builder(context, "playlist-${playlist.id}")
        .setShortLabel(playlist.name)
        .setIcon(icon)
        .setIntent(MainActivity.intent(context, Detail.playlist(playlist.id)))
        .build()
    return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}
