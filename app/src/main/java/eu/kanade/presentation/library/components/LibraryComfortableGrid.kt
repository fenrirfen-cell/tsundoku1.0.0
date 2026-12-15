package eu.kanade.presentation.library.components

import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.ui.library.LibraryItem
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover

@Composable
internal fun LibraryComfortableGrid(
    items: List<LibraryItem>,
    columns: Int,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    titleMaxLines: Int = 2,
    onLoadMore: (() -> Unit)? = null,
    loadMoreKey: Long = 0,
) {
    val luxTitles = androidx.compose.runtime.remember(items) { items.map { it.libraryManga.manga.title } }
    androidx.compose.runtime.CompositionLocalProvider(LocalLuxBookTitles provides luxTitles) {
    LazyLibraryGrid(
        modifier = Modifier.fillMaxSize(),
        columns = columns,
        contentPadding = contentPadding,
        shelfFill = if (true && onLoadMore == null && searchQuery.isNullOrEmpty()) items.size else -1,
        titleMaxLines = titleMaxLines,
    ) {
        globalSearchItem(searchQuery, onGlobalSearchClicked)

        val look = FenrirLibraryLook.effective()
        // MugiVerse: the one-time "Sort your library by type?" card sits above the books and
        // scrolls away with them (plain grid looks; the shelf looks keep it floating)
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && searchQuery.isNullOrEmpty() &&
            look != FenrirLibraryLook.Look.Luxury && look != FenrirLibraryLook.Look.Bookshelf
        ) {
            item(
                key = "mugi-setup-card",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                contentType = "mugi_setup_card",
            ) {
                androidx.compose.runtime.DisposableEffect(Unit) {
                    MugiSetupInGrid.intValue = MugiSetupInGrid.intValue + 1
                    onDispose { MugiSetupInGrid.intValue = MugiSetupInGrid.intValue - 1 }
                }
                MugiSetupFoldersCard(Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            }
        }
        // MugiVerse: with "Group by type" on, a small title over each group (Manhwa, Manhua…).
        // Only in the plain grid looks (shelf looks place books in fixed spots).
        val sections = if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && MugiCollections.groupByType.value &&
            searchQuery.isNullOrEmpty() && look != FenrirLibraryLook.Look.Luxury && look != FenrirLibraryLook.Look.Bookshelf
        ) {
            mugiTypeSections(items)
        } else {
            null
        }
        if (sections != null) {
            var start = 0
            sections.forEach { (title, sub, group) ->
                item(
                    key = "mugi-section-$title",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                    contentType = "mugi_section_title",
                ) { MugiSectionTitle(title, sub) }
                val offset = start
                itemsIndexed(items = group, contentType = { _, _ -> "library_comfortable_grid_item" }) { i, libraryItem ->
                    val manga = libraryItem.libraryManga.manga
                    androidx.compose.foundation.layout.Box(Modifier.mugiInfinityShelf()) {
                    FenrirLibraryGridItem(
                        item = libraryItem,
                        isSelected = manga.id in selection,
                        onClick = { onClick(libraryItem.libraryManga) },
                        onLongClick = { onLongClick(libraryItem.libraryManga) },
                        titleMaxLines = titleMaxLines,
                        flyOnClick = selection.isEmpty(),
                        index = offset + i,
                    )
                    }
                }
                start += group.size
            }
            loadMoreSentinel(loadMoreKey, onLoadMore)
            return@LazyLibraryGrid
        }

        itemsIndexed(
            items = items,
            contentType = { _, _ -> "library_comfortable_grid_item" },
        ) { itemIndex, libraryItem ->
            val manga = libraryItem.libraryManga.manga
            // Fenrir: cover like the preview (title under the cover, progress, % read).
            // MugiVerse: on the Infinity Shelf orbit while switching categories (flat at rest)
            // the book the thumbwheel landed on glows briefly (design handoff p.12: jump to and highlight, never open)
            // Read-wheel handoff: while the wheel is dragged the focused cover lifts slightly with a cyan edge and the
            // others soften (still recognizable, titles readable)
            val wheelIndex = MugiWheel.preview.value
            val wheelFocus = wheelIndex != null && MugiWheel.books.value.getOrNull(wheelIndex)?.id == manga.id
            val wheelLit = wheelFocus || MugiWheelHighlight.id.value == manga.id
            val wheelSoft = wheelIndex != null && !wheelFocus
            val lift by androidx.compose.animation.core.animateFloatAsState(if (wheelFocus) 1f else 0f, androidx.compose.animation.core.tween(140), label = "wheelLift")
            val soft by androidx.compose.animation.core.animateFloatAsState(if (wheelSoft) 1f else 0f, androidx.compose.animation.core.tween(140), label = "wheelSoft")
            androidx.compose.foundation.layout.Box(
                Modifier.mugiInfinityShelf()
                    .graphicsLayer {
                        val sc = 1f + 0.05f * lift
                        scaleX = sc; scaleY = sc
                        translationY = -6.dp.toPx() * lift
                        alpha = 1f - 0.3f * soft
                    }
                    .then(
                        if (wheelLit) Modifier.border(2.dp, androidx.compose.ui.graphics.Color(0xFF19F4FF), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) else Modifier,
                    ),
            ) {
            FenrirLibraryGridItem(
                item = libraryItem,
                isSelected = manga.id in selection,
                onClick = { onClick(libraryItem.libraryManga) },
                onLongClick = { onLongClick(libraryItem.libraryManga) },
                titleMaxLines = titleMaxLines,
                flyOnClick = selection.isEmpty(),
                index = itemIndex,
            )
            }
            return@itemsIndexed
            MangaComfortableGridItem(
                isSelected = manga.id in selection,
                title = manga.title,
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
                titleMaxLines = titleMaxLines,
            )
        }

        loadMoreSentinel(loadMoreKey, onLoadMore)
    }
    }
}

/** MugiVerse: the groups for "Group by type" (in the order they're already sorted), or null when only one. */
internal fun mugiTypeSections(items: List<LibraryItem>): List<Triple<String, String, List<LibraryItem>>>? {
    val groups = items.groupBy { MugiCollections.kindOf(it.libraryManga.manga) }
    if (groups.size < 2) return null
    return groups.entries
        .sortedBy { it.key?.rank ?: Int.MAX_VALUE }
        .map { (kind, list) ->
            val title = when (kind) {
                null -> "Other"
                eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.LIGHT_NOVEL -> "Light novels"
                eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEB_NOVEL -> "Web novels"
                eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.TRADITIONAL -> "Traditional novels"
                else -> kind.label
            }
            val sub = listOfNotNull(kind?.country, "${list.size}").joinToString(" · ")
            Triple(title, sub, list)
        }
}

@Composable
internal fun MugiSectionTitle(title: String, sub: String) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    androidx.compose.foundation.layout.Row(
        Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = androidx.compose.ui.Alignment.Bottom,
    ) {
        androidx.compose.material3.Text(
            title,
            color = if (modern) androidx.compose.ui.graphics.Color(0xFFF5F7FA) else androidx.compose.ui.graphics.Color(0xFFF5D99A),
            fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        )
        androidx.compose.material3.Text(
            "  $sub",
            color = if (modern) androidx.compose.ui.graphics.Color(0xFFB9BEC9) else androidx.compose.ui.graphics.Color(0xFFC8BAA5),
            fontSize = 12.sp,
        )
    }
}
