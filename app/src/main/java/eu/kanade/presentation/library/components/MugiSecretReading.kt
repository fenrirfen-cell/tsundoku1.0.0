package eu.kanade.presentation.library.components

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.vault.PrivacyChange
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uy.kohesive.injekt.api.get

/**
 * MugiVerse Secret Reading (one unified privacy view). Hold the compass to verify (the existing
 * method); then the corner bookmark on the reading card is the ONE switch between the regular and
 * the private collection. Holding the compass again locks: private books, the bookmark and the
 * secret colours go away in the same call, whatever animation is running.
 */
object MugiLibraryAccent {
    /** Existing Modern Read blue. */
    val Normal = Color(0xFF19F4FF)

    /** Secret Library crimson (approved Signature palette; never purple). */
    val Secret = Color(0xFFE35D68)

    /** Voyage keeps its antique gold; secret cues are coral. */
    val VoyageGold = Color(0xFFD4AF65)

    fun of(modern: Boolean, secret: Boolean): Color = when {
        secret -> Secret
        modern -> Normal
        else -> VoyageGold
    }

    /** Text on top of a filled accent button. */
    fun onAccent(secret: Boolean): Color = if (secret) Color(0xFF2A0E10) else Color(0xFF06222E)
}

/** Positions kept separately for the regular and the secret collection (indices only, no titles). */
object MugiModeMemory {
    val pages = HashMap<Boolean, Int>()

    /**
     * The category each collection has open, by id (not position): a move that makes a tab appear
     * or disappear in one collection never changes which category the other one shows. My Library's
     * survives a restart; the Secret Library's is forgotten on every lock.
     */
    private val pageIds = HashMap<Boolean, Long>()
    private val prefs by lazy {
        uy.kohesive.injekt.Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_mode_memory"), android.content.Context.MODE_PRIVATE)
    }
    fun categoryId(secret: Boolean): Long? = pageIds[secret]
        ?: if (secret) null else runCatching { prefs.getLong("regular_category", Long.MIN_VALUE) }.getOrNull()?.takeIf { it != Long.MIN_VALUE }
    fun rememberCategory(secret: Boolean, id: Long) {
        if (pageIds[secret] == id) return
        pageIds[secret] = id
        if (!secret) runCatching { prefs.edit().putLong("regular_category", id).apply() }
    }
    /** (secret, category id) → book in front of the reading card. */
    val carousel = HashMap<Pair<Boolean, Long?>, Int>()

    /** (secret, category id) → first visible item and its offset. */
    val scroll = HashMap<Pair<Boolean, Long?>, Pair<Int, Int>>()

    /** Country / novel chips picked in each collection (category id → chip). */
    val countryChips = HashMap<Boolean, Map<Long, String>>()
    val novelChips = HashMap<Boolean, Map<Long, String>>()

    /** Books to bring into view once (after "View" on the Undo bar). */
    val focus = mutableStateOf<Set<Long>>(emptySet())

    /** Drops everything that belongs to the secret collection (on every lock). */
    fun forgetSecret() {
        pages.remove(true)
        pageIds.remove(true)
        carousel.keys.removeAll { it.first }
        scroll.keys.removeAll { it.first }
        countryChips.remove(true)
        novelChips.remove(true)
        MugiContinueCache.forgetSecret()
        focus.value = emptySet()
    }
}

/** The bookmark flip shared by the reading card and the shelf (0 = idle). */
object MugiPrivacyFlip {
    val progress = mutableFloatStateOf(0f)
    val running = mutableStateOf(false)

    /** Card rotation for the current progress. */
    val rotationY: Float get() = if (running.value) flipRotation(progress.floatValue) else 0f

    /** The shelf fades through edge-on with the card, so the two collections never blend. */
    val shelfAlpha: Float
        get() = if (!running.value) 1f else kotlin.math.abs(kotlin.math.cos(Math.toRadians(rotationY.toDouble()))).toFloat()

    /**
     * Flips to [toSecret]. The collection swaps edge-on, only if the same verified session is still
     * open; a lock at any moment cancels the flip and the card snaps flat on the public side.
     */
    suspend fun flip(toSecret: Boolean, reduceMotion: Boolean) {
        if (running.value) return
        val gen = Vault.sessionGen.value
        if (!Vault.unlocked.value) return
        if (reduceMotion) {
            Vault.setSecretView(toSecret, gen)
            return
        }
        val split = FLIP_OUT_MS.toFloat() / (FLIP_OUT_MS + FLIP_IN_MS)
        running.value = true
        try {
            animate(0f, split, animationSpec = tween(FLIP_OUT_MS, easing = FastOutLinearInEasing)) { v, _ ->
                if (gen != Vault.sessionGen.value) throw CancellationException("locked")
                progress.floatValue = v
            }
            if (!Vault.setSecretView(toSecret, gen)) return
            animate(split, 1f, animationSpec = tween(FLIP_IN_MS, easing = LinearOutSlowInEasing)) { v, _ ->
                if (gen != Vault.sessionGen.value) throw CancellationException("locked")
                progress.floatValue = v
            }
        } catch (_: CancellationException) {
            // lock or leaving: nothing to finish, the view already shows the public side
        } finally {
            progress.floatValue = 0f
            running.value = false
        }
    }
}

internal fun mugiReduceMotion(context: android.content.Context): Boolean =
    runCatching {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

/**
 * Side effects of the collection shown: the screen is kept out of screenshots and the recent-apps
 * preview while the secret collection is on (as the Private Library already does), chips are kept
 * per collection, and a lock forgets every secret position.
 */
@Composable
internal fun MugiLibraryModeEffects(secret: Boolean) {
    val activity = LocalContext.current as? android.app.Activity
    DisposableEffect(secret) {
        if (secret) activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (secret) activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    // chips picked in one collection don't filter the other one (chips never reveal privacy, so
    // swapping right after the frame is safe)
    val last = androidx.compose.runtime.remember { intArrayOf(if (secret) 1 else 0) }
    LaunchedEffect(secret) {
        val old = last[0] == 1
        if (old == secret) return@LaunchedEffect
        MugiModeMemory.countryChips[old] = MugiCollections.countryChip.toMap()
        MugiModeMemory.novelChips[old] = MugiCollections.novelChip.toMap()
        MugiCollections.countryChip.clear()
        MugiCollections.countryChip.putAll(MugiModeMemory.countryChips[secret].orEmpty())
        MugiCollections.novelChip.clear()
        MugiCollections.novelChip.putAll(MugiModeMemory.novelChips[secret].orEmpty())
        last[0] = if (secret) 1 else 0
    }
    val unlocked by Vault.unlocked.collectAsState()
    LaunchedEffect(unlocked) { if (!unlocked) MugiModeMemory.forgetSecret() }
}

/**
 * The corner bookmark inset in the reading card's bottom-right border (only while verified).
 * Book + swap on the regular side, keyhole + swap on the secret side; 48 dp touch target.
 */
@Composable
internal fun MugiReadingBookmark(secret: Boolean, modern: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fill = if (secret) MugiLibraryAccent.Secret else MugiLibraryAccent.of(modern, false)
    val ink = Color(0xFF101114)
    Box(
        modifier
            .size(width = 64.dp, height = 48.dp)
            .toggleable(
                value = secret,
                role = Role.Switch,
                onValueChange = { on -> scope.launch { MugiPrivacyFlip.flip(on, mugiReduceMotion(context)) } },
            )
            .semantics {
                contentDescription = "Secret reading"
                stateDescription = if (secret) "Showing private books" else "Showing regular books"
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Canvas(Modifier.size(width = 64.dp, height = 32.dp)) {
            // geometry from the approved bookmark reference (80 x 40 units)
            scale(size.width / 80f, size.height / 40f, pivot = Offset.Zero) {
                drawPath(
                    Path().apply {
                        moveTo(0f, 40f)
                        cubicTo(15f, 40f, 12f, 5f, 34f, 5f)
                        lineTo(80f, 5f)
                        lineTo(80f, 40f)
                        close()
                    },
                    fill,
                )
                val stroke = Stroke(width = 1.8f * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                if (secret) {
                    // keyhole
                    drawPath(
                        Path().apply {
                            addOval(androidx.compose.ui.geometry.Rect(Offset(39f, 18.5f), 5f))
                            moveTo(36.5f, 21f)
                            lineTo(41.5f, 21f)
                            lineTo(45f, 30f)
                            lineTo(33f, 30f)
                            close()
                        },
                        ink,
                    )
                } else {
                    // open book
                    drawPath(
                        Path().apply {
                            moveTo(39f, 15f)
                            quadraticTo(33f, 11f, 27f, 14f)
                            lineTo(27f, 29f)
                            quadraticTo(33f, 26f, 39f, 30f)
                            quadraticTo(45f, 26f, 51f, 29f)
                            lineTo(51f, 14f)
                            quadraticTo(45f, 11f, 39f, 15f)
                            lineTo(39f, 30f)
                        },
                        ink,
                        style = stroke,
                    )
                }
                // swap arrows
                drawSwap(ink, stroke)
            }
        }
    }
}

private fun DrawScope.drawSwap(ink: Color, stroke: Stroke) {
    drawPath(
        Path().apply {
            moveTo(57f, 17f); lineTo(72f, 17f); lineTo(68f, 13f)
            moveTo(72f, 27f); lineTo(57f, 27f); lineTo(61f, 31f)
        },
        ink,
        style = stroke,
    )
}

/**
 * "2 books hidden · Undo · View" after Make private (or "made public · Undo"). Never shows titles.
 * View verifies if needed, then opens the secret collection on the newly private books.
 */
@Composable
internal fun MugiPrivacyUndoBar(modifier: Modifier = Modifier) {
    val change by Vault.lastPrivacyChange.collectAsState()
    val c = change ?: return
    val undoScope = androidx.compose.runtime.rememberCoroutineScope()
    val activity = LocalContext.current as? android.app.Activity
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val accent = MugiLibraryAccent.of(modern, false)
    LaunchedEffect(c.id) {
        delay(6_000)
        if (Vault.lastPrivacyChange.value?.id == c.id) Vault.lastPrivacyChange.value = null
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (modern) 24.dp else 14.dp))
            .then(
                if (modern) Modifier
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF2232845), Color(0xF5131628))))
                    .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xCCF2FFFF), Color(0x997C6CFF))), RoundedCornerShape(24.dp))
                else Modifier.background(Color(0xF22A1A0E)),
            )
            .padding(start = 18.dp)
            .semantics(mergeDescendants = false) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // r736 handoff design 03: "Moved to Secret Library · Undo" (never titles)
        val text = when {
            modern && c.madePrivate -> if (c.ids.size == 1) "Moved to Secret Library" else "${c.ids.size} books moved to Secret Library"
            else -> c.message
        }
        Text(text, color = Color(0xFFF5F7FA), fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(
            "Undo", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { undoScope.launch { eu.kanade.tachiyomi.data.library.MugiCollectionMove.undo(c) } }.padding(horizontal = 12.dp, vertical = 14.dp),
        )
        if (c.madePrivate && !modern) {
            Text(
                "View", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { mugiViewPrivate(activity, c) }.padding(horizontal = 12.dp, vertical = 14.dp),
            )
        }
    }
}

private fun mugiViewPrivate(activity: android.app.Activity?, c: PrivacyChange) {
    Vault.lastPrivacyChange.value = null
    MugiModeMemory.focus.value = c.ids
    if (Vault.unlocked.value) {
        Vault.setSecretView(true)
    } else {
        // the existing verification; a successful reveal opens the secret collection
        eu.kanade.presentation.components.MugiReveal.request(activity) {}
    }
}
