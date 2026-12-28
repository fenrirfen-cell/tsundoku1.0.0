package eu.kanade.presentation.browse

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.components.InLibraryBadge
import eu.kanade.presentation.browse.components.mugiShownFavorite
import kotlinx.coroutines.flow.StateFlow
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.presentation.core.components.withToTop

/**
 * A source opens on its own Home (owner-approved mockup, Dec 27): its most popular books big on top, then
 * its newest and its popular list. What you're reading stays in the Library. The full grids stay under Popular and Latest.
 */
@Composable
fun MugiSourceHome(
    popular: List<StateFlow<Manga>>,
    /** Null while it loads, empty when the source has none. */
    latest: List<StateFlow<Manga>>?,
    /** Popular, Latest, Filter: right under the big picture. */
    buttons: @Composable () -> Unit,
    listState: LazyListState,
    contentPadding: PaddingValues,
    titleOf: (Manga) -> String,
    onOpen: (Manga) -> Unit,
    onSave: (Manga) -> Unit,
    onPopular: () -> Unit,
    onLatest: () -> Unit,
) {
    LazyColumn(
        state = listState.withToTop(),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
    ) {
        item(key = "banner", contentType = "banner") {
            Banner(popular.take(5), contentPadding.calculateTopPadding(), titleOf, onOpen, onSave)
        }
        item(key = "buttons", contentType = "buttons") { buttons() }
        if (latest == null) {
            item(key = "latest", contentType = "wait") {
                Header("Just updated", null)
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(Modifier.fillMaxWidth().height(146.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.07f)))
                }
            }
        } else if (latest.isNotEmpty()) {
            item(key = "latest", contentType = "row") {
                Header("Just updated", onLatest)
                LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    itemsIndexed(latest, key = { _, it -> it.value.id }) { _, flow ->
                        val book by flow.collectAsState()
                        MugiBookCard(book, titleOf(book), Modifier.width(312.dp), onLongClick = { onSave(book) }) { onOpen(book) }
                    }
                }
            }
        }
        item(key = "popular", contentType = "row") {
            Header("Popular", onPopular)
            Books(popular.take(20), titleOf, onOpen, onSave)
        }
    }
}

private val CardWidth = 112.dp
private val CardShape = RoundedCornerShape(13.dp)
private val RowPadding = PaddingValues(horizontal = 16.dp)
private val OnPicture = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 14f))

@Composable
private fun Banner(
    books: List<StateFlow<Manga>>,
    top: androidx.compose.ui.unit.Dp,
    titleOf: (Manga) -> String,
    onOpen: (Manga) -> Unit,
    onSave: (Manga) -> Unit,
) {
    if (books.isEmpty()) return
    val config = LocalConfiguration.current
    val height = top + (config.screenHeightDp.dp * 0.38f).coerceIn(250.dp, 360.dp)
    val base = MaterialTheme.colorScheme.background
    val pager = rememberPagerState { books.size }
    Box(Modifier.fillMaxWidth().height(height)) {
        HorizontalPager(state = pager, key = { books[it].value.id }) { page ->
            val book by books[page].collectAsState()
            // covers are tall and often small: a small one (or a wide screen) shows whole, on a soft copy of itself
            var small by remember(book.id) { mutableStateOf(false) }
            val whole = small || config.screenWidthDp > 600
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = book.asMangaCover(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    onSuccess = { small = it.painter.intrinsicSize.width < 340f },
                    modifier = Modifier.fillMaxSize().then(if (whole) Modifier.blur(24.dp) else Modifier),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to base.copy(alpha = 0.92f),
                            0.28f to base.copy(alpha = 0.62f),
                            0.44f to base.copy(alpha = if (whole) 0.4f else 0.05f),
                            0.72f to base.copy(alpha = 0.86f),
                            1f to base,
                        ),
                    ),
                )
                if (whole) {
                    AsyncImage(
                        model = book.asMangaCover(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = top + 4.dp, end = 18.dp)
                            .height((height - top) * 0.52f).aspectRatio(2f / 3f).clip(CardShape),
                    )
                }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
                    Text(
                        "#${page + 1} POPULAR HERE",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        style = OnPicture,
                    )
                    Text(
                        titleOf(book),
                        color = Color.White,
                        fontSize = 29.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = OnPicture,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Read",
                            color = Color(0xFF0A0A0B),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(CircleShape).background(Color(0xFFF5F6F8))
                                .clickable(role = Role.Button) { onOpen(book) }.padding(horizontal = 30.dp, vertical = 13.dp),
                        )
                        Text(
                            if (mugiShownFavorite(book.id, book.favorite)) "✓ In Library" else "+ Library",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).background(base.copy(alpha = 0.6f))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .clickable(role = Role.Button) { onSave(book) }.padding(horizontal = 18.dp, vertical = 13.dp),
                        )
                    }
                }
            }
        }
        if (books.size > 1) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 35.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(books.size) {
                    val on = it == pager.currentPage
                    Box(Modifier.width(if (on) 18.dp else 7.dp).height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 1f else 0.4f)))
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, onAll: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .then(if (onAll != null) Modifier.clickable(onClickLabel = "See all", onClick = onAll) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (onAll != null) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Books(
    books: List<StateFlow<Manga>>,
    titleOf: (Manga) -> String,
    onOpen: (Manga) -> Unit,
    onSave: (Manga) -> Unit,
) {
    LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        itemsIndexed(books, key = { _, it -> it.value.id }) { i, flow ->
            val book by flow.collectAsState()
            Column(
                Modifier.width(CardWidth).clip(CardShape)
                    .combinedClickable(onLongClickLabel = "Add to library", onLongClick = { onSave(book) }) { onOpen(book) },
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(CardShape).background(Color.White.copy(alpha = 0.07f))) {
                    AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.TopStart).padding(5.dp)) {
                        InLibraryBadge(enabled = mugiShownFavorite(book.id, book.favorite), mangaId = book.id)
                    }
                    if (i < 10) {
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(62.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
                        )
                        Text(
                            "${i + 1}",
                            color = Color.White,
                            fontSize = 40.sp,
                            lineHeight = 44.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = OnPicture,
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 2.dp),
                        )
                    }
                }
                CardTitle(titleOf(book), 2)
            }
        }
    }
}

@Composable
private fun CardTitle(text: String, lines: Int) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 7.dp),
    )
}
