package eu.kanade.presentation.components

import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.semantics.stateDescription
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

/** The island's sideways swipe between modes. Off: the round Watch button beside the island switches. */
private const val ReadIslandSwipe = false
private val ReadSideButtonSize = 52.dp
private const val NEEDLE_SCALE = 0.62f
private val Cycle = listOf(MugiReadMode.WATCH, MugiReadMode.ANI_DRAMA, MugiReadMode.READ)

/** Aether: the Cinema side Library returns to (where Cinema was left; Watch by default). */
private fun aetherCinema(): MugiReadMode =
    if (eu.kanade.tachiyomi.EmbeddedHost.aetherCinemaIsAniDrama?.invoke() == true) MugiReadMode.ANI_DRAMA else MugiReadMode.WATCH

/** Modern (clean) style colours, shared with the rest of the app. */
internal object MugiModernRead {
    val Background = Color(0xFF0D0F12)
    val Surface = Color(0xFF191D23)
    val SurfaceHigh = Color(0xFF262A34)
    val Border = Color(0xFF2E323D)
    val Text = Color(0xFFF5F7FA)
    val Muted = Color(0xFFB9BEC9)
}

/**
 * MugiVerse Modern Liquid Glass — the Library's mirror of Cinema's `MugiGlass` (composeApp
 * MugiVerseDesign.kt). Same values, same three treatments; `.github/scripts/glass_parity.py` fails
 * the build if they differ. This build cannot import composeApp, so the material lives in both.
 */
internal object MugiReadGlass {
    // GLASS-TOKENS-BEGIN (kept identical in composeApp MugiGlass)
    /** Body with its reflection: a lit top fading into deep smoke; ~95–97 % opaque so text never fights art. */
    val Smoke: Brush = Brush.verticalGradient(
        0f to Color(0xF2353A45), 0.38f to Color(0xF5222630), 1f to Color(0xF8161920),
    )
    /** Edge: a clear rim, brightest along the top, never neon. */
    val Edge: Brush = Brush.verticalGradient(
        0f to Color(0x6BFFFFFF), 0.4f to Color(0x26FFFFFF), 1f to Color(0x17FFFFFF),
    )
    /** Island body: the same glass, a touch denser so labels stay clear over bright art. */
    val Island: Brush = Brush.verticalGradient(
        0f to Color(0xF7373C47), 0.4f to Color(0xFA22262F), 1f to Color(0xFC121419),
    )
    /** Mode capsule: its own lighter glass and a brighter rim, so it reads against the island. */
    val CapsuleBody: Brush = Brush.verticalGradient(
        0f to Color(0xFF4A505C), 0.5f to Color(0xFF2C313A), 1f to Color(0xFF1E2229),
    )
    val CapsuleRim: Brush = Brush.verticalGradient(
        0f to Color(0x8CFFFFFF), 1f to Color(0x33FFFFFF),
    )
    /** Clear protective rim on posters and covers. */
    val PosterEdge: Brush = Brush.verticalGradient(
        0f to Color(0x80FFFFFF), 0.5f to Color(0x29FFFFFF), 1f to Color(0x47FFFFFF),
    )
    /** Solid-colour slots (Material menus, sheets, dialogs): the glass body's average. */
    val Panel = Color(0xFA1D2028)
    /** Adaptive glass tint over blurred artwork: lets the art's colour through, keeps text crisp. */
    val Tint: Brush = Brush.horizontalGradient(
        0f to Color(0x73101216), 0.55f to Color(0x9E101216), 1f to Color(0xB3101216),
    )
    /** Matching fallback where blur is unavailable (before Android 12): a little denser. */
    val TintNoBlur: Brush = Brush.horizontalGradient(
        0f to Color(0x99101216), 0.55f to Color(0xB8101216), 1f to Color(0xC7101216),
    )
    /** Even tint for cards whose text runs across the art (Atlas franchise cards). */
    val TintEven: Brush = Brush.verticalGradient(
        0f to Color(0x9E101216), 1f to Color(0xB8101216),
    )
    val TintEvenNoBlur: Brush = Brush.verticalGradient(
        0f to Color(0xB8101216), 1f to Color(0xCC101216),
    )
    /** Clear glass cover (owner's glass-cover reference): diagonal rim, inner rim and corner glint stops. */
    val CoverRim = arrayOf(
        0f to Color(0x9EFFFFFF), 0.24f to Color(0x4D7DD3FC), 0.55f to Color(0x29FFFFFF), 0.83f to Color(0x61000000), 1f to Color(0x5CFFFFFF),
    )
    val CoverInner = arrayOf(
        0f to Color(0x33FFFFFF), 0.5f to Color(0x00FFFFFF), 1f to Color(0x42000000),
    )
    val CoverGlint = arrayOf(
        0f to Color(0x24FFFFFF), 1f to Color(0x00FFFFFF),
    )
    /** Frosted glass (Continue cards, featured discovery): lighter and a little clearer than smoke, no blur. */
    val Frost: Brush = Brush.verticalGradient(
        0f to Color(0xD93B4250), 0.45f to Color(0xE0272C36), 1f to Color(0xEB1A1E26),
    )
    /** Frost's soft top light (drawn over the body). */
    val FrostSheen: Brush = Brush.verticalGradient(
        0f to Color(0x1FFFFFFF), 0.35f to Color(0x00FFFFFF),
    )
    /** Island glass (premium smoked): a fully opaque deep body, so nothing behind can show through. */
    val IslandBody: Brush = Brush.verticalGradient(
        0f to Color(0xFF1F232B), 0.45f to Color(0xFF171A20), 1f to Color(0xFF0F1115),
    )
    /** Island top reflection: a soft sheen over the upper part (drawn over the body). */
    val IslandSheen: Brush = Brush.verticalGradient(
        0f to Color(0x17FFFFFF), 0.42f to Color(0x04FFFFFF), 0.55f to Color(0x00FFFFFF),
    )
    /** Island inner shade: the lower part darkens, for thickness. */
    val IslandShade: Brush = Brush.verticalGradient(
        0.55f to Color(0x00000000), 1f to Color(0x59000000),
    )
    /** Island reflective edge: brightest at the top-left, a cool ice turn, dim along the bottom (diagonal). */
    val IslandRim = arrayOf(
        0f to Color(0x8CFFFFFF), 0.22f to Color(0x407DD3FC), 0.5f to Color(0x1FFFFFFF), 0.8f to Color(0x0FFFFFFF), 1f to Color(0x33FFFFFF),
    )
    /** Island inner rim (inset): a dark line along the bottom for a dimensional edge. */
    val IslandInnerRim: Brush = Brush.verticalGradient(
        0f to Color(0x14FFFFFF), 0.5f to Color(0x00000000), 1f to Color(0x66000000),
    )
    /** Restrained ice light around the compass well (top centre). */
    val IslandLensGlow = arrayOf(
        0f to Color(0x2E7DD3FC), 0.6f to Color(0x0D7DD3FC), 1f to Color(0x007DD3FC),
    )
    /** Floating shadow colour under the island. */
    val IslandShadow = Color(0xFF000000)
    // GLASS-TOKENS-END

    val blur: Boolean get() = android.os.Build.VERSION.SDK_INT >= 31

    /**
     * Adaptive glass backdrop: the card's own cached artwork, requested tiny (so it is already soft),
     * blurred where supported, then the tint. Put inside a Box, before the content.
     */
    @Composable
    fun ArtBackdrop(model: Any?, modifier: Modifier = Modifier, even: Boolean = false) {
        if (model != null) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val req = remember(model) { coil3.request.ImageRequest.Builder(ctx).data(model).size(64, 96).build() }
            coil3.compose.AsyncImage(
                model = req, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = modifier.blur(28.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle),
            )
        }
        Box(modifier.background(if (even) { if (blur) TintEven else TintEvenNoBlur } else if (blur) Tint else TintNoBlur))
    }
}

/** Smoked glass on any shape: body with reflection + clear rim (same as Cinema's mugiGlassPanel). */
internal fun Modifier.mugiReadGlassPanel(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.clip(shape).background(MugiReadGlass.Smoke).border(1.dp, MugiReadGlass.Edge, shape)

/** Frosted glass (Continue cards, featured discovery panels): lighter body, soft top light, the same clear rim. */
internal fun Modifier.mugiReadFrostPanel(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.clip(shape).background(MugiReadGlass.Frost).background(MugiReadGlass.FrostSheen).border(1.dp, MugiReadGlass.Edge, shape)

/** Clear protective edge over opaque artwork (same as Cinema's mugiCoverEdge). */
internal fun Modifier.mugiReadCoverEdge(radius: androidx.compose.ui.unit.Dp): Modifier =
    this.drawWithContent {
        drawContent()
        val r = androidx.compose.ui.geometry.CornerRadius(radius.toPx())
        val w = 1.dp.toPx()
        drawRoundRect(MugiReadGlass.PosterEdge, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
        drawLine(Color(0x26FFFFFF), androidx.compose.ui.geometry.Offset(radius.toPx(), w * 2), androidx.compose.ui.geometry.Offset(size.width - radius.toPx(), w * 2), strokeWidth = w)
    }

private val modernStyle: Boolean get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern

internal val MugiReadMode.clearWaterAccent: Color
    get() = if (modernStyle) when (this) {
        MugiReadMode.WATCH -> Color(0xFFE91D42)
        MugiReadMode.ANI_DRAMA -> Color(0xFF9345DB)
        MugiReadMode.READ -> Color(0xFF19F4FF)
    } else when (this) {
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
 * Set while Read's page scrolls or flings; the island ignores swipes that start within half a
 * second of that, so scrolling can never turn into a mode switch.
 */
object MugiReadScrollGuard {
    @Volatile private var last = 0L
    /** The island is compact (scrolled down); held while the thumbwheel is dragged. */
    val compact = androidx.compose.runtime.mutableStateOf(false)
    var frozen = false
    val recentlyScrolled: Boolean get() = android.os.SystemClock.uptimeMillis() - last < 450
    val connection = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
            if (consumed.y != 0f || available.y != 0f) last = android.os.SystemClock.uptimeMillis()
            // design handoff p.12: scrolling down compacts the island, scrolling up restores it
            if (!frozen) { if (consumed.y < -2f) compact.value = true else if (consumed.y > 2f) compact.value = false }
            return Offset.Zero
        }
    }
}

/** A swipe in progress on the Read island: toward [to] ([closed] when nothing is that way). */
private class ReadRoll(val to: MugiReadMode?, val dir: Int, val closed: Boolean)

/**
 * The Read bar: [left] tabs · Eternal Lens · [right] tabs, on the amber Clear Water glass.
 * Swipe anywhere on the island: right goes to Ani-Drama, left goes round to Watch (the modes cycle
 * Watch · Ani-Drama · Read · Watch);
 * the chip above the lens names the destination and it switches when you let go past the line.
 * Tap the lens for the popover (Watch, Ani-Drama). [onSwitch] opens the other side.
 */
@Composable
fun ClearWaterReadBar(
    popoverOpen: Boolean,
    onPopoverChange: (Boolean) -> Unit,
    onSwitch: (MugiReadMode) -> Unit,
    canEnter: (MugiReadMode) -> Boolean,
    left: @Composable RowScope.() -> Unit,
    right: @Composable RowScope.() -> Unit,
    /** Silent Reveal: hold the compass ~1 s (Read library only). */
    holdReveal: Boolean = false,
    onHold: () -> Unit = {},
    /** Shows the round Watch button to the left of the island (the Library's one switch target). */
    sideSwitch: Boolean = true,
    /** Library locked (Modern): the island keeps its normal size and shows "Unlock Library" (handoff Dec 15). */
    lockedUnlock: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val switch by rememberUpdatedState(onSwitch)
    val enter by rememberUpdatedState(canEnter)
    val popOpen by rememberUpdatedState(popoverOpen)
    var roll by remember { mutableStateOf<ReadRoll?>(null) }
    var busy by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val needle = remember { Animatable(240f) } // Read is the third stop (2 × 120°)

    fun tick() = runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    // go to [to]; dir is -1 (back toward Watch) for both other modes
    fun commit(to: MugiReadMode, dir: Int) {
        if (busy) return
        busy = true
        onPopoverChange(false)
        roll = ReadRoll(to, dir, closed = false)
        eu.kanade.tachiyomi.EmbeddedHost.lastSwitchDir = dir
        eu.kanade.tachiyomi.EmbeddedHost.leftReadAt = System.currentTimeMillis()
        scope.launch {
            val reduce = reduceMotion(context)
            launch { needle.animateTo(240f + 120f * dir, if (reduce) tween(0) else tween(400, easing = FastOutSlowInEasing)) }
            progress.animateTo(1f, if (reduce) tween(0) else tween(200, easing = FastOutSlowInEasing))
            tick()
            eu.kanade.tachiyomi.EmbeddedHost.markSwipeHintSeen?.invoke()
            switch(to)
            // the other side is sliding in; put this bar back on Read for when you come back
            kotlinx.coroutines.delay(900)
            roll = null
            progress.snapTo(0f)
            needle.snapTo(240f)
            busy = false
        }
    }

    fun cancel() {
        val r = roll ?: return
        scope.launch {
            launch { needle.animateTo(240f, tween(180)) }
            progress.animateTo(0f, tween(180))
            if (roll === r) roll = null
        }
    }

    fun pick(m: MugiReadMode) {
        onPopoverChange(false)
        if (m == MugiReadMode.READ || !canEnter(m)) return
        commit(m, if (m == MugiReadMode.WATCH) 1 else -1)
    }

    val p = progress.value
    val r = roll
    val to = r?.takeIf { !it.closed }?.to
    val readArt = ImageBitmap.imageResource(R.drawable.mugi_island_read)
    val toArt = ImageBitmap.imageResource(islandRes(to ?: MugiReadMode.READ))
    val lensSize = 72.dp
    val barDensity = LocalDensity.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(barDensity).toFloat()
    val modern = modernStyle
    var hintSeen by remember { mutableStateOf(eu.kanade.tachiyomi.EmbeddedHost.swipeHintSeen?.invoke() ?: true) }
    androidx.compose.foundation.layout.Column(
        Modifier
            .fillMaxWidth()
            // the bar's real height (lens and the phone's own bottom bar included), for page padding
            .onSizeChanged { MugiReadBarSpace.height.value = with(barDensity) { it.height.toDp() } }
            // With the phone's own buttons or taskbar at the bottom, the page shouldn't show through
            // under them: a solid strip behind the system bar, fading up to the middle of the island.
            .drawBehind {
                // design handoff (prototype `.dock:before`): covers and titles fade out behind the Fold dock instead
                // of showing half-visible under the clear glass (38713 @0:02–0:07), with or without a nav bar
                if (modern && sideSwitch) {
                    val bg = MugiModernRead.Background
                    val top = -40.dp.toPx()
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Transparent, 0.41f to bg.copy(alpha = 0.83f), 0.70f to bg, 1f to bg,
                            startY = top, endY = size.height,
                        ),
                        topLeft = Offset(0f, top),
                        size = androidx.compose.ui.geometry.Size(size.width, size.height - top),
                    )
                }
                val nav = navBottomPx
                if (nav > 0f) {
                    val bg = if (modern) MugiModernRead.Background else Color(0xFF140C07)
                    val fadeTop = (size.height - nav - 40.dp.toPx()).coerceAtLeast(0f)
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Transparent, 1f to bg,
                            startY = fadeTop, endY = size.height - nav,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, fadeTop),
                        size = androidx.compose.ui.geometry.Size(size.width, size.height - nav - fadeTop),
                    )
                    drawRect(bg, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - nav), size = androidx.compose.ui.geometry.Size(size.width, nav))
                }
            }
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
    // design handoff (Modern Library): the Fold dock — Watch circle + [− compass +] with the thumbwheel grip;
    // the old tabs leave the island (Browse · Updates · History are in the header, the rest under ⋮)
    if (modern && sideSwitch) {
        val watchTarget = aetherCinema().takeIf { canEnter(it) }
        ReadFoldDock(
            lockedUnlock = lockedUnlock,
            switchEnabled = watchTarget != null && !busy && !popoverOpen,
            onSwitch = { if (watchTarget != null && !busy && enter(watchTarget)) commit(watchTarget, -1) },
            needleAngle = needle.value,
            holdReveal = holdReveal && !busy && !popoverOpen,
            onHold = onHold,
        )
        return@Column
    }
    // (the island swipe is off: the round Watch button switches, so the swipe tip never shows)
    if (ReadIslandSwipe && !hintSeen) {
        androidx.compose.runtime.LaunchedEffect(Unit) { eu.kanade.tachiyomi.EmbeddedHost.countSwipeHint?.invoke() }
        ReadSwipeHint(modern) {
            hintSeen = true
            eu.kanade.tachiyomi.EmbeddedHost.markSwipeHintSeen?.invoke()
        }
        Spacer(Modifier.height(8.dp))
    }
    // the round Watch button to the left of the island: back to the Cinema side last shown (Aether),
    // Watch in Voyage. Tap only; Secret Library locking runs as before (Vault.leaveRead in onSwitch).
    val sideTarget = (if (modern) aetherCinema() else MugiReadMode.WATCH).takeIf { sideSwitch && canEnter(it) }
    // design handoff p.12: compact while scrolling down (visual only: scale toward the Watch button, same touch areas)
    val compactF by androidx.compose.animation.core.animateFloatAsState(
        if (modern && MugiReadScrollGuard.compact.value) 1f else 0f, tween(220), label = "readIslandCompact",
    )
    Row(
        Modifier.fillMaxWidth().graphicsLayer {
            val s = 1f - 0.08f * compactF
            scaleX = s; scaleY = s
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
        },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom,
    ) {
        if (sideTarget != null) {
            ReadModeSideButton(
                label = "Switch to Watch",
                enabled = !busy && !popoverOpen,
                onClick = { if (!busy && enter(sideTarget)) commit(sideTarget, -1) },
                // centred on the 64 dp pill, which sits at the bottom of the 76 dp lens row
                modifier = Modifier.padding(bottom = (64.dp - ReadSideButtonSize) / 2),
            )
            Spacer(Modifier.width(8.dp))
        }
        Box(
            Modifier
                .weight(1f, fill = false)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .height(lensSize + 4.dp)
                // accessible direct switch (works without swiping, e.g. with TalkBack)
                .semantics {
                    customActions = listOf(
                        androidx.compose.ui.semantics.CustomAccessibilityAction("Switch to Cinema") {
                            val c = aetherCinema()
                            if (!busy && enter(c)) { commit(c, if (c == MugiReadMode.WATCH) 1 else -1); true } else false
                        },
                    )
                }
                // swipe left / right anywhere on the island; a tap that barely moves still opens its tab
                .pointerInput(Unit) {
                    val slop = 12.dp.toPx()
                    // a clear, deliberate swipe: about a third of the bar (a drifting tap never counts)
                    val commitPx = maxOf(80.dp.toPx(), size.width * 0.24f)
                    // a quick flick counts sooner (still clearly sideways)
                    val flickPx = 44.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (busy || popOpen || MugiReadScrollGuard.recentlyScrolled) return@awaitEachGesture
                        // the island swipe is off (owner, Dec 13): the round Watch button switches
                        if (!ReadIslandSwipe || eu.kanade.tachiyomi.EmbeddedHost.swipeModes?.invoke() == false) return@awaitEachGesture
                        val full = (size.width * 0.42f).coerceAtLeast(commitPx * 1.6f)
                        var dx = 0f
                        var dy = 0f
                        var dir = 0
                        var target: MugiReadMode? = null
                        var dragging = false
                        var lastTime = down.uptimeMillis
                        var ticked = false
                        while (true) {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastTime = change.uptimeMillis
                            val d = change.positionChange()
                            dx += d.x
                            dy += d.y
                            if (!dragging) {
                                if (abs(dy) > slop * 1.5f && abs(dy) > abs(dx)) break
                                if (abs(dx) > slop && abs(dx) > abs(dy) * 2f) {
                                    dragging = true
                                    dir = if (dx < 0) 1 else -1
                                    // right goes back to Ani-Drama, left goes round to Watch
                                    // (Aether, Modern: a swipe to the right goes back to Cinema; left has
                                    // nowhere to go, so it only bounces — no wraparound)
                                    val modernNow = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
                                    val next = if (modernNow) aetherCinema() else if (dir == -1) MugiReadMode.ANI_DRAMA else MugiReadMode.WATCH
                                    target = next.takeIf { (!modernNow || dir == -1) && enter(it) }
                                    roll = ReadRoll(next, dir, closed = target == null)
                                    onPopoverChange(false)
                                }
                            }
                            // a swipe that turns mostly vertical (or diagonal) is cancelled
                            if (dragging && abs(dy) > abs(dx) * 0.9f) target = null
                            if (dragging) {
                                event.changes.forEach { it.consume() }
                                val along = (-dx * dir).coerceAtLeast(0f)
                                val pp = if (target == null) (along / full * 0.5f).coerceAtMost(0.5f) else (along / full).coerceIn(0f, 1f)
                                scope.launch { progress.snapTo(pp) }
                                if (target != null) {
                                    scope.launch { needle.snapTo(240f + 120f * dir * pp) }
                                    val over = along >= commitPx
                                    if (over && !ticked) { ticked = true; tick() }
                                    if (!over) ticked = false
                                }
                            }
                            if (!change.pressed) break
                        }
                        if (dragging) {
                            val t = target
                            if (t != null && ((-dx * dir) >= commitPx || ((-dx * dir) >= flickPx && lastTime - down.uptimeMillis < 220))) commit(t, dir) else cancel()
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val travel = with(LocalDensity.current) { 120.dp.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .graphicsLayer { if (r != null && r.closed) translationX = -r.dir * p * 30.dp.toPx() }
                    .then(
                        if (modern) {
                            // smoked glass: dark translucent body, a restrained light edge on top (static, no blur)
                            // premium smoked island glass (opaque body, reflection, depth, floating shadow) — same as Cinema
                            Modifier.mugiReadIslandGlass(32.dp)
                        } else Modifier,
                    )
                    .drawBehind {
                        if (modern) return@drawBehind
                        drawPillSlices(readArt)
                        if (to != null && p > 0f && r != null) {
                            // the new colour flows in from the side you're swiping toward, soft edge
                            val w = size.width
                            val edge = w * p
                            val feather = 22.dp.toPx()
                            val bands = 6
                            if (r.dir == 1) {
                                clipRect(left = w - edge, right = w) { drawPillSlices(toArt) }
                                for (i in 1..bands) {
                                    val l = w - edge - feather * i / bands
                                    clipRect(left = l, right = l + feather / bands) { drawPillSlices(toArt, alpha = 1f - i / (bands + 1f)) }
                                }
                            } else {
                                clipRect(left = 0f, right = edge) { drawPillSlices(toArt) }
                                for (i in 1..bands) {
                                    val l = edge + feather * (i - 1) / bands
                                    clipRect(left = l, right = l + feather / bands) { drawPillSlices(toArt, alpha = 1f - i / (bands + 1f)) }
                                }
                            }
                        }
                    }
                    .clip(RoundedCornerShape(32.dp)),
            ) {
                // Read's own tabs (existing icons, badges, reselect and long-press stay)
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp).graphicsLayer {
                        if (to != null) {
                            alpha = (1f - p * 1.3f).coerceIn(0f, 1f)
                            translationX = -r!!.dir * p * travel
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) { left() }
                    Spacer(Modifier.width(84.dp))
                    Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) { right() }
                }
                if (to != null) {
                    // the next mode's tabs slide in with the colour, so the island is never empty
                    PreviewRow(
                        to,
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = ((p - 0.15f) / 0.6f).coerceIn(0f, 1f)
                            translationX = r!!.dir * (1f - p) * travel
                        },
                    )
                }
            }
            ReadEternalLens(
                from = MugiReadMode.READ,
                to = to,
                progress = p,
                needleAngle = needle.value,
                // Aether (Modern): a plain tap does nothing (Atlas is hidden; the round Watch button
                // switches). The hold (Secret Library) is unchanged. Voyage keeps its mode popover.
                onTap = {
                    if (!busy && !eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) onPopoverChange(!popoverOpen)
                },
                onSwipe = { d -> (if (d == -1) MugiReadMode.ANI_DRAMA else MugiReadMode.WATCH).takeIf { canEnter(it) }?.let { commit(it, d) } },
                modifier = Modifier.align(Alignment.TopCenter).size(lensSize),
                holdReveal = holdReveal && !busy && !popoverOpen,
                onHold = onHold,
            )
            // Silent Reveal: the small projected capsule while the phone's prompt checks, and one
            // short ripple after a verified reveal (static with reduced motion)
            val revealReduce = remember { reduceMotion(context) }
            androidx.compose.runtime.DisposableEffect(holdReveal) {
                if (holdReveal) MugiReveal.padHosts.intValue += 1
                onDispose { if (holdReveal) MugiReveal.padHosts.intValue -= 1 }
            }
            MugiRevealRipple(modern, revealReduce, Modifier.align(Alignment.TopCenter).size(lensSize))
            if (holdReveal && MugiReveal.asking.value) {
                val pinPad = MugiReveal.pinEntry.value
                androidx.compose.ui.window.Popup(
                    alignment = Alignment.BottomCenter,
                    offset = androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { (-(lensSize + 8.dp)).roundToPx() }),
                    // the PIN pad takes touches and Back (Back = Cancel); the plain capsule never does
                    onDismissRequest = if (pinPad) ({ MugiReveal.cancelPin() }) else null,
                    properties = androidx.compose.ui.window.PopupProperties(focusable = pinPad, dismissOnBackPress = pinPad, dismissOnClickOutside = false),
                ) {
                    if (pinPad) MugiRevealPinPad(modern = modern) else MugiRevealCapsule(modern = modern, reduce = revealReduce)
                }
            }
            var chipRoll by remember { mutableStateOf<ReadRoll?>(null) }
            if (r != null) chipRoll = r
            androidx.compose.animation.AnimatedVisibility(
                visible = r != null && (p > 0.02f || r.closed),
                enter = androidx.compose.animation.fadeIn(tween(120)) + androidx.compose.animation.scaleIn(tween(120), initialScale = 0.9f),
                exit = androidx.compose.animation.fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.9f),
                modifier = Modifier.align(Alignment.TopCenter).offset(y = (-34).dp),
            ) {
                chipRoll?.let { ReadSwitchChip(it, Modifier) }
            }
            if (popoverOpen) {
                ReadLensPopover(canEnter = canEnter, onPick = ::pick, onDismiss = { onPopoverChange(false) })
            }
        }
    }
    // Modern: the glass mode capsule under the compass (right light = Library); the light slides
    // left with a swipe back to Cinema
    if (modern) {
        val toCinema = r != null && !r.closed && r.dir == -1
        val lit = if (toCinema) (1f - p).coerceIn(0f, 1f) else 1f
        Spacer(Modifier.height(5.dp))
        MugiModeCapsule(lit)
    }
    }
}

/**
 * The round "Watch" button beside the island (Cinema's twin is "Library"). Clear glass like the island's
 * edge: a light transparent tint (no frosted fill), the island's thin reflective rim and a short highlight
 * along the top edge. 52 dp, so the touch target is over 48 dp.
 */
@Composable
private fun ReadModeSideButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rim = remember { Brush.linearGradient(*MugiReadGlass.IslandRim) }
    Box(
        modifier
            .size(ReadSideButtonSize)
            .clip(CircleShape)
            .background(ReadSideButtonTint)
            .border(1.dp, rim, CircleShape)
            .drawBehind {
                // edge highlight: a soft light along the upper rim
                val inset = 1.6.dp.toPx()
                drawArc(
                    Color(0x59FFFFFF), startAngle = 205f, sweepAngle = 80f, useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset),
                    style = Stroke(1.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            androidx.compose.material.icons.Icons.Outlined.Movie, contentDescription = null,
            tint = MugiModernRead.Text.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(24.dp),
        )
    }
}

/** The side button's clear tint: lets the page show through, a little darker toward the bottom. */
private val ReadSideButtonTint = Brush.verticalGradient(0f to Color(0x1FFFFFFF), 0.45f to Color(0x26101216), 1f to Color(0x4D101216))

/** First use only: how to switch worlds. Gone after Got it or the first real switch. */
@Composable
private fun ReadSwipeHint(modern: Boolean, onDismiss: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(if (modern) MugiModernRead.SurfaceHigh else Color(0xF23A2414))
            .border(1.dp, if (modern) MugiModernRead.Border else Color(0xFFD6AF65), shape)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Swipe the navigation bar to switch worlds.",
            color = if (modern) MugiModernRead.Text else MugiRead.Ivory,
            fontFamily = if (modern) null else FontFamily.Serif,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Got it", color = if (modern) Color(0xFF19F4FF) else Color(0xFFF2C14E), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

/** The compact capsule naming where the swipe leads: mode-coloured glass, thin gold trim. */
@Composable
private fun ReadSwitchChip(r: ReadRoll, modifier: Modifier) {
    val name = r.to?.title ?: ""
    val label = when {
        r.closed -> name
        r.dir == 1 -> "‹  $name"
        else -> "$name  ›"
    }
    val glass = if (r.closed || r.to == null) Color(0xCC3A3A40) else r.to.clearWaterAccent.copy(alpha = 0.78f)
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xB3140C06))
            .background(glass)
            .border(0.75.dp, if (modernStyle) MugiModernRead.Border else Color(0xFFD6AF65), RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Text(label, color = MugiRead.Ivory.copy(alpha = if (r.closed) 0.6f else 1f), fontFamily = if (modernStyle) null else FontFamily.Serif, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

/** Watch • Ani-Drama • Read; the lit dot is Read, and the light moves as you swipe. */
@Composable
private fun ReadModeDots(target: MugiReadMode?, progress: Float, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Cycle.forEach { m ->
            val lit = when (m) {
                MugiReadMode.READ -> if (target != null) 1f - progress else 1f
                target -> progress
                else -> 0f
            }
            Box(
                Modifier
                    .size((11f + 3f * lit).dp)
                    .clip(CircleShape)
                    .background(m.clearWaterAccent)
                    .border((1.6f * lit).dp, Color(0xFFF6DA92).copy(alpha = lit), CircleShape),
            )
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
    holdReveal: Boolean = false,
    onHold: () -> Unit = {},
    visual: Modifier? = null,
    /** Read-wheel handoff: the small flat cyan star instead of the round compass face (Fold dock). */
    star: Boolean = false,
) {
    val tap by rememberUpdatedState(onTap)
    val swipe by rememberUpdatedState(onSwipe)
    val hold by rememberUpdatedState(onHold)
    val holdOn by rememberUpdatedState(holdReveal)
    val holdHaptic = LocalHapticFeedback.current
    val holdScope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }
    val revealedNow by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    val threshold = with(LocalDensity.current) { 22.dp.toPx() }
    val slop = with(LocalDensity.current) { 10.dp.toPx() }
    Box(
        // Fold dock (owner, Dec 14 17:56 ET): with [visual], the hold/tap area keeps its full-size position and only
        // the drawn compass moves/shrinks inside it
        (if (visual == null) modifier.clip(CircleShape) else modifier)
            .pointerInput(Unit) {
                // tap: choose a mode (as before). Silent Reveal (Read library only): hold ~480 ms.
                // A drag past the touch slop, an early release or a cancel never counts as a hold,
                // and a hold never also taps; the island's sideways swipe wins once it starts.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!holdOn) {
                        if (waitForUpOrCancellation() != null) tap()
                        return@awaitEachGesture
                    }
                    holdScope.launch { holdProgress.snapTo(0f); holdProgress.animateTo(1f, tween(MugiRevealHoldMs.toInt(), easing = LinearEasing)) }
                    val outcome = withTimeoutOrNull(MugiRevealHoldMs) {
                        var r = "cancel"
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            if (c == null) { r = "cancel"; break }
                            if (!c.pressed) { r = if (c.isConsumed) "cancel" else "up"; break }
                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) { r = "move"; break }
                        }
                        r
                    }
                    holdScope.launch { holdProgress.snapTo(0f) }
                    when (outcome) {
                        "up" -> tap()
                        null -> {
                            // held past the threshold: reveal or conceal, and swallow the release
                            runCatching { holdHaptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                            hold()
                            while (true) {
                                val ev = awaitPointerEvent()
                                ev.changes.forEach { it.consume() }
                                if (ev.changes.none { it.pressed }) break
                            }
                        }
                        else -> Unit
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) "Compass, Library" else "Mode compass, Read. Tap to choose a mode"
                if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) onClick(label = "Choose mode") { tap(); true }
                customActions = listOfNotNull(
                    CustomAccessibilityAction("Next mode") { swipe(1); true },
                    CustomAccessibilityAction("Previous mode") { swipe(-1); true },
                    // the named action for the hold (neutral words, like the capsule)
                    if (holdOn) CustomAccessibilityAction(if (revealedNow) "Lock" else "Verify identity") { hold(); true } else null,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Approved premium compass, drawn as vectors (Voyage antique brass, like the Watch side).
        // Modern, Read locked: the compass takes the approved ice blue (reference 05).
        val readLocked by eu.kanade.tachiyomi.vault.Vault.readLockedFlow.collectAsState()
        val modernLocked = eu.kanade.tachiyomi.EmbeddedHost.modernLook && readLocked
        // Modern: cyan normally, Secret Library crimson while private books show (Voyage keeps its assets)
        val secretRim = eu.kanade.tachiyomi.EmbeddedHost.modernLook && revealedNow
        fun rimFor(m: MugiReadMode) = when {
            secretRim && m == MugiReadMode.READ -> Color(0xFFE35D68)
            modernLocked && m == MugiReadMode.READ -> Color(0xFF19F4FF)
            else -> m.compassRim
        }
        // Silent Reveal emblem: private books showing → the approved skull replaces the dial markings
        // and needle inside the same frame (~180 ms; reduced motion: at once). Hiding drops the books
        // first (same frame), then the compass comes back. Never kept across a restart.
        val modernLook = eu.kanade.tachiyomi.EmbeddedHost.modernLook
        val emblem = androidx.compose.ui.graphics.ImageBitmap.imageResource(
            if (modernLook) R.drawable.mugi_skull_modern else R.drawable.mugi_skull_voyage,
        )
        val emblemContext = LocalContext.current
        val reduceEmblem = remember { reduceMotion(emblemContext) }
        val emblemTarget = if (revealedNow && from == MugiReadMode.READ) 1f else 0f
        val emblemT by androidx.compose.animation.core.animateFloatAsState(
            emblemTarget,
            if (reduceEmblem) androidx.compose.animation.core.snap() else tween(180),
            label = "emblem",
        )
        val emblemShown = emblemT * (1f - progress)
        androidx.compose.foundation.Canvas(
            (if (visual != null) Modifier.then(visual).clip(CircleShape) else Modifier).fillMaxSize().semantics {
                if (emblemTarget == 1f) stateDescription = "Private books showing"
            },
        ) {
            if (star) {
                drawWheelStar(if (secretRim) Color(0xFFFF797D) else Color(0xFF19F4FF), 1f - emblemShown)
            } else {
                drawMugiReadCompass(modern = modernLook, rim = rimFor(from), needleDegrees = needleAngle, toRim = to?.let { rimFor(it) }, rimBlend = progress, interior = 1f - emblemShown)
            }
            drawMugiRevealEmblem(emblem, emblemShown)
            drawRevealHold(holdProgress.value, if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFF19F4FF) else Color(0xFFE4BC77))
        }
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
                .then(
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xF21D2028)).border(1.dp, Color(0xFF2E323D), RoundedCornerShape(24.dp))
                    else Modifier.drawBehind { drawPillSlices(menuArt) },
                )
                .padding(horizontal = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) 12.dp else 22.dp, vertical = 10.dp),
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
                            .background(if (selected && !eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) m.clearWaterAccent.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable(enabled = enabled, role = Role.Button, onClickLabel = m.title) { onPick(m) }
                            .padding(vertical = 6.dp)
                            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) ModernReadModeIcon(m.name, Modifier.size(44.dp))
                        else Image(painterResource(m.art), null, Modifier.size(48.dp), contentScale = ContentScale.Fit)
                        Text(
                            m.title, color = if (selected) m.clearWaterAccent else MugiRead.Ivory, fontSize = 12.sp,
                            fontFamily = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) FontFamily.Default else FontFamily.Serif, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center, maxLines = 1,
                        )
                        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && selected) Box(Modifier.padding(top = 3.dp).width(22.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(m.clearWaterAccent))
                    }
                }
            }
        }
    }
}

/** A Read tab shown dimmed and inert while Read is locked (the island stays, the library doesn't). */
@Composable
fun RowScope.LockedReadTab(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(
        Modifier.weight(1f).semantics { contentDescription = "$label, locked" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = MugiRead.Ivory.copy(alpha = 0.38f), modifier = Modifier.size(23.dp))
        Text(label, color = MugiRead.Ivory.copy(alpha = 0.38f), fontSize = 11.5.sp, fontFamily = FontFamily.Serif, maxLines = 1)
    }
}


/** How tall the Read island bar really is right now (0 until it has been measured). */
object MugiReadBarSpace {
    val height = androidx.compose.runtime.mutableStateOf(0.dp)
}

/**
 * Bottom space a scrolling Library page needs so its last row, counts and controls clear the
 * floating island: the island's measured height (it already includes the phone's navigation bar
 * and the island's own margin) plus a small gap. Before the island has been measured, a safe
 * estimate (104 dp + navigation bar) is used.
 */
@Composable
fun mugiIslandBottomInset(gap: androidx.compose.ui.unit.Dp = 12.dp): androidx.compose.ui.unit.Dp {
    val measured = MugiReadBarSpace.height.value
    if (measured > 0.dp) return measured + gap
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return 104.dp + nav
}


/**
 * Modern mode selector icons (same approved artwork as the Watch side): crimson clapperboard,
 * purple cinematic shrine, golden adventure journal, cyan celestial compass. Original colours,
 * never tinted, 34 dp centred in the slot it is given (layout, labels and underline unchanged).
 */
@Composable
fun ModernReadModeIcon(kind: String, modifier: Modifier = Modifier) {
    val res = when (kind) {
        "WATCH" -> eu.kanade.tachiyomi.R.drawable.mugi_mode_icon_watch
        "ANI_DRAMA" -> eu.kanade.tachiyomi.R.drawable.mugi_mode_icon_ani_drama
        "READ" -> eu.kanade.tachiyomi.R.drawable.mugi_mode_icon_read
        else -> eu.kanade.tachiyomi.R.drawable.mugi_mode_icon_assistant
    }
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(res), contentDescription = null,
            modifier = Modifier.size(34.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        )
    }
}


/** The glass mode capsule (same as Cinema's): ≈50 × 12 dp, left bar = Cinema, right bar = Library. */
@Composable
internal fun MugiModeCapsule(lit: Float) {
    val shown by androidx.compose.animation.core.animateFloatAsState(lit, tween(240, easing = FastOutSlowInEasing), label = "modeCapsule")
    val ice = Color(0xFF19F4FF)
    val off = Color(0xFF4A505C)
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .size(width = 50.dp, height = 12.dp)
            .clip(shape)
            .background(MugiReadGlass.CapsuleBody)
            .border(1.dp, MugiReadGlass.CapsuleRim, shape)
            .semantics { contentDescription = if (lit >= 0.5f) "Mode: Library" else "Mode: Cinema" },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)) {
            listOf(1f - shown, shown).forEach { a ->
                val t = a.coerceIn(0f, 1f)
                Box(
                    Modifier.size(width = 18.dp, height = 5.dp)
                        .drawBehind {
                            if (t > 0.02f) drawRoundRect(ice.copy(alpha = 0.28f * t), topLeft = androidx.compose.ui.geometry.Offset(-2.dp.toPx(), -1.5f.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width + 4.dp.toPx(), size.height + 3.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height))
                        }
                        .clip(shape)
                        .background(androidx.compose.ui.graphics.lerp(off, ice, t)),
                )
            }
        }
    }
}

/**
 * Modern clear glass cover — adapted from the owner's ModernGlassCover.kt reference: a diagonal clear rim,
 * a faint inner rim for depth and a short corner glint, drawn over the artwork only (badges and progress
 * sit on top, outside this layer). Cached geometry and brushes; no blur, no extra image work. The colour
 * stops are shared tokens (MugiReadGlass.CoverRim / CoverInner / CoverGlint), identical in Cinema and Library.
 */
internal fun androidx.compose.ui.Modifier.mugiReadGlassCover(enabled: Boolean, radius: androidx.compose.ui.unit.Dp): androidx.compose.ui.Modifier {
    if (!enabled) return this
    return this.clip(androidx.compose.foundation.shape.RoundedCornerShape(radius)).drawWithCache {
        val w = size.width
        val h = size.height
        val r = radius.toPx().coerceIn(0f, minOf(w, h) / 2f)
        val outer = 0.9.dp.toPx()
        val innerW = 0.7.dp.toPx()
        val inset = outer / 2f
        val innerInset = 1.7.dp.toPx()
        val diag = androidx.compose.ui.geometry.Offset(w, h)
        val rim = androidx.compose.ui.graphics.Brush.linearGradient(*MugiReadGlass.CoverRim, start = androidx.compose.ui.geometry.Offset.Zero, end = diag)
        val inner = androidx.compose.ui.graphics.Brush.linearGradient(*MugiReadGlass.CoverInner, start = androidx.compose.ui.geometry.Offset.Zero, end = diag)
        val glintBrush = androidx.compose.ui.graphics.Brush.linearGradient(*MugiReadGlass.CoverGlint, start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(w * 0.31f, h * 0.19f))
        val glint = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, h * 0.12f); lineTo(w * 0.20f, 0f); lineTo(w * 0.31f, 0f); lineTo(0f, h * 0.19f); close()
        }
        // small thumbnails (under 64dp): no corner reflection, a softer rim and no inner rim, so they stay crisp
        val small = minOf(w, h) < 64.dp.toPx()
        val rimAlpha = if (small) 0.6f else 1f
        onDrawWithContent {
            drawContent()
            if (w > innerInset * 2 && h > innerInset * 2) {
                if (!small) drawPath(glint, glintBrush)
                drawRoundRect(alpha = rimAlpha, brush = rim, topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = androidx.compose.ui.geometry.Size(w - 2 * inset, h - 2 * inset), cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - inset).coerceAtLeast(0f)), style = androidx.compose.ui.graphics.drawscope.Stroke(outer))
                if (!small) drawRoundRect(inner, topLeft = androidx.compose.ui.geometry.Offset(innerInset, innerInset), size = androidx.compose.ui.geometry.Size(w - 2 * innerInset, h - 2 * innerInset), cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - innerInset).coerceAtLeast(0f)), style = androidx.compose.ui.graphics.drawscope.Stroke(innerW))
            }
        }
    }
}


/**
 * The navigation island's glass (identical in Cinema and Library): soft floating shadow, opaque smoked body,
 * top reflection, inner shade for thickness, a diagonal reflective edge with a dark inner rim, and a restrained
 * ice light behind the compass. Static, cached drawing — no blur, nothing behind can show through.
 */
fun androidx.compose.ui.Modifier.mugiReadIslandGlass(radius: androidx.compose.ui.unit.Dp = 32.dp): androidx.compose.ui.Modifier {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(radius)
    return this
        // soft floating shadow, drawn (a few widening, fading rounded layers below the pill) rather than an
        // elevation shadow: identical on every device and GPU, and cheap
        .drawBehind {
            val r = radius.toPx()
            for (i in 1..5) {
                val spread = i * 2.4.dp.toPx()
                drawRoundRect(
                    MugiReadGlass.IslandShadow.copy(alpha = 0.10f - i * 0.015f),
                    topLeft = androidx.compose.ui.geometry.Offset(-spread * 0.6f, spread * 0.5f),
                    size = androidx.compose.ui.geometry.Size(size.width + spread * 1.2f, size.height + spread * 0.6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r + spread),
                )
            }
        }
        .clip(shape)
        .background(MugiReadGlass.IslandBody)
        .drawWithCache {
            val w = size.width
            val h = size.height
            val r = radius.toPx().coerceAtMost(h / 2f)
            val rim = Brush.linearGradient(*MugiReadGlass.IslandRim, start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(w * 0.6f, h * 1.6f))
            val glow = Brush.radialGradient(*MugiReadGlass.IslandLensGlow, center = androidx.compose.ui.geometry.Offset(w / 2f, 0f), radius = (h * 1.35f).coerceAtLeast(1f))
            val outer = 1.dp.toPx()
            val innerInset = 1.6.dp.toPx()
            onDrawBehind {
                drawRect(MugiReadGlass.IslandSheen)
                drawRect(MugiReadGlass.IslandShade)
                drawRect(glow)
                drawRoundRect(
                    rim, topLeft = androidx.compose.ui.geometry.Offset(outer / 2f, outer / 2f),
                    size = androidx.compose.ui.geometry.Size(w - outer, h - outer),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r - outer / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(outer),
                )
                drawRoundRect(
                    MugiReadGlass.IslandInnerRim, topLeft = androidx.compose.ui.geometry.Offset(innerInset, innerInset),
                    size = androidx.compose.ui.geometry.Size(w - 2 * innerInset, h - 2 * innerInset),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - innerInset).coerceAtLeast(0f)), style = androidx.compose.ui.graphics.drawscope.Stroke(0.8.dp.toPx()),
                )
            }
        }
}

/**
 * Space the floating island takes at the bottom (island + system navigation bar), for pages that scroll behind it
 * (Library, History, Updates): scrolling content ends this far above the bottom so nothing stays under the island,
 * on every screen size. 0 where there is no island.
 */
val LocalMugiIslandInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/**
 * Library Fold dock (owner's design handoff, FoldVisuals.kt reference): 56 dp Watch circle + 56 dp clear-glass island
 * with [−] previous book · compass (hold = Secret Library, unchanged Silent Reveal incl. its PIN pad) · [+] next book,
 * and a top strip (56 % wide, three ticks) that is the thumbwheel: drag sideways, three covers preview above the dock,
 * release jumps to and highlights the book (never opens it). Compacts inside its bounds while scrolling down; frozen
 * during the drag. − / + / the strip work on the Library grid (eu.kanade.presentation.library.components.MugiWheel).
 */
@Composable
private fun ReadFoldDock(switchEnabled: Boolean, onSwitch: () -> Unit, needleAngle: Float, holdReveal: Boolean, onHold: () -> Unit, lockedUnlock: (() -> Unit)? = null) {
    val W = eu.kanade.presentation.library.components.MugiWheel
    val secret by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    val accent = if (secret) Color(0xFFFF797D) else Color(0xFF19F4FF)
    // locked: always the normal (expanded) size — never the last scroll's compact state (the r730 resize)
    // r736 handoff: Watch and the wheel / Unlock capsule keep one size, baseline and position in every state
    // (loading, browsing, preview, locked, unlocked) — the scroll compaction is off for the Library dock
    val compactTarget = false
    val anim by androidx.compose.animation.core.animateFloatAsState(if (compactTarget) 1f else 0f, tween(210), label = "readFold")
    var frozenAt by remember { mutableStateOf<Float?>(null) }
    val progress = frozenAt ?: anim
    val books = W.books.value
    val focused = W.focused()
    val context = LocalContext.current
    val density = LocalDensity.current
    // owner decision (Dec 14 17:56 ET): only what is drawn compacts; every hit area (Watch circle, −, compass hold,
    // +, wheel grip) keeps its full-size position in both states
    val circleS = 1f - (1f - FOLD_CIRCLE_COMPACT) * progress
    val islandS = 1f - (1f - FOLD_ISLAND_COMPACT) * progress
    val shift = with(density) { -56.dp.toPx() * (1f - circleS) / 2f }
    var islandW by remember { mutableStateOf(0f) }
    var islandH by remember { mutableStateOf(0f) }
    fun cellX(index: Int, count: Int) = shift - (index + 0.5f) * islandW / count * (1f - islandS)
    // owner (38769): the locked Library must use the normal island's exact bottom inset. The open Library's dock
    // records its gap to the window bottom; the locked dock moves to that same gap (its container's insets differ)
    var lockedShift by remember { mutableStateOf(0) }
    Row(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { c ->
                val rootSize = c.findRootCoordinates().size
                val bottom = c.localToRoot(androidx.compose.ui.geometry.Offset(0f, c.size.height.toFloat())).y.toInt()
                // measured outside .offset below, so this is the dock's natural (unshifted) gap
                val gap = rootSize.height - bottom
                // r737 (owner 38939): a gap recorded while the dock was sliding away (selection bar, transitions) pushed
                // the locked dock off the screen. Only a plausible gap is kept, and the locked dock moves at most a
                // few dp — never off screen.
                val limit = with(density) { 40.dp.toPx() }.toInt()
                if (lockedUnlock == null) {
                    if (MugiReadDockGeometry.plausible(gap, rootSize.height)) MugiReadDockGeometry.remember(context, rootSize.width, rootSize.height, gap)
                } else {
                    val normal = MugiReadDockGeometry.normalGap ?: MugiReadDockGeometry.known(context, rootSize.width, rootSize.height)
                    lockedShift = MugiReadDockGeometry.lockedShift(gap, normal, rootSize.height, limit)
                }
            }
            .offset { androidx.compose.ui.unit.IntOffset(0, lockedShift) }
            .padding(start = 4.dp, end = 4.dp).height(56.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        // Watch circle (anchored): the glass and icon shrink to 68 % around its centre, the tap area doesn't
        Box(
            Modifier.size(56.dp)
                .graphicsLayer { if (!switchEnabled) alpha = 0.5f }
                .foldGlass(circleS, secret = secret)
                // the pressed highlight stays a circle (r736 handoff)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = androidx.compose.material3.ripple(bounded = false, radius = 28.dp),
                    role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Switch to Watch",
                ) { if (switchEnabled) onSwitch() }
                .semantics { contentDescription = "Switch to Watch" },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Column(
                Modifier.graphicsLayer { scaleX = circleS; scaleY = circleS },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.graphicsLayer { translationY = 7.dp.toPx() * progress }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Movie, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Text("Watch", color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.graphicsLayer { alpha = 1f - progress })
            }
        }
        Box(
            Modifier.weight(1f).widthIn(max = 560.dp).fillMaxHeight()
                .onSizeChanged { islandW = it.width.toFloat(); islandH = it.height.toFloat() }
                // the island glass shrinks uniformly to 73 % toward the Watch circle (gap kept)
                .foldGlass(islandS, originX = 0f, shiftPx = shift, secret = secret),
        ) {
            if (lockedUnlock != null) {
                Row(
                    Modifier.fillMaxSize().clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Unlock Library", onClick = lockedUnlock),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Lock, null, tint = Color(0xFFF5F7FA), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock Library", color = Color(0xFFF5F7FA), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                }
            } else {
                // r734 handoff (Library wheel mockup): ‹ · the wheel track · ›  — the old compass is gone; the track
                // is the thumbwheel (drag = browse one book per tick; holding near an end keeps travelling; a still
                // hold = Secret Library, as before); arrows step one book. Hit areas fixed; only the drawing compacts.
                fun visX(cxFrac: Float) = shift - cxFrac * islandW * (1f - islandS)
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    FoldSignCell("‹", "Previous book", accent, books.size > 1, Modifier.weight(0.18f), {
                        scaleX = islandS; scaleY = islandS; translationX = visX(0.09f)
                    }) { W.step(-1) }
                    WheelTrack(
                        books = books, focused = focused, accent = accent, context = context,
                        holdReveal = holdReveal, onHold = onHold,
                        freeze = { frozenAt = it },
                        progressNow = { progress },
                        visual = { scaleX = islandS; scaleY = islandS; translationX = visX(0.5f) },
                        modifier = Modifier.weight(0.64f).fillMaxHeight(),
                    )
                    FoldSignCell("›", "Next book", accent, books.size > 1, Modifier.weight(0.18f), {
                        scaleX = islandS; scaleY = islandS; translationX = visX(0.91f)
                    }) { W.step(1) }
                }
            }
        }
    }
    // Silent Reveal prompt (same as the old island): capsule or PIN pad above the dock
    androidx.compose.runtime.DisposableEffect(holdReveal) {
        if (holdReveal) MugiReveal.padHosts.intValue += 1
        onDispose { if (holdReveal) MugiReveal.padHosts.intValue -= 1 }
    }
    if (holdReveal && MugiReveal.asking.value) {
        val pinPad = MugiReveal.pinEntry.value
        val revealReduce = remember { reduceMotion(context) }
        androidx.compose.ui.window.Popup(
            alignment = Alignment.BottomCenter,
            offset = androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { (-(64.dp)).roundToPx() }),
            onDismissRequest = if (pinPad) ({ MugiReveal.cancelPin() }) else null,
            properties = androidx.compose.ui.window.PopupProperties(focusable = pinPad, dismissOnBackPress = pinPad, dismissOnClickOutside = false),
        ) {
            if (pinPad) MugiRevealPinPad(modern = true) else MugiRevealCapsule(modern = true, reduce = revealReduce)
        }
    }
}

/** Compact sizes, same as the Watch dock (MugiFold.CircleCompact / IslandCompact in the app). */
private const val FOLD_CIRCLE_COMPACT = 0.68f
private const val FOLD_ISLAND_COMPACT = 0.73f

/** The Read dock's small flat four-point star (outline, Read-wheel handoff mockup). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWheelStar(color: Color, alpha: Float) {
    if (alpha <= 0f) return
    val c = center
    val r = size.minDimension * 0.30f
    val w = r * 0.22f
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(c.x, c.y - r)
        quadraticTo(c.x + w * 0.35f, c.y - w * 0.35f, c.x + r, c.y)
        quadraticTo(c.x + w * 0.35f, c.y + w * 0.35f, c.x, c.y + r)
        quadraticTo(c.x - w * 0.35f, c.y + w * 0.35f, c.x - r, c.y)
        quadraticTo(c.x - w * 0.35f, c.y - w * 0.35f, c.x, c.y - r)
        close()
    }
    drawPath(path, color.copy(alpha = alpha), style = Stroke(1.6.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

/**
 * The Read wheel track (centre of the Library island): fine ticks with a cyan marker at the current book.
 * Gestures on the same area: horizontal drag = browse (22 dp per book; holding within the outer 14 % keeps travelling
 * that way, ~8 books/s, stops at the first / last book; moving back toward the centre stops it); a still hold with
 * no drag = Secret Library (unchanged threshold, haptic); a deliberate release opens the focused book after its
 * preview has rendered; a tap or a cancelled drag only browses.
 */
@Composable
private fun WheelTrack(
    books: List<tachiyomi.domain.manga.model.Manga>,
    focused: Int,
    accent: Color,
    context: android.content.Context,
    holdReveal: Boolean,
    onHold: () -> Unit,
    freeze: (Float?) -> Unit,
    progressNow: () -> Float,
    visual: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit,
    modifier: Modifier,
) {
    val W = eu.kanade.presentation.library.components.MugiWheel
    val holdOn by rememberUpdatedState(holdReveal)
    val hold by rememberUpdatedState(onHold)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .semantics {
                contentDescription = if (books.isEmpty()) "Compass, Library" else "Thumbwheel: drag sideways through ${books.size} books"
                if (holdOn) customActions = listOf(CustomAccessibilityAction("Secret Library") { hold(); true })
            }
            .pointerInput(books.size) {
                val step = 22.dp.toPx()
                val still = 6.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // 1) wait: sideways movement past the slop = wheel; still for the hold time = Secret Library
                    var dragging = false
                    val outcome = withTimeoutOrNull(MugiRevealHoldMs) {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull "cancel"
                            if (!c.pressed) return@withTimeoutOrNull "up"
                            val d = c.position - down.position
                            if (kotlin.math.abs(d.x) > viewConfiguration.touchSlop && books.isNotEmpty()) { dragging = true; return@withTimeoutOrNull "drag" }
                            if (d.getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull "cancel"
                        }
                        @Suppress("UNREACHABLE_CODE") "cancel"
                    }
                    if (outcome == null) {
                        if (holdOn) {
                            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                            hold()
                        }
                        while (true) { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() }; if (ev.changes.none { it.pressed }) break }
                        return@awaitEachGesture
                    }
                    if (!dragging) return@awaitEachGesture // tap / cancel: stays in the Library
                    // 2) the wheel
                    freeze(progressNow())
                    MugiReadScrollGuard.frozen = true
                    W.pinned.value = null; W.ready.value = null
                    val startIndex = (W.cursor ?: W.focused()).coerceIn(0, books.size - 1)
                    var position = startIndex.toFloat()
                    var travelled = 0f
                    var sinceMark = 0f
                    var lastX = down.position.x
                    val dragStartAt = android.os.SystemClock.uptimeMillis()
                    W.lastMoveAt.longValue = dragStartAt
                    W.preview.value = startIndex
                    W.follow(startIndex)
                    var edgeJob: kotlinx.coroutines.Job? = null
                    fun setIndex(f: Float) {
                        val before = (position + 0.5f).toInt()
                        position = f.coerceIn(0f, books.size - 1f)
                        val now = (position + 0.5f).toInt()
                        W.preview.value = now
                        if (now != before) {
                            W.follow(now)
                            W.lastMoveAt.longValue = android.os.SystemClock.uptimeMillis()
                            runCatching { (context as? android.app.Activity)?.window?.decorView?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
                        }
                    }
                    var released = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { released = true; break }
                        val dx = c.position.x - lastX
                        lastX = c.position.x
                        c.consume()
                        travelled += kotlin.math.abs(dx)
                        sinceMark += dx
                        if (kotlin.math.abs(sinceMark) >= still) { sinceMark = 0f; W.lastMoveAt.longValue = android.os.SystemClock.uptimeMillis() }
                        setIndex(position + dx / step)
                        // continuous travel near the ends of the track
                        val dir = MugiWheelTravel.edgeDirection(c.position.x, size.width.toFloat())
                        if (dir == 0) { edgeJob?.cancel(); edgeJob = null }
                        else if (edgeJob == null) edgeJob = scope.launch {
                            var wait = 120L
                            while (true) {
                                // speeds up the longer it is held, so long shelves reach their real end quickly
                                kotlinx.coroutines.delay(wait)
                                wait = (wait - 6L).coerceAtLeast(35L)
                                // to the actual first / last book (a fractional position must not stop one short)
                                val next = (kotlin.math.round(position) + dir).coerceIn(0f, books.size - 1f)
                                if (next == position) break
                                setIndex(next); travelled += step
                            }
                        }
                    }
                    edgeJob?.cancel()
                    freeze(null); MugiReadScrollGuard.frozen = false
                    val now = (position + 0.5f).toInt().coerceIn(0, books.size - 1)
                    W.cursor = now
                    val heldLong = android.os.SystemClock.uptimeMillis() - W.lastMoveAt.longValue >= W.HOLD_MS
                    val deliberate = released && (now != startIndex || travelled >= step || heldLong)
                    if (deliberate) {
                        // r736: reads only when the page / text has been visible ~350 ms; earlier → the preview stays
                        // with "Open chapter" (MugiWheelPreview)
                        W.release(books[now].id)
                    } else {
                        W.preview.value = null
                        W.jump(now)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val at = (W.preview.value ?: W.cursor ?: focused).coerceIn(0, (books.size - 1).coerceAtLeast(0))
        val marker = if (books.size <= 1) 0.5f else at.toFloat() / (books.size - 1)
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 6.dp).graphicsLayer(visual)) {
            // design 01: ticks, the marker line, and a small four-point star with a soft glow riding above it
            val n = 21
            val tick = 1.dp.toPx()
            val top = 14.dp.toPx()
            val band = size.height - top
            val cy = top + band / 2
            for (i in 0 until n) {
                val x = size.width * i / (n - 1)
                val h = if (i % 5 == 0) band * 0.62f else band * 0.42f
                drawLine(Color(0xA6E7FFFF), Offset(x, cy - h / 2), Offset(x, cy + h / 2), tick)
            }
            val kx = size.width * marker
            drawLine(accent.copy(alpha = 0.35f), Offset(kx, top), Offset(kx, size.height), 6.dp.toPx())
            drawLine(accent, Offset(kx, top), Offset(kx, size.height), 2.5.dp.toPx())
            val sy = 6.dp.toPx()
            drawCircle(accent.copy(alpha = 0.28f), 7.dp.toPx(), Offset(kx, sy))
            val r = 6.dp.toPx(); val k = 1.6.dp.toPx()
            val star = androidx.compose.ui.graphics.Path().apply {
                moveTo(kx, sy - r); lineTo(kx + k, sy - k); lineTo(kx + r, sy); lineTo(kx + k, sy + k)
                lineTo(kx, sy + r); lineTo(kx - k, sy + k); lineTo(kx - r, sy); lineTo(kx - k, sy - k); close()
            }
            drawPath(star, accent)
        }
    }
}

/** Pure (unit-tested): continuous travel direction from the finger's x on the track (−1, 0, +1). */
object MugiWheelTravel {
    const val EDGE = 0.14f
    fun edgeDirection(x: Float, width: Float): Int = when {
        width <= 0f -> 0
        x < width * EDGE -> -1
        x > width * (1f - EDGE) -> 1
        else -> 0
    }
}

/** The open Library dock's gap to the window bottom (px), so the locked dock can sit exactly where it does. */
object MugiReadDockGeometry {
    @Volatile var normalGap: Int? = null

    /**
     * Cold start straight into the locked Library (owner, r734): the open Library has not been drawn yet in this run,
     * so its gap is remembered across runs per window size (folded / unfolded differ). A lock can only be set from the
     * open Library, so a gap is always known by the time the locked dock shows.
     */
    /** Pure (unit-tested): a dock bottom gap worth remembering (on screen, in the bottom quarter). */
    fun plausible(gap: Int, rootHeight: Int): Boolean = gap in 0..(rootHeight / 4)

    /** Pure (unit-tested): how far the locked dock moves to sit where the open one does — bounded, 0 if unknown. */
    fun lockedShift(gap: Int, normal: Int?, rootHeight: Int, limit: Int): Int {
        if (normal == null || !plausible(normal, rootHeight)) return 0
        return (gap - normal).coerceIn(-limit, limit).coerceAtMost(gap)
    }

    private const val PREFS = "mugi_read_dock_v2"
    fun key(w: Int, h: Int) = "gap_${w}x$h"

    fun remember(context: android.content.Context, w: Int, h: Int, gap: Int) {
        if (normalGap == gap) return
        normalGap = gap
        runCatching {
            context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit()
                .putInt(key(w, h), gap).putInt("gap_last", gap).apply()
        }
    }

    fun known(context: android.content.Context, w: Int, h: Int): Int? = runCatching {
        val p = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        when {
            p.contains(key(w, h)) -> p.getInt(key(w, h), 0)
            p.contains("gap_last") -> p.getInt("gap_last", 0)
            else -> null
        }
    }.getOrNull()
}

/** − / + cell of the Fold island: fixed tap area, the sign drawn where the compact glass puts it. */
@Composable
private fun FoldSignCell(
    sign: String,
    label: String,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier,
    visual: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit,
    onClick: () -> Unit,
) {
    Box(
        modifier.fillMaxHeight()
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            sign, color = accent, fontSize = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light,
            modifier = Modifier.graphicsLayer(visual).graphicsLayer { alpha = if (enabled) 1f else 0.38f },
        )
    }
}

/**
 * Clear glass drawn at the visible (compact) rect inside unchanged bounds (handoff `Modifier.glass`): [scale] around
 * the vertical centre, [originX] 0.5 = around the centre (circle), 0 = from the left edge (island), [shiftPx] sideways.
 */
private fun Modifier.foldGlass(scale: Float = 1f, originX: Float = 0.5f, shiftPx: Float = 0f, secret: Boolean = false): Modifier = drawBehind {
    val h = size.height * scale
    val w = size.width * scale
    val origin = Offset(size.width * originX * (1f - scale) + shiftPx, (size.height - h) / 2)
    val radius = androidx.compose.ui.geometry.CornerRadius(h / 2)
    val sz = androidx.compose.ui.geometry.Size(w, h)
    // r736 handoff glass: layered clear glass — blue-violet (Secret Library: red) — with a visible rim glow
    val glow = if (secret) Color(0xFFFF4D5E) else Color(0xFF7C6CFF)
    val edge = if (secret) Color(0xFFFF8A94) else Color(0xFF5FE8FF)
    // outer rim glow (drawn outside the glass, soft)
    for ((wd, a) in listOf(7.dp.toPx() to 0.10f, 3.5.dp.toPx() to 0.20f)) {
        drawRoundRect(glow.copy(alpha = a), origin, sz, radius, style = Stroke(wd))
    }
    // frost veil + tinted body
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            if (secret) listOf(Color(0x66301A22), Color(0x57180C12), Color(0x5E14080C))
            else listOf(Color(0x5C262A48), Color(0x4A121628), Color(0x52101420)),
            origin.y, origin.y + h,
        ),
        origin, sz, radius,
    )
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(glow.copy(alpha = 0.16f), Color.Transparent, edge.copy(alpha = 0.10f)), origin.y, origin.y + h),
        origin, sz, radius,
    )
    // lit top band (the reflection)
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color.Transparent), origin.y, origin.y + h * 0.5f),
        origin, androidx.compose.ui.geometry.Size(w, h * 0.5f), radius,
    )
    // bright clear rim, brightest on top, tinted along the bottom
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF0F2FFFF), edge.copy(alpha = 0.65f), glow.copy(alpha = 0.75f)), origin.y, origin.y + h),
        origin, sz, radius, style = Stroke(1.3.dp.toPx()),
    )
}
