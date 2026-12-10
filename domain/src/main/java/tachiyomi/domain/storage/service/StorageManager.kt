package tachiyomi.domain.storage.service

import android.content.Context
import androidx.core.net.toUri
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.util.storage.DiskUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn

class StorageManager(
    private val context: Context,
    storagePreferences: StoragePreferences,
) {

    companion object {
        /** Folder name of the running MugiVerse profile (null for the owner, who keeps "downloads"). */
        @Volatile
        var profileFolder: String? = null
    }

    private val scope = CoroutineScope(Dispatchers.IO)

    private var baseDir: UniFile? = getBaseDir(storagePreferences.baseStorageDirectory.get())

    private val _changes: Channel<Unit> = Channel(Channel.UNLIMITED)
    val changes = _changes.receiveAsFlow()
        .shareIn(scope, SharingStarted.Lazily, 1)

    init {
        storagePreferences.baseStorageDirectory.changes()
            .drop(1)
            .distinctUntilChanged()
            .onEach { uri ->
                baseDir = getBaseDir(uri)
                baseDir?.let { parent ->
                    getOrCreateDirectory(parent, AUTOMATIC_BACKUPS_PATH)
                    getOrCreateDirectory(parent, LOCAL_SOURCE_PATH)
                    getOrCreateDirectory(parent, LOCAL_NOVEL_SOURCE_PATH).also {
                        DiskUtil.createNoMediaFile(it, context)
                    }
                    getOrCreateDirectory(parent, LNREADER_PLUGINS_PATH).also {
                        DiskUtil.createNoMediaFile(it, context)
                    }
                    getOrCreateDirectory(parent, FONTS_PATH)
                    getOrCreateDirectory(parent, TRANSLATIONS_PATH)
                    getOrCreateDirectory(parent, DOWNLOADS_PATH).also {
                        DiskUtil.createNoMediaFile(it, context)
                    }
                }
                _changes.send(Unit)
            }
            .launchIn(scope)
    }

    private fun getBaseDir(uri: String): UniFile? {
        return UniFile.fromUri(context, uri.toUri())
            .takeIf { it?.exists() == true }
    }

    private fun getOrCreateDirectory(parent: UniFile?, name: String): UniFile? {
        parent ?: return null
        val existing = parent.findFile(name)
        if (existing?.isDirectory == true) return existing
        return parent.createDirectory(name)
    }

    fun getAutomaticBackupsDirectory(): UniFile? {
        // MugiVerse profiles: each profile's automatic backups stay with that profile
        val folder = profileFolder ?: return getOrCreateDirectory(baseDir, AUTOMATIC_BACKUPS_PATH)
        val profiles = getOrCreateDirectory(baseDir, PROFILES_PATH) ?: return null
        return getOrCreateDirectory(getOrCreateDirectory(profiles, folder), AUTOMATIC_BACKUPS_PATH)?.also {
            DiskUtil.createNoMediaFile(it, context)
        }
    }

    /** The owner's (original) downloads folder, for the one-time sorting of old downloads. */
    fun getOwnerDownloadsDirectory(): UniFile? = getOrCreateDirectory(baseDir, DOWNLOADS_PATH)

    /** Another profile's downloads folder (created if needed), for the one-time sorting of old downloads. */
    fun getProfileDownloadsDirectory(profileFolderName: String): UniFile? {
        val profiles = getOrCreateDirectory(baseDir, PROFILES_PATH) ?: return null
        return getOrCreateDirectory(getOrCreateDirectory(profiles, profileFolderName), DOWNLOADS_PATH)?.also {
            DiskUtil.createNoMediaFile(it, context)
        }
    }

    /** A profile's folder ("p-<id>") under profiles/, if it exists (never created here). */
    fun findProfileFolder(profileFolderName: String): UniFile? =
        baseDir?.findFile(PROFILES_PATH)?.takeIf { it.isDirectory }?.findFile(profileFolderName)?.takeIf { it.isDirectory }

    fun getDownloadsDirectory(): UniFile? {
        // MugiVerse profiles: each profile other than the owner keeps its downloads in its own folder
        val folder = profileFolder ?: return getOrCreateDirectory(baseDir, DOWNLOADS_PATH)
        // .nomedia at the top of profiles/: gallery and media apps don't index any profile's pages, covers or backups
        val profiles = getOrCreateDirectory(baseDir, PROFILES_PATH)?.also { DiskUtil.createNoMediaFile(it, context) } ?: return null
        return getOrCreateDirectory(getOrCreateDirectory(profiles, folder), DOWNLOADS_PATH)?.also {
            DiskUtil.createNoMediaFile(it, context)
        }
    }

    fun getLocalSourceDirectory(): UniFile? {
        return getOrCreateDirectory(baseDir, LOCAL_SOURCE_PATH)
    }

    fun getLocalNovelSourceDirectory(): UniFile? {
        return getOrCreateDirectory(baseDir, LOCAL_NOVEL_SOURCE_PATH)
    }

    fun getLNReaderPluginsDirectory(): UniFile? {
        // MugiVerse profiles: each profile other than the owner has its own novel plugin list
        val folder = profileFolder ?: return getOrCreateDirectory(baseDir, LNREADER_PLUGINS_PATH)
        val profiles = getOrCreateDirectory(baseDir, PROFILES_PATH) ?: return null
        return getOrCreateDirectory(getOrCreateDirectory(profiles, folder), LNREADER_PLUGINS_PATH)
    }

    fun getFontsDirectory(): UniFile? {
        return getOrCreateDirectory(baseDir, FONTS_PATH)
    }

    fun getTranslationsDirectory(): UniFile? {
        return getOrCreateDirectory(baseDir, TRANSLATIONS_PATH)
    }

    fun getMassImportDirectory(): UniFile? {
        return getOrCreateDirectory(baseDir, MASS_IMPORT_PATH)
    }

    fun getQuotesDirectory(): UniFile? {
        return getOrCreateDirectory(baseDir, QUOTES_PATH)
    }
}

private const val AUTOMATIC_BACKUPS_PATH = "autobackup"
private const val DOWNLOADS_PATH = "downloads"
private const val PROFILES_PATH = "profiles"
private const val LOCAL_SOURCE_PATH = "local"
private const val LOCAL_NOVEL_SOURCE_PATH = "localnovels"
private const val LNREADER_PLUGINS_PATH = "lnreader_plugins"
private const val FONTS_PATH = "fonts"
private const val TRANSLATIONS_PATH = "translations"
private const val MASS_IMPORT_PATH = "mass_import"
private const val QUOTES_PATH = "quotes"
