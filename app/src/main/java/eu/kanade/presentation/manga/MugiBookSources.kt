package eu.kanade.presentation.manga

import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiPick
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import eu.kanade.tachiyomi.data.library.MugiAltSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: the book's sources. Its main source, plus backups (the same book in your other
 * installed sources). A backup is only used when the main source fails or is missing chapters,
 * so nothing loads slower. "+ Add backup" looks for the title in your installed sources.
 */
@Composable
internal fun MugiBookSources(manga: Manga, mainSourceName: String, head: MugiChapterHead? = null) {
    if (!manga.favorite) {
        // not saved yet: only says where it comes from (backups belong to books in your library)
        if (head != null) {
            MugiGlassHead(head, listOf(sourceChip(manga.source, mainSourceName)), manga.source, null, null, null, null)
        } else if (MugiBook.modern) {
            MugiSourceChips(listOf(sourceChip(manga.source, mainSourceName)), manga.source, null, onPick = {}, onHold = {}, onPlus = null)
        }
        return
    }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val backups = remember(manga.id, version) { MugiAltSources.backups(manga.id) }
    var adding by remember { mutableStateOf(false) }
    var promote by remember { mutableStateOf<MugiAltSources.Alt?>(null) }
    var busy by remember { mutableStateOf(false) }
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val card = if (modern) MugiBook.Card else Color(0xFF2A1A0E)
    val chip = if (modern) Color(0xFF2A2A2C) else Color(0xFF3A2616)
    val text = if (modern) MugiBook.Text else Color(0xFFF5D99A)
    val muted = if (modern) MugiBook.Muted else Color(0xFFC8BAA5)
    val accent = if (modern) MugiBook.Amber else eu.kanade.presentation.components.MugiAccent.now
    val sm = remember { Injekt.get<SourceManager>() }

    // "Add a backup?" offer: this book's only source just failed
    val failed by MugiAltSources.failedNoBackup.collectAsState()
    if (manga.id in failed && backups.isEmpty()) {
        var offer by remember(manga.id) { mutableStateOf<MugiAltSources.Candidate?>(null) }
        var looked by remember(manga.id) { mutableStateOf(false) }
        LaunchedEffect(manga.id) {
            offer = withContext(Dispatchers.IO) {
                runCatching { MugiAltSources.findInOtherSources(manga, limit = 8, exactOnly = true).firstOrNull() }.getOrNull()
            }
            looked = true
        }
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card).padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text("⚠", color = accent, fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
            Column(Modifier.weight(1f)) {
                Text("$mainSourceName isn't answering", color = text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                val o = offer
                Text(
                    when {
                        !looked -> "Looking for this book in your other sources…"
                        o != null -> "Found this book on ${o.source.name}, one of your sources."
                        else -> "Couldn't find it in your other sources. You can try + Add backup later."
                    },
                    color = muted, fontSize = 12.sp,
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (o != null) {
                        Text(
                            "Add as backup", color = Color(0xFF1A1208), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(eu.kanade.presentation.components.mugiMain(accent))
                                .clickable {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { MugiAltSources.add(manga.id, o.source.id, o.manga.url, o.manga.title) }
                                        MugiAltSources.clearFailed(manga.id); version++
                                    }
                                }.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                    Text(
                        "Not now", color = text, fontSize = 13.sp,
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(chip)
                            .clickable { MugiAltSources.clearFailed(manga.id) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    var managing by remember { mutableStateOf(false) }
    if (MugiBook.on) {
        // MugiVerse: compact "Reading source" selector; managing backups lives in its own sheet
        if (MugiBook.modern) {
            MugiSourceRow(
                manga = manga,
                mainSourceName = mainSourceName,
                backups = backups.map { b -> b.sourceId to (sm.get(b.sourceId)?.name ?: "Backup") },
                version = version,
                onManage = { managing = true },
                onAdd = { adding = true },
                onAdded = { version++ },
                head = head,
            )
        } else MugiReadingSourceCard(
            manga = manga,
            mainSourceName = mainSourceName,
            backups = backups.map { b -> b.sourceId to (sm.get(b.sourceId)?.name ?: "Backup") },
            version = version,
            onManage = { managing = true },
            onAdd = { adding = true },
            onAdded = { version++ },
        )
        if (managing) {
            MugiManageSourcesSheet(
                manga = manga,
                mainSourceName = mainSourceName,
                backups = backups.map { b -> b to (sm.get(b.sourceId)?.name ?: "Source not installed") },
                onMakeMain = { promote = it },
                onRemove = { b -> MugiAltSources.remove(manga.id, b.sourceId); version++ },
                onAdd = { managing = false; adding = true },
                onDismiss = { managing = false },
            )
        }
    } else {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sources", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(
                    "+ Add backup", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).clickable { adding = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
            // "Read from": Auto (main, backup only when it fails), the main source only, or one backup
            if (backups.isNotEmpty()) {
                var picked by remember(manga.id, version) { mutableStateOf(MugiAltSources.readFrom(manga.id)) }
                Text("Read from", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                val choices = listOf<Pair<Long?, String>>(null to "Auto", manga.source to mainSourceName) +
                    backups.map { b -> b.sourceId to (sm.get(b.sourceId)?.name ?: "Backup") }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    choices.forEach { (id, name) ->
                        val on = picked == id
                        Text(
                            name, color = if (on) eu.kanade.presentation.components.mugiPickText(accent, Color(0xFF1A1208)) else text, fontSize = 13.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
                            modifier = Modifier.heightIn(min = 40.dp).mugiPick(on, RoundedCornerShape(10.dp), accent, chip)
                                .clickable { MugiAltSources.setReadFrom(manga.id, id); picked = id }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
                Text(
                    when (picked) {
                        null -> "Auto opens the first working source. Progress and downloads stay saved."
                        manga.source -> "Only $mainSourceName, no backup (good for testing it)."
                        else -> "Chapters open from ${choices.firstOrNull { it.first == picked }?.second}. Your progress stays the same. Downloaded chapters still open offline."
                    },
                    color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                )
            }
            SourceLine(mainSourceName, "Main", true, text, chip, accent, muted, MugiAltSources.status(manga.source), null, null)
            // re-check this book's backups in the background (at most once a day)
            androidx.compose.runtime.LaunchedEffect(manga.id, backups.size) {
                if (backups.isNotEmpty() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(manga.id)) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { MugiAltSources.recheckBackups(manga) } }
                    version++
                }
            }
            backups.forEach { b ->
                val name = remember(b.sourceId) { sm.get(b.sourceId)?.name ?: "Source not installed" }
                SourceLine(
                    name, "Backup", false, text, chip, accent, muted,
                    // a backup whose chapters don't open is kept but flagged; Auto skips it (owner decides)
                    if (MugiAltSources.isBroken(manga.id, b.sourceId)) "Not working for this book" else MugiAltSources.status(b.sourceId),
                    onMakeMain = { promote = b },
                    onRemove = { MugiAltSources.remove(manga.id, b.sourceId); version++ },
                )
            }
            if (backups.isEmpty()) {
                Text(
                    "Add a backup so this book keeps working when $mainSourceName is down.",
                    color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

    }

    promote?.let { b ->
        // MugiVerse: the migration preview (chapter matching, what moves, Secret Library) confirms the switch
        var prepared by remember(b) { mutableStateOf<tachiyomi.domain.manga.model.Manga?>(null) }
        var prepError by remember(b) { mutableStateOf<String?>(null) }
        LaunchedEffect(b) {
            val t = withContext(Dispatchers.IO) { runCatching { MugiAltSources.prepareMain(manga, b) } }
            prepared = t.getOrNull()
            if (prepared == null) prepError = t.exceptionOrNull()?.message ?: "${sm.get(b.sourceId)?.name ?: "That source"} isn't available."
        }
        val target = prepared
        when {
            prepError != null -> AlertDialog(
                onDismissRequest = { promote = null },
                title = { Text("Couldn't switch") },
                text = { Text(prepError ?: "") },
                confirmButton = { TextButton(onClick = { promote = null }) { Text("OK") } },
            )
            target != null -> mihon.feature.migration.dialog.MigrationPreviewDialog(
                current = manga,
                target = target,
                replace = true,
                onDismiss = { promote = null },
                onMigrated = {
                    MugiAltSources.afterMadeMain(manga, target)
                    promote = null
                    // open the book again, now on its new main source
                    navigator?.replace(eu.kanade.tachiyomi.ui.manga.MangaScreen(target.id))
                },
            )
        }
    }

    if (adding) {
        var latest by remember { mutableStateOf<Map<Long, MugiAltSources.Latest?>>(emptyMap()) }
        var showBehind by remember { mutableStateOf(false) }
        var mainLatest by remember { mutableStateOf<Double?>(null) }
        LaunchedEffect(manga.id) { mainLatest = withContext(Dispatchers.IO) { MugiAltSources.mainLatest(manga) } }
        // results show up as each source answers (owner Dec 19: waiting for every source felt slow)
        var found by remember { mutableStateOf<List<MugiAltSources.Candidate>>(emptyList()) }
        var done by remember { mutableStateOf(false) }
        LaunchedEffect(manga.id) {
            val all = withContext(Dispatchers.IO) {
                runCatching {
                    MugiAltSources.findInOtherSources(manga) { c ->
                        scope.launch(Dispatchers.Main) { if (found.none { it.source.id == c.source.id }) found = found + c }
                    }
                }.getOrDefault(emptyList())
            }
            found = all.ifEmpty { found }
            done = true
        }
        val results: List<MugiAltSources.Candidate>? = if (!done && found.isEmpty()) null else found
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a backup source") },
            text = {
                val r = results
                when {
                    r == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("  Looking in your sources…", fontSize = 14.sp)
                    }
                    r.isEmpty() -> Text("Couldn't find this book in your other installed sources.", fontSize = 14.sp)
                    else -> LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!done) item(key = "still") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("  Still looking in more sources…", fontSize = 13.sp)
                            }
                        }
                        // owner Dec 20: latest chapter per result; ones behind your main fold away
                        val ahead = r.filter { c -> latest[c.source.id]?.let { l -> mainLatest == null || l.chapter >= mainLatest!! } ?: true }
                        val behind = r - ahead.toSet()
                        val shownList = if (showBehind) ahead + behind else ahead
                        items(shownList, key = { it.source.id }) { c ->
                            LaunchedEffect(c.source.id) {
                                if (c.source.id !in latest) {
                                    val l = withContext(Dispatchers.IO) { MugiAltSources.latest(manga, c.source.id, c.manga.url, c.manga.title) }
                                    latest = latest + (c.source.id to l)
                                }
                            }
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF))
                                    .clickable {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { MugiAltSources.add(manga.id, c.source.id, c.manga.url, c.manga.title) }
                                            version++; adding = false
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(c.source.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(c.manga.title, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val l = latest[c.source.id]
                                Text(
                                    when {
                                        c.source.id !in latest -> "Checking chapters…"
                                        l == null -> "Couldn't check chapters"
                                        else -> latestLine(l, mainLatest)
                                    },
                                    fontSize = 12.sp, color = when {
                                        l == null -> Color(0xFF9AA0AE)
                                        mainLatest != null && l.chapter < mainLatest!! -> Color(0xFFFFB547)
                                        else -> Color(0xFF8FE3B0)
                                    },
                                )
                            }
                        }
                        if (behind.isNotEmpty() && !showBehind) item(key = "behind") {
                            TextButton(onClick = { showBehind = true }) { Text("Show ${behind.size} with fewer chapters") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun SourceLine(
    name: String,
    tag: String,
    main: Boolean,
    text: Color,
    chip: Color,
    accent: Color,
    muted: Color,
    status: String?,
    onMakeMain: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(
            tag, color = if (main) accent else muted, fontSize = 11.sp,
            modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(chip).padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Row(Modifier.weight(1f)) {}
        // working / not loading (known once the app has tried it this session)
        status?.let {
            Text("● $it", color = if (it == "Working") Color(0xFF5DCAA5) else Color(0xFFE24B4A), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(end = 4.dp))
        }
        if (onMakeMain != null) {
            Text(
                "Make main", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onMakeMain).padding(horizontal = 8.dp, vertical = 11.dp),
            )
        }
        if (onRemove != null) {
            Text(
                "Remove", color = muted, fontSize = 12.sp,
                modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onRemove).padding(horizontal = 8.dp, vertical = 11.dp),
            )
        }
    }
}

/**
 * MugiVerse "Other versions": the same story as a manga, webtoon or novel (from AniList, asked once
 * in the background and saved). One already in your library opens it; otherwise it searches your
 * installed sources. Hidden when there's nothing to show.
 */
@Composable
internal fun MugiOtherVersions(manga: Manga) {
    var versions by remember(manga.id) { mutableStateOf<List<Pair<eu.kanade.tachiyomi.data.library.MugiMetadata.Version, Long?>>>(emptyList()) }
    LaunchedEffect(manga.id) {
        versions = withContext(Dispatchers.IO) {
            runCatching {
                val list = eu.kanade.tachiyomi.data.library.MugiMetadata.otherVersions(manga)
                if (list.isEmpty()) return@runCatching emptyList()
                val M = eu.kanade.tachiyomi.data.library.MugiMetadata
                val library = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }
                    .distinctBy { it.id }.filter { it.id != manga.id }
                val byKey = library.associateBy { M.titleKey(it.title) }
                list.map { v -> v to v.names.firstNotNullOfOrNull { n -> byKey[M.titleKey(n)]?.id } }
            }.getOrDefault(emptyList())
        }
    }
    if (versions.isEmpty()) return
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val card = if (modern) MugiBook.Card else Color(0xFF2A1A0E)
    val text = if (modern) MugiBook.Text else Color(0xFFF5D99A)
    val muted = if (modern) MugiBook.Muted else Color(0xFFC8BAA5)
    val accent = if (modern) MugiBook.Amber else eu.kanade.presentation.components.MugiAccent.now
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(card).padding(12.dp)) {
        Text("Other versions", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        versions.forEach { (v, inLibrary) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                    .clickable {
                        if (inLibrary != null) {
                            navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(inLibrary))
                        } else {
                            navigator?.push(eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen(v.title))
                        }
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${v.title} · ${v.label}", color = text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (inLibrary != null) "In your library" else "Search sources", color = if (inLibrary != null) muted else accent, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

// ---- MugiVerse Modern: compact reading source selector + Manage sources sheet ---------------------

/** Plain-words health for a source: from this session's backup checks, else the source health check. */
@Composable
private fun sourceHealth(sourceId: Long): Pair<String, Color>? {
    val status by eu.kanade.presentation.browse.FenrirReadHealth.status.collectAsState()
    val off by eu.kanade.presentation.browse.FenrirReadHealth.turnedOff.collectAsState()
    return when {
        MugiAltSources.status(sourceId) == "Not loading" || off.any { it.id == sourceId } -> "Not loading" to MugiBook.Down
        MugiAltSources.status(sourceId) == "Working" -> "Online" to MugiBook.Online
        else -> eu.kanade.presentation.library.components.MugiSourceHealth.info(sourceId).takeIf { it.health != eu.kanade.presentation.library.components.MugiSourceHealth.Health.NEVER_CHECKED }?.let {
            (it.health.label + if (it.stale) " · stale" else "") to when (it.health) {
                eu.kanade.presentation.library.components.MugiSourceHealth.Health.ONLINE -> MugiBook.Online
                eu.kanade.presentation.library.components.MugiSourceHealth.Health.SLOW -> MugiBook.Warn
                eu.kanade.presentation.library.components.MugiSourceHealth.Health.UNAVAILABLE -> MugiBook.Down
                eu.kanade.presentation.library.components.MugiSourceHealth.Health.AUTH_REQUIRED, eu.kanade.presentation.library.components.MugiSourceHealth.Health.VERIFICATION_REQUIRED, eu.kanade.presentation.library.components.MugiSourceHealth.Health.ACCESS_BLOCKED -> MugiBook.Warn // login / refused, not broken
                else -> Color(eu.kanade.presentation.library.components.MugiSourceHealth.color(it.health))
            }
        }
    }
}

@Composable
private fun sourceChip(id: Long, name: String): MugiSourceChip {
    val health = sourceHealth(id)
    val source = remember(id, name) {
        val s = Injekt.get<SourceManager>().get(id)
        tachiyomi.domain.source.model.Source(id = id, lang = s?.lang ?: "", name = name, supportsLatest = false, isStub = s == null)
    }
    return MugiSourceChip(id, name, source, health?.second, health?.first)
}

/** Auto, the main source and every backup that works for this book. A flagged backup stays in Manage sources. */
@Composable
private fun sourceChips(manga: Manga, mainSourceName: String, backups: List<Pair<Long, String>>): List<MugiSourceChip> {
    val main = sourceChip(manga.source, mainSourceName)
    if (backups.isEmpty()) return listOf(main)
    val usable = backups.filterNot { MugiAltSources.isBroken(manga.id, it.first) }
    return listOf(MugiSourceChip(null, "Auto", null, null, "opens the first working source"), main) + usable.map { (id, name) -> sourceChip(id, name) }
}

private fun readFrom(context: android.content.Context, manga: Manga, id: Long?, name: String) {
    MugiAltSources.setReadFrom(manga.id, id)
    android.widget.Toast.makeText(
        context, if (id == null) "Auto picks a working source. Your place is kept." else "Reading from $name. Your place is kept.",
        android.widget.Toast.LENGTH_SHORT,
    ).show()
}

/** The same row while the chapters scroll under it: only for switching. Nothing to switch, nothing shown. */
@Composable
internal fun MugiPinnedSources(manga: Manga, mainSourceName: String) {
    if (!manga.favorite) return
    val sm = remember { Injekt.get<SourceManager>() }
    val backups = remember(manga.id) { MugiAltSources.backups(manga.id).map { b -> b.sourceId to (sm.get(b.sourceId)?.name ?: "Backup") } }
    if (backups.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    var picked by remember(manga.id) { mutableStateOf(MugiAltSources.readFrom(manga.id)) }
    val chips = sourceChips(manga, mainSourceName, backups)
    MugiSourceChips(
        chips, picked, MugiAltSources.servedFrom(manga.id) ?: manga.source,
        onPick = { id -> if (id != picked) { picked = id; readFrom(context, manga, id, chips.first { it.id == id }.name) } },
        onHold = {}, onPlus = null,
    )
}

/** Modern: where the chapters come from, right above them (owner-approved Dec 27). One tap switches. */
@Composable
private fun MugiSourceRow(
    manga: Manga,
    mainSourceName: String,
    backups: List<Pair<Long, String>>,
    version: Int,
    onManage: () -> Unit,
    onAdd: () -> Unit,
    onAdded: () -> Unit,
    head: MugiChapterHead? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember(manga.id, version) { mutableStateOf(MugiAltSources.readFrom(manga.id)) }
    val served = if (backups.isEmpty()) null else MugiAltSources.servedFrom(manga.id)
    val chips = sourceChips(manga, mainSourceName, backups)
    val day = remember { java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()) }
    Column(Modifier.fillMaxWidth()) {
        if (head != null) MugiGlassHead(
            head, chips, if (backups.isEmpty()) manga.source else picked, served ?: manga.source,
            onPick = { id ->
                if (backups.isNotEmpty() && id != picked) {
                    picked = id
                    readFrom(context, manga, id, chips.first { it.id == id }.name)
                }
            },
            onAdd = onAdd, onManage = onManage.takeIf { backups.isNotEmpty() },
        ) else MugiSourceChips(
            chips, if (backups.isEmpty()) manga.source else picked, served ?: manga.source,
            onPick = { id ->
                if (backups.isNotEmpty() && id != picked) {
                    picked = id
                    readFrom(context, manga, id, chips.first { it.id == id }.name)
                }
            },
            onHold = if (backups.isEmpty()) onAdd else onManage,
            onPlus = if (backups.isEmpty()) onAdd else onManage,
        )
        // one line under it, only when there's something to say
        val suggestion = remember(manga.id, version) {
            if (backups.isEmpty()) eu.kanade.tachiyomi.data.library.MugiBackupLookahead.suggestion(context, manga.id) else null
        }
        val autoFound = remember(manga.id, version, backups) {
            backups.firstNotNullOfOrNull { (id, name) -> MugiAltSources.autoAddedAt(manga.id, id)?.let { name to it } }
        }
        var searching by remember(manga.id) { mutableStateOf(false) }
        var result by remember(manga.id) { mutableStateOf<String?>(null) }
        val tried = remember(manga.id, version, searching) { MugiAltSources.lastTried(manga.id) }
        val next = remember(manga.id, version, searching) { MugiAltSources.nextTry(manga.id) }
        val flagged = backups.filter { MugiAltSources.isBroken(manga.id, it.first) }
        val servedName = backups.firstOrNull { it.first == served }?.second
        val line = when {
            suggestion != null -> "Suggested backup: ${suggestion.sourceName}" + (suggestion.latest?.let { " · up to Ch. ${if (it % 1.0 == 0.0) it.toLong() else it}" } ?: "")
            backups.isEmpty() && searching -> "Searching your sources…"
            backups.isEmpty() && result != null -> result
            backups.isEmpty() && tried != null -> if (head != null) null else "No backup found yet · searched ${day.format(java.util.Date(tried))}" + (next?.let { " · next try ${day.format(java.util.Date(it))}" } ?: "")
            backups.isEmpty() -> if (head != null) null else "No backup yet. The app looks for one by itself on Wi-Fi."
            picked == null && servedName != null && sourceHealth(manga.source)?.first == "Not loading" -> "$mainSourceName is down, so Auto is using $servedName."
            picked == null && servedName != null -> "Last read from $servedName (backup)."
            autoFound != null -> "Backup found for you: ${autoFound.first} · ${day.format(java.util.Date(autoFound.second))}"
            flagged.size == 1 -> "${flagged[0].second} isn't working for this book. It's under +."
            flagged.isNotEmpty() -> "${flagged.size} backups aren't working for this book. They're under +."
            else -> null
        }
        val action: Pair<String, () -> Unit>? = when {
            suggestion != null -> "Add" to {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        MugiAltSources.add(manga.id, suggestion.sourceId, suggestion.url, suggestion.title)
                        eu.kanade.tachiyomi.data.library.MugiBackupLookahead.clear(context, manga.id)
                    }
                    onAdded()
                }
                Unit
            }
            backups.isEmpty() && !searching && head == null -> "Search now" to {
                searching = true
                result = null
                scope.launch {
                    val found = withContext(Dispatchers.IO) { MugiAltSources.searchNow(manga) }
                    searching = false
                    result = if (found != null) null else "Not found in your sources yet. It tries again in 3 days, or right after you add a source."
                    if (found != null) onAdded()
                }
                Unit
            }
            else -> null
        }
        if (line != null) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(line, color = MugiBook.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                action?.let { (label, go) ->
                    Text(
                        label, color = MugiBook.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = go).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MugiReadingSourceCard(
    manga: Manga,
    mainSourceName: String,
    backups: List<Pair<Long, String>>,
    version: Int,
    onManage: () -> Unit,
    onAdd: () -> Unit,
    onAdded: () -> Unit = {},
) {
    var picked by remember(manga.id, version) { mutableStateOf(MugiAltSources.readFrom(manga.id)) }
    val served = if (backups.isEmpty()) null else MugiAltSources.servedFrom(manga.id)
    val active = picked ?: served ?: manga.source
    val sm = remember { Injekt.get<SourceManager>() }
    val label = MugiAltSources.sourceLabel(picked, manga.source, served) { id ->
        if (id == manga.source) mainSourceName else backups.firstOrNull { it.first == id }?.second ?: sm.get(id)?.name
    }
    val health = sourceHealth(active)
    val shape = RoundedCornerShape(16.dp)
    val voyage = MugiBook.voyage
    androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
    Column(
        Modifier
            .fillMaxWidth()
            // owner (39235, option A): Modern — the card is the reading island's glass (soft glow, navy body, light
            // outline), red for a Secret Library book; Voyage keeps its walnut card
            .then(
                if (voyage) {
                    Modifier.clip(shape).background(MugiBook.Walnut).mugiWalnut()
                } else {
                    Modifier.then(eu.kanade.presentation.components.mugiIslandCard(shape, MugiBook.secret.value)).clip(shape)
                },
            )
            .padding(horizontal = if (voyage) 18.dp else 14.dp, vertical = if (voyage) 14.dp else 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Reading source", color = MugiBook.Text, fontWeight = FontWeight.SemiBold,
                fontSize = if (voyage) 21.sp else 17.sp, fontFamily = MugiBook.Heading, modifier = Modifier.weight(1f),
            )
            val (label, color) = health ?: ("Not checked yet" to MugiBook.Muted)
            Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
            Text("  $label", color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        if (backups.isNotEmpty()) {
            // owner Dec 20: backups that don't work for this book (missing chapters, nothing opens) are left out of
            // the picks; they stay in Manage sources, flagged, to remove or keep
            val usable = backups.filterNot { MugiAltSources.isBroken(manga.id, it.first) }
            val flagged = backups.size - usable.size
            val choices = listOf<Pair<Long?, String>>(null to "Auto", manga.source to mainSourceName) + usable
            val selectedIndex = choices.indexOfFirst { it.first == picked }.coerceAtLeast(0)
            val pick: (Int) -> Unit = { i ->
                val id = choices[i].first
                MugiAltSources.setReadFrom(manga.id, id)
                picked = id
            }
            if (choices.size <= 3) {
                MugiSegments(
                    labels = choices.map { it.second },
                    selected = selectedIndex,
                    onSelect = pick,
                    modifier = Modifier.padding(top = 10.dp),
                )
            } else {
                // more than two sources: one tidy "Read from ▾" button with the full list, instead of a cut-off row
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.padding(top = 10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (MugiBook.voyage) MugiBook.Brass.copy(alpha = 0.7f) else MugiBook.Border, RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = "Choose the reading source") { menu = true }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Read from", color = MugiBook.Muted, fontSize = 14.sp)
                        Text(
                            "  " + choices[selectedIndex].second, color = MugiBook.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text("${choices.size - 1} sources", color = MugiBook.Muted, fontSize = 12.sp)
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.ArrowDropDown,
                            contentDescription = null, tint = MugiBook.Muted, modifier = Modifier.size(22.dp),
                        )
                    }
                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        choices.forEachIndexed { i, (id, name) ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(name, fontWeight = if (i == selectedIndex) FontWeight.SemiBold else FontWeight.Normal)
                                        Text(
                                            when (id) {
                                                null -> "Fastest working source"
                                                manga.source -> "Main source"
                                                else -> "Backup"
                                            },
                                            fontSize = 12.sp, color = MugiBook.Muted,
                                        )
                                    }
                                },
                                trailingIcon = if (i == selectedIndex) {
                                    { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Check, contentDescription = "Selected") }
                                } else null,
                                onClick = { menu = false; pick(i) },
                            )
                        }
                    }
                }
            }
            if (flagged > 0) {
                Text(
                    if (flagged == 1) "1 backup isn't working for this book · see Manage sources"
                    else "$flagged backups aren't working for this book · see Manage sources",
                    color = MugiBook.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // r736 handoff p.4: "Preferred · <source>" beside Manage sources while Auto; a hand-picked source is named
            Text(
                label.primary, color = MugiBook.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Row(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = if (backups.isEmpty()) onAdd else onManage).padding(start = 8.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (backups.isEmpty()) "Add backup" else "Manage sources", color = MugiBook.Text, fontSize = 14.sp)
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null, tint = MugiBook.Muted, modifier = Modifier.size(20.dp),
                )
            }
        }
        // when Auto actually used a backup last time, say so — distinct from the preferred source
        label.active?.let { a ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(eu.kanade.presentation.components.MugiAccent.now))
                Text("  $a", color = eu.kanade.presentation.components.MugiAccent.now, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2)
            }
        }
        // owner Dec 20: a backup found ahead of time (Wi-Fi look-ahead) — one tap, no search
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val suggestion = remember(manga.id, version) {
            if (backups.isEmpty()) eu.kanade.tachiyomi.data.library.MugiBackupLookahead.suggestion(ctx, manga.id) else null
        }
        val sugScope = androidx.compose.runtime.rememberCoroutineScope()
        if (suggestion != null) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = "Add this backup") {
                        sugScope.launch {
                            withContext(Dispatchers.IO) {
                                MugiAltSources.add(manga.id, suggestion.sourceId, suggestion.url, suggestion.title)
                                eu.kanade.tachiyomi.data.library.MugiBackupLookahead.clear(ctx, manga.id)
                            }
                            onAdded()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Suggested backup: ${suggestion.sourceName}" + (suggestion.latest?.let { " · up to Ch. ${if (it % 1.0 == 0.0) it.toLong() else it}" } ?: ""),
                    color = MugiBook.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Text("Add", color = MugiBook.Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MugiBook.Border))
        // Owner-approved mockup, Dec 21: whether the app already looked for a backup, when it tries again, and
        // "Search now"; once it finds one, "Backup found for you".
        val day = remember { java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()) }
        val autoFound = remember(manga.id, version, backups) {
            backups.firstNotNullOfOrNull { (id, name) -> MugiAltSources.autoAddedAt(manga.id, id)?.let { name to it } }
        }
        if (backups.isEmpty() && suggestion == null) {
            var searching by remember(manga.id) { mutableStateOf(false) }
            var result by remember(manga.id) { mutableStateOf<String?>(null) }
            val tried = remember(manga.id, version, searching) { MugiAltSources.lastTried(manga.id) }
            val next = remember(manga.id, version, searching) { MugiAltSources.nextTry(manga.id) }
            Text(
                when {
                    searching -> "Searching your sources…"
                    result != null -> result!!
                    tried == null -> "No backup yet. The app looks for one by itself on Wi-Fi."
                    else -> "No backup found yet · searched ${day.format(java.util.Date(tried))}" +
                        (next?.let { " · next try ${day.format(java.util.Date(it))}" } ?: "")
                },
                color = if (voyage) MugiBook.Text.copy(alpha = 0.85f) else MugiBook.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
            )
            if (!searching) {
                Row(
                    Modifier.padding(top = 8.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
                        .background(eu.kanade.presentation.components.mugiMain(MugiBook.Amber))
                        .clickable(onClickLabel = "Search your sources for a backup now") {
                            searching = true
                            result = null
                            sugScope.launch {
                                val found = withContext(Dispatchers.IO) { MugiAltSources.searchNow(manga) }
                                searching = false
                                result = if (found != null) null else "Not found in your sources yet. It tries again in 3 days, or right after you add a source."
                                if (found != null) onAdded()
                            }
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Search now", color = Color(0xFF2A1A05), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else if (autoFound != null) {
            Text(
                "Backup found for you: ${autoFound.first} · ${day.format(java.util.Date(autoFound.second))}",
                color = MugiBook.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                if (picked == null) "Auto reads $mainSourceName; ${autoFound.first} only if it fails." else "Progress and downloads stay saved.",
                color = if (voyage) MugiBook.Text.copy(alpha = 0.85f) else MugiBook.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            Text(
                when {
                    backups.isEmpty() -> "Add a backup so this book keeps working when $mainSourceName is down."
                    picked == null -> "Auto opens the first working source. Progress and downloads stay saved."
                    else -> "Progress and downloads stay saved."
                },
                color = if (voyage) MugiBook.Text.copy(alpha = 0.85f) else MugiBook.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    // Voyage: the rope edge round the card (the app's own rope frame)
    if (voyage) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_rope_frame),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
    }
    }
}

/**
 * Segmented choices that share the width when they fit and scroll sideways when they don't, so a
 * source name is never cut short.
 */
@Composable
private fun MugiSegments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val avail = constraints.maxWidth
        Box(
            Modifier.fillMaxWidth().clip(shape)
                .background(if (MugiBook.voyage) Color(0x80000000) else Color.Transparent)
                .border(1.dp, if (MugiBook.voyage) MugiBook.Brass.copy(alpha = 0.7f) else MugiBook.Border, shape)
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
        ) {
            androidx.compose.ui.layout.Layout(
                content = {
                    labels.forEachIndexed { i, label ->
                        val on = i == selected
                        Box(
                            Modifier
                                .heightIn(min = 44.dp)
                                // owner (39067): the picked source wears the island glass in Modern (red for a Secret
                                // Library book); Voyage keeps its amber pill
                                .then(
                                    if (on && MugiBook.modern) eu.kanade.presentation.components.mugiLitPick(shape, MugiBook.secret.value)
                                    else Modifier.mugiPick(on, shape, MugiBook.Amber, Color.Transparent),
                                )
                                .clip(shape)
                                .clickable(onClickLabel = "Read from $label") { onSelect(i) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label, maxLines = 1, softWrap = false,
                                color = if (on && MugiBook.modern) Color.White else if (on) eu.kanade.presentation.components.mugiPickText(MugiBook.Amber, MugiBook.OnAmber) else MugiBook.Text,
                                fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                },
            ) { measurables, c ->
                val natural = measurables.map { it.maxIntrinsicWidth(c.maxHeight) }
                val total = natural.sum()
                val extra = if (total < avail && natural.isNotEmpty()) (avail - total) / natural.size else 0
                val placeables = measurables.mapIndexed { i, m ->
                    val w = natural[i] + extra
                    m.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w).copy(minHeight = 0, maxHeight = c.maxHeight))
                }
                val h = placeables.maxOfOrNull { it.height } ?: 0
                val width = maxOf(placeables.sumOf { it.width }, minOf(avail, c.maxWidth))
                layout(width, h) {
                    var x = 0
                    placeables.forEach { p -> p.place(x, (h - p.height) / 2); x += p.width }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MugiManageSourcesSheet(
    manga: Manga,
    mainSourceName: String,
    backups: List<Pair<MugiAltSources.Alt, String>>,
    onMakeMain: (MugiAltSources.Alt) -> Unit,
    onRemove: (MugiAltSources.Alt) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MugiBook.Sheet,
        contentColor = MugiBook.Text,
        modifier = if (MugiBook.voyage) Modifier.border(1.5.dp, MugiBook.Brass, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) else Modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Text("Manage sources", color = MugiBook.Text, fontSize = if (MugiBook.voyage) 24.sp else 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading)
            Text(
                "Backups are the same book in your other installed sources.",
                color = MugiBook.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
            )
            ManageRow(mainSourceName, "Preferred", sourceHealth(manga.source), null, null)
            var mainLatest by remember { mutableStateOf<Double?>(null) }
            LaunchedEffect(manga.id) { mainLatest = withContext(Dispatchers.IO) { MugiAltSources.mainLatest(manga) } }
            backups.forEach { (b, name) ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(MugiBook.Border))
                // owner Dec 20: how far behind a backup is, and a nudge when it has stayed behind for a week
                var l by remember(b.sourceId) { mutableStateOf<MugiAltSources.Latest?>(null) }
                LaunchedEffect(b.sourceId) { l = withContext(Dispatchers.IO) { MugiAltSources.latest(manga, b.sourceId, b.url, b.title) } }
                val behindBy = l?.chapter?.let { c -> mainLatest?.let { m -> m - c } }?.takeIf { it > 0 }
                val weekBehind = remember(b.sourceId, behindBy) { MugiAltSources.behindSince(manga.id, b.sourceId, behindBy != null) }
                ManageRow(
                    name,
                    if (behindBy != null) "Backup · ${if (behindBy % 1.0 == 0.0) behindBy.toLong() else behindBy} behind" else "Backup",
                    if (MugiAltSources.isBroken(manga.id, b.sourceId)) "Not working for this book" to Color(0xFFFF7A6B) else sourceHealth(b.sourceId),
                    { onMakeMain(b) }, { onRemove(b) },
                )
                if (weekBehind) {
                    Text(
                        "Behind for a week · Find a better one",
                        color = MugiBook.Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onAdd).padding(vertical = 12.dp),
                    )
                }
            }
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MugiBook.Border, RoundedCornerShape(12.dp)).clickable(onClick = onAdd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text("+ Add backup", color = MugiBook.Amber, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ManageRow(name: String, tag: String, health: Pair<String, Color>?, onMakeMain: (() -> Unit)?, onRemove: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        // name + tag take the left, the status always lines up at the right edge (owner Dec 19: the backup's
        // "Online" sat in the middle because two weighted pieces split the spare width)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = MugiBook.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("  $tag", color = MugiBook.Muted, fontSize = 13.sp, maxLines = 1)
            }
            health?.let { (label, color) ->
                Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
                Text("  $label", color = color, fontSize = 13.sp)
            }
        }
        if (onMakeMain != null || onRemove != null) {
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                onMakeMain?.let {
                    Text(
                        "Make main", color = MugiBook.Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = it).padding(horizontal = 4.dp, vertical = 12.dp),
                    )
                }
                onRemove?.let {
                    Text(
                        "Remove", color = MugiBook.Muted, fontSize = 14.sp,
                        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = it).padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}


/** "up to Ch. 45 · 2 more · updated 2 days ago" (owner Dec 20). */
internal fun latestLine(l: MugiAltSources.Latest, mainLatest: Double?): String {
    fun n(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()
    val diff = if (mainLatest == null) null else l.chapter - mainLatest
    val cmp = when {
        diff == null -> null
        diff > 0.0 -> "${n(diff)} more"
        diff < 0.0 -> "${n(-diff)} behind"
        else -> "same as main"
    }
    val ago = if (l.uploadedAt > 0) {
        val days = ((System.currentTimeMillis() - l.uploadedAt) / 86_400_000L).coerceAtLeast(0)
        if (days == 0L) "updated today" else if (days == 1L) "updated yesterday" else "updated $days days ago"
    } else null
    return listOfNotNull("up to Ch. ${n(l.chapter)}", cmp, ago).joinToString(" · ")
}

/**
 * The first row of the glass chapter card: where the chapters come from, how many, a jump to where the anime stopped, and
 * the filter. Tapping the source opens the list right there: Auto, the main one, your backups.
 */
@Composable
internal fun MugiGlassHead(
    head: MugiChapterHead, chips: List<MugiSourceChip>, picked: Long?, using: Long?, onPick: ((Long?) -> Unit)?, onAdd: (() -> Unit)?, onManage: (() -> Unit)?,
) {
    val g = eu.kanade.presentation.components.MugiGlass
    var open by remember { mutableStateOf(false) }
    val auto = picked == null
    val now = chips.firstOrNull { it.id != null && it.id == (picked ?: using) } ?: chips.first { it.id != null }
    val round = androidx.compose.foundation.shape.CircleShape
    val glass = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    fun glassKey(on: Boolean = false) = Modifier.mugiGlassKey(round, on)
    Column(Modifier.fillMaxWidth().padding(start = 9.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(glass).then(if (onPick != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Choose where it reads from") { open = !open } else Modifier)
                    .padding(horizontal = 5.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(width = 38.dp, height = 36.dp)) {
                    now.source?.let { s -> Box(Modifier.size(33.dp).clip(RoundedCornerShape(9.dp))) { eu.kanade.presentation.browse.components.SourceIcon(source = s, modifier = Modifier.size(33.dp)) } }
                    if (auto) Box(Modifier.align(Alignment.BottomEnd).size(17.dp).clip(round).background(Color(0xFFFF5C61)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                    } else if (now.dot != null) Box(Modifier.align(Alignment.BottomEnd).size(10.dp).clip(round).background(now.dot))
                }
                Column(Modifier.padding(start = 6.dp)) {
                    Text(
                        (if (head.chapters == 1) "1 chapter" else "${head.chapters} chapters") + if (head.missing > 0 && head.go == null) " · ${head.missing} missing" else "",
                        color = g.ink, fontSize = if (head.missing > 0 && head.go == null) 14.sp else 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((if (auto) "Auto · " else "") + now.name, color = g.soft, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (onPick != null) androidx.compose.material3.Icon(
                            if (open) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                            contentDescription = null, tint = g.progress, modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            head.go?.let { (label, go) ->
                Row(
                    glassKey().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = go).heightIn(min = 40.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Tv, contentDescription = null, tint = g.ink, modifier = Modifier.size(16.dp))
                    Text(label, color = g.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                }
            }
            Box(
                Modifier.padding(start = 7.dp).then(glassKey(head.filtered)).clickable(enabled = head.enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Filter and order", onClick = head.onFilter).size(40.dp),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.FilterList, contentDescription = "Filter and order", tint = if (head.filtered) g.progress else g.ink, modifier = Modifier.size(20.dp)) }
        }
        if (open && onPick != null) Column(Modifier.fillMaxWidth().padding(start = 5.dp, top = 6.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { c ->
                val on = c.id == picked
                Row(
                    Modifier.fillMaxWidth().mugiGlassKey(glass, on).clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { open = false; onPick(c.id) }
                        .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (c.source != null) Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))) { eu.kanade.presentation.browse.components.SourceIcon(source = c.source, modifier = Modifier.size(24.dp)) }
                    else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.AutoAwesome, contentDescription = null, tint = g.progress, modifier = Modifier.size(22.dp))
                    Text(c.name, color = g.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 11.dp))
                    c.state?.let { Text(if (c.id == null) "Picks one that works" else it, color = g.soft, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    if (on) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Check, contentDescription = "Picked", tint = g.ink, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                onAdd?.let { MugiSheetKey("Add backup", androidx.compose.material.icons.Icons.Filled.Add, false, Modifier.weight(1f)) { open = false; it() } }
                onManage?.let { MugiSheetKey("Manage", null, false, Modifier.weight(1f)) { open = false; it() } }
            }
        }
    }
}
