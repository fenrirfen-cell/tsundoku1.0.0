package mihon.domain.source.interactor

import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.source.Source
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.source.models.RemoteMangaUpdate
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.repository.ChapterRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.service.SourceManager

class UpdateMangaFromRemote(
    private val sourceManager: SourceManager,
    private val chapterRepository: ChapterRepository,
    private val mangaRepository: MangaRepository,
    private val syncChaptersWithSource: SyncChaptersWithSource,
    private val updateManga: UpdateManga,
    private val coverCache: CoverCache,
    private val libraryPreferences: LibraryPreferences,
    private val downloadManager: DownloadManager,
) {
    suspend operator fun invoke(
        manga: Manga,
        fetchDetails: Boolean = false,
        fetchChapters: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
        onLibraryCacheUpdate: ((Long, (Manga) -> Manga) -> Unit)? = null,
    ): Result<RemoteMangaUpdate> {
        val source = sourceManager.getOrStub(manga.source)
        return invoke(
            source = source,
            manga = manga,
            fetchDetails = fetchDetails,
            fetchChapters = fetchChapters,
            manualFetch = manualFetch,
            onLibraryCacheUpdate = onLibraryCacheUpdate,
        )
    }

    suspend operator fun invoke(
        source: Source,
        manga: Manga,
        fetchDetails: Boolean = false,
        fetchChapters: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
        forceRefresh: Boolean = false,
        onLibraryCacheUpdate: ((Long, (Manga) -> Manga) -> Unit)? = null,
    ): Result<RemoteMangaUpdate> {
        return try {
            val chapters = if (forceRefresh) {
                emptyList()
            } else {
                chapterRepository.getChapterByMangaId(manga.id).sortedBy { it.sourceOrder }
            }
            val existing = chapters.map(Chapter::toSChapter)
            val hasBackups = fetchChapters && eu.kanade.tachiyomi.data.library.MugiAltSources.backups(manga.id).isNotEmpty()
            val update = withIOContext {
                val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
                try {
                    // a source that just failed or was too slow is skipped for a while (books with a backup)
                    if (hasBackups && alts.isDown(source.id)) throw Exception("${source.name} isn't loading right now")
                    val call: suspend () -> eu.kanade.tachiyomi.source.model.SMangaUpdate = {
                        // one question at a time for a book, and this one goes before a card's
                        eu.kanade.tachiyomi.source.MugiAskBook.one(source.id, manga.url, front = true) {
                            source.getMangaUpdate(
                                manga = manga.toSManga(),
                                // the main source only ever sees its own chapters
                                chapters = existing.filterNot { alts.isAlt(it.url) },
                                fetchDetails = fetchDetails,
                                fetchChapters = fetchChapters,
                            )
                        }
                    }
                    // with a backup, don't wait forever for a slow main source
                    val u = if (hasBackups) {
                        kotlinx.coroutines.withTimeoutOrNull(alts.SLOW_MS) { call() } ?: run {
                            alts.markDown(source.id)
                            throw Exception("${source.name} is too slow right now")
                        }
                    } else {
                        call()
                    }
                    alts.markOk(source.id)
                    u
                } catch (e: Exception) {
                    if (e is CancellationException || !hasBackups) throw e
                    alts.markDown(source.id)
                    // MugiVerse: the main source failed: keep your chapters and fill in from a backup source
                    val list = eu.kanade.tachiyomi.data.library.MugiAltSources.chapterList(manga, null, existing, background = !manualFetch) ?: throw e
                    eu.kanade.tachiyomi.source.model.SMangaUpdate(manga.toSManga(), list)
                }
            }.let { u ->
                // MugiVerse: a book with backup sources keeps their chapters (and, in the background,
                // picks up chapters the main source doesn't have yet). No backups: unchanged.
                if (!hasBackups || u.chapters.any { eu.kanade.tachiyomi.data.library.MugiAltSources.isAlt(it.url) }) u
                else {
                    val list = withIOContext { eu.kanade.tachiyomi.data.library.MugiAltSources.chapterList(manga, u.chapters, existing, background = !manualFetch) }
                    if (list == null || list === u.chapters) u else eu.kanade.tachiyomi.source.model.SMangaUpdate(u.manga, list)
                }
            }
            if (fetchDetails) {
                updateManga.awaitUpdateFromSource(
                    manga,
                    update.manga,
                    manualFetch,
                    coverCache,
                    libraryPreferences,
                    downloadManager,
                    onLibraryCacheUpdate,
                )
            }
            val newChapters = if (fetchChapters) {
                syncChaptersWithSource.await(
                    rawSourceChapters = update.chapters,
                    manga = manga,
                    source = source,
                    manualFetch = manualFetch,
                    fetchWindow = fetchWindow,
                )
            } else {
                emptyList()
            }
            val updatedManga = mangaRepository.getMangaById(manga.id)

            Result.success(RemoteMangaUpdate(manga = updatedManga, newChapters = newChapters))
        } catch (e: CancellationException) {
            // Must propagate, not be swallowed as a per-manga failure - CancellationException is
            // a RuntimeException and would otherwise match catch(Exception) below, breaking the
            // enclosing coroutineScope's structured concurrency on cancellation.
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.failure(e)
        } catch (e: LinkageError) {
            // Outdated/incompatible extensions throw LinkageError subtypes (NoClassDefFoundError,
            // NoSuchMethodError, AbstractMethodError, IncompatibleClassChangeError) rather than
            // Exception - e.g. an old extension still calling a JS-engine class the app no longer
            // bundles. Catching only Exception let one such extension crash the whole app
            // (library update, migration, etc.) instead of failing just this manga. LinkageError
            // specifically, not Throwable/Error: JVM-fatal errors like OutOfMemoryError must still
            // propagate instead of being swallowed mid-batch with the process limping along.
            logcat(LogPriority.ERROR, e)
            Result.failure(e)
        }
    }
}
