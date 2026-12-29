package eu.kanade.presentation.manga.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

/** One choice in the book's ⋯ menu. [on] lights it; [red] is for something that takes the book away. */
class MugiBookChoice(val name: String, val icon: ImageVector, val on: Boolean = false, val red: Boolean = false, val onClick: () -> Unit)

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)
private val Tile = Color(0x12FFFFFF)

/**
 * A book's ⋯ menu (owner, Dec 29: the old list ran off the screen). What you use most as big buttons, then where to jump,
 * then the rest; it scrolls when a book has many choices.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MugiBookMenu(
    title: String, book: Manga?, most: List<MugiBookChoice>, jump: List<MugiBookChoice>, rest: List<MugiBookChoice>, last: List<MugiBookChoice>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(Modifier.padding(start = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (book != null) {
                    AsyncImage(
                        book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(end = 12.dp).width(38.dp).aspectRatio(0.7f).clip(RoundedCornerShape(7.dp)).background(Tile),
                    )
                }
                Column {
                    Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    book?.author?.takeIf { it.isNotBlank() }?.let { Text(it, color = Soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Tiles(most, onDismiss)
            if (jump.isNotEmpty()) {
                Label("Jump to")
                Tiles(jump, onDismiss)
            }
            // above the list: a novel has so many choices that these were out of sight below it
            if (last.isNotEmpty()) Tiles(last, onDismiss, Modifier.padding(top = 10.dp))
            if (rest.isNotEmpty()) {
                Label("This book")
                Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0x0AFFFFFF))) {
                    rest.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(color = Color(0x12FFFFFF))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onDismiss(); c.onClick() }.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(c.icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
                            Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 13.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, color = Soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))

@Composable
private fun Tiles(list: List<MugiBookChoice>, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { c ->
            val tint = if (c.on || c.red) MugiScreenColors.Accent else Ink
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (c.red) MugiScreenColors.Accent.copy(alpha = 0.12f) else Tile)
                    .clickable(role = Role.Button) { onDismiss(); c.onClick() }.semantics(mergeDescendants = true) {}.heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 11.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(c.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Text(c.name, color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}
