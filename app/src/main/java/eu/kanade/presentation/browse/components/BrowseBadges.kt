package eu.kanade.presentation.browse.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.Badge

@Composable
internal fun InLibraryBadge(enabled: Boolean, mangaId: Long? = null) {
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
    }
}

/**
 * MugiVerse: whether a source list shows a book as "In library". A private book only shows as saved in
 * Private Library mode; anywhere else it looks like any book you haven't saved, so lists never reveal it.
 */
internal fun mugiShownFavorite(mangaId: Long, favorite: Boolean): Boolean =
    favorite && !eu.kanade.tachiyomi.vault.Vault.hidesLibraryMarks() && (!eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId) || eu.kanade.tachiyomi.vault.Vault.currentView().secret)

/** Readable on any cover: white (or the mark's own color) on nearly black. */
@Composable
private fun MugiCoverMark(word: String) {
    val color = when (word) {
        "Dropped" -> 0xFFFF8A8E
        "Finished" -> 0xFF7FD8A0
        "On a break" -> 0xFFFFD27A
        "Caught up" -> 0xFF8FC7F5
        "In Library" -> 0xFFF5F6F8
        else -> 0xFFFFB37A
    }
    androidx.compose.material3.Text(
        word, color = androidx.compose.ui.graphics.Color(color), fontSize = androidx.compose.ui.unit.TextUnit(10.5f, androidx.compose.ui.unit.TextUnitType.Sp),
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1,
        modifier = androidx.compose.ui.Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color(0xE0101012)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
