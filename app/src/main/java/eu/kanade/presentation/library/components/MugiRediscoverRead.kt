package eu.kanade.presentation.library.components

import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One Library pick, with the reason it's suggested. */
data class ReadRediscover(val mangaId: Long, val title: String, val cover: String?, val reason: String, val detail: String)

private const val DAY = 86_400_000L

/** Pure (unit-tested): one detail line per fact ("12 unread", "new since you stopped 3 weeks ago"). */
object MugiRediscoverInfo {
    fun detailLines(detail: String): List<String> =
        detail.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }.map { it.replaceFirstChar { c -> c.uppercase() } }
}

private fun ago(now: Long, then: Long): String {
    val d = ((now - then) / DAY).coerceAtLeast(0)
    return when { d < 14 -> "$d days ago"; d < 60 -> "${d / 7} weeks ago"; d < 730 -> "${d / 30} months ago"; else -> "${d / 365} years ago" }
}

/**
 * Smart Rediscovery for the regular Library (pure; local data only): new chapters since you stopped,
 * paused books, and saved-but-not-started books. Books you read in the last two weeks are left out
 * (they're in Continue Reading). Private (Secret Library) books are never considered.
 */
fun readRediscover(
    library: List<LibraryManga>,
    isPrivate: (Long) -> Boolean,
    hidden: (Long) -> Boolean,
    now: Long,
    limit: Int = 12,
    /** Your highest tracker score for a book on a 0–10 scale (already on the phone), or null. */
    score: (Long) -> Double? = { null },
    /** Chapters you genuinely reread (MugiRereadLog: recorded from now on, never back-filled). */
    rereadChapters: (Long) -> Int = { 0 },
): List<ReadRediscover> {
    val pool = library.filter { !isPrivate(it.manga.id) && !hidden(it.manga.id) && it.manga.favorite }.distinctBy { it.manga.id }
    val newChapters = pool.filter { it.readCount > 0 && it.unreadCount > 0 && it.lastRead > 0 && now - it.lastRead >= 14 * DAY && it.latestUpload > it.lastRead }
        .sortedByDescending { it.latestUpload }
        .map { ReadRediscover(it.manga.id, it.manga.title, it.manga.thumbnailUrl, "New chapters", "${it.unreadCount} unread · new since you stopped ${ago(now, it.lastRead)}") }
    val paused = pool.filter { it.readCount > 0 && it.unreadCount > 0 && it.lastRead > 0 && now - it.lastRead >= 30 * DAY && it.latestUpload <= it.lastRead }
        .sortedByDescending { it.readCount.toDouble() / it.totalChapters.coerceAtLeast(1) }
        .map { ReadRediscover(it.manga.id, it.manga.title, it.manga.thumbnailUrl, "Unfinished", "${it.readCount} of ${it.totalChapters} read · stopped ${ago(now, it.lastRead)}") }
    val saved = pool.filter { it.readCount == 0L && it.manga.dateAdded > 0 && now - it.manga.dateAdded >= 30 * DAY }
        .sortedBy { it.manga.dateAdded }
        .map { ReadRediscover(it.manga.id, it.manga.title, it.manga.thumbnailUrl, "Saved, not started", "Added ${ago(now, it.manga.dateAdded)}") }
    // forgotten favourites: you scored it 8+/10 or reread 3+ of its chapters, then left it for 180+ days
    // (finishing alone never counts; a score under 6 rules it out)
    val favourites = pool.filter { it.lastRead > 0 && now - it.lastRead >= 180 * DAY }
        .mapNotNull { lm ->
            val sc = score(lm.manga.id)
            val rr = rereadChapters(lm.manga.id)
            when {
                sc != null && sc < 6.0 -> null
                sc != null && sc >= 8.0 -> lm to sc
                rr >= 3 -> lm to 8.0 - 0.001 // ranked just below scored favourites
                else -> null
            }
        }
        .sortedWith(compareByDescending<Pair<LibraryManga, Double>> { it.second }.thenBy { it.first.lastRead })
        .take(3)
        .map { (lm, sc) ->
            val done = lm.totalChapters > 0 && lm.readCount >= lm.totalChapters
            val rr = rereadChapters(lm.manga.id)
            val scored = score(lm.manga.id)?.takeIf { it >= 8.0 }
            ReadRediscover(
                lm.manga.id, lm.manga.title, lm.manga.thumbnailUrl, "Forgotten favourite",
                listOfNotNull(
                    scored?.let { "You scored it ${if (it % 1.0 == 0.0) it.toInt() else it}/10" },
                    if (rr >= 3) "you reread $rr chapters" else null,
                    if (done) "finished" else null,
                    "last read ${ago(now, lm.lastRead)}",
                ).joinToString(" · ").replaceFirstChar { it.uppercase() },
            )
        }
    return (newChapters + favourites + paused + saved).distinctBy { it.mangaId }.take(limit)
}

/** Last Rediscover list per profile (regular Library only; private books are never in it). */
private object RediscoverCache {
    private val map = HashMap<Any, List<ReadRediscover>>()
    @Synchronized fun get(profile: Any): List<ReadRediscover> = map[profile].orEmpty()
    @Synchronized fun put(profile: Any, items: List<ReadRediscover>) { map[profile] = items }
}

private object RediscoverPrefs {
    fun of(context: Context) = context.getSharedPreferences(
        "mugi_rediscover_read_" + eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context), Context.MODE_PRIVATE,
    )
}

/**
 * "Rediscover ›" beside History in the regular Library's Continue Reading heading (Modern only; never in
 * the Secret Library). Opens the shelf; hidden when there's nothing to suggest or you turned it off.
 */
@Composable
fun MugiRediscoverLink(
    color: Color, row: Boolean = false, chip: Boolean = false, modifier: Modifier = Modifier, secret: Boolean = false,
    // the Continue Reading card's tab row uses a larger, softer label
    fontSize: androidx.compose.ui.unit.TextUnit = 13.sp, textColor: Color = Color(0xFFF5F6F8),
    // room at both sides of the word when it is its own button
    inner: androidx.compose.ui.unit.Dp = 0.dp,
    /** A row of the Library's Show menu. */
    glassRow: Boolean = false,
) {
    val context = LocalContext.current
    val prefs = remember { RediscoverPrefs.of(context) }
    var off by remember { mutableStateOf(prefs.getBoolean("off", false)) }
    var version by remember { mutableIntStateOf(0) }
    // the last result for this profile shows at once (no row popping in and out when the Library
    // recomposes or you come back to it); a fresh, local-only result replaces it
    val profile = remember { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }
    // Private Library mode: its own list from private books only (never mixed with the regular one)
    val cacheKey = remember(profile, secret) { profile to secret }
    var items by remember(secret) { mutableStateOf(RediscoverCache.get(cacheKey)) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(version, off, secret) {
        if (off) return@LaunchedEffect
        items = withContext(Dispatchers.IO) {
            runCatching {
                eu.kanade.tachiyomi.vault.Vault.ensureLoaded()
                val now = System.currentTimeMillis()
                readRediscover(
                    library = Injekt.get<GetLibraryManga>().await(),
                    // regular: private books left out; private mode: only private books
                    isPrivate = { eu.kanade.tachiyomi.vault.Vault.isPrivate(it) != secret },
                    hidden = { prefs.getLong("h$it", 0L) > now },
                    now = now,
                    score = run {
                        // tracker scores already synced to this phone, as 0–10 (no request is made)
                        val tm = Injekt.get<eu.kanade.tachiyomi.data.track.TrackerManager>()
                        val best = runCatching { Injekt.get<tachiyomi.domain.track.interactor.GetTracks>().awaitAll() }.getOrDefault(emptyList())
                            .filter { it.score > 0 && eu.kanade.tachiyomi.vault.Vault.isPrivate(it.mangaId) == secret }
                            .groupBy { it.mangaId }
                            .mapValues { (_, ts) -> ts.mapNotNull { t -> tm.get(t.trackerId)?.let { tr -> runCatching { tr.get10PointScore(t) }.getOrNull() } }.maxOrNull() }
                        val f: (Long) -> Double? = { id -> best[id] }
                        f
                    },
                    rereadChapters = run {
                        val rr = runCatching { eu.kanade.presentation.more.MugiRereadLog.perBook(context) }.getOrDefault(emptyMap())
                        val f: (Long) -> Int = { id -> rr[id]?.chapters ?: 0 }
                        f
                    },
                )
            }.getOrDefault(emptyList())
        }
        RediscoverCache.put(cacheKey, items)
    }
    if (off || items.isEmpty()) return
    if (glassRow) {
        MugiSheetRow("Rediscover", arrow = true) { open = true }
    } else if (chip) {
        // design handoff: Rediscover is the first part of the shelf rail (no count, plain label)
        Box(
            modifier.fillMaxHeight()
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open Rediscover") { open = true }
                .semantics { contentDescription = "Rediscover, ${items.size} stories" },
            contentAlignment = Alignment.Center,
        ) { Text("Rediscover", color = textColor, fontSize = fontSize, fontWeight = if (inner > 0.dp) FontWeight.SemiBold else null, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = inner)) }
    } else if (row) {
        // approved Modern row: compass, title + subtitle, count badge, chevron; the whole row opens the shelf
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp)).background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                    .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, RoundedCornerShape(16.dp))
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open Rediscover") { open = true }
                    .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Explore, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
                Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(28.dp).background(Color(0x33FFFFFF)))
                Column(Modifier.weight(1f)) {
                    Text("Rediscover", color = Color(0xFFF5F6F8), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("Pick up forgotten stories", color = Color(0xFFB4B5BA), fontSize = 12.sp, maxLines = 1)
                }
                Text(
                    "${items.size}", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 2.dp)
                        .semantics { contentDescription = "${items.size} stories" },
                )
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFF5F6F8), modifier = Modifier.padding(start = 6.dp))
            }
        }
    } else Row(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Rediscover") { open = true }.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Rediscover (${items.size}) ›", color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
    if (open) RediscoverShelf(
        items = items,
        secret = secret,
        onDismiss = { open = false },
        onHide = { id, until -> prefs.edit().putLong("h$id", until).apply(); version++ },
        onShelfOff = { prefs.edit().putBoolean("off", true).apply(); off = true; open = false },
    )
}

@Composable
private fun RediscoverShelf(items: List<ReadRediscover>, secret: Boolean = false, onDismiss: () -> Unit, onHide: (Long, Long) -> Unit, onShelfOff: () -> Unit) {
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val text = Color(0xFFF5F6F8)
    val muted = Color(0xFFB4B5BA)
    val accent = if (secret) Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now
    val glass = Brush.verticalGradient(listOf(Color(0xE8272729), Color(0xF0151517)))
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        eu.kanade.presentation.components.MugiToTopHost(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(eu.kanade.presentation.components.MugiIslandLook.base(secret)).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back", onClick = onDismiss), contentAlignment = Alignment.Center) { Text("←", color = text, fontSize = 24.sp) }
                Column(Modifier.weight(1f)) {
                    Text("Rediscover", color = text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(if (secret) "Books you set aside · Private Library only" else "Books you set aside · your Library only", color = muted, fontSize = 12.sp)
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(bottom = 72.dp)) {
                    items(items, key = { it.mangaId }) { r ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(glass)
                                .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x0AFFFFFF))), RoundedCornerShape(16.dp)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(64.dp, 92.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1E))) {
                                if (r.cover != null) AsyncImage(model = r.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    r.reason, color = Color(0xFF2A0508), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(accent).padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                                Text(r.title, color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                // r736 handoff: "12 unread" and "new since you stopped 3 weeks ago" each keep their own
                                // line instead of being cut mid-phrase on the Fold cover screen
                                MugiRediscoverInfo.detailLines(r.detail).forEach { line ->
                                    Text(line, color = muted, fontSize = 12.sp, lineHeight = 16.sp)
                                }
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        "Open", color = Color(0xFF2A0508), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(50)).background(eu.kanade.presentation.components.mugiMain(accent))
                                            .clickable(role = Role.Button) { onDismiss(); navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(r.mangaId)) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                    Text(
                                        "Not now", color = text, fontSize = 13.sp,
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(50)).border(1.dp, Color(0xFF313133), RoundedCornerShape(50))
                                            .clickable(role = Role.Button, onClickLabel = "Hide for 2 weeks") { onHide(r.mangaId, System.currentTimeMillis() + 14 * DAY) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                    Text(
                                        "Dismiss", color = muted, fontSize = 13.sp,
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(50))
                                            .clickable(role = Role.Button, onClickLabel = "Don't suggest again") { onHide(r.mangaId, Long.MAX_VALUE) }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            "From your Library on this phone (new chapters, books you paused, books you saved but haven't started). " +
                                "Secret Library books are never included. Nothing here changes your progress.",
                            color = muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp),
                        )
                        Text(
                            "Turn off Rediscover", color = accent, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onShelfOff).padding(8.dp),
                        )
                    }
                }
            }
        }
        }
    }
}

/** Reading Atlas row: bring Rediscover back after turning it off. */
@Composable
fun MugiRediscoverSettingRow() {
    val context = LocalContext.current
    val prefs = remember { RediscoverPrefs.of(context) }
    var off by remember { mutableStateOf(prefs.getBoolean("off", false)) }
    if (!off) return
    Text(
        "Rediscover is off in your Library · Turn it back on", color = eu.kanade.presentation.components.MugiAccent.now, fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button) { prefs.edit().putBoolean("off", false).apply(); off = false }.padding(8.dp),
    )
}
