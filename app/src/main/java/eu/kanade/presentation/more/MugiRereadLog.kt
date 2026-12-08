package eu.kanade.presentation.more

import android.content.Context

/**
 * Genuine rereads, recorded from now on, on this phone, per profile. Nothing is back-filled: older history only keeps
 * the last read date per chapter, so earlier rereads can't be known and are never guessed.
 *
 * A reread counts only when, in one reading session, a chapter that was ALREADY marked read when you opened it is read
 * through again:
 * - pictures: you reached its last page and actually looked at 80 % or more of its pages in this session. A page
 *   counts as looked at when it stayed on screen for 250 ms or more — that keeps fast readers and long webtoon
 *   chapters (many short strips) in, and drops scrubbing with the slider, jumping to the end and session restores
 *   (a restored session starts a fresh count). The whole read must take at least 10 s.
 * - novels (and text-to-speech): progress went from 15 % or less to 95 % or more in this session, passed through at
 *   least 3 of the 10 %-steps between 20 % and 90 % (a fling to the bottom doesn't), and took at least 30 s.
 * - At most one reread per chapter in 12 hours (reopening, back-and-forth and session restores don't add more).
 * - Never in incognito, never for Secret Library books.
 */
object MugiRereadLog {

    /** Pure session tracker (unit-tested); one per reader session. */
    class Session(private val now: () -> Long = System::currentTimeMillis) {
        private class Ch(val wasRead: Boolean, val started: Long) {
            val pages = HashSet<Int>()
            var current = -1
            var shownAt = 0L
            var minPercent = 101
            var maxPercent = -1
            val steps = HashSet<Int>()
            var counted = false
        }
        private val chapters = HashMap<Long, Ch>()

        /** The first sighting of a chapter fixes whether it was already read when this session opened it. */
        private fun ch(chapterId: Long, alreadyRead: Boolean) = chapters.getOrPut(chapterId) { Ch(alreadyRead, now()) }

        /** A picture page was shown. Returns true once, when this becomes a genuine reread. */
        fun onPage(chapterId: Long, alreadyRead: Boolean, pageIndex: Int, pageCount: Int): Boolean {
            val c = ch(chapterId, alreadyRead)
            if (!c.wasRead || c.counted || pageCount <= 1) return false
            val t = now()
            // the page shown before this one counts if it stayed on screen long enough to be looked at
            if (c.current >= 0 && c.current != pageIndex && t - c.shownAt >= 250) c.pages += c.current
            c.current = pageIndex
            c.shownAt = t
            val atEnd = pageIndex == pageCount - 1
            val looked = c.pages.size + (if (atEnd) 1 else 0) // the last page is being looked at now
            if (atEnd && looked >= maxOf(2, (pageCount * 0.8).toInt()) && t - c.started >= 10_000L) { c.counted = true; return true }
            return false
        }

        /** Novel progress (0–100). Returns true once, when this becomes a genuine reread. */
        fun onNovelProgress(chapterId: Long, alreadyRead: Boolean, percent: Int): Boolean {
            val c = ch(chapterId, alreadyRead)
            if (!c.wasRead || c.counted) return false
            c.minPercent = minOf(c.minPercent, percent)
            c.maxPercent = maxOf(c.maxPercent, percent)
            if (percent in 20..89) c.steps += percent / 10
            if (c.minPercent <= 15 && c.maxPercent >= 95 && c.steps.size >= 3 && now() - c.started >= 30_000L) { c.counted = true; return true }
            return false
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(
        "mugi_reread_" + runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }.getOrDefault(eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID),
        Context.MODE_PRIVATE,
    )

    /** Records one reread (at most one per chapter per 12 h). */
    fun record(context: Context, mangaId: Long, chapterId: Long, at: Long = System.currentTimeMillis()) {
        if (runCatching { eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId) }.getOrDefault(true)) return
        val p = prefs(context)
        val key = "$mangaId:$chapterId"
        val times = p.getString(key, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        if (times.any { at - it < 12 * 3_600_000L }) return
        p.edit().putString(key, (times + at).takeLast(50).joinToString(",")).apply()
    }

    data class BookRereads(val chapters: Int, val times: Int, val last: Long)

    /** Rereads per book (regular Library only: Secret Library books are left out here, whatever is stored). */
    fun perBook(context: Context): Map<Long, BookRereads> {
        val out = HashMap<Long, MutableList<Pair<Long, List<Long>>>>()
        prefs(context).all.forEach { (k, v) ->
            val parts = k.split(':')
            val manga = parts.getOrNull(0)?.toLongOrNull() ?: return@forEach
            val chapter = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
            val times = (v as? String).orEmpty().split(',').mapNotNull { it.toLongOrNull() }
            if (times.isNotEmpty()) out.getOrPut(manga) { ArrayList() } += chapter to times
        }
        return out.filterKeys { !runCatching { eu.kanade.tachiyomi.vault.Vault.isPrivate(it) }.getOrDefault(true) }
            .mapValues { (_, l) -> BookRereads(l.size, l.sumOf { it.second.size }, l.maxOf { it.second.max() }) }
    }
}
