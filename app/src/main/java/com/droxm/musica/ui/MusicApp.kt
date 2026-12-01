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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droxm.musica.MusicViewModel
import com.droxm.musica.data.DownloadState
import com.droxm.musica.data.Downloads
import com.droxm.musica.data.OnlineSong
import com.droxm.musica.data.Song

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Inicio", Icons.Rounded.Home),
    EXPLORE("Explorar", Icons.Rounded.GridView),
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic),
    SEARCH("Buscar", Icons.Rounded.Search),
}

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
        val write = if (Build.VERSION.SDK_INT <= 28) listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE) else emptyList()
        launcher.launch((listOf(audioPermission) + write + extra).toTypedArray())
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
    val queue by vm.queue.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val onlineSongs by vm.onlineSongs.collectAsStateWithLifecycle()
    val downloads by Downloads.active.collectAsStateWithLifecycle()
    val savedDownloads by Downloads.saved.collectAsStateWithLifecycle()
    val downloadStates = remember(downloads, savedDownloads) {
        buildMap {
            savedDownloads.keys.forEach { put(it, DownloadState.Done) }
            putAll(downloads)
        }
    }
    // Cuando termina una descarga, la biblioteca la levanta sin esperar a reabrir.
    LaunchedEffect(savedDownloads.size) {
        if (savedDownloads.isNotEmpty()) vm.loadLibrary()
    }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var playingFrom by rememberSaveable { mutableStateOf("") }
    var loggingIn by rememberSaveable { mutableStateOf(false) }
    var accountDialog by remember { mutableStateOf(false) }
    val account by vm.account.collectAsStateWithLifecycle()

    // Acá arriba para no perder el scroll al cambiar de pantalla.
    val homeList = rememberLazyListState()
    val exploreList = rememberLazyListState()
    val libraryList = rememberLazyListState()
    val searchList = rememberLazyListState()

    val current = remember(player.currentId, library.songs, onlineSongs) {
        player.currentId?.let { id ->
            library.songs.firstOrNull { it.id == id } ?: onlineSongs[id]
        }
    }
    val focus = LocalFocusManager.current
    val open: (String) -> Unit = {
        detail = it
        expanded = false
        focus.clearFocus()
    }
    val actions = SongActions(
        toggleFavorite = { vm.toggleFavorite(it.id) },
        playNext = vm::playNext,
        openArtist = { open(Detail.artist(it)) },
        openAlbum = { open(Detail.album(it)) },
    )
    val play: (List<Song>, Int, String) -> Unit = { songs, index, from ->
        playingFrom = from
        focus.clearFocus()
        vm.play(songs, index)
    }
    val playOnline: (List<OnlineSong>, Int, String) -> Unit = { results, index, from ->
        playingFrom = from
        focus.clearFocus()
        vm.playOnline(results, index)
    }

    BackHandler(enabled = !expanded && (detail != null || tab != Tab.HOME)) {
        if (detail != null) detail = null else tab = Tab.HOME
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // La lista pasa por debajo de las barras flotantes; su alto se usa como margen.
        var barsHeight by remember { mutableIntStateOf(0) }
        val barsPadding = with(LocalDensity.current) { barsHeight.toDp() }
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val padding = PaddingValues(bottom = barsPadding + 8.dp)

        val openDetail = detail
        // Las páginas de detalle dibujan por debajo de la barra de estado.
        val showsDetail = openDetail != null && (granted || tab == Tab.SEARCH)

        Box(Modifier.fillMaxSize().padding(top = if (showsDetail) 0.dp else statusBar)) {
            // La búsqueda online funciona aunque no haya permiso para leer música.
            if (!granted && tab != Tab.SEARCH) {
                Message("Necesito permiso para leer la música de tu celular.", Modifier.align(Alignment.Center)) {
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
            } else if (openDetail != null) {
                // key: cada página arranca con su propio scroll.
                key(openDetail) {
                    DetailScreen(
                        openDetail, Detail.songs(openDetail, library.songs, library.favorites),
                        library.favorites, player.currentId, padding, actions,
                        onBack = { detail = null }, onPlay = play,
                    )
                }
            } else if (tab != Tab.SEARCH && library.loading && library.songs.isEmpty()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                when (tab) {
                    Tab.HOME ->
                        if (library.songs.isEmpty()) {
                            Message("No encontré música en el celular.", Modifier.align(Alignment.Center)) {
                                Button(vm::loadLibrary) { Text("Volver a escanear") }
                                // Sin música local no se ve el inicio, así que la cuenta queda acá.
                                TextButton({ if (account.name == null) loggingIn = true else accountDialog = true }) {
                                    Text(account.name ?: "Iniciar sesión")
                                }
                            }
                        } else {
                            HomeScreen(
                                library.songs, library.history, library.favorites, player.currentId,
                                homeList, padding, actions, play, vm::loadLibrary,
                                accountName = account.name,
                                onAccount = { if (account.name == null) loggingIn = true else accountDialog = true },
                            )
                        }
                    Tab.EXPLORE -> ExploreScreen(library.songs, exploreList, padding, open)
                    Tab.LIBRARY -> LibraryScreen(library.songs, library.favorites, libraryList, padding, open)
                    Tab.SEARCH -> SearchScreen(
                        search, library.songs, library.favorites, player.currentId, searchList,
                        padding, actions, downloadStates, vm::setSearchQuery, vm::retrySearch,
                        play, playOnline, vm::downloadOnline,
                    )
                }
            }
            library.error?.let {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
        }

        if (!showsDetail && (granted || tab == Tab.SEARCH)) {
            val list = when (tab) {
                Tab.HOME -> homeList
                Tab.EXPLORE -> exploreList
                Tab.LIBRARY -> libraryList
                Tab.SEARCH -> searchList
            }
            val collapsed by rememberScrolledPast(list, if (tab == Tab.SEARCH) 48.dp else 110.dp)
            CollapsingBar(if (tab == Tab.HOME) "Escuchar ahora" else tab.label, collapsed)
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { barsHeight = it.height }
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (current != null) MiniPlayer(current, player, vm) {
                focus.clearFocus()
                expanded = true
            }
            BottomBar(tab) {
                tab = it
                detail = null
                focus.clearFocus()
            }
        }

        if (accountDialog) {
            AlertDialog(
                onDismissRequest = { accountDialog = false },
                title = { Text(account.name.orEmpty()) },
                text = { Text("La cuenta se usa para buscar, reproducir y descargar música online.") },
                confirmButton = {
                    TextButton({
                        accountDialog = false
                        clearBrowserSession()
                        vm.signOut()
                    }) { Text("Cerrar sesión") }
                },
                dismissButton = { TextButton({ accountDialog = false }) { Text("Volver") } },
            )
        }

        AnimatedVisibility(
            visible = expanded && current != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            // Se recuerda el último tema para que la animación de salida tenga qué dibujar.
            var shown by remember { mutableStateOf(current) }
            if (current != null) shown = current
            shown?.let { song ->
                BackHandler(enabled = expanded) { expanded = false }
                NowPlaying(
                    song = song,
                    state = player,
                    queue = queue,
                    library = remember(library.songs, onlineSongs) { library.songs + onlineSongs.values },
                    from = playingFrom.ifEmpty { song.album },
                    isFavorite = song.id in library.favorites,
                    actions = actions,
                    vm = vm,
                    onClose = { expanded = false },
                )
            }
        }

        if (loggingIn) {
            LoginScreen(
                verifying = account.verifying,
                error = account.error,
                onCaptured = { vm.signIn(it) { loggingIn = false } },
                onClose = {
                    vm.cancelSignIn()
                    loggingIn = false
                },
            )
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(GlassColor)
            .border(1.dp, GlassBorder, CircleShape)
            .padding(5.dp),
    ) {
        SlidingSelection(selected.ordinal, Tab.entries.size, Modifier.matchParentSize())
        Row(Modifier.fillMaxWidth()) {
            Tab.entries.forEach { tab ->
                val active = tab == selected
                val color by animateColorAsState(
                    if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "tabColor",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .selectable(active, role = Role.Tab) { onSelect(tab) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(tab.icon, null, tint = color)
                    Text(tab.label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
