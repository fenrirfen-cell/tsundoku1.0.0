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
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import mihon.domain.manga.model.toDomainManga
import uy.kohesive.injekt.api.get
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
            // PDF p.10 "Find book": check your pinned sources (≤ 3 at once), then the rest within the same ~5 s;
            // stop on a confident match, on expiry or when you leave. Uncertain hits are listed for review.
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var find by remember { mutableStateOf<MugiFindBook.State>(MugiFindBook.State.Checking) }
            LaunchedEffect(list) { find = MugiFindBook.run(list) }
            LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = 24.dp)) {
                item(key = "find-book") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(query, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        when (val f = find) {
                            MugiFindBook.State.Checking -> Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(18.dp), strokeWidth = 2.dp)
                                Text("Checking pinned sources…", style = MaterialTheme.typography.bodyMedium)
                            }
                            is MugiFindBook.State.Found -> {
                                Text("✓  ${f.sourceName}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { scope.launch { MugiFindBook.open(f)?.let { navigator.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(it)) } } },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                ) { Text("Open book") }
                                if (!f.pinned) Text("Found in other sources", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                            }
                            is MugiFindBook.State.Review -> {
                                Text("Possible matches — check before reading", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                                f.hits.forEach { h ->
                                    Text(
                                        "${h.title} · ${h.sourceName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                            scope.launch { MugiFindBook.open(h)?.let { navigator.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(it)) } }
                                        }.padding(vertical = 10.dp),
                                    )
                                }
                            }
                            is MugiFindBook.State.NoMatch -> Text(
                                if (f.unfinished) "No match · some sources didn't finish in time" else "No match in your sources",
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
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


/**
 * PDF p.10 Find book: one bounded check of your sources for a catalog-identified work. Pinned sources first (≤ 3 in
 * parallel), then other manga sources in parallel batches, all inside one ~5 s budget. A title equal (normalized) to
 * one of the work's names is confident; anything else is only offered for review.
 */
object MugiFindBook {
    data class Hit(val title: String, val sourceName: String, val sourceId: Long, val manga: eu.kanade.tachiyomi.source.model.SManga, val pinned: Boolean)

    sealed interface State {
        data object Checking : State
        data class Found(val title: String, val sourceName: String, val sourceId: Long, val manga: eu.kanade.tachiyomi.source.model.SManga, val pinned: Boolean) : State
        data class Review(val hits: List<Hit>) : State
        data class NoMatch(val unfinished: Boolean) : State
    }

    /** Pure (unit-tested). */
    fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    fun confident(title: String, names: List<String>): Boolean = names.any { norm(it).isNotEmpty() && norm(it) == norm(title) }

    suspend fun run(names: List<String>, budgetMs: Long = 5_000): State = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val sm = uy.kohesive.injekt.Injekt.get<tachiyomi.domain.source.service.SourceManager>()
        val prefs = uy.kohesive.injekt.Injekt.get<eu.kanade.domain.source.service.SourcePreferences>()
        val pinnedIds = prefs.pinnedSources.get().mapNotNull { it.toLongOrNull() }.toSet()
        val all = sm.getOnlineSources().filterIsInstance<eu.kanade.tachiyomi.source.CatalogueSource>()
        val pinned = all.filter { it.id in pinnedIds }.take(3)
        val rest = all.filter { it.id !in pinnedIds }
        val q = names.firstOrNull().orEmpty()
        val hits = java.util.concurrent.ConcurrentLinkedQueue<Hit>()
        var finished = false
        suspend fun check(batch: List<eu.kanade.tachiyomi.source.CatalogueSource>, isPinned: Boolean): Hit? = kotlinx.coroutines.coroutineScope {
            val jobs = batch.map { src ->
                async {
                    runCatching { eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass.bypassing(tachiyomi.data.source.FirstPages.hostOf(src)) { src.getSearchManga(1, q, src.getFilterList()) } }.getOrNull()?.mangas.orEmpty().take(8).map { m ->
                        Hit(m.title, src.name, src.id, m, isPinned)
                    }.onEach { hits += it }.firstOrNull { confident(it.title, names) }
                }
            }
            var found: Hit? = null
            for (j in jobs) { found = found ?: j.await() }
            found
        }
        val result = kotlinx.coroutines.withTimeoutOrNull(budgetMs) {
            check(pinned, true)?.let { return@withTimeoutOrNull it }
            for (batch in rest.chunked(4)) check(batch, false)?.let { return@withTimeoutOrNull it }
            finished = true
            null
        }
        val unfinished = result == null && !finished
        when {
            result != null -> State.Found(result.title, result.sourceName, result.sourceId, result.manga, result.pinned)
            hits.isNotEmpty() -> State.Review(hits.toList().distinctBy { it.sourceId to it.title }.take(6))
            else -> State.NoMatch(unfinished = unfinished)
        }
    }

    private suspend fun toLocal(m: eu.kanade.tachiyomi.source.model.SManga, sourceId: Long): Long? = runCatching {
        val net = uy.kohesive.injekt.Injekt.get<tachiyomi.domain.manga.interactor.NetworkToLocalManga>()
        net(m.toDomainManga(sourceId)).id
    }.getOrNull()

    suspend fun open(f: State.Found): Long? = toLocal(f.manga, f.sourceId)
    suspend fun open(h: Hit): Long? = toLocal(h.manga, h.sourceId)
}
