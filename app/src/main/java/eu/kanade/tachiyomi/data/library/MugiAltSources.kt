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
     * The chapter list to save for a book with backups. [main] is the main source's list (null when
     * it failed), [existing] what's saved now. Your chapters from the main source always stay;
     * backup chapters only add numbers the main source doesn't have. With no backups (or nothing to
     * add) the main list is returned unchanged.
     */
    suspend fun chapterList(manga: Manga, main: List<SChapter>?, existing: List<SChapter>, background: Boolean): List<SChapter>? {
        val alts = backups(manga.id)
        if (alts.isEmpty()) return main
        val mainList = main ?: existing.filterNot { isAlt(it.url) }
        // backup chapters you already have stay, unless the main source now has that number
        val mainNums = mainList.map { number(manga, it) }.filter { it >= 0 }.toHashSet()
        val keep = existing.filter { isAlt(it.url) && number(manga, it) !in mainNums }
        // ask a backup only when the main source failed, or in the background at most twice a day
        val ask = main == null || (background && System.currentTimeMillis() - checkedAt(manga.id) > 12 * 3600_000L)
        val fresh = if (ask) firstWorking(manga).also { markChecked(manga.id) } else null
        if (main == null && fresh == null && keep.isEmpty()) return null // nothing works: report the main error
        val have = (mainNums + keep.map { number(manga, it) }).toHashSet()
        val add = fresh.orEmpty().filter { number(manga, it).let { n -> n >= 0 && n !in have } }
        if (keep.isEmpty() && add.isEmpty()) return mainList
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
        return list.firstOrNull { number(manga, it) == n }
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
     * Looks for backups for library books that have none: at most 15 books a run, every 6 hours,
     * one book at a time with pauses, only in your installed sources, and only adds a backup when
     * the title is exactly the same. Books whose source is down right now go first.
     */
    suspend fun autoFindBackups() {
        if (!autoFind.value) return
        val p = metaPrefs() ?: return
        if (System.currentTimeMillis() - p.getLong("auto_backups_at", 0L) < 6 * 3600_000L) return
        p.edit().putLong("auto_backups_at", System.currentTimeMillis()).apply()
        val tried = p.getStringSet("auto_tried", emptySet()).orEmpty().toMutableSet()
        val books = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
            .filter { backups(it.id).isEmpty() && it.id.toString() !in tried && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }
            .sortedByDescending { isDown(it.source) }
            .take(15)
        var found = 0
        for (m in books) {
            if (!autoFind.value) break
            val exact = runCatching { firstVerified(m, findInOtherSources(m, limit = 6, exactOnly = true)) }.getOrNull()
            if (exact != null) { add(m.id, exact.source.id, exact.manga.url, exact.manga.title); found++ }
            tried += m.id.toString()
            kotlinx.coroutines.delay(3_000)
        }
        // backups added before verification existed: re-check a few books each run
        Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id }
            .filter { backups(it.id).isNotEmpty() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }
            .shuffled().take(5)
            .forEach { if (autoFind.value) { runCatching { recheckBackups(it) }; kotlinx.coroutines.delay(3_000) } }
        p.edit().putStringSet("auto_tried", tried).putInt("auto_found", (autoFound.value + found)).apply()
        autoFound.value = autoFound.value + found
    }

    // ---- backups that are verified to work (owner, Dec 20: a backup with no working chapters was added) ------

    /**
     * The first [candidates] that really works for [manga]: it lists chapters, covers the chapters the book is at
     * (its newest number reaches at least 80% of the book's newest), and one of its chapters opens (has pages).
     * The automatic finders only add a backup that passes.
     */
    suspend fun firstVerified(manga: Manga, candidates: List<Candidate>): Candidate? {
        val mine = runCatching {
            Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id)
                .maxOfOrNull { it.chapterNumber } ?: -1.0
        }.getOrDefault(-1.0)
        for (c in candidates) {
            val ok = runCatching {
                withTimeoutOrNull(45_000) {
                    val sm = SManga.create().also { it.url = c.manga.url; it.title = c.manga.title }
                    val chapters = c.source.getChapterList(sm)
                    if (chapters.isEmpty()) return@withTimeoutOrNull false
                    val newest = chapters.maxOf { number(manga, it) }
                    if (mine > 0 && newest >= 0 && newest < mine * 0.8) return@withTimeoutOrNull false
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
                    val exact = runCatching { firstVerified(m, findInOtherSources(m, limit = 8, exactOnly = true)) }.getOrNull()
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

    /** How many backups the last whole-source search found, per source (this session). */
    val bulkFound = kotlinx.coroutines.flow.MutableStateFlow<Map<Long, Int>>(emptyMap())

    // ---- finding the same book in your other sources (+ Add backup) ----------------------------

    data class Candidate(val source: eu.kanade.tachiyomi.source.CatalogueSource, val manga: SManga)

    /** The same title in your other installed sources (same kind: manga or novels), best matches first. */
    suspend fun findInOtherSources(manga: Manga, limit: Int = 12, exactOnly: Boolean = false): List<Candidate> {
        val sm = Injekt.get<SourceManager>()
        val sources = sm.getAll().filterIsInstance<eu.kanade.tachiyomi.source.CatalogueSource>()
            .filter { it.id != manga.source && it.isNovelSource == manga.isNovel && it.id !in backups(manga.id).map { b -> b.sourceId } }
            // your own source order (Discover / Library Sources) first
            .let { list -> eu.kanade.presentation.library.components.MugiSourceOrder.sorted(list) { it.id } }
            .take(limit)
        val key = MugiMetadata.titleKey(manga.title)
        val out = java.util.Collections.synchronizedList(ArrayList<Pair<Candidate, Double>>())
        kotlinx.coroutines.coroutineScope {
            val cs = this
            val lanes = kotlinx.coroutines.sync.Semaphore(4)
            sources.map { src ->
                cs.async {
                    lanes.acquire()
                    try {
                        withTimeoutOrNull(15_000) { src.getSearchManga(1, manga.title, src.getFilterList()) }?.mangas
                            ?.map { it to similarity(key, MugiMetadata.titleKey(it.title)) }
                            ?.filter { it.second >= (if (exactOnly) 1.0 else 0.8) }
                            ?.maxByOrNull { it.second }
                            ?.let { (m, s) -> out += Candidate(src, m) to s }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    } finally {
                        lanes.release()
                    }
                }
            }.forEach { it.await() }
        }
        return out.sortedByDescending { it.second }.map { it.first }
    }

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val ta = a.split(' ').toSet(); val tb = b.split(' ').toSet()
        return ta.intersect(tb).size.toDouble() / ta.union(tb).size
    }
}
