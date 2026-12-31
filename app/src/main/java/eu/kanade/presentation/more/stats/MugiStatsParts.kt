package eu.kanade.presentation.more.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.mugiSoftCover
import eu.kanade.presentation.components.MugiArt
import eu.kanade.presentation.components.MugiArtPicture
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.more.settings.mugiSettingPanel
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.tachiyomi.voyage.MugiReadingStats
import eu.kanade.tachiyomi.voyage.VoyageRead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

internal val StatInk get() = MugiScreenColors.Ivory
internal val StatQuiet get() = MugiScreenColors.Secondary
/** Something faint: an empty bar, a line. */
internal val StatFaint get() = if (MugiGlass.settings) MugiGlass.track else Color(0x24FFFFFF)
private val Fire = Color(0xFFFF9B5C)

/** Everything the reading cards show, worked out once off the screen. */
internal class MugiReading(val all: MugiReadingStats.All, val today: LocalDate) {
    val zone: ZoneId = ZoneId.systemDefault()
    val days = MugiReadingStats.days(all.reads, zone)
    val row = MugiReadingStats.inARow(days.keys, today)
    val week = MugiReadingStats.bars(MugiReadingStats.Span.WEEK, days, today)
    val weekMs = week.sumOf { it.ms }
    val change = MugiReadingStats.change(MugiReadingStats.Span.WEEK, days, today)

    /** The last seven days, today at the end. */
    val last = (6L downTo 0L).map { today.minusDays(it) }
}

/** Read again each time you come back (from a book, say), and gone the moment the Library is closed. Null until the first answer. */
@Composable
internal fun rememberMugiReading(): MugiReading? {
    val closed by Vault.closedFlow.collectAsState()
    val open by Vault.unlocked.collectAsState()
    val choice by Vault.keepClosed.collectAsState()
    var out by remember(closed, open, choice) { mutableStateOf<MugiReading?>(null) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, closed, open, choice) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            out = withContext(Dispatchers.IO) { MugiReading(runCatching { MugiReadingStats.load() }.getOrDefault(MugiReadingStats.Nothing), LocalDate.now()) }
        }
    }
    return out
}

@Composable
internal fun StatBars(bars: List<MugiReadingStats.Bar>, high: Dp, gap: Dp = 9.dp) {
    val most = bars.maxOf { it.ms }.coerceAtLeast(1L)
    val accent = MugiScreenColors.Accent
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = bars.joinToString(", ") { "${it.name}: ${MugiReadingStats.time(it.ms)}" } },
        horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { b ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val part = b.ms.toFloat() / most
                Box(
                    Modifier.fillMaxWidth().height(5.dp + (high - 5.dp) * part).clip(RoundedCornerShape(8.dp))
                        .background(if (b.now) Brush.verticalGradient(listOf(accent, accent.copy(alpha = if (MugiGlass.settings) 1f else 0.75f))) else if (MugiGlass.settings) Brush.verticalGradient(listOf(MugiGlass.ink.copy(alpha = 0.42f), MugiGlass.ink.copy(alpha = 0.22f))) else Brush.verticalGradient(listOf(Color(0xB0FFFFFF), Color(0x50FFFFFF)))),
                )
                Text(b.name, color = if (b.now) StatInk else if (MugiGlass.settings) StatQuiet else Color(0xFFD0D1D6), fontSize = if (bars.size > 7) 11.sp else 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

/** On top of Settings: your week at a glance, one tap from everything (owner, Dec 29: a shame that it was hidden). */
@Composable
internal fun MugiReadingCard(onClick: () -> Unit) {
    val r = rememberMugiReading()
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).mugiSettingPanel(shape)
            .clickable(role = Role.Button, onClickLabel = "Open Statistics", onClick = onClick),
    ) {
        if (r != null && r.weekMs > 0L && !MugiGlass.settings) {
            MugiArtPicture(MugiArt.SEA, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x800A0A0B), 0.55f to Color(0xC40A0A0B), 1f to Color(0xE60A0A0B))))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 14.dp)) {
            if (r == null || r.weekMs <= 0L) {
                Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Statistics", color = StatInk, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("Your reading time, streaks and favorites", color = StatQuiet, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MugiScreenColors.Arrow)
                }
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your reading this week", color = if (MugiGlass.settings) StatQuiet else Color(0xFFDCDDE1), fontSize = 13.5.sp)
                    Text(MugiReadingStats.time(r.weekMs), color = StatInk, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (r.row >= 2) {
                    Row(Modifier.clip(CircleShape).background(Color(0xFFFFB37A)).padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Color(0xFF1A1A1C), modifier = Modifier.size(18.dp))
                        Text("${r.row} days", color = Color(0xFF1A1A1C), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
            Box(Modifier.padding(top = 8.dp)) { StatBars(r.week, 50.dp) }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(1.dp).background(if (MugiGlass.settings) MugiGlass.line else Color(0x2BFFFFFF)))
            Row(Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("See all your statistics", color = StatInk, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = StatInk, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** What stands on top of Home; you choose in Edit Home (owner, Dec 29: "let the user decide"). */
enum class MugiHomeCardKind(val word: String, val line: String) {
    KEEP("Keep reading", "Book and streak"),
    WEEK("Your week", "A cover a day"),
    OFF("Off", "Only your rows"),
}

/** Nothing at all when there's nothing to show: no reading yet, or the Library is closed. */
@Composable
internal fun MugiHomeCard(kind: MugiHomeCardKind, novels: Boolean, onStats: () -> Unit) {
    if (kind == MugiHomeCardKind.OFF) return
    val r = rememberMugiReading() ?: return
    if (r.all.reads.isEmpty()) return
    val now = r.all.nows.firstOrNull { it.book.novel == novels }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (kind == MugiHomeCardKind.KEEP && now != null) KeepReading(r, now, onStats) else WeekInCovers(r, onStats)
    }
}

private val Card = RoundedCornerShape(22.dp)

@Composable
private fun KeepReading(r: MugiReading, now: MugiReadingStats.Now, onStats: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val go = {
        scope.launch {
            val chapter = withContext(Dispatchers.IO) { runCatching { VoyageRead.resumeChapterId(now.book.id, now.chapter) }.getOrDefault(now.chapter) }
            context.startActivity(ReaderActivity.newIntent(context, now.book.id, chapter))
        }
        Unit
    }
    val soft = remember(now.book.id, now.book.cover.url, now.book.cover.lastModified) { mugiSoftCover(context, now.book.cover) }
    Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(Card).background(Color(0xFF17171A)).border(1.dp, MugiIslandLook.Rim, Card)) {
        AsyncImage(soft, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        // dark enough for white words on a white cover
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x8A0A0A0B), 0.55f to Color(0xBF0A0A0B), 1f to Color(0xDE0A0A0B))))
        Column {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Continue ${now.book.title}", onClick = go).padding(start = 15.dp, end = 15.dp, top = 15.dp, bottom = 13.dp)) {
                Box(Modifier.width(92.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF232326)).border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(12.dp))) {
                    AsyncImage(now.book.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f).padding(start = 15.dp)) {
                    Text("Keep reading", color = Color(0xFFDFE0E6), fontSize = 13.sp)
                    Text(now.book.title, color = StatInk, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                    if (now.total > 0) {
                        Text("Chapter ${now.read} of ${now.total}", color = Color(0xFFDFE0E6), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                        Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0x33FFFFFF))) {
                            Box(Modifier.fillMaxWidth((now.read.toFloat() / now.total).coerceIn(0f, 1f)).height(5.dp).clip(CircleShape).background(MugiScreenColors.Accent))
                        }
                    }
                    Row(Modifier.padding(top = 10.dp).clip(CircleShape).background(StatInk).padding(start = 11.dp, end = 17.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF141416), modifier = Modifier.size(20.dp))
                        Text("Continue", color = Color(0xFF141416), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x26FFFFFF)))
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open Statistics", onClick = onStats).padding(horizontal = 15.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Fire, modifier = Modifier.size(20.dp))
                    Text(streak(r.row), color = StatInk, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 6.dp))
                    Text("${MugiReadingStats.time(r.weekMs)} this week", color = Color(0xFFD3D4DA), fontSize = 13.sp)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFD3D4DA), modifier = Modifier.size(18.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 9.dp)) { r.last.forEach { d -> DayDot(d, d in r.days, d == r.today) } }
            }
        }
    }
}

private fun streak(n: Int) = when (n) {
    0 -> "Start a new streak today"
    1 -> "1 day"
    else -> "$n days in a row"
}

private fun letter(d: LocalDate) = "MTWTFSS"[d.dayOfWeek.value - 1].toString()

@Composable
private fun RowScope.DayDot(day: LocalDate, read: Boolean, today: Boolean) {
    val accent = MugiScreenColors.Accent
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${letter(day)}: ${if (read) "read" else "not read"}" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(36.dp).then(if (today) Modifier.border(2.dp, StatInk, CircleShape) else Modifier).padding(3.5.dp).clip(CircleShape)
                .background(if (read) accent.copy(alpha = if (today) 1f else 0.72f) else Color(0x24FFFFFF)),
            contentAlignment = Alignment.Center,
        ) { if (read) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF141416), modifier = Modifier.size(18.dp)) }
        Text(if (today) "Today" else letter(day), color = if (today) StatInk else Color(0xFFD3D4DA), fontSize = 12.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun WeekInCovers(r: MugiReading, onStats: () -> Unit) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(Card).background(Color(0xFF1B1B1E)).background(Brush.linearGradient(listOf(MugiScreenColors.Accent.copy(alpha = 0.18f), Color(0xFF1B1B1E))))
            .border(1.dp, MugiIslandLook.Rim, Card).clickable(role = Role.Button, onClickLabel = "Open Statistics", onClick = onStats).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFFFB37A), Color(0xFFE8434C)))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(streak(r.row), color = StatInk, fontSize = 17.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                val more = r.change?.takeIf { it != 0 }?.let { if (it > 0) ", up $it%" else ", down ${-it}%" }.orEmpty()
                Text("${MugiReadingStats.time(r.weekMs)} this week$more", color = StatQuiet, fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = StatQuiet)
        }
        Row(Modifier.fillMaxWidth().padding(top = 13.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            r.last.forEach { d ->
                val day = r.days[d]
                val today = d == r.today
                val shape = RoundedCornerShape(10.dp)
                Column(Modifier.weight(1f).widthIn(max = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(shape).background(Color(0x14FFFFFF)).border(if (today) 2.dp else 1.dp, if (today) MugiScreenColors.Accent else Color(0x30FFFFFF), shape)) {
                        day?.books?.firstOrNull()?.let { r.all.books[it] }?.let { AsyncImage(it.cover, contentDescription = it.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                    Text(day?.let { MugiReadingStats.time(it.ms).substringBefore(' ') } ?: "–", color = StatInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
                    Text(if (today) "Today" else letter(d), color = if (today) MugiScreenColors.Accent else StatQuiet, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
