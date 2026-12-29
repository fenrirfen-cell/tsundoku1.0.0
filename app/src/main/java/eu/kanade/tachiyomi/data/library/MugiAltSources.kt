package eu.kanade.tachiyomi.data.library

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import mihon.domain.manga.model.toDomainManga
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.domain.chapter.service.ChapterRecognition
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: one book, more than one source. A book keeps its main source and can have backup
 * sources (the same title in another of *your installed* sources). Normally only the main source
 * is used, so loading is exactly as fast as before. A backup is only asked when:
 *  - the main source fails to load the chapter list (its chapters fill in, your old ones stay), or
 *  - a chapter won't open from the main source (the same chapter number is read from the backup), or
 *  - a background library update finds the main source behind (at most twice a day per book).
 * Chapters that come from a backup carry the backup in their link ("mugi-alt:<source>:<link>"),
 * so reading, progress and history all stay on the one book.
 */
object MugiAltSources {

    private const val PREFIX = "mugi-alt:"

    data class Alt(val mangaId: Long, val sourceId: Long, val url: String, val title: String)

    // ---- storage (its own small database; nothing in the main tables changes) -------------------

    private class Db(ctx: android.content.Context) : SQLiteOpenHelper(ctx, eu.kanade.tachiyomi.mugi.MugiProfileData.altDbName(ctx), null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE alt (manga_id INTEGER, source_id INTEGER, url TEXT, title TEXT, added_at INTEGER, checked_at INTEGER, PRIMARY KEY(manga_id, source_id))")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val db by lazy { Db(Injekt.get<android.app.Application>()) }
    private val cache = java.util.concurrent.ConcurrentHashMap<Long, List<Alt>>()

    fun backups(mangaId: Long): List<Alt> = cache.getOrPut(mangaId) {
        runCatching {
            db.readableDatabase.rawQuery("SELECT manga_id, source_id, url, title FROM alt WHERE manga_id = ? ORDER BY added_at", arrayOf(mangaId.toString())).use { c ->
                buildList { while (c.moveToNext()) add(Alt(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3).orEmpty())) }
            }
        }.getOrDefault(emptyList())
    }

    fun add(mangaId: Long, sourceId: Long, url: String, title: String) {
        runCatching {
            db.writableDatabase.insertWithOnConflict(
                "alt", null,
                ContentValues().apply {
                    put("manga_id", mangaId); put("source_id", sourceId); put("url", url); put("title", title)
                    put("added_at", System.currentTimeMillis()); put("checked_at", 0L)
                },
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
        cache.remove(mangaId)
        saveToBackup(mangaId)
    }

    fun remove(mangaId: Long, sourceId: Long) {
        runCatching { db.writableDatabase.delete("alt", "manga_id = ? AND source_id = ?", arrayOf(mangaId.toString(), sourceId.toString())) }
        cache.remove(mangaId)
        if (readFrom(mangaId) == sourceId) setReadFrom(mangaId, null)
        saveToBackup(mangaId)
    }

    // ---- in the app's backup (by source + link, since ids change after a restore) --------------

    private fun backupPrefs() = runCatching {
        // the active profile's settings (the owner's are the original file)
        eu.kanade.tachiyomi.mugi.MugiProfileData.defaultPrefs(Injekt.get<android.app.Application>())
    }.getOrNull()

    private val bg = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    private fun saveToBackup(mangaId: Long) { bg.launch { runCatching { saveToBackupNow(mangaId) } } }

    private suspend fun saveToBackupNow(mangaId: Long) {
        val p = backupPrefs() ?: return
        val m = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId) ?: return
        val key = "${m.source}|${m.url}"
        val lines = p.getString("mugi_alt_sources", null).orEmpty().split('\n').filter { it.isNotBlank() && !it.startsWith("$key\t") }.toMutableList()
        backups(mangaId).forEach { b -> lines += listOf(key, b.sourceId.toString(), b.url, b.title.replace('\t', ' ').replace('\n', ' ')).joinToString("\t") }
        p.edit().putString("mugi_alt_sources", lines.joinToString("\n")).apply()
    }

    /** After a restore: the backups you had come back for the books in your library. */
    fun restoreFromBackup(books: List<Manga>) {
        val raw = backupPrefs()?.getString("mugi_alt_sources", null).orEmpty()
        if (raw.isBlank()) return
        val byKey = raw.split('\n').mapNotNull { l -> l.split('\t').takeIf { it.size >= 4 } }.groupBy { it[0] }
        books.forEach { m ->
            if (backups(m.id).isNotEmpty()) return@forEach
            byKey["${m.source}|${m.url}"]?.forEach { e ->
                val sid = e[1].toLongOrNull() ?: return@forEach
                runCatching {
                    db.writableDatabase.insertWithOnConflict(
                        "alt", null,
                        ContentValues().apply {
                            put("manga_id", m.id); put("source_id", sid); put("url", e[2]); put("title", e[3])
                            put("added_at", System.currentTimeMillis()); put("checked_at", 0L)
                        },
                        SQLiteDatabase.CONFLICT_IGNORE,
                    )
                }
            }
            cache.remove(m.id)
        }
    }

    // ---- a source that's down or slow is skipped for a while ------------------------------------

    private val downUntil = java.util.concurrent.ConcurrentHashMap<Long, Long>()
    private val lastOk = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /** True for 10 minutes after a source failed or was too slow: books with a backup skip it. */
    fun isDown(sourceId: Long) = (downUntil[sourceId] ?: 0L) > System.currentTimeMillis()
    fun markDown(sourceId: Long) { downUntil[sourceId] = System.currentTimeMillis() + 10 * 60_000L }
    fun markOk(sourceId: Long) { downUntil.remove(sourceId); lastOk[sourceId] = System.currentTimeMillis() }

    /** For the Sources card: "Not loading", "Working" or null when not known yet this session. */
    fun status(sourceId: Long): String? = when {
        isDown(sourceId) -> "Not loading"
        lastOk.containsKey(sourceId) -> "Working"
        else -> null
    }

    /** How long to wait for the main source before using a backup (only books with a backup). */
    const val SLOW_MS = 12_000L

    private fun checkedAt(mangaId: Long): Long = runCatching {
        db.readableDatabase.rawQuery("SELECT MAX(checked_at) FROM alt WHERE manga_id = ?", arrayOf(mangaId.toString())).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }.getOrDefault(0L)

    private fun markChecked(mangaId: Long) {
        runCatching { db.writableDatabase.execSQL("UPDATE alt SET checked_at = ? WHERE manga_id = ?", arrayOf<Any>(System.currentTimeMillis(), mangaId)) }
    }

    // ---- chapter links from a backup ---------------------------------------------------------

    fun isAlt(url: String?) = url?.startsWith(PREFIX) == true
    private fun wrap(sourceId: Long, url: String) = "$PREFIX$sourceId:$url"

    /** The backup source and its real link for a backup chapter link; null for a normal chapter. */
    fun parse(url: String?): Pair<Long, String>? {
        if (!isAlt(url)) return null
        val rest = url!!.removePrefix(PREFIX)
        val id = rest.substringBefore(':').toLongOrNull() ?: return null
        return id to rest.substringAfter(':')
    }

    /** A copy of [chapter] with the real link, for asking the backup source. */
    fun real(chapter: SChapter): SChapter {
        val p = parse(chapter.url) ?: return chapter
        return SChapter.create().also { it.copyFrom(chapter); it.url = p.second }
    }

    /** The source to read a backup chapter from (null for a normal chapter). */
    fun sourceFor(url: String?): Source? = parse(url)?.first?.let { runCatching { Injekt.get<SourceManager>().get(it) }.getOrNull() }

    /** The name of the backup a chapter was read from ("Novel Archive"), for the little note. */
    fun sourceNameFor(url: String?): String? = sourceFor(url)?.name

    // ---- fetching from a backup --------------------------------------------------------------

    private suspend fun backupChapters(manga: Manga, alt: Alt): List<SChapter>? {
        val src = runCatching { Injekt.get<SourceManager>().get(alt.sourceId) }.getOrNull() ?: return null
        return try {
            withTimeoutOrNull(30_000) {
                val sm = SManga.create().also { it.url = alt.url; it.title = alt.title.ifBlank { manga.title } }
                src.getMangaUpdate(sm, emptyList(), fetchDetails = false, fetchChapters = true).chapters
                    .map { c -> SChapter.create().also { it.copyFrom(c); it.url = wrap(alt.sourceId, c.url) } }
            }.also { if (it != null) markOk(alt.sourceId) else markDown(alt.sourceId) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            markDown(alt.sourceId)
            null
        }
    }

    private fun number(manga: Manga, c: SChapter): Double =
        ChapterRecognition.parseChapterNumber(manga.title, c.name, c.chapter_number.toDouble())

    /** The first backup that answers, with its chapters. */
    private suspend fun firstWorking(manga: Manga): List<SChapter>? {
        for (alt in backups(manga.id)) {
            if (isBroken(manga.id, alt.sourceId)) continue
            backupChapters(manga, alt)?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return null
    }

    /**
     * Every backup's chapters (owner, Dec 16: a backup that gets Ch 41 first must be noticed even when another backup
     * answers first). Each number comes from the first backup in your order that has it. Null when none answered.
     */
    private suspend fun allWorking(manga: Manga): List<SChapter>? {
        val lists = backups(manga.id).mapNotNull { alt -> backupChapters(manga, alt)?.takeIf { it.isNotEmpty() } }
        if (lists.isEmpty()) return null
        val seen = HashSet<Double>()
        return lists.flatMap { list -> list.filter { c -> number(manga, c).let { n -> n < 0 || seen.add(n) } } }
    }

    /** How long a book's backup chapter lists count as fresh (background checks; Open Latest refreshes older ones). */
    const val BACKUP_FRESH_MS = 3 * 3600_000L
    const val LATEST_FRESH_MS = 20 * 60_000L

    /** True when the backups were last asked longer ago than [maxAgeMs]. */
    fun backupsStale(mangaId: Long, maxAgeMs: Long): Boolean =
        backups(mangaId).isNotEmpty() && System.currentTimeMillis() - checkedAt(mangaId) > maxAgeMs

    /** The next chapter-list refresh of this book asks its backups again (Open Latest). */
    fun forceCheck(mangaId: Long) {
        runCatching { db.writableDatabase.execSQL("UPDATE alt SET checked_at = 0 WHERE manga_id = ?", arrayOf<Any>(mangaId)) }
    }

    /** Backup chapters you are partway through (urls): they stay on the backup until finished, so your page is kept. */
    private suspend fun inProgressAlt(mangaId: Long): Set<String> = runCatching {
        Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(mangaId)
            .filter { isAlt(it.url) && !it.read && it.lastPageRead > 0 }.map { it.url }.toSet()
    }.getOrDefault(emptySet())

    /** Pure (unit-tested): which chapter numbers stay on the backup while the main source also has them. */
    fun keepOnBackup(existingAlt: List<Pair<String, Double>>, inProgress: Set<String>, mainNums: Set<Double>): Set<String> =
        existingAlt.filter { (url, n) -> n !in mainNums || url in inProgress }.map { it.first }.toSet()

    /**
     * The chapter list to save for a book with backups. [main] is the main source's list (null when
     * it failed), [existing] what's saved now. Your chapters from the main source always stay;
     * backup chapters only add numbers the main source doesn't have. With no backups (or nothing to
     * add) the main list is returned unchanged.
     */
    suspend fun chapterList(manga: Manga, main: List<SChapter>?, existing: List<SChapter>, background: Boolean): List<SChapter>? {
        val alts = backups(manga.id)
        if (alts.isEmpty()) return main
        val fullMain = main ?: existing.filterNot { isAlt(it.url) }
        val fullMainNums = fullMain.map { number(manga, it) }.filter { it >= 0 }.toHashSet()
        // backup chapters you already have stay, unless the main source now has that number — except one you are partway
        // through: it stays on the backup (your page and history with it) until you finish it, and the main source's copy
        // of that number waits (page layouts can differ, so a saved page is never moved to another source's pages)
        val inProgress = inProgressAlt(manga.id)
        val keepUrls = keepOnBackup(existing.filter { isAlt(it.url) }.map { it.url to number(manga, it) }, inProgress, fullMainNums)
        val keep = existing.filter { it.url in keepUrls }
        val heldNums = keep.filter { it.url in inProgress }.map { number(manga, it) }.toHashSet()
        val mainList = if (heldNums.isEmpty()) fullMain else fullMain.filterNot { number(manga, it) in heldNums }
        val mainNums = mainList.map { number(manga, it) }.filter { it >= 0 }.toHashSet()
        // ask the backups when the main source failed, when you refresh the book yourself (owner Dec 20), or in the
        // background every few hours (all backups, owner Dec 16)
        val ask = main == null || !background || System.currentTimeMillis() - checkedAt(manga.id) > BACKUP_FRESH_MS
        val fresh = if (ask) allWorking(manga).also { markChecked(manga.id) } else null
        if (main == null && fresh == null && keep.isEmpty()) return null // nothing works: report the main error
        val have = (mainNums + keep.map { number(manga, it) }).toHashSet()
        // whole chapters (owner Dec 20): if the main source has any part of chapter 12 (12, 12.1, 12.5…), no backup
        // piece of 12 is added — no reading the same chapter twice in pieces
        val haveWhole = have.map { kotlin.math.floor(it) }.toHashSet()
        val add = fresh.orEmpty().filter { number(manga, it).let { n -> n >= 0 && n !in have && kotlin.math.floor(n) !in haveWhole } }
            .distinctBy { number(manga, it) }
        if (keep.isEmpty() && add.isEmpty()) return if (mainList.size == fullMain.size) fullMain else mainList
        // newest first, like a source's own list
        return (mainList + keep + add).sortedByDescending { number(manga, it) }
    }

    // ---- a chapter that won't open from the main source -------------------------------------

    private val sessionLists = java.util.concurrent.ConcurrentHashMap<Long, List<SChapter>>()

    /**
     * The same chapter (by number) in a backup, as a backup link; null when no backup has it.
     * With [sourceId], only that backup is asked (the book's "Read from" pick).
     */
    suspend fun sameChapterInBackup(manga: Manga, chapter: SChapter, sourceId: Long? = null): SChapter? {
        if (backups(manga.id).isEmpty() || isAlt(chapter.url)) return null
        val n = number(manga, chapter)
        if (n < 0) return null
        val list = if (sourceId != null) {
            val alt = backups(manga.id).firstOrNull { it.sourceId == sourceId } ?: return null
            pickedLists["${manga.id}:$sourceId"] ?: backupChapters(manga, alt)?.takeIf { it.isNotEmpty() }
                ?.also { pickedLists["${manga.id}:$sourceId"] = it } ?: return null
        } else {
            sessionLists[manga.id] ?: firstWorking(manga)?.also { sessionLists[manga.id] = it } ?: return null
        }
        // owner Dec 20: several versions of the number → the same scanlation group as the chapter you're on, so the
        // translation doesn't change style between chapters
        val same = list.filter { number(manga, it) == n }
        val group = chapter.scanlator?.trim()?.lowercase().orEmpty()
        return same.firstOrNull { group.isNotEmpty() && it.scanlator?.trim()?.lowercase() == group } ?: same.firstOrNull()
    }
    private val pickedLists = java.util.concurrent.ConcurrentHashMap<String, List<SChapter>>()

    // ---- "Read from": which source a book's chapters open from ---------------------------------

    private fun readFromPrefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_read_from"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** The source picked for this book (main or a backup); null = Auto (main, backup only on failure). */
    fun readFrom(mangaId: Long): Long? =
        readFromPrefs()?.getLong(mangaId.toString(), Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE }

    fun setReadFrom(mangaId: Long, sourceId: Long?) {
        readFromPrefs()?.edit()?.apply { if (sourceId == null) remove(mangaId.toString()) else putLong(mangaId.toString(), sourceId) }?.apply()
        pickedLists.keys.removeAll { it.startsWith("$mangaId:") }
    }

    private fun servedPrefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_served_from"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** The source the reader last actually loaded this book's chapter from (main or a backup), or null if unknown. */
    fun servedFrom(mangaId: Long): Long? =
        servedPrefs()?.getLong(mangaId.toString(), Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE }

    fun noteServed(mangaId: Long, sourceId: Long) {
        val p = servedPrefs() ?: return
        if (p.getLong(mangaId.toString(), Long.MIN_VALUE) != sourceId) p.edit().putLong(mangaId.toString(), sourceId).apply()
    }

    /**
     * Pure (unit-tested): what the Reading source card says about the source in use. Auto shows the preferred source,
     * plus the backup when one was actually used last; a hand-picked source is named as such.
     */
    data class SourceLabel(val primary: String, val active: String?)
    fun sourceLabel(picked: Long?, mainId: Long, served: Long?, nameOf: (Long) -> String?): SourceLabel {
        val main = nameOf(mainId) ?: "Main source"
        return when {
            picked != null && picked != mainId -> SourceLabel("Reading from · ${nameOf(picked) ?: "Backup"}", null)
            picked == mainId -> SourceLabel("Reading from · $main only", null)
            served != null && served != mainId -> SourceLabel("Preferred · $main", "Last read from · ${nameOf(served) ?: "a backup"} (backup)")
            else -> SourceLabel("Preferred · $main", null)
        }
    }

    /** Your picked source doesn't have [chapterName]: it opens from another of the book's sources. */
    fun noteFallback(context: android.content.Context, pickedName: String, chapterName: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { android.widget.Toast.makeText(context, "$pickedName doesn't have $chapterName, reading it from another source", android.widget.Toast.LENGTH_SHORT).show() }
        }
    }

    /** The picked backup doesn't have this chapter: it opens from the main source instead. */
    fun noteMissing(context: android.content.Context, chapterName: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { android.widget.Toast.makeText(context, "Backup doesn't have $chapterName, opening it from the main source", android.widget.Toast.LENGTH_SHORT).show() }
        }
    }

    /** Which backup a chapter was last read from (for the "Read from Novel Archive" note). */
    private val noted = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    /** Shows "Read from Novel Archive" once per backup source each time the app runs. */
    fun noteReadFrom(context: android.content.Context, sourceName: String) {
        if (!noted.add(sourceName)) return
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { android.widget.Toast.makeText(context, "Read from $sourceName (backup source)", android.widget.Toast.LENGTH_SHORT).show() }
        }
    }

    // ---- the same book saved twice (from two sources) ------------------------------------------

    data class Pair2(val keep: Manga, val other: Manga, val keepRead: Double, val otherRead: Double)

    /** Books in your library saved twice under the same title (same kind), the furthest-read one to keep. */
    suspend fun duplicates(): List<Pair2> {
        val prefs = runCatching { Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_metadata"), android.content.Context.MODE_PRIVATE) }.getOrNull()
        val notSame = prefs?.getStringSet("not_same", emptySet()).orEmpty()
        val books = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().distinctBy { it.manga.id }
            .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
        val getCh = Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>()
        suspend fun furthest(m: Manga) = getCh.await(m.id).filter { it.read }.maxOfOrNull { it.chapterNumber } ?: -1.0
        return books.groupBy { MugiMetadata.titleKey(it.manga.title) + "|" + it.manga.isNovel }
            .values.filter { it.size >= 2 && MugiMetadata.titleKey(it[0].manga.title).isNotBlank() }
            .mapNotNull { group ->
                val ranked = group.map { it.manga to furthest(it.manga) }.sortedByDescending { it.second }
                val (keep, kr) = ranked[0]
                val (other, oRead) = ranked[1]
                if ("${minOf(keep.id, other.id)}-${maxOf(keep.id, other.id)}" in notSame) null else Pair2(keep, other, kr, oRead)
            }
    }

    /** "Not the same": never ask about this pair again. */
    fun notTheSame(p: Pair2) {
        val prefs = runCatching { Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_metadata"), android.content.Context.MODE_PRIVATE) }.getOrNull() ?: return
        val set = prefs.getStringSet("not_same", emptySet()).orEmpty().toMutableSet()
        set += "${minOf(p.keep.id, p.other.id)}-${maxOf(p.keep.id, p.other.id)}"
        prefs.edit().putStringSet("not_same", set).apply()
    }

    /**
     * "Merge": one book with both sources. The copy you read furthest stays; the other's source
     * becomes its backup, its read chapters count on the kept copy, its folders are added, and the
     * second copy leaves your library (nothing is deleted from your phone).
     */
    /** What one chapter of the kept copy receives from the duplicate (null = unchanged). */
    data class MergeUpdate(val id: Long, val read: Boolean? = null, val bookmark: Boolean? = null, val lastPageRead: Long? = null)

    /**
     * Pure (tested): the kept copy gets the duplicate's reading state only through chapters the migration alignment
     * lines up (exact numbers, splits, merges, renumbering, matching titles) — never "everything up to the highest
     * read number". Nothing is ever unmarked; a position inside a chapter is copied only where the alignment says it
     * means the same place, and only when it is further than the kept copy's own.
     */
    fun mergePlan(keep: List<mihon.domain.migration.MigrationAlignment.Ch>, other: List<mihon.domain.migration.MigrationAlignment.Ch>, novel: Boolean): List<MergeUpdate> {
        val r = mihon.domain.migration.MigrationAlignment.align(other, keep, novel)
        val byId = keep.associateBy { it.id }
        return r.transfers.mapNotNull { t ->
            val k = byId[t.newId] ?: return@mapNotNull null
            val read = if (t.read && !k.read) true else null
            val bookmark = if (t.bookmark && !k.bookmark) true else null
            val pos = t.progress?.takeIf { !k.read && read == null && t.newId in r.positionSafe && it > k.lastPageRead }
            if (read == null && bookmark == null && pos == null) null else MergeUpdate(t.newId, read, bookmark, pos)
        }
    }

    suspend fun merge(p: Pair2) {
        add(p.keep.id, p.other.source, p.other.url, p.other.title)
        val getCh = Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>()
        fun ch(c: tachiyomi.domain.chapter.model.Chapter) = mihon.domain.migration.MigrationAlignment.Ch(
            id = c.id, number = c.chapterNumber, name = c.name, read = c.read, bookmark = c.bookmark, lastPageRead = c.lastPageRead,
        )
        val plan = mergePlan(getCh.await(p.keep.id).map(::ch), getCh.await(p.other.id).map(::ch), p.keep.isNovel)
        if (plan.isNotEmpty()) {
            Injekt.get<tachiyomi.domain.chapter.interactor.UpdateChapter>().awaitAll(
                plan.map { u -> tachiyomi.domain.chapter.model.ChapterUpdate(id = u.id, read = u.read, bookmark = u.bookmark, lastPageRead = u.lastPageRead) },
            )
        }
        val getCats = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>()
        val both = (getCats.await(p.keep.id) + getCats.await(p.other.id)).map { it.id }.filter { it != 0L }.distinct()
        if (both.isNotEmpty()) Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(p.keep.id, both)
        Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>().awaitUpdateFavorite(p.other.id, false)
    }

    // ---- Continue Reading source picker: check before switching -----------------------------------

    /** Result of checking another source before switching: how your chapter maps, and its size. */
    data class SwitchCheck(val match: MugiReadingChoice.ChapterMatch, val chapters: Int)

    /**
     * Fetches [alt]'s chapter list (only when you ask) and checks that the chapter you're on exists
     * there by NUMBER. Nothing is changed; a failure leaves the book on its source.
     */
    suspend fun checkSwitch(current: Manga, alt: Alt, chapterNumber: Double): SwitchCheck {
        val list = backupChapters(current, alt)
        val numbers = list?.map { number(current, it) }
        return SwitchCheck(MugiReadingChoice.match(numbers, chapterNumber), list?.size ?: 0)
    }

    // ---- "Make main": a backup becomes the main source ------------------------------------------

    /**
     * Swaps a backup in as the main source, using the app's own migration (read chapters, folders and
     * tracking move over; the old copy leaves your library). The old main source becomes a backup.
     * Returns the book's new id, or null if it didn't work.
     */
    /** The backup as a book record (outside the library), ready for the migration preview. */
    suspend fun prepareMain(current: Manga, alt: Alt): Manga? {
        val src = Injekt.get<SourceManager>().get(alt.sourceId) as? eu.kanade.tachiyomi.source.CatalogueSource ?: return null
        val sm = SManga.create().also { it.url = alt.url; it.title = alt.title.ifBlank { current.title } }
        return Injekt.get<tachiyomi.domain.manga.interactor.NetworkToLocalManga>()(sm.toDomainManga(src.id, current.isNovel))
    }

    /** After the migration preview confirmed a switch: keeps the book's kind on the new record. */
    fun afterMadeMain(current: Manga, target: Manga) {
        MugiMetadata.cached(current.id)?.kind?.let { k -> if (MugiMetadata.cached(target.id) == null) MugiMetadata.setManualQuiet(target, k) }
    }

    suspend fun makeMain(current: Manga, alt: Alt): Long? {
        val target = prepareMain(current, alt) ?: return null
        // the safe migration keeps a private book private (or refuses), moves reading history,
        // progress, bookmarks and backup sources (the old main source becomes a backup), all or
        // nothing for the library database; it throws MigrationException if nothing changed
        Injekt.get<mihon.domain.migration.usecases.MigrateMangaUseCase>()(current, target, replace = true)
        afterMadeMain(current, target)
        return target.id
    }

    // ---- the app finds backups for you (in the background) ---------------------------------------

    private fun metaPrefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_metadata"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val autoFind = kotlinx.coroutines.flow.MutableStateFlow(metaPrefs()?.getBoolean("auto_backups", true) != false)
    fun setAutoFind(on: Boolean) { autoFind.value = on; metaPrefs()?.edit()?.putBoolean("auto_backups", on)?.apply() }
    val autoFound = kotlinx.coroutines.flow.MutableStateFlow(metaPrefs()?.getInt("auto_found", 0) ?: 0)

    /**
     * Looks for backups for library books that have none (owner, Dec 21: "some books never get a backup"):
     *  - at most 15 books a run, every 6 hours, one book at a time with pauses;
     *  - only on Wi-Fi, and it waits while you read or a video plays (it never slows reading down);
     *  - a book with no backup found is tried again after 3 days, and right away when you install a new source;
     *  - it searches up to 15 of your installed sources (your own order first) and accepts near-exact titles,
     *    but only adds a backup that lists the book's chapters and opens one (firstVerified).
     * Books whose source is down right now go first; Secret Library books are never searched.
     */
    suspend fun autoFindBackups() {
        if (!autoFind.value) return
        val p = metaPrefs() ?: return
        val app = Injekt.get<android.app.Application>()
        if (!onWifi(app)) return // not marked as run: it tries again next time the Library opens on Wi-Fi
        if (System.currentTimeMillis() - p.getLong("auto_backups_at", 0L) < 6 * 3600_000L) return
        p.edit().putLong("auto_backups_at", System.currentTimeMillis()).apply()

        // A new source installed (or one removed): every book without a backup is worth another look.
        val sourceSet = runCatching {
            Injekt.get<SourceManager>().getAll().filterIsInstance<eu.kanade.tachiyomi.source.CatalogueSource>().map { it.id }.sorted().hashCode().toString()
        }.getOrDefault("")
        val tried = triedAt(p).toMutableMap()
        if (sourceSet.isNotEmpty() && p.getString("auto_sources", null) != sourceSet) {
            tried.clear()
            p.edit().putString("auto_sources", sourceSet).apply()
        }
        val now = System.currentTimeMillis()
        val books = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
            .filter { backups(it.id).isEmpty() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }
            .filter { now - (tried[it.id] ?: 0L) > RETRY_MS }
            .sortedWith(compareByDescending<Manga> { isDown(it.source) }.thenBy { tried[it.id] ?: 0L })
            .take(15)
        var found = 0
        for (m in books) {
            if (!autoFind.value || !waitUntilFree(app)) break
            val pick = runCatching { firstVerified(m, findInOtherSources(m, limit = 15, exactOnly = true, minScore = 0.9)) }.getOrNull()
            if (pick != null) { add(m.id, pick.source.id, pick.manga.url, pick.manga.title); noteAutoAdded(m.id, pick.source.id); found++ }
            tried[m.id] = System.currentTimeMillis()
            saveTried(p, tried)
            kotlinx.coroutines.delay(3_000)
        }
        // backups added before verification existed: re-check a few books each run
        Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
            .filter { backups(it.id).isNotEmpty() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }
            .shuffled().take(5)
            .forEach { if (autoFind.value && waitUntilFree(app)) { runCatching { recheckBackups(it) }; kotlinx.coroutines.delay(3_000) } }
        p.edit().putInt("auto_found", (autoFound.value + found)).apply()
        autoFound.value = autoFound.value + found
    }

    private const val RETRY_MS = 3 * 24 * 3600_000L

    /** When the automatic finder last looked for a backup for this book (null = not yet). For the Sources card. */
    fun lastTried(mangaId: Long): Long? = metaPrefs()?.let { triedAt(it)[mangaId] }

    /** When the automatic retry will look again (3 days after the last try). */
    fun nextTry(mangaId: Long): Long? = lastTried(mangaId)?.let { it + RETRY_MS }

    /** "Search now" on the Sources card: the same verified search, right away (any network). */
    suspend fun searchNow(manga: Manga): Candidate? {
        val pick = runCatching { firstVerified(manga, findInOtherSources(manga, limit = 15, exactOnly = true, minScore = 0.9)) }.getOrNull()
        if (pick != null) { add(manga.id, pick.source.id, pick.manga.url, pick.manga.title); noteAutoAdded(manga.id, pick.source.id) }
        metaPrefs()?.let { p -> saveTried(p, triedAt(p) + (manga.id to System.currentTimeMillis())) }
        return pick
    }

    /** Backups the app found by itself (book:source → when), for "Backup found for you" on the Sources card. */
    private fun noteAutoAdded(mangaId: Long, sourceId: Long) {
        val p = metaPrefs() ?: return
        val set = p.getStringSet("auto_added", emptySet()).orEmpty().filterNot { it.startsWith("$mangaId:$sourceId:") }.toMutableSet()
        set += "$mangaId:$sourceId:${System.currentTimeMillis()}"
        p.edit().putStringSet("auto_added", set).apply()
    }

    fun autoAddedAt(mangaId: Long, sourceId: Long): Long? =
        metaPrefs()?.getStringSet("auto_added", emptySet())?.firstOrNull { it.startsWith("$mangaId:$sourceId:") }
            ?.substringAfterLast(':')?.toLongOrNull()

    private fun triedAt(p: android.content.SharedPreferences): Map<Long, Long> {
        val stamped = p.getStringSet("auto_tried_at", emptySet()).orEmpty().mapNotNull { e ->
            val (id, at) = e.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            (id.toLongOrNull() ?: return@mapNotNull null) to (at.toLongOrNull() ?: 0L)
        }.toMap()
        // older saves kept only the ids (tried once, never again): treat those as tried long ago, so they're retried
        val legacy = p.getStringSet("auto_tried", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.associateWith { 0L }
        return legacy + stamped
    }

    private fun saveTried(p: android.content.SharedPreferences, tried: Map<Long, Long>) {
        p.edit().putStringSet("auto_tried_at", tried.map { "${it.key}:${it.value}" }.toSet()).remove("auto_tried").apply()
    }

    private fun onWifi(app: android.app.Application): Boolean =
        runCatching {
            val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps != null && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
        }.getOrDefault(false)

    /** Waits while you read or a video plays (up to 20 minutes), and stops if Wi-Fi drops. False = stop this run. */
    private suspend fun waitUntilFree(app: android.app.Application): Boolean {
        var waited = 0
        while (eu.kanade.presentation.library.components.MugiSourceHealth.busy()) {
            if (waited >= 20 * 60) return false
            kotlinx.coroutines.delay(30_000); waited += 30
        }
        return onWifi(app)
    }

    // ---- backups that are verified to work (owner, Dec 20: a backup with no working chapters was added) ------

    /**
     * The first [candidates] that really works for [manga]: it lists chapters, covers the chapters the book is at
     * (its newest number reaches at least 80% of the book's newest), and one of its chapters opens (has pages).
     * The automatic finders only add a backup that passes.
     */
    suspend fun firstVerified(manga: Manga, candidates: List<Candidate>): Candidate? {
        val saved = runCatching {
            Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id).filterNot { isAlt(it.url) }
        }.getOrDefault(emptyList())
        val mine = saved.maxOfOrNull { it.chapterNumber } ?: -1.0
        // the chapter you'd read next (owner Dec 20: MangaDex lacked Ch. 42 and still stayed as a backup)
        val nextUp = saved.filter { !it.read && it.chapterNumber >= 0 }.minOfOrNull { it.chapterNumber }
        for (c in candidates) {
            val ok = runCatching {
                withTimeoutOrNull(45_000) {
                    val sm = SManga.create().also { it.url = c.manga.url; it.title = c.manga.title }
                    val chapters = eu.kanade.tachiyomi.source.MugiAskBook.chapters(c.source, sm)
                    if (chapters.isEmpty()) return@withTimeoutOrNull false
                    val newest = chapters.maxOf { number(manga, it) }
                    if (mine > 0 && newest >= 0 && newest < mine * 0.8) return@withTimeoutOrNull false
                    if (nextUp != null && newest >= 0 && chapters.none { number(manga, it) == nextUp }) return@withTimeoutOrNull false
                    val probe = chapters.maxByOrNull { number(manga, it) } ?: chapters.first()
                    c.source.getPageList(probe).isNotEmpty()
                } == true
            }.getOrDefault(false)
            if (ok) return c
        }
        return null
    }

    private fun brokenKey(mangaId: Long, sourceId: Long) = "$mangaId:$sourceId"
    private val broken: MutableSet<String> by lazy {
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>().also { set ->
            metaPrefs()?.getStringSet("broken_backups", emptySet())?.let(set::addAll)
        }
    }

    /** A backup marked "Not working for this book" (kept, but Auto skips it; the owner decides). */
    fun isBroken(mangaId: Long, sourceId: Long): Boolean = brokenKey(mangaId, sourceId) in broken

    fun setBroken(mangaId: Long, sourceId: Long, value: Boolean) {
        val k = brokenKey(mangaId, sourceId)
        if (value) broken += k else broken -= k
        metaPrefs()?.edit()?.putStringSet("broken_backups", broken.toSet())?.apply()
    }

    /**
     * Re-checks [manga]'s backups (at most once a day per book, in the background) and marks the ones whose
     * chapters don't open as "Not working for this book"; a backup that works again is unmarked.
     */
    suspend fun recheckBackups(manga: Manga) {
        val p = metaPrefs() ?: return
        val at = "recheck_${manga.id}"
        if (System.currentTimeMillis() - p.getLong(at, 0L) < 24 * 3600_000L) return
        p.edit().putLong(at, System.currentTimeMillis()).apply()
        val sm = Injekt.get<SourceManager>()
        for (alt in backups(manga.id)) {
            val src = runCatching { sm.get(alt.sourceId) as? eu.kanade.tachiyomi.source.CatalogueSource }.getOrNull() ?: continue
            val works = firstVerified(manga, listOf(Candidate(src, SManga.create().also { it.url = alt.url; it.title = alt.title }))) != null
            setBroken(manga.id, alt.sourceId, !works)
        }
    }

    // ---- books whose only source just failed (the "Add a backup?" banner) ---------------------

    /** Books (this session) whose main source failed while they had no backup. */
    val failedNoBackup = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())

    fun noteFailed(mangaId: Long) {
        if (backups(mangaId).isEmpty()) failedNoBackup.value = failedNoBackup.value + mangaId
    }

    fun clearFailed(mangaId: Long) {
        failedNoBackup.value = failedNoBackup.value - mangaId
    }

    // ---- backups for every book from one source (Smart sorter) --------------------------------

    data class SourceSummary(val sourceId: Long, val name: String, val books: Int, val withoutBackup: Int)

    /** Your library grouped by main source: how many books, and how many have no backup yet. */
    suspend fun sourceSummaries(): List<SourceSummary> {
        val sm = Injekt.get<SourceManager>()
        val books = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
            .filter { !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) && it.source != 0L }
        return books.groupBy { it.source }.map { (id, list) ->
            SourceSummary(id, sm.get(id)?.name ?: "Source not installed", list.size, list.count { backups(it.id).isEmpty() })
        }.sortedWith(compareByDescending<SourceSummary> { it.withoutBackup }.thenBy { it.name })
    }

    /** Which source's books are being searched right now, and how far along (done / total). */
    val bulkProgress = kotlinx.coroutines.flow.MutableStateFlow<Triple<Long, Int, Int>?>(null)
    private val bulkScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /**
     * Looks for a backup for every book from [sourceId] that has none, one book at a time with a
     * pause in between (so sources aren't hammered and nothing else slows down). Exact titles only.
     */
    fun findBackupsForSource(sourceId: Long) {
        if (bulkProgress.value != null) return
        bulkScope.launch {
            try {
                val books = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
                    .filter { it.source == sourceId && backups(it.id).isEmpty() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }
                bulkProgress.value = Triple(sourceId, 0, books.size)
                var found = 0
                books.forEachIndexed { i, m ->
                    val exact = runCatching { firstVerified(m, findInOtherSources(m, limit = 15, exactOnly = true, minScore = 0.9)) }.getOrNull()
                    if (exact != null) { add(m.id, exact.source.id, exact.manga.url, exact.manga.title); found++ }
                    bulkProgress.value = Triple(sourceId, i + 1, books.size)
                    kotlinx.coroutines.delay(2_500)
                }
                bulkFound.value = bulkFound.value + (sourceId to found)
            } finally {
                bulkProgress.value = null
            }
        }
    }

    // ---- Books without a backup (Library tools) and the new-source offer ----------------------

    data class NoBackup(val manga: Manga, val sourceName: String, val lastTried: Long?, val novel: Boolean)

    /** Every library book with no backup yet (Secret Library books left out), least recently searched first. */
    suspend fun booksWithoutBackup(): List<NoBackup> {
        val sm = Injekt.get<SourceManager>()
        val tried = metaPrefs()?.let { triedAt(it) }.orEmpty()
        return Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
            .filter { it.source != 0L && backups(it.id).isEmpty() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }
            .map { m ->
                val src = sm.get(m.source)
                NoBackup(m, src?.name ?: "Source not installed", tried[m.id]?.takeIf { it > 0L }, m.isNovel)
            }
            .sortedBy { it.lastTried ?: 0L }
    }

    /** "Search all now": every book without a backup, one at a time with pauses (progress uses source id -1). */
    fun searchAllWithoutBackup() {
        if (bulkProgress.value != null) return
        bulkScope.launch {
            try {
                val books = booksWithoutBackup().map { it.manga }
                bulkProgress.value = Triple(-1L, 0, books.size)
                books.forEachIndexed { i, m ->
                    if (backups(m.id).isEmpty()) runCatching { searchNow(m) }
                    bulkProgress.value = Triple(-1L, i + 1, books.size)
                    kotlinx.coroutines.delay(2_500)
                }
            } finally {
                bulkProgress.value = null
            }
        }
    }

    /** The name of a source that was just installed, offered in the Library until you answer (null = no offer). */
    val newSourceOffer = kotlinx.coroutines.flow.MutableStateFlow(metaPrefs()?.getString("new_source_offer", null))

    /** Called when an extension is newly installed (not updated). */
    fun noteNewSource(name: String) {
        if (!autoFind.value) return
        newSourceOffer.value = name
        metaPrefs()?.edit()?.putString("new_source_offer", name)?.apply()
    }

    fun dismissNewSourceOffer() {
        newSourceOffer.value = null
        metaPrefs()?.edit()?.remove("new_source_offer")?.apply()
    }

    /** How many backups the last whole-source search found, per source (this session). */
    val bulkFound = kotlinx.coroutines.flow.MutableStateFlow<Map<Long, Int>>(emptyMap())

    // ---- finding the same book in your other sources (+ Add backup) ----------------------------

    data class Candidate(val source: eu.kanade.tachiyomi.source.CatalogueSource, val manga: SManga)

    /** Latest chapter number and newest upload time of a source's copy of a book (kept a day). */
    data class Latest(val chapter: Double, val uploadedAt: Long)
    private val latestCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Latest?>>()

    /**
     * "up to Ch. 45 · updated 2 days ago" for a backup candidate or an added backup (owner Dec 20). One chapter-list
     * request, made only when the row is on screen, remembered for a day.
     */
    suspend fun latest(book: Manga, sourceId: Long, url: String, title: String): Latest? {
        val key = "$sourceId|$url"
        latestCache[key]?.let { (at, v) -> if (System.currentTimeMillis() - at < 24 * 3600_000L) return v }
        val src = runCatching { Injekt.get<SourceManager>().get(sourceId) }.getOrNull() ?: return null
        val sm = SManga.create().also { it.url = url; it.title = title }
        // a failed or slow check isn't remembered (it showed "Chapters unknown" for a whole day)
        val list = withTimeoutOrNull(20_000) { runCatching { eu.kanade.tachiyomi.source.MugiAskBook.chapters(src, sm) }.getOrNull() } ?: return null
        val nums = list.map { number(book, it) }.filter { it >= 0 }
        val v = if (nums.isEmpty()) null else Latest(nums.max(), list.maxOfOrNull { it.date_upload } ?: 0L)
        latestCache[key] = System.currentTimeMillis() to v
        return v
    }

    private fun behindPrefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(
            eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_backup_behind"), android.content.Context.MODE_PRIVATE,
        )
    }.getOrNull()

    /** Notes when a backup is first seen behind the main source; true once it has stayed behind for 7 days. */
    fun behindSince(mangaId: Long, sourceId: Long, behind: Boolean): Boolean {
        val p = behindPrefs() ?: return false
        val key = "b_${mangaId}_$sourceId"
        if (!behind) { if (p.contains(key)) p.edit().remove(key).apply(); return false }
        val since = p.getLong(key, 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also { p.edit().putLong(key, it).apply() }
        return System.currentTimeMillis() - since > 7L * 86_400_000L
    }

    /** The main source's latest chapter, from what's saved (no request). */
    suspend fun mainLatest(book: Manga): Double? = runCatching {
        Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(book.id)
            .filterNot { isAlt(it.url) }.map { it.chapterNumber }.filter { it >= 0 }.maxOrNull()
    }.getOrNull()

    /** The same title in your other installed sources (same kind: manga or novels), best matches first. */
    /**
     * The names to search for: the title as saved, then without "(Seong-Hye)" / "[Official]" style additions — sources
     * often list the plain name (owner Dec 19: "God of Wine (Seong-Hye)" found nothing, while MangaFire and Comix
     * have "God of Wine").
     */
    fun searchNames(title: String): List<String> {
        val plain = title.replace(Regex("\\s*[\\(\\[\\{][^)\\]}]*[\\)\\]\\}]"), " ").replace(Regex("\\s+"), " ").trim()
        val beforeColon = plain.substringBefore(" - ").trim()
        return listOf(plain, title.trim(), beforeColon).filter { it.length >= 2 }.distinctBy { it.lowercase() }
    }

    /** Results of a full backup search, kept for 30 min so opening "Add backup" again is instant. */
    private val recent = java.util.concurrent.ConcurrentHashMap<Long, Pair<Long, List<Candidate>>>()

    /**
     * [onFound] is called as each source answers, so the list can show results straight away (owner Dec 19: "it's
     * slow"). Faster: 10 sources at a time, ~9 s budget per source, sources known to be down or needing a login are
     * skipped, and the result is remembered for 30 minutes.
     */
    suspend fun findInOtherSources(
        manga: Manga,
        limit: Int = 40,
        exactOnly: Boolean = false,
        /** Lowest title match accepted (1.0 = exact); defaults to exact for [exactOnly], else 0.8. */
        minScore: Double? = null,
        onFound: ((Candidate) -> Unit)? = null,
    ): List<Candidate> {
        if (!exactOnly) recent[manga.id]?.let { (at, list) ->
            if (System.currentTimeMillis() - at < 30 * 60_000L) { list.forEach { onFound?.invoke(it) }; return list }
        }
        val sm = Injekt.get<SourceManager>()
        val have = backups(manga.id).map { b -> b.sourceId }.toSet()
        // only sources in your languages (or the book's own), and one per site: MangaDex alone has a source per
        // language, which filled the list with "MangaDex" again and again and used up the limit before Comix or
        // MangaKatana were searched (owner video 39557)
        val langs = runCatching { Injekt.get<eu.kanade.domain.source.service.SourcePreferences>().enabledLanguages.get() }.getOrDefault(emptySet())
        val bookLang = sm.get(manga.source)?.lang
        val mainName = sm.get(manga.source)?.name
        val sources = sm.getAll().filterIsInstance<eu.kanade.tachiyomi.source.CatalogueSource>()
            .filter { it.id != manga.source && it.isNovelSource == manga.isNovel && it.id !in have }
            .filter { langs.isEmpty() || it.lang in langs || it.lang == "all" || it.lang == bookLang }
            .sortedByDescending { it.lang == bookLang }
            .distinctBy { it.name.lowercase() }
            .filter { it.name != mainName }
            // skip sources the health check says are down, paused or waiting for a login
            .filter { src ->
                val kind = runCatching {
                    eu.kanade.presentation.browse.MugiSourceStatusUi.of(eu.kanade.presentation.library.components.MugiSourceHealth.info(src.id)).kind
                }.getOrNull()
                kind != eu.kanade.presentation.browse.MugiSourceStatusUi.Kind.OFFLINE &&
                    kind != eu.kanade.presentation.browse.MugiSourceStatusUi.Kind.AUTO_DISABLED &&
                    kind != eu.kanade.presentation.browse.MugiSourceStatusUi.Kind.LOGIN
            }
            // your own source order (Discover / Library Sources) first
            .let { list -> eu.kanade.presentation.library.components.MugiSourceOrder.sorted(list) { it.id } }
            .take(limit)
        // the saved title, its plain form, and the other names it goes by (romanized / English / synonyms from
        // AniList): many sources list a title only as e.g. "Mayonaka Heart Tune" (owner Dec 19: 3 sources had
        // "Tune In to the Midnight Heart" but weren't found)
        // Novels too (owner, Dec 21: novels missed out most): AniList covers light novels, and web-novel descriptions
        // usually list their other names ("Associated names: …"), read from the book's own description.
        val alt = runCatching {
            withTimeoutOrNull(4_000) { eu.kanade.presentation.browse.MugiUninstalledSearch.altTitles(searchNames(manga.title).firstOrNull() ?: manga.title) }
        }.getOrNull().orEmpty()
        val described = runCatching { MugiMetadata.altTitles(manga) }.getOrDefault(emptyList())
            .filter { n -> n.all { it.code < 0x2E80 } } // names in scripts sources search by (not CJK originals)
        val names = (searchNames(manga.title) + alt + described).distinctBy { MugiMetadata.titleKey(it) }.take(if (manga.isNovel) 5 else 4)
        val keys = names.map { MugiMetadata.titleKey(it) }.filter { it.isNotEmpty() }.distinct()
        val out = java.util.Collections.synchronizedList(ArrayList<Pair<Candidate, Double>>())
        kotlinx.coroutines.coroutineScope {
            val cs = this
            val lanes = kotlinx.coroutines.sync.Semaphore(10)
            sources.map { src ->
                cs.async {
                    lanes.acquire()
                    try {
                        // plain name first, then the other names, until one finds it (one ~12 s budget per source)
                        withTimeoutOrNull(12_000) {
                        for (name in names) {
                            val best = runCatching { src.getSearchManga(1, name, src.getFilterList()) }.getOrNull()?.mangas
                                ?.map { m ->
                                    val found = listOf(MugiMetadata.titleKey(m.title), MugiMetadata.titleKey(searchNames(m.title).firstOrNull() ?: m.title))
                                    m to keys.maxOf { k -> found.maxOf { f -> similarity(k, f) } }
                                }
                                ?.filter { it.second >= (minScore ?: if (exactOnly) 1.0 else 0.8) }
                                ?.maxByOrNull { it.second }
                            if (best != null) {
                                val c = Candidate(src, best.first)
                                out += c to best.second
                                runCatching { onFound?.invoke(c) }
                                break
                            }
                        }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    } finally {
                        lanes.release()
                    }
                }
            }.forEach { it.await() }
        }
        val result = out.sortedByDescending { it.second }.map { it.first }
        if (!exactOnly) recent[manga.id] = System.currentTimeMillis() to result
        return result
    }

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val ta = a.split(' ').toSet(); val tb = b.split(' ').toSet()
        val jaccard = ta.intersect(tb).size.toDouble() / ta.union(tb).size
        // a result that is the whole name plus one extra word ("... Official", "... Remake") still counts
        val contained = if (ta.size >= 3 && tb.containsAll(ta) && tb.size - ta.size <= 2) 0.9 else 0.0
        return maxOf(jaccard, contained)
    }
}
