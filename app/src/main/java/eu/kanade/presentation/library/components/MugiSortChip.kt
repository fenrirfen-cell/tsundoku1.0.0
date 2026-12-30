package eu.kanade.presentation.library.components

import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiPick
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import tachiyomi.presentation.core.components.MugiSwitch as Switch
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
    val accent = eu.kanade.presentation.components.MugiAccent.now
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
        Text(" " + label(sort.type) + arrow + (if (MugiCollections.groupByType.value) " · Grouped" else "") + (MugiCollections.genreChip[category.id]?.let { " · $it" } ?: ""), color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    if (open) MugiSortSheet(category, modern) { open = false }
}

/**
 * "36 books · 33 unread" on the left and a compact charcoal Sort button on the right (under the
 * country chips). The current sort is shown checked inside the sheet, not as permanent text.
 */
@Composable
internal fun MugiCountSortRow(category: Category, books: Int, unread: Int, secret: Boolean, modifier: Modifier = Modifier) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val accent = if (secret) MugiLibraryAccent.Secret else if (modern) MugiLibraryAccent.Normal else Color(0xFFE2BA72)
    val ink = if (modern) Color(0xFFF5F6F8) else Color(0xFFF4E5C7)
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (books == 1) "1 book" else "$books books", color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (unread > 0) {
            Text("  ·  ", color = if (modern) Color(0xFFB4B5BA) else Color(0xFFC8B48A), fontSize = 14.sp)
            Text("$unread unread", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        val shape = RoundedCornerShape(if (modern) 12.dp else 8.dp)
        Box(Modifier.heightIn(min = 48.dp).clip(shape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Sort books") { open = true }, contentAlignment = Alignment.Center) {
            Row(
                Modifier.clip(shape)
                    .then(
                        if (modern) Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape)
                        else Modifier.background(Color(0xE61C110A)).border(1.dp, Color(0xFFC9954D), shape),
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sort", color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    if (open) MugiSortSheet(category, modern) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MugiSortSheet(category: Category, modern: Boolean, onDismiss: () -> Unit) {
    if (modern && !eu.kanade.tachiyomi.vault.Vault.currentView().secret) {
        MugiGlassSortSheet(category, onDismiss)
        return
    }
    val scope = rememberCoroutineScope()
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val setSort = remember { Injekt.get<SetSortModeForCategory>() }
    // Secret Library: its own sort per category (never changes the regular library's)
    val secretSort = eu.kanade.tachiyomi.vault.Vault.currentView().secret
    val startSort = if (secretSort) eu.kanade.tachiyomi.vault.MugiSecretSort.get(category.id, category.sort) else category.sort
    var type by remember { mutableStateOf(startSort.type) }
    var ascending by remember { mutableStateOf(startSort.isAscending) }
    var perFolder by remember { mutableStateOf(prefs.categorizedDisplaySettings.get()) }
    val bg = if (modern) eu.kanade.presentation.components.MugiIslandLook.Sheet else Color(0xFF2A1A0E)
    val chip = if (modern) Color(0xFF2A2A2C) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF5D99A)
    val muted = if (modern) Color(0xFFB4B5BA) else Color(0xFFC8BAA5)
    val accent = eu.kanade.presentation.components.MugiAccent.now

    fun apply() {
        val dir = if (ascending) LibrarySort.Direction.Ascending else LibrarySort.Direction.Descending
        if (secretSort) {
            eu.kanade.tachiyomi.vault.MugiSecretSort.set(category.id, LibrarySort(type, dir))
        } else {
            scope.launch { withContext(Dispatchers.IO) { runCatching { setSort.await(category, type, dir) } } }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
            Text("Sort books", color = text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(category.visualName, color = muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))
            if (modern) {
                MugiSortTiles(options.map { it.first }, type, ascending, Modifier) { t, up ->
                    type = t
                    ascending = up
                    apply()
                }
            } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (t, name) ->
                    val on = t == type
                    Box(
                        Modifier.heightIn(min = 40.dp).mugiPick(on, RoundedCornerShape(20.dp), accent, chip)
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
                    ) { Text(if (on) "✓ $name" else name, color = if (on) eu.kanade.presentation.components.mugiPickText(accent, Color(0xFF2A1C02)) else text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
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
                                .background(if (on) (if (modern) Color(0xFF2A2A2C) else Color(0xFF5A3A22)) else Color.Transparent)
                                .clickable {
                                    ascending = if (isFirst) firstIsAscending(type) else !firstIsAscending(type)
                                    apply()
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text(if (on) "✓ $word" else word, color = if (on) text else muted, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) }
                    }
                }
            }
            }
            // Genre: show only books with this genre (from the sources and the sorter's lookups)
            var genres by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
            androidx.compose.runtime.LaunchedEffect(category.id) {
                genres = withContext(Dispatchers.IO) {
                    runCatching {
                        Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await()
                            .filter { category.id in it.categories || (category.id == 0L && it.categories.isEmpty()) }
                            .distinctBy { it.manga.id }
                            .flatMap { MugiCollections.genresOf(it.manga) }
                            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
                            .take(24).map { it.key to it.value }
                    }.getOrDefault(emptyList())
                }
            }
            val pickedGenre = MugiCollections.genreChip[category.id]
            if (!genres.isNullOrEmpty() || pickedGenre != null) {
                Text("Genre", color = text, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf<Pair<String?, Int>>(null to 0) + genres.orEmpty()).forEach { (g, n) ->
                        val on = pickedGenre == g
                        Box(
                            Modifier.heightIn(min = 40.dp).mugiPick(on, RoundedCornerShape(20.dp), accent, chip)
                                .clickable {
                                    if (g == null) MugiCollections.genreChip.remove(category.id) else MugiCollections.genreChip[category.id] = g
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (g == null) "All genres" else "$g $n", color = if (on) eu.kanade.presentation.components.mugiPickText(accent, Color(0xFF2A1C02)) else text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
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
                    colors = SwitchDefaults.colors(checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(accent), checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(Color(0xFF2A1C02))),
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
                    colors = SwitchDefaults.colors(checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(accent), checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(Color(0xFF2A1C02))),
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
    MugiNovelChips(category, books)
    if (counts.size < 2 && picked == null) return
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val chip = if (modern) Color(0xFF2A2A2C) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF5D99A)
    val accent = if (eu.kanade.tachiyomi.vault.Vault.currentView().secret) MugiLibraryAccent.Secret else eu.kanade.presentation.components.MugiAccent.now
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
                Modifier.heightIn(min = 36.dp).mugiPick(on, RoundedCornerShape(18.dp), accent, chip)
                    .clickable(onClickLabel = "Show ${c ?: "all"}") {
                        if (c == null) MugiCollections.countryChip.remove(category.id) else MugiCollections.countryChip[category.id] = c
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text("${c ?: "All"} $n", color = if (on) eu.kanade.presentation.components.mugiPickText(accent, Color(0xFF2A1C02)) else text, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
        }
    }
}

/** Inside a folder with novels: Light novel / Web novel / Traditional chips (only when there's more than one kind). */
@Composable
private fun MugiNovelChips(category: Category, books: List<eu.kanade.tachiyomi.ui.library.LibraryItem>) {
    val version by eu.kanade.tachiyomi.data.library.MugiMetadata.version.collectAsState()
    val kinds = listOf(
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.LIGHT_NOVEL,
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEB_NOVEL,
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.TRADITIONAL,
    )
    val counts = remember(books, version) {
        books.mapNotNull { MugiCollections.kindOf(it.libraryManga.manga)?.takeIf { k -> k in kinds }?.label }.groupingBy { it }.eachCount()
    }
    val picked = MugiCollections.novelChip[category.id]
    if (counts.size < 2 && picked == null) return
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val chip = if (modern) Color(0xFF2A2A2C) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF5D99A)
    val accent = eu.kanade.presentation.components.MugiAccent.now
    val words = mapOf("Light Novels" to "Light novel", "Web Novels" to "Web novel", "Traditional Novels" to "Traditional")
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
    ) {
        val all = listOf(null to books.size) + kinds.map { it.label }.mapNotNull { k -> counts[k]?.let { k to it } }
        items(all.size) { i ->
            val (k, n) = all[i]
            val on = picked == k
            Box(
                Modifier.heightIn(min = 36.dp).mugiPick(on, RoundedCornerShape(18.dp), accent, chip)
                    .clickable(onClickLabel = "Show ${k?.let { words[it] } ?: "all"}") {
                        if (k == null) MugiCollections.novelChip.remove(category.id) else MugiCollections.novelChip[category.id] = k
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text("${k?.let { words[it] } ?: "All"} $n", color = if (on) eu.kanade.presentation.components.mugiPickText(accent, Color(0xFF2A1C02)) else text, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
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

/**
 * MugiVerse "Is this right?" dot: a small amber dot on covers the sorter isn't sure about.
 * Tapping it asks one question (what kind of book this is). Your answer is kept and the book
 * moves to the folder for that type. Nothing shows once you've answered or the sorter is sure.
 */
@Composable
internal fun MugiUnsureDot(manga: tachiyomi.domain.manga.model.Manga, modifier: Modifier = Modifier) {
    val M = eu.kanade.tachiyomi.data.library.MugiMetadata
    val v by M.version.collectAsState()
    val info = androidx.compose.runtime.remember(manga.id, v) { M.cached(manga.id) } ?: return
    if (info.manual || info.checkedAt == 0L) return
    if (info.kind != null && info.confidence >= 0.7) return
    var asking by androidx.compose.runtime.remember { mutableStateOf(false) }
    Box(
        modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = "Is this right?") { asking = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(11.dp).clip(CircleShape).background(eu.kanade.presentation.components.MugiAccent.now).border(1.5.dp, Color(0xE6151517), CircleShape))
    }
    if (asking) {
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val guess = info.kind
        val options = if (manga.isNovel) {
            listOf(eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.LIGHT_NOVEL, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEB_NOVEL, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.TRADITIONAL)
        } else {
            listOf(eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANGA, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANHWA, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANHUA, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEBTOON, eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.COMICS)
        }.sortedByDescending { it == guess }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { asking = false },
            title = {
                Text(
                    if (guess != null) "Is this ${guess.label.lowercase().let { if (it.first() in "aeiou") "an $it" else "a $it" }}?" else "What kind of book is this?",
                )
            },
            text = {
                Column {
                    Text(manga.title, fontSize = 13.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 8.dp))
                    options.forEach { k ->
                        Text(
                            if (k == guess) "Yes, ${k.label.lowercase()}" else k.label,
                            fontSize = 16.sp,
                            fontWeight = if (k == guess) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                asking = false
                                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    M.setManual(manga, k)
                                    runCatching { M.sortIntoFolders() }
                                }
                            }.padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { asking = false }) { Text("Not sure") } },
        )
    }
}

/**
 * Modern Glass (approved Option D): the compact Library header shown once the expanded header has
 * scrolled away. Left: "Category · N books" (tap → the smoked-glass category popover right beneath
 * it); a thin divider; right: the sort icon and the current sort (tap → the existing Sort sheet).
 * Everything is read live from the same category, item lists and sort the expanded header uses, so
 * the two never disagree. Same height as Cinema's compact bar (44 dp in a 56 dp band).
 */
@Composable
internal fun MugiCompactLibraryBar(
    categories: List<Category>,
    current: Int,
    countFor: (Category) -> Int,
    secret: Boolean,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (categories.isEmpty()) return
    val category = categories[current.coerceIn(0, categories.lastIndex)]
    val secretSorts by eu.kanade.tachiyomi.vault.MugiSecretSort.sorts.collectAsState()
    val sort = if (secret) {
        secretSorts.size // read so a Secret sort change recomposes this bar
        eu.kanade.tachiyomi.vault.MugiSecretSort.get(category.id, category.sort)
    } else category.sort
    val accent = if (secret) MugiLibraryAccent.Secret else eu.kanade.presentation.components.MugiAccent.now
    val text = if (secret) Color(0xFFF5F6F8) else eu.kanade.presentation.components.MugiGlass.ink
    val muted = if (secret) Color(0xFFB4B5BA) else eu.kanade.presentation.components.MugiGlass.soft
    val glassEdge = eu.kanade.presentation.components.MugiReadGlass.Edge
    var menu by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(if (secret) 12.dp else 22.dp)
    val books = countFor(category)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .height(44.dp)
                .clip(shape)
                .then(if (secret) Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, glassEdge, shape) else Modifier.mugiGlassSolid(shape)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Choose category") { menu = true }
                        .padding(start = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        category.visualName, color = text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "  ·  $books", // design handoff p.12: "Webtoon · 37"
                        color = muted, fontSize = 14.sp, maxLines = 1, softWrap = false,
                    )
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = menu,
                    onDismissRequest = { menu = false },
                    modifier = Modifier.widthIn(min = 240.dp, max = 320.dp).heightIn(max = 440.dp),
                    offset = androidx.compose.ui.unit.DpOffset(4.dp, 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = eu.kanade.presentation.components.MugiIslandLook.Sheet,
                    border = androidx.compose.foundation.BorderStroke(1.dp, glassEdge),
                ) {
                    categories.forEachIndexed { i, c ->
                        val on = i == current
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) Color(0x17FFFFFF) else Color.Transparent)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { menu = false; if (!on) onPick(i) }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                mugiCategoryIcon(c),
                                contentDescription = null, tint = if (on) accent else Color(0xFFB4B5BA), modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(c.visualName, color = Color(0xFFF5F6F8), fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${countFor(c)}", color = Color(0xFFB4B5BA), fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
                            Box(Modifier.width(26.dp), contentAlignment = Alignment.CenterEnd) {
                                if (on) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Box(Modifier.width(1.dp).height(22.dp).background(Color(0x33FFFFFF)))
            Row(
                Modifier
                    .fillMaxHeight()
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Sort books") { sorting = true }
                    .padding(start = 12.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(label(sort.type), color = text, fontSize = 14.sp, maxLines = 1, softWrap = false)
            }
        }
    }
    if (sorting) MugiSortSheet(category, modern = true) { sorting = false }
}


/** The sort a folder shows right now (Secret Library keeps its own, never the regular one's). */
@Composable
internal fun mugiCurrentSort(category: Category, secret: Boolean): LibrarySort {
    val secretSorts by eu.kanade.tachiyomi.vault.MugiSecretSort.sorts.collectAsState()
    return if (secret) {
        secretSorts.size // read so a Secret sort change recomposes
        eu.kanade.tachiyomi.vault.MugiSecretSort.get(category.id, category.sort)
    } else category.sort
}

internal fun mugiSortLabel(t: LibrarySort.Type): String = label(t)

/**
 * Modern Library filter row (approved refs 01 / 09): compact glass capsules for the folder's
 * kinds (Light novel / Web novel…) and origins (All · Korean · Japanese…), a thin divider, and the
 * current sort ("⚙ Date added ▾", opens the existing Sort sheet); "36 books · 32 unread" under it.
 * Same filters, counts and sort as before — only the layout and material changed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MugiModernFilterRow(
    category: Category,
    chipItems: List<eu.kanade.tachiyomi.ui.library.LibraryItem>,
    books: Int,
    unread: Int,
    secret: Boolean,
    /** Modern Fold tabs (handoff p.2/p.12): only the origin / novel chips (count and sort are on the tabs). */
    chipsOnly: Boolean = false,
) {
    val version by eu.kanade.tachiyomi.data.library.MugiMetadata.version.collectAsState()
    val accent = if (secret) MugiLibraryAccent.Secret else eu.kanade.presentation.components.MugiAccent.now
    val novelKinds = listOf(
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.LIGHT_NOVEL,
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEB_NOVEL,
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.TRADITIONAL,
    )
    val novelCounts = remember(chipItems, version) {
        chipItems.mapNotNull { MugiCollections.kindOf(it.libraryManga.manga)?.takeIf { k -> k in novelKinds }?.label }.groupingBy { it }.eachCount()
    }
    val countryCounts = remember(chipItems, version) {
        chipItems.mapNotNull { MugiCollections.kindOf(it.libraryManga.manga)?.country }.groupingBy { it }.eachCount()
    }
    val novelPicked = MugiCollections.novelChip[category.id]
    val countryPicked = MugiCollections.countryChip[category.id]
    val words = mapOf("Light Novels" to "Light novel", "Web Novels" to "Web novel", "Traditional Novels" to "Traditional")
    // (label, count, selected, onClick)
    data class Chip(val label: String, val n: Int, val on: Boolean, val click: () -> Unit)
    val chips = buildList {
        if (novelCounts.size >= 2 || novelPicked != null) {
            add(Chip("All", chipItems.size, novelPicked == null) { MugiCollections.novelChip.remove(category.id) })
            novelKinds.map { it.label }.forEach { k -> novelCounts[k]?.let { n -> add(Chip(words[k] ?: k, n, novelPicked == k) { MugiCollections.novelChip[category.id] = k }) } }
        }
        if (countryCounts.size >= 2 || countryPicked != null) {
            add(Chip("All", chipItems.size, countryPicked == null) { MugiCollections.countryChip.remove(category.id) })
            listOf("Korean", "Chinese", "Japanese").forEach { c -> countryCounts[c]?.let { n -> add(Chip(c, n, countryPicked == c) { MugiCollections.countryChip[category.id] = c }) } }
        }
    }
    var sorting by remember { mutableStateOf(false) }
    val sort = mugiCurrentSort(category, secret)
    val text = Color(0xFFF5F6F8)
    val pill = RoundedCornerShape(50)
    val countLine = (if (books == 1) "1 book" else "$books books") + (if (unread > 0) " · $unread unread" else "")
    // Chips are never clipped: they sit on one row with the sort when everything fits (measured from
    // the real text at the current font size), otherwise they wrap onto as many rows as needed and
    // the sort moves to the counts line. Nothing scrolls sideways, so a category turn can't leave a
    // chip half off screen.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val chipStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val sortLabel = label(sort.type)
    val oneRow = remember(chips.map { "${it.label} ${it.n}" }, sortLabel, screenW, density.fontScale) {
        with(density) {
            val chipsW = chips.sumOf { measurer.measure("${it.label} ${it.n}", chipStyle).size.width.toDp().value.toDouble() + 24.0 + 6.0 }
            val sortW = measurer.measure(sortLabel, chipStyle).size.width.toDp().value + 16 + 6 + 18 + 16 + 17
            chipsW + sortW + 16 + 12 + 6 + 2 <= screenW.value
        }
    }
    val chipView: @Composable (Chip) -> Unit = { c ->
        // 40 dp to tap, a 30 dp capsule to see; the capsule grows with its text (never truncated)
        Box(
            Modifier.heightIn(min = 40.dp).clip(pill)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Show ${c.label}", onClick = c.click),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.heightIn(min = 30.dp).clip(pill)
                    .then(if (c.on) Modifier.background(accent) else Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, pill))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${c.label} ${c.n}",
                    color = if (c.on) Color(0xFF2A0508) else text,
                    fontSize = 13.sp, fontWeight = if (c.on) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, softWrap = false,
                )
            }
        }
    }
    val sortPill: @Composable () -> Unit = {
        Box(
            Modifier.heightIn(min = 40.dp).clip(pill)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Sort books") { sorting = true },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.heightIn(min = 30.dp).clip(pill)
                    .background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                    .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, pill)
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = text, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(sortLabel, color = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = text, modifier = Modifier.size(18.dp))
            }
        }
    }
    val countText: @Composable (Modifier) -> Unit = { m ->
        Text(countLine, color = Color(0xFFD5D9E0), fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = m)
    }
    if (chipsOnly) {
        if (chips.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) { chips.forEach { chipView(it) } }
        return
    }
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        when {
            chips.isEmpty() -> Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                // no filters in this folder: counts left, sort right
                countText(Modifier.weight(1f))
                sortPill()
            }
            oneRow -> {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        chips.forEach { chipView(it) }
                    }
                    Box(Modifier.width(1.dp).height(20.dp).background(Color(0x33FFFFFF)))
                    Spacer(Modifier.width(6.dp))
                    sortPill()
                }
                countText(Modifier.padding(start = 16.dp, bottom = 2.dp))
            }
            else -> {
                // narrow screens / long names / large text: chips wrap, sort joins the counts line
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) { chips.forEach { chipView(it) } }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    countText(Modifier.weight(1f))
                    sortPill()
                }
            }
        }
    }
    if (sorting) MugiSortSheet(category, modern = true) { sorting = false }
}


/** An icon per kind of category (approved Option D popover); custom names get a plain shelf. */
internal fun mugiCategoryIcon(c: Category): androidx.compose.ui.graphics.vector.ImageVector {
    if (c.isSystemCategory) return Icons.Outlined.GridView
    val n = c.name.lowercase()
    return when {
        "web novel" in n || "webnovel" in n -> Icons.Outlined.Description
        "novel" in n -> Icons.AutoMirrored.Outlined.Article
        "webtoon" in n -> Icons.Outlined.ViewAgenda
        "manga" in n || "manhwa" in n || "manhua" in n || "comic" in n -> Icons.AutoMirrored.Outlined.MenuBook
        else -> Icons.Outlined.CollectionsBookmark
    }
}

/** Every way to sort as a tile, two in a row; the picked one outlined, with its two directions under them. */
@Composable
internal fun MugiSortTiles(
    types: List<LibrarySort.Type>,
    picked: LibrarySort.Type,
    ascending: Boolean,
    modifier: Modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    onPick: (LibrarySort.Type, Boolean) -> Unit,
) {
    val accent = eu.kanade.presentation.components.MugiScreenColors.Accent
    val white = Color(0xFFF5F6F8)
    @Composable
    fun tile(word: String, on: Boolean, shape: androidx.compose.ui.graphics.Shape, m: Modifier, centered: Boolean, onClick: () -> Unit) = Box(
        m.heightIn(min = 46.dp).mugiPick(on, shape, accent).then(if (on) Modifier else Modifier.border(1.dp, Color(0x24FFFFFF), shape))
            .clickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) { Text(word, color = if (on) accent else white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        types.sortedBy { t -> SORT_ORDER.indexOf(t).let { if (it < 0) 99 else it } }.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    tile(label(t), t == picked, RoundedCornerShape(14.dp), Modifier.weight(1f), false) {
                        // a fresh pick starts with its natural order; Random again deals again
                        if (t != picked || t == LibrarySort.Type.Random) onPick(t, if (t == LibrarySort.Type.Random) true else firstIsAscending(t))
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (picked != LibrarySort.Type.Random) {
            val (first, second) = orderWords(picked)
            val firstOn = ascending == firstIsAscending(picked)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tile(first, firstOn, RoundedCornerShape(50), Modifier.weight(1f), true) { if (!firstOn) onPick(picked, firstIsAscending(picked)) }
                tile(second, !firstOn, RoundedCornerShape(50), Modifier.weight(1f), true) { if (firstOn) onPick(picked, !firstIsAscending(picked)) }
            }
        }
    }
}

private val SORT_ORDER = listOf(
    LibrarySort.Type.LastRead, LibrarySort.Type.LatestChapter, LibrarySort.Type.DateAdded, LibrarySort.Type.Alphabetical,
    LibrarySort.Type.UnreadCount, LibrarySort.Type.TotalChapters, LibrarySort.Type.TrackerMean, LibrarySort.Type.LastUpdate,
    LibrarySort.Type.SourceName, LibrarySort.Type.DownloadedChapters, LibrarySort.Type.ChapterFetchDate, LibrarySort.Type.Random,
)

/** The four sorts of the first page, in the owner's order, and all twelve. */
private val firstSorts = listOf(LibrarySort.Type.LastRead, LibrarySort.Type.LatestChapter, LibrarySort.Type.DateAdded, LibrarySort.Type.Alphabetical)
private val allSorts = firstSorts + listOf(
    LibrarySort.Type.UnreadCount, LibrarySort.Type.TotalChapters, LibrarySort.Type.TrackerMean, LibrarySort.Type.LastUpdate,
    LibrarySort.Type.SourceName, LibrarySort.Type.DownloadedChapters, LibrarySort.Type.ChapterFetchDate, LibrarySort.Type.Random,
)

/** Pure (tested): what the first page shows; a sort from "More" takes the last place, so you always see what is on. */
internal fun mugiFirstSorts(on: LibrarySort.Type): List<LibrarySort.Type> = if (on in firstSorts) firstSorts else firstSorts.take(3) + on

/** Pure (tested): genres that match what you type; words that start with it come first. */
internal fun mugiFindGenres(all: List<Pair<String, Int>>, typed: String): List<Pair<String, Int>> {
    val q = typed.trim()
    if (q.isEmpty()) return all
    return all.filter { it.first.contains(q, true) }.sortedBy { (g, _) -> if (g.split(' ', '-').any { it.startsWith(q, true) }) 0 else 1 }
}

private enum class SortPage { MAIN, GENRE, MORE }

/** Sort books in the glass look (owner-approved Dec 30): four sorts and the order, then Genre and More on their own pages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MugiGlassSortSheet(category: Category, onDismiss: () -> Unit) {
    val glass = eu.kanade.presentation.components.MugiGlass
    val scope = rememberCoroutineScope()
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val setSort = remember { Injekt.get<SetSortModeForCategory>() }
    var type by remember { mutableStateOf(category.sort.type) }
    var ascending by remember { mutableStateOf(category.sort.isAscending) }
    var perFolder by remember { mutableStateOf(prefs.categorizedDisplaySettings.get()) }
    var page by remember { mutableStateOf(SortPage.MAIN) }
    var typed by remember { mutableStateOf("") }
    fun apply() {
        val dir = if (ascending) LibrarySort.Direction.Ascending else LibrarySort.Direction.Descending
        scope.launch { withContext(Dispatchers.IO) { runCatching { setSort.await(category, type, dir) } } }
    }
    var genres by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(category.id) {
        genres = withContext(Dispatchers.IO) {
            runCatching {
                eu.kanade.tachiyomi.vault.Vault.ensureLoaded()
                Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await()
                    .filter { category.id in it.categories || (category.id == 0L && it.categories.isEmpty()) }
                    // a private book's genres are never counted here
                    .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
                    .distinctBy { it.manga.id }.flatMap { MugiCollections.genresOf(it.manga) }
                    .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
            }.getOrDefault(emptyList())
        }
    }
    val pickedGenre = MugiCollections.genreChip[category.id]
    val sorts: @Composable (List<LibrarySort.Type>) -> Unit = { list ->
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            list.chunked(2).forEach { two ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    two.forEach { t ->
                        val on = t == type
                        Box(
                            Modifier.weight(1f).height(50.dp).mugiGlassKey(RoundedCornerShape(15.dp), on)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                    if (t != type) { type = t; ascending = firstIsAscending(t); apply() }
                                }.semantics { selected = on }.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text(label(t), color = glass.ink, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                    }
                    if (two.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    MugiGlassSheet(onDismiss) {
        when (page) {
            SortPage.MAIN -> {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    MugiSheetTitle("Sort books", Modifier.weight(1f))
                    if (type != LibrarySort.Type.Random) {
                        val (first, second) = orderWords(type)
                        val now = if (ascending == firstIsAscending(type)) first else second
                        Row(
                            Modifier.height(40.dp).mugiGlassKey(RoundedCornerShape(50))
                                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Flip the order") { ascending = !ascending; apply() }.padding(start = 11.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(androidx.compose.material.icons.Icons.Rounded.SwapVert, contentDescription = null, tint = glass.ink, modifier = Modifier.size(19.dp))
                            Text(now, color = glass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
                sorts(mugiFirstSorts(type))
                Spacer(Modifier.height(16.dp))
                SortLink("Genre", pickedGenre ?: "All genres") { typed = ""; page = SortPage.GENRE }
                SortLink("More", "") { page = SortPage.MORE }
            }
            SortPage.GENRE -> {
                MugiSheetBack("Genre") { page = SortPage.MAIN }
                androidx.compose.foundation.text.BasicTextField(
                    value = typed, onValueChange = { typed = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = glass.ink, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(glass.ink),
                    modifier = Modifier.padding(top = 12.dp, bottom = 14.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50)).background(if (glass.light) Color(0x80FFFFFF) else Color(0x4D000000))
                        .border(1.dp, glass.line, RoundedCornerShape(50)).padding(horizontal = 14.dp),
                    decorationBox = { inner ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(androidx.compose.material.icons.Icons.Rounded.Search, contentDescription = null, tint = glass.soft, modifier = Modifier.size(20.dp))
                            Box(Modifier.padding(start = 9.dp).weight(1f)) {
                                if (typed.isEmpty()) Text("Search genres", color = glass.soft, fontSize = 16.sp)
                                inner()
                            }
                        }
                    },
                )
                val found = mugiFindGenres(genres, typed)
                // the same height while you type, so the sheet doesn't jump under your finger
                Column(Modifier.fillMaxWidth().height(400.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ((if (typed.isBlank()) listOf<Pair<String?, Int>>(null to 0) else emptyList()) + found).forEach { (g, n) ->
                            val on = pickedGenre == g
                            Row(
                                Modifier.height(40.dp).mugiGlassKey(RoundedCornerShape(50), on)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                        if (g == null) MugiCollections.genreChip.remove(category.id) else MugiCollections.genreChip[category.id] = g
                                        page = SortPage.MAIN
                                    }.semantics { selected = on }.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(g ?: "All genres", color = glass.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                if (g != null) Text("$n", color = glass.soft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                    if (found.isEmpty()) Text(if (typed.isBlank()) "Genres show up here once your books have them." else "No genre called \"${typed.trim()}\"", color = glass.soft, fontSize = 15.sp, modifier = Modifier.padding(vertical = 14.dp))
                }
            }
            SortPage.MORE -> {
                MugiSheetBack("More ways to sort") { page = SortPage.MAIN }
                Column(Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    Spacer(Modifier.height(12.dp))
                    sorts(allSorts)
                    Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(1.dp).background(glass.line))
                    SortSwitch("Group by type", "Manhwa together, then manhua, then Japanese webtoons", MugiCollections.groupByType.value) { MugiCollections.setGroupByType(it) }
                    SortSwitch("Only this folder", if (perFolder) "Each folder keeps its own sort." else "One sort for every folder.", perFolder) {
                        perFolder = it
                        prefs.categorizedDisplaySettings.set(it)
                        // turning it off: this folder's sort becomes the sort for every folder
                        if (!it) apply()
                    }
                }
            }
        }
    }
}

@Composable
private fun SortLink(name: String, now: String, onClick: () -> Unit) {
    val glass = eu.kanade.presentation.components.MugiGlass
    Box(Modifier.fillMaxWidth().height(1.dp).background(glass.line))
    Row(Modifier.fillMaxWidth().height(54.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = glass.ink, fontSize = 16.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(now, color = glass.soft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = glass.ink, modifier = Modifier.padding(start = 6.dp).size(23.dp))
    }
}

@Composable
private fun SortSwitch(name: String, line: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val glass = eu.kanade.presentation.components.MugiGlass
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(name, color = glass.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(line, color = glass.soft, fontSize = 14.sp, lineHeight = 19.sp)
        }
        Switch(checked = on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = glass.main, checkedThumbColor = glass.onMain, uncheckedTrackColor = glass.track, uncheckedThumbColor = glass.soft, uncheckedBorderColor = Color.Transparent))
    }
}
