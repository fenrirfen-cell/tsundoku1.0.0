package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.browse.MugiCoverArt
import eu.kanade.presentation.browse.MugiWaiting
import eu.kanade.presentation.browse.mugiGenresOf
import eu.kanade.presentation.browse.mugiRating
import eu.kanade.presentation.browse.told
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga

/**
 * Holding a cover shows what the book is about (owner, Jan 2: it went into the Library at once). Adding is only in the book's own
 * page. [picked]: it was picked for you, so you can also say it isn't for you.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MugiHoldPreview(book: Manga, novel: Boolean, picked: Boolean = false, onInfo: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    LaunchedEffect(book.id) { MugiBookFacts.ask(listOf(book.title), novel) }
    Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDone).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 460.dp).fillMaxWidth().mugiGlassSolid(RoundedCornerShape(30.dp)).clickable(interactionSource = null, indication = null) {}.padding(16.dp),
            ) {
                val told = told(book, novel)
                Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                    MugiCoverArt(book, Modifier.size(124.dp, 177.dp), shape = RoundedCornerShape(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(book.title, color = MugiGlass.ink, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        @Composable
                        fun Line(t: String?) { if (!t.isNullOrBlank()) Text(t, color = MugiGlass.soft, fontSize = 13.8.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Box(Modifier.height(4.dp))
                        Line(told.author)
                        Line(told.state)
                        told.facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.8.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold) }
                        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            mugiGenresOf(book, told).forEach { t ->
                                Box(Modifier.height(26.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.1f)).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                                    Text(t, color = MugiGlass.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 14.dp).heightIn(min = 44.dp)) {
                    when {
                        told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.92f), fontSize = 14.5.sp, lineHeight = 21.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                        told.waiting -> MugiWaiting(0.95f, 0.88f, 0.6f)
                        else -> Text("The site has no story for this one.", color = MugiGlass.soft, fontSize = 14.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(CircleShape).background(MugiGlass.main).clickable(enabled = !opening, role = Role.Button) {
                            opening = true
                            scope.launch { if (!mugiReadNow(context, book)) onInfo() else onDone() }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (opening) CircularProgressIndicator(Modifier.size(20.dp), color = MugiGlass.onMain, strokeWidth = 2.dp)
                        else Text("Read", color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Key("Book info", onInfo)
                }
                if (picked) Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Key("Not for me") { MugiForYou.never(book); onDone() }
                    Key("I read it already") { MugiForYou.never(book); onDone() }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Key(text: String, onClick: () -> Unit) = Box(
    Modifier.weight(1f).height(48.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center,
) { Text(text, color = if (MugiGlass.light) MugiGlass.ink else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
