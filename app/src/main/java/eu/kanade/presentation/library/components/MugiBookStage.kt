package eu.kanade.presentation.library.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * The books of Continue Reading as real ones (owner's own picture, Jan 2): your covers laid on the sides of a book, its fold,
 * its pages, light and shadow. All of it is drawn in one go and follows the finger, so nothing is laid out again while you swipe.
 */

/** Pure (tested): how one book stands. Corners from the top left, clockwise, in a picture 1274 wide and 640 high. */
internal class MugiStand(val cover: FloatArray, val pages: FloatArray, val dark: Float, val alpha: Float) {
    fun toward(o: MugiStand, t: Float) = MugiStand(
        FloatArray(8) { cover[it] + (o.cover[it] - cover[it]) * t }, FloatArray(4) { pages[it] + (o.pages[it] - pages[it]) * t },
        dark + (o.dark - dark) * t, alpha + (o.alpha - alpha) * t,
    )
}

internal enum class MugiScene(private val first: Int, private val stands: List<MugiStand>, val mirror: Float, val round: Boolean, val tag: Offset) {
    /** Five books side by side, all as thick. */
    ROW(
        -3,
        listOf(
            stand(-190f, 112f, 20f, 130f, 20f, 508f, -190f, 516f, dark = 0.2f, alpha = 0f),
            stand(38f, 100f, 262f, 121f, 262f, 514f, 38f, 522f, dark = 0.16f),
            stand(155f, 58f, 470f, 91f, 470f, 515f, 155f, 534f, dark = 0.08f),
            stand(440f, 30f, 827f, 18f, 827f, 562f, 440f, 548f, out = 857f, outTop = 36f, outEnd = 549f),
            stand(818f, 92f, 1110f, 58f, 1110f, 538f, 818f, 518f, out = 1143f, outTop = 72f, outEnd = 529f, dark = 0.06f),
            stand(1000f, 127f, 1242f, 100f, 1242f, 524f, 1000f, 511f, out = 1264f, outTop = 110f, outEnd = 516f, dark = 0.14f),
            stand(1254f, 134f, 1464f, 112f, 1464f, 516f, 1254f, 508f, out = 1484f, outTop = 120f, outEnd = 510f, dark = 0.2f, alpha = 0f),
        ),
        0.5f, false, Offset(728f, 470f),
    ),

    /** On a round glass plate that turns. */
    TABLE(
        -2,
        listOf(
            stand(360f, 128f, 500f, 140f, 500f, 440f, 360f, 446f, dark = 0.34f, alpha = -0.6f),
            stand(176f, 82f, 389f, 124f, 389f, 490f, 176f, 500f, dark = 0.1f),
            stand(445f, 30f, 808f, 18f, 808f, 545f, 445f, 535f, out = 837f, outTop = 38f, outEnd = 531f),
            stand(860f, 124f, 1113f, 80f, 1113f, 512f, 860f, 491f, out = 1139f, outTop = 94f, outEnd = 504f, dark = 0.06f),
            stand(774f, 140f, 914f, 128f, 914f, 446f, 774f, 440f, out = 920f, outTop = 132f, outEnd = 442f, dark = 0.34f, alpha = -0.6f),
        ),
        0.42f, true, Offset(717f, 470f),
    ),

    /** The one you read faces you, the others stand like doors beside it. */
    MIRROR(
        -3,
        listOf(
            stand(-150f, 84f, 50f, 110f, 50f, 508f, -150f, 540f, dark = 0.3f, alpha = 0f),
            stand(62f, 58f, 280f, 90f, 280f, 520f, 62f, 552f, dark = 0.24f),
            stand(180f, 30f, 405f, 68f, 405f, 540f, 180f, 568f, dark = 0.1f),
            stand(440f, 24f, 834f, 24f, 834f, 560f, 440f, 560f),
            stand(869f, 68f, 1094f, 30f, 1094f, 568f, 869f, 540f, dark = 0.1f),
            stand(994f, 90f, 1212f, 58f, 1212f, 552f, 994f, 520f, dark = 0.24f),
            stand(1224f, 110f, 1424f, 84f, 1424f, 540f, 1224f, 508f, dark = 0.3f, alpha = 0f),
        ),
        0.55f, false, Offset(722f, 486f),
    ),

    /** One line that goes back into the page; the front one flies off to the side. */
    LINE(
        -1,
        listOf(
            stand(-640f, -30f, -180f, 30f, -180f, 590f, -640f, 660f, alpha = -0.4f),
            stand(69f, 16f, 487f, 28f, 487f, 560f, 69f, 600f),
            stand(330f, 20f, 706f, 27f, 706f, 529f, 330f, 558f, dark = 0.08f),
            stand(560f, 22f, 897f, 28f, 897f, 502f, 560f, 528f, dark = 0.15f),
            stand(760f, 24f, 1066f, 30f, 1066f, 471f, 760f, 498f, dark = 0.22f),
            stand(935f, 26f, 1217f, 32f, 1217f, 446f, 935f, 470f, dark = 0.28f),
            stand(1100f, 28f, 1360f, 34f, 1360f, 424f, 1100f, 446f, dark = 0.34f, alpha = -0.5f),
        ),
        0f, false, Offset(372f, 520f),
    );

    /** [d] books away from the one in front; null = out of sight. */
    fun at(d: Float): MugiStand? {
        val p = d - first
        if (p < 0f || p > stands.lastIndex) return null
        val i = p.toInt().coerceAtMost(stands.lastIndex - 1)
        return stands[i].toward(stands[i + 1], p - i).takeIf { it.alpha > 0.01f }
    }

    /** The last book stands next to the first, so both sides are always full; a line that goes away has an end. */
    val loops: Boolean get() = this != LINE

    /** The same with few books: one that goes from the far right to the far left is out of sight while it does. */
    fun at(d: Float, count: Int): MugiStand? {
        val s = at(d) ?: return null
        if (!loops || count < 3) return s
        val left = ((count / 2f - abs(d)) * 2f).coerceIn(0f, 1f)
        return if (left >= 1f) s else if (left <= 0.01f) null else MugiStand(s.cover, s.pages, s.dark, s.alpha * left)
    }

    /** What lies on top when two books are in the same spot: the lowest is drawn last. */
    fun depth(d: Float): Float = if (this == LINE) d else abs(d)
}

private fun stand(
    ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float,
    out: Float = bx, outTop: Float = by, outEnd: Float = cy, dark: Float = 0f, alpha: Float = 1f,
) = MugiStand(floatArrayOf(ax, ay, bx, by, cx, cy, dx, dy), floatArrayOf(out, outTop, out, outEnd), dark, alpha)

/** Pure (tested): how many books [i] is from [at]; on the turning plate the last one stands next to the first. */
internal fun mugiAway(i: Int, at: Float, count: Int, round: Boolean): Float {
    val d = i - at
    if (!round || count < 3) return d
    val r = ((d % count) + count) % count
    return if (r > count / 2f) r - count else r
}

/** Where the row is and where it goes; the drawing reads [at]. */
@Stable
internal class MugiSlide(front: Int) {
    val at = Animatable(front.toFloat())
    var goal by mutableFloatStateOf(front.toFloat())
    var sliding by mutableStateOf(false)
}

/** Swiping with everything between two books, shared by all styles that are drawn. */
@Composable
internal fun rememberMugiSlide(front: Int, count: Int, round: Boolean, step: Dp, enabled: Boolean, onFront: (Int) -> Unit): Pair<MugiSlide, Modifier> {
    val slide = remember { MugiSlide(front) }
    val scope = rememberCoroutineScope()
    val turn by rememberUpdatedState(onFront)
    val still = LocalContext.current.let { c -> remember { mugiReduceMotion(c) } }
    // where the finger is right now: the drawing follows a moment later, and a quick swipe was over before it did
    val hand = remember { floatArrayOf(0f) }
    val wraps = round && count > 2
    LaunchedEffect(front, count) { if (Math.floorMod(round(slide.goal).toInt(), max(count, 1)) != front) slide.goal = front.toFloat() }
    LaunchedEffect(slide.goal, slide.sliding) {
        if (!slide.sliding && slide.at.value != slide.goal) if (still) slide.at.snapTo(slide.goal) else slide.at.animateTo(slide.goal, spring(stiffness = 240f, dampingRatio = 0.9f))
    }
    val one = with(LocalDensity.current) { step.toPx() }
    return slide to Modifier.draggable(
        state = rememberDraggableState { dx ->
            hand[0] = (hand[0] - dx / one).let { if (wraps) it else it.coerceIn(-0.3f, count - 1 + 0.3f) }
            val to = hand[0]
            scope.launch { slide.at.snapTo(to) }
        },
        orientation = Orientation.Horizontal, enabled = enabled && count > 1,
        onDragStarted = { hand[0] = slide.at.value; slide.sliding = true },
        onDragStopped = { v ->
            val to = round(hand[0] - (v / one * 0.18f).coerceIn(-1.4f, 1.4f)).let { if (wraps) it else it.coerceIn(0f, (count - 1).toFloat()) }
            slide.goal = to
            slide.sliding = false
            turn(Math.floorMod(to.toInt(), count))
        },
    )
}

/** The covers that can be seen, as pictures to lay on the books. */
@Composable
private fun covers(entries: List<ContinueEntry>, front: Int, round: Boolean, near: Int): Map<Int, Painter> {
    val context = LocalContext.current
    val all = HashMap<Int, Painter>()
    entries.forEachIndexed { i, e ->
        if (abs(mugiAway(i, front.toFloat(), entries.size, round)) <= near) key(e.mangaId) {
            all[i] = rememberAsyncImagePainter(remember(e.cover) { ImageRequest.Builder(context).data(e.cover).size(480, 680).precision(Precision.INEXACT).build() })
        }
    }
    return all
}

@Composable
internal fun MugiBookStage(scene: MugiScene, entries: List<ContinueEntry>, front: Int, tall: Dp, enabled: Boolean, go: ContinueActions, onFront: (Int) -> Unit) {
    val (slide, swipe) = rememberMugiSlide(front, entries.size, scene.loops, tall * if (scene == MugiScene.LINE) 0.5f else 0.62f, enabled, onFront)
    val pictures = covers(entries, front, scene.loops, if (scene == MugiScene.LINE) 6 else 4)
    val turn by rememberUpdatedState(onFront)
    val tools = remember { Tools() }
    fun away(i: Int) = mugiAway(i, slide.at.value, entries.size, scene.loops)
    fun bring(i: Int) { slide.goal = slide.goal + round(mugiAway(i, slide.goal, entries.size, scene.loops)); turn(i) }
    val e = entries[front]
    Box(
        Modifier.fillMaxWidth().height(tall).clipToBounds().then(swipe)
            .pointerInput(entries, enabled, front) {
                if (enabled) detectTapGestures { p ->
                    val u = size.height / 640f
                    val x = (p.x - size.width / 2f) / u + 637f
                    val hit = entries.indices.mapNotNull { i -> scene.at(away(i), entries.size)?.let { s -> Triple(i, s, scene.depth(away(i))) } }.sortedBy { it.third }
                        .firstOrNull { (_, s, _) -> x in s.cover[0]..max(s.pages[0], s.cover[2]) } ?: return@detectTapGestures
                    if (hit.first == front) go.info(e) else bring(hit.first)
                }
            }
            .semantics {
                contentDescription = "${e.title}, ${front + 1} of ${entries.size}"
                onClick("Book details") { go.info(e); true }
                customActions = listOfNotNull(
                    if (front < entries.lastIndex) CustomAccessibilityAction("Next book") { bring(front + 1); true } else null,
                    if (front > 0) CustomAccessibilityAction("Previous book") { bring(front - 1); true } else null,
                )
            }
            .drawBehind {
                val u = size.height / 640f
                val at = slide.at.value
                translate(size.width / 2f - 637f * u, 0f) {
                    scale(u, u, Offset.Zero) {
                        val seen = entries.indices.mapNotNull { i -> mugiAway(i, at, entries.size, scene.loops).let { d -> scene.at(d, entries.size)?.let { s -> Triple(i, s, scene.depth(d)) } } }.sortedByDescending { it.third }
                        if (scene.round) plate(at) else if (scene.mirror > 0f) floor()
                        seen.forEach { (_, s, _) -> standing(s) }
                        if (scene.mirror > 0f) mirrored(seen.map { it.second to pictures[it.first] }, scene, tools)
                        seen.forEach { (i, s, _) -> book(s, pictures[i], tools, scene != MugiScene.MIRROR && scene != MugiScene.LINE) }
                    }
                }
            },
    ) {
        val fresh = go.fresh(e)
        if (fresh > 0) MugiNewTag(
            fresh, big = true,
            modifier = Modifier.align(Alignment.TopCenter).offset(x = tall * ((scene.tag.x - 637f) / 640f), y = tall * (scene.tag.y / 640f) - 14.dp)
                .graphicsLayer { alpha = 1f - (abs(mugiAway(front, slide.at.value, entries.size, scene.loops)) * 3f).coerceIn(0f, 1f) },
        )
    }
}

// ---- drawing; everything in the measure of the 1274 x 640 picture ----

/** Kept between frames: nothing new is made while you swipe. */
private class Tools {
    val matrix = android.graphics.Matrix()
    val from = FloatArray(8)
    val to = FloatArray(8)
    val shape = Path()
    val paint = Paint()
}

private const val W = 300f
private const val H = 411f

/** What [draw] puts on a sheet [w] by [h] lies on the four corners in [tools].to. */
private inline fun DrawScope.onSide(tools: Tools, w: Float, top: Float, h: Float, draw: DrawScope.() -> Unit) {
    val f = tools.from
    f[0] = 0f; f[1] = top; f[2] = w; f[3] = top; f[4] = w; f[5] = top + h; f[6] = 0f; f[7] = top + h
    if (!tools.matrix.setPolyToPoly(f, 0, tools.to, 0, 4)) return
    val c = drawContext.canvas.nativeCanvas
    c.save()
    c.concat(tools.matrix)
    draw()
    c.restore()
}

private fun Tools.corners(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float) {
    to[0] = ax; to[1] = ay; to[2] = bx; to[3] = by; to[4] = cx; to[5] = cy; to[6] = dx; to[7] = dy
}

/** The cover fills the sheet, its top always in view. */
private fun DrawScope.art(picture: Painter?, w: Float, h: Float, alpha: Float) {
    val s = picture?.intrinsicSize
    if (s == null || !s.isSpecified || s.width <= 0f || s.height <= 0f) {
        drawRect(Color(0xFF8A7B6A).copy(alpha = alpha), size = Size(w, h))
        return
    }
    val k = max(w / s.width, h / s.height)
    translate((w - s.width * k) / 2f, 0f) { with(picture) { draw(Size(s.width * k, s.height * k), alpha) } }
}

private fun DrawScope.book(s: MugiStand, picture: Painter?, tools: Tools, thick: Boolean) {
    val c = s.cover
    val a = s.alpha.coerceIn(0f, 1f)
    val out = s.pages[0] - c[2]
    if (thick && out > 1f) {
        // the back cover, then the pages between, a little shorter than the covers
        tools.corners(c[2] - 14f, c[3] + 3f, s.pages[0], s.pages[1], s.pages[2], s.pages[3], c[4] - 14f, c[5] - 3f)
        onSide(tools, 60f, 0f, H) {
            tools.shape.rewind()
            tools.shape.addRoundRect(RoundRect(0f, 0f, 60f, H, topRightCornerRadius = CornerRadius(20f), bottomRightCornerRadius = CornerRadius(20f)))
            clipPath(tools.shape) { translate(-240f, 0f) { art(picture, W, H, a) }; drawRect(Color.Black, alpha = 0.18f * a, size = Size(60f, H)) }
        }
        val few = min(4f, out / 3f)
        tools.corners(c[2] - 12f, c[3] + 9f, s.pages[0] - few, s.pages[1] + 5f, s.pages[2] - few, s.pages[3] - 5f, c[4] - 12f, c[5] - 9f)
        onSide(tools, 60f, 0f, H) {
            drawRoundRect(Paper, size = Size(60f, H), cornerRadius = CornerRadius(14f), alpha = a)
        }
    }
    tools.corners(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7])
    onSide(tools, W, 0f, H) {
        tools.shape.rewind()
        tools.shape.addRoundRect(RoundRect(0f, 0f, W, H, CornerRadius(11f), CornerRadius(13f), CornerRadius(13f), CornerRadius(11f)))
        clipPath(tools.shape) {
            art(picture, W, H, a)
            if (thick) drawRect(Fold, size = Size(W, H), alpha = a)
            drawRect(Light, size = Size(W, H), alpha = a)
            if (s.dark > 0f) drawRect(Color(0xFF1E1008), size = Size(W, H), alpha = s.dark * a)
        }
        drawPath(tools.shape, Color.White, alpha = 0.34f * a, style = Stroke(1.6f))
    }
}

private val Paper = Brush.horizontalGradient(
    0f to Color(0xFFB99F83), 0.12f to Color(0xFFB99F83), 0.17f to Color(0xFFFFF6EA), 0.3f to Color(0xFFFFF6EA), 0.34f to Color(0xFFD8C2A8), 0.39f to Color(0xFFFFF8EE), 0.5f to Color(0xFFFFF8EE),
    0.55f to Color(0xFFD9C4AA), 0.6f to Color(0xFFFDF1E2), 0.72f to Color(0xFFFDF1E2), 0.77f to Color(0xFFCFB79B), 0.82f to Color(0xFFF8EAD9), 1f to Color(0xFFD9C2A6), startX = 0f, endX = 60f,
)

/** Where the cover folds open: a groove with light on its edge. */
private val Fold = Brush.horizontalGradient(
    0f to Color(0x5CFFFFFF), 0.012f to Color(0x14FFFFFF), 0.03f to Color.Transparent, 0.046f to Color(0x2B000000), 0.062f to Color(0x78000000), 0.074f to Color(0x47FFFFFF), 0.095f to Color(0x12FFFFFF), 0.13f to Color.Transparent,
    startX = 0f, endX = W,
)
private val Light = Brush.linearGradient(0f to Color(0x38FFFFFF), 0.34f to Color(0x00FFFFFF), 0.8f to Color(0x00000000), 1f to Color(0x331E1008), start = Offset.Zero, end = Offset(W * 0.55f, H))

/** The dark spot a book stands on. */
private fun DrawScope.standing(s: MugiStand) {
    val c = s.cover
    val wide = max(s.pages[0], c[2]) - c[0]
    val mid = Offset(c[0] + wide / 2f, (c[5] + c[7]) / 2f)
    translate(mid.x, mid.y) {
        scale(1f, 0.085f, Offset.Zero) {
            val r = wide * 0.62f
            drawCircle(Brush.radialGradient(listOf(Color(0x70301A08), Color(0x00301A08)), Offset.Zero, r), r, Offset.Zero, alpha = s.alpha.coerceIn(0f, 1f))
        }
    }
}

private fun DrawScope.floor() = drawRect(
    Brush.verticalGradient(0f to Color(0x005A3922), 0.22f to Color(0x335A3922), 0.6f to Color(0x265A3922), 1f to Color(0x005A3922), startY = 500f, endY = 640f), Offset(-900f, 500f), Size(3074f, 140f),
)

/** The books again, upside down and fading, on the shining floor. */
private fun DrawScope.mirrored(books: List<Pair<MugiStand, Painter?>>, scene: MugiScene, tools: Tools) {
    val part = 0.26f
    val area = Rect(-900f, 480f, 2174f, 660f)
    val canvas = drawContext.canvas
    canvas.saveLayer(area, tools.paint)
    books.forEach { (s, picture) ->
        val c = s.cover
        val left = (c[7] - c[1]) * part
        val right = (c[5] - c[3]) * part
        // the last part of the cover, turned over
        tools.corners(c[6], c[7] + left + 3f, c[4], c[5] + right + 3f, c[4], c[5] + 3f, c[6], c[7] + 3f)
        onSide(tools, W, H * (1f - part), H * part) { clipRect(0f, H * (1f - part), W, H) { art(picture, W, H, s.alpha.coerceIn(0f, 1f)) } }
    }
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = scene.mirror), 1f to Color.Transparent, startY = 515f, endY = if (scene.loops) 600f else 632f), area.topLeft, area.size, blendMode = BlendMode.DstIn)
    canvas.restore()
}

/** The round glass plate with its ring of light; small marks in it show that it turns. */
private fun DrawScope.plate(at: Float) {
    fun ring(x: Float, y: Float, w: Float, h: Float, brush: Brush, style: Stroke? = null, alpha: Float = 1f) =
        if (style == null) drawOval(brush, Offset(x, y), Size(w, h), alpha) else drawOval(brush, Offset(x, y), Size(w, h), alpha, style)
    // its shadow
    translate(640f, 560f) { scale(1f, 0.13f, Offset.Zero) { drawCircle(Brush.radialGradient(0.8f to Color(0x66301A08), 1f to Color(0x00301A08), center = Offset.Zero, radius = 640f), 640f, Offset.Zero) } }
    ring(58f, 468f, 1164f, 154f, Brush.horizontalGradient(0f to Color(0xFFB99571), 0.18f to Color(0xFFF2DCC2), 0.5f to Color(0xFFFFF2E0), 0.82f to Color(0xFFF2DCC2), 1f to Color(0xFFB99571), startX = 58f, endX = 1222f))
    ring(58f, 446f, 1164f, 150f, Brush.radialGradient(0f to Color(0xFFB99D84), 0.6f to Color(0xFFCBAE91), 0.92f to Color(0xFFEBD6BC), 1f to Color(0xFFFFF3E2), center = Offset(640f, 521f), radius = 582f))
    ring(58f, 446f, 1164f, 150f, Brush.verticalGradient(listOf(Color(0xCCFFF6EA), Color(0xFFFFF6EA))), Stroke(3.5f))
    val box = Offset(92f, 455f) to Size(1097f, 126f)
    listOf(26f to 0.16f, 16f to 0.28f, 9f to 0.6f).forEach { (w, a) -> drawOval(Color(0xFFFFCF7D), box.first, box.second, a, Stroke(w)) }
    drawOval(Color(0xFFFFF6D8), box.first, box.second, style = Stroke(5f))
    repeat(24) { i ->
        val turn = ((i * 15f - at * 48f) * PI / 180.0)
        val x = 640f + sin(turn).toFloat() * 500f
        val y = 518f + cos(turn).toFloat() * 54f
        drawOval(Color(0xFFFFF0CF), Offset(x - 7f, y - 2f), Size(14f, 4f), alpha = 0.55f)
    }
}

// ---- the shelf with spines ----

private val SpineTall = listOf(170f, 162f, 174f, 168f, 164f)

/** Books side-on; the one in front has turned its cover to you, and the others turn while you slide. */
@Composable
internal fun MugiSpineShelf(entries: List<ContinueEntry>, front: Int, tall: Dp, enabled: Boolean, go: ContinueActions, onFront: (Int) -> Unit) {
    val (slide, swipe) = rememberMugiSlide(front, entries.size, false, tall * 0.42f, enabled, onFront)
    val pictures = covers(entries, front, false, 8)
    val turn by rememberUpdatedState(onFront)
    val tools = remember { Tools() }
    val density = LocalDensity.current
    val u = with(density) { tall.toPx() } / 206f
    var across by remember { mutableFloatStateOf(0f) }
    val words = rememberTextMeasurer(cacheSize = 0)
    val names = remember(entries, u) {
        val one = (12.6f * u)
        entries.map { e ->
            words.measure(
                e.title, TextStyle(color = Color(0xFFFFF8E6), fontSize = with(density) { one.toSp() }, fontWeight = FontWeight.ExtraBold, shadow = Shadow(Color.Black, Offset(0f, 1f), 3f * u)),
                overflow = TextOverflow.Ellipsis, maxLines = 1, softWrap = false, constraints = Constraints(maxWidth = (130f * u).toInt().coerceAtLeast(1)),
            )
        }
    }
    val e = entries[front]
    Box(
        Modifier.fillMaxWidth().height(tall).onSizeChanged { across = it.width.toFloat() }.clipToBounds().then(swipe)
            .pointerInput(entries, enabled, front) {
                if (enabled) detectTapGestures { p ->
                    val k = size.height / 206f
                    val row = mugiSpineRow(slide.at.value, entries.size, size.width / k)
                    val i = row.indices.firstOrNull { p.x / k in row[it].first..(row[it].first + row[it].second) } ?: return@detectTapGestures
                    if (i == front) go.info(e) else { slide.goal = i.toFloat(); turn(i) }
                }
            }
            .semantics {
                contentDescription = "${e.title}, ${front + 1} of ${entries.size}"
                onClick("Book details") { go.info(e); true }
            }
            .drawBehind {
                val k = size.height / 206f
                val at = slide.at.value
                val wide = size.width / k
                scale(k, k, Offset.Zero) {
                    val row = mugiSpineRow(at, entries.size, wide)
                    row.forEachIndexed { i, (x, w) ->
                        if (x + w < -4f || x > wide + 4f) return@forEachIndexed
                        val open = (1f - abs(i - at)).coerceIn(0f, 1f)
                        val a = open * PI.toFloat() / 2f
                        val side = Spine * cos(a)
                        val face = Face * sin(a)
                        val h = SpineTall[i % 5] + (186f - SpineTall[i % 5]) * open
                        val y = 193f - h
                        // its shadow on the board
                        drawOval(Brush.radialGradient(listOf(Color(0x66301A08), Color(0x00301A08)), Offset(x + w / 2, 194f), w * 0.6f), Offset(x - w * 0.1f, 191f), Size(w * 1.2f, 6f))
                        if (side > 1f) spine(x, y, side, h, pictures[i], tools, names[i], k, 1f - open * 2f)
                        if (face > 1f) {
                            tools.corners(x + side, y, x + side + face, y, x + side + face, y + h, x + side, y + h)
                            onSide(tools, W, 0f, H) {
                                tools.shape.rewind()
                                tools.shape.addRoundRect(RoundRect(0f, 0f, W, H, CornerRadius(8f), CornerRadius(16f), CornerRadius(16f), CornerRadius(8f)))
                                clipPath(tools.shape) { art(pictures[i], W, H, 1f); drawRect(Fold, size = Size(W, H)); drawRect(Light, size = Size(W, H)); drawRect(Color.Black, size = Size(W, H), alpha = (1f - open) * 0.3f) }
                                drawPath(tools.shape, Color.White, alpha = 0.3f, style = Stroke(1.6f))
                            }
                        }
                    }
                    // the board
                    val from = max(6f, row.first().first - 7f)
                    val to = min(wide - 6f, row.last().let { it.first + it.second } + 7f)
                    drawRect(Brush.verticalGradient(listOf(Color(0x3D3A2818), Color.Transparent), startY = 204f, endY = 214f), Offset(from + 4f, 204f), Size(to - from - 8f, 10f))
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFDF8), Color(0xFFD9C7A0)), startY = 193f, endY = 206f), Offset(from, 193f), Size(to - from, 12.5f), CornerRadius(5f))
                }
            },
    ) {
        val fresh = go.fresh(e)
        if (fresh > 0) MugiNewTag(
            fresh, big = true,
            modifier = Modifier.align(Alignment.TopStart).graphicsLayer {
                val k = tall.toPx() / 206f
                val (x, w) = mugiSpineRow(slide.at.value, entries.size, across / k)[front]
                alpha = if (across == 0f) 0f else 1f - (abs(front - slide.at.value) * 3f).coerceIn(0f, 1f)
                translationX = (x + w) * k - size.width - 7.dp.toPx()
                translationY = 186f * k - size.height
            },
        )
    }
}

private const val Spine = 37f
private const val Face = 130f
private const val Between = 3f

/** Pure (tested): each book's left side and width on a shelf [wide] wide, the one at [at] turned to you and in the middle when it can be. */
internal fun mugiSpineRow(at: Float, count: Int, wide: Float): List<Pair<Float, Float>> {
    val w = List(count) { i ->
        val a = (1f - abs(i - at)).coerceIn(0f, 1f) * PI.toFloat() / 2f
        Spine * cos(a) + Face * sin(a)
    }
    val left = FloatArray(count)
    for (i in 1 until count) left[i] = left[i - 1] + w[i - 1] + Between
    val all = left[count - 1] + w[count - 1]
    val i = at.toInt().coerceIn(0, count - 1)
    val j = min(i + 1, count - 1)
    val t = (at - i).coerceIn(0f, 1f)
    fun mid(n: Int) = left[n] + w[n] / 2f
    val middle = mid(i) + (mid(j) - mid(i)) * t
    val room = wide - 2 * 13f
    val from = if (all <= room) (wide - all) / 2f else (wide / 2f - middle).coerceIn(wide - 13f - all, 13f)
    return List(count) { n -> from + left[n] to w[n] }
}

private fun DrawScope.spine(x: Float, y: Float, w: Float, h: Float, picture: Painter?, tools: Tools, name: androidx.compose.ui.text.TextLayoutResult, k: Float, said: Float) {
    clipRect(x, y, x + w, y + h) {
        // the cover's own edge, wide enough to have its colors
        translate(x, y) { art(picture, w * 5f, h, 1f) }
        drawRect(
            Brush.horizontalGradient(0f to Color(0xA60A0602), 0.3f to Color(0x4D0A0602), 0.46f to Color(0x3DFFFFFF), 0.64f to Color(0x400A0602), 1f to Color(0xB00A0602), startX = x, endX = x + w), Offset(x, y), Size(w, h),
        )
        listOf(y + 9f, y + h - 11f).forEach { drawRect(Color(0xFFE9CF8C), Offset(x, it), Size(w, 2f)) }
        if (said > 0f) {
            val mid = Offset(x + w / 2f, y + h / 2f)
            rotate(90f, mid) {
                // the words were measured in real pixels
                scale(1f / k, 1f / k, mid) { drawText(name, topLeft = Offset(mid.x - name.size.width / 2f, mid.y - name.size.height / 2f), alpha = said.coerceIn(0f, 1f)) }
            }
        }
    }
}
