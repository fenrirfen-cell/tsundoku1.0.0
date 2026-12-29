package eu.kanade.tachiyomi.data.backup

import android.content.Context
import eu.kanade.presentation.manga.FenrirPageBookmarks
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupMugiPageMark
import eu.kanade.tachiyomi.data.backup.models.BackupMugiStore
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.FloatPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.IntPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.LongPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import eu.kanade.tachiyomi.data.library.MugiAltSources
import eu.kanade.tachiyomi.mugi.MugiProfileData
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: the personal data that lives outside the library database, in the active profile's
 * ordinary backup: page bookmarks and notes, the last chapter you were in, the backup source you
 * read from, chapter-end choices, and MugiVerse's own look and Smart Collection settings.
 *
 * Kept by chapter link (ids change after a restore). Never included: Secret Library books (the
 * creator leaves them out), PINs, recovery codes, Friends credentials, tracker tokens or Debrid keys
 * (none of these live in the stores below; [SETTINGS_STORES] is an allow-list).
 */
object MugiBackupData {

    /** Settings files copied whole (allow-list). Book-specific keys are handled per book instead. */
    val SETTINGS_STORES = listOf(
        MugiProfileData.UI,
        MugiProfileData.COLLECTIONS,
        MugiProfileData.SOURCE_ORDER,
        MugiProfileData.VAULT_UI,
        // the rows and tabs of your Home
        "mugi_home",
    )

    /** Keys never copied from those files. */
    private val SKIP_KEY = Regex("""(?i).*(pin|password|secret|token|recovery|credential|debrid|apikey|api_key).*""")

    fun toBackup(values: Map<String, *>): List<BackupPreference> = values.mapNotNull { (k, v) ->
        if (SKIP_KEY.matches(k)) return@mapNotNull null
        val pv = when (v) {
            is Int -> IntPreferenceValue(v)
            is Long -> LongPreferenceValue(v)
            is Float -> FloatPreferenceValue(v)
            is String -> StringPreferenceValue(v)
            is Boolean -> BooleanPreferenceValue(v)
            is Set<*> -> StringSetPreferenceValue(v.filterIsInstance<String>().toSet())
            else -> return@mapNotNull null
        }
        BackupPreference(k, pv)
    }

    fun settings(context: Context): List<BackupMugiStore> = SETTINGS_STORES.mapNotNull { base ->
        val values = toBackup(MugiProfileData.prefs(context, base).all)
        if (values.isEmpty()) null else BackupMugiStore(base, values)
    }

    fun restoreSettings(context: Context, stores: List<BackupMugiStore>) {
        for (store in stores) {
            if (store.name !in SETTINGS_STORES) continue
            val e = MugiProfileData.prefs(context, store.name).edit()
            for (p in store.values) {
                if (SKIP_KEY.matches(p.key)) continue
                when (val v = p.value) {
                    is IntPreferenceValue -> e.putInt(p.key, v.value)
                    is LongPreferenceValue -> e.putLong(p.key, v.value)
                    is FloatPreferenceValue -> e.putFloat(p.key, v.value)
                    is StringPreferenceValue -> e.putString(p.key, v.value)
                    is BooleanPreferenceValue -> e.putBoolean(p.key, v.value)
                    is StringSetPreferenceValue -> e.putStringSet(p.key, v.value)
                }
            }
            e.commit()
        }
    }

    /** Adds the book's personal data to its backup entry. */
    suspend fun fill(context: Context, mangaId: Long, bm: BackupManga) {
        val marks = MugiProfileData.prefs(context, MugiProfileData.BOOKMARKS).getStringSet("m_$mangaId", emptySet()).orEmpty()
        val spot = MugiProfileData.prefs(context, MugiProfileData.SPOTS).getString("last_$mangaId", null)
        if (marks.isNotEmpty() || spot != null) {
            val urls = Injekt.get<GetChaptersByMangaId>().await(mangaId).associate { it.id to it.url }
            bm.mugiPageMarks = marks.mapNotNull { line ->
                val p = line.split('|', limit = 4)
                val url = p.getOrNull(0)?.toLongOrNull()?.let { urls[it] } ?: return@mapNotNull null
                BackupMugiPageMark(url, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrNull(2)?.toLongOrNull() ?: 0L, p.getOrElse(3) { "" })
            }
            bm.mugiLastChapterUrl = spot?.substringBefore('|')?.toLongOrNull()?.let { urls[it] }
        }
        bm.mugiDropped = eu.kanade.tachiyomi.data.library.MugiDropped.of(bm.source, bm.url)?.let { eu.kanade.tachiyomi.data.library.MugiDropped.encode(it) }
        bm.mugiReadFromSource = MugiAltSources.readFrom(mangaId)
        bm.mugiChapterEndNotNow = MugiProfileData.prefs(context, MugiProfileData.CHAPTER_END)
            .getStringSet("not_now", emptySet()).orEmpty().contains(mangaId.toString())
    }

    /** Puts a restored book's personal data back (merged with what's already there). */
    suspend fun restore(context: Context, mangaId: Long, bm: BackupManga) {
        bm.mugiDropped?.let { eu.kanade.tachiyomi.data.library.MugiDropped.decode(it) }?.let { m ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                // what you said on this phone stays
                if (eu.kanade.tachiyomi.data.library.MugiDropped.of(bm.source, bm.url) == null) eu.kanade.tachiyomi.data.library.MugiDropped.set(bm.source, bm.url, m)
            }
        }
        if (bm.mugiPageMarks.isEmpty() && bm.mugiLastChapterUrl == null && bm.mugiReadFromSource == null && !bm.mugiChapterEndNotNow) return
        val ids = Injekt.get<GetChaptersByMangaId>().await(mangaId).associate { it.url to it.id }
        if (bm.mugiPageMarks.isNotEmpty()) {
            val prefs = MugiProfileData.prefs(context, MugiProfileData.BOOKMARKS)
            val existing = prefs.getStringSet("m_$mangaId", emptySet()).orEmpty()
            val have = existing.map { it.split('|').take(2) }.toSet()
            val add = bm.mugiPageMarks.mapNotNull { m ->
                val id = ids[m.chapterUrl] ?: return@mapNotNull null
                "$id|${m.page}|${m.at}|${m.note}".takeIf { listOf(id.toString(), m.page.toString()) !in have }
            }
            if (add.isNotEmpty()) {
                prefs.edit().putStringSet("m_$mangaId", existing + add).commit()
                FenrirPageBookmarks.version.value++
            }
        }
        bm.mugiLastChapterUrl?.let { ids[it] }?.let { cid ->
            val spots = MugiProfileData.prefs(context, MugiProfileData.SPOTS)
            if (!spots.contains("last_$mangaId")) spots.edit().putString("last_$mangaId", "$cid|${System.currentTimeMillis()}").commit()
        }
        bm.mugiReadFromSource?.let { if (MugiAltSources.readFrom(mangaId) == null) MugiAltSources.setReadFrom(mangaId, it) }
        if (bm.mugiChapterEndNotNow) {
            val ce = MugiProfileData.prefs(context, MugiProfileData.CHAPTER_END)
            ce.edit().putStringSet("not_now", ce.getStringSet("not_now", emptySet()).orEmpty() + mangaId.toString()).commit()
        }
    }
}
