package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.interactor.SetSortModeForCategory
import eu.kanade.presentation.category.visualName
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.model.sort
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: the library's sort, easy to reach. A small chip under the folder name shows how this
 * folder is sorted ("Date added ↓"); tapping it opens a short sheet with the sort in plain words,
 * the order, and "Only this folder" (each folder its own sort). It uses the app's own sorting, so
 * nothing about loading changes.
 */
private val options: List<Pair<LibrarySort.Type, String>> = listOf(
    LibrarySort.Type.DateAdded to "Date added",
    LibrarySort.Type.LastRead to "Last read",
    LibrarySort.Type.LatestChapter to "New chapters",
    LibrarySort.Type.UnreadCount to "Unread",
    LibrarySort.Type.Alphabetical to "Title A–Z",
    LibrarySort.Type.TotalChapters to "Most chapters",
    LibrarySort.Type.DownloadedChapters to "Downloaded",
    LibrarySort.Type.TrackerMean to "Your score",
    LibrarySort.Type.SourceName to "Source",
    LibrarySort.Type.LastUpdate to "Last checked",
    LibrarySort.Type.ChapterFetchDate to "Chapters fetched",
    LibrarySort.Type.Random to "Random",
)

private fun label(t: LibrarySort.Type) = options.firstOrNull { it.first == t }?.second ?: "Sort"

/** The two order words for a sort ("Newest first" / "Oldest first", "A–Z" / "Z–A"…). */
private fun orderWords(t: LibrarySort.Type): Pair<String, String> = when (t) {
    LibrarySort.Type.Alphabetical, LibrarySort.Type.SourceName -> "A–Z" to "Z–A"
    LibrarySort.Type.UnreadCount, LibrarySort.Type.TotalChapters, LibrarySort.Type.DownloadedChapters, LibrarySort.Type.TrackerMean -> "Most first" to "Fewest first"
    else -> "Newest first" to "Oldest first"
}

/** For A–Z the "first" word means ascending; for everything else it means descending. */
private fun firstIsAscending(t: LibrarySort.Type) = t == LibrarySort.Type.Alphabetical || t == LibrarySort.Type.SourceName

@Composable
internal fun MugiSortChip(category: Category, modern: Boolean) {
    var open by remember { mutableStateOf(false) }
    val sort = category.sort
    val accent = Color(0xFFFFB62E)
    val arrow = if (sort.type == LibrarySort.Type.Random) "" else if (sort.isAscending) " ↑" else " ↓"
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (modern) Color(0xFF2A2216) else Color(0x33E2BA72))
            .clickable(onClickLabel = "Change how this folder is sorted") { open = true }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Text(" " + label(sort.type) + arrow + (if (MugiCollections.groupByType.value) " · Grouped" else ""), color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    if (open) MugiSortSheet(category, modern) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MugiSortSheet(category: Category, modern: Boolean, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val setSort = remember { Injekt.get<SetSortModeForCategory>() }
    var type by remember { mutableStateOf(category.sort.type) }
    var ascending by remember { mutableStateOf(category.sort.isAscending) }
    var perFolder by remember { mutableStateOf(prefs.categorizedDisplaySettings.get()) }
    val bg = if (modern) Color(0xFF1D2028) else Color(0xFF2A1A0E)
    val chip = if (modern) Color(0xFF262A34) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF5D99A)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8BAA5)
    val accent = Color(0xFFFFB62E)

    fun apply() {
        val dir = if (ascending) LibrarySort.Direction.Ascending else LibrarySort.Direction.Descending
        scope.launch { withContext(Dispatchers.IO) { runCatching { setSort.await(category, type, dir) } } }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = bg) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
            Text("Sort books", color = text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(category.visualName, color = muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (t, name) ->
                    val on = t == type
                    Box(
                        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) accent else chip)
                            .clickable {
                                if (t != type) {
                                    type = t
                                    // a fresh pick starts with its natural order (newest / A–Z / most first)
                                    ascending = firstIsAscending(t)
                                    apply()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(name, color = if (on) Color(0xFF2A1C02) else text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
                }
            }
            if (type != LibrarySort.Type.Random) {
                val (first, second) = orderWords(type)
                val firstOn = ascending == firstIsAscending(type)
                Row(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chip).padding(3.dp)) {
                    listOf(first to true, second to false).forEach { (word, isFirst) ->
                        val on = firstOn == isFirst
                        Box(
                            Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) (if (modern) Color(0xFF3A3F4B) else Color(0xFF5A3A22)) else Color.Transparent)
                                .clickable {
                                    ascending = if (isFirst) firstIsAscending(type) else !firstIsAscending(type)
                                    apply()
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text(word, color = if (on) text else muted, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) }
                    }
                }
            }
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Group by type", color = text, fontSize = 15.sp)
                    Text("Manhwa together, then manhua, then Japanese webtoons…", color = muted, fontSize = 12.sp)
                }
                Switch(
                    checked = MugiCollections.groupByType.value,
                    onCheckedChange = { MugiCollections.setGroupByType(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color(0xFF2A1C02)),
                )
            }
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Only this folder", color = text, fontSize = 15.sp)
                    Text(
                        if (perFolder) "Each folder keeps its own sort." else "One sort for every folder.",
                        color = muted, fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = perFolder,
                    onCheckedChange = {
                        perFolder = it
                        prefs.categorizedDisplaySettings.set(it)
                        // turning it off: this folder's sort becomes the sort for every folder
                        if (!it) apply()
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color(0xFF2A1C02)),
                )
            }
        }
    }
}

/**
 * Korean / Chinese / Japanese chips under a folder's name: shown only when the folder holds books
 * from more than one of them (e.g. your Webtoon folder). "All" is the default; nothing moves.
 */
@Composable
internal fun MugiCountryChips(category: Category, books: List<eu.kanade.tachiyomi.ui.library.LibraryItem>) {
    val version by eu.kanade.tachiyomi.data.library.MugiMetadata.version.collectAsState()
    val counts = remember(books, version) {
        books.mapNotNull { MugiCollections.kindOf(it.libraryManga.manga)?.country }.groupingBy { it }.eachCount()
    }
    val picked = MugiCollections.countryChip[category.id]
    if (counts.size < 2 && picked == null) return
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val chip = if (modern) Color(0xFF262A34) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF5D99A)
    val accent = Color(0xFFFFB62E)
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
    ) {
        val all = listOf(null to books.size) + listOf("Korean", "Chinese", "Japanese").mapNotNull { c -> counts[c]?.let { c to it } }
        items(all.size) { i ->
            val (c, n) = all[i]
            val on = picked == c
            Box(
                Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) accent else chip)
                    .clickable(onClickLabel = "Show ${c ?: "all"}") {
                        if (c == null) MugiCollections.countryChip.remove(category.id) else MugiCollections.countryChip[category.id] = c
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text("${c ?: "All"} $n", color = if (on) Color(0xFF2A1C02) else text, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
        }
    }
}

/** The cover badge: the sorter's type (MANHWA, MANHUA, WEBTOON…) with a small colour, else MANGA / NOVEL. */
@Composable
internal fun mugiTypeBadge(manga: tachiyomi.domain.manga.model.Manga): Pair<String, Color> {
    val k = MugiCollections.kindOf(manga) ?: return (if (manga.isNovel) "NOVEL" else "MANGA") to Color(0xFFE4E4EA)
    val color = when (k) {
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANHWA -> Color(0xFF9FE1CB)
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANHUA -> Color(0xFFF0997B)
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEBTOON -> Color(0xFF85B7EB)
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.COMICS -> Color(0xFFFAC775)
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.LIGHT_NOVEL, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEB_NOVEL -> Color(0xFFAFA9EC)
        else -> Color(0xFFE4E4EA)
    }
    return k.badge to color
}
