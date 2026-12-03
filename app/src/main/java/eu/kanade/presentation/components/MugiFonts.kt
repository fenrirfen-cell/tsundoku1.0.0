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

/** Cinzel (Voyage); Modern uses the system sans-serif. */
val MugiCinzel: FontFamily
    get() = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) FontFamily.Default else CinzelFamily

/** Playfair Display: section headings, book titles and labels (italic for dates and subtitles). */
private val PlayfairFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display_bold, FontWeight.Bold),
    Font(R.font.playfair_display_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.playfair_display_italic_bold, FontWeight.Bold, FontStyle.Italic),
)

/** Voyage's serif; Modern uses the plain system sans-serif in its place. */
val MugiPlayfair: FontFamily
    get() = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) FontFamily.Default else PlayfairFamily
