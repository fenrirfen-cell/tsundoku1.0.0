package eu.kanade.presentation.manga

import androidx.compose.foundation.background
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
internal fun MugiBookSources(manga: Manga, mainSourceName: String) {
    if (!manga.favorite) return
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val backups = remember(manga.id, version) { MugiAltSources.backups(manga.id) }
    var adding by remember { mutableStateOf(false) }
    var promote by remember { mutableStateOf<MugiAltSources.Alt?>(null) }
    var busy by remember { mutableStateOf(false) }
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val card = if (modern) Color(0xFF1D2028) else Color(0xFF2A1A0E)
    val chip = if (modern) Color(0xFF262A34) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF5D99A)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8BAA5)
    val accent = Color(0xFFFFB62E)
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
                            modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(accent)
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
                        name, color = if (on) Color(0xFF1A1208) else text, fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
                        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) accent else chip)
                            .clickable { MugiAltSources.setReadFrom(manga.id, id); picked = id }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
            Text(
                when (picked) {
                    null -> "Auto: $mainSourceName, switching to a backup only if it fails."
                    manga.source -> "Only $mainSourceName, no backup (good for testing it)."
                    else -> "Chapters open from ${choices.firstOrNull { it.first == picked }?.second}. Your progress stays the same. Downloaded chapters still open offline."
                },
                color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
            )
        }
        SourceLine(mainSourceName, "Main", true, text, chip, accent, muted, MugiAltSources.status(manga.source), null, null)
        backups.forEach { b ->
            val name = remember(b.sourceId) { sm.get(b.sourceId)?.name ?: "Source not installed" }
            SourceLine(
                name, "Backup", false, text, chip, accent, muted, MugiAltSources.status(b.sourceId),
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

    promote?.let { b ->
        val name = sm.get(b.sourceId)?.name ?: "this source"
        AlertDialog(
            onDismissRequest = { if (!busy) promote = null },
            title = { Text("Make $name the main source?") },
            text = { Text("Your read chapters, folders and tracking move over. $mainSourceName stays as a backup.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        val newId = withContext(Dispatchers.IO) { runCatching { MugiAltSources.makeMain(manga, b) }.getOrNull() }
                        busy = false; promote = null
                        // open the book again, now on its new main source
                        if (newId != null) navigator?.replace(eu.kanade.tachiyomi.ui.manga.MangaScreen(newId))
                    }
                }) { Text(if (busy) "Moving…" else "Make main") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { promote = null }) { Text("Cancel") } },
        )
    }

    if (adding) {
        var results by remember { mutableStateOf<List<MugiAltSources.Candidate>?>(null) }
        LaunchedEffect(manga.id) {
            results = withContext(Dispatchers.IO) { runCatching { MugiAltSources.findInOtherSources(manga) }.getOrDefault(emptyList()) }
        }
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
                        items(r, key = { it.source.id }) { c ->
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
                            }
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
    val card = if (modern) Color(0xFF1D2028) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF5D99A)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8BAA5)
    val accent = Color(0xFFFFB62E)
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
