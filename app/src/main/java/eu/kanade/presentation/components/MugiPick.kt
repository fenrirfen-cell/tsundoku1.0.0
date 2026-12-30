package eu.kanade.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/*
 * Modern reading pages (owner, Dec 27): black and gray, with red only where it says something. The picked button is a
 * red outline with a red word and is never filled in; the one main button (Continue, Save…) is white. The Private
 * Library keeps its own red. Voyage looks the way it always did.
 */

private val modernLook get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern

/** A button that can be picked: outlined in [accent] when it is, [off] behind it when it isn't. */
internal fun Modifier.mugiPick(on: Boolean, shape: Shape, accent: Color, off: Color = Color.Transparent): Modifier = when {
    !on -> clip(shape).background(off)
    MugiGlass.settings -> mugiGlass(shape, on = true)
    modernLook -> clip(shape).background(if (MugiIslandLook.secretNow()) Color(0xB81A0A11) else Color(0xB80A0A0B)).border(1.5.dp, accent, shape)
    else -> clip(shape).background(accent)
}

/** The word on a picked button: [accent] in Modern (nothing is behind it), [filled] on Voyage's gold. */
internal fun mugiPickText(accent: Color, filled: Color): Color = if (MugiGlass.settings) MugiGlass.ink else if (modernLook) accent else filled

/** The main button's body: white in Modern (the Private Library too, as approved), [accent] in Voyage. */
internal fun mugiMain(accent: Color): Color = if (MugiGlass.settings) MugiGlass.main else if (modernLook) Color(0xFFF5F6F8) else accent

/** What a switch that is on looks like: white track, dark thumb. */
internal fun mugiSwitchTrack(accent: Color): Color = mugiMain(accent)
internal fun mugiSwitchThumb(other: Color): Color = if (MugiGlass.settings) MugiGlass.onMain else if (modernLook) Color(0xFF17171A) else other
