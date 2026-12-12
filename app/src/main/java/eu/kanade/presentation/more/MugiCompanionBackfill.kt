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
        /** Why the run is waiting right now (reading, a search, battery saver, sources loading); null = working. */
        val waiting: String? = null,
        /** What the chapters turned out to be once opened: text, image pages, or both. */
        val format: Format? = null,
    ) {
        val active: Boolean get() = state == State.RUNNING || state == State.PAUSED
    }

    /** A book's chapters as found when they're opened, not as its category says. */
    enum class Format(val label: String) { TEXT("text chapters"), IMAGES("image chapters"), MIXED("text and image chapters") }

    /**
     * Pure (tested): whether a book is text before any chapter is opened. The book's own flag counts (a novel whose
     * source isn't loaded yet, or a plugin that doesn't declare itself a novel source, is still a novel).
     */
    fun startsAsText(bookIsNovel: Boolean, sourceIsNovel: Boolean?, localNovel: Boolean): Boolean =
        bookIsNovel || sourceIsNovel == true || localNovel

    /** What a loaded chapter holds. */
    enum class Content { TEXT, IMAGES, EMPTY }

    /**
     * Pure (tested): a chapter's content from its loaded pages — any real text (tags stripped) makes it a text chapter
     * whatever the category says; otherwise image pages make it an image chapter.
     */
    fun contentOf(pageTexts: List<String?>, imagePages: Int): Content {
        val text = pageTexts.any { t -> !t.isNullOrBlank() && t.replace(TAGS, " ").any { it.isLetterOrDigit() } }
        return when {
            text -> Content.TEXT
            imagePages > 0 -> Content.IMAGES
            else -> Content.EMPTY
        }
    }
    private val TAGS = Regex("<[^>]*>")

    /** Pure (tested): how many failures in a row stop a run (the source isn't answering). */
    const val MAX_FAILS_IN_A_ROW = 5

    fun mergeFormat(a: Format?, b: Format): Format = when {
        a == null || a == b -> b
        else -> Format.MIXED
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

    /** Reading / searching come first; battery saver pauses recognition and fetching too. Null = go ahead. */
    private fun waitReason(context: Context): String? =
        eu.kanade.presentation.library.components.MugiSourceHealth.busyReason()
            ?: if ((context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true) "Paused while battery saver is on" else null

    /**
     * Between chapters and between pages: your pause, reading, searching and battery saver take effect at once. The
     * reason is shown on the progress line while it waits (never a silent stall); it carries on by itself afterwards.
     */
    private suspend fun checkpoint(context: Context, mangaId: Long) {
        paused.first { mangaId !in it }
        var reason = waitReason(context)
        while (reason != null) {
            if (_progress.value[mangaId]?.waiting != reason) set(mangaId) { it.copy(waiting = reason) }
            delay(3_000)
            paused.first { mangaId !in it }
            reason = waitReason(context)
        }
        if (_progress.value[mangaId]?.waiting != null) set(mangaId) { it.copy(waiting = null) }
    }

    /** Books moved to the Secret Library: their runs stop and their recognised text is deleted at once. */
    fun onMadePrivate(ids: Set<Long>) {
        ids.forEach { cancel(it); _progress.update { m -> m - it } }
        val app = runCatching { Injekt.get<android.app.Application>() }.getOrNull() ?: return
        scope.launch { ids.forEach { MugiOcr.clear(app, it) } }
    }

    /** Stops every run (profile switch, Secret Library opened). */
    fun cancelAll() { synchronized(jobs) { jobs.values.forEach { it.cancel() }; jobs.clear() } }

    /** One chapter's outcome. */
    private sealed interface Outcome {
        data class Text(val text: String, val format: Format) : Outcome
        /** Image pages and text recognition is off for this run. */
        data object NeedsOcr : Outcome
        data object OcrUnavailable : Outcome
        data object Empty : Outcome
        data class Failed(val why: String) : Outcome
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun run(context: Context, mangaId: Long, online: Boolean, only: Set<Long>?, ocr: Boolean, script: MugiOcr.Script) {
        val profile = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context)
        fun stop(note: String) = set(mangaId) { it.copy(state = State.FINISHED, current = null, waiting = null, note = note) }
        if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return stop("Secret Library books are never processed.")
        val manga = Injekt.get<GetManga>().await(mangaId) ?: return stop("This book isn't in your Library any more.")
        if (runCatching { Injekt.get<GetIncognitoState>().await(manga.source) }.getOrDefault(false)) return stop("Incognito is on: nothing is processed.")
        if (!MugiCompanion.load(context, mangaId).enabled) return stop("Turn Companion on for this book first.")
        val sm = Injekt.get<SourceManager>()
        // extensions and JS plugins load in the background after start-up; until then get() is null and a novel
        // plugin looked like "no source" (and its chapters like image chapters)
        if (!sm.isInitialized.value) {
            set(mangaId) { it.copy(waiting = "Waiting for your sources to load") }
            withTimeoutOrNull(20_000) { sm.isInitialized.first { it } }
            set(mangaId) { it.copy(waiting = null) }
        }
        val loaded = sm.get(manga.source)
        // downloaded chapters are found by the source's name: a stub works for them when the source itself isn't loaded
        val source: Source? = loaded ?: runCatching { sm.getOrStub(manga.source) }.getOrNull()
        val dm = Injekt.get<DownloadManager>()
        val chapters = Injekt.get<GetChaptersByMangaId>().await(mangaId, applyScanlatorFilter = false)
            .filter { only == null || it.id in only }
        val text0 = startsAsText(manga.isNovel, loaded?.isNovelSource, loaded is LocalNovelSource)
        val refs = chapters.map { c ->
            val offline = loaded is LocalNovelSource ||
                runCatching { dm.isChapterDownloaded(c.name, c.scanlator, c.url, manga.title, manga.source) }.getOrDefault(false)
            // image chapters store a page index, not a percent: only chapters marked read count for them
            Ref(c.id, c.chapterNumber.toFloat(), c.name, c.read, if (text0) c.lastPageRead else 0L, offline)
        }
        val plan = plan(refs, MugiCompanion.load(context, mangaId).processed)
        val byId = chapters.associateBy { it.id }
        if (!text0 && ocr) MugiOcr.unavailableReason(context)?.let { why ->
            set(mangaId) { it.copy(skipped = mapOf(Skip.OCR_UNAVAILABLE to plan.offline.size + plan.online.size)) }
            return stop("$why Text chapters still work; nothing was processed.")
        }
        val todo = plan.offline + if (online) plan.online else emptyList()
        val skipped = HashMap<Skip, Int>()
        if (!online && plan.online.isNotEmpty()) skipped[if (text0) Skip.NEEDS_SOURCE else Skip.NOT_DOWNLOADED] = plan.online.size
        if (online && plan.online.isNotEmpty() && loaded == null) {
            // asked to fetch, but the book's source isn't installed or didn't load: say so instead of failing 119 times
            skipped[Skip.NEEDS_SOURCE] = plan.online.size
            if (plan.offline.isEmpty()) {
                set(mangaId) { it.copy(skipped = skipped.toMap(), alreadyDone = plan.alreadyDone) }
                return stop("The book's source isn't loaded or installed, so read chapters can't be fetched. Open the book once (or reinstall its source), then try again.")
            }
        }
        val work = if (loaded == null) plan.offline else todo
        set(mangaId) { it.copy(total = work.size, done = 0, alreadyDone = plan.alreadyDone, skipped = skipped.toMap(), failed = emptyList(), note = null, format = null) }
        if (work.isEmpty()) return stop(
            when {
                plan.alreadyDone > 0 && plan.online.isEmpty() -> "Up to date: ${plan.alreadyDone} read chapters already processed."
                plan.online.isNotEmpty() -> "${plan.online.size} read chapters aren't on this phone. Fetch them from the book's source to process them."
                else -> "No read chapters to process yet."
            },
        )
        val failed = ArrayList<Long>()
        var done = 0
        var failsInARow = 0
        var format: Format? = null
        var needOcr = 0
        for (t in work) {
            checkpoint(context, mangaId)
            if (eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) != profile) return stop("Stopped: the profile changed.")
            if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return stop("Stopped: this book is in the Secret Library.")
            val ch = byId[t.chapterId] ?: continue
            set(mangaId) { it.copy(current = ch.name) }
            var r = chapterOutcome(context, mangaId, manga, source, ch, t, ocr, script)
            if (r is Outcome.Failed) { delay(2_000); checkpoint(context, mangaId); r = chapterOutcome(context, mangaId, manga, source, ch, t, ocr, script) } // one retry
            when (r) {
                is Outcome.Text -> {
                    failsInARow = 0
                    format = mergeFormat(format, r.format)
                    if (r.format == Format.IMAGES) MugiOcr.store(context, mangaId, t.chapterId, r.text)
                    val fraction = if (r.format == Format.TEXT) t.fraction else 1f
                    if (MugiCompanion.backfill(context, mangaId, t.chapterId, t.number.takeIf { it >= 0 }, r.text, fraction)) done++
                    else skipped[Skip.NO_TEXT] = (skipped[Skip.NO_TEXT] ?: 0) + 1
                }
                Outcome.NeedsOcr -> { failsInARow = 0; format = mergeFormat(format, Format.IMAGES); needOcr++; skipped[Skip.IMAGES] = needOcr }
                Outcome.OcrUnavailable -> {
                    skipped[Skip.OCR_UNAVAILABLE] = work.size - done
                    set(mangaId) { it.copy(done = done, skipped = skipped.toMap(), format = format) }
                    return stop("Text recognition isn't ready on this phone: Google Play services downloads its models on first use (needs a connection). Processed $done chapters; try again later — finished chapters are kept.")
                }
                Outcome.Empty -> { failsInARow = 0; skipped[Skip.NO_TEXT] = (skipped[Skip.NO_TEXT] ?: 0) + 1 }
                is Outcome.Failed -> {
                    failed += t.chapterId
                    skipped[Skip.FAILED] = (skipped[Skip.FAILED] ?: 0) + 1
                    if (++failsInARow >= MAX_FAILS_IN_A_ROW) {
                        set(mangaId) { it.copy(done = done, skipped = skipped.toMap(), failed = failed.toList(), format = format) }
                        return stop("Stopped after $MAX_FAILS_IN_A_ROW chapters in a row couldn't be loaded (${r.why}). Processed $done; what's done is kept — retry later.")
                    }
                }
            }
            set(mangaId) { it.copy(done = done, skipped = skipped.toMap(), failed = failed.toList(), format = format) }
            delay(if (t.offline) 50 else 400) // gentle on the phone and on the source
        }
        set(mangaId) {
            it.copy(
                state = State.FINISHED, current = null, waiting = null,
                note = buildString {
                    append("Processed $done of ${work.size} read chapters.")
                    if (plan.alreadyDone > 0) append(" ${plan.alreadyDone} were already done.")
                    if (needOcr > 0) append(" $needOcr are image pages: turn on text recognition to read them.")
                    if (failed.isNotEmpty()) append(" ${failed.size} couldn't be loaded — retry when online.")
                    if (!online && plan.online.isNotEmpty()) append(" ${plan.online.size} aren't on this phone: fetch them from the book's source, or download them first.")
                },
            )
        }
    }

    /**
     * Opens one chapter and decides from its real pages: text pages are read directly (whatever the category says);
     * image pages are recognised on the phone when [ocr] is on. Time limits: 60 s for a text chapter, 45 s per image
     * page; a stalled source fails the chapter instead of holding the run.
     */
    private suspend fun chapterOutcome(
        context: Context, mangaId: Long, manga: tachiyomi.domain.manga.model.Manga, source: Source?, ch: Chapter,
        t: Task, ocr: Boolean, script: MugiOcr.Script,
    ): Outcome {
        source ?: return Outcome.Failed("the source isn't loaded")
        MugiOcr.cached(context, mangaId, t.chapterId)?.let { return Outcome.Text(it, Format.IMAGES) }
        return try {
            if (t.offline) offlineOutcome(context, mangaId, manga, source, ch, ocr, script) else onlineOutcome(context, mangaId, source, ch, ocr, script)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Outcome.Failed(e.message?.take(80) ?: "an error")
        }
    }

    private suspend fun offlineOutcome(
        context: Context, mangaId: Long, manga: tachiyomi.domain.manga.model.Manga, source: Source, ch: Chapter, ocr: Boolean, script: MugiOcr.Script,
    ): Outcome {
        val rc = ReaderChapter(ch.toDbChapter())
        val loader = if (source is LocalNovelSource) LocalNovelPageLoader(rc, source)
            else DownloadPageLoader(rc, manga, source, Injekt.get<DownloadManager>(), Injekt.get<DownloadProvider>())
        try {
            val pages = withTimeoutOrNull(60_000) { loader.getPages() } ?: return Outcome.Failed("the chapter didn't open")
            // a local novel's pages carry their text only after loadPage (the reader loads them lazily)
            if (loader is LocalNovelPageLoader) withTimeoutOrNull(60_000) {
                for (p in pages) if (p.text.isNullOrBlank()) runCatching { loader.loadPage(p) }
            }
            return when (contentOf(pages.map { it.text }, pages.count { it.stream != null })) {
                Content.TEXT -> Outcome.Text(pages.mapNotNull { it.text }.joinToString("\n"), Format.TEXT)
                Content.EMPTY -> Outcome.Empty
                Content.IMAGES -> {
                    if (!ocr) return Outcome.NeedsOcr
                    MugiOcr.unavailableReason(context)?.let { return Outcome.OcrUnavailable }
                    val out = ArrayList<String>()
                    for (p in pages) {
                        checkpoint(context, mangaId)
                        val open = p.stream ?: continue
                        var unavailable = false
                        val ps = withTimeoutOrNull(45_000) { MugiOcr.pageText(open, script) ?: emptyList<String>().also { unavailable = true } }
                            ?: return Outcome.Failed("a page took too long to recognise")
                        if (unavailable) return Outcome.OcrUnavailable
                        out += ps
                    }
                    Outcome.Text(out.joinToString("\n\n"), Format.IMAGES)
                }
            }
        } finally {
            runCatching { loader.recycle() }
        }
    }

    /** Only when you asked to fetch: the book's own source, page by page, as the reader loads them; nothing is saved. */
    private suspend fun onlineOutcome(context: Context, mangaId: Long, source: Source, ch: Chapter, ocr: Boolean, script: MugiOcr.Script): Outcome {
        val pages = withTimeoutOrNull(60_000) { source.getPageList(ch.toSChapter()) } ?: return Outcome.Failed("the source didn't answer")
        if (source.isNovelSource) {
            val parts = ArrayList<String>(pages.size)
            val ok = withTimeoutOrNull(60_000) {
                for (p in pages) parts += p.text?.takeIf { it.isNotBlank() } ?: source.fetchPageText(Page(p.index, p.url, p.imageUrl))
                true
            } ?: return Outcome.Failed("the source didn't answer")
            return if (ok && contentOf(parts, 0) == Content.TEXT) Outcome.Text(parts.joinToString("\n"), Format.TEXT) else Outcome.Empty
        }
        if (contentOf(pages.map { it.text }, 0) == Content.TEXT) return Outcome.Text(pages.mapNotNull { it.text }.joinToString("\n"), Format.TEXT)
        if (pages.isEmpty()) return Outcome.Empty
        if (!ocr) return Outcome.NeedsOcr
        val http = source as? eu.kanade.tachiyomi.source.online.HttpSource ?: return Outcome.Failed("this source can't send pages")
        MugiOcr.unavailableReason(context)?.let { return Outcome.OcrUnavailable }
        val out = ArrayList<String>()
        for (p in pages) {
            checkpoint(context, mangaId)
            val bytes = withTimeoutOrNull(45_000) {
                if (p.imageUrl.isNullOrBlank()) p.imageUrl = http.getImageUrl(p)
                http.getImage(p).use { it.body.bytes() }
            } ?: return Outcome.Failed("a page didn't load")
            out += withTimeoutOrNull(45_000) { MugiOcr.pageTextOf(bytes, script) ?: return@withTimeoutOrNull null }
                ?: return Outcome.OcrUnavailable
            delay(250) // gentle on the source
        }
        return Outcome.Text(out.joinToString("\n\n"), Format.IMAGES)
    }
}
