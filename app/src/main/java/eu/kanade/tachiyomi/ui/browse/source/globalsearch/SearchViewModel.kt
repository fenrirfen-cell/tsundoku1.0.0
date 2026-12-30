package eu.kanade.tachiyomi.ui.browse.source.globalsearch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.lifecycle.viewModelScope
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.isNovelSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mihon.core.viewmodel.StateViewModel
import mihon.domain.manga.model.toDomainManga
import tachiyomi.core.common.preference.toggle
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

abstract class SearchViewModel(
    initialState: State = State(),
    sourcePreferences: SourcePreferences = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val extensionManager: ExtensionManager = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val preferences: SourcePreferences = Injekt.get(),
) : StateViewModel<SearchViewModel.State>(initialState) {

    private var searchJob: Job? = null
    private val ANSWER_MS = 30_000L

    private val enabledLanguages = sourcePreferences.enabledLanguages.get()
    private val disabledSources = sourcePreferences.disabledSources.get()
    protected val pinnedSources = sourcePreferences.pinnedSources.get()

    // Group name -> member source ids
    protected val sourceGroups: Map<String, Set<String>> =
        sourcePreferences.groupPinnedSources.get()
            .groupBy({ it.substringBeforeLast("|") }, { it.substringAfterLast("|") })
            .mapValues { (_, ids) -> ids.toSet() }

    private var lastQuery: String? = null
    private var lastSourceFilter: SourceFilter? = null

    protected var extensionFilter: String? = null

    // Fenrir: your pin order first, then the sources you open most, then A→Z. The order stays put
    // while results arrive (moving rows around mid-load made them pile on top of each other);
    // sources with nothing found drop to the bottom only once every source has answered.
    private val fenrirPinOrder by lazy {
        eu.kanade.presentation.browse.FenrirPinPrefs.orderFlow().value.withIndex().associate { it.value to it.index }
    }
    protected fun fenrirRank(it: Source): Int = fenrirPinOrder[it.id]
        ?: if ("${it.id}" in pinnedSources) 50_000 else 100_000 - eu.kanade.presentation.browse.FenrirPinPrefs.usesOf(it.id).coerceAtMost(49_999)

    open val sortComparator = { map: Map<Source, SearchItemResult> ->
        val done = map.values.none { it is SearchItemResult.Loading }
        compareBy<Source>(
            { done && ((map[it] as? SearchItemResult.Success)?.isEmpty ?: true) },
            { fenrirRank(it) },
            { "${it.name.lowercase()} (${it.lang})" },
            { it.id },
        )
    }

    init {
        mutableState.update { it.copy(pinGroups = sourceGroups.keys.sorted()) }
        viewModelScope.launch {
            preferences.globalSearchFilterState.changes().collectLatest { state ->
                mutableState.update { it.copy(onlyShowHasResults = state) }
            }
        }
    }

    @Composable
    fun getManga(initialManga: Manga): androidx.compose.runtime.State<Manga> {
        return produceState(initialValue = initialManga) {
            getManga.subscribe(initialManga.url, initialManga.source)
                .filterNotNull()
                .collectLatest { manga ->
                    value = manga
                }
        }
    }

    open fun getEnabledSources(): List<Source> {
        return sourceManager.getAll()
            .filter { it.lang in enabledLanguages && "${it.id}" !in disabledSources }
            .sortedWith(
                compareBy(
                    { fenrirRank(it) },
                    { "${it.name.lowercase()} (${it.lang})" },
                ),
            )
    }

    private fun getSelectedSources(): List<Source> {
        val enabledSources = getEnabledSources()

        val filter = extensionFilter
        if (filter.isNullOrEmpty()) {
            // MugiVerse: broken sources are paused until they work again, and sources that need a login are held back
            // for a few hours (skipped = faster search; neither is turned off)
            if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) return enabledSources
            val paused = eu.kanade.presentation.library.components.MugiSourcePause.skippedIds()
            return if (paused.isEmpty()) enabledSources else enabledSources.filter { it.id !in paused }
        }

        return extensionManager.installedExtensionsFlow.value
            .filter { it.pkgName == filter }
            .flatMap { it.sources }
            .filter { it in enabledSources }
    }

    fun updateSearchQuery(query: String?) {
        mutableState.update { it.copy(searchQuery = query) }
    }

    fun setSourceFilter(filter: SourceFilter) {
        mutableState.update { it.copy(sourceFilter = filter) }
        search()
    }

    /** Turns paused sources back on and searches again. */
    fun retryPausedSources() {
        eu.kanade.presentation.library.components.MugiSourcePause.resumeAll()
        lastQuery = null
        search()
    }

    fun toggleFilterResults() {
        preferences.globalSearchFilterState.toggle()
    }

    fun search() {
        // source-health background checks step aside while you search
        eu.kanade.presentation.library.components.MugiSourceHealth.searchStarted()
        val query = state.value.searchQuery
        val sourceFilter = state.value.sourceFilter

        if (query.isNullOrBlank()) return

        val sameQuery = this.lastQuery == query
        if (sameQuery && this.lastSourceFilter == sourceFilter) return

        this.lastQuery = query
        this.lastSourceFilter = sourceFilter

        searchJob?.cancel()

        val sources = getSelectedSources()

        // Reuse previous results if possible
        if (sameQuery) {
            val existingResults = state.value.items
            updateItems(
                sources
                    .associateWith { existingResults[it] ?: SearchItemResult.Loading },
            )
        } else {
            updateItems(
                sources
                    .associateWith { SearchItemResult.Loading },
            )
        }

        searchJob = viewModelScope.launchIO {
            sources.map { source ->
                async {
                    if (state.value.items[source] !is SearchItemResult.Loading) {
                        return@async
                    }

                    try {
                        val page = answer {
                            eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass.bypassing(tachiyomi.data.source.FirstPages.hostOf(source)) { source.getSearchManga(1, query, source.getFilterList()) }
                        }

                        val titles = page.mangas
                            .map { it.toDomainManga(source.id, source.isNovelSource()) }
                            .distinctBy { it.url }
                            .let { networkToLocalManga(it) }

                        if (isActive) {
                            eu.kanade.presentation.library.components.MugiSourcePause.recordSuccess(source.id)
                            updateItem(source, SearchItemResult.Success(titles))
                        }
                    } catch (e: Exception) {
                        if (isActive) {
                            eu.kanade.presentation.library.components.MugiSourcePause.recordFailure(source.id, e)
                            updateItem(source, SearchItemResult.Error(e))
                        }
                    } catch (e: LinkageError) {
                        // Outdated/incompatible extensions throw LinkageError subtypes
                        // (NoClassDefFoundError, NoSuchMethodError, etc.) rather than Exception.
                        // Catching only Exception let one broken source crash the whole global
                        // search instead of failing just that source.
                        if (isActive) {
                            eu.kanade.presentation.library.components.MugiSourcePause.recordFailure(source.id, e)
                            updateItem(source, SearchItemResult.Error(e))
                        }
                    }
                }
            }
                .awaitAll()
        }
    }

    private fun updateItems(items: Map<Source, SearchItemResult>) {
        mutableState.update {
            it.copy(
                items = items
                    .toSortedMap(sortComparator(items)),
            )
        }
    }

    /**
     * Every source that was asked gets its answer written down, in one step. Before, a source that failed often enough to be
     * paused was no longer "selected", and two that answered at the same moment overwrote each other: either one was then
     * waited for forever (owner, Dec 30: the search never finished).
     */
    private fun updateItem(source: Source, result: SearchItemResult) {
        mutableState.update {
            if (source !in it.items.keys) return@update it
            val items = it.items + (source to result)
            it.copy(items = items.toSortedMap(sortComparator(items)))
        }
    }

    private val atOnce = kotlinx.coroutines.sync.Semaphore(5)

    /** Five sources at a time, and none may keep the search waiting longer than [ANSWER_MS]; its turn starts the clock. */
    private suspend fun <T> answer(ask: suspend () -> T): T {
        atOnce.acquire()
        // on its own, so one that can't be stopped doesn't hold up the rest
        val job = viewModelScope.async(kotlinx.coroutines.Dispatchers.IO) { ask() }
        try {
            return kotlinx.coroutines.withTimeout(ANSWER_MS) { job.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw java.net.SocketTimeoutException("No answer in ${ANSWER_MS / 1000} seconds")
        } finally {
            job.cancel()
            atOnce.release()
        }
    }

    fun setMigrateDialog(currentId: Long, target: Manga) {
        viewModelScope.launchIO {
            val current = getManga.await(currentId) ?: return@launchIO
            mutableState.update { it.copy(dialog = Dialog.Migrate(target, current)) }
        }
    }

    fun clearDialog() {
        mutableState.update { it.copy(dialog = null) }
    }

    @Immutable
    data class State(
        val from: Manga? = null,
        val searchQuery: String? = null,
        val sourceFilter: SourceFilter = SourceFilter.PinnedOnly,
        val pinGroups: List<String> = emptyList(),
        val onlyShowHasResults: Boolean = false,
        val items: Map<Source, SearchItemResult> = mapOf(),
        val dialog: Dialog? = null,
    ) {
        val progress: Int = items.count { it.value !is SearchItemResult.Loading }
        val total: Int = items.size
        val filteredItems = items.filter { (_, result) -> result.isVisible(onlyShowHasResults) }
    }

    sealed interface Dialog {
        data class Migrate(val target: Manga, val current: Manga) : Dialog
    }
}

sealed interface SourceFilter {
    data object All : SourceFilter
    data object PinnedOnly : SourceFilter
    data class Group(val name: String) : SourceFilter
}

sealed interface SearchItemResult {
    data object Loading : SearchItemResult

    data class Error(
        val throwable: Throwable,
    ) : SearchItemResult

    data class Success(
        val result: List<Manga>,
    ) : SearchItemResult {
        val isEmpty: Boolean
            get() = result.isEmpty()
    }

    fun isVisible(onlyShowHasResults: Boolean): Boolean {
        return !onlyShowHasResults || (this is Success && !this.isEmpty)
    }
}
