package eu.kanade.presentation.browse

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiSourceShelves
import tachiyomi.presentation.core.components.withToTop

/**
 * A source opens on its own Home (owner-approved pictures, Dec 28): the rows its website has, big cards first, then what's
 * new, then covers. A site that can't be read gets its rows from its own lists and genres.
 */
@Composable
internal fun MugiSourceHome(
    source: CatalogueSource,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: MugiShelfActions,
    onShelves: (List<MugiShelf>) -> Unit,
    onAll: (shelf: MugiShelf, genre: String?) -> Unit,
) {
    LaunchedEffect(source.id, eu.kanade.tachiyomi.ui.browse.MugiDiscoverBooks.round.intValue) { MugiSourceShelves.load(source) }
    val shelves = MugiSourceShelves.pages[source.id]
    val genres = MugiSourceShelves.genres[source.id].orEmpty()
    val novel = source.isNovelSource()
    var picked by rememberSaveable(source.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(shelves) { if (shelves != null) onShelves(shelves) }
    val glass = eu.kanade.presentation.components.LocalMugiGlass.current
    MugiPageColors(glass, shelves)
    if (!glass) MugiHomeGlow.Of(shelves?.firstOrNull { !it.books.isNullOrEmpty() }?.books)
    // the rows stop under the tabs: the light behind the top has to stay free
    LazyColumn(
        state = listState.withToTop(),
        modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()),
        contentPadding = PaddingValues(bottom = maxOf(contentPadding.calculateBottomPadding() + 24.dp, 140.dp)),
    ) {
        if (shelves == null) {
            // the first time, until the page is read
            item(key = "wait") { MugiShelfRow(MugiShelf("Popular", MugiRowPlan.Kind.POPULAR, MugiRowPlan.Look.BIG, null, false), novel, actions) {} }
            item(key = "wait2") { MugiShelfRow(MugiShelf("Latest updates", MugiRowPlan.Kind.LATEST, MugiRowPlan.Look.COVERS, null, false), novel, actions) {} }
        } else {
            items(shelves, key = { it.name }, contentType = { it.look }) { shelf ->
                if (shelf.look == MugiRowPlan.Look.GENRES) {
                    val genre = picked?.takeIf { it in genres } ?: genres.firstOrNull()
                    if (genre != null) {
                        MugiGenreShelf(shelf.name, genres, genre, { listOf(source.id) }, novel, actions, { picked = it }) { onAll(shelf, genre) }
                    }
                } else {
                    MugiShelfRow(shelf, novel, actions) { onAll(shelf, null) }
                }
            }
        }
    }
}
