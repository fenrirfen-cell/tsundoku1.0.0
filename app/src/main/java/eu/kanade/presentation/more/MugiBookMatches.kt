package eu.kanade.presentation.more

import androidx.compose.foundation.background
import eu.kanade.presentation.components.mugiReadGlassCover
import eu.kanade.presentation.components.mugiReadGlassPanel
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Book matches": which AniList entry each regular-Library book is. Suggested matches can be confirmed one by one or
 * all at once; uncertain ones are picked from the possible entries; unmatched ones can take a catalog link. Plain
 * building blocks only, so the Atlas redesign can restyle it. Secret Library books never appear.
 */
class MugiBookMatchesScreen(private val focus: Long? = null) : Screen() {

    @Composable
    override fun Content() {
        // Modern: the approved Atlas review page (Suggested / Ambiguous / Unmatched); Voyage keeps the plain page
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            MugiBookMatchesModern(focus)
            return
        }
        ContentPlain()
    }

    @Composable
    private fun ContentPlain() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern || !eu.kanade.tachiyomi.EmbeddedHost.isMugi
        val bg = if (modern) Color(0xFF0D0F12) else Color(0xFF140E09)
        val card = if (modern) Color(0xFF191D23) else Color(0xFF302116)
        val text = if (modern) Color(0xFFF5F7FA) else Color(0xFFF5D99A)
        val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8BAA5)
        val accent = if (modern) Color(0xFF7DD3FC) else Color(0xFFD9A441)
        val onAccent = if (modern) Color(0xFF06222E) else Color(0xFF2A1A08)

        val privateIds by Vault.privateIds.collectAsState()
        val changed by MugiBookIdentity.changed.collectAsState()
        val progress by MugiBookIdentity.progress.collectAsState()
        var all by remember { mutableStateOf<List<MugiBookIdentity.Match>?>(null) }
        var lookups by remember { mutableStateOf(MugiBookIdentity.lookupsOn(context)) }
        val links = remember { mutableStateMapOf<Long, String>() }
        val found = remember { mutableStateMapOf<Long, MugiBookIdentity.ManualSearchResult>() }
        val searching = remember { mutableStateMapOf<Long, Boolean>() }
        val scope = rememberCoroutineScope()
        LaunchedEffect(if (progress.running) -1 else changed, privateIds) { all = withContext(Dispatchers.IO) { MugiBookIdentity.matches(context) } }

        @Composable
        fun action(label: String, a11y: String, onClick: () -> Unit) = Text(
            label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = a11y, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 12.dp),
        )

        val correcting = remember { mutableStateMapOf<Long, Boolean>() }
        LaunchedEffect(privateIds) {
            privateIds.forEach { id -> links.remove(id); found.remove(id); searching.remove(id); correcting.remove(id) }
            all = all?.filterNot { it.mangaId in privateIds }
        }

        @Composable
        fun SearchBox(m: MugiBookIdentity.Match) {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = links[m.mangaId] ?: m.title, onValueChange = { links[m.mangaId] = it }, singleLine = true,
                    label = { Text("Title or catalog link") }, modifier = Modifier.fillMaxWidth(),
                )
                Row {
                    action(if (searching[m.mangaId] == true) "Searching…" else "Search / use link", "Search or use catalog link") {
                        if (searching[m.mangaId] == true) return@action
                        val q = links[m.mangaId] ?: m.title
                        val ids = MugiBookIdentity.parseCatalogLink(q)?.takeIf { q.trim().startsWith("https://") || q.trim().startsWith("http://") }
                        if (ids != null) MugiBookIdentity.confirmIds(context, m.mangaId, ids)
                        else {
                            searching[m.mangaId] = true
                            found.remove(m.mangaId)
                            scope.launch {
                                try {
                                    val res = MugiBookIdentity.manualSearch(context, m.mangaId, q)
                                    if (!Vault.isPrivate(m.mangaId)) found[m.mangaId] = res
                                }
                                finally { searching[m.mangaId] = false }
                            }
                        }
                    }
                }
                found[m.mangaId]?.let { res ->
                    Text(res.message, color = muted, fontSize = 12.sp)
                    res.choices.forEach { ch -> ChoiceRow(ch, text, muted, accent) { MugiBookIdentity.confirmChoice(context, m.mangaId, ch) } }
                }
            }
        }

        @Composable
        fun header(t: String) = Text(
            t, color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp).semantics { heading() },
        )

        Column(
            Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars).imePadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) {
                    Text("←", color = text, fontSize = 24.sp)
                }
                Text("Book matches", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
            }
            val list = all?.filterNot { it.mangaId in privateIds }
            if (list == null) {
                Text("Looking at your Library…", color = muted, modifier = Modifier.padding(16.dp))
                return@Column
            }
            val c = MugiBookIdentity.counts(list)
            val suggested = list.filter { it.status == MugiBookIdentity.Status.SUGGESTED }
            val unsure = list.filter { it.status == MugiBookIdentity.Status.UNSURE }
            val unmatched = list.filter { it.status == MugiBookIdentity.Status.UNMATCHED }
            val auto = list.filter { it.status == MugiBookIdentity.Status.LINKED || it.status == MugiBookIdentity.Status.VERIFIED || it.status == MugiBookIdentity.Status.STRONG }
            val sourceOnly = list.filter { it.status == MugiBookIdentity.Status.SOURCE_ONLY }
            val order: (List<MugiBookIdentity.Match>) -> List<MugiBookIdentity.Match> = { l -> l.sortedBy { if (it.mangaId == focus) "" else it.title.lowercase() } }

            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Text(
                        "${c.matched} matched" + (if (c.sourceOnly > 0) " (${c.sourceOnly} source-only)" else "") +
                            " · ${c.suggested} suggested · ${c.ambiguous} ambiguous · ${c.unmatched} unmatched" +
                            if (progress.running) " · checking ${progress.done}/${progress.total}" else "",
                        color = text, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    Text(
                        "Identified automatically from your trackers, your books' own details, Smart Sort, the Knowledge Base and " +
                            "public catalogs. Authors, format and similar entries are compared too; you're only asked when it's " +
                            "genuinely unclear. Story tools show chapter numbers only for exact links (trackers, source links) or your own choice.",
                        color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(card)
                            .clickable(role = Role.Switch) { lookups = !lookups; MugiBookIdentity.setLookups(context, lookups); if (lookups) MugiBookIdentity.startChecks(context) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Look up books in public catalogs", color = text, fontSize = 14.sp)
                            Text(
                                "Sends only a book's title (or a catalog id) to public catalogs — AniList, MangaUpdates, MangaBaka, MangaDex and others — with no account and no history. Off: only your trackers and data on this phone are used.",
                                color = muted, fontSize = 12.sp,
                            )
                        }
                        Switch(checked = lookups, onCheckedChange = null)
                    }
                    KbSourcesNote(muted, accent)
                IdentityReport(text, muted, accent)
                }
                if (suggested.isNotEmpty()) {
                    item { header("Suggested (${suggested.size}) — confirm individually") }
                    items(order(suggested), key = { "s" + it.mangaId }) { m ->
                        val ch = MugiBookIdentity.candidateOf(m)
                        MatchCard(card, text, muted, m, (if (m.strong) "Strong: " else "Check: ") + m.source) {
                            Column {
                                ch?.let { ChoiceRow(it, text, muted, accent, null) }
                                Row {
                                    action("Confirm", "Confirm the match for ${m.title}") { MugiBookIdentity.confirmMatch(context, m) }
                                    action("Not this", "This isn't ${m.title}") { MugiBookIdentity.rejectMatch(context, m) }
                                    action("Correct", "Search for a different entry") { correcting[m.mangaId] = correcting[m.mangaId] != true }
                                }
                                if (correcting[m.mangaId] == true) SearchBox(m)
                            }
                        }
                    }
                }
                if (unsure.isNotEmpty()) {
                    item { header("Ambiguous — pick one (${unsure.size})") }
                    items(order(unsure), key = { "u" + it.mangaId }) { m ->
                        MatchCard(card, text, muted, m, m.source) {
                            Column {
                                m.choices.forEach { ch ->
                                    ChoiceRow(ch, text, muted, accent) { MugiBookIdentity.confirmChoice(context, m.mangaId, ch) }
                                }
                                action("None of these", "None of these is ${m.title}") { MugiBookIdentity.markNone(context, m.mangaId) }
                                SearchBox(m)
                            }
                        }
                    }
                }
                if (unmatched.isNotEmpty()) {
                    item { header("Unmatched (${unmatched.size})") }
                    items(order(unmatched), key = { "n" + it.mangaId }) { m ->
                        MatchCard(card, text, muted, m, m.source) {
                            SearchBox(m)
                        }
                    }
                }
                if (auto.isNotEmpty()) {
                    item { header("Identified & linked (${auto.size})") }
                    items(order(auto), key = { "a" + it.mangaId }) { m ->
                        MatchCard(card, text, muted, m, m.source) {
                            Column {
                                MugiBookIdentity.candidateOf(m)?.let { ChoiceRow(it, text, muted, accent, null) }
                                // optional: confirming makes it an exact link (chapter tools); "Not this" corrects it
                                if (m.status != MugiBookIdentity.Status.LINKED && (m.ids.isNotEmpty() || m.aniListId != null)) Row {
                                    action("Confirm", "Confirm the match for ${m.title}") { MugiBookIdentity.confirmMatch(context, m) }
                                    action("Not this", "This isn't ${m.title}") { MugiBookIdentity.rejectMatch(context, m) }
                                }
                                action("Correct", "Search for a different entry") { correcting[m.mangaId] = correcting[m.mangaId] != true }
                                if (correcting[m.mangaId] == true) SearchBox(m)
                            }
                        }
                    }
                }
                if (sourceOnly.isNotEmpty()) {
                    item { header("Source-only stories (${sourceOnly.size})") }
                    items(order(sourceOnly), key = { "o" + it.mangaId }) { m -> MatchCard(card, text, muted, m, m.source) {
                        action("Find an entry", "Search for ${m.title}") { correcting[m.mangaId] = correcting[m.mangaId] != true }
                        if (correcting[m.mangaId] == true) SearchBox(m)
                    } }
                }
            }
        }
    }
}

/** Your book: its cover, title, authors (from the book's own details). */
@Composable
private fun MatchCard(card: Color, text: Color, muted: Color, m: MugiBookIdentity.Match, detail: String, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(card).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp, 62.dp).clip(RoundedCornerShape(6.dp)).background(muted.copy(alpha = 0.2f))) {
                if (m.cover != null) AsyncImage(model = m.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(m.title, color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (m.authors.isNotBlank()) Text(m.authors, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) Text(detail, color = muted, fontSize = 12.sp)
            }
        }
        actions()
    }
}

/** An AniList entry: cover, format badge (Novel / Manga / Manhwa / Manhua / One-shot), authors, year. */
@Composable
private fun ChoiceRow(c: MugiBookIdentity.Choice, text: Color, muted: Color, accent: Color, onChoose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp, 52.dp).clip(RoundedCornerShape(5.dp)).background(muted.copy(alpha = 0.2f))) {
            if (c.cover != null) AsyncImage(model = c.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, color = text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c.format.isBlank() && c.authors.isBlank() && c.year == null && c.detail.isNotBlank()) Text(c.detail, color = muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.format.isNotBlank()) Text(
                    c.format, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(listOfNotNull(c.year?.toString(), c.authors.takeIf { it.isNotBlank() }, c.providers.takeIf { it.isNotEmpty() }?.joinToString(" + ")).joinToString(" · "), color = muted, fontSize = 11.sp,
                    modifier = Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onChoose != null && c.ids.isNotEmpty()) Text(
            "Choose", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Choose ${c.title}") { onChoose() }.padding(horizontal = 10.dp, vertical = 12.dp),
        )
    }
}

/**
 * Modern review page (Atlas mockup 02): summary, Suggested / Ambiguous / Unmatched tabs, your book beside the
 * AniList entry with format, author, year and the evidence; Confirm / Not this / Correct. Same functions as the
 * plain page; bulk confirm only for strong, unambiguous suggestions. Secret Library books never appear here.
 */
@Composable
private fun MugiBookMatchesModern(focus: Long?) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val bg = Color(0xFF0D0F12)
    val text = Color(0xFFF5F7FA)
    val muted = Color(0xFFB9BEC9)
    val accent = Color(0xFF7DD3FC)
    val onAccent = Color(0xFF06222E)
    val privateIds by Vault.privateIds.collectAsState()
    val changed by MugiBookIdentity.changed.collectAsState()
    val progress by MugiBookIdentity.progress.collectAsState()
    var all by remember { mutableStateOf<List<MugiBookIdentity.Match>?>(null) }
    var lookups by remember { mutableStateOf(MugiBookIdentity.lookupsOn(context)) }
    val links = remember { mutableStateMapOf<Long, String>() }
    val found = remember { mutableStateMapOf<Long, MugiBookIdentity.ManualSearchResult>() }
    val searching = remember { mutableStateMapOf<Long, Boolean>() }
    val correcting = remember { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(privateIds) {
        privateIds.forEach { id -> links.remove(id); found.remove(id); searching.remove(id); correcting.remove(id) }
        all = all?.filterNot { it.mangaId in privateIds }
    }
    var tab by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(if (progress.running) -1 else changed, privateIds) { all = withContext(Dispatchers.IO) { MugiBookIdentity.matches(context) } }
    val glass = RoundedCornerShape(18.dp)

    @Composable
    fun Btn(label: String, a11y: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Box(
            modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                .then(if (primary) Modifier.background(accent) else Modifier.mugiReadGlassPanel(RoundedCornerShape(12.dp)))
                .clickable(role = Role.Button, onClickLabel = a11y, onClick = onClick).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = if (primary) onAccent else text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }

    @Composable
    fun SearchBox(m: MugiBookIdentity.Match) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            OutlinedTextField(
                value = links[m.mangaId] ?: m.title, onValueChange = { links[m.mangaId] = it }, singleLine = true,
                label = { Text("Search the catalogs, or paste a catalog link") }, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = text, unfocusedTextColor = text, focusedBorderColor = accent, unfocusedBorderColor = Color(0x40FFFFFF),
                    focusedLabelColor = accent, unfocusedLabelColor = muted, cursorColor = accent,
                ),
            )
            Btn(if (searching[m.mangaId] == true) "Searching…" else "Search / use link", "Search or use catalog link", primary = false, modifier = Modifier.padding(top = 6.dp)) {
                if (searching[m.mangaId] == true) return@Btn
                val q = links[m.mangaId] ?: m.title
                val ids = MugiBookIdentity.parseCatalogLink(q)?.takeIf { q.trim().startsWith("https://") || q.trim().startsWith("http://") }
                if (ids != null) MugiBookIdentity.confirmIds(context, m.mangaId, ids)
                else {
                    searching[m.mangaId] = true
                    found.remove(m.mangaId)
                    scope.launch {
                        try {
                                val res = MugiBookIdentity.manualSearch(context, m.mangaId, q)
                                if (!Vault.isPrivate(m.mangaId)) found[m.mangaId] = res
                            }
                        finally { searching[m.mangaId] = false }
                    }
                }
            }
            found[m.mangaId]?.let { res ->
                Text(res.message, color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                res.choices.forEach { ch -> ModernChoice(ch, text, muted, accent, onAccent) { MugiBookIdentity.confirmChoice(context, m.mangaId, ch) } }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars).imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) {
                Text("←", color = text, fontSize = 24.sp)
            }
            Text("Review matches", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
        }
        val list = all?.filterNot { it.mangaId in privateIds }
        if (list == null) {
            Text("Looking at your Library…", color = muted, modifier = Modifier.padding(16.dp))
            repeat(2) { Box(Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 14.dp, vertical = 6.dp).mugiReadGlassPanel(glass)) }
            return@Column
        }
        val c = MugiBookIdentity.counts(list)
        val order: (List<MugiBookIdentity.Match>) -> List<MugiBookIdentity.Match> = { l -> l.sortedBy { if (it.mangaId == focus) "" else it.title.lowercase() } }
        val suggested = order(list.filter { it.status == MugiBookIdentity.Status.SUGGESTED })
        val unsure = order(list.filter { it.status == MugiBookIdentity.Status.UNSURE })
        val unmatched = order(list.filter { it.status == MugiBookIdentity.Status.UNMATCHED })
        val auto = order(list.filter { it.status == MugiBookIdentity.Status.LINKED || it.status == MugiBookIdentity.Status.VERIFIED || it.status == MugiBookIdentity.Status.STRONG })
        val sourceOnly = order(list.filter { it.status == MugiBookIdentity.Status.SOURCE_ONLY })
        LaunchedEffect(focus, list.isNotEmpty()) {
            // a "Fix" from the Atlas opens on the tab that holds that book
            if (focus != null) tab = when (list.firstOrNull { it.mangaId == focus }?.status) {
                MugiBookIdentity.Status.UNSURE -> 1
                MugiBookIdentity.Status.UNMATCHED -> 2
                else -> 0
            }
        }
        // summary
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).mugiReadGlassPanel(glass).padding(vertical = 12.dp)) {
            listOf(Triple(c.matched, "Matched", Color(0xFF4CD787)), Triple(c.toCheck, "Needs review", Color(0xFFFFB547)), Triple(c.unmatched, "Unmatched", muted)).forEach { (n, l, col) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$n", color = col, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(l, color = muted, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        if (progress.running) Text("Identifying books ${progress.done}/${progress.total}…", color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
        // tabs
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(44.dp).mugiReadGlassPanel(RoundedCornerShape(50)).padding(3.dp)) {
            listOf("Suggested" to suggested.size + auto.size, "Ambiguous" to unsure.size, "Unmatched" to unmatched.size).forEachIndexed { i, (l, n) ->
                val on = tab == i
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (on) accent else Color.Transparent)
                        .clickable(role = Role.Tab, onClickLabel = l) { tab = i },
                    contentAlignment = Alignment.Center,
                ) { Text("$l $n", color = if (on) onAccent else text, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            when (tab) {
                0 -> {
                    if (suggested.isEmpty() && auto.isEmpty() && sourceOnly.isEmpty()) item { Text("Nothing to review here.", color = muted, modifier = Modifier.padding(16.dp)) }
                    items(suggested, key = { "s" + it.mangaId }) { m ->
                        ModernMatchCard(m, (if (m.strong) "Strong · " else "Check · ") + m.source, text, muted, accent, onAccent, glass) {
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Btn("Confirm", "Confirm the match for ${m.title}", true, Modifier.weight(1f)) { MugiBookIdentity.confirmMatch(context, m) }
                                Btn("Not this", "This isn't ${m.title}", false, Modifier.weight(1f)) { MugiBookIdentity.rejectMatch(context, m) }
                                Btn("Correct", "Pick the right entry for ${m.title}", false, Modifier.weight(1f)) { correcting[m.mangaId] = !(correcting[m.mangaId] ?: false) }
                            }
                            if (correcting[m.mangaId] == true) SearchBox(m)
                        }
                    }
                    if (auto.isNotEmpty()) item {
                        Text("Identified & linked (${auto.size})", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp).semantics { heading() })
                    }
                    items(auto, key = { "a" + it.mangaId }) { m ->
                        ModernMatchCard(m, m.source, text, muted, accent, onAccent, glass) {
                            // optional: confirming makes it an exact link (chapter tools); "Not this" corrects it
                            if (m.status != MugiBookIdentity.Status.LINKED && (m.ids.isNotEmpty() || m.aniListId != null)) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Btn("Confirm", "Confirm the match for ${m.title}", true, Modifier.weight(1f)) { MugiBookIdentity.confirmMatch(context, m) }
                                Btn("Not this", "This isn't ${m.title}", false, Modifier.weight(1f)) { MugiBookIdentity.rejectMatch(context, m) }
                            }
                            Btn("Correct", "Search for a different entry", false, Modifier.fillMaxWidth().padding(top = 8.dp)) { correcting[m.mangaId] = correcting[m.mangaId] != true }
                            if (correcting[m.mangaId] == true) SearchBox(m)
                        }
                    }
                    if (sourceOnly.isNotEmpty()) item {
                        Text("Source-only stories (${sourceOnly.size})", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp).semantics { heading() })
                    }
                    items(sourceOnly, key = { "o" + it.mangaId }) { m ->
                        ModernMatchCard(m, m.source, text, muted, accent, onAccent, glass, showCandidate = false) {
                            Btn("Find an entry", "Search for ${m.title}", false, Modifier.fillMaxWidth().padding(top = 8.dp)) { correcting[m.mangaId] = correcting[m.mangaId] != true }
                            if (correcting[m.mangaId] == true) SearchBox(m)
                        }
                    }
                }
                1 -> {
                    if (unsure.isEmpty()) item { Text("No ambiguous books.", color = muted, modifier = Modifier.padding(16.dp)) }
                    items(unsure, key = { "u" + it.mangaId }) { m ->
                        ModernMatchCard(m, m.source, text, muted, accent, onAccent, glass, showCandidate = false) {
                            Text("Pick the right entry", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                            m.choices.forEach { ch -> ModernChoice(ch, text, muted, accent, onAccent) { MugiBookIdentity.confirmChoice(context, m.mangaId, ch) } }
                            Btn("None of these", "None of these is ${m.title}", false, Modifier.padding(top = 8.dp).fillMaxWidth()) { MugiBookIdentity.markNone(context, m.mangaId) }
                            SearchBox(m)
                        }
                    }
                }
                else -> {
                    if (unmatched.isEmpty()) item { Text("Every book has a match.", color = muted, modifier = Modifier.padding(16.dp)) }
                    items(unmatched, key = { "n" + it.mangaId }) { m ->
                        ModernMatchCard(m, m.source, text, muted, accent, onAccent, glass, showCandidate = false) { SearchBox(m) }
                    }
                }
            }
            // about matching: the lookup setting and where data comes from
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).mugiReadGlassPanel(glass).padding(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Switch) { lookups = !lookups; MugiBookIdentity.setLookups(context, lookups); if (lookups) MugiBookIdentity.startChecks(context) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Look up books in public catalogs", color = text, fontSize = 14.sp)
                            Text("Sends only a book's title (or a catalog id) to public catalogs — AniList, MangaUpdates, MangaBaka, MangaDex and others — with no account and no history. Off: only your trackers and data on this phone are used.", color = muted, fontSize = 12.sp)
                        }
                        Switch(checked = lookups, onCheckedChange = null)
                    }
                    Text(
                        "Authors, format and similar entries are compared too; you're only asked when it's genuinely unclear. A novel and its comic are different works, " +
                            "and manga, manhwa and manhua are never mixed up. Story tools show chapter numbers only for exact links or your own choice.",
                        color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                MugiDataSourcesSection(text, muted, accent)
                IdentityReport(text, muted, accent)
            }
        }
    }
}

/** Your book beside the suggested AniList entry, with the evidence. */
@Composable
private fun ModernMatchCard(
    m: MugiBookIdentity.Match, evidence: String, text: Color, muted: Color, accent: Color, onAccent: Color,
    shape: androidx.compose.ui.graphics.Shape, showCandidate: Boolean = true, actions: @Composable () -> Unit,
) {
    val cand = if (showCandidate) MugiBookIdentity.candidateOf(m) else null
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).mugiReadGlassPanel(shape).padding(12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Your book", color = muted, fontSize = 11.sp)
                Row(Modifier.padding(top = 4.dp)) {
                    Box(Modifier.size(52.dp, 74.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A1D24)).mugiReadGlassCover(true, 8.dp)) {
                        if (m.cover != null) AsyncImage(model = m.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.title, color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (m.authors.isNotBlank()) Text(m.authors, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (cand != null) {
                Text("→", color = muted, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 30.dp))
                Column(Modifier.weight(1f)) {
                    Text("AniList", color = muted, fontSize = 11.sp)
                    Row(Modifier.padding(top = 4.dp)) {
                        Box(Modifier.size(52.dp, 74.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A1D24)).mugiReadGlassCover(true, 8.dp)) {
                            if (cand.cover != null) AsyncImage(model = cand.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cand.title, color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            FormatLine(cand, muted, accent)
                        }
                    }
                }
            }
        }
        if (evidence.isNotBlank()) Text(evidence, color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        actions()
    }
}

@Composable
private fun FormatLine(c: MugiBookIdentity.Choice, muted: Color, accent: Color) {
    Column {
        if (c.format.isNotBlank()) Text(
            c.format, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        val facts = listOfNotNull(c.authors.takeIf { it.isNotBlank() }, c.year?.toString(), c.providers.takeIf { it.isNotEmpty() }?.joinToString(" + ")).joinToString(" · ")
        if (facts.isNotBlank()) Text(facts, color = muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One possible entry (from any catalog) with Choose. */
@Composable
private fun ModernChoice(c: MugiBookIdentity.Choice, text: Color, muted: Color, accent: Color, onAccent: Color, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).mugiReadGlassPanel(RoundedCornerShape(12.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp, 58.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1A1D24)).mugiReadGlassCover(true, 6.dp)) {
            if (c.cover != null) AsyncImage(model = c.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, color = text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c.format.isBlank() && c.authors.isBlank() && c.year == null && c.detail.isNotBlank()) Text(c.detail, color = muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FormatLine(c, muted, accent)
        }
        if (c.ids.isNotEmpty()) Text(
            "Choose", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(accent)
                .clickable(role = Role.Button, onClickLabel = "Choose ${c.title}", onClick = onChoose).padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

/**
 * Optional matching report (coverage by format, catalog and reason; Secret Library never included) and the catalogs'
 * credit. Identification never waits for it; it's for spotting problems.
 */
@Composable
private fun IdentityReport(text: Color, muted: Color, accent: Color) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var report by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open && report == null) report = withContext(Dispatchers.IO) { runCatching { MugiBookIdentity.report(context) }.getOrNull() } }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(MugiCatalogs.CREDIT, color = muted, fontSize = 11.sp)
        Row {
            Text(
                if (open) "Hide the matching report" else "Matching report",
                color = accent, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { open = !open; if (!open) report = null }.padding(vertical = 10.dp),
            )
            if (open && report != null) Text(
                "Copy",
                color = accent, fontSize = 12.sp,
                modifier = Modifier.padding(start = 16.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { clipboard.setText(androidx.compose.ui.text.AnnotatedString(report!!)) }.padding(vertical = 10.dp),
            )
        }
        if (open) Text(report ?: "Preparing…", color = text, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
    }
}
