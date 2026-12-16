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
) {

    /**
     * Assigns the chapter's page loader and loads the its pages. Returns immediately if the chapter
     * is already loaded.
     */
    suspend fun loadChapter(chapter: ReaderChapter, forceFromSource: Boolean = false) {
        if (!forceFromSource && chapterIsReady(chapter)) {
            return
        }

        chapter.state = ReaderChapter.State.Loading
        withIOContext {
            logcat { "Loading pages for ${chapter.chapter.name}${if (forceFromSource) " (from source)" else ""}" }
            try {
                val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
                val picked = alts.readFrom(manga.id)
                // "Read from" the main source only: no backup fallback (to test the main source)
                val mainOnly = picked == manga.source
                val hasBackups = !mainOnly && !alts.isAlt(chapter.chapter.url) && alts.backups(manga.id).isNotEmpty()
                // MugiVerse: "Read from" a backup: open this chapter from that backup (unless downloaded)
                if (picked != null && !mainOnly && !alts.isAlt(chapter.chapter.url) && !isDownloaded(chapter)) {
                    val fb = runCatching { fromBackup(chapter, picked) }.getOrNull()
                    if (fb != null) {
                        chapter.pageLoader = fb.first
                        if (!chapter.chapter.read) chapter.requestedPage = chapter.chapter.last_page_read
                        chapter.state = ReaderChapter.State.Loaded(fb.second)
                        return@withIOContext
                    }
                    alts.noteMissing(context, chapter.chapter.name)
                }
                // MugiVerse: the main source is down or slow right now: read straight from the backup
                if (hasBackups && alts.isDown(manga.source)) {
                    val fb = runCatching { fromBackup(chapter) }.getOrNull()
                    if (fb != null) {
                        chapter.pageLoader = fb.first
                        if (!chapter.chapter.read) chapter.requestedPage = chapter.chapter.last_page_read
                        chapter.state = ReaderChapter.State.Loaded(fb.second)
                        return@withIOContext
                    }
                }
                // Auto (owner, Dec 15): the preferred source and the configured backup race when both have this chapter;
                // the first readable result wins (preferred on a tie); downloads and manual choices are untouched
                if (picked == null && hasBackups && !forceFromSource && !isDownloaded(chapter) && source !is LocalSource && source !is LocalNovelSource) {
                    val won = runCatching { raceAuto(chapter) }.getOrNull()
                    if (won != null) {
                        chapter.pageLoader = won.first
                        if (!chapter.chapter.read) chapter.requestedPage = chapter.chapter.last_page_read
                        chapter.state = ReaderChapter.State.Loaded(won.second)
                        return@withIOContext
                    }
                }
                val loader = getPageLoader(chapter, forceFromSource)
                chapter.pageLoader = loader

                val pages = (
                    if (hasBackups && (!loader.isLocal || (loader is LocalNovelPageLoader && source !is LocalNovelSource))) {
                        // with a backup, a chapter that takes too long comes from the backup instead
                        kotlinx.coroutines.withTimeoutOrNull(alts.SLOW_MS) { loader.getPages() }
                            ?: run { alts.markDown(manga.source); throw Exception("${source.name} is too slow right now") }
                    } else {
                        loader.getPages()
                    }
                    )
                    .onEach { it.chapter = chapter }

                if (pages.isEmpty()) {
                    throw Exception(context.stringResource(MR.strings.page_list_empty_error))
                }
                // the book page's Reading source card names the source actually used (r736 handoff)
                if (hasBackups) runCatching { alts.noteServed(manga.id, manga.source) }

                // If the chapter is partially read, set the starting page to the last the user read
                // otherwise use the requested page.
                if (!chapter.chapter.read) {
                    chapter.requestedPage = chapter.chapter.last_page_read
                }

                chapter.state = ReaderChapter.State.Loaded(pages)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // MugiVerse: the chapter won't open from the main source: read the same chapter from a backup
                val mainOnly = eu.kanade.tachiyomi.data.library.MugiAltSources.readFrom(manga.id) == manga.source
                if (!mainOnly && eu.kanade.tachiyomi.data.library.MugiAltSources.backups(manga.id).isNotEmpty()) eu.kanade.tachiyomi.data.library.MugiAltSources.markDown(manga.source)
                val fallback = if (mainOnly) null else runCatching { fromBackup(chapter) }.getOrNull()
                if (fallback != null) {
                    chapter.pageLoader = fallback.first
                    if (!chapter.chapter.read) chapter.requestedPage = chapter.chapter.last_page_read
                    chapter.state = ReaderChapter.State.Loaded(fallback.second)
                    return@withIOContext
                }
                chapter.state = ReaderChapter.State.Error(e)
                throw e
            }
        }
    }

    /**
     * Checks [chapter] to be loaded based on present pages and loader in addition to state.
     */
    private fun chapterIsReady(chapter: ReaderChapter): Boolean {
        return chapter.state is ReaderChapter.State.Loaded && chapter.pageLoader != null
    }

    /**
     * Returns the page loader to use for this [chapter].
     */
    /** The same chapter number from a backup source: its page loader and pages, or null. */
    private fun isDownloaded(chapter: ReaderChapter): Boolean = runCatching {
        downloadManager.isChapterDownloaded(chapter.chapter.name, chapter.chapter.scanlator, chapter.chapter.url, manga.title, manga.source, skipCache = true)
    }.getOrDefault(false)

    /**
     * Auto: preferred vs backup in parallel. A source that answered for this chapter in the last few minutes (e.g. the
     * wheel's page preview) is used again directly, so the reader opens the same source the preview showed.
     */
    private suspend fun raceAuto(chapter: ReaderChapter): Pair<PageLoader, List<eu.kanade.tachiyomi.ui.reader.model.ReaderPage>>? = kotlinx.coroutines.coroutineScope {
        val key = chapter.chapter.id ?: -1L
        val remembered = MugiAutoRace.recent(key)
        suspend fun main(): Pair<PageLoader, List<eu.kanade.tachiyomi.ui.reader.model.ReaderPage>>? = runCatching {
            val l = getPageLoader(chapter)
            val p = l.getPages().onEach { it.chapter = chapter }
            if (p.isEmpty()) { l.recycle(); null } else l to p
        }.getOrNull()
        suspend fun backup() = runCatching { fromBackup(chapter) }.getOrNull()
        if (remembered == MugiAutoRace.Winner.BACKUP) backup()?.let { return@coroutineScope it }
        if (remembered == MugiAutoRace.Winner.MAIN) main()?.let { return@coroutineScope it }
        val results = kotlinx.coroutines.channels.Channel<Pair<MugiAutoRace.Winner, Pair<PageLoader, List<eu.kanade.tachiyomi.ui.reader.model.ReaderPage>>?>>(2)
        val jobs = listOf(
            launch { results.send(MugiAutoRace.Winner.MAIN to main()) },
            launch { results.send(MugiAutoRace.Winner.BACKUP to backup()) },
        )
        var first = results.receive()
        if (first.second == null) first = results.receive()
        else if (first.first == MugiAutoRace.Winner.BACKUP) {
            // tie-breaker: the preferred source still wins if it is ready within a moment
            kotlinx.coroutines.withTimeoutOrNull(MugiAutoRace.TIE_MS) { results.receive() }?.let { m ->
                if (m.second != null) { first.second?.first?.recycle(); first = m }
            }
        }
        jobs.forEach { it.cancel() }
        first.second?.also {
            MugiAutoRace.remember(key, first.first)
            if (first.first == MugiAutoRace.Winner.MAIN) eu.kanade.tachiyomi.data.library.MugiAltSources.noteServed(manga.id, manga.source)
        }
    }

    private suspend fun fromBackup(chapter: ReaderChapter, sourceId: Long? = null): Pair<PageLoader, List<eu.kanade.tachiyomi.ui.reader.model.ReaderPage>>? {
        val alt = eu.kanade.tachiyomi.data.library.MugiAltSources.sameChapterInBackup(manga, chapter.chapter, sourceId) ?: return null
        val src = eu.kanade.tachiyomi.data.library.MugiAltSources.sourceFor(alt.url) ?: return null
        val domain = chapter.chapter.toDomainChapter() ?: return null
        val stand = ReaderChapter(domain.copy(url = alt.url).toDbChapter())
        val loader: PageLoader = when {
            src is HttpSource -> HttpPageLoader(stand, src)
            src.isNovelSource -> LocalNovelPageLoader(stand, src)
            else -> return null
        }
        val pages = loader.getPages().onEach { it.chapter = chapter }
        if (pages.isEmpty()) return null
        eu.kanade.tachiyomi.data.library.MugiAltSources.noteReadFrom(context, src.name)
        eu.kanade.tachiyomi.data.library.MugiAltSources.noteServed(manga.id, src.id)
        return loader to pages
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
            eu.kanade.tachiyomi.data.library.MugiAltSources.noteReadFrom(context, alt.name)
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


/** Auto source race memory (per chapter, a few minutes) so a wheel preview and the reader use the same source. */
object MugiAutoRace {
    enum class Winner { MAIN, BACKUP }
    const val TIE_MS = 60L
    private const val KEEP_MS = 5 * 60_000L
    private val memo = java.util.concurrent.ConcurrentHashMap<Long, Pair<Winner, Long>>()
    fun remember(chapterId: Long, w: Winner) { memo[chapterId] = w to System.currentTimeMillis() }
    fun recent(chapterId: Long): Winner? = memo[chapterId]?.takeIf { System.currentTimeMillis() - it.second < KEEP_MS }?.first

    /** Pure (unit-tested): who wins given finish times (ms, null = failed) — the faster readable one, preferred on a tie. */
    fun pick(mainMs: Long?, backupMs: Long?): Winner? = when {
        mainMs == null && backupMs == null -> null
        mainMs == null -> Winner.BACKUP
        backupMs == null -> Winner.MAIN
        backupMs + TIE_MS < mainMs -> Winner.BACKUP
        else -> Winner.MAIN
    }
}
