package com.droxm.musica.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import com.droxm.musica.MainActivity
import com.droxm.musica.R
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.toMediaItem
import com.droxm.musica.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Widget de una playlist: se toca la carátula para abrirla y el botón para reproducirla. */
class PlaylistWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        render(context, id)

    override fun onDeleted(context: Context, ids: IntArray) {
        val editor = prefs(context).edit()
        ids.forEach {
            editor.remove(key(it))
            forgetSongs(context, it)
        }
        editor.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PLAY) return super.onReceive(context, intent)
        val app = context.applicationContext
        val widget = intent.data?.lastPathSegment?.toIntOrNull() ?: return
        prepareLists(app)
        val target = target(app, widget) ?: return
        val pending = goAsync()
        scope.launch {
            val online = target.kind == PlaylistTarget.Kind.ONLINE
            // Con lo guardado arranca al instante; la primera vez se pide solo la primera tanda.
            val songs = (if (online) cachedSongs(app, widget) else emptyList()).ifEmpty {
                withTimeoutOrNull(8_000) { targetSongs(app, widget, target, pages = 1) }.orEmpty()
            }
            if (songs.isEmpty()) {
                pending.finish()
                return@launch
            }
            connectPlayer(app, pending) { player ->
                val first = if (player.shuffleModeEnabled) songs.indices.random() else 0
                player.setMediaItems(songs.map { it.toMediaItem() }, first, 0L)
                player.prepare()
                player.play()
            }
            // Para la próxima vez, por si la playlist cambió.
            if (online) targetSongs(app, widget, target)
        }
    }

    companion object {
        private const val PLAY = "com.droxm.musica.widget.PLAY_LIST"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        private fun key(widget: Int) = "list_$widget"

        private fun target(context: Context, widget: Int): PlaylistTarget? =
            prefs(context).getString(key(widget), null)?.let(PlaylistTarget::decode)

        fun assign(context: Context, widget: Int, target: PlaylistTarget) {
            val app = context.applicationContext
            forgetSongs(app, widget)
            prefs(app).edit().putString(key(widget), target.encode()).apply()
            render(app, widget)
            if (target.kind == PlaylistTarget.Kind.ONLINE) scope.launch { targetSongs(app, widget, target) }
        }

        /** Para cuando cambian las playlists: nombre, carátula o que se borró. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, PlaylistWidget::class.java)).forEach { render(context, it) }
        }

        private fun render(context: Context, widget: Int) {
            val app = context.applicationContext
            prepareLists(app)
            val target = target(app, widget) ?: return
            var title = target.title
            var artwork = target.artwork.takeIf { it.isNotEmpty() }?.let(Uri::parse)
            // Las propias pueden haber cambiado de nombre o de carátula desde que se eligieron.
            if (target.kind == PlaylistTarget.Kind.OWN) {
                val playlist = UserLists.playlists.value.firstOrNull { it.id == target.id }
                title = playlist?.name ?: tr("Playlist eliminada")
                artwork = playlist?.songs?.firstOrNull()?.artwork
            }
            scope.launch {
                val manager = AppWidgetManager.getInstance(app)
                val cover = coverBitmap(app, artwork, 480)
                val (width, height) = widgetSize(manager, widget, 160, 160)
                val scale = drawScale(app, width)
                val (background, pill) = withContext(Dispatchers.Default) {
                    draw(cover, (width * scale).toInt(), (height * scale).toInt(), scale)
                }
                val views = RemoteViews(app.packageName, R.layout.widget_playlist).apply {
                    setImageViewBitmap(R.id.widget_cover, background)
                    setImageViewBitmap(R.id.widget_pill, pill)
                    setTextViewText(R.id.widget_title, title)
                    setInt(R.id.widget_toggle, "setColorFilter", Color.BLACK)
                    setOnClickPendingIntent(R.id.widget_root, MainActivity.open(app, target.route))
                    setOnClickPendingIntent(
                        R.id.widget_toggle,
                        PendingIntent.getBroadcast(
                            app, 0,
                            // El dato distingue un PendingIntent de otro.
                            Intent(app, PlaylistWidget::class.java).setAction(PLAY)
                                .setData(Uri.parse("droxm-widget:///$widget")),
                            PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                }
                manager.updateAppWidget(widget, views)
            }
        }

        /** El fondo con la carátula y la barra de vidrio, que desenfoca la parte que tapa. */
        private fun draw(cover: Bitmap?, width: Int, height: Int, scale: Float): Pair<Bitmap, Bitmap> {
            val margin = (PILL_MARGIN * scale).toInt()
            val pillWidth = (width - margin * 2).coerceAtLeast(1)
            val pillHeight = (PILL_HEIGHT * scale).toInt().coerceIn(1, height)
            val background =
                if (cover == null) glassPanel(null, width, height, 26 * scale, 1.2f * scale)
                else roundedArt(cover, width, height, 26 * scale, 1.2f * scale)
            val behind = cover?.let {
                val full = cropTo(it, width, height)
                Bitmap.createBitmap(full, margin.coerceAtMost(width - 1), (height - pillHeight - margin).coerceAtLeast(0),
                    pillWidth.coerceAtMost(width - margin), pillHeight)
            }
            return background to glassPanel(behind, pillWidth, pillHeight, pillHeight / 2f, scale, shade = 0x55)
        }

        /* Las mismas medidas que en widget_playlist.xml, en dp. */
        private const val PILL_HEIGHT = 52
        private const val PILL_MARGIN = 8
    }
}
