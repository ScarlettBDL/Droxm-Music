package com.droxm.musica.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.data.Prefs
import com.droxm.musica.data.UserLists
import com.droxm.musica.i18n.tr
import com.droxm.musica.ui.MusicTheme
import com.droxm.musica.ui.TrackRow

/** Se abre al poner el widget: pregunta qué playlist mostrar. */
class PlaylistWidgetConfig : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(applicationContext)
        UserLists.init(applicationContext)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        // Salir sin elegir no deja el widget puesto.
        setResult(Activity.RESULT_CANCELED, result)
        if (widget == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val playlists = UserLists.playlists.value
        setContent {
            MusicTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LazyColumn(Modifier.systemBarsPadding()) {
                        item {
                            Text(
                                tr("Elegí una playlist"), Modifier.padding(20.dp),
                                fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        if (playlists.isEmpty()) {
                            item { Text(tr("Primero creá una playlist en la app."), Modifier.padding(horizontal = 20.dp)) }
                        }
                        items(playlists, key = { it.id }) { playlist ->
                            TrackRow(
                                playlist.songs.firstOrNull()?.artwork, playlist.name,
                                tr("%s canciones", playlist.songs.size),
                                onClick = {
                                    PlaylistWidget.assign(applicationContext, widget, playlist.id)
                                    setResult(Activity.RESULT_OK, result)
                                    finish()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
