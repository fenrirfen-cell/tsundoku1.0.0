package eu.kanade.presentation.library.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.drawMugiGlass
import eu.kanade.presentation.components.mugiBookGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.rememberMugiBlur
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.manga.minutesPerChapter
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.roundToInt

/*
 * The regular Library in the glass look (owner-approved Dec 30, "MugiVerse reading side: the new glass look").
 * The Private Library keeps its own pages: nothing here is used for it.
 */

private val Pill = RoundedCornerShape(50)

/** Pure (tested): how many of a book's unread chapters are news, by the same rule as the New shelf. */
internal fun mugiNewOn(book: LibraryManga, now: Long = System.currentTimeMillis()): Int =
    if (MugiShelf.NEW_CHAPTERS in MugiShelves.shelvesOf(MugiShelves.factsOf(book, 0), now)) (book.totalChapters - book.readCount).coerceAtLeast(0L).toInt() else 0

/** Pure (tested): "12 min to catch up", "3 hr to catch up", "All caught up". */
internal fun mugiCatchUp(unread: Long, isNovel: Boolean): String {
    if (unread <= 0) return "All caught up"
    val min = (unread * minutesPerChapter(isNovel)).roundToInt().coerceAtLeast(1)
    return if (min < 60) "$min min to catch up" else "${(min / 60f).roundToInt()} hr to catch up"
}

/** "+ 3 new" on a cover. */
@Composable
internal fun MugiNewTag(count: Int, big: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val letters = with(density) { (if (big) 14.dp else 12.dp).toSp() }
    Box(
        modifier.height(if (big) 28.dp else 22.dp).clip(Pill).background(MugiGlass.New).padding(horizontal = if (big) 11.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text("+ ${if (count > 999) "999" else "$count"} new", color = MugiGlass.OnNew, fontSize = letters, lineHeight = letters * 1.2f, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
}

/** Three shelves fit exactly; slide for the rest. The number is how many books on it have new chapters. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiGlassTabs(
    categories: List<Category>, current: Int, enabled: Boolean, newFor: (Category) -> Int, countFor: (Category) -> Int,
    onPick: (Int) -> Unit, onPicker: () -> Unit, onAll: () -> Unit, onSort: () -> Unit,
) {
    val shown = minOf(3, categories.size)
    val row = rememberLazyListState((current - 1).coerceIn(0, categories.size - shown))
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
        val density = LocalDensity.current
        val width = (maxWidth - 24.dp - 8.dp * (shown - 1)) / shown
        val measurer = rememberTextMeasurer()
        val base = LocalTextStyle.current.copy(letterSpacing = 0.sp)
        val names = categories.map { it.visualName }
        val fresh = categories.map(newFor)
        val room = with(density) { (width - 22.dp).roundToPx() }
        // one size for all of them, the biggest where every name fits
        val size = remember(names, fresh, room, density.fontScale, base) {
            generateSequence(16f) { it - 0.5f }.takeWhile { it >= 11f }.firstOrNull { s ->
                names.indices.all { i ->
                    val text = names[i] + if (fresh[i] > 0) "  ${fresh[i]}" else ""
                    measurer.measure(text, base.copy(fontSize = s.sp, fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false).size.width <= room
                }
            } ?: 11f
        }
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp), state = row, horizontalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start), verticalAlignment = Alignment.CenterVertically,
        ) {
            items(categories.size, key = { categories[it].id }) { i ->
                val on = i == current
                val n = fresh[i]
                Row(
                    Modifier.width(width).height(44.dp).mugiGlass(Pill, on)
                        .combinedClickable(
                            enabled = enabled, role = Role.Tab, onLongClickLabel = if (on) "Shelves by type" else null,
                            onLongClick = if (on) onPicker else null, onClick = { onPick(i) },
                        )
                        .semantics {
                            selected = on
                            contentDescription = "${names[i]}, ${countFor(categories[i])} books" + (if (n > 0) ", $n new" else "")
                        }
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        names[i], color = MugiGlass.ink, fontSize = size.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (n > 0) Text("$n", color = if (on) MugiGlass.ink.copy(alpha = 0.85f) else MugiGlass.soft, fontSize = size.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 7.dp))
                }
            }
            item(key = "all") {
                Box(
                    Modifier.size(44.dp).mugiGlass(CircleShape)
                        .combinedClickable(enabled = enabled, role = Role.Button, onClickLabel = "All shelves", onLongClickLabel = "Sort books", onLongClick = onSort, onClick = onAll)
                        .semantics { contentDescription = "All shelves, ${categories.size}. Long-press to sort" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(20.dp).drawBehind {
                            val w = this.size.width
                            drawPath(
                                Path().apply {
                                    moveTo(w / 2, 0f)
                                    listOf(0.59f to 0.41f, 1f to 0.5f, 0.59f to 0.59f, 0.5f to 1f, 0.41f to 0.59f, 0f to 0.5f, 0.41f to 0.41f).forEach { (x, y) -> lineTo(w * x, w * y) }
                                    close()
                                },
                                MugiGlass.ink,
                            )
                        },
                    )
                }
            }
        }
    }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(current, categories.size) {
        val to = (current - 1).coerceIn(0, categories.size - shown)
        if (first) row.scrollToItem(to) else row.animateScrollToItem(to)
        first = false
    }
}

/** Continue Reading, "Card": the cover on the left, what you need on the right. */
@Composable
internal fun MugiGlassContinueCard(
    e: ContinueEntry, chapter: String, picked: PickedChapter?, fresh: Int,
    onResume: () -> Unit, onChapters: () -> Unit, onSources: () -> Unit, onInfo: () -> Unit, onPreview: (() -> Unit)?,
) {
    val sourceName = remember(e.sourceId) { runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source") }
    val progress = if (e.total > 0) (e.read.toFloat() / e.total).coerceIn(0f, 1f) else 0f
    // each card lies on its own book's colors, so the next one peeks in with other ones
    val blur = rememberMugiBlur(e.cover)
    Row(Modifier.fillMaxWidth().height(207.dp).mugiBookGlass(blur, RoundedCornerShape(26.dp)).padding(start = 13.dp, top = 12.dp, bottom = 12.dp, end = 12.dp)) {
        Box(
            Modifier.width(122.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(Color(0x33000000))
                .clickable(role = Role.Button, onClickLabel = "Book details", onClick = onInfo).semantics { contentDescription = "${e.title}, book details" },
        ) {
            coil3.compose.AsyncImage(model = e.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            if (fresh > 0) MugiNewTag(fresh, big = true, modifier = Modifier.align(Alignment.BottomStart).padding(7.dp))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp)) {
            Text(
                e.title, color = MugiGlass.ink, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Book details", onClick = onInfo),
            )
            Pick(chapter, "Choose chapter", onChapters)
            Pick(sourceName, "Change source", onSources)
            Spacer(Modifier.weight(1f))
            Text(mugiCatchUp((e.total - e.read).toLong(), e.isNovel), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MugiGlassBar(progress, Modifier.padding(top = 5.dp).fillMaxWidth().semantics { contentDescription = "${e.read} of ${e.total} chapters read" })
            Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MugiMainKey(if (picked != null) MugiReadingChoice.resumeLabel(picked.number, picked.name) else "Continue", "Continue reading ${e.title}", Modifier.weight(1f), onClick = onResume)
                if (onPreview != null) Box(
                    Modifier.size(44.dp).mugiGlass(CircleShape).clickable(role = Role.Button, onClickLabel = "Preview", onClick = onPreview).semantics { contentDescription = "Preview ${e.title}" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Visibility, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(21.dp)) }
            }
        }
    }
}

@Composable
private fun Pick(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 30.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = action, onClick = onClick).semantics { contentDescription = "$text. $action" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(start = 3.dp).size(19.dp))
    }
}

@Composable
internal fun MugiGlassBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).clip(CircleShape).background(MugiGlass.track)) {
        if (progress > 0f) Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(MugiGlass.progress))
    }
}

/** The one main button of a card. */
@Composable
internal fun MugiMainKey(text: String, action: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(Pill).background(MugiGlass.main.copy(alpha = if (enabled) 1f else 0.5f)).clickable(enabled = enabled, role = Role.Button, onClickLabel = action, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp)) }
}

/** The shelf's glass panel: its name row belongs to the header, so the grid needs to know how tall that is. */
internal object MugiShelfPanel {
    val rowPx = mutableIntStateOf(0)
}

/** One glass panel under all the books of a shelf, scrolling with them. */
internal fun Modifier.mugiShelfPanel(grid: LazyGridState, headerPx: () -> Int, wheel: Boolean): Modifier = drawBehind {
    val info = grid.layoutInfo
    val seen = info.visibleItemsInfo
    if (seen.isEmpty()) return@drawBehind
    val r = 26.dp.toPx()
    val from = -info.viewportStartOffset
    val first = seen.first()
    val top = if (wheel) 0f else if (first.index == 0) (first.offset.y + headerPx() - MugiShelfPanel.rowPx.intValue).toFloat() else -r * 2
    val books = seen.filter { it.contentType != "fenrir_header_space" && it.contentType != "mugi_min_fill" && it.contentType != "library_load_more" }
    val lastBook = books.maxByOrNull { it.offset.y + it.size.height }
    val more = seen.last().let { it === books.lastOrNull() && it.index < info.totalItemsCount - 1 }
    val bottom = if (lastBook == null) top + MugiShelfPanel.rowPx.intValue + r else if (more) size.height + r * 2 else from + lastBook.offset.y + lastBook.size.height + 10.dp.toPx()
    if (bottom <= 0f || bottom - top < r) return@drawBehind
    val side = 12.dp.toPx()
    clipRect {
        inset(side, top, side, size.height - bottom) { drawMugiGlass(RoundedCornerShape(26.dp)) }
    }
}

/** "All manga 8 ⌄" and "Date added": the top of the shelf's panel. */
@Composable
internal fun MugiGlassShelfRow(category: Category, books: List<LibraryManga>, shown: Int, onQuickSources: () -> Unit) {
    val key = remember(books) { books.sumOf { (it.manga.id * 31 + it.readCount * 7 + it.totalChapters + it.lastRead / 1000).hashCode().toLong() } }
    LaunchedEffect(key) { MugiShelves.members.value = MugiShelves.compute(books) }
    val members by MugiShelves.members
    val picked by MugiShelves.picked
    // a picked shelf that emptied lets go, so the page never sits empty
    LaunchedEffect(members, picked) { if (picked != null && members[picked].isNullOrEmpty()) MugiShelves.picked.value = null }
    DisposableEffect(Unit) { onDispose { MugiShelfPanel.rowPx.intValue = 0 } }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).onSizeChanged { MugiShelfPanel.rowPx.intValue = it.height }) {
        MugiShelfNameRow(category, picked, shown, members, onQuickSources, Modifier.padding(start = 28.dp, end = 20.dp, top = 8.dp, bottom = 2.dp))
    }
}

@Composable
internal fun MugiShelfNameRow(
    category: Category, picked: MugiShelf?, shown: Int, members: Map<MugiShelf, Set<Long>>, onQuickSources: (() -> Unit)?, modifier: Modifier = Modifier,
) {
    var show by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    val sort = mugiCurrentSort(category, false)
    val genre = MugiCollections.genreChip[category.id]
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Choose what to show") { show = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                picked?.label ?: mugiAllOf(category.visualName),
                color = MugiGlass.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            )
            Text("$shown", color = MugiGlass.soft.copy(alpha = 0.8f), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(start = 6.dp).size(21.dp))
        }
        Row(
            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Sort books") { sorting = true }.padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(18.dp))
            Text(genre ?: mugiSortLabel(sort.type), color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (show) MugiShowSheet(category, picked, members, onQuickSources) { show = false }
    if (sorting) MugiSortSheet(category, modern = true) { sorting = false }
}

/** Pure (tested): "All manga", but a name with its own capitals stays the way you wrote it. */
internal fun mugiAllOf(name: String): String = if (name.equals("All", true)) "All books" else "All " + if (name.drop(1).any { it.isUpperCase() }) name else name.lowercase()

/** Which books the shelf shows. */
@Composable
private fun MugiShowSheet(category: Category, picked: MugiShelf?, members: Map<MugiShelf, Set<Long>>, onQuickSources: (() -> Unit)?, onDismiss: () -> Unit) {
    val nav = cafe.adriel.voyager.navigator.LocalNavigator.current
    var more by remember { mutableStateOf(false) }
    fun pick(s: MugiShelf?) { MugiShelves.picked.value = s; onDismiss() }
    MugiGlassSheet(onDismiss) {
        if (more) MugiSheetBack("More filters") { more = false } else MugiSheetTitle("Show")
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!more) {
                MugiSheetRow("All", on = picked == null) { pick(null) }
                val n = members[MugiShelf.NEW_CHAPTERS]?.size ?: 0
                MugiSheetRow("New", count = n, on = picked == MugiShelf.NEW_CHAPTERS, enabled = n > 0) { pick(MugiShelf.NEW_CHAPTERS) }
                MugiRediscoverLink(MugiGlass.ink, glassRow = true)
                MugiSheetRow("For You") { onDismiss(); FenrirReadForYou.show(false) }
                MugiSheetRow("More filters", on = picked != null && picked != MugiShelf.NEW_CHAPTERS, arrow = true) { more = true }
            } else {
                listOf(MugiShelf.READY_OFFLINE, MugiShelf.EXPECTED_SOON, MugiShelf.ALMOST_FINISHED).forEach { s ->
                    val n = members[s]?.size ?: 0
                    MugiSheetRow(s.label, count = n, on = picked == s, enabled = n > 0) { pick(s) }
                }
                if (onQuickSources != null) MugiSheetRow("Sources", arrow = true) { onDismiss(); onQuickSources() }
                MugiSheetRow("Dropped", arrow = true) { onDismiss(); nav?.push(eu.kanade.tachiyomi.ui.library.MugiDroppedScreen()) }
            }
        }
    }
}

@Composable
internal fun MugiSheetRow(text: String, count: Int = 0, on: Boolean = false, enabled: Boolean = true, arrow: Boolean = false, onClick: () -> Unit) {
    val ink = MugiGlass.ink.copy(alpha = if (enabled) 1f else 0.45f)
    Row(
        Modifier.fillMaxWidth().height(54.dp).mugiGlassKey(RoundedCornerShape(16.dp), on).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { selected = on }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (count > 0) Text("$count", color = MugiGlass.soft, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = ink, modifier = Modifier.padding(start = 10.dp).size(20.dp))
        if (arrow && !on) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.padding(start = 8.dp).size(22.dp))
    }
}

/** A sheet in the glass look; it lies over covers, so it brings its own background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiGlassSheet(onDismiss: () -> Unit, scrim: Color = Color(0x66000000), content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Color.Transparent, contentColor = MugiGlass.ink, scrimColor = scrim, shape = shape, dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().mugiGlassSolid(shape).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 20.dp, end = 20.dp, bottom = 22.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 11.dp, bottom = 14.dp).size(width = 44.dp, height = 5.dp).clip(Pill).background(MugiGlass.ink.copy(alpha = 0.6f)))
            content()
        }
    }
}

@Composable
internal fun MugiSheetTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = MugiGlass.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = modifier.semantics { heading() })

@Composable
internal fun MugiSheetBack(text: String, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
        MugiSheetIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
        MugiSheetTitle(text, Modifier.padding(start = 12.dp))
    }
}

@Composable
internal fun MugiSheetIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).mugiGlassKey(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp)) }
}
