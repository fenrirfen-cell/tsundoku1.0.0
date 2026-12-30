package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.data.library.MugiMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MugiVerse: a one-time card for people without type folders. Once there are a few books, it offers
 * to make folders for the types they actually have (Manga, Webtoon, Manhua, Comics, Light Novels,
 * Web Novels, Novels) and keep them sorted. "No thanks" hides it for good; the Smart Categories
 * filters still work either way. People who already have type folders never see it.
 */
/** How many library grids are showing the card in their list right now (then no floating copy). */
internal val MugiSetupInGrid = androidx.compose.runtime.mutableIntStateOf(0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MugiSetupFoldersCard(modifier: Modifier = Modifier) {
    val version by MugiMetadata.version.collectAsState()
    var offer by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(version) {
        offer = withContext(Dispatchers.IO) { runCatching { MugiMetadata.setupOffer() }.getOrNull() }
    }
    val list = offer ?: return
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val bg = if (modern) Color(0xFF1C1C1E) else Color(0xFF2A1A0E)
    val chip = if (modern) Color(0xFF2A2A2C) else Color(0xFF3A2616)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF5D99A)
    val muted = if (modern) Color(0xFFB4B5BA) else Color(0xFFC8BAA5)
    val accent = eu.kanade.presentation.components.MugiAccent.now
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)
            .border(1.dp, Color(0xFF3A3220), RoundedCornerShape(16.dp)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Layers, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Box(Modifier.width(8.dp))
            Text("Sort your library by type?", color = text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Text(
            "We'll make folders for your books and keep them sorted for you. You can rename or remove them any time.",
            color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { (name, n) ->
                Text("$name · $n", color = text, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(chip).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(Color(0x17FFFFFF))
                    .clickable(enabled = !busy, onClickLabel = "Set up folders") {
                        busy = true
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { MugiMetadata.setUpFolders() } }
                            offer = null
                            busy = false
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text(if (busy) "Setting up…" else "Set up folders", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(muted.copy(alpha = 0.15f))
                    .clickable(enabled = !busy, onClickLabel = "No thanks") {
                        MugiMetadata.declineSetup()
                        offer = null
                    },
                contentAlignment = Alignment.Center,
            ) { Text("No thanks", color = muted, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        }
    }
}
