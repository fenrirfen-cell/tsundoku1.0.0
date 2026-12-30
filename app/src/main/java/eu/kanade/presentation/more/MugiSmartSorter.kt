package eu.kanade.presentation.more

import eu.kanade.presentation.more.settings.mugiPlainCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.library.MugiMetadata
import eu.kanade.tachiyomi.data.library.MugiMetadata.Kind
import eu.kanade.tachiyomi.data.track.TrackerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Smart sorter: runs the shared metadata engine over your library as a test run. It only fills the
 * cache and shows what it found; nothing is moved until you open Review and apply (Organize My
 * Library). Books it isn't sure about can be picked by hand; your picks are never overwritten.
 */
class MugiSmartSorterScreen : Screen() {

    private data class Unsure(val manga: Manga, val source: String, val question: String)

    private data class Report(
        val counts: Map<String, Int>,
        val novelSplit: String,
        val webtoonSplit: String = "",
        val unsure: List<Unsure>,
        val checked: Int,
        val total: Int,
        val picks: Int,
        val worstSource: String?,
        val notSure: Int,
        /** Every checked book with its type and why (Check my books). */
        val all: List<Unsure> = emptyList(),
    )

    @Composable
    override fun Content() = eu.kanade.presentation.more.settings.MugiGlassPage { Page() }

    @Composable
    private fun Page() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        val bg = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
        val card = if (modern) eu.kanade.presentation.components.MugiIslandLook.Plain else Color(0xFF302116)
        val track = if (eu.kanade.presentation.components.MugiGlass.settings) eu.kanade.presentation.components.MugiGlass.track else if (modern) Color(0xFF2D2D2F) else Color(0xFF3E2C1D)
        val text = if (modern) eu.kanade.presentation.components.MugiScreenColors.Ivory else Color(0xFFF5D99A)
        val muted = if (modern) eu.kanade.presentation.components.MugiScreenColors.Secondary else Color(0xFFC8BAA5)
        val accent = eu.kanade.presentation.components.MugiScreenColors.Mark
        val good = if (eu.kanade.presentation.components.MugiGlass.light) Color(0xFF14654A) else Color(0xFF5DCAA5)

        val progress by MugiMetadata.progress.collectAsState()
        var report by remember { mutableStateOf<Report?>(null) }
        var refresh by remember { mutableIntStateOf(0) }
        var picking by remember { mutableStateOf<Unsure?>(null) }
        var showAll by remember { mutableStateOf(false) }
        var resorting by remember { mutableStateOf(false) }
        var resortDone by remember { mutableStateOf<String?>(null) }
        var dups by remember { mutableStateOf<List<eu.kanade.tachiyomi.data.library.MugiAltSources.Pair2>>(emptyList()) }
        var merging by remember { mutableStateOf<eu.kanade.tachiyomi.data.library.MugiAltSources.Pair2?>(null) }
        LaunchedEffect(refresh) {
            dups = withContext(Dispatchers.IO) { runCatching { eu.kanade.tachiyomi.data.library.MugiAltSources.duplicates() }.getOrDefault(emptyList()) }
        }

        LaunchedEffect(progress.done / 10, progress.running, progress.finishedAt, refresh) {
            report = withContext(Dispatchers.IO) { buildReport() }
        }

        Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) { Text("←", color = text, fontSize = 24.sp) }
                Text("Smart sorter", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
            Text(
                "Works in the background. Never slows down reading or loading.",
                color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp),
            )
            val r = report
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = tachiyomi.presentation.core.components.rememberToTopList(careful = true), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "run") {
                    Column(Modifier.padding(top = 10.dp).fillMaxWidth().mugiPlainCard(RoundedCornerShape(12.dp), card).padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Test run", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("Moves nothing", color = muted, fontSize = 12.sp)
                        }
                        val total = if (progress.running) progress.total else (r?.total ?: 0)
                        val done = if (progress.running) progress.done else (r?.checked ?: 0)
                        val frac = if (total > 0) done.toFloat() / total else 0f
                        Box(Modifier.padding(top = 8.dp, bottom = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(track)) {
                            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(accent))
                        }
                        val sorted = r?.let { it.checked - it.notSure } ?: 0
                        val pct = if ((r?.checked ?: 0) > 0) sorted * 100 / r!!.checked else 0
                        Text(
                            when {
                                progress.running -> "$done of $total books checked" + (progress.current.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                                total == 0 -> "Loading your library…"
                                done == 0 -> "Not run yet. It checks every book and shows what it finds."
                                else -> "$done of $total books checked · $pct% sorted"
                            },
                            color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (r != null && r.checked > 0) {
                    item(key = "grid") {
                        val tiles = listOf("Manga", "Webtoon", "Comics", "Novels", "Not sure")
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            tiles.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { name ->
                                        val n = r.counts[name] ?: 0
                                        val warn = name == "Not sure"
                                        Column(
                                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (warn && !eu.kanade.presentation.components.MugiGlass.settings) Color(0xFF2A2216) else card).padding(horizontal = 10.dp, vertical = 8.dp),
                                        ) {
                                            Text(name, color = if (warn) accent else muted, fontSize = 12.sp)
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text("$n", color = if (warn) accent else text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                                Text("  ${n * 100 / r.checked}%", color = if (warn) accent else muted, fontSize = 12.sp)
                                            }
                                            if (name == "Novels" && r.novelSplit.isNotBlank()) Text(r.novelSplit, color = muted, fontSize = 11.sp, maxLines = 1)
                                            if (name == "Webtoon" && r.webtoonSplit.isNotBlank()) Text(r.webtoonSplit, color = muted, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (r.worstSource != null) {
                        item(key = "worst") { Text("Most unsure books come from ${r.worstSource}.", color = muted, fontSize = 12.sp) }
                    }
                    if (r.unsure.isNotEmpty()) {
                        item(key = "unsure-h") { Text("Not sure · tap to pick", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
                        items(r.unsure.take(200), key = { "u" + it.manga.id }) { u ->
                            Row(
                                Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(10.dp), card).clickable(onClickLabel = "Pick a type") { picking = u }.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(u.manga.title, color = text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${u.source} · ${u.question}", color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("›", color = muted, fontSize = 20.sp)
                            }
                        }
                    }
                    if (dups.isNotEmpty()) {
                        item(key = "dups-h") {
                            Column(Modifier.padding(top = 4.dp)) {
                                Text("Saved twice · ${dups.size}", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text("Merge keeps one book with both sources: the other becomes its backup, and the furthest progress is kept.", color = muted, fontSize = 12.sp)
                            }
                        }
                        items(dups, key = { "d" + it.keep.id + "-" + it.other.id }) { d ->
                            val sm = remember { Injekt.get<SourceManager>() }
                            fun ch(x: Double) = if (x < 0) "not started" else "Ch " + (if (x % 1.0 == 0.0) x.toInt().toString() else x.toString())
                            Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(10.dp), card).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(d.keep.title, color = text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text("${sm.get(d.keep.source)?.name ?: "?"} · ${ch(d.keepRead)} ✓ keep", color = good, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text("${sm.get(d.other.source)?.name ?: "?"} · ${ch(d.otherRead)}", color = muted, fontSize = 12.sp, maxLines = 1)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Pill("Merge", accent, Modifier.weight(1f)) { merging = d }
                                    Pill("Not the same", muted, Modifier.weight(1f)) {
                                        eu.kanade.tachiyomi.data.library.MugiAltSources.notTheSame(d); refresh++
                                    }
                                }
                            }
                        }
                    }
                    item(key = "auto-backups") {
                        val on by eu.kanade.tachiyomi.data.library.MugiAltSources.autoFind.collectAsState()
                        val found by eu.kanade.tachiyomi.data.library.MugiAltSources.autoFound.collectAsState()
                        Row(
                            Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(12.dp), card).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Find backup sources for me", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(
                                    "In the background, looks for your books in your other installed sources and adds a backup when it's the exact same title." +
                                        (if (found > 0) " Found $found so far." else ""),
                                    color = muted, fontSize = 12.sp,
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = on,
                                onCheckedChange = { eu.kanade.tachiyomi.data.library.MugiAltSources.setAutoFind(it) },
                                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(accent), checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(Color(0xFF2A1C02))),
                            )
                        }
                    }
                    item(key = "bulk-backups") {
                        val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
                        val progress by alts.bulkProgress.collectAsState()
                        val foundBy by alts.bulkFound.collectAsState()
                        var summaries by remember { mutableStateOf<List<eu.kanade.tachiyomi.data.library.MugiAltSources.SourceSummary>?>(null) }
                        LaunchedEffect(progress == null) {
                            summaries = withContext(Dispatchers.IO) { runCatching { alts.sourceSummaries() }.getOrDefault(emptyList()) }
                        }
                        Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(12.dp), card).padding(12.dp)) {
                            Text("Backups for a whole source", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "Looks for every book from one source in your other installed sources, one at a time with pauses, so nothing slows down. Exact titles only.",
                                color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                            )
                            val list = summaries
                            if (list == null) {
                                Text("Counting your books…", color = muted, fontSize = 13.sp)
                            } else {
                                list.forEach { s ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(s.name, color = text, fontSize = 14.sp)
                                            val running = progress?.takeIf { it.first == s.sourceId }
                                            Text(
                                                when {
                                                    running != null -> "Searching ${running.second} of ${running.third}…"
                                                    s.withoutBackup == 0 -> "${s.books} books · all have a backup"
                                                    else -> "${s.books} books · ${s.withoutBackup} without a backup" +
                                                        (foundBy[s.sourceId]?.let { " · found $it last time" } ?: "")
                                                },
                                                color = muted, fontSize = 12.sp,
                                            )
                                        }
                                        if (s.withoutBackup == 0) {
                                            Text("✓", color = accent, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 8.dp))
                                        } else if (progress == null) {
                                            Text(
                                                "Find backups", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp))
                                                    .clickable { alts.findBackupsForSource(s.sourceId) }.padding(horizontal = 8.dp, vertical = 10.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "no-backup") {
                        // owner Dec 21: see every book that still has no backup, search one or all of them
                        val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
                        val progress by alts.bulkProgress.collectAsState()
                        var list by remember { mutableStateOf<List<eu.kanade.tachiyomi.data.library.MugiAltSources.NoBackup>?>(null) }
                        var open by remember { mutableStateOf(false) }
                        var novels by remember { mutableStateOf(false) }
                        val found = remember { androidx.compose.runtime.mutableStateMapOf<Long, String?>() }
                        LaunchedEffect(progress == null) {
                            list = withContext(Dispatchers.IO) { runCatching { alts.booksWithoutBackup() }.getOrDefault(emptyList()) }
                        }
                        Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(12.dp), card).padding(12.dp)) {
                            Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Books without a backup", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    val l = list
                                    Text(
                                        when {
                                            l == null -> "Counting…"
                                            progress?.first == -1L -> "Searching ${progress!!.second} of ${progress!!.third}…"
                                            l.isEmpty() -> "Every book has a backup."
                                            else -> "${l.size} books · searched automatically on Wi-Fi"
                                        },
                                        color = muted, fontSize = 12.sp,
                                    )
                                }
                                if (!list.isNullOrEmpty()) Text(if (open) "Hide" else "Show", color = accent, fontSize = 14.sp)
                            }
                            val l = list.orEmpty()
                            if (open && l.isNotEmpty()) {
                                if (progress == null) {
                                    Pill("Search all now (one at a time)", accent, Modifier.fillMaxWidth().padding(top = 8.dp)) { alts.searchAllWithoutBackup() }
                                }
                                val mangaN = l.count { !it.novel }
                                val novelN = l.size - mangaN
                                if (mangaN > 0 && novelN > 0) {
                                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(false to "Manga $mangaN", true to "Novels $novelN").forEach { (nv, label) ->
                                            Text(
                                                label, color = if (novels == nv) accent else text, fontSize = 12.sp,
                                                modifier = Modifier.clip(CircleShape).background(if (novels == nv) accent.copy(alpha = 0.18f) else track)
                                                    .clickable { novels = nv }.padding(horizontal = 14.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                                val shown = if (mangaN > 0 && novelN > 0) l.filter { it.novel == novels } else l
                                val fmt = java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault())
                                shown.take(200).forEach { b ->
                                    var searching by remember(b.manga.id) { mutableStateOf(false) }
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(8.dp))
                                            .clickable { navigator.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(b.manga.id)) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(b.manga.title, color = text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val got = found[b.manga.id]
                                            Text(
                                                when {
                                                    b.manga.id in found && got != null -> "✓ Found: $got"
                                                    b.manga.id in found -> "${b.sourceName} · nothing found just now"
                                                    b.lastTried != null -> "${b.sourceName} · searched ${fmt.format(java.util.Date(b.lastTried))}"
                                                    else -> "${b.sourceName} · not searched yet"
                                                },
                                                color = if (found[b.manga.id] != null) good else muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (found[b.manga.id] == null) Text(
                                            if (searching) "Searching…" else "Search", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !searching && progress == null) {
                                                    searching = true
                                                    scope.launch {
                                                        val pick = withContext(Dispatchers.IO) { runCatching { alts.searchNow(b.manga) }.getOrNull() }
                                                        found[b.manga.id] = pick?.source?.name
                                                        searching = false
                                                    }
                                                }.padding(horizontal = 8.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                                Text("Tap a book to open its page.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                    item(key = "resort") {
                        Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(12.dp), card).padding(12.dp)) {
                            Text("Sort everything again", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "Puts every book in your folder for its type, also books that were in the wrong folder before. Books you picked a type for keep your pick. Undo shows in the library.",
                                color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                            )
                            Pill(if (resorting) "Sorting…" else "Sort everything again", accent, Modifier.fillMaxWidth()) {
                                if (!resorting) {
                                    resorting = true
                                    scope.launch {
                                        val moved = withContext(Dispatchers.IO) { runCatching { MugiMetadata.sortIntoFolders(everything = true) }.getOrDefault(0) }
                                        resorting = false
                                        resortDone = if (moved == 0) "Everything is already in the right folder." else "Moved $moved book" + (if (moved == 1) "" else "s") + ". Undo is in the library."
                                        refresh++
                                    }
                                }
                            }
                            resortDone?.let { Text(it, color = good, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                        }
                    }
                    item(key = "check-h") {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Check my books", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text(
                                if (showAll) "Hide" else "Show all (${r.all.size})", color = accent, fontSize = 14.sp,
                                modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable { showAll = !showAll }.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                    if (showAll) {
                        item(key = "check-tip") { Text("Each book's type and where the answer came from. Tap one to change it.", color = muted, fontSize = 12.sp) }
                        items(r.all, key = { "a" + it.manga.id }) { u ->
                            Column(
                                Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(10.dp), card).clickable(onClickLabel = "Change type") { picking = u }.padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(u.manga.title, color = text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(u.question.substringBefore(" — "), color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text(u.source + " · " + u.question.substringAfter(" — ", ""), color = muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (r.picks > 0) item(key = "picks") { Text("Your picks: ${r.picks}. They're kept and never changed by a check.", color = muted, fontSize = 12.sp) }
                }
                item(key = "where-h") { Text("Where answers come from", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
                item(key = "where") {
                    val tm = remember { Injekt.get<TrackerManager>() }
                    fun signed(id: Long) = tm.get(id)?.isLoggedIn == true
                    val plugin = remember {
                        runCatching { Injekt.get<SourceManager>().getAll().any { it.isNovelSource && it.name.lowercase().replace(" ", "").contains("novelupdates") } }.getOrDefault(false)
                    }
                    Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(10.dp), card).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val line: @Composable (String, String, Boolean) -> Unit = { name, state, ok ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, color = text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(state, color = if (ok) good else accent, fontSize = 12.sp)
                            }
                        }
                        line("Your books' own source details", "Always used", true)
                        line("AniList, MangaUpdates, MangaBaka", "No sign-in needed", true)
                        line("RanobeDB", "No sign-in needed", true)
                        line("MyAnimeList", if (signed(1L)) "Signed in" else "Sign in for more", signed(1L))
                        line("Kitsu", if (signed(TrackerManager.KITSU)) "Signed in" else "Sign in for more", signed(TrackerManager.KITSU))
                        line("Novel Updates plugin", if (plugin) "Installed" else "Not installed", plugin)
                        Text("Sign in under Settings → Tracking. Tracking and your progress are never changed by the sorter.", color = muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                        Text(
                            "Type information from AniList, MangaUpdates (mangaupdates.com), MangaBaka (mangabaka.org) and the sources they credit, and RanobeDB. Used for your own library only, at a gentle pace.",
                            color = muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (progress.running) {
                    Pill("Stop", muted, Modifier.weight(1f)) { MugiMetadata.stopTestRun() }
                } else {
                    Pill(if ((r?.checked ?: 0) > 0) "Run again" else "Start test run", if ((r?.checked ?: 0) > 0) muted else accent, Modifier.weight(1f)) {
                        MugiMetadata.startTestRun(recheckUnsure = true)
                    }
                }
                if ((r?.checked ?: 0) > 0) Pill("Review and apply", accent, Modifier.weight(1f)) { navigator.push(MugiOrganizeLibraryScreen()) }
            }
        }

        merging?.let { d ->
            AlertDialog(
                onDismissRequest = { merging = null },
                title = { Text("Merge into one book?") },
                text = {
                    Text(
                        "\"${d.keep.title}\" stays in your library with both sources. The second copy becomes its backup and leaves your library. Read chapters and folders are kept.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { eu.kanade.tachiyomi.data.library.MugiAltSources.merge(d) } }
                            merging = null; refresh++
                        }
                    }) { Text("Merge") }
                },
                dismissButton = { TextButton(onClick = { merging = null }) { Text("Cancel") } },
            )
        }

        picking?.let { u ->
            val options = if (u.manga.isNovel) {
                listOf(Kind.LIGHT_NOVEL, Kind.WEB_NOVEL, Kind.TRADITIONAL)
            } else {
                listOf(Kind.MANGA, Kind.MANHWA, Kind.MANHUA, Kind.WEBTOON, Kind.COMICS)
            }
            AlertDialog(
                onDismissRequest = { picking = null },
                title = { Text(u.manga.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        options.forEach { k ->
                            Text(
                                k.label,
                                fontSize = 16.sp,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            MugiMetadata.setManual(u.manga, k)
                                            // your pick moves it into your folder for that type
                                            runCatching { MugiMetadata.sortIntoFolders() }
                                        }
                                        picking = null; refresh++
                                    }
                                }.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
            )
        }
    }

    private suspend fun buildReport(): Report {
        val books = runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList())
            .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
            .map { it.manga }.distinctBy { it.id }
        val sm = Injekt.get<SourceManager>()
        val counts = LinkedHashMap<String, Int>()
        val unsure = ArrayList<Unsure>()
        val all = ArrayList<Unsure>()
        var checked = 0; var picks = 0; var ln = 0; var wn = 0; var tn = 0; var kr = 0; var cn = 0; var jp = 0
        books.forEach { m ->
            val info = MugiMetadata.cached(m.id) ?: return@forEach
            checked++
            if (info.manual) picks++
            val k = info.kind
            val src = runCatching { sm.get(m.source)?.name }.getOrNull() ?: "Unknown source"
            // "Type — why" (e.g. "Manhwa — AniList: Manhwa · MangaUpdates: Manhwa"); nothing found says so
            all += Unsure(m, src, (k?.label ?: "Not sure") + " — " + info.why.ifBlank { "No source recognised this title" })
            fun ask(): String = info.maybe.take(2).map { it.label.removeSuffix("s").let { l -> if (l == "Comic") "Comics" else l } }
                .let { if (it.size == 2) "${it[0]} or ${it[1]}?" else if (m.isNovel) "Light or Web novel?" else "Which type?" }
            when {
                k == null -> {
                    counts.merge("Not sure", 1, Int::plus)
                    unsure.add(Unsure(m, src, ask()))
                }
                k.isNovel -> {
                    counts.merge("Novels", 1, Int::plus)
                    when (k) {
                        Kind.LIGHT_NOVEL -> ln++
                        Kind.WEB_NOVEL -> wn++
                        Kind.TRADITIONAL -> tn++
                        else -> unsure.add(Unsure(m, src, "Novel · Light or Web novel?"))
                    }
                }
                k.webtoonGroup -> {
                    counts.merge("Webtoon", 1, Int::plus)
                    when (k) { Kind.MANHWA -> kr++; Kind.MANHUA -> cn++; else -> jp++ }
                }
                else -> counts.merge(k.label, 1, Int::plus)
            }
            Unit
        }
        // novels without a subtype still count as sorted (they go to Novels); they're listed so you can refine them
        val split = listOfNotNull(ln.takeIf { it > 0 }?.let { "Light $it" }, wn.takeIf { it > 0 }?.let { "Web $it" }, tn.takeIf { it > 0 }?.let { "Other $it" }).joinToString(" · ")
        val notSureCount = counts["Not sure"] ?: 0
        val worst = unsure.filter { MugiMetadata.cached(it.manga.id)?.kind == null }.groupingBy { it.source }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value >= 3 && notSureCount > 0 }?.let { "${it.key} (${it.value})" }
        return Report(
            counts = counts, novelSplit = split,
            unsure = unsure.sortedWith(compareBy({ MugiMetadata.cached(it.manga.id)?.kind != null }, { it.manga.title.lowercase() })),
            checked = checked, total = books.size, picks = picks, worstSource = worst, notSure = notSureCount,
            webtoonSplit = listOfNotNull(kr.takeIf { it > 0 }?.let { "Korean $it" }, cn.takeIf { it > 0 }?.let { "Chinese $it" }, jp.takeIf { it > 0 }?.let { "Japanese $it" }).joinToString(" · "),
            all = all.sortedWith(compareBy({ it.question.substringBefore(" — ") }, { it.manga.title.lowercase() })),
        )
    }

    @Composable
    private fun Pill(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
        Box(
            modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(color.copy(alpha = 0.18f)).clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1) }
    }
}
