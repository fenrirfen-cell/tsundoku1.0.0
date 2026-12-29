package eu.kanade.presentation.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtBars
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtDelete
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtItem
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtSide
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtensionRules
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtensionsViewModel
import kotlinx.coroutines.delay
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.withToTop

/** Where the Extensions list leads. */
internal class MugiExtensionsNav(
    val back: () -> Unit,
    val getMore: () -> Unit,
    val page: (MugiExtItem) -> Unit,
    val source: (MugiExtItem) -> Unit,
    val settings: (MugiExtItem) -> Unit,
)

/** Room under the last row for the phone's own buttons and our bar. There's no island on pages opened on top of Home. */
internal val ExtIsland = 88.dp

/**
 * Extensions (owner, Dec 28): one list of what you added, manga and novels together, each a card with its books. With
 * [alone] it's its own page with a top; without, it's the inside of the Extensions tab, for one [novels] side and [query].
 */
@Composable
internal fun MugiExtensionsPage(
    vm: MugiExtensionsViewModel,
    nav: MugiExtensionsNav,
    alone: Boolean,
    novels: Boolean? = null,
    query: String? = null,
) {
    val state by vm.state.collectAsState()
    val queue by FenrirUpdateQueue.items.collectAsState()
    val health = rememberMugiExtHealth()
    val items = state.items.filter { (novels == null || it.novels == novels) && (query.isNullOrBlank() || it.name.contains(query.trim(), ignoreCase = true)) }

    var open by remember { mutableStateOf<Pair<String, MugiExtSide>?>(null) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf<List<String>>(emptyList()) }
    val chosen = items.filter { it.key in picked }
    val picking = chosen.isNotEmpty()

    // old health results are asked again quietly, at most every few hours (the shared checker decides)
    val ids = items.filterNot { it.off }.flatMap { i -> i.ids }
    LaunchedEffect(ids) { if (ids.isNotEmpty()) MugiSourceHealth.refreshStaleIfDue(ids) }

    val delete: (List<MugiExtItem>) -> Unit = { list -> asking = list.map { it.key } }
    /** From sliding, two steps already: gone at once, except when it couldn't come back. */
    val slideDelete: (MugiExtItem) -> Unit = { if (vm.howDeleted(it) == MugiExtDelete.FOR_GOOD) delete(listOf(it)) else vm.delete(listOf(it)) }
    /** From ⋯ or picked: asks first, except when Android asks by itself. */
    val askDelete: (List<MugiExtItem>) -> Unit = { list -> if (list.all { vm.howDeleted(it) == MugiExtDelete.ANDROID }) vm.delete(list) else delete(list) }

    BackHandler(enabled = picking || open != null) { if (picking) picked = emptySet() else open = null }

    val first = items.firstOrNull()?.takeIf { !it.needsTrust }
    var step by remember { mutableStateOf(0) }
    // once, and only with something to show it on
    val teaching = first != null && !state.loading && !picking && query.isNullOrBlank() && !MugiTips.seen(MugiTips.SLIDE)
    val list = rememberLazyListState().withToTop()
    LaunchedEffect(teaching) { if (teaching) { step = 0; list.scrollToItem(0) } }

    val closeTip = { MugiTips.done(MugiTips.SLIDE) }

    Box(if (alone) Modifier.fillMaxSize().mugiIslandPage() else Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().then(if (teaching) Modifier.pointerInput(Unit) { detectTapGestures { closeTip() } } else Modifier)) {
            if (alone) Box(Modifier.asleep(teaching, onTap = closeTip)) {
                if (picking) ExtTop("${chosen.size} picked", MugiTopAction(Icons.Outlined.Close, "Stop picking") { picked = emptySet() }, null)
                else ExtTop("Extensions", MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", nav.back), MugiTopAction(Icons.Outlined.Add, "Get more", nav.getMore))
            }
            PullRefresh(refreshing = state.refreshing, enabled = !state.loading && !teaching, onRefresh = { vm.refresh() }) {
                LazyColumn(
                    Modifier.fillMaxSize(), state = list, userScrollEnabled = !teaching,
                    contentPadding = PaddingValues(start = 13.dp, end = 13.dp, bottom = ExtIsland + 24.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    // one item that is always there: a line that came in later slid in above the screen
                    item(key = "line") {
                        Column(Modifier.asleep(teaching, onTap = closeTip)) {
                            if (items.isNotEmpty()) {
                                if (picking && !alone) PickedLine(chosen.size) { picked = emptySet() }
                                else TopLine(items, health, updating = queue.any { it.state == FenrirUpdateQueue.State.Working }) { vm.update(items) }
                            }
                            // Stop and Try again while updating, and sources that stopped working; nothing when all is well
                            FenrirRepoHealthCard()
                            val tooNew by eu.kanade.tachiyomi.extension.util.ExtensionLoader.tooNew.collectAsState()
                            if (tooNew.isNotEmpty()) {
                                androidx.compose.material3.Text(
                                    tooNew.sorted().joinToString(", ") + (if (tooNew.size == 1) " needs" else " need") + " a newer MugiVerse. It comes back when the app is updated.",
                                    color = androidx.compose.ui.graphics.Color(0xFFFFBE32), fontSize = 13.5.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    when {
                        state.loading -> item(key = "wait") {
                            Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = ExtSoft) }
                        }
                        items.isEmpty() && !query.isNullOrBlank() -> item(key = "none") { ExtNote("Nothing like that here", "You haven't added one with that name. Your stores may have it.", "Look in Get more", nav.getMore) }
                        items.isEmpty() -> item(key = "empty") { ExtNote("Nothing added yet", "Extensions bring in the sites your books come from.", "Get more", nav.getMore) }
                    }
                    items(items, key = { it.key }) { item ->
                        val teach = teaching && item.key == first?.key
                        Column(Modifier.animateItem()) {
                            MugiExtensionCard(
                                modifier = Modifier.asleep(teaching, dim = !teach, onTap = closeTip),
                                item = item, covers = state.covers[item.key].orEmpty(), health = health(item), working = working(item, queue),
                                side = when {
                                    teach -> if (step == 0) MugiExtSide.DELETE else MugiExtSide.SWITCH
                                    else -> open?.takeIf { it.first == item.key }?.second
                                },
                                onSide = { s -> if (s != null) open = item.key to s else if (open?.first == item.key) open = null },
                                picking = picking, picked = item.key in picked, shown = teaching,
                                actions = MugiExtCardActions(
                                    open = { if (open != null) open = null else nav.page(item) },
                                    more = { open = null; sheet = item.key },
                                    update = { vm.update(listOf(item)) },
                                    switch = { if (item.off) vm.turnOn(listOf(item)) else vm.turnOff(listOf(item)) },
                                    delete = { slideDelete(item) },
                                    trust = { sheet = item.key },
                                    pick = { open = null; picked = if (item.key in picked) picked - item.key else picked + item.key },
                                ),
                            )
                            // right under the card, so it points at what's moving on every screen size
                            if (teach) SlideTip(step) { if (step == 0) step = 1 else closeTip() }
                        }
                    }
                }
            }
        }
        ExtBottom(hidden = picking)
        if (picking) PickBar(chosen, Modifier.align(Alignment.BottomCenter), onUpdate = { vm.update(chosen); picked = emptySet() }, onSwitch = {
            if (chosen.all { it.off }) vm.turnOn(chosen) else vm.turnOff(chosen)
            picked = emptySet()
        }, onDelete = { askDelete(chosen) })
    }

    state.items.firstOrNull { it.key == sheet }?.let { item ->
        if (item.needsTrust) {
            TrustSheet(item, onTrust = { vm.trust(item); sheet = null }, onDelete = { vm.delete(listOf(item)); sheet = null }) { sheet = null }
        } else {
            MoreSheet(
                item, health(item), onDismiss = { sheet = null }, onOpen = { nav.source(item) }, onSettings = { nav.settings(item) },
                onSwitch = { if (item.off) vm.turnOn(listOf(item)) else vm.turnOff(listOf(item)) }, onPage = { nav.page(item) },
                onDelete = { askDelete(listOf(item)) },
            )
        }
    }
    val toDelete = state.items.filter { it.key in asking }
    if (toDelete.isNotEmpty()) {
        ExtDeleteSheet(vm, toDelete, onDismiss = { asking = emptyList() }) { vm.delete(toDelete); asking = emptyList(); picked = emptySet() }
    }
}

private fun working(item: MugiExtItem, queue: List<FenrirUpdateQueue.Item>): String? {
    val key = item.plugin?.let { "js:" + it.plugin.id } ?: item.extension.pkgName
    return when (queue.firstOrNull { it.key == key }?.state) {
        FenrirUpdateQueue.State.Waiting -> "Waiting to update"
        FenrirUpdateQueue.State.Working -> "Updating…"
        else -> null
    }
}

/** ‹, the name in the middle, and one button on the right. */
@Composable
internal fun ExtTop(title: String, left: MugiTopAction, right: MugiTopAction?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 13.dp, vertical = 6.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { MugiTopCircle(left) }
        Text(
            title, color = ExtWhite, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 58.dp).semantics { heading() },
        )
        if (right != null) Box(Modifier.align(Alignment.CenterEnd)) { MugiTopCircle(right) }
    }
}

/** "5 added · 3 online · 1 off" and one white button. */
@Composable
private fun TopLine(items: List<MugiExtItem>, health: (MugiExtItem) -> MugiExtHealth, updating: Boolean, onUpdate: () -> Unit) {
    val online = items.count { health(it).online }
    val off = items.count { it.off }
    val updates = items.count { it.update != null }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LineWord("${items.size} added")
            LineWord("·")
            ExtDot(Color(MugiSourceHealth.color(MugiSourceHealth.Health.ONLINE)))
            LineWord("$online online")
            if (off > 0) {
                LineWord("·")
                ExtDot(Color(0xFF8D8F96))
                LineWord("$off off")
            }
        }
        if (updates > 0 && !updating) ExtSmallButton("Update $updates", label = "Update $updates extensions", onClick = onUpdate)
    }
}

/** Inside the Extensions tab there's no top of our own to say it. */
@Composable
private fun PickedLine(count: Int, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { LineWord("$count picked") }
        ExtSmallButton("Stop", outlined = true, label = "Stop picking", onClick = onStop)
    }
}

@Composable
private fun LineWord(text: String) = Text(text, color = Color(0xFFD5D6DA), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)

@Composable
internal fun ExtNote(title: String, text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = ExtWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(text, color = ExtSoft, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        ExtBigButton(action, Modifier.widthIn(min = 180.dp), ExtButtonLook.MAIN, onClick = onClick)
    }
}

/** The bar with Undo or Add back; it leaves by itself. */
@Composable
internal fun BoxScope.ExtBottom(hidden: Boolean = false) {
    val now by MugiExtBars.now.collectAsState()
    val bar = now.takeIf { !hidden }
    LaunchedEffect(bar?.id) {
        val id = bar?.id ?: return@LaunchedEffect
        delay(if (bar.action != null) 8_000 else 4_000)
        MugiExtBars.hide(id)
    }
    // kept while it slides away
    var last by remember { mutableStateOf(bar) }
    if (bar != null && last?.id != bar.id) last = bar
    AnimatedVisibility(
        bar != null, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        last?.let { b ->
            ExtBar(b.text, b.action, Modifier.widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Polite }) { MugiExtBars.hide(b.id); b.run() }
        }
    }
}

/** Update, Turn off and Delete for everything picked. */
@Composable
private fun PickBar(chosen: List<MugiExtItem>, modifier: Modifier, onUpdate: () -> Unit, onSwitch: () -> Unit, onDelete: () -> Unit) {
    val updates = chosen.count { it.update != null }
    Row(
        modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).widthIn(max = 560.dp).fillMaxWidth()
            .clip(RoundedCornerShape(35.dp)).background(Color(0xFF1B1B1E)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(35.dp)).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ExtBigButton("Update", Modifier.weight(1f), enabled = updates > 0, onClick = onUpdate)
        ExtBigButton(if (chosen.all { it.off }) "Turn on" else "Turn off", Modifier.weight(1f), onClick = onSwitch)
        ExtBigButton("Delete", Modifier.weight(1f), ExtButtonLook.DELETE, onClick = onDelete)
    }
}

// ---------------------------------------------------------------------- sheets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExtSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = ExtWhite,
    ) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) { content() } }
}

@Composable
private fun MoreSheet(
    item: MugiExtItem, health: MugiExtHealth, onDismiss: () -> Unit, onOpen: () -> Unit, onSettings: () -> Unit,
    onSwitch: () -> Unit, onPage: () -> Unit, onDelete: () -> Unit,
) {
    ExtSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            ExtIcon(item, 50.dp, dim = item.off)
            Column(Modifier.padding(start = 12.dp)) {
                Text(item.name, color = ExtWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ExtLine("${item.kind} · ${item.version}", health)
            }
        }
        val go = { run: () -> Unit -> { onDismiss(); run() } }
        SheetRow(Icons.AutoMirrored.Outlined.OpenInNew, "Open source", onClick = go(onOpen))
        SheetRow(Icons.Outlined.Settings, "Settings", onClick = go(onSettings))
        SheetRow(
            Icons.Outlined.PowerSettingsNew, if (item.off) "Turn on" else "Turn off for now",
            line = if (item.off) null else "Hidden from Home and search. Your books from it still open and still get new chapters.",
            onClick = go(onSwitch),
        )
        SheetRow(Icons.Outlined.Info, "More about it", onClick = go(onPage))
        SheetRow(Icons.Outlined.Delete, "Delete", ink = ExtDeleteWord, last = true, onClick = go(onDelete))
    }
}

@Composable
private fun SheetRow(icon: ImageVector, text: String, line: String? = null, ink: Color = ExtWhite, last: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (ink == ExtWhite) ExtSoft else ink, modifier = Modifier.size(22.dp))
        Column(Modifier.padding(start = 14.dp)) {
            Text(text, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (line != null) Text(line, color = ExtSoft, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
    if (!last) HorizontalDivider(color = Color(0x10FFFFFF))
}

/** "Delete Weeb Central?" with what happens to your books. Only when Android won't ask by itself. */
@Composable
internal fun ExtDeleteSheet(vm: MugiExtensionsViewModel, items: List<MugiExtItem>, onDismiss: () -> Unit, onDelete: () -> Unit) {
    // the number comes in a moment later; until then nothing is said about it
    val books by produceState<Int?>(null, items.map { it.key }) { value = vm.booksFrom(items.flatMap { it.ids })?.size }
    val comesBack = items.all { vm.howDeleted(it) != MugiExtDelete.FOR_GOOD }
    ExtSheet(onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (items.size == 1) ExtIcon(items[0], 50.dp)
            Text(
                if (items.size == 1) "Delete ${items[0].name}?" else "Delete ${items.size} extensions?",
                color = ExtWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp).semantics { heading() },
            )
            Text(
                MugiExtensionRules.deleteWords(books, comesBack), color = ExtSoft, fontSize = 14.5.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExtBigButton("Keep it", Modifier.weight(1f), onClick = onDismiss)
            ExtBigButton("Delete", Modifier.weight(1f), ExtButtonLook.DELETE, onClick = onDelete)
        }
    }
}

/** An extension from outside your stores: it only runs after your OK. */
@Composable
private fun TrustSheet(item: MugiExtItem, onTrust: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    ExtSheet(onDismiss) {
        Text("Trust ${item.name}?", color = ExtWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        Text(
            "It isn't from a store you added, so nobody has checked it for you. A bad extension can read what this app keeps, like your sign-ins. Only trust it when you know who made it.",
            color = ExtSoft, fontSize = 14.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExtBigButton("Trust", Modifier.weight(1f), onClick = onTrust)
            ExtBigButton("Delete", Modifier.weight(1f), ExtButtonLook.DELETE, onClick = onDelete)
        }
    }
}

// ---------------------------------------------------------------------- the first-time tip

/** While the tip shows, everything but the moving card is dim, and a tap on any of it only closes the tip. */
private fun Modifier.asleep(on: Boolean, dim: Boolean = true, onTap: () -> Unit): Modifier = if (!on) {
    this
} else {
    graphicsLayer { alpha = if (dim) 0.35f else 1f }.pointerInput(Unit) {
        awaitEachGesture {
            // before the buttons under it get to see it
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            onTap()
        }
    }
}

/** The small white tip under the card, pointing up at it. */
@Composable
private fun SlideTip(step: Int, onNext: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Box(Modifier.align(Alignment.TopCenter).offset(y = (-7).dp).size(18.dp).rotate(45f).background(ExtWhite, RoundedCornerShape(4.dp)))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(ExtWhite).padding(horizontal = 17.dp, vertical = 15.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(if (step == 0) "Slide left to delete" else "Slide right to turn it off", color = ExtInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                if (step == 0) "Your books stay in your Library." else "It hides the source. You can turn it back on any time.",
                color = Color(0xFF3B3C42), fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(2) { i ->
                    Box(Modifier.padding(end = 5.dp).width(if (i == step) 16.dp else 6.dp).height(6.dp).clip(CircleShape).background(if (i == step) ExtInk else Color(0xFFC6C7CC)))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onNext), contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.heightIn(min = 36.dp).clip(CircleShape).background(ExtInk).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                        Text(if (step == 0) "Next" else "Got it", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
