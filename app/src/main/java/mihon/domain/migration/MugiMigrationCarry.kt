package mihon.domain.migration

import android.content.Context
import eu.kanade.presentation.manga.FenrirPageBookmarks
import eu.kanade.presentation.manga.FenrirSpot
import eu.kanade.tachiyomi.data.library.MugiAltSources
import eu.kanade.tachiyomi.mugi.MugiProfileData
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/**
 * MugiVerse: moves a migrated book's personal data that lives outside the library database (page
 * bookmarks and notes, the last-read spot, chapter-end choices, backup-source links and the chosen
 * backup source) to the new book, after the database part has been committed.
 *
 * Recoverable: the job is written to a journal (on disk) before anything is touched, every step is
 * a copy that can run twice without harm, and the journal entry is cleared only at the end. If the
 * app is closed half-way, [resumePending] finishes it at the next start. The original book keeps
 * its own copy of everything (nothing is deleted) except backup links, which belong to whichever
 * book is in the library: those move on Replace.
 */
object MugiMigrationCarry {

    private const val JOURNAL = "mugi_migration_journal"
    private const val KEY = "pending"

    data class Job(
        val oldId: Long,
        val newId: Long,
        val replace: Boolean,
        /** Old chapter id → new chapter id (reliable pairs only). */
        val chapters: Map<Long, Long>,
        /** New chapters where a position inside the chapter is the same place. */
        val positionSafe: Set<Long>,
        /** The new book's main source, the old book's main source and url (becomes a backup on Replace). */
        val newSource: Long,
        val oldSource: Long,
        val oldUrl: String,
        val oldTitle: String,
    ) {
        fun encode(): String = listOf(
            oldId, newId, if (replace) 1 else 0,
            chapters.entries.joinToString(",") { "${it.key}:${it.value}" },
            positionSafe.joinToString(","),
            newSource, oldSource,
            java.net.URLEncoder.encode(oldUrl, "UTF-8"),
            java.net.URLEncoder.encode(oldTitle, "UTF-8"),
        ).joinToString("|")

        companion object {
            fun decode(s: String): Job? = runCatching {
                val p = s.split('|')
                Job(
                    oldId = p[0].toLong(),
                    newId = p[1].toLong(),
                    replace = p[2] == "1",
                    chapters = p[3].split(',').filter { it.contains(':') }
                        .associate { it.substringBefore(':').toLong() to it.substringAfter(':').toLong() },
                    positionSafe = p[4].split(',').mapNotNull { it.toLongOrNull() }.toSet(),
                    newSource = p[5].toLong(),
                    oldSource = p[6].toLong(),
                    oldUrl = java.net.URLDecoder.decode(p[7], "UTF-8"),
                    oldTitle = java.net.URLDecoder.decode(p[8], "UTF-8"),
                )
            }.getOrNull()
        }
    }

    private fun journal(context: Context) = MugiProfileData.prefs(context, JOURNAL)

    /** Bookmark lines ("chapterId|page|at|note") moved to the new chapters; pages kept only where safe. */
    fun mapBookmarkLines(lines: Set<String>, chapters: Map<Long, Long>, positionSafe: Set<Long>): Set<String> =
        lines.mapNotNull { line ->
            val p = line.split('|', limit = 4)
            val newCh = p.getOrNull(0)?.toLongOrNull()?.let { chapters[it] } ?: return@mapNotNull null
            val page = if (newCh in positionSafe) p.getOrNull(1) ?: "0" else "0"
            listOf(newCh.toString(), page, p.getOrElse(2) { "0" }, p.getOrElse(3) { "" }).joinToString("|")
        }.toSet()

    /** Records the job, then carries it out. Throws if the journal can't be written (nothing moved yet). */
    fun run(context: Context, job: Job) {
        val j = journal(context)
        val pending = j.getStringSet(KEY, emptySet()).orEmpty()
        if (!j.edit().putStringSet(KEY, pending + job.encode()).commit()) error("could not record the migration journal")
        apply(context, job)
        finish(context, job)
    }

    /** Finishes any job left by an interrupted migration (called at start-up). */
    fun resumePending(context: Context) {
        val pending = journal(context).getStringSet(KEY, emptySet()).orEmpty()
        for (s in pending) {
            val job = Job.decode(s)
            if (job == null) {
                logcat(LogPriority.WARN) { "Unreadable migration journal entry kept for inspection" }
                continue
            }
            runCatching { apply(context, job); finish(context, job) }
                .onFailure { logcat(LogPriority.ERROR, it) { "Could not finish an interrupted migration; will retry" } }
        }
    }

    private fun finish(context: Context, job: Job) {
        val j = journal(context)
        val left = j.getStringSet(KEY, emptySet()).orEmpty() - job.encode()
        j.edit().putStringSet(KEY, left).commit()
    }

    private fun apply(context: Context, job: Job) {
        // page bookmarks and notes (copied; the original keeps its own)
        val bm = MugiProfileData.prefs(context, MugiProfileData.BOOKMARKS)
        val moved = mapBookmarkLines(bm.getStringSet("m_${job.oldId}", emptySet()).orEmpty(), job.chapters, job.positionSafe)
        if (moved.isNotEmpty()) {
            val existing = bm.getStringSet("m_${job.newId}", emptySet()).orEmpty()
            val keys = existing.map { it.split('|').take(2) }.toSet()
            val merged = existing + moved.filter { it.split('|').take(2) !in keys }
            if (!bm.edit().putStringSet("m_${job.newId}", merged).commit()) error("could not write bookmarks")
            FenrirPageBookmarks.version.value++
        }

        // the chapter you were last in
        FenrirSpot.last(job.oldId)?.let { (ch, _) ->
            val to = job.chapters[ch]
            if (to != null && FenrirSpot.last(job.newId) == null) FenrirSpot.saveLast(job.newId, to)
        }

        // "not now" at the end of a chapter
        val ce = MugiProfileData.prefs(context, MugiProfileData.CHAPTER_END)
        val notNow = ce.getStringSet("not_now", emptySet()).orEmpty()
        if (job.oldId.toString() in notNow && job.newId.toString() !in notNow) {
            ce.edit().putStringSet("not_now", notNow + job.newId.toString()).commit()
        }

        // backup sources: the new book gets the old book's backups (and, on Replace, the old main source)
        val oldBackups = MugiAltSources.backups(job.oldId)
        oldBackups.filter { it.sourceId != job.newSource }.forEach { MugiAltSources.add(job.newId, it.sourceId, it.url, it.title) }
        if (job.replace) {
            if (job.oldSource != job.newSource) MugiAltSources.add(job.newId, job.oldSource, job.oldUrl, job.oldTitle)
            oldBackups.forEach { MugiAltSources.remove(job.oldId, it.sourceId) }
        }
        // the source you chose to read from, if the new book can still use it
        MugiAltSources.readFrom(job.oldId)?.let { src ->
            val usable = src == job.newSource || MugiAltSources.backups(job.newId).any { it.sourceId == src }
            if (usable && MugiAltSources.readFrom(job.newId) == null) {
                MugiAltSources.setReadFrom(job.newId, src.takeIf { it != job.newSource })
            }
        }
    }
}
