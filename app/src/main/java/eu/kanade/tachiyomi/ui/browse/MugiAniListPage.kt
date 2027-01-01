package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiShelfRow
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.more.MugiSourceFind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniListBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.webview.WebViewScreen
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.Source
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.presentation.core.components.withToTop
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)

/** The page behind a row's arrow, and what a search on AniList found. */
internal fun mugiAniListScreen(kind: Kind, novels: Boolean, words: String? = null) = MugiShelfScreen(
    title = words ?: MugiAniList.name(kind), line = "AniList", kindName = kind.name, ids = listOf(MugiAniList.ID),
    genre = (if (novels) "n" else "m") + words.orEmpty(), novel = novels,
)

internal fun openMugiAniListRow(kind: Kind, novels: Boolean, push: (Screen) -> Unit) {
    val screen = mugiAniListScreen(kind, novels)
    MugiShelfPage.open(screen, MugiAniList.shelf(kind, novels)?.books.orEmpty())
    push(screen)
}

/** What tapping a book of AniList does: one in your Library opens, for the rest a sheet finds where to read it. */
@Composable
internal fun rememberMugiAniListTap(push: (Screen) -> Unit): (Manga) -> Unit {
    var book by remember { mutableStateOf<MugiAniListBook?>(null) }
    book?.let { MugiAniListSheet(it, push) { book = null } }
    return { manga ->
        val tapped = MugiAniList.book(manga)
        val mine = tapped?.let { MugiAniList.mine(it) }
        if (mine != null) push(MangaScreen(mine)) else book = tapped
    }
}

/** The same for a book of a story, which isn't in any row. */
@Composable
internal fun rememberMugiStoryTap(push: (Screen) -> Unit): (MugiAniListBook) -> Unit {
    var book by remember { mutableStateOf<MugiAniListBook?>(null) }
    LaunchedEffect(Unit) { MugiAniList.know() }
    book?.let { MugiAniListSheet(it, push) { book = null } }
    return { b -> MugiAniList.mine(b)?.let { push(MangaScreen(it)) } ?: run { book = b } }
}

internal fun mugiAniListPage(novels: Boolean) = if (novels) "al-n" else "al-m"

/** AniList's rows as you set them up, the ones you turned off too. */
internal fun mugiAniListRows(novels: Boolean): List<eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf> {
    val setup = MugiRowSetup.of(mugiAniListPage(novels))
    return MugiRowSetup.arranged(MugiAniList.kinds(novels).mapNotNull { MugiAniList.shelf(it, novels) }, setup.order) { it.kind.name }.map { r -> setup.looks[r.kind.name]?.let { r.copy(look = it) } ?: r }
}

/** AniList's own tab on Home: the same cards and rows as everywhere. */
@Composable
internal fun MugiAniListFront(novels: Boolean, push: (Screen) -> Unit) {
    var again by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(novels, again, MugiDiscoverBooks.round.intValue) {
        loading = true
        try { MugiAniList.load(novels, again = again > 0) } finally { loading = false }
    }
    val tap = rememberMugiAniListTap(push)
    val actions = MugiShelfActions(onOpen = tap)
    val glass = eu.kanade.presentation.components.LocalMugiGlass.current
    eu.kanade.presentation.browse.MugiPageColors(glass, mugiAniListRows(novels).filter { it.kind.name !in MugiRowSetup.of(mugiAniListPage(novels)).off })
    if (!glass) eu.kanade.presentation.browse.MugiHomeGlow.Of(MugiAniList.kinds(novels).firstNotNullOfOrNull { MugiAniList.shelf(it, novels)?.books?.ifEmpty { null } })
    eu.kanade.presentation.browse.MugiPull(refresh = { MugiAniList.load(novels, again = true) }) { LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState().withToTop(), contentPadding = PaddingValues(bottom = 130.dp)) {
        if (!MugiAniList.any(novels) && MugiAniList.failed.value && !loading) {
            item(key = "none") { HomeNote("AniList didn't answer", "It may be busy. Your sources still work.", "Try again") { again++ } }
        } else {
            val rows = mugiAniListRows(novels)
            val page = mugiAniListPage(novels)
            val shown = rows.filter { it.kind.name !in MugiRowSetup.of(page).off }
            items(shown, key = { it.kind.name }, contentType = { it.look }) { r ->
                val edit = eu.kanade.presentation.browse.mugiRowEdit(page, rows.map { it.kind.name }, shown.map { it.kind.name }, r.kind.name, r.look)
                MugiShelfRow(r, novels, actions, edit = edit) { openMugiAniListRow(r.kind, novels, push) }
            }
        }
    } }
}

// ---- where to read it ----

private enum class Part { FIND, NAMES, DETAILS }

/** "AniList has no chapters. Read it from:" and the sources of yours that have it (owner-approved picture, Dec 28). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiAniListSheet(book: MugiAniListBook, push: (Screen) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var part by remember(book.key) { mutableStateOf(Part.FIND) }
    var opening by remember { mutableStateOf(false) }
    val asked = remember(book.key) { runCatching { MugiSourceFind.suitableSources(book.novel).first.size }.getOrDefault(0) }
    var done by remember(book.key) { mutableStateOf(false) }
    val result by produceState<MugiSourceFind.Result?>(null, book.key) {
        if (asked > 0) runCatching { MugiSourceFind.checkFlow(context, book.work()).collect { value = it } }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        done = true
    }
    // the best one of each source; sure ones first
    fun sure(h: MugiSourceFind.Hit) = h.verified || sameName(book, h.title)
    val hits = result?.hits.orEmpty().sortedWith(compareByDescending<MugiSourceFind.Hit> { it.verified }.thenByDescending { sure(it) }).distinctBy { it.sourceId }
    val best = hits.firstOrNull { sure(it) }

    fun open(hit: MugiSourceFind.Hit) {
        if (opening) return
        opening = true
        scope.launch {
            val id = MugiSourceFind.openableMangaId(MugiSourceFind.Result(MugiSourceFind.State.FOUND, listOf(hit.copy(verified = true))))
            opening = false
            if (id != null) {
                onDismiss()
                push(MangaScreen(id, true))
            }
        }
    }

    fun go(screen: Screen) {
        onDismiss()
        push(screen)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        Text(
            book.title, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
        )
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (part) {
                Part.FIND -> {
                    Label("${book.site} has no chapters. Read it from:")
                    hits.forEach { h ->
                        Line({ HitIcon(h) }, h.sourceName, if (sure(h)) "Found" else "Maybe: ${h.title}") { open(h) }
                    }
                    when {
                        asked == 0 -> Line({ RowIcon(Icons.Outlined.Extension) }, "Get extensions", "You have no ${if (book.novel) "novel" else "manga"} source that can look for it") {
                            go(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS))
                        }
                        !done -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = MugiScreenColors.Accent, strokeWidth = 2.dp)
                            Text("Looking in your sources", color = Soft, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp))
                        }
                        else -> foundLine(hits.size, asked, result?.failed ?: 0)?.let { Label(it) }
                    }
                    Label("Or")
                    Line({ RowIcon(Icons.Outlined.Search) }, "Search by another name", "If none of these is right") { part = Part.NAMES }
                    Line({ RowIcon(Icons.AutoMirrored.Outlined.MenuBook) }, "Book details", "Story, genres and its ${book.site} page") { part = Part.DETAILS }
                }
                Part.NAMES -> {
                    Back { part = Part.FIND }
                    Label("Search your sources for:")
                    book.names.take(10).forEach { name ->
                        Line({ RowIcon(Icons.Outlined.Search) }, name, null) { go(if (book.novel) NovelGlobalSearchScreen(name) else GlobalSearchScreen(name)) }
                    }
                }
                Part.DETAILS -> {
                    Back { part = Part.FIND }
                    Text(
                        listOfNotNull(book.authors.firstOrNull(), book.status, book.size, book.score?.let { "☆ $it%" }).joinToString("  ·  "),
                        color = Soft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (book.genres.isNotEmpty()) Text(book.genres.joinToString(", "), color = Soft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
                    Text(book.story ?: "${book.site} has no story for it.", color = Ink, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
                    Line({ RowIcon(Icons.Outlined.Public) }, "Open on ${book.site}", "Characters and more like this") { go(WebViewScreen(url = book.web, initialTitle = book.title)) }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 20.dp).heightIn(min = 52.dp).clip(CircleShape)
                .background(mugiMain(MugiScreenColors.Accent)).clickable(role = Role.Button) { if (best != null) open(best) else onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (best != null) "Read on ${best.sourceName}" else "Close", color = Color(0xFF17171A), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

/** Pure (tested): lists of a source rarely say who wrote it, so a short name like "Overlord" is never checked twice; the same name is enough to offer it. */
internal fun sameName(book: MugiAniListBook, title: String): Boolean {
    fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    return plain(title).let { t -> t.isNotEmpty() && book.names.any { plain(it) == t } }
}

/** Pure (tested): what the look came to, in one line; null when every source has it. A source that didn't answer is never "not found". */
internal fun foundLine(found: Int, asked: Int, failed: Int): String? {
    val quiet = failed.coerceIn(0, (asked - found).coerceAtLeast(0))
    val not = asked - found - quiet
    fun many(n: Int) = if (n == 1) "1 source" else "$n sources"
    val without = when {
        not <= 0 -> null
        found == 0 && quiet == 0 -> "None of your sources has it"
        found == 0 -> "Not found in ${many(not)}"
        else -> "Not found in $not more"
    }
    return listOfNotNull(without, if (quiet > 0) "${many(quiet)} didn't answer" else null).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun Label(text: String) = Text(text, color = Soft, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 6.dp))

@Composable
private fun Back(onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = MugiScreenColors.Accent, modifier = Modifier.size(20.dp))
        Text("Back", color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun RowIcon(icon: ImageVector) = Icon(icon, contentDescription = null, tint = Soft, modifier = Modifier.size(24.dp))

@Composable
private fun HitIcon(hit: MugiSourceFind.Hit) {
    val source = remember(hit.sourceId) {
        Injekt.get<SourceManager>().get(hit.sourceId)?.let { Source(it.id, it.lang, it.name, supportsLatest = false, isStub = false, isJsSource = it is eu.kanade.tachiyomi.jsplugin.source.JsSource) }
    }
    if (source != null) SourceIcon(source = source, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)))
}

@Composable
private fun Line(icon: @Composable () -> Unit, name: String, line: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF26272B)).clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { icon() }
        Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) {
            Text(name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, color = Soft, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Soft, modifier = Modifier.size(20.dp))
    }
}
