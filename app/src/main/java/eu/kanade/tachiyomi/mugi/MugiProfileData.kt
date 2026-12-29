package eu.kanade.tachiyomi.mugi

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: keeps each profile's personal side data (page bookmarks and notes, the last-read spot,
 * the chosen backup source, backup-source links, chapter-end choices, held notifications, Smart
 * Collection choices and reader/UI settings) in that profile's own files.
 *
 * Book and chapter ids are only unique inside one profile's database: two profiles can both have a
 * book number 5. Before this, those files were shared, so profile B could see profile A's notes on
 * "book 5". Now every profile reads [prefs] (the owner keeps the original file names, others get
 * "<name>_p_<id>").
 *
 * Data written before the split is sorted once by [attributeLegacyOnce]: an entry goes to a profile
 * only when exactly one profile's database has that book (and, where the entry names a chapter,
 * that chapter inside that book). Anything that fits no profile, or more than one, goes to a
 * quarantine file that no profile reads. Nothing is deleted: an entry is copied to its destination
 * (written to disk) before it leaves the shared file, so an interruption can only leave a copy
 * behind, and the next start finishes the job.
 */
object MugiProfileData {

    /** Per-book stores sorted by attribution. */
    const val BOOKMARKS = "fenrir_page_bookmarks"
    const val SPOTS = "fenrir_spots"
    const val READ_FROM = "mugi_read_from"
    const val CHAPTER_END = "mugi_chapter_end"

    /** Personal stores with no per-book entries: the owner keeps them, other profiles start fresh. */
    const val NOTIFY = "mugi_notify"
    const val COLLECTIONS = "mugi_collections"
    const val DROPPED = "mugi_dropped"
    const val UI = "fenrir_ui"
    const val MODE_MEMORY = "mugi_mode_memory"
    const val RATINGS = "fenrir_ratings"
    const val SOURCE_ORDER = "mugi_source_order"
    const val VAULT_UI = "fenrir_vault"

    /** Per-book queues and job state (book/chapter/track ids belong to one profile's database). */
    const val DOWNLOAD_QUEUE = "active_downloads"
    const val PENDING_DELETE = "chapters_to_delete"
    const val TRACK_QUEUE = "tracking_queue"
    const val UPCOMING = "mugi_upcoming_reminders"
    const val MIGRATION_JOB = "migration_job_state"
    const val QUICK_MIGRATE_JOB = "quick_migrate_job_state"
    /** Personal UI stores, owner keeps, others start fresh. */
    const val CONTINUE = "mugi_continue"
    const val SECRET_FILTERS = "mugi_secret_filters"
    const val SECRET_SORT = "mugi_secret_sort"
    const val QUICK_SOURCES = "mugi_sources"

    /** Every per-profile file this object manages (removed with a deleted profile). */
    val ALL_SCOPED = listOf(
        BOOKMARKS, SPOTS, READ_FROM, CHAPTER_END, NOTIFY, COLLECTIONS, UI, MODE_MEMORY, RATINGS, SOURCE_ORDER,
        VAULT_UI, DOWNLOAD_QUEUE, PENDING_DELETE, TRACK_QUEUE, UPCOMING, MIGRATION_JOB, QUICK_MIGRATE_JOB,
        CONTINUE, SECRET_FILTERS, SECRET_SORT, QUICK_SOURCES, "mugi_migration_journal", "mugi_backup_meta", "mugi_home", "mugi_home_last",
        "mugi_front_rows", "mugi_home_mix", "mugi_ext_off", "mugi_tips", DROPPED,
        // Claude 2 (Dec 10): Atlas / Smart Sort / identification stores
        "mugi_kb2", "mugi_reading_atlas", "mugi_metadata", "mugi_atlas_x_read", "mugi_work_info", "mugi_versions",
        "mugi_smart_categories",
    )

    /** Smart Sort's cache database (book id → kind / identification): the owner keeps mugi_metadata.db. */
    fun metadataDbName(profileId: String): String =
        if (profileId == MugiProfileStore.OWNER_ID) "mugi_metadata.db" else "mugi_metadata-p-$profileId.db"

    const val QUARANTINE = "mugi_profile_quarantine"
    const val QUARANTINE_COVERS = "covers/custom_quarantine"
    private const val STATE = "mugi_profile_data"
    private const val DONE = "attributed_v1"
    private const val DONE_V2 = "attributed_v2"
    private const val DONE_V3 = "attributed_v3"
    private const val DONE_V4 = "attributed_v4"

    /** Machine translations are cached as translations/<book id>/<chapter id>_<lang>.json. */
    fun translationsDir(context: Context): String = translationsDir(MugiProfileStore.activeId(context))
    fun translationsDir(profileId: String): String =
        if (profileId == MugiProfileStore.OWNER_ID) "translations" else "translations_p_$profileId"

    /** The snapshot of the tracker lists the profile's own tracker accounts returned. */
    fun trackerListsFile(context: Context): String {
        val id = MugiProfileStore.activeId(context)
        return if (id == MugiProfileStore.OWNER_ID) "mugi_tracker_lists.json" else "mugi_tracker_lists_p_$id.json"
    }

    /** Custom covers are files named after the book id, so each profile has its own folder. */
    fun customCoverDir(context: Context): String = customCoverDir(MugiProfileStore.activeId(context))
    fun customCoverDir(profileId: String): String =
        if (profileId == MugiProfileStore.OWNER_ID) "covers/custom" else "covers/custom_p_$profileId"

    /** The active profile's file name for [base] (an empty, unused name if the profile can't be read). */
    fun scopedName(base: String): String = runCatching {
        MugiProfileStore.scopedPrefsName(Injekt.get<android.app.Application>(), base)
    }.getOrDefault("${base}_unscoped")

    /** The active profile's main settings file (the one the app's PreferenceStore uses). */
    fun defaultPrefs(context: Context): SharedPreferences =
        MugiProfileStore.preferencesName(MugiProfileStore.activeId(context))
            ?.let { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
            ?: androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)

    fun prefs(context: Context, base: String): SharedPreferences =
        context.getSharedPreferences(MugiProfileStore.scopedPrefsName(context, base), Context.MODE_PRIVATE)

    /** The backup-source database for the active profile (the owner keeps the original). */
    fun altDbName(context: Context): String = altDbName(MugiProfileStore.activeId(context))
    fun altDbName(profileId: String): String =
        if (profileId == MugiProfileStore.OWNER_ID) "mugi_alt_sources.db" else "mugi_alt_sources-p-$profileId.db"

    /* ───────── attribution (pure decision, tested) ───────── */

    /** What one profile's database says about a book. */
    interface Lookup {
        fun profiles(): List<String>
        fun hasBook(profile: String, mangaId: Long): Boolean
        fun chapterIn(profile: String, mangaId: Long, chapterId: Long): Boolean
        fun titleOf(profile: String, mangaId: Long): String?
        fun sourceOf(profile: String, mangaId: Long): Long?
        fun hasTrack(profile: String, trackId: Long): Boolean = false
        fun bookIds(profile: String): List<Long> = emptyList()
    }

    sealed interface Owner {
        data class To(val profile: String) : Owner
        data object Quarantine : Owner
    }

    private fun only(candidates: List<String>): Owner = candidates.singleOrNull()?.let { Owner.To(it) } ?: Owner.Quarantine

    fun ownerOfChapterEntry(l: Lookup, mangaId: Long, chapterId: Long): Owner =
        only(l.profiles().filter { l.chapterIn(it, mangaId, chapterId) })

    fun ownerOfBookEntry(l: Lookup, mangaId: Long): Owner = only(l.profiles().filter { l.hasBook(it, mangaId) })

    fun ownerOfReadFrom(l: Lookup, mangaId: Long, sourceId: Long, altTitle: String?): Owner =
        only(
            l.profiles().filter { p ->
                l.hasBook(p, mangaId) &&
                    (l.sourceOf(p, mangaId) == sourceId || (altTitle != null && titlesAgree(l.titleOf(p, mangaId), altTitle)))
            },
        )

    fun ownerOfTrack(l: Lookup, trackId: Long): Owner = only(l.profiles().filter { l.hasTrack(it, trackId) })

    /** A queued deletion names the book's id, title and source: all three must agree. */
    fun ownerOfPendingDelete(l: Lookup, mangaId: Long, title: String?, source: Long?): Owner =
        only(
            l.profiles().filter { p ->
                l.hasBook(p, mangaId) && (title == null || l.titleOf(p, mangaId) == title) && (source == null || l.sourceOf(p, mangaId) == source)
            },
        )

    /** Custom covers are named md5(book id): a cover goes to the one profile that has that id. */
    fun ownerOfCoverHash(l: Lookup, hash: String, md5: (String) -> String): Owner =
        only(l.profiles().filter { p -> l.bookIds(p).any { md5(it.toString()) == hash } })

    fun ownerOfAlt(l: Lookup, mangaId: Long, altTitle: String): Owner =
        only(l.profiles().filter { p -> l.hasBook(p, mangaId) && titlesAgree(l.titleOf(p, mangaId), altTitle) })

    fun norm(t: String) = t.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    fun titlesAgree(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        val x = norm(a)
        val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || (x.length >= 4 && y.contains(x)) || (y.length >= 4 && x.contains(y))
    }

    /** Sorts one bookmark-style string set ("chapterId|…" lines) by owner. */
    fun splitLines(l: Lookup, mangaId: Long, lines: Set<String>): Map<Owner, Set<String>> =
        lines.groupBy { line ->
            val cid = line.substringBefore('|').toLongOrNull()
            if (cid == null) Owner.Quarantine else ownerOfChapterEntry(l, mangaId, cid)
        }.mapValues { it.value.toSet() }

    /* ───────── the one-time pass ───────── */

    /**
     * Runs once, at start-up, before any screen reads these files. Safe to call every start: it
     * returns at once after the first complete pass. Failures are logged and retried next start;
     * the shared files stay as they were until each entry has a confirmed new home.
     */
    fun attributeLegacyOnce(context: Context) {
        val state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
        if (state.getBoolean(DONE, false) && state.getBoolean(DONE_V2, false) && state.getBoolean(DONE_V3, false) && state.getBoolean(DONE_V4, false)) return
        val lookup = DbLookup(context)
        try {
            if (!state.getBoolean(DONE, false)) {
                sortStringSetStore(context, lookup, BOOKMARKS, "m_")
                sortSpots(context, lookup)
                sortReadFrom(context, lookup)
                sortChapterEnd(context, lookup)
                sortAltDb(context, lookup)
                state.edit().putBoolean(DONE, true).commit()
            }
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Profile data attribution stopped; it will retry on the next start" }
            lookup.close()
            return
        }
        try {
            if (!state.getBoolean(DONE_V2, false)) {
                sortJsonKeyedStore(context, lookup, DOWNLOAD_QUEUE) { _, json ->
                    val m = jsonLong(json, "mangaId"); val c = jsonLong(json, "chapterId")
                    if (m == null || c == null) Owner.Quarantine else ownerOfChapterEntry(lookup, m, c)
                }
                sortJsonKeyedStore(context, lookup, PENDING_DELETE) { key, json ->
                    val m = key.toLongOrNull() ?: return@sortJsonKeyedStore Owner.Quarantine
                    val manga = json.substringAfter("\"manga\"", "")
                    ownerOfPendingDelete(lookup, m, jsonString(manga, "title"), jsonLong(manga, "source"))
                }
                sortTrackQueue(context, lookup)
                sortIdSet(context, lookup, UPCOMING, "ids")
                sortWholeIfShared(context, lookup, MIGRATION_JOB)
                sortWholeIfShared(context, lookup, QUICK_MIGRATE_JOB)
                sortCustomCovers(context, lookup)
                state.edit().putBoolean(DONE_V2, true).commit()
            }
            if (!state.getBoolean(DONE_V3, false)) {
                sortTranslations(context, lookup)
                if (lookup.profiles().size > 1) {
                    // tracker-list snapshot: can't tell whose tracker account it came from; set aside
                    // (it's fetched again from the tracker the next time that profile opens its lists)
                    java.io.File(context.filesDir, "mugi_tracker_lists.json").takeIf { it.exists() }
                        ?.renameTo(java.io.File(context.filesDir, "mugi_tracker_lists.set-aside.json"))
                }
                state.edit().putBoolean(DONE_V3, true).commit()
            }
            if (!state.getBoolean(DONE_V4, false)) {
                sortAtlasStores(context, lookup)
                state.edit().putBoolean(DONE_V4, true).commit()
            }
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Profile data attribution stopped; it will retry on the next start" }
        } finally {
            lookup.close()
        }
    }

    /**
     * Claude 2's stores became per profile (Dec 10). The owner keeps the old files; entries in them that belong to
     * another profile's book move there, and entries whose book can't be told apart: your own choices (reading plans,
     * notes, manual kinds) are set aside, caches are simply dropped (they're rebuilt on demand).
     */
    private fun sortAtlasStores(context: Context, l: Lookup) {
        if (l.profiles().size <= 1) return
        // reading plans and Story Bridge notes: plan_ch_<book>, plan_day_<book>, note_<book>_<work> (your choices)
        run {
            val base = "mugi_atlas_x_read"
            val legacy = file(context, MugiProfileStore.OWNER_ID, base)
            for ((key, value) in legacy.all) {
                val id = Regex("^(?:plan_ch_|plan_day_|note_)(\\d+)").find(key)?.groupValues?.get(1)?.toLongOrNull() ?: continue
                when (val o = ownerOfBookEntry(l, id)) {
                    is Owner.To -> if (o.profile != MugiProfileStore.OWNER_ID) {
                        val to = file(context, o.profile, base).edit()
                        when (value) { is Int -> to.putInt(key, value); is String -> to.putString(key, value); else -> continue }
                        must(to.commit()); must(legacy.edit().remove(key).commit())
                    }
                    Owner.Quarantine -> {
                        val q = quarantine(context).edit()
                        when (value) { is Int -> q.putInt("$base:$key", value); is String -> q.putString("$base:$key", value); else -> continue }
                        must(q.commit()); must(legacy.edit().remove(key).commit())
                    }
                }
            }
        }
        // work information cache: w<book> (rebuilt automatically)
        run {
            val base = "mugi_work_info"
            val legacy = file(context, MugiProfileStore.OWNER_ID, base)
            for ((key, value) in legacy.all) {
                val id = key.removePrefix("w").takeIf { key.startsWith("w") }?.toLongOrNull() ?: continue
                when (val o = ownerOfBookEntry(l, id)) {
                    is Owner.To -> if (o.profile != MugiProfileStore.OWNER_ID) {
                        (value as? String)?.let { must(file(context, o.profile, base).edit().putString(key, it).commit()) }
                        must(legacy.edit().remove(key).commit())
                    }
                    Owner.Quarantine -> must(legacy.edit().remove(key).commit())
                }
            }
        }
        // Smart Sort's database: rows keyed by book id (manual kinds are your choice; the rest is a cache)
        runCatching {
            val owner = context.getDatabasePath(metadataDbName(MugiProfileStore.OWNER_ID))
            if (!owner.exists()) return@runCatching
            val db = android.database.sqlite.SQLiteDatabase.openDatabase(owner.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
            db.use {
                val rows = ArrayList<Pair<Long, android.content.ContentValues>>()
                it.rawQuery("SELECT * FROM book", null).use { c ->
                    while (c.moveToNext()) {
                        val cv = android.content.ContentValues()
                        android.database.DatabaseUtils.cursorRowToContentValues(c, cv)
                        rows += c.getLong(c.getColumnIndexOrThrow("manga_id")) to cv
                    }
                }
                for ((id, cv) in rows) {
                    val manual = (cv.getAsInteger("manual") ?: 0) == 1
                    when (val o = ownerOfBookEntry(l, id)) {
                        is Owner.To -> if (o.profile != MugiProfileStore.OWNER_ID) {
                            if (manual) quarantine(context).edit().putString("mugi_metadata.db:$id", cv.getAsString("kind") ?: "").let { e -> must(e.commit()) }
                            it.delete("book", "manga_id = ?", arrayOf(id.toString()))
                        }
                        Owner.Quarantine -> {
                            if (manual) must(quarantine(context).edit().putString("mugi_metadata.db:$id", cv.getAsString("kind") ?: "").commit())
                            it.delete("book", "manga_id = ?", arrayOf(id.toString()))
                        }
                    }
                }
            }
        }
    }

    private fun file(context: Context, profile: String, base: String) =
        context.getSharedPreferences(MugiProfileStore.scopedPrefsName(profile, base), Context.MODE_PRIVATE)

    private fun quarantine(context: Context) = context.getSharedPreferences(QUARANTINE, Context.MODE_PRIVATE)

    private fun must(ok: Boolean) { if (!ok) error("could not write profile data") }

    private fun sortStringSetStore(context: Context, l: Lookup, base: String, prefix: String) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, base)
        for ((key, value) in legacy.all) {
            if (!key.startsWith(prefix)) continue
            val mangaId = key.removePrefix(prefix).toLongOrNull() ?: continue
            @Suppress("UNCHECKED_CAST")
            val lines = (value as? Set<String>) ?: continue
            val split = splitLines(l, mangaId, lines)
            var keepHere = emptySet<String>()
            for ((owner, part) in split) {
                when (owner) {
                    is Owner.To -> if (owner.profile == MugiProfileStore.OWNER_ID) {
                        keepHere = part
                    } else {
                        val dest = file(context, owner.profile, base)
                        must(dest.edit().putStringSet(key, dest.getStringSet(key, emptySet()).orEmpty() + part).commit())
                    }
                    Owner.Quarantine -> {
                        val q = quarantine(context)
                        val qk = "$base:$key"
                        must(q.edit().putStringSet(qk, q.getStringSet(qk, emptySet()).orEmpty() + part).commit())
                    }
                }
            }
            if (keepHere.size != lines.size) {
                must(if (keepHere.isEmpty()) legacy.edit().remove(key).commit() else legacy.edit().putStringSet(key, keepHere).commit())
            }
        }
    }

    private fun sortSpots(context: Context, l: Lookup) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, SPOTS)
        for ((key, value) in legacy.all) {
            if (!key.startsWith("last_")) continue
            val mangaId = key.removePrefix("last_").toLongOrNull() ?: continue
            val v = value as? String ?: continue
            val cid = v.substringBefore('|').toLongOrNull()
            val owner = if (cid == null) Owner.Quarantine else ownerOfChapterEntry(l, mangaId, cid)
            moveString(context, legacy, SPOTS, key, v, owner)
        }
    }

    private fun sortReadFrom(context: Context, l: Lookup) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, READ_FROM)
        val altTitles = legacyAltTitles(context)
        for ((key, value) in legacy.all) {
            val mangaId = key.toLongOrNull() ?: continue
            val src = (value as? Long) ?: continue
            val owner = ownerOfReadFrom(l, mangaId, src, altTitles[mangaId to src])
            when (owner) {
                is Owner.To -> if (owner.profile != MugiProfileStore.OWNER_ID) {
                    must(file(context, owner.profile, READ_FROM).edit().putLong(key, src).commit())
                    must(legacy.edit().remove(key).commit())
                }
                Owner.Quarantine -> {
                    must(quarantine(context).edit().putLong("$READ_FROM:$key", src).commit())
                    must(legacy.edit().remove(key).commit())
                }
            }
        }
    }

    private fun sortChapterEnd(context: Context, l: Lookup) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, CHAPTER_END)
        val ids = legacy.getStringSet("not_now", null) ?: return
        val keep = mutableSetOf<String>()
        for (s in ids) {
            val id = s.toLongOrNull()
            when (val owner = if (id == null) Owner.Quarantine else ownerOfBookEntry(l, id)) {
                is Owner.To -> if (owner.profile == MugiProfileStore.OWNER_ID) {
                    keep += s
                } else {
                    val dest = file(context, owner.profile, CHAPTER_END)
                    must(dest.edit().putStringSet("not_now", dest.getStringSet("not_now", emptySet()).orEmpty() + s).commit())
                }
                Owner.Quarantine -> {
                    val q = quarantine(context)
                    must(q.edit().putStringSet("$CHAPTER_END:not_now", q.getStringSet("$CHAPTER_END:not_now", emptySet()).orEmpty() + s).commit())
                }
            }
        }
        if (keep.size != ids.size) must(legacy.edit().putStringSet("not_now", keep).commit())
    }

    private fun moveString(context: Context, legacy: SharedPreferences, base: String, key: String, v: String, owner: Owner) {
        when (owner) {
            is Owner.To -> if (owner.profile != MugiProfileStore.OWNER_ID) {
                must(file(context, owner.profile, base).edit().putString(key, v).commit())
                must(legacy.edit().remove(key).commit())
            }
            Owner.Quarantine -> {
                must(quarantine(context).edit().putString("$base:$key", v).commit())
                must(legacy.edit().remove(key).commit())
            }
        }
    }

    fun jsonLong(json: String, field: String): Long? =
        Regex("\"" + Regex.escape(field) + "\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()

    fun jsonString(json: String, field: String): String? =
        Regex("\"" + Regex.escape(field) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
            ?.replace("\\\"", "\"")?.replace("\\\\", "\\")

    /** Stores whose keys are ids and whose values are JSON strings (download queue, pending deletions). */
    private fun sortJsonKeyedStore(context: Context, l: Lookup, base: String, owner: (String, String) -> Owner) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, base)
        for ((key, value) in legacy.all) {
            val json = value as? String ?: continue
            moveString(context, legacy, base, key, json, owner(key, json))
        }
    }

    private fun sortTrackQueue(context: Context, l: Lookup) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, TRACK_QUEUE)
        for ((key, value) in legacy.all) {
            val v = value as? Float ?: continue
            val id = key.toLongOrNull()
            when (val owner = if (id == null) Owner.Quarantine else ownerOfTrack(l, id)) {
                is Owner.To -> if (owner.profile != MugiProfileStore.OWNER_ID) {
                    must(file(context, owner.profile, TRACK_QUEUE).edit().putFloat(key, v).commit())
                    must(legacy.edit().remove(key).commit())
                }
                Owner.Quarantine -> {
                    must(quarantine(context).edit().putFloat("$TRACK_QUEUE:$key", v).commit())
                    must(legacy.edit().remove(key).commit())
                }
            }
        }
    }

    /** A string set of book ids under [setKey] (upcoming reminders). */
    private fun sortIdSet(context: Context, l: Lookup, base: String, setKey: String) {
        val legacy = file(context, MugiProfileStore.OWNER_ID, base)
        val ids = legacy.getStringSet(setKey, null) ?: return
        val keep = mutableSetOf<String>()
        for (s in ids) {
            val id = s.toLongOrNull()
            when (val owner = if (id == null) Owner.Quarantine else ownerOfBookEntry(l, id)) {
                is Owner.To -> if (owner.profile == MugiProfileStore.OWNER_ID) {
                    keep += s
                } else {
                    val dest = file(context, owner.profile, base)
                    must(dest.edit().putStringSet(setKey, dest.getStringSet(setKey, emptySet()).orEmpty() + s).commit())
                }
                Owner.Quarantine -> {
                    val q = quarantine(context)
                    must(q.edit().putStringSet("$base:$setKey", q.getStringSet("$base:$setKey", emptySet()).orEmpty() + s).commit())
                }
            }
        }
        if (keep.size != ids.size) must(legacy.edit().putStringSet(setKey, keep).commit())
    }

    /** Job state naming books: with only the owner it stays; with other profiles it can't be placed, so it's set aside. */
    private fun sortWholeIfShared(context: Context, l: Lookup, base: String) {
        if (l.profiles().size <= 1) return
        val legacy = file(context, MugiProfileStore.OWNER_ID, base)
        val all = legacy.all
        if (all.isEmpty()) return
        val q = quarantine(context).edit()
        for ((k, v) in all) {
            when (v) {
                is String -> q.putString("$base:$k", v)
                is Long -> q.putLong("$base:$k", v)
                is Int -> q.putInt("$base:$k", v)
                is Boolean -> q.putBoolean("$base:$k", v)
                is Float -> q.putFloat("$base:$k", v)
                is Set<*> -> q.putStringSet("$base:$k", v.filterIsInstance<String>().toSet())
            }
        }
        must(q.commit())
        must(legacy.edit().clear().commit())
    }

    fun md5(s: String): String =
        java.security.MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun coverRoot(context: Context, dir: String): java.io.File =
        runCatching { context.getExternalFilesDir(dir) }.getOrNull() ?: java.io.File(context.filesDir, dir).also { it.mkdirs() }

    /** translations/<book id>/<chapter id>_<lang>.json: moved per chapter to the profile that has it. */
    private fun sortTranslations(context: Context, l: Lookup) {
        val legacy = java.io.File(context.cacheDir, translationsDir(MugiProfileStore.OWNER_ID))
        for (bookDir in legacy.listFiles().orEmpty().filter { it.isDirectory }) {
            val mangaId = bookDir.name.toLongOrNull() ?: continue
            for (f in bookDir.listFiles().orEmpty().filter { it.isFile }) {
                val chapterId = f.name.substringBefore('_').toLongOrNull()
                val owner = if (chapterId == null) Owner.Quarantine else ownerOfChapterEntry(l, mangaId, chapterId)
                if (owner is Owner.To && owner.profile == MugiProfileStore.OWNER_ID) continue
                val root = if (owner is Owner.To) translationsDir(owner.profile) else "translations_set_aside"
                val dest = java.io.File(java.io.File(context.cacheDir, root), bookDir.name).also { it.mkdirs() }
                val to = java.io.File(dest, f.name)
                if (to.exists() || f.renameTo(to)) { if (f.exists() && to.exists()) f.delete() }
            }
        }
    }

    private fun sortCustomCovers(context: Context, l: Lookup) {
        val legacy = coverRoot(context, customCoverDir(MugiProfileStore.OWNER_ID))
        val files = legacy.listFiles().orEmpty().filter { it.isFile }
        if (files.isEmpty()) return
        val hashes = l.profiles().associateWith { p -> l.bookIds(p).map { md5(it.toString()) }.toHashSet() }
        for (f in files) {
            val owners = hashes.filterValues { f.name in it }.keys
            val owner = owners.singleOrNull()
            if (owner == MugiProfileStore.OWNER_ID) continue
            val destDir = if (owner != null) coverRoot(context, customCoverDir(owner)) else coverRoot(context, QUARANTINE_COVERS)
            val dest = java.io.File(destDir, f.name)
            if (!dest.exists()) {
                if (!f.renameTo(dest)) {
                    f.copyTo(dest, overwrite = false)
                    f.delete()
                }
            } else {
                f.delete() // an identical name already moved there in an earlier, interrupted pass
            }
        }
    }

    private fun legacyAltTitles(context: Context): Map<Pair<Long, Long>, String> {
        val f = context.getDatabasePath(altDbName(MugiProfileStore.OWNER_ID))
        if (!f.exists()) return emptyMap()
        return runCatching {
            SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT manga_id, source_id, title FROM alt", null).use { c ->
                    buildMap { while (c.moveToNext()) put(c.getLong(0) to c.getLong(1), c.getString(2).orEmpty()) }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun sortAltDb(context: Context, l: Lookup) {
        val f = context.getDatabasePath(altDbName(MugiProfileStore.OWNER_ID))
        if (!f.exists()) return
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val rows = db.rawQuery("SELECT manga_id, source_id, url, title, added_at, checked_at FROM alt", null).use { c ->
                buildList { while (c.moveToNext()) add(listOf<Any?>(c.getLong(0), c.getLong(1), c.getString(2).orEmpty(), c.getString(3).orEmpty(), c.getLong(4), c.getLong(5))) }
            }
            for (r in rows) {
                val mangaId = r[0] as Long
                val sourceId = r[1] as Long
                val owner = ownerOfAlt(l, mangaId, r[3] as String)
                if (owner is Owner.To && owner.profile == MugiProfileStore.OWNER_ID) continue
                if (owner is Owner.To) {
                    val dest = context.getDatabasePath(altDbName(owner.profile))
                    dest.parentFile?.mkdirs()
                    SQLiteDatabase.openOrCreateDatabase(dest, null).use { d ->
                        d.execSQL("CREATE TABLE IF NOT EXISTS alt (manga_id INTEGER, source_id INTEGER, url TEXT, title TEXT, added_at INTEGER, checked_at INTEGER, PRIMARY KEY(manga_id, source_id))")
                        if (d.version == 0) d.version = 1
                        d.execSQL("INSERT OR IGNORE INTO alt VALUES (?, ?, ?, ?, ?, ?)", r.toTypedArray<Any?>())
                    }
                } else {
                    must(quarantine(context).edit().putString("alt:$mangaId:$sourceId", r.joinToString("\u0001")).commit())
                }
                db.execSQL("DELETE FROM alt WHERE manga_id = ? AND source_id = ?", arrayOf<Any?>(mangaId, sourceId))
            }
        }
    }

    /* ───────── set-aside (quarantined) data: owner-only review and recovery ───────── */

    data class SetAside(
        val id: String,
        /** What kind of data, in plain words. */
        val kind: String,
        /** The content (notes included): only shown after the owner confirms it's them. */
        val detail: String,
        /** False for notes about files left in place, which have nothing to hand over. */
        val recoverable: Boolean,
    )

    private val KIND = mapOf(
        BOOKMARKS to "Page bookmarks and notes",
        SPOTS to "Last chapter read",
        READ_FROM to "Chosen source",
        CHAPTER_END to "Chapter-end choice",
        DOWNLOAD_QUEUE to "Queued download",
        PENDING_DELETE to "Queued deletion (files were kept)",
        TRACK_QUEUE to "Tracker update waiting to be sent",
        UPCOMING to "Upcoming-chapter reminder",
        MIGRATION_JOB to "Unfinished migration job",
        QUICK_MIGRATE_JOB to "Unfinished quick-migrate job",
        "alt" to "Backup source link",
        "download" to "Downloaded book folder",
    )

    /** Kinds that can be handed to a profile; the rest are notes or stale queue/job state. */
    private val RECOVERABLE = setOf(BOOKMARKS, SPOTS, READ_FROM, CHAPTER_END, UPCOMING, TRACK_QUEUE, "alt", "cover")

    /**
     * What's set aside, WITHOUT its content: no note text, titles or links are ever shown (an item
     * may be another profile's Secret Library data). Only the kind and how many entries.
     */
    fun setAside(context: Context): List<SetAside> {
        val out = mutableListOf<SetAside>()
        for ((k, v) in quarantine(context).all) {
            val base = k.substringBefore(':')
            val n = (v as? Set<*>)?.size ?: 1
            out += SetAside(k, KIND[base] ?: base, if (n == 1) "1 entry" else "$n entries", recoverable = base in RECOVERABLE)
        }
        coverRoot(context, QUARANTINE_COVERS).listFiles().orEmpty().filter { it.isFile }.forEach {
            out += SetAside("cover:${it.name}", "Custom cover", "1 image", recoverable = true)
        }
        return out.sortedBy { it.kind }
    }

    /** The book id an item is about, where the key names one. */
    fun bookIdOf(id: String): Long? {
        val base = id.substringBefore(':')
        val key = id.substringAfter(':')
        return when (base) {
            BOOKMARKS -> key.removePrefix("m_").toLongOrNull()
            SPOTS -> key.removePrefix("last_").toLongOrNull()
            READ_FROM -> key.toLongOrNull()
            "alt" -> key.substringBefore(':').toLongOrNull()
            else -> null
        }
    }

    /** Pure rule (tested): who may receive an item about a book that exists in [has] and is private in [privateIn]. */
    fun allowedTargets(has: List<String>, privateIn: Set<String>): List<String> {
        if (has.isEmpty()) return emptyList()
        // if the book is Secret Library in any profile that has it, it may only go where it's private too
        return if (has.any { it in privateIn }) has.filter { it in privateIn } else has
    }

    private fun privateIds(context: Context, profile: String): Set<Long> =
        context.getSharedPreferences(MugiProfileStore.scopedPrefsName(profile, "mugi_vault"), Context.MODE_PRIVATE)
            .getStringSet("private_ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** Profiles an item may be handed to: only those that have its book, never from private to public. */
    fun recoverTargets(context: Context, id: String): List<String> {
        val base = id.substringBefore(':')
        if (base !in RECOVERABLE && !id.startsWith("cover:")) return emptyList()
        val lookup = DbLookup(context)
        try {
            val profiles = lookup.profiles()
            if (id.startsWith("cover:")) {
                val hash = id.removePrefix("cover:")
                val byProfile = profiles.associateWith { p -> lookup.bookIds(p).firstOrNull { md5(it.toString()) == hash } }
                val has = byProfile.filterValues { it != null }.keys.toList()
                return allowedTargets(has, has.filter { p -> byProfile[p]!! in privateIds(context, p) }.toSet())
            }
            val book = bookIdOf(id) ?: return if (base == TRACK_QUEUE) {
                profiles.filter { p -> id.substringAfter(':').toLongOrNull()?.let { lookup.hasTrack(p, it) } == true }
            } else {
                // a set of book ids (chapter-end, reminders): no content, any profile
                profiles
            }
            val has = profiles.filter { lookup.hasBook(it, book) }
            return allowedTargets(has, has.filter { book in privateIds(context, it) }.toSet())
        } finally {
            lookup.close()
        }
    }

    /**
     * Hands one set-aside item to [profile] (merged with what that profile already has; nothing of
     * theirs is overwritten). Returns false, and keeps the item, if it can't be placed.
     */
    fun recover(context: Context, id: String, profile: String): Boolean {
        if (profile !in recoverTargets(context, id)) return false
        return recoverInner(context, id, profile)
    }

    private fun recoverInner(context: Context, id: String, profile: String): Boolean {
      try {
        if (id.startsWith("cover:")) {
            val f = java.io.File(coverRoot(context, QUARANTINE_COVERS), id.removePrefix("cover:"))
            val dest = java.io.File(coverRoot(context, customCoverDir(profile)), f.name)
            if (dest.exists()) return false
            return f.renameTo(dest) || (f.copyTo(dest).exists() && f.delete())
        }
        val q = quarantine(context)
        val v = q.all[id] ?: return false
        val base = id.substringBefore(':')
        if (base !in RECOVERABLE) return false
        if (base == "alt") {
            val r = (v as String).split('\u0001')
            val dest = context.getDatabasePath(altDbName(profile))
            dest.parentFile?.mkdirs()
            SQLiteDatabase.openOrCreateDatabase(dest, null).use { d ->
                d.execSQL("CREATE TABLE IF NOT EXISTS alt (manga_id INTEGER, source_id INTEGER, url TEXT, title TEXT, added_at INTEGER, checked_at INTEGER, PRIMARY KEY(manga_id, source_id))")
                if (d.version == 0) d.version = 1
                d.execSQL("INSERT OR IGNORE INTO alt VALUES (?, ?, ?, ?, ?, ?)", arrayOf<Any?>(r[0].toLong(), r[1].toLong(), r[2], r[3], r.getOrNull(4)?.toLongOrNull() ?: 0L, r.getOrNull(5)?.toLongOrNull() ?: 0L))
            }
            return q.edit().remove(id).commit()
        }
        val key = id.substringAfter(':')
        val dest = file(context, profile, base)
        val e = dest.edit()
        when (v) {
            is Set<*> -> e.putStringSet(key, dest.getStringSet(key, emptySet()).orEmpty() + v.filterIsInstance<String>())
            else -> {
                if (dest.contains(key)) return false
                when (v) {
                    is String -> e.putString(key, v)
                    is Long -> e.putLong(key, v)
                    is Int -> e.putInt(key, v)
                    is Float -> e.putFloat(key, v)
                    is Boolean -> e.putBoolean(key, v)
                    else -> return false
                }
            }
        }
        return e.commit() && q.edit().remove(id).commit()
      } catch (_: Exception) {
        return false
      }
    }

    /**
     * Clears an item that can't be handed over: a note about files left in place, or a stale queue /
     * job entry (no reading data or notes). Files are not touched. Personal data can't be dismissed.
     */
    fun dismissNote(context: Context, id: String): Boolean {
        val base = id.substringBefore(':')
        if (base in RECOVERABLE || id.startsWith("cover:")) return false
        return quarantine(context).edit().remove(id).commit()
    }

    /** Reads every profile's library database (read-only), one connection each. */
    private class DbLookup(private val context: Context) : Lookup, AutoCloseable {
        private val dbs = HashMap<String, SQLiteDatabase?>()
        private val ids = MugiProfileStore.profiles(context).map { it.id }

        override fun profiles() = ids

        private fun db(p: String): SQLiteDatabase? = dbs.getOrPut(p) {
            val f = context.getDatabasePath(MugiProfileStore.databaseName(p))
            if (!f.exists()) null else runCatching { SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()
        }

        override fun hasBook(profile: String, mangaId: Long) =
            db(profile)?.rawQuery("SELECT 1 FROM mangas WHERE _id = ?", arrayOf(mangaId.toString()))?.use { it.moveToFirst() } == true

        override fun chapterIn(profile: String, mangaId: Long, chapterId: Long) =
            db(profile)?.rawQuery("SELECT 1 FROM chapters WHERE _id = ? AND manga_id = ?", arrayOf(chapterId.toString(), mangaId.toString()))
                ?.use { it.moveToFirst() } == true

        override fun titleOf(profile: String, mangaId: Long): String? =
            db(profile)?.rawQuery("SELECT title FROM mangas WHERE _id = ?", arrayOf(mangaId.toString()))
                ?.use { if (it.moveToFirst()) it.getString(0) else null }

        override fun sourceOf(profile: String, mangaId: Long): Long? =
            db(profile)?.rawQuery("SELECT source FROM mangas WHERE _id = ?", arrayOf(mangaId.toString()))
                ?.use { if (it.moveToFirst()) it.getLong(0) else null }

        override fun hasTrack(profile: String, trackId: Long) =
            db(profile)?.rawQuery("SELECT 1 FROM manga_sync WHERE _id = ?", arrayOf(trackId.toString()))?.use { it.moveToFirst() } == true

        private val bookIdCache = HashMap<String, List<Long>>()
        override fun bookIds(profile: String): List<Long> = bookIdCache.getOrPut(profile) {
            db(profile)?.rawQuery("SELECT _id FROM mangas", null)?.use { c ->
                buildList { while (c.moveToNext()) add(c.getLong(0)) }
            }.orEmpty()
        }

        override fun close() { dbs.values.forEach { runCatching { it?.close() } } }
    }
}
