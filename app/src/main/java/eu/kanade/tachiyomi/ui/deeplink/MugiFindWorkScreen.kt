package eu.kanade.tachiyomi.ui.deeplink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.MugiCatalogs
import eu.kanade.presentation.more.MugiTitleQueries
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.presentation.core.components.material.Scaffold

/**
 * A work identified in a catalog (AniList id) but not in your Library: search your sources by each of its names
 * (English, romanized, original, alternates, shortened long titles) instead of one translated title. Results come from
 * your sources and are never shown as verified matches — open one and check it. Back returns where you came from.
 */
class MugiFindWorkScreen(
    private val query: String,
    private val aniListId: Long?,
    private val filter: String?,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        var names by remember { mutableStateOf<List<String>?>(null) }
        var catalogOk by remember { mutableStateOf(true) }
        LaunchedEffect(aniListId) {
            val hit = aniListId?.let { id ->
                runCatching { withContext(Dispatchers.IO) { MugiCatalogs.anilist(null, id = id, novel = null) } }.getOrNull()
            }
            catalogOk = hit?.ok == true
            names = listOf(query) + hit?.hits?.firstOrNull { it.id.toLong() == aniListId }?.names.orEmpty()
        }
        Scaffold(topBar = { sb -> AppBar(title = "Find this work in your sources", navigateUp = navigator::pop, scrollBehavior = sb) }) { padding ->
            val list = names
            if (list == null) {
                Row(Modifier.fillMaxWidth().padding(padding).padding(24.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) { CircularProgressIndicator() }
                return@Scaffold
            }
            val queries = MugiTitleQueries.queries(list)
            LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = 24.dp)) {
                item {
                    Text(
                        "It isn't in your Library. Sources list works under different names, so search by each of them. " +
                            "Results come from your sources and aren't verified matches — open one and check the title, author and chapters.",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (!catalogOk && aniListId != null) Text(
                        "The catalog couldn't be reached, so only the title you came with is listed.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                items(queries, key = { it.text }) { q ->
                    Column(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Search sources for ${q.text}") {
                            navigator.push(GlobalSearchScreen(q.text, filter))
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(q.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(q.label + " · search sources", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
