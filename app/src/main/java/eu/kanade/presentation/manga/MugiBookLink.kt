package eu.kanade.presentation.manga

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.mugi.MugiProfileData
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAnimeEnds
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAnimePlace
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAnimeSpot
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStoryFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStoryLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** How much an episode you didn't watch yet may say. */
internal enum class MugiSpoilers(val title: String) { ALL("Hides everything new"), TEXT("Hides only the text"), OFF("Hides nothing") }

/** What you said yourself about a book's anime: kept on this phone, for this profile. */
internal object MugiAnimeChoice {
    private val prefs by lazy { Injekt.get<android.app.Application>().getSharedPreferences(MugiProfileData.scopedName("mugi_anime_spots"), Context.MODE_PRIVATE) }
    val version = mutableIntStateOf(0)

    /** The last chapter you saw in the anime, and the episode you were at when you said so. */
    fun found(book: Long): Pair<Double, Int>? = prefs.getString("ch_$book", null)?.split("|")?.let { p -> (p[0].toDoubleOrNull() ?: return null) to (p.getOrNull(1)?.toIntOrNull() ?: 0) }
    fun keepFound(book: Long, chapter: Double?, episode: Int) = edit { if (chapter == null) remove("ch_$book") else putString("ch_$book", "$chapter|$episode") }

    /** "I'm at this episode", for what you watched somewhere else. */
    fun episode(book: Long): Int = prefs.getInt("ep_$book", 0)
    fun keepEpisode(book: Long, n: Int) = edit { putInt("ep_$book", n) }

    fun anime(book: Long): Int = prefs.getInt("an_$book", 0)
    fun keepAnime(book: Long, aniList: Int) = edit { putInt("an_$book", aniList); remove("ep_$book"); remove("ch_$book") }

    /** The box beside the cover: your reading instead of the anime. */
    fun reading(book: Long): Boolean { version.intValue; return prefs.getBoolean("rd_$book", false) }
    fun keepReading(book: Long, on: Boolean) = edit { putBoolean("rd_$book", on) }

    var spoilers: MugiSpoilers
        get() { version.intValue; return MugiSpoilers.entries.getOrElse(prefs.getInt("hide", 0)) { MugiSpoilers.ALL } }
        set(v) = edit { putInt("hide", v.ordinal) }

    private fun edit(run: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(run).apply()
        version.intValue++
    }
}

internal data class MugiSeason(val first: Int, val last: Int, val name: String)

/** The anime as the page shows it. [seen]: everything up to this episode counts as watched. */
internal data class MugiAnimeView(
    val title: String, val cover: String?, val episodes: List<EmbeddedHost.AnimeEpisode>, val seen: Int, val seasons: List<MugiSeason>, val airing: Boolean,
    val now: EmbeddedHost.AnimeEpisode?, val count: String, val place: String?,
) {
    companion object {
        /** Pure (tested). [part]: the part of the story you're in, for an anime without seasons. */
        fun of(title: String, cover: String?, parts: List<Int?>, airing: Boolean, all: List<EmbeddedHost.AnimeEpisode>, own: Int, part: (Int) -> String?): MugiAnimeView? {
            if (all.isEmpty()) return null
            val total = all.last().n
            val seen = maxOf(own, all.filter { it.watched }.maxOfOrNull { it.n } ?: 0).coerceAtMost(total)
            val now = all.firstOrNull { it.n > seen && it.fraction > 0f } ?: all.firstOrNull { it.n > seen }
            val seasons = ArrayList<MugiSeason>()
            var from = 1
            parts.forEachIndexed { i, n ->
                val last = if (i == parts.lastIndex) total else (from + (n ?: 0) - 1).coerceAtMost(total)
                if (last >= from) seasons += MugiSeason(from, last, "Season ${i + 1}")
                from = last + 1
            }
            if (seasons.isEmpty()) seasons += MugiSeason(1, total, "Season 1")
            val at = seasons.firstOrNull { (now?.n ?: total) in it.first..it.last } ?: seasons.last()
            val first = seasons.size > 1 && at === seasons.first()
            return MugiAnimeView(
                title, cover, all, seen, seasons, airing, now, "$seen of ${if (first) at.last else total} watched",
                if (seasons.size > 1) at.name else now?.let { part(it.n) },
            )
        }
    }
}

/** How far you've read, for the box beside the cover. Pure (tested). */
internal data class MugiReadView(val big: String, val small: String?, val fraction: Float, val count: String, val left: String?) {
    companion object {
        fun of(read: Int, total: Int, started: Boolean, finished: Boolean, loading: Boolean): MugiReadView = when {
            total <= 0 -> if (loading) MugiReadView("Loading", null, 0f, "Looking for chapters", null) else MugiReadView("No chapters", null, 0f, "Nothing on this source yet", null)
            read >= total -> MugiReadView(if (finished) "All read" else "Caught up", null, 1f, "$total of $total", if (finished) "The end" else "More to come")
            read == 0 && !started -> MugiReadView("Not started", null, 0f, if (total == 1) "1 chapter" else "$total chapters", null)
            else -> MugiReadView("${(read * 100 / total).coerceAtLeast(if (read > 0) 1 else 0)}%", "read", read.toFloat() / total, "$read of $total", "${total - read} left")
        }
    }
}

/** What belongs to an open book: its story, the books like it, its anime, and where that stopped. */
@Stable
internal class MugiBookLink(val manga: Manga) {
    var facts by mutableStateOf<MugiStoryFacts?>(null)
    /** AniList answered, or can't be asked: the story card knows what to show. */
    var asked by mutableStateOf(false)
    var view by mutableStateOf<MugiAnimeView?>(null)
    internal var ends by mutableStateOf<MugiAnimeEnds?>(null)
    internal var endsAsked by mutableStateOf(false)
    var chosen by mutableIntStateOf(0)

    val anime get() = facts?.anime?.getOrNull(chosen)

    private val spans by derivedStateOf {
        val long = facts?.id?.let(MugiAnimePlace::longParts).orEmpty()
        if (long.isNotEmpty()) long else anime?.let { a -> if (chosen == 0 || (facts?.anime?.size ?: 0) == 1) MugiAnimePlace.seasons(a.parts.map { it.episodes }, ends) else emptyList() }.orEmpty()
    }

    fun part(episode: Int): String? = MugiAnimePlace.partOf(spans, episode)?.name

    /** The same without what you found yourself: the part of the book to look in. */
    val range: MugiAnimeSpot get() = MugiAnimePlace.spot(spans, view?.seen ?: 0)

    /** Where the anime stopped. What you found yourself counts until you watch on. */
    val spot: MugiAnimeSpot by derivedStateOf {
        MugiAnimeChoice.version.intValue
        val seen = view?.seen ?: 0
        val own = MugiAnimeChoice.found(manga.id)
        if (own != null && own.second == seen) MugiAnimeSpot(exact = own.first) else MugiAnimePlace.spot(spans, seen)
    }
    val foundByYou: Boolean get() { MugiAnimeChoice.version.intValue; return MugiAnimeChoice.found(manga.id)?.second == view?.seen }

    /** The last episode of a season or a part, when its chapter is known for sure. */
    fun endAt(episode: Int): Double? = spans.firstOrNull { it.lastEpisode == episode }?.lastChapter

    suspend fun play(activity: Activity, n: Int) {
        anime?.let { EmbeddedHost.playAnime?.invoke(activity, it.parts, n) }
    }

    internal suspend fun refresh() {
        val all = facts?.anime.orEmpty()
        val ask = EmbeddedHost.animeProgress
        if (all.isEmpty() || ask == null) return
        val got = all.take(3).map { a ->
            try {
                withContext(Dispatchers.Default) { ask(a.parts) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        val own = MugiAnimeChoice.anime(manga.id).takeIf { it != 0 }?.let { id -> all.indexOfFirst { a -> a.parts.any { it.aniList == id } } }?.takeIf { it in got.indices }
        // the one you picked, else the one you watched last, else the longest
        val i = own ?: got.indices.filter { (got[it]?.touchedAt ?: 0) > 0 }.maxByOrNull { got[it]!!.touchedAt } ?: 0
        chosen = i
        val a = all[i]
        view = got.getOrNull(i)?.let { p -> MugiAnimeView.of(a.title, a.parts.first().cover, a.parts.map { it.episodes }, a.airing, p.episodes, MugiAnimeChoice.episode(manga.id), ::part) }
    }
}

@Composable
internal fun rememberMugiBookLink(manga: Manga): MugiBookLink {
    val context = LocalContext.current
    val link = remember(manga.id) { MugiBookLink(manga).apply { MugiStoryLink.known(manga.title, manga.isNovel)?.let { facts = it; asked = true } } }
    var back by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { back++ }
    LaunchedEffect(manga.id, manga.title) {
        if (link.facts == null) link.facts = MugiStoryLink.of(context, manga)
        link.asked = true
        link.facts?.let { f -> if (f.anime.isNotEmpty()) link.ends = MugiStoryLink.ends(f.id) }
        link.endsAsked = true
    }
    LaunchedEffect(link, link.facts, link.ends, back, MugiAnimeChoice.version.intValue) { link.refresh() }
    return link
}
