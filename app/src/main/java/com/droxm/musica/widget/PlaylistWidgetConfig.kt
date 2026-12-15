package com.droxm.musica.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.auth.AuthStore
import com.droxm.musica.auth.Session
import com.droxm.musica.data.Catalog
import com.droxm.musica.data.CatalogItem
import com.droxm.musica.data.ItemKind
import com.droxm.musica.data.OfflineLists
import com.droxm.musica.data.RecentLists
import com.droxm.musica.data.UserLists
import com.droxm.musica.i18n.tr
import com.droxm.musica.pageKey
import com.droxm.musica.ui.MusicTheme
import com.droxm.musica.ui.SectionTitle
import com.droxm.musica.ui.TrackRow
import kotlinx.coroutines.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

private class Choice(val target: PlaylistTarget, val subtitle: String)

private class Section(val title: String, val choices: List<Choice>)

/** Las playlists y álbumes guardados en la cuenta de YouTube Music; [failed] si no se pudo pedir. */
private class Online(val sections: List<Section> = emptyList(), val failed: Boolean = false)

/** Se abre al poner el widget: pregunta qué playlist mostrar. */
class PlaylistWidgetConfig : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prepareLists(applicationContext)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        // Salir sin elegir no deja el widget puesto.
        setResult(Activity.RESULT_CANCELED, result)
        if (widget == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        val session = AuthStore(applicationContext).load()
        val recent = recent()
        val device = device()
        fun choose(target: PlaylistTarget) {
            PlaylistWidget.assign(applicationContext, widget, target)
            setResult(Activity.RESULT_OK, result)
            finish()
        }

        setContent {
            val online by produceState<Online?>(null) {
                value = if (session == null) Online() else fromAccount(session)
            }
            MusicTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Lo que ya está en "Recientes" no se repite más abajo.
                    val shown = recent.map { it.target.id.substringBefore('\n') }.toSet()
                    val account = online?.sections.orEmpty().map { section ->
                        Section(section.title, section.choices.filter { it.target.id.substringBefore('\n') !in shown })
                    }
                    val sections = (listOf(Section(tr("Recientes"), recent)) + account + device)
                        .filter { it.choices.isNotEmpty() }
                    LazyColumn(Modifier.systemBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        item {
                            Text(
                                tr("Elegí una playlist"), Modifier.padding(20.dp),
                                fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        sections.forEach { section(it, ::choose) }
                        when {
                            online == null -> item {
                                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            online?.failed == true -> note(tr("No se pudieron cargar las playlists de tu cuenta."))
                            session == null -> note(tr("Iniciá sesión en la app para ver tus playlists de YouTube Music."))
                        }
                        if (online != null && sections.isEmpty()) {
                            note(tr("Todavía no hay playlists. Abrí una en la app y va a aparecer acá."))
                        }
                    }
                }
            }
        }
    }

    private fun LazyListScope.section(section: Section, choose: (PlaylistTarget) -> Unit) {
        item { SectionTitle(section.title) }
        items(section.choices) { choice ->
            val art = choice.target.artwork.takeIf { it.isNotEmpty() }?.let(Uri::parse) ?: Uri.EMPTY
            TrackRow(art, choice.target.title, choice.subtitle, onClick = { choose(choice.target) })
        }
    }

    private fun LazyListScope.note(text: String) {
        item {
            Text(text, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    private fun recent(): List<Choice> = RecentLists.load(applicationContext).map {
        Choice(PlaylistTarget(PlaylistTarget.Kind.ONLINE, it.key, it.title, it.artwork), it.subtitle)
    }

    /** Lo que está en el teléfono: favoritos, las hechas en la app y las descargadas. */
    private fun device(): List<Section> {
        fun choice(kind: PlaylistTarget.Kind, id: String, title: String, art: String, count: Int) =
            Choice(PlaylistTarget(kind, id, title, art), tr("%s canciones", count))

        val favorites = UserLists.favorites.value.size
        val own = UserLists.playlists.value.filter { it.songs.isNotEmpty() }.map {
            choice(PlaylistTarget.Kind.OWN, it.id, it.name, it.songs.first().artwork.toString(), it.songs.size)
        }
        val liked = if (favorites == 0) emptyList() else listOf(
            choice(
                PlaylistTarget.Kind.FAVORITES, "", tr("Favoritos"),
                UserLists.saved.value.firstOrNull()?.artwork?.toString().orEmpty(), favorites,
            ),
        )
        val downloaded = OfflineLists.state.value.collections.filter { it.songs.isNotEmpty() }.map {
            choice(PlaylistTarget.Kind.DOWNLOADED, it.id, it.name, it.songs.first().artwork.toString(), it.songs.size)
        }
        return listOf(Section(tr("En este teléfono"), liked + own), Section(tr("Descargadas"), downloaded))
    }

    private suspend fun fromAccount(session: Session): Online {
        var failed = false
        val sections = listOf(
            tr("Tus playlists") to "FEmusic_liked_playlists",
            tr("Tus álbumes") to "FEmusic_liked_albums",
        ).map { (title, id) ->
            val items = try {
                Catalog.shelves(id, session).flatMap { it.items }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                failed = true
                emptyList<CatalogItem>()
            }
            val choices = items
                .filter { it.browseId != null && (it.kind == ItemKind.PLAYLIST || it.kind == ItemKind.ALBUM) }
                .distinctBy { it.key }
                .map {
                    Choice(
                        PlaylistTarget(
                            PlaylistTarget.Kind.ONLINE, pageKey(it.browseId!!, it.params), it.title,
                            it.artworkUrl.orEmpty(),
                        ),
                        it.subtitle,
                    )
                }
            Section(title, choices)
        }
        return Online(sections, failed)
    }
}
