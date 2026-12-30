package eu.kanade.presentation.more.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiArt
import eu.kanade.presentation.components.MugiArtPicture
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.more.MugiTileColor
import eu.kanade.presentation.more.settings.MugiCard
import eu.kanade.presentation.more.settings.MugiCardLine
import eu.kanade.presentation.more.settings.MugiPartName
import eu.kanade.presentation.more.settings.MugiTile
import eu.kanade.presentation.more.settings.mugiFadeUnder
import eu.kanade.presentation.more.settings.mugiSettingPanel
import eu.kanade.tachiyomi.voyage.MugiReadingStats
import eu.kanade.tachiyomi.voyage.MugiReadingStats.Span
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Statistics, made over (owner-approved pictures, Dec 29). [old]: the numbers the page always had, at the end. */
@Composable
internal fun MugiStatsPage(r: MugiReading, old: StatsScreenState.Success, padding: PaddingValues, onBook: (Long) -> Unit, onLog: (() -> Unit)?) {
    var span by remember { mutableStateOf(Span.WEEK) }
    val part: @Composable (@Composable () -> Unit) -> Unit = { c -> Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { c() } }
    LazyColumn(Modifier.fillMaxSize().mugiFadeUnder(padding.calculateTopPadding()), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "time") { part { Time(r, span) { span = it } } }
        item(key = "three") {
            part {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Small(Icons.Rounded.LocalFireDepartment, Color(0xFFFF9B5C), "${r.row}", if (r.row == 1) "day in a row" else "days in a row")
                    Small(Icons.AutoMirrored.Outlined.MenuBook, Color(0xFF8FC7F5), number(old.chapters.readChapterCount), "chapters")
                    Small(Icons.Outlined.Schedule, Color(0xFFC5A2F2), MugiReadingStats.time(old.overview.totalReadDuration), "all time")
                }
            }
        }
        val top = MugiReadingStats.top(r.all.reads, MugiReadingStats.start(span, r.today), r.zone, 5)
        if (top.isNotEmpty()) item(key = "top") { part { MostRead(r, top, span, onBook) } }
        if (r.all.reads.isNotEmpty()) item(key = "days") { part { Days(r, onBook) } }
        if (r.all.genres.isNotEmpty()) item(key = "genres") { part { Genres(r.all) } }
        if (r.all.reads.size >= 5) item(key = "hours") { part { Hours(r) } }
        item(key = "miles") { part { Miles(MugiReadingStats.miles(old.chapters.readChapterCount, MugiReadingStats.longest(r.days.keys), r.row, old.overview.totalReadDuration)) } }
        item(key = "more") {
            part {
                MugiPartName("More numbers")
                MugiCard {
                    Line(Icons.Outlined.AutoStories, MugiTileColor.Blue, "Books in your Library", number(old.overview.libraryMangaCount))
                    Line(Icons.AutoMirrored.Outlined.MenuBook, MugiTileColor.Purple, "Started", number(old.titles.startedMangaCount))
                    Line(Icons.Outlined.Star, MugiTileColor.Green, "Finished", number(old.overview.completedMangaCount))
                    Line(Icons.AutoMirrored.Outlined.MenuBook, MugiTileColor.Amber, "All chapters", number(old.chapters.totalChapterCount))
                    Line(Icons.Outlined.Download, MugiTileColor.Red, "Downloaded chapters", number(old.chapters.downloadCount))
                    Line(Icons.Outlined.Notifications, MugiTileColor.Gray, "Checked for new chapters", number(old.titles.globalUpdateItemCount))
                    if (old.titles.localMangaCount > 0) Line(Icons.Outlined.AutoStories, MugiTileColor.Blue, "From your phone", number(old.titles.localMangaCount))
                    Line(Icons.Outlined.Sync, MugiTileColor.Purple, "On your trackers", number(old.trackers.trackedTitleCount))
                    Line(Icons.Outlined.Star, MugiTileColor.Green, "Average score", if (old.trackers.meanScore.isNaN() || old.trackers.meanScore <= 0.0) "None yet" else "%.2f ★".format(Locale.US, old.trackers.meanScore), last = onLog == null)
                    if (onLog != null) {
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onLog).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            MugiTile(Icons.Outlined.Explore, MugiTileColor.Amber)
                            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                                Text("Captain's Log", color = StatInk, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text("Bounties and your whole voyage", color = StatQuiet, fontSize = 13.sp)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MugiScreenColors.Arrow)
                        }
                    }
                }
            }
        }
        item(key = "footer") { Spacer(Modifier.height(110.dp)) }
    }
}

private val onMain get() = if (MugiGlass.settings) MugiGlass.onMain else Color(0xFF141416)
private val dim get() = if (MugiGlass.settings) MugiGlass.soft else Color(0xFF9A9BA1)

/** The same color, dark enough for a light look. */
private fun deep(c: Color) = if (MugiGlass.light) androidx.compose.ui.graphics.lerp(c, Color.Black, 0.5f) else c

private fun number(n: Int) = "%,d".format(Locale.US, n)

@Composable
private fun Line(icon: ImageVector, color: Color, name: String, value: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MugiTile(icon, color)
        Text(name, color = StatInk, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(horizontal = 13.dp))
        Text(value, color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
    if (!last) MugiCardLine()
}

@Composable
private fun Time(r: MugiReading, span: Span, onPick: (Span) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val bars = MugiReadingStats.bars(span, r.days, r.today)
    val change = MugiReadingStats.change(span, r.days, r.today)
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp).then(if (MugiGlass.settings) Modifier.mugiSettingPanel(shape) else Modifier.clip(shape).border(1.dp, MugiIslandLook.Rim, shape))) {
        if (!MugiGlass.settings) MugiArtPicture(MugiArt.SEA, Modifier.matchParentSize())
        if (!MugiGlass.settings) Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x730A0A0B), 0.55f to Color(0xC40A0A0B), 1f to Color(0xE60A0A0B))))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth().then(if (MugiGlass.settings) Modifier.mugiGlassKey(CircleShape) else Modifier.clip(CircleShape).background(Color(0x8C0A0A0B)).border(1.dp, Color(0x2BFFFFFF), CircleShape)).padding(3.dp)) {
                Span.entries.forEach { s ->
                    val on = s == span
                    Box(
                        Modifier.weight(1f).heightIn(min = 40.dp).clip(CircleShape).background(if (on) mugiMain(StatInk) else Color.Transparent).clickable(role = Role.Tab) { onPick(s) }.semantics { selected = on },
                        contentAlignment = Alignment.Center,
                    ) { Text(s.word, color = if (on) onMain else StatInk, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium) }
                }
            }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(MugiReadingStats.time(bars.sumOf { it.ms }), color = StatInk, fontSize = 36.sp, lineHeight = 41.sp, fontWeight = FontWeight.ExtraBold)
                    Text("read ${span.said}", color = if (MugiGlass.settings) StatQuiet else Color(0xFFDCDDE1), fontSize = 14.sp)
                }
                if (change != null && change != 0) {
                    val up = change > 0
                    Text(
                        if (up) "▲ $change%" else "▼ ${-change}%", color = if (up) Color(0xFF10301D) else Color(0xFF3A2A10), fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(if (up) Color(0xFF7FD8A0) else Color(0xFFFFD27A)).padding(horizontal = 11.dp, vertical = 5.dp)
                            .semantics { contentDescription = "${if (up) "More" else "Less"} than the time before: ${kotlin.math.abs(change)} percent" },
                    )
                }
            }
            Box(Modifier.padding(top = 10.dp)) { StatBars(bars, 98.dp, if (bars.size > 7) 5.dp else 10.dp) }
        }
    }
}

@Composable
private fun RowScope.Small(icon: ImageVector, color: Color, value: String, line: String) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.weight(1f).mugiSettingPanel(shape).padding(vertical = 12.dp, horizontal = 4.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = deep(color), modifier = Modifier.size(22.dp))
        Text(value, color = StatInk, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
        Text(line, color = StatQuiet, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun MostRead(r: MugiReading, top: List<MugiReadingStats.Top>, span: Span, onBook: (Long) -> Unit) {
    MugiPartName("Most read ${span.said}")
    MugiCard {
        val most = top.maxOf { it.ms }.coerceAtLeast(1L)
        top.forEachIndexed { i, t ->
            val book = r.all.books[t.book] ?: return@forEachIndexed
            if (i > 0) MugiCardLine()
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onBook(t.book) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = if (i == 0) deep(Color(0xFFFFD27A)) else dim, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(24.dp))
                AsyncImage(book.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(54.dp, 76.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF232326)))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(book.title, color = StatInk, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${MugiReadingStats.time(t.ms)} · ${chapters(t.chapters)}", color = StatQuiet, fontSize = 13.sp)
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(StatFaint)) {
                        Box(Modifier.fillMaxWidth((t.ms.toFloat() / most).coerceIn(0.02f, 1f)).height(5.dp).clip(CircleShape).background(MugiScreenColors.Accent))
                    }
                }
            }
        }
    }
}

private fun chapters(n: Int) = if (n == 1) "1 chapter" else "$n chapters"

/** A normal calendar: filled = you read; days in a row run together; tap one to see what (owner, Dec 29). */
@Composable
private fun Days(r: MugiReading, onBook: (Long) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(r.today)) }
    var picked by remember { mutableStateOf<LocalDate?>(r.days.keys.maxOrNull()) }
    val accent = MugiScreenColors.Accent
    val fill = accent.copy(alpha = 0.80f)
    val first = r.days.keys.minOrNull()?.let { YearMonth.from(it) } ?: month
    val here = YearMonth.from(r.today)
    val until = if (month == here) r.today.dayOfMonth else month.lengthOfMonth()
    val read = r.days.keys.count { YearMonth.from(it) == month }
    MugiPartName("Your days")
    MugiCard {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(month.month.getDisplayName(TextStyle.FULL, Locale.US) + if (month.year != r.today.year) " ${month.year}" else "", color = StatInk, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                    Text("You read on $read of $until days", color = StatQuiet, fontSize = 13.5.sp)
                }
                Turn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Month before", month > first) { month = month.minusMonths(1) }
                Spacer(Modifier.width(6.dp))
                Turn(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month", month < here) { month = month.plusMonths(1) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 3.dp)) {
                "MTWTFSS".forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it.toString(), color = dim, fontSize = 12.5.sp) } }
            }
            val lead = month.atDay(1).dayOfWeek.value - 1
            val weeks = (lead + month.lengthOfMonth() + 6) / 7
            repeat(weeks) { w ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    repeat(7) { c ->
                        val n = w * 7 + c - lead + 1
                        if (n !in 1..month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val d = month.atDay(n)
                            val on = d in r.days
                            val joinLeft = on && c > 0 && n > 1 && d.minusDays(1) in r.days
                            val joinRight = on && c < 6 && n < month.lengthOfMonth() && d.plusDays(1) in r.days
                            val pick = d == picked
                            Box(
                                Modifier.weight(1f).height(40.dp).drawBehind {
                                    if (joinLeft) drawRect(fill, Offset(0f, 0f), Size(size.width / 2, size.height))
                                    if (joinRight) drawRect(fill, Offset(size.width / 2, 0f), Size(size.width / 2, size.height))
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .then(if (pick) Modifier.background(StatInk) else if (on && !joinLeft && !joinRight) Modifier.background(fill) else if (on) Modifier.drawBehind { half(fill, joinLeft, joinRight) } else Modifier)
                                        .then(if (d == r.today) Modifier.border(2.dp, if (pick) accent else StatInk, CircleShape) else Modifier)
                                        .clickable(enabled = on, role = Role.Button) { picked = d }
                                        .semantics { contentDescription = "$n, ${if (on) "read" else "not read"}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "$n", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                        color = if (pick || on) onMain else if (d > r.today) dim.copy(alpha = 0.45f) else dim,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(fill))
                Text("You read", color = StatQuiet, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp, end = 16.dp))
                Box(Modifier.size(12.dp).border(1.5.dp, Color(0xFF6B6C72), CircleShape))
                Text("You didn't", color = StatQuiet, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
            }
            val day = picked?.let { r.days[it] }
            if (day != null) {
                Box(Modifier.padding(top = 11.dp).fillMaxWidth().height(1.dp).background(MugiScreenColors.Line))
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    day.books.take(3).mapNotNull { r.all.books[it] }.forEach { b ->
                        AsyncImage(
                            b.cover, contentDescription = b.title, contentScale = ContentScale.Crop,
                            modifier = Modifier.padding(end = 5.dp).size(36.dp, 51.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF232326)).clickable(role = Role.Button) { onBook(b.id) },
                        )
                    }
                    Column(Modifier.weight(1f).padding(start = 7.dp)) {
                        val p = picked!!
                        Text("${p.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)}, ${p.month.getDisplayName(TextStyle.FULL, Locale.US)} ${p.dayOfMonth}", color = StatInk, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("${MugiReadingStats.time(day.ms)} · ${if (day.books.size == 1) "1 book" else "${day.books.size} books"} · ${chapters(day.chapters)}", color = StatQuiet, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Round where the row of days ends, straight where it goes on. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.half(color: Color, left: Boolean, right: Boolean) {
    // the box behind already colors the sides that go on, up to the middle: only the round end is missing here
    if (!left) drawArc(color, 90f, 180f, true, Offset.Zero, size)
    if (!right) drawArc(color, -90f, 180f, true, Offset.Zero, size)
}

@Composable
private fun Turn(icon: ImageVector, name: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(MugiScreenColors.Line).clickable(enabled = on, role = Role.Button, onClickLabel = name, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = name, tint = if (on) StatInk else dim.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun Genres(all: MugiReadingStats.All) {
    val total = all.genres.sumOf { it.second }.coerceAtLeast(1)
    val top = all.genres.take(4)
    val other = total - top.sumOf { it.second }
    val colors = listOf(MugiScreenColors.Accent, deep(Color(0xFFC5A2F2)), deep(Color(0xFF8FC7F5)), deep(Color(0xFFFFD27A)), Color(0xFF6B6C72))
    val parts = (top + if (other > 0) listOf("Other" to other) else emptyList()).mapIndexed { i, (n, c) -> Triple(n, c, colors[i]) }
    MugiPartName("What's in your Library")
    MugiCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(122.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 16.dp.toPx()
                    var at = -90f
                    parts.forEach { (_, c, color) ->
                        val turn = 360f * c / total
                        drawArc(color, at + 1.5f, (turn - 3f).coerceAtLeast(1f), false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                        at += turn
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(number(all.saved), color = StatInk, fontSize = 23.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                    Text(if (all.saved == 1) "book" else "books", color = StatQuiet, fontSize = 13.sp)
                }
            }
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                parts.forEach { (n, c, color) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(11.dp).clip(RoundedCornerShape(4.dp)).background(color))
                        Text(n, color = StatInk, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 9.dp))
                        Text("${(c * 100f / total).let { kotlin.math.round(it).toInt() }}%", color = StatInk, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun clock(h: Int): String = (h % 24).let { "${if (it % 12 == 0) 12 else it % 12} ${if (it < 12) "AM" else "PM"}" }

@Composable
private fun Hours(r: MugiReading) {
    val hours = MugiReadingStats.hours(r.all.reads, r.zone)
    val from = MugiReadingStats.best(hours)
    val most = hours.max().coerceAtLeast(1L)
    val best = (0..3).map { (from + it) % 24 }
    val (name, night) = when ((from + 2) % 24) {
        in 5..11 -> "You read in the morning" to false
        in 12..16 -> "You read in the afternoon" to false
        in 17..20 -> "You read in the evening" to true
        else -> "You read at night" to true
    }
    val accent = MugiScreenColors.Accent
    MugiPartName("When you read")
    MugiCard {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, color = StatInk, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                    Text("Mostly between ${clock(from)} and ${clock(from + 4)}", color = StatQuiet, fontSize = 13.5.sp)
                }
                Icon(if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, contentDescription = null, tint = deep(Color(0xFFF7D9A0)), modifier = Modifier.size(32.dp))
            }
            Row(Modifier.fillMaxWidth().height(62.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.5.dp), verticalAlignment = Alignment.Bottom) {
                hours.forEachIndexed { h, v ->
                    Box(Modifier.weight(1f).height(4.dp + 50.dp * (v.toFloat() / most)).clip(RoundedCornerShape(4.dp)).background(if (h in best) accent else if (v * 4 > most) accent.copy(alpha = 0.35f) else StatFaint))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("12 AM", "6", "12 PM", "6", "11").forEach { Text(it, color = dim, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun Miles(all: List<MugiReadingStats.Mile>) {
    if (all.isEmpty()) return
    MugiPartName("Milestones")
    all.chunked(3).forEach { three ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            three.forEach { m ->
                val shape = RoundedCornerShape(18.dp)
                val (icon, gold) = when {
                    "days" in m.name -> Icons.Rounded.LocalFireDepartment to listOf(Color(0xFFFF9B7A), Color(0xFFA02F3A))
                    m.name.endsWith(" h") -> Icons.Outlined.Schedule to listOf(Color(0xFFC5A2F2), Color(0xFF5B3A92))
                    else -> Icons.AutoMirrored.Outlined.MenuBook to listOf(Color(0xFFFFCF7A), Color(0xFFA8641E))
                }
                Column(
                    Modifier.weight(1f).mugiSettingPanel(shape).padding(vertical = 11.dp, horizontal = 4.dp).semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val accent = MugiScreenColors.Accent
                    Box(
                        Modifier.size(48.dp).drawBehind {
                            if (!m.got) {
                                val w = 3.dp.toPx()
                                drawArc(StatFaint, 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                                drawArc(accent, -90f, 360f * m.part, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                            }
                        }.then(if (m.got) Modifier.clip(CircleShape).background(Brush.linearGradient(gold)).border(2.dp, Color(0x38FFFFFF), CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, contentDescription = null, tint = if (m.got) Color.White else dim, modifier = Modifier.size(24.dp)) }
                    Text(m.name, color = if (m.got) StatInk else dim, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                    Text(m.line, color = StatQuiet, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                }
            }
            repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
