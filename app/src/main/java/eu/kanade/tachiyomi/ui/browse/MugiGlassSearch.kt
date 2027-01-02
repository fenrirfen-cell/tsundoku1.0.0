package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import eu.kanade.presentation.browse.mugiOpens
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiOrder
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.browse.FenrirSearchKind
import eu.kanade.presentation.browse.MugiGlassBookCard
import eu.kanade.presentation.browse.MugiGlassBookLine
import eu.kanade.presentation.browse.MugiGlassCover
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiUninstalledSearch
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.browse.mugiCoversAcross
import eu.kanade.presentation.browse.mugiTagsOf
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.mugiBackdrop
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.library.components.MugiDropUi
import eu.kanade.presentation.library.components.MugiGlassSheet
import eu.kanade.presentation.library.components.MugiSheetTitle
import eu.kanade.presentation.library.components.MugiSourceOrder
import eu.kanade.presentation.library.components.MugiSourcePause
import eu.kanade.presentation.util.OpenWhileClosed
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.AllGlobalSearchViewModel
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchViewModel
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchViewModel
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SearchItemResult
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SearchViewModel
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SourceFilter
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStoryFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStoryLink
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import tachiyomi.presentation.core.components.MugiSwitch
import tachiyomi.presentation.core.util.collectAsState

/** Search opened from a source's page: that source is picked. Open while Keep closed is on (owner, Dec 31): it hides your last searches and what's in your Library then. */
internal data class MugiSearchScreen(val sourceId: Long?, val novels: Boolean) : Screen(), OpenWhileClosed {
    @Composable
    override fun Content() = MugiGlassSearch("", sourceId, if (novels) FenrirSearchKind.Novels else FenrirSearchKind.Manga)
}

/** Whether Search is drawn in glass: the regular side only. */
internal fun mugiSearchInGlass() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value

/** What one source found, kept while the page is there: going into a book and back asks nothing again. */
internal class MugiOneSearch : ViewModel() {
    class Found(val books: List<MugiShelfBook>?, val ok: Boolean = true)

    val found = mutableStateMapOf<String, Found>()

    fun key(id: Long, words: String, tag: String?) = "$id|${words.trim().lowercase()}|${tag?.lowercase()}"

    /** [tag] counts only without words: then it's the source's own list of that genre, when it has one. */
    fun ask(id: Long, words: String, tag: String?, again: Boolean = false) {
        val key = key(id, words, tag)
        if (!again && found[key] != null) return
        found[key] = Found(null)
        viewModelScope.launch {
            val page = when {
                words.isNotBlank() -> MugiShelfFill.search(id, words.trim())
                tag != null -> MugiShelfFill.list(id, Kind.GENRES, tag)
                else -> MugiShelfFill.list(id, Kind.POPULAR)
            }
            found[key] = Found(page.books, page.ok)
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer { MugiOneSearch() } }
    }
}

private const val ALL = -1L

/** Search (owner-approved, Dec 30): one box for a name or a tag, one source at a time or all of them. */
@Composable
internal fun MugiGlassSearch(first: String, startSource: Long?, startKind: FenrirSearchKind) {
    val nav = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keys = LocalFocusManager.current
    var kind by rememberSaveable { mutableStateOf(startKind) }
    var words by rememberSaveable { mutableStateOf(first) }
    // what is really looked for: a moment after you stop typing, or right away with the key
    var asked by rememberSaveable { mutableStateOf(first) }
    // genres you want, genres you don't, and the order; kept as text so it survives turning the phone
    var wishText by rememberSaveable { mutableStateOf(MugiWish(order = MugiOrder.POPULAR).text) }
    val wish = remember(wishText) { MugiWish.read(wishText) }
    fun wishes(w: MugiWish) { wishText = w.text }
    var every by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<MugiAdding?>(null) }
    var opening by remember { mutableStateOf<Long?>(null) }
    var held by remember { mutableStateOf<Manga?>(null) }

    val manga = mugiInstalledSources(false)
    val novel = mugiInstalledSources(true)
    val sources = remember(manga, novel, kind) {
        val mine = when (kind) {
            FenrirSearchKind.Manga -> manga
            FenrirSearchKind.Novels -> novel
            FenrirSearchKind.Both -> if (manga != null && novel != null) (manga + novel).distinctBy { it.id } else null
        }
        mine?.sortedBy { it.name.lowercase() }?.let { l -> MugiSourceOrder.all(l, { Pin.Actual in it.pin }) { it.id } }
    }
    // from Home: your first source, like its page; with a name already (from a book) everywhere at once
    var picked by rememberSaveable { mutableStateOf(startSource ?: if (first.isNotBlank()) ALL else null) }
    val tab = picked?.takeIf { p -> p == ALL || sources == null || sources.any { it.id == p } } ?: sources?.firstOrNull()?.id ?: ALL
    val source = sources?.firstOrNull { it.id == tab }
    val byId = remember(sources) { sources.orEmpty().associateBy { it.id } }

    val one = viewModel<MugiOneSearch>(factory = MugiOneSearch.Factory)
    val everywhere: SearchViewModel = when (kind) {
        FenrirSearchKind.Manga -> viewModel<GlobalSearchViewModel>(key = "all-m", factory = GlobalSearchViewModel.Factory, extras = CreationExtras { set(GlobalSearchViewModel.INITIAL_QUERY_KEY, "") })
        FenrirSearchKind.Novels -> viewModel<NovelGlobalSearchViewModel>(key = "all-n", factory = NovelGlobalSearchViewModel.Factory, extras = CreationExtras { set(NovelGlobalSearchViewModel.INITIAL_QUERY_KEY, "") })
        FenrirSearchKind.Both -> viewModel<AllGlobalSearchViewModel>(key = "all-b", factory = AllGlobalSearchViewModel.Factory, extras = CreationExtras { set(AllGlobalSearchViewModel.INITIAL_QUERY_KEY, "") })
    }
    val all by everywhere.state.collectAsState()

    LaunchedEffect(words) {
        if (words.trim() == asked.trim()) return@LaunchedEffect
        // every source at once only when you say so
        if (words.isNotBlank()) {
            if (tab == ALL) return@LaunchedEffect
            kotlinx.coroutines.delay(700)
            if (words.trim().length < 2) return@LaunchedEffect
        }
        asked = words
    }
    LaunchedEffect(tab, asked, kind) {
        if (tab == ALL && asked.isNotBlank()) {
            everywhere.updateSearchQuery(asked.trim())
            everywhere.search()
        }
    }
    LaunchedEffect(source?.id) { if (source != null) one.ask(source.id, "", null) }
    LaunchedEffect(source?.id, asked, wishText) { if (source != null && (asked.isNotBlank() || !wish.empty)) one.ask(source.id, asked, if (asked.isBlank()) wishText else null) }
    // the plugin's own genres; one without them has the tags of its books
    val genres by androidx.compose.runtime.produceState(emptyList<String>(), source?.id) {
        value = emptyList()
        value = source?.let { s -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { MugiShelfFill.source(s.id)?.let { MugiShelfFill.genres(it) } } }.orEmpty()
    }
    val can by androidx.compose.runtime.produceState(listOf(MugiOrder.POPULAR), source?.id) {
        value = source?.let { s -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { MugiShelfFill.source(s.id)?.let { MugiShelfFill.orders(it) } } } ?: listOf(MugiOrder.POPULAR)
    }

    fun go(q: String) {
        val text = q.trim()
        words = text
        asked = text
        keys.clearFocus()
        if (text.isNotEmpty()) MugiRecentSearches.add(text)
    }

    val isNovel = source?.id?.let { id -> novel?.any { it.id == id } } ?: (kind == FenrirSearchKind.Novels)
    val popular = source?.let { one.found[one.key(it.id, "", null)] }
    val busy = asked.isNotBlank() || !wish.empty
    val result = if (source == null) null else if (busy) one.found[one.key(source.id, asked, wishText.takeIf { asked.isBlank() })] else popular
    // with words the plugin only knows the words: the tags are looked up on the books it found
    val books = result?.books?.let { l -> if (wish.empty) l else if (asked.isBlank()) l.filter { b -> wish.copy(with = emptyList()).allows(mugiTagsOf(b.manga, isNovel)) } else l.filter { b -> wish.allows(mugiTagsOf(b.manga, isNovel)) } }
    val names = genres.ifEmpty { MugiBookFind.tags(popular?.books.orEmpty().map { mugiTagsOf(it.manga, isNovel) }, emptyList(), "", 200).map { it.first } }
    LaunchedEffect(result) { result?.books?.let { l -> MugiBookFacts.ask(l.map { it.manga.title }, isNovel) } }

    val storyOf = books?.firstOrNull()?.manga?.title.orEmpty()
    var story by remember { mutableStateOf<MugiStoryFacts?>(null) }
    LaunchedEffect(storyOf, asked, isNovel) { story = if (storyOf.isEmpty() || asked.isBlank()) null else MugiStoryLink.about(storyOf, isNovel) }

    val open: (Manga) -> Unit = { b ->
        if (asked.isNotBlank()) MugiRecentSearches.add(asked.trim())
        MugiDropUi.open(b) { nav.push(MangaScreen(b.id, true)) }
    }
    val actions = remember { MugiShelfActions(onOpen = { open(it) }, onHold = { held = it }) }

    DisposableEffect(Unit) {
        MugiGlass.over++
        onDispose { MugiGlass.over-- }
    }
    CompositionLocalProvider(LocalMugiGlass provides true) {
        val look = MugiFindLook.now
        val front = (books ?: popular?.books)?.firstOrNull()?.manga ?: all.items.values.firstNotNullOfOrNull { (it as? SearchItemResult.Success)?.result?.firstOrNull() }
        var away by remember { mutableStateOf(false) }
        val follow = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, from: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (available.y < -2f) away = true else if (available.y > 2f) away = false
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        Box(Modifier.fillMaxSize().nestedScroll(follow).mugiBackdrop(front?.asMangaCover())) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                Bar(words, first.isBlank(), { words = it }, { go(words) }, nav::pop, { words = ""; asked = ""; wishes(MugiWish(order = wish.order)) }, busy || words.isNotEmpty()) { filters = true }
                if (!sources.isNullOrEmpty()) Tabs(sources, tab) { id ->
                    picked = id
                    if (words.trim() != asked.trim()) asked = words
                }
                val list = rememberLazyListState()
                LaunchedEffect(tab, asked, wishText) { list.scrollToItem(0) }
                // what you picked stays in view on top: with it, without it, and one more
                if (source != null && !wish.empty) LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(wish.with + wish.without, key = { it }) { t -> eu.kanade.presentation.components.MugiTagKey(t, wish) { wishes(wish.tap(t)) } }
                    item(key = "plus") {
                        Box(Modifier.size(38.dp).mugiGlass(CircleShape).clickable(role = Role.Button) { every = true }.semantics { contentDescription = "Add a tag" }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(20.dp)) }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val covers = mugiCoversAcross(maxWidth.value)
                    val wide = maxWidth >= 600.dp
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = 6.dp, bottom = if (busy && source != null) 110.dp else 40.dp)) {
                        if (!busy) recent({ go(it) })
                        if (source == null) {
                            if (busy) boxes(all, covers, byId, novel.orEmpty(), actions, { picked = it }, { everywhere.setSourceFilter(SourceFilter.All) }) { everywhere.retryPausedSources() }
                            if (busy) item(key = "more") { NotInstalled(asked.trim(), when (kind) { FenrirSearchKind.Novels -> true; FenrirSearchKind.Manga -> false; else -> null }, all.total > 0 && all.progress >= all.total) }
                        } else {
                            // what you type may also be a tag
                            val typed = words.trim()
                            val fits = if (typed.length < 2) emptyList() else names.filter { typed.lowercase() in it.lowercase() && wish.with.none { w -> w.equals(it, true) } }.sortedBy { if (it.lowercase().startsWith(typed.lowercase())) 0 else 1 }.take(6)
                            if (fits.isNotEmpty()) item(key = "fits") {
                                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                                    items(fits, key = { it }) { t ->
                                        Row(Modifier.height(38.dp).mugiGlass(CircleShape).clickable(role = Role.Button) { wishes(wish.tap(t)); words = ""; asked = "" }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("Tag: ", color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(t, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                            }
                            if (busy) {
                                if (books == null) {
                                    item(key = "wait") { Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = MugiGlass.progress, strokeWidth = 2.5.dp) } }
                                } else if (books.isEmpty()) {
                                    item(key = "none") { None(source.name, asked.trim(), result.ok, wish.with, { t -> wishes(wish.copy(with = wish.with - t)) }) { one.ask(source.id, asked, if (asked.isBlank()) wishText else null, again = true) } }
                                } else {
                                    item(key = "count") { Count(books.size, look, wish.order ?: MugiOrder.POPULAR, if (asked.isBlank()) can else emptyList()) { wishes(wish.copy(order = it)) } }
                                    val buttons: @Composable (Manga) -> Unit = { b ->
                                        CardButtons(opening == b.id, eu.kanade.presentation.browse.marked(b), {
                                            if (opening == null) {
                                                opening = b.id
                                                MugiRecentSearches.takeIf { asked.isNotBlank() }?.add(asked.trim())
                                                scope.launch { try { if (!mugiReadNow(context, b)) open(b) } finally { opening = null } }
                                            }
                                        }) { adding = MugiAdding(b) }
                                    }
                                    // the book you searched for, with the rest of its story right under it
                                    val told = story?.takeIf { s -> s.story > 0 && asked.isNotBlank() && MugiRowPlan.same(books.first().manga.title) == MugiRowPlan.same(storyOf) }
                                    if (told != null) item(key = "story") { StoryCard(books.first(), told, isNovel, actions, { nav.push(it) }, buttons) }
                                    results(if (told != null) books.drop(1) else books, look, covers, wide, told == null, isNovel, actions, { adding = MugiAdding(it) }, buttons)
                                    if (asked.isNotBlank()) item(key = "last") {
                                        Panel { Column(Modifier.padding(16.dp)) {
                                            Head("Not the one?")
                                            Text("Look for \"${asked.trim()}\" in all your plugins.", color = MugiGlass.soft, fontSize = 14.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                                            Word("Search all plugins") { picked = ALL; keys.clearFocus() }
                                        } }
                                    }
                                }
                            } else if (popular?.books?.isNotEmpty() == true) {
                                if (names.size >= 4) item(key = "genres") { GenreTiles(names, popular.books, isNovel, { wishes(wish.tap(it)) }) { every = true } }
                                item(key = "popular") {
                                    Popular(popular.books, covers, isNovel, actions) {
                                        val screen = MugiShelfScreen("Popular", source.name, Kind.POPULAR.name, listOf(source.id), null, isNovel)
                                        MugiShelfPage.open(screen, popular.books)
                                        nav.push(screen)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (busy && source != null && asked.isNotBlank()) androidx.compose.animation.AnimatedVisibility(
                !away, Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = 12.dp),
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it }, exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it },
            ) {
                Row(
                    Modifier.height(46.dp).mugiGlassSolid(CircleShape).clickable(role = Role.Button) { picked = ALL; keys.clearFocus() }.padding(start = 15.dp, end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Public, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(18.dp))
                    Text("Search all plugins", color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        if (every) eu.kanade.presentation.components.MugiAllTags(names, wish) { every = false; wishes(it) }
        if (filters) Filters(kind, { kind = it; FenrirSearchKind.remember(it); if (picked != ALL) picked = null }, all, everywhere) { filters = false }
    }
    held?.let { h -> MugiHoldPreview(h, h.isNovel, onInfo = { held = null; open(h) }) { held = null } }
    adding?.let { MugiAddBook(it, nav.lastItem) { s -> nav.push(s) } }
}

internal object MugiSearchRule {
    /** The books came from the source's own list of a genre: they have it, also when nobody wrote it down with them. */
    fun fromGenre(result: MugiOneSearch.Found, popular: MugiOneSearch.Found?): Boolean =
        result.books?.map { it.manga.id } != popular?.books?.map { it.manga.id }
}

@Composable
private fun Bar(words: String, focusFirst: Boolean, onWords: (String) -> Unit, onGo: () -> Unit, onBack: () -> Unit, onClear: () -> Unit, clear: Boolean, onFilter: () -> Unit) {
    val focus = remember { FocusRequester() }
    var been by rememberSaveable { mutableStateOf(false) }
    // the keyboard comes by itself the first time only, not when you're back from a book
    LaunchedEffect(Unit) {
        if (focusFirst && !been) runCatching { focus.requestFocus() }
        been = true
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp).height(58.dp).mugiGlass(CircleShape).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        MugiTopCircle(MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack))
        BasicTextField(
            words, onWords, singleLine = true, modifier = Modifier.weight(1f).padding(horizontal = 12.dp).focusRequester(focus),
            textStyle = TextStyle(color = MugiGlass.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(MugiGlass.ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onGo() }),
            decorationBox = { inner -> Box { if (words.isEmpty()) Text("Name or tag", color = MugiGlass.soft, fontSize = 17.sp); inner() } },
        )
        if (clear) Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClear).semantics { contentDescription = "Clear" }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
        }
        MugiTopCircle(MugiTopAction(Icons.Outlined.FilterList, "Filters", onFilter))
    }
}

/** All, then your sources in your order. */
@Composable
private fun Tabs(sources: List<Source>, picked: Long, onPick: (Long) -> Unit) {
    val row = rememberLazyListState()
    val at = if (picked == ALL) 0 else sources.indexOfFirst { it.id == picked } + 1
    LaunchedEffect(at) { if (row.layoutInfo.visibleItemsInfo.none { it.index == at && it.offset >= 0 && it.offset + it.size <= row.layoutInfo.viewportEndOffset }) row.animateScrollToItem((at - 1).coerceAtLeast(0)) }
    LazyRow(state = row, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 6.dp)) {
        item(key = ALL) { Tab(picked == ALL, "All", null) { onPick(ALL) } }
        items(sources, key = { it.id }) { s -> Tab(s.id == picked, s.name, s) { onPick(s.id) } }
    }
}

@Composable
private fun Tab(on: Boolean, name: String, source: Source?, onClick: () -> Unit) {
    Box(Modifier.height(48.dp).clip(CircleShape).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }, contentAlignment = Alignment.Center) {
        Row(Modifier.height(36.dp).mugiGlass(CircleShape, on).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (source != null) Box(Modifier.padding(end = 7.dp).size(18.dp).clip(RoundedCornerShape(5.dp))) { SourceIcon(source = source, modifier = Modifier.fillMaxSize()) }
            Text(name, color = MugiGlass.ink, fontSize = 14.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
        }
    }
}

@Composable
private fun Head(text: String, modifier: Modifier = Modifier) =
    Text(text, color = MugiGlass.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = modifier.semantics { heading() })

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.recent(onGo: (String) -> Unit) = item(key = "recent") {
    val list = MugiRecentSearches.list.value
    // what you searched for says what you read
    if (list.isEmpty() || eu.kanade.tachiyomi.vault.Vault.hidesLibraryMarks()) return@item
    LazyRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentPadding = PaddingValues(start = 17.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        item(key = "clock") { Icon(Icons.Outlined.Schedule, contentDescription = "Recent searches", tint = MugiGlass.soft, modifier = Modifier.size(20.dp)) }
        items(list.toList(), key = { it }) { q ->
            Box(Modifier.height(38.dp).mugiGlass(CircleShape).clickable(role = Role.Button) { onGo(q) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(q, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
            }
        }
        item(key = "clear") { Text("Clear", color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { MugiRecentSearches.clear() }.padding(horizontal = 10.dp, vertical = 11.dp)) }
    }
}

/** Six genres with a cover of this plugin on each, your own first; the rest behind All tags. */
@Composable
private fun GenreTiles(names: List<String>, books: List<MugiShelfBook>, novel: Boolean, onPick: (String) -> Unit, onEvery: () -> Unit) = Panel {
    val mine = eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste.now.value.tags
    val six = remember(names, mine) { eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste.yoursFirst(names, mine) { it }.take(6) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Head("Genres", Modifier.weight(1f))
        More("All tags", onEvery)
    }
    Column(Modifier.padding(start = 13.dp, end = 13.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val used = HashSet<Long>()
        six.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { g ->
                    val cover = books.firstOrNull { b -> b.manga.id !in used && mugiTagsOf(b.manga, novel).any { it.equals(g, true) } } ?: books.firstOrNull { it.manga.id !in used }
                    cover?.let { used += it.manga.id }
                    Box(Modifier.weight(1f).height(70.dp).clip(RoundedCornerShape(16.dp)).background(MugiGlass.line).clickable(role = Role.Button) { onPick(g) }) {
                        cover?.let { eu.kanade.presentation.browse.MugiCoverArt(it.manga, Modifier.fillMaxSize(), badge = false, shape = RoundedCornerShape(16.dp), look = androidx.compose.ui.BiasAlignment(0f, -0.5f)) }
                        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x26000000), Color(0xC7000000)))))
                        Text(g, color = Color.White, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 8.dp))
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun More(text: String, onClick: () -> Unit) = Row(Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(20.dp))
}

/** How the books under a search look; one button goes from one to the next (owner-approved, Jan 2). */
internal enum class MugiFindLook(val title: String) {
    BEST("Best match first"), POSTERS("Posters"), STORIES("Story cards");

    val next: MugiFindLook get() = entries[(ordinal + 1) % entries.size]
    val icon get() = when (this) {
        BEST -> Icons.Outlined.ViewAgenda
        POSTERS -> Icons.Outlined.GridView
        STORIES -> Icons.AutoMirrored.Outlined.ViewList
    }

    companion object {
        private fun prefs() = runCatching { uy.kohesive.injekt.Injekt.get<android.app.Application>().getSharedPreferences("mugi_read_bar", android.content.Context.MODE_PRIVATE) }.getOrNull()
        var now by mutableStateOf(entries.firstOrNull { it.name == prefs()?.getString("find_look", null) } ?: BEST)
            private set

        fun use(l: MugiFindLook) {
            now = l
            prefs()?.edit()?.putString("find_look", l.name)?.apply()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Picked(tags: List<String>, onOff: (String) -> Unit) = tags.forEach { t ->
    Row(Modifier.height(40.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button, onClickLabel = "Take off $t") { onOff(t) }.padding(start = 14.dp, end = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(start = 6.dp).size(16.dp))
    }
}

@Composable
private fun Count(n: Int, look: MugiFindLook, order: MugiOrder, can: List<MugiOrder>, onOrder: (MugiOrder) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 17.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (n == 1) "1 book" else "$n books", color = MugiGlass.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (can.size > 1) eu.kanade.presentation.browse.MugiOrderKey(order, can, onOrder)
        Box(
            Modifier.padding(start = 4.dp).size(42.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button) { MugiFindLook.use(look.next) }
                .semantics { contentDescription = "${look.title}. Show ${look.next.title.lowercase()} instead" },
            contentAlignment = Alignment.Center,
        ) { Icon(look.icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 14.dp).mugiGlass(RoundedCornerShape(26.dp)), content = content)

private fun LazyListScope.results(
    books: List<MugiShelfBook>, look: MugiFindLook, covers: Int, wide: Boolean, best: Boolean, novel: Boolean, actions: MugiShelfActions, onAdd: (Manga) -> Unit, buttons: @Composable (Manga) -> Unit,
) {
    when (look) {
        MugiFindLook.BEST -> {
            // the one it most likely is, with its story; the others small under it
            if (best) books.firstOrNull()?.let { b -> item(key = "best") { Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { MugiGlassBookCard(b, novel, actions, Modifier.weight(1f), buttons) } } }
            val rest = if (best) books.drop(1) else books
            if (rest.isNotEmpty()) item(key = "rest") { Panel { CoverRows(rest, covers, novel, actions) } }
        }
        MugiFindLook.POSTERS -> items(books.chunked(if (wide) 4 else 2), key = { "p-${it.first().manga.id}" }) { row ->
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { FoundPoster(it, novel, actions, onAdd, Modifier.weight(1f)) }
                repeat((if (wide) 4 else 2) - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        MugiFindLook.STORIES -> items(books.chunked(if (wide) 2 else 1), key = { "t-${it.first().manga.id}" }) { row ->
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { FoundStory(it, novel, actions, Modifier.weight(1f)) }
                repeat((if (wide) 2 else 1) - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FoundPoster(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, onAdd: (Manga) -> Unit, modifier: Modifier) {
    val book = eu.kanade.presentation.browse.live(shelved.manga)
    val mine = eu.kanade.presentation.browse.marked(book)
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.aspectRatio(0.72f).clip(shape).mugiOpens(book, actions)) {
        eu.kanade.presentation.browse.MugiCoverArt(book, Modifier.fillMaxSize(), shape = shape, badge = false)
        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6000000))))
        MugiBookFacts.of(book.title, novel)?.score?.let {
            Text("★ $it%", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(9.dp).clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 9.dp, vertical = 4.dp))
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(50.dp).clickable(role = Role.Button) { onAdd(book) }.semantics { contentDescription = if (mine) "In your Library" else "Add to Library" },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Icon(if (mine) Icons.Outlined.Check else Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) } }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(actions.titleOf(book), color = Color.White, fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = eu.kanade.presentation.browse.mugiTagLine(book, novel)
            if (line.isNotEmpty()) Text(line, color = Color(0xD1FFFFFF), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun FoundStory(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = eu.kanade.presentation.browse.live(shelved.manga)
    val told = eu.kanade.presentation.browse.told(book, novel)
    Row(modifier.height(118.dp).mugiGlass(RoundedCornerShape(22.dp)).mugiOpens(book, actions).padding(10.dp)) {
        eu.kanade.presentation.browse.MugiCoverArt(book, Modifier.fillMaxHeight().aspectRatio(0.7f), shape = RoundedCornerShape(14.dp))
        Column(Modifier.weight(1f).padding(start = 13.dp, end = 4.dp)) {
            Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).padding(top = 3.dp)) {
                if (told.story != null) Text(told.story, color = MugiGlass.ink.copy(alpha = 0.86f), fontSize = 13.sp, lineHeight = 17.5.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                else if (told.waiting) eu.kanade.presentation.browse.MugiWaiting(0.95f, 0.8f)
            }
            Text(listOfNotNull(told.state, eu.kanade.presentation.browse.mugiGenresOf(book, told).firstOrNull()).joinToString(" · "), color = MugiGlass.soft, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CoverRows(books: List<MugiShelfBook>, across: Int, novel: Boolean, actions: MugiShelfActions) {
    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        books.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { MugiGlassCover(it, novel, actions, Modifier.weight(1f)) }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Popular(books: List<MugiShelfBook>, across: Int, novel: Boolean, actions: MugiShelfActions, onAll: () -> Unit) = Panel {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Head("Popular here", Modifier.weight(1f))
        More("All", onAll)
    }
    CoverRows(books.take(across * 3), across, novel, actions)
}

/** Read and +, at the bottom of a card. */
/** The first answer: smaller than a card, because the other books of its story stand under it. */
@Composable
private fun StoryCard(first: MugiShelfBook, story: MugiStoryFacts, novel: Boolean, actions: MugiShelfActions, push: (cafe.adriel.voyager.core.screen.Screen) -> Unit, buttons: @Composable (Manga) -> Unit) = Panel {
    val tap = rememberMugiStoryTap(push)
    eu.kanade.presentation.browse.MugiGlassBookLine(first, novel, actions, false)
    Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) { buttons(first.manga) }
    Text(
        "${story.story + 1} books in this story", color = MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 15.dp, bottom = 8.dp).semantics { heading() },
    )
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        items(story.before, key = { it.book.key }) { b -> eu.kanade.presentation.manga.MugiStoryCover(b.book.cover, b.name, b.place, width = 58.dp) { tap(b.book) } }
        item(key = "here") { eu.kanade.presentation.manga.MugiStoryCover(first.manga.asMangaCover(), first.manga.title, "This book", here = true, width = 58.dp) {} }
        items(story.after, key = { it.book.key }) { b -> eu.kanade.presentation.manga.MugiStoryCover(b.book.cover, b.name, b.place, width = 58.dp) { tap(b.book) } }
    }
}

@Composable
private fun CardButtons(opening: Boolean, mine: Boolean, onRead: () -> Unit, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).height(46.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button, onClick = onRead), contentAlignment = Alignment.Center) {
            if (opening) CircularProgressIndicator(Modifier.size(20.dp), color = MugiGlass.onMain, strokeWidth = 2.dp)
            else Text("Read", color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.size(46.dp).mugiGlass(CircleShape, tint = false).clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = if (mine) "In your Library" else "Add to Library" },
            contentAlignment = Alignment.Center,
        ) { Icon(if (mine) Icons.Outlined.Check else Icons.Outlined.Add, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(23.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun None(name: String, words: String, ok: Boolean, tags: List<String>, onOff: (String) -> Unit, onAgain: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 10.dp)) {
        if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) { Picked(tags, onOff) }
        Text(
            if (!ok) "$name didn't answer" else if (words.isEmpty()) "Nothing on $name with ${tags.joinToString(" and ")}" else "Nothing on $name for \"$words\"",
            color = MugiGlass.ink, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            if (!ok) "The site may be down, or your internet is." else if (words.isEmpty()) "Take off a tag or pick another one." else "Try fewer words or another name for it, or look in every plugin you have.",
            color = MugiGlass.soft, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp),
        )
        if (!ok) Word("Try again", Modifier.padding(top = 14.dp), onAgain)
    }
}

@Composable
private fun Word(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 44.dp).mugiGlass(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
    }

/** One box for each source, with what it found. */
private fun LazyListScope.boxes(
    state: SearchViewModel.State, across: Int, byId: Map<Long, Source>, novels: List<Source>, actions: MugiShelfActions, onSource: (Long) -> Unit, onEvery: () -> Unit, onRetry: () -> Unit,
) {
    if (state.total == 0 && state.sourceFilter != SourceFilter.All) item(key = "no-pins") {
        // never a blank page: only the pinned ones are asked, and there are none
        Column(Modifier.padding(horizontal = 17.dp, vertical = 10.dp)) {
            Text(if (state.sourceFilter == SourceFilter.PinnedOnly) "You have no pinned plugins" else "This group is empty", color = MugiGlass.ink, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            Text("Look through all of them instead. You can change this in the filters.", color = MugiGlass.soft, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
            Word("Search all of them", onClick = onEvery)
        }
    }
    if (state.progress < state.total) item(key = "far") {
        Text("Looked in ${state.progress} of ${state.total} plugins", color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 17.dp, bottom = 10.dp, top = 4.dp))
    }
    val shown = state.items.entries.filter { (_, r) -> r is SearchItemResult.Loading || !state.onlyShowHasResults || (r is SearchItemResult.Success && !r.isEmpty) }
    if (shown.isEmpty() && state.total > 0) item(key = "nothing") {
        Column(Modifier.padding(horizontal = 17.dp, vertical = 10.dp)) {
            Text("Nothing found for \"${state.searchQuery.orEmpty()}\"", color = MugiGlass.ink, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            Text("Try fewer words or another name for it.", color = MugiGlass.soft, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    items(shown, key = { "s-${it.key.id}" }) { (source, r) ->
        val found = (r as? SearchItemResult.Success)?.result
        val novel = novels.any { it.id == source.id }
        Panel {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(role = Role.Button, onClickLabel = "Only ${source.name}") { onSource(source.id) }.padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                byId[source.id]?.let { Box(Modifier.padding(end = 10.dp).size(28.dp).clip(RoundedCornerShape(8.dp))) { SourceIcon(source = it, modifier = Modifier.fillMaxSize()) } }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(source.name, color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (found != null) Text("${found.size}", color = MugiGlass.soft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 9.dp))
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(24.dp))
            }
            when {
                r is SearchItemResult.Loading -> Row(Modifier.padding(start = 13.dp, end = 13.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(across) { Box(Modifier.weight(1f).aspectRatio(0.7f).clip(RoundedCornerShape(14.dp)).background(MugiGlass.line)) }
                }
                found.isNullOrEmpty() -> Text(if (found == null) "Didn't answer" else "Nothing found", color = MugiGlass.soft, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp, bottom = 16.dp))
                else -> {
                    val books = remember(found) { found.take(across).map { MugiShelfBook(it) } }
                    LaunchedEffect(books) { MugiBookFacts.ask(books.map { it.manga.title }, novel) }
                    CoverRows(books, across, novel, actions)
                }
            }
        }
    }
    item(key = "paused") {
        @Suppress("UNUSED_VARIABLE") val v = MugiSourcePause.version.value
        val broken = MugiSourcePause.pausedIds()
        val login = MugiSourcePause.needsLoginIds() - broken
        if (broken.isEmpty() && login.isEmpty()) return@item
        Row(Modifier.fillMaxWidth().padding(start = 17.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            fun many(n: Int) = if (n == 1) "1 plugin" else "$n plugins"
            Text(
                listOfNotNull(
                    broken.size.takeIf { it > 0 }?.let { "${many(it)} skipped: not working right now" },
                    login.size.takeIf { it > 0 }?.let { "${many(it)} skipped: needs a login or a check on its site" },
                ).joinToString(". "),
                color = MugiGlass.soft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Word("Try again", onClick = onRetry)
        }
    }
}

/** What plugins you haven't installed have, when that's turned on in Filters. It starts by itself when the others are done. */
@Composable
private fun NotInstalled(words: String, novels: Boolean?, done: Boolean) {
    val context = LocalContext.current
    if (!MugiUninstalledSearch.on.value) return
    val st by MugiUninstalledSearch.state.collectAsState()
    val mine = st.query == words
    LaunchedEffect(words, done) { if (done && words.isNotEmpty() && !mine) MugiUninstalledSearch.start(context, words, novels) }
    Panel {
        Head("Not installed", Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
        Row(Modifier.padding(start = 16.dp, end = 11.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    !mine -> "Starts when your own plugins are done."
                    st.running -> "Looked in ${st.done} of ${st.total}"
                    st.hits.isEmpty() -> "None of the ${st.total} others had it."
                    else -> "Found on ${st.hits.size} of ${st.total}."
                },
                color = MugiGlass.soft, fontSize = 14.sp, modifier = Modifier.weight(1f),
            )
            if (mine && st.running) Word("Stop") { MugiUninstalledSearch.cancel() }
        }
        if (mine) st.hits.forEach { hit ->
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(MugiGlass.line))
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 11.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(hit.sourceName, color = MugiGlass.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hit.titles.joinToString(" · "), color = MugiGlass.soft, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                when (hit.ext.pkgName) {
                    in st.installed -> Text("Installed", color = MugiGlass.soft, fontSize = 14.sp)
                    in st.installing -> Text("Installing", color = MugiGlass.soft, fontSize = 14.sp)
                    else -> Word("Install") { MugiUninstalledSearch.install(hit.ext) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(kind: FenrirSearchKind, onKind: (FenrirSearchKind) -> Unit, state: SearchViewModel.State, model: SearchViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    @Composable
    fun Label(text: String) = Text(text, color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
    @Composable
    fun Key(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) =
        Box(modifier.height(46.dp).mugiGlassKey(CircleShape, on).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, color = MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    @Composable
    fun Switch(name: String, line: String, on: Boolean, onClick: () -> Unit) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(role = Role.Switch, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(name, color = MugiGlass.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                Text(line, color = MugiGlass.soft, fontSize = 13.sp)
            }
            MugiSwitch(checked = on, onCheckedChange = { onClick() })
        }
    }
    MugiGlassSheet(onDismiss) {
        MugiSheetTitle("Filters")
        Label("Show")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FenrirSearchKind.entries.forEach { k -> Key(k.label, k == kind, Modifier.weight(1f)) { if (k != kind) onKind(k) } } }
        Label("When you search all sources")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key("Pinned", state.sourceFilter == SourceFilter.PinnedOnly, Modifier.weight(1f)) { model.setSourceFilter(SourceFilter.PinnedOnly) }
            Key("All of them", state.sourceFilter == SourceFilter.All, Modifier.weight(1f)) { model.setSourceFilter(SourceFilter.All) }
        }
        // only for who made groups of their own
        if (state.pinGroups.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.pinGroups.forEach { g -> Key(g, state.sourceFilter == SourceFilter.Group(g), Modifier) { model.setSourceFilter(SourceFilter.Group(g)) } }
        }
        Spacer(Modifier.height(16.dp))
        Switch("Only plugins with results", "Hides the ones that found nothing", state.onlyShowHasResults) { model.toggleFilterResults() }
        Switch("Search plugins you haven't installed", "Still being tested. Takes longer", MugiUninstalledSearch.on.value) {
            val next = !MugiUninstalledSearch.on.value
            MugiUninstalledSearch.setEnabled(context, next)
            if (!next) MugiUninstalledSearch.cancel()
        }
    }
}
