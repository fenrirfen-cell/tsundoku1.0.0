package eu.kanade.presentation.browse.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.runtime.Composable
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
