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
    const val UI = "fenrir_ui"
    const val MODE_MEMORY = "mugi_mode_memory"
    const val RATINGS = "fenrir_ratings"
    const val SOURCE_ORDER = "mugi_source_order"
    const val VAULT_UI = "fenrir_vault"

    const val QUARANTINE = "mugi_profile_quarantine"
    private const val STATE = "mugi_profile_data"
    private const val DONE = "attributed_v1"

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
        if (state.getBoolean(DONE, false)) return
        val lookup = DbLookup(context)
        try {
            sortStringSetStore(context, lookup, BOOKMARKS, "m_")
            sortSpots(context, lookup)
            sortReadFrom(context, lookup)
            sortChapterEnd(context, lookup)
            sortAltDb(context, lookup)
            state.edit().putBoolean(DONE, true).commit()
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Profile data attribution stopped; it will retry on the next start" }
        } finally {
            lookup.close()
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

        override fun close() { dbs.values.forEach { runCatching { it?.close() } } }
    }
}
