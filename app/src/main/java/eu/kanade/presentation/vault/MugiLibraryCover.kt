package eu.kanade.presentation.vault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.ClearWaterReadBar
import eu.kanade.presentation.components.MugiReadLockedHeader
import eu.kanade.presentation.components.MugiReadMode
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.vault.Vault
import kotlin.math.hypot

private const val BOOK_RATIO = 660f / 605f

private fun Context.activity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/**
 * The Library's cover (owner's own picture, approved Dec 23): a glowing closed book. One tap opens it, without a PIN: a
 * ring of light grows out of the book and the Library shows through. It only keeps the Library from being seen by
 * accident; [CaptainsQuartersGate] is the real lock.
 */
@Composable
fun MugiLibraryCover() {
    remember { Vault.ensureLoaded() }
    val covered by Vault.coveredFlow.collectAsState()
    if (!EmbeddedHost.isMugiModern) {
        // the pirate look has no cover: open it, so nothing stays blank
        LaunchedEffect(covered) { if (covered) Vault.openCover() }
        return
    }
    var visible by remember { mutableStateOf(covered) }
    var after by remember { mutableStateOf<(() -> Unit)?>(null) }
    var book by remember { mutableStateOf(Offset.Zero) }
    val light = remember { Animatable(0f) }
    val still = remember { EmbeddedHost.reduceMotion?.invoke() == true }
    LaunchedEffect(covered) {
        if (covered) {
            light.snapTo(0f)
            visible = true
        } else if (visible) {
            // the Library draws its first frames behind the cover, then the light opens it
            repeat(3) { withFrameNanos { } }
            light.animateTo(1f, tween(if (still) 180 else 680, easing = FastOutSlowInEasing))
            visible = false
            after?.invoke()
            after = null
        }
    }
    if (!covered && !visible) return
    val context = LocalContext.current
    val open: (() -> Unit) -> Unit = { then -> if (covered) { after = then; Vault.openCover() } }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                if (still) alpha = 1f - light.value
            }
            .drawWithContent {
                drawContent()
                val t = light.value
                if (t > 0f && !still) {
                    val c = if (book == Offset.Zero) center else book
                    val far = hypot(maxOf(c.x, size.width - c.x), maxOf(c.y, size.height - c.y))
                    val soft = 54.dp.toPx()
                    val r = t * (far + soft)
                    drawCircle(Color.Black, r, c, blendMode = BlendMode.DstOut)
                    val edge = r + soft
                    val glow = (1.25f - t).coerceIn(0f, 1f)
                    drawCircle(
                        Brush.radialGradient(
                            ((r - soft).coerceAtLeast(0f) / edge) to Color.Transparent,
                            (r / edge) to Color(0xFFD9F5FF).copy(alpha = glow),
                            ((r + soft * 0.35f) / edge) to Color(0xFF6CC8FF).copy(alpha = glow * 0.6f),
                            1f to Color.Transparent,
                            center = c, radius = edge,
                        ),
                        edge, c,
                    )
                }
            }
            .background(Color(0xFF062A6B))
            // nothing underneath can be touched
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
    ) {
        Image(painterResource(R.drawable.mugi_library_cover_sky), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            MugiReadLockedHeader(guard = open, clear = true)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                val tall = maxHeight
                val wideRoom = maxWidth
                val art: @Composable (Dp) -> Unit = { wide ->
                    Image(
                        painterResource(R.drawable.mugi_library_cover_book), null, contentScale = ContentScale.Fit,
                        modifier = Modifier.width(wide).aspectRatio(BOOK_RATIO)
                            .onGloballyPositioned { book = it.boundsInRoot().center }
                            .graphicsLayer { val k = 1f + 0.18f * light.value; scaleX = k; scaleY = k }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open Library") { open {} },
                    )
                }
                if (tall < 350.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        art(minOf(tall * BOOK_RATIO, wideRoom * 0.42f))
                        Words(Modifier.weight(1f, fill = false)) { open {} }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        art(minOf(wideRoom, (tall - 184.dp) * BOOK_RATIO, 460.dp))
                        Words(Modifier.fillMaxWidth()) { open {} }
                    }
                }
            }
            ClearWaterReadBar(
                lockedUnlock = { open {} },
                lockedText = "Tap the book to open",
                popoverOpen = false,
                onPopoverChange = { },
                onSwitch = { m ->
                    context.activity()?.let { a ->
                        when (m) {
                            MugiReadMode.WATCH -> { Vault.leaveRead(); EmbeddedHost.leaveToHost(a) }
                            MugiReadMode.ANI_DRAMA -> { Vault.leaveRead(); EmbeddedHost.openAniDrama?.invoke(a) }
                            MugiReadMode.READ -> Unit
                        }
                    }
                },
                canEnter = { m ->
                    when (m) {
                        MugiReadMode.WATCH -> EmbeddedHost.openWatch != null
                        MugiReadMode.ANI_DRAMA -> EmbeddedHost.openAniDrama != null
                        MugiReadMode.READ -> true
                    }
                },
                left = { },
                right = { },
            )
        }
    }
}

@Composable
private fun Words(modifier: Modifier, onOpen: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Library", color = Color(0xFFF1F7FF), fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        Row(Modifier.padding(top = 6.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(72.dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF8FC4FF)))))
            Icon(Icons.Filled.LockOpen, null, tint = Color(0xFFA9CBFF), modifier = Modifier.padding(start = 12.dp).size(18.dp))
            Text("Library closed", color = Color(0xFFD3E4FF), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 8.dp, end = 12.dp))
            Box(Modifier.width(72.dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color(0xFF8FC4FF), Color.Transparent))))
        }
        Row(
            Modifier.widthIn(max = 300.dp).fillMaxWidth().heightIn(min = 54.dp).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xB33F6FC4), Color(0xB31C489C)))).border(1.dp, Color(0xFF8FC8FF), CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Open Library", onClick = onOpen),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = Color(0xFF9BE6FF), modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Text("Open Library", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
