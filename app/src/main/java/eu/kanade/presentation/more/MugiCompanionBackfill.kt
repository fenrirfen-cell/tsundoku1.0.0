package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.domain.chapter.model.toDbChapter
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.source.interactor.GetIncognitoState
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.loader.DownloadPageLoader
import eu.kanade.tachiyomi.ui.reader.loader.LocalNovelPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.LocalNovelSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Companion for books you were already reading: processes chapters your history marks as read (or the part of a
 * chapter you'd read), so you don't have to reread them.
 *
 * - Which chapters: only those your Library marks read, plus the read part of a started chapter (its saved
 *   position). Nothing below the latest read chapter is assumed read; unread chapters are never fetched or processed.
 * - Where the text comes from: downloaded chapters and local novels first (offline, nothing leaves the phone). Other
 *   read chapters only when you ask ("Also fetch from <source>"): the book's own source is asked for the chapter text,
 *   exactly as when you open it in the reader — nothing is sent anywhere else, and nothing is downloaded to storage.
 * - Image chapters (manga, manhwa, manhua, webtoons) need text recognition (OCR), which this build doesn't include:
 *   they're reported as not processed, never guessed.
 * - Runs apart from reading (one chapter at a time, in the background); pause, resume, cancel and retry failed.
 *   Chapters already processed that far are skipped. Never Secret Library books, never in incognito, and only for the
 *   profile that started it (a profile switch stops it).
 */
object MugiCompanionBackfill {

    enum class State { IDLE, RUNNING, PAUSED, CANCELLED, FINISHED }

    /** Why a read chapter wasn't processed (shown as counts, never hidden). */
    enum class Skip(val label: String) {
        NEEDS_SOURCE("not downloaded — can be fetched from the book's source"),
        IMAGES("image pages — turn on text recognition to read them"),
        NOT_DOWNLOADED("image chapters not downloaded — fetch them from the book's source or download them"),
        OCR_UNAVAILABLE("text recognition isn't available on this phone (needs Google Play services)"),
        NO_TEXT("no text in the chapter"),
        FAILED("couldn't be loaded"),
    }

    data class Progress(
        val mangaId: Long,
        val state: State = State.IDLE,
        /** Read chapters (or read parts) to process in this run. */
        val total: Int = 0,
        val done: Int = 0,
        /** Already processed before this run (skipped). */
        val alreadyDone: Int = 0,
        val skipped: Map<Skip, Int> = emptyMap(),
        /** Chapters that failed (retry processes only these). */
        val failed: List<Long> = emptyList(),
        val current: String? = null,
        val online: Boolean = false,
        val ocr: Boolean = false,
        val note: String? = null,
    ) {
        val active: Boolean get() = state == State.RUNNING || state == State.PAUSED
    }

    /** One read chapter: how far to process it. */
    data class Task(val chapterId: Long, val number: Float, val name: String, val fraction: Float, val offline: Boolean)

    data class Plan(val offline: List<Task>, val online: List<Task>, val alreadyDone: Int, val notRead: Int)

    /**
     * Pure (tested): what to process. [chapters]: (id, number, name, read, lastPageRead, offline-available).
     * A read chapter is processed whole; an unread chapter with a saved novel position only up to that position (a
     * little held back, like reading: the part still on screen isn't counted); anything else is unread and left alone.
     * Story order (chapter number) inside each group; offline first.
     */
    fun plan(chapters: List<Ref>, processed: Map<Long, Float>): Plan {
        var already = 0
        var notRead = 0
        val tasks = ArrayList<Task>()
        chapters.sortedBy { it.number }.forEach { c ->
            val fraction = when {
                c.read -> 1f
                c.lastPageRead in 6L..100L -> (c.lastPageRead - 5) / 100f
                else -> 0f
            }
            if (fraction <= 0f) { notRead++; return@forEach }
            if ((processed[c.id] ?: 0f) >= fraction - 0.0001f) { already++; return@forEach }
            tasks += Task(c.id, c.number, c.name, fraction, c.offline)
        }
        return Plan(tasks.filter { it.offline }, tasks.filter { !it.offline }, already, notRead)
    }

    data class Ref(val id: Long, val number: Float, val name: String, val read: Boolean, val lastPageRead: Long, val offline: Boolean)

    /**
     * Pure (tested): the book picker's order — matches for [query] (title words, any order, case-insensitive),
     * most recently read first, then by title.
     */
    fun <T> pickerOrder(items: List<T>, query: String, title: (T) -> String, lastRead: (T) -> Long): List<T> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        return items.filter { t -> val l = title(t).lowercase(); words.all { it in l } }
            .sortedWith(compareByDescending<T> { lastRead(it) }.thenBy { title(it).lowercase() })
    }

    // ------------------------------------------------------------------ runner

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<Long, Job>()
    private val paused = MutableStateFlow<Set<Long>>(emptySet())
    private val _progress = MutableStateFlow<Map<Long, Progress>>(emptyMap())
    val progress: StateFlow<Map<Long, Progress>> = _progress.asStateFlow()

    private fun set(mangaId: Long, change: (Progress) -> Progress) =
        _progress.update { it + (mangaId to change(it[mangaId] ?: Progress(mangaId))) }

    /**
     * Starts (or restarts) processing previously read chapters of [mangaId]. [online] = also ask the book's source for
     * read chapters that aren't downloaded (only when you chose it). [only] = retry just these chapters.
     */
    fun start(context: Context, mangaId: Long, online: Boolean, only: Set<Long>? = null, ocr: Boolean = false, script: MugiOcr.Script = MugiOcr.Script.LATIN) {
        val app = context.applicationContext
        synchronized(jobs) {
            if (jobs[mangaId]?.isActive == true) return
            paused.update { it - mangaId }
            set(mangaId) { Progress(mangaId, State.RUNNING, online = online, ocr = ocr, note = "Looking at your reading history…") }
            jobs[mangaId] = scope.launch {
                try {
                    run(app, mangaId, online, only, ocr, script)
                } catch (e: CancellationException) {
                    set(mangaId) { it.copy(state = State.CANCELLED, current = null, note = "Stopped. What was processed is kept.") }
                    throw e
                } catch (e: Throwable) {
                    set(mangaId) { it.copy(state = State.FINISHED, current = null, note = "Stopped: ${e.message ?: "an error"}") }
                }
            }
        }
    }

    fun pause(mangaId: Long) { paused.update { it + mangaId }; set(mangaId) { if (it.state == State.RUNNING) it.copy(state = State.PAUSED) else it } }
    fun resume(mangaId: Long) { paused.update { it - mangaId }; set(mangaId) { if (it.state == State.PAUSED) it.copy(state = State.RUNNING) else it } }
    fun cancel(mangaId: Long) { synchronized(jobs) { jobs.remove(mangaId)?.cancel() }; paused.update { it - mangaId } }
    fun retryFailed(context: Context, mangaId: Long) {
        val p = _progress.value[mangaId] ?: return
        if (p.failed.isNotEmpty()) start(context, mangaId, p.online, p.failed.toSet(), p.ocr)
    }

    /** Reading / searching come first; battery saver pauses recognition and fetching too. */
    private fun shouldWait(context: Context): Boolean =
        eu.kanade.presentation.library.components.MugiSourceHealth.busy() ||
            (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true

    private fun waitReason(context: Context): String =
        if (eu.kanade.presentation.library.components.MugiSourceHealth.busy()) "Waiting while you read…" else "Paused while battery saver is on…"

    /** Between pages too: pause, reading and battery saver take effect within a page, not only between chapters. */
    private suspend fun checkpoint(context: Context, mangaId: Long) {
        paused.first { mangaId !in it }
        var waited = 0
        while (shouldWait(context) && waited < 30 * 60) { delay(5_000); waited += 5 }
    }

    /** Books moved to the Secret Library: their runs stop and their recognised text is deleted at once. */
    fun onMadePrivate(ids: Set<Long>) {
        ids.forEach { cancel(it); _progress.update { m -> m - it } }
        val app = runCatching { Injekt.get<android.app.Application>() }.getOrNull() ?: return
        scope.launch { ids.forEach { MugiOcr.clear(app, it) } }
    }

    /** Stops every run (profile switch, Secret Library opened). */
    fun cancelAll() { synchronized(jobs) { jobs.values.forEach { it.cancel() }; jobs.clear() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun run(context: Context, mangaId: Long, online: Boolean, only: Set<Long>?, ocr: Boolean, script: MugiOcr.Script) {
        val profile = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context)
        fun stop(note: String) = set(mangaId) { it.copy(state = State.FINISHED, current = null, note = note) }
        if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return stop("Secret Library books are never processed.")
        val manga = Injekt.get<GetManga>().await(mangaId) ?: return stop("This book isn't in your Library any more.")
        if (runCatching { Injekt.get<GetIncognitoState>().await(manga.source) }.getOrDefault(false)) return stop("Incognito is on: nothing is processed.")
        if (!MugiCompanion.load(context, mangaId).enabled) return stop("Turn Companion on for this book first.")
        val source = Injekt.get<SourceManager>().get(manga.source)
        val dm = Injekt.get<DownloadManager>()
        val chapters = Injekt.get<GetChaptersByMangaId>().await(mangaId, applyScanlatorFilter = false)
            .filter { only == null || it.id in only }
        val novel = source?.isNovelSource == true || source is LocalNovelSource
        val novel0 = novel
        val refs = chapters.map { c ->
            val offline = source is LocalNovelSource ||
                runCatching { dm.isChapterDownloaded(c.name, c.scanlator, c.url, manga.title, manga.source) }.getOrDefault(false)
            // image chapters store a page index, not a percent: only chapters marked read count for them
            Ref(c.id, c.chapterNumber.toFloat(), c.name, c.read, if (novel0) c.lastPageRead else 0L, offline)
        }
        val plan = plan(refs, MugiCompanion.load(context, mangaId).processed)
        val byId = chapters.associateBy { it.id }
        if (!novel && !ocr) {
            val n = plan.offline.size + plan.online.size
            set(mangaId) { it.copy(total = 0, alreadyDone = plan.alreadyDone, skipped = if (n > 0) mapOf(Skip.IMAGES to n) else emptyMap()) }
            return stop(if (n > 0) "$n read chapters are image pages. Turn on text recognition (on this phone) to process them." else "Nothing new to process.")
        }
        // image chapters: downloaded ones; others only when you asked to fetch them from the book's own source
        if (!novel) MugiOcr.unavailableReason(context)?.let { why ->
            set(mangaId) { it.copy(skipped = mapOf(Skip.OCR_UNAVAILABLE to plan.offline.size + plan.online.size)) }
            return stop(why + " Novels still work; nothing was processed.")
        }
        val todo = plan.offline + if (online) plan.online else emptyList()
        val skipped = HashMap<Skip, Int>()
        if (!novel && !online && plan.online.isNotEmpty()) skipped[Skip.NOT_DOWNLOADED] = plan.online.size
        else if (!online && plan.online.isNotEmpty()) skipped[Skip.NEEDS_SOURCE] = plan.online.size
        set(mangaId) { it.copy(total = todo.size, done = 0, alreadyDone = plan.alreadyDone, skipped = skipped.toMap(), failed = emptyList(), note = null) }
        val failed = ArrayList<Long>()
        var done = 0
        for (t in todo) {
            // pause between chapters; profile switch or Secret Library stops the run
            paused.first { mangaId !in it }
            // reading and searching come first: wait while a book is open (never slows normal reading)
            var waited = 0
            while (shouldWait(context) && waited < 30 * 60) {
                if (waited == 0) set(mangaId) { it.copy(current = waitReason(context)) }
                delay(5_000); waited += 5
            }
            if (eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) != profile) return stop("Stopped: the profile changed.")
            if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return stop("Stopped: this book is in the Secret Library.")
            val ch = byId[t.chapterId] ?: continue
            set(mangaId) { it.copy(current = ch.name) }
            if (!novel) {
                val r = try {
                    MugiOcr.cached(context, mangaId, t.chapterId)?.let { ImageText.Found(it) }
                        ?: withTimeoutOrNull(600_000) { imageTextOf(context, mangaId, manga, source, ch, script, offline = t.offline) }
                            ?.also { if (it is ImageText.Found) MugiOcr.store(context, mangaId, t.chapterId, it.text) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    ImageText.Failed
                }
                when (r) {
                    null, ImageText.Failed -> { failed += t.chapterId; skipped[Skip.FAILED] = (skipped[Skip.FAILED] ?: 0) + 1 }
                    ImageText.Unavailable -> {
                        skipped[Skip.OCR_UNAVAILABLE] = todo.size - done
                        set(mangaId) { it.copy(done = done, skipped = skipped.toMap()) }
                        return stop("Text recognition isn't ready on this phone: Google Play services downloads its models on first use (needs a connection). Processed $done chapters; try again later — finished chapters are kept.")
                    }
                    is ImageText.Found -> if (r.text.isBlank()) skipped[Skip.NO_TEXT] = (skipped[Skip.NO_TEXT] ?: 0) + 1
                        else if (MugiCompanion.backfill(context, mangaId, t.chapterId, t.number.takeIf { it >= 0 }, r.text, 1f)) done++
                        else skipped[Skip.NO_TEXT] = (skipped[Skip.NO_TEXT] ?: 0) + 1
                }
                set(mangaId) { it.copy(done = done, skipped = skipped.toMap(), failed = failed.toList()) }
                delay(100)
                continue
            }
            val text = try {
                withTimeoutOrNull(60_000) { textOf(context, manga, source, ch, offline = t.offline) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
            when {
                text == null -> { failed += t.chapterId; skipped[Skip.FAILED] = (skipped[Skip.FAILED] ?: 0) + 1 }
                text.isBlank() -> skipped[Skip.NO_TEXT] = (skipped[Skip.NO_TEXT] ?: 0) + 1
                MugiCompanion.backfill(context, mangaId, t.chapterId, t.number.takeIf { it >= 0 }, text, t.fraction) -> done++
                else -> skipped[Skip.NO_TEXT] = (skipped[Skip.NO_TEXT] ?: 0) + 1
            }
            set(mangaId) { it.copy(done = done, skipped = skipped.toMap(), failed = failed.toList()) }
            delay(if (t.offline) 50 else 400) // gentle on the phone and on the source
        }
        set(mangaId) {
            it.copy(
                state = State.FINISHED, current = null,
                note = buildString {
                    append("Processed $done of ${todo.size} read chapters.")
                    if (plan.alreadyDone > 0) append(" ${plan.alreadyDone} were already done.")
                    if (failed.isNotEmpty()) append(" ${failed.size} couldn't be loaded — retry when online.")
                    if (!online && plan.online.isNotEmpty()) append(" ${plan.online.size} aren't downloaded: fetch them from the book's source, or download them first.")
                },
            )
        }
    }

    private sealed interface ImageText {
        data class Found(val text: String) : ImageText
        data object Unavailable : ImageText
        data object Failed : ImageText
    }

    /** A downloaded image chapter's text, recognised page by page on the phone (speech bubbles / captions as paragraphs). */
    private suspend fun imageTextOf(context: Context, mangaId: Long, manga: tachiyomi.domain.manga.model.Manga, source: Source?, ch: Chapter, script: MugiOcr.Script, offline: Boolean): ImageText {
        source ?: return ImageText.Failed
        if (!offline) {
            // only on request: the book's own source, page by page, exactly as the reader would load them; the images
            // stay in memory for recognition and are not saved
            val http = source as? eu.kanade.tachiyomi.source.online.HttpSource ?: return ImageText.Failed
            val pages = http.getPageList(ch.toSChapter())
            val out = ArrayList<String>()
            for (p in pages) {
                checkpoint(context, mangaId)
                if (p.imageUrl.isNullOrBlank()) p.imageUrl = http.getImageUrl(p)
                val bytes = http.getImage(p).use { it.body.bytes() }
                val ps = MugiOcr.pageTextOf(bytes, script) ?: return ImageText.Unavailable
                out += ps
                delay(250) // gentle on the source
            }
            return ImageText.Found(out.joinToString("\n\n"))
        }
        val loader = DownloadPageLoader(ReaderChapter(ch.toDbChapter()), manga, source, Injekt.get<DownloadManager>(), Injekt.get<DownloadProvider>())
        try {
            val pages = loader.getPages()
            val out = ArrayList<String>()
            for (p in pages) {
                checkpoint(context, mangaId)
                val open = p.stream ?: continue
                val ps = MugiOcr.pageText(open, script) ?: return ImageText.Unavailable
                out += ps
            }
            return ImageText.Found(out.joinToString("\n\n"))
        } finally {
            runCatching { loader.recycle() }
        }
    }

    /** The chapter's text: downloaded copy / local novel (offline), or — only when [offline] is false — the source. */
    private suspend fun textOf(context: Context, manga: tachiyomi.domain.manga.model.Manga, source: Source?, ch: Chapter, offline: Boolean): String? {
        source ?: return null
        val rc = ReaderChapter(ch.toDbChapter())
        if (offline) {
            val loader = when {
                source is LocalNovelSource -> LocalNovelPageLoader(rc, source)
                else -> DownloadPageLoader(rc, manga, source, Injekt.get<DownloadManager>(), Injekt.get<DownloadProvider>())
            }
            return try {
                val pages = loader.getPages()
                // a local novel's pages carry their text only after loadPage (the reader loads them lazily)
                if (loader is LocalNovelPageLoader) {
                    for (p in pages) if (p.text.isNullOrBlank()) runCatching { loader.loadPage(p) }
                }
                pages.mapNotNull { it.text }.joinToString("\n")
            } finally {
                runCatching { loader.recycle() }
            }
        }
        if (!source.isNovelSource) return null
        val pages = source.getPageList(ch.toSChapter())
        val parts = ArrayList<String>(pages.size)
        for (p in pages) parts += p.text?.takeIf { it.isNotBlank() } ?: source.fetchPageText(Page(p.index, p.url, p.imageUrl))
        return parts.joinToString("\n")
    }
}
