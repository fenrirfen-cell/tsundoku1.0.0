package eu.kanade.presentation.more

import eu.kanade.presentation.more.settings.mugiPlainCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.library.SmartCategories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Organize My Library: a preview of suggested collections for books already in your library. You
 * pick which to apply; nothing moves on its own. Applying adds the book to the suggested category
 * (made if it doesn't exist) and keeps every category it's already in; Undo puts the old ones
 * back. Private Library books are never listed here. No downloads, progress or privacy change.
 */
class MugiOrganizeLibraryScreen : Screen() {
    private data class Row(val id: Long, val title: String, val current: List<Long>, val suggestion: SmartCategories.Suggestion)

    @Composable
    override fun Content() = eu.kanade.presentation.more.settings.MugiGlassPage { Page() }

    @Composable
    private fun Page() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        val bg = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
        val card = if (modern) eu.kanade.presentation.components.MugiIslandLook.Plain else Color(0xFF302116)
        val text = if (modern) eu.kanade.presentation.components.MugiScreenColors.Ivory else Color(0xFFF5D99A)
        val muted = if (modern) eu.kanade.presentation.components.MugiScreenColors.Secondary else Color(0xFFC8BAA5)
        val accent = eu.kanade.presentation.components.MugiScreenColors.Mark
        var rows by remember { mutableStateOf<List<Row>?>(null) }
        var unclear by remember { mutableStateOf(0) }
        val picked = remember { mutableStateMapOf<Long, Boolean>() }
        var busy by remember { mutableStateOf(false) }
        var undo by remember { mutableStateOf<Map<Long, List<Long>>?>(null) }
        var message by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            val list = withContext(Dispatchers.IO) {
                runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList())
                    .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
                    .distinctBy { it.manga.id }
            }
            val cats = withContext(Dispatchers.IO) { runCatching { Injekt.get<GetCategories>().await() }.getOrDefault(emptyList()) }
            val byId = cats.associateBy { it.id }
            // load the Smart sorter's cache off the main thread before reading it below
            withContext(Dispatchers.IO) { eu.kanade.tachiyomi.data.library.MugiMetadata.cached(-1L) }
            val out = ArrayList<Row>()
            var none = 0
            list.forEach { lm ->
                // suggestions ignore the on/off switch here: this is something you asked to see
                val s = SmartCategories.suggestAlways(lm.manga)
                if (s == null) { none++; return@forEach }
                val mine = SmartCategories.findCategory(cats, s)
                val already = mine != null && mine.id in lm.categories
                if (!already) out += Row(lm.manga.id, lm.manga.title, lm.categories.filter { it != 0L }, s)
            }
            unclear = none
            rows = out.sortedBy { it.title.lowercase() }
            // everything is ticked to start with: one tap on Apply sorts the whole library (Undo is there)
            out.forEach { picked[it.id] = true }
        }

        Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) { Text("←", color = text, fontSize = 24.sp) }
                Text("Organize My Library", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
            Text(
                "Suggestions come from the Smart sorter (your picks, trackers and public lists) and clear format tags. Pick the ones you want; books keep their other categories, progress and downloads.",
                color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val list = rows
            when {
                list == null -> Text("Looking at your library…", color = muted, modifier = Modifier.padding(16.dp))
                list.isEmpty() -> Text(
                    "Nothing to suggest." + if (unclear > 0) " $unclear books have no clear format and stay where they are." else "",
                    color = muted, modifier = Modifier.padding(16.dp),
                )
                else -> {
                    if (unclear > 0) Text("$unclear books have no clear format and are left as they are.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
                    LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp), state = tachiyomi.presentation.core.components.rememberToTopList(careful = true), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list, key = { it.id }) { r ->
                            val on = picked[r.id] == true
                            Row(
                                Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(12.dp), card).clickable { picked[r.id] = !on }.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = on, onCheckedChange = { picked[r.id] = it })
                                Column(Modifier.weight(1f)) {
                                    Text(r.title, color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                                    Text("Suggested: ${r.suggestion.label}", color = muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            message?.let { Text(it, color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val list2 = rows.orEmpty()
                Pill(if (list2.isNotEmpty() && list2.all { picked[it.id] == true }) "Select none" else "Select all", muted, Modifier.weight(1f)) {
                    val all = list2.isNotEmpty() && list2.all { picked[it.id] == true }
                    list2.forEach { picked[it.id] = !all }
                }
                if (undo != null) {
                    Pill("Undo", muted, Modifier.weight(1f)) {
                        val back = undo ?: return@Pill
                        scope.launch {
                            busy = true
                            withContext(Dispatchers.IO) { back.forEach { (id, cats) -> Injekt.get<SetMangaCategories>().await(id, cats) } }
                            undo = null; busy = false; message = "Changes undone."
                        }
                    }
                }
                Pill(if (busy) "Applying…" else "Apply (${picked.count { it.value }})", accent, Modifier.weight(1f)) {
                    val chosen = list2.filter { picked[it.id] == true }
                    if (busy || chosen.isEmpty()) return@Pill
                    scope.launch {
                        busy = true
                        val before = HashMap<Long, List<Long>>()
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val create = Injekt.get<CreateCategoryWithName>()
                                val getCats = Injekt.get<GetCategories>()
                                val set = Injekt.get<SetMangaCategories>()
                                // make each needed category once (an existing one of that name is reused)
                                // your own category is used when one matches (Webtoon for Manhwa…); otherwise one is made
                                chosen.map { it.suggestion }.distinct().forEach { sg ->
                                    if (SmartCategories.findCategory(getCats.await(), sg) == null) create.await(SmartCategories.categoryName(sg))
                                }
                                val cats = getCats.await()
                                chosen.forEach { r ->
                                    val target = SmartCategories.findCategory(cats, r.suggestion) ?: return@forEach
                                    before[r.id] = r.current
                                    // out of the old type folder (MANGA, WEBTOON…), into the new one; your own categories stay
                                    val keep = r.current.filterNot { id -> cats.firstOrNull { it.id == id }?.let { SmartCategories.isTypeCategory(it) } == true }
                                    set.await(r.id, (keep + target.id).distinct())
                                }
                            }.isSuccess
                        }
                        busy = false
                        if (ok) {
                            undo = before
                            rows = list2.filterNot { it.id in before.keys }
                            message = "Added ${before.size} books to their suggested categories."
                        } else {
                            message = "Something went wrong; nothing else was changed."
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Pill(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
        Box(
            modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(color.copy(alpha = 0.18f)).clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = if (color == eu.kanade.presentation.components.MugiAccent.now) color else color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1) }
    }
}
