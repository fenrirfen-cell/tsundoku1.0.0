package eu.kanade.presentation.more.atlas2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.more.BookMatchRules
import eu.kanade.presentation.more.MugiBookIdentity
import eu.kanade.presentation.more.sourceWork
import eu.kanade.presentation.more.MugiDiscovery
import eu.kanade.presentation.more.MugiExpedition
import eu.kanade.presentation.more.MugiSourceFind
import eu.kanade.presentation.more.findInSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private enum class ExpPanel { SIMILAR, LENGTH, THEMES, DETECTIVE, LOST }

/** AniList's genre list (themes are AniList tags; the tag dictionary arrives with Expedition 2.0). */
private val GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery",
    "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

/**
 * Expedition: search, ready-made explorations (MugiExpedition presets / similarTo / detective), format filters and
 * "only what my sources have". Every result says why it's here and whether your sources were actually searched.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpeditionTab(model: Atlas2Model, width: Atlas2Rules.Width, refresh: Int) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var panel by remember { mutableStateOf<ExpPanel?>(null) }
    val profile = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context)
    val secret by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
    val privateMode = secret || eu.kanade.tachiyomi.vault.Vault.readLocked() ||
        eu.kanade.presentation.more.MugiTrackerLists.incognito()
    // A refinement draft belongs to this profile and screen only; never persisted or saved in a Bundle.
    var draft by remember(profile, privateMode) { mutableStateOf<MugiExpedition.Clues?>(null) }
    var draftTitle by remember(profile, privateMode) { mutableStateOf<String?>(null) }
    fun refine() { if (!privateMode) panel = ExpPanel.DETECTIVE }
    fun newDetective() {
        draft = null
        draftTitle = null
        refine()
    }
    var picks by remember { mutableStateOf<List<MugiBookIdentity.Match>?>(null) }
    LaunchedEffect(Unit) { model.loadLibrary() }
    LaunchedEffect(panel) {
        if ((panel == ExpPanel.SIMILAR || panel == ExpPanel.LENGTH) && picks == null) {
            picks = withContext(Dispatchers.IO) { runCatching { MugiBookIdentity.matches(context).filter { it.usable }.sortedBy { it.title.lowercase() } }.getOrDefault(emptyList()) }
        }
    }
    // ↻ runs the last exploration again
    var last by remember(profile, privateMode) { mutableStateOf<(suspend () -> Unit)?>(null) }
    LaunchedEffect(refresh) { if (refresh > 0) last?.invoke() }
    BackHandler(enabled = panel != null) { panel = null }

    val base = MugiExpedition.Filters(formats = model.formats)
    fun go(title: String, block: suspend () -> List<MugiDiscovery.Card>) {
        panel = null
        val run: suspend () -> Unit = { model.runExpedition(title, block) }
        last = run
        scope.launch { run() }
    }
    fun search() {
        val q = query.trim()
        if (q.length < 2) return
        panel = null
        val parsed = MugiExpedition.parse(q)
        val run: suspend () -> Unit = if (parsed.understood) ({ model.runParsed(parsed) }) else {
            val words = q.split(Regex("\\s+"))
            val clues = MugiExpedition.Clues(
                characterNames = if (words.size <= 3) listOf(q) else emptyList(),
                description = q, format = model.formats.singleOrNull(),
            );
            if (!privateMode) {
                draft = clues
                draftTitle = q.takeIf { words.size <= 8 }
            }
            { model.runDetective(clues, title = q.takeIf { words.size <= 8 }) }
        }
        last = run
        scope.launch { run() }
    }
    val find: (MugiDiscovery.Card) -> Unit = { c -> findInSources(scope, context, navigator, c.title, c.aniListId, c.ref, c.kind in setOf("Light novel", "Novel"), c.status) }

    val controls: LazyListScope.() -> Unit = {
        item("hero") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).a2Card(radius = 20.dp)
                    .background(Brush.verticalGradient(listOf(A2.Accent.copy(alpha = 0.10f), A2.Bg.copy(alpha = 0f)))).padding(16.dp),
            ) {
                A2Title("Find your next adventure", size = 24)
                Text("Explore stories, formats and themes across the catalogs and your sources.", color = A2.Muted, fontSize = 13.sp)
            }
        }
        item("search") {
            A2TextField(query, { query = it }, "Search stories, themes, characters…", leading = Icons.Outlined.Search, onSubmit = { search() })
        }
        item("tiles") {
            A2TileGrid(
                Atlas2Rules.tileColumns(width),
                listOf<@Composable (Modifier) -> Unit>(
                    { m -> A2Tile(Icons.Outlined.Layers, "Similar stories", "Like a book you read", m) { panel = ExpPanel.SIMILAR } },
                    { m -> A2Tile(Icons.AutoMirrored.Outlined.FormatListBulleted, "Similar length", "About as long as one of yours", m) { panel = ExpPanel.LENGTH } },
                    { m -> A2Tile(Icons.Outlined.Bolt, "Short stories", "20 chapters or fewer", m) { go("Short stories") { MugiExpedition.explore(context, MugiExpedition.preset(MugiExpedition.Mode.SHORT, base)) } } },
                    { m -> A2Tile(Icons.Outlined.Landscape, "Long adventures", "200 chapters or more", m) { go("Long adventures") { MugiExpedition.explore(context, MugiExpedition.preset(MugiExpedition.Mode.LONG, base)) } } },
                    { m -> A2Tile(Icons.Outlined.TaskAlt, "Completed", "Stories that are finished", m) { go("Completed stories") { MugiExpedition.explore(context, MugiExpedition.preset(MugiExpedition.Mode.COMPLETED, base)) } } },
                    { m -> A2Tile(Icons.Outlined.Explore, "Theme explorer", "Browse by genre", m) { panel = ExpPanel.THEMES } },
                    { m -> A2Tile(Icons.Outlined.TravelExplore, "Story Detective", "Find a story you half-remember", m) { newDetective() } },
                    { m -> A2Tile(Icons.Outlined.Restore, "Lost Stories", "Books whose source stopped working", m) { panel = ExpPanel.LOST } },
                    { m -> A2Tile(Icons.Outlined.Favorite, "For you", "From books you liked, with reasons", m) { go("For you") { eu.kanade.presentation.more.MugiDiscovery.cached(context)?.recommended.orEmpty() } } },
                    { m -> A2Tile(Icons.Outlined.Diamond, "Hidden gems", "Well rated, little known", m) { go("Hidden gems") { MugiExpedition.explore(context, MugiExpedition.preset(MugiExpedition.Mode.HIDDEN_GEMS, base)) } } },
                ),
            )
        }
        item("avail") {
            A2Switch(
                "Source availability", "Show only stories already found in your sources (checks a few results, one at a time)",
                model.onlyAvailable, Icons.Outlined.Storage,
            ) { on ->
                model.onlyAvailable = on
                if (on) scope.launch { model.checkResults() }
            }
        }
        item("plotindex") {
            val ctx = model.context
            val status = when {
                !model.plotIndexOn -> "Better Story Detective plot matches: downloads public summaries of about 8,000 popular works once (about 8 MB, Wi-Fi only)"
                eu.kanade.presentation.more.MugiPlotIndex.complete(ctx) -> "Ready on this phone. Turn off to delete it."
                else -> "Downloading on Wi-Fi (${eu.kanade.presentation.more.MugiPlotIndex.progress(ctx)}%). Plot search improves as it fills in."
            }
            A2Switch("Offline plot index", status, model.plotIndexOn, Icons.Outlined.TravelExplore) { on -> model.setPlotIndex(on) }
        }
        item("formats") {
            A2Section("Format filters")
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    MugiExpedition.Format.MANGA to "Manga", MugiExpedition.Format.MANHWA to "Manhwa",
                    MugiExpedition.Format.MANHUA to "Manhua", MugiExpedition.Format.LIGHT_NOVEL to "Novel",
                ).forEach { (f, l) ->
                    A2Chip(l, f in model.formats, Icons.AutoMirrored.Outlined.MenuBook) {
                        model.formats = if (f in model.formats) model.formats - f else model.formats + f
                    }
                }
            }
            A2Note("Web novels are found through your novel plugins, not catalog filters.")
        }
    }

    val panelContent: LazyListScope.() -> Unit = {
        when (panel) {
            ExpPanel.SIMILAR, ExpPanel.LENGTH -> {
                val p = panel
                item("ph") { A2Section(if (p == ExpPanel.SIMILAR) "Similar to…" else "As long as…", "Pick one of your identified books") }
                val list = picks
                if (list == null) item("pl") { A2Skeleton(listOf(72.dp, 72.dp)) }
                else if (list.isEmpty()) item("pe") { A2Empty("No identified books yet", "Identify books in Matching & sources to explore from them.") }
                else items(list, key = { "pick-${it.mangaId}" }) { m ->
                    val lib = model.libBook(m.mangaId)
                    A2Row(
                        cover = lib?.cover ?: m.cover, title = m.title, coverWidth = 40.dp,
                        subtitle = if (p == ExpPanel.LENGTH) (lib?.total?.takeIf { it > 0 }?.let { "$it chapters on this phone" } ?: "Chapter count unknown") else m.kindLabel,
                        onClickLabel = "Explore from ${m.title}",
                        onClick = {
                            if (p == ExpPanel.SIMILAR) go("Similar to ${m.title}") { MugiExpedition.similarTo(context, m.aniListId ?: 0, m.title) }
                            else {
                                val n = lib?.total?.takeIf { it > 0 }
                                if (n != null) go("About $n chapters, like ${m.title}") { MugiExpedition.explore(context, MugiExpedition.preset(MugiExpedition.Mode.SIMILAR_LENGTH, base, lengthOf = n)) }
                            }
                        },
                    )
                }
            }
            ExpPanel.THEMES -> {
                item("th") { A2Section("Theme explorer", "Pick a genre") }
                item("tg") {
                    FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GENRES.forEach { g -> A2Chip(g, false) { go("$g stories") { MugiExpedition.explore(context, base.copy(genres = setOf(g))) } } }
                    }
                }
            }
            ExpPanel.DETECTIVE -> if (!privateMode) item("det-$profile") {
                DetectiveForm(model.formats.singleOrNull(), draft, draftTitle) { clues, t ->
                    draft = clues
                    draftTitle = t
                    panel = null
                    val run: suspend () -> Unit = { model.runDetective(clues, t) }
                    last = run
                    scope.launch { run() }
                }
            }
            ExpPanel.LOST -> item("lost") { LostStories(model) { b -> findInSources(scope, context, navigator, b.title, null, "title:${b.title}", b.isNovel) } }
            null -> {}
        }
    }

    val results: LazyListScope.() -> Unit = {
        val title = model.expTitle
        if (title != null) {
            item("rh") { A2Section(title, if (model.checking) "Checking your sources…" else null) }
            model.expParsed?.let { p ->
                item("parsed") {
                    A2Note("Understood as (tap a chip to remove it):")
                    FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (p.labels + p.like.map { "like $it" }).forEach { l ->
                            A2Chip("$l  ×", true) {
                                val next = MugiExpedition.without(p, l)
                                val run: suspend () -> Unit = { model.runParsed(next) }
                                last = run
                                scope.launch { run() }
                            }
                        }
                    }
                    if (p.rest.isNotBlank()) A2Note("Not understood: “${p.rest}” — try Story Detective for plot details.")
                }
            }
            when (model.expLoad) {
                Atlas2Model.Load.LOADING -> item("rl") { A2Skeleton(listOf(96.dp, 96.dp, 96.dp)) }
                Atlas2Model.Load.ERROR -> item("re") { A2Banner("The catalogs couldn't be reached.", "Retry") { last?.let { r -> scope.launch { r() } } } }
                Atlas2Model.Load.EMPTY -> item("rz") {
                    A2Empty("Nothing found", "Try another format, fewer filters or a different clue.")
                    if (model.expTitle == "Story Detective") A2Button("Add a clue", filled = false) { refine() }
                    if (model.expTitle == "Story Detective" && model.plotIndexOffer) PlotIndexOffer(model)
                }
                else -> {
                    if (model.expCandidates.isNotEmpty()) {
                        if (model.plotIndexOffer) item("pio") { PlotIndexOffer(model) }
                        if (model.expQuestions.isNotEmpty()) item("q") {
                            A2Panel {
                                Text("A few answers would narrow this down", color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                model.expQuestions.forEach { qq -> Text("• $qq", color = A2.Muted, fontSize = 13.sp) }
                                A2Button("Refine", filled = false, modifier = Modifier.padding(top = 6.dp)) { refine() }
                            }
                        }
                        items(model.expCandidates, key = { "cand-${it.card.ref}" }) { c ->
                            ResultRow(
                                c.card, model.stateOf(c.card), { find(c.card) }, detail = c.evidence.joinToString(" · "),
                                extra = { A2Pill("Possible match · ${c.confidence.label} confidence", when (c.confidence) { MugiExpedition.Confidence.HIGH -> A2.Good; MugiExpedition.Confidence.MEDIUM -> A2.Accent; else -> A2.Muted }) },
                            )
                        }
                        item("cn") { A2Note("Candidates, never \"the answer\": each one lists the evidence that put it here. Confidence labels describe evidence strength, not measured probabilities. A catalog ID verifies the work, not the remembered plot.") }
                    } else {
                        val shown = Atlas2Rules.availableOnly(model.expResults, model.onlyAvailable) { model.stateOf(it) }
                        if (shown.isEmpty() && model.onlyAvailable) item("ra") {
                            A2Empty("None found in your sources yet", if (model.checking) "Still checking…" else "Turn off Source availability to see every result, or open one to search for it.")
                        }
                        items(shown, key = { "res-${it.aniListId}" }) { c -> ResultRow(c, model.stateOf(c), { find(c) }) }
                    }
                }
            }
        }
    }

    if (width == Atlas2Rules.Width.EXPANDED) {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(0.48f), contentPadding = PaddingValues(bottom = 24.dp)) { controls() }
            LazyColumn(Modifier.weight(0.52f), contentPadding = PaddingValues(bottom = 24.dp)) {
                panelContent()
                if (panel == null) results()
                if (panel == null && model.expTitle == null) item("hint") { A2Empty("Pick an expedition", "Choose a tile, a format or search on the left.") }
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        if (panel != null) {
            item("back") { A2Button("‹ Back to Expedition", filled = false, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { panel = null } }
            panelContent()
        } else {
            results()
            controls()
        }
    }
}

@Composable
private fun ResultRow(c: MugiDiscovery.Card, state: MugiSourceFind.State?, onFind: () -> Unit, detail: String = c.reason, extra: (@Composable () -> Unit)? = null) {
    A2Row(
        cover = c.cover, title = c.title, subtitle = Atlas2Rules.formatsLine(c), detail = detail,
        onClickLabel = "Find ${c.title} in your sources", onClick = onFind,
        pill = if (extra != null) extra else when {
            Atlas2Rules.openable(state) -> ({ A2Pill(state!!.label, A2.Good, Icons.AutoMirrored.Outlined.MenuBook) })
            state == MugiSourceFind.State.POSSIBLE -> ({ A2Pill(state.label, A2.Warn) })
            state != null && state != MugiSourceFind.State.NOT_CHECKED -> ({ A2Pill(state.label, A2.Muted) })
            else -> null
        },
    )
}

/** Story Detective (structured clues; Detective 2.0 adds fuzzy titles and plugins). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetectiveForm(
    format: MugiExpedition.Format?,
    initial: MugiExpedition.Clues?,
    initialTitle: String?,
    onRun: (MugiExpedition.Clues, String?) -> Unit,
) {
    var titleGuess by remember(initialTitle) { mutableStateOf(initialTitle.orEmpty()) }
    var names by remember(initial) { mutableStateOf(initial?.characterNames.orEmpty().joinToString(", ")) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var year by remember(initial) { mutableStateOf(initial?.yearApprox?.toString().orEmpty()) }
    var genres by remember(initial) { mutableStateOf(initial?.genres.orEmpty()) }
    var selectedFormat by remember(initial, format) { mutableStateOf(if (initial == null) format else initial.format) }
    Column {
        A2Section("Story Detective", "Tell what you remember — candidates come with their evidence")
        A2TextField(titleGuess, { titleGuess = it }, "Part of the title, any language or spelling (optional)")
        A2TextField(names, { names = it }, "Character names (comma separated)")
        A2TextField(description, { description = it }, "What happens in it (a few words)", singleLine = false)
        A2TextField(year.filter(Char::isDigit).take(4), { year = it }, "About which year? (optional)")
        Text("Format (optional)", color = A2.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 6.dp))
        FlowRow(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            A2Chip("Any", selectedFormat == null) { selectedFormat = null }
            MugiExpedition.Format.entries.forEach { f ->
                A2Chip(if (f == MugiExpedition.Format.LIGHT_NOVEL) "Novel" else f.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }, selectedFormat == f) { selectedFormat = f }
            }
        }
        Text("Genres", color = A2.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 6.dp))
        FlowRow(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GENRES.forEach { g -> A2Chip(g, g in genres) { genres = if (g in genres) genres - g else genres + g } }
        }
        val ready = titleGuess.isNotBlank() || names.isNotBlank() || description.isNotBlank()
        A2Button("Investigate", modifier = Modifier.fillMaxWidth().padding(12.dp), icon = Icons.Outlined.TravelExplore, enabled = ready) {
            onRun(
                MugiExpedition.Clues(
                    characterNames = names.split(',').map { it.trim() }.filter { it.length >= 2 },
                    genres = genres, format = selectedFormat, yearApprox = year.toIntOrNull(),
                    description = description.trim().ifEmpty { null },
                ),
                titleGuess.trim().ifEmpty { null },
            )
        }
        A2Note("Searches the Knowledge Base titles (fuzzy, many languages), AniList characters and genres, multilingual plot searches and catalog descriptions. Optional web keys are used by the legacy character search path. Every candidate stays a \"possible match\".")
        WebKeys()
    }
}

/**
 * Lost Stories 2.0: books in your regular Library whose source is unavailable or paused (read from Source Health;
 * nothing changed). For each: every known title is searched in your working sources (the broken one left out), each
 * result with an edition check (author, source language), and "Preview migration" opens the app's own migration screen
 * (chapters shown side by side, you confirm). Nothing moves by itself.
 */
@Composable
private fun LostStories(model: Atlas2Model, onFind: (Atlas2Model.LibBook) -> Unit) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val lib = model.library
    val lost = remember(lib) {
        lib.orEmpty().mapNotNull { b ->
            val info = runCatching { MugiSourceHealth.info(b.source) }.getOrNull() ?: return@mapNotNull null
            val why = when {
                info.autoPaused -> "Source paused after repeated failures"
                info.health == MugiSourceHealth.Health.UNAVAILABLE -> "Source unavailable"
                else -> null
            } ?: return@mapNotNull null
            b to why
        }
    }
    val sources = remember(lost) { runCatching { Injekt.get<SourceManager>() }.getOrNull() }
    val results = remember { androidx.compose.runtime.mutableStateMapOf<Long, MugiSourceFind.Result?>() }
    val works = remember { androidx.compose.runtime.mutableStateMapOf<Long, MugiSourceFind.Work>() }
    Column {
        A2Section("Lost Stories", "Books whose source stopped working — find them in a working source")
        if (lib == null) A2Skeleton(listOf(72.dp, 72.dp))
        else if (lost.isEmpty()) A2Empty("No lost stories", "Every book's source answered its last health check (or hasn't been checked yet).")
        else lost.forEach { (b, why) ->
            A2Row(
                cover = b.cover, title = b.title, coverWidth = 44.dp,
                subtitle = (sources?.get(b.source)?.name?.let { "$it · " } ?: "") + why,
                detail = "Read ${b.read} of ${b.total} chapters",
                trailing = {},
            )
            val r = results[b.mangaId]
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                A2Button(if (b.mangaId in results && r == null) "Searching…" else "Look in working sources", filled = false, enabled = !(b.mangaId in results && r == null)) {
                    results[b.mangaId] = null
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val m = MugiBookIdentity.matches(context).firstOrNull { it.mangaId == b.mangaId }
                                val w = sourceWork(context, b.title, m?.aniListId, m?.workKey ?: "title:${b.title}", b.isNovel)
                                works[b.mangaId] = w
                                MugiSourceFind.check(context, w, deep = true)
                            }.getOrNull()
                        }
                        results[b.mangaId] = res?.copy(hits = res.hits.filter { it.sourceId != b.source })
                            ?: MugiSourceFind.Result(MugiSourceFind.State.UNAVAILABLE)
                    }
                }
                A2Button("Preview migration", filled = false) { navigator?.push(eu.kanade.tachiyomi.ui.browse.migration.search.MigrateSearchScreen(b.mangaId)) }
            }
            if (r != null) {
                if (r.hits.isEmpty()) A2Note(if (r.state == MugiSourceFind.State.UNAVAILABLE) "Your sources couldn't be searched right now." else "Not found in your working sources (searched ${r.searched}).")
                r.hits.take(5).forEach { h ->
                    val w = works[b.mangaId]
                    val authorOk = w?.authors?.takeIf { it.isNotEmpty() }?.let { a -> h.author?.let { ha -> a.any { BookMatchRules.similarity(it, ha) >= 0.85 } } }
                    val lang = sources?.get(h.sourceId)?.let { (it as? eu.kanade.tachiyomi.source.CatalogueSource)?.lang }
                    A2Row(
                        null, h.title, listOfNotNull(h.sourceName, lang?.uppercase()).joinToString(" · "), showCover = false,
                        detail = listOfNotNull(
                            if (h.verified) "Same work (checked)" else "Possible match",
                            when (authorOk) { true -> "author matches"; false -> "different author — another edition?"; null -> "author not listed" },
                            "chapter count: compare in the migration preview",
                        ).joinToString(" · "),
                        onClickLabel = "Open in ${h.sourceName}", onClick = { onFind(b) },
                    )
                }
            }
        }
        A2Note("Never migrates anything by itself. Source health is only read here, never changed.")
    }
}

/** Your own Tavily / Exa key (optional): encrypted on this device, never synced, never sent anywhere else. */
@Composable
private fun WebKeys() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    A2Row(
        null, "Web search with your own key (optional)",
        remember(refresh) { eu.kanade.presentation.more.MugiSearchKeys.Provider.entries.filter { eu.kanade.presentation.more.MugiSearchKeys.has(context, it) }.joinToString { it.label + " key saved" }.ifEmpty { "No key — off" } },
        showCover = false, onClickLabel = "Web search keys", onClick = { open = !open },
    )
    if (open) eu.kanade.presentation.more.MugiSearchKeys.Provider.entries.forEach { p ->
        var key by remember(p) { mutableStateOf("") }
        A2TextField(key, { key = it }, "${p.label} API key")
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            A2Button("Save ${p.label} key", enabled = key.isNotBlank()) { eu.kanade.presentation.more.MugiSearchKeys.set(context, p, key); key = ""; refresh++ }
            if (eu.kanade.presentation.more.MugiSearchKeys.has(context, p)) A2Button("Remove", filled = false) { eu.kanade.presentation.more.MugiSearchKeys.set(context, p, null); refresh++ }
        }
    }
    if (open) A2Note("Keys are encrypted with a key kept in this phone's Keystore. Requests go from your phone to the provider under your key; only the words you typed are sent.")
}

@Composable
private fun PlotIndexOffer(model: Atlas2Model) {
    A2Panel {
        Text("Get better plot matches", color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        A2Note("Download the offline plot index: public summaries of about 8,000 popular works, once (about 8 MB, Wi-Fi only). Your library and searches stay on this phone. You can turn it off later with the Offline plot index switch.")
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            A2Button("Download") { model.setPlotIndex(true) }
            A2Button("Not now", filled = false) { model.dismissPlotIndexOffer() }
        }
    }
}
