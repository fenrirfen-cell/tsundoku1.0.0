package eu.kanade.presentation.more.atlas2

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.presentation.more.MugiBookIdentity
import eu.kanade.presentation.more.MugiDiscovery
import eu.kanade.presentation.more.MugiExpedition
import eu.kanade.presentation.more.MugiReadingAtlasScreen
import eu.kanade.presentation.more.MugiSourceFind
import eu.kanade.presentation.more.sourceWork
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * One state holder for the four tabs, kept while the screen is open. Each tab loads only when it is first opened
 * (and on ↻); everything runs off the main thread; saved answers show at once and stay on screen while new ones load.
 * Regular Library only: Secret Library books are filtered before anything else (MugiBookIdentity / Vault.isPrivate).
 */
internal class Atlas2Model(val context: Context) {

    /** The Reading Atlas tab you were on (restored when the screen is recreated). */
    var lastTab: Int = 0

    /** Story Paths list position (kept with the model). */
    val pathsList = androidx.compose.foundation.lazy.LazyListState()
    /** Discovery keeps its place when you switch tabs or come back from a book (phone and both wide columns). */
    val discoveryList = androidx.compose.foundation.lazy.LazyListState()
    val discoveryRight = androidx.compose.foundation.lazy.LazyListState()
    private var discoveryAt = 0L
    private val lists = HashMap<String, androidx.compose.foundation.lazy.LazyListState>()

    /** Any other list's position (wide columns, Companion pages, Expedition), kept with the model so Back returns to it. */
    fun list(name: String): androidx.compose.foundation.lazy.LazyListState = lists.getOrPut(name) { androidx.compose.foundation.lazy.LazyListState() }

    enum class Load { IDLE, LOADING, READY, OFFLINE, ERROR, EMPTY }

    /** A regular-Library book as the tabs need it (your own copy's cover, chapters on this phone). */
    data class LibBook(val mangaId: Long, val title: String, val cover: Any?, val isNovel: Boolean, val read: Int, val total: Int, val source: Long = 0L, val lastRead: Long = 0L)

    // ------------------------------------------------------------------ Discovery
    var discovery by mutableStateOf<MugiDiscovery.Discovery?>(null)
    var discoveryLoad by mutableStateOf(Load.IDLE)
    var findStates by mutableStateOf<Map<String, MugiSourceFind.State?>>(emptyMap())
    private var prefetched = false

    /** The last Discovery load, measured on this phone ("first content 180 ms · complete 3.4 s · warm"). */
    var discoveryTiming by mutableStateOf<String?>(null)

    suspend fun loadDiscovery(force: Boolean) {
        if (discoveryLoad == Load.LOADING) return
        // coming back to the tab shows what's loaded; the catalogs are asked again only after 10 minutes or on refresh
        if (!force && discovery != null && discoveryLoad == Load.READY && android.os.SystemClock.elapsedRealtime() - discoveryAt < 10 * 60_000L) return
        discoveryLoad = Load.LOADING
        val t0 = android.os.SystemClock.elapsedRealtime()
        var firstMs: Long? = if (discovery != null) 0L else null
        val cached = withContext(Dispatchers.IO) { MugiDiscovery.cached(context) }
        if (cached != null && discovery == null) {
            discovery = withContext(Dispatchers.IO) { MugiDiscovery.ordered(context, cached) }
            firstMs = android.os.SystemClock.elapsedRealtime() - t0
            refreshStates()
        }
        // cold start (nothing saved yet): show sections as each batch of answers arrives, not after all of them
        val fresh = withContext(Dispatchers.IO) {
            runCatching {
                MugiDiscovery.refresh(context, force, onPartial = if (cached != null) null else { partial ->
                    val ordered = MugiDiscovery.ordered(context, partial)
                    withContext(Dispatchers.Main) {
                        discovery = ordered
                        if (firstMs == null) firstMs = android.os.SystemClock.elapsedRealtime() - t0
                    }
                })
            }.getOrNull()
        }
        val totalMs = android.os.SystemClock.elapsedRealtime() - t0
        val scenario = when {
            fresh == null && cached != null -> "offline (saved copy)"
            force -> "refresh"
            cached != null -> "warm"
            else -> "cold"
        }
        if (fresh != null && firstMs == null) firstMs = totalMs
        discoveryTiming = discoveryTimingText(firstMs, totalMs, scenario, (fresh ?: cached)?.let { it.books })
        android.util.Log.i("MugiPerf", "discovery $scenario first=${firstMs ?: -1}ms total=${totalMs}ms books=${(fresh ?: cached)?.books}")
        when {
            fresh != null -> { discovery = withContext(Dispatchers.IO) { MugiDiscovery.ordered(context, fresh) }; discoveryLoad = Load.READY; discoveryAt = android.os.SystemClock.elapsedRealtime() }
            cached != null -> discoveryLoad = Load.OFFLINE
            else -> {
                // nothing identified yet is an invitation, not an error
                val usable = withContext(Dispatchers.IO) { runCatching { MugiBookIdentity.matches(context).any { it.usable } }.getOrDefault(false) }
                discoveryLoad = if (usable) Load.ERROR else Load.EMPTY
            }
        }
        refreshStates()
        // a capped background check of the first book cards (Discovery's own; steps aside while you read or search)
        val d = discovery
        if (d != null && !prefetched) {
            prefetched = true
            withContext(Dispatchers.IO) { runCatching { MugiDiscovery.prefetchAvailability(context, d, limit = 8) } }
            discovery = withContext(Dispatchers.IO) { MugiDiscovery.ordered(context, d) }
            refreshStates()
        }
    }

    /** Find states already saved on the phone (no new searches). */
    suspend fun refreshStates(extra: List<MugiDiscovery.Card> = emptyList()) {
        val d = discovery
        val cards = (d?.let { it.missing + it.recommended + it.creators }.orEmpty() + extra + expResults).filter { !it.isAnime }.distinctBy { it.ref }
        findStates = withContext(Dispatchers.IO) {
            val fp = MugiSourceFind.fingerprint()
            cards.associate { c -> c.ref to MugiSourceFind.cached(context, MugiSourceFind.Work(key = c.ref, title = c.title), fp)?.state }
        }
    }

    fun stateOf(c: MugiDiscovery.Card): MugiSourceFind.State? = if (c.isAnime) null else findStates[c.ref]

    // ------------------------------------------------------------------ Story Paths
    var atlas by mutableStateOf<MugiReadingAtlasScreen.Result?>(null)
    var atlasLoad by mutableStateOf(Load.IDLE)
    var selectedBook by mutableStateOf<Long?>(null)
    var kinds by mutableStateOf<Map<Long, String>>(emptyMap())

    private var atlasAt = 0L

    /** The identification change last loaded (a change after it reloads the paths once). */
    var idSeen = 0

    /** [force] = ↻ (skip the 1-day cache). [changed] = identification changed (always reload, cache allowed). */
    suspend fun loadAtlas(force: Boolean, changed: Boolean = false) {
        if (atlasLoad == Load.LOADING) return
        // switching tabs re-enters the tab: a recent result stays as it is (no rebuild)
        if (!force && !changed && atlas != null && atlasLoad != Load.ERROR &&
            android.os.SystemClock.elapsedRealtime() - atlasAt < 5 * 60_000L
        ) return
        atlasLoad = Load.LOADING
        idSeen = MugiBookIdentity.changed.value
        val t0 = android.os.SystemClock.elapsedRealtime()
        var firstMs: Long? = if (atlas != null) 0L else null
        // saved paths first (no network): the tab shows them at once; the refresh below replaces them when it's done.
        // Before this the tab waited for every AniList batch (paced ~2 s each, shared with Discovery) → ~20 s skeleton.
        if (atlas == null) {
            val saved = withContext(Dispatchers.IO) { runCatching { MugiReadingAtlasScreen().load(context, cacheOnly = true) }.getOrNull() }
            if (saved != null && saved.books.isNotEmpty()) {
                atlas = saved
                firstMs = android.os.SystemClock.elapsedRealtime() - t0
            }
        }
        if (kinds.isEmpty()) kinds = withContext(Dispatchers.IO) { runCatching { MugiBookIdentity.matches(context).associate { it.mangaId to it.kindLabel } }.getOrDefault(emptyMap()) }
        val r = withContext(Dispatchers.IO) { runCatching { MugiReadingAtlasScreen().load(context, force) }.getOrNull() }
        if (r != null) { atlas = r; atlasAt = android.os.SystemClock.elapsedRealtime() }
        val total = android.os.SystemClock.elapsedRealtime() - t0
        android.util.Log.i("MugiPerf", "storyPaths ${if (force) "refresh" else if (firstMs == 0L) "kept" else "load"} first=${firstMs ?: total}ms total=${total}ms books=${atlas?.books?.size ?: 0}")
        atlasLoad = when {
            r == null -> if (atlas != null) Load.OFFLINE else Load.ERROR
            r.books.isEmpty() -> Load.EMPTY
            r.fromCache -> Load.OFFLINE
            else -> Load.READY
        }
        if (selectedBook == null || atlas?.books?.none { it.mangaId == selectedBook } == true) {
            selectedBook = atlas?.books?.firstOrNull { it.trusted && it.mangaId > 0 }?.mangaId ?: atlas?.books?.firstOrNull()?.mangaId
        }
    }

    // ------------------------------------------------------------------ your regular Library (progress, novels)
    var library by mutableStateOf<List<LibBook>?>(null)

    suspend fun loadLibrary() {
        if (library != null) return
        library = withContext(Dispatchers.IO) {
            runCatching {
                Vault.ensureLoaded()
                // a book's own novel flag isn't always set (books added through some plugins); its source says it too.
                // Sources finish loading after start-up: wait briefly, then the stored stub answers for unloaded ones.
                val sm = Injekt.get<tachiyomi.domain.source.service.SourceManager>()
                if (!sm.isInitialized.value) kotlinx.coroutines.withTimeoutOrNull(5_000) { sm.isInitialized.first { it } }
                val novelSource = HashMap<Long, Boolean>()
                fun isNovelSource(id: Long) = novelSource.getOrPut(id) {
                    runCatching { (sm.get(id) ?: sm.getOrStub(id)).isNovelSource }.getOrDefault(false)
                }
                Injekt.get<GetLibraryManga>().await()
                    .filter { it.manga.favorite && !Vault.isPrivate(it.manga.id) }
                    .distinctBy { it.manga.id }
                    .map {
                        val novel = eu.kanade.presentation.more.MugiCompanionBackfill.startsAsText(it.manga.isNovel, isNovelSource(it.manga.source), false)
                        LibBook(it.manga.id, it.manga.title, it.manga.asMangaCover(), novel, it.readCount.toInt(), it.totalChapters.toInt(), it.manga.source, it.lastRead)
                    }
                    .sortedBy { it.title.lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    fun libBook(mangaId: Long?): LibBook? = library?.firstOrNull { it.mangaId == mangaId }

    // ------------------------------------------------------------------ Expedition
    var expResults by mutableStateOf<List<MugiDiscovery.Card>>(emptyList())
    var expTitle by mutableStateOf<String?>(null)
    var expLoad by mutableStateOf(Load.IDLE)
    var expCandidates by mutableStateOf<List<MugiExpedition.Candidate2>>(emptyList())
    var expParsed by mutableStateOf<MugiExpedition.Parsed?>(null)
    var expQuestions by mutableStateOf<List<String>>(emptyList())
    var formats by mutableStateOf<Set<MugiExpedition.Format>>(emptySet())
    var onlyAvailable by mutableStateOf(false)
    var checking by mutableStateOf(false)

    suspend fun runExpedition(title: String, block: suspend () -> List<MugiDiscovery.Card>) {
        expTitle = title
        expCandidates = emptyList()
        expQuestions = emptyList()
        expLoad = Load.LOADING
        val r = withContext(Dispatchers.IO) {
            runCatching {
                // works already on your tracker lists are left out (you know them); never in incognito
                val known = eu.kanade.presentation.more.MugiTrackerLists.knownIds(context)
                block().filter { c -> c.ref !in known && (c.malId == null || "mal:${c.malId}" !in known) }
            }.getOrNull()
        }
        expResults = r.orEmpty()
        expLoad = when { r == null -> Load.ERROR; r.isEmpty() -> Load.EMPTY; else -> Load.READY }
        refreshStates()
        if (onlyAvailable) checkResults()
    }

    suspend fun runDetective(clues: MugiExpedition.Clues, title: String? = null) {
        expTitle = "Story Detective"
        expResults = emptyList()
        expParsed = null
        expLoad = Load.LOADING
        val r = withContext(Dispatchers.IO) { runCatching { MugiExpedition.detective2(context, clues, title) }.getOrNull() }
        expCandidates = r.orEmpty()
        expQuestions = (MugiExpedition.moreClues(clues, title, r.orEmpty().size) + MugiExpedition.followUps(r.orEmpty().take(5).map { it.card })).distinct()
        expLoad = when { r == null -> Load.ERROR; r.isEmpty() -> Load.EMPTY; else -> Load.READY }
        refreshStates(r.orEmpty().map { it.card })
    }

    /**
     * Natural-language search: the parsed filters (shown, editable) and "like X" titles. Likes → catalog
     * recommendations for each, merged ("because you liked A, B"), then the stated filters applied to them.
     */
    suspend fun runParsed(p: MugiExpedition.Parsed) {
        expParsed = p
        val base = p.filters.copy(formats = p.filters.formats.ifEmpty { formats })
        runExpedition(if (p.like.isNotEmpty()) "Like " + p.like.joinToString(" & ") else p.labels.joinToString(" · ")) {
            if (p.like.isEmpty()) {
                MugiExpedition.explore(context, if (p.hiddenGems) MugiExpedition.preset(MugiExpedition.Mode.HIDDEN_GEMS, base) else base)
            } else {
                val ids = p.like.take(3).mapNotNull { t ->
                    eu.kanade.presentation.more.MugiKnowledge.titleCandidates(context, listOf(t)).firstOrNull { it.id > 0 }?.let { it.id to t }
                        ?: eu.kanade.presentation.more.MugiCatalogs.anilist(t, novel = null).hits.firstOrNull { it.id > 0 }?.let { it.id.toInt() to t }
                }
                val merged = LinkedHashMap<Int, Pair<MugiDiscovery.Card, MutableList<String>>>()
                ids.forEach { (id, t) -> MugiExpedition.similarTo(context, id, t).forEach { c -> merged.getOrPut(c.aniListId) { c to ArrayList() }.second += t } }
                merged.values.sortedByDescending { it.second.size }.map { (c, why) -> c.copy(reason = "Because you liked " + why.distinct().joinToString(", ")) }
                    .filter { MugiExpedition.matchesLocally(it, base) }
            }
        }
    }

    /**
     * Source availability: a capped check (deep = false) of the first results without a saved answer, one at a time;
     * stops as soon as you read or search. Never changes source health or pausing.
     */
    suspend fun checkResults(limit: Int = 6) {
        if (checking) return
        checking = true
        try {
            val fp = withContext(Dispatchers.IO) { MugiSourceFind.fingerprint() }
            var done = 0
            for (c in expResults.filter { !it.isAnime }) {
                if (done >= limit) break
                if (findStates[c.ref] != null) continue
                if (eu.kanade.presentation.library.components.MugiSourceHealth.busy()) break
                withContext(Dispatchers.IO) {
                    runCatching {
                        val work = sourceWork(context, c.title, c.aniListId, c.ref, c.kind == "Light novel", c.status)
                        if (MugiSourceFind.cached(context, work, fp) == null) MugiSourceFind.check(context, work, deep = false)
                    }
                }
                done++
                refreshStates()
            }
        } finally { checking = false }
    }

    // ------------------------------------------------------------------ Companion
    var companionBook by mutableStateOf<Long?>(null)

    companion object {
        private var kept: Pair<String, Atlas2Model>? = null

        /**
         * One model per profile for the app's run, so leaving Reading Atlas (to a book, a search, Cinema) and coming
         * back keeps the selected book, confirmations and list positions. The Library list is reloaded each time
         * (books, Secret Library and progress may have changed); a profile switch starts fresh.
         */
        fun shared(context: Context): Atlas2Model = synchronized(this) {
            val profile = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context)
            kept?.takeIf { it.first == profile }?.second?.also { it.library = null }
                ?: Atlas2Model(context.applicationContext).also { kept = profile to it }
        }

        /** Title, cover etc. of a Library book for the Story Paths header. */
        internal fun coverOf(b: MugiReadingAtlasScreen.Book): Any? = b.localCover ?: b.cover
    }
}

/** Pure (tested): the measured Discovery load as shown in the tab ("first content 180 ms · complete 3.4 s · warm · 139 books"). */
internal fun discoveryTimingText(firstMs: Long?, totalMs: Long, scenario: String, books: Int?): String {
    fun t(ms: Long) = if (ms < 1000) "$ms ms" else "${ms / 100 / 10.0} s"
    return listOfNotNull(firstMs?.let { "first content ${t(it)}" } ?: "no content", "complete ${t(totalMs)}", scenario, books?.let { "$it books" }).joinToString(" · ")
}
