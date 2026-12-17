package com.droxm.musica

import com.droxm.musica.data.toSong
import com.droxm.musica.data.UserLists
import com.droxm.musica.i18n.tr
import com.droxm.musica.auth.Session
import com.droxm.musica.data.Catalog
import com.droxm.musica.data.CatalogItem
import com.droxm.musica.data.CatalogPage
import com.droxm.musica.data.ExplorePage
import com.droxm.musica.data.SearchFilter
import com.droxm.musica.data.SearchHistory
import com.droxm.musica.data.Shelf
import com.droxm.musica.data.YouTubeMusic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Algo que se pide por red: cargando, listo o con error. */
data class Load<T>(val loading: Boolean = false, val data: T? = null, val error: String? = null)

data class HomeState(
    val loading: Boolean = false,
    val shelves: List<Shelf> = emptyList(),
    val continuation: String? = null,
    val loadingMore: Boolean = false,
    val error: String? = null,
)

data class SearchState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val loading: Boolean = false,
    val shelves: List<Shelf> = emptyList(),
    /** Consulta a la que corresponden [shelves]; null si todavía no hubo respuesta. */
    val answeredQuery: String? = null,
    val error: String? = null,
    val suggestions: List<String> = emptyList(),
    val recent: List<CatalogItem> = emptyList(),
)

fun pageKey(browseId: String, params: String?): String = "$browseId\n${params.orEmpty()}"

/** Estado de las pantallas del catálogo online. */
class CatalogStore(
    private val scope: CoroutineScope,
    private val historyStore: SearchHistory,
    private val session: () -> Session?,
    /** Se abrió una playlist o un álbum (su clave y lo que trajo). */
    private val opened: (String, CatalogPage) -> Unit,
    /** Baja las imágenes al caché del disco; vuelve cuando terminaron. */
    private val prefetch: suspend (List<String>) -> Unit,
) {
    /**
     * Espera (hasta unos segundos) a que bajen las imágenes que se ven al abrir la pantalla,
     * así todo aparece junto en vez de ir llenándose de a pedazos.
     */
    private suspend fun settle(urls: List<String?>) {
        val list = urls.filterNotNull().distinct().take(24)
        if (list.isNotEmpty()) withTimeoutOrNull(3500) { prefetch(list) }
    }

    private fun artOf(shelves: List<Shelf>): List<String?> =
        shelves.take(4).flatMap { shelf -> shelf.items.take(if (shelf.asList) 4 else 4).map { it.artworkUrl } }

    private val _home = MutableStateFlow(HomeState())
    val home = _home.asStateFlow()
    private val _explore = MutableStateFlow(Load<ExplorePage>())
    val explore = _explore.asStateFlow()
    private val _library = MutableStateFlow(Load<List<Shelf>>())
    val library = _library.asStateFlow()
    private val _pages = MutableStateFlow<Map<String, Load<CatalogPage>>>(emptyMap())
    val pages = _pages.asStateFlow()
    private val _search = MutableStateFlow(SearchState(recent = historyStore.load()))
    val search = _search.asStateFlow()

    private var homeJob: Job? = null
    private var exploreJob: Job? = null
    private var libraryJob: Job? = null
    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private val pageJobs = mutableMapOf<String, Job>()

    /** Las últimas búsquedas, para repetirlas sin pedir otra vez. Se vacía al cambiar de cuenta. */
    private val searchMemo = LinkedHashMap<String, List<Shelf>>()

    private fun failure(e: Exception) =
        tr("No se pudo cargar. Revisá la conexión y probá de nuevo. (%s)", e.message)

    /** [force] vuelve a pedir aunque ya haya datos. */
    fun loadHome(force: Boolean = false) {
        val now = _home.value
        if (!force && (now.loading || now.shelves.isNotEmpty())) return
        homeJob?.cancel()
        _home.update { it.copy(loading = true, loadingMore = false, error = null) }
        homeJob = scope.launch {
            try {
                // Primero lo último que se vio, para que no haya espera; después se actualiza.
                if (_home.value.shelves.isEmpty()) {
                    Catalog.cachedHome(session())?.takeIf { it.shelves.isNotEmpty() }?.let { stale ->
                        _home.update { it.copy(shelves = fixedOrder(stale.shelves), loading = false) }
                    }
                }
                var feed = Catalog.home(session())
                var shelves = feed.shelves
                // La primera tanda suele ser corta; se completa con la siguiente.
                val token = feed.continuation
                if (token != null && shelves.size < 4) {
                    try {
                        feed = Catalog.more(token, session())
                        shelves = shelves + feed.shelves
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Con la primera tanda ya hay inicio; el resto se pide al bajar.
                    }
                }
                settle(artOf(shelves))
                _home.value = HomeState(shelves = fixedOrder(shelves), continuation = feed.continuation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _home.update {
                    it.copy(loading = false, error = if (it.shelves.isEmpty()) failure(e) else null)
                }
            }
        }
    }

    /** YouTube cambia de lugar estas dos entre pedidos; acá quedan siempre en el mismo orden relativo. */
    private fun fixedOrder(shelves: List<Shelf>): List<Shelf> {
        fun find(vararg keys: String) = shelves.indexOfFirst { shelf -> keys.any { shelf.title.contains(it, ignoreCase = true) } }
        val mixes = find("mixes de canciones")
        val again = find("vuelve a escucharlo", "escúchalo de nuevo", "listen again", "ouvir de novo", "ouvir novamente")
        if (mixes < 0 || again < 0 || mixes < again) return shelves
        return shelves.toMutableList().also { it[mixes] = shelves[again]; it[again] = shelves[mixes] }
    }

    fun moreHome() {
        val now = _home.value
        val token = now.continuation ?: return
        if (now.loading || now.loadingMore) return
        _home.update { it.copy(loadingMore = true) }
        homeJob = scope.launch {
            try {
                val feed = Catalog.more(token, session())
                _home.update {
                    it.copy(
                        shelves = fixedOrder(it.shelves + feed.shelves),
                        continuation = feed.continuation,
                        loadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Se corta la carga infinita; "actualizar" la vuelve a habilitar.
                _home.update { it.copy(loadingMore = false, continuation = null) }
            }
        }
    }

    fun loadExplore(force: Boolean = false) {
        val now = _explore.value
        if (!force && (now.loading || now.data != null)) return
        exploreJob?.cancel()
        _explore.update { it.copy(loading = true, error = null) }
        exploreJob = scope.launch {
            try {
                if (_explore.value.data == null) {
                    Catalog.cachedExplore(session())?.let { stale ->
                        _explore.value = Load(data = stale)
                    }
                }
                val page = Catalog.explore(session())
                settle(artOf(page.shelves))
                _explore.value = Load(data = page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _explore.update {
                    it.copy(loading = false, error = if (it.data == null) failure(e) else null)
                }
            }
        }
    }

    init {
        // Al cambiar un "me gusta", la página de la lista se vuelve a pedir.
        UserLists.onLikedChanged = { _pages.update { it - pageKey("VLLM", null) } }
    }

    private var likedJob: Job? = null

    /** Trae la lista de "me gusta" para que los corazones coincidan con la cuenta. */
    private fun syncLiked(account: Session) {
        likedJob?.cancel()
        likedJob = scope.launch {
            val tracks = mutableListOf<CatalogItem>()
            var next: String? = null
            try {
                val first = Catalog.page("VLLM", null, account)
                tracks += first.tracks
                next = first.continuation
                var rounds = 0
                while (next != null && rounds++ < 50) {
                    val (more, token) = Catalog.moreTracks(next!!, account)
                    if (more.isEmpty()) break
                    tracks += more
                    next = token
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Con lo que haya llegado solo se agregan corazones, no se quita ninguno.
                next = next ?: ""
            }
            UserLists.syncLiked(tracks.mapNotNull { it.toOnlineSong()?.toSong() }, complete = next == null)
        }
    }

    /** Las listas guardadas en la cuenta. Sin sesión queda vacío. */
    fun loadLibrary(force: Boolean = false) {
        val account = session() ?: return
        val now = _library.value
        if (!force && (now.loading || now.data != null)) return
        libraryJob?.cancel()
        syncLiked(account)
        _library.update { it.copy(loading = true, error = null) }
        libraryJob = scope.launch {
            val sections = listOf(
                tr("Tus playlists") to "FEmusic_liked_playlists",
                tr("Tus álbumes") to "FEmusic_liked_albums",
                tr("Tus artistas") to "FEmusic_library_corpus_track_artists",
            )
            val results = coroutineScope {
                sections.map { (title, id) ->
                    async {
                        try {
                            val items = Catalog.shelves(id, account).flatMap { it.items }
                                .distinctBy { it.key }
                            Result.success(Shelf(title, items))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                }.awaitAll()
            }
            val shelves = results.mapNotNull { it.getOrNull() }.filter { it.items.isNotEmpty() }
            val error = results.firstNotNullOfOrNull { it.exceptionOrNull() as? Exception }
            settle(artOf(shelves))
            _library.value = Load(data = shelves, error = error?.let(::failure))
        }
    }

    fun loadPage(key: String, force: Boolean = false) {
        val now = _pages.value[key]
        if (!force && now != null && (now.loading || now.data != null)) return
        pageJobs[key]?.cancel()
        _pages.update { it + (key to Load(loading = true)) }
        pageJobs[key] = scope.launch {
            try {
                val id = key.substringBefore('\n')
                val params = key.substringAfter('\n').ifEmpty { null }
                val page = Catalog.page(id, params, session())
                settle(listOf(page.artworkUrl) + page.tracks.take(8).map { it.artworkUrl } + artOf(page.shelves))
                _pages.update { it + (key to Load(data = page)) }
                if (!page.isArtist && page.tracks.isNotEmpty()) opened(key, page)
                loadRest(key, page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _pages.update { it + (key to Load(error = failure(e))) }
            }
        }
    }

    /** Sigue pidiendo tandas hasta tener la playlist entera; la primera ya está en pantalla. */
    private suspend fun loadRest(key: String, first: CatalogPage) {
        var page = first
        var rounds = 0
        while (rounds++ < 50) {
            val token = page.continuation ?: return
            val (tracks, next) = try {
                Catalog.moreTracks(token, session())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Queda lo que ya se cargó.
                return
            }
            if (tracks.isEmpty()) return
            page = page.copy(tracks = page.tracks + tracks, continuation = next)
            _pages.update { it + (key to Load(data = page)) }
        }
    }

    fun setQuery(query: String) {
        if (query == _search.value.query) return
        _search.update {
            // Una búsqueda nueva desde cero arranca sin filtro.
            it.copy(query = query, filter = if (query.isBlank()) SearchFilter.ALL else it.filter)
        }
        runSearch(debounceMs = 450)
        suggest()
    }

    /** Búsqueda confirmada: desde el teclado, una sugerencia o una búsqueda reciente. */
    fun submit(query: String = _search.value.query, filter: SearchFilter = _search.value.filter) {
        suggestJob?.cancel()
        _search.update { it.copy(query = query, filter = filter, suggestions = emptyList()) }
        runSearch(debounceMs = 0)
    }

    fun setFilter(filter: SearchFilter) {
        if (filter == _search.value.filter) return
        _search.update { it.copy(filter = filter, shelves = emptyList(), answeredQuery = null) }
        runSearch(debounceMs = 0)
    }

    fun retrySearch() = runSearch(debounceMs = 0)

    fun remember(item: CatalogItem) {
        val recent = (listOf(item) + _search.value.recent.filterNot { it.key == item.key }).take(20)
        _search.update { it.copy(recent = recent) }
        historyStore.save(recent)
    }

    fun clearRecent() {
        _search.update { it.copy(recent = emptyList()) }
        historyStore.save(emptyList())
    }

    fun forget(item: CatalogItem) {
        val recent = _search.value.recent.filterNot { it.key == item.key }
        _search.update { it.copy(recent = recent) }
        historyStore.save(recent)
    }

    private fun suggest() {
        suggestJob?.cancel()
        val input = _search.value.query.trim()
        if (input.isEmpty()) {
            _search.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = scope.launch {
            delay(200)
            try {
                val found = Catalog.suggestions(input, session())
                    .filterNot { it.equals(input, true) }.take(6)
                _search.update { it.copy(suggestions = found) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Las sugerencias son un extra: si fallan, la búsqueda sigue igual.
                _search.update { it.copy(suggestions = emptyList()) }
            }
        }
    }

    private fun runSearch(debounceMs: Long) {
        searchJob?.cancel()
        val query = _search.value.query.trim()
        val filter = _search.value.filter
        if (query.isEmpty()) {
            _search.update { SearchState(query = it.query, recent = it.recent) }
            return
        }
        _search.update { it.copy(loading = true, error = null) }
        searchJob = scope.launch {
            delay(debounceMs)
            try {
                val memo = searchMemo["$query\n$filter"]
                val shelves = memo ?: Catalog.search(query, filter, session()).also { found ->
                    settle(found.flatMap { s -> s.items.take(8).map { it.artworkUrl } })
                    if (found.isNotEmpty()) {
                        if (searchMemo.size >= 20) searchMemo.remove(searchMemo.keys.first())
                        searchMemo["$query\n$filter"] = found
                    }
                }
                _search.update { it.copy(loading = false, shelves = shelves, answeredQuery = query) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _search.update {
                    it.copy(
                        loading = false,
                        shelves = emptyList(),
                        answeredQuery = null,
                        error = failure(e),
                    )
                }
            }
        }
    }

    /** Al entrar o salir de una cuenta cambia todo lo que devuelve el servidor. */
    fun reset() {
        YouTubeMusic.forgetVisitor()
        searchMemo.clear()
        listOfNotNull(homeJob, exploreJob, libraryJob).forEach { it.cancel() }
        pageJobs.values.forEach { it.cancel() }
        pageJobs.clear()
        _home.value = HomeState()
        _explore.value = Load()
        _library.value = Load()
        _pages.value = emptyMap()
        if (_search.value.query.isNotBlank()) runSearch(debounceMs = 0)
    }
}
