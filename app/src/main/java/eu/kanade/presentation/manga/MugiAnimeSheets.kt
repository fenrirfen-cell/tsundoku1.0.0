package eu.kanade.presentation.manga

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import eu.kanade.presentation.library.components.MugiGlassSheet
import eu.kanade.presentation.library.components.MugiSheetTitle
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiSpotSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga

internal fun mugiChapter(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

/** Did you see enough of it that its picture, name and text may show? */
private fun mayShow(e: EmbeddedHost.AnimeEpisode, seen: Int) = e.n <= seen

/** An episode's picture. Of one you didn't start yet only the anime's own cover shows, unless you turned hiding off. */
@Composable
internal fun MugiEpisodePicture(e: EmbeddedHost.AnimeEpisode?, view: MugiAnimeView, link: MugiBookLink, modifier: Modifier, button: Dp) {
    val hide = MugiAnimeChoice.spoilers
    val open = e != null && (hide != MugiSpoilers.ALL || e.fraction > 0f || mayShow(e, view.seen))
    Box(modifier.clip(RoundedCornerShape(11.dp)).background(Color(0xFF2A2528)), contentAlignment = Alignment.Center) {
        AsyncImage(
            if (open) e?.picture ?: view.cover else view.cover, contentDescription = null, contentScale = ContentScale.Crop,
            alignment = androidx.compose.ui.BiasAlignment(0f, -0.5f), modifier = Modifier.fillMaxSize().alpha(if (open) 1f else 0.5f),
        )
        Box(Modifier.size(button).clip(CircleShape).background(Color(0xF2FFFFFF)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color(0xFF141416), modifier = Modifier.size(button * 0.7f))
        }
        if (e != null && e.fraction > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(e.fraction.coerceIn(0.05f, 1f)).height(3.dp).background(Color(0xFFFF5C61)))
    }
}

@Composable
internal fun MugiSheetKey(text: String, icon: ImageVector?, main: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Row(
    modifier.height(50.dp).then(if (main) Modifier.clip(CircleShape).background(MugiGlass.main) else Modifier.mugiGlassKey(CircleShape)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) {
    val ink = if (main) MugiGlass.onMain else MugiGlass.ink
    if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.padding(end = 7.dp).size(20.dp))
    Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Every episode of the book's anime (owner-approved pictures, Jan 1). What you didn't watch yet stays a surprise. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiEpisodesSheet(link: MugiBookLink, read: Pair<String, () -> Unit>?, onFind: () -> Unit, onDismiss: () -> Unit) {
    val view = link.view ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hide = MugiAnimeChoice.spoilers
    var season by remember(link.chosen) { mutableIntStateOf(view.seasons.indexOfFirst { (view.now?.n ?: view.seen) in it.first..it.last }.coerceAtLeast(0)) }
    var open by remember { mutableIntStateOf(0) }
    val s = view.seasons.getOrElse(season) { view.seasons.first() }
    val shown = remember(view, s) { view.episodes.filter { it.n in s.first..s.last } }
    fun play(n: Int) { context.mugiActivity()?.let { a -> onDismiss(); scope.launch { link.play(a, n) } } }

    MugiGlassSheet(onDismiss) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                MugiSheetTitle("Episodes")
                Text("${view.seen} of ${view.episodes.last().n} watched", color = MugiGlass.soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                Modifier.height(42.dp).mugiGlassKey(CircleShape).clickable(role = Role.Button, onClickLabel = "Change what new episodes show") {
                    MugiAnimeChoice.spoilers = MugiSpoilers.entries[(hide.ordinal + 1) % MugiSpoilers.entries.size]
                }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (hide == MugiSpoilers.OFF) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(18.dp))
                Text(hide.title, color = MugiGlass.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
            }
        }
        val other = link.facts?.anime.orEmpty().take(3)
        if (other.size > 1) LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            itemsIndexed(other) { i, a ->
                Box(
                    Modifier.height(40.dp).mugiGlassKey(CircleShape, i == link.chosen).clickable(role = Role.Tab) { MugiAnimeChoice.keepAnime(link.manga.id, a.parts.first().aniList) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(a.title, color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        if (view.seasons.size > 1) LazyRow(Modifier.padding(top = 10.dp), state = rememberLazyListState((season - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            itemsIndexed(view.seasons) { i, one ->
                val on = i == season
                Box(
                    Modifier.size(width = 106.dp, height = 42.dp).then(if (on) Modifier.mugiGlass(CircleShape, on = true) else Modifier.mugiGlassKey(CircleShape)).clickable(role = Role.Tab) { season = i }.semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(one.name, color = if (on) MugiGlass.ink else MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    val done = ((view.seen - one.first + 1).toFloat() / (one.last - one.first + 1)).coerceIn(0f, 1f)
                    if (done > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(done).height(3.dp).background(MugiGlass.progress))
                }
            }
        }
        val list = rememberLazyListState()
        LaunchedEffect(season, link.chosen) { shown.indexOfFirst { it.n == (view.now?.n ?: view.seen) }.takeIf { it > 2 }?.let { list.scrollToItem(it - 2) } ?: list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.5f).dp), state = list) {
            items(shown, key = { it.n }) { e ->
                val here = e.n == view.now?.n
                val seen = e.n <= view.seen
                val name = e.name?.takeIf { hide != MugiSpoilers.ALL || seen || e.fraction > 0f }?.takeIf { !it.matches(Regex("""(?i)(episode|ep\.?)\s*\d+""")) }
                // the text of the one you're in the middle of waits until you finished it
                val story = e.story?.takeIf { hide == MugiSpoilers.OFF || seen }
                Column(
                    Modifier.fillMaxWidth().padding(vertical = if (here) 4.dp else 0.dp)
                        .then(if (here) Modifier.clip(RoundedCornerShape(18.dp)).background(MugiGlass.progress.copy(alpha = 0.24f)).border(1.dp, MugiGlass.progress, RoundedCornerShape(18.dp)) else Modifier)
                        .combinedClickable(
                            onClickLabel = if (story != null) "What happens" else "Play", onLongClickLabel = "I'm at this episode",
                            onLongClick = { MugiAnimeChoice.keepEpisode(link.manga.id, e.n) }, onClick = { if (story != null) open = if (open == e.n) 0 else e.n else play(e.n) },
                        ).padding(horizontal = 6.dp, vertical = 7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MugiEpisodePicture(e, view, link, Modifier.size(width = 76.dp, height = 44.dp).clickable(role = Role.Button, onClickLabel = "Play episode ${e.n}") { play(e.n) }.alpha(if (seen) 0.7f else 1f), 24.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text("Ep. ${e.n}", color = if (seen) MugiGlass.soft else MugiGlass.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (name != null) Text(name, color = MugiGlass.soft, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val end = link.endAt(e.n)
                        Text(
                            when { here && e.minutesLeft != null && e.fraction > 0f -> "${e.minutesLeft} min left"; here -> "Next"; end != null -> "Ch. ${mugiChapter(end)}"; seen -> "Watched"; else -> "" },
                            color = if (here) MugiGlass.ink else MugiGlass.soft, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                        if (seen) Icon(Icons.Outlined.Check, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                    }
                    if (open == e.n && story != null) Text(story, color = MugiGlass.ink, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 7.dp))
                }
                if (!here) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            view.now?.let { n -> MugiSheetKey((if (n.fraction > 0f) "Finish" else "Watch") + " ep. ${n.n}", Icons.Filled.PlayArrow, true, Modifier.weight(1f)) { play(n.n) } }
            read?.let { (label, go) -> MugiSheetKey(label, Icons.AutoMirrored.Outlined.MenuBook, view.now == null, Modifier.weight(1f)) { onDismiss(); go() } }
        }
        Text(
            "Watched it somewhere else? Hold an episode to set your spot.", color = MugiGlass.soft, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 11.dp),
        )
        if (link.foundByYou && link.range.from != null) Text(
            "Find my spot again", color = MugiGlass.progress, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).clickable(role = Role.Button) { onDismiss(); onFind() }.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

/** What is shown of a chapter: one page, or the first lines of a novel. */
private class Look(val page: Page?, val text: String?)

/**
 * Find my spot: in the middle of a season nobody knows the exact chapter, so it asks. One page from the book at a time,
 * starting early and going a bit further after every yes; it stops at the first one you didn't see.
 */
@Composable
internal fun MugiFindSpotSheet(manga: Manga, source: Source, chapters: List<Chapter>, link: MugiBookLink, onRead: (Chapter) -> Unit, onDismiss: () -> Unit) {
    val view = link.view ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val byNumber = remember(chapters) { chapters.filter { it.chapterNumber >= 0 }.sortedBy { it.chapterNumber }.distinctBy { it.chapterNumber } }
    // the range is asked for once: answers must not move it
    val spot = remember { link.range }
    var turn by remember { mutableIntStateOf(0) }
    val search = remember(turn) { MugiSpotSearch(byNumber.map { it.chapterNumber }, spot.from ?: 1.0, spot.to ?: 1.0, spot.guess ?: 1.0) }
    var moved by remember { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    val asked = remember(turn, moved) { search.asked }
    val still = remember { mugiStill(context) }
    val ready = remember { HashMap<Double, List<Page>>() }
    fun saw(yes: Boolean) { forward = yes; if (yes) search.yes() else search.notYet(); moved++ }

    suspend fun pages(n: Double): List<Page> = ready[n] ?: (byNumber.firstOrNull { it.chapterNumber == n }?.let { withTimeoutOrNull(30_000) { loadPages(source, manga, it) } }.orEmpty()).also { if (it.isNotEmpty()) ready[n] = it }

    MugiGlassSheet(onDismiss) {
        if (asked != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MugiSheetTitle("Find my spot", Modifier.weight(1f))
                Text("You stopped at Ep. ${view.now?.takeIf { it.fraction > 0f }?.n ?: view.seen}", color = MugiGlass.soft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(maxOf(5, search.answers + 1)) { i -> Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (i <= search.answers) MugiGlass.progress else MugiGlass.track)) }
            }
            AnimatedContent(
                asked, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                transitionSpec = {
                    if (still) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else (slideInHorizontally(tween(280)) { if (forward) it / 2 else -it / 2 } + fadeIn(tween(280))) togetherWith (slideOutHorizontally(tween(220)) { if (forward) -it / 2 else it / 2 } + fadeOut(tween(180)))
                },
                label = "page",
            ) { n ->
                var other by remember(n) { mutableIntStateOf(0) }
                var look by remember(n, other) { mutableStateOf<Look?>(null) }
                var failed by remember(n, other) { mutableStateOf(false) }
                LaunchedEffect(n, other) {
                    val got = try {
                        if (manga.isNovel) byNumber.firstOrNull { it.chapterNumber == n }?.let { FenrirNovelSnippets.open(context, source, manga, it) }?.let { t ->
                            val lines = t.text.split("\n").filter { it.isNotBlank() }
                            Look(null, lines.drop(other * 3).ifEmpty { lines }.take(5).joinToString("\n\n"))
                        } else pages(n).let { p -> p.getOrNull((p.size * listOf(0.45f, 0.65f, 0.3f, 0.8f)[other % 4]).toInt().coerceIn(0, (p.size - 1).coerceAtLeast(0))) }?.let { Look(it, null) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    look = got
                    failed = got == null
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    val tall = (LocalConfiguration.current.screenHeightDp * 0.42f).dp
                    Box(Modifier.fillMaxWidth().height(tall), contentAlignment = Alignment.Center) {
                        val l = look
                        val shape = RoundedCornerShape(14.dp)
                        when {
                            l?.page != null -> Box(Modifier.fillMaxHeight().aspectRatio(0.7f).shadow(12.dp, shape).clip(shape).background(Color(0xFFFCFAF5))) {
                                PageImage(source, l.page, Modifier.fillMaxSize(), ContentScale.Fit)
                            }
                            l?.text != null -> Box(Modifier.fillMaxSize().clip(shape).background(Color(0xFFFCFAF5)).verticalScroll(rememberScrollState()).padding(18.dp)) {
                                Text(l.text, color = Color(0xFF1E1A16), fontSize = 15.sp, lineHeight = 23.sp)
                            }
                            failed -> Text("This one didn't load.", color = MugiGlass.soft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            else -> CircularProgressIndicator(Modifier.size(28.dp), color = MugiGlass.progress, strokeWidth = 2.5.dp)
                        }
                    }
                    Text("Did you see this in the anime?", color = MugiGlass.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                    Text(if (manga.isNovel) "A few lines from the book" else "One page from the book", color = MugiGlass.soft, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MugiSheetKey("Not yet", null, false, Modifier.weight(0.8f), enabled = n == asked) { saw(false) }
                        MugiSheetKey("Yes, I saw it", Icons.Outlined.Check, true, Modifier.weight(1f), enabled = n == asked) { saw(true) }
                    }
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (search.answers > 0) Row(
                            Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button) { forward = false; if (search.back()) moved++ }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.size(16.dp))
                            Text("Go back", color = MugiGlass.soft, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp))
                        }
                        Row(Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button) { other++ }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Not sure? ", color = MugiGlass.soft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (manga.isNovel) "Show other lines" else "Show another page", color = MugiGlass.progress, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            val seen = search.seen
            val next = byNumber.firstOrNull { it.chapterNumber == search.next } ?: byNumber.firstOrNull()
            LaunchedEffect(turn, moved) { MugiAnimeChoice.keepFound(manga.id, seen ?: next?.let { n -> byNumber.lastOrNull { it.chapterNumber < n.chapterNumber }?.chapterNumber ?: (n.chapterNumber - 1) }, view.seen) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MugiSheetTitle("Found it", Modifier.weight(1f))
                Icon(Icons.Outlined.Check, contentDescription = null, tint = Color(0xFF6CCB8B), modifier = Modifier.size(18.dp))
                Text("Saved for this book", color = MugiGlass.soft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 5.dp))
            }
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).mugiGlassKey(RoundedCornerShape(24.dp)).padding(8.dp)) {
                if (seen != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val page = ready[seen]?.let { it.getOrNull((it.size * 0.45f).toInt()) }
                        if (page != null) PageImage(source, page, Modifier.size(width = 54.dp, height = 72.dp).clip(RoundedCornerShape(9.dp))) else Spacer(Modifier.width(54.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("The last part you saw", color = MugiGlass.soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Ch. ${mugiChapter(seen)}", color = MugiGlass.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Outlined.Check, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.padding(end = 6.dp).size(22.dp))
                    }
                    Box(Modifier.padding(start = 32.dp).size(width = 2.dp, height = 14.dp).background(MugiGlass.progress))
                }
                if (next != null) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MugiGlass.progress.copy(alpha = 0.24f)).border(1.dp, MugiGlass.progress, RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button) { onDismiss(); onRead(next) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(width = 54.dp, height = 72.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x26FFFFFF)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("New for you", color = MugiGlass.soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Start at Ch. ${mugiChapter(next.chapterNumber)}", color = MugiGlass.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.progress)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (next != null) MugiSheetKey("Read Ch. ${mugiChapter(next.chapterNumber)}", Icons.AutoMirrored.Outlined.MenuBook, true, Modifier.weight(1f)) { onDismiss(); onRead(next) }
                view.now?.let { n ->
                    MugiSheetKey((if (n.fraction > 0f) "Finish" else "Watch") + " ep. ${n.n}", Icons.Outlined.Tv, false, Modifier.weight(1f)) { context.mugiActivity()?.let { a -> onDismiss(); scope.launch { link.play(a, n.n) } } }
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button) { turn++; moved++ }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Doesn't feel right? ", color = MugiGlass.soft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                Text("Try again", color = MugiGlass.progress, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Motion is turned off, in the app or on the phone. */
internal fun mugiStill(context: android.content.Context): Boolean = EmbeddedHost.reduceMotion?.invoke() == true || runCatching {
    android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)
