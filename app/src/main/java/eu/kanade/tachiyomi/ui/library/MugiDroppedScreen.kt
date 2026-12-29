package eu.kanade.tachiyomi.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.components.mugiShownFavorite
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopBar
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.library.components.MugiDropUi
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.library.MugiDropped
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The books you dropped, by reason. Tapping one says why; the book itself opens only with "Open book". */
class MugiDroppedScreen : Screen() {
    @Composable
    override fun Content() {
        val nav = LocalNavigator.currentOrThrow
        val library by remember { Injekt.get<GetLibraryManga>().subscribe() }.collectAsState(null)
        @Suppress("UNUSED_VARIABLE") val changed = MugiDropped.version
        val books = library?.map { it.manga }?.filter { MugiDropped.isDropped(it) && mugiShownFavorite(it.id, true) }?.sortedByDescending { MugiDropped.of(it)?.at ?: 0L }
        val tags = books.orEmpty().flatMap { MugiDropped.of(it)?.tags.orEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        var picked by remember { mutableStateOf<String?>(null) }
        val tag = picked?.takeIf { p -> tags.any { it.key == p } }
        val shown = books?.filter { b -> tag == null || tag in MugiDropped.of(b)?.tags.orEmpty() }
        Column(Modifier.fillMaxSize().mugiIslandPage()) {
            MugiTopBar(
                title = "Dropped", line = books?.size?.takeIf { it > 0 }?.let { if (it == 1) "1 book" else "$it books" },
                left = MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back") { nav.pop() },
            )
            if (tags.isNotEmpty()) {
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    items(listOf<String?>(null) + tags.map { it.key }, key = { it ?: "all" }) { t ->
                        val on = t == tag
                        Box(
                            Modifier.heightIn(min = 38.dp).mugiPick(on, CircleShape, MugiScreenColors.Accent, MugiIslandLook.Chip)
                                .then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, CircleShape))
                                .clickable(role = Role.Tab) { picked = t }.semantics { selected = on }.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (t == null) "All" else "$t ${tags.first { it.key == t }.value}", color = if (on) MugiScreenColors.Accent else Color(0xFFF5F6F8), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            if (shown != null && shown.isEmpty()) {
                Text(
                    "Nothing dropped. Hold a book in your Library to drop it; your place is always kept.", color = Color(0xFFB4B5BA), fontSize = 15.sp, lineHeight = 21.sp,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyVerticalGrid(
                GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 130.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(shown.orEmpty(), key = { it.id }) { b ->
                    val mark = MugiDropped.of(b)
                    Column(Modifier.animateItem().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { MugiDropUi.open(b) { nav.push(MangaScreen(b.id)) } }) {
                        Box {
                            AsyncImage(
                                b.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)).background(MugiIslandLook.Surface),
                            )
                            mark?.tags?.firstOrNull()?.let {
                                Text(
                                    it, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(CircleShape).background(Color(0xD9000000)).padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(b.title, color = Color(0xFFF5F6F8), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        mark?.chapter?.let { Text("Stopped at $it", color = Color(0xFFB4B5BA), fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}
