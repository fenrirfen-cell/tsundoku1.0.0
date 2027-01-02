package eu.kanade.presentation.components

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import tachiyomi.domain.manga.model.asMangaCover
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewCarousel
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.semantics.selected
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
    // owner Dec 18: the Library home's island look (navy / private plum, see-through glass, island rim)
    val Background get() = MugiIslandLook.base()
    val Surface get() = MugiIslandLook.Surface
    val SurfaceHigh get() = MugiIslandLook.SurfaceHigh
    val Border get() = MugiIslandLook.Rim
    val Text = Color(0xFFF5F6F8)
    val Muted = Color(0xFFB4B5BA)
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
        0f to Color(0xF239393B), 0.38f to Color(0xF5262628), 1f to Color(0xF819191B),
    )
    /** Edge: a clear rim, brightest along the top, never neon. */
    val Edge: Brush = Brush.verticalGradient(
        0f to Color(0x6BFFFFFF), 0.4f to Color(0x26FFFFFF), 1f to Color(0x17FFFFFF),
    )
    /** Island body: the same glass, a touch denser so labels stay clear over bright art. */
    val Island: Brush = Brush.verticalGradient(
        0f to Color(0xF73B3B3D), 0.4f to Color(0xFA262628), 1f to Color(0xFC121419),
    )
    /** Mode capsule: its own lighter glass and a brighter rim, so it reads against the island. */
    val CapsuleBody: Brush = Brush.verticalGradient(
        0f to Color(0xFF4D4D4F), 0.5f to Color(0xFF303032), 1f to Color(0xFF212123),
    )
    val CapsuleRim: Brush = Brush.verticalGradient(
        0f to Color(0x8CFFFFFF), 1f to Color(0x33FFFFFF),
    )
    /** Clear protective rim on posters and covers. */
    val PosterEdge: Brush = Brush.verticalGradient(
        0f to Color(0x80FFFFFF), 0.5f to Color(0x29FFFFFF), 1f to Color(0x47FFFFFF),
    )
    /** Solid-colour slots (Material menus, sheets, dialogs): the glass body's average. */
    val Panel = Color(0xFA202022)
    /** Adaptive glass tint over blurred artwork: lets the art's colour through, keeps text crisp. */
    val Tint: Brush = Brush.horizontalGradient(
        0f to Color(0x73101012), 0.55f to Color(0x9E101012), 1f to Color(0xB3101012),
    )
    /** Matching fallback where blur is unavailable (before Android 12): a little denser. */
    val TintNoBlur: Brush = Brush.horizontalGradient(
        0f to Color(0x99101012), 0.55f to Color(0xB8101012), 1f to Color(0xC7101012),
    )
    /** Even tint for cards whose text runs across the art (Atlas franchise cards). */
    val TintEven: Brush = Brush.verticalGradient(
        0f to Color(0x9E101012), 1f to Color(0xB8101012),
    )
    val TintEvenNoBlur: Brush = Brush.verticalGradient(
        0f to Color(0xB8101012), 1f to Color(0xCC101012),
    )
    /** Clear glass cover (owner's glass-cover reference): diagonal rim, inner rim and corner glint stops. */
    val CoverRim = arrayOf(
        0f to Color(0x9EFFFFFF), 0.24f to Color(0x4DFF5C63), 0.55f to Color(0x29FFFFFF), 0.83f to Color(0x61000000), 1f to Color(0x5CFFFFFF),
    )
    val CoverInner = arrayOf(
        0f to Color(0x33FFFFFF), 0.5f to Color(0x00FFFFFF), 1f to Color(0x42000000),
    )
    val CoverGlint = arrayOf(
        0f to Color(0x24FFFFFF), 1f to Color(0x00FFFFFF),
    )
    /** Frosted glass (Continue cards, featured discovery): lighter and a little clearer than smoke, no blur. */
    val Frost: Brush = Brush.verticalGradient(
        0f to Color(0xD9414143), 0.45f to Color(0xE02B2B2D), 1f to Color(0xEB1E1E20),
    )
    /** Frost's soft top light (drawn over the body). */
    val FrostSheen: Brush = Brush.verticalGradient(
        0f to Color(0x1FFFFFFF), 0.35f to Color(0x00FFFFFF),
    )
    /** Island glass (premium smoked): a fully opaque deep body, so nothing behind can show through. */
    val IslandBody: Brush = Brush.verticalGradient(
        0f to Color(0xFF232325), 0.45f to Color(0xFF1A1A1C), 1f to Color(0xFF0F1115),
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
        0f to Color(0x8CFFFFFF), 0.22f to Color(0x40FF5C63), 0.5f to Color(0x1FFFFFFF), 0.8f to Color(0x0FFFFFFF), 1f to Color(0x33FFFFFF),
    )
    /** Island inner rim (inset): a dark line along the bottom for a dimensional edge. */
    val IslandInnerRim: Brush = Brush.verticalGradient(
        0f to Color(0x14FFFFFF), 0.5f to Color(0x00000000), 1f to Color(0x66000000),
    )
    /** Restrained ice light around the compass well (top centre). */
    val IslandLensGlow = arrayOf(
        0f to Color(0x2EFF5C63), 0.6f to Color(0x0DFF5C63), 1f to Color(0x00FF5C63),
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
    // Modern (owner Dec 18): the Library home's island glass, red in the Private Library
    if (MugiGlass.settings) mugiGlass(shape)
    else if (modernStyle) this.clip(shape).background(MugiIslandLook.Base.copy(alpha = 0.55f)).background(MugiIslandLook.Card).border(1.dp, MugiIslandLook.Edge, shape)
    else this.clip(shape).background(MugiReadGlass.Smoke).border(1.dp, MugiReadGlass.Edge, shape)

/** Frosted glass (Continue cards, featured discovery panels): lighter body, soft top light, the same clear rim. */
internal fun Modifier.mugiReadFrostPanel(shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (MugiGlass.settings) mugiGlass(shape)
    else if (modernStyle) this.clip(shape).background(MugiIslandLook.Card).border(1.dp, MugiIslandLook.Edge, shape)
    else this.clip(shape).background(MugiReadGlass.Frost).background(MugiReadGlass.FrostSheen).border(1.dp, MugiReadGlass.Edge, shape)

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
        MugiReadMode.READ -> Color(0xFFFF5C63)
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
    /** The Library's cover: the island itself is the blue "Open Library" button, beside the round button. */
    cover: Boolean = false,
    /** Pages other than the Library: the round button goes Home (to the Library) instead of to Watch. */
    homeButton: (() -> Unit)? = null,
    /** Modern: the Library's pages as buttons in the bar (owner, Dec 24). Null while it's locked or its cover is closed. */
    pages: MugiReadPages? = null,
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
                // (not under clear glass: what is behind it is there to be seen)
                if (modern && sideSwitch && !cover && !mugiClearIsland()) {
                    val bg = if (MugiGlass.page || MugiGlass.settings) MugiGlass.base else MugiModernRead.Background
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
                if (nav > 0f && !cover) {
                    val bg = if (modern) MugiModernRead.Background else Color(0xFF140C07)
                    val fadeTop = (size.height - nav - (if (modern && sideSwitch && mugiClearIsland()) 6.dp else 40.dp).toPx()).coerceAtLeast(0f)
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
            lockedUnlock = lockedUnlock, cover = cover, pages = pages,
            switchEnabled = watchTarget != null && !busy && !popoverOpen,
            onSwitch = { if (watchTarget != null && !busy && enter(watchTarget)) commit(watchTarget, -1) },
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
    val privateMode by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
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
                privateMode = privateMode && modern,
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
                            // owner (Dec 17): the same glass as the Library island on every Read screen — red in
                            // Private Library mode
                            Modifier.mugiDockGlow(RoundedCornerShape(32.dp), privateMode)
                                .mugiFrostedGlass(RoundedCornerShape(32.dp), privateMode)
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
    privateMode: Boolean = false,
) {
    val rim = remember { Brush.linearGradient(*MugiReadGlass.IslandRim) }
    val modernGlass = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    Box(
        modifier
            .size(ReadSideButtonSize)
            .then(
                // Modern: the Library island's glass (red in Private Library mode)
                if (modernGlass) Modifier.mugiDockGlow(CircleShape, privateMode).mugiFrostedGlass(CircleShape, privateMode).clip(CircleShape)
                else Modifier.clip(CircleShape).background(ReadSideButtonTint).border(1.dp, rim, CircleShape),
            )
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
private val ReadSideButtonTint = Brush.verticalGradient(0f to Color(0x1FFFFFFF), 0.45f to Color(0x26101012), 1f to Color(0x4D101012))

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
            Text("Got it", color = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFF2C14E), fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
            modernLocked && m == MugiReadMode.READ -> Color(0xFFFF5C63)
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
                drawWheelStar(if (secretRim) Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now, 1f - emblemShown)
            } else {
                drawMugiReadCompass(modern = modernLook, rim = rimFor(from), needleDegrees = needleAngle, toRim = to?.let { rimFor(it) }, rimBlend = progress, interior = 1f - emblemShown)
            }
            drawMugiRevealEmblem(emblem, emblemShown)
            drawRevealHold(holdProgress.value, if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE4BC77))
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
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xF2202022)).border(1.dp, Color(0xFF313133), RoundedCornerShape(24.dp))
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
    val ice = eu.kanade.presentation.components.MugiAccent.now
    val off = Color(0xFF4D4D4F)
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

/** Slim (owner, Jan 2: the island looked chubby). */
private val ReadFoldDockHeight = 60.dp
private val ReadWheelHeight = 56.dp
private val MugiBumpTall = 21.dp
private val MugiTagsTall = 50.dp

/** The Library's pages in its bar. */
class MugiReadPages(
    val current: Page?,
    /** Books with new chapters you haven't looked at yet. */
    val updates: Int,
    /** Kids profiles have no Home (it's all sources). */
    val home: Boolean,
    val open: (Page) -> Unit,
) {
    /** In the island's order: Library sits in the middle (owner, Dec 27). Friends is on top of the pages instead. */
    enum class Page(val label: String) { HOME("Home"), UPDATES("Updates"), LIBRARY("Library"), SETTINGS("Settings"), FRIENDS("Friends") }

    /** The buttons to show; without Home the other three keep their places. */
    val shown: List<Page> get() = Page.entries.filter { it != Page.FRIENDS && (home || it != Page.HOME) }
}

/** Whether the wheel shows above the buttons. Your choice is kept on this phone. */
object MugiReadWheelRow {
    private const val PREFS = "mugi_read_bar"
    private const val KEY = "wheel"
    private val state = mutableStateOf<Boolean?>(null)

    fun shown(context: android.content.Context): Boolean =
        state.value ?: context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getBoolean(KEY, true).also { state.value = it }

    fun toggle(context: android.content.Context) {
        if (eu.kanade.tachiyomi.vault.Vault.isClosed(eu.kanade.tachiyomi.vault.KeepClosed.Page.LIBRARY)) return
        val next = !shown(context)
        state.value = next
        // putting the dial away also puts its book card away
        if (!next) eu.kanade.presentation.library.components.MugiWheel.dismissPreview()
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean(KEY, next).apply()
    }

    /** Turning it shows your books, so it stays away while the Library is kept closed. */
    @Composable
    fun libraryClosed(): Boolean {
        val closed by eu.kanade.tachiyomi.vault.Vault.closedFlow.collectAsState()
        val choice by eu.kanade.tachiyomi.vault.Vault.keepClosed.collectAsState()
        return remember(closed, choice) { eu.kanade.tachiyomi.vault.Vault.isClosed(eu.kanade.tachiyomi.vault.KeepClosed.Page.LIBRARY) }
    }

    /** The room the wheel takes above the buttons right now, for pages that end above the bar. */
    @Composable
    fun room(onLibrary: Boolean): androidx.compose.ui.unit.Dp {
        val context = LocalContext.current
        val open by androidx.compose.animation.core.animateFloatAsState(if (onLibrary && shown(context) && !libraryClosed()) 1f else 0f, tween(260), label = "wheelRoom")
        return ReadWheelHeight * open
    }
}

/** The island can be clear: it has the page to look at, and the phone can draw it (Android 12 and up). Older ones keep the dark bar. */
internal fun mugiClearIsland(): Boolean = android.os.Build.VERSION.SDK_INT >= 31 && MugiReadHaze.state.value != null && !MugiIslandGlass.dark

/** The Library's colors in the bar, over its frosted glass: teal to violet, red in the Private Library. */
private fun Modifier.readBarColor(secret: Boolean): Modifier = background(
    Brush.linearGradient(
        if (secret) listOf(Color(0xB3541C25), Color(0x9935131D), Color(0xB34B1A2C)) else listOf(Color(0xCC242427), Color(0xCC1D1D20), Color(0xCC17171A)),
    ),
)

/**
 * Modern Read bar (owner-approved mockup, Dec 24): the wheel on top of Home, Updates (New, History and Calendar), Library and Settings, with Worlds
 * at the end like in the other worlds. Tapping Library while you're there, or the wheel's star, puts the wheel away.
 */
@Composable
private fun ReadFoldDock(
    switchEnabled: Boolean,
    onSwitch: () -> Unit,
    holdReveal: Boolean,
    onHold: () -> Unit,
    lockedUnlock: (() -> Unit)? = null,
    /** The Library's cover: the island itself is the blue "Open Library" button. */
    cover: Boolean = false,
    pages: MugiReadPages? = null,
) {
    val W = eu.kanade.presentation.library.components.MugiWheel
    val secretOpen by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    val secret = lockedUnlock == null && secretOpen
    // the dial and the marks in the bar: red like the progress bars (the theme's color is only behind the glass)
    val accent = if (secret) Color(0xFFFF797D) else MugiGlass.progress
    val books = W.books.value
    // the button opens the worlds as cards (owner, Dec 22)
    val worlds = eu.kanade.tachiyomi.EmbeddedHost.worldsOn
    val focused = W.focused()
    val context = LocalContext.current
    val unlocked = lockedUnlock == null
    val secretShelf by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
    val verifyPrompt = MugiReveal.asking.value
    var backdropReady by remember(unlocked, secretOpen, secretShelf, verifyPrompt) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(unlocked, secretOpen, secretShelf, verifyPrompt) {
        if (unlocked && !verifyPrompt) {
            // Draw the new shelf before sampling it through the tray.
            repeat(2) { androidx.compose.runtime.withFrameNanos { } }
            backdropReady = true
        }
    }
    val onLibrary = unlocked && (pages == null || pages.current == MugiReadPages.Page.LIBRARY)
    val closed = MugiReadWheelRow.libraryClosed()
    val wheelOn = onLibrary && MugiReadWheelRow.shown(context) && !closed
    val wheel by androidx.compose.animation.core.animateFloatAsState(if (wheelOn) 1f else 0f, tween(260), label = "readWheel")
    val clear = !cover && backdropReady && mugiClearIsland()
    // a plugin's page with genres: a rise in the middle, and the tags come up in the island
    val bump = eu.kanade.tachiyomi.ui.browse.frontpage.MugiBump
    val genres = bump.page?.takeIf { unlocked && !secret && pages?.current == MugiReadPages.Page.HOME }
    val rise by androidx.compose.animation.core.animateFloatAsState(if (genres != null && !bump.away) 1f else 0f, tween(220), label = "bump")
    val tags by androidx.compose.animation.core.animateFloatAsState(if (genres != null && bump.open && !bump.away) 1f else 0f, tween(260), label = "tags")
    val wish = genres?.let { bump.wish(it.source) } ?: eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish()
    val bumpWide by androidx.compose.animation.core.animateDpAsState(if (bump.open) 40.dp else (34 + 7.2f * (wish.label ?: "Genres").length.coerceAtMost(18)).dp, tween(220), label = "bumpWide")
    val tray: androidx.compose.ui.graphics.Shape = if (rise == 0f) RoundedCornerShape(36.dp) else MugiBumpShape(36.dp, MugiBumpTall * rise, bumpWide)
    androidx.activity.compose.BackHandler(enabled = genres != null && bump.open) { bump.open = false }
    Column(
        Modifier.widthIn(max = 560.dp)
            .fillMaxWidth()
            .height(ReadFoldDockHeight + ReadWheelHeight * wheel + MugiBumpTall * rise + MugiTagsTall * tags)
            .then(
                // the closed Library's bar is the same dark bar (owner-approved Dec 27)
                if (cover) Modifier.mugiFrostedGlass(tray, false, blur = false).readBarColor(false)
                // the wheel's fine lines need a little more behind them
                else if (clear) Modifier.mugiFrostedGlass(tray, secret, clear = (MugiIslandGlass.tint + (if (secret) 0.17f else 0f) + (if (secret) 0.22f else 0.36f) * wheel).coerceAtMost(0.92f),
                    // the dial has fine lines: covers behind it turn into soft colors
                    soft = if (secret) MugiIslandGlass.blur else MugiIslandGlass.blur + (18.dp - MugiIslandGlass.blur).coerceAtLeast(0.dp) * wheel)
                else Modifier.mugiFrostedGlass(tray, secret, blur = backdropReady).then(if (MugiGlass.light && !secret) Modifier else Modifier.readBarColor(secret)),
            )
            // the regular side's glass (owner, Dec 30)
            .then(if (cover || secret) Modifier else Modifier.mugiGlass(tray, tint = false)),
    ) {
        if (rise > 0f && genres != null) Box(Modifier.fillMaxWidth().height(MugiBumpTall * rise).graphicsLayer { alpha = (rise * 1.6f - 0.6f).coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
            MugiBumpKey(bump.open, wish, MugiBumpTall) { bump.open = !bump.open }
        }
        if (tags > 0f && genres != null) Box(Modifier.fillMaxWidth().height(MugiTagsTall * tags).graphicsLayer { alpha = (tags * 1.6f - 0.6f).coerceIn(0f, 1f) }) {
            Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true)) { MugiTagLine(genres.genres, wish, { bump.set(genres.source, it) }, { bump.all = true }) }
        }
        if (wheel > 0f) Box(Modifier.fillMaxWidth().height(ReadWheelHeight * wheel).graphicsLayer { alpha = (wheel * 1.6f - 0.6f).coerceIn(0f, 1f) }) {
            Row(
                // its own full height, so it slides under the edge instead of being squeezed
                Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true).height(ReadWheelHeight).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FoldSignCell("−", "Previous book", books.size > 1) { W.step(-1) }
                WheelTrack(
                    books = books, focused = focused, accent = accent, context = context,
                    holdReveal = holdReveal, onHold = onHold,
                    onStar = { MugiReadWheelRow.toggle(context) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                FoldSignCell("+", "Next book", books.size > 1) { W.step(1) }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).height(1.dp).background(Color(0x24FFFFFF)))
        }
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                lockedUnlock != null -> Row(
                    Modifier.weight(4f).fillMaxHeight()
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (cover) "Open Library" else "Unlock Library", onClick = lockedUnlock),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (cover) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = Color(0xFFD8D8DB), modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Open Library", color = Color.White, fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, style = androidx.compose.material3.LocalTextStyle.current.merge(CoverGlassText))
                    } else {
                        Icon(Icons.Outlined.Lock, null, tint = Color(0xFFF5F6F8), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock Library", color = Color(0xFFF5F6F8), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                    }
                }
                pages != null -> ReadBarPages(pages, accent, wheelOn, onHoldLibrary = if (holdReveal) onHold else null, shadow = clear)
                else -> Spacer(Modifier.weight(4f))
            }
            Box(Modifier.width(1.dp).height(34.dp).background(Color(0x38FFFFFF)))
            ReadBarButton(
                label = if (worlds) "Worlds" else "Watch", icon = if (worlds) Icons.Filled.ViewCarousel else Icons.Outlined.SmartDisplay,
                selected = false, accent = accent, modifier = Modifier.weight(1f), enabled = switchEnabled, shadow = cover || clear,
                action = if (worlds) "Open worlds" else "Switch to Watch", onClick = onSwitch,
            )
        }
    }
    if (bump.all && genres != null) MugiAllTags(genres.genres, wish) { bump.all = false; bump.set(genres.source, it) }
    // Silent Reveal prompt (same as the old island): capsule or PIN pad above the dock
    androidx.compose.runtime.DisposableEffect(holdReveal) {
        if (holdReveal) MugiReveal.padHosts.intValue += 1
        onDispose { if (holdReveal) MugiReveal.padHosts.intValue -= 1 }
    }
    if (holdReveal && MugiReveal.asking.value && MugiReveal.pinEntry.value) {
        MugiPinPage()
    } else if (holdReveal && MugiReveal.asking.value) {
        val pinPad = false
        val revealReduce = remember { reduceMotion(context) }
        androidx.compose.ui.window.Popup(
            alignment = Alignment.BottomCenter,
            offset = androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { -(ReadFoldDockHeight + ReadWheelHeight * wheel + 8.dp).roundToPx() }),
            onDismissRequest = if (pinPad) ({ MugiReveal.cancelPin() }) else null,
            properties = androidx.compose.ui.window.PopupProperties(focusable = pinPad, dismissOnBackPress = pinPad, dismissOnClickOutside = false),
        ) {
            if (pinPad) {
                MugiRevealPinPad(modern = true, showBeam = false)
            } else {
                MugiRevealCapsule(modern = true, reduce = revealReduce, showBeam = false)
            }
        }
    }
}

/** The island over [covers], as it looks with the slider where it is now. Nothing in it can be tapped. */
@Composable
internal fun MugiIslandPreview(covers: List<tachiyomi.domain.manga.model.Manga>, modifier: Modifier = Modifier) {
    val haze = dev.chrisbanes.haze.rememberHazeState()
    val shape = RoundedCornerShape(36.dp)
    val glass = !MugiIslandGlass.dark
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF0A0A0B)), contentAlignment = Alignment.BottomCenter) {
        Row(Modifier.matchParentSize().hazeSource(haze).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val plain = listOf(0xFF58A4A0 to 0xFF0F3D3E, 0xFFE07A5F to 0xFF1C2B4A, 0xFFD1495B to 0xFF3D1F47)
            repeat(3) { i ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(Brush.verticalGradient(listOf(Color(plain[i].first), Color(plain[i].second))))) {
                    covers.getOrNull(i)?.let { eu.kanade.presentation.manga.components.MangaCover.Book(data = it.asMangaCover(), modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(14.dp)) }
                }
            }
        }
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 8.dp).fillMaxWidth().height(ReadFoldDockHeight)
                .then(if (glass) Modifier.mugiFrostedGlass(shape, false, backdrop = haze, clear = MugiIslandGlass.tint, soft = MugiIslandGlass.blur) else Modifier.mugiFrostedGlass(shape, false, backdrop = haze).readBarColor(false))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReadBarPages(MugiReadPages(current = MugiReadPages.Page.LIBRARY, updates = 0, home = true, open = {}), eu.kanade.presentation.components.MugiAccent.now, wheelOn = false, shadow = glass)
            Box(Modifier.width(1.dp).height(34.dp).background(Color(0x38FFFFFF)))
            ReadBarButton(label = "Worlds", icon = Icons.Filled.ViewCarousel, selected = false, accent = eu.kanade.presentation.components.MugiAccent.now, modifier = Modifier.weight(1f), action = "", shadow = glass) {}
        }
        // only a picture
        Box(Modifier.matchParentSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {})
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ReadBarPages(
    pages: MugiReadPages, accent: Color, wheelOn: Boolean,
    /** Holding Library while you're on it: your private books (the wheel above does the same). */
    onHoldLibrary: (() -> Unit)? = null,
    shadow: Boolean = false,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    pages.shown.forEach { p ->
        val here = p == pages.current
        val library = p == MugiReadPages.Page.LIBRARY
        // scrolled far down on Home: this button brings you back up
        val up = if (here && p == MugiReadPages.Page.HOME) MugiTopWay.now.value else null
        ReadBarButton(
            label = if (up != null) "Top" else p.label,
            icon = if (up != null) Icons.Filled.ArrowUpward else when (p) {
                MugiReadPages.Page.LIBRARY -> Icons.AutoMirrored.Filled.MenuBook
                MugiReadPages.Page.HOME -> Icons.Filled.Home
                MugiReadPages.Page.SETTINGS -> Icons.Filled.Settings
                MugiReadPages.Page.UPDATES -> Icons.Filled.Notifications
                MugiReadPages.Page.FRIENDS -> Icons.Outlined.Groups
            },
            selected = here, accent = accent, modifier = Modifier.weight(1f), shadow = shadow,
            count = if (p == MugiReadPages.Page.UPDATES) pages.updates else 0,
            // the wheel is in here
            star = library && here && !wheelOn && !MugiReadWheelRow.libraryClosed(),
            onHold = if (library && here) onHoldLibrary else null,
            action = when {
                library && here -> if (wheelOn) "Put the wheel away" else "Show the wheel"
                up != null -> "Return to top"
                p == MugiReadPages.Page.HOME && here -> "Search"
                else -> "Open ${p.label}"
            },
        ) { if (up != null) scope.launch { up.go() } else if (library && here) MugiReadWheelRow.toggle(context) else pages.open(p) }
    }
}

/**
 * The Library's bar on the Friends page (and on Downloads), which the Watch side draws: the same buttons, none lit (Friends opens from the top of the pages). [onPage] gets
 * the page to go back to the Library on.
 */
@Composable
fun MugiFriendsBar(
    onPage: (MugiReadPages.Page) -> Unit, onWorlds: () -> Unit, modifier: Modifier = Modifier,
    updates: Int = eu.kanade.presentation.library.components.MugiShelves.unseen,
) {
    val accent = eu.kanade.presentation.components.MugiAccent.now
    val pages = MugiReadPages(
        current = MugiReadPages.Page.FRIENDS,
        updates = updates,
        home = !eu.kanade.tachiyomi.mugi.MugiSafety.isKids,
        open = onPage,
    )
    val shape = RoundedCornerShape(36.dp)
    Box(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        Row(
            // nothing behind it can be blurred here, so it's solid enough to read over a list
            Modifier.widthIn(max = 560.dp).fillMaxWidth().height(ReadFoldDockHeight).mugiFrostedGlass(shape, false, blur = false).then(if (MugiGlass.light) Modifier else Modifier.readBarColor(false)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReadBarPages(pages, accent, wheelOn = true)
            val worlds = eu.kanade.tachiyomi.EmbeddedHost.worldsOn
            Box(Modifier.width(1.dp).height(34.dp).background(Color(0x38FFFFFF)))
            ReadBarButton(
                label = if (worlds) "Worlds" else "Watch", icon = if (worlds) Icons.Filled.ViewCarousel else Icons.Outlined.SmartDisplay,
                selected = false, accent = accent, modifier = Modifier.weight(1f), action = if (worlds) "Open worlds" else "Switch to Watch", onClick = onWorlds,
            )
        }
    }
}

private val IslandGlassText = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xE6000000), Offset(0f, 1f), 9f))

@Composable
private fun ReadBarButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    modifier: Modifier,
    action: String,
    count: Int = 0,
    star: Boolean = false,
    enabled: Boolean = true,
    shadow: Boolean = false,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    // holding Library: a ring fills around it until it asks for you
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val ring = remember { androidx.compose.animation.core.Animatable(0f) }
    val holdMs = androidx.compose.ui.platform.LocalViewConfiguration.current.longPressTimeoutMillis.toInt()
    androidx.compose.runtime.LaunchedEffect(pressed, onHold != null) {
        if (pressed && onHold != null) ring.animateTo(1f, tween(holdMs, easing = androidx.compose.animation.core.LinearEasing)) else ring.snapTo(0f)
    }
    // the picked page is a brighter piece of glass on the regular side; the Private Library keeps its red line
    val glass = !MugiIslandLook.secretNow()
    val bright = glass && MugiGlass.light
    val color = if (bright) MugiGlass.ink else if (selected) Color.White else if (shadow) Color(0xF2FFFFFF) else Color(0xD1FFFFFF)
    Column(
        modifier.fillMaxHeight()
            .then(if (glass) Modifier.padding(horizontal = 1.dp, vertical = 4.dp).then(if (selected) Modifier.mugiGlass(RoundedCornerShape(50), on = true) else Modifier.clip(RoundedCornerShape(50))) else Modifier.clip(RoundedCornerShape(24.dp)))
            .combinedClickable(
                interactionSource = press, indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = action,
                onLongClick = onHold?.let { h -> { runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; h() } },
                onClick = onClick,
            )
            .semantics { contentDescription = if (count > 0) "$label, $count" else label; this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.drawBehind {
                // over a bright cover a white icon needs something dark behind it
                if (shadow && !bright && !(glass && selected)) {
                    val soft = 25.dp.toPx()
                    drawCircle(Brush.radialGradient(0f to Color(0x7A000000), 0.45f to Color(0x4D000000), 1f to Color.Transparent, center = center, radius = soft), soft, center)
                }
                // a plain tap is over before this shows
                val t = ((ring.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
                if (t > 0f) {
                    val r = 19.dp.toPx()
                    drawArc(
                        accent, -90f, 360f * t, false, topLeft = Offset(center.x - r, center.y - r),
                        size = androidx.compose.ui.geometry.Size(r * 2, r * 2), style = Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                }
            },
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.size(21.dp))
            if (count > 0) Text(
                if (count > 99) "99+" else "$count", color = if (glass) MugiGlass.OnNew else Color(0xFF2A0508), fontSize = 10.sp, lineHeight = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.align(Alignment.TopStart).offset(x = 13.dp, y = (-5).dp).clip(CircleShape).background(if (glass) MugiGlass.New else accent).widthIn(min = 15.dp).padding(horizontal = 3.dp),
            )
            if (star) androidx.compose.foundation.Canvas(Modifier.align(Alignment.TopStart).offset(x = 17.dp, y = (-7).dp).size(14.dp)) { drawDockStar(if (bright) MugiGlass.progress else if (glass) Color.White else accent, center, 0.85f) }
        }
        Text(
            label, color = color, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1,
            style = androidx.compose.material3.LocalTextStyle.current.let { if (shadow && !bright) it.merge(IslandGlassText) else it },
        )
        if (!glass) Box(Modifier.padding(top = 2.dp).width(18.dp).height(3.dp).clip(CircleShape).background(if (selected) accent else Color.Transparent))
    }
}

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
    /** A tap near the star puts the wheel away. */
    onStar: () -> Unit,
    modifier: Modifier,
) {
    val W = eu.kanade.presentation.library.components.MugiWheel
    val starTap by rememberUpdatedState(onStar)
    val holdOn by rememberUpdatedState(holdReveal)
    val hold by rememberUpdatedState(onHold)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .semantics {
                contentDescription = if (books.isEmpty()) "Library wheel" else "Thumbwheel: drag sideways through ${books.size} books"
                customActions = listOfNotNull(
                    CustomAccessibilityAction("Put the wheel away") { starTap(); true },
                    if (holdOn) CustomAccessibilityAction("Secret Library") { hold(); true } else null,
                )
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
                    if (!dragging) {
                        // near the star: put the wheel away. Any other tap / cancel stays in the Library
                        if (outcome == "up" && down.position.y <= 32.dp.toPx() && kotlin.math.abs(down.position.x - size.width / 2f) <= 54.dp.toPx()) starTap()
                        return@awaitEachGesture
                    }
                    // 2) the wheel
                    MugiReadScrollGuard.frozen = true
                    W.dismissPreview()
                    val startIndex = (W.cursor ?: W.focused()).coerceIn(0, books.size - 1)
                    var position = startIndex.toFloat()
                    var travelled = 0f
                    var sinceMark = 0f
                    var lastX = down.position.x
                    val dragStartAt = android.os.SystemClock.uptimeMillis()
                    W.moved(dragStartAt)
                    W.preview.value = startIndex
                    W.follow(startIndex)
                    var edgeJob: kotlinx.coroutines.Job? = null
                    var edgeDirection = 0
                    fun setIndex(f: Float) {
                        val before = (position + 0.5f).toInt()
                        position = f.coerceIn(0f, books.size - 1f)
                        val now = (position + 0.5f).toInt()
                        W.preview.value = now
                        if (now != before) {
                            W.follow(now)
                            W.moved(android.os.SystemClock.uptimeMillis())
                            runCatching { (context as? android.app.Activity)?.window?.decorView?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
                        }
                    }
                    var released = false
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) { released = true; break }
                            val dx = c.position.x - lastX
                            lastX = c.position.x
                            c.consume()
                            travelled += kotlin.math.abs(dx)
                            sinceMark += dx
                            if (kotlin.math.abs(sinceMark) >= still) { sinceMark = 0f; W.moved(android.os.SystemClock.uptimeMillis()) }
                            setIndex(position + dx / step)
                            // continuous travel near the ends of the track
                            val dir = MugiWheelTravel.edgeDirection(c.position.x, size.width.toFloat())
                            if (dir != edgeDirection) {
                                edgeJob?.cancel()
                                edgeJob = null
                                edgeDirection = dir
                            }
                            val roundedIndex = (position + 0.5f).toInt()
                            if (dir != 0 && roundedIndex + dir in books.indices && edgeJob?.isActive != true) {
                                edgeJob = scope.launch {
                                    var wait = 120L
                                    while (true) {
                                        kotlinx.coroutines.delay(wait)
                                        wait = (wait - 6L).coerceAtLeast(35L)
                                        val next = ((position + 0.5f).toInt() + dir).coerceIn(books.indices)
                                        if (next == (position + 0.5f).toInt()) break
                                        setIndex(next.toFloat())
                                        travelled += step
                                    }
                                }
                            }
                        }
                    } finally {
                        edgeJob?.cancel()
                        MugiReadScrollGuard.frozen = false
                    }
                    val now = (position + 0.5f).toInt().coerceIn(0, books.size - 1)
                    W.cursor = now
                    val heldLong = android.os.SystemClock.uptimeMillis() - W.lastMoveAt.longValue >= W.HOLD_MS
                    val deliberate = released && (now != startIndex || travelled >= step || heldLong)
                    if (deliberate && !heldLong && !MugiIslandLook.secretNow()) {
                        // regular side (owner, Dec 30): the card stays with Continue and Preview until you're done with the dial
                        W.arrowBrowsing.value = true
                        W.preview.value = now
                    } else if (deliberate) {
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
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            drawDockStar(accent, Offset(size.width / 2, 14.dp.toPx()), 1.25f)
            val n = 15
            val tick = 1.15.dp.toPx()
            val cy = size.height / 2 + 8.dp.toPx()
            val pad = minOf(10.dp.toPx(), size.width / 4)
            val span = size.width - pad * 2
            val tickHalfHeight = 5.dp.toPx()
            val markerHalfHeight = 10.dp.toPx()
            for (i in 0 until n) {
                val x = pad + span * i / (n - 1)
                val fromMid = kotlin.math.abs(i - (n - 1) / 2f) / ((n - 1) / 2f)
                drawLine((if (MugiGlass.light) MugiGlass.ink else Color(0xFFE9F2FF)).copy(alpha = 0.85f - 0.45f * fromMid), Offset(x, cy - tickHalfHeight), Offset(x, cy + tickHalfHeight), tick, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            val kx = pad + span * marker
            drawLine(accent.copy(alpha = 0.18f), Offset(kx, cy - markerHalfHeight), Offset(kx, cy + markerHalfHeight), 10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(accent.copy(alpha = 0.35f), Offset(kx, cy - markerHalfHeight), Offset(kx, cy + markerHalfHeight), 5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(if (MugiGlass.light) accent else Color(0xFFFDF6F6), Offset(kx, cy - markerHalfHeight), Offset(kx, cy + markerHalfHeight), 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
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

@Composable
private fun FoldSignCell(
    sign: String,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier.width(44.dp).height(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                .then(if (MugiIslandLook.secretNow()) Modifier.readDockControlGlass() else Modifier.mugiGlass(CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            Text(sign, color = if (MugiGlass.light) MugiGlass.ink else Color(0xFFF2F6FF), fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light)
        }
    }
}

/** Words on the cover's see-through glass keep a soft navy shadow, so they read over bright clouds. */
private val CoverGlassText = androidx.compose.ui.text.TextStyle(
    shadow = androidx.compose.ui.graphics.Shadow(Color(0xC42E2E30), Offset(0f, 2f), 8f),
)

/**
 * The Library cover's bubble glass (owner, Dec 23): the sky shows through, a shine along the top, light pooling at the
 * bottom and a bright rim. [round] = the Worlds bubble; otherwise the long bar around it.
 */
private fun Modifier.coverBubbleGlass(shape: androidx.compose.ui.graphics.Shape, round: Boolean): Modifier = clip(shape)
    .drawBehind {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.verticalGradient(
                0f to Color(0x61DEDEE1), 0.42f to Color(0x57848487), 0.72f to Color(0x753F3F42), 1f to Color(0x80ACACAF),
            ),
        )
        // light pooling at the bottom
        val pool = if (round) h * 0.26f else h * 0.36f
        val poolWide = if (round) w * 0.30f else w * 0.34f
        val foot = Offset(w / 2f, if (round) h * 0.88f else h)
        withTransform({ scale(poolWide / pool, 1f, foot) }) {
            drawCircle(Brush.radialGradient(listOf(Color(0x8CD4D4D7), Color.Transparent), center = foot, radius = pool), pool, foot)
        }
        // the shine
        if (round) {
            drawOval(
                Brush.verticalGradient(listOf(Color(0xB8FFFFFF), Color(0x08FFFFFF)), startY = h * 0.05f, endY = h * 0.41f),
                topLeft = Offset(w * 0.18f, h * 0.05f), size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.36f),
            )
        } else {
            val top = 3.dp.toPx()
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0x73EAF6FF), Color(0x05EAF6FF)), startY = top, endY = top + h * 0.40f),
                topLeft = Offset(h * 0.22f, top), size = androidx.compose.ui.geometry.Size(w - h * 0.44f, h * 0.40f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.20f),
            )
        }
    }
    .border(
        1.dp,
        Brush.verticalGradient(
            0f to Color(0xF2FFFFFF), 0.45f to Color(0x73C0C0C3), 0.70f to Color(0x8CBFBFC2), 1f to Color(0xF2D6F4FF),
        ),
        shape,
    )

private fun Modifier.readDockControlGlass(): Modifier = clip(CircleShape)
    .background(Brush.verticalGradient(listOf(Color(0x4DDDEBFF), Color(0x14222224), Color(0x36929295))))
    .border(1.dp, Brush.verticalGradient(listOf(Color(0xDBECF5FF), Color(0x88AEAEB1))), CircleShape)

/** The Read side's backdrop for frosted glass (set by HomeScreen around the page content; null = tinted fallback). */
object MugiReadHaze {
    val state = androidx.compose.runtime.mutableStateOf<dev.chrisbanes.haze.HazeState?>(null)
}

/**
 * Frosted Library glass with a dark body and small reflections along the edge. Haze samples the page
 * where supported. Older devices and the lock screen use a dense tint. Secret Library uses a red palette.
 */
@Composable
internal fun Modifier.mugiFrostedGlass(
    shape: androidx.compose.ui.graphics.Shape,
    secret: Boolean,
    blur: Boolean = true,
    backdrop: dev.chrisbanes.haze.HazeState? = MugiReadHaze.state.value,
    /** Clear glass (owner, Dec 29): you see what's behind it, only a touch soft. Above 0 = how dark its tint is. */
    clear: Float = 0f,
    soft: androidx.compose.ui.unit.Dp = 1.5.dp,
): Modifier {
    // Never sample the shelf behind the lock screen.
    val haze = backdrop.takeIf { blur }
    val bright = MugiGlass.light && !secret
    val tint = when {
        bright -> Color.White.copy(alpha = 0.72f)
        clear > 0f -> (if (secret) Color(0xFF2A0C16) else Color(0xFF0E0E11)).copy(alpha = clear)
        secret -> Color(0x852A0C16)
        else -> Color(0x8C1B1B1E)
    }
    val fallback = if (bright) Color(0xF5FFFAF6) else if (secret) Color(0xF51E0A12) else Color(0xF517171A)
    val frost = if (haze != null) {
        Modifier.hazeEffect(state = haze) {
            blurRadius = if (clear > 0f) soft else 22.dp
            backgroundColor = if (bright) Color.White else Color(0xFF0F0F11)
            tints = listOf(dev.chrisbanes.haze.HazeTint(tint))
            fallbackTint = dev.chrisbanes.haze.HazeTint(fallback)
            noiseFactor = 0f
        }
    } else {
        Modifier.background(fallback)
    }
    return this.then(
        Modifier.drawWithContent {
            // the frosted layer is drawn by the clipped child below; here: nothing behind, rim on top
            drawContent()
            drawDockRim(shape, secret)
        }.then(Modifier.clip(shape).then(frost).drawBehind { drawDockBody(shape, secret) }),
    )
}

private fun dockViolet(secret: Boolean) = if (secret) Color(0xFFFF4D66) else Color(0xFF8E9096)

private fun dockCyan(secret: Boolean) = if (secret) Color(0xFFFF9AA4) else Color(0xFFD6D7DB)

/** A quiet outline with soft pools of reflected light near the rim. */
internal fun Modifier.mugiDockGlow(shape: androidx.compose.ui.graphics.Shape, secret: Boolean): Modifier = drawBehind {
    // black and gray pages have no colored light; only the Private Library glows (red)
    if (!secret) return@drawBehind
    val violet = dockViolet(secret)
    val cyan = dockCyan(secret)
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(outline, violet.copy(alpha = 0.07f), style = Stroke(10.dp.toPx()))
    val radius = size.height * 0.52f
    drawDockBloom(Offset(size.width * 0.48f, 0f), radius, cyan.copy(alpha = 0.20f))
    drawDockBloom(Offset(size.width * 0.30f, size.height), radius, violet.copy(alpha = 0.22f))
    drawDockBloom(Offset(size.width * 0.76f, size.height), radius, cyan.copy(alpha = 0.16f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDockBloom(
    point: Offset,
    radius: Float,
    tint: Color,
) {
    drawCircle(Brush.radialGradient(listOf(tint, Color.Transparent), point, radius), radius, point)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDockBody(shape: androidx.compose.ui.graphics.Shape, secret: Boolean) {
    val outline = shape.createOutline(size, layoutDirection, this)
    val cyan = dockCyan(secret)
    val violet = dockViolet(secret)
    drawOutline(
        outline,
        Brush.verticalGradient(
            0f to cyan.copy(alpha = 0.09f),
            0.36f to Color.Transparent,
            0.72f to Color.Transparent,
            1f to violet.copy(alpha = 0.10f),
        ),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDockRim(shape: androidx.compose.ui.graphics.Shape, secret: Boolean) {
    val violet = dockViolet(secret)
    val cyan = dockCyan(secret)
    val stroke = 1.dp.toPx()
    val inner = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
    val outline = shape.createOutline(inner, layoutDirection, this)
    val edge = Stroke(stroke)
    val radius = inner.height * 0.58f
    translate(stroke / 2, stroke / 2) {
        drawOutline(
            outline,
            Brush.verticalGradient(
                0f to Color(0xFFD6D7DB).copy(alpha = 0.48f),
                0.5f to violet.copy(alpha = 0.30f),
                1f to Color(0xFFD6D7DB).copy(alpha = 0.28f),
            ),
            style = edge,
        )
        val reflections = listOf(
            Offset(inner.width * 0.34f, 0f) to violet.copy(alpha = 0.62f),
            Offset(inner.width * 0.49f, 0f) to cyan.copy(alpha = 0.88f),
            Offset(inner.width * 0.30f, inner.height) to violet.copy(alpha = 0.75f),
            Offset(inner.width * 0.75f, inner.height) to cyan.copy(alpha = 0.72f),
        )
        for ((point, tint) in reflections) {
            drawOutline(
                outline,
                Brush.radialGradient(listOf(tint, Color.Transparent), point, radius),
                style = edge,
            )
        }
    }
}

/** Fixed guide above the ticks; the book marker moves independently. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDockStar(accent: Color, point: Offset, scale: Float = 1f) {
    val sx = point.x
    val sy = point.y
    val glowRadius = 13.dp.toPx() * scale
    drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), point, glowRadius), glowRadius, point)
    val r = 7.dp.toPx() * scale
    val k = 1.8.dp.toPx() * scale
    val star = androidx.compose.ui.graphics.Path().apply {
        moveTo(sx, sy - r); lineTo(sx + k, sy - k); lineTo(sx + r, sy); lineTo(sx + k, sy + k)
        lineTo(sx, sy + r); lineTo(sx - k, sy + k); lineTo(sx - r, sy); lineTo(sx - k, sy - k); close()
    }
    drawPath(star, Color.White.copy(alpha = 0.9f))
    drawPath(star, accent.copy(alpha = 0.75f))
}

/** The reading island's glass for cards and pills inside a page (no blur sampling there; red for the Secret Library). */
@Composable
fun mugiIslandGlass(shape: androidx.compose.ui.graphics.Shape, secret: Boolean): Modifier =
    Modifier.mugiFrostedGlass(shape, secret = secret, blur = false)

/** A page card in the island's glass, with the island's soft outer glow (Reading source card). */
@Composable
fun mugiIslandCard(shape: androidx.compose.ui.graphics.Shape, secret: Boolean): Modifier =
    Modifier.mugiDockGlow(shape, secret).mugiFrostedGlass(shape, secret = secret, blur = false)

/**
 * The picked option inside an island-glass card (owner 39235, option A): lit violet glass with a bright violet rim and
 * a soft glow, so it stands out from the card; red on a Secret Library book.
 */
fun mugiLitPick(shape: androidx.compose.ui.graphics.Shape, secret: Boolean): Modifier {
    // the picked button: outlined in red, never filled (owner, Dec 27)
    if (!secret) return Modifier.mugiPick(true, shape, eu.kanade.presentation.components.MugiAccent.now)
    val hue = Color(0xFFFF5A6E)
    val rim = Color(0xFFFFB3BC)
    return Modifier
        .drawBehind {
            val o = shape.createOutline(size, layoutDirection, this)
            drawOutline(o, hue.copy(alpha = 0.18f), style = Stroke(10.dp.toPx()))
            drawOutline(o, hue.copy(alpha = 0.28f), style = Stroke(5.dp.toPx()))
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(hue.copy(alpha = 0.45f), hue.copy(alpha = 0.24f))))
        .border(2.dp, rim.copy(alpha = 0.95f), shape)
}
