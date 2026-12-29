package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiMain
import eu.kanade.tachiyomi.data.library.MugiDropped
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)
private val Tile = Color(0x14FFFFFF)

/** Everything about dropping that opens over whatever you're looking at. [Host] is there once, for the whole app. */
object MugiDropUi {
    /** A dropped book you tapped: why first, the book itself only with "Open book". */
    private var why by mutableStateOf<Pair<Manga, () -> Unit>?>(null)

    /** Just dropped: say why. */
    private var asking by mutableStateOf<Manga?>(null)

    /** Tapping any book goes through here. */
    fun open(book: Manga, go: () -> Unit) {
        // as if it isn't there while the Library is closed, or for a private book
        if (MugiDropped.isDropped(book) && eu.kanade.presentation.browse.components.mugiShownFavorite(book.id, book.favorite)) why = book to go else go()
    }

    suspend fun drop(book: Manga) {
        if (!MugiDropped.isDropped(book)) MugiDropped.mark(book, broke = false)
        asking = book
    }

    @Composable
    fun Host() {
        asking?.let { WhySheet(it) { asking = null } }
        why?.let { (book, go) ->
            WhyCard(book, onChange = { why = null; asking = book }, onOpen = { why = null; go() }) { why = null }
        }
    }
}

@Composable
private fun Top(book: Manga, line: String, end: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.width(56.dp).aspectRatio(0.7f).clip(RoundedCornerShape(10.dp)).background(Tile),
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(book.title, color = Ink, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(line, color = Soft, fontSize = 13.5.sp, modifier = Modifier.padding(top = 3.dp))
        }
        end()
    }
}

private fun day(at: Long) = java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(at))

@Composable
private fun Big(text: String, main: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 50.dp).clip(CircleShape).background(if (main) mugiMain(MugiScreenColors.Accent) else Tile).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (main) Color(0xFF17171A) else Ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

@Composable
private fun Tag(text: String, on: Boolean, onClick: (() -> Unit)?) {
    val accent = MugiScreenColors.Accent
    Row(
        Modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (on) accent.copy(alpha = 0.11f) else Tile)
            .border(if (on) 1.5.dp else 1.dp, if (on) accent else Color(0x1AFFFFFF), CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Checkbox, onClick = onClick) else Modifier).semantics { selected = on }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(text, color = if (on) accent else Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** After dropping: the reasons, a note, or nothing at all. Every tap is kept at once. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WhySheet(book: Manga, onDismiss: () -> Unit) {
    val mark = MugiDropped.of(book) ?: return onDismiss()
    var all by remember { mutableStateOf(mark.tags.any { it !in MugiDropped.First }) }
    var note by remember { mutableStateOf(mark.note) }
    var mine by remember { mutableStateOf<String?>(null) }
    val keepMine = {
        mine?.trim()?.takeIf { it.isNotEmpty() }?.let { w ->
            MugiDropped.addOwn(w)
            val now = MugiDropped.of(book) ?: mark
            MugiDropped.set(book, now.copy(tags = (now.tags + w.take(24)).distinct()))
        }
        mine = null
    }
    val close = {
        keepMine()
        MugiDropped.of(book)?.let { now -> if (now.note != note.trim()) MugiDropped.set(book, now.copy(note = note.trim())) }
        onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Top(book, mark.chapter?.let { "Dropped. Your place is kept: ch. $it" } ?: "Dropped") {
                Text(
                    "Undo", color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { MugiDropped.set(book, null); onDismiss() }.heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 12.dp),
                )
            }
            Text("What made you stop?", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
            Text("You can skip this", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val shown = if (all) MugiDropped.First + MugiDropped.More + MugiDropped.own else MugiDropped.First
                (shown + mark.tags).distinct().forEach { t ->
                    Tag(t, t in mark.tags) { MugiDropped.set(book, mark.copy(tags = if (t in mark.tags) mark.tags - t else mark.tags + t)) }
                }
                if (all && mine == null) {
                    Row(
                        Modifier.heightIn(min = 40.dp).clip(CircleShape).background(Tile).clickable(role = Role.Button) { mine = "" }.padding(start = 10.dp, end = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
                        Text("Your own", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
            mine?.let { word ->
                Field(word, "Your own reason", Modifier.padding(top = 10.dp), onDone = { keepMine() }) { mine = it.take(24) }
            }
            if (!all) {
                Text(
                    "All reasons and your own", color = MugiScreenColors.Accent, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { all = true }.heightIn(min = 44.dp).padding(vertical = 12.dp),
                )
            }
            Field(note, "Add a note", Modifier.padding(top = 8.dp), onDone = null) { note = it.take(500) }
            Big("Done", true, Modifier.fillMaxWidth().padding(top = 16.dp), close)
        }
    }
}

@Composable
private fun Field(value: String, hint: String, modifier: Modifier, onDone: (() -> Unit)?, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, singleLine = onDone != null, textStyle = TextStyle(color = Ink, fontSize = 15.sp), cursorBrush = SolidColor(MugiScreenColors.Accent),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = if (onDone != null) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Default),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Tile).padding(14.dp)) {
                if (value.isEmpty()) Text(hint, color = Soft, fontSize = 15.sp)
                inner()
            }
        },
    )
}

/** A dropped book: why, without opening it. Then where to start again. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WhyCard(book: Manga, onChange: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val mark = MugiDropped.of(book) ?: return onDismiss()
    var starting by remember { mutableStateOf<Pair<Chapter?, Chapter?>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val read: (Chapter) -> Unit = { ch ->
        MugiDropped.set(book, null)
        onDismiss()
        context.startActivity(ReaderActivity.newIntent(context, book.id, ch.id))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            val at = starting
            if (at == null) {
                Top(book, "Dropped ${day(mark.at)}" + (mark.chapter?.let { " at chapter $it" } ?: "")) {
                    Text(
                        "Change", color = MugiScreenColors.Accent, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onChange).heightIn(min = 44.dp).padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
                if (mark.tags.isEmpty() && mark.note.isBlank()) {
                    Text("You didn't say why.", color = Soft, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                        mark.tags.forEach { Tag(it, false, null) }
                    }
                    if (mark.note.isNotBlank()) Text("“${mark.note}”", fontSize = 15.5.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 12.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Big("Open book", false, Modifier.weight(1f), onOpen)
                    Big("Pick up again", true, Modifier.weight(1.2f)) {
                        scope.launch {
                            val all = withContext(Dispatchers.IO) { runCatching { Injekt.get<GetChaptersByMangaId>().await(book.id) }.getOrDefault(emptyList()) }.sortedBy { it.chapterNumber }
                            val far = all.lastOrNull { it.read }
                            val next = all.firstOrNull { !it.read && it.chapterNumber > (far?.chapterNumber ?: -2.0) } ?: far
                            // nothing read, or no chapters on this phone: only one way to start
                            if (all.isEmpty()) { MugiDropped.set(book, null); onOpen() } else if (far == null) { read(all.first()) } else starting = next to all.first()
                        }
                    }
                }
            } else {
                Top(book, "You stopped here on ${day(mark.at)}")
                Text("Where do you want to start?", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                at.first?.let { Start(number(it), "Right where you stopped", true) { read(it) } }
                at.second?.let { Start(number(it), "Start over from the beginning", false) { read(it) } }
            }
        }
    }
}

private fun number(c: Chapter) = if (c.chapterNumber < 0) c.name else "Chapter " + (if (c.chapterNumber % 1.0 == 0.0) c.chapterNumber.toLong().toString() else c.chapterNumber.toString())

@Composable
private fun Start(text: String, line: String, main: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(if (main) mugiMain(MugiScreenColors.Accent) else Tile)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        val c = if (main) Color(0xFF17171A) else Ink
        Text(text, color = c, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(line, color = c.copy(alpha = 0.7f), fontSize = 13.sp)
    }
}

/** Holding a cover in the Library: the book comes forward with what you can do (owner-approved picture, Dec 29). */
@Composable
fun MugiHoldBook(book: Manga, place: String?, onSelect: () -> Unit, onMove: () -> Unit, onDownload: (() -> Unit)?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resting = MugiDropped.onBreak(book)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { w ->
            androidx.compose.runtime.SideEffect {
                w.setDimAmount(0.72f)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    w.attributes = w.attributes.apply { blurBehindRadius = 50 }
                }
            }
        }
        Column(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", onClick = onDismiss)
                .statusBarsPadding().navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                AsyncImage(
                    book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 250.dp).aspectRatio(0.7f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(16.dp)).background(Tile),
                )
                Text(book.title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
                if (place != null) Text(place, color = Soft, fontSize = 14.sp, modifier = Modifier.padding(top = 3.dp))
            }
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xF2202126)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(26.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Act("Select", Icons.Outlined.CheckBox, Modifier.weight(1f)) { onDismiss(); onSelect() }
                    Act("Move", Icons.Outlined.FolderOpen, Modifier.weight(1f)) { onDismiss(); onMove() }
                    if (onDownload != null) Act("Get next 10", Icons.Outlined.Download, Modifier.weight(1f)) { onDismiss(); onDownload() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Act(if (resting) "End the break" else "Take a break", if (resting) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, Modifier.weight(1f)) {
                        onDismiss()
                        mugiBreak(book, context)
                    }
                    Act("Drop", Icons.Outlined.Block, Modifier.weight(1f), red = true) { mugiDropScope.launch { MugiDropUi.drop(book) }; onDismiss() }
                }
            }
        }
    }
}

private val mugiDropScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate)

/** From a menu, where nothing stays on screen to wait for it. */
fun mugiDrop(book: Manga) { mugiDropScope.launch { MugiDropUi.drop(book) } }

/** On, or off again. New chapters are still found, without a notification. */
fun mugiBreak(book: Manga, context: android.content.Context) {
    mugiDropScope.launch {
        val was = MugiDropped.onBreak(book)
        if (was) MugiDropped.set(book, null) else MugiDropped.mark(book, broke = true)
        android.widget.Toast.makeText(context.applicationContext, if (was) "Welcome back" else "On a break. No notifications until you end it", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun Act(text: String, icon: ImageVector, modifier: Modifier, red: Boolean = false, onClick: () -> Unit) {
    val c = if (red) MugiScreenColors.Accent else Ink
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (red) c.copy(alpha = 0.12f) else Tile).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}.heightIn(min = 62.dp).padding(horizontal = 4.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = c, modifier = Modifier.size(21.dp))
        Text(text, color = c, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
