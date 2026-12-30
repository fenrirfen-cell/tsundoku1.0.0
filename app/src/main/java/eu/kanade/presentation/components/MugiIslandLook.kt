package eu.kanade.presentation.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind

/**
 * The colours every Modern reading page uses (owner, Dec 27): near-black pages, dark gray cards and one red accent. In
 * the Private Library (open and showing private books) the same pages in the red island's plum, red and rose.
 */
object MugiIslandLook {
    fun secretNow(): Boolean = runCatching {
        eu.kanade.tachiyomi.vault.Vault.unlocked.value && eu.kanade.tachiyomi.vault.Vault.secretView.value
    }.getOrDefault(false)

    /** Settings in the glass look: the page behind shows through, cards are light on it. */
    private val glass: Boolean get() = MugiGlass.settings
    private val bright: Boolean get() = MugiGlass.light

    fun base(): Color = if (glass) Color.Transparent else base(secretNow())

    fun base(secret: Boolean) = if (secret) Color(0xFF1A0A11) else Color(0xFF0A0A0B)

    /** Sheets, menus and dialogs (solid, so text over the page stays clear): dark gray / private plum. */
    val Sheet: Color get() = if (glass && bright) androidx.compose.ui.graphics.lerp(MugiGlass.base, Color.White, 0.5f) else if (secretNow()) Color(0xFA24101A) else Color(0xFF1D1E21)

    /** The page base for what's showing now. */
    val Base: Color get() = base()

    /** A card or control body: dark gray (plum). */
    val Surface: Color get() = if (glass) (if (bright) Color(0x8CFFFFFF) else Color(0x52323234)) else if (secretNow()) Color(0xA62A0C16) else Color(0xFF19191B)

    /** A plain card of the older pages. */
    val Plain: Color get() = if (glass) Surface else Color(0xFF1C1C1E)

    /** A raised or selected-looking body, a little denser. */
    val SurfaceHigh: Color get() = if (glass) (if (bright) Color(0xB8FFFFFF) else Color(0x38FFFFFF)) else if (secretNow()) Color(0xC23A1220) else Color(0xFF242427)

    /** A chip or round button that isn't picked: dark gray (plum). */
    val Chip: Color get() = if (glass) Surface else if (secretNow()) Color(0xCC2E1019) else Color(0xCC19191B)

    /** The island's rim colour for borders. */
    val Rim: Color get() = if (glass) (if (bright) Color(0xBFFFFFFF) else Color(0x40FFFFFF)) else if (secretNow()) Color(0x66FF9AA4) else Color(0x24FFFFFF)

    /** Card body: dark gray (red and rose in private). */
    val Card: Brush get() = if (glass) {
        Brush.verticalGradient(listOf(Surface, Surface))
    } else if (secretNow()) {
        Brush.verticalGradient(0f to Color(0xB83E1424), 0.5f to Color(0xA62A0C16), 1f to Color(0xB8401426))
    } else {
        Brush.verticalGradient(0f to Color(0xFF1E1E20), 1f to Color(0xFF19191B))
    }

    /** Rim as a brush: bright at the top. */
    val Edge: Brush get() = if (secretNow()) {
        Brush.verticalGradient(0f to Color(0x99FF9AA4), 0.5f to Color(0x4DFF4D66), 1f to Color(0x40FF9AA4))
    } else {
        Brush.verticalGradient(0f to Color(0x33FFFFFF), 1f to Color(0x1AFFFFFF))
    }
}

/** The page behind everything: plain near-black; the Private Library keeps its red light. */
fun DrawScope.drawMugiLibraryGlow(secret: Boolean) {
    drawRect(MugiIslandLook.base(secret))
    if (!secret) return
    val teal = Color(0xFFFF9AA4)
    val violet = Color(0xFFFF4D66)
    fun glow(x: Float, y: Float, r: Float, c: Color, a: Float) {
        val p = Offset(size.width * x, size.height * y)
        val radius = size.width * r
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), p, radius), radius, p)
    }
    glow(-0.05f, 0.30f, 0.85f, teal, 0.16f)
    glow(1.05f, 0.55f, 0.95f, violet, 0.20f)
    glow(0.30f, 0.98f, 0.80f, teal, 0.10f)
    glow(0.90f, 0.12f, 0.55f, violet, 0.08f)
}

/** Page background for Modern Library pages (Browse, History, Updates, Upcoming, Settings). */
fun androidx.compose.ui.Modifier.mugiIslandPage(): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier.drawBehind { drawMugiLibraryGlow(MugiIslandLook.secretNow()) })
