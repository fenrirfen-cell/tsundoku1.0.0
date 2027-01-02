package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import eu.kanade.presentation.browse.LocalMugiOwnColors
import eu.kanade.presentation.browse.LocalMugiStill
import eu.kanade.presentation.browse.MugiStyledCovers
import eu.kanade.presentation.components.MugiLook
import eu.kanade.presentation.library.components.MugiRecentSources
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFeed
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.more.settings.MugiThemes
import eu.kanade.presentation.more.settings.mugiPageBackdrop
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** A row while you change the page. */
internal class MugiEditRow(val id: String, val name: String, val kind: Kind, val look: Look, val on: Boolean, val books: List<MugiShelfBook>?)

/** What the page does with your changes: they count at once, and [undo] puts everything back as it was. */
internal class MugiPageChanges(val onOrder: (List<String>) -> Unit, val onShow: (String, Boolean) -> Unit, val onLook: (String, Look) -> Unit, val undo: () -> Unit)

/**
 * Change this page (owner-approved picture, Jan 2): your own page stays in view on the left, drawn small and as it is right now;
 * what you can change is on the right and goes up and down. Everything counts at once; the cross puts it all back.
 */
@Composable
internal fun MugiPageEditor(rows: List<MugiEditRow>, changes: MugiPageChanges, more: Pair<String, () -> Unit>? = null, page: String? = null, onClose: () -> Unit) {
    val before = remember { Triple(MugiGlass.look, MugiLook.entries.associateWith { MugiGlass.shade(it) }, MugiHeads.look.value) }
    // kept from the start: every change makes new ones
    val first = remember { changes.undo }
    val cancel = {
        first()
        MugiGlass.use(before.first)
        before.second.forEach { (l, v) -> if (MugiGlass.shade(l) != v) MugiGlass.shade(l, v, true) }
        MugiHeads.use(before.third)
        onClose()
    }
    BackHandler { cancel() }
    val plugin = remember { MugiGlass.plugin }
    DisposableEffect(Unit) {
        // the shared parts (the themes) go along with the look here too; the island would only be in the way
        MugiGlass.plugin = true
        MugiGlass.inside.intValue++
        MugiGlass.editing = true
        onDispose {
            MugiGlass.plugin = plugin
            MugiGlass.inside.intValue--
            MugiGlass.editing = false
        }
    }
    val novel = MugiRecentSources.novels.value
    val tabs = if (page != null) listOf("Rows", "Looks", "Top", "Theme") else listOf("Rows", "Top", "Theme")
    var tab by remember { mutableStateOf("Rows") }
    // the row whose look you pick; null = all rows together
    var marked by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(rows.firstOrNull { it.on && it.look != Look.GENRES && it.look != Look.SURPRISE }?.id) }
    val pick = MugiRowStyles.pick.value
    val own = if (page != null) MugiRowSetup.of(page).styles else emptyMap()
    val pool = remember(rows.map { it.id }) { rows.flatMap { it.books.orEmpty().take(10) }.distinctBy { it.manga.id } }
    val seen = rows.filter { it.on && it.look != Look.SURPRISE && (!it.books.isNullOrEmpty() || it.look == Look.GENRES) }
    CompositionLocalProvider(LocalMugiGlass provides true) {
        Column(Modifier.fillMaxSize().mugiPageBackdrop().pointerInput(Unit) { detectTapGestures {} }.statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button, onClickLabel = "Put it back", onClick = cancel).semantics { contentDescription = "Put it back" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(21.dp))
                }
                Text(
                    "Change this page", color = MugiGlass.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { heading() },
                )
                Box(Modifier.height(44.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button, onClick = onClose).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text("Done", color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                tabs.forEach { t ->
                    val on = t == tab
                    Box(
                        Modifier.weight(1f).height(40.dp).then(if (on) Modifier.mugiGlass(CircleShape, on = true) else Modifier.clip(CircleShape)).clickable(role = Role.Tab) { tab = t }.semantics { selected = on },
                        contentAlignment = Alignment.Center,
                    ) { Text(t, color = if (on) MugiGlass.ink else MugiGlass.soft, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LivePage(seen, pool, novel, marked.takeIf { tab == "Looks" }, { i, r -> own[r.id] ?: pick.at(i) }, Modifier.weight(0.49f).fillMaxHeight()) { id ->
                    if (page != null) { marked = id; tab = "Looks" }
                }
                Box(Modifier.weight(0.51f).fillMaxHeight()) {
                    when (tab) {
                        "Rows" -> RowsPart(rows, changes, more, open) { open = it }
                        "Looks" -> if (page != null) LooksPart(page, seen, pool, novel, marked) { marked = it }
                        "Top" -> Column(Modifier.verticalScroll(rememberScrollState())) { MugiHeadPicker(novel) }
                        else -> Column(Modifier.verticalScroll(rememberScrollState()).mugiGlass(RoundedCornerShape(24.dp)).padding(vertical = 12.dp)) { MugiThemes(remember { Injekt.get<UiPreferences>() }, 2) }
                    }
                }
            }
        }
    }
}

/** Your page as it is now, in a dark frame; it scrolls, and a tap on a row is for its look. */
@Composable
private fun LivePage(rows: List<MugiEditRow>, pool: List<MugiShelfBook>, novel: Boolean, marked: String?, style: (Int, MugiEditRow) -> MugiStyle, modifier: Modifier, onRow: (String) -> Unit) {
    val scroll = rememberScrollState()
    val tops = remember { HashMap<String, Int>() }
    val frame = RoundedCornerShape(26.dp)
    BoxWithConstraints(modifier.clip(frame).background(if (MugiGlass.light) Color(0xFF2A2018) else Color(0xFF3A3A40)).padding(4.dp).clip(RoundedCornerShape(22.dp)).mugiPageBackdrop()) {
        // as wide as the phone, made small
        val by = (maxWidth / 400.dp).coerceIn(0.3f, 1f)
        LaunchedEffect(marked) { tops[marked]?.let { scroll.animateScrollTo((it - 20).coerceAtLeast(0)) } }
        CompositionLocalProvider(LocalMugiOwnColors provides false, LocalMugiStill provides true) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).mugiSmall(by).padding(top = 14.dp, bottom = 24.dp)) {
                rows.forEachIndexed { i, r ->
                    val on = marked == r.id
                    Box(Modifier.onGloballyPositioned { tops[r.id] = (it.positionInParent().y * by).toInt() }) {
                        Box(Modifier.clearAndSetSemantics {}) { MugiRowSample(r, style(i, r), pool, i, novel) }
                        Box(
                            Modifier.matchParentSize().padding(horizontal = 10.dp).padding(bottom = 10.dp).clip(RoundedCornerShape(26.dp)).then(if (on) Modifier.border(6.dp, MugiGlass.ink, RoundedCornerShape(26.dp)) else Modifier)
                                .clickable(role = Role.Button, onClickLabel = "Change only this row") { onRow(r.id) }.semantics { contentDescription = r.name; selected = on },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowsPart(rows: List<MugiEditRow>, changes: MugiPageChanges, more: Pair<String, () -> Unit>?, open: String?, onOpen: (String?) -> Unit) {
    val list = rememberLazyListState()
    val order by rememberUpdatedState(rows.map { it.id })
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val a = order.indexOf(from.key)
        val b = order.indexOf(to.key)
        if (a >= 0 && b >= 0) changes.onOrder(order.toMutableList().apply { add(b, removeAt(a)) })
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        items(rows, key = { it.id }) { r ->
            ReorderableItem(reorder, key = r.id) {
                val plain = r.look != Look.GENRES && r.look != Look.SURPRISE
                Column(Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(20.dp))) {
                    Row(Modifier.fillMaxWidth().clickable(enabled = plain && r.on, onClickLabel = "How it looks") { onOpen(if (open == r.id) null else r.id) }.heightIn(min = 52.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.draggableHandle().size(34.dp, 52.dp).semantics { contentDescription = "Move ${r.name}" }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.DragHandle, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.size(19.dp)) }
                        Column(Modifier.weight(1f).alpha(if (r.on) 1f else 0.5f).padding(vertical = 6.dp)) {
                            Text(r.name.substringBefore(" · "), color = MugiGlass.ink, fontSize = 14.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            r.name.substringAfter(" · ", "").takeIf { it.isNotEmpty() }?.let { Text(it, color = MugiGlass.soft, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        Switch(
                            r.on, { changes.onShow(r.id, it) }, modifier = Modifier.scale(0.82f).semantics { contentDescription = r.name },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MugiGlass.main, checkedThumbColor = MugiGlass.onMain, checkedBorderColor = Color.Transparent,
                                uncheckedTrackColor = MugiGlass.track, uncheckedThumbColor = MugiGlass.soft, uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                    if (open == r.id && r.on && plain) Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, bottom = 7.dp)) {
                        listOf(Look.BIG to "Big", Look.COVERS to "Covers", Look.LIST to "List").forEach { (l, word) ->
                            val on = l == r.look
                            Box(
                                Modifier.weight(1f).height(36.dp).then(if (on) Modifier.mugiGlass(CircleShape, on = true) else Modifier.clip(CircleShape)).clickable(role = Role.RadioButton) { changes.onLook(r.id, l) }.semantics { selected = on },
                                contentAlignment = Alignment.Center,
                            ) { Text(word, color = if (on) MugiGlass.ink else MugiGlass.soft, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                        }
                    }
                }
            }
        }
        if (more != null) item(key = "more") {
            Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(CircleShape).clickable(role = Role.Button, onClick = more.second), contentAlignment = Alignment.Center) {
                Text(more.first, color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LooksPart(page: String, rows: List<MugiEditRow>, pool: List<MugiShelfBook>, novel: Boolean, marked: String?, onMark: (String?) -> Unit) {
    val pick = MugiRowStyles.pick.value
    val setup = MugiRowSetup.of(page)
    val one = marked != null
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            listOf("All rows" to false, "One row" to true).forEach { (t, v) ->
                Box(
                    Modifier.weight(1f).height(38.dp).then(if (v == one) Modifier.mugiGlass(CircleShape, on = true) else Modifier.clip(CircleShape))
                        .clickable(role = Role.Tab) { onMark(if (v) (rows.firstOrNull { it.look == Look.COVERS } ?: rows.firstOrNull())?.id else null) }.semantics { selected = v == one },
                    contentAlignment = Alignment.Center,
                ) { Text(t, color = if (v == one) MugiGlass.ink else MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        val at = rows.indexOfFirst { it.id == marked }
        val row = rows.getOrNull(at)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (!one) {
                item(key = "sets") { Small("Ready-made sets") }
                items(MugiRowStyles.Sets, key = { "s-${it.first}" }) { (name, p) ->
                    MugiPictureChoice(name, pick == p && setup.styles.isEmpty(), 128.dp, { MugiRowStyles.use(p); MugiRowSetup.set(page, setup.copy(styles = emptyMap())) }) {
                        Column(Modifier.fillMaxWidth().mugiSmall(0.4f).padding(top = 16.dp)) { rows.filter { it.look != Look.LIST }.take(2).forEachIndexed { i, r -> MugiRowSample(r, p.at(i), pool, i, novel, Look.COVERS) } }
                    }
                }
                item(key = "one") { Small("One look for all") }
            } else item(key = "row") { Small(if (row?.look == Look.LIST) "${row.name.substringBefore(" · ")} is a list. Make it covers in Rows first." else "Look for ${row?.name?.substringBefore(" · ") ?: "a row"}. Tap another row on the page.") }
            if (row?.look != Look.LIST) items(MugiRowStyles.All, key = { it.name }) { l ->
                val on = if (row != null) (setup.styles[row.id] ?: pick.at(at)) == l else pick.first == l && pick.second == null && setup.styles.isEmpty()
                MugiPictureChoice(l.title, on, 104.dp, {
                    if (row != null) MugiRowSetup.set(page, setup.copy(styles = if (l == pick.at(at)) setup.styles - row.id else setup.styles + (row.id to l)))
                    else { MugiRowStyles.use(MugiRowStyles.Pick(l)); MugiRowSetup.set(page, setup.copy(styles = emptyMap())) }
                }) {
                    val feed = remember(pool.size) { MugiFeed(pool.drop(MugiRowStyles.All.indexOf(l)).ifEmpty { pool }.take(8), true, 0) {} }
                    Column(Modifier.fillMaxWidth().mugiSmall(0.42f).padding(top = 20.dp)) { MugiStyledCovers(l, feed, novel, MugiIdle) }
                }
            }
        }
    }
}

@Composable
private fun Small(text: String) = Text(text, color = MugiGlass.soft, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp))
