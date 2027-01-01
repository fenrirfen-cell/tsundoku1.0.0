package eu.kanade.presentation.manga

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.library.components.FenrirRecs
import eu.kanade.presentation.library.components.MugiBookLibraryKey
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.MugiAniListSheet
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniListBook
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.launch
import kotlinx.datetime.daysUntil
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/*
 * The book page in the app's glass look (owner-approved picture "your picks", Jan 1). The Private Library keeps its own
 * page. Everything lies on the book's own colors; the looks (Paper, Mist, ...) are followed like everywhere else.
 */

private val Shade = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 12f))
private val Panel = RoundedCornerShape(26.dp)
internal val MugiBookSide = 12.dp

internal fun Context.mugiActivity(): Activity? =
    generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** Counts the page from its very first frame, so a light look never starts with white words. */
private class OpenBook : RememberObserver {
    init { MugiGlass.over++; MugiBook.open.intValue++ }
    private var open = true
    private fun close() { if (open) { open = false; MugiGlass.over--; MugiBook.open.intValue-- } }
    override fun onRemembered() = Unit
    override fun onForgotten() = close()
    override fun onAbandoned() = close()
}

/** The page is open in glass: its words and the shared parts go along with the picked look. */
@Composable
internal fun MugiGlassBookTheme(content: @Composable () -> Unit) {
    remember { OpenBook() }
    // "Return to top" goes above the bar
    val toTop = tachiyomi.presentation.core.components.LocalToTopHost.current
    if (toTop != null) androidx.compose.runtime.DisposableEffect(toTop) {
        toTop.corners.intValue += 1
        onDispose { toTop.corners.intValue -= 1 }
    }
    if (!MugiGlass.light) return content()
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            onSurface = MugiGlass.ink, onSurfaceVariant = MugiGlass.soft, onBackground = MugiGlass.ink, primary = MugiGlass.progress,
            background = MugiGlass.base, surface = MugiGlass.base, surfaceContainerLowest = Color.Transparent,
        ),
        content = content,
    )
}

/** A piece of one long glass card: [top] and [bottom] say where the card starts and ends. Rows scroll, the card stays one. */
internal fun Modifier.mugiGlassPiece(top: Boolean = false, bottom: Boolean = false): Modifier = clipToBounds().drawBehind {
    val r = 26.dp.toPx()
    val w = 1.dp.toPx()
    val y = if (top) w / 2 else -2 * r
    val h = (if (bottom) size.height - w / 2 else size.height + 2 * r) - y
    val at = Offset(w / 2, y)
    val box = Size(size.width - w, h)
    val round = CornerRadius(r)
    if (MugiGlass.light) {
        drawRoundRect(Color(0x75FFFFFF), at, box, round)
        drawRoundRect(Color(0xBFFFFFFF), at, box, round, style = Stroke(w))
    } else {
        drawRoundRect(Color(0x420E0E10), at, box, round)
        drawRoundRect(Color(0x1CFFFFFF), at, box, round)
        drawRoundRect(Color(0x42FFFFFF), at, box, round, style = Stroke(w))
    }
}

// ------------------------------------------------------------------------------------------------ top

/** The cover as one big picture that melts into the page; on it the cover itself, the name, and how far you are in the anime. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiGlassBookTop(
    manga: Manga, link: MugiBookLink, reading: MugiReadView, topPadding: Dp, onCover: () -> Unit, onReviews: () -> Unit, doSearch: (String, Boolean) -> Unit, onEpisodes: () -> Unit,
) {
    val context = LocalContext.current
    val title = manga.title.ifBlank { stringResource(MR.strings.unknown_title) }
    val cover = 168.dp
    val from = (topPadding - 2.dp).coerceAtLeast(60.dp)
    Box(Modifier.fillMaxWidth()) {
        Box(
            // it goes on under the next card, so there is no empty strip between them
            Modifier.layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = (from + cover + 90.dp).roundToPx()))
                layout(p.width, 0) { p.place(0, 0) }
            }.fillMaxWidth().height(from + cover + 90.dp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color(0x80000000), 0.35f to Color(0x2E000000), 0.6f to Color(0x59000000), 1f to Color(0x99000000)))
                    drawRect(Brush.verticalGradient(0f to Color.Black, 0.6f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                }
                .clickable(onClickLabel = "See the whole cover", onClick = onCover),
        ) {
            AsyncImage(
                manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
                alignment = androidx.compose.ui.BiasAlignment(0f, -0.55f), modifier = Modifier.fillMaxSize(),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = from, start = 15.dp, end = 15.dp), verticalAlignment = Alignment.Bottom) {
            val shape = RoundedCornerShape(15.dp)
            Box(
                Modifier.size(width = 116.dp, height = cover).shadow(14.dp, shape).clip(shape).background(Brush.linearGradient(noCover(title))).border(1.5.dp, Color.White, shape)
                    .clickable(onClickLabel = "See the whole cover", onClick = onCover),
                contentAlignment = Alignment.Center,
            ) {
                // stands there until the picture comes, and stays when there is none
                Text(
                    title, color = Color.White, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp).clearAndSetSemantics { },
                )
                AsyncImage(manga.asMangaCover(), contentDescription = stringResource(MR.strings.manga_cover), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f).padding(start = 13.dp).heightIn(min = cover), verticalArrangement = Arrangement.Bottom) {
                Text(
                    title, color = Color.White, fontSize = if (title.length > 34) 18.sp else if (title.length > 16) 22.sp else 29.sp,
                    lineHeight = if (title.length > 34) 22.sp else if (title.length > 16) 26.sp else 33.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = Shade,
                    modifier = Modifier.semantics { heading() }.combinedClickable(
                        onClickLabel = "Search for this title", onLongClickLabel = "Copy",
                        onLongClick = { if (manga.title.isNotBlank()) context.copyToClipboard(manga.title, manga.title) },
                        onClick = { if (manga.title.isNotBlank()) doSearch(manga.title, true) },
                    ),
                )
                val status = when (manga.status) {
                    SManga.ONGOING.toLong() -> "Ongoing"
                    SManga.COMPLETED.toLong(), SManga.PUBLISHING_FINISHED.toLong() -> "Finished"
                    SManga.LICENSED.toLong() -> "Licensed"
                    SManga.CANCELLED.toLong() -> "Cancelled"
                    SManga.ON_HIATUS.toLong() -> "On hiatus"
                    else -> link.facts?.status
                }
                val people = listOfNotNull(manga.author, manga.artist).map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { listOfNotNull(link.facts?.author) }
                Row(Modifier.padding(top = 3.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    link.facts?.score?.let { s ->
                        Row(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Reviews", onClick = onReviews), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFC94D), modifier = Modifier.size(18.dp))
                            Text("$s%", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, style = Shade, modifier = Modifier.padding(start = 3.dp, end = 5.dp))
                        }
                    }
                    Text(
                        listOfNotNull(status, people.joinToString(", ").ifEmpty { null }).joinToString(" · "), color = Color(0xFFEDEBF0), fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Shade,
                        modifier = Modifier.combinedClickable(
                            enabled = people.isNotEmpty(), onClickLabel = "Search for the writer", onLongClickLabel = "Copy",
                            onLongClick = { people.firstOrNull()?.let { context.copyToClipboard(it, it) } }, onClick = { people.firstOrNull()?.let { doSearch(it, true) } },
                        ),
                    )
                }
                val anime = link.view
                val own = anime != null && MugiAnimeChoice.reading(manga.id)
                if (anime != null && !own) MugiAnimeCard(anime, link, onEpisodes) { MugiAnimeChoice.keepReading(manga.id, true) }
                else MugiReadCard(reading, if (own) ({ MugiAnimeChoice.keepReading(manga.id, false) }) else null)
            }
        }
    }
}

private val NoCover = listOf(
    listOf(Color(0xFF5B3A78), Color(0xFF241733)), listOf(Color(0xFF2F5D7C), Color(0xFF12222F)), listOf(Color(0xFF7A3B46), Color(0xFF2C151A)),
    listOf(Color(0xFF3C6B57), Color(0xFF14271F)), listOf(Color(0xFF80603A), Color(0xFF2E2114)),
)
private fun noCover(title: String) = NoCover[title.hashCode().mod(NoCover.size)]

/** Seasons as pieces of one bar; a very long anime without seasons has one piece. */
@Composable
internal fun MugiSeasonBar(view: MugiAnimeView, modifier: Modifier = Modifier, track: Color = Color(0x52FFFFFF)) {
    Row(modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        view.seasons.forEach { s ->
            val n = s.last - s.first + 1
            val done = ((view.seen - s.first + 1).toFloat() / n).coerceIn(0f, 1f)
            Box(Modifier.weight(n.toFloat().coerceAtLeast(1f)).fillMaxHeight().clip(CircleShape).background(track)) {
                if (done > 0f) Box(Modifier.fillMaxWidth(done).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFFF5C61), Color(0xFFFF8A6B)))))
            }
        }
    }
}

private val BoxShape = RoundedCornerShape(17.dp)
private fun Modifier.mugiBox() = fillMaxWidth().clip(BoxShape).background(Color(0xA6201A1D)).border(1.dp, Color(0x66FFFFFF), BoxShape)

@Composable
private fun MugiAnimeCard(view: MugiAnimeView, link: MugiBookLink, onEpisodes: () -> Unit, onReading: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = view.now
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val small = maxWidth < 222.dp
        Column(
            Modifier.mugiBox().clickable(role = Role.Button, onClickLabel = if (now == null) "All episodes" else "Play episode ${now.n} in Cinema") {
                if (now == null) onEpisodes() else context.mugiActivity()?.let { a -> scope.launch { link.play(a, now.n) } }
            }.padding(start = 7.dp, end = 7.dp, top = 6.dp, bottom = 3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MugiEpisodePicture(now, view, link, Modifier.size(width = if (small) 40.dp else 62.dp, height = 40.dp), if (small) 24.dp else 26.dp)
                Column(Modifier.weight(1f).padding(start = 7.dp, end = 3.dp)) {
                    Text(if (now == null) "All watched" else "Ep. ${now.n}", color = Color.White, fontSize = if (small) 15.sp else 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            now == null -> if (view.airing) "more to come" else "the whole anime"
                            now.minutesLeft != null && now.fraction > 0f -> "${now.minutesLeft} min left"
                            view.seen == 0 -> "start the anime"
                            else -> "next for you"
                        },
                        color = Color(0xFFDAD7DF), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                MugiBoxSwitch(reading = false) { onReading() }
            }
            MugiSeasonBar(view, Modifier.fillMaxWidth().padding(horizontal = 1.dp).padding(top = 6.dp).height(6.dp))
            Row(Modifier.fillMaxWidth().padding(start = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(view.count, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "All episodes", onClick = onEpisodes).semantics { contentDescription = "All episodes" }.padding(start = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(view.place ?: "Episodes", color = Color(0xFFDAD7DF), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 88.dp))
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = Color(0xFFFF6B70), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/** How far you've read. Only to look at: Continue is the one button that reads on. [onAnime]: the book has an anime to switch to. */
@Composable
private fun MugiReadCard(view: MugiReadView, onAnime: (() -> Unit)?) = Column(Modifier.mugiBox().padding(start = 9.dp, end = 7.dp, top = 6.dp, bottom = 8.dp)) {
    Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) {
            Text(view.big, color = Color.White, fontSize = if (view.small != null) 24.sp else 19.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alignByBaseline())
            view.small?.let { Text(it, color = Color(0xFFDAD7DF), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 5.dp).alignByBaseline()) }
        }
        if (onAnime != null) MugiBoxSwitch(reading = true) { onAnime() }
    }
    Box(Modifier.fillMaxWidth().padding(end = 2.dp, top = 6.dp).height(6.dp).clip(CircleShape).background(Color(0x52FFFFFF))) {
        if (view.fraction > 0f) Box(Modifier.fillMaxWidth(view.fraction.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFFF5C61), Color(0xFFFF8A6B)))))
    }
    Row(Modifier.fillMaxWidth().padding(end = 2.dp, top = 5.dp)) {
        Text(view.count, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        view.left?.let { Text(it, color = Color(0xFFDAD7DF), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}

/** The anime or your reading: what the box shows. */
@Composable
private fun MugiBoxSwitch(reading: Boolean, onSwitch: () -> Unit) = Row(
    Modifier.height(42.dp).clip(CircleShape).clickable(role = Role.Switch, onClickLabel = if (reading) "Show the anime" else "Show your reading", onClick = onSwitch)
        .semantics { contentDescription = if (reading) "Show the anime" else "Show your reading" },
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(Modifier.clip(CircleShape).background(Color(0x52000000)).border(1.dp, Color(0x50FFFFFF), CircleShape).padding(2.dp)) {
        listOf(false to Icons.Outlined.Tv, true to Icons.AutoMirrored.Outlined.MenuBook).forEach { (book, icon) ->
            val on = book == reading
            Box(Modifier.size(width = 31.dp, height = 28.dp).clip(CircleShape).background(if (on) Color(0xFFF6F5F8) else Color.Transparent), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = if (on) Color(0xFF151517) else Color.White, modifier = Modifier.size(17.dp))
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ about

/** What it's about in two lines, its tags in one row, and the four things you do less often. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiGlassAbout(
    description: String?, tags: List<String>?, notes: String, nextUpdate: kotlin.time.Instant?, ownInterval: Boolean, trackers: Int,
    onTag: (String) -> Unit, onCopyTag: (String) -> Unit, onNotes: () -> Unit, onUpdate: (() -> Unit)?, onTracker: () -> Unit,
    onWebsite: (() -> Unit)?, onWebsiteLong: (() -> Unit)?, onFind: (() -> Unit)?, onBookmarks: () -> Unit,
) {
    var all by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = MugiBookSide, end = MugiBookSide, top = 9.dp).mugiGlass(Panel).padding(top = 10.dp, bottom = 4.dp)) {
        val text = description?.trim()?.takeIf { it.isNotEmpty() } ?: "No summary yet."
        // "… Read more" stands at the end of the second line
        var end by remember(text) { mutableStateOf<Int?>(null) }
        val red = MugiBook.glassAccent
        val shown = remember(text, end, all, red) {
            buildAnnotatedString {
                val stop = end
                when {
                    all -> { append(text); if (stop != null) withStyle(SpanStyle(color = red, fontWeight = FontWeight.Bold)) { append("  Read less") } }
                    stop == null -> append(text)
                    else -> { append(text.take(stop).trimEnd(' ', ',', '.', '\n') + "… "); withStyle(SpanStyle(color = red, fontWeight = FontWeight.Bold)) { append("Read more") } }
                }
            }
        }
        Text(
            shown, color = MugiGlass.ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, maxLines = if (all) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            onTextLayout = { l -> if (!all && end == null && l.hasVisualOverflow) end = (l.getLineEnd(1, true) - 15).coerceAtLeast(0).let { e -> text.lastIndexOf(' ', e).takeIf { it > 0 } ?: e } },
            modifier = Modifier.fillMaxWidth().then(if (end != null) Modifier.clickable(onClickLabel = if (all) "Read less" else "Read more") { all = !all } else Modifier).padding(horizontal = 15.dp),
        )
        if (notes.isNotBlank()) Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).mugiGlassKey(RoundedCornerShape(14.dp)).clickable(onClickLabel = "Edit notes", onClick = onNotes).padding(11.dp),
        ) {
            Text("Your notes", color = MugiGlass.soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(notes, color = MugiGlass.ink, fontSize = 14.sp)
        }
        if (!tags.isNullOrEmpty()) LazyRow(
            Modifier.fillMaxWidth().padding(top = 5.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(0f to Color.Black, 0.9f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
            contentPadding = PaddingValues(start = 15.dp, end = 30.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(tags.distinct(), key = { it }) { t ->
                Box(
                    Modifier.height(36.dp).combinedClickable(onClickLabel = "Search $t", onLongClickLabel = "Copy", onClick = { onTag(t) }, onLongClick = { onCopyTag(t) }),
                    contentAlignment = Alignment.Center,
                ) { Text(t, color = MugiGlass.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.mugiGlassKey(CircleShape).padding(horizontal = 11.dp, vertical = 5.dp)) }
            }
        }
        Box(Modifier.padding(horizontal = 15.dp, vertical = 3.dp).fillMaxWidth().height(1.dp).background(MugiGlass.line))
        val days = remember(nextUpdate) { nextUpdate?.let { kotlin.time.Clock.System.now().daysUntil(it, kotlinx.datetime.TimeZone.currentSystemDefault()).coerceAtLeast(0) } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
            Key(Icons.Outlined.CalendarToday, when (days) { null -> "Update"; 0 -> "Soon"; 1 -> "In 1 day"; else -> "In $days days" }, "Next update", ownInterval) { onUpdate?.invoke() }
            Key(if (trackers == 0) Icons.Outlined.Sync else Icons.Outlined.Done, if (trackers > 1) "$trackers trackers" else "Tracker", "Trackers", onClick = onTracker)
            if (onWebsite != null) Key(Icons.Outlined.Public, "Website", "Open the website", onLong = onWebsiteLong, onClick = onWebsite)
            else if (onFind != null) Key(Icons.Outlined.Search, "Find", "Find a chapter", onClick = onFind)
            Key(Icons.Outlined.BookmarkBorder, "Bookmarks", "Page bookmarks", onClick = onBookmarks)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.Key(icon: ImageVector, label: String, action: String, marked: Boolean = false, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).combinedClickable(role = Role.Button, onClickLabel = action, onLongClick = onLong, onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (marked) MugiBook.glassAccent else MugiGlass.ink, modifier = Modifier.size(20.dp))
        Text(label, color = MugiGlass.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}

// ------------------------------------------------------------------------------------------------ the whole story

/** "Whole story | You may like" and the covers of the one you picked. */
@Composable
internal fun MugiGlassStory(manga: Manga, link: MugiBookLink, onOpen: (Long) -> Unit) {
    val facts = link.facts
    if (!link.asked) return
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val scope = rememberCoroutineScope()
    val story = facts != null && facts.story > 0
    var like by rememberSaveable(manga.id) { mutableStateOf(false) }
    val showLike = like || !story
    var wanted by rememberSaveable(manga.id) { mutableStateOf(false) }
    var find by remember { mutableStateOf<MugiAniListBook?>(null) }
    // the source's own suggestions are many searches: only once you look at this row yourself
    val more by remember(manga.id, wanted) { if (wanted) FenrirRecs.rowsFor(manga) else kotlinx.coroutines.flow.MutableStateFlow(FenrirRecs.RecState(emptyList(), false)) }.collectAsState()
    val picks = facts?.like.orEmpty()
    // one you have opens, for the rest a sheet finds where to read it
    androidx.compose.runtime.LaunchedEffect(facts) { if (facts != null) MugiAniList.know() }
    val tap: (MugiAniListBook) -> Unit = { b -> MugiAniList.mine(b)?.let(onOpen) ?: run { find = b } }
    Column(Modifier.fillMaxWidth().padding(start = MugiBookSide, end = MugiBookSide, top = 9.dp).mugiGlass(Panel).padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 7.dp, top = if (story || picks.isNotEmpty() || wanted) 2.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (story) Word("Whole story", !showLike) { like = false }
            Word("You may like", showLike) { like = true; wanted = true }
            // nothing to show yet: the button stands on the same line, so there is no empty card
            if (showLike && picks.isEmpty() && !wanted) {
                Box(Modifier.weight(1f))
                Text("Show books like this", color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp, end = 9.dp).mugiGlassKey(CircleShape).clickable(role = Role.Button) { wanted = true }.padding(horizontal = 13.dp, vertical = 9.dp))
            }
        }
        if (!showLike && facts != null) {
            val list = facts.before.map { it to false } + (null to true) + facts.after.map { it to false }
            val state = androidx.compose.foundation.lazy.rememberLazyListState((facts.before.size - 1).coerceAtLeast(0))
            LazyRow(state = state, contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(list.size) { i ->
                    val b = list[i].first
                    if (b == null) MugiStoryCover(manga.asMangaCover(), manga.title, "This book", here = true) {}
                    else MugiStoryCover(b.book.cover, b.name, b.place) { tap(b.book) }
                }
            }
        } else {
            val known = picks.map { it.book.title.lowercase() }.toSet()
            val own = more.rows.flatMap { r -> r.items }.filter { it.manga.title.lowercase() !in known }.distinctBy { it.manga.title.lowercase() }
            if (picks.isEmpty() && own.isEmpty()) {
                if (wanted) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        more.loading -> { CircularProgressIndicator(Modifier.size(18.dp), color = MugiGlass.progress, strokeWidth = 2.dp); Text("Looking for books like this", color = MugiGlass.soft, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp)) }
                        else -> Text("Nothing found for this one.", color = MugiGlass.soft, fontSize = 14.sp)
                    }
                }
            } else LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(picks, key = { "a" + it.book.key }) { p -> MugiStoryCover(p.book.cover, p.name, p.place) { tap(p.book) } }
                items(own, key = { "s" + it.sourceId + it.manga.url + it.manga.title }) { r ->
                    MugiStoryCover(r.manga.thumbnail_url, r.manga.title, r.tag ?: "On your source") {
                        if (r.sourceId == FenrirRecs.SEARCH_EVERYWHERE) navigator?.push(eu.kanade.presentation.library.components.fenrirFindEverywhere(r, manga.isNovel))
                        else scope.launch { runCatching { FenrirRecs.open(r) }.getOrNull()?.let(onOpen) }
                    }
                }
                if (more.loading) item(key = "wait") { Box(Modifier.size(width = 50.dp, height = 94.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(18.dp), color = MugiGlass.progress, strokeWidth = 2.dp) } }
            }
        }
    }
    find?.let { b -> MugiAniListSheet(b, { s -> navigator?.push(s) }) { find = null } }
}

@Composable
private fun Word(text: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 40.dp).clip(CircleShape).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(horizontal = 7.dp), contentAlignment = Alignment.Center,
) { Text(text, color = if (on) MugiGlass.ink else MugiGlass.soft.copy(alpha = 0.85f), fontSize = if (on) 17.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

/** A book of the story: cover, short name, and what it is. The one you're on has the red ring. */
@Composable
internal fun MugiStoryCover(cover: Any?, name: String, place: String, here: Boolean = false, width: Dp = 63.dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.width(width).clickable(enabled = !here, role = Role.Button, onClickLabel = "Open $name", interactionSource = null, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            cover, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = width, height = width * 1.49f).clip(shape).background(MugiGlass.line)
                .border(if (here) 2.dp else 1.dp, if (here) MugiGlass.progress else Color(0x66FFFFFF), shape),
        )
        Text(
            name, color = if (here) MugiGlass.progress else MugiGlass.ink, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        Text(place, color = MugiGlass.soft, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ------------------------------------------------------------------------------------------------ tabs, chapters, bar

/** Story, Chapters, Preview, Reviews. [pinned]: chapters scroll under it, so nothing may show through. */
@Composable
internal fun MugiGlassBookTabs(selected: FenrirBookTab, onSelect: (FenrirBookTab) -> Unit, pinned: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(start = MugiBookSide, end = MugiBookSide, top = if (pinned) 0.dp else 9.dp, bottom = if (pinned) 6.dp else 0.dp).height(46.dp)
            .then(if (pinned) Modifier.mugiGlassSolid(CircleShape) else Modifier.mugiGlass(CircleShape)).padding(4.dp),
    ) {
        listOf(FenrirBookTab.Story to "Story", FenrirBookTab.Chapters to "Chapters", FenrirBookTab.Pages to "Preview", FenrirBookTab.Reviews to "Reviews").forEach { (tab, label) ->
            val on = tab == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().then(if (on) Modifier.mugiGlass(CircleShape, on = true) else Modifier.clip(CircleShape)).clickable(role = Role.Tab) { onSelect(tab) }.semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) MugiGlass.ink else MugiGlass.soft, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

/** What the glass chapter card's first row needs to know beside the sources. */
internal class MugiChapterHead(
    val chapters: Int, val missing: Int, val filtered: Boolean, val enabled: Boolean, val onFilter: () -> Unit, val go: Pair<String, () -> Unit>?,
)

/** The bar that is always there: read, save, friends, and the rest. */
@Composable
internal fun MugiGlassBookBar(manga: Manga, title: String?, line: String?, onRead: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
    var friends by remember { mutableStateOf(false) }
    val withFriends = mugiFriendsOn(manga)
    val shape = RoundedCornerShape(33.dp)
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = MugiBookSide, end = MugiBookSide, bottom = 10.dp, top = 6.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth().height(66.dp).mugiGlassSolid(shape).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (title != null) Box(
                Modifier.weight(1.55f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(MugiGlass.main).clickable(role = Role.Button, onClick = onRead),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MugiGlass.onMain, modifier = Modifier.size(24.dp))
                    Column(Modifier.padding(start = 5.dp)) {
                        Text(title, color = MugiGlass.onMain, fontSize = 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (line != null) Text(line, color = MugiGlass.onMain.copy(alpha = 0.72f), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            MugiBookLibraryKey(manga.id, Modifier.weight(0.75f).fillMaxHeight())
            if (withFriends) BarKey(Icons.Outlined.Groups, "Friends") { friends = true }
            BarKey(Icons.Outlined.MoreHoriz, "More", onMore)
        }
    }
    if (friends) MugiBookFriendsSheet(manga) { friends = false }
}

@Composable
private fun RowScope.BarKey(icon: ImageVector, label: String, onClick: () -> Unit) = Column(
    Modifier.weight(0.75f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(24.dp))
    Text(label, color = MugiGlass.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
}

/** Between two chapters: everything before this line was in the anime you saw. */
@Composable
internal fun MugiAnimeLine(sure: Boolean) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Outlined.Tv, contentDescription = null, tint = MugiGlass.progress, modifier = Modifier.size(15.dp))
    Text(if (sure) "The anime stopped here" else "The anime stopped around here", color = MugiGlass.progress, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(horizontal = 7.dp))
    Box(Modifier.weight(1f).height(1.dp).background(MugiGlass.progress.copy(alpha = 0.55f)))
}

/** The list fades out under the top buttons once you scroll, so the page's own colors stay there. [down]: 0 at the very top. */
internal fun Modifier.mugiFadeTop(height: () -> Dp, down: () -> Float): Modifier =
    graphicsLayer { compositingStrategy = if (down() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
        drawContent()
        val d = down().coerceIn(0f, 1f)
        if (d > 0f) {
            val h = height().toPx()
            drawRect(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - d), 0.8f to Color.Black.copy(alpha = 1f - d), 1f to Color.Black, startY = 0f, endY = h),
                size = Size(size.width, h), blendMode = BlendMode.DstIn,
            )
        }
    }

/** One glass card for the other tabs. The ones that were drawn for a dark page keep a dark card in a light look. */
@Composable
internal fun MugiGlassTabCard(dark: Boolean, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(start = MugiBookSide, end = MugiBookSide, top = 9.dp)
        .then(if (dark && MugiGlass.light) Modifier.clip(Panel).background(Color(0xF0151518)) else Modifier.mugiGlass(Panel)).padding(vertical = 6.dp),
) {
    if (dark && MugiGlass.light) androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color(0xFFF5F5F7), content = content) else content()
}

/** Everything the page's two layouts (phone, and the unfolded one with two halves) share. */
@Composable
internal fun MugiGlassBookSheets(
    open: String?, manga: Manga, source: eu.kanade.tachiyomi.source.Source, chapters: List<tachiyomi.domain.chapter.model.Chapter>, link: MugiBookLink,
    go: (Double) -> Unit, onRead: (tachiyomi.domain.chapter.model.Chapter) -> Unit, set: (String?) -> Unit,
) {
    when (open) {
        "episodes" -> MugiEpisodesSheet(link, mugiGoTo(link, chapters, go) { set("find") }, { set("find") }) { set(null) }
        "find" -> MugiFindSpotSheet(manga, source, chapters, link, onRead) { set(null) }
    }
}

/** "Go to 420" when the anime's end is known for sure, "Find my spot" in the middle of a season, nothing when nobody knows. */
internal fun mugiGoTo(link: MugiBookLink, chapters: List<tachiyomi.domain.chapter.model.Chapter>, go: (Double) -> Unit, find: () -> Unit): Pair<String, () -> Unit>? {
    val spot = link.spot
    val exact = spot.exact
    if (exact != null) {
        val next = chapters.filter { it.chapterNumber > exact }.minOfOrNull { it.chapterNumber } ?: return null
        return "Go to ${mugiChapter(next)}" to { go(next) }
    }
    return if (spot.from != null && chapters.any { it.chapterNumber >= spot.from }) "Find my spot" to find else null
}
