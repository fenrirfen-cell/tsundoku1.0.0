package tachiyomi.presentation.core.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/**
 * MugiVerse Modern (owner-approved Dec 27): on inside the reading side. The main button is white, a switch that is on is
 * white, and what you pick gets a red outline and a red word. Off everywhere else, where nothing changes.
 */
val LocalMugiLook = staticCompositionLocalOf { false }

/** On pages in the glass look: the main button, the word on it, and the quieter words. Null everywhere else. */
class MugiInk(val main: Color, val onMain: Color, val soft: Color)

val LocalMugiInk = staticCompositionLocalOf<MugiInk?> { null }

private val White = Color(0xFFF5F6F8)
private val Ink = Color(0xFF17171A)

@Composable
fun MugiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors? = null,
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = Button(
    onClick = onClick, modifier = modifier, enabled = enabled, shape = shape,
    colors = colors ?: if (LocalMugiLook.current) ButtonDefaults.buttonColors(containerColor = LocalMugiInk.current?.main ?: White, contentColor = LocalMugiInk.current?.onMain ?: Ink) else ButtonDefaults.buttonColors(),
    elevation = elevation, border = border, contentPadding = contentPadding, interactionSource = interactionSource, content = content,
)

@Composable
fun MugiSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors? = null,
    interactionSource: MutableInteractionSource? = null,
) = Switch(
    checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, thumbContent = thumbContent, enabled = enabled,
    // in the glass look every switch is the same, whatever colors a page asks for
    colors = LocalMugiInk.current?.let {
        SwitchDefaults.colors(
            checkedTrackColor = it.main, checkedThumbColor = it.onMain, checkedBorderColor = it.main,
            uncheckedTrackColor = it.soft.copy(alpha = 0.16f), uncheckedThumbColor = it.soft, uncheckedBorderColor = it.soft,
        )
    } ?: colors ?: if (LocalMugiLook.current) {
        SwitchDefaults.colors(
            checkedTrackColor = White, checkedThumbColor = Ink, checkedBorderColor = White,
            uncheckedTrackColor = Color(0xFF313133), uncheckedThumbColor = Color(0xFFB4B5BA), uncheckedBorderColor = Color(0xFF6A6B70),
        )
    } else {
        SwitchDefaults.colors()
    },
    interactionSource = interactionSource,
)

@Composable
fun MugiCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: CheckboxColors? = null,
    interactionSource: MutableInteractionSource? = null,
) = Checkbox(
    checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled,
    colors = colors ?: if (LocalMugiLook.current) CheckboxDefaults.colors(checkedColor = LocalMugiInk.current?.main ?: White, checkmarkColor = LocalMugiInk.current?.onMain ?: Ink) else CheckboxDefaults.colors(),
    interactionSource = interactionSource,
)
