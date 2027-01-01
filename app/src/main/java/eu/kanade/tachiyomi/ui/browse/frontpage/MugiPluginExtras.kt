package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateMapOf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Rows under a plugin's own ones (owner-approved, Dec 31): books like the ones you read, and what everyone reads now. They
 * are the same on every plugin, so they're turned on and off once for all of them.
 */
internal object MugiPluginExtras {
    private class Extra(val name: String, val line: String, val kind: Kind, val on: Boolean, val from: MugiTracker?, val list: String?)

    private const val READ = "Because you read"
    private const val AGAIN = "Because you also read"
    private val all = listOf(
        Extra(READ, "", Kind.RECOMMENDED, true, null, null), Extra("Popular and new today", "AniList", Kind.AL_TRENDING, true, null, null),
        Extra("Popular this week, everywhere", "MangaUpdates", Kind.AL_TRENDING, true, MugiTracker.UPDATES, "Popular this week"), Extra(AGAIN, "", Kind.RECOMMENDED, true, null, null),
        Extra("Top rated, everywhere", "MyAnimeList", Kind.AL_TOP, true, MugiTracker.MAL, "Top rated"), Extra("Most read, everywhere", "MyAnimeList", Kind.POPULAR, true, MugiTracker.MAL, "Most read"),
        Extra("Trending, everywhere", "Kitsu", Kind.AL_TRENDING, false, MugiTracker.KITSU, "Trending"),
    )
    val names = all.map { it.name }.toSet()
    /** The row that shows this list of a tracker already, when there is one. */
    fun nameOf(tracker: MugiTracker?, list: String?): String? = if (tracker == null) null else all.firstOrNull { it.from == tracker && it.list == list }?.name
    val off = all.filter { !it.on }.map { it.name }.toSet()

    private val books = mutableStateMapOf<String, List<MugiShelfBook>>()
    /** The book a row is about. */
    private val about = mutableStateMapOf<String, String>()
    private val at = HashMap<Boolean, Long>()
    private val busy = Mutex()
    private const val TRIES = 20
    private const val KEEP_MS = 30 * 60_000L
    private fun key(name: String, novel: Boolean) = (if (novel) "n|" else "m|") + name

    fun line(name: String, novel: Boolean): String? = about[key(name, novel)] ?: all.firstOrNull { it.name == name }?.line?.ifEmpty { null }

    /** What your reading says is never shown while your books are kept closed. */
    private fun mayShow(name: String) = (name != READ && name != AGAIN) || MugiTaste.now.value.tags.isNotEmpty()

    /**
     * Pure (tested): the rows after [own]. Books that are higher on the page already go behind the others and aren't taken
     * out: popular books are in every list, and a row would be gone without them (owner, Jan 1).
     */
    fun apart(own: List<List<String>>, extra: List<Pair<String, List<Pair<String, MugiShelfBook>>>>): List<Pair<String, List<MugiShelfBook>>> {
        val seen = own.flatten().toHashSet()
        return extra.map { (name, list) ->
            val (new, again) = list.distinctBy { it.first }.partition { it.first !in seen }
            // only what you see without swiping far counts as shown
            new.take(8).forEach { seen += it.first }
            name to (new + again).map { it.second }
        }.filter { it.second.size >= 4 }
    }

    /**
     * Pure (tested): every plugin has other books. The list that brings the most books this plugin's own rows don't have goes
     * first; what's about your reading stays where it is (owner, Jan 1).
     */
    fun byNew(names: List<String>, books: Map<String, List<String>>, own: Set<String>): List<String> {
        val moving = names.filter { it != READ && it != AGAIN }
        val sorted = moving.sortedByDescending { n -> books[n]?.take(12)?.count { it !in own } ?: -1 }.iterator()
        return names.map { if (it == READ || it == AGAIN) it else sorted.next() }
    }

    fun rows(own: List<MugiShelf>, novel: Boolean): List<MugiShelf> {
        val no = eu.kanade.tachiyomi.ui.browse.MugiForYou.no.value
        val hidden = MugiRowSetup.sharedOff()
        val lists = all.filter { it.name !in hidden && mayShow(it.name) }.mapNotNull { e ->
            books[key(e.name, novel)]?.let { l -> e.name to l.filter { MugiRowPlan.same(it.manga.title) !in no }.map { MugiRowPlan.known(it.manga.title) to it } }
        }
        val mine = own.map { r -> r.books.orEmpty().map { MugiRowPlan.known(it.manga.title) } }
        val shown = apart(mine, lists).toMap()
        val order = byNew(all.map { it.name }, lists.toMap().mapValues { l -> l.value.map { it.first } }, mine.flatten().toSet())
        // one that's turned off still has its place in "Change this page"
        return order.mapNotNull { n -> all.firstOrNull { it.name == n } }.filter { it.name in hidden && mayShow(it.name) || it.name in shown }.map { e ->
            MugiShelf(
                e.name, e.kind, Look.COVERS, shown[e.name] ?: books[key(e.name, novel)], e.from != null || e.kind == Kind.AL_TRENDING,
                ids = if (e.from != null) listOf(e.from.id) else if (e.kind == Kind.AL_TRENDING) listOf(MugiAniList.ID) else emptyList(),
                genre = if (e.from != null) (if (novel) "n" else "m") + e.list else if (e.kind == Kind.AL_TRENDING) (if (novel) "n" else "m") else null,
            )
        }
    }

    suspend fun load(novel: Boolean) = busy.withLock {
        val now = System.currentTimeMillis()
        if (at[novel]?.let { now - it < KEEP_MS } == true) return@withLock
        withContext(Dispatchers.IO) {
            MugiTaste.load()
            MugiAniList.know()
            val hidden = MugiRowSetup.sharedOff()
            var any = false
            coroutineScope {
                // what everyone reads doesn't wait for your own books
                launch {
                    for (e in all.filter { it.name !in hidden && it.name != READ && it.name != AGAIN }) {
                        val page = if (e.from != null) e.from.list((if (novel) "n" else "m") + e.list, 1) else MugiAniList.more(Kind.AL_TRENDING, novel, null, 1)
                        if (page.books.isNotEmpty()) { books[key(e.name, novel)] = page.books.take(24); any = true }
                    }
                }
                launch {
                    // sites often have their own name for a book, so a few don't match (owner, Jan 1: this row was missing): the
                    // books you read lately are tried until two did, by the id you or a tracker gave them first
                    val ids = runCatching {
                        eu.kanade.presentation.more.MugiBookIdentity.matches(Injekt.get<android.app.Application>()).filter { it.usable }.mapNotNull { m -> m.aniListId?.takeIf { it > 0 }?.let { m.mangaId to it } }.toMap()
                    }.getOrDefault(emptyMap())
                    val last = MugiTaste.now.value.last.map { it.book }.filter { it.novel == novel }.distinctBy { it.title }
                    var n = 0
                    for (book in last.take(TRIES)) {
                        if (n == 2) break
                        val name = if (n == 0) READ else AGAIN
                        if (name in hidden) { n++; continue }
                        val like = MugiStoryLink.about(book.title, novel, ids[book.id])?.like.orEmpty()
                        if (like.size < 4) continue
                        about[key(name, novel)] = book.title
                        books[key(name, novel)] = MugiAniList.shelved(like.map { it.book }).map { b -> MugiShelfBook(b.manga, b.chapter, b.ago, b.from, "Like ${book.title}") }
                        any = true
                        n++
                    }
                }
            }
            if (any) at[novel] = now
        }
    }

    /** One was turned on: its books are asked for. */
    fun again() = at.clear()
}
