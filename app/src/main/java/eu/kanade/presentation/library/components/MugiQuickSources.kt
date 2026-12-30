package eu.kanade.presentation.library.components

import eu.kanade.presentation.components.mugiPick
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import eu.kanade.presentation.components.mugiReadGlassPanel
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.domain.source.interactor.GetEnabledNovelSources
import eu.kanade.domain.source.interactor.GetEnabledSources
import eu.kanade.domain.source.interactor.ToggleSourcePin
import eu.kanade.domain.source.service.SourcePreferences
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.onEach
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Sources opened from the quick picker or Browse, newest first (by stable source id). */
object MugiRecentSources {
    private const val PREFS = "mugi_sources"
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName(PREFS), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val recent = mutableStateOf(prefs()?.getString("recent", null).orEmpty().split(',').mapNotNull { it.toLongOrNull() })
    /** Manga (false) or Novels (true): remembered between openings. */
    val novels = mutableStateOf(prefs()?.getBoolean("novels", false) ?: false)

    fun opened(id: Long) {
        val next = (listOf(id) + recent.value.filter { it != id }).take(8)
        recent.value = next
        prefs()?.edit()?.putString("recent", next.joinToString(","))?.apply()
    }

    fun setNovels(on: Boolean) {
        novels.value = on
        prefs()?.edit()?.putBoolean("novels", on)?.apply()
    }
}

/**
 * Quick Sources: a small popup (never more than about half the screen) with Manga / Novels,
 * search, pinned favourites and recently used sources, plus All sources and Manage extensions.
 * The library behind it doesn't move.
 */
@Composable
internal fun MugiQuickSources(
    onDismiss: () -> Unit,
    /** Opened from a book's source button (owner Dec 18, option 1): "This book: Novel Archive" on top, tap to switch. */
    bookSource: String? = null,
    bookIsNovel: Boolean? = null,
    onSwitchBook: (() -> Unit)? = null,
) {
    val nav = cafe.adriel.voyager.navigator.LocalNavigator.current
    val scope = rememberCoroutineScope()
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    // opened from a book: start on its kind (Manga or Novels)
    androidx.compose.runtime.LaunchedEffect(bookIsNovel) { bookIsNovel?.let { MugiRecentSources.setNovels(it) } }
    val novels by MugiRecentSources.novels
    val manga by remember { Injekt.get<GetEnabledSources>().subscribe() }.collectAsState(initial = emptyList())
    val novel by remember { Injekt.get<GetEnabledNovelSources>().subscribe() }.collectAsState(initial = emptyList())
    val lastUsed by remember { Injekt.get<SourcePreferences>().lastUsedSource.changes() }.collectAsState(initial = -1L)
    var query by remember { mutableStateOf("") }
    val all = (if (novels) novel else manga).filterNot { it.isUsedLast }.distinctBy { it.id }
    val matching = all.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.lang.contains(query, ignoreCase = true) }
    val recentIds = (listOf(lastUsed) + MugiRecentSources.recent.value).distinct()
    // your own order (Browse → Discover → Edit order) everywhere
    val order by MugiSourceOrder.order
    val favorites = MugiSourceOrder.sorted(matching.filter { Pin.Actual in it.pin }.sortedBy { it.name.lowercase() }) { it.id }
    // the same list and order as Browse → Discover: pinned, then everything else (no separate recent block)
    val recent = emptyList<Source>()

    val bg = if (modern) Color(0xFF1C1C1E) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB4B5BA) else Color(0xFFD8C7A6)
    val accent = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE2BA72)
    val line = if (modern) Color(0xFF313133) else Color(0xFFC9954D)

    fun open(s: Source) {
        MugiRecentSources.opened(s.id)
        onDismiss()
        // open on its Latest updates (Popular when the source has no Latest list)
        nav?.push(
            eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen(
                s.id,
                if (s.supportsLatest) tachiyomi.domain.source.interactor.GetRemoteManga.QUERY_LATEST else null,
            ),
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).windowInsetsPadding(WindowInsets.ime),
            contentAlignment = Alignment.Center,
        ) {
            // about 70% of the space actually available (keyboard and bars taken out), so the list
            // always gets room for at least three sources; on short screens it takes almost all of it
            // (owner Dec 19: taller, so more sources show)
            val limit = if (maxHeight < 560.dp) maxHeight * 0.97f else maxHeight * 0.93f
            var showHealth by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(0.92f)
                    .heightIn(max = limit)
                    // Modern: smoked glass dialog; Voyage: walnut panel
                    .then(
                        if (modern) Modifier.mugiReadGlassPanel(RoundedCornerShape(22.dp))
                        else Modifier.clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, line, RoundedCornerShape(18.dp)),
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Explore, contentDescription = null, tint = accent, modifier = Modifier.padding(start = 4.dp, end = 10.dp).size(26.dp))
                    Text(
                        "Sources", color = text, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1,
                        fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
                    )
                    // owner Dec 19 (mockup): health as a small tag here instead of a full card; tap for the details
                    if (modern) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            eu.kanade.presentation.browse.mugiSourceHealthShort(all.map { it.id }) + "  ↻",
                            color = muted, fontSize = 12.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).heightIn(min = 32.dp).clip(RoundedCornerShape(50))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClickLabel = "Source health details") { showHealth = !showHealth }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Close", onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = muted) }
                }
                // Manga | Novels
                Row(
                    if (modern) Modifier.fillMaxWidth().mugiReadGlassPanel(RoundedCornerShape(16.dp)).padding(2.dp)
                    else Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50)),
                ) {
                    listOf(false to "Manga", true to "Novels").forEach { (isNovel, label) ->
                        val on = novels == isNovel
                        Box(
                            Modifier.weight(1f).heightIn(min = 40.dp)
                                .mugiPick(on, RoundedCornerShape(50), accent, Color.Transparent)
                                .clickable(role = Role.Tab, onClickLabel = label) { query = ""; MugiRecentSources.setNovels(isNovel) },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) eu.kanade.presentation.components.mugiPickText(accent, eu.kanade.presentation.components.MugiBrowse.OnIce) else text, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                    }
                }
                Spacer(Modifier.size(8.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        .then(if (modern) Modifier.mugiReadGlassPanel(RoundedCornerShape(14.dp)) else Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, line, RoundedCornerShape(12.dp)))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search installed sources", color = muted, fontSize = 15.sp)
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(color = text, fontSize = 15.sp), cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (bookSource != null && onSwitchBook != null) {
                    // owner Dec 18 (option 1): this book's source first; tap to switch it to another source
                    Row(
                        Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp)
                            .then(if (modern) Modifier.mugiReadGlassPanel(RoundedCornerShape(14.dp)) else Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, line, RoundedCornerShape(12.dp)))
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button, onClickLabel = "Switch this book's source") { onSwitchBook() }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // one slim line (owner Dec 19 mockup)
                        Text("This book: $bookSource", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("Switch ›", color = accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
                // only this part scrolls
                val checking by MugiSourceHealth.checking
                val progress by MugiSourceHealth.progress
                // old results are refreshed quietly in the background (at most every 6 h, only with a connection)
                androidx.compose.runtime.LaunchedEffect(all.size) { MugiSourceHealth.refreshStaleIfDue(all.map { it.id }) }
                // the list takes all the room left between the search and the footer (never squeezed to nothing)
                LazyColumn(Modifier.weight(1f, fill = true).heightIn(min = 140.dp).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Modern: the compact health summary on top (counts, last check, refresh) instead of the link + footer
                    var firstHeader = !modern
                    if (modern && showHealth) item(key = "health") { eu.kanade.presentation.browse.MugiSourceHealthSummary(all.map { it.id }, "Sources health") }
                    fun section(title: String) {
                        val withCheck = firstHeader
                        firstHeader = false
                        item(key = "h-$title") {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(title, color = text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                // Check sources sits beside the first heading (picture 04)
                                if (withCheck) Row(
                                    Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !checking, role = Role.Button, onClickLabel = "Check sources") {
                                            scope.launch { MugiSourceHealth.check(all.map { it.id }) }
                                        }.padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Sync, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (checking) "Checking…" else "Check sources", color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    if (query.isNotBlank()) {
                        if (matching.isEmpty()) item { Text("No matching sources", color = muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp)) }
                        items(matching, key = { "m-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                    } else {
                        if (favorites.isNotEmpty()) section(if (modern) "Pinned sources" else "Pinned")
                        items(favorites, key = { "f-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                        if (recent.isNotEmpty()) section("Recently used")
                        items(recent, key = { "r-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                        // then every other installed source of this type
                        val shownIds = (favorites + recent).map { it.id }.toSet()
                        val others = MugiSourceOrder.sorted(all.filter { it.id !in shownIds }.sortedBy { it.name.lowercase() }) { it.id }
                        if (others.isNotEmpty()) section("Installed")
                        items(others, key = { "o-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                        if (all.isEmpty()) item {
                            Text("No installed sources for this type. Add some in Manage extensions.", color = muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp))
                        }
                    }
                }
                // when the last check was (or that there wasn't one), small
                val lastAt = MugiSourceHealth.lastFullCheck.value ?: all.mapNotNull { MugiSourceHealth.latest(it.id)?.at }.maxOrNull()
                val outage by MugiSourceHealth.lastRunWasOutage
                // Modern shows this in the health summary on top; Voyage keeps the footer line
                if (!modern) Text(
                    when {
                        checking && progress.total > 0 -> "Checking sources… ${progress.done} of ${progress.total}"
                        checking -> "Checking sources…"
                        outage -> "No connection — results kept from " + (lastAt?.let { ago(it) } ?: "before")
                        lastAt == null -> "Not checked yet"
                        else -> "Last checked " + ago(lastAt)
                    },
                    color = muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                // owner Dec 17: update every extension from here (one at a time, same queue as Manage extensions)
                run {
                    val installedExt by remember { Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>().installedExtensionsFlow }
                        .collectAsState(initial = emptyList())
                    val updating by eu.kanade.presentation.browse.FenrirUpdateQueue.running.collectAsState()
                    var checkingExt by remember { mutableStateOf(false) }
                    // the JS novel plugins too (owner Dec 17: no trip to Manage extensions)
                    val jsManager = remember { Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>() }
                    val jsInstalled by jsManager.installedPlugins.collectAsState()
                    val jsAvailable by jsManager.availablePlugins.collectAsState()
                    val jsUpdates = jsInstalled.filter { i -> jsAvailable.any { it.id == i.plugin.id && it.version != i.plugin.version } }
                    val pending = installedExt.count { it.hasUpdate } + jsUpdates.size
                    val label = when {
                        updating -> "Updating extensions…"
                        checkingExt -> "Checking for extension updates…"
                        pending > 0 -> "Update extensions · $pending"
                        else -> "Check for extension updates"
                    }
                    val shortLabel = when {
                        updating -> "Updating…"
                        checkingExt -> "Checking…"
                        pending > 0 -> "Update · $pending"
                        else -> "Updates"
                    }
                    // Modern (owner Dec 19 mockup): Updates · All sources · Extensions on one row
                    if (modern) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickAction(shortLabel, if (pending > 0 || updating) accent else muted, Modifier.weight(1f)) {
                            when {
                                updating || checkingExt -> Unit
                                pending > 0 -> MugiExtensionUpdates.updateAll(installedExt.filter { it.hasUpdate }, jsUpdates)
                                else -> {
                                    checkingExt = true
                                    scope.launch {
                                        runCatching { Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>().findAvailableExtensions() }
                                        runCatching { jsManager.refreshAvailablePlugins(forceRefresh = true) }
                                        checkingExt = false
                                    }
                                }
                            }
                        }
                        QuickAction("All sources", text, Modifier.weight(1f)) {
                            onDismiss()
                            scope.launch {
                                eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse())
                                eu.kanade.tachiyomi.ui.browse.BrowseTab.showSources()
                            }
                        }
                        QuickAction("Extensions", accent, Modifier.weight(1f)) {
                            onDismiss()
                            scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse(toExtensions = true)) }
                        }
                    }
                    if (!modern) QuickAction(label, if (pending > 0 || updating) accent else muted, Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        when {
                            updating || checkingExt -> Unit
                            pending > 0 -> MugiExtensionUpdates.updateAll(installedExt.filter { it.hasUpdate }, jsUpdates)
                            else -> {
                                checkingExt = true
                                scope.launch {
                                    runCatching { Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>().findAvailableExtensions() }
                                    runCatching { jsManager.refreshAvailablePlugins(forceRefresh = true) }
                                    checkingExt = false
                                }
                            }
                        }
                    }
                }
                // compact actions side by side (Voyage; Modern has them in the row above)
                if (!modern) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction(if (modern) "All sources" else "All sources →", if (modern) text else accent, Modifier.weight(1f)) {
                        onDismiss()
                        scope.launch {
                            eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse())
                            eu.kanade.tachiyomi.ui.browse.BrowseTab.showSources()
                        }
                    }
                    QuickAction("Manage extensions", if (modern) accent else muted, Modifier.weight(1f)) {
                        onDismiss()
                        scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse(toExtensions = true)) }
                    }
                }
                if (false) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction("All sources ›", accent, Modifier.weight(1f)) {
                        onDismiss()
                        scope.launch {
                            eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse())
                            eu.kanade.tachiyomi.ui.browse.BrowseTab.showSources()
                        }
                    }
                    QuickAction("Manage extensions", muted, Modifier.weight(1f)) {
                        onDismiss()
                        scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse(toExtensions = true)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceLine(s: Source, text: Color, muted: Color, accent: Color, onOpen: () -> Unit, onPin: () -> Unit) {
    val pinned = Pin.Actual in s.pin
    val line = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Color(0xFF313133) else Color(0x66C9954D)
    val bitmap = remember(s.id) { runCatching { Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>().getAppIconForSource(s.id)?.toBitmap()?.asImageBitmap() }.getOrNull() }
    val health = MugiSourceHealth.results.value.let { MugiSourceHealth.inFlight.value.let { MugiSourceHealth.info(s.id) } }
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val statusOf = eu.kanade.presentation.browse.rememberMugiSourceStatus()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (modern) Modifier.mugiReadGlassPanel(RoundedCornerShape(16.dp)) else Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, line, RoundedCornerShape(14.dp)))
            .clickable(role = Role.Button, onClickLabel = "Open ${s.name}", onClick = onOpen)
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the extension's own icon (its first letter when it has none)
        val icon: @Composable () -> Unit = {
            if (bitmap != null) androidx.compose.foundation.Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
            else Text(s.name.take(1).uppercase(), color = text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        if (modern) eu.kanade.presentation.components.MugiSourceIconGlass(icon, 44.dp)
        else Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A2A2C)), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, color = text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.lang.uppercase(), color = muted, fontSize = 13.sp, maxLines = 1)
        }
        // status: text and dot (never colour alone); tap it for the detail
        if (modern) eu.kanade.presentation.browse.MugiSourceStatusText(statusOf(s.id)) else HealthPill(health, text, muted)
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (pinned) "Unpin" else "Pin", onClick = onPin),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, contentDescription = if (pinned) "Unpin" else "Pin", tint = if (pinned) accent else muted, modifier = Modifier.size(22.dp))
        }
        if (!modern) Box(Modifier.width(1.dp).height(28.dp).background(line))
        // Modern: the whole row opens the source; a slim chevron instead of a second 48dp button
        if (modern) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = text, modifier = Modifier.padding(end = 4.dp).size(22.dp))
        else Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Open ${s.name}", onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Open ${s.name}", tint = text, modifier = Modifier.size(26.dp)) }
    }
}

@Composable
private fun HealthPill(health: MugiSourceHealth.Info, text: Color, muted: Color) {
    var detail by remember { mutableStateOf(false) }
    val dot = Color(MugiSourceHealth.color(health.health))
    Box {
        Row(
            Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(17.dp)).background(Color(0x33FFFFFF))
                .clickable(enabled = health.lastAttemptAt != null, onClickLabel = "Source status") { detail = true }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
            Text(health.health.label + if (health.stale && health.health != MugiSourceHealth.Health.CHECKING) " · stale" else "", color = text, fontSize = 13.sp, maxLines = 1)
        }
        androidx.compose.material3.DropdownMenu(expanded = detail, onDismissRequest = { detail = false }) {
            Text(
                buildString {
                    append(MugiSourceHealth.describe(health))
                    health.error?.let { append("\n").append(it) }
                    health.ms?.let { append("\nLast check took ${it / 100 / 10.0}s") }
                    if (health.failuresInARow > 0) append("\nFailed ${health.failuresInARow} checks in a row")
                    MugiSourceHealth.advice(health)?.let { append("\n\n").append(it) }
                    append("\nShows the last check only, not every title.")
                },
                color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** "just now", "5 min ago", "2 h ago" or the date. */
private fun ago(at: Long): String {
    val d = (System.currentTimeMillis() - at) / 1000
    return when {
        d < 60 -> "just now"
        d < 3600 -> "${d / 60} min ago"
        d < 86_400 -> "${d / 3600} h ago"
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
    }
}

@Composable
private fun QuickAction(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1) }
}

/** Updates installed extensions one by one through the shared update queue (as Manage extensions does). */
internal object MugiExtensionUpdates {
    fun updateAll(
        list: List<eu.kanade.tachiyomi.extension.model.Extension.Installed>,
        js: List<eu.kanade.tachiyomi.jsplugin.model.InstalledJsPlugin> = emptyList(),
    ) {
        val manager = Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>()
        val jsManager = Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>()
        eu.kanade.presentation.browse.FenrirUpdateQueue.run(
            js.map { p ->
                Triple<String, String, suspend () -> Boolean>("js:" + p.plugin.id, p.plugin.name) {
                    runCatching { jsManager.updatePlugin(p) }.getOrDefault(false)
                }
            } + list.map { ext ->
                Triple<String, String, suspend () -> Boolean>(ext.pkgName, ext.name) {
                    var last: eu.kanade.tachiyomi.extension.model.InstallStep? = null
                    val finished = kotlinx.coroutines.withTimeoutOrNull(180_000) {
                        manager.updateExtension(ext)
                            .onEach { step -> last = step }
                            .takeWhile { step -> step != eu.kanade.tachiyomi.extension.model.InstallStep.Installed && step != eu.kanade.tachiyomi.extension.model.InstallStep.Error }
                            .collect()
                        true
                    }
                    if (finished == null) manager.cancelInstallUpdateExtension(ext)
                    last == eu.kanade.tachiyomi.extension.model.InstallStep.Installed
                }
            },
        )
    }
}
