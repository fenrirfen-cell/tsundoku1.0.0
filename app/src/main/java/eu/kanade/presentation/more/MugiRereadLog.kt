package eu.kanade.presentation.more

import android.content.Context

/**
 * Genuine rereads, recorded from now on, on this phone, per profile. Nothing is back-filled: older history only keeps
 * the last read date per chapter, so earlier rereads can't be known and are never guessed.
 *
 * A reread counts only when, in one reading session, a chapter that was ALREADY marked read when you opened it is read
 * through again:
 * - pictures: you reached its last page AND saw at least 80 % of its pages in this session AND spent at least one
 *   second per page (20 s minimum); a restored session starts a new count, so reopening at the end isn't a reread;
 * - novels: progress went from 15 % or less to 95 % or more in this session and took at least 60 s.
 * - At most one reread per chapter in 12 hours (reopening, back-and-forth and session restores don't add more).
 * - Never in incognito, never for Secret Library books.
 */
object MugiRereadLog {

    /** Pure session tracker (unit-tested); one per reader session. */
    class Session(private val now: () -> Long = System::currentTimeMillis) {
        private class Ch(val wasRead: Boolean, val started: Long) {
            val pages = HashSet<Int>()
            var minPercent = 101
            var maxPercent = -1
            var counted = false
        }
        private val chapters = HashMap<Long, Ch>()

        /** The first sighting of a chapter fixes whether it was already read when this session opened it. */
        private fun ch(chapterId: Long, alreadyRead: Boolean) = chapters.getOrPut(chapterId) { Ch(alreadyRead, now()) }

        /** A picture page was shown. Returns true once, when this becomes a genuine reread. */
        fun onPage(chapterId: Long, alreadyRead: Boolean, pageIndex: Int, pageCount: Int): Boolean {
            val c = ch(chapterId, alreadyRead)
            if (!c.wasRead || c.counted || pageCount <= 0) return false
            c.pages += pageIndex
            val atEnd = pageIndex == pageCount - 1
            val seenEnough = c.pages.size >= maxOf(2, (pageCount * 0.8).toInt())
            val tookTime = now() - c.started >= maxOf(20_000L, pageCount * 1_000L)
            if (atEnd && seenEnough && tookTime) { c.counted = true; return true }
            return false
        }

        /** Novel progress (0–100). Returns true once, when this becomes a genuine reread. */
        fun onNovelProgress(chapterId: Long, alreadyRead: Boolean, percent: Int): Boolean {
            val c = ch(chapterId, alreadyRead)
            if (!c.wasRead || c.counted) return false
            c.minPercent = minOf(c.minPercent, percent)
            c.maxPercent = maxOf(c.maxPercent, percent)
            if (c.minPercent <= 15 && c.maxPercent >= 95 && now() - c.started >= 60_000L) { c.counted = true; return true }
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
