package eu.kanade.tachiyomi.mugi

import android.content.Context
import com.hippo.unifile.UniFile
import tachiyomi.domain.storage.service.StorageManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Data a removed profile left on the phone: its downloads and automatic backups (in the storage folder, profiles/p-<id>)
 * and its private app files (settings, database). Removing a profile keeps them on purpose (nothing is lost by
 * accident); this lets the OWNER see how much there is and free it, one removed profile at a time.
 * - Owner only, after the screen lock (and the MugiVerse PIN if set) — checked by the panel.
 * - Only ids in the retired list: never an existing profile, never the owner, never the running profile.
 * - Contents are never listed (titles could be another person's Secret Library): only kinds and sizes.
 */
object MugiRetainedData {

    data class Retained(val profileId: String, val downloadsBytes: Long, val backupsBytes: Long, val appFiles: Int) {
        val empty: Boolean get() = downloadsBytes == 0L && backupsBytes == 0L && appFiles == 0
    }

    /** Pure (tested): may this id's data be freed from the running profile? */
    fun mayFree(id: String, active: String, retired: Set<String>, existing: Set<String>): Boolean =
        active == MugiProfileStore.OWNER_ID && id != MugiProfileStore.OWNER_ID && id != active && id in retired && id !in existing

    private fun size(f: UniFile?): Long {
        if (f == null || !f.exists()) return 0
        if (!f.isDirectory) return f.length().coerceAtLeast(0)
        return f.listFiles().orEmpty().sumOf { size(it) }
    }

    /** The removed profile's own app files (shared_prefs `*_p_<id>.xml`, its database and per-profile file names). */
    private fun appFiles(context: Context, id: String): List<java.io.File> {
        val dataDir = context.filesDir.parentFile ?: return emptyList()
        val prefs = java.io.File(dataDir, "shared_prefs").listFiles().orEmpty().filter { it.name.endsWith("_p_$id.xml") }
        val dbs = java.io.File(dataDir, "databases").listFiles().orEmpty().filter { it.name.contains("-p-$id") || it.name.contains("_p_$id") }
        val files = context.filesDir.listFiles().orEmpty().filter { it.name.contains("_p_$id") }
        val companion = listOf(java.io.File(context.filesDir, "mugi_companion/$id")).filter { it.exists() }
        return prefs + dbs + files + companion
    }

    private fun deleteTree(f: UniFile) {
        if (f.isDirectory) f.listFiles().orEmpty().forEach(::deleteTree)
        f.delete()
    }

    fun list(context: Context): List<Retained> {
        if (MugiProfileStore.activeId(context) != MugiProfileStore.OWNER_ID) return emptyList()
        val existing = MugiProfileStore.profiles(context).map { it.id }.toSet()
        val storage = runCatching { Injekt.get<StorageManager>() }.getOrNull()
        return MugiProfileStore.retiredIds(context).filter { it !in existing }.sorted().map { id ->
            val folder = storage?.findProfileFolder("p-$id")
            Retained(id, size(folder?.findFile("downloads")), size(folder?.findFile("autobackup")), appFiles(context, id).size)
        }.filter { !it.empty }
    }

    /** Frees one removed profile's kept data. Returns false (nothing touched) when the rules don't allow it. */
    fun free(context: Context, id: String): Boolean {
        val active = MugiProfileStore.activeId(context)
        val existing = MugiProfileStore.profiles(context).map { it.id }.toSet()
        if (!mayFree(id, active, MugiProfileStore.retiredIds(context), existing)) return false
        runCatching { Injekt.get<StorageManager>().findProfileFolder("p-$id")?.let(::deleteTree) }
        appFiles(context, id).forEach { f -> runCatching { if (f.isDirectory) f.deleteRecursively() else f.delete() } }
        return true
    }
}
