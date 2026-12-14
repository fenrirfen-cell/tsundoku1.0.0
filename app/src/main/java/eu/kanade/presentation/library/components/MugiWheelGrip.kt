package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

/**
 * The Library thumbwheel's shared state (Fold dock in MugiReadClearWater ↔ the Library grid in LibraryContent): the
 * page's grid and books, the preview index while dragging, and jumps (scroll + highlight, never open).
 */
object MugiWheel {
    var grid: LazyGridState? = null
    val books = mutableStateOf<List<Manga>>(emptyList())
    val preview = mutableStateOf<Int?>(null)
    var scope: kotlinx.coroutines.CoroutineScope? = null

    /** The first book in view (grid item 0 is the page header). */
    fun focused(): Int = ((grid?.firstVisibleItemIndex ?: 1) - 1).coerceAtLeast(0)

    fun jump(index: Int) {
        val list = books.value
        if (list.isEmpty()) return
        val i = index.coerceIn(0, list.lastIndex)
        MugiWheelHighlight.id.value = list[i].id
        scope?.launch {
            runCatching { grid?.animateScrollToItem(MugiThumbwheelMath.gridIndex(i)) }
            kotlinx.coroutines.delay(1600)
            if (MugiWheelHighlight.id.value == list[i].id) MugiWheelHighlight.id.value = null
        }
    }
}

/** While the dock's wheel is dragged: three covers turning past + "title · i / n", above the dock. */
@Composable
internal fun MugiWheelPreview(accent: Color, modifier: Modifier = Modifier) {
    val shown = MugiWheel.preview.value ?: return
    val books = MugiWheel.books.value
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            listOf(shown - 1, shown, shown + 1).forEach { i ->
                val m = books.getOrNull(i)
                val front = i == shown
                Box(
                    Modifier
                        .size(width = if (front) 74.dp else 56.dp, height = if (front) 99.dp else 75.dp)
                        .graphicsLayer {
                            rotationY = (i - shown) * 28f
                            alpha = if (m == null) 0f else if (front) 1f else 0.75f
                            cameraDistance = 12f * density
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1B1F27))
                        .then(if (front) Modifier.border(2.dp, accent, RoundedCornerShape(10.dp)) else Modifier),
                ) {
                    if (m != null) AsyncImage(m.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
            }
        }
        Text(
            "${books.getOrNull(shown)?.title.orEmpty()} · ${shown + 1} / ${books.size}",
            color = Color(0xFFF5F7FA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 280.dp).padding(top = 6.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0xE6151820)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** The book the wheel last landed on, briefly highlighted in the grid (id, or null). */
object MugiWheelHighlight {
    val id = mutableStateOf<Long?>(null)
}

/**
 * Library thumbwheel at the island (design handoff p.12): a short glass grip "−  ✦  −" right above the island. Drag it
 * sideways to move through the page's books: three small covers turn past (previous, current, next) with
 * "title · i / n"; letting go scrolls the grid to that book and highlights it, never opens it. The drag starts only on
 * the grip, so the island's own swipe and the compass hold are untouched; the island's compaction is held meanwhile.
 * Shown on pages with at least MugiThumbwheelMath.MIN_BOOKS books.
 */
@Composable
internal fun MugiWheelGrip(grid: LazyGridState?, books: List<Manga>, accent: Color, modifier: Modifier = Modifier) {
    if (grid == null || books.size < MugiThumbwheelMath.MIN_BOOKS) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var pos by remember { mutableFloatStateOf(0f) } // in books, fractional
    var shown by remember { mutableIntStateOf(0) }
    val perBookPx = 18f // a short swipe moves a few books; a long one goes far
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (dragging) {
            // three covers turning past, the current one in front
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                listOf(shown - 1, shown, shown + 1).forEach { i ->
                    val m = books.getOrNull(i)
                    val front = i == shown
                    val frac = pos - shown
                    Box(
                        Modifier
                            .size(width = if (front) 74.dp else 56.dp, height = if (front) 104.dp else 80.dp)
                            .graphicsLayer {
                                rotationY = ((i - shown) * 28f) - frac * 28f
                                alpha = if (m == null) 0f else if (front) 1f else 0.75f
                                cameraDistance = 12f * density
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1B1F27))
                            .then(if (front) Modifier.border(2.dp, accent, RoundedCornerShape(10.dp)) else Modifier),
                    ) {
                        if (m != null) AsyncImage(m.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    }
                }
            }
            Text(
                "${books.getOrNull(shown)?.title.orEmpty()} · ${shown + 1} / ${books.size}",
                color = Color(0xFFF5F7FA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 280.dp).padding(top = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0xE6151820)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        // the grip
        Row(
            Modifier
                .height(30.dp)
                .width(150.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                .then(
                    if (dragging) Modifier.border(1.dp, accent, RoundedCornerShape(15.dp))
                    else Modifier.border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, RoundedCornerShape(15.dp)),
                )
                .semantics { contentDescription = "Thumbwheel: drag sideways to move through ${books.size} books" }
                .pointerInput(books.size) {
                    var last = -1
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragging = true
                            eu.kanade.presentation.components.MugiReadScrollGuard.frozen = true
                            pos = (grid.firstVisibleItemIndex - 1).coerceAtLeast(0).toFloat()
                            shown = pos.toInt(); last = shown
                        },
                        onDragEnd = {
                            dragging = false
                            eu.kanade.presentation.components.MugiReadScrollGuard.frozen = false
                            val target = shown
                            MugiWheelHighlight.id.value = books.getOrNull(target)?.id
                            scope.launch {
                                runCatching { grid.animateScrollToItem(MugiThumbwheelMath.gridIndex(target)) }
                                kotlinx.coroutines.delay(1600)
                                MugiWheelHighlight.id.value = null
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            eu.kanade.presentation.components.MugiReadScrollGuard.frozen = false
                        },
                    ) { change, dx ->
                        change.consume()
                        pos = (pos + dx / perBookPx).coerceIn(0f, (books.size - 1).toFloat())
                        shown = (pos + 0.5f).toInt().coerceIn(0, books.size - 1)
                        if (shown != last) {
                            last = shown
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB9BEC9)))
            Text("✦", color = accent, fontSize = 15.sp)
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB9BEC9)))
        }
    }
}
