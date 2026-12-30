package eu.kanade.presentation.more.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiIslandPreview
import eu.kanade.presentation.components.MugiReadWheelRow
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.library.components.MugiWheel

private val Ink get() = MugiScreenColors.Ivory
private val Soft get() = MugiScreenColors.Secondary

/** One slider for the island's glass, with your own covers behind it while you slide (owner, Dec 29). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiIslandGlassSheet(onDismiss: () -> Unit) {
    val now = MugiIslandGlass.step(MugiIslandGlass.value)
    val covers = if (MugiReadWheelRow.libraryClosed()) emptyList() else MugiWheel.books.value.take(3)
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Island glass", fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            Text("How much you see through the bottom bar", color = Soft, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
            MugiIslandPreview(covers, Modifier.fillMaxWidth().height(172.dp))
            Text(now.name, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            Text(now.line, color = Soft, fontSize = 13.5.sp, modifier = Modifier.padding(top = 1.dp))
            Slider(
                value = MugiIslandGlass.value, onValueChange = { MugiIslandGlass.set(it) }, onValueChangeFinished = { MugiIslandGlass.save() },
                colors = SliderDefaults.colors(thumbColor = if (MugiGlass.light) MugiScreenColors.Accent else Color.White, activeTrackColor = MugiScreenColors.Accent, inactiveTrackColor = if (MugiGlass.settings) MugiGlass.track else Color.White.copy(alpha = 0.18f)),
                modifier = Modifier.padding(top = 6.dp).semantics { stateDescription = now.name },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Dark", color = Soft, fontSize = 13.sp)
                Text("Crystal clear", color = Soft, fontSize = 13.sp)
            }
            Box(
                Modifier.padding(top = 18.dp).fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape).background(mugiMain(MugiScreenColors.Accent)).clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) { Text("Done", color = if (MugiGlass.settings) MugiGlass.onMain else Color(0xFF141416), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
