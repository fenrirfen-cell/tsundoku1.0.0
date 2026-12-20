package eu.kanade.tachiyomi.util.chapter

import tachiyomi.domain.chapter.model.Chapter
import uy.kohesive.injekt.api.get

/**
 * One source listing the same chapter two or three times (different groups / sites). MugiVerse shows one row per
 * chapter number and keeps the others as "versions" (owner Dec 20).
 *
 * Which version is shown, in order:
 *  1. the group the reader picked for this book ([pinnedScanlator]);
 *  2. the group they've read the most in this book (keeps translation and style the same);
 *  3. the group with the most chapters in this book;
 *  4. the newest upload.
 * A version already read wins over an unread one of the same chapter, so a chapter you read never comes back as unread.
 */
object MugiChapterVersions {
    data class Group(val shown: Chapter, val others: List<Chapter>)

    fun collapse(chapters: List<Chapter>, pinnedScanlator: String? = null): List<Group> {
        if (chapters.size < 2) return chapters.map { Group(it, emptyList()) }
        val byNumber = chapters.filter { it.chapterNumber >= 0 }.groupBy { it.chapterNumber }
        if (byNumber.values.none { it.size > 1 }) return chapters.map { Group(it, emptyList()) }
        fun group(c: Chapter) = c.scanlator?.trim()?.lowercase().orEmpty()
        val readByGroup = chapters.filter { it.read }.groupingBy { group(it) }.eachCount()
        val sizeByGroup = chapters.groupingBy { group(it) }.eachCount()
        val pinned = pinnedScanlator?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        fun pick(versions: List<Chapter>): Chapter = versions.sortedWith(
            compareByDescending<Chapter> { pinned != null && group(it) == pinned }
                .thenByDescending { readByGroup[group(it)] ?: 0 }
                .thenByDescending { sizeByGroup[group(it)] ?: 0 }
                .thenByDescending { it.dateUpload }
                .thenBy { it.id },
        ).first()
        val done = HashSet<Double>()
        val out = ArrayList<Group>(chapters.size)
        for (c in chapters) {
            if (c.chapterNumber < 0) { out += Group(c, emptyList()); continue }
            if (!done.add(c.chapterNumber)) continue
            val versions = byNumber[c.chapterNumber].orEmpty()
            if (versions.size < 2) { out += Group(c, emptyList()); continue }
            val chosen = pick(versions)
            val anyRead = versions.any { it.read }
            val shown = if (anyRead && !chosen.read) chosen.copy(read = true) else chosen
            out += Group(shown, versions.filter { it.id != chosen.id })
        }
        return out
    }

    /** The versions of the same chapter number (including [chapter] itself). */
    fun siblings(all: List<Chapter>, chapter: Chapter): List<Chapter> =
        if (chapter.chapterNumber < 0) listOf(chapter) else all.filter { it.chapterNumber == chapter.chapterNumber }

    private fun prefs() = runCatching {
        uy.kohesive.injekt.Injekt.get<android.app.Application>().getSharedPreferences(
            eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_chapter_versions"), android.content.Context.MODE_PRIVATE,
        )
    }.getOrNull()

    /** The group the reader picked for this book (sticks for the following chapters). */
    fun pinned(mangaId: Long): String? = prefs()?.getString("pin_$mangaId", null)
    fun pin(mangaId: Long, scanlator: String?) {
        prefs()?.edit()?.apply { if (scanlator.isNullOrBlank()) remove("pin_$mangaId") else putString("pin_$mangaId", scanlator) }?.apply()
    }

    /** True when [mine] has clearly fewer pages than the fullest other version (a half / partial upload). */
    fun looksIncomplete(mine: Int, others: List<Int>): Boolean {
        val best = others.maxOrNull() ?: return false
        return mine > 0 && best - mine >= 5 && mine < best * 0.6
    }
}
