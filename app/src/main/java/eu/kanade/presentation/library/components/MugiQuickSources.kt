package eu.kanade.presentation.library.components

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
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Sources opened from the quick picker or Browse, newest first (by stable source id). */
object MugiRecentSources {
    private const val PREFS = "mugi_sources"
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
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
internal fun MugiQuickSources(onDismiss: () -> Unit) {
    val nav = cafe.adriel.voyager.navigator.LocalNavigator.current
    val scope = rememberCoroutineScope()
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val novels by MugiRecentSources.novels
    val manga by remember { Injekt.get<GetEnabledSources>().subscribe() }.collectAsState(initial = emptyList())
    val novel by remember { Injekt.get<GetEnabledNovelSources>().subscribe() }.collectAsState(initial = emptyList())
    val lastUsed by remember { Injekt.get<SourcePreferences>().lastUsedSource.changes() }.collectAsState(initial = -1L)
    var query by remember { mutableStateOf("") }
    val all = (if (novels) novel else manga).filterNot { it.isUsedLast }.distinctBy { it.id }
    val matching = all.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.lang.contains(query, ignoreCase = true) }
    val recentIds = (listOf(lastUsed) + MugiRecentSources.recent.value).distinct()
    val favorites = matching.filter { Pin.Actual in it.pin }
    val recent = recentIds.mapNotNull { id -> matching.firstOrNull { it.id == id && Pin.Actual !in it.pin } }.take(2)

    val bg = if (modern) Color(0xFF1D2028) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFD8C7A6)
    val accent = if (modern) Color(0xFFFFB62E) else Color(0xFFE2BA72)
    val line = if (modern) Color(0xFF2E323D) else Color(0xFFC9954D)

    fun open(s: Source) {
        MugiRecentSources.opened(s.id)
        onDismiss()
        nav?.push(eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen(s.id, null))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).windowInsetsPadding(WindowInsets.ime),
            contentAlignment = Alignment.Center,
        ) {
            // at most 55% of the space actually available (keyboard and bars taken out)
            val limit = maxHeight * 0.55f
            Column(
                Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(0.92f)
                    .heightIn(max = limit)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .border(1.dp, line, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Choose Your Source", color = text, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1,
                        fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Close", onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = muted) }
                }
                // Manga | Novels
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50)),
                ) {
                    listOf(false to "Manga", true to "Novels").forEach { (isNovel, label) ->
                        val on = novels == isNovel
                        Box(
                            Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(50))
                                .background(if (on) accent else Color.Transparent)
                                .clickable(role = Role.Tab, onClickLabel = label) { query = ""; MugiRecentSources.setNovels(isNovel) },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) Color.Black else text, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                    }
                }
                Spacer(Modifier.size(8.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, line, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search sources…", color = muted, fontSize = 15.sp)
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(color = text, fontSize = 15.sp), cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // only this part scrolls
                LazyColumn(Modifier.weight(1f, fill = false).padding(top = 4.dp)) {
                    fun section(title: String) = item(key = "h-$title") {
                        Text(title, color = muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                    }
                    if (query.isNotBlank()) {
                        if (matching.isEmpty()) item { Text("No matching sources", color = muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp)) }
                        items(matching, key = { "m-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                    } else {
                        if (favorites.isNotEmpty()) section("Favorites")
                        items(favorites, key = { "f-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                        if (recent.isNotEmpty()) section("Recently used")
                        items(recent, key = { "r-${it.id}" }) { s -> SourceLine(s, text, muted, accent, onOpen = { open(s) }, onPin = { Injekt.get<ToggleSourcePin>().await(s) }) }
                        if (all.isEmpty()) item {
                            Text("No installed sources for this type", color = muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp))
                        } else if (favorites.isEmpty() && recent.isEmpty()) item {
                            Text("Pin a source (📌) or open one to see it here.", color = muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
                        }
                    }
                }
                // Check sources: only when you tap it, only the installed sources of this type
                val checking by MugiSourceHealth.checking
                val lastAt = all.mapNotNull { MugiSourceHealth.of(it.id)?.at }.maxOrNull()
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (checking) "Checking sources…" else lastAt?.let { "Last check: " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it)) } ?: "Sources not checked yet",
                        color = muted, fontSize = 12.sp, modifier = Modifier.weight(1f),
                    )
                    QuickAction(if (checking) "Checking…" else "Check sources", accent, Modifier.widthIn(min = 140.dp)) {
                        if (!checking) scope.launch { MugiSourceHealth.check(all.map { it.id }) }
                    }
                }
                // the two actions stay at the bottom
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Open ${s.name}", onClick = onOpen).padding(vertical = 6.dp, horizontal = 4.dp)) {
            Text(s.name, color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val health = MugiSourceHealth.results.value.let { MugiSourceHealth.of(s.id) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.lang.uppercase(), color = muted, fontSize = 12.sp, maxLines = 1)
                if (health != null) {
                    val dot = when (health.status) {
                        MugiSourceHealth.Status.WORKING -> Color(0xFF4CC27A)
                        MugiSourceHealth.Status.SLOW -> Color(0xFFFFB62E)
                        MugiSourceHealth.Status.UNAVAILABLE -> Color(0xFFE5484D)
                        else -> muted
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(4.dp))
                    // text as well as colour; the error type and time show with it
                    Text(
                        health.status.label + (health.error?.let { " · $it" } ?: "") + " · ${health.ms / 100 / 10.0}s",
                        color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (pinned) "Unpin" else "Pin", onClick = onPin),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, contentDescription = if (pinned) "Unpin" else "Pin", tint = if (pinned) accent else muted, modifier = Modifier.size(20.dp))
        }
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
