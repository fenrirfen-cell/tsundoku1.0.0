package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.model.ReadOnlyListEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/**
 * Your own tracker lists as identification evidence — read only, optional, through the trackers you already signed
 * into in the app (no new logins, no extra accounts). A Library book whose title matches an entry on your MyAnimeList,
 * AniList, Kitsu, MangaUpdates or Novel Updates list gets that entry's exact ids as a candidate; the usual rules still
 * check the title, format and competing entries before anything is accepted (a list entry agreeing with a catalog
 * search is "two catalogs agree").
 *
 * - Nothing is ever written to a tracker. Tokens stay in the trackers' own storage; only names and ids are kept, on the
 *   phone (files/mugi_tracker_lists.json), refreshed at most once a day, never sent anywhere.
 * - Incognito: lists are neither refreshed nor used.
 * - Secret Library books never reach this (identification only checks regular-Library books).
 */
object MugiTrackerLists {

    @Serializable
    private data class Saved(val at: Long, val entries: List<E>, val counts: Map<String, Int> = emptyMap())

    @Serializable
    private data class E(val t: String, val ids: Map<String, String>, val n: List<String>, val ty: String? = null)

    private val json = Json { ignoreUnknownKeys = true }
    private const val DAY = 86_400_000L
    @Volatile private var mem: Saved? = null

    /** Per profile (your lists are personal); the owner keeps the original file name. */
    private fun file(context: Context): File {
        val p = runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }.getOrDefault(eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID)
        return File(context.filesDir, if (p == eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID) "mugi_tracker_lists.json" else "mugi_tracker_lists_p_$p.json")
    }

    /** Catalog ids of everything on your tracker lists ("al:1", "mal:2"): Expedition leaves these out (you know them). */
    fun knownIds(context: Context): Set<String> = if (incognito()) emptySet()
    else saved(context)?.entries.orEmpty().flatMap { e -> e.ids.map { (k, v) -> "$k:$v" } }.toSet()

    fun incognito(): Boolean = runCatching { Injekt.get<BasePreferences>().incognitoMode.get() }.getOrDefault(false)

    private fun saved(context: Context): Saved? = mem ?: runCatching {
        json.decodeFromString(Saved.serializer(), file(context).readText())
    }.getOrNull()?.also { mem = it }

    /** When the lists were last read (0 = never), and how many entries each tracker gave. */
    fun status(context: Context): Pair<Long, Map<String, Int>> = saved(context)?.let { it.at to it.counts } ?: (0L to emptyMap())

    /**
     * Reads your lists from every tracker you're signed into, at most once a day (background; one tracker at a time).
     * Returns true when the lists changed.
     */
    suspend fun refreshIfDue(context: Context): Boolean {
        if (incognito()) return false
        val old = saved(context)
        if (old != null && System.currentTimeMillis() - old.at < DAY) return false
        val tm = Injekt.get<TrackerManager>()
        val readers: List<Pair<String, suspend () -> List<ReadOnlyListEntry>>> = listOf(
            "MyAnimeList" to { tm.myAnimeList.readOnlyList() },
            "AniList" to { tm.aniList.readOnlyList() },
            "Kitsu" to { tm.kitsu.readOnlyList() },
            "MangaUpdates" to { tm.mangaUpdates.readOnlyList() },
            "Novel Updates" to { tm.novelUpdates.readOnlyList() },
        )
        val all = ArrayList<E>()
        val counts = LinkedHashMap<String, Int>()
        for ((name, read) in readers) {
            // a tracker that fails keeps its previous entries (a temporary error never empties your list)
            val got = runCatching { read() }.getOrNull()
            if (got == null) {
                old?.entries?.filter { it.t == name }?.let { all += it; counts[name] = it.size }
                continue
            }
            if (got.isEmpty()) continue
            all += got.map { E(it.tracker, it.ids, it.names.filter { n -> n.isNotBlank() }.take(12), it.type) }
            counts[name] = got.size
        }
        val now = Saved(System.currentTimeMillis(), all, counts)
        runCatching { file(context).writeText(json.encodeToString(Saved.serializer(), now)) }
        mem = now
        return old?.entries?.map { it.ids } != now.entries.map { it.ids }
    }

    /** Entries on your lists whose name is close to the book's (offline). Empty in incognito. */
    fun candidates(context: Context, local: BookMatchRules.Local): List<Candidate> {
        if (incognito()) return emptyList()
        val entries = saved(context)?.entries.orEmpty()
        if (entries.isEmpty()) return emptyList()
        return match(local, entries.map { ReadOnlyListEntry(it.t, it.ids, it.n, it.ty) })
    }

    /** Pure (tested): the list entries that could be this book, as candidates for the usual rules. */
    internal fun match(local: BookMatchRules.Local, entries: List<ReadOnlyListEntry>): List<Candidate> {
        val ours = (listOf(local.title) + local.altTitles).filter { it.isNotBlank() }
        return entries.filter { e -> e.names.any { n -> ours.any { BookMatchRules.similarity(it, n) >= 0.85 } } }.map { e ->
            val kind = BookMatchRules.kindOf(e.type)
            Candidate(
                id = e.ids["al"]?.toIntOrNull() ?: 0,
                names = e.names,
                format = if (kind == "NOVEL") "NOVEL" else null,
                kind = kind,
                ids = e.ids,
                providers = listOf("your ${e.tracker} list"),
            )
        }
    }

    /** Forgets the saved lists (e.g. after signing out of trackers). */
    fun clear(context: Context) {
        mem = null
        file(context).delete()
    }
}
