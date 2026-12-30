package eu.kanade.presentation.browse

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import tachiyomi.presentation.core.components.MugiSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.LoadResult
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.CatalogueSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/**
 * Experimental (owner Dec 19): when a search finds nothing in your sources, look through the extensions in your repos
 * that you haven't installed. Each one is downloaded into a hidden cache (kept, so later searches skip the download),
 * loaded for a moment with the same checks as a real install, searched, and let go. Nothing is installed unless you
 * tap Install. 8 at a time, ~8 s per source, results shown as they arrive.
 */
object MugiUninstalledSearch {
    data class Hit(val ext: Extension.Available, val sourceName: String, val titles: List<String>)
    data class State(
        val query: String = "",
        val running: Boolean = false,
        val done: Int = 0,
        val total: Int = 0,
        val hits: List<Hit> = emptyList(),
        val noAnswer: Int = 0,
        val finished: Boolean = false,
        val installing: Set<String> = emptySet(),
        val installed: Set<String> = emptySet(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private const val MAX_EXTENSIONS = 60
    private const val PARALLEL = 8
    private const val SEARCH_MS = 8_000L
    private const val DOWNLOAD_MS = 20_000L

    private fun prefs(context: Context) = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_uninstalled_search"), Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("on", false)
    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("on", on).apply()
        this.on.value = on
    }

    /** The same switch, for pages that follow it. */
    val on by lazy { androidx.compose.runtime.mutableStateOf(runCatching { enabled(Injekt.get<android.app.Application>()) }.getOrDefault(false)) }

    fun cancel() { job?.cancel(); _state.update { it.copy(running = false, finished = true) } }

    /** [novels]: true = novel extensions, false = manga, null = both. */
    fun start(context: Context, query: String, novels: Boolean?) {
        job?.cancel()
        val app = context.applicationContext
        _state.value = State(query = query, running = true)
        job = scope.launch {
            val manager = Injekt.get<ExtensionManager>()
            val installedPkgs = manager.installedExtensionsFlow.value.map { it.pkgName }.toSet() +
                manager.untrustedExtensionsFlow.value.map { it.pkgName }.toSet()
            val langs = runCatching { Injekt.get<SourcePreferences>().enabledLanguages.get() }.getOrDefault(emptySet())
            var available = manager.availableExtensionsFlow.value
            if (available.isEmpty()) {
                runCatching { manager.findAvailableExtensions() }
                available = withTimeoutOrNull(15_000) { manager.availableExtensionsFlow.first { it.isNotEmpty() } } ?: emptyList()
            }
            val candidates = available
                .filter { it.pkgName !in installedPkgs }
                .filter { novels == null || it.isNovel == novels }
                .filter { langs.isEmpty() || it.lang == "all" || it.lang in langs || it.sources.any { s -> s.lang in langs } }
                .sortedByDescending { it.lang == "all" || it.lang == "en" }
                .take(MAX_EXTENSIONS)
            _state.update { it.copy(total = candidates.size) }
            val names = (listOf(query) + altTitles(query)).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { norm(it) }.take(3)
            val cache = File(app.cacheDir, "uninstalled_exts").apply { mkdirs() }
            // keep the cache tidy: files not used for 30 days go
            cache.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 30L * 24 * 3600 * 1000 }?.forEach { it.delete() }
            val gate = Semaphore(PARALLEL)
            candidates.map { ext ->
                async {
                    gate.withPermit {
                        val hit = try { searchOne(app, cache, ext, names) } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
                        _state.update { s ->
                            s.copy(
                                done = s.done + 1,
                                hits = if (hit != null) s.hits + hit else s.hits,
                            )
                        }
                    }
                }
            }.awaitAll()
            _state.update { it.copy(running = false, finished = true) }
        }
    }

    private suspend fun searchOne(context: Context, cache: File, ext: Extension.Available, names: List<String>): Hit? {
        val apk = File(cache, "${ext.pkgName}-${ext.versionCode}.apk")
        if (!apk.isFile || apk.length() == 0L) {
            cache.listFiles()?.filter { it.name.startsWith("${ext.pkgName}-") }?.forEach { it.delete() }
            val ok = withTimeoutOrNull(DOWNLOAD_MS) { download(ext.apkUrl, apk) } ?: false
            if (!ok) { apk.delete(); return null }
        } else {
            apk.setLastModified(System.currentTimeMillis())
        }
        val loaded = ExtensionLoader.loadTemporary(context, apk) as? LoadResult.Success ?: return null
        for (source in loaded.extension.sources) {
            val catalogue = source as? CatalogueSource ?: continue
            for (name in names) {
                val found = withTimeoutOrNull(SEARCH_MS) {
                    runCatching { catalogue.getSearchManga(1, name, catalogue.getFilterList()).mangas }.getOrNull()
                }.orEmpty()
                val matches = found.map { it.title }.filter { matchesTitle(it, names) }.distinct().take(4)
                if (matches.isNotEmpty()) return Hit(ext, catalogue.name, matches)
            }
        }
        return null
    }

    private fun download(url: String, to: File): Boolean {
        val client = Injekt.get<NetworkHelper>().client
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return false
            val body = r.body ?: return false
            val tmp = File(to.parentFile, to.name + ".part")
            tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            return tmp.renameTo(to)
        }
    }

    /** The other names a title goes by (AniList English / romanized / native), so a source listing it differently still matches. */
    suspend fun altTitles(query: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val q = "query(\$s:String){Page(perPage:1){media(search:\$s,type:MANGA){title{romaji english native} synonyms}}}"
            val root = eu.kanade.presentation.more.MugiDiscovery.post(q, buildJsonObject { put("s", JsonPrimitive(query)) }) ?: return@runCatching emptyList()
            val media = ((((root["data"] as? JsonObject)?.get("Page") as? JsonObject)?.get("media") as? JsonArray)?.firstOrNull() as? JsonObject)
                ?: return@runCatching emptyList()
            val title = media["title"] as? JsonObject
            listOfNotNull(
                (title?.get("english") as? JsonPrimitive)?.takeIf { it.isString }?.content,
                (title?.get("romaji") as? JsonPrimitive)?.takeIf { it.isString }?.content,
            ) + ((media["synonyms"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                .filter { it.all { c -> c.code < 0x2E80 } }.take(2))
        }.getOrDefault(emptyList())
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Loose title match: one contains the other, or most of the words are shared. */
    fun matchesTitle(found: String, names: List<String>): Boolean {
        val f = norm(found)
        if (f.isEmpty()) return false
        return names.any { n ->
            val q = norm(n)
            if (q.isEmpty()) return@any false
            if (f.contains(q) || q.contains(f)) return@any true
            val qw = q.split(" ").filter { it.length > 1 }.toSet()
            val fw = f.split(" ").toSet()
            qw.isNotEmpty() && qw.count { it in fw } >= (qw.size * 0.7).coerceAtLeast(1.0)
        }
    }

    fun install(ext: Extension.Available) {
        _state.update { it.copy(installing = it.installing + ext.pkgName) }
        scope.launch {
            runCatching { Injekt.get<ExtensionManager>().installExtension(ext).collect { } }
            _state.update { it.copy(installing = it.installing - ext.pkgName, installed = it.installed + ext.pkgName) }
        }
    }
}

/** The section under a global search: turn it on, run it, see what the uninstalled sources have. */
@Composable
fun MugiUninstalledSearchSection(query: String, novels: Boolean?, searchDone: Boolean) {
    if (query.isBlank()) return
    val context = LocalContext.current
    var on by remember { mutableStateOf(MugiUninstalledSearch.enabled(context)) }
    val st by MugiUninstalledSearch.state.collectAsState()
    val mine = st.query == query
    val text = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp)).border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Search sources you haven't installed", color = text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Experimental · checks the extensions in your repos without installing them", color = muted, fontSize = 12.sp)
            }
            Switch(checked = on, onCheckedChange = { on = it; MugiUninstalledSearch.setEnabled(context, it); if (!it) MugiUninstalledSearch.cancel() })
        }
        if (!on) return@Column
        when {
            mine && st.running -> {
                Text("Searching ${st.done} of ${st.total}…", color = muted, fontSize = 13.sp)
                LinearProgressIndicator(progress = { if (st.total == 0) 0f else st.done / st.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { MugiUninstalledSearch.cancel() }) { Text("Stop") }
            }
            mine && st.finished -> Text(
                if (st.hits.isEmpty()) "None of the ${st.total} uninstalled sources had it." else "Found on ${st.hits.size} of ${st.total} uninstalled sources.",
                color = muted, fontSize = 13.sp,
            )
            else -> TextButton(
                onClick = { MugiUninstalledSearch.start(context, query, novels) },
                enabled = searchDone,
            ) { Text(if (searchDone) "Search them for “$query”" else "Wait for this search to finish…") }
        }
        if (mine) st.hits.forEach { hit ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp))
                    .border(1.dp, muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${hit.sourceName} · not installed", color = text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hit.titles.joinToString(" · "), color = muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val pkg = hit.ext.pkgName
                when {
                    pkg in st.installed -> Text("Installed · search again", color = accent, fontSize = 12.sp)
                    pkg in st.installing -> Text("Installing…", color = muted, fontSize = 12.sp)
                    else -> Text(
                        "Install", color = accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { MugiUninstalledSearch.install(hit.ext) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
