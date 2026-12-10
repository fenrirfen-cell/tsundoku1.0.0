package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.net.Uri
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.create.creators.MangaBackupCreator
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.restore.restorers.MangaRestorer
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.serialization.protobuf.ProtoBuf
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * MugiVerse: the optional encrypted backup of the active profile's Secret Library.
 *
 * Only private books go in (with chapters, reading history, trackers, categories by name, page
 * bookmarks and notes), sealed by [MugiSecretBox] with a separate backup password. Ordinary
 * backups never contain them.
 *
 * Restore never shows a private book in the regular Library, not even for a moment: each book is
 * first created empty and outside the library, flagged private (written to disk), and only then
 * filled with its chapters and history and added to the library. If the flag can't be saved, that
 * book is left out of the library and reported. A book whose link matches one already in the
 * regular Library is skipped (merging would expose its reading). Running a restore again after an
 * interruption completes it; nothing is duplicated.
 */
object MugiSecretBackup {

    data class RestoreResult(val restored: Int, val skipped: List<String>, val failed: List<String>)

    private val parser: ProtoBuf by lazy { Injekt.get() }

    /** Writes the encrypted backup to [uri]; returns how many books it holds. */
    suspend fun create(context: Context, uri: Uri, password: CharArray): Int {
        try {
            val getManga = Injekt.get<GetManga>()
            Vault.ensureLoaded()
            val books = Vault.privateIds.value
                .mapNotNull { getManga.await(it) }
                .filter { it.favorite }
            val entries = MangaBackupCreator()(books, BackupOptions())
            // category names, so books go back into folders you still have (none are created)
            val categories = eu.kanade.tachiyomi.data.backup.create.creators.CategoriesBackupCreator()()
            val plain = ByteArrayOutputStream().use { bos ->
                GZIPOutputStream(bos).use { it.write(parser.encodeToByteArray(Backup.serializer(), Backup(entries, categories))) }
                bos.toByteArray()
            }
            val sealed = MugiSecretBox.seal(plain, password)
            plain.fill(0)
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file to write.")
            out.use { it.write(sealed) }
            return entries.size
        } finally {
            password.fill('\u0000')
        }
    }

    /** Reads and checks the file; throws [MugiSecretBox.WrongPasswordOrDamaged] or [MugiSecretBox.NotASecretBackup]. */
    fun read(context: Context, uri: Uri, password: CharArray): Backup {
        try {
            val blob = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open the file.")
            val plain = MugiSecretBox.open(blob, password)
            val proto = GZIPInputStream(ByteArrayInputStream(plain)).use { it.readBytes() }
            plain.fill(0)
            return parser.decodeFromByteArray(Backup.serializer(), proto)
        } finally {
            password.fill('\u0000')
        }
    }

    private fun clone(bm: eu.kanade.tachiyomi.data.backup.models.BackupManga) = parser.decodeFromByteArray(
        eu.kanade.tachiyomi.data.backup.models.BackupManga.serializer(),
        parser.encodeToByteArray(eu.kanade.tachiyomi.data.backup.models.BackupManga.serializer(), bm),
    )

    suspend fun restore(context: Context, backup: Backup): RestoreResult {
        val books = backup.backupManga
        val backupCategories = backup.backupCategories
        val restorer = MangaRestorer()
        val byUrl = Injekt.get<GetMangaByUrlAndSourceId>()
        val updateManga = Injekt.get<UpdateManga>()
        var restored = 0
        val skipped = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (bm in books) {
            try {
                val existing = byUrl.await(bm.url, bm.source)
                if (existing != null && existing.favorite && !Vault.isPrivate(existing.id)) {
                    skipped += "${bm.title}: already in your regular Library (not merged, to keep it private)"
                    continue
                }
                // 1. an empty record outside the library, to get its id
                val shellId = existing?.id ?: restorer.restore(
                    clone(bm).apply {
                        chapters = emptyList(); history = emptyList(); tracking = emptyList(); categories = emptyList(); favorite = false
                    },
                    emptyList(),
                )
                // 2. private before anything about it is visible
                if (!Vault.isPrivate(shellId) && !Vault.addNow(listOf(shellId))) {
                    failed += "${bm.title}: couldn't be kept private, so it wasn't restored"
                    continue
                }
                // 3. chapters, history, trackers and categories, still outside the library
                val id = restorer.restore(clone(bm).apply { favorite = false }, backupCategories)
                if (id != shellId && !Vault.isPrivate(id) && !Vault.addNow(listOf(id))) {
                    failed += "${bm.title}: couldn't be kept private, so it wasn't restored"
                    continue
                }
                runCatching { MugiBackupData.restore(context, id, bm) }
                // 4. into the library (hidden there as a Secret Library book)
                if (bm.favorite) updateManga.awaitUpdateFavorite(id, true)
                restored++
            } catch (e: Exception) {
                failed += "${bm.title}: ${e.message ?: "error"}"
            }
        }
        return RestoreResult(restored, skipped, failed)
    }
}
