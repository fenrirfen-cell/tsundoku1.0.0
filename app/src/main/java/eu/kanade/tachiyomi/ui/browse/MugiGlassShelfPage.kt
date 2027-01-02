package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.MugiGlassBookCard
import eu.kanade.presentation.browse.MugiGlassBookLine
import eu.kanade.presentation.browse.MugiGlassCover
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.mugiAuthorOf
import eu.kanade.presentation.browse.mugiCoversAcross
import eu.kanade.presentation.browse.mugiTagsOf
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.drawMugiGlass
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.mugiBackdrop
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassSolid
import androidx.compose.ui.input.nestedscroll.nestedScroll
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** How the books of a list are shown; one button goes from one to the next (owner-approved, Dec 30). */
internal enum class MugiBookLook(val title: String) {
    CARDS("Cards"), COVERS("Covers"), LIST("List");

    val next: MugiBookLook get() = entries[(ordinal + 1) % entries.size]
    val icon get() = when (this) {
        CARDS -> Icons.Outlined.ViewAgenda
        COVERS -> Icons.Outlined.GridView
        LIST -> Icons.AutoMirrored.Outlined.ViewList
    }

    companion object {
        private fun prefs() = runCatching {
            Injekt.get<android.app.Application>().getSharedPreferences("mugi_read_bar", android.content.Context.MODE_PRIVATE)
        }.getOrNull()

        /** The same everywhere, and remembered. */
        var now by mutableStateOf(entries.firstOrNull { it.name == prefs()?.getString("book_look", null) } ?: CARDS)
            private set

        fun use(l: MugiBookLook) {
            now = l
            prefs()?.edit()?.putString("book_look", l.name)?.apply()
        }
    }
}

/** What a search in a list finds. Plain words, tested. */
internal object MugiBookFind {
    class Book(val title: String, val author: String?, val tags: List<String>)

    /** The tags of these books by name, with how many have each. [words]: only the ones with that in it. */
    fun tags(books: List<List<String>>, picked: Collection<String>, words: String, most: Int = 30): List<Pair<String, Int>> {
        val all = LinkedHashMap<String, Pair<String, Int>>()
        books.forEach { b -> b.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.forEach { t -> all.merge(t.lowercase(), t to 1) { a, _ -> a.first to a.second + 1 } } }
        val off = picked.map { it.lowercase() }.toSet()
        val w = words.trim().lowercase()
        return all.filter { (k, _) -> k !in off && w in k }.values.sortedByDescending { it.second }.take(most).sortedBy { it.first.lowercase() }
    }

    /** Every picked tag, and every word somewhere in the name, the writer or the tags. */
    fun hit(b: Book, picked: Collection<String>, words: String): Boolean {
        val mine = b.tags.map { it.trim().lowercase() }
        if (!picked.all { it.lowercase() in mine }) return false
        val text = (listOfNotNull(b.title, b.author) + b.tags).joinToString(" ").lowercase()
        return words.trim().lowercase().split(' ').filter { it.isNotEmpty() }.all { it in text }
    }
}

/** Behind a row's All button: the look button, and one search for names, writers and tags. */
@Composable
internal fun MugiGlassShelfPage(page: MugiShelfPage, title: String, line: String, novel: Boolean, actions: MugiShelfActions, start: List<String> = emptyList(), bar: (@Composable () -> Unit)? = null, onBack: () -> Unit) {
    val look = MugiBookLook.now
    val list = rememberLazyListState()
    var find by rememberSaveable { mutableStateOf(false) }
    var words by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf(start) }
    val busy = tags.isNotEmpty() || words.isNotBlank()
    // one you didn't want is gone at once
    val no = MugiForYou.no.value
    // the site can't always leave a tag out: a book goes as soon as its tags are known
    val not = if (page.kind == MugiRowPlan.Kind.GENRES) eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish.read(page.genre).copy(with = emptyList()) else null
    val books = if (not != null && not.without.isNotEmpty()) page.books.filter { not.allows(mugiTagsOf(it.manga, novel)) } else if (page.kind == MugiRowPlan.Kind.FORYOU) page.books.filter { MugiRowPlan.same(it.manga.title) !in no } else page.books.toList()
    LaunchedEffect(books.size) { MugiBookFacts.ask(books.map { it.manga.title }, novel) }
    val shown = if (!busy) books else books.filter { MugiBookFind.hit(MugiBookFind.Book(actions.titleOf(it.manga), mugiAuthorOf(it.manga, novel), mugiTagsOf(it.manga, novel)), tags, words) }

    // near the end: the next page. While you search, a few pages and then only when you ask, so a rare name doesn't load a whole site
    var spare by remember { mutableIntStateOf(3) }
    LaunchedEffect(words, tags) {
        spare = 3
        list.scrollToItem(0)
    }
    val near by remember(page) { derivedStateOf { list.layoutInfo.let { i -> (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 4 } } }
    LaunchedEffect(page, busy) {
        snapshotFlow { listOf(near, page.next, page.end || page.failed, spare > 0) }.collect { (want, _, stop, left) ->
            if (want == true && stop == false && (!busy || left == true)) {
                if (busy) spare--
                page.more()
            }
        }
    }
    // the bar goes away while you go down and is back with a little up
    var away by remember { mutableStateOf(false) }
    val follow = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, from: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y < -2f) away = true else if (available.y > 2f) away = false
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    fun close() {
        find = false
        words = ""
    }
    BackHandler(enabled = find || tags.isNotEmpty()) { if (find) close() else tags = emptyList() }
    DisposableEffect(Unit) {
        MugiGlass.over++
        onDispose { MugiGlass.over-- }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalMugiGlass provides true) {
        Column(Modifier.fillMaxSize().mugiBackdrop(books.firstOrNull()?.manga?.asMangaCover()).statusBarsPadding().imePadding()) {
            Header(title, line, look, find, tags.isNotEmpty(), words, { words = it }, onBack = { if (find) close() else onBack() }, onFind = { if (find) close() else find = true }) {
                MugiBookLook.use(look.next)
                list.requestScrollToItem(0)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val across = when (look) {
                    MugiBookLook.COVERS -> mugiCoversAcross(maxWidth.value)
                    else -> if (maxWidth >= 600.dp) 2 else 1
                }
                val rows = remember(shown, across) { shown.chunked(across) }
                val pickable = if (find) MugiBookFind.tags(books.map { mugiTagsOf(it.manga, novel) }, tags, words) else emptyList()
                // they come in above the first book: go up to them
                LaunchedEffect(find, pickable.isNotEmpty()) { if (find) list.scrollToItem(0) }
                LazyColumn(
                    Modifier.fillMaxSize().nestedScroll(follow).then(if (look == MugiBookLook.CARDS) Modifier else Modifier.panel(list)), state = list,
                    contentPadding = PaddingValues(top = 10.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (bar != null) 130.dp else 28.dp),
                ) {
                    if (pickable.isNotEmpty()) item(key = "tags") { Tags(pickable) { tags = tags + it; close() } }
                    if (busy) item(key = "count") { Count(shown.size, page.end, tags) { tags = tags - it } }
                    if (busy && shown.isEmpty() && (page.end || spare == 0)) item(key = "none") { Nothing() }
                    items(rows, key = { "r-${it.first().manga.id}" }, contentType = { look }) { row ->
                        val first = row === rows.first()
                        val last = row === rows.last()
                        when (look) {
                            MugiBookLook.CARDS -> Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { MugiGlassBookCard(it, novel, actions, Modifier.weight(1f)) }
                                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            MugiBookLook.COVERS -> Row(
                                Modifier.fillMaxWidth().padding(start = 25.dp, end = 25.dp, top = if (first) 13.dp else 0.dp, bottom = if (last) 10.dp else 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { MugiGlassCover(it, novel, actions, Modifier.weight(1f)) }
                                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            MugiBookLook.LIST -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                                row.forEach { MugiGlassBookLine(it, novel, actions, !first, Modifier.weight(1f)) }
                                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    item(key = "end") { End(page, busy && spare == 0) { spare = 3 } }
                }
                if (bar != null && !find) androidx.compose.animation.AnimatedVisibility(
                    !away, Modifier.align(Alignment.BottomCenter),
                    enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
                ) { Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp).fillMaxWidth().mugiGlassSolid(RoundedCornerShape(32.dp))) { bar() } }
            }
        }
    }
}

/** One glass panel under all rows, scrolling with them. */
private fun Modifier.panel(list: LazyListState): Modifier = drawBehind {
    val info = list.layoutInfo
    val rows = info.visibleItemsInfo.filter { (it.key as? String)?.startsWith("r-") == true }
    if (rows.isEmpty()) return@drawBehind
    val r = 26.dp.toPx()
    val from = -info.viewportStartOffset
    val all = info.visibleItemsInfo
    val top = if (rows.first().index == 0 || all.first().index < rows.first().index) (from + rows.first().offset).toFloat() else -2 * r
    val last = rows.last()
    // the row after it isn't there yet: the glass goes on past the edge
    val bottom = if (all.last().index > last.index) (from + last.offset + last.size).toFloat() else size.height + 2 * r
    val firstRow = if (top == -2 * r && rows.first().offset + from > 0) (from + rows.first().offset).toFloat() else top
    if (bottom - firstRow < r) return@drawBehind
    val side = 12.dp.toPx()
    clipRect { inset(side, firstRow, side, size.height - bottom) { drawMugiGlass(RoundedCornerShape(26.dp)) } }
}

@Composable
private fun Header(
    title: String, line: String, look: MugiBookLook, find: Boolean, tagged: Boolean, words: String, onWords: (String) -> Unit,
    onBack: () -> Unit, onFind: () -> Unit, onLook: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp).height(58.dp).mugiGlass(CircleShape).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MugiTopCircle(MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack))
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (find) {
                val focus = remember { FocusRequester() }
                val keys = LocalFocusManager.current
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                BasicTextField(
                    words, onWords, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    textStyle = TextStyle(color = MugiGlass.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(MugiGlass.ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keys.clearFocus() }),
                    decorationBox = { inner -> if (words.isEmpty()) Text("Name or tag", color = MugiGlass.soft, fontSize = 17.sp); inner() },
                )
            } else {
                Column {
                    Text(title, color = MugiGlass.ink, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    if (line.isNotEmpty()) Text(line, color = MugiGlass.soft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Key(if (find) Icons.Outlined.Close else Icons.Outlined.Search, if (find) "Close search" else "Search this list", tagged && !find, onFind)
        Spacer(Modifier.size(4.dp))
        Key(look.icon, "${look.title}. Show ${look.next.title.lowercase()} instead", false, onLook)
    }
}

@Composable
private fun Key(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).mugiGlass(CircleShape, on).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp)) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(all: List<Pair<String, Int>>, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 17.dp, end = 12.dp, bottom = 16.dp)) {
        Text("Tags", color = MugiGlass.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp).semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            all.forEach { (name, n) ->
                Row(Modifier.height(40.dp).mugiGlass(CircleShape).clickable(role = Role.Button, onClickLabel = "Only $name") { onPick(name) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("$n", color = MugiGlass.soft, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Count(n: Int, end: Boolean, tags: List<String>, onOff: (String) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 17.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (n == 1) "1 book" else "$n books", color = MugiGlass.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 4.dp))
        tags.forEach { t ->
            Row(
                Modifier.height(40.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button, onClickLabel = "Take off $t") { onOff(t) }.padding(start = 14.dp, end = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(start = 6.dp).size(16.dp))
            }
        }
    }
}

@Composable
private fun Nothing() = Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 6.dp)) {
    Text("Nothing matches", color = MugiGlass.ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    Text("Take off a tag or try fewer words.", color = MugiGlass.soft, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun End(page: MugiShelfPage, rest: Boolean, onMore: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
        @Composable
        fun Again(text: String, onClick: () -> Unit) =
            Box(Modifier.heightIn(min = 44.dp).mugiGlass(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            }
        when {
            page.failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Didn't load", color = MugiGlass.soft, fontSize = 14.sp)
                Again("Try again") { page.failed = false }
            }
            page.end -> if (page.books.isEmpty()) Text("Nothing here right now.", color = MugiGlass.soft, fontSize = 14.sp)
            rest -> Again("Look through more", onMore)
            else -> CircularProgressIndicator(Modifier.size(24.dp), color = MugiGlass.progress, strokeWidth = 2.5.dp)
        }
    }
}
