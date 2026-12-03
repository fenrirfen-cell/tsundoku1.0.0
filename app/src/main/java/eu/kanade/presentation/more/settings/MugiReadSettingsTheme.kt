package eu.kanade.presentation.more.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** True inside Read settings drawn in the MugiVerse look. */
val LocalMugiReadSettings = staticCompositionLocalOf { false }

object MugiReadSettingsColors {
    val Gold: Color get() = eu.kanade.presentation.components.mugiGold(Color(0xFFD4AF65))
    val BrightGold: Color get() = eu.kanade.presentation.components.mugiGoldLight(Color(0xFFF2D592))
    val ReadGold: Color get() = eu.kanade.presentation.components.mugiGold(Color(0xFFEAB84D))
    val Ivory: Color get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFFF5F7FA) else Color(0xFFF5E8D0)
    val Walnut: Color get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFF0D0F12) else Color(0xFF140C07)
    val Panel: Color get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFF191D23) else Color(0xFF21140C)
    val PanelRaised: Color get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFF22262D) else Color(0xFF2C1B10)
    val Muted: Color get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) Color(0xFFB4BCC8) else Color(0xFFC4B08C)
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
    val c = MugiReadSettingsColors
    val scheme = MaterialTheme.colorScheme.copy(
        primary = c.ReadGold,
        onPrimary = Color(0xFF2A1A08),
        primaryContainer = c.PanelRaised,
        onPrimaryContainer = c.Ivory,
        secondary = c.Gold,
        onSecondary = Color(0xFF2A1A08),
        secondaryContainer = c.PanelRaised,
        onSecondaryContainer = c.Ivory,
        tertiary = c.BrightGold,
        background = c.Walnut,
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
            content()
        }
    }
}
