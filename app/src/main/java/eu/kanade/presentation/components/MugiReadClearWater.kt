package eu.kanade.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/*
 * Read side of the Clear Water island + Eternal Lens (same art and motion as Watch / Ani-Drama).
 * Swipe up on the lens: Read → Watch; swipe down: Read → Ani-Drama. The tabs roll like a barrel,
 * the amber glass crossfades to the next mode's tint, the needle turns 120° and a small click plays,
 * then the other side opens. Tap the lens for the small Watch · Ani-Drama · Read popover.
 */

private const val ROLL_MS = 280
private const val NEEDLE_SCALE = 0.62f
private val Cycle = listOf(MugiReadMode.WATCH, MugiReadMode.ANI_DRAMA, MugiReadMode.READ)

private val MugiReadMode.clearWaterAccent: Color
    get() = when (this) {
        MugiReadMode.WATCH -> Color(0xFFD53842)
        MugiReadMode.ANI_DRAMA -> Color(0xFF9951DF)
        MugiReadMode.READ -> Color(0xFFD9AE54)
    }

private fun islandRes(m: MugiReadMode) = when (m) {
    MugiReadMode.WATCH -> R.drawable.mugi_island_watch
    MugiReadMode.ANI_DRAMA -> R.drawable.mugi_island_anidrama
    MugiReadMode.READ -> R.drawable.mugi_island_read
}

private fun lensRes(m: MugiReadMode) = when (m) {
    MugiReadMode.WATCH -> R.drawable.mugi_lens_watch
    MugiReadMode.ANI_DRAMA -> R.drawable.mugi_lens_anidrama
    MugiReadMode.READ -> R.drawable.mugi_lens_read
}

/** Draws a pill image as left cap · stretched middle · right cap, so the round ends never distort. */
internal fun DrawScope.drawPillSlices(img: ImageBitmap, alpha: Float = 1f) {
    if (alpha <= 0f) return
    val sw = img.width
    val sh = img.height
    val w = size.width
    val h = size.height
    val capSrc = minOf(sh / 2 + sh / 8, sw / 2 - 1)
    var capDst = (capSrc * (h / sh)).toInt()
    if (capDst * 2 > w) capDst = (w / 2).toInt()
    val hi = h.toInt()
    val wi = w.toInt()
    val fq = FilterQuality.Medium
    drawImage(img, IntOffset(0, 0), IntSize(capSrc, sh), IntOffset(0, 0), IntSize(capDst, hi), alpha = alpha, filterQuality = fq)
    drawImage(img, IntOffset(capSrc, 0), IntSize(sw - 2 * capSrc, sh), IntOffset(capDst, 0), IntSize(max(0, wi - 2 * capDst), hi), alpha = alpha, filterQuality = fq)
    drawImage(img, IntOffset(sw - capSrc, 0), IntSize(capSrc, sh), IntOffset(wi - capDst, 0), IntSize(capDst, hi), alpha = alpha, filterQuality = fq)
}

private fun reduceMotion(context: android.content.Context): Boolean =
    runCatching {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

/**
 * The Read bar: [left] tabs · Eternal Lens · [right] tabs, on the amber Clear Water glass.
 * [onSwitch] opens Watch or Ani-Drama once the roll has landed.
 */
@Composable
fun ClearWaterReadBar(
    popoverOpen: Boolean,
    onPopoverChange: (Boolean) -> Unit,
    onSwitch: (MugiReadMode) -> Unit,
    canEnter: (MugiReadMode) -> Boolean,
    left: @Composable RowScope.() -> Unit,
    right: @Composable RowScope.() -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val switch by rememberUpdatedState(onSwitch)
    var target by remember { mutableStateOf<MugiReadMode?>(null) }
    var dir by remember { mutableStateOf(1) }
    val progress = remember { Animatable(0f) }
    val needle = remember { Animatable(240f) } // Read is the third stop (2 × 120°)

    fun startRoll(d: Int) {
        if (target != null) return
        var i = Cycle.indexOf(MugiReadMode.READ)
        var to: MugiReadMode? = null
        repeat(2) {
            i = (i + d + 3) % 3
            if (to == null && canEnter(Cycle[i])) to = Cycle[i]
        }
        val dest = to ?: return
        onPopoverChange(false)
        scope.launch {
            val reduce = reduceMotion(context)
            dir = d
            target = dest
            progress.snapTo(0f)
            launch { needle.animateTo(needle.value + 120f * d, if (reduce) tween(0) else tween(ROLL_MS, easing = FastOutSlowInEasing)) }
            progress.animateTo(1f, if (reduce) tween(0) else tween(ROLL_MS, easing = FastOutSlowInEasing))
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            switch(dest)
            // the other side is opening; put this bar back on Read for when you come back
            kotlinx.coroutines.delay(900)
            target = null
            progress.snapTo(0f)
            needle.snapTo(240f)
        }
    }

    fun pick(m: MugiReadMode) {
        onPopoverChange(false)
        if (m == MugiReadMode.READ || !canEnter(m)) return
        startRoll(if (m == MugiReadMode.WATCH) 1 else -1)
    }

    val p = progress.value
    val to = target
    val readArt = ImageBitmap.imageResource(R.drawable.mugi_island_read)
    val toArt = ImageBitmap.imageResource(islandRes(to ?: MugiReadMode.READ))
    val rippleColor = (to ?: MugiReadMode.READ).clearWaterAccent
    val lensSize = 72.dp
    Box(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(lensSize + 4.dp), contentAlignment = Alignment.BottomCenter) {
            val h = with(LocalDensity.current) { 64.dp.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .drawBehind {
                        if (to == null) {
                            drawPillSlices(readArt)
                        } else {
                            drawPillSlices(readArt, 1f - p)
                            drawPillSlices(toArt, p)
                            if (!reduceMotion(context) && p in 0.01f..0.99f) {
                                drawCircle(
                                    rippleColor.copy(alpha = 0.28f * (1f - p)),
                                    radius = size.width * 0.55f * p,
                                    center = Offset(size.width / 2, size.height / 2),
                                    style = Stroke(2.dp.toPx()),
                                )
                            }
                        }
                    }
                    .clip(RoundedCornerShape(32.dp)),
            ) {
                // Read's own tabs (existing icons, badges, reselect and long-press stay)
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp).graphicsLayer {
                        if (to != null) {
                            cameraDistance = 12f * density
                            rotationX = 90f * p * dir
                            translationY = -h * 0.5f * p * dir
                            alpha = 1f - p
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) { left() }
                    Spacer(Modifier.width(84.dp))
                    Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) { right() }
                }
                if (to != null) {
                    PreviewRow(
                        to,
                        Modifier.fillMaxSize().graphicsLayer {
                            cameraDistance = 12f * density
                            rotationX = -90f * (1f - p) * dir
                            translationY = h * 0.5f * (1f - p) * dir
                            alpha = p
                        },
                    )
                }
            }
            ReadEternalLens(
                from = MugiReadMode.READ,
                to = to,
                progress = p,
                needleAngle = needle.value,
                onTap = { onPopoverChange(!popoverOpen) },
                onSwipe = ::startRoll,
                modifier = Modifier.align(Alignment.TopCenter).size(lensSize),
            )
            if (popoverOpen) {
                ReadLensPopover(canEnter = canEnter, onPick = ::pick, onDismiss = { onPopoverChange(false) })
            }
        }
    }
}

/** Watch / Ani-Drama tabs, drawn while the bar rolls over to them. */
@Composable
private fun PreviewRow(mode: MugiReadMode, modifier: Modifier) {
    val accent = mode.clearWaterAccent
    val items = listOf(
        "Home" to Icons.Filled.Home,
        "Search" to Icons.Rounded.Search,
        "My List" to Icons.Rounded.Bookmarks,
        "Settings" to Icons.Rounded.Settings,
    )
    Row(modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (label, icon) ->
            if (i == 2) Spacer(Modifier.width(84.dp))
            val tint = if (i == 0) accent else MugiRead.Ivory.copy(alpha = 0.86f)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(23.dp))
                Text(label, color = tint, fontSize = 11.5.sp, fontFamily = FontFamily.Serif, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ReadEternalLens(
    from: MugiReadMode,
    to: MugiReadMode?,
    progress: Float,
    needleAngle: Float,
    onTap: () -> Unit,
    onSwipe: (Int) -> Unit,
    modifier: Modifier,
) {
    val tap by rememberUpdatedState(onTap)
    val swipe by rememberUpdatedState(onSwipe)
    val threshold = with(LocalDensity.current) { 22.dp.toPx() }
    val slop = with(LocalDensity.current) { 10.dp.toPx() }
    Box(
        modifier
            .clip(CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dy = 0f
                    var dx = 0f
                    var fired = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val d = change.positionChange()
                        dy += d.y
                        dx += d.x
                        if (!fired && abs(dy) > threshold && abs(dy) > abs(dx)) {
                            fired = true
                            swipe(if (dy < 0) 1 else -1)
                        }
                        if (fired) change.consume()
                        if (!change.pressed) break
                    }
                    if (!fired && abs(dy) < slop && abs(dx) < slop) tap()
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = "Eternal Lens, Read. Swipe up or down to change mode"
                onClick(label = "Choose mode") { tap(); true }
                customActions = listOf(
                    CustomAccessibilityAction("Next mode") { swipe(1); true },
                    CustomAccessibilityAction("Previous mode") { swipe(-1); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(lensRes(from)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        if (to != null && progress > 0f) {
            Image(painterResource(lensRes(to)), null, Modifier.fillMaxSize().graphicsLayer { alpha = progress }, contentScale = ContentScale.Fit)
        }
        Image(
            painterResource(R.drawable.mugi_lens_needle), null,
            Modifier.fillMaxSize(NEEDLE_SCALE).graphicsLayer { rotationZ = needleAngle },
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun ReadLensPopover(canEnter: (MugiReadMode) -> Boolean, onPick: (MugiReadMode) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val menuArt = ImageBitmap.imageResource(R.drawable.mugi_island_menu)
    val appear = remember { Animatable(if (reduceMotion(context)) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2)
                    .coerceIn(0, max(0, windowSize.width - popupContentSize.width))
                return IntOffset(x, (anchorBounds.top - popupContentSize.height - gap).coerceAtLeast(0))
            }
        }
    }
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Box(
            Modifier
                .graphicsLayer {
                    alpha = appear.value
                    val s = 0.92f + 0.08f * appear.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .drawBehind { drawPillSlices(menuArt) }
                .padding(horizontal = 22.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Cycle.forEach { m ->
                    val selected = m == MugiReadMode.READ
                    val enabled = canEnter(m)
                    Column(
                        Modifier
                            .width(74.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) m.clearWaterAccent.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable(enabled = enabled, role = Role.Button, onClickLabel = m.title) { onPick(m) }
                            .padding(vertical = 6.dp)
                            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(painterResource(m.art), null, Modifier.size(48.dp), contentScale = ContentScale.Fit)
                        Text(
                            m.title, color = if (selected) m.clearWaterAccent else MugiRead.Ivory, fontSize = 12.sp,
                            fontFamily = FontFamily.Serif, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
