package eu.kanade.presentation.more

import androidx.compose.foundation.background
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Book matches": which AniList entry each regular-Library book is. Suggested matches can be confirmed one by one or
 * all at once; uncertain ones are picked from the possible entries; unmatched ones can take an AniList link. Plain
 * building blocks only, so the Atlas redesign can restyle it. Secret Library books never appear.
 */
class MugiBookMatchesScreen(private val focus: Long? = null) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern || !eu.kanade.tachiyomi.EmbeddedHost.isMugi
        val bg = if (modern) Color(0xFF0D0F12) else Color(0xFF140E09)
        val card = if (modern) Color(0xFF191D23) else Color(0xFF302116)
        val text = if (modern) Color(0xFFF5F7FA) else Color(0xFFF5D99A)
        val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8BAA5)
        val accent = if (modern) Color(0xFF7DD3FC) else Color(0xFFD9A441)
        val onAccent = if (modern) Color(0xFF06222E) else Color(0xFF2A1A08)

        val changed by MugiBookIdentity.changed.collectAsState()
        val progress by MugiBookIdentity.progress.collectAsState()
        var all by remember { mutableStateOf<List<MugiBookIdentity.Match>?>(null) }
        var lookups by remember { mutableStateOf(MugiBookIdentity.lookupsOn(context)) }
        val links = remember { mutableStateMapOf<Long, String>() }
        val found = remember { mutableStateMapOf<Long, List<MugiBookIdentity.Choice>>() }
        val scope = rememberCoroutineScope()
        LaunchedEffect(if (progress.running) -1 else changed) { all = withContext(Dispatchers.IO) { MugiBookIdentity.matches(context) } }

        @Composable
        fun action(label: String, a11y: String, onClick: () -> Unit) = Text(
            label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = a11y, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 12.dp),
        )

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
            val list = all
            if (list == null) {
                Text("Looking at your Library…", color = muted, modifier = Modifier.padding(16.dp))
                return@Column
            }
            val c = MugiBookIdentity.counts(list)
            val suggested = list.filter { it.status == MugiBookIdentity.Status.SUGGESTED }
            val unsure = list.filter { it.status == MugiBookIdentity.Status.UNSURE }
            val unmatched = list.filter { it.status == MugiBookIdentity.Status.UNMATCHED }
            val auto = list.filter { it.status == MugiBookIdentity.Status.VERIFIED }
            val order: (List<MugiBookIdentity.Match>) -> List<MugiBookIdentity.Match> = { l -> l.sortedBy { if (it.mangaId == focus) "" else it.title.lowercase() } }

            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Text(
                        "${c.matched} matched · ${c.suggested} suggested · ${c.ambiguous} ambiguous · ${c.unmatched} unmatched" +
                            if (progress.running) " · checking ${progress.done}/${progress.total}" else "",
                        color = text, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    Text(
                        "Matched on this phone from your trackers, the Knowledge Base and your books' details. A title alone never " +
                            "counts as a match: authors, format, year and similar entries are compared too. Story tools show " +
                            "chapter numbers only for books linked by a tracker or confirmed by you.",
                        color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(card)
                            .clickable(role = Role.Switch) { lookups = !lookups; MugiBookIdentity.setLookups(context, lookups); if (lookups) MugiBookIdentity.startChecks(context) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Look up unmatched books on AniList", color = text, fontSize = 14.sp)
                            Text(
                                "Sends only a book's title to AniList's public catalog (no account, no history). Off: only your trackers and data on this phone are used.",
                                color = muted, fontSize = 12.sp,
                            )
                        }
                        Switch(checked = lookups, onCheckedChange = null)
                    }
                    KbSourcesNote(muted, accent)
                }
                if (suggested.isNotEmpty()) {
                    val strong = suggested.filter { it.strong }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { header("Suggested (${suggested.size})") }
                            // bulk confirmation only for strong, unambiguous suggestions (authors match, nothing similar competes)
                            if (strong.isNotEmpty()) Text(
                                "Confirm ${strong.size} strong", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(end = 12.dp).clip(RoundedCornerShape(50)).background(accent)
                                    .clickable(role = Role.Button, onClickLabel = "Confirm ${strong.size} strong suggested matches") { MugiBookIdentity.confirmAll(context, strong) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                    items(order(suggested), key = { "s" + it.mangaId }) { m ->
                        val ch = m.choices.firstOrNull { it.aniListId == m.aniListId }
                        MatchCard(card, text, muted, m, (if (m.strong) "Strong: " else "Check: ") + m.source) {
                            Column {
                                ch?.let { ChoiceRow(it, text, muted, accent, null) }
                                Row {
                                    action("Confirm", "Confirm the match for ${m.title}") { MugiBookIdentity.confirm(context, m.mangaId, m.aniListId!!) }
                                    action("Not this", "This isn't ${m.title}") { MugiBookIdentity.reject(context, m.mangaId, m.aniListId!!) }
                                }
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
                                    ChoiceRow(ch, text, muted, accent) { MugiBookIdentity.confirm(context, m.mangaId, ch.aniListId) }
                                }
                                action("None of these", "None of these is ${m.title}") { MugiBookIdentity.markNone(context, m.mangaId) }
                            }
                        }
                    }
                }
                if (unmatched.isNotEmpty()) {
                    item { header("Unmatched (${unmatched.size})") }
                    items(order(unmatched), key = { "n" + it.mangaId }) { m ->
                        MatchCard(card, text, muted, m, m.source) {
                            Column(Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = links[m.mangaId] ?: m.title, onValueChange = { links[m.mangaId] = it }, singleLine = true,
                                    label = { Text("Search AniList, or paste an AniList link") }, modifier = Modifier.fillMaxWidth(),
                                )
                                Row {
                                    action("Search", "Search AniList for ${m.title}") {
                                        val q = links[m.mangaId] ?: m.title
                                        val id = if (q.contains("anilist.co")) MugiBookIdentity.parseAniListLink(q) else null
                                        if (id != null) MugiBookIdentity.confirm(context, m.mangaId, id)
                                        else scope.launch { found[m.mangaId] = MugiBookIdentity.manualSearch(context, m.mangaId, q) }
                                    }
                                }
                                found[m.mangaId]?.let { res ->
                                    if (res.isEmpty()) Text("Nothing found.", color = muted, fontSize = 12.sp)
                                    res.forEach { ch -> ChoiceRow(ch, text, muted, accent) { MugiBookIdentity.confirm(context, m.mangaId, ch.aniListId) } }
                                }
                            }
                        }
                    }
                }
                if (auto.isNotEmpty()) {
                    item { header("Matched by title and author (${auto.size})") }
                    items(order(auto), key = { "a" + it.mangaId }) { m ->
                        MatchCard(card, text, muted, m, m.source) {
                            Column {
                                m.choices.firstOrNull { it.aniListId == m.aniListId }?.let { ChoiceRow(it, text, muted, accent, null) }
                                Row {
                                    action("Confirm", "Confirm the match for ${m.title}") { MugiBookIdentity.confirm(context, m.mangaId, m.aniListId!!) }
                                    action("Not this", "This isn't ${m.title}") { MugiBookIdentity.reject(context, m.mangaId, m.aniListId!!) }
                                }
                            }
                        }
                    }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.format.isNotBlank()) Text(
                    c.format, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(listOfNotNull(c.year?.toString(), c.authors.takeIf { it.isNotBlank() }).joinToString(" · "), color = muted, fontSize = 11.sp,
                    modifier = Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onChoose != null && c.aniListId > 0) Text(
            "Choose", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Choose ${c.title}") { onChoose() }.padding(horizontal = 10.dp, vertical = 12.dp),
        )
    }
}
