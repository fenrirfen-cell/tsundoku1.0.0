package eu.kanade.presentation.more.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.drawMugiBackdrop
import eu.kanade.presentation.components.mugiBackdrop
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.tachiyomi.voyage.MugiReadingStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.presentation.core.components.LocalListGroupHeaderColor
import tachiyomi.presentation.core.components.LocalMugiInk
import tachiyomi.presentation.core.components.MugiInk

/*
 * Settings and every page in it, in the glass look (owner, Dec 30). The colors, the glass and the seven looks are the
 * Library's ([MugiGlass]); here they are only put on.
 */

/** Counts the open pages from the very first frame, so a light look never starts with white words. */
private class OpenPage : RememberObserver {
    init { MugiGlass.inside.intValue++ }
    private var open = true
    private fun close() { if (open) { open = false; MugiGlass.inside.intValue-- } }
    override fun onRemembered() = Unit
    override fun onForgotten() = close()
    override fun onAbandoned() = close()
}

/** [backdrop] off: what's behind the page is drawn already (Settings itself, on the home screen). */
@Composable
internal fun MugiGlassPage(backdrop: Boolean = true, content: @Composable () -> Unit) {
    val open by Vault.unlocked.collectAsState()
    if (!EmbeddedHost.isMugiModern || open || LocalMugiGlass.current) {
        content()
        return
    }
    remember { OpenPage() }
    val ink = MugiGlass.ink
    val soft = MugiScreenColors.Secondary
    val accent = MugiScreenColors.Accent
    val onAccent = MugiScreenColors.OnAccent
    val solid = MugiIslandLook.Sheet
    val body = MugiIslandLook.SurfaceHigh
    val scheme = MaterialTheme.colorScheme.copy(
        primary = accent, onPrimary = onAccent, primaryContainer = body, onPrimaryContainer = ink,
        secondary = accent, onSecondary = onAccent, secondaryContainer = body, onSecondaryContainer = ink,
        tertiary = accent, onTertiary = onAccent, tertiaryContainer = body, onTertiaryContainer = ink,
        background = Color.Transparent, onBackground = ink, surface = Color.Transparent, onSurface = ink,
        surfaceVariant = MugiIslandLook.Surface, onSurfaceVariant = soft, surfaceTint = accent,
        // menus, sheets and dialogs lie over the page: solid
        surfaceContainerLowest = solid, surfaceContainerLow = solid, surfaceContainer = solid, surfaceContainerHigh = solid,
        surfaceContainerHighest = body,
        outline = ink.copy(alpha = 0.5f), outlineVariant = MugiGlass.line,
        error = if (MugiGlass.light) Color(0xFFA3162A) else MaterialTheme.colorScheme.error,
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(
            LocalMugiGlass provides true,
            LocalContentColor provides ink,
            LocalListGroupHeaderColor provides ink,
            LocalMugiInk provides MugiInk(MugiGlass.main, MugiGlass.onMain, soft),
        ) {
            Box(if (backdrop) Modifier.fillMaxSize().mugiPageBackdrop() else Modifier) { content() }
        }
    }
}

/** The book being read. Nothing of it shows while the Library is kept closed. */
@Composable
internal fun Modifier.mugiPageBackdrop(): Modifier {
    val closed by Vault.closedFlow.collectAsState()
    val look = MugiGlass.look
    if (closed && look == MugiLook.BOOK) return drawBehind { drawMugiBackdrop(look, null, null, 1f) }
    // straight to Settings, or Continue Reading is off: the book you read last
    LaunchedEffect(look) {
        if (look != MugiLook.BOOK || MugiBackdrop.cover.value != null) return@LaunchedEffect
        val cover = withContext(Dispatchers.IO) { runCatching { MugiReadingStats.load().nows.firstOrNull()?.book?.cover }.getOrNull() }
        if (cover != null && MugiBackdrop.cover.value == null) MugiBackdrop.cover.value = cover
    }
    return mugiBackdrop()
}

/** What you scroll fades away under the top of the page: there is nothing solid there to hide it. */
internal fun Modifier.mugiFadeTop(from: Dp, to: Dp): Modifier = if (!MugiGlass.settings) this else
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = from.toPx(), endY = to.toPx().coerceAtLeast(from.toPx() + 1f)), blendMode = BlendMode.DstIn)
    }

/** A list under [MugiSettingsTop], which is [top] high. */
internal fun Modifier.mugiFadeUnder(top: Dp): Modifier = mugiFadeTop((top - 14.dp).coerceAtLeast(0.dp), top + 2.dp)
