package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.components.rememberCoverTint
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import kotlinx.coroutines.launch
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Pill = RoundedCornerShape(50)
private val White = Color(0xFFF5F6F8)

/**
 * Modern Library, above the books (owner-approved Dec 27): All, New, Rediscover, For You and ⋯ (Offline, Expected soon,
 * Almost finished, Sources). The same shelves as before, now next to the books they change.
 */
@Composable
internal fun MugiBookFilters(books: List<LibraryManga>, accent: Color, secret: Boolean, onQuickSources: () -> Unit) {
    val key = remember(books) { books.sumOf { (it.manga.id * 31 + it.readCount * 7 + it.totalChapters + it.lastRead / 1000).hashCode().toLong() } }
    LaunchedEffect(key) { MugiShelves.members.value = MugiShelves.compute(books) }
    val members by MugiShelves.members
    val picked by MugiShelves.picked
    // a picked shelf that emptied lets go, so the page never sits empty
    LaunchedEffect(members, picked) { if (picked != null && members[picked].isNullOrEmpty()) MugiShelves.picked.value = null }
    var more by remember { mutableStateOf(false) }
    val new = members[MugiShelf.NEW_CHAPTERS]?.size ?: 0
    val extra = picked?.takeIf { it != MugiShelf.NEW_CHAPTERS }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Filter("All", picked == null, accent) { MugiShelves.picked.value = null }
        // nothing new: the button stays out instead of doing nothing
        if (new > 0) Filter("New $new", picked == MugiShelf.NEW_CHAPTERS, accent) {
            MugiShelves.picked.value = if (picked == MugiShelf.NEW_CHAPTERS) null else MugiShelf.NEW_CHAPTERS
        }
        // hides itself when there is nothing to pick up again
        MugiRediscoverLink(
            accent, chip = true, secret = secret, fontSize = 14.sp, textColor = White, inner = 14.dp,
            modifier = Modifier.height(40.dp).clip(Pill).background(MugiIslandLook.Chip).border(1.dp, MugiIslandLook.Rim, Pill),
        )
        Filter("For You", false, accent) { FenrirReadForYou.show(secret) }
        Box {
            Row(
                Modifier.height(40.dp).mugiPick(extra != null, Pill, accent, MugiIslandLook.Chip)
                    .then(if (extra != null) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, Pill))
                    .clickable(role = Role.Button, onClickLabel = "More shelves and Sources") { more = true }
                    .semantics { contentDescription = (extra?.let { "${it.label} shown. " } ?: "") + "More: Offline, Expected soon, Almost finished, Sources, Dropped" }
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (extra != null) {
                    Text(extra.label, color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                } else {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = White, modifier = Modifier.size(20.dp))
                }
            }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, containerColor = MugiIslandLook.Sheet, shape = RoundedCornerShape(14.dp)) {
                listOf(MugiShelf.READY_OFFLINE, MugiShelf.EXPECTED_SOON, MugiShelf.ALMOST_FINISHED).forEach { s ->
                    val n = members[s]?.size ?: 0
                    DropdownMenuItem(
                        text = { Text(if (n > 0) "${s.label}  ·  $n" else s.label, color = if (n == 0) Color(0x66F5F6F8) else if (picked == s) accent else White) },
                        enabled = n > 0,
                        onClick = { more = false; MugiShelves.picked.value = if (picked == s) null else s },
                    )
                }
                DropdownMenuItem(text = { Text("Sources", color = White) }, onClick = { more = false; onQuickSources() })
                val nav = cafe.adriel.voyager.navigator.LocalNavigator.current
                DropdownMenuItem(text = { Text("Dropped", color = White) }, onClick = { more = false; nav?.push(eu.kanade.tachiyomi.ui.library.MugiDroppedScreen()) })
                if (picked != null) DropdownMenuItem(
                    text = { Text("Show all books", color = White) }, onClick = { more = false; MugiShelves.picked.value = null },
                )
            }
        }
    }
}

@Composable
private fun Filter(label: String, on: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).mugiPick(on, Pill, accent, MugiIslandLook.Chip)
            .then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, Pill))
            .clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) accent else White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
}

/** Modern Continue Reading (owner-approved Dec 27): a card per book in its cover's colour, the next one peeking in. */
@Composable
internal fun MugiContinueCards(
    entries: List<ContinueEntry>,
    pager: PagerState,
    secret: Boolean,
    picked: Map<Long, PickedChapter>,
    enabled: Boolean,
    onResume: (ContinueEntry) -> Unit,
    onChapters: (ContinueEntry) -> Unit,
    onSources: (ContinueEntry) -> Unit,
    onInfo: (ContinueEntry) -> Unit,
    freshFor: (ContinueEntry) -> Int = { 0 },
) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        val openHistory = { scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.History) }; Unit }
        if (secret) Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Open History", onClick = openHistory).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Continue Reading", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF9B9EA6), modifier = Modifier.size(24.dp))
        } else {
            var styles by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open History", onClick = openHistory), verticalAlignment = Alignment.CenterVertically) {
                    Text("Continue Reading", color = eu.kanade.presentation.components.MugiGlass.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = eu.kanade.presentation.components.MugiGlass.soft, modifier = Modifier.padding(start = 3.dp).size(26.dp))
                }
                Spacer(Modifier.weight(1f))
                MugiStyleButton { styles = true }
            }
            if (styles) MugiStyleSheet(entries.take(4).map { it.cover }) { styles = false }
            MugiContinueStyles(
                entries, pager, enabled,
                ContinueActions(
                    chapter = { continueChapter(it, picked[it.mangaId]) }, picked = picked, fresh = freshFor, resume = onResume, chapters = onChapters, sources = onSources, info = onInfo,
                    // the same preview as the dial's; a book that isn't on this shelf has none
                    preview = { e -> MugiWheel.books.value.indexOfFirst { it.id == e.mangaId }.takeIf { it >= 0 }?.let { at -> { MugiWheel.show(at, e.mangaId) } } },
                ),
            )
        }
        if (secret) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val page = if (entries.size == 1) minOf(maxWidth - 24.dp, 460.dp) else minOf(maxWidth - 56.dp, 460.dp)
            HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(page), contentPadding = PaddingValues(horizontal = 12.dp), pageSpacing = 10.dp,
                userScrollEnabled = enabled, key = { entries[it].mangaId }, verticalAlignment = Alignment.Top, beyondViewportPageCount = 1,
            ) { i ->
                val e = entries[i]
                ContinueCard(e, secret, picked[e.mangaId], { onResume(e) }, { onChapters(e) }, { onSources(e) }, { onInfo(e) })
            }
        }
    }
}

private fun continueChapter(e: ContinueEntry, picked: PickedChapter?): String {
    val number = MugiReadingChoice.numberLabel(e.chapterNumber)
    return when {
        picked != null -> MugiReadingChoice.numberLabel(picked.number)?.let { "Chapter $it" } ?: picked.name
        number != null && e.total > 0 -> "Chapter $number of ${e.total}"
        number != null -> "Chapter $number"
        e.total > 0 -> "${e.read} of ${e.total} read"
        else -> "Chapters"
    }
}

@Composable
private fun ContinueCard(
    e: ContinueEntry,
    secret: Boolean,
    picked: PickedChapter?,
    onResume: () -> Unit,
    onChapters: () -> Unit,
    onSources: () -> Unit,
    onInfo: () -> Unit,
) {
    val tint = rememberCoverTint(e.cover)
    // dark enough that white words always read; gray while the cover loads or has no colour
    val from = tint?.bookCard ?: if (secret) Color(0xFF4A1C24) else Color(0xFF2C2D31)
    val to = tint?.bookCardEnd ?: if (secret) Color(0xFF2E1217) else Color(0xFF1F2023)
    val sourceName = remember(e.sourceId) { runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source") }
    val chapter = continueChapter(e, picked)
    val progress = if (e.total > 0) (e.read.toFloat() / e.total).coerceIn(0f, 1f) else 0f
    val shape = RoundedCornerShape(20.dp)
    val soft = Color(0xD9F5F6F8)
    Row(
        Modifier.fillMaxWidth().height(196.dp).clip(shape).background(Brush.linearGradient(listOf(from, to)))
            .border(1.dp, Color(0x24FFFFFF), shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Change source", onClick = onSources)
                    .semantics { contentDescription = "Source: $sourceName. Change source" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sourceName, color = soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = soft, modifier = Modifier.size(18.dp))
            }
            Text(
                e.title, color = White, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Book details", onClick = onInfo),
            )
            Row(
                Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Choose chapter", onClick = onChapters)
                    .semantics { contentDescription = "$chapter. Choose chapter" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(chapter, color = soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = soft, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x40FFFFFF))
                    .semantics { contentDescription = "${e.read} of ${e.total} chapters read" },
            ) { if (progress > 0f) Box(Modifier.fillMaxWidth(progress.coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(White)) }
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().height(44.dp).clip(Pill).background(mugiMain(eu.kanade.presentation.components.MugiAccent.now))
                    .clickable(role = Role.Button, onClickLabel = "Continue reading ${e.title}", onClick = onResume),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (picked != null) MugiReadingChoice.resumeLabel(picked.number, picked.name) else "Continue",
                    color = Color(0xFF17171A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Box(
            Modifier.fillMaxHeight().aspectRatio(2f / 3f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(12.dp)).background(Color(0x33000000))
                .clickable(role = Role.Button, onClickLabel = "Book details", onClick = onInfo)
                .semantics { contentDescription = "${e.title}, book details" },
        ) {
            coil3.compose.AsyncImage(model = e.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}
