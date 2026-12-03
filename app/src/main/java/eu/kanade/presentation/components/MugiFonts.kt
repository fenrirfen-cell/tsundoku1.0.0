package eu.kanade.presentation.components

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import eu.kanade.tachiyomi.R

/** Cinzel: major headings and achievement titles. */
private val CinzelFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.Normal),
    Font(R.font.cinzel_bold, FontWeight.Bold),
)

/** Playfair Display: section headings, book titles and labels (italic for dates and subtitles). */
private val PlayfairFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display_bold, FontWeight.Bold),
    Font(R.font.playfair_display_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.playfair_display_italic_bold, FontWeight.Bold, FontStyle.Italic),
)

/** Cinzel headings in the Pirate (Voyage) look; plain sans in Modern. */
val MugiCinzel: FontFamily get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) FontFamily.Default else CinzelFamily

/** Playfair labels in the Pirate (Voyage) look; plain sans in Modern. */
val MugiPlayfair: FontFamily get() = if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) FontFamily.Default else PlayfairFamily

/**
 * Read's gold in the Pirate look; the light-blue accent (or the colour the person picked) in Modern,
 * as the approved Modern palette asks (no yellow in Modern).
 */
fun mugiGold(pirate: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color =
    if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) eu.kanade.tachiyomi.EmbeddedHost.modernAccent else pirate

/** Light gold text in Pirate; plain white text in Modern. */
fun mugiGoldLight(pirate: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color =
    if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) androidx.compose.ui.graphics.Color(0xFFF5F7FA) else pirate
