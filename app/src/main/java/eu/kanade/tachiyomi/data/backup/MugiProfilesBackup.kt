package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import uy.kohesive.injekt.api.get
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

    data class Part(
        val profileId: String,
        val name: String,
        val colorHex: String,
        val kind: String,
        val takenAt: Long,
        val entry: String?,
        /** The profile was PIN-protected (only this yes/no is kept; never the PIN or its hash). */
        val hadPin: Boolean = false,
    )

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
            hadPin = p.hasPin,
        )
    }

    fun encodeManifest(parts: List<Part>): String = parts.joinToString("\n") { p ->
        listOf(p.profileId, p.name, p.colorHex, p.kind, p.takenAt.toString(), p.entry.orEmpty(), if (p.hadPin) "locked" else "")
            .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
    }

    fun decodeManifest(text: String): List<Part> = text.lines().filter { it.isNotBlank() }.mapNotNull { l ->
        val f = l.split('\t')
        if (f.size < 6) null else Part(f[0], f[1], f[2], f[3], f[4].toLongOrNull() ?: 0L, f[5].ifBlank { null }, f.getOrNull(6) == "locked")
    }

    /** Creates the bundle at [out]. Returns the parts actually included. */
    suspend fun create(context: Context, out: Uri): List<Part> {
        require(MugiProfileStore.activeId(context) == MugiProfileStore.OWNER_ID) { "Only the owner can back up all profiles." }
        val plan = plan(context)
        val fresh = File(context.cacheDir, "mugi-active-${System.nanoTime()}.tachibk").also { it.createNewFile() }
        try {
            BackupCreator(context, isAutoBackup = false).backup(fresh.toUri(), BackupOptions())
            val included = mutableListOf<Part>()
            // built completely in a temporary file first: a failure never replaces a good file you chose
            val tempZip = File(context.cacheDir, "mugi-profiles-${System.nanoTime()}.part")
            ZipOutputStream(tempZip.outputStream()).use { zip ->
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
            try {
                val stream = context.contentResolver.openOutputStream(out, "wt") ?: error("Couldn't open the file to write.")
                stream.use { o -> tempZip.inputStream().use { it.copyTo(o) } }
            } finally {
                tempZip.delete()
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

    /**
     * Which profile on this phone each part goes to (pure, tested): the owner's part to the owner; the same profile id
     * (ids are random and never reused); a profile the owner explicitly chose in the preview ([chosen]: part id → local
     * profile id); otherwise a NEW profile. A matching name alone never decides — two people can share a name, and
     * restoring into the wrong one would mix their libraries.
     */
    fun mapTo(parts: List<Part>, local: List<Pair<String, String>>, chosen: Map<String, String> = emptyMap()): Map<String, String?> = parts.associate { p ->
        p.profileId to when {
            p.kind == MugiProfileStore.Kind.OWNER.name -> MugiProfileStore.OWNER_ID
            local.any { it.first == p.profileId } -> p.profileId
            else -> chosen[p.profileId]?.takeIf { c -> c != MugiProfileStore.OWNER_ID && local.any { it.first == c } && chosen.values.count { it == c } == 1 }
        }
    }

    /** Same-name profiles on this phone, offered in the preview as an explicit choice (never used on their own). */
    fun nameMatches(parts: List<Part>, local: List<Pair<String, String>>): Map<String, String> = parts
        .filter { p -> p.kind != MugiProfileStore.Kind.OWNER.name && local.none { it.first == p.profileId } }
        .mapNotNull { p -> local.firstOrNull { it.first != MugiProfileStore.OWNER_ID && it.second.trim().equals(p.name.trim(), ignoreCase = true) }?.let { p.profileId to it.first } }
        .toMap()

    /** A new profile's name: "(restored)" added when a profile with the same name exists here, so they can't be confused. */
    fun newName(name: String, local: List<Pair<String, String>>): String =
        if (local.any { it.second.trim().equals(name.trim(), ignoreCase = true) }) "${name.trim()} (restored)".take(24) else name

    /**
     * Restores the bundle: the active profile now, the others the next time they're opened.
     * Returns a line per profile for the person.
     */
    fun restore(context: Context, uri: Uri, chosen: Map<String, String> = emptyMap()): List<String> {
        require(MugiProfileStore.activeId(context) == MugiProfileStore.OWNER_ID) { "Only the owner can restore all profiles." }
        val parts = read(context, uri)
        val local = MugiProfileStore.profiles(context).map { it.id to it.name }
        val target = mapTo(parts, local, chosen).toMutableMap()
        val lines = mutableListOf<String>()
        for (p in parts) {
            if (target[p.profileId] == null) {
                val kind = runCatching { MugiProfileStore.Kind.valueOf(p.kind) }.getOrDefault(MugiProfileStore.Kind.ADULT)
                    .takeIf { it != MugiProfileStore.Kind.OWNER } ?: MugiProfileStore.Kind.ADULT
                target[p.profileId] = MugiProfileStore.create(context, newName(p.name, local), p.colorHex, kind).id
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
                // a profile that had a PIN gets its library back only after it has a PIN again
                val locked = mustWaitForPin(part.hadPin, MugiProfileStore.profiles(context).firstOrNull { it.id == to }?.hasPin == true)
                val f = File(dir, if (locked) "$to.needs-pin" else "$to.tachibk")
                f.outputStream().use { zip.copyTo(it) }
                lines += "${part.name}: " + when {
                    locked -> "had a PIN: set a PIN for this profile (Profiles), then open it to finish restoring"
                    to == MugiProfileStore.activeId(context) -> "restoring now"
                    else -> "restores when that profile is next opened"
                }
            }
        }
        startStagedRestore(context)
        return lines
    }

    /**
     * At start-up (and after a bundle restore): restores a part kept aside for the active profile.
     * A restore that was interrupted (the part is still there, nothing is running) starts again;
     * restoring is safe to repeat (books are matched by link, history keeps the larger values).
     */
    fun startStagedRestore(context: Context) {
        val dir = File(context.filesDir, STAGED)
        val active = MugiProfileStore.activeId(context)
        if (BackupRestoreJob.isRunning(context)) return
        val needsPin = File(dir, "$active.needs-pin")
        if (needsPin.exists() && MugiProfileStore.profiles(context).firstOrNull { it.id == active }?.hasPin == true) {
            needsPin.renameTo(File(dir, "$active.tachibk"))
        }
        val waiting = File(dir, "$active.tachibk")
        val started = File(dir, "$active.started")
        if (waiting.exists()) {
            if (started.exists()) started.delete() // an older part is replaced by the newer one
            if (!waiting.renameTo(started)) return
        }
        if (started.exists()) BackupRestoreJob.start(context, Uri.fromFile(started), RestoreOptions())
    }

    const val OUTDATED_MS = 7L * 24 * 3_600_000

    enum class Freshness { FRESH, OUTDATED, MISSING }

    /** Pure rule (tested). */
    fun freshness(takenAt: Long, hasPart: Boolean, now: Long): Freshness = when {
        !hasPart || takenAt <= 0 -> Freshness.MISSING
        now - takenAt > OUTDATED_MS -> Freshness.OUTDATED
        else -> Freshness.FRESH
    }

    /**
     * A library can only be read while its profile is open (reading another profile's database from
     * this one would mix their data), so other profiles can't be backed up from here. Instead the owner
     * can ask each of them to back itself up, privately into its own folder, the next time it's opened.
     */
    fun requestRefresh(context: Context, profileIds: Collection<String>) {
        val st = context.getSharedPreferences("mugi_profile_data", Context.MODE_PRIVATE)
        st.edit().putStringSet("backup_on_open", st.getStringSet("backup_on_open", emptySet()).orEmpty() + profileIds).commit()
    }

    fun refreshRequested(context: Context): Set<String> =
        context.getSharedPreferences("mugi_profile_data", Context.MODE_PRIVATE).getStringSet("backup_on_open", emptySet()).orEmpty()

    /** At start-up: if the owner asked, this profile backs itself up into its own automatic-backup folder. */
    suspend fun refreshIfRequested(context: Context) {
        val active = MugiProfileStore.activeId(context)
        if (active !in refreshRequested(context)) return
        val dir = uy.kohesive.injekt.Injekt.get<tachiyomi.domain.storage.service.StorageManager>().getAutomaticBackupsDirectory() ?: return
        val location = BackupCreator(context, isAutoBackup = true).backup(dir.uri, BackupOptions())
        recordBackup(context, location)
        val st = context.getSharedPreferences("mugi_profile_data", Context.MODE_PRIVATE)
        st.edit().putStringSet("backup_on_open", st.getStringSet("backup_on_open", emptySet()).orEmpty() - active).commit()
    }

    /** Pure rule (tested): a part from a PIN-protected profile waits until its profile here has a PIN. */
    fun mustWaitForPin(hadPin: Boolean, hasPinHere: Boolean): Boolean = hadPin && !hasPinHere

    /** Called by the restore job when a restore finished without error. */
    fun restoreFinished(context: Context, uri: Uri) {
        val f = uri.path?.let(::File) ?: return
        if (uri.scheme == "file" && f.parentFile?.name == STAGED && f.name.endsWith(".started")) f.delete()
    }
}
