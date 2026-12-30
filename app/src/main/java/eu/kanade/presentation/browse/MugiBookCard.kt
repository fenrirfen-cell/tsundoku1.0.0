package eu.kanade.presentation.browse

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.components.BrowseSourceLoadingItem
import eu.kanade.presentation.browse.components.InLibraryBadge
import eu.kanade.presentation.browse.components.mugiShownFavorite
import eu.kanade.presentation.components.rememberCoverTint
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.flow.StateFlow
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.plus

/** A wide card in its cover's color: author, title, a little of the story. Shows what the site gave, never loads more for it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MugiBookCard(
    book: Manga,
    title: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    showCover: Boolean = true,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    val cover = book.asMangaCover()
    val tint = rememberCoverTint(cover, enabled = showCover)
    val shape = RoundedCornerShape(18.dp)
    val plain = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier.height(146.dp).clip(shape)
            .background(Brush.linearGradient(listOf(tint?.bookCard ?: plain, tint?.bookCardEnd ?: plain)))
            .border(
                if (selected) 2.5.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f),
                shape,
            )
            .combinedClickable(onLongClickLabel = "Add to library", onLongClick = onLongClick, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ink = if (tint != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.weight(1f).fillMaxHeight()) {
            book.author?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = ink.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(title, color = ink, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val story = book.description?.trim()?.replace('\n', ' ')?.takeIf { it.isNotBlank() }
            if (story != null) {
                Text(
                    story,
                    color = ink.copy(alpha = 0.85f),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            val status = when (book.status) {
                SManga.ONGOING.toLong() -> stringResource(MR.strings.ongoing)
                SManga.COMPLETED.toLong() -> stringResource(MR.strings.completed)
                SManga.ON_HIATUS.toLong() -> stringResource(MR.strings.on_hiatus)
                SManga.CANCELLED.toLong() -> stringResource(MR.strings.cancelled)
                else -> null
            }
            if (status != null) Text(status, color = ink.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 1)
        }
        Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f))) {
            if (showCover) AsyncImage(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.BottomStart).padding(4.dp)) {
                InLibraryBadge(enabled = mugiShownFavorite(book.id, book.favorite), mangaId = book.id, book = book)
            }
        }
    }
}

/** The "Cards" view of a source's list. */
@Composable
fun MugiBookCardList(
    mangaList: LazyPagingItems<StateFlow<Manga>>,
    contentPadding: PaddingValues,
    onMangaClick: (Manga) -> Unit,
    onMangaLongClick: (Manga) -> Unit,
    selectionMode: Boolean,
    selection: Set<Manga>,
    translatedTitles: Map<Long, String>?,
    onMangaVisible: (Manga) -> Unit,
    skipCoverLoading: Boolean,
) {
    LazyColumn(
        state = tachiyomi.presentation.core.components.rememberToTopList(),
        contentPadding = contentPadding + PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(count = mangaList.itemCount) { index ->
            val book by mangaList[index]?.collectAsState() ?: return@items
            if (translatedTitles != null) LaunchedEffect(book.id) { onMangaVisible(book) }
            MugiBookCard(
                book = book,
                title = translatedTitles?.get(book.id) ?: book.title,
                modifier = Modifier.fillMaxWidth(),
                selected = selectionMode && book in selection,
                showCover = !skipCoverLoading,
                onLongClick = { onMangaLongClick(book) },
            ) { onMangaClick(book) }
        }
        item {
            if (mangaList.loadState.append is LoadState.Loading) BrowseSourceLoadingItem()
        }
    }
}
