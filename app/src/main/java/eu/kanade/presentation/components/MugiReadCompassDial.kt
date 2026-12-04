package eu.kanade.presentation.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Same approved compass as the Watch side (com.nuvio.app.mugi.MugiCompassDial); keep the two in step.

/** Rim colours: red Watch, purple Ani-Drama, amber Read. */
internal val MugiReadMode.compassRim: Color
    get() = when (this) {
        MugiReadMode.WATCH -> Color(0xFFE0313E)
        MugiReadMode.ANI_DRAMA -> Color(0xFF9B4BEA)
        MugiReadMode.READ -> if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFF7DD3FC) else Color(0xFFE7A93A)
    }

/**
 * The island compass, drawn as vectors so it stays sharp at any size: a dial (matte for Modern,
 * antique brass for Voyage), a thin rim in the mode's colour ([rimBlend] fades toward [toRim]),
 * an inner ring, precision ticks and a faceted two-tone needle on a pivot. [needleDegrees] 0 = north.
 */
/**
 * [interior] fades the dial markings, needle and pivot (1 = normal compass, 0 = only dial + frame,
 * used while a Silent Reveal emblem is shown inside the same frame).
 */
internal fun DrawScope.drawMugiReadCompass(modern: Boolean, rim: Color, needleDegrees: Float, toRim: Color? = null, rimBlend: Float = 0f, interior: Float = 1f) {
    val r = size.minDimension / 2f
    val c = center
    val rimColor = if (toRim != null) lerp(rim, toRim, rimBlend.coerceIn(0f, 1f)) else rim
    // dial
    if (modern) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFF26272B), Color(0xFF121316)), c, r), r, c)
    } else {
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB8893F), Color(0xFF7A5523), Color(0xFF4A3216)), c, r), r, c)
        drawCircle(Brush.radialGradient(listOf(Color(0x33FFF1C9), Color.Transparent), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 0.9f), r * 0.86f, c)
    }
    // thin mode-coloured rim and the inner ring
    drawCircle(rimColor, r * 0.955f, c, style = Stroke(r * 0.075f))
    drawCircle(Color.White.copy(alpha = 0.18f), r * 0.995f, c, style = Stroke(r * 0.012f))
    val k = interior.coerceIn(0f, 1f)
    if (k <= 0f) return
    val ringColor = if (modern) Color(0xFF8E8F96) else Color(0xFFF1D59A)
    drawCircle(ringColor.copy(alpha = 0.55f * k), r * 0.74f, c, style = Stroke(r * 0.014f))
    // precision ticks
    val tickColor = if (modern) Color(0xFFD9DADF) else Color(0xFF2E1B0A)
    for (i in 0 until 60) {
        val major = i % 15 == 0
        val mid = i % 5 == 0
        val a = (i * 6f - 90f) * PI.toFloat() / 180f
        val outer = r * 0.86f
        val inner = r * (if (major) 0.72f else if (mid) 0.77f else 0.81f)
        drawLine(
            tickColor.copy(alpha = (if (major) 0.95f else if (mid) 0.75f else 0.45f) * k),
            Offset(c.x + cos(a) * inner, c.y + sin(a) * inner),
            Offset(c.x + cos(a) * outer, c.y + sin(a) * outer),
            strokeWidth = r * (if (major) 0.028f else 0.012f),
            cap = StrokeCap.Round,
        )
    }
    // faceted two-tone needle: the north half in the mode colour, the south half steel/brass
    rotate(needleDegrees, c) {
        val tip = r * 0.64f
        val half = r * 0.11f
        val northLight = lerp(rimColor, Color.White, 0.25f)
        val northDark = lerp(rimColor, Color.Black, 0.25f)
        val southLight = if (modern) Color(0xFFE4E5EA) else Color(0xFFF6E3B4)
        val southDark = if (modern) Color(0xFF9A9BA2) else Color(0xFFB88A3E)
        drawPath(Path().apply { moveTo(c.x, c.y - tip); lineTo(c.x - half, c.y); lineTo(c.x, c.y); close() }, northLight, alpha = k)
        drawPath(Path().apply { moveTo(c.x, c.y - tip); lineTo(c.x + half, c.y); lineTo(c.x, c.y); close() }, northDark, alpha = k)
        drawPath(Path().apply { moveTo(c.x, c.y + tip); lineTo(c.x + half, c.y); lineTo(c.x, c.y); close() }, southLight, alpha = k)
        drawPath(Path().apply { moveTo(c.x, c.y + tip); lineTo(c.x - half, c.y); lineTo(c.x, c.y); close() }, southDark, alpha = k)
    }
    // pivot
    drawCircle(if (modern) Color(0xFFCFD0D6) else Color(0xFFE9C77A), r * 0.095f, c, alpha = k)
    drawCircle(Color.Black.copy(alpha = 0.55f * k), r * 0.04f, c)
}

/**
 * The approved Silent Reveal emblem (A ivory Modern / C engraved silver Voyage) inside the compass's
 * content slot: centred, aspect kept, fitted inside the ring (no crop, no stretch), the frame untouched.
 * [t] 0..1 fades and scales it in.
 */
internal fun DrawScope.drawMugiRevealEmblem(emblem: androidx.compose.ui.graphics.ImageBitmap, t: Float) {
    val k = t.coerceIn(0f, 1f)
    if (k <= 0f) return
    val r = size.minDimension / 2f
    // the art fills ~64% of its 1024 canvas; this keeps the bone tips inside the inner ring
    val side = r * 2.02f * (0.92f + 0.08f * k)
    val left = center.x - side / 2f
    val top = center.y - side / 2f
    drawImage(
        emblem,
        dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()),
        dstSize = androidx.compose.ui.unit.IntSize(side.toInt(), side.toInt()),
        alpha = k,
        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
    )
}
