package com.droxm.musica.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.droxm.musica.MainActivity
import com.droxm.musica.R
import com.droxm.musica.data.Prefs
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.toMediaItem
import com.droxm.musica.i18n.tr
import com.droxm.musica.ui.Detail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Widget de una playlist: se toca la carátula para abrirla y el botón para reproducirla. */
class PlaylistWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val editor = prefs(context).edit()
        ids.forEach { editor.remove(key(it)) }
        editor.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PLAY) return super.onReceive(context, intent)
        UserLists.init(context)
        val id = intent.data?.lastPathSegment
        val songs = UserLists.playlists.value.firstOrNull { it.id == id }?.songs.orEmpty()
        if (songs.isEmpty()) return
        withPlayer(context) { player ->
            player.setMediaItems(songs.map { it.toMediaItem() }, 0, 0L)
            player.prepare()
            player.play()
        }
    }

    companion object {
        private const val PLAY = "com.droxm.musica.widget.PLAY_LIST"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        private fun key(widget: Int) = "list_$widget"

        fun assign(context: Context, widget: Int, playlist: String) {
            prefs(context).edit().putString(key(widget), playlist).apply()
            render(context, widget)
        }

        /** Para cuando cambian las playlists: nombre, carátula o que se borró. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, PlaylistWidget::class.java)).forEach { render(context, it) }
        }

        private fun render(context: Context, widget: Int) {
            val app = context.applicationContext
            val id = prefs(app).getString(key(widget), null) ?: return
            Prefs.init(app)
            UserLists.init(app)
            val playlist = UserLists.playlists.value.firstOrNull { it.id == id }
            scope.launch {
                val cover = coverBitmap(app, playlist?.songs?.firstOrNull()?.artwork, 320)
                val views = RemoteViews(app.packageName, R.layout.widget_playlist).apply {
                    setTextViewText(R.id.widget_title, playlist?.name ?: tr("Playlist eliminada"))
                    if (cover != null) setImageViewBitmap(R.id.widget_cover, cover)
                    else setImageViewResource(R.id.widget_cover, R.drawable.widget_background)
                    setOnClickPendingIntent(
                        R.id.widget_root, MainActivity.open(app, playlist?.let { Detail.playlist(it.id) }),
                    )
                    setOnClickPendingIntent(
                        R.id.widget_toggle,
                        PendingIntent.getBroadcast(
                            app, 0,
                            // El dato distingue un PendingIntent de otro.
                            Intent(app, PlaylistWidget::class.java).setAction(PLAY)
                                .setData(Uri.parse("droxm-widget:///$id")),
                            PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                }
                AppWidgetManager.getInstance(app).updateAppWidget(widget, views)
            }
        }
    }
}
