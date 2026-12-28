package eu.kanade.presentation.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.MugiCardLine
import eu.kanade.presentation.components.MugiCardWords
import eu.kanade.presentation.components.MugiGlowCard
import eu.kanade.presentation.components.MugiGlowCover
import eu.kanade.presentation.components.MugiPart
import eu.kanade.presentation.components.MugiReadEmpty
import eu.kanade.presentation.components.MugiRoundButton
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.updates.MugiUpdateWords
import eu.kanade.presentation.updates.mugiIslandPadding
import eu.kanade.presentation.updates.mugiUnderTop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** "12 chapters this week, 3h 20m": the line under the page's name. */
internal fun mugiWeekLine(history: List<HistoryUiModel>?): String {
    val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    val week = history.orEmpty().mapNotNull { (it as? HistoryUiModel.Item)?.item }.filter { (it.readAt?.time ?: 0) >= since }
    if (week.isEmpty()) return "What you read lately"
    val minutes = week.sumOf { it.readDuration } / 60_000
    val time = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
    return "${week.size} ${if (week.size == 1) "chapter" else "chapters"} this week" + if (minutes > 0) ", $time" else ""
}

/** Updates › History (owner-approved mockup, Dec 24): the same cards as New, with how far you are and a play button. */
@Composable
internal fun MugiHistoryList(
    history: List<HistoryUiModel>,
    grid: Boolean,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onOpen: (HistoryWithRelations) -> Unit,
    onResume: (HistoryWithRelations) -> Unit,
    onDelete: (HistoryWithRelations) -> Unit,
    onLoadNextPage: () -> Unit,
    /** A cover of the grid; it stays the way it was. */
    cover: @Composable (HistoryWithRelations, Modifier) -> Unit,
) {
    val days = remember(history) {
        val out = mutableListOf<Pair<LocalDate?, MutableList<HistoryWithRelations>>>()
        history.forEach { m ->
            when (m) {
                is HistoryUiModel.Header -> out += m.date to mutableListOf()
                is HistoryUiModel.Item -> {
                    if (out.isEmpty()) out += (null as LocalDate?) to mutableListOf()
                    out.last().second += m.item
                }
            }
        }
        out.filter { it.second.isNotEmpty() }
    }
    // how many chapters a book has, for the ones in your library
    val books by produceState(emptyMap<Long, LibraryManga>(), history) {
        value = withContext(Dispatchers.IO) { runCatching { Injekt.get<GetLibraryManga>().await().associateBy { it.id } }.getOrDefault(emptyMap()) }
    }
    if (days.isEmpty()) {
        MugiReadEmpty(title = "Nothing read yet", message = "Chapters you read show up here, newest first.", modifier = Modifier.padding(padding))
        return
    }
    FastScrollLazyColumn(modifier = Modifier.fillMaxSize().mugiUnderTop(padding), contentPadding = mugiIslandPadding(padding)) {
        days.forEachIndexed { d, (day, entries) ->
            item(key = "h-day-$d-$day", contentType = "day") { MugiPart(if (day != null) relativeDateText(day) else "Earlier") }
            if (grid) {
                items(entries.chunked(3), key = { row -> "h-row-$d-${row.first().id}" }, contentType = { "row" }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { cover(it, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(entries, key = { "h-$d-${it.id}" }, contentType = { "book" }) { e -> Entry(e, books[e.mangaId], onOpen, onResume, onDelete, Modifier.animateItem()) }
            }
        }
        item(key = "h-more") { LaunchedEffect(history.size) { onLoadNextPage() } }
    }
}

@Composable
private fun Entry(
    e: HistoryWithRelations, book: LibraryManga?, onOpen: (HistoryWithRelations) -> Unit, onResume: (HistoryWithRelations) -> Unit, onDelete: (HistoryWithRelations) -> Unit, modifier: Modifier,
) {
    val number = e.chapterNumber.takeIf { it >= 0 }?.let(MugiUpdateWords::number)
    val part = book?.let { MugiUpdateWords.part(e.chapterNumber, it.totalChapters, it.readCount) }
    MugiGlowCard(
        modifier = modifier, onClick = { onResume(e) }, onLongClick = { onDelete(e) }, label = "Resume",
        picture = { MugiGlowCover(e.coverData) },
    ) {
        MangaCover.Book(data = e.coverData, shape = RoundedCornerShape(11.dp), modifier = Modifier.width(60.dp), onClick = { onOpen(e) })
        MugiCardWords(e.title) {
            // "of 965" only when the numbers belong together (some books count again in every volume)
            val total = book?.totalChapters?.takeIf { e.chapterNumber <= it }
            MugiCardLine(
                when {
                    number != null && total != null -> "Chapter $number of $total"
                    number != null -> "Chapter $number"
                    else -> "Resume reading"
                },
                extra = if (e.coverData.isMangaFavorite) null else "Not saved",
            )
            if (part != null) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x38FFFFFF))) {
                Box(Modifier.fillMaxWidth(part).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(MugiScreenColors.Accent))
            }
        }
        MugiRoundButton(Icons.Rounded.PlayArrow, "Resume", filled = true) { onResume(e) }
    }
}
