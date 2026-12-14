package eu.kanade.presentation.library.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
        )
        // origin / novel-kind chips stay (only shown when a category has more than one kind)
        Box(Modifier.fillMaxWidth().animateContentSize(androidx.compose.animation.core.tween(220))) {
            MugiModernFilterRow(category, chipItemsFor(category), books = items.size, unread = items.count { it.unreadCount > 0 }, secret = secret, chipsOnly = true)
        }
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

/** Design handoff p.2/p.12 category tabs (prototype `.tabs`): Manga · Webtoon 8 · Light Novel · All Books + sort. */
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
) {
    if (categories.isEmpty()) return
    val accent = MugiLibraryAccent.of(true, secret)
    val muted = Color(0xFFB5C5D4)
    val line = Color(0x33B4DFFF)
    val scroll = androidx.compose.foundation.rememberScrollState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            .drawWithContent {
                drawContent()
                drawRect(line, topLeft = Offset(0f, size.height - 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.Bottom) {
            categories.forEachIndexed { i, c ->
                val on = i == current
                val name = c.visualName
                Box(
                    Modifier.heightIn(min = 44.dp)
                        .pointerInput(enabled, i, on) {
                            detectTapGestures(
                                onTap = { if (enabled) onPick(i) },
                                onLongPress = { if (enabled && on) onOpenPicker() },
                            )
                        }
                        .semantics {
                            this.contentDescription = if (on) "$name, $count books, selected" else name
                            this.role = Role.Tab
                        }
                        .drawWithContent {
                            drawContent()
                            if (on) {
                                val h = 3.dp.toPx()
                                // soft glow, then the 3 dp underline (prototype: box-shadow 0 0 7px #18ffff60)
                                drawRoundRect(accent.copy(alpha = 0.25f), topLeft = Offset(0f, size.height - h - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, h + 4.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
                                drawRoundRect(accent, topLeft = Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (on) "$name $count" else name,
                        color = if (on) Color.White else muted,
                        fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, softWrap = false,
                    )
                }
            }
        }
        // sort icon (prototype `sort` path: three shortening lines)
        Box(
            Modifier.size(44.dp).clickable(role = Role.Button, onClickLabel = "Sort books", onClick = onSort)
                .semantics { this.contentDescription = "Sort books" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.Sort, contentDescription = null, tint = Color(0xFFF7FBFF), modifier = Modifier.size(22.dp))
        }
    }
    // keep the active tab in view when the category changes by swipe
    val density = LocalDensity.current
    LaunchedEffect(current) {
        if (scroll.maxValue > 0) {
            val approx = with(density) { (current * 96).dp.toPx() }.toInt()
            scroll.animateScrollTo(approx.coerceIn(0, scroll.maxValue))
        }
    }
}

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
