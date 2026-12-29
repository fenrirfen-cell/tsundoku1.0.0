package eu.kanade.presentation.vault

import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.ClearWaterReadBar
import eu.kanade.presentation.components.MugiReadMode
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.vault.Vault

private fun Context.activity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/**
 * The closed Library (owner-approved Dec 27): only words on your own shelf, too blurred to tell any book. One tap opens
 * it, without a PIN, and the blur clears. It only keeps the Library from being seen by accident; [CaptainsQuartersGate]
 * is the real lock.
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
                alpha = 1f - light.value
            }
            .background(Color(0xFF0A0A0B))
            // a tap anywhere opens it; nothing underneath can be touched
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open Library") { open {} },
    ) {
        MugiHiddenShelf(Modifier.fillMaxSize().graphicsLayer { if (!still) { val k = 1.06f - 0.06f * light.value; scaleX = k; scaleY = k } })
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text("Welcome back", color = Color(0xFFF5F6F8), fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Text("Tap anywhere to open your library", color = Color(0xFFD6D7DB), fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
            ClearWaterReadBar(
                lockedUnlock = { open {} },
                cover = true,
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

/** Your newest covers, decoded only a few dots wide, so no title or face is ever there to see. Never a private book. */
@Composable
internal fun MugiHiddenShelf(modifier: Modifier) {
    val context = LocalContext.current
    val covers by produceState(emptyList<MangaCover>()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val private = Vault.privateIds.value
                Injekt.get<GetLibraryManga>().await().map { it.manga }.filter { it.id !in private }.distinctBy { it.id }
                    .sortedByDescending { it.dateAdded }.take(15).map { it.asMangaCover() }
            }.getOrDefault(emptyList())
        }
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        val across = if (maxWidth > 600.dp) 5 else 3
        // enough rows to reach the bottom of any screen
        val rows = (maxHeight / (maxWidth / across * 1.5f)).toInt() + 1
        if (covers.isNotEmpty()) Column(
            Modifier.fillMaxSize().blur(22.dp).padding(top = 60.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(rows) { r ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(across) { c ->
                        val cover = covers[(r * across + c) % covers.size]
                        AsyncImage(
                            model = remember(cover) {
                                ImageRequest.Builder(context).data(cover).size(10, 15).precision(Precision.EXACT)
                                    .memoryCacheKey("closed-${cover.mangaId}-${cover.lastModified}").build()
                            },
                            contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                            modifier = Modifier.weight(1f).aspectRatio(2f / 3f),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x8C000000), Color(0xCC000000)))))
    }
}
