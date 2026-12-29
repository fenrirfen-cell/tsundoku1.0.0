package tachiyomi.presentation.core.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * "Return to top" (owner, Dec 27: every long page in the app). A page says how far it's scrolled here; the app's
 * `MugiToTopHost` draws the button. Same rule as Cinema's `MugiToTop`: past a screen and a half, and never while
 * scrolling down. Without a host (the reader, dialogs) nothing happens.
 */
class ToTopHost {
    class Way internal constructor(val go: suspend () -> Unit)

    /** Pages scrolled far down; the newest one has the button. */
    internal val ways = mutableStateListOf<Way>()
    val way: Way? get() = ways.lastOrNull()

    /** Pages with their own round button in that corner: this one sits above it. */
    internal val corners = mutableIntStateOf(0)
    val raised: Boolean get() = corners.intValue > 0

    companion object {
        /**
         * Counts every time the button starts bringing a page to its top: a header that went away comes back on the way
         * up. After it had arrived, the header pushed a page down that already stood still (owner's video, Dec 29).
         */
        val going = kotlinx.coroutines.flow.MutableStateFlow(0)
    }
}

val LocalToTopHost = staticCompositionLocalOf<ToTopHost?> { null }

/** False on pages kept ready beside the one you see (the shelves next to this one). */
val LocalToTopActive = compositionLocalOf { true }

internal fun far(line: Int, offset: Int, lineSizes: List<Int>, screen: Int): Boolean {
    if (screen <= 0 || lineSizes.isEmpty()) return false
    val usual = lineSizes.average().toFloat().coerceAtMost(screen.toFloat())
    return line * usual + offset > screen * 1.5f
}

/** [careful]: switches or Install buttons sit where the button goes, so it only shows after scrolling up. */
@Composable
fun LazyListState.withToTop(careful: Boolean = false): LazyListState {
    WayUp(
        this,
        careful,
        far = { far(firstVisibleItemIndex, firstVisibleItemScrollOffset, layoutInfo.visibleItemsInfo.map { it.size }, layoutInfo.viewportSize.height) },
    ) {
        // from far down: jump close first, so it doesn't race past (and load) every row
        if (firstVisibleItemIndex > 10) scrollToItem(5)
        animateScrollToItem(0)
    }
    return this
}

@Composable
fun LazyGridState.withToTop(careful: Boolean = false): LazyGridState {
    WayUp(
        this,
        careful,
        far = {
            val shown = layoutInfo.visibleItemsInfo
            val across = (shown.maxOfOrNull { it.column } ?: 0) + 1
            far(firstVisibleItemIndex / across, firstVisibleItemScrollOffset, shown.map { it.size.height }, layoutInfo.viewportSize.height)
        },
    ) {
        if (firstVisibleItemIndex > 30) scrollToItem(15)
        animateScrollToItem(0)
    }
    return this
}

@Composable
fun ScrollState.withToTop(careful: Boolean = false): ScrollState {
    WayUp(this, careful, far = { viewportSize > 0 && value > viewportSize * 1.5f }) {
        if (value > viewportSize * 4) scrollTo(viewportSize * 2)
        animateScrollTo(0)
    }
    return this
}

@Composable
fun rememberToTopList(careful: Boolean = false): LazyListState = rememberLazyListState().withToTop(careful)

@Composable
private fun WayUp(state: ScrollableState, careful: Boolean, far: () -> Boolean, go: suspend () -> Unit) {
    val host = LocalToTopHost.current ?: return
    val active = LocalToTopActive.current
    val way = remember(state) { ToTopHost.Way { ToTopHost.going.value += 1; go() } }
    LaunchedEffect(way, host, active) {
        if (!active) {
            host.ways.remove(way)
            return@LaunchedEffect
        }
        snapshotFlow { far() && if (careful) state.lastScrolledBackward else !(state.isScrollInProgress && state.lastScrolledForward) }
            .distinctUntilChanged()
            .collectLatest { show ->
                if (show) {
                    delay(250)
                    if (way !in host.ways) host.ways.add(way)
                } else {
                    host.ways.remove(way)
                }
            }
    }
    DisposableEffect(way, host) { onDispose { host.ways.remove(way) } }
}
