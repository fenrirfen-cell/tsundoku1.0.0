package eu.kanade.presentation.components

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * The color of picked things on the Read side: the theme you chose (owner, Dec 29: every theme looked the same red).
 * The pages stay dark with all of them; the Private Library keeps its own red.
 */
object MugiAccent {
    val Red = Color(0xFFFF5C63)

    var now by mutableStateOf(load())
        private set

    private fun load(): Color = runCatching { of(Injekt.get<UiPreferences>().appTheme.get(), Injekt.get<android.app.Application>()) }.getOrDefault(Red)

    fun use(theme: AppTheme, context: Context) { of(theme, context).let { if (it != now) now = it } }

    /** Each theme's own color for a dark page. */
    fun of(theme: AppTheme, context: Context): Color = when (theme) {
        AppTheme.MONET -> if (android.os.Build.VERSION.SDK_INT >= 31) {
            runCatching { Color(context.getColor(android.R.color.system_accent1_200)) }.getOrDefault(Red)
        } else {
            Red
        }
        else -> fixed(theme)
    }

    /** Pure (tested). */
    internal fun fixed(theme: AppTheme): Color = when (theme) {
        AppTheme.CATPPUCCIN -> Color(0xFFCBA6F7)
        AppTheme.GREEN_APPLE -> Color(0xFF7ADB8F)
        AppTheme.LAVENDER -> Color(0xFFA98BFF)
        AppTheme.MIDNIGHT_DUSK -> Color(0xFFFF4F93)
        AppTheme.NORD -> Color(0xFF88C0D0)
        AppTheme.STRAWBERRY_DAIQUIRI -> Color(0xFFFFB2B8)
        AppTheme.TAKO -> Color(0xFFF3B375)
        AppTheme.TEALTURQUOISE -> Color(0xFF40E0D0)
        AppTheme.TIDAL_WAVE -> Color(0xFF5ED4FC)
        AppTheme.YOTSUBA -> Color(0xFFFFB59D)
        AppTheme.TOKYONIGHT -> Color(0xFF82AAFF)
        AppTheme.YINYANG, AppTheme.MONOCHROME -> Color(0xFFF5F6F8)
        else -> Red
    }
}
