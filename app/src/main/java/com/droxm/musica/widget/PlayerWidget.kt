package com.droxm.musica.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.droxm.musica.MainActivity
import com.droxm.musica.R
import com.droxm.musica.data.PlayerMemory
import com.droxm.musica.data.Prefs
import com.droxm.musica.data.toMediaItem
import com.droxm.musica.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Widget con lo que está sonando y los botones de anterior, reproducir y siguiente. */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context)

    override fun onReceive(context: Context, intent: Intent) {
        when (val action = intent.action) {
            TOGGLE, NEXT, PREVIOUS -> withPlayer(context) { player ->
                if (player.mediaItemCount == 0) {
                    // Recién arrancado: vuelve a poner lo último que sonaba.
                    val saved = PlayerMemory(context).load() ?: return@withPlayer
                    player.setMediaItems(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs)
                    player.prepare()
                }
                when (action) {
                    NEXT -> player.seekToNext()
                    PREVIOUS -> player.seekToPrevious()
                    else -> if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
                        player.pause()
                        return@withPlayer
                    }
                }
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                player.play()
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val TOGGLE = "com.droxm.musica.widget.TOGGLE"
        private const val NEXT = "com.droxm.musica.widget.NEXT"
        private const val PREVIOUS = "com.droxm.musica.widget.PREVIOUS"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private var drawing: Job? = null

        /** Lo llama el reproductor cuando cambia el tema o se pausa. */
        fun show(context: Context, title: String, artist: String, artwork: Uri?, playing: Boolean) {
            prefs(context).edit()
                .putString("title", title).putString("artist", artist)
                .putString("art", artwork?.toString().orEmpty()).putBoolean("playing", playing)
                .apply()
            render(context)
        }

        fun paused(context: Context) {
            prefs(context).edit().putBoolean("playing", false).apply()
            render(context)
        }

        private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

        private fun render(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, PlayerWidget::class.java))
            if (ids.isEmpty()) return
            Prefs.init(app)
            val state = prefs(app)
            val art = state.getString("art", "").orEmpty()
            drawing?.cancel()
            drawing = scope.launch {
                val cover = if (art.isEmpty()) null else coverBitmap(app, Uri.parse(art))
                manager.updateAppWidget(ids, views(app, state.getString("title", "").orEmpty(),
                    state.getString("artist", "").orEmpty(), cover, state.getBoolean("playing", false)))
            }
        }

        private fun views(context: Context, title: String, artist: String, cover: Bitmap?, playing: Boolean) =
            RemoteViews(context.packageName, R.layout.widget_player).apply {
                setTextViewText(R.id.widget_title, title.ifEmpty { "Droxm Music" })
                setTextViewText(R.id.widget_artist, if (title.isEmpty()) tr("Tocá para abrir") else artist)
                if (cover != null) setImageViewBitmap(R.id.widget_cover, cover)
                else setImageViewResource(R.id.widget_cover, R.drawable.ic_widget_play)
                setImageViewResource(R.id.widget_toggle, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
                setOnClickPendingIntent(R.id.widget_root, MainActivity.open(context, null))
                setOnClickPendingIntent(R.id.widget_previous, command(context, PREVIOUS))
                setOnClickPendingIntent(R.id.widget_toggle, command(context, TOGGLE))
                setOnClickPendingIntent(R.id.widget_next, command(context, NEXT))
            }

        private fun command(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, PlayerWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
