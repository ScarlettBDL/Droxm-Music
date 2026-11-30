@file:OptIn(ExperimentalMaterial3Api::class)

package com.droxm.musica.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droxm.musica.MusicViewModel

private enum class Tab(val label: String) { SONGS("Canciones"), FAVORITES("Favoritos") }

@Composable
fun MusicApp(vm: MusicViewModel) {
    val context = LocalContext.current
    val audioPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    fun isGranted() =
        ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(isGranted()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted = isGranted() }
    val requestPermissions = {
        val extra = if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        launcher.launch((listOf(audioPermission) + extra).toTypedArray())
    }
    LaunchedEffect(Unit) { if (!granted) requestPermissions() }
    // Al volver a la app: revisa el permiso y vuelve a escanear.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = isGranted()
        if (granted) vm.loadLibrary()
    }
    LaunchedEffect(granted) { if (granted) vm.loadLibrary() }

    val library by vm.library.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.SONGS) }
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }

    // Fuera de la lista para no perder el scroll al abrir el reproductor.
    val listState = rememberLazyListState()

    val current = remember(player.currentId, library.songs) {
        library.songs.firstOrNull { it.id == player.currentId }
    }
    val visible = remember(library.songs, library.favorites, tab, query) {
        val needle = query.trim()
        library.songs.filter {
            (tab == Tab.SONGS || it.id in library.favorites) &&
                (needle.isEmpty() || it.title.contains(needle, true) ||
                    it.artist.contains(needle, true) || it.album.contains(needle, true))
        }
    }

    if (expanded && current != null) {
        BackHandler { expanded = false }
        NowPlaying(current, player, current.id in library.favorites, vm) { expanded = false }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Tu música", fontWeight = FontWeight.Bold) })
        },
        bottomBar = {
            Column {
                if (current != null) MiniPlayer(current, player, vm) { expanded = true }
                NavigationBar {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = {
                                Icon(
                                    if (item == Tab.SONGS) Icons.Rounded.LibraryMusic else Icons.Rounded.Favorite,
                                    null,
                                )
                            },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!granted) {
                Message("Necesito permiso para leer la música de tu celular.") {
                    Button(onClick = requestPermissions) { Text("Dar permiso") }
                    // Si Android ya no muestra el diálogo, queda activarlo desde Ajustes.
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                        )
                    }) { Text("Abrir ajustes") }
                }
                return@Column
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Buscar canción, artista o álbum") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Borrar búsqueda") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
            )
            library.error?.let {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
            when {
                library.loading && library.songs.isEmpty() ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                visible.isEmpty() -> Message(
                    when {
                        query.isNotBlank() -> "No hay resultados."
                        tab == Tab.FAVORITES -> "Todavía no tenés favoritos. Tocá el corazón en una canción."
                        else -> "No encontré música en el celular."
                    }
                )
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    itemsIndexed(visible, key = { _, song -> song.id }) { index, song ->
                        SongRow(
                            song = song,
                            isCurrent = song.id == player.currentId,
                            isFavorite = song.id in library.favorites,
                            onClick = { vm.play(visible, index) },
                            onFavorite = { vm.toggleFavorite(song.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, actions: @Composable ColumnScope.() -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        actions()
    }
}
