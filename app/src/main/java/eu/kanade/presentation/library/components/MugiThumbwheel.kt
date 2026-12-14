package eu.kanade.presentation.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Thumbwheel position math, kept pure for tests. */
object MugiThumbwheelMath {
    /** Shown only for long pages (shorter ones scroll fine by hand). */
    const val MIN_BOOKS = 30

    /** The book (0-based, in page order) for a finger at [fraction] (0 top … 1 bottom) of the track. */
    fun bookAt(fraction: Float, count: Int): Int =
        if (count <= 0) 0 else (fraction.coerceIn(0f, 1f) * (count - 1) + 0.5f).toInt().coerceIn(0, count - 1)

    /** Where the wheel sits for the first visible book. */
    fun fractionOf(book: Int, count: Int): Float = if (count <= 1) 0f else (book.toFloat() / (count - 1)).coerceIn(0f, 1f)

    /** Grid item index for a book: item 0 is the page's header. */
    fun gridIndex(book: Int): Int = book + 1
}

/**
 * The Library thumbwheel (approved redesign): a slim wheel on the right edge of long pages. It appears while the
 * page scrolls and for a moment after; drag the wheel itself (never the edge around it) to fly through the books,
 * with the title under your finger shown beside it. Off for short pages, while selecting and with no grid yet.
 */
@Composable
internal fun MugiThumbwheel(grid: LazyGridState?, titles: List<String>, accent: Color, modifier: Modifier = Modifier) {
    if (grid == null || titles.size < MugiThumbwheelMath.MIN_BOOKS) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackPx by remember { mutableFloatStateOf(1f) }
    val handlePx = with(LocalDensity.current) { 56.dp.toPx() }

    // shown while the page scrolls, kept 1.5 s after it stops
    LaunchedEffect(grid.isScrollInProgress, dragging) {
        if (grid.isScrollInProgress || dragging) visible = true else { delay(1500); visible = false }
    }
    val firstBook = (grid.firstVisibleItemIndex - 1).coerceAtLeast(0)
    val fraction = if (dragging) dragFraction else MugiThumbwheelMath.fractionOf(firstBook, titles.size)
    val book = MugiThumbwheelMath.bookAt(fraction, titles.size)

    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Box(Modifier.fillMaxHeight().width(150.dp).onSizeChanged { trackPx = (it.height - handlePx).coerceAtLeast(1f) }) {
            val y = (fraction * trackPx).toInt()
            if (dragging) Text(
                titles.getOrNull(book).orEmpty(),
                color = Color(0xFFF5F7FA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.padding(end = 40.dp).widthIn(max = 104.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0xE6151820)).padding(horizontal = 10.dp, vertical = 6.dp),
            )
            // the wheel: only this handle takes the drag
            Box(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.padding(end = 6.dp).size(width = 26.dp, height = 56.dp)
                    .clip(RoundedCornerShape(13.dp)).background(Color(0xCC1B1F27)).border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(13.dp))
                    .semantics { contentDescription = "Thumbwheel: drag to move through ${titles.size} books" }
                    .pointerInput(titles.size, trackPx) {
                        var last = -1
                        detectVerticalDragGestures(
                            onDragStart = { dragging = true; dragFraction = fraction; last = -1 },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, dy ->
                            change.consume()
                            dragFraction = (dragFraction + dy / trackPx).coerceIn(0f, 1f)
                            val b = MugiThumbwheelMath.bookAt(dragFraction, titles.size)
                            if (b != last) {
                                last = b
                                if (b % 10 == 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { runCatching { grid.scrollToItem(MugiThumbwheelMath.gridIndex(b)) } }
                            }
                        }
                    },
            ) {
                // wheel ridges
                Canvas(Modifier.matchParentSize().padding(vertical = 10.dp, horizontal = 7.dp)) {
                    val n = 6
                    for (i in 0 until n) {
                        val yy = size.height * i / (n - 1)
                        drawLine(accent.copy(alpha = 0.6f), Offset(0f, yy), Offset(size.width, yy), strokeWidth = 2f)
                    }
                }
            }
        }
    }
}
