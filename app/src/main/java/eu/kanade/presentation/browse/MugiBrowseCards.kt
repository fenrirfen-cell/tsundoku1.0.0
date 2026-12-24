package eu.kanade.presentation.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.components.MugiCardIcon
import eu.kanade.presentation.components.MugiCardLine
import eu.kanade.presentation.components.MugiCardWords
import eu.kanade.presentation.components.MugiGlowCard
import eu.kanade.presentation.components.MugiIslandLook
import tachiyomi.domain.source.model.Source

/**
 * One source as a card in the color of its icon (owner-approved mockup, Dec 24): its name, a dot with how it's doing and,
 * only when it has trouble, when it last worked. [end] = what's at the right; the arrow when there's nothing else.
 */
@Composable
internal fun MugiSourceGlow(
    source: Source,
    status: MugiSourceStatusUi.Ui?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    line: String? = null,
    clickable: Boolean = true,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    MugiGlowCard(
        modifier = modifier, onClick = onClick.takeIf { clickable }, onLongClick = onLongClick.takeIf { clickable }, label = "Open ${source.name}",
        picture = { SourceIcon(source = source) },
    ) {
        MugiCardIcon { SourceIcon(source = source) }
        MugiCardWords(source.name.ifBlank { source.id.toString() }, lines = 1) {
            if (line != null || status == null) MugiCardLine(line.orEmpty()) else StatusLine(status)
        }
        if (end != null) end() else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFFB9C7D6), modifier = Modifier.padding(end = 6.dp))
    }
}

/** "● Timed out  Worked 2 days ago"; a tap explains it, when there's something to explain. */
@Composable
private fun StatusLine(ui: MugiSourceStatusUi.Ui) {
    var open by remember { mutableStateOf(false) }
    val fine = ui.kind == MugiSourceStatusUi.Kind.ONLINE
    val extra = if (fine) null else ui.detail.lineSequence().firstOrNull { it.startsWith("Last worked") }?.replace("Last worked", "Worked")
    Box(Modifier.clip(RoundedCornerShape(8.dp)).then(if (ui.advice != null) Modifier.clickable(onClickLabel = "What this means") { open = true } else Modifier)) {
        MugiCardLine(ui.label, dot = ui.color, extra = extra)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp), containerColor = MugiIslandLook.Sheet) {
            Text(listOfNotNull(ui.advice, ui.detail).joinToString("\n\n"), color = Color(0xFFF5F7FA), fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.widthIn(max = 300.dp).padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}
