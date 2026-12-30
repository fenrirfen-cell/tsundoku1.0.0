package eu.kanade.presentation.more.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.components.mugiIslandPage

/** True inside Read settings drawn in the MugiVerse look. */
val LocalMugiReadSettings = staticCompositionLocalOf { false }

object MugiReadSettingsColors {
    // Voyage: walnut and gold; Modern: graphite with Read's amber
    private val m get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    private val g get() = m && eu.kanade.presentation.components.MugiGlass.settings
    val Gold get() = if (g) eu.kanade.presentation.components.MugiGlass.soft else if (m) Color(0xFFA3A3A6) else Color(0xFFD4AF65)
    val BrightGold get() = if (g) eu.kanade.presentation.components.MugiGlass.ink else if (m) Color(0xFFF5F6F8) else Color(0xFFF2D592)
    val ReadGold get() = if (g) eu.kanade.presentation.components.MugiScreenColors.Accent else if (m) (if (secret) Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now) else Color(0xFFEAB84D)
    val Ivory get() = if (g) eu.kanade.presentation.components.MugiGlass.ink else if (m) Color(0xFFF5F6F8) else Color(0xFFF5E8D0)
    // Modern (owner-approved, Dec 24): the Library home's navy, so inside Settings looks like the rest
    private val secret get() = eu.kanade.presentation.components.MugiIslandLook.secretNow()
    val Walnut get() = if (m) (if (secret) Color(0xFF1A0A11) else Color(0xFF0A0A0B)) else Color(0xFF140C07)
    val Panel get() = if (m) (if (secret) Color(0xFF24101A) else Color(0xFF1D1E21)) else Color(0xFF21140C)
    val PanelRaised get() = if (m) (if (secret) Color(0xFF3A1A28) else Color(0xFF2A2A2C)) else Color(0xFF2C1B10)
    val Muted get() = if (g) eu.kanade.presentation.components.MugiGlass.soft else if (m) Color(0xFFB4B5BA) else Color(0xFFC4B08C)
}

/**
 * Read settings in the MugiVerse look: walnut panels, gold headings and edges, ivory text and
 * the Read gold for switches and highlights. Every setting is unchanged. Outside MugiVerse (or
 * with the MugiVerse look off, i.e. the Fenrir look) nothing changes.
 */
@Composable
fun MugiReadSettingsTheme(content: @Composable () -> Unit) {
    if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
        content()
        return
    }
    val open by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !open) {
        CompositionLocalProvider(LocalMugiReadSettings provides true) { MugiGlassPage(content = content) }
        return
    }
    val c = MugiReadSettingsColors
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val scheme = MaterialTheme.colorScheme.copy(
        primary = c.ReadGold,
        onPrimary = Color(0xFF2A1A08),
        primaryContainer = c.PanelRaised,
        onPrimaryContainer = c.Ivory,
        secondary = c.Gold,
        onSecondary = Color(0xFF2A1A08),
        secondaryContainer = c.PanelRaised,
        onSecondaryContainer = if (modern) c.ReadGold else c.Ivory,
        tertiary = c.BrightGold,
        background = if (modern) Color.Transparent else c.Walnut,
        onBackground = c.Ivory,
        surface = c.Walnut,
        onSurface = c.Ivory,
        surfaceVariant = c.Panel,
        onSurfaceVariant = c.Muted,
        surfaceContainerLowest = c.Walnut,
        surfaceContainerLow = c.Panel,
        surfaceContainer = c.Panel,
        surfaceContainerHigh = c.PanelRaised,
        surfaceContainerHighest = c.PanelRaised,
        outline = c.Gold.copy(alpha = 0.55f),
        outlineVariant = c.Gold.copy(alpha = 0.28f),
    )
    CompositionLocalProvider(LocalMugiReadSettings provides true) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            // the pages are see-through; the lit navy lies behind all of them and doesn't move with them
            if (modern) Box(Modifier.fillMaxSize().mugiIslandPage()) { content() } else content()
        }
    }
}
