package eu.kanade.presentation.library.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import eu.kanade.presentation.category.visualName
import tachiyomi.domain.category.model.Category
import kotlin.math.abs

/**
 * Infinity Shelf: while you swipe between categories, the books of the outgoing and incoming
 * category travel on a curved orbit (x / depth / slight yaw, almost no fading). At rest every book
 * is exactly in its flat grid spot. Only the books already on screen are moved (the pager composes
 * at most the neighbouring page), with a few multiplications per book per frame in the draw phase.
 */
internal class InfinityShelf(val state: PagerState, val page: Int, val enabled: Boolean)

internal val LocalInfinityShelf = compositionLocalOf<InfinityShelf?> { null }

/**
 * Puts a grid book on the shelf turn: while the whole shelf turns as one drum ([mugiShelfTurn]),
 * each book also turns slightly on its own spine ([bookTurnYaw]), so books rotate instead of just
 * sliding sideways. Flat at rest and with reduced motion; draw-phase only (no recomposition, no
 * image reload), fully opaque (no dark overlay).
 */
@Composable
internal fun Modifier.mugiInfinityShelf(): Modifier {
    val shelf = LocalInfinityShelf.current ?: return this
    if (!shelf.enabled) return this
    val geo = remember { FloatArray(2) { Float.NaN } } // [centre x in the grid, width]
    return this
        .onPlaced { c ->
            geo[0] = c.positionInParent().x + c.size.width / 2f
            geo[1] = c.size.width.toFloat()
        }
        .graphicsLayer {
            val st = shelf.state
            val d = shelf.page - (st.currentPage + st.currentPageOffsetFraction)
            val vw = st.layoutInfo.pageSize.toFloat()
            if (d == 0f || abs(d) >= 0.999f || vw <= 0f || geo[0].isNaN()) {
                rotationY = 0f
                return@graphicsLayer
            }
            val rel = ((geo[0] - vw / 2f) / (vw / 2f)).coerceIn(-1f, 1f)
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
            rotationY = bookTurnYaw(d, rel)
            cameraDistance = 12f * density
        }
}

/**
 * Signature shelf turn: the page (the whole collection) rotates on Y around its inner edge and
 * eases back a little as it leaves; the incoming one comes in the same way at the same time.
 * Only while the pager is moving; exactly flat at rest.
 */
internal fun Modifier.mugiShelfTurn(state: PagerState, page: Int, reduce: Boolean): Modifier =
    if (reduce) this else graphicsLayer {
        // the whole shelf turns as one collection round a curve (see mugiCurvedTurn), always
        // fully opaque; the pager moves it across, so outgoing and incoming turn on one progress
        val d = (page - (state.currentPage + state.currentPageOffsetFraction)).coerceIn(-1f, 1f)
        // at rest (and for the neighbours waiting fully off screen) no 3D transform at all
        if (d == 0f || kotlin.math.abs(d) >= 0.999f) return@graphicsLayer
        mugiCurvedTurn(d, size.width)
    }

/**
 * One step of the curved turn: the outgoing and incoming shelves stay joined along their shared edge,
 * like two faces of one drum, so no empty gap opens between them. Each face turns away (up to 34°,
 * close camera) and sinks back a little around that joined edge; the pager does the moving. Fully
 * opaque. Shared by the shelf and Continue Reading so both turn on one progress.
 */
internal fun androidx.compose.ui.graphics.GraphicsLayerScope.mugiCurvedTurn(d: Float, width: Float) {
    val a = d * (Math.PI.toFloat() / 2f)
    // pivot on the edge this face shares with its neighbour: incoming (d > 0) its left edge, outgoing its right
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (d > 0f) 0f else 1f, 0.5f)
    rotationY = 34f * d
    cameraDistance = 9f * density
    val s = 1f - 0.08f * (1f - kotlin.math.cos(a))
    scaleX = s
    scaleY = s
}

/** One turn speed for every category change (swipe release, rail tap, picker): 360 ms. */
internal val MugiShelfTurnSpec: androidx.compose.animation.core.AnimationSpec<Float> =
    androidx.compose.animation.core.tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing)

/**
 * Horizon category rail: the selected category centred (larger, brighter, with a small caret), the
 * neighbours muted on each side, and short tapered lines with a tiny compass star underneath. The
 * names follow your finger and move with the shelf (one shared position: the library pager). Tap
 * the centre for the full category picker; tap a neighbour to go there.
 */
@Composable
internal fun MugiHorizon(
    categories: List<Category>,
    pagerState: PagerState,
    secret: Boolean,
    enabled: Boolean,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    // Modern: the selected category's book count, under the horizon
    count: Int? = null,
) {
    if (categories.isEmpty()) return
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val accent = MugiLibraryAccent.of(modern, secret)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val ctx = LocalContext.current
    val reduce = remember { mugiReduceMotion(ctx) }
    // a subtle tick when a category is committed (not while swiping)
    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.settledPage }.drop(1).collect {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val current = pagerState.currentPage.coerceIn(0, categories.lastIndex)
    val currentName = categories[current].visualName
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Category $currentName, ${current + 1} of ${categories.size}"
                customActions = listOf(
                    CustomAccessibilityAction("Next category") {
                        if (current < categories.lastIndex) scope.launch { pagerState.animateScrollToPage(current + 1, animationSpec = MugiShelfTurnSpec) }; true
                    },
                    CustomAccessibilityAction("Previous category") {
                        if (current > 0) scope.launch { pagerState.animateScrollToPage(current - 1, animationSpec = MugiShelfTurnSpec) }; true
                    },
                )
            },
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        // distance between neighbouring names: a third of the rail (wide screens cap it)
        val spacingPx = with(density) { minOf(maxWidth * 0.34f, 220.dp).toPx() }
        // the centre name gets room for two-word names ("Light Novel" + the picker arrow); the
        // neighbours stay narrower so nothing overlaps
        val labelMax = minOf(maxWidth * 0.28f, 200.dp)
        val centerMax = minOf(maxWidth * 0.5f, 280.dp)
        fun pagePx() = (pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing).toFloat().coerceAtLeast(1f)
        val drag = rememberDraggableState { dx ->
            // names move exactly with the finger; the shelf moves the same fraction of a category
            val categoriesDelta = (if (rtl) dx else -dx) / spacingPx
            pagerState.dispatchRawDelta(categoriesDelta * pagePx())
        }
        Column(
            Modifier
                .fillMaxWidth()
                .draggable(
                    drag,
                    Orientation.Horizontal,
                    enabled = enabled && categories.size > 1,
                    onDragStopped = { v ->
                        val pos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                        val catsPerSec = (if (rtl) v else -v) / spacingPx
                        pagerState.animateScrollToPage(snapTarget(pos, catsPerSec, categories.size), animationSpec = MugiShelfTurnSpec)
                    },
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(if (modern) 46.dp else 52.dp), contentAlignment = Alignment.Center) {
                val lo = (current - 2).coerceAtLeast(0)
                val hi = (current + 2).coerceAtMost(categories.lastIndex)
                for (i in lo..hi) {
                    val c = categories[i]
                    androidx.compose.runtime.key(c.id) {
                        val isCenter = i == current
                        Row(
                            Modifier
                                .widthIn(max = if (isCenter) centerMax else labelMax)
                                .graphicsLayer {
                                    val d = i - (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                    val (scale, a) = horizonLabel(d)
                                    translationX = d * spacingPx * (if (rtl) -1f else 1f)
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = a
                                }
                                .heightIn(min = if (modern) 46.dp else 48.dp)
                                .clickable(
                                    enabled = enabled,
                                    role = Role.Button,
                                    onClickLabel = if (isCenter) "Choose category" else "Go to ${c.visualName}",
                                ) {
                                    if (isCenter) onOpenPicker() else scope.launch { pagerState.animateScrollToPage(i, animationSpec = MugiShelfTurnSpec) }
                                }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                c.visualName,
                                color = if (isCenter) (if (modern) Color(0xFFF5F7FA) else Color(0xFFF4E5C7)) else (if (modern) Color(0xFFB9BEC9) else Color(0xFFC8B48A)),
                                fontFamily = if (modern) null else eu.kanade.presentation.components.MugiCinzel,
                                fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isCenter) {
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = if (modern) Color(0xFFF5F7FA) else Color(0xFFF4E5C7), modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
            if (modern) {
                // Modern (approved ref 01): a thin curved horizon under the centre name, brightest in
                // the middle with a small light at its crest, then the book count
                Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    val frac = if (reduce) 0f else pagerState.currentPageOffsetFraction
                    val stretch = horizonStretch(frac)
                    val cx = size.width / 2f
                    val reach = minOf(size.width * 0.34f, 240.dp.toPx()) * stretch
                    val top = 3.dp.toPx()
                    val dip = 9.dp.toPx()
                    val path = Path().apply {
                        moveTo(cx - reach, top + dip)
                        quadraticTo(cx, top - dip * 0.9f, cx + reach, top + dip)
                    }
                    drawPath(
                        path,
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            0f to Color.Transparent, 0.5f to accent, 1f to Color.Transparent,
                            startX = cx - reach, endX = cx + reach,
                        ),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                    val crestY = top + dip * 0.05f
                    drawCircle(accent.copy(alpha = 0.30f), radius = 4.5.dp.toPx(), center = Offset(cx, crestY))
                    drawCircle(accent, radius = 2.dp.toPx(), center = Offset(cx, crestY))
                }
                if (count != null) {
                    Text(
                        "$count",
                        color = accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
                        modifier = Modifier.semantics { contentDescription = if (count == 1) "1 book" else "$count books" },
                    )
                }
                return@Column
            }
            // short tapered lines with a tiny compass star under the centre (no full-width underline)
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val frac = if (reduce) 0f else pagerState.currentPageOffsetFraction
                val stretch = horizonStretch(frac)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val k = size.height / 18f
                val reach = minOf(widthPx * 0.2f, 64.dp.toPx()) * stretch
                val gap = 8f * k
                val half = 1.5f * k
                // left line: thin at the far end, thicker near the star
                drawPath(Path().apply { moveTo(cx - gap - reach, cy); lineTo(cx - gap - 4f * k, cy - half); lineTo(cx - gap, cy); lineTo(cx - gap - 4f * k, cy + half); close() }, accent)
                drawPath(Path().apply { moveTo(cx + gap + reach, cy); lineTo(cx + gap + 4f * k, cy - half); lineTo(cx + gap, cy); lineTo(cx + gap + 4f * k, cy + half); close() }, accent)
                // four-point star (from the approved Horizon reference)
                val r = 9f * k
                val w = 2f * k
                drawPath(
                    Path().apply {
                        moveTo(cx, cy - r); lineTo(cx + w, cy - w); lineTo(cx + r * 0.9f, cy); lineTo(cx + w, cy + w)
                        lineTo(cx, cy + r); lineTo(cx - w, cy + w); lineTo(cx - r * 0.9f, cy); lineTo(cx - w, cy - w); close()
                    },
                    accent,
                )
            }
        }
    }
}


/**
 * The library's category area, in the approved order: Horizon rail, then the country / origin
 * chips, then the book and unread counts with the Sort button. Counts, chips and sort belong to the
 * committed (settled) category, so they change once, together, when a swipe lands.
 */
@Composable
internal fun MugiLibraryCategorySection(
    categories: List<Category>,
    pagerState: PagerState,
    itemsFor: (Category) -> List<eu.kanade.tachiyomi.ui.library.LibraryItem>,
    chipItemsFor: (Category) -> List<eu.kanade.tachiyomi.ui.library.LibraryItem>,
    secret: Boolean,
    enabled: Boolean,
) {
    val scope = rememberCoroutineScope()
    var tree by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    // one source for the whole header: the category the rail centres (the nearest page while it
    // turns), so name, count, chips and shelf always change together (never the last settled one)
    val committed = pagerState.currentPage.coerceIn(0, categories.lastIndex)
    val category = categories[committed]
    val goTo: (Int) -> Unit = { i -> scope.launch { pagerState.animateScrollToPage(i.coerceIn(0, categories.lastIndex), animationSpec = MugiShelfTurnSpec) } }
    if (tree) {
        MugiCollectionsPanel(
            categories, pagerState.currentPage.coerceIn(0, categories.lastIndex),
            onPickCategory = goTo,
            onManage = { manage = true },
            onDismiss = { tree = false },
            countFor = { itemsFor(it).size },
        )
    }
    if (manage) FenrirCategoriesDialog(categories = categories, current = category, onDismiss = { manage = false })
    val modernLayout = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val items = itemsFor(category)
    if (modernLayout) {
        // design handoff p.2/p.12: text tabs ("Webtoon 8" on the active one), cyan underline, sort icon at the right;
        // the old Horizon picker (collections tree) opens from a long press on the active tab
        var sorting by remember { mutableStateOf(false) }
        MugiFoldCategoryTabs(
            categories = categories,
            current = committed,
            count = items.size,
            secret = secret,
            enabled = enabled,
            onPick = goTo,
            onOpenPicker = { tree = true },
            onSort = { sorting = true },
            countFor = { itemsFor(it).size },
            newFor = { c -> mugiNewCount(itemsFor(c).map { it.libraryManga }) },
            onManage = { manage = true },
        )
        // (PDF p.11 shows no K/C/J or novel chips under the tabs: removed after the r720 review)
        if (sorting) MugiSortSheet(category, modern = true) { sorting = false }
        return
    }
    MugiHorizon(
        categories = categories,
        pagerState = pagerState,
        secret = secret,
        enabled = enabled,
        onOpenPicker = { tree = true },
        modifier = Modifier.padding(top = if (modernLayout) 0.dp else 4.dp),
        count = if (modernLayout) items.size else null,
    )
    // the chosen collection (e.g. "Light Novels") in small text, only when one is picked
    MugiCollections.label?.let {
        Text(
            it,
            color = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Color(0xFFB9BEC9) else Color(0xFFF4E5C7),
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
    if (modernLayout) {
        // Modern (refs 01 / 09): filters, divider and the current sort on one row; counts under it
        Box(Modifier.fillMaxWidth().animateContentSize(androidx.compose.animation.core.tween(220))) {
            MugiModernFilterRow(category, chipItemsFor(category), books = items.size, unread = items.count { it.unreadCount > 0 }, secret = secret)
        }
        return
    }
    // chips come and go with the category without a jump (the header height eases)
    Box(Modifier.fillMaxWidth().animateContentSize(androidx.compose.animation.core.tween(220))) {
        MugiCountryChips(category, chipItemsFor(category))
    }
    MugiCountSortRow(category, books = items.size, unread = items.count { it.unreadCount > 0 }, secret = secret)
}

/**
 * The gap between category tabs: the tabs that fully fit from the start of the row ([widths] without
 * gaps, at least 2) spread the leftover room evenly between and after them; 0 until measured.
 */
internal fun mugiTabGap(viewport: Int, widths: List<Int>): Int {
    if (viewport <= 0 || widths.isEmpty() || widths.any { it <= 0 }) return 0
    var used = 0
    var fit = 0
    for (w in widths) {
        if (used + w > viewport) break
        used += w; fit++
    }
    if (fit == widths.size) return 0 // everything fits: no stretching
    if (fit < 2) return 0
    return ((viewport - used) / fit).coerceAtMost(viewport / 8)
}

/** Books on a shelf with chapters that came after you last read them (the New rule, no downloads needed). */
internal fun mugiNewCount(books: List<tachiyomi.domain.library.model.LibraryManga>, now: Long = System.currentTimeMillis()): Int =
    books.count { MugiShelf.NEW_CHAPTERS in MugiShelves.shelvesOf(MugiShelves.factsOf(it, 0), now) }

/**
 * Category tabs (owner Dec 17, approved mockup): the selected shelf is a glass pill (cyan; red in Private
 * Library mode), every tab shows its count, a dot marks shelves with new chapters, and the star button at
 * the end (badge = number of shelves) opens every shelf at once. On a narrow screen (Fold outer) the
 * first four tabs always fit: the counts of the other tabs step aside there.
 */
@Composable
internal fun MugiFoldCategoryTabs(
    categories: List<Category>,
    current: Int,
    count: Int,
    secret: Boolean,
    enabled: Boolean,
    onPick: (Int) -> Unit,
    onOpenPicker: () -> Unit,
    onSort: () -> Unit,
    countFor: (Category) -> Int = { 0 },
    newFor: (Category) -> Int = { 0 },
    onManage: () -> Unit = {},
) {
    if (categories.isEmpty()) return
    val accent = if (secret) Color(0xFFFF797D) else Color(0xFF19F4FF)
    val muted = Color(0xFFB5C5D4)
    val dim = Color(0xFF6B7385)
    val scroll = androidx.compose.foundation.rememberScrollState()
    var shelvesOpen by remember { mutableStateOf(false) }
    val pillFill = if (secret) {
        androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x995A1622), Color(0xCC1A0207)))
    } else {
        androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x8C16405A), Color(0xBF02101A)))
    }
    val pillRim = if (secret) Color(0x4DFF9AA4) else Color(0x47B4DFFF)
    val pill = androidx.compose.foundation.shape.RoundedCornerShape(50)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Fold outer and phones: compact tabs (counts only on the selected one) so the first four fit
        val narrow = maxWidth < 440.dp
        val tabPad = if (narrow) 8.dp else 12.dp
        val nameSize = if (narrow) 13.5.sp else 15.sp
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp).heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val viewport = remember { androidx.compose.runtime.mutableIntStateOf(0) }
            // owner Dec 17: the tabs that fully fit share the row's spare room as even gaps, so there's no
            // empty stretch before the star where a hidden tab waits (widths are the tabs' own, without gaps)
            val tabWidths = remember(categories.size) { androidx.compose.runtime.mutableStateListOf(*Array(categories.size) { 0 }) }
            val padPx = with(LocalDensity.current) { 4.dp.roundToPx() }
            val gapPx by remember(categories.size, padPx) {
                androidx.compose.runtime.derivedStateOf {
                    mugiTabGap(viewport.intValue - padPx, tabWidths.toList())
                }
            }
            // owner design 39362: the shelf tabs sit in the island's glass rail, the current one underlined
            Box(
                Modifier.weight(1f).height(50.dp).padding(end = 6.dp)
                    .mugiIslandBubble(pill, secret).clip(pill),
                contentAlignment = Alignment.CenterStart,
            ) {
            Row(
                Modifier.fillMaxWidth()
                    // the row's visible width, so a tab that doesn't fully fit stays hidden until you slide to it
                    .onSizeChanged { viewport.intValue = it.width }
                    .horizontalScroll(scroll)
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                categories.forEachIndexed { i, c ->
                    if (i > 0 && gapPx > 0) Spacer(Modifier.size(width = with(LocalDensity.current) { gapPx.toDp() }, height = 1.dp))
                    val on = i == current
                    val name = c.visualName
                    val n = if (on) count else countFor(c)
                    val fresh = newFor(c)
                    val tabX = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                    val tabW = remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    // a hidden (partly fitting) tab can't be tapped by accident; slide to it first
                    val tappable by remember {
                        androidx.compose.runtime.derivedStateOf {
                            val vw = viewport.intValue
                            val left = tabX.floatValue - scroll.value
                            vw == 0 || tabW.intValue == 0 || (left >= -tabW.intValue * 0.25f && left + tabW.intValue * 0.75f <= vw)
                        }
                    }
                    Box(
                        Modifier
                            .onPlaced {
                                tabX.floatValue = it.positionInParent().x; tabW.intValue = it.size.width
                                if (i < tabWidths.size && tabWidths[i] != it.size.width) tabWidths[i] = it.size.width
                            }
                            // owner Dec 17: never a half-cut tab (the "C" of Comics): a tab that only partly
                            // fits stays hidden and fades in as you slide the row to it (either edge)
                            .graphicsLayer {
                                val vw = viewport.intValue.toFloat()
                                if (vw > 0f && size.width > 0f) {
                                    val left = tabX.floatValue - scroll.value
                                    val right = left + size.width
                                    val shown = (minOf(right, vw) - maxOf(left, 0f)) / size.width
                                    alpha = ((shown - 0.75f) / 0.25f).coerceIn(0f, 1f)
                                }
                            }
                            .heightIn(min = 44.dp)
                            .pointerInput(enabled, i, on, tappable) {
                                detectTapGestures(
                                    onTap = { if (enabled && tappable) onPick(i) },
                                    onLongPress = { if (enabled && on && tappable) onOpenPicker() },
                                )
                            }
                            .semantics {
                                this.contentDescription = buildString {
                                    append("$name, $n books")
                                    if (fresh > 0) append(", $fresh with new chapters")
                                    if (on) append(", selected")
                                }
                                this.role = Role.Tab
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier
                                .then(
                                    if (on) {
                                        // owner design 39362: an accent underline under the current tab (no pill)
                                        Modifier.drawWithContent {
                                            drawContent()
                                            val w = 26.dp.toPx(); val h = 3.dp.toPx()
                                            drawRoundRect(
                                                accent, topLeft = Offset((size.width - w) / 2f, size.height - h),
                                                size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h),
                                            )
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = tabPad, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name,
                                color = if (on) Color.White else muted,
                                fontSize = nameSize, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1, softWrap = false,
                            )
                            if (on || !narrow) Text(
                                " $n",
                                color = if (on) accent else dim,
                                fontSize = if (narrow) 11.5.sp else 12.5.sp, fontWeight = FontWeight.Medium,
                                maxLines = 1, softWrap = false,
                            )
                        }
                        if (fresh > 0) Box(
                            Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 2.dp).size(6.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape).background(accent),
                        )
                    }
                }
                Spacer(Modifier.size(width = 6.dp, height = 1.dp))
            }
            }
            MugiShelvesStar(total = categories.size, secret = secret, onClick = { if (enabled) shelvesOpen = true }, onLongClick = { if (enabled) onSort() })
        }
    }
    if (shelvesOpen) MugiShelvesPanel(
        categories = categories,
        current = current,
        secret = secret,
        countFor = { c -> if (categories.indexOf(c) == current) count else countFor(c) },
        newFor = newFor,
        onPick = { i -> shelvesOpen = false; onPick(i) },
        onSort = { shelvesOpen = false; onSort() },
        onEdit = { shelvesOpen = false; onManage() },
        onDismiss = { shelvesOpen = false },
    )
    // keep the active tab in view when the category changes by swipe
    val density = LocalDensity.current
    LaunchedEffect(current) {
        if (scroll.maxValue > 0) {
            val approx = with(density) { ((current - 1).coerceAtLeast(0) * 90).dp.toPx() }.toInt()
            scroll.animateScrollTo(approx.coerceIn(0, scroll.maxValue))
        }
    }
}

/** The star button (owner pick D): the wheel dock's star in a glowing glass circle; badge = number of shelves. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MugiShelvesStar(total: Int, secret: Boolean, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    val accent = if (secret) Color(0xFFFF797D) else Color(0xFF19F4FF)
    val core = if (secret) Color(0x40FF4D66) else Color(0x4019F4FF)
    val circle = androidx.compose.foundation.shape.CircleShape
    Box(
        Modifier.size(48.dp)
            // tap: every shelf; long-press: sort this shelf straight away (owner Dec 17)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "All shelves",
                onLongClickLabel = "Sort books",
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = "All shelves, $total. Long-press to sort" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp)
                .drawWithContent {
                    drawCircle(accent.copy(alpha = 0.22f), radius = size.minDimension / 2 + 5.dp.toPx())
                    drawContent()
                }
                .clip(circle)
                .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(core, Color(0xE602101A))))
                .border(1.dp, accent.copy(alpha = 0.55f), circle),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(18.dp)) {
                val w = size.width; val h = size.height
                val path = Path().apply {
                    moveTo(w / 2, 0f)
                    lineTo(w * 0.59f, h * 0.41f); lineTo(w, h / 2); lineTo(w * 0.59f, h * 0.59f)
                    lineTo(w / 2, h); lineTo(w * 0.41f, h * 0.59f); lineTo(0f, h / 2); lineTo(w * 0.41f, h * 0.41f)
                    close()
                }
                drawPath(path, accent)
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(accent).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("$total", color = if (secret) Color(0xFF2A0508) else Color(0xFF06222E), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/**
 * Every shelf at once (approved mockup): search when there are many, the first four (the ones always
 * shown in the row) as Pinned, then all the others; each card shows its book count and new chapters.
 * Sort opens the shelf's sort; Edit opens shelf management (rename, reorder, hide).
 */
@Composable
private fun MugiShelvesPanel(
    categories: List<Category>,
    current: Int,
    secret: Boolean,
    countFor: (Category) -> Int,
    newFor: (Category) -> Int,
    onPick: (Int) -> Unit,
    onSort: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = if (secret) Color(0xFFFF797D) else Color(0xFF19F4FF)
    val text = Color(0xFFF5F7FA)
    val muted = Color(0xFF8A93A6)
    var query by remember { mutableStateOf("") }
    val sheet = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeightCompat()
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            BoxWithConstraints(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp)) {
                val cols = if (maxWidth < 420.dp) 2 else 3
                Column(
                    Modifier.fillMaxWidth()
                        .clip(sheet)
                        .background(
                            if (secret) {
                                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF82A0D14), Color(0xFA12060A)))
                            } else {
                                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF8101828), Color(0xFA080C14)))
                            },
                        )
                        .border(1.dp, if (secret) Color(0x40FF9AA4) else Color(0x38B4DFFF), sheet)
                        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
                        .padding(16.dp)
                        .heightIn(max = 560.dp)
                        .verticalScrollCompat(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Shelves", color = text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            "Sort", color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onSort).padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                        Text("·", color = muted)
                        Text(
                            "Edit", color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onEdit).padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                    }
                    if (categories.size > 6) {
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.foundation.text.BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = text, fontSize = 15.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .background(Color(0x0DFFFFFF))
                                .border(1.dp, Color(0x14FFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (query.isEmpty()) Text("Find a shelf", color = muted, fontSize = 15.sp)
                                    inner()
                                }
                            },
                        )
                    }
                    val names = categories.map { it.visualName }
                    val indexed = categories.mapIndexed { i, c -> i to c }
                        .filter { (i, _) -> query.isBlank() || names[i].contains(query.trim(), ignoreCase = true) }
                    val pinned = indexed.filter { it.first < 4 }
                    val rest = indexed.filter { it.first >= 4 }
                    @Composable
                    fun section(title: String, list: List<Pair<Int, Category>>) {
                        if (list.isEmpty()) return
                        Text(title, color = muted, fontSize = 12.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp, start = 2.dp))
                        list.chunked(cols).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                row.forEachIndexed { k, (i, c) ->
                                    if (k > 0) Spacer(Modifier.size(width = 8.dp, height = 1.dp))
                                    val on = i == current
                                    val n = countFor(c)
                                    val fresh = newFor(c)
                                    val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                                    Box(
                                        Modifier.weight(1f).heightIn(min = 64.dp).clip(shape)
                                            .background(if (on) accent.copy(alpha = 0.09f) else Color(0x0AFFFFFF))
                                            .border(1.dp, if (on) accent else Color(0x12FFFFFF), shape)
                                            .clickable(role = Role.Button) { onPick(i) }
                                            .semantics { contentDescription = "${names[i]}, $n books" + (if (fresh > 0) ", $fresh new" else "") + (if (on) ", selected" else "") }
                                            .padding(12.dp),
                                    ) {
                                        Column(Modifier.padding(end = 10.dp)) {
                                            Text(names[i], color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (fresh > 0) "$n books · $fresh new" else "$n books",
                                                color = muted, fontSize = 12.5.sp, maxLines = 2,
                                            )
                                        }
                                        if (fresh > 0) Box(
                                            Modifier.align(Alignment.TopEnd).size(7.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape).background(accent),
                                        )
                                    }
                                }
                                repeat(cols - row.size) {
                                    Spacer(Modifier.size(width = 8.dp, height = 1.dp))
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    section("PINNED", pinned)
                    section("ALL SHELVES", rest)
                    if (indexed.isEmpty()) Text("No shelf called \"${query.trim()}\"", color = muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun Modifier.verticalScrollCompat(): Modifier = this.verticalScroll(androidx.compose.foundation.rememberScrollState())

private fun Modifier.fillMaxHeightCompat(): Modifier = this.fillMaxSize()

/**
 * A horizontal swipe from anywhere inside an area. It claims the gesture only once it is clearly
 * sideways (past the touch slop and |dx| > 1.35 |dy|); a vertical drag is left untouched for
 * scrolling, and taps / long-presses on buttons, chips and books below it work as before (nothing
 * is consumed until the swipe is claimed). A gesture already taken by something inside (the
 * Horizon rail, a scrolling chip row, the reading card) is left alone.
 * [onDrag] gets the finger's x movement in px, including the slop travelled before claiming, so
 * the content follows the finger from the point it was touched.
 */
internal fun Modifier.mugiHorizontalSwipe(
    key: Any?,
    enabled: Boolean,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: (velocityX: Float) -> Unit,
): Modifier = if (!enabled) {
    this
} else {
    this.pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            val pointer = down.id
            var tx = 0f
            var ty = 0f
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == pointer } ?: return@awaitEachGesture
                if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                val d = ch.position - ch.previousPosition
                tx += d.x
                ty += d.y
                if (horizontalIntent(tx, ty, slop)) {
                    ch.consume()
                    break
                }
                if (abs(ty) > slop) return@awaitEachGesture
            }
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            onStart()
            onDrag(tx)
            val completed = horizontalDrag(pointer) { c ->
                tracker.addPosition(c.uptimeMillis, c.position)
                onDrag(c.position.x - c.previousPosition.x)
                c.consume()
            }
            onEnd(if (completed) tracker.calculateVelocity().x else 0f)
        }
    }
}
