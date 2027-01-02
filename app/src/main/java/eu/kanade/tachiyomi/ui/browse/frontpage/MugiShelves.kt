package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.MugiSourceGenres
import eu.kanade.presentation.library.components.MugiSourcePause
import eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import mihon.domain.manga.model.toDomainManga
import tachiyomi.data.source.FirstPages
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One book in a row. [from]: the sources that have it (Home mixes them). */
internal class MugiShelfBook(val manga: Manga, val chapter: String? = null, val ago: String? = null, val from: List<Long> = listOf(manga.source), val why: String? = null)

/** One row of a page. [books] null = on their way. [more]: there is a longer list behind the arrow. */
internal data class MugiShelf(
    val name: String, val kind: Kind, val look: Look, val books: List<MugiShelfBook>?, val more: Boolean,
    /** Where more books come from while you swipe; empty = what's here is all there is. */
    val ids: List<Long> = emptyList(),
    /** What the list is asked for: genres ("Action + Magic"), or AniList's side. */
    val genre: String? = null,
    /** Small beside its name: the genre that is picked. */
    val tag: String? = null,
)

/** What a source's own lists and filters can give, for the rows its front page doesn't have. */
internal object MugiShelfFill {
    private const val WAIT_MS = 25_000L
    private const val KEEP_MS = 15 * 60_000L

    /** Words most people look for first; the rest follow, and the ones for adults come last. */
    private val First = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Romance", "Isekai", "Slice of Life", "Supernatural", "Mystery",
        "Horror", "Sci-fi", "School Life", "Martial Arts", "Sports", "Historical", "Psychological", "Thriller",
    )
    private val Last = Regex("adult|hentai|smut|mature|ecchi|18\\+|nsfw|erotic|porn|sex", RegexOption.IGNORE_CASE)
    private val Done = Regex("complet|finish", RegexOption.IGNORE_CASE)

    fun source(id: Long): CatalogueSource? = runCatching { Injekt.get<SourceManager>().get(id) as? CatalogueSource }.getOrNull()

    private fun filters(source: CatalogueSource): FilterList = try {
        source.getFilterList()
    } catch (e: Exception) {
        FilterList()
    } catch (e: LinkageError) {
        FilterList()
    }

    fun genres(source: CatalogueSource): List<String> {
        val all = MugiSourceGenres(filters(source)).all.map { it.name.trim() }.filter { it.isNotEmpty() && !MugiTaste.notGenre(it) }.distinct()
        if (all.size < 4) return emptyList()
        return all.sortedBy { g ->
            val at = First.indexOfFirst { it.equals(g, true) }
            if (at >= 0) at else if (Last.containsMatchIn(g)) 1000 else 100
        }
    }

    /** Between genres that are picked together. */
    const val AND = " + "

    /** Whether this source can look for more than one genre at once. */
    fun several(source: CatalogueSource): Boolean = MugiSourceGenres(filters(source)).several

    /**
     * For you, from one source (owner, Dec 30): the genres you read most, asked for in turns. A source without a genre list
     * gives its popular books, and only the ones with one of your genres stay. Never a book you have or didn't want.
     */
    private suspend fun forYou(source: CatalogueSource, n: Int): Page {
        val mine = MugiTaste.now.value.tags
        if (mine.isEmpty()) return Page(emptyList(), false)
        val offered = genres(source)
        val tags = mine.mapNotNull { m -> offered.firstOrNull { it.equals(m, true) } }.take(3)
        val novel = source.isNovelSource()
        if (tags.isNotEmpty()) {
            val tag = tags[(n - 1) % tags.size]
            val p = ask(source, Kind.GENRES, tag, (n - 1) / tags.size + 1)
            return Page(MugiTaste.fresh(p.books).map { it.because("You read a lot of $tag") }, p.next || n < tags.size, p.ok)
        }
        val p = ask(source, Kind.POPULAR, null, n)
        withTimeoutOrNull(20_000) { MugiBookFacts.ask(p.books.map { it.manga.title }, novel) }
        return Page(
            MugiTaste.fresh(p.books).mapNotNull { b ->
                val has = MugiBookFacts.tagsOf(b.manga, novel).map { it.lowercase() }
                mine.take(4).firstOrNull { it.lowercase() in has }?.let { b.because("You read a lot of $it") }
            },
            p.next, p.ok,
        )
    }

    private fun MugiShelfBook.because(why: String) = MugiShelfBook(manga, chapter, ago, from, why)

    /** Sets the source's status filter to finished; false when it has none. */
    private fun onlyFinished(filters: FilterList): Boolean {
        for (f in filters) {
            if (f is Filter.Select<*> && f.name.contains("status", true)) {
                val at = f.values.indexOfFirst { Done.containsMatchIn(it.toString()) }
                if (at >= 0) {
                    f.state = at
                    return true
                }
            }
            if (f is Filter.Group<*> && f.name.contains("status", true)) {
                val one = f.state.filterIsInstance<Filter<*>>().firstOrNull { Done.containsMatchIn(it.name) }
                if (one is Filter.CheckBox) {
                    one.state = true
                    return true
                }
                if (one is Filter.TriState) {
                    one.state = Filter.TriState.STATE_INCLUDE
                    return true
                }
            }
        }
        return false
    }

    /** What this source can fill rows with, best first. */
    fun has(source: CatalogueSource): List<Kind> = listOfNotNull(
        Kind.POPULAR,
        Kind.LATEST.takeIf { source.supportsLatest },
        Kind.GENRES.takeIf { genres(source).isNotEmpty() },
        Kind.FINISHED.takeIf { onlyFinished(filters(source)) },
    )

    /** One page of a list; null when the source has no such list. */
    private suspend fun page(source: CatalogueSource, kind: Kind, genre: String?, n: Int): MangasPage? {
        suspend fun asked(block: suspend () -> MangasPage) = InteractiveRateLimitBypass.bypassing(FirstPages.hostOf(source), block)
        return when (kind) {
            Kind.POPULAR -> if (n == 1) FirstPages.popular(source) else asked { source.getPopularManga(n) }
            Kind.LATEST -> if (!source.supportsLatest) null else if (n == 1) FirstPages.latest(source) else asked { source.getLatestUpdates(n) }
            Kind.FINISHED -> {
                val f = filters(source)
                if (onlyFinished(f)) asked { source.getSearchManga(n, "", f) } else null
            }
            else -> null
        }
    }

    class Page(val books: List<MugiShelfBook>, val next: Boolean, val ok: Boolean = true)

    suspend fun list(id: Long, kind: Kind, genre: String? = null, n: Int = 1): Page = withContext(Dispatchers.IO) {
        MugiTracker.of(id)?.let {
            MugiAniList.know()
            return@withContext it.list(genre, n)
        }
        // "n" or "m", then what was searched for
        if (id == MugiAniList.ID) return@withContext MugiAniList.more(kind, genre?.startsWith("n") == true, genre?.drop(1)?.ifEmpty { null }, n)
        val source = source(id) ?: return@withContext Page(emptyList(), false, false)
        if (kind == Kind.FORYOU) return@withContext forYou(source, n)
        val first = ask(source, kind, genre, n)
        // novel plugins say "nothing" when something went wrong, often only because they were still starting
        if (n > 1 || genre != null || first.books.isNotEmpty() || !first.ok || kind != Kind.POPULAR) return@withContext first
        kotlinx.coroutines.delay(1_500)
        ask(source, kind, genre, n)
    }

    /** What a source finds for these words. */
    suspend fun search(id: Long, words: String): Page {
        val source = source(id) ?: return Page(emptyList(), false, false)
        return books(source) { InteractiveRateLimitBypass.bypassing(FirstPages.hostOf(source)) { source.getSearchManga(1, words, filters(source)) } }
    }

    private suspend fun ask(source: CatalogueSource, kind: Kind, genre: String?, n: Int): Page =
        if (kind == Kind.GENRES) wished(source, MugiWish.read(genre), n) else books(source) { page(source, kind, genre, n) }

    private val can = java.util.concurrent.ConcurrentHashMap<Long, List<MugiOrder>>()

    /** The orders this source really has; Updated also works for one with only a list of the latest. */
    fun orders(source: CatalogueSource): List<MugiOrder> = can.getOrPut(source.id) {
        MugiOrder.entries.filter { o ->
            when (o) {
                MugiOrder.POPULAR -> true
                MugiOrder.FINISHED -> onlyFinished(filters(source))
                MugiOrder.UPDATED -> source.supportsLatest || MugiSorts.set(filters(source), o)
                MugiOrder.NEW -> MugiSorts.set(filters(source), o)
            }
        }
    }

    /**
     * Genres with an order (owner, Jan 2). The plugin is asked for everything its filters know; what they don't is looked up in
     * the tags of the books that came, two pages at a time, so a row isn't left with three books.
     */
    private suspend fun wished(source: CatalogueSource, wish: MugiWish, n: Int): Page {
        val f = filters(source)
        val g = MugiSourceGenres(f)
        var tapped = 0
        val rest = wish.with.filter { name ->
            val one = g.all.firstOrNull { it.name.trim().equals(name, true) }
            if (one == null || (tapped > 0 && !g.several)) true else { if (!one.on) one.tap(); tapped++; false }
        }
        val out = wish.without.filter { name ->
            val one = g.all.firstOrNull { it.name.trim().equals(name, true) }
            if (one == null || !one.canLeaveOut) true else { if (!one.left) one.leaveOut(); tapped++; false }
        }
        val ordered = when (wish.order) {
            null, MugiOrder.POPULAR -> { wish.order?.let { MugiSorts.set(f, it) }; true }
            MugiOrder.FINISHED -> onlyFinished(f) || return Page(emptyList(), false)
            else -> MugiSorts.set(f, wish.order)
        }
        val list = when {
            ordered && (tapped > 0 || wish.order == MugiOrder.NEW || wish.order == MugiOrder.FINISHED) -> null
            wish.order == MugiOrder.NEW -> return Page(emptyList(), false)
            wish.order == MugiOrder.UPDATED && source.supportsLatest -> Kind.LATEST
            wish.order == MugiOrder.UPDATED && ordered -> null
            wish.order == MugiOrder.UPDATED -> return Page(emptyList(), false)
            else -> Kind.POPULAR
        }
        // from a plain list every genre has to be looked up
        val look = if (list != null) MugiWish(wish.with, wish.without) else MugiWish(rest, out)
        suspend fun one(at: Int): Page = if (list != null) books(source) { page(source, list, null, at) } else books(source) {
            val host = FirstPages.hostOf(source)
            if (at == 1) FirstPages.other(source, "genre ${wish.text.lowercase()}") { source.getSearchManga(1, "", f) } else InteractiveRateLimitBypass.bypassing(host) { source.getSearchManga(at, "", f) }
        }
        if (look.empty) return one(n)
        val novel = source.isNovelSource()
        val first = one(n * 2 - 1)
        val second = if (first.next && first.ok) one(n * 2) else null
        val all = first.books + second?.books.orEmpty()
        withTimeoutOrNull(20_000) { MugiBookFacts.ask(all.map { it.manga.title }, novel) }
        return Page(all.distinctBy { it.manga.id }.filter { look.allows(MugiBookFacts.tagsOf(it.manga, novel)) }, (second ?: first).next, first.ok)
    }

    private suspend fun books(source: CatalogueSource, from: suspend () -> MangasPage?): Page = withContext(Dispatchers.IO) {
        val id = source.id
        try {
            withTimeout(WAIT_MS) {
                val p = from() ?: return@withTimeout Page(emptyList(), false)
                val seen = HashSet<String>()
                val books = Injekt.get<NetworkToLocalManga>()(p.mangas.map { it.toDomainManga(id, source.isNovelSource()) }.filter { seen.add(it.url) })
                Page(shown(books.distinctBy { it.id }.map { MugiShelfBook(it) }), p.hasNextPage)
            }
        } catch (e: TimeoutCancellationException) {
            Page(emptyList(), false, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Page(emptyList(), false, false)
        } catch (e: LinkageError) {
            // an extension too old for this app
            Page(emptyList(), false, false)
        }
    }

    /** "Hide books already in the Library" also counts for rows. */
    fun shown(books: List<MugiShelfBook>): List<MugiShelfBook> =
        if (runCatching { Injekt.get<SourcePreferences>().hideInLibraryItems.get() }.getOrDefault(false)) books.filter { !it.manga.favorite } else books

    /** The books under a genre button, kept for a while: going back and forth between buttons asks nothing. */
    val genreBooks = mutableStateMapOf<String, List<MugiShelfBook>>()
    private val genreAt = HashMap<String, Long>()
    fun genreKey(ids: List<Long>, genre: String) = ids.joinToString(",") + "|" + genre.lowercase()

    suspend fun genre(ids: List<Long>, genre: String) {
        val key = genreKey(ids, genre)
        val now = System.currentTimeMillis()
        if (genreBooks[key] != null && now - (synchronized(genreAt) { genreAt[key] } ?: 0L) < KEEP_MS) return
        val lists = coroutineScope { ids.map { async { list(it, Kind.GENRES, genre).books } }.awaitAll() }
        val books = if (lists.size == 1) lists[0].take(24) else MugiHomeMix.mixed(lists, HashSet(), 24)
        genreBooks[key] = books
        // nothing came: asked again the next time it's picked
        synchronized(genreAt) { genreAt[key] = if (books.isEmpty()) 0L else now }
    }
}

/** The rows of one source's page (owner-approved pictures, Dec 28: "tap an extension" and "rows everywhere"). */
internal object MugiSourceShelves {
    /**
     * How long the rows of its website may take once its Popular is here. Later than that the source's own lists fill in, and
     * its front page is there next time (6 seconds before; owner, Dec 30: novel plugins load slow).
     */
    private const val FRONT_WAIT_MS = 2_500L
    private const val KEEP_MS = 10 * 60_000L

    val pages = mutableStateMapOf<Long, List<MugiShelf>>()
    val genres = mutableStateMapOf<Long, List<String>>()
    val several = mutableStateMapOf<Long, Boolean>()
    private val at = HashMap<Long, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun forget(id: Long) {
        pages.remove(id)
        genres.remove(id)
        synchronized(at) { at.remove(id) }
        prefs()?.edit()?.remove("$id")?.apply()
    }

    /** Asked for new ones: the rows stay until the new ones are here. */
    fun old() = synchronized(at) { at.clear() }

    suspend fun load(source: CatalogueSource) = withContext(Dispatchers.IO) {
        val id = source.id
        val now = System.currentTimeMillis()
        if (pages[id] != null && now - (synchronized(at) { at[id] } ?: 0L) < KEEP_MS) return@withContext
        // what was here last time, also after the app was closed, before the plugin has even started
        if (pages[id] == null) rememberedPage(id)?.let { pages[id] = it }
        val has = MugiShelfFill.has(source)
        genres[id] = if (Kind.GENRES in has) MugiShelfFill.genres(source) else emptyList()
        several[id] = MugiShelfFill.several(source)
        withTimeoutOrNull(2_000) { MugiTaste.load() }
        if (pages[id] == null) {
            val last = MugiFrontLoad.remembered(id)
            if (last.isNotEmpty()) pages[id] = plan(source, last, has)
        }
        // goes on when you leave, so coming back finds it
        val visit = scope.async { MugiFrontLoad.rows(source) }
        // its Popular is asked for anyway (both share one answer): show it the moment it's here
        val popular = MugiShelfFill.list(id, Kind.POPULAR).books.take(30)
        if (pages[id] == null && popular.isNotEmpty()) pages[id] = plan(source, emptyList(), has).map { if (it.kind == Kind.POPULAR) it.copy(books = popular) else it }
        ahead(listOf(MugiShelf("", Kind.POPULAR, Look.BIG, popular, false)), source.isNovelSource())
        val front = withTimeoutOrNull(FRONT_WAIT_MS) { visit.await() } ?: MugiFrontLoad.last(id)
        val plan = plan(source, front, has).map { if (it.kind == Kind.POPULAR && it.books == null && popular.isNotEmpty()) it.copy(books = popular) else it }
        pages[id] = plan
        // the rest together, not one after the other
        coroutineScope {
            plan.filter { it.books == null && it.look != Look.GENRES }.forEach { shelf ->
                launch {
                    val books = MugiShelfFill.list(id, shelf.kind, shelf.genre).books.take(30)
                    synchronized(at) { pages[id] = pages[id].orEmpty().mapNotNull { if (it.name != shelf.name) it else if (books.isEmpty()) null else it.copy(books = books) } }
                }
            }
        }
        remember(id, pages[id].orEmpty())
        ahead(pages[id].orEmpty(), source.isNovelSource())
        // nothing at all (site down): not kept, so trying again really tries
        if (pages[id].orEmpty().none { !it.books.isNullOrEmpty() }) pages.remove(id) else synchronized(at) { at[id] = if (MugiFrontLoad.soon(id)) now - KEEP_MS + 20_000 else now }
    }

    /** The covers every row starts with, and the stories of the first books, before you get there (owner, Jan 2: it has to be snappy). */
    fun ahead(page: List<MugiShelf>, novel: Boolean) {
        val app = runCatching { Injekt.get<android.app.Application>() }.getOrNull() ?: return
        scope.launch {
            val rows = page.mapNotNull { it.books?.take(4) }.filter { it.isNotEmpty() }
            val loader = coil3.SingletonImageLoader.get(app)
            rows.flatten().distinctBy { it.manga.id }.take(40).forEach { b ->
                loader.enqueue(coil3.request.ImageRequest.Builder(app).data(b.manga.asMangaCover()).size(420, 600).build())
            }
            if (novel) rows.firstOrNull()?.take(4)?.forEach { b -> launch { runCatching { MugiBookFacts.readOwn(b.manga) } } }
        }
    }

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_source_pages"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    private fun remember(id: Long, page: List<MugiShelf>) {
        if (page.none { !it.books.isNullOrEmpty() }) return
        val all = org.json.JSONArray()
        page.forEach { s ->
            val books = org.json.JSONArray()
            s.books.orEmpty().take(12).forEach { books.put(org.json.JSONArray().put(it.manga.id).put(it.chapter.orEmpty())) }
            all.put(org.json.JSONObject().put("n", s.name).put("k", s.kind.name).put("l", s.look.name).put("m", s.more).put("g", s.genre.orEmpty()).put("b", books))
        }
        prefs()?.edit()?.putString("$id", all.toString())?.apply()
    }

    /** The times are left out: "3h" would be a lie by now. The genre row comes with the plugin itself. */
    private suspend fun rememberedPage(id: Long): List<MugiShelf>? = runCatching {
        val all = org.json.JSONArray(prefs()?.getString("$id", null) ?: return null)
        val get = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>()
        (0 until all.length()).mapNotNull { i ->
            val s = all.getJSONObject(i)
            // a genre row from before beta 92
            if (s.getString("k") == Kind.GENRES.name && s.optString("g").isNotEmpty()) return@mapNotNull null
            val b = s.getJSONArray("b")
            val books = (0 until b.length()).mapNotNull { n -> b.getJSONArray(n).let { one -> get.await(one.getLong(0))?.let { m -> MugiShelfBook(m, one.optString(1).ifEmpty { null }) } } }
            val look = MugiRowPlan.Look.valueOf(s.getString("l"))
            if (books.isEmpty() && look != MugiRowPlan.Look.GENRES) null
            else MugiShelf(s.getString("n"), Kind.valueOf(s.getString("k")), look, if (look == MugiRowPlan.Look.GENRES) null else MugiShelfFill.shown(books), s.optBoolean("m"), lists(id, Kind.valueOf(s.getString("k"))), s.optString("g").ifEmpty { null })
        }.takeIf { p -> p.any { !it.books.isNullOrEmpty() } }
    }.onFailure { if (it is CancellationException) throw it }.getOrNull()

    private fun plan(source: CatalogueSource, front: List<MugiFrontLoad.Row>, has: List<Kind>): List<MugiShelf> {
        val was = pages[source.id].orEmpty()
        val books = HashMap<MugiFrontRows.Row, List<MugiShelfBook>>()
        val rows = front.map { r ->
            val row = MugiFrontRows.Row(r.name, r.books.map { MugiFrontRows.Book("${it.manga.id}", it.manga.url, it.manga.title, "", it.chapter, it.ago) }, r.more)
            books[row] = MugiShelfFill.shown(r.books.map { MugiShelfBook(it.manga, it.chapter, MugiRowPlan.short(it.ago)) })
            row
        }
        val page = MugiRowPlan.page(rows, has).mapNotNull { p ->
            val mine = if (p.row != null) books[p.row] else was.firstOrNull { it.name == p.name && it.kind == p.kind }?.books
            if (p.row != null && mine.isNullOrEmpty()) null else MugiShelf(p.name, p.kind, p.look, mine, p.kind in has || (mine?.size ?: 0) > SHOWN, if (p.kind in has) lists(source.id, p.kind) else emptyList())
        }.toMutableList()
        fun add(at: Int, name: String, kind: Kind, genre: String?) {
            if (page.none { it.name == name }) page.add(at.coerceAtMost(page.size), MugiShelf(name, kind, Look.COVERS, was.firstOrNull { it.name == name && it.kind == kind }?.books, true, listOf(source.id), genre))
        }
        // picked for you, right under the big cards. No genre rows by themselves (owner, Dec 31): that's what the Genres row is for
        val mine = MugiTaste.now.value.tags
        if (mine.isNotEmpty()) add(1, "For you", Kind.FORYOU, null)
        return page
    }

    private fun lists(id: Long, kind: Kind): List<Long> = if (kind in setOf(Kind.POPULAR, Kind.LATEST, Kind.FINISHED, Kind.GENRES, Kind.FORYOU)) listOf(id) else emptyList()

    /** With fewer books than this, everything is in view already: no arrow. */
    const val SHOWN = 6
}

/** Home with all your sources together (owner-approved picture, Dec 28: "home mixed"). */
internal object MugiHomeMix {
    /** In the order they start with; the switch and the place of each one are yours ([MugiHomeRows]). */
    val Kinds = listOf(Kind.POPULAR, Kind.LATEST, Kind.NEW, Kind.GENRES, Kind.RECOMMENDED)
    fun name(kind: Kind) = when (kind) {
        in MugiAniList.Kinds -> MugiAniList.name(kind)
        Kind.POPULAR -> "Popular now"
        Kind.LATEST -> "Just updated"
        Kind.NEW -> "New series"
        Kind.GENRES -> "Genres"
        else -> "Recommended"
    }
    fun look(kind: Kind) = when (kind) {
        in MugiAniList.Kinds -> MugiAniList.look(kind)
        Kind.POPULAR -> Look.BIG
        Kind.LATEST -> Look.LIST
        Kind.GENRES -> Look.GENRES
        else -> Look.COVERS
    }

    private const val KEEP_MS = 15 * 60_000L
    private const val FIRST_MS = 7_000L
    private const val FRONT_WAIT_MS = 6_000L
    private const val MOST = 40

    /** What one source brought. */
    private class Part(val kinds: Map<Kind, List<MugiShelfBook>>, val genres: List<String>, val ok: Boolean)

    /** [genres]: each genre and the sources that have it. */
    class Mix(val ids: List<Long>, val shelves: List<MugiShelf>, val at: Long, val genres: List<Pair<String, List<Long>>> = emptyList(), val failed: Boolean = false)

    private val mangaMix = mutableStateOf<Mix?>(null)
    private val novelMix = mutableStateOf<Mix?>(null)
    fun mix(novels: Boolean): Mix? = (if (novels) novelMix else mangaMix).value
    private fun set(novels: Boolean, mix: Mix?) { (if (novels) novelMix else mangaMix).value = mix }

    fun forget() {
        mangaMix.value = mangaMix.value?.let { Mix(it.ids, it.shelves, 0, it.genres) }
        novelMix.value = novelMix.value?.let { Mix(it.ids, it.shelves, 0, it.genres) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun load(ids: List<Long>, novels: Boolean) {
        val had = mix(novels)
        val now = System.currentTimeMillis()
        if (had != null && had.ids == ids && now - had.at < KEEP_MS) return
        if (ids.isEmpty()) return set(novels, null)
        // last time's books right away
        if (had == null) remembered(novels, ids)?.let { set(novels, it) }
        val parts = arrayOfNulls<Part>(ids.size)
        coroutineScope {
            val few = Semaphore(5)
            val all = ids.mapIndexed { i, id -> async { few.withPermit { parts[i] = part(id) } } }
            // one slow site shouldn't keep the page empty: what's there after a while is shown, the rest joins behind it
            if (withTimeoutOrNull(FIRST_MS) { all.awaitAll() } == null && mix(novels)?.shelves.isNullOrEmpty()) {
                val first = build(ids, parts.toList(), emptyList())
                if (first.any { it.books?.isNotEmpty() == true }) set(novels, Mix(ids, first, 0, genres(ids, parts.toList())))
                all.awaitAll()
                set(novels, Mix(ids, build(ids, parts.toList(), first), now, genres(ids, parts.toList())))
            } else {
                all.awaitAll()
                val new = build(ids, parts.toList(), emptyList())
                val none = new.none { it.books?.isNotEmpty() == true }
                // nothing answered (no internet): last time's books stay, and a minute later it's tried again
                if (none) set(novels, Mix(ids, mix(novels)?.shelves.orEmpty(), now - KEEP_MS + 60_000, mix(novels)?.genres.orEmpty(), true)) else set(novels, Mix(ids, new, if (parts.all { it?.ok == true }) now else now - KEEP_MS + 2 * 60_000, genres(ids, parts.toList())))
            }
        }
        mix(novels)?.takeIf { it.at > 0 && !it.failed }?.let { remember(novels, it) }
    }

    private suspend fun part(id: Long): Part = withContext(Dispatchers.IO) {
        val source = MugiShelfFill.source(id)
        if (source == null || id in MugiSourcePause.pausedIds()) return@withContext Part(emptyMap(), emptyList(), false)
        val popular = MugiShelfFill.list(id, Kind.POPULAR)
        if (popular.books.isEmpty()) return@withContext Part(emptyMap(), emptyList(), false)
        MugiSourcePause.recordSuccess(id)
        val visit = scope.async { MugiFrontLoad.rows(source) }
        val front = (withTimeoutOrNull(FRONT_WAIT_MS) { visit.await() } ?: MugiFrontLoad.last(id)).ifEmpty { MugiFrontLoad.remembered(id) }
        val kinds = HashMap<Kind, List<MugiShelfBook>>()
        for (r in front) {
            val k = MugiRowPlan.kind(r.name).let { if (it == Kind.FEATURED) Kind.RECOMMENDED else it }
            if (k !in Kinds || k in kinds) continue
            kinds[k] = MugiShelfFill.shown(r.books.map { MugiShelfBook(it.manga, it.chapter, MugiRowPlan.short(it.ago)) })
        }
        if (Kind.POPULAR !in kinds) kinds[Kind.POPULAR] = popular.books.take(30)
        if (Kind.LATEST !in kinds && source.supportsLatest) kinds[Kind.LATEST] = MugiShelfFill.list(id, Kind.LATEST).books.take(30)
        Part(kinds, MugiShelfFill.genres(source), true)
    }

    private fun build(ids: List<Long>, parts: List<Part?>, first: List<MugiShelf>): List<MugiShelf> {
        val used = HashSet<String>()
        first.forEach { s -> s.books?.forEach { used += MugiRowPlan.same(it.manga.title) } }
        val order = genres(ids, parts)
        return Kinds.mapNotNull { k ->
            if (k == Kind.GENRES) return@mapNotNull if (order.isEmpty()) null else MugiShelf(name(k), k, Look.GENRES, null, true)
            val had = first.firstOrNull { it.kind == k }?.books.orEmpty()
            val more = mixed(parts.mapNotNull { it?.kinds?.get(k) }, used, MOST - had.size, k == Kind.POPULAR, if (had.isEmpty()) 4 else 1)
            val books = had + more
            if (books.isEmpty()) null else MugiShelf(name(k), k, look(k), books, true, if (k == Kind.POPULAR || k == Kind.LATEST) ids else emptyList())
        }
    }

    /** The ones most of your sources have, in the order each source already gives them. */
    private fun genres(ids: List<Long>, parts: List<Part?>): List<Pair<String, List<Long>>> {
        val names = LinkedHashMap<String, Pair<String, MutableList<Long>>>()
        parts.forEachIndexed { i, p -> p?.genres?.forEach { g -> names.getOrPut(g.lowercase()) { g to ArrayList<Long>() }.second += ids[i] } }
        return names.values.sortedByDescending { it.second.size.coerceAtMost(3) }.take(24).map { it.first to it.second.take(4) }
    }

    /** One from each source in turn, never the same book twice; a book on more sources remembers all of them. */
    fun mixed(lists: List<List<MugiShelfBook>>, used: MutableSet<String>, max: Int, popular: Boolean = false, least: Int = 4): List<MugiShelfBook> {
        val on = HashMap<String, LinkedHashSet<Long>>()
        lists.forEach { l -> l.forEach { on.getOrPut(MugiRowPlan.same(it.manga.title)) { LinkedHashSet() } += it.manga.source } }
        return MugiRowPlan.mix(lists, used, max, popular, least) { it.manga.title }
            .map { b -> MugiShelfBook(b.manga, b.chapter, b.ago, (listOf(b.manga.source) + on[MugiRowPlan.same(b.manga.title)].orEmpty()).distinct(), b.why) }
    }

    // ---- last time's books ----

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_home_mix"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    private fun remember(novels: Boolean, mix: Mix) {
        val all = org.json.JSONObject()
        mix.shelves.forEach { s ->
            val books = org.json.JSONArray()
            s.books.orEmpty().take(12).forEach { b -> books.put(org.json.JSONArray().put(b.manga.id).put(b.chapter.orEmpty()).put(b.from.joinToString(","))) }
            all.put(s.kind.name, books)
        }
        prefs()?.edit()?.putString(if (novels) "novels" else "manga", all.toString())?.apply()
    }

    private suspend fun remembered(novels: Boolean, ids: List<Long>): Mix? = withContext(Dispatchers.IO) {
        runCatching {
            val all = org.json.JSONObject(prefs()?.getString(if (novels) "novels" else "manga", null) ?: return@runCatching null)
            val get = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>()
            val shelves = Kinds.mapNotNull { k ->
                val books = all.optJSONArray(k.name) ?: return@mapNotNull null
                val had = (0 until books.length()).mapNotNull { i ->
                    val one = books.getJSONArray(i)
                    // a source you removed or turned off is gone from here too
                    get.await(one.getLong(0))?.takeIf { it.source in ids }
                        ?.let { MugiShelfBook(it, one.optString(1).ifEmpty { null }, null, one.optString(2).split(",").mapNotNull { s -> s.toLongOrNull() }.ifEmpty { listOf(it.source) }) }
                }
                if (had.size < 4) null else MugiShelf(name(k), k, look(k), had, true, if (k == Kind.POPULAR || k == Kind.LATEST) ids else emptyList())
            }
            if (shelves.isEmpty()) null else Mix(ids, shelves, 0)
        }.getOrNull()
    }
}
