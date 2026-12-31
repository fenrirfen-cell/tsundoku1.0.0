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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.browse.MugiLooks
import eu.kanade.presentation.browse.mugiRowIcon
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.more.settings.MugiThemes
import eu.kanade.presentation.more.settings.mugiPageBackdrop
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** A row while you change the page. */
internal class MugiEditRow(val id: String, val name: String, val kind: Kind, val look: Look, val on: Boolean, val books: List<MugiShelfBook>?)

/** What the page does with your changes: they count at once, and [undo] puts everything back as it was. */
internal class MugiPageChanges(val onOrder: (List<String>) -> Unit, val onShow: (String, Boolean) -> Unit, val onLook: (String, Look) -> Unit, val undo: () -> Unit)

/**
 * Change this page (owner-approved picture, Dec 30): its rows and the theme, right on the page and never by way of Settings.
 * [more]: what only Home has.
 */
@Composable
internal fun MugiPageEditor(rows: List<MugiEditRow>, changes: MugiPageChanges, more: Pair<String, () -> Unit>? = null, onClose: () -> Unit) {
    val before = remember { MugiGlass.look }
    val head = remember { MugiHeads.look.value }

    // kept from the start: every change makes new ones
    val first = remember { changes.undo }
    val cancel = { first(); MugiGlass.use(before); MugiHeads.use(head); onClose() }
    BackHandler { cancel() }
    val plugin = remember { MugiGlass.plugin }
    DisposableEffect(Unit) {
        // the shared parts (the themes) go along with the look here too
        MugiGlass.plugin = true
        MugiGlass.inside.intValue++
        onDispose {
            MugiGlass.plugin = plugin
            MugiGlass.inside.intValue--
        }
    }
    var open by remember { mutableStateOf(rows.firstOrNull { it.on }?.id) }
    val list = rememberLazyListState()
    val order by rememberUpdatedState(rows.map { it.id })
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val a = order.indexOf(from.key)
        val b = order.indexOf(to.key)
        if (a >= 0 && b >= 0) changes.onOrder(order.toMutableList().apply { add(b, removeAt(a)) })
    }
    CompositionLocalProvider(LocalMugiGlass provides true) {
        Column(Modifier.fillMaxSize().mugiPageBackdrop().pointerInput(Unit) { detectTapGestures {} }.statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(54.dp).mugiGlass(CircleShape).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Put it back", onClick = cancel).semantics { contentDescription = "Put it back" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
                }
                Text(
                    "Change this page", color = MugiGlass.ink, fontSize = 18.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
                )
                Box(Modifier.height(46.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button, onClick = onClose).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text("Done", color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 136.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rows, key = { it.id }) { r ->
                    ReorderableItem(reorder, key = r.id) {
                        EditedRow(r, open == r.id, Modifier.draggableHandle(), { open = if (open == r.id) null else r.id }, { changes.onShow(r.id, it) }) { open = r.id; changes.onLook(r.id, it) }
                    }
                }
                if (more != null) item(key = "more") {
                    Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).mugiGlass(CircleShape).clickable(role = Role.Button, onClick = more.second), contentAlignment = Alignment.Center) {
                        Text(more.first, color = MugiGlass.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                item(key = "head") { MugiHeadPicker(eu.kanade.presentation.library.components.MugiRecentSources.novels.value) }
                item(key = "style") {
                    val some = rows.filter { it.on }.firstNotNullOfOrNull { r -> r.books?.takeIf { it.size >= 4 } } ?: rows.flatMap { it.books.orEmpty() }.distinctBy { it.manga.id }.take(6)
                    MugiStylePicker(remember(some.take(6).map { it.manga.id }) { some.take(6) }, eu.kanade.presentation.library.components.MugiRecentSources.novels.value)
                }
                item(key = "theme") {
                    Column(Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(26.dp)).padding(vertical = 13.dp)) {
                        Text("Theme", color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp).semantics { heading() })
                        Text("For the whole app", color = MugiGlass.soft, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, bottom = 11.dp))
                        MugiThemes(remember { Injekt.get<UiPreferences>() })
                    }
                }
            }
        }
    }
}

@Composable
private fun EditedRow(r: MugiEditRow, open: Boolean, handle: Modifier, onOpen: () -> Unit, onShow: (Boolean) -> Unit, onLook: (Look) -> Unit) {
    Column(Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(26.dp))) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Show some books", onClick = onOpen).heightIn(min = 56.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(handle.size(46.dp, 56.dp).semantics { contentDescription = "Move ${r.name}" }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.DragHandle, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.size(22.dp)) }
            Row(Modifier.weight(1f).alpha(if (r.on) 1f else 0.5f), verticalAlignment = Alignment.CenterVertically) {
                Icon(mugiRowIcon(r.kind, r.name), contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(20.dp))
                Text(r.name, color = MugiGlass.ink, fontSize = 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 9.dp, end = 8.dp))
                if (r.look != Look.GENRES) LookButton(r.look, r.on, onLook)
            }
            Switch(
                r.on, onShow, modifier = Modifier.padding(start = 10.dp).semantics { contentDescription = r.name },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MugiGlass.main, checkedThumbColor = MugiGlass.onMain, checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = MugiGlass.track, uncheckedThumbColor = MugiGlass.soft, uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
        val books = r.books
        if (open && r.on && !books.isNullOrEmpty()) Peek(r.look, books)
    }
}

@Composable
private fun LookButton(look: Look, on: Boolean, onLook: (Look) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.height(44.dp).clip(CircleShape).clickable(enabled = on, role = Role.DropdownList, onClickLabel = "How it looks") { menu = true }.padding(vertical = 6.dp).mugiGlassKey(CircleShape).padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(MugiLooks.first { it.first == look }.second, color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = MugiGlass.progress, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(menu, { menu = false }, modifier = Modifier.width(176.dp), shape = RoundedCornerShape(20.dp), containerColor = MugiIslandLook.Sheet) {
            MugiLooks.forEach { (l, word) -> MugiMenuRow(word, on = l == look) { menu = false; onLook(l) } }
        }
    }
}

/** A small piece of the row as it will look. */
@Composable
private fun Peek(look: Look, books: List<MugiShelfBook>) {
    @Composable
    fun Cover(b: MugiShelfBook, m: Modifier) =
        AsyncImage(b.manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = m.clip(RoundedCornerShape(11.dp)).background(MugiGlass.line))
    when (look) {
        Look.BIG -> Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).height(118.dp).mugiGlass(RoundedCornerShape(20.dp), tint = false).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(books[0].manga.title, color = MugiGlass.ink, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                books[0].manga.author?.let { Text(it, color = MugiGlass.soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)) }
            }
            Cover(books[0], Modifier.size(66.dp, 98.dp))
        }
        Look.LIST -> Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
            books.take(2).forEach { b ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(b, Modifier.size(40.dp, 57.dp))
                    Text(b.manga.title, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
                }
            }
        }
        else -> Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { i -> books.getOrNull(i)?.let { Cover(it, Modifier.weight(1f).aspectRatio(1.15f)) } ?: Box(Modifier.weight(1f)) }
        }
    }
}
