package eu.kanade.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * MugiVerse Silent Reveal: one library; private books join it only during a verified reveal.
 *
 * Ways in (all go to the same library): hold the Read compass ~1 s in the Library, the
 * "Private Library" button, or the explicit action in Privacy & Safety. The phone's own secure
 * prompt does the checking (fingerprint / face where set up as strong, or the screen-lock PIN /
 * pattern); the capsule over the compass is only context, never a fake scanner. Concealing needs
 * no check and happens at once.
 */
/** Silent Reveal hold threshold (brief: 450–500 ms). */
const val MugiRevealHoldMs = 480L

object MugiReveal {
    /** The small "Verify identity" capsule is up (the phone's prompt is open). */
    val asking = mutableStateOf(false)

    /** The capsule shows its check mark (verification just succeeded). */
    val verified = mutableStateOf(false)

    /**
     * The phone's fingerprint / PIN prompt dims everything behind it (apps can't draw over it), so the
     * hologram plays fully before it opens, and shows "Verified" clearly once it has closed.
     */
    const val HOLO_RISE_MS = 550L
    const val HOLO_VERIFIED_MS = 450L

    /** Time of the last verified reveal (drives a single short ripple; 0 = none). */
    val revealedAt = mutableLongStateOf(0L)

    private val scope = MainScope()

    /** Hold / button: conceal when shown, otherwise ask to reveal. */
    fun toggle(activity: android.app.Activity?, openVault: () -> Unit) {
        Vault.ensureLoaded()
        if (Vault.unlocked.value) {
            Vault.conceal()
            return
        }
        request(activity, openVault)
    }

    /** Asks to show private books (never while the whole of Read is locked). */
    fun request(activity: android.app.Activity?, openVault: () -> Unit) {
        Vault.ensureLoaded()
        if (Vault.readLocked() || asking.value) return
        if (Vault.revealAnimation.value == Vault.RevealAnimation.VAULT) {
            // the original vault / cabinet doors as the way in; they return to the same library
            openVault()
            return
        }
        val fa = activity as? FragmentActivity ?: return
        // the hologram always shows (with or without "Lock private books"); it rises first, so the
        // phone's own prompt (which covers the bottom of the screen) never hides it from the start
        val holo = Vault.revealAnimation.value == Vault.RevealAnimation.HOLOGRAM
        verified.value = false
        asking.value = holo
        scope.launch {
            if (holo) kotlinx.coroutines.delay(HOLO_RISE_MS)
            val error = runCatching { Vault.unlock(fa) }.getOrElse { "Not unlocked" }
            val ok = error == null && Vault.unlocked.value
            if (ok && holo) {
                // a short "verified" beat in the capsule, then it retracts and the books appear
                verified.value = true
                kotlinx.coroutines.delay(HOLO_VERIFIED_MS)
            }
            asking.value = false
            verified.value = false
            if (ok) revealedAt.longValue = System.currentTimeMillis()
        }
    }
}

/**
 * The projected capsule (about 230 dp wide) with a short light beam from the compass. Modern ice
 * blue, Voyage warm gold. Neutral words only; the phone's own prompt does the real checking.
 */
@Composable
fun MugiRevealCapsule(modern: Boolean, reduce: Boolean, modifier: Modifier = Modifier) {
    val accent = if (modern) Color(0xFF7DD3FC) else Color(0xFFE4BC77)
    val surface = if (modern) Color(0xF2191D23) else Color(0xF20E1B26)
    val rise = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) rise.animateTo(1f, tween(180)) }
    Column(
        modifier.graphicsLayer {
            alpha = rise.value
            translationY = (1f - rise.value) * 12.dp.toPx()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .widthIn(min = 200.dp, max = 260.dp)
                .heightIn(min = 64.dp)
                .background(surface, RoundedCornerShape(28.dp))
                .border(1.2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center,
        ) {
            val done = MugiReveal.verified.value
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(if (done) Icons.Outlined.CheckCircle else Icons.Outlined.Fingerprint, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (done) "Verified" else "Verify identity",
                    color = Color(0xFFF5F7FA),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        // the small projected light, drawn natively (the supplied beam SVG, as gradients)
        Canvas(Modifier.width(160.dp).height(30.dp)) {
            val w = size.width
            val h = size.height
            val beam = Brush.verticalGradient(listOf(accent.copy(alpha = 0f), accent.copy(alpha = 0.55f)), startY = 0f, endY = h)
            val wide = Path().apply { moveTo(w / 2f, h); lineTo(w * 0.08f, 0f); lineTo(w * 0.92f, 0f); close() }
            val narrow = Path().apply { moveTo(w / 2f, h); lineTo(w * 0.35f, 0f); lineTo(w * 0.65f, 0f); close() }
            drawPath(wide, beam, alpha = 0.6f)
            drawPath(narrow, beam, alpha = 0.55f)
            drawOval(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.8f), accent.copy(alpha = 0f)), center = Offset(w / 2f, h - 2f), radius = w * 0.12f),
                topLeft = Offset(w / 2f - w * 0.12f, h - 6f),
                size = androidx.compose.ui.geometry.Size(w * 0.24f, 8f),
            )
        }
    }
}

/** The 1-second hold progress, drawn as a thin arc around the compass. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRevealHold(progress: Float, accent: Color) {
    if (progress <= 0f) return
    val stroke = 3.dp.toPx()
    drawArc(
        color = accent,
        startAngle = -90f,
        sweepAngle = 360f * progress.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = Offset(stroke / 2f, stroke / 2f),
        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
        style = Stroke(stroke),
    )
}

/** One short ripple from the compass after a verified reveal (skipped with reduced motion). */
@Composable
fun MugiRevealRipple(modern: Boolean, reduce: Boolean, modifier: Modifier = Modifier) {
    val at = MugiReveal.revealedAt.longValue
    if (at == 0L || reduce) return
    val accent = if (modern) Color(0xFF7DD3FC) else Color(0xFFE4BC77)
    val t = remember(at) { Animatable(0f) }
    LaunchedEffect(at) {
        t.snapTo(0f)
        t.animateTo(1f, tween(190))
    }
    if (t.value >= 1f) return
    Canvas(modifier) {
        val r = size.minDimension / 2f * (0.6f + t.value * 1.6f)
        drawCircle(accent.copy(alpha = 0.45f * (1f - t.value)), radius = r, style = Stroke(2.dp.toPx()))
    }
}
