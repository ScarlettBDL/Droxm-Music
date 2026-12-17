package com.droxm.musica

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import com.droxm.musica.ui.MusicApp
import com.droxm.musica.ui.MusicTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MusicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.droxm.musica.data.Prefs.init(applicationContext)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        if (savedInstanceState == null) handle(intent)
        setContent { MusicTheme { MusicApp(viewModel) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_ROUTE)?.let(viewModel::openRoute)
        // Reabrir desde recientes repite el último intent: el link ya se abrió.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let(viewModel::openLink)
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(viewModel::openLink)
        }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val ROUTE_DOWNLOADS = "downloads"

        fun intent(context: Context, route: String?): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply { route?.let { putExtra(EXTRA_ROUTE, it) } }

        /** Un PendingIntent distinto por ruta: si no, Android reutiliza el primero. */
        fun open(context: Context, route: String?): PendingIntent = PendingIntent.getActivity(
            context, route.hashCode(), intent(context, route),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
