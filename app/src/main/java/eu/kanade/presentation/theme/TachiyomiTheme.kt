package eu.kanade.presentation.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme
import eu.kanade.presentation.theme.colorscheme.CatppuccinColorScheme
import eu.kanade.presentation.theme.colorscheme.GreenAppleColorScheme
import eu.kanade.presentation.theme.colorscheme.LavenderColorScheme
import eu.kanade.presentation.theme.colorscheme.MidnightDuskColorScheme
import eu.kanade.presentation.theme.colorscheme.MonetColorScheme
import eu.kanade.presentation.theme.colorscheme.MonochromeColorScheme
import eu.kanade.presentation.theme.colorscheme.NordColorScheme
import eu.kanade.presentation.theme.colorscheme.StrawberryColorScheme
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import eu.kanade.presentation.theme.colorscheme.TakoColorScheme
import eu.kanade.presentation.theme.colorscheme.TealTurqoiseColorScheme
import eu.kanade.presentation.theme.colorscheme.TidalWaveColorScheme
import eu.kanade.presentation.theme.colorscheme.TokyoNightColorScheme
import eu.kanade.presentation.theme.colorscheme.YinYangColorScheme
import eu.kanade.presentation.theme.colorscheme.YotsubaColorScheme
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun TachiyomiTheme(
    appTheme: AppTheme? = null,
    amoled: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val uiPreferences = Injekt.get<UiPreferences>()
    BaseTachiyomiTheme(
        appTheme = appTheme ?: uiPreferences.appTheme.get(),
        isAmoled = amoled ?: uiPreferences.themeDarkAmoled.get(),
        content = content,
    )
}

@Composable
fun TachiyomiPreviewTheme(
    appTheme: AppTheme = AppTheme.DEFAULT,
    isAmoled: Boolean = false,
    content: @Composable () -> Unit,
) = BaseTachiyomiTheme(appTheme, isAmoled, content)

@Composable
private fun BaseTachiyomiTheme(
    appTheme: AppTheme,
    isAmoled: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    // Fenrir Read: match the Watch side's near-black and coral red look.
    if (eu.kanade.tachiyomi.EmbeddedHost.isFenrirStyle) {
        // MugiVerse Modern: graphite surfaces with Read's amber; otherwise the warm brown
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        // the page itself is the Library's navy, or the Private Library's plum (owner, Dec 27: pages without their own
        // background were near-black beside the navy ones)
        val open by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
        val shown by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
        val page = eu.kanade.presentation.components.MugiIslandLook.base(open && shown)
        val accent = eu.kanade.presentation.components.MugiAccent.now
        androidx.compose.runtime.LaunchedEffect(appTheme) { eu.kanade.presentation.components.MugiAccent.use(Injekt.get<UiPreferences>().appTheme.get(), context) }
        val scheme = remember(modern, page, accent) {
            if (!modern) FenrirReadColorScheme else if (page != eu.kanade.presentation.components.MugiIslandLook.base(false)) {
                // the Private Library: pop-ups, menus and picked words in its red too
                val plum = androidx.compose.ui.graphics.Color(0xFF24101A)
                val plumHigh = androidx.compose.ui.graphics.Color(0xFF3A1A28)
                val rose = androidx.compose.ui.graphics.Color(0xFFFF797D)
                MugiModernReadColorScheme.copy(
                    background = page, surface = page, surfaceContainerLowest = page, primary = rose, secondary = rose, tertiary = rose, surfaceTint = rose,
                    onPrimaryContainer = rose, onSecondaryContainer = rose, surfaceContainerLow = plum, surfaceContainer = plum, surfaceContainerHigh = plum,
                    surfaceContainerHighest = plumHigh, surfaceVariant = plum, primaryContainer = plumHigh, secondaryContainer = plumHigh,
                )
            } else {
                MugiModernReadColorScheme.copy(
                    background = page, surface = page, surfaceContainerLowest = page, primary = accent, secondary = accent, tertiary = accent, surfaceTint = accent,
                    onPrimaryContainer = accent, onSecondaryContainer = accent,
                )
            }
        }
        MaterialExpressiveTheme(colorScheme = scheme) {
            // gold section headings ("Today", "Yesterday"...) to match the gold titles
            androidx.compose.runtime.CompositionLocalProvider(
                tachiyomi.presentation.core.components.LocalMugiLook provides modern,
                tachiyomi.presentation.core.components.LocalListGroupHeaderColor provides androidx.compose.ui.graphics.Color(if (modern) 0xFFF5F6F8 else 0xFFE8B95A),
                content = content,
            )
        }
        return
    }
    MaterialExpressiveTheme(
        colorScheme = remember(appTheme, isDark, isAmoled) {
            getThemeColorScheme(
                context = context,
                appTheme = appTheme,
                isDark = isDark,
                isAmoled = isAmoled,
            )
        },
        content = content,
    )
}

private fun getThemeColorScheme(
    context: Context,
    appTheme: AppTheme,
    isDark: Boolean,
    isAmoled: Boolean,
): ColorScheme {
    val colorScheme = if (appTheme == AppTheme.MONET) {
        MonetColorScheme(context)
    } else {
        colorSchemes.getOrDefault(appTheme, TachiyomiColorScheme)
    }
    return colorScheme.getColorScheme(
        isDark = isDark,
        isAmoled = isAmoled,
        overrideDarkSurfaceContainers = appTheme != AppTheme.MONET,
    )
}

private val colorSchemes: Map<AppTheme, BaseColorScheme> = mapOf(
    AppTheme.DEFAULT to TachiyomiColorScheme,
    AppTheme.CATPPUCCIN to CatppuccinColorScheme,
    AppTheme.TOKYONIGHT to TokyoNightColorScheme,
    AppTheme.GREEN_APPLE to GreenAppleColorScheme,
    AppTheme.LAVENDER to LavenderColorScheme,
    AppTheme.MIDNIGHT_DUSK to MidnightDuskColorScheme,
    AppTheme.MONOCHROME to MonochromeColorScheme,
    AppTheme.NORD to NordColorScheme,
    AppTheme.STRAWBERRY_DAIQUIRI to StrawberryColorScheme,
    AppTheme.TAKO to TakoColorScheme,
    AppTheme.TEALTURQUOISE to TealTurqoiseColorScheme,
    AppTheme.TIDAL_WAVE to TidalWaveColorScheme,
    AppTheme.YINYANG to YinYangColorScheme,
    AppTheme.YOTSUBA to YotsubaColorScheme,
)


/** Fenrir Read colors: the library's warm dark brown with gold edges, and the Watch side's red. */
private val FenrirReadColorScheme = androidx.compose.material3.darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFFF4D57),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF3A1A1E),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFB3B7),
    secondary = androidx.compose.ui.graphics.Color(0xFFFF6B73),
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF3A1A1E),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFF6B73),
    tertiary = androidx.compose.ui.graphics.Color(0xFFFF8A91),
    onTertiary = androidx.compose.ui.graphics.Color.White,
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF3A1A1E),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFFB3B7),
    background = androidx.compose.ui.graphics.Color(0xFF140E0A),
    onBackground = androidx.compose.ui.graphics.Color.White,
    surface = androidx.compose.ui.graphics.Color(0xFF140E0A),
    onSurface = androidx.compose.ui.graphics.Color.White,
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF2A1E16),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB9A994),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFFFF4D57),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF0C0805),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF1A130E),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF1F1711),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF261C15),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF2E2219),
    outline = androidx.compose.ui.graphics.Color(0xFF8A6A34),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF3E2E1C),
)


/** MugiVerse Modern Read: #111318 background, #1D2028 cards, #FFB62E accent, white text. */
private val MugiModernReadColorScheme = androidx.compose.material3.darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFFF5C63),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF0A0A0B),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF2A2A2C),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFF5C63),
    secondary = androidx.compose.ui.graphics.Color(0xFFFF5C63),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF0A0A0B),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF2A2A2C),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFF5C63),
    tertiary = androidx.compose.ui.graphics.Color(0xFFFF5C63),
    background = androidx.compose.ui.graphics.Color(0xFF0A0A0B),
    onBackground = androidx.compose.ui.graphics.Color(0xFFF5F6F8),
    surface = androidx.compose.ui.graphics.Color(0xFF0A0A0B),
    onSurface = androidx.compose.ui.graphics.Color(0xFFF5F6F8),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF1C1C1E),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB4B5BA),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFFFF5C63),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF0A0A0B),
    // menus, sheets and dialogs: the shared glass body's average (eu.kanade.presentation.components.MugiIslandLook.Sheet, opaque)
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF1D1E21),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF1D1E21),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF1D1E21),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF2A2A2C),
    outline = androidx.compose.ui.graphics.Color(0xFF313133),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF313133),
)
