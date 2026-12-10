package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * MugiVerse: the optional backup of several profiles in one file (owner only).
 *
 * It holds each profile's ORDINARY backup (no Secret Library books: those only ever go in the
 * separate encrypted backup) plus a manifest with each profile's name, colour and kind. Never in it:
 * PINs or their hashes, the owner recovery code, Friends or tracker credentials, Debrid keys.
 *
 * Each profile's library can only be read while that profile is active, so the active profile is
 * backed up fresh, and every other profile contributes the newest backup it made itself (automatic
 * or manual). The preview shows how old each part is.
 *
 * Restore puts every part into its own profile: the active profile's part is restored at once, the
 * others are kept aside (app-private) and restored the next time that profile is opened. A profile
 * that doesn't exist on this phone is created, without a PIN. Restoring adds to a profile's library;
 * it never removes anything.
 */
object MugiProfilesBackup {
    private const val META = "mugi_backup_meta"
    private const val MANIFEST = "mugiverse-profiles.txt"
    private const val STAGED = "mugi_staged_restore"
    const val EXTENSION = "mugiprofiles"

    data class Part(val profileId: String, val name: String, val colorHex: String, val kind: String, val takenAt: Long, val entry: String?)

    /** Called after every ordinary backup the active profile makes. */
    fun recordBackup(context: Context, location: String) {
        context.getSharedPreferences(MugiProfileStore.scopedPrefsName(context, META), Context.MODE_PRIVATE).edit()
            .putString("last_uri", location).putLong("last_at", System.currentTimeMillis()).commit()
    }

    private fun meta(context: Context, profileId: String) =
        context.getSharedPreferences(MugiProfileStore.scopedPrefsName(profileId, META), Context.MODE_PRIVATE)

    /** What a new bundle would contain right now (for the preview). */
    fun plan(context: Context): List<Part> = MugiProfileStore.profiles(context).map { p ->
        val active = p.id == MugiProfileStore.activeId(context)
        val m = meta(context, p.id)
        Part(
            p.id, p.name, p.colorHex, p.kind.name,
            takenAt = if (active) System.currentTimeMillis() else m.getLong("last_at", 0L),
            entry = if (active || m.getString("last_uri", null) != null) "profile-${p.id}.tachibk" else null,
        )
    }

    fun encodeManifest(parts: List<Part>): String = parts.joinToString("\n") { p ->
        listOf(p.profileId, p.name, p.colorHex, p.kind, p.takenAt.toString(), p.entry.orEmpty())
            .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
    }

    fun decodeManifest(text: String): List<Part> = text.lines().filter { it.isNotBlank() }.mapNotNull { l ->
        val f = l.split('\t')
        if (f.size < 6) null else Part(f[0], f[1], f[2], f[3], f[4].toLongOrNull() ?: 0L, f[5].ifBlank { null })
    }

    /** Creates the bundle at [out]. Returns the parts actually included. */
    suspend fun create(context: Context, out: Uri): List<Part> {
        require(MugiProfileStore.activeId(context) == MugiProfileStore.OWNER_ID) { "Only the owner can back up all profiles." }
        val plan = plan(context)
        val fresh = File(context.cacheDir, "mugi-active-${System.nanoTime()}.tachibk").also { it.createNewFile() }
        try {
            BackupCreator(context, isAutoBackup = false).backup(fresh.toUri(), BackupOptions())
            val included = mutableListOf<Part>()
            val stream = context.contentResolver.openOutputStream(out, "wt") ?: error("Couldn't open the file to write.")
            ZipOutputStream(stream).use { zip ->
                for (p in plan) {
                    val name = p.entry ?: continue
                    val input = if (p.profileId == MugiProfileStore.activeId(context)) {
                        fresh.inputStream()
                    } else {
                        meta(context, p.profileId).getString("last_uri", null)
                            ?.let { runCatching { context.contentResolver.openInputStream(it.toUri()) }.getOrNull() }
                    } ?: continue
                    zip.putNextEntry(ZipEntry(name))
                    input.use { it.copyTo(zip) }
                    zip.closeEntry()
                    included += p
                }
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(encodeManifest(included).toByteArray())
                zip.closeEntry()
            }
            return included
        } finally {
            fresh.delete()
        }
    }

    /** Reads the manifest of a bundle (nothing is changed). */
    fun read(context: Context, uri: Uri): List<Part> {
        val stream = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file.")
        ZipInputStream(stream).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.name == MANIFEST) return decodeManifest(zip.readBytes().decodeToString())
            }
        }
        error("This isn't a MugiVerse all-profiles backup.")
    }

    /** Which profile on this phone each part goes to: same id, else same name, else a new profile. */
    fun mapTo(parts: List<Part>, local: List<Pair<String, String>>): Map<String, String?> = parts.associate { p ->
        p.profileId to when {
            p.kind == MugiProfileStore.Kind.OWNER.name -> MugiProfileStore.OWNER_ID
            local.any { it.first == p.profileId } -> p.profileId
            else -> local.firstOrNull { it.second.equals(p.name, ignoreCase = true) && it.first != MugiProfileStore.OWNER_ID }?.first
        }
    }

    /**
     * Restores the bundle: the active profile now, the others the next time they're opened.
     * Returns a line per profile for the person.
     */
    fun restore(context: Context, uri: Uri): List<String> {
        require(MugiProfileStore.activeId(context) == MugiProfileStore.OWNER_ID) { "Only the owner can restore all profiles." }
        val parts = read(context, uri)
        val local = MugiProfileStore.profiles(context).map { it.id to it.name }
        val target = mapTo(parts, local).toMutableMap()
        val lines = mutableListOf<String>()
        for (p in parts) {
            if (target[p.profileId] == null) {
                val kind = runCatching { MugiProfileStore.Kind.valueOf(p.kind) }.getOrDefault(MugiProfileStore.Kind.ADULT)
                    .takeIf { it != MugiProfileStore.Kind.OWNER } ?: MugiProfileStore.Kind.ADULT
                target[p.profileId] = MugiProfileStore.create(context, p.name, p.colorHex, kind).id
                lines += "${p.name}: new profile created (no PIN: set one in Profiles)"
            }
        }
        val dir = File(context.filesDir, STAGED).also { it.mkdirs() }
        val stream = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file.")
        ZipInputStream(stream).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val part = parts.firstOrNull { it.entry == e.name } ?: continue
                val to = target[part.profileId] ?: continue
                val f = File(dir, "$to.tachibk")
                f.outputStream().use { zip.copyTo(it) }
                lines += "${part.name}: ${if (to == MugiProfileStore.activeId(context)) "restoring now" else "restores when that profile is next opened"}"
            }
        }
        startStagedRestore(context)
        return lines
    }

    /** At start-up (and after a bundle restore): restores a part kept aside for the active profile. */
    fun startStagedRestore(context: Context) {
        val dir = File(context.filesDir, STAGED)
        val active = MugiProfileStore.activeId(context)
        // a part whose restore was started earlier is removed once that restore has finished
        File(dir, "$active.started").takeIf { it.exists() && !BackupRestoreJob.isRunning(context) }?.delete()
        val f = File(dir, "$active.tachibk")
        if (!f.exists() || BackupRestoreJob.isRunning(context)) return
        val started = File(dir, "$active.started")
        if (!f.renameTo(started)) return
        BackupRestoreJob.start(context, Uri.fromFile(started), RestoreOptions())
    }
}
