package eu.kanade.presentation.browse.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.Badge

@Composable
internal fun InLibraryBadge(enabled: Boolean, mangaId: Long? = null, book: tachiyomi.domain.manga.model.Manga? = null) {
    if (enabled) {
        // MugiVerse: a private book wears the Private Library's red (only shown in Private Library mode)
        val private = mangaId != null && eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)
        if (private) {
            Badge(
                imageVector = Icons.Outlined.CollectionsBookmark,
                color = androidx.compose.ui.graphics.Color(0xFFFF797D),
                iconColor = androidx.compose.ui.graphics.Color(0xFF2A0508),
            )
        } else if (mangaId != null && eu.kanade.tachiyomi.EmbeddedHost.isMugi && eu.kanade.tachiyomi.data.library.MugiCoverMarks.on) {
            // MugiVerse: one word for where you are with it (owner, Dec 29)
            MugiCoverMark(eu.kanade.tachiyomi.data.library.MugiCoverMarks.of(mangaId))
        } else {
            Badge(
                imageVector = Icons.Outlined.CollectionsBookmark,
            )
        }
    } else if (book != null && eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
        // not this copy, but the same book from another source is yours
        eu.kanade.tachiyomi.data.library.MugiCoverMarks.ofOther(book)?.let { MugiCoverMark(it) }
    }
}

/**
 * MugiVerse: whether a source list shows a book as "In library". A private book only shows as saved in
 * Private Library mode; anywhere else it looks like any book you haven't saved, so lists never reveal it.
 */
internal fun mugiShownFavorite(mangaId: Long, favorite: Boolean): Boolean =
    favorite && !eu.kanade.tachiyomi.vault.Vault.hidesLibraryMarks() && (!eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId) || eu.kanade.tachiyomi.vault.Vault.currentView().secret)

/** Whether a cover wears a tag: then its bottom left corner is taken. */
@Composable
internal fun mugiHasMark(saved: Boolean, book: tachiyomi.domain.manga.model.Manga): Boolean =
    saved || (eu.kanade.tachiyomi.EmbeddedHost.isMugi && eu.kanade.tachiyomi.data.library.MugiCoverMarks.ofOther(book) != null)

/** A color for what you should notice; null = quiet glass, for the everyday ones (owner's picture, Dec 29). */
private fun markColor(word: String): androidx.compose.ui.graphics.Color? = when (word) {
    "Reading", "Not started", "In Library" -> null
    "Dropped" -> androidx.compose.ui.graphics.Color(0xFFFF8A8E)
    "Finished" -> androidx.compose.ui.graphics.Color(0xFF7FD8A0)
    "On a break" -> androidx.compose.ui.graphics.Color(0xFFFFD27A)
    "Caught up" -> androidx.compose.ui.graphics.Color(0xFF8FC7F5)
    else -> androidx.compose.ui.graphics.Color(0xFFFFB37A)
}

private fun markIcon(word: String) = when (word) {
    "Dropped" -> Icons.Outlined.Block
    "Finished" -> Icons.Outlined.Check
    "On a break" -> Icons.Outlined.Pause
    "Caught up" -> Icons.Outlined.Schedule
    "In Library" -> Icons.Outlined.Bookmark
    else -> Icons.Outlined.Add
}

/** Two pages for a book you're in, an empty circle for one you haven't started. */
private fun Modifier.markDrawing(word: String, ink: androidx.compose.ui.graphics.Color) = drawBehind {
    val line = Stroke(size.width * 0.13f)
    if (word == "Reading") {
        val page = Size(size.width * 0.34f, size.height * 0.66f)
        for (x in floatArrayOf(0.08f, 0.58f)) {
            drawRoundRect(ink, Offset(size.width * x, size.height * 0.17f), page, CornerRadius(size.width * 0.08f), line)
        }
    } else {
        drawCircle(ink, size.minDimension * 0.34f, style = line)
    }
}

/** The tag in the bottom left corner of a cover: color with a dark word when there's something to know, else quiet glass. */
@Composable
internal fun MugiCoverMark(word: String) = Mark(word, if (markColor(word) != null) 10.5f else 9f)

// No live blur: one for each cover is too much for a grid, so the glass is a little darker instead.
private val Glass = androidx.compose.ui.graphics.Color(0xA80E0E11)
private val GlassRim = androidx.compose.ui.graphics.Color(0x40FFFFFF)
private val DarkWord = androidx.compose.ui.graphics.Color(0xFF141416)

/** [size] in dp: a cover doesn't grow with the phone's letter size, so the word on it can't either. */
@Composable
private fun Mark(word: String, size: Float, modifier: Modifier = Modifier, start: Float = 5f, end: Float = 7f, gap: Float = 3f) {
    val letters = with(androidx.compose.ui.platform.LocalDensity.current) { size.dp.toSp() }
    val color = markColor(word)
    val ink = if (color != null) DarkWord else androidx.compose.ui.graphics.Color(0xFFF5F6F8)
    val shape = RoundedCornerShape(50)
    val picture = Modifier.size((size + 1.5f).dp)
    Row(
        modifier.clip(shape).background(color ?: Glass).then(if (color == null) Modifier.border(0.75.dp, GlassRim, shape) else Modifier)
            .padding(start = start.dp, end = end.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (word == "Reading" || word == "Not started") {
            Box(picture.markDrawing(word, ink))
        } else {
            androidx.compose.material3.Icon(markIcon(word), contentDescription = null, tint = ink, modifier = picture)
        }
        androidx.compose.material3.Text(
            word, color = ink, fontSize = letters, lineHeight = letters * 1.25f, letterSpacing = 0.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = gap.dp),
        )
    }
}

/**
 * On the small cover of a line in a list: inside its bottom edge, with the picture all around it. From edge to edge it
 * melted into the dark panel and looked like it was under the cover (owner, Dec 29: "on the cover, not on the bottom").
 */
@Composable
internal fun BoxScope.MugiCoverStrip(saved: Boolean, book: tachiyomi.domain.manga.model.Manga) {
    val marks = eu.kanade.tachiyomi.data.library.MugiCoverMarks
    val private = eu.kanade.tachiyomi.vault.Vault.isPrivate(book.id)
    val word = if (saved) (if (private || !marks.on) "In Library" else marks.of(book.id)) else marks.ofOther(book)
    if (word != null) Mark(
        word, if (markColor(word) != null) 9f else 8.5f,
        Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), start = 4f, end = 6f, gap = 2f,
    )
}
