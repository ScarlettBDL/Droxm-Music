package com.droxm.musica.ui

import com.droxm.musica.MainActivity
import com.droxm.musica.i18n.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.droxm.musica.pageKey
import com.droxm.musica.data.SearchFilter
import com.droxm.musica.data.Downloads
import com.droxm.musica.data.OfflineLists
import com.droxm.musica.data.UserLists
import com.droxm.musica.data.OnlineSong
import com.droxm.musica.data.Song

private const val PAGE = Detail.PAGE
private const val SETTINGS = "settings"

/** Abre los ajustes; el encabezado de cada pestaña lo usa para mostrar el engranaje. */
val LocalOpenSettings = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

private enum class Tab(val label: String, val icon: ImageVector, val outline: ImageVector) {
    HOME("Inicio", Icons.Rounded.Home, Icons.Outlined.Home),
    EXPLORE("Explorar", Icons.Rounded.GridView, Icons.Outlined.GridView),
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    SEARCH("Buscar", Icons.Rounded.Search, Icons.Rounded.Search),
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
    // Al abrir solo se piden los permisos generales; el de leer música se pide en "Local".
    val startPermissions = buildList {
        // Las notificaciones se piden en la bienvenida.
        if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
    val requestAudio = { launcher.launch(arrayOf(audioPermission)) }
    LaunchedEffect(Unit) {
        if (startPermissions.isNotEmpty()) launcher.launch(startPermissions.toTypedArray())
    }
    // Al volver a la app: revisa el permiso y vuelve a escanear.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = isGranted()
        if (granted) vm.loadLibrary()
    }
    LaunchedEffect(granted) { if (granted) vm.loadLibrary() }

    val library by vm.library.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val search by vm.catalog.search.collectAsStateWithLifecycle()
    val home by vm.catalog.home.collectAsStateWithLifecycle()
    val explore by vm.catalog.explore.collectAsStateWithLifecycle()
    val onlineLibrary by vm.catalog.library.collectAsStateWithLifecycle()
    val pages by vm.catalog.pages.collectAsStateWithLifecycle()
    val onlineSongs by vm.onlineSongs.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val onlineFavorites by vm.savedSongs.collectAsStateWithLifecycle()
    var newPlaylist by remember { mutableStateOf(false) }
    val savedDownloads by Downloads.saved.collectAsStateWithLifecycle()
    // Cuando termina una descarga, la biblioteca la levanta sin esperar a reabrir.
    LaunchedEffect(savedDownloads.size) {
        if (savedDownloads.isNotEmpty() && isGranted()) vm.loadLibrary()
    }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // Páginas abiertas encima de la pestaña; "atrás" vuelve de a una.
    var stack by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var source by rememberSaveable { mutableStateOf(LibrarySource.ONLINE) }
    var localFilter by rememberSaveable { mutableStateOf("") }
    var offlineFilter by rememberSaveable { mutableStateOf("") }
    val offlineState by vm.offline.collectAsStateWithLifecycle()
    // Se relee al abrir la pestaña y cada vez que cambia el tema (el anterior ya quedó completo).
    LaunchedEffect(source, tab, player.currentId, savedDownloads.size) {
        if (tab == Tab.LIBRARY) vm.refreshOffline()
    }
    val offlineLists by OfflineLists.state.collectAsStateWithLifecycle()
    // Sin conexión solo sirve lo descargado o lo que quedó entero en la caché.
    val offlinePlaylists = remember(offlineLists, playlists, savedDownloads, offlineState) {
        val cached = offlineState.songs.map { it.id }.toSet()
        fun playable(song: Song) = song.isLocal || song.id in cached ||
            song.uri.lastPathSegment in savedDownloads
        // En las propias tiene que haber algo online: las de puros archivos ya están en Local.
        val own = playlists.filter { list -> list.songs.any { !it.isLocal } }
        (offlineLists.collections + own).mapNotNull { list ->
            val songs = list.songs.filter(::playable).map { song ->
                offlineLists.songs[song.uri.lastPathSegment]?.takeIf { !song.isLocal } ?: song
            }
            if (songs.isEmpty()) null else list.copy(songs = songs)
        }
    }
    val pageStates = rememberSaveableStateHolder()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var playingFrom by rememberSaveable { mutableStateOf("") }
    var loggingIn by rememberSaveable { mutableStateOf(false) }
    val onboarded by com.droxm.musica.data.Prefs.onboarded.collectAsStateWithLifecycle()
    val newRelease by com.droxm.musica.update.UpdateChecker.available.collectAsStateWithLifecycle()
    val updateScope = rememberCoroutineScope()
    // Al abrir la app (o volver a ella) se busca una versión nueva, como mucho cada 6 horas.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        updateScope.launch { com.droxm.musica.update.UpdateChecker.checkIfDue(context) }
    }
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
        if (stack.lastOrNull() != it) stack = ArrayList(stack + it)
        expanded = false
        focus.clearFocus()
    }
    val goBack = {
        stack.lastOrNull()?.let(pageStates::removeState)
        stack = ArrayList(stack.dropLast(1))
    }
    val goTo: (Tab) -> Unit = {
        tab = it
        stack.forEach(pageStates::removeState)
        stack = arrayListOf()
        focus.clearFocus()
    }
    val actions = SongActions(
        toggleFavorite = vm::toggleFavorite,
        playNext = vm::playNext,
        openArtist = { song ->
            if (song.isLocal) {
                source = LibrarySource.LOCAL
                if (tab != Tab.LIBRARY) goTo(Tab.LIBRARY)
                open(Detail.artist(song.artist))
            } else {
                // De un tema online solo se sabe el nombre: se busca el perfil.
                goTo(Tab.SEARCH)
                expanded = false
                vm.catalog.submit(song.artist.substringBefore(','), SearchFilter.ARTISTS)
            }
        },
        openAlbum = {
            source = LibrarySource.LOCAL
            if (tab != Tab.LIBRARY) goTo(Tab.LIBRARY)
            open(Detail.album(it))
        },
        addToQueue = vm::addToQueue,
        playlists = playlists,
        addToPlaylist = vm::addToPlaylist,
        createPlaylist = vm::createPlaylist,
        playNextAll = vm::playNextAll,
        addAllToQueue = vm::addAllToQueue,
        savePlaylist = vm::savePlaylist,
        addAllToPlaylist = vm::addAllToPlaylist,
        downloadAll = vm::downloadSongs,
        deleteDownload = vm::deleteDownload,
        findMore = {
            goTo(Tab.SEARCH)
            expanded = false
        },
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

    val catalogActions = CatalogActions(
        currentVideoId = current?.uri?.takeIf { it.scheme == "droxm-stream" }?.lastPathSegment,
        songActions = actions,
        favorites = library.favorites,
        toSong = vm::asSong,
        play = playOnline,
        playNext = vm::playNextOnline,
        openPage = { id, params -> open(PAGE + pageKey(id, params)) },
    )
    val onAccount = { if (account.name == null) loggingIn = true else accountDialog = true }

    BackHandler(enabled = !expanded && (stack.isNotEmpty() || tab != Tab.HOME)) {
        if (stack.isNotEmpty()) goBack() else goTo(Tab.HOME)
    }

    val requested by vm.route.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        requested?.let {
            open(it)
            vm.routeOpened()
        }
    }

    CompositionLocalProvider(LocalOpenSettings provides { open(SETTINGS) }) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Resplandor de color arriba: da profundidad al negro liso.
        Box(
            Modifier.fillMaxWidth().height(320.dp).background(
                Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), Color.Transparent))
            )
        )
        // La lista pasa por debajo de las barras flotantes; su alto se usa como margen.
        var barsHeight by remember { mutableIntStateOf(0) }
        val barsPadding = with(LocalDensity.current) { barsHeight.toDp() }
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val padding = PaddingValues(bottom = barsPadding + 8.dp)

        val route = stack.lastOrNull()

        // Las páginas dibujan por debajo de la barra de estado.
        Box(Modifier.fillMaxSize().padding(top = if (route != null) 0.dp else statusBar)) {
            AnimatedContent(
                route,
                transitionSpec = {
                    // Una página nueva entra desde la derecha; al volver sale hacia ahí.
                    val forward = targetState != null
                    (fadeIn(tween(260)) + slideInHorizontally(tween(300)) { if (forward) it / 6 else -it / 8 })
                        .togetherWith(fadeOut(tween(160)))
                },
                label = "route",
            ) { route ->
            if (route != null) {
                // Cada página guarda su propio scroll al volver.
                pageStates.SaveableStateProvider(route) {
                    if (route == SETTINGS) {
                        SettingsScreen(
                            vm, account, padding, onBack = goBack, onAccount = onAccount,
                            onDownloads = { open(MainActivity.ROUTE_DOWNLOADS) },
                        )
                    } else if (route == MainActivity.ROUTE_DOWNLOADS) {
                        DownloadsScreen(vm, padding, onBack = goBack, onPlay = play)
                    } else if (route.startsWith(PAGE)) {
                        val key = route.removePrefix(PAGE)
                        CatalogScreen(
                            pages[key], padding, catalogActions,
                            onBack = goBack,
                            onLoad = { vm.catalog.loadPage(key) },
                            onRetry = { vm.catalog.loadPage(key, force = true) },
                        )
                    } else {
                        val playlist = playlists.firstOrNull { route == Detail.playlist(it.id) }
                        val saved = offlinePlaylists.firstOrNull { route == Detail.offline(it.id) }
                        DetailScreen(
                            route,
                            saved?.songs ?: Detail.songs(route, library.songs, library.favorites, onlineFavorites, playlists),
                            library.favorites, player.currentId, padding, actions,
                            onBack = goBack, onPlay = play,
                            titleOverride = playlist?.name ?: saved?.name,
                            onDelete = playlist?.let { p -> { goBack(); vm.deletePlaylist(p.id) } }
                                ?: saved?.takeIf { s -> offlineLists.collections.any { it.id == s.id } }
                                    ?.let { s -> { goBack(); OfflineLists.removeCollection(s.id) } },
                            onRemoveSong = playlist?.let { p -> { song -> vm.removeFromPlaylist(p.id, song.id) } },
                            editing = playlist,
                            onRename = { name -> playlist?.let { UserLists.renamePlaylist(it.id, name) } },
                            onMove = { from, to -> playlist?.let { UserLists.moveInPlaylist(it.id, from, to) } },
                        )
                    }
                }
            } else {
                Crossfade(tab, animationSpec = tween(240), label = "tab") { tab ->
                when (tab) {
                    Tab.HOME -> HomeScreen(
                        home, account.name, homeList, padding, catalogActions,
                        onAccount = onAccount,
                        onLoad = { vm.catalog.loadHome() },
                        onRefresh = { vm.catalog.loadHome(force = true) },
                        onMore = vm.catalog::moreHome,
                    )
                    Tab.EXPLORE -> ExploreScreen(
                        explore, account.name, exploreList, padding, catalogActions,
                        onAccount = onAccount,
                        onLoad = { vm.catalog.loadExplore() },
                        onRetry = { vm.catalog.loadExplore(force = true) },
                    )
                    Tab.LIBRARY -> LibraryScreen(
                        source, { source = it }, onlineLibrary, account.name, libraryList,
                        padding, catalogActions,
                        onAccount = onAccount,
                        onLoadOnline = { vm.catalog.loadLibrary() },
                        onRetryOnline = { vm.catalog.loadLibrary(force = true) },
                        offline = {
                            offlineSection(
                                offlineState, library.favorites, offlineFilter, player.currentId, actions,
                                playlists = offlinePlaylists,
                                onOpen = open,
                                onFilter = { offlineFilter = it },
                                onClear = vm::clearOffline,
                                onPlay = play,
                            )
                        },
                    ) {
                        localSection(
                            library, granted, localFilter, player.currentId, actions,
                            playlists, onlineFavorites, { newPlaylist = true },
                            onFilter = { localFilter = it },
                            onPermission = requestAudio,
                            onSettings = {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null),
                                    )
                                )
                            },
                            onRescan = vm::loadLibrary,
                            onOpen = open,
                            onPlay = play,
                        )
                    }
                    Tab.SEARCH -> SearchScreen(
                        search, explore, searchList, padding, catalogActions,
                        SearchActions(
                            setQuery = vm.catalog::setQuery,
                            submit = { vm.catalog.submit(it) },
                            setFilter = vm.catalog::setFilter,
                            retry = vm.catalog::retrySearch,
                            remember = vm.catalog::remember,
                            forget = vm.catalog::forget,
                            loadExplore = { vm.catalog.loadExplore(force = vm.catalog.explore.value.error != null) },
                        ),
                    )
                }
                }
            }
            }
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
            AnimatedVisibility(
                current != null,
                enter = slideInVertically(spring(dampingRatio = 0.75f)) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                var last by remember { mutableStateOf(current) }
                if (current != null) last = current
                last?.let {
                    MiniPlayer(it, player, vm) {
                        focus.clearFocus()
                        expanded = true
                    }
                }
            }
            // El resto de la barra se acomoda con suavidad cuando el minirreproductor entra o sale.
            Spacer(Modifier.height(0.dp))
            BottomBar(tab, goTo)
        }

        if (accountDialog) {
            AccountSheet(
                accounts = account.accounts,
                onSwitch = {
                    accountDialog = false
                    vm.switchAccount(it)
                },
                onAdd = {
                    accountDialog = false
                    // El navegador interno conserva la sesión anterior: se limpia para poder elegir otra.
                    clearBrowserSession()
                    loggingIn = true
                },
                onSignOut = {
                    accountDialog = false
                    clearBrowserSession()
                    vm.signOut(it)
                },
                onShareLog = {
                    accountDialog = false
                    val log = com.droxm.musica.data.PlayLog.tail().ifBlank { tr("(registro vacío)") }
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log),
                            tr("Compartir registro"),
                        ),
                    )
                },
                onDismiss = { accountDialog = false },
            )
        }

        if (newPlaylist) NewPlaylistDialog(
            onCreate = { name ->
                newPlaylist = false
                vm.createPlaylist(name)
            },
            onDismiss = { newPlaylist = false },
        )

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

        if (onboarded) newRelease?.let { release ->
            UpdateDialog(
                release, com.droxm.musica.update.UpdateChecker.installedVersion(context),
                onDownload = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(release.apkUrl ?: release.pageUrl))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    com.droxm.musica.update.UpdateChecker.dismiss()
                },
                onLater = { com.droxm.musica.update.UpdateChecker.remindLater(context) },
            )
        }

        if (!onboarded) {
            Welcome(
                signedInAs = account.name,
                onLogin = { loggingIn = true },
                onFinish = { com.droxm.musica.data.Prefs.setOnboarded(true) },
            )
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
                    Icon(if (active) tab.icon else tab.outline, null, tint = color)
                    Text(tr(tab.label), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
