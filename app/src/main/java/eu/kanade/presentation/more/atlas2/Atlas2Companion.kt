package eu.kanade.presentation.more.atlas2

import tachiyomi.presentation.core.components.withToTop
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.more.MugiCompanion
import eu.kanade.presentation.more.MugiCompanionBackfill
import androidx.compose.runtime.collectAsState
import eu.kanade.presentation.more.MugiReadingAssistant
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CPage(val title: String) {
    HOME("Companion"), PEOPLE("Characters & aliases"), WORLD("World & factions"), GLOSSARY("Glossary"),
    SEARCH("Chapter search"), MEMORY("Story Memory"), NOTES("Notes & theories"), NAME("Character"),
}

/**
 * Companion for novels you read (opt-in per book, per profile, on this phone only): only paragraphs you have
 * actually read are processed (MugiCompanion's read boundary), so everything here is spoiler-safe by construction.
 * Every entry shows its status (extracted / uncertain / your edit / catalog). Never Secret Library books.
 */
@Composable
internal fun CompanionTab(model: Atlas2Model, width: Atlas2Rules.Width) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadLibrary() }
    val lib = model.library
    if (lib == null) { A2Skeleton(listOf(120.dp, 150.dp, 150.dp)); return }
    // recently read first (the picker searches and filters; image books are listed as not supported)
    // every book: novels from their text, image books (manga, manhwa, manhua, webtoons) through optional on-device
    // text recognition of downloaded chapters
    val novels = remember(lib) { MugiCompanionBackfill.pickerOrder(lib, "", { it.title }, { it.lastRead }) }
    var picking by remember { mutableStateOf(false) }
    if (novels.isEmpty()) {
        A2Empty("No books in your Library", "Companion keeps a private directory of characters, places and terms for books you read. Add a book to your Library to start.")
        return
    }
    val book = novels.firstOrNull { it.mangaId == model.companionBook } ?: novels.first()
    var version by remember { mutableIntStateOf(0) }
    var data by remember(book.mangaId) { mutableStateOf<MugiCompanion.Data?>(null) }
    LaunchedEffect(book.mangaId, version) { data = withContext(Dispatchers.IO) { MugiCompanion.load(context, book.mangaId) } }
    // kept through rotation / fold changes (and per book)
    var page by androidx.compose.runtime.saveable.rememberSaveable(book.mangaId) { mutableStateOf(CPage.HOME) }
    var selectedName by androidx.compose.runtime.saveable.rememberSaveable(book.mangaId) { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != CPage.HOME) { page = if (page == CPage.NAME) CPage.PEOPLE else CPage.HOME }
    val edit: ((MugiCompanion.Data) -> MugiCompanion.Data) -> Unit = { change ->
        scope.launch { MugiCompanion.edit(context, book.mangaId, change); version++ }
    }
    val openName: (String) -> Unit = { n -> selectedName = n; page = CPage.NAME }
    // catalog verification (weekly, books identified on AniList only): names you met that the catalog lists → "catalog"
    var bookAniList by remember(book.mangaId) { mutableStateOf<Int?>(null) }
    LaunchedEffect(book.mangaId) {
        bookAniList = withContext(Dispatchers.IO) { runCatching { eu.kanade.presentation.more.MugiBookIdentity.matches(context).firstOrNull { it.mangaId == book.mangaId && it.usable }?.aniListId }.getOrNull() }
    }
    LaunchedEffect(book.mangaId, data?.enabled) {
        if (data?.enabled != true) return@LaunchedEffect
        val al = withContext(Dispatchers.IO) { runCatching { eu.kanade.presentation.more.MugiBookIdentity.matches(context).firstOrNull { it.mangaId == book.mangaId && it.usable }?.aniListId }.getOrNull() }
        if (al != null) { withContext(Dispatchers.IO) { runCatching { MugiCompanion.verifyWithCatalog(context, book.mangaId, al) } }; version++ }
    }
    // backup / restore: this profile's Companion data through the system file picker (Secret Library never included)
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(MugiCompanion.export(context).toByteArray()) } != null }.getOrDefault(false) }
            android.widget.Toast.makeText(context, if (ok) "Companion backup saved" else "Couldn't save the backup", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { MugiCompanion.import(context, it.readBytes().decodeToString()) } }.getOrNull() ?: -1 }
            android.widget.Toast.makeText(context, if (n >= 0) "Merged Companion data for $n books" else "That file isn't a Companion backup", android.widget.Toast.LENGTH_SHORT).show()
            version++
        }
    }
    val d = data

    val home: LazyListScope.() -> Unit = home@{
        if (width != Atlas2Rules.Width.EXPANDED && novels.size > 1) item("pick") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${novels.size} books · recently read first", color = A2.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                A2Button("Change book", filled = false, icon = Icons.Outlined.Search) { picking = true }
            }
        }
        item("head") { Header(book, d, model.kinds[book.mangaId]) }
        if (d == null) { item("ld") { A2Skeleton(listOf(64.dp, 150.dp)) }; return@home }
        item("optin") {
            A2Switch(
                "Companion for this book", "Builds a private directory from the chapters you read — on this phone, for this profile only.",
                d.enabled, Icons.Outlined.AutoStories,
            ) { on ->
                scope.launch {
                    MugiCompanion.setEnabled(context, book.mangaId, on); version++
                    // turning it on for a book you've been reading: process what you've already read (offline only)
                    // (image books: text recognition is a separate choice in the card below)
                    if (on && book.read > 0) MugiCompanionBackfill.start(context, book.mangaId, online = false)
                    if (!on) MugiCompanionBackfill.cancel(book.mangaId)
                }
            }
        }
        if (d.enabled) item("backfill") { BackfillCard(book, d, ocrScript(model.kinds[book.mangaId].orEmpty())) { version++ } }
        if (!d.enabled && d.names.isEmpty()) {
            item("inv") {
                A2Empty(
                    "Your reading companion",
                    if (book.read > 0) "Turn it on: the ${book.read} chapters you've already read are processed on this phone (downloaded ones at once; others from the book's source only if you ask), then it keeps up as you read — never ahead of where you are."
                    else "Turn it on and keep reading: characters, places and groups you meet are recorded as you go, never ahead of where you are.",
                )
            }
            return@home
        }
        item("tiles") {
            val people = Atlas2Rules.people(d).size
            val world = Atlas2Rules.world(d).size
            A2TileGrid(
                Atlas2Rules.tileColumns(width).coerceAtMost(3),
                listOf<@Composable (Modifier) -> Unit>(
                    { m -> A2Tile(Icons.Outlined.Groups, "Characters & aliases", "$people recorded · other names", m) { page = CPage.PEOPLE } },
                    { m -> A2Tile(Icons.Outlined.Map, "World & factions", "$world places and groups", m) { page = CPage.WORLD } },
                    { m -> A2Tile(Icons.Outlined.AutoStories, "Glossary", "${d.glossary.size} terms, your definitions", m) { page = CPage.GLOSSARY } },
                    { m -> A2Tile(Icons.Outlined.Search, "Chapter search", "Find a moment in what you've read", m) { page = CPage.SEARCH } },
                    { m -> A2Tile(Icons.Outlined.History, "Story Memory", "Who you met in your last chapters", m) { page = CPage.MEMORY } },
                    { m -> A2Tile(Icons.Outlined.EditNote, "Notes & theories", "${d.noteItems.size} notes", m) { page = CPage.NOTES } },
                ),
            )
        }
        val recent = MugiCompanion.recent(d).filter { it.kind == MugiCompanion.Kind.PERSON || it.kind == MugiCompanion.Kind.UNKNOWN }.take(8)
        item("rh") { A2Section("Recently encountered characters", "In your last chapters, and where you first met them") }
        if (recent.isEmpty()) item("rz") { A2Note("Nobody recorded yet — names appear after you've read a little with Companion on.") }
        items(recent, key = { "rc-${it.name}" }) { n -> NameRow(n) { openName(n.name) } }
        item("resume") {
            A2Button("Resume reading", modifier = Modifier.fillMaxWidth().padding(12.dp), icon = Icons.Outlined.PlayArrow) {
                scope.launch {
                    if (!MugiReadingAssistant.readNext(context, book.mangaId)) {
                        android.widget.Toast.makeText(context, "No unread chapter on this phone.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        item("backup") {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                A2Button("Back up", filled = false) { exportLauncher.launch("mugiverse-companion.json") }
                A2Button("Restore", filled = false) { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            }
        }
        item("store") {
            val size = remember(version) { MugiCompanion.sizeBytes(context, book.mangaId) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Stored on this phone: ${(size + 1023) / 1024} KB · nothing is sent anywhere", color = A2.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (size > 0) Text(
                    "Clear", color = A2.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.a2ClickText("Clear Companion data for ${book.title}") { MugiCompanion.clear(context, book.mangaId); version++ }.padding(8.dp),
                )
            }
        }
    }

    val sub: LazyListScope.() -> Unit = sub@{
        val dd = d ?: return@sub
        item("back") { A2Button("‹ ${if (page == CPage.NAME) "Characters" else "Companion"}", filled = false, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { page = if (page == CPage.NAME) CPage.PEOPLE else CPage.HOME } }
        when (page) {
            CPage.PEOPLE, CPage.WORLD -> {
                val list = if (page == CPage.PEOPLE) Atlas2Rules.people(dd) else Atlas2Rules.world(dd)
                item("h") { A2Section(page.title, "From the chapters you read · tap one to confirm, fix or add notes") }
                if (list.isEmpty()) item("z") { A2Empty("Nothing recorded yet", "Keep reading with Companion on.") }
                items(list, key = { "n-${it.name}" }) { n -> NameRow(n) { openName(n.name) } }
                // owner request Dec 18: see the whole cast early (asks first, may spoil)
                if (page == CPage.PEOPLE) item("all-cast") {
                    eu.kanade.presentation.more.MugiAllCharacters(
                        book.mangaId, bookAniList, A2.Text, A2.Muted, A2.Accent,
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp)).background(A2.Card).padding(14.dp),
                    )
                }
            }
            CPage.NAME -> item("name") { NameDetail(dd, selectedName, edit, openName) }
            CPage.GLOSSARY -> item("g") { GlossaryPage(dd, edit) }
            CPage.SEARCH -> item("s") { SearchPage(dd) { chapterId -> context.startActivity(ReaderActivity.newIntent(context, book.mangaId, chapterId)) } }
            CPage.MEMORY -> item("m") { MemoryPage(dd, openName) }
            CPage.NOTES -> item("nt") { NotesPage(dd, edit) }
            CPage.HOME -> {}
        }
    }

    if (picking) CompanionBookPicker(lib, book.mangaId, onDismiss = { picking = false }) { model.companionBook = it; picking = false }
    if (width == Atlas2Rules.Width.EXPANDED) {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(0.34f), state = model.list("companion.left").withToTop(), contentPadding = PaddingValues(vertical = 8.dp)) {
                item("h") { A2Section("Your novels") }
                item("hs") { A2Button("Search books", filled = false, icon = Icons.Outlined.Search, modifier = Modifier.padding(horizontal = 12.dp)) { picking = true } }
                items(novels, key = { "nvl-${it.mangaId}" }) { b ->
                    A2Row(b.cover, b.title, "Read ${b.read} of ${b.total}", coverWidth = 40.dp, onClickLabel = "Show ${b.title}", onClick = { model.companionBook = b.mangaId })
                }
            }
            LazyColumn(Modifier.weight(0.66f), state = model.list("companion.${book.mangaId}.$page").withToTop(), contentPadding = PaddingValues(bottom = 24.dp)) { if (page == CPage.HOME) home() else sub() }
        }
        return
    }
    LazyColumn(state = model.list("companion.${book.mangaId}.$page").withToTop(), contentPadding = PaddingValues(bottom = 24.dp)) { if (page == CPage.HOME) home() else sub() }
}

@Composable
private fun Header(book: Atlas2Model.LibBook, d: MugiCompanion.Data?, kind: String?) {
    A2Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            A2Cover(book.cover, Modifier.width(84.dp).aspectRatio(2f / 3f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                A2Title(book.title, size = 20)
                Text(kind?.takeIf { it.isNotBlank() } ?: if (book.isNovel) "Novel" else "Comic", color = A2.Muted, fontSize = 13.sp)
                val ch = d?.let { Atlas2Rules.lastChapter(it) }
                Text(ch?.let { "Chapter $it" } ?: "Read ${book.read} of ${book.total} chapters", color = A2.Text, fontSize = 14.sp)
                A2ShieldPill(if (d?.enabled == true) "Spoiler Shield active · only what you've read" else "Spoiler Shield active")
            }
        }
    }
}

@Composable
private fun NameRow(n: MugiCompanion.Name, onClick: () -> Unit) {
    A2Row(
        cover = null, showCover = false, title = n.name,
        subtitle = Atlas2Rules.firstRecorded(n),
        detail = listOfNotNull(
            "${n.count} mentions",
            n.aliases.takeIf { it.isNotEmpty() }?.let { "also: " + it.joinToString() },
            n.suggestedAliases.takeIf { it.isNotEmpty() }?.let { "maybe: " + it.joinToString() },
        ).joinToString(" · "),
        pill = { A2Pill(Atlas2Rules.statusLabel(n.status), if (n.status == MugiCompanion.Status.CONFIRMED) A2.Good else if (n.status == MugiCompanion.Status.UNCERTAIN) A2.Warn else A2.Muted) },
        onClickLabel = "Open ${n.name}", onClick = onClick,
    )
}

@Composable
private fun NameDetail(d: MugiCompanion.Data, name: String?, edit: ((MugiCompanion.Data) -> MugiCompanion.Data) -> Unit, openName: (String) -> Unit) {
    val n = name?.let { d.names[it] } ?: run { A2Note("This name is no longer in the directory."); return }
    fun update(change: (MugiCompanion.Name) -> MugiCompanion.Name) = edit { data -> data.names[n.name]?.let { data.copy(names = data.names + (n.name to change(it))) } ?: data }
    var note by remember(n.name) { mutableStateOf(n.note.orEmpty()) }
    Column {
        A2Section(n.name, listOf(
            when (n.kind) { MugiCompanion.Kind.PERSON -> "Person"; MugiCompanion.Kind.PLACE -> "Place"; MugiCompanion.Kind.GROUP -> "Group"; else -> "Kind unknown" },
            Atlas2Rules.firstRecorded(n),
        ).joinToString(" · "))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            A2Pill(Atlas2Rules.statusLabel(n.status))
            Atlas2Rules.chapterNo(n.lastChapter)?.let { A2Pill("Last recorded: Chapter $it", A2.Muted) }
        }
        if (n.aliases.isNotEmpty()) A2Note("Other names (confirmed by you): " + n.aliases.joinToString(), color = A2.Text)
        n.suggestedAliases.forEach { a ->
            A2Row(
                cover = null, showCover = false, title = "Same as $a?", subtitle = "Suggestion only — the name appears inside “$a”",
                trailing = {
                    Text("Confirm", color = A2.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(8.dp).a2ClickText("Confirm $a as another name of ${n.name}") {
                        update { it.copy(aliases = (it.aliases + a).distinct(), suggestedAliases = it.suggestedAliases - a) }
                    })
                },
            )
        }
        val withNames = MugiCompanion.mentionedWith(d, n.name)
        if (withNames.isNotEmpty()) {
            A2Section("Often mentioned with", "Counted from the same paragraphs — not a relationship")
            withNames.forEach { (o, c) -> A2Row(null, o, "$c paragraphs together", showCover = false, onClickLabel = "Open $o", onClick = { openName(o) }) }
        }
        d.appearances[n.name]?.takeIf { it.isNotEmpty() }?.let { chs ->
            A2Note("Met in chapters: " + chs.sorted().take(40).mapNotNull { Atlas2Rules.chapterNo(it) }.joinToString(", ") + if (chs.size > 40) "…" else "", color = A2.Text)
        }
        val rels = d.relations.filter { (it.a == n.name || it.b == n.name) && it.status != MugiCompanion.Status.DISMISSED }
        if (rels.isNotEmpty()) {
            A2Section("Relationships", "Only what a sentence you read states — tap Confirm or Not right")
            rels.forEach { r ->
                A2Row(
                    null, Atlas2Rules.relationText(r), listOfNotNull(Atlas2Rules.chapterNo(r.chapter)?.let { "Chapter $it" }, r.quote).joinToString(" · "),
                    showCover = false,
                    pill = { A2Pill(Atlas2Rules.statusLabel(r.status), if (r.status == MugiCompanion.Status.CONFIRMED) A2.Good else A2.Muted) },
                    trailing = {
                        if (r.status != MugiCompanion.Status.CONFIRMED) Text("Confirm", color = A2.Accent, fontSize = 13.sp, modifier = Modifier.a2ClickText("Confirm relationship") {
                            edit { dd -> dd.copy(relations = dd.relations.map { if (it == r) it.copy(status = MugiCompanion.Status.CONFIRMED) else it }) }
                        }.padding(8.dp))
                        Text("Not right", color = A2.Accent, fontSize = 13.sp, modifier = Modifier.a2ClickText("Dismiss relationship") {
                            edit { dd -> dd.copy(relations = dd.relations.map { if (it == r) it.copy(status = MugiCompanion.Status.DISMISSED) else it }) }
                        }.padding(8.dp))
                    },
                )
            }
        }
        A2Section("Your note")
        A2TextField(note, { note = it }, "What you know about ${n.name}", singleLine = false)
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            A2Button("Save note") { update { it.copy(note = note.trim().ifEmpty { null }) } }
            if (n.status != MugiCompanion.Status.CONFIRMED) A2Button("Confirm", filled = false) { update { it.copy(status = MugiCompanion.Status.CONFIRMED) } }
            A2Button("Not a name", filled = false) { update { it.copy(status = MugiCompanion.Status.DISMISSED) } }
        }
    }
}

@Composable
private fun GlossaryPage(d: MugiCompanion.Data, edit: ((MugiCompanion.Data) -> MugiCompanion.Data) -> Unit) {
    var term by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    Column {
        A2Section("Glossary", "Terms and your own definitions")
        if (d.glossary.isEmpty()) A2Note("No terms yet. Definitions are always yours — nothing is filled in automatically.")
        d.glossary.forEach { g ->
            A2Row(
                null, g.term, g.text, showCover = false,
                trailing = { Text("Remove", color = A2.Accent, fontSize = 13.sp, modifier = Modifier.padding(8.dp).a2ClickText("Remove ${g.term}") { edit { it.copy(glossary = it.glossary - g) } }) },
            )
        }
        val suggested = d.suggestedTerms.entries.filter { (t, c) -> c >= 2 && d.glossary.none { it.term.equals(t, true) } }.sortedByDescending { it.value }.take(8)
        if (suggested.isNotEmpty()) {
            A2Note("Terms you've met often (suggestions — tap one to define it):")
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggested.map { it.key }) { t -> A2Chip(t, term == t) { term = t } }
            }
        }
        A2TextField(term, { term = it }, "Term")
        A2TextField(text, { text = it }, "Your definition", singleLine = false)
        A2Button("Add term", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), enabled = term.isNotBlank() && text.isNotBlank()) {
            val t = term.trim(); val x = text.trim()
            edit { it.copy(glossary = it.glossary.filter { g -> !g.term.equals(t, true) } + MugiCompanion.Glossary(t, x)) }
            term = ""; text = ""
        }
    }
}

@Composable
private fun SearchPage(d: MugiCompanion.Data, onOpen: (Long) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Pair<Long, Int>>?>(null) }
    Column {
        A2Section("Chapter search", "Words from the chapters you've read with Companion on")
        A2TextField(q, { q = it }, "A name, a place, a word…", leading = Icons.Outlined.Search, onSubmit = { hits = MugiCompanion.search(d, q) })
        when (val h = hits) {
            null -> A2Note("Only chapters Companion has processed are searched; the text itself isn't stored — just where words appear.")
            else -> if (h.isEmpty()) A2Note("No paragraph has all of these words.") else h.take(40).forEach { (chapterId, p) ->
                val ch = Atlas2Rules.chapterNo(d.chapterNumbers[chapterId])
                A2Row(null, (ch?.let { "Chapter $it" } ?: "A chapter you read") + " · paragraph ${p + 1}", "Open the chapter", showCover = false, onClickLabel = "Open chapter", onClick = { onOpen(chapterId) })
            }
        }
    }
}

@Composable
private fun MemoryPage(d: MugiCompanion.Data, openName: (String) -> Unit) {
    Column {
        A2Section("Story Memory", "Who you met in your most recent chapters")
        val chapters = d.recentChapters.reversed().filter { d.seenIn[it].orEmpty().isNotEmpty() }
        if (chapters.isEmpty()) A2Note("Nothing yet — read a chapter with Companion on.")
        chapters.forEach { id ->
            val names = d.seenIn[id].orEmpty().mapNotNull { d.names[it] }.filter { it.status != MugiCompanion.Status.DISMISSED && it.status != MugiCompanion.Status.UNCERTAIN }
            if (names.isEmpty()) return@forEach
            A2Panel {
                Text(Atlas2Rules.chapterNo(d.chapterNumbers[id])?.let { "Chapter $it" } ?: "A recent chapter", color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(names.joinToString { it.name }, color = A2.Muted, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                d.recaps[id]?.takeIf { it.isNotEmpty() }?.let { r ->
                    A2Pill("extracted", A2.Muted, modifier = Modifier.padding(top = 6.dp))
                    r.forEach { line -> Text("“$line”", color = A2.Text, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
            }
        }
        A2Note("Recaps are sentences taken from chapters you've read (chosen by names and terms), never rewritten or summarised by AI.")
    }
}

@Composable
private fun NotesPage(d: MugiCompanion.Data, edit: ((MugiCompanion.Data) -> MugiCompanion.Data) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Long?>(null) }
    val ch = Atlas2Rules.lastChapter(d)?.toFloatOrNull()
    Column {
        A2Section("Notes & theories", "Yours only — on this phone, for this profile")
        A2TextField(query, { query = it }, "Search your notes", leading = Icons.Outlined.Search)
        val allTags = d.noteItems.flatMap { it.tags }.distinct().sorted()
        if (allTags.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(allTags) { t -> A2Chip("#$t", tagFilter == t) { tagFilter = if (tagFilter == t) null else t } }
        }
        Atlas2Rules.filterNotes(d.noteItems, query, tagFilter).forEach { n ->
            if (editing == n.id) {
                var draft by remember(n.id) { mutableStateOf(n.text) }
                var draftTags by remember(n.id) { mutableStateOf(n.tags.joinToString(" ")) }
                A2TextField(draft, { draft = it }, "Note", singleLine = false)
                A2TextField(draftTags, { draftTags = it }, "Tags (space separated)")
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    A2Button("Save") { edit { dd -> dd.copy(noteItems = dd.noteItems.map { if (it.id == n.id) it.copy(text = draft.trim(), tags = Atlas2Rules.tagsOf(draftTags)) else it }) }; editing = null }
                    A2Button("Cancel", filled = false) { editing = null }
                }
            } else A2Row(
                null, n.text, listOfNotNull(n.chapter?.let { "Chapter ${Atlas2Rules.chapterNo(it)}" }, n.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" }).joinToString(" · ").ifEmpty { null },
                showCover = false, onClickLabel = "Edit note", onClick = { editing = n.id },
                trailing = { Text("Delete", color = A2.Accent, fontSize = 13.sp, modifier = Modifier.a2ClickText("Delete note") { edit { dd -> dd.copy(noteItems = dd.noteItems.filter { it.id != n.id }) } }.padding(8.dp)) },
            )
        }
        A2TextField(text, { text = it }, "A note, a theory, a prediction…", singleLine = false)
        A2TextField(tags, { tags = it }, "Tags (optional, space separated)")
        A2Button("Add note", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), enabled = text.isNotBlank()) {
            val t = text.trim(); val tg = Atlas2Rules.tagsOf(tags)
            edit { dd -> dd.copy(noteItems = dd.noteItems + MugiCompanion.Note((dd.noteItems.maxOfOrNull { it.id } ?: 0L) + 1, t, tg, System.currentTimeMillis(), ch)) }
            text = ""; tags = ""
        }
    }
}

/** A text action with a 48 dp touch target and a TalkBack label. */
internal fun Modifier.a2ClickText(label: String, onClick: () -> Unit): Modifier =
    this.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(8.dp))
        .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)

/**
 * Previously read chapters: what Companion has processed, and processing the rest (on this phone first; the book's
 * source only when you ask) with progress, pause / resume, cancel and retry. Counts are what really happened; the
 * details (text recognition, privacy) live behind the ⓘ button instead of filling the card.
 */
@Composable
private fun BackfillCard(book: Atlas2Model.LibBook, d: MugiCompanion.Data, script: eu.kanade.presentation.more.MugiOcr.Script, onChanged: () -> Unit) {
    val context = LocalContext.current
    val all by MugiCompanionBackfill.progress.collectAsState()
    val p = all[book.mangaId]
    var info by remember { mutableStateOf(false) }
    // the directory refreshes as chapters are processed
    LaunchedEffect(p?.done, p?.state) { if (p != null) onChanged() }
    val processedChapters = d.processed.count { it.value > 0f }
    // what the chapters turned out to be when opened wins over the category
    val images = when (p?.format) {
        MugiCompanionBackfill.Format.IMAGES, MugiCompanionBackfill.Format.MIXED -> true
        MugiCompanionBackfill.Format.TEXT -> false
        null -> !book.isNovel
    }
    if (info) CompanionInfoDialog(images) { info = false }
    A2Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Chapters you've read", color = A2.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("${book.read} read · $processedChapters in Companion", color = A2.Muted, fontSize = 13.sp)
            }
            androidx.compose.material3.IconButton(onClick = { info = true }) {
                androidx.compose.material3.Icon(Icons.Outlined.Info, contentDescription = "How Companion reads chapters", tint = A2.Muted)
            }
        }
        when {
            p != null && p.active -> {
                A2Progress(if (p.total > 0) p.done.toFloat() / p.total else 0f, Modifier.padding(top = 8.dp))
                val line = when {
                    p.state == MugiCompanionBackfill.State.PAUSED -> "Paused · ${p.done} of ${p.total}"
                    p.total == 0 -> p.waiting ?: p.note ?: "Getting ready…"
                    else -> "${p.done} of ${p.total}" + (p.current?.let { " · $it" } ?: "")
                }
                Text(line, color = A2.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                if (p.waiting != null && p.total > 0) Text("${p.waiting} — continues by itself", color = A2.Warn, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p.state == MugiCompanionBackfill.State.PAUSED) A2Button("Resume", filled = false) { MugiCompanionBackfill.resume(book.mangaId) }
                    else A2Button("Pause", filled = false) { MugiCompanionBackfill.pause(book.mangaId) }
                    A2Button("Cancel", filled = false) { MugiCompanionBackfill.cancel(book.mangaId) }
                }
            }
            else -> {
                p?.note?.let { Text(it, color = A2.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                val missing = p?.skipped?.let { (it[MugiCompanionBackfill.Skip.NEEDS_SOURCE] ?: 0) + (it[MugiCompanionBackfill.Skip.NOT_DOWNLOADED] ?: 0) } ?: 0
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    A2Button(if (images) "Read text from pages" else "Process read chapters", filled = true) {
                        MugiCompanionBackfill.start(context, book.mangaId, online = false, ocr = images, script = script)
                    }
                    if (p != null && p.failed.isNotEmpty()) A2Button("Retry ${p.failed.size}", filled = false) { MugiCompanionBackfill.retryFailed(context, book.mangaId) }
                }
                // fetching is always your choice: only read chapters, only from the book's own source, nothing saved
                A2Button(
                    if (missing > 0) "Fetch $missing missing chapters from the source" else "Fetch missing chapters from the source",
                    filled = false, modifier = Modifier.padding(top = 6.dp),
                ) { MugiCompanionBackfill.start(context, book.mangaId, online = true, ocr = images, script = script) }
            }
        }
    }
}

/** The details that used to fill the card: where the text comes from, text recognition, privacy. */
@Composable
private fun CompanionInfoDialog(images: Boolean, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("OK") } },
        title = { Text("How Companion reads chapters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Only chapters you've read are used — never anything ahead of where you are.", fontSize = 14.sp)
                Text("Text chapters (novels) are read directly. Image chapters (manga, manhwa, manhua, webtoons) need text recognition: speech bubbles and captions are recognised on this phone by ML Kit through Google Play services, which downloads its models the first time.", fontSize = 14.sp)
                Text("Each chapter is checked when it's opened, so a book is handled by what its chapters really are, not only by its category.", fontSize = 14.sp)
                Text("Chapters on this phone (downloaded or local) go first. Missing ones are fetched only when you press Fetch — from the book's own source, like opening them in the reader — and aren't saved as downloads.", fontSize = 14.sp)
                Text("It pauses while you read or search and on battery saver, and keeps what's done if it stops. Everything stays on this phone, for this profile only; Secret Library books are never processed.", fontSize = 14.sp)
                if (images) Text("Recognised text is kept per chapter for this profile and cleared with Companion's data.", fontSize = 13.sp, color = A2.Muted)
            }
        },
    )
}

/** Searchable book picker: recently read first; novels selectable; image books shown as not supported (no OCR). */
@Composable
private fun CompanionBookPicker(lib: List<Atlas2Model.LibBook>, current: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var q by remember { mutableStateOf("") }
    var novelsOnly by remember { mutableStateOf(false) }
    val list = remember(lib, q, novelsOnly) {
        MugiCompanionBackfill.pickerOrder(lib.filter { !novelsOnly || it.isNovel }, q, { it.title }, { it.lastRead }).take(200)
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(0.94f).fillMaxSize(0.86f).a2Card(radius = 22.dp).padding(vertical = 10.dp)) {
            A2Section("Choose a book")
            A2TextField(q, { q = it }, "Search your Library", leading = Icons.Outlined.Search)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                A2Chip("Novels", novelsOnly) { novelsOnly = true }
                A2Chip("All books", !novelsOnly) { novelsOnly = false }
            }
            LazyColumn(Modifier.weight(1f)) {
                if (list.isEmpty()) item("none") { A2Note("No book matches.", Modifier.padding(top = 8.dp)) }
                items(list, key = { "pk-${it.mangaId}" }) { b ->
                    A2Row(
                        b.cover, b.title,
                        listOfNotNull(
                            "Read ${b.read} of ${b.total}" + if (b.isNovel) " · novel" else " · comic",
                            "Current".takeIf { b.mangaId == current },
                        ).joinToString(" · "),
                        coverWidth = 40.dp,
                        onClickLabel = "Use Companion for ${b.title}",
                        onClick = { onPick(b.mangaId) },
                    )
                }
            }
            A2Button("Close", filled = false, modifier = Modifier.padding(horizontal = 12.dp)) { onDismiss() }
        }
    }
}

/** Which recogniser to try first for a book (Latin is always tried too: most translated pages are in English). */
private fun ocrScript(kind: String): eu.kanade.presentation.more.MugiOcr.Script = when {
    kind.contains("manhwa", true) -> eu.kanade.presentation.more.MugiOcr.Script.KOREAN
    kind.contains("manhua", true) -> eu.kanade.presentation.more.MugiOcr.Script.CHINESE
    kind.contains("manga", true) -> eu.kanade.presentation.more.MugiOcr.Script.JAPANESE
    else -> eu.kanade.presentation.more.MugiOcr.Script.LATIN
}
