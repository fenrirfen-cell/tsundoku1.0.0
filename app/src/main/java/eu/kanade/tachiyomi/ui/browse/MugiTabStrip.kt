package eu.kanade.tachiyomi.ui.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Where tabs go while one is dragged. Plain numbers, tested. */
internal object MugiTabRule {
    /** The left edge of each tab. */
    fun places(order: List<Long>, widths: Map<Long, Int>, gap: Int): Map<Long, Int> {
        var x = 0
        return order.associateWith { id -> x.also { x += (widths[id] ?: 0) + gap } }
    }

    /**
     * The order when the held tab's left edge is at [x]: it passes a neighbour once it covers half of it, one after the
     * other, so a fast finger passes several and a finger that stays put never makes two tabs trade places back and forth.
     */
    fun order(order: List<Long>, held: Long, x: Float, widths: Map<Long, Int>, gap: Int): List<Long> {
        val now = order.toMutableList()
        val mine = widths[held] ?: return order
        while (true) {
            val i = now.indexOf(held)
            if (i < 0) return order
            val at = places(now, widths, gap)
            val left = now.getOrNull(i - 1)
            val right = now.getOrNull(i + 1)
            if (left != null && x < at.getValue(left) + (widths[left] ?: 0) / 2f) {
                now[i] = left; now[i - 1] = held
            } else if (right != null && x + mine > at.getValue(right) + (widths[right] ?: 0) / 2f) {
                now[i] = right; now[i + 1] = held
            } else {
                return now
            }
        }
    }

    /**
     * Where the strip comes to rest: the nearest of [stops] (a whole tab beside Home). When the [open] tab can be seen
     * whole now, between [from] and [view], it still is afterwards.
     */
    fun rest(scroll: Int, stops: List<Int>, max: Int, open: IntRange?, from: Int, view: Int): Int {
        fun whole(s: Int) = open != null && open.first - s >= from && open.last - s <= view
        val all = stops.map { it.coerceIn(0, max) }
        val good = if (whole(scroll)) all.filter(::whole).ifEmpty { return scroll } else all
        return good.minByOrNull { kotlin.math.abs(it - scroll) } ?: scroll
    }

    /**
     * Pages of [AtOnce] that fill the row exactly, so no tab is ever cut off: short ones get a little more, long names give
     * way first. A page with only one or two keeps their own size.
     */
    fun fit(natural: List<Int>, room: Int, gap: Int): List<Int> = natural.chunked(AtOnce).flatMap { page ->
        val space = room - gap * (page.size - 1)
        val all = page.sum()
        when {
            all <= space && page.size < 3 -> page
            all <= space -> {
                val more = (space - all) / page.size
                page.mapIndexed { i, w -> w + more + if (i == page.lastIndex) space - all - more * page.size else 0 }
            }
            else -> {
                // the widest any of them may be, so that together they fit
                var low = 0
                var high = page.max()
                while (low < high) {
                    val mid = (low + high + 1) / 2
                    if (page.sumOf { minOf(it, mid) } <= space) low = mid else high = mid - 1
                }
                page.map { minOf(it, low) }.let { l -> l.dropLast(1) + (l.last() + space - l.sum()) }
            }
        }
    }

    const val AtOnce = 4

    /** Where the tab in your hand stands: with the finger, inside the strip ([all] wide) and inside what can be seen. */
    fun inView(hand: Float, mine: Int, all: Int, left: Int, right: Int): Float {
        val least = left.toFloat().coerceAtLeast(0f)
        val most = minOf(all - mine, right - mine).toFloat()
        return hand.coerceIn(least, maxOf(least, most))
    }

    /** Where the row has to be so the tab you just put down can be seen whole: its page of four, or as little as it takes. */
    fun show(index: Int, place: Float, mine: Int, scroll: Int, pages: List<Int>?, start: Int, from: Int, view: Int): Int {
        if (index < 0) return scroll
        if (pages != null) return pages.getOrNull(index / AtOnce) ?: scroll
        val left = (start + place).toInt()
        return when {
            left - scroll < from -> (left - from).coerceAtLeast(0)
            left + mine - scroll > view -> left + mine - view
            else -> scroll
        }
    }

    /** The new order written into the full list: the ones that aren't shown here (not working right now) keep their own place. */
    fun merge(all: List<Long>, shown: List<Long>): List<Long> {
        val next = shown.iterator()
        val mine = shown.toSet()
        return all.map { if (it in mine) next.next() else it }
    }
}

/**
 * The tabs you can move (owner, Dec 29: moving one wasn't smooth). Not a lazy list: that one keeps its first item in
 * place when the order changes, so the whole strip jumped. Here every tab slides to its own spot, the one in your hand
 * follows the finger, and nothing is saved until you let go. [from]: what of the strip's left side is covered by Home.
 */
@Composable
internal fun MugiTabStrip(
    ids: List<Long>, scroll: ScrollState, start: Int, from: () -> Int, view: () -> Int, onMoved: (List<Long>) -> Unit,
    /** How wide each tab is, kept by the caller: a new page then starts with every tab in its place. */
    widths: androidx.compose.runtime.snapshots.SnapshotStateMap<Long, Int>, open: Long?,
    gapDp: androidx.compose.ui.unit.Dp = 8.dp,
    /** Where the strip may come to rest instead of beside each tab (pages of four). */
    pages: List<Int>? = null,
    /** On while a tab is in your hand: the row must not be slid by the same finger. */
    holding: androidx.compose.runtime.MutableState<Boolean>,
    tab: @Composable (id: Long, held: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val gap = with(density) { gapDp.roundToPx() }
    val edge = with(density) { 44.dp.toPx() }
    val spots = remember { HashMap<Long, Animatable<Float, *>>() }
    var held by remember { mutableStateOf<Long?>(null) }
    var x by remember { mutableFloatStateOf(0f) }
    // only while moving (and until the saved order has come back)
    var moving by remember { mutableStateOf<List<Long>?>(null) }
    val order = moving?.takeIf { m -> m.size == ids.size && m.toSet() == ids.toSet() } ?: ids
    val latest by rememberUpdatedState(ids)
    val moved by rememberUpdatedState(onMoved)
    LaunchedEffect(ids) { if (held == null) moving = null }

    val startLive by rememberUpdatedState(start)
    val fromLive by rememberUpdatedState(from)
    val viewLive by rememberUpdatedState(view)
    val leavesLive by rememberUpdatedState(pages)
    val side = with(density) { 12.dp.toPx() }
    // where the finger has the tab; the tab itself never leaves the part you can see
    var hand by remember { mutableFloatStateOf(0f) }
    // while a tab is in your hand the row is moved only from here. Left to itself it took the finger over after a moment,
    // and from then on nothing moved any more (owner's video, Dec 30)
    LaunchedEffect(held != null) { holding.value = held != null }

    fun drag(by: Float) {
        val id = held ?: return
        val now = moving ?: return
        val mine = widths[id] ?: 0
        val all = now.sumOf { widths[it] ?: 0 } + gap * (now.size - 1).coerceAtLeast(0)
        hand += by
        x = MugiTabRule.inView(hand, mine, all, scroll.value + fromLive() - startLive, scroll.value + viewLive() - startLive - side.toInt())
        val next = MugiTabRule.order(now, id, x, widths, gap)
        if (next != now) {
            moving = next
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    // near an end: the strip comes along, and the tab stays under the finger
    LaunchedEffect(held) {
        var last = 0L
        while (held != null) {
            val passed = withFrameNanos { t -> (if (last == 0L) 0L else t - last).also { last = t } } / 1_000_000_000f
            val id = held ?: break
            val left = startLive + x - scroll.value - fromLive()
            val right = viewLive() - side - (startLive + x + (widths[id] ?: 0) - scroll.value)
            val fast = with(density) { 520.dp.toPx() } * passed.coerceAtMost(0.05f)
            val want = when {
                left < edge && scroll.value > 0 -> -(edge - left.coerceAtLeast(0f)) / edge * fast
                right < edge && scroll.value < scroll.maxValue -> (edge - right.coerceAtLeast(0f)) / edge * fast
                else -> 0f
            }
            if (want == 0f) continue
            try {
                var went = 0f
                scroll.scroll(androidx.compose.foundation.MutatePriority.PreventUserInput) { went = scrollBy(want) }
                drag(went)
            } catch (e: CancellationException) {
                // something else moved the row: only this step is lost
                currentCoroutineContext().ensureActive()
            }
        }
    }

    val at = MugiTabRule.places(order, widths, gap)
    // stopped with half a tab beside Home: line it up, so the first one is whole
    // (one job that waits: started again on every stop it also stopped its own movement, and could cut off a fling)
    val spotsNow by rememberUpdatedState(at)
    val startNow by rememberUpdatedState(start)
    val openNow by rememberUpdatedState(open)
    val pagesNow by rememberUpdatedState(pages)
    LaunchedEffect(Unit) {
        fun busy() = scroll.isScrollInProgress || held != null
        while (true) {
            snapshotFlow { busy() }.first { !it }
            // until "Home" is done getting shorter or longer
            var was: Int
            do { was = from(); delay(90) } while (was != from() && !busy())
            if (busy()) continue
            val leaves = pagesNow
            if (leaves != null) {
                val to = MugiTabRule.rest(scroll.value, leaves, scroll.maxValue, null, 0, 0)
                try {
                    if (to != scroll.value) scroll.animateScrollTo(to, spring(stiffness = Spring.StiffnessMediumLow))
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    continue
                }
            } else if (scroll.value > 0 && scroll.value < scroll.maxValue) {
                val room = startNow - from()
                val mine = openNow?.let { id -> spotsNow[id]?.let { startNow + it..startNow + it + (widths[id] ?: 0) } }
                val to = MugiTabRule.rest(scroll.value, listOf(0) + spotsNow.values.map { it + room }, scroll.maxValue, mine, from(), view())
                try {
                    if (to != scroll.value) scroll.animateScrollTo(to, spring(stiffness = Spring.StiffnessMediumLow))
                } catch (e: CancellationException) {
                    // a finger took over
                    currentCoroutineContext().ensureActive()
                    continue
                }
            }
            snapshotFlow { busy() }.first { it }
        }
    }
    Layout(
        content = {
            ids.forEach { id ->
                key(id) {
                    Box(
                        Modifier.pointerInput(id) {
                            val done = {
                                val end = moving
                                val spot = spots[id]
                                scope.launch {
                                    // from the hand to its place, then it's one of them again
                                    val to = MugiTabRule.places(end ?: latest, widths, gap)[id]?.toFloat() ?: x
                                    spot?.snapTo(x)
                                    held = null
                                    if (end != null && end != latest) moved(end) else moving = null
                                    // it can't land out of sight: the row goes to where it is now
                                    val now = end ?: latest
                                    val show = MugiTabRule.show(now.indexOf(id), to, widths[id] ?: 0, scroll.value, leavesLive, startLive, fromLive(), viewLive())
                                    if (show != scroll.value) scope.launch { scroll.animateScrollTo(show, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    spot?.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                                Unit
                            }
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    x = spots[id]?.value ?: 0f
                                    hand = x
                                    moving = latest
                                    held = id
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = done, onDragCancel = done,
                            ) { change, by -> change.consume(); drag(by.x) }
                        },
                    ) { tab(id, held == id) }
                }
            }
        },
    ) { measurables, c ->
        val placed = measurables.map { it.measure(Constraints(maxHeight = c.maxHeight)) }
        ids.forEachIndexed { i, id -> if (widths[id] != placed[i].width) widths[id] = placed[i].width }
        layout(placed.sumOf { it.width } + gap * (placed.size - 1).coerceAtLeast(0), placed.maxOfOrNull { it.height } ?: 0) {
            ids.forEachIndexed { i, id ->
                val to = at[id]?.toFloat() ?: 0f
                val spot = spots.getOrPut(id) { Animatable(to) }
                // the one in the hand is drawn over the others
                val left = if (held == id) x else spot.value
                placed[i].placeWithLayer(left.roundToInt(), 0, zIndex = if (held == id) 2f else if (spot.isRunning) 1f else 0f)
            }
        }
    }
    ids.forEach { id ->
        key(id) {
            val to = at[id]?.toFloat() ?: 0f
            val known = widths.size >= ids.size
            LaunchedEffect(to, held == id) {
                val spot = spots[id] ?: return@LaunchedEffect
                if (held == id || spot.targetValue == to) return@LaunchedEffect
                // while you drag they slide; when tabs come in or change their size they're just there
                if (known && moving != null) spot.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow)) else spot.snapTo(to)
            }
        }
    }
}
