package eu.kanade.presentation.browse

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import eu.kanade.presentation.browse.components.ExtensionIcon
import eu.kanade.presentation.components.MugiCoverTint
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.MangaCover

/*
 * What the Extensions list and an extension's own page share: the colors of its icon, its health in one word, the covers
 * and the buttons (owner-approved pictures extensions-final-look and extension-page, Dec 28).
 */

internal val ExtWhite = Color(0xFFF5F6F8)
internal val ExtSoft = Color(0xFFB4B5BA)
internal val ExtInk = Color(0xFF17171A)
internal val ExtDeleteBody = Color(0xFF3A1D22)
internal val ExtDeleteWord = Color(0xFFFF9296)

/** The two colors of a card, out of its icon: [light] at the top left, [dark] toward the other corner. */
internal class MugiExtColors(val light: Color, val dark: Color) {
    companion object {
        val Gray = MugiExtColors(Color(0xFF4B4D54), Color(0xFF1D1E21))
        val Off = MugiExtColors(Color(0xFF26272B), Color(0xFF141416))
        fun of(hue: Float, saturation: Float): MugiExtColors {
            val s = saturation.coerceIn(0.38f, 0.58f)
            return MugiExtColors(Color.hsv(hue, s, 0.48f), Color.hsv(hue, s * 0.85f, 0.18f))
        }
    }
}

private object MugiExtTints {
    private val known = java.util.concurrent.ConcurrentHashMap<String, MugiExtColors>()

    fun cached(e: Extension): MugiExtColors? = known[e.pkgName]

    suspend fun of(context: Context, e: Extension): MugiExtColors = known[e.pkgName] ?: withContext(Dispatchers.IO) {
        try {
            val bitmap = when (e) {
                is Extension.JsPlugin -> context.imageLoader.execute(
                    ImageRequest.Builder(context).data(e.iconUrl).size(48).allowHardware(false).build(),
                ).image?.toBitmap()
                else -> (
                    (e as? Extension.Installed)?.icon
                        ?: ExtensionLoader.getExtensionPackageInfoFromPkgName(context, e.pkgName)?.applicationInfo?.loadIcon(context.packageManager)
                    )?.toBitmap(48, 48)
            } ?: return@withContext MugiExtColors.Gray
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val colors = MugiCoverTint.pick(pixels)?.let { (h, s) -> MugiExtColors.of(h, s) } ?: MugiExtColors.Gray
            known[e.pkgName] = colors
            colors
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            MugiExtColors.Gray
        }
    }
}

@Composable
internal fun rememberMugiExtColors(item: MugiExtItem): MugiExtColors {
    val context = LocalContext.current.applicationContext
    val colors by produceState(MugiExtTints.cached(item.extension) ?: MugiExtColors.Gray, item.key) { value = MugiExtTints.of(context, item.extension) }
    return if (item.off) MugiExtColors.Off else colors
}

/** Its health in one short word. The dot and the counts come from the shared checker; nothing is checked here. */
internal class MugiExtHealth(val word: String, val color: Color, val online: Boolean, val ms: Long?)

@Composable
internal fun rememberMugiExtHealth(): (MugiExtItem) -> MugiExtHealth {
    // read here, so the words change by themselves when a check comes in
    @Suppress("UNUSED_VARIABLE") val results by MugiSourceHealth.results
    @Suppress("UNUSED_VARIABLE") val inFlight by MugiSourceHealth.inFlight
    return { item -> mugiExtHealth(item) }
}

private fun mugiExtHealth(item: MugiExtItem): MugiExtHealth {
    if (item.off) return MugiExtHealth("Off", Color(0xFF8D8F96), false, null)
    if (item.needsTrust) return MugiExtHealth("Needs your OK", Color(0xFFFF9F43), false, null)
    val on = item.sources.filter { it.on }.map { it.id }
    val health = MugiSourceHealth.combined(on) ?: MugiSourceHealth.Health.NEVER_CHECKED
    val word = when (health) {
        MugiSourceHealth.Health.ONLINE -> "Online"
        MugiSourceHealth.Health.SLOW -> "Slow"
        MugiSourceHealth.Health.CHECKING -> "Checking"
        MugiSourceHealth.Health.TIMED_OUT -> "No answer"
        MugiSourceHealth.Health.NO_CONNECTION -> "No connection"
        MugiSourceHealth.Health.RATE_LIMITED -> "Busy"
        MugiSourceHealth.Health.AUTH_REQUIRED -> "Needs a sign-in"
        MugiSourceHealth.Health.VERIFICATION_REQUIRED -> "Needs a check"
        MugiSourceHealth.Health.ACCESS_BLOCKED -> "Blocked"
        MugiSourceHealth.Health.UNAVAILABLE -> "Not working"
        MugiSourceHealth.Health.MANUALLY_DISABLED -> "Off"
        MugiSourceHealth.Health.NEVER_CHECKED -> "Not checked yet"
    }
    val ms = on.mapNotNull { MugiSourceHealth.of(it) }.filter { it.lastOkMs > 0 }.maxByOrNull { it.lastOk }?.lastOkMs
    return MugiExtHealth(word, Color(MugiSourceHealth.color(health)), health == MugiSourceHealth.Health.ONLINE, ms)
}

@Composable
internal fun ExtDot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).clip(CircleShape).background(color))

/** "Manga · Online" with the dot in between. */
@Composable
internal fun ExtLine(before: String, health: MugiExtHealth, modifier: Modifier = Modifier, dim: Boolean = false) {
    val ink = if (dim) Color(0x80FFFFFF) else Color(0xC8FFFFFF)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$before  ·", color = ink, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        ExtDot(health.color)
        Text(health.word, color = ink, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1)
    }
}

private val GrayPicture = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
internal fun ExtIcon(item: MugiExtItem, size: Dp, dim: Boolean = false) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Color(0xFF101013)),
        contentAlignment = Alignment.Center,
    ) {
        ExtensionIcon(extension = item.extension, modifier = Modifier.fillMaxSize(), density = if (size > 60.dp) android.util.DisplayMetrics.DENSITY_XXXHIGH else android.util.DisplayMetrics.DENSITY_XHIGH)
        if (dim) Box(Modifier.matchParentSize().background(Color(0x99141416)))
    }
}

/**
 * A cover that's only decoration here. With [ask] a picture that isn't on the phone yet is fetched once and kept (owner,
 * Dec 28); without, it's left out. Which books they are always comes from remembered lists: no source is asked for one.
 */
@Composable
internal fun ExtCover(cover: MangaCover, modifier: Modifier, ask: Boolean = false, gray: Boolean = false, onMissing: () -> Unit = {}) {
    val context = LocalContext.current
    val request = remember(cover, ask) {
        ImageRequest.Builder(context).data(cover).apply { if (!ask) networkCachePolicy(CachePolicy.DISABLED) }.build()
    }
    AsyncImage(
        model = request, contentDescription = null, contentScale = ContentScale.Crop,
        colorFilter = if (gray) GrayPicture else null,
        onError = { onMissing() },
        modifier = modifier.background(Color(0x14FFFFFF)),
    )
}

/** The small white button on a card or in the top line. */
@Composable
internal fun ExtSmallButton(text: String, outlined: Boolean = false, label: String = text, onClick: () -> Unit) {
    // 48 dp to tap, 32 to see
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.heightIn(min = 32.dp).clip(CircleShape)
                .then(if (outlined) Modifier.background(Color(0x14FFFFFF)).border(1.dp, Color(0x40FFFFFF), CircleShape) else Modifier.background(ExtWhite))
                .padding(horizontal = 15.dp),
            contentAlignment = Alignment.Center,
        ) { Text(text, color = if (outlined) ExtWhite else ExtInk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
    }
}

internal enum class ExtButtonLook { MAIN, QUIET, DELETE }

/** The big buttons of a page or a sheet. */
@Composable
internal fun ExtBigButton(text: String, modifier: Modifier = Modifier, look: ExtButtonLook = ExtButtonLook.QUIET, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).then(
            when (look) {
                ExtButtonLook.MAIN -> Modifier.background(ExtWhite)
                ExtButtonLook.QUIET -> Modifier.background(Color(0x17FFFFFF)).border(1.dp, Color(0x2EFFFFFF), CircleShape)
                ExtButtonLook.DELETE -> Modifier.background(ExtDeleteBody)
            },
        ).clickable(enabled = enabled, role = Role.Button, onClickLabel = text, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = when (look) {
            ExtButtonLook.MAIN -> ExtInk
            ExtButtonLook.QUIET -> ExtWhite
            ExtButtonLook.DELETE -> ExtDeleteWord
        }
        Text(text, color = if (enabled) ink else ink.copy(alpha = 0.4f), fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The bar just above the island: what happened, and the way back. */
@Composable
internal fun ExtBar(text: String, action: String?, modifier: Modifier = Modifier, onAction: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF1D1E21))
            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(26.dp)).padding(start = 19.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = ExtWhite, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
        if (action != null) ExtSmallButton(action, onClick = onAction)
    }
}

internal fun extCardBrush(c: MugiExtColors) = Brush.linearGradient(0f to c.light, 0.8f to c.dark)
