package eu.kanade.presentation.components

import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.CompletableDeferred
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.automirrored.outlined.Backspace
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

    /** How many compasses that can show the hologram / PIN pad are on screen. */
    val padHosts = androidx.compose.runtime.mutableIntStateOf(0)

    /** The PIN pad is showing in the hologram (MugiVerse PIN chosen in Read Privacy). */
    val pinEntry = mutableStateOf(false)
    val pinError = mutableStateOf<String?>(null)

    enum class PinAnswer { OK, CANCEL, USE_PHONE }

    @Volatile private var pinAnswer: CompletableDeferred<PinAnswer>? = null

    /** Called by the PIN pad: checks the PIN (wrong → message, stays open). */
    fun submitPin(pin: String) {
        val wait = Vault.pinWaitSeconds()
        if (wait > 0) { pinError.value = "Too many tries. Wait ${eu.kanade.tachiyomi.vault.PinRule.words(wait)}"; return }
        if (Vault.checkAppPin(pin)) {
            pinError.value = null
            pinAnswer?.complete(PinAnswer.OK)
        } else {
            val w = Vault.pinWaitSeconds()
            pinError.value = if (w > 0) "Too many tries. Wait ${eu.kanade.tachiyomi.vault.PinRule.words(w)}" else "Wrong PIN"
        }
    }

    fun cancelPin() { pinAnswer?.complete(PinAnswer.CANCEL) }
    fun usePhoneInstead() { pinAnswer?.complete(PinAnswer.USE_PHONE) }
    const val HOLO_VERIFIED_MS = 600L

    /** Time of the last verified reveal (drives a single short ripple; 0 = none). */
    val revealedAt = mutableLongStateOf(0L)

    private val scope = MainScope()

    /** Hold / button: conceal when shown, otherwise ask to reveal. */
    fun toggle(activity: android.app.Activity?, quick: Boolean = false, openVault: () -> Unit) {
        Vault.ensureLoaded()
        if (Vault.unlocked.value) {
            Vault.conceal()
            return
        }
        request(activity, quick, openVault)
    }

    /** Why it stayed closed (a phone without a screen lock, too many tries). Backing out yourself says nothing. */
    private fun say(context: android.content.Context, why: String) {
        if (why == "Not unlocked" || why.contains("cancel", ignoreCase = true)) return
        android.widget.Toast.makeText(context, why, android.widget.Toast.LENGTH_LONG).show()
    }

    /** The last private books you read, over the regular Library (which stays the regular Library). Empty: not shown. */
    val quickBooks = mutableStateOf<List<eu.kanade.presentation.vault.QuickPrivateBook>>(emptyList())

    /**
     * Asks to show private books (never while the whole of Read is locked). [quick] (holding Library in the island,
     * owner Dec 27): with private books you're reading, those come up first so you can go on without switching over.
     */
    fun request(activity: android.app.Activity?, quick: Boolean = false, openVault: () -> Unit) {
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
        val needsCheck = Vault.protectPrivateLibrary.value && !Vault.recentlyVerified()
        // the PIN pad lives above the Read compass; from elsewhere (Privacy page) the phone's prompt is used
        val usePin = needsCheck && Vault.verifyMethod.value == Vault.VerifyMethod.APP_PIN && Vault.hasAppPin() && padHosts.intValue > 0
        verified.value = false
        pinError.value = null
        pinEntry.value = usePin
        // App PIN: the holographic panel stays up for the whole entry. Fingerprint / face: nothing
        // is drawn behind the phone's own prompt (it would only be dimmed); the hologram comes after.
        asking.value = usePin
        scope.launch {
            var pinOk = false
            if (usePin) {
                val answer = CompletableDeferred<PinAnswer>()
                pinAnswer = answer
                when (answer.await()) {
                    PinAnswer.OK -> pinOk = true
                    PinAnswer.CANCEL -> { pinEntry.value = false; asking.value = false; return@launch }
                    PinAnswer.USE_PHONE -> Unit
                }
            }
            val books = if (quick) runCatching { eu.kanade.presentation.vault.quickPrivateBooks() }.getOrDefault(emptyList()) else emptyList()
            if (books.isNotEmpty()) {
                val refused = runCatching { Vault.verify(fa, pinVerified = pinOk) }.getOrElse { "Not unlocked" }
                pinEntry.value = false
                asking.value = false
                if (refused == null) quickBooks.value = books else say(fa, refused)
                return@launch
            }
            // no artificial wait: the phone's prompt (when needed) opens straight away
            val error = runCatching { Vault.unlock(fa, pinVerified = pinOk) }.getOrElse { "Not unlocked" }
            val ok = error == null && Vault.unlocked.value
            if (error != null) say(fa, error)
            pinEntry.value = false
            if (ok && (holo || usePin)) {
                // after the prompt has closed: "Identity verified" over the compass, the ripple, and
                // the library reveals (about 600 ms in all, ripple included)
                verified.value = true
                asking.value = true
                revealedAt.longValue = System.currentTimeMillis()
                kotlinx.coroutines.delay(HOLO_VERIFIED_MS)
            } else if (ok) {
                revealedAt.longValue = System.currentTimeMillis()
            }
            asking.value = false
            verified.value = false
        }
    }
}

/**
 * The projected capsule (about 230 dp wide) with a short light beam from the compass. Modern ice
 * blue, Voyage warm gold. Neutral words only; the phone's own prompt does the real checking.
 */
@Composable
fun MugiRevealCapsule(
    modern: Boolean,
    reduce: Boolean,
    modifier: Modifier = Modifier,
    showBeam: Boolean = true,
) {
    // "Identity verified": a glowing pill projected over the compass (after the phone's prompt)
    val accent = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE4BC77)
    val surface = if (modern) Color(0xE61B1B1D) else Color(0xE63A2A14)
    val rise = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) rise.animateTo(1f, tween(180)) }
    Column(
        modifier.graphicsLayer {
            alpha = rise.value
            translationY = (1f - rise.value) * 12.dp.toPx()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier
                .holoGlow(accent, RoundedCornerShape(32.dp))
                .widthIn(min = 220.dp)
                .heightIn(min = 56.dp)
                .background(surface, RoundedCornerShape(32.dp))
                .border(1.5.dp, accent, RoundedCornerShape(32.dp))
                .padding(horizontal = 22.dp, vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Text("Identity verified", color = Color(0xFFF5F6F8), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
        if (showBeam) HoloBeam(accent, Modifier.width(4.dp).height(36.dp))
    }
}

/** A thin projected light from the compass up to the hologram. */
@Composable
private fun HoloBeam(accent: Color, modifier: Modifier) {
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(accent.copy(alpha = 0.9f), accent.copy(alpha = 0.25f))))
    }
}

/** Soft outer glow behind a hologram shape (drawn natively, no image). */
private fun Modifier.holoGlow(accent: Color, shape: RoundedCornerShape): Modifier = this.drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    for (k in 1..4) {
        val grow = k * 3.dp.toPx()
        val r = (outline as? androidx.compose.ui.graphics.Outline.Rounded)?.roundRect
        if (r != null) {
            drawRoundRect(
                accent.copy(alpha = 0.10f / k),
                topLeft = Offset(-grow, -grow),
                size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 2),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r.topLeftCornerRadius.x + grow),
                style = Stroke(3.dp.toPx()),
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
    val accent = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE4BC77)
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


/**
 * The app PIN inside the hologram: "Verify identity", masked dots, a 3×4 keypad with Cancel and
 * delete, and the beam down to the compass. Ice blue in Modern, warm parchment gold in Voyage. It
 * stays up until the PIN is right or you cancel; checking happens at the last digit, using the
 * existing hashed PIN and failed-attempt pause.
 */
@Composable
fun MugiRevealPinPad(
    modern: Boolean,
    modifier: Modifier = Modifier,
    /** Where a full PIN goes (default: the Silent Reveal request). */
    onSubmit: (String) -> Unit = { MugiReveal.submitPin(it) },
    onCancel: () -> Unit = { MugiReveal.cancelPin() },
    errorText: String? = MugiReveal.pinError.value,
    onTyping: () -> Unit = { MugiReveal.pinError.value = null },
    title: String = "Verify identity",
    showBeam: Boolean = true,
    /** Modern's fingerprint key: the phone's own check instead of the PIN. Null: no such key. */
    onPhone: (() -> Unit)? = { MugiReveal.usePhoneInstead() },
    /** Its own card, or nothing around it (inside a sheet). */
    card: Boolean = true,
) {
    if (modern) {
        CalmPinPad(modifier, onSubmit, onCancel, onPhone, errorText, onTyping, card)
        return
    }
    val accent = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE4BC77)
    val panel = if (modern) Color(0xE61B1B1D) else Color(0xE6513A1A)
    val keyBg = if (modern) Color(0xFF2A2A2C) else Color(0xFFE9CF98)
    val keyText = if (modern) Color(0xFFF5F6F8) else Color(0xFF3A2812)
    val titleColor = if (modern) Color(0xFFF5F6F8) else Color(0xFFFBEFD2)
    val serif = if (modern) null else androidx.compose.ui.text.font.FontFamily.Serif
    val len = Vault.appPinLength().coerceIn(4, 8)
    var pin by remember { mutableStateOf("") }
    val error = errorText
    LaunchedEffect(error) { if (error != null) pin = "" }
    val shape = RoundedCornerShape(26.dp)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .holoGlow(accent, shape)
                .width(272.dp)
                .background(panel, shape)
                .border(1.5.dp, accent, shape)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, color = titleColor, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = serif)
            Text("Enter app PIN", color = titleColor.copy(alpha = 0.85f), fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 14.dp).semantics { contentDescription = "${pin.length} of $len digits entered" },
            ) {
                repeat(len) { i ->
                    Box(
                        Modifier.size(14.dp)
                            .border(1.5.dp, titleColor, androidx.compose.foundation.shape.CircleShape)
                            .then(if (i < pin.length) Modifier.background(accent, androidx.compose.foundation.shape.CircleShape) else Modifier),
                    )
                }
            }
            Text(
                error ?: " ",
                color = Color(0xFFF2B8B5), fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Cancel", "0", "⌫")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    row.forEach { k ->
                        val label = when (k) { "⌫" -> "Delete"; else -> k }
                        Box(
                            Modifier.size(width = 70.dp, height = 50.dp)
                                .background(keyBg.copy(alpha = if (modern) 0.85f else 1f), RoundedCornerShape(12.dp))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable(onClickLabel = label) {
                                    when (k) {
                                        "Cancel" -> onCancel()
                                        "⌫" -> pin = pin.dropLast(1)
                                        else -> if (pin.length < len) {
                                            pin += k
                                            onTyping()
                                            if (pin.length == len) onSubmit(pin)
                                        }
                                    }
                                }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (k == "⌫") {
                                Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = keyText, modifier = Modifier.size(22.dp))
                            } else {
                                Text(k, color = keyText, fontSize = if (k == "Cancel") 15.sp else 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = serif)
                            }
                        }
                    }
                }
            }
        }
        if (showBeam) HoloBeam(accent, Modifier.width(4.dp).height(36.dp))
    }
}


/**
 * Whether holding the compass does anything. With Silent Reveal (or the hold) off, the hold can't
 * reveal, but while private books are showing one last hold always hides them.
 */
internal fun silentHoldAllowed(holdOn: Boolean, silentRevealOn: Boolean, revealed: Boolean): Boolean =
    revealed || (holdOn && silentRevealOn)

/** The whole page for the PIN: whatever is behind it blurs away, Back cancels. */
@Composable
internal fun MugiPinPage() {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { MugiReveal.cancelPin() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect {
            window?.setDimAmount(0f)
            if (window != null && android.os.Build.VERSION.SDK_INT >= 31) {
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 80 }
            }
        }
        // dark enough to hide the page by itself, for phones that can't blur
        Box(Modifier.fillMaxSize().background(Color(0xF00A0A0B)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(64.dp).background(Color(0xFF19191B), androidx.compose.foundation.shape.CircleShape)
                        .border(1.dp, Color(0x2EFFFFFF), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Lock, contentDescription = null, tint = Color(0xFFF5F6F8), modifier = Modifier.size(26.dp)) }
                CalmPinPad(
                    Modifier, { MugiReveal.submitPin(it) }, { MugiReveal.cancelPin() }, { MugiReveal.usePhoneInstead() },
                    MugiReveal.pinError.value, { MugiReveal.pinError.value = null }, card = false,
                )
            }
        }
    }
}

/** Modern (owner-approved Dec 27): a calm pad that only says "Enter your PIN"; nothing on it tells what it opens. */
@Composable
private fun CalmPinPad(
    modifier: Modifier,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    onPhone: (() -> Unit)?,
    error: String?,
    onTyping: () -> Unit,
    card: Boolean = true,
) {
    val len = Vault.appPinLength().coerceIn(4, 8)
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(error) { if (error != null) pin = "" }
    val white = Color(0xFFF5F6F8)
    val circle = androidx.compose.foundation.shape.CircleShape
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.width(300.dp).then(if (card) Modifier.background(Color(0xFF1D1E21), shape).border(1.dp, Color(0x2EFFFFFF), shape) else Modifier).padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Enter your PIN", color = white, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(top = 18.dp).semantics { contentDescription = "${pin.length} of $len digits entered" },
        ) {
            repeat(len) { i -> Box(Modifier.size(12.dp).background(if (i < pin.length) white else Color(0x33FFFFFF), circle)) }
        }
        Text(
            error ?: " ", color = Color(0xFFFF8A8F), fontSize = 13.sp,
            modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "phone", "0", "delete").chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 10.dp)) {
                row.forEach { k ->
                    val digit = k.length == 1
                    if (k == "phone" && onPhone == null) {
                        Box(Modifier.size(66.dp))
                    } else {
                        val label = when (k) { "phone" -> "Use fingerprint or phone lock"; "delete" -> "Delete"; else -> k }
                        Box(
                            Modifier.size(66.dp).clip(circle).background(if (digit) Color(0xFF2A2B2F) else Color.Transparent)
                                .clickable(onClickLabel = label) {
                                    when (k) {
                                        "phone" -> onPhone?.invoke()
                                        "delete" -> pin = pin.dropLast(1)
                                        else -> if (pin.length < len) {
                                            pin += k
                                            onTyping()
                                            if (pin.length == len) onSubmit(pin)
                                        }
                                    }
                                }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            when (k) {
                                "phone" -> Icon(androidx.compose.material.icons.Icons.Outlined.Fingerprint, contentDescription = null, tint = white, modifier = Modifier.size(28.dp))
                                "delete" -> Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = white, modifier = Modifier.size(24.dp))
                                else -> Text(k, color = white, fontSize = 25.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Cancel", color = Color(0xFFB4B5BA), fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).clickable(onClick = onCancel).padding(horizontal = 24.dp, vertical = 13.dp),
        )
    }
}
