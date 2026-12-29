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

private fun markColor(word: String) = androidx.compose.ui.graphics.Color(
    when (word) {
        "Dropped" -> 0xFFFF8A8E
        "Finished" -> 0xFF7FD8A0
        "On a break" -> 0xFFFFD27A
        "Caught up" -> 0xFF8FC7F5
        "In Library" -> 0xFFFF5C63
        else -> 0xFFFFB37A
    },
)

private fun markIcon(word: String) = when (word) {
    "Dropped" -> Icons.Outlined.Block
    "Finished" -> Icons.Outlined.Check
    "On a break" -> Icons.Outlined.Pause
    "Caught up" -> Icons.Outlined.Schedule
    "In Library" -> Icons.Outlined.Bookmark
    else -> Icons.Outlined.Add
}

/** Readable on any cover: its small picture in the mark's color and a white word, on nearly black. */
@Composable
internal fun MugiCoverMark(word: String) = Mark(
    word, 10.5f,
    Modifier.clip(RoundedCornerShape(50)).background(MarkBack).padding(start = 5.dp, end = 7.dp, top = 2.dp, bottom = 2.dp),
)

private val MarkBack = androidx.compose.ui.graphics.Color(0xE6101012)

/** [size] in dp: a cover doesn't grow with the phone's letter size, so the word on it can't either. */
@Composable
private fun Mark(word: String, size: Float, modifier: Modifier, gap: Float = 3f) {
    val letters = with(androidx.compose.ui.platform.LocalDensity.current) { size.dp.toSp() }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(markIcon(word), contentDescription = null, tint = markColor(word), modifier = Modifier.size((size + 1.5f).dp))
        androidx.compose.material3.Text(
            word, color = androidx.compose.ui.graphics.Color(0xFFF5F6F8), fontSize = letters, lineHeight = letters * 1.25f, letterSpacing = 0.sp,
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
        word, 9f,
        Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clip(RoundedCornerShape(50)).background(MarkBack).padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp), 2f,
    )
}
