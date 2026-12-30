package eu.kanade.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

/** Little pictures of our own (nobody's book), for the sample pages in the reader's settings and behind Statistics. */
enum class MugiArt(internal val top: Color, internal val bottom: Color, internal val light: Color) {
    MOON(Color(0xFF1B2350), Color(0xFF6A4C93), Color(0xFFF7D9A0)),
    SEA(Color(0xFF0D3B4F), Color(0xFF2F8F9D), Color(0xFFFFE3B0)),
    PEAK(Color(0xFF4A1D3F), Color(0xFFD1604D), Color(0xFFFFD9A8)),
    WOOD(Color(0xFF0F2F2A), Color(0xFF3F8F63), Color(0xFFE7F2C4)),
    CITY(Color(0xFF141A38), Color(0xFFC2477F), Color(0xFFFFC2D6)),
    SAND(Color(0xFF4A2B16), Color(0xFFD99A4E), Color(0xFFFFF0CF)),
}

@Composable
fun MugiArtPicture(art: MugiArt, modifier: Modifier = Modifier, gray: Boolean = false) = Canvas(modifier) { mugiArt(art, Offset.Zero, size, gray) }

/** Fills the box like a cropped photo; everything is drawn on a sheet of 100 by 142. */
fun DrawScope.mugiArt(art: MugiArt, at: Offset, box: Size, gray: Boolean = false) {
    if (box.width <= 0f || box.height <= 0f) return
    val a = if (gray) Color(0xFF5A5B60) else art.top
    val b = if (gray) Color(0xFFCFD0D4) else art.bottom
    val c = if (gray) Color.White else art.light
    val d = if (gray) Color(0xFF1A1A1D) else art.top
    clipRect(at.x, at.y, at.x + box.width, at.y + box.height) {
        val k = maxOf(box.width / 100f, box.height / 142f)
        translate(at.x + (box.width - 100f * k) / 2f, at.y + (box.height - 142f * k) / 2f) {
            scale(k, k, Offset.Zero) {
                drawRect(Brush.verticalGradient(listOf(a, b), 0f, 142f), size = Size(100f, 142f))
                when (art) {
                    MugiArt.MOON -> {
                        drawCircle(c, 21f, Offset(66f, 40f))
                        drawCircle(a.copy(alpha = 0.38f), 19f, Offset(58f, 35f))
                        shape(d.copy(alpha = 0.85f)) { moveTo(0f, 104f); quadraticTo(25f, 88f, 50f, 100f); quadraticTo(75f, 110f, 100f, 94f); lineTo(100f, 142f); lineTo(0f, 142f); close() }
                        shape(d) { moveTo(38f, 103f); lineTo(42f, 82f); lineTo(51f, 82f); lineTo(56f, 104f); close() }
                        drawCircle(d, 6f, Offset(46.5f, 78f))
                        drawLine(c, Offset(52f, 86f), Offset(67f, 69f), 1.5f)
                        drawCircle(c, 3f, Offset(68f, 68f))
                    }
                    MugiArt.SEA -> {
                        drawCircle(c, 17f, Offset(50f, 52f))
                        shape(c) { moveTo(52f, 44f); quadraticTo(70f, 56f, 73f, 82f); lineTo(52f, 82f); close() }
                        shape(c) { moveTo(48f, 50f); quadraticTo(33f, 62f, 30f, 82f); lineTo(48f, 82f); close() }
                        drawLine(d, Offset(50f, 40f), Offset(50f, 90f), 1.4f)
                        shape(d) { moveTo(22f, 90f); lineTo(79f, 90f); lineTo(70f, 104f); lineTo(31f, 104f); close() }
                        shape(a) { moveTo(0f, 104f); quadraticTo(12f, 97f, 25f, 104f); quadraticTo(38f, 111f, 50f, 104f); quadraticTo(62f, 97f, 75f, 104f); quadraticTo(88f, 111f, 100f, 104f); lineTo(100f, 142f); lineTo(0f, 142f); close() }
                    }
                    MugiArt.PEAK -> {
                        drawCircle(c, 12f, Offset(28f, 34f))
                        shape(d) { moveTo(0f, 112f); lineTo(36f, 52f); lineTo(55f, 82f); lineTo(69f, 62f); lineTo(100f, 110f); lineTo(100f, 142f); lineTo(0f, 142f); close() }
                        shape(c) { moveTo(36f, 52f); lineTo(26f, 69f); lineTo(34f, 66f); lineTo(39f, 72f); lineTo(45f, 66f); close() }
                        shape(Color(0x73000000)) { moveTo(0f, 122f); quadraticTo(50f, 102f, 100f, 122f); lineTo(100f, 142f); lineTo(0f, 142f); close() }
                    }
                    MugiArt.WOOD -> {
                        drawCircle(c, 9f, Offset(50f, 26f))
                        listOf(20f to 0.55f, 78f to 0.6f, 50f to 0.95f).forEach { (x, o) ->
                            shape(d.copy(alpha = o)) { moveTo(x, 30f); lineTo(x - 15f, 78f); lineTo(x - 6f, 78f); lineTo(x - 18f, 114f); lineTo(x + 18f, 114f); lineTo(x + 6f, 78f); lineTo(x + 15f, 78f); close() }
                        }
                        drawRect(Color(0x66000000), Offset(0f, 112f), Size(100f, 30f))
                    }
                    MugiArt.CITY -> {
                        drawCircle(c, 11f, Offset(34f, 28f))
                        listOf(Triple(0f, 74f, 20f), Triple(18f, 54f, 18f), Triple(40f, 68f, 16f), Triple(58f, 42f, 20f), Triple(80f, 64f, 20f)).forEach { (x, y, w) -> drawRect(d, Offset(x, y), Size(w, 142f - y)) }
                        listOf(23f to 62f, 29f to 70f, 63f to 52f, 70f to 60f, 63f to 74f, 86f to 74f, 46f to 80f, 6f to 84f, 23f to 88f, 70f to 90f).forEach { (x, y) -> drawRect(c, Offset(x, y), Size(3f, 4f)) }
                    }
                    MugiArt.SAND -> {
                        drawCircle(c, 14f, Offset(70f, 34f))
                        shape(d.copy(alpha = 0.7f)) { moveTo(0f, 96f); quadraticTo(30f, 72f, 60f, 90f); quadraticTo(80f, 100f, 100f, 84f); lineTo(100f, 142f); lineTo(0f, 142f); close() }
                        shape(d) { moveTo(0f, 118f); quadraticTo(40f, 96f, 100f, 114f); lineTo(100f, 142f); lineTo(0f, 142f); close() }
                        shape(Color(0xFF101010)) { moveTo(30f, 92f); lineTo(33f, 77f); lineTo(38f, 77f); lineTo(40f, 91f); close() }
                        drawCircle(Color(0xFF101010), 4f, Offset(35.5f, 74f))
                    }
                }
            }
        }
    }
}

private inline fun DrawScope.shape(color: Color, line: Path.() -> Unit) = drawPath(Path().apply(line), color)
