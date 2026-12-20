package eu.kanade.tachiyomi.ui.reader.loader

import eu.kanade.domain.chapter.model.toDbChapter
import eu.kanade.tachiyomi.data.database.models.toDomainChapter
import android.content.Context
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelPageLoader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import mihon.core.archive.archiveReader
import mihon.core.archive.epubReader
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.source.local.LocalNovelSource
import tachiyomi.source.local.LocalSource
import kotlinx.coroutines.launch
import tachiyomi.source.local.io.Format
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Loader used to retrieve the [PageLoader] for a given chapter.
 */
class ChapterLoader(
    private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val manga: Manga,
    private val source: Source,
    private val jsPluginManager: JsPluginManager = Injekt.get(),
    private val sourceManager: tachiyomi.domain.source.service.SourceManager = Injekt.get(),
    private val preview: Boolean = false,
) {

    /**
     * Assigns the chapter's page loader and loads the its pages. Returns immediately if the chapter
     * is already loaded.
     */
    suspend fun loadChapter(
        chapter: ReaderChapter,
        forceFromSource: Boolean = false,
        previewSourceId: Long? = null,
        previewPageIndex: Int? = null,
    ) {
        if (!forceFromSource && previewSourceId == null && chapterIsReady(chapter)) return

        chapter.state = ReaderChapter.State.Loading
        withIOContext {
            val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
            val sourceChoice = alts.readFrom(manga.id) ?: previewSourceId
            val encodedBackup = alts.sourceFor(chapter.chapter.url)
            val hasAutoBackup = sourceChoice == null && !forceFromSource &&
                !alts.isAlt(chapter.chapter.url) && alts.backups(manga.id).isNotEmpty() &&
                source !is LocalSource && source !is LocalNovelSource
            val downloaded = !forceFromSource && (sourceChoice != null || hasAutoBackup) && isDownloaded(chapter)
            val canRace = hasAutoBackup && !downloaded
            try {
                if (!downloaded && sourceChoice != null && encodedBackup?.id != sourceChoice) {
                    // owner Dec 20: a chapter your picked source doesn't have opens from another of the book's
                    // sources (the main source, or the backup that listed it) instead of stopping with an error
                    val pickedName = runCatching { Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(sourceChoice)?.name }.getOrNull() ?: "Your picked source"
                    if (sourceChoice != manga.source) {
                        val selected = fromBackup(chapter, sourceChoice)
                        if (selected != null) {
                            setLoaded(chapter, selected)
                            return@withIOContext
                        }
                        alts.noteFallback(context, pickedName, chapter.chapter.name)
                        // owner Dec 20: a backup missing the chapter you're reading is taken out of the picks (flagged,
                        // Auto skips it, back to Auto); the daily re-check brings it back if it gets the chapter
                        alts.setBroken(manga.id, sourceChoice, true)
                        alts.setReadFrom(manga.id, null)
                    } else if (alts.isAlt(chapter.chapter.url)) {
                        alts.noteFallback(context, pickedName, chapter.chapter.name)
                    }
                }

                if (canRace) {
                    val winner = raceAuto(chapter, previewPageIndex ?: chapter.chapter.last_page_read)
                        ?: error("No selected reading source could load ${chapter.chapter.name}.")
                    setLoaded(chapter, winner)
                    return@withIOContext
                }

                val loaded = loadPages(getPageLoader(chapter, forceFromSource), chapter)
                    ?: error(context.stringResource(MR.strings.page_list_empty_error))
                setLoaded(chapter, loaded)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                chapter.state = ReaderChapter.State.Error(e)
                throw e
            }
        }
    }

    private data class LoadedPages(val loader: PageLoader, val pages: List<eu.kanade.tachiyomi.ui.reader.model.ReaderPage>)

    internal fun sourceIdFor(loader: PageLoader?): Long? = when (loader) {
        is HttpPageLoader -> loader.sourceId
        is LocalNovelPageLoader -> loader.sourceId
        else -> null
    }

    private fun setLoaded(chapter: ReaderChapter, result: LoadedPages) {
        chapter.pageLoader = result.loader
        if (!chapter.chapter.read) chapter.requestedPage = chapter.chapter.last_page_read
        if (!preview) sourceIdFor(result.loader)?.let { id ->
            val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
            runCatching {
                if (id != manga.source || alts.backups(manga.id).isNotEmpty()) alts.noteServed(manga.id, id)
                if (id != manga.source) sourceManager.get(id)?.let { alts.noteReadFrom(context, it.name) }
            }
        }
        chapter.state = ReaderChapter.State.Loaded(result.pages)
    }

    private suspend fun loadPages(loader: PageLoader, chapter: ReaderChapter, verifyPage: Int? = null): LoadedPages? {
        var keepLoader = false
        try {
            val pages = loader.getPages().onEach { it.chapter = chapter }
            if (pages.isEmpty()) return null
            if (verifyPage != null && !isReadable(loader, pages[verifyPage.coerceIn(0, pages.lastIndex)])) return null
            keepLoader = true
            return LoadedPages(loader, pages)
        } finally {
            if (!keepLoader) loader.recycle()
        }
    }

    /**
     * Checks [chapter] to be loaded based on present pages and loader in addition to state.
     */
    private fun chapterIsReady(chapter: ReaderChapter): Boolean {
        return chapter.state is ReaderChapter.State.Loaded && chapter.pageLoader != null
    }

    private fun isDownloaded(chapter: ReaderChapter): Boolean = runCatching {
        downloadManager.isChapterDownloaded(chapter.chapter.name, chapter.chapter.scanlator, chapter.chapter.url, manga.title, manga.source, skipCache = true)
    }.getOrDefault(false)

    /** A source only wins once the requested page or novel text can be shown. */
    private suspend fun isReadable(
        loader: PageLoader,
        page: eu.kanade.tachiyomi.ui.reader.model.ReaderPage,
    ): Boolean = kotlinx.coroutines.coroutineScope {
        if (source.isNovelSource) {
            return@coroutineScope withTimeoutOrNull(7_000L) {
                NovelPageLoader.awaitPageText("MugiAuto", page, loader, 8_000L, this@coroutineScope)
            } == true
        }
        if (page.stream != null) return@coroutineScope true
        val loading = launch { loader.loadPage(page) }
        try {
            withTimeoutOrNull(7_000L) {
                page.statusFlow.first { it is Page.State.Error || it == Page.State.Ready || page.stream != null }
            }
            page.stream != null
        } finally {
            loading.cancel()
        }
    }

    private suspend fun raceAuto(chapter: ReaderChapter, pageIndex: Int): LoadedPages? = kotlinx.coroutines.coroutineScope {
        val results = kotlinx.coroutines.channels.Channel<Pair<MugiAutoRace.Winner, LoadedPages?>>(
            capacity = 2,
            onUndeliveredElement = { (_, result) -> result?.loader?.recycle() },
        )
        val main = launch {
            results.send(MugiAutoRace.Winner.MAIN to attempt { loadPages(getPageLoader(chapter), chapter, verifyPage = pageIndex) })
        }
        val backup = launch {
            results.send(MugiAutoRace.Winner.BACKUP to attempt { fromBackup(chapter, verifyPage = pageIndex) })
        }
        var selected: LoadedPages? = null
        var handedOff = false
        try {
            val (source, first) = results.receive()
            selected = first
            if (first == null) {
                selected = results.receive().second
            } else if (source == MugiAutoRace.Winner.BACKUP) {
                val preferred = kotlinx.coroutines.withTimeoutOrNull(MugiAutoRace.TIE_MS) { results.receive() }?.second
                if (preferred != null) {
                    selected = preferred
                    first.loader.recycle()
                }
            }
            handedOff = true
            selected
        } finally {
            main.cancel()
            backup.cancel()
            results.cancel()
            if (!handedOff) selected?.loader?.recycle()
        }
    }

    private suspend fun attempt(load: suspend () -> LoadedPages?): LoadedPages? =
        try {
            withTimeoutOrNull(9_000L) { load() }
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun fromBackup(chapter: ReaderChapter, sourceId: Long? = null, verifyPage: Int? = null): LoadedPages? {
        val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
        val alt = alts.sameChapterInBackup(manga, chapter.chapter, sourceId) ?: return null
        val src = alts.sourceFor(alt.url) ?: return null
        val domain = chapter.chapter.toDomainChapter() ?: return null
        val stand = ReaderChapter(domain.copy(url = alt.url).toDbChapter())
        val loader = when {
            src is HttpSource -> HttpPageLoader(stand, src)
            src.isNovelSource -> LocalNovelPageLoader(stand, src)
            else -> return null
        }
        return loadPages(loader, chapter, verifyPage)
    }

    private suspend fun getPageLoader(chapter: ReaderChapter, forceFromSource: Boolean = false): PageLoader {
        val dbChapter = chapter.chapter
        val isDownloaded = !forceFromSource && downloadManager.isChapterDownloaded(
            dbChapter.name,
            dbChapter.scanlator,
            dbChapter.url,
            manga.title,
            manga.source,
            skipCache = true,
        )
        // MugiVerse: a chapter that came from a backup source is read from that source
        // (unless it's downloaded, then it opens offline like any other)
        if (!isDownloaded) eu.kanade.tachiyomi.data.library.MugiAltSources.sourceFor(dbChapter.url)?.let { alt ->
            when {
                alt is HttpSource -> return HttpPageLoader(chapter, alt)
                alt.isNovelSource -> return LocalNovelPageLoader(chapter, alt)
                else -> Unit
            }
        }
        return when {
            isDownloaded -> DownloadPageLoader(
                chapter,
                manga,
                source,
                downloadManager,
                downloadProvider,
            )
            source is LocalSource -> source.getFormat(chapter.chapter).let { format ->
                when (format) {
                    is Format.Directory -> DirectoryPageLoader(format.file)
                    is Format.Archive -> ArchivePageLoader(format.file.archiveReader(context))
                    is Format.Epub -> EpubPageLoader(format.file.epubReader(context))
                    is Format.Text, is Format.Html -> error(
                        context.stringResource(MR.strings.loader_not_implemented_error),
                    )
                }
            }
            source is LocalNovelSource -> LocalNovelPageLoader(chapter, source)
            // HttpSource novels (extensions + CustomNovelSource) return a no-fetch page list whose
            // URL their own fetchPageText consumes, so HttpPageLoader loads them (manga too).
            source is HttpSource -> HttpPageLoader(chapter, source)
            // Non-HttpSource novels (JS plugins, etc.). Exclude StubSource: a stub carries the
            // persisted isNovelSource flag but no fetchPageText impl, so it must fall through to
            // the resolution branch below (e.g. after process death before sourceManager inits).
            source.isNovelSource && source !is StubSource -> LocalNovelPageLoader(chapter, source)
            source is StubSource -> {
                // Wait for sourceManager to finish combining all sources (KT ext + JS plugins)
                if (!sourceManager.isInitialized.value) {
                    withTimeoutOrNull(30_000L) {
                        sourceManager.isInitialized.first { it }
                    }
                }
                val resolvedSource = sourceManager.get(source.id)
                if (resolvedSource != null && resolvedSource !is StubSource) {
                    logcat { "ChapterLoader: StubSource ${source.id} resolved → ${resolvedSource.name}" }
                    return when {
                        resolvedSource is HttpSource -> HttpPageLoader(chapter, resolvedSource)
                        resolvedSource.isNovelSource -> LocalNovelPageLoader(chapter, resolvedSource)
                        else -> error(context.stringResource(MR.strings.loader_not_implemented_error))
                    }
                }

                // Fallback: try JS plugins directly
                val jsSource = jsPluginManager.getSource(source.id)
                    ?: run {
                        withTimeoutOrNull(5000L) {
                            jsPluginManager.jsSources.first { sources ->
                                sources.any { it.id == source.id }
                            }
                        }
                        jsPluginManager.getSource(source.id)
                    }
                if (jsSource != null && jsSource.isNovelSource) {
                    logcat { "ChapterLoader: StubSource ${source.id} resolved via JsPluginManager → ${jsSource.name}" }
                    LocalNovelPageLoader(chapter, jsSource)
                } else if (jsSource is HttpSource) {
                    logcat { "ChapterLoader: StubSource ${source.id} resolved via JsPluginManager → ${jsSource.name}" }
                    HttpPageLoader(chapter, jsSource)
                } else {
                    error(context.stringResource(MR.strings.source_not_installed, source.toString()))
                }
            }
            else -> error(context.stringResource(MR.strings.loader_not_implemented_error))
        }
    }
}


/** Source race tie-breaker. The preview passes its actual source in the reader intent. */
object MugiAutoRace {
    enum class Winner { MAIN, BACKUP }
    const val TIE_MS = 60L
    /** Pure (unit-tested): who wins given finish times (ms, null = failed) — the faster readable one, preferred on a tie. */
    fun pick(mainMs: Long?, backupMs: Long?): Winner? = when {
        mainMs == null && backupMs == null -> null
        mainMs == null -> Winner.BACKUP
        backupMs == null -> Winner.MAIN
        backupMs + TIE_MS < mainMs -> Winner.BACKUP
        else -> Winner.MAIN
    }
}
