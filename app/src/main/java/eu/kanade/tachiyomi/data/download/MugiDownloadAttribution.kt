package eu.kanade.tachiyomi.data.download

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.provider.DocumentsContract
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.mugi.MugiProfileData
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import kotlinx.coroutines.flow.first
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.storage.service.StorageManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/**
 * MugiVerse: downloads are already kept apart per profile (the owner in "downloads", every other
 * profile in "profiles/p-<id>/downloads"; see StorageManager). For about a day after profiles
 * arrived (Dec 2–3) that wasn't so, and another profile's downloads may sit in the owner's folder.
 *
 * Once, at start-up: a book folder in the owner's downloads that matches a book in exactly one
 * OTHER profile (and none in the owner's) is moved into that profile's folder. Folders the owner
 * also has, or nobody has, stay exactly where they are. A folder that can't be moved, or would
 * collide, is left in place and listed for the owner in "Unassigned data". Nothing is deleted.
 */
object MugiDownloadAttribution {
    private const val STATE = "mugi_profile_data"
    private const val DONE = "downloads_v1"

    /** Pure decision (tested): who a "source/book" folder in the owner's downloads belongs to. */
    sealed interface Fate {
        data object Stay : Fate
        data class MoveTo(val profile: String) : Fate
        data object Shared : Fate
    }

    fun fate(folderKey: String, claims: Map<String, Set<String>>): Fate {
        val owners = claims.filterValues { folderKey in it }.keys
        return when {
            owners.isEmpty() || MugiProfileStore.OWNER_ID in owners -> Fate.Stay
            owners.size == 1 -> Fate.MoveTo(owners.single())
            else -> Fate.Shared
        }
    }

    suspend fun runOnce(context: Context) {
        val state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
        if (state.getBoolean(DONE, false)) return
        val profiles = MugiProfileStore.profiles(context).map { it.id }
        if (profiles.size <= 1) {
            state.edit().putBoolean(DONE, true).apply()
            return
        }
        val sources = Injekt.get<SourceManager>()
        sources.isInitialized.first { it }
        val provider = Injekt.get<DownloadProvider>()
        val storage = Injekt.get<StorageManager>()
        val root = storage.getOwnerDownloadsDirectory() ?: return

        val claims = profiles.associateWith { p ->
            val f = context.getDatabasePath(MugiProfileStore.databaseName(p))
            if (!f.exists()) return@associateWith emptySet()
            runCatching {
                SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    db.rawQuery("SELECT source, title FROM mangas", null).use { c ->
                        buildSet {
                            while (c.moveToNext()) {
                                val src = runCatching { provider.getSourceDirName(sources.getOrStub(c.getLong(0))) }.getOrNull() ?: continue
                                add(src + "/" + provider.getMangaDirName(c.getString(1).orEmpty()))
                            }
                        }
                    }
                }
            }.getOrDefault(emptySet())
        }

        var moved = 0
        val q = context.getSharedPreferences(MugiProfileData.QUARANTINE, Context.MODE_PRIVATE)
        try {
            for (srcDir in root.listFiles().orEmpty().filter { it.isDirectory }) {
                for (bookDir in srcDir.listFiles().orEmpty().filter { it.isDirectory }) {
                    val key = "${srcDir.name}/${bookDir.name}"
                    when (val fate = fate(key, claims)) {
                        Fate.Stay -> Unit
                        Fate.Shared -> q.edit().putString("download:$key", "in the owner's downloads; more than one profile has this book").commit()
                        is Fate.MoveTo -> {
                            val destSource = storage.getProfileDownloadsDirectory("p-${fate.profile}")
                                ?.let { d -> val n = srcDir.name ?: return@let null; d.findFile(n) ?: d.createDirectory(n) }
                            val ok = destSource != null && destSource.findFile(bookDir.name!!) == null && move(context, bookDir, srcDir, destSource)
                            if (ok) moved++ else q.edit().putString("download:$key", "belongs to profile ${fate.profile}; couldn't be moved, left in place").commit()
                        }
                    }
                }
            }
            state.edit().putBoolean(DONE, true).commit()
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e) { "Sorting old downloads stopped; it will retry on the next start" }
        }
        if (moved > 0) runCatching { Injekt.get<DownloadCache>().invalidateCache() }
    }

    private fun move(context: Context, dir: UniFile, fromParent: UniFile, toParent: UniFile): Boolean = runCatching {
        if (dir.uri.scheme == "file") {
            val src = File(dir.uri.path!!)
            src.renameTo(File(File(toParent.uri.path!!), src.name))
        } else {
            DocumentsContract.moveDocument(context.contentResolver, dir.uri, fromParent.uri, toParent.uri) != null
        }
    }.getOrDefault(false)
}
