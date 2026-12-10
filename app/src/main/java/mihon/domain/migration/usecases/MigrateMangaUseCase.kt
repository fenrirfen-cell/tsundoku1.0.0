package mihon.domain.migration.usecases

import android.app.Application
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.hasCustomCover
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.track.EnhancedTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.source.SourceTrackerDispatcher
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.migration.MigrationAlignment
import mihon.domain.migration.MugiMigrationCarry
import mihon.domain.migration.models.MigrationFlag
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.model.MigrationWrite
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.interactor.InsertTrack
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Clock

/** A migration that did not happen. The original book is unchanged. */
class MigrationException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What the person sees before confirming a migration. */
data class MigrationPreview(
    val current: Manga,
    val target: Manga,
    val currentSourceName: String,
    val targetSourceName: String,
    val oldChapterCount: Int,
    val newChapterCount: Int,
    val alignment: MigrationAlignment.Result,
    /** The book is in the Secret Library; the replacement will be too. */
    val isPrivate: Boolean,
    /** The replacement is already a Secret Library book. */
    val targetIsPrivate: Boolean,
    /** Set when the migration must not happen (the reason, in plain words). */
    val blockedReason: String?,
    val historyEntries: Int,
    val bookmarkNotes: Int,
    val hasDownloads: Boolean,
)

/** A finished migration; [warnings] are the parts that didn't fully work (the book itself moved). */
data class MigrationOutcome(val targetId: Long, val warnings: List<String>)

/**
 * MugiVerse safe migration. [preview] lines up the chapters first; [invoke] then commits:
 *  1. Secret Library: a private book's replacement is flagged private (written to disk) before it
 *     can appear anywhere. If that can't be done, or the replacement is already a regular library
 *     book, the migration is refused.
 *  2. Database: chapters (read, bookmarks, novel position where safe), reading history, categories,
 *     trackers and the library flags of both books change in one transaction: all or nothing.
 *  3. Personal data outside the database (page bookmarks and notes, backup sources, last spot) is
 *     copied through a journal that resumes after an interruption.
 *  4. Downloads of the original are deleted only when [invoke] is told so explicitly.
 * Errors are thrown as [MigrationException], never swallowed.
 */
class MigrateMangaUseCase(
    private val sourcePreferences: SourcePreferences,
    private val trackerManager: TrackerManager,
    private val sourceManager: SourceManager,
    private val downloadManager: DownloadManager,
    @Suppress("unused") private val updateManga: UpdateManga,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    @Suppress("unused") private val updateChapter: UpdateChapter,
    private val getCategories: GetCategories,
    @Suppress("unused") private val setMangaCategories: SetMangaCategories,
    private val getTracks: GetTracks,
    @Suppress("unused") private val insertTrack: InsertTrack,
    private val coverCache: CoverCache,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
) {
    private val enhancedServices by lazy { trackerManager.trackers.filterIsInstance<EnhancedTracker>() }

    private val sourceTrackerDispatcher: SourceTrackerDispatcher by lazy { Injekt.get() }
    private val trackPreferences: TrackPreferences by lazy { Injekt.get() }
    private val getMangaInteractor: GetManga by lazy { Injekt.get() }
    private val mangaRepository: MangaRepository by lazy { Injekt.get() }
    private val getHistory: GetHistory by lazy { Injekt.get() }
    private val app: Application by lazy { Injekt.get() }

    private fun Chapter.toAlign() = MigrationAlignment.Ch(
        id = id,
        number = if (isRecognizedNumber) chapterNumber else -1.0,
        name = name,
        read = read,
        bookmark = bookmark,
        lastPageRead = lastPageRead,
        dateFetch = dateFetch,
    )

    /** Why this migration must not happen, or null. No side effects. */
    suspend fun privacyBlock(current: Manga, target: Manga): String? {
        if (!Vault.isPrivate(current.id)) return null
        val fresh = getMangaInteractor.await(target.id) ?: target
        val d = mihon.domain.migration.MigrationPrivacy.decide(true, fresh.favorite, Vault.isPrivate(target.id))
        if (d == mihon.domain.migration.MigrationPrivacy.Decision.Refuse) {
            return "\"${current.title}\" is in your Secret Library, and the replacement is already in your regular " +
                "Library. Migrating would show it there, so it was not migrated. Make the replacement private first."
        }
        return null
    }

    /** Refreshes the replacement's chapters and lines them up with the original's. */
    suspend fun preview(current: Manga, target: Manga): MigrationPreview {
        val targetSource = sourceManager.get(target.source)
            ?: throw MigrationException("The replacement's source isn't installed.")
        try {
            updateMangaFromRemote(target, fetchChapters = true).getOrThrow()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            throw MigrationException("Couldn't load the replacement's chapters: ${e.message ?: e.javaClass.simpleName}", e)
        }
        val fresh = getMangaInteractor.await(target.id) ?: target
        val oldCh = getChaptersByMangaId.await(current.id)
        val newCh = getChaptersByMangaId.await(target.id)
        val alignment = MigrationAlignment.align(oldCh.map { it.toAlign() }, newCh.map { it.toAlign() }, novel = current.isNovel)
        val bookmarkNotes = runCatching {
            eu.kanade.tachiyomi.mugi.MugiProfileData.prefs(app, eu.kanade.tachiyomi.mugi.MugiProfileData.BOOKMARKS)
                .getStringSet("m_${current.id}", emptySet()).orEmpty().size
        }.getOrDefault(0)
        val currentSource = sourceManager.get(current.source)
        return MigrationPreview(
            current = current,
            target = fresh,
            currentSourceName = currentSource?.name ?: "Source not installed",
            targetSourceName = targetSource.name,
            oldChapterCount = oldCh.size,
            newChapterCount = newCh.size,
            alignment = alignment,
            isPrivate = Vault.isPrivate(current.id),
            targetIsPrivate = Vault.isPrivate(target.id),
            blockedReason = privacyBlock(current, fresh),
            historyEntries = runCatching { getHistory.await(current.id).size }.getOrDefault(0),
            bookmarkNotes = bookmarkNotes,
            hasDownloads = currentSource != null && runCatching { downloadManager.getDownloadCount(current) > 0 }.getOrDefault(false),
        )
    }

    /**
     * Migrates [current] to [target]. Pass the [preview] the person confirmed (otherwise one is made
     * now). Throws [MigrationException] when nothing was changed.
     */
    suspend operator fun invoke(
        current: Manga,
        target: Manga,
        replace: Boolean,
        deleteDownloads: Boolean = false,
        preview: MigrationPreview? = null,
    ): MigrationOutcome {
        runCatching { MugiMigrationCarry.resumePending(app) }
        val targetSource = sourceManager.get(target.source)
            ?: throw MigrationException("The replacement's source isn't installed.")
        val currentSource = sourceManager.get(current.source)
        val flags = sourcePreferences.migrationFlags.get()
        val p = preview ?: preview(current, target)
        // check again at commit time (the library may have changed since the preview)
        (privacyBlock(current, target) ?: p.blockedReason)?.let { throw MigrationException(it) }

        // 1. Secret Library: hide the replacement before it can join any list
        val wasPrivate = Vault.isPrivate(current.id)
        val newlyFlagged = wasPrivate && !Vault.isPrivate(target.id)
        if (newlyFlagged && !Vault.addNow(listOf(target.id))) {
            throw MigrationException("Couldn't keep \"${current.title}\" private, so it was not migrated.")
        }

        val warnings = mutableListOf<String>()
        try {
            val a = p.alignment
            val chapterUpdates = if (MigrationFlag.CHAPTER in flags) {
                a.transfers.mapNotNull { t ->
                    val u = ChapterUpdate(
                        id = t.newId,
                        read = true.takeIf { t.read },
                        bookmark = true.takeIf { t.bookmark },
                        lastPageRead = t.progress,
                        dateFetch = t.dateFetch?.takeIf { it > 0 },
                    )
                    u.takeIf { it.read != null || it.bookmark != null || it.lastPageRead != null || it.dateFetch != null }
                }
            } else {
                emptyList()
            }

            // reading history follows the matched chapters (newest time kept, reading time added up)
            val history = if (MigrationFlag.CHAPTER in flags) {
                val targetHistory = getHistory.await(target.id).associate { it.chapterId to (it.readAt?.time ?: 0L) }
                val targetDuration = getHistory.await(target.id).associate { it.chapterId to it.readDuration }
                getHistory.await(current.id)
                    .mapNotNull { h -> a.historyMap[h.chapterId]?.let { it to h } }
                    .groupBy({ it.first }, { it.second })
                    .map { (newId, hs) ->
                        MigrationWrite.HistoryWrite(
                            chapterId = newId,
                            readAt = maxOf(hs.maxOf { it.readAt?.time ?: 0L }, targetHistory[newId] ?: 0L),
                            // the history upsert ADDS this, so only what's missing is added: running the
                            // same migration again after an interruption doesn't count reading time twice
                            timeRead = (hs.sumOf { it.readDuration } - (targetDuration[newId] ?: 0L)).coerceAtLeast(0L),
                        )
                    }
                    .filter { it.readAt > 0 }
            } else {
                emptyList()
            }

            val categoryIds = if (MigrationFlag.CATEGORY in flags) getCategories.await(current.id).map { it.id } else null

            // trackers (an enhanced tracker re-binds to the new source; that may need the network)
            val tracks = getTracks.await(current.id).mapNotNull { track ->
                val updated = track.copy(mangaId = target.id)
                val service = enhancedServices.firstOrNull { it.isTrackFrom(updated, current, currentSource) }
                if (service == null) {
                    updated
                } else {
                    try {
                        service.migrateTrack(updated, target, targetSource)
                    } catch (e: Throwable) {
                        if (e is CancellationException) throw e
                        warnings += "Tracker ${(service as? eu.kanade.tachiyomi.data.track.Tracker)?.name ?: ""} couldn't be moved: ${e.message ?: "unknown error"}"
                        null
                    }
                }
            }

            val mangaUpdates = listOfNotNull(
                MangaUpdate(id = current.id, favorite = false, dateAdded = 0).takeIf { replace },
                MangaUpdate(
                    id = target.id,
                    favorite = true,
                    chapterFlags = current.chapterFlags,
                    viewerFlags = current.viewerFlags,
                    dateAdded = if (replace) current.dateAdded else Clock.System.now().toEpochMilliseconds(),
                    notes = if (MigrationFlag.NOTES in flags) current.notes else null,
                ),
            )

            // 2. everything in the library database, in one transaction
            mangaRepository.applyMigration(
                MigrationWrite(
                    chapterUpdates = chapterUpdates,
                    history = history,
                    categoryIds = categoryIds,
                    targetId = target.id,
                    tracks = tracks,
                    clearHistoryOfMangaId = current.id.takeIf { replace && history.isNotEmpty() },
                    mangaUpdates = mangaUpdates,
                ),
            )
        } catch (e: Throwable) {
            val nowFavorite = if (newlyFlagged) runCatching { getMangaInteractor.await(target.id)?.favorite }.getOrNull() else null
            // the replacement never joined the library: its private flag can go again
            if (mihon.domain.migration.MigrationPrivacy.removeFlagAfterFailure(newlyFlagged, nowFavorite)) {
                Vault.removeNow(listOf(target.id))
            }
            if (e is CancellationException) throw e
            if (e is MigrationException) throw e
            logcat(LogPriority.ERROR, e) { "Migration failed; nothing was changed" }
            throw MigrationException("Migration failed and nothing was changed: ${e.message ?: e.javaClass.simpleName}", e)
        }

        // 3. personal data outside the database (journaled; resumes if interrupted)
        try {
            MugiMigrationCarry.run(
                app,
                MugiMigrationCarry.Job(
                    oldId = current.id,
                    newId = target.id,
                    replace = replace,
                    chapters = p.alignment.historyMap,
                    positionSafe = p.alignment.positionSafe,
                    newSource = target.source,
                    oldSource = current.source,
                    oldUrl = current.url,
                    oldTitle = current.title,
                ),
            )
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            warnings += "Bookmarks and backup sources will finish moving the next time the app starts."
            logcat(LogPriority.ERROR, e) { "Migration carry interrupted; journaled" }
        }

        // 4. only what the person explicitly asked for
        if (deleteDownloads && currentSource != null) {
            runCatching { downloadManager.deleteManga(current, currentSource) }
                .onFailure { warnings += "The original's downloads couldn't be deleted." }
        }
        if (MigrationFlag.CUSTOM_COVER in flags && current.hasCustomCover()) {
            runCatching { coverCache.setCustomCoverToCache(target, coverCache.getCustomCoverFile(current.id).inputStream()) }
                .onFailure { warnings += "The custom cover couldn't be copied." }
        }
        if (trackPreferences.migrationTriggersSourceTracker.get()) {
            try {
                val freshTarget = getMangaInteractor.await(target.id)
                if (freshTarget != null) {
                    sourceTrackerDispatcher.notifyFavorited(freshTarget)
                    if (MigrationFlag.CHAPTER in flags) {
                        val read = getChaptersByMangaId.await(target.id).filter { it.read }
                        if (read.isNotEmpty()) sourceTrackerDispatcher.notifyChaptersRead(freshTarget, read)
                    }
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                warnings += "The source's own tracker wasn't updated."
            }
        }
        return MigrationOutcome(target.id, warnings)
    }
}
