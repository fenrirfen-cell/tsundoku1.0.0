package eu.kanade.presentation.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind

/**
 * Owner Dec 18 ("match it with the home screen", regular and Private Library, Settings too): the colours every Modern
 * Library page uses so it looks like the Library home — the island's navy page lit teal and violet, and see-through
 * island-glass cards with a teal-to-violet rim. In the Private Library (open and showing private books) the same
 * look in the red island's plum, red and rose.
 */
object MugiIslandLook {
    fun secretNow(): Boolean = runCatching {
        eu.kanade.tachiyomi.vault.Vault.unlocked.value && eu.kanade.tachiyomi.vault.Vault.secretView.value
    }.getOrDefault(false)

    fun base(secret: Boolean = secretNow()) = if (secret) Color(0xFF1A0A11) else Color(0xFF0B1324)

    /** Sheets, menus and dialogs (solid, so text over the page stays clear): the island's navy / private plum. */
    val Sheet: Color get() = if (secretNow()) Color(0xFA24101A) else Color(0xFA122038)

    /** The page base for what's showing now. */
    val Base: Color get() = base()

    /** A card or control body: see-through island navy (plum). */
    val Surface: Color get() = if (secretNow()) Color(0xA62A0C16) else Color(0xA6132036)

    /** A raised or selected-looking body, a little denser. */
    val SurfaceHigh: Color get() = if (secretNow()) Color(0xC23A1220) else Color(0xC21A2742)

    /** The island's rim colour for borders. */
    val Rim: Color get() = if (secretNow()) Color(0x66FF9AA4) else Color(0x5C83CADE)

    /** Card body with the island's light: teal at the top, violet at the bottom (red and rose in private). */
    val Card: Brush get() = if (secretNow()) {
        Brush.verticalGradient(0f to Color(0xB83E1424), 0.5f to Color(0xA62A0C16), 1f to Color(0xB8401426))
    } else {
        Brush.verticalGradient(0f to Color(0xB81A2E48), 0.5f to Color(0xA6132036), 1f to Color(0xB8231F44))
    }

    /** Rim as a brush: bright at the top. */
    val Edge: Brush get() = if (secretNow()) {
        Brush.verticalGradient(0f to Color(0x99FF9AA4), 0.5f to Color(0x4DFF4D66), 1f to Color(0x40FF9AA4))
    } else {
        Brush.verticalGradient(0f to Color(0x9983CADE), 0.5f to Color(0x4DA293FF), 1f to Color(0x406FEBFF))
    }
}

/** The island-lit page: navy base, teal light on the left, violet on the right (plum, red and rose in private). */
fun DrawScope.drawMugiLibraryGlow(secret: Boolean) {
    drawRect(MugiIslandLook.base(secret))
    val teal = if (secret) Color(0xFFFF9AA4) else Color(0xFF19F4FF)
    val violet = if (secret) Color(0xFFFF4D66) else Color(0xFFA293FF)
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
