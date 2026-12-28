package eu.kanade.presentation.more.atlas2

import tachiyomi.presentation.core.components.withToTop
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import eu.kanade.presentation.more.AtlasPlusWork
import eu.kanade.presentation.more.MugiBookIdentity
import eu.kanade.presentation.more.MugiBookMatchesScreen
import eu.kanade.presentation.more.MugiReadingAtlasScreen
import eu.kanade.presentation.more.ReadingAtlasToolPage
import eu.kanade.presentation.more.ReadingTool
import eu.kanade.presentation.more.findInSources
import eu.kanade.presentation.more.statusText
import kotlinx.coroutines.launch

/**
 * Story Paths: one book at a time — where you are, how its story is told across formats (stated relations only),
 * main story and extras, and the Universe / Story Bridge / Planner tools (books identified for sure only).
 */
@Composable
internal fun StoryPathsTab(model: Atlas2Model, width: Atlas2Rules.Width, refresh: Int) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(refresh) { model.loadAtlas(force = refresh > 0) }
    LaunchedEffect(Unit) { model.loadLibrary() }
    // identification finishing (or your confirmations) reloads the paths
    val idChanged by MugiBookIdentity.changed.collectAsState()
    LaunchedEffect(idChanged) { if (idChanged > model.idSeen && model.atlas != null) model.loadAtlas(force = false, changed = true) }

    val r = model.atlas
    if (r == null) {
        when (model.atlasLoad) {
            Atlas2Model.Load.ERROR -> A2Empty("Couldn't load your story paths", "The catalogs couldn't be reached and nothing is saved yet.", "Retry") { scope.launch { model.loadAtlas(false) } }
            else -> A2Skeleton(listOf(64.dp, 170.dp, 120.dp, 140.dp))
        }
        return
    }
    val books = remember(r) { r.books.filter { it.mangaId > 0 } }
    if (books.isEmpty()) {
        A2Empty(
            "No story paths yet",
            "Story Paths follow books in your regular Library that are identified in a catalog. Identify your books to see their sequels, extras and adaptations.",
            "Matching & sources",
        ) { navigator?.push(MugiBookMatchesScreen()) }
        return
    }
    // recently read first (Library history), then by title
    val ordered = remember(books, model.library) {
        eu.kanade.presentation.more.MugiCompanionBackfill.pickerOrder(books, "", { it.title }, { model.libBook(it.mangaId)?.lastRead ?: 0L })
    }
    val book = books.firstOrNull { it.mangaId == model.selectedBook } ?: ordered.first()
    var picking by remember { mutableStateOf(false) }
    if (picking) StoryBookPicker(model, ordered, book.mangaId, onDismiss = { picking = false }) { model.selectedBook = it; picking = false }
    val find: (AtlasPlusWork) -> Unit = { w ->
        findInSources(scope, context, navigator, w.title, w.aniListId, w.ref.ifEmpty { "al:${w.id}" }, w.format?.contains("ovel", true) == true, w.status)
    }
    val open: (AtlasPlusWork) -> Unit = { w ->
        if (w.anime) watchInCinema(context, w.aniListId, w.malId ?: w.ref.takeIf { it.startsWith("mal:") }?.removePrefix("mal:")?.toIntOrNull(), w.format == "Movie", w.title, w.cover)
        else find(w)
    }
    val banner: LazyListScope.() -> Unit = {
        if (model.atlasLoad == Atlas2Model.Load.OFFLINE) item("off") { A2Banner("Offline · showing your last saved story paths.", "Retry") { scope.launch { model.loadAtlas(false) } } }
        else if (r.failed && !r.fromCache) item("part") { A2Banner("Some books couldn't be loaded right now.", "Retry") { scope.launch { model.loadAtlas(true) } } }
    }

    if (width == Atlas2Rules.Width.EXPANDED) {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(0.42f), state = model.list("paths.left").withToTop(), contentPadding = PaddingValues(vertical = 8.dp)) {
                banner()
                item("h") { A2Section("Your stories", "${books.size} identified books") { A2Button("Search", filled = false, icon = Icons.Outlined.Search) { picking = true } } }
                items(ordered, key = { "pick-${it.mangaId}" }) { b ->
                    A2Row(
                        cover = Atlas2Model.coverOf(b), title = b.title, subtitle = b.tracking ?: pathSummary(b), coverWidth = 44.dp,
                        onClickLabel = "Show ${b.title}", onClick = { model.selectedBook = b.mangaId },
                        trailing = { if (b.mangaId == book.mangaId) Text("●", color = A2.Accent, modifier = Modifier.padding(horizontal = 8.dp)) },
                    )
                }
            }
            LazyColumn(Modifier.weight(0.58f), state = model.list("paths.book.${book.mangaId}").withToTop(), contentPadding = PaddingValues(bottom = 24.dp)) { bookDetail(model, book, open) }
        }
        return
    }
    LazyColumn(state = model.pathsList.withToTop(), contentPadding = PaddingValues(bottom = 24.dp)) {
        banner()
        item("picker") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${books.size} identified books · recently read first", color = A2.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                A2Button("Change book", filled = false, icon = Icons.Outlined.Search) { picking = true }
            }
        }
        bookDetail(model, book, open)
    }
}

private fun pathSummary(b: MugiReadingAtlasScreen.Book): String = buildList {
    b.main.size.takeIf { it > 0 }?.let { add("$it in the main story") }
    b.extras.size.takeIf { it > 0 }?.let { add("$it extras") }
    b.works.count { it.anime }.takeIf { it > 0 }?.let { add("$it on screen") }
}.joinToString(" · ").ifEmpty { "No related works stated" }

private fun LazyListScope.bookDetail(model: Atlas2Model, book: MugiReadingAtlasScreen.Book, open: (AtlasPlusWork) -> Unit) {
    item("hero-${book.mangaId}") { Hero(model, book) }
    item("chain-${book.mangaId}") { Chain(model, book, open) }
    item("paths-${book.mangaId}") { MainAndExtras(book, Atlas2Model.coverOf(book), open) }
    item("tools-${book.mangaId}") { Tools(model, book) }
}

@Composable
private fun Hero(model: Atlas2Model, book: MugiReadingAtlasScreen.Book) {
    val lib = model.libBook(book.mangaId)
    val kind = Atlas2Rules.bookKind(model.kinds[book.mangaId].orEmpty(), lib?.isNovel == true)
    Box(Modifier.fillMaxWidth().height(150.dp)) {
        A2Cover(Atlas2Model.coverOf(book), Modifier.fillMaxSize(), radius = 0.dp)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to A2.Bg.copy(alpha = 0.35f), 1f to A2.Bg)))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 10.dp)) {
            A2Title(book.title, size = 26)
            Text(pathSummary(book), color = A2.Muted, fontSize = 13.sp, maxLines = 2)
        }
    }
    A2Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            A2Cover(Atlas2Model.coverOf(book), Modifier.width(76.dp).aspectRatio(2f / 3f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, color = A2.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(kind, model.kinds[book.mangaId]?.takeIf { it.isNotBlank() && !it.equals(kind, true) }).joinToString(" · "), color = A2.Muted, fontSize = 13.sp)
                book.tracking?.let { Text("AniList · $it", color = A2.Accent, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                val p = lib?.let { Atlas2Rules.progress(it.read, it.total) }
                if (p != null) {
                    Text(p.first, color = A2.Text, fontSize = 13.sp)
                    A2Progress(p.second)
                } else if (lib == null) Text("Progress loading…", color = A2.Muted, fontSize = 12.sp)
                else Text("No chapters on this phone yet", color = A2.Muted, fontSize = 12.sp)
            }
        }
        if (!book.trusted) Text(book.source, color = A2.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Story Relationship: original → your book → adaptations, each with its stated size only. */
@Composable
private fun Chain(model: Atlas2Model, book: MugiReadingAtlasScreen.Book, open: (AtlasPlusWork) -> Unit) {
    val lib = model.libBook(book.mangaId)
    val chain = remember(book, lib?.isNovel) { Atlas2Rules.storyChain(book.title, Atlas2Rules.bookKind(model.kinds[book.mangaId].orEmpty(), lib?.isNovel == true), book.works) }
    if (chain.size < 2) return
    A2Section("Story Relationship", "How this story is told across formats, as the catalogs state it")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        chain.forEachIndexed { i, n ->
            if (i > 0) Text("→", color = A2.Accent, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 6.dp))
            val w = n.work
            Column(
                Modifier.width(128.dp).heightIn(min = 118.dp).a2Card(radius = 14.dp, selected = false)
                    .then(if (w != null) Modifier.clickable(role = Role.Button, onClickLabel = (if (w.anime) "Watch " else "Find ") + w.title) { open(w) } else Modifier)
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val art = n.work?.cover ?: if (n.work == null) Atlas2Model.coverOf(book) else null
                if (art != null) A2Cover(art, Modifier.width(64.dp).aspectRatio(2f / 3f))
                else Icon(if (n.label == "Anime" || n.label == "Movie") Icons.Outlined.Movie else Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = A2.Accent)
                Text(n.label, color = A2.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("(${n.role})", color = A2.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2)
                Text(n.title, color = A2.Text, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(n.detail ?: "Length unknown", color = A2.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (n.more > 0) Text("+${n.more} more", color = A2.Accent, fontSize = 11.sp)
            }
        }
    }
    A2Note("Only relations a catalog states. Which chapters an adaptation covers is shown in Story Bridge when a cited source states it.")
}

@Composable
private fun MainAndExtras(book: MugiReadingAtlasScreen.Book, cover: Any?, open: (AtlasPlusWork) -> Unit) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable(book.mangaId) { mutableIntStateOf(0) }
    val (main, extras) = remember(book) { Atlas2Rules.mainAndExtras(book.works) }
    // your book is part of its own main story (it was counted as 0 when nothing else was stated)
    val before = main.filter { it.relation == "Prequel" }
    val after = main.filter { it.relation != "Prequel" }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).a2Card(radius = 22.dp).padding(3.dp)) {
        listOf("Main Story" to main.size + 1, "Extras" to extras.size).forEachIndexed { i, (l, n) ->
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).then(if (tab == i) Modifier.a2Card(radius = 20.dp, selected = true) else Modifier)
                    .clickable(role = Role.Tab, onClickLabel = l) { tab = i },
                contentAlignment = Alignment.Center,
            ) { Text("$l · $n", color = if (tab == i) A2.OnAccent else A2.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
    if (tab == 0) {
        Column {
            before.forEach { w -> WorkRow(w, open) }
            A2Row(cover = cover, title = book.title, coverWidth = 48.dp, subtitle = "Your book · main story", pill = { A2Pill("Reading", A2.Accent) })
            after.forEach { w -> WorkRow(w, open) }
        }
        if (main.isEmpty()) A2Note("No prequels or sequels are stated for this book — it's the whole main story as far as the catalogs say.")
        return
    }
    val list = extras
    if (list.isEmpty()) {
        A2Note("No side stories, spin-offs or alternative versions are stated.")
        return
    }
    Column {
        list.forEach { w ->
            A2Row(
                cover = w.cover, title = w.title, coverWidth = 48.dp,
                subtitle = listOfNotNull(w.relation, w.format, w.dateText).joinToString(" · "),
                detail = listOfNotNull(Atlas2Rules.unitsText(w.units), statusText(w.status)).joinToString(" · ").ifEmpty { null },
                onClickLabel = "Find ${w.title} in your sources", onClick = { open(w) },
            )
        }
    }
}

@Composable
private fun Tools(model: Atlas2Model, book: MugiReadingAtlasScreen.Book) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    var page by androidx.compose.runtime.saveable.rememberSaveable(book.mangaId) { mutableStateOf<ReadingTool?>(null) }
    if (!book.trusted) {
        // what exactly would be confirmed: the catalog entry, how it was found, and why it matters
        var match by remember(book.mangaId) { mutableStateOf<MugiBookIdentity.Match?>(null) }
        var done by remember(book.mangaId) { mutableStateOf(false) }
        LaunchedEffect(book.mangaId) {
            match = withContext(Dispatchers.IO) { runCatching { MugiBookIdentity.matches(context).firstOrNull { it.mangaId == book.mangaId } }.getOrNull() }
        }
        val m = match
        val pick = m?.choices?.firstOrNull { it.aniListId == book.aniListId && book.aniListId > 0 } ?: m?.choices?.firstOrNull()
        A2Panel {
            Text("Is this the right catalog entry for your book?", color = A2.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                A2Cover(pick?.cover ?: m?.cover ?: book.cover, Modifier.width(56.dp).aspectRatio(2f / 3f))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(pick?.title ?: book.title, color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val facts = listOfNotNull(
                        (pick?.format ?: m?.kindLabel)?.takeIf { it.isNotBlank() },
                        pick?.year?.toString(),
                        (pick?.authors ?: m?.authors)?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (facts.isNotBlank()) Text(facts, color = A2.Muted, fontSize = 12.sp, maxLines = 2)
                    Text("Your book: ${book.title}", color = A2.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("How it was found: " + (m?.source?.ifBlank { null } ?: book.source.ifBlank { "by title" }), color = A2.Muted, fontSize = 12.sp, maxLines = 2)
                }
            }
            Text(
                "A matching title isn't proof: a novel and its comic, or two editions, often share a name. Universe, Story Bridge " +
                    "and Planner use chapter numbers, so they stay off until you confirm. Check the format, author and year.",
                color = A2.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp),
            )
            if (done) Text("Confirmed — loading the tools…", color = A2.Good, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            else Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                A2Button("Yes, this is my book") {
                    if (book.aniListId > 0) MugiBookIdentity.confirm(context, book.mangaId, book.aniListId)
                    else MugiBookIdentity.confirmIds(context, book.mangaId, book.ids)
                    done = true
                }
                A2Button("No, choose another", filled = false) { navigator?.push(MugiBookMatchesScreen(focus = book.mangaId)) }
            }
        }
        return
    }
    val hasAnime = book.works.any { it.anime }
    val franchise = eu.kanade.tachiyomi.EmbeddedHost.openFranchise?.takeIf { book.aniListId > 0 }
    if (franchise != null) A2Row(
        cover = null, showCover = false, title = "Complete Franchise",
        subtitle = "Every work around this story — story, release and recommended order, with sources",
        onClickLabel = "Open Complete Franchise", onClick = { context.activity()?.let { franchise(it, book.aniListId, book.title) } },
        modifier = Modifier.padding(top = 6.dp),
    )
    A2TileGrid(
        3,
        listOf<@Composable (Modifier) -> Unit>(
            { m -> A2TileV(Icons.Outlined.Public, "Universe", "Every connected work", m) { page = ReadingTool.UNIVERSE } },
            { m -> A2TileV(Icons.Outlined.Link, "Story Bridge", if (hasAnime) "Book and screen, side by side" else "No adaptation stated", m, enabled = hasAnime) { page = ReadingTool.BRIDGE } },
            { m -> A2TileV(Icons.Outlined.CalendarMonth, "Planner", "Plan your catch-up", m) { page = ReadingTool.PLAN } },
        ),
        Modifier.padding(top = 8.dp),
    )
    page?.let { t -> ReadingAtlasToolPage(t, book.mangaId, book.aniListId, book.title, book.works) { page = null } }
}

/** Vertical tile (icon above the title) for the three Story Paths tools. */
@Composable
private fun A2TileV(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 112.dp).a2Card(radius = 16.dp).clickable(enabled = enabled, role = Role.Button, onClickLabel = "Open $title", onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) A2.Accent else A2.Muted)
        Text(title, color = if (enabled) A2.Text else A2.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(subtitle, color = A2.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WorkRow(w: AtlasPlusWork, open: (AtlasPlusWork) -> Unit) {
    A2Row(
        cover = w.cover, title = w.title, coverWidth = 48.dp,
        subtitle = listOfNotNull(w.relation, w.format, w.dateText).joinToString(" · "),
        detail = listOfNotNull(Atlas2Rules.unitsText(w.units), statusText(w.status)).joinToString(" · ").ifEmpty { null },
        onClickLabel = "Find ${w.title} in your sources", onClick = { open(w) },
    )
}

/** Searchable book selection (recently read first) instead of a long horizontal rail. */
@Composable
private fun StoryBookPicker(model: Atlas2Model, books: List<MugiReadingAtlasScreen.Book>, current: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var q by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf<Boolean?>(null) } // null = all, true = novels, false = comics
    val list = remember(books, q, kindFilter) {
        eu.kanade.presentation.more.MugiCompanionBackfill.pickerOrder(
            books.filter { b -> kindFilter == null || (model.libBook(b.mangaId)?.isNovel == true) == kindFilter },
            q, { it.title }, { model.libBook(it.mangaId)?.lastRead ?: 0L },
        )
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(0.94f).fillMaxSize(0.86f).a2Card(radius = 22.dp).padding(vertical = 10.dp)) {
            A2Section("Choose a book")
            A2TextField(q, { q = it }, "Search your identified books", leading = Icons.Outlined.Search)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                A2Chip("All", kindFilter == null) { kindFilter = null }
                A2Chip("Novels", kindFilter == true) { kindFilter = true }
                A2Chip("Manga & comics", kindFilter == false) { kindFilter = false }
            }
            LazyColumn(Modifier.weight(1f)) {
                if (list.isEmpty()) item("none") { A2Note("No book matches.", Modifier.padding(top = 8.dp)) }
                items(list, key = { "spk-${it.mangaId}" }) { b ->
                    A2Row(
                        Atlas2Model.coverOf(b), b.title, listOfNotNull(b.tracking, "Current".takeIf { b.mangaId == current }).joinToString(" · ").ifEmpty { pathSummary(b) },
                        coverWidth = 40.dp, onClickLabel = "Show ${b.title}", onClick = { onPick(b.mangaId) },
                    )
                }
            }
            A2Button("Close", filled = false, modifier = Modifier.padding(horizontal = 12.dp)) { onDismiss() }
        }
    }
}
