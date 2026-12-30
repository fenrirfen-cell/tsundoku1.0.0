package eu.kanade.presentation.library.components

import eu.kanade.presentation.components.mugiPick
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import sh.calvin.reorderable.ReorderableItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import eu.kanade.presentation.category.visualName
import eu.kanade.tachiyomi.data.library.SmartCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items

/**
 * Smart Categories in the library (Final Patch pictures 01–03): main collections (All, Manga,
 * Manhwa, Manhua, Comics, Novels › Light / Web / Traditional, Uncategorized) narrow the books on
 * the current category page; your own categories stay the pages. A book's collection comes only
 * from clear format tags (SmartCategories); with no clear tag it's Uncategorized, never guessed.
 * The choice is remembered (normal library only; the Private Library has its own screen).
 */
object MugiCollections {
    const val ALL = "All"
    private val defaultMain = listOf("All", "Manga", "Webtoon", "Comics", "Novels", "Uncategorized")

    // ---- inside a folder: country chips and "Group by type" ---------------------------------

    /** The country chip picked in each folder ("Korean"…), by category id; none = All. */
    val countryChip = androidx.compose.runtime.mutableStateMapOf<Long, String>()

    /** "Group by type": manhwa together, then manhua, then Japanese webtoons… inside every folder. */
    val groupByType = mutableStateOf(prefs()?.getBoolean("group_by_type", false) == true)
    fun setGroupByType(on: Boolean) {
        groupByType.value = on
        prefs()?.edit()?.putBoolean("group_by_type", on)?.apply()
    }

    /** The sorter's answer for a book, when it's sure enough to show. */
    fun kindOf(manga: Manga): eu.kanade.tachiyomi.data.library.MugiMetadata.Kind? =
        eu.kanade.tachiyomi.data.library.MugiMetadata.cached(manga.id)
            ?.takeIf { it.manual || it.confidence >= 0.5 || it.kind == eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.NOVEL }?.kind

    /** Main collections in your own order (All always first; Edit order in the panel). */
    val mainOrder = mutableStateOf(
        (prefs()?.getString("main_order", null)?.split('|')?.filter { it in defaultMain && it != "All" } ?: emptyList())
            .let { saved -> listOf("All") + saved + defaultMain.filter { it != "All" && it !in saved } },
    )
    val main: List<String> get() = mainOrder.value

    fun moveMain(from: String, to: String) {
        val list = mainOrder.value.toMutableList()
        val i = list.indexOf(from); val j = list.indexOf(to)
        if (i <= 0 || j <= 0 || i == j) return // All stays first
        list.add(j, list.removeAt(i))
        mainOrder.value = list
        prefs()?.edit()?.putString("main_order", list.drop(1).joinToString("|"))?.apply()
    }
    val novelTypes = listOf("Light Novels", "Web Novels", "Traditional Novels")

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_collections"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val primary = mutableStateOf(prefs()?.getString("primary", ALL) ?: ALL)
    val subtype = mutableStateOf(prefs()?.getString("subtype", null))

    /**
     * Smart collections from how you're reading each book: reading now, caught up and waiting for
     * new chapters, on pause (not opened for a while), not started, finished (the series ended).
     */
    val statuses = listOf("Reading now", "Caught up, waiting", "On pause", "Not started", "Finished")
    val status = mutableStateOf(prefs()?.getString("status", null)?.takeIf { it in statuses })

    /** After how many days without reading a book counts as "On pause" (14, 30 or 60). */
    val pauseDays = mutableStateOf(prefs()?.getInt("pause_days", 30) ?: 30)
    fun nextPauseDays() {
        val next = when (pauseDays.value) { 14 -> 30; 30 -> 60; else -> 14 }
        pauseDays.value = next
        prefs()?.edit()?.putInt("pause_days", next)?.apply()
    }

    /** Inside a novels folder: Light novel / Web novel chip, by category id; none = All. */
    val novelChip = androidx.compose.runtime.mutableStateMapOf<Long, String>()

    /** Genre picked in the sort sheet, by category id; none = all genres. */
    val genreChip = androidx.compose.runtime.mutableStateMapOf<Long, String>()

    fun genresOf(manga: Manga): List<String> =
        (manga.genre.orEmpty() + (eu.kanade.tachiyomi.data.library.MugiMetadata.cached(manga.id)?.genres?.split(',').orEmpty()))
            .map { it.trim() }.filter { it.isNotEmpty() && it.length <= 24 }
            .map { g -> g.lowercase().split(' ', '-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } } }
            .distinct()
    val showSmart = mutableStateOf(prefs()?.getBoolean("show_smart", true) ?: true)
    val hideEmpty = mutableStateOf(prefs()?.getBoolean("hide_empty", false) ?: false)

    fun pickStatus(s: String?) { status.value = s; prefs()?.edit()?.putString("status", s)?.apply() }
    fun setShowSmart(on: Boolean) {
        showSmart.value = on
        if (!on) pickStatus(null)
        prefs()?.edit()?.putBoolean("show_smart", on)?.apply()
    }
    fun setHideEmpty(on: Boolean) { hideEmpty.value = on; prefs()?.edit()?.putBoolean("hide_empty", on)?.apply() }

    fun statusMatches(lm: tachiyomi.domain.library.model.LibraryManga): Boolean {
        val st = status.value ?: return true
        return statusOf(lm) == st
    }

    /** Which smart collection a book is in right now. */
    fun statusOf(lm: tachiyomi.domain.library.model.LibraryManga): String {
        val total = lm.totalChapters
        val read = lm.readCount
        val caughtUp = total > 0 && read >= total
        val ended = lm.manga.status == eu.kanade.tachiyomi.source.model.SManga.COMPLETED.toLong() ||
            lm.manga.status == eu.kanade.tachiyomi.source.model.SManga.PUBLISHING_FINISHED.toLong() ||
            lm.manga.status == eu.kanade.tachiyomi.source.model.SManga.CANCELLED.toLong()
        val idle = lm.lastRead > 0 && System.currentTimeMillis() - lm.lastRead > pauseDays.value * 86_400_000L
        // on a break is what you said yourself
        if (eu.kanade.tachiyomi.data.library.MugiDropped.onBreak(lm.manga) && !(caughtUp && ended)) return "On pause"
        return when {
            read == 0L -> "Not started"
            caughtUp && ended -> "Finished"
            caughtUp -> "Caught up, waiting"
            idle -> "On pause"
            else -> "Reading now"
        }
    }

    /** The page of your own folder for a collection (Manhwa → your Manhwa/Webtoon folder…), or null. */
    fun folderFor(name: String, categories: List<Category>): Int? {
        if (name == ALL || name == "Uncategorized") return null
        // (a Light/Web/Traditional type only counts when you have that exact folder, not just Novels)
        val c = SmartCategories.findCategory(categories, SmartCategories.Suggestion(name)) ?: return null
        return categories.indexOfFirst { it.id == c.id }.takeIf { it >= 0 }
    }

    fun pick(p: String, s: String? = null) {
        primary.value = p
        subtype.value = s
        prefs()?.edit()?.putString("primary", p)?.putString("subtype", s)?.apply()
    }

    private val cache = HashMap<Pair<Long, Int>, SmartCategories.Suggestion?>()
    private var cacheVersion = -1

    val active: Boolean get() = primary.value != ALL || status.value != null

    /** The label under the category bar ("Light Novels", "Manhwa · Reading"…); null for All. */
    val label: String? get() = listOfNotNull(subtype.value ?: primary.value.takeIf { it != ALL }, status.value).joinToString(" · ").ifEmpty { null }

    fun matches(manga: Manga): Boolean {
        val p = primary.value
        if (p == ALL) return true
        // one classification per book, cached (sorting runs on every scroll otherwise)
        val key = manga.id to (manga.genre?.hashCode() ?: 0)
        val s = synchronized(cache) {
            // new answers from the Smart sorter: forget the old ones
            val v = eu.kanade.tachiyomi.data.library.MugiMetadata.version.value
            if (v != cacheVersion) { cache.clear(); cacheVersion = v }
            if (cache.containsKey(key)) cache[key] else SmartCategories.suggestAlways(manga).also { cache[key] = it }
        }
        return when (p) {
            "Novels" -> manga.isNovel && (subtype.value == null || s?.subtype == subtype.value)
            "Uncategorized" -> s == null
            else -> s?.primary == p
        }
    }
}

/** The compact tree: main collections (Novels opens its types), your categories, Manage categories. */
@Composable
internal fun MugiCollectionsPanel(
    categories: List<Category>,
    current: Int,
    onPickCategory: (Int) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
    countFor: (Category) -> Int = { 1 },
) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val bg = if (modern) Color(0xFF1C1C1E) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB4B5BA) else Color(0xFFD8C7A6)
    val amber = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE2BA72)
    val line = if (modern) Color(0xFF313133) else Color(0xFFC9954D)
    val p = MugiCollections.primary.value
    val sub = MugiCollections.subtype.value
    var editing by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
                .border(1.dp, line, RoundedCornerShape(18.dp)).padding(vertical = 10.dp),
        ) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Layers, null, tint = amber, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text("Smart Categories", color = text, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                Text(
                    if (editing) "Done" else "Edit order", color = amber, fontSize = 14.sp,
                    modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable { editing = !editing }.padding(horizontal = 8.dp, vertical = 12.dp),
                )
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Close", onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Text("✕", color = text, fontSize = 18.sp)
                }
            }
            if (editing) {
                MugiCollectionsOrderList(categories, text, muted, amber)
            } else Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("Main collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                MugiCollections.main.forEach { name ->
                    val on = p == name && (name != "Novels" || sub == null)
                    TreeRow(name, if (name == "Novels") Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Folder, on, 0, text, amber) {
                        // your own folder for this type: just go there (no filter left on every page)
                        val folder = MugiCollections.folderFor(name, categories)
                        if (folder != null) {
                            MugiCollections.pick(MugiCollections.ALL); onPickCategory(folder); onDismiss()
                        } else {
                            MugiCollections.pick(name); if (name != "Novels") onDismiss()
                        }
                    }
                    if (name == "Novels" && p == "Novels") {
                        MugiCollections.novelTypes.forEach { t ->
                            TreeRow(t, Icons.AutoMirrored.Outlined.MenuBook, sub == t, 1, text, amber) {
                                val folder = MugiCollections.folderFor(t, categories)
                                if (folder != null) { MugiCollections.pick(MugiCollections.ALL); onPickCategory(folder) } else MugiCollections.pick("Novels", t)
                                onDismiss()
                            }
                        }
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 1.dp).background(line))
                if (MugiCollections.showSmart.value) {
                    Text("Smart collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    val st = MugiCollections.status.value
                    TreeRow("Any status", Icons.Outlined.Folder, st == null, 0, text, amber) { MugiCollections.pickStatus(null); onDismiss() }
                    MugiCollections.statuses.forEach { name ->
                        TreeRow(name, Icons.Outlined.Folder, st == name, 0, text, amber) { MugiCollections.pickStatus(name); onDismiss() }
                    }
                    TreeRow(
                        "On pause after ${MugiCollections.pauseDays.value} days (tap to change)", Icons.Outlined.Settings, false, 0, text, amber,
                    ) { MugiCollections.nextPauseDays() }
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 1.dp).background(line))
                }
                Text("Custom collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                categories.forEachIndexed { i, c ->
                    // optional: leave out categories with no books (the one you're on always shows)
                    if (MugiCollections.hideEmpty.value && i != current && countFor(c) == 0) return@forEachIndexed
                    TreeRow(c.visualName, Icons.Outlined.BookmarkBorder, i == current, 0, text, amber, chevron = true) { onPickCategory(i); onDismiss() }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 1.dp).background(line))
                OptionRow("Show smart collections", MugiCollections.showSmart.value, text, amber) { MugiCollections.setShowSmart(it) }
                OptionRow("Hide empty categories", MugiCollections.hideEmpty.value, text, amber) { MugiCollections.setHideEmpty(it) }
                TreeRow("Manage categories", Icons.Outlined.Settings, false, 0, text, amber, chevron = true) { onDismiss(); onManage() }
            }
        }
    }
}

@Composable
private fun TreeRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    depth: Int,
    text: Color,
    amber: Color,
    chevron: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(start = (depth * 28).dp).heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp)).background(if (selected) amber.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) amber else text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) amber else text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (selected) Text("✓", color = amber, fontSize = 18.sp)
        if (chevron) Text("›", color = text, fontSize = 20.sp)
    }
}


@Composable
private fun OptionRow(label: String, on: Boolean, text: Color, amber: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = label) { onChange(!on) }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = on, onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(amber), checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(Color(0xFF0A0A0B))),
        )
    }
}


/** Edit order: drag main collections (All stays first) and your own categories into the order you like. */
@Composable
private fun MugiCollectionsOrderList(categories: List<Category>, text: Color, muted: Color, amber: Color) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var mine by remember(categories) { mutableStateOf(categories.filterNot { it.isSystemCategory }) }
    var typing by remember { mutableStateOf<Category?>(null) }
    var typesVersion by remember { mutableStateOf(0) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = sh.calvin.reorderable.rememberReorderableLazyListState(listState) { from, to ->
        val f = from.key as? String ?: return@rememberReorderableLazyListState
        val t = to.key as? String ?: return@rememberReorderableLazyListState
        when {
            f.startsWith("m-") && t.startsWith("m-") -> MugiCollections.moveMain(f.removePrefix("m-"), t.removePrefix("m-"))
            f.startsWith("c-") && t.startsWith("c-") -> {
                val list = mine.toMutableList()
                val i = list.indexOfFirst { "c-${it.id}" == f }
                val j = list.indexOfFirst { "c-${it.id}" == t }
                if (i >= 0 && j >= 0) {
                    val target = list[j]
                    val moved = list.removeAt(i)
                    list.add(j, moved)
                    mine = list
                    // saved the same way as Manage categories (its place among all your categories)
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            val all = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await().filterNot { it.isSystemCategory }
                            val newIndex = all.indexOfFirst { it.id == target.id }
                            if (newIndex >= 0) Injekt.get<tachiyomi.domain.category.interactor.ReorderCategory>().await(moved, newIndex)
                        }
                    }
                }
            }
        }
    }
    typing?.let { c -> FolderTypePicker(c, text, muted, amber, onPicked = { typesVersion++; typing = null }, onDismiss = { typing = null }) }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 520.dp), state = listState) {
        item(key = "tip") { Text("Drag ≡ to change the order. Tap a type to tell the sorter what a folder is for.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        item(key = "h-main") { Text("Main collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        items(MugiCollections.main, key = { "m-$it" }) { name ->
            ReorderableItem(reorder, key = "m-$name", enabled = name != MugiCollections.ALL) { dragging ->
                OrderRow(
                    name, if (name == "Novels") Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Folder, dragging, text, muted, amber,
                    handle = if (name == MugiCollections.ALL) null else Modifier.draggableHandle(),
                )
            }
        }
        if (mine.isNotEmpty()) {
            item(key = "h-mine") { Text("Custom collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
            items(mine, key = { "c-${it.id}" }) { c ->
                ReorderableItem(reorder, key = "c-${c.id}") { dragging ->
                    // what the sorter thinks this folder is for; tap to change
                    val setting = remember(c.id, typesVersion) { SmartCategories.folderTypeSetting(c) }
                    val auto = remember(c.name) { SmartCategories.typeOfCategory(c.name) }
                    val (chip, on) = when {
                        setting == "NONE" -> "Not a type ▾" to false
                        setting != null -> "$setting ▾" to true
                        auto != null -> "$auto · auto" to false
                        else -> "Not a type ▾" to false
                    }
                    OrderRow(
                        c.visualName, Icons.Outlined.BookmarkBorder, dragging, text, muted, amber, handle = Modifier.draggableHandle(),
                        typeChip = chip, typeChipOn = on, onTypeChip = { typing = c },
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FolderTypePicker(c: Category, text: Color, muted: Color, amber: Color, onPicked: () -> Unit, onDismiss: () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val auto = SmartCategories.typeOfCategory(c.name)
    val current = SmartCategories.folderTypeSetting(c)
    fun pick(label: String?) {
        SmartCategories.setFolderType(c, label)
        // books of that type move in quietly in the background
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { eu.kanade.tachiyomi.data.library.MugiMetadata.sortIntoFolders() } }
        onPicked()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\"${c.name}\" is for…") },
        text = {
            Column {
                Text("The sorter puts books of this type here and keeps it tidy.", fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    val choices = SmartCategories.folderTypeLabels.map { it to it } + listOf("Not a type" to "NONE") +
                        (if (auto != null) listOf("Automatic ($auto)" to "") else emptyList())
                    choices.forEach { (label, value) ->
                        val sel = (value == "" && current == null) || value == current || (current == null && auto == null && value == "NONE")
                        Box(
                            Modifier.heightIn(min = 40.dp)
                                .mugiPick(sel, RoundedCornerShape(20.dp), amber, Color(0x1FFFFFFF))
                                .clickable { pick(value.ifEmpty { null }) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (sel) eu.kanade.presentation.components.mugiPickText(amber, Color(0xFF2A1C02)) else Color.Unspecified, fontSize = 14.sp) }
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun OrderRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    dragging: Boolean,
    text: Color,
    muted: Color,
    amber: Color,
    handle: Modifier?,
    typeChip: String? = null,
    typeChipOn: Boolean = false,
    onTypeChip: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp))
            .background(if (dragging) amber.copy(alpha = 0.18f) else Color.Transparent)
            .border(if (dragging) 1.5.dp else 0.dp, if (dragging) amber else Color.Transparent, RoundedCornerShape(10.dp))
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (typeChip != null) {
            Text(
                typeChip, color = if (typeChipOn) amber else muted, fontSize = 12.sp, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (typeChipOn) amber.copy(alpha = 0.15f) else Color(0x14FFFFFF))
                    .clickable(onClickLabel = "Change what this folder is for", onClick = onTypeChip).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        if (handle == null) {
            Text("stays first", color = muted, fontSize = 12.sp, modifier = Modifier.padding(end = 12.dp))
        } else {
            Box(Modifier.size(44.dp).then(handle), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.DragHandle, contentDescription = "Drag to move $label", tint = if (dragging) amber else muted)
            }
        }
    }
}
