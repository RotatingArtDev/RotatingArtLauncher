package com.app.ralaunch.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.ralaunch.RALApp
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.mods.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import timber.log.Timber

private val metadataDispatcher = Dispatchers.IO.limitedParallelism(3)

internal data class RemoteModsState(
    val catalog: Map<String, RemoteMod> = emptyMap(),
    val page: ModPage? = null,
    val listings: List<ModListing>? = null,
    val paging: Boolean = false,
    val pageFailed: Boolean = false,
    val categories: List<ModCategory> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val games: List<GameItem> = emptyList(),
    val game: GameItem? = null,
    val local: List<LocalMod>? = null,
    val scanning: Boolean = false,
    val localFailed: Boolean = false
)

internal class RemoteModsViewModel(val loader: String, initialGame: String?) : ViewModel() {
    val source = ModManager.sources.getValue(loader)
    private val mutable = MutableStateFlow(RemoteModsState())
    val state = mutable.asStateFlow()
    private val selection = MutableStateFlow(initialGame)
    private val rescans = MutableStateFlow(0)
    private var catalogJob: Job? = null
    private var pageJob: Job? = null
    private var categoryJob: Job? = null

    init {
        load(false)
        viewModelScope.launch {
            combine(GameManager.games, selection, ModManager.revision, rescans) { games, id, _, _ ->
                games.filter { it.gameId == loader && ModManager.supports(it) } to id
            }.collectLatest { (games, id) ->
                val game = if (id == null) games.firstOrNull() else games.find { it.id == id }
                mutable.update {
                    // Keep the browser's filters and installed markers stable during a rescan.
                    val previous = if (game?.id == it.game?.id) it.local else null
                    it.copy(games = games, game = game, local = previous, scanning = game != null, localFailed = false)
                }
                if (game != null) try {
                    val mods = withContext(Dispatchers.IO) { ModManager.open(game).list() }
                    mutable.update { it.copy(local = mods, scanning = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Cannot read installed mods")
                    mutable.update { it.copy(local = null, scanning = false, localFailed = true) }
                }
            }
        }
    }

    fun select(game: GameItem) { selection.value = game.id }

    private suspend fun <T> metadata(block: ModMetadata.() -> T): T? {
        val provider = source.metadata ?: return null
        return try {
            withContext(metadataDispatcher) { provider.block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Cannot load optional mod metadata")
            null
        }
    }

    fun detailInfo(mod: RemoteMod): Flow<ModInfo> = flow {
        val cache = RALApp.context().cacheDir
        val preview = metadata { detailPreview(cache, mod) } ?: return@flow
        emit(preview)
        metadata { details(cache, preview) }?.let { emit(it) }
    }

    fun browse(page: ModPage?, refresh: Boolean = false) {
        if (!refresh && page == state.value.page) return
        pageJob?.cancel()
        mutable.update {
            val listings = if (page == it.page) it.listings else null
            it.copy(page = page, listings = listings, paging = page != null, pageFailed = false)
        }
        if (page == null) return
        val cache = RALApp.context().cacheDir
        pageJob = viewModelScope.launch {
            val rows = metadata { browse(cache, page, refresh) }
            mutable.update { it.copy(listings = rows ?: it.listings, paging = false, pageFailed = rows == null) }
        }
        if (categoryJob?.isActive != true && state.value.categories.isEmpty()) categoryJob = viewModelScope.launch {
            val categories = metadata { categories(cache) } ?: return@launch
            mutable.update { it.copy(categories = categories) }
        }
    }

    fun refresh(page: ModPage?) {
        rescans.value++
        load()
        browse(page, refresh = true)
    }

    fun load(refresh: Boolean = true) {
        if (catalogJob?.isActive == true) return
        mutable.update { it.copy(loading = true, failed = false) }
        catalogJob = viewModelScope.launch {
            try {
                val catalog = withContext(Dispatchers.IO) {
                    source.load(RALApp.context().cacheDir, refresh).associateBy { it.id }
                }
                mutable.update { it.copy(catalog = catalog, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Cannot read %s catalog", loader)
                mutable.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun download(mod: RemoteMod, game: GameItem, plan: ModPlan) {
        if (game.id != selection.value && selection.value != null) return
        if (plan.files.isNotEmpty() && plan.unavailable.isEmpty()) ModDownloads.enqueue(game, mod.id, plan.files)
    }
}
