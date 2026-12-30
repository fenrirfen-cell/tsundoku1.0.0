package eu.kanade.presentation.browse

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.presentation.core.components.ToTopHost

/**
 * Home's name row and tabs go out of the way while you scroll down and come back at the top, by hand or with the up
 * button (owner, Dec 29), like the Library's header. They move with the finger, so the books never jump. The strip
 * behind the clock stays free: nothing is drawn there once the header moves.
 */
internal class MugiFollowTop {
    private var height by mutableIntStateOf(0)
    private var away by mutableFloatStateOf(0f)
    internal var keep by mutableIntStateOf(0)
    private val most get() = (height - keep).coerceAtLeast(0).toFloat()

    /** All of it is there: only then a pull refreshes the page. */
    val whole: Boolean get() = away == 0f

    fun show() { away = 0f }

    suspend fun easeTo(shown: Boolean) {
        val to = if (shown) 0f else most
        if (away != to) animate(away, to, animationSpec = tween(200)) { v, _ -> away = v }
    }

    /** Which way the finger moved it last. */
    private var down = false

    /** How much of a movement the header takes for itself; the page gets the rest. Pure (tested through [step]). */
    private fun take(y: Float): Offset {
        val was = away
        away = step(was, y, most)
        if (y != 0f) down = y < 0f
        return Offset(0f, was - away)
    }

    val connection = object : NestedScrollConnection {
        // down: the header goes first; up: the page first goes back to its top
        override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0f) take(available.y) else Offset.Zero
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y > 0f) take(available.y) else Offset.Zero

        /**
         * Never left half way: it goes on the way you were moving it. (Going back to the nearest end undid a short drag, and
         * at the very top it could stay away however often you pulled.)
         */
        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            settle(away, most, down, available.y)?.let { easeTo(shown = it) }
            return Velocity.Zero
        }
    }

    val modifier: Modifier = Modifier
        .drawWithContent { if (away > 0f) clipRect(top = keep.toFloat()) { this@drawWithContent.drawContent() } else drawContent() }
        .layout { measurable, constraints ->
            val header = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            height = header.height
            val seen = (header.height - away.toInt()).coerceIn(minOf(keep, header.height), header.height)
            layout(header.width, seen) { header.place(0, seen - header.height) }
        }

    companion object {
        /** [away] pixels are out of sight; a finger moves by [y] (down the page = less than 0). */
        internal fun step(away: Float, y: Float, most: Float): Float = (away - y).coerceIn(0f, most)

        /** When the finger is gone: true = show it, false = put it away, null = it's fine. [left] > 0: the page ran into its top. */
        internal fun settle(away: Float, most: Float, down: Boolean, left: Float): Boolean? = when {
            away <= 0f -> null
            left > 0f -> true
            away < most -> !down
            else -> null
        }
    }
}

/** [page]: another one opened starts with its header. */
@Composable
internal fun rememberMugiFollowTop(vararg page: Any?): MugiFollowTop {
    val top = remember { MugiFollowTop() }
    top.keep = WindowInsets.statusBars.getTop(LocalDensity.current)
    LaunchedEffect(*page) { top.show() }
    // the up button moves the page by itself, without a finger the header could follow
    LaunchedEffect(top) {
        var first = true
        ToTopHost.going.collect { if (!first) top.easeTo(shown = true); first = false }
    }
    return top
}

internal val LocalMugiFollowTop = androidx.compose.runtime.compositionLocalOf<MugiFollowTop?> { null }

/** Pull the page down to load it again (owner, Dec 29: nothing on Home could be refreshed that way). The ring goes when [refresh] is done. */
@Composable
internal fun MugiPull(enabled: Boolean = true, refresh: suspend () -> Unit, content: @Composable () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    val top = LocalMugiFollowTop.current
    val whole by remember(top) { androidx.compose.runtime.derivedStateOf { top?.whole ?: true } }
    tachiyomi.presentation.core.components.material.PullRefresh(
        refreshing = busy, enabled = enabled && whole, modifier = Modifier.fillMaxSize(),
        onRefresh = {
            if (!busy) {
                scope.launch {
                    busy = true
                    try {
                        coroutineScope {
                            // long enough to see that it heard you, never longer than a slow site is worth
                            launch { delay(800) }
                            launch { withTimeoutOrNull(25_000) { refresh() } }
                        }
                    } finally {
                        busy = false
                    }
                }
            }
        },
        content = content,
    )
}
