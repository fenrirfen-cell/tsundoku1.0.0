package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.ui.library.LibraryItem
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover

@Composable
internal fun LibraryCompactGrid(
    items: List<LibraryItem>,
    showTitle: Boolean,
    columns: Int,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    onLoadMore: (() -> Unit)? = null,
    loadMoreKey: Long = 0,
) {
    val luxTitles = androidx.compose.runtime.remember(items) { items.map { it.libraryManga.manga.title } }
    androidx.compose.runtime.CompositionLocalProvider(LocalLuxBookTitles provides luxTitles) {
    LazyLibraryGrid(
        modifier = Modifier.fillMaxSize(),
        columns = columns,
        contentPadding = contentPadding,
        shelfFill = if (showTitle && onLoadMore == null && searchQuery.isNullOrEmpty()) items.size else -1,
        titleMaxLines = 2,
        loadsMore = onLoadMore != null,
    ) {
        globalSearchItem(searchQuery, onGlobalSearchClicked)

        itemsIndexed(
            items = items,
            contentType = { _, _ -> "library_compact_grid_item" },
        ) { itemIndex, libraryItem ->
            val manga = libraryItem.libraryManga.manga
            if (showTitle) {
                // Fenrir: cover like the preview (title under the cover, progress, % read).
                androidx.compose.foundation.layout.Box(Modifier.mugiInfinityShelf()) {
                FenrirLibraryGridItem(
                    item = libraryItem,
                    isSelected = manga.id in selection,
                    onClick = { onClick(libraryItem.libraryManga) },
                    onLongClick = { onLongClick(libraryItem.libraryManga) },
                    flyOnClick = selection.isEmpty(),
                    index = itemIndex,
                )
                }
                return@itemsIndexed
            }
            MangaCompactGridItem(
                isSelected = manga.id in selection,
                title = manga.title.takeIf { showTitle },
                coverData = MangaCover(
                    mangaId = manga.id,
                    sourceId = manga.source,
                    isMangaFavorite = manga.favorite,
                    url = manga.thumbnailUrl,
                    lastModified = manga.coverLastModified,
                ),
                coverBadgeStart = {
                    DownloadsBadge(count = libraryItem.badges.downloadCount)
                    UnreadBadge(count = libraryItem.badges.unreadCount)
                },
                coverBadgeEnd = {
                    LanguageBadge(
                        isLocal = libraryItem.badges.isLocal,
                        sourceLanguage = libraryItem.badges.sourceLanguage,
                    )
                },
                onLongClick = { onLongClick(libraryItem.libraryManga) },
                onClick = { onClick(libraryItem.libraryManga) },
                onClickContinueReading = if (onClickContinueReading != null && libraryItem.unreadCount > 0) {
                    { onClickContinueReading(libraryItem.libraryManga) }
                } else {
                    null
                },
            )
        }

        loadMoreSentinel(loadMoreKey, onLoadMore)
    }
    }
}
