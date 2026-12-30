package eu.kanade.presentation.category.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiWordButton
import eu.kanade.presentation.components.mugiMain
import eu.kanade.tachiyomi.data.library.SmartCategories
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)

/**
 * Add to Library (owner-approved picture setup-shelves, Dec 28): the shelf Smart Categories picked is checked and on top;
 * change it if you like, then Save. Nothing is saved before that.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiAddToLibrarySheet(
    initialSelection: List<CheckboxState<Category>>,
    /** The shelf Smart Categories is sure about. */
    picked: Category?,
    onDismissRequest: () -> Unit,
    onEditCategories: (() -> Unit)?,
    /** Still finding out what kind of book it is. */
    looking: Boolean = false,
    onConfirm: (List<Long>, List<Long>) -> Unit,
) {
    val shelves = remember(initialSelection) { initialSelection.map { it.value } }
    val initial = remember(initialSelection) {
        initialSelection.filter { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }.map { it.value.id }.toSet()
    }
    var ticked by remember(initialSelection) {
        // the shelf you chose for every book stays checked next to the picked one
        val always = runCatching { Injekt.get<LibraryPreferences>().defaultCategory.get().toLong() }.getOrNull()?.takeIf { d -> d > 0 && shelves.any { it.id == d } }
        mutableStateOf(if (initial.isEmpty() && picked != null) setOfNotNull(picked.id, always) else initial)
    }
    // the answer came while this was open: it's checked for you, unless you checked something yourself
    var touched by remember(initialSelection) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(picked?.id) { if (picked != null && !touched && initial.isEmpty()) ticked = ticked + picked.id }
    val rows = remember(shelves, picked) { listOfNotNull(picked) + shelves.filter { it.id != picked?.id } }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Add to Library", fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
            if (onEditCategories != null) MugiWordButton("Edit shelves") { onDismissRequest(); onEditCategories() }
        }
        Text(
            if (picked != null) "✦ Smart Categories picked ${picked.visualName}" else if (looking) "✦ Finding the right shelf…" else "Pick a shelf",
            color = Soft, fontSize = 13.5.sp, modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rows, key = { it.id }) { shelf ->
                val line = when {
                    shelf.id == picked?.id -> "Picked for you"
                    SmartCategories.enabled && SmartCategories.isTypeCategory(shelf) -> "Sorted for you"
                    else -> "Your own"
                }
                ShelfRow(shelf.visualName, line, shelf.id in ticked) { touched = true; ticked = if (shelf.id in ticked) ticked - shelf.id else ticked + shelf.id }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 20.dp).heightIn(min = 52.dp).clip(CircleShape)
                .background(mugiMain(MugiScreenColors.Accent)).clickable(role = Role.Button) {
                    onDismissRequest()
                    onConfirm((ticked - initial).toList(), (initial - ticked).toList())
                },
            contentAlignment = Alignment.Center,
        ) { Text("Save", color = Color(0xFF17171A), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ShelfRow(name: String, line: String, on: Boolean, onClick: () -> Unit) {
    val box = RoundedCornerShape(9.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF26272B))
            .clickable(role = Role.Checkbox, onClick = onClick).semantics { stateDescription = if (on) "Checked" else "Not checked" }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(box).then(if (on) Modifier.background(mugiMain(MugiScreenColors.Accent)) else Modifier.border(1.5.dp, Color(0x40FFFFFF), box)),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF17171A), modifier = Modifier.size(19.dp)) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, color = Soft, fontSize = 12.5.sp)
        }
    }
}
