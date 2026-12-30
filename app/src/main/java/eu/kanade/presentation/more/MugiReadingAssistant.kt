package eu.kanade.presentation.more

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cafe.adriel.voyager.navigator.LocalNavigator
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.track.interactor.GetTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/*
 * Reading Assistant (Library). Rule-based, local, offline: it reads only the regular Library on this phone
 * (Secret Library books are filtered out before anything else), Reading Atlas' cached relations and the
 * Knowledge Base files the Library already uses. No new account, no cloud AI, nothing sent about your books.
 * The conversation lives in memory only and is gone when the app closes.
 *
 * Voice: the phone's own speech recognizer (the same system screen Cinema's assistant uses), asked to prefer
 * offline recognition. The Library never holds the microphone permission; the phone's speech service does.
 */

/** Something the assistant offers to do; nothing happens until it's tapped. */
sealed interface AssistantAction {
    val label: String
    data class ReadNext(override val label: String, val mangaId: Long) : AssistantAction
    data class OpenBook(override val label: String, val mangaId: Long) : AssistantAction
    data class SearchSources(override val label: String, val query: String) : AssistantAction
    data class WatchInCinema(override val label: String, val work: ReadingAssistantBrain.RelatedWork) : AssistantAction
    data class OpenTool(override val label: String, val tool: ReadingTool, val book: AssistantBook, val works: List<AtlasPlusWork>) : AssistantAction
    data class OpenAtlas(override val label: String) : AssistantAction
    data class Ask(override val label: String, val text: String) : AssistantAction
}

data class AssistantBookRow(val book: AssistantBook, val detail: String, val action: AssistantAction)

data class AssistantMessage(
    val fromUser: Boolean,
    val text: String,
    val rows: List<AssistantBookRow> = emptyList(),
    val actions: List<AssistantAction> = emptyList(),
)

object MugiReadingAssistant {
    private val _visible = MutableStateFlow(false)
    val visible = _visible.asStateFlow()
    private val _messages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    val messages = _messages.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    /** A request handed over (from Cinema's assistant or a caller), answered as soon as the panel is up. */
    private val _pending = MutableStateFlow<String?>(null)
    val pending = _pending.asStateFlow()

    /**
     * Entry point for the Library header's Assistant tile (main redesign) and Reading Atlas' "Ask" chip:
     * `MugiReadingAssistant.open(context)`. [query] is asked right away when given.
     */
    fun open(context: Context, query: String? = null) {
        if (!query.isNullOrBlank()) _pending.value = query
        _visible.value = true
    }

    fun close() {
        _visible.value = false
    }

    internal fun takePending(): String? = _pending.value.also { _pending.value = null }

    internal fun add(m: AssistantMessage) {
        _messages.value = (_messages.value + m).takeLast(40)
    }

    internal fun setBusy(b: Boolean) {
        _busy.value = b
    }

    val starters = listOf(
        AssistantAction.Ask("Continue reading", "continue"),
        AssistantAction.Ask("What has new chapters?", "what has new chapters"),
        AssistantAction.Ask("What should I read?", "what should I read"),
        AssistantAction.Ask("My manhwa", "show my manhwa"),
        AssistantAction.Ask("Reading Atlas", "atlas"),
    )

    // ---------------------------------------------------------------- answering

    private const val HELP = "I can find books in your Library (\"find a manhwa about cooking\"), continue where you stopped " +
        "(\"next chapter of Frieren\"), show what has new chapters, suggest what to read from your Library, and open " +
        "Story tools: \"sequels to …\", \"anime of …\", \"recap …\", \"plan …\", \"bridge …\", \"atlas\". " +
        "I only use your regular Library on this phone."

    /** The regular Library only: Secret Library books are removed before anything is looked at. */
    private suspend fun library(): List<tachiyomi.domain.library.model.LibraryManga> = withContext(Dispatchers.IO) {
        eu.kanade.tachiyomi.vault.Vault.ensureLoaded()
        runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList())
            .filter { it.manga.favorite && !eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
            .distinctBy { it.manga.id }
    }

    private fun toBook(lm: tachiyomi.domain.library.model.LibraryManga, aniList: Int? = null, kbType: String? = null) = AssistantBook(
        mangaId = lm.manga.id, title = lm.manga.title, cover = lm.manga.thumbnailUrl,
        genres = lm.manga.genre.orEmpty(), isNovel = lm.manga.isNovel,
        readCount = lm.readCount, unreadCount = lm.unreadCount, totalChapters = lm.totalChapters,
        lastRead = lm.lastRead, latestUpload = lm.latestUpload, dateAdded = lm.manga.dateAdded,
        aniListId = aniList, kbType = kbType,
    )

    /** The book's AniList id when it's identified for sure (tracker link, KB conversion, or confirmed / verified match). */
    private suspend fun aniListOf(context: Context, mangaId: Long, trustedOnly: Boolean = false): Int? = withContext(Dispatchers.IO) {
        runCatching { MugiBookIdentity.matches(context) }.getOrDefault(emptyList())
            .firstOrNull { it.mangaId == mangaId && if (trustedOnly) it.trusted else it.usable }?.aniListId
    }

    /** Adds AniList links (one Tracking query) and Knowledge Base kinds (types.json, read once) for type questions. */
    private suspend fun withKinds(context: Context, books: List<AssistantBook>): List<AssistantBook> = withContext(Dispatchers.IO) {
        val links = runCatching { MugiBookIdentity.matches(context) }.getOrDefault(emptyList())
            .filter { it.usable }.associate { it.mangaId to it.aniListId!! }
        books.map { b ->
            val al = links[b.mangaId]
            b.copy(aniListId = al, kbType = al?.let { runCatching { MugiKnowledge.typeOf(context, it) }.getOrNull() })
        }
    }

    /** Relations Reading Atlas already cached for this book (no new request); null when never loaded. */
    private fun cachedRelations(context: Context, aniList: Int): List<ReadingAssistantBrain.RelatedWork>? {
        val raw = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_reading_atlas"), Context.MODE_PRIVATE).let { it.getString("v2m$aniList", null) ?: it.getString("m$aniList", null) }
            ?: return null
        val o = runCatching { Json.parseToJsonElement(raw) as JsonObject }.getOrNull() ?: return null
        return ReadingAssistantBrain.relatedFromCache(o)
    }

    private fun works(r: List<ReadingAssistantBrain.RelatedWork>) = r.map {
        AtlasPlusWork(it.aniListId, it.malId, it.title, it.cover, it.anime, it.format?.lowercase()?.replace('_', ' ')?.replaceFirstChar { c -> c.uppercase() }, it.relation, it.status, null, null)
    }

    private fun progress(b: AssistantBook): String = when {
        b.readCount == 0L -> if (b.totalChapters > 0) "Not started · ${b.totalChapters} chapters" else "Not started"
        b.unreadCount > 0 -> "${b.readCount} of ${b.totalChapters} read · ${b.unreadCount} unread"
        else -> "All ${b.totalChapters} read"
    }

    private fun readRow(b: AssistantBook) = AssistantBookRow(b, progress(b), if (b.unreadCount > 0 || b.readCount == 0L) AssistantAction.ReadNext("Read", b.mangaId) else AssistantAction.OpenBook("Open", b.mangaId))

    /** Which of your books was meant; asks back when several match and none is an exact or clear first. */
    private suspend fun pickBook(title: String): Pair<AssistantBook?, AssistantMessage?> {
        val books = library().map { toBook(it) }
        val found = ReadingAssistantBrain.matchTitle(title, books)
        val q = ReadingAssistantBrain.normalize(title)
        val exact = found.firstOrNull { ReadingAssistantBrain.normalize(it.title) == q }
        return when {
            found.isEmpty() -> null to AssistantMessage(
                false, "I couldn't find \"$title\" in your Library.",
                actions = listOf(AssistantAction.SearchSources("Search sources for \"$title\"", title)),
            )
            exact != null -> exact to null
            found.size == 1 -> found.first() to null
            else -> {
                val starts = found.filter { ReadingAssistantBrain.normalize(it.title).startsWith(q) }
                if (starts.size == 1) starts.first() to null
                else null to AssistantMessage(false, "Which one?", rows = found.take(6).map { readRow(it) })
            }
        }
    }

    suspend fun answer(context: Context, text: String): AssistantMessage {
        val cmd = ReadingCommandParser.parse(text)
            ?: return AssistantMessage(false, "I didn't catch that. $HELP", actions = starters)
        val now = System.currentTimeMillis()
        return when (cmd) {
            ReadingCommand.Help -> AssistantMessage(false, HELP, actions = starters)

            is ReadingCommand.Watch -> {
                // watching belongs to Cinema: offer it, switch only on tap
                val (book, miss) = pickBook(cmd.title)
                val anime = book?.let { b -> aniListOf(context, b.mangaId)?.let { cachedRelations(context, it) } }
                    ?.let { ReadingAssistantBrain.filterRelated(it, RelatedKind.ANIME) }.orEmpty()
                when {
                    anime.isNotEmpty() && eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle != null -> AssistantMessage(
                        false, "Watching happens in Cinema. Here's what AniList lists as the anime of ${book!!.title}:",
                        actions = anime.take(4).map { AssistantAction.WatchInCinema("Watch ${it.title} in Cinema", it) },
                    )
                    book == null && miss != null -> AssistantMessage(false, "Watching happens in Cinema, and I couldn't find \"${cmd.title}\" in your Library to look up its anime.")
                    else -> AssistantMessage(false, "Watching happens in Cinema. I don't have an anime listed for ${book?.title ?: cmd.title}; open Reading Atlas once to load its connections.", actions = listOf(AssistantAction.OpenAtlas("Open Reading Atlas")))
                }
            }

            is ReadingCommand.Continue -> {
                if (cmd.title == null) {
                    val books = library().map { toBook(it) }
                    val last = ReadingAssistantBrain.lastReading(books)
                        ?: return AssistantMessage(false, "Nothing to continue yet: no book with unread chapters that you've started.")
                    AssistantMessage(false, "You were last reading ${last.title}.", rows = listOf(readRow(last)))
                } else {
                    val (book, miss) = pickBook(cmd.title)
                    miss ?: AssistantMessage(false, if (book!!.unreadCount > 0) "Here's the next chapter of ${book.title}." else "You've read every chapter of ${book.title} on this phone.", rows = listOf(readRow(book)))
                }
            }

            ReadingCommand.NewChapters -> {
                val books = ReadingAssistantBrain.newChapters(library().map { toBook(it) })
                if (books.isEmpty()) AssistantMessage(false, "No new chapters since you last read anything in your Library.")
                else AssistantMessage(false, "${books.size} of your books have new chapters since you last read them:", rows = books.take(8).map { readRow(it) })
            }

            is ReadingCommand.Recommend -> {
                var books = library().map { toBook(it) }
                if (cmd.type != null) books = withKinds(context, books)
                val list = ReadingAssistantBrain.recommend(books, now, cmd.type)
                if (list.isEmpty()) {
                    AssistantMessage(
                        false,
                        if (cmd.type == null) "I suggest from your own Library, and everything there is either in progress or finished. Try a source search for something new."
                        else "I couldn't find ${cmd.type.plural} in your Library that you haven't started or paused.",
                        actions = listOf(AssistantAction.SearchSources("Search sources", cmd.type?.label ?: "")),
                    )
                } else {
                    AssistantMessage(false, "From your Library, picked by the genres you read most:", rows = list.map { AssistantBookRow(it.book, it.reason, AssistantAction.ReadNext("Read", it.book.mangaId)) })
                }
            }

            is ReadingCommand.Find -> {
                var books = library().map { toBook(it) }
                if (cmd.type != null) books = withKinds(context, books).filter { ReadingAssistantBrain.isKind(it, cmd.type) }
                val found = if (cmd.query.isBlank()) books.sortedByDescending { it.lastRead }
                else ReadingAssistantBrain.matchTitle(cmd.query, books).ifEmpty {
                    // a word you said may be a genre ("cooking", "romance")
                    books.filter { b -> b.genres.any { it.equals(cmd.query, true) } }
                }
                val what = listOfNotNull(cmd.query.takeIf { it.isNotBlank() }?.let { "\"$it\"" }, cmd.type?.plural).joinToString(" · ")
                if (found.isEmpty()) {
                    AssistantMessage(
                        false,
                        if (cmd.type != null && cmd.query.isBlank()) "I couldn't tell any book in your Library apart as ${cmd.type.label}. Kinds come from the Knowledge Base (when published) and books' own tags."
                        else "Nothing in your Library matches $what.",
                        actions = listOfNotNull(cmd.query.takeIf { it.isNotBlank() }?.let { AssistantAction.SearchSources("Search sources for \"$it\"", it) }),
                    )
                } else {
                    AssistantMessage(
                        false, "In your Library ($what):",
                        rows = found.take(10).map { readRow(it) },
                        actions = listOfNotNull(cmd.query.takeIf { it.isNotBlank() }?.let { AssistantAction.SearchSources("Also search sources", it) }),
                    )
                }
            }

            is ReadingCommand.SearchSources -> AssistantMessage(
                false, "Searching your installed sources for \"${cmd.query}\".",
                actions = listOf(AssistantAction.SearchSources("Open search", cmd.query)),
            )

            is ReadingCommand.Related -> {
                val (book, miss) = pickBook(cmd.title)
                if (miss != null) return miss
                val al = aniListOf(context, book!!.mangaId)
                    ?: return AssistantMessage(false, "${book.title} isn't matched to AniList yet, so I can't see its sequels or adaptations. Review it in Reading Atlas › Book matches.", rows = listOf(readRow(book)))
                val rel = cachedRelations(context, al)
                    ?: return AssistantMessage(false, "Reading Atlas hasn't loaded ${book.title}'s connections yet. Open it once and ask again.", actions = listOf(AssistantAction.OpenAtlas("Open Reading Atlas")))
                val picked = ReadingAssistantBrain.filterRelated(rel, cmd.kind)
                if (picked.isEmpty()) {
                    AssistantMessage(false, when (cmd.kind) {
                        RelatedKind.ANIME -> "AniList lists no anime of ${book.title}."
                        RelatedKind.SEQUELS -> "AniList lists no sequel or prequel to ${book.title}."
                        RelatedKind.RELATED -> "AniList lists no related works for ${book.title}."
                    })
                } else {
                    val points = if (cmd.kind == RelatedKind.ANIME) withContext(Dispatchers.IO) { runCatching { MugiKnowledge.pointsForBook(context, al) }.getOrDefault(emptyList()) } else emptyList()
                    val bridgeNote = points.firstOrNull()?.let { p ->
                        val where = listOfNotNull(p.chapter?.let { "chapter $it" }, p.volume?.let { "volume $it" }).joinToString(", ")
                        if (where.isNotEmpty()) " A reviewed source (${p.confidence}) says to continue from $where after the anime." else null
                    }.orEmpty()
                    val list = picked.take(8).joinToString("\n") { "• ${it.title} — ${it.relation}${it.format?.let { f -> " · " + f.lowercase().replace('_', ' ') } ?: ""}" }
                    AssistantMessage(
                        false, "As AniList states it for ${book.title}:\n$list$bridgeNote",
                        actions = buildList {
                            if (cmd.kind == RelatedKind.ANIME && eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle != null) {
                                picked.take(3).forEach { add(AssistantAction.WatchInCinema("Watch ${it.title} in Cinema", it)) }
                            }
                            if (cmd.kind == RelatedKind.ANIME) add(AssistantAction.OpenTool("Story Bridge", ReadingTool.BRIDGE, book.copy(aniListId = al), works(rel)))
                            if (cmd.kind != RelatedKind.ANIME) {
                                picked.filter { !it.anime }.take(3).forEach { add(AssistantAction.SearchSources("Find ${it.title}", it.title)) }
                                add(AssistantAction.OpenTool("Universe", ReadingTool.UNIVERSE, book.copy(aniListId = al), works(rel)))
                            }
                        },
                    )
                }
            }

            is ReadingCommand.Tool -> {
                if (cmd.tool == ReadingTool.ATLAS) return AssistantMessage(false, "Reading Atlas maps your books' sequels, spin-offs and adaptations.", actions = listOf(AssistantAction.OpenAtlas("Open Reading Atlas")))
                val title = cmd.title ?: return AssistantMessage(false, "Which book? For example \"${toolWord(cmd.tool)} Frieren\".")
                val (book, miss) = pickBook(title)
                if (miss != null) return miss
                // Story tools give chapter numbers: only for books linked by a tracker or confirmed by you
                val al = aniListOf(context, book!!.mangaId, trustedOnly = true)
                val rel = al?.let { cachedRelations(context, it) }.orEmpty()
                if ((cmd.tool == ReadingTool.BRIDGE || cmd.tool == ReadingTool.UNIVERSE) && al == null) {
                    return AssistantMessage(false, "${book.title} isn't linked by a tracker or confirmed yet, so Story Bridge and Universe can't place it. Confirm it in Reading Atlas › Book matches.")
                }
                if (cmd.tool == ReadingTool.BRIDGE && rel.none { it.anime }) {
                    return AssistantMessage(false, "AniList lists no anime of ${book.title} in Reading Atlas' copy, so there's nothing to bridge.", actions = listOf(AssistantAction.OpenAtlas("Open Reading Atlas")))
                }
                val note = when (cmd.tool) {
                    ReadingTool.MEMORY -> "Story Memory recaps only what you've already read."
                    ReadingTool.PLAN -> "Plan works out how long catching up takes from your own chapters."
                    ReadingTool.BRIDGE -> "Story Bridge shows where the anime stops only when a cited source states it."
                    else -> "Universe lists every connected work as AniList states it."
                }
                AssistantMessage(false, note, actions = listOf(AssistantAction.OpenTool(toolLabel(cmd.tool) + " · " + book.title, cmd.tool, book.copy(aniListId = al), works(rel))))
            }
        }
    }

    private fun toolWord(t: ReadingTool) = when (t) { ReadingTool.MEMORY -> "recap"; ReadingTool.PLAN -> "plan"; ReadingTool.BRIDGE -> "bridge"; else -> "universe" }
    private fun toolLabel(t: ReadingTool) = when (t) { ReadingTool.MEMORY -> "Story Memory"; ReadingTool.PLAN -> "Plan"; ReadingTool.BRIDGE -> "Story Bridge"; ReadingTool.UNIVERSE -> "Universe"; ReadingTool.ATLAS -> "Reading Atlas" }

    /** The chapter you're on (the reader keeps your page), or the first unread one. */
    internal suspend fun readNext(context: Context, mangaId: Long): Boolean {
        val next = withContext(Dispatchers.IO) {
            runCatching { Injekt.get<GetNextChapters>().await(mangaId, onlyUnread = true).firstOrNull() }.getOrNull()
        } ?: return false
        context.startActivity(ReaderActivity.newIntent(context, next.mangaId, next.id))
        return true
    }
}

private class AssistantPalette(val modern: Boolean) {
    val bg = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
    val glass = if (modern) Brush.verticalGradient(listOf(Color(0xE8272729), Color(0xF0151517))) else Brush.verticalGradient(listOf(Color(0xFF48321D), Color(0xFF302116)))
    val border = if (modern) Color(0xFF313133) else Color(0xFFC79B50)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF5D99A)
    val muted = if (modern) Color(0xFFB4B5BA) else Color(0xFFC8BAA5)
    val accent = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFD9A441)
    val onAccent = if (modern) Color(0xFF2A0508) else Color(0xFF2A1A08)
    val userBubble = if (modern) Color(0xFF373739) else Color(0xFF5A3D1E)
}

private fun Context.activity(): Activity? = generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/**
 * The panel. Place once where the Library is shown (HomeScreen does); it appears when
 * [MugiReadingAssistant.open] is called.
 */
@Composable
fun MugiReadingAssistantHost() {
    val visible by MugiReadingAssistant.visible.collectAsState()
    if (!visible) return
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val pal = remember { AssistantPalette(eu.kanade.tachiyomi.EmbeddedHost.isMugiModern || !eu.kanade.tachiyomi.EmbeddedHost.isMugi) }
    val messages by MugiReadingAssistant.messages.collectAsState()
    val busy by MugiReadingAssistant.busy.collectAsState()
    var input by remember { mutableStateOf("") }
    var tool by remember { mutableStateOf<AssistantAction.OpenTool?>(null) }

    fun submit(text: String) {
        val q = text.trim()
        if (q.isEmpty() || busy) return
        MugiReadingAssistant.add(AssistantMessage(true, q))
        MugiReadingAssistant.setBusy(true)
        scope.launch {
            val reply = runCatching { MugiReadingAssistant.answer(context, q) }
                .getOrElse { AssistantMessage(false, "Something went wrong looking that up.") }
            MugiReadingAssistant.setBusy(false)
            MugiReadingAssistant.add(reply)
        }
    }

    fun run(action: AssistantAction) {
        when (action) {
            is AssistantAction.Ask -> submit(action.text)
            is AssistantAction.ReadNext -> scope.launch {
                if (!MugiReadingAssistant.readNext(context, action.mangaId)) navigator?.push(MangaScreen(action.mangaId))
                MugiReadingAssistant.close()
            }
            is AssistantAction.OpenBook -> { MugiReadingAssistant.close(); navigator?.push(MangaScreen(action.mangaId)) }
            is AssistantAction.SearchSources -> { MugiReadingAssistant.close(); navigator?.push(GlobalSearchScreen(action.query)) }
            is AssistantAction.OpenAtlas -> { MugiReadingAssistant.close(); navigator?.push(eu.kanade.presentation.more.atlas2.MugiAtlas2Screen()) }
            is AssistantAction.OpenTool -> tool = action
            is AssistantAction.WatchInCinema -> {
                val w = action.work
                context.activity()?.let { a ->
                    eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle?.invoke(a, w.aniListId, w.malId, w.format == "MOVIE", w.title, w.cover)
                }
                MugiReadingAssistant.close()
            }
        }
    }

    // a request handed over from Cinema's assistant (or a caller) is asked at once
    LaunchedEffect(Unit) { MugiReadingAssistant.takePending()?.let { submit(it) } }
    val pendingNow by MugiReadingAssistant.pending.collectAsState()
    LaunchedEffect(pendingNow) { if (pendingNow != null) MugiReadingAssistant.takePending()?.let { submit(it) } }

    // the phone's own speech recognizer, asked to prefer offline recognition
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { submit(it) }
    }
    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask the Library")
        runCatching { voice.launch(intent) }.onFailure {
            android.widget.Toast.makeText(context, "Voice input isn't available on this phone", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(onDismissRequest = { MugiReadingAssistant.close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(pal.bg)
                .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Reading Assistant", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            fontFamily = if (pal.modern) null else eu.kanade.presentation.components.MugiPlayfair)
                        Text("Your Library on this phone · nothing is sent", color = pal.muted, fontSize = 12.sp)
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Close") { MugiReadingAssistant.close() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = pal.text)
                    }
                }
                val listState = rememberLazyListState()
                LaunchedEffect(messages.size, busy) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1 + if (busy) 1 else 0) }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Bubble(pal, AssistantMessage(false, "Ask about your Library: continue a book, find a manhwa, see what has new chapters, or open Story tools.", actions = MugiReadingAssistant.starters), ::run)
                        }
                    }
                    items(messages) { m -> Bubble(pal, m, ::run) }
                    if (busy) item { Text("Looking…", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(4.dp)) }
                }
                // input: text, mic (phone's recognizer), send
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(pal.glass)
                            .border(1.dp, pal.border, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (input.isEmpty()) Text("Ask about your Library", color = pal.muted, fontSize = 15.sp)
                        BasicTextField(
                            value = input, onValueChange = { input = it }, singleLine = true,
                            textStyle = TextStyle(color = pal.text, fontSize = 15.sp), cursorBrush = SolidColor(pal.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submit(input); input = "" }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    RoundButton(pal, Icons.Rounded.Mic, "Speak", filled = false) { startVoice() }
                    Spacer(Modifier.width(6.dp))
                    RoundButton(pal, Icons.AutoMirrored.Rounded.Send, "Send", filled = true) { submit(input); input = "" }
                }
            }
        }
        tool?.let { t ->
            val aniList = t.book.aniListId ?: 0
            ReadingAtlasToolPage(t.tool, t.book.mangaId, aniList, t.book.title, t.works) { tool = null }
        }
    }
}

@Composable
private fun RoundButton(pal: AssistantPalette, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .then(if (filled) Modifier.background(pal.accent) else Modifier.border(1.dp, pal.border, CircleShape))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = if (filled) pal.onAccent else pal.text, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun Bubble(pal: AssistantPalette, m: AssistantMessage, onAction: (AssistantAction) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start) {
        Box(
            Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(18.dp))
                .then(if (m.fromUser) Modifier.background(pal.userBubble) else Modifier.background(pal.glass).border(1.dp, pal.border, RoundedCornerShape(18.dp)))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) { Text(m.text, color = pal.text, fontSize = 14.5.sp, lineHeight = 20.sp) }
        m.rows.forEach { r ->
            Row(
                Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(pal.glass)
                    .border(1.dp, pal.border, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClickLabel = r.action.label) { onAction(r.action) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(model = r.book.cover, contentDescription = null, modifier = Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(6.dp)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.book.title, color = pal.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(r.detail, color = pal.muted, fontSize = 12.sp, maxLines = 2)
                }
                Text(r.action.label, color = pal.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
        if (m.actions.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                m.actions.forEach { a ->
                    Text(
                        a.label, color = pal.text, fontSize = 13.sp, maxLines = 1,
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, pal.accent.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClickLabel = a.label) { onAction(a) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
