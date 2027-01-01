package eu.kanade.presentation.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Book page Story tab (owner's Book-page handoff, Dec 15): ONE illustrated card — Story Memory "Through Chapter N"
 * (capped at the last COMPLETED chapter, so the recap never passes what you've read) with Open recap, and, only for a
 * confident match, the anime adaptation's own portrait poster + title with Open in Cinema. The adaptation comes from
 * the Reading Atlas cache only (no new lookups), so Reading Atlas's default-off behaviour is unchanged.
 */
object MugiBookStory {
    /** Pure (unit-tested): the last completed chapter number in reading order, or null when nothing is finished. */
    fun recapCutoff(chapters: List<Chapter>): Double? {
        val read = chapters.filter { it.read && it.chapterNumber >= 0 }
        // r736 handoff: never past where you are reading now — a chapter still in progress caps it below that chapter
        // (chapters marked read further ahead don't move the recap past your saved place)
        val inProgress = chapters.filter { !it.read && it.lastPageRead > 0 && it.chapterNumber >= 0 }.minOfOrNull { it.chapterNumber }
        return read.filter { inProgress == null || it.chapterNumber < inProgress }.maxOfOrNull { it.chapterNumber }
    }

    fun label(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

    val trusted = setOf(
        eu.kanade.presentation.more.MugiBookIdentity.Status.LINKED,
        eu.kanade.presentation.more.MugiBookIdentity.Status.VERIFIED,
        eu.kanade.presentation.more.MugiBookIdentity.Status.STRONG,
    )

    data class Adaptation(val aniListId: Int, val malId: Int?, val title: String, val cover: String?, val movie: Boolean)
}

@Composable
internal fun MugiStoryTab(manga: Manga, progressKey: Any? = null, animeShown: Boolean = false) {
    val context = LocalContext.current
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    var bookAniList by remember(manga.id) { mutableStateOf(0) }
    val onOpenRecap = { navigator?.push(eu.kanade.presentation.more.MugiStoryMemoryScreen(manga.id, bookAniList, manga.title)); Unit }
    var cutoff by remember(manga.id) { mutableStateOf<Double?>(null) }
    var adaptation by remember(manga.id) { mutableStateOf<MugiBookStory.Adaptation?>(null) }
    // re-read when reading progress changes (Back from the reader, chapters marked read)
    LaunchedEffect(manga.id, progressKey) {
        cutoff = withContext(Dispatchers.IO) {
            runCatching { MugiBookStory.recapCutoff(Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id)) }.getOrNull()
        }
        adaptation = withContext(Dispatchers.IO) {
            runCatching {
                val book = eu.kanade.presentation.more.MugiReadingAtlasScreen().load(context, cacheOnly = true).books
                    .firstOrNull { it.mangaId == manga.id && it.trusted }
                if (book != null) bookAniList = book.aniListId
                book?.works?.firstOrNull { it.anime && it.relation == "Adaptation" }?.let {
                    MugiBookStory.Adaptation(it.id, it.malId, it.title, it.cover, it.format == "Movie")
                }
                // Reading Atlas off (default): a book already identified with confidence (tracker, confirmed, strong
                // match) still gets its adaptation from AniList relations — never for suggested / unsure matches
                    ?: eu.kanade.presentation.more.MugiBookIdentity.matches(context)
                        .firstOrNull { it.mangaId == manga.id && it.status in MugiBookStory.trusted && it.aniListId != null }
                        ?.let { m ->
                            bookAniList = m.aniListId!!
                            eu.kanade.presentation.more.MugiCatalogs.anilistAdaptation(m.aniListId.toLong())
                        }?.let { MugiBookStory.Adaptation(it.id, it.idMal, it.title, it.cover, it.movie) }
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(shape)
            .background(MugiBook.Card).border(1.dp, Color(0x40FF5C63), shape),
    ) {
        Box(Modifier.fillMaxWidth().height(200.dp)) {
            // the book's own art as the card's illustration (darkened toward the text)
            AsyncImage(manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xF0131315), Color(0xB3131315), Color(0x33131315)))))
            Column(Modifier.align(Alignment.CenterStart).padding(16.dp)) {
                Text("Story Memory", color = Color(0xFFF4F4F5), fontSize = 26.sp, fontFamily = MugiBook.Heading ?: androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                Text(
                    cutoff?.let { "Through Chapter ${MugiBookStory.label(it)}" } ?: "Nothing finished yet",
                    color = Color(0xFFF4F4F5), fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                if (cutoff != null) Text(
                    "Open recap ›", color = Color(0xFF15171C), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF1E9DA))
                        .clickable(role = Role.Button, onClickLabel = "Open recap", onClick = onOpenRecap)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
        // the glass page has the anime beside the cover already
        adaptation?.takeIf { !animeShown }?.let { a ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(MugiBook.Border))
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1F1F21))) {
                    if (a.cover != null) AsyncImage(a.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Anime adaptation", color = MugiBook.Muted, fontSize = 12.sp)
                    Text(a.title, color = MugiBook.Text, fontSize = 18.sp, fontFamily = MugiBook.Heading ?: androidx.compose.ui.text.font.FontFamily.Serif, maxLines = 2)
                }
                Text(
                    "Open in Cinema ›", color = eu.kanade.presentation.components.MugiAccent.now, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Open ${a.title} in Cinema") {
                        val act = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
                        if (act != null) eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle?.invoke(act, a.aniListId, a.malId, a.movie, a.title, a.cover)
                    }.padding(8.dp),
                )
            }
        }
    }
}
