package eu.kanade.presentation.manga

import eu.kanade.presentation.library.components.MugiWheelTarget
import eu.kanade.tachiyomi.data.library.MugiAltSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Open Latest (owner, Dec 16): the newest chapter across the book's linked sources, checked before it opens.
 *  1. Backup chapter lists older than [MugiAltSources.LATEST_FRESH_MS] are refreshed first (a backup may have Ch 41
 *     while the main source is still on Ch 40).
 *  2. The newest number is tried first; a chapter both sources have races them in the loader (first readable wins,
 *     the preferred source on a near-tie); a hand-picked source is honoured by the loader.
 *  3. Nothing readable → "Ch 41 can't be opened right now · Open Ch 40" instead of a reader error.
 * Resume / Continue and picking a chapter yourself never go through here.
 */
object MugiOpenLatest {
    sealed interface Outcome {
        data class Open(val target: MugiWheelTarget.Target, val page: MugiWheelTarget.Page.Readable?) : Outcome
        data class Unavailable(val latest: Chapter, val previous: Chapter?) : Outcome
        data object NoChapters : Outcome
    }

    /** Pure (unit-tested): the newest chapter rows (same number) to try, main-source rows first, then the one before. */
    fun pick(chapters: List<Chapter>, isAlt: (String) -> Boolean): Pair<List<Chapter>, Chapter?>? {
        val numbered = chapters.filter { it.chapterNumber >= 0 }
        if (numbered.isEmpty()) return null
        val top = numbered.maxOf { it.chapterNumber }
        val newest = numbered.filter { it.chapterNumber == top }.sortedBy { if (isAlt(it.url)) 1 else 0 }
        val before = numbered.filter { it.chapterNumber < top }.maxByOrNull { it.chapterNumber }
        return newest to before
    }

    suspend fun prepare(context: android.content.Context, manga: Manga): Outcome = withContext(Dispatchers.IO) {
        if (MugiAltSources.backupsStale(manga.id, MugiAltSources.LATEST_FRESH_MS)) {
            MugiAltSources.forceCheck(manga.id)
            withTimeoutOrNull(25_000) {
                runCatching {
                    Injekt.get<mihon.domain.source.interactor.UpdateMangaFromRemote>()(manga, fetchChapters = true, manualFetch = false)
                }
            }
        }
        val chapters = Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id, applyScanlatorFilter = true)
        val (newest, before) = pick(chapters) { MugiAltSources.isAlt(it) } ?: return@withContext Outcome.NoChapters
        val novel = runCatching { Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(manga.source).isNovelSource }.getOrDefault(false)
        for (c in newest) {
            val page = if (!c.read && c.lastPageRead > 0) c.lastPageRead.toInt() else 0
            val t = MugiWheelTarget.Target(
                mangaId = manga.id, chapter = c, page = page, started = c.read || c.lastPageRead > 0,
                chapterLabel = "Chapter ${formatNumber(c.chapterNumber)}", novel = novel,
            )
            val loaded = withTimeoutOrNull(20_000) { MugiWheelTarget.loadPage(context, t) }
            if (loaded is MugiWheelTarget.Page.Readable) return@withContext Outcome.Open(t, loaded)
        }
        Outcome.Unavailable(newest.first(), before)
    }

    /** Runs Open Latest from the book page: a short "checking" note, then the reader or the fallback choice. */
    fun launch(context: android.content.Context, manga: Manga) {
        val toast = android.widget.Toast.makeText(context, "Checking the latest chapter…", android.widget.Toast.LENGTH_SHORT)
        toast.show()
        MainScope().launch {
            when (val o = runCatching { prepare(context, manga) }.getOrElse { Outcome.NoChapters }) {
                is Outcome.Open -> MugiWheelTarget.open(context, o.target, o.page)
                is Outcome.Unavailable -> {
                    val n = formatNumber(o.latest.chapterNumber)
                    val b = android.app.AlertDialog.Builder(context)
                        .setTitle("Ch. $n can't be opened right now")
                        .setMessage(
                            if (o.previous != null) "None of this book's sources returned it. You can read Ch. ${formatNumber(o.previous.chapterNumber)} instead."
                            else "None of this book's sources returned it. Try again later.",
                        )
                        .setNegativeButton("Cancel", null)
                    o.previous?.let { prev ->
                        b.setPositiveButton("Open Ch. ${formatNumber(prev.chapterNumber)}") { _, _ ->
                            fenrirOpenAt(context, manga.id, prev, if (!prev.read && prev.lastPageRead > 0) prev.lastPageRead.toInt() else 0)
                        }
                    }
                    runCatching { b.show() }
                }
                Outcome.NoChapters -> android.widget.Toast.makeText(context, "No chapters yet", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun formatNumber(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()
}
