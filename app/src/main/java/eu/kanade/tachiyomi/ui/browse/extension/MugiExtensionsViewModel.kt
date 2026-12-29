package eu.kanade.tachiyomi.ui.browse.extension

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import eu.kanade.domain.extension.interactor.GetExtensionsByType
import eu.kanade.domain.source.interactor.ToggleIncognito
import eu.kanade.domain.source.interactor.ToggleSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.FenrirReadHealth
import eu.kanade.presentation.library.components.MugiExtensionUpdates
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.jsplugin.model.InstalledJsPlugin
import eu.kanade.tachiyomi.mugi.MugiProfileData
import eu.kanade.tachiyomi.mugi.MugiSafety
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.MugiDiscoverBooks
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mihon.core.viewmodel.StateViewModel
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One source of an extension (often one language of it). */
@Immutable
internal data class MugiExtSource(val id: Long, val name: String, val lang: String, val on: Boolean)

/** Something you added, manga extension or novel plugin alike. */
@Immutable
internal data class MugiExtItem(
    val key: String,
    /** For its icon, and for what only one of the two kinds can do. */
    val extension: Extension,
    /** Set for a novel plugin. */
    val plugin: InstalledJsPlugin?,
    val name: String,
    val novels: Boolean,
    val version: String,
    /** The version waiting in its store, "" when the store doesn't say, null when there's no update. */
    val update: String?,
    val sources: List<MugiExtSource>,
    val off: Boolean,
    /** A store of yours still has it (or it's your own), so it can be put back after Delete. */
    val comesBack: Boolean,
) {
    val ids: List<Long> get() = sources.map { it.id }
    val needsTrust: Boolean get() = extension is Extension.Untrusted
    val obsolete: Boolean get() = (extension as? Extension.Installed)?.isObsolete == true
    val kind: String get() = (if (novels) "Novels" else "Manga") + if (extension.isNsfw) " · Mature" else ""
}

/** The bar at the bottom: what just happened, and the way back. */
@Immutable
internal data class MugiExtBar(val id: Long, val text: String, val action: String? = null, val run: () -> Unit = {})

/** One for all of Extensions: Delete on an extension's page goes back to the list, and its Add back is there. */
internal object MugiExtBars {
    val now = MutableStateFlow<MugiExtBar?>(null)

    fun say(text: String, action: String? = null, run: () -> Unit = {}) {
        now.value = MugiExtBar(System.nanoTime(), text, action, run)
    }

    fun hide(id: Long) = now.update { if (it?.id == id) null else it }
}

@Immutable
internal data class MugiExtState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val items: List<MugiExtItem> = emptyList(),
    /** By [MugiExtItem.key]; from lists the app remembers, nothing is asked for them. */
    val covers: Map<String, List<MangaCover>> = emptyMap(),
) {
    val updates: List<MugiExtItem> get() = items.filter { it.update != null }
}

/** What Delete will do with this one. */
internal enum class MugiExtDelete {
    /** Android removes it and asks by itself: we don't ask and don't promise anything. */
    ANDROID,

    /** Gone at once, with Add back. */
    AT_ONCE,

    /** Gone for good: always asks first. */
    FOR_GOOD,
}

internal class MugiExtensionsViewModel(
    private val preferences: SourcePreferences = Injekt.get(),
    private val extensions: ExtensionManager = Injekt.get(),
    private val plugins: JsPluginManager = Injekt.get(),
    private val getExtensions: GetExtensionsByType = Injekt.get(),
    private val toggleSource: ToggleSource = Injekt.get(),
    private val toggleIncognito: ToggleIncognito = Injekt.get(),
) : StateViewModel<MugiExtState>(MugiExtState()) {

    private val app = Injekt.get<Application>()

    init {
        viewModelScope.launchIO {
            val list = combine(
                getExtensions.subscribe(),
                extensions.availableExtensionsFlow,
                plugins.availablePlugins,
                plugins.installedPlugins,
                preferences.disabledSources.changes(),
            ) { byType, inStores, pluginsInStores, mine, disabled ->
                val versions = inStores.associate { it.pkgName to it.versionName }
                val apks = (byType.updates + byType.installed).map { fromExtension(it, versions, disabled) }
                val js = if (MugiSafety.pluginsAllowed) {
                    val byId = pluginsInStores.associateBy { it.id }
                    mine.map { fromPlugin(it, byId[it.plugin.id]?.version, disabled) }
                } else {
                    emptyList()
                }
                val waiting = byType.untrusted.map { fromUntrusted(it) }
                (apks + js).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }) + waiting
            }
            combine(list, extensions.isInitialized, plugins.isInitialized) { items, a, b -> items to (a && b) }
                .collectLatest { (items, ready) -> mutableState.update { it.copy(items = items, loading = !ready && items.isEmpty()) } }
        }
        viewModelScope.launchIO {
            state.map { s -> s.items.associate { it.key to it.ids } }.distinctUntilChanged().collectLatest { ids ->
                val found = ids.mapValues { (_, sources) -> rememberedCovers(sources) }.filterValues { it.isNotEmpty() }
                mutableState.update { it.copy(covers = found) }
            }
        }
        // the stores were asked a moment ago (this page, or its own page): not again
        if (System.currentTimeMillis() - askedAt > ASK_AGAIN_MS) refresh(quiet = true)
    }

    // ------------------------------------------------------------------ the list

    private fun sourcesOf(list: List<Triple<Long, String, String>>, disabled: Set<String>) =
        list.map { (id, name, lang) -> MugiExtSource(id, name, lang, on = id.toString() !in disabled) }

    private fun fromExtension(e: Extension.Installed, versions: Map<String, String>, disabled: Set<String>): MugiExtItem {
        val sources = sourcesOf(e.sources.map { Triple(it.id, it.name, it.lang) }, disabled)
        return MugiExtItem(
            key = e.pkgName, extension = e, plugin = null, name = e.name, novels = e.isNovel, version = e.versionName,
            update = if (e.hasUpdate) versions[e.pkgName].orEmpty() else null,
            sources = sources, off = MugiExtensionRules.isOff(sources.map { it.id }, disabled), comesBack = e.pkgName in versions,
        )
    }

    private fun fromPlugin(p: InstalledJsPlugin, inStore: String?, disabled: Set<String>): MugiExtItem {
        val info = p.plugin
        val sources = sourcesOf(listOf(Triple(info.sourceId(), info.name, info.langCode())), disabled)
        // the same question Home's ⋯ asks, so both show the same number
        val hasUpdate = plugins.hasUpdate(p)
        return MugiExtItem(
            key = info.pkgName(),
            extension = Extension.JsPlugin(
                name = info.name, pkgName = info.pkgName(), versionName = p.installedVersion, versionCode = 0, libVersion = 0.0,
                lang = info.langCode(), isNsfw = false, isNovel = true,
                sources = sources.map { Extension.Available.Source(it.id, it.lang, it.name, info.site) },
                iconUrl = plugins.getIconUrl(info), repoUrl = p.repositoryUrl, isInstalled = true, hasUpdate = hasUpdate,
            ),
            plugin = p, name = info.name, novels = true, version = p.installedVersion, update = if (hasUpdate) inStore.orEmpty() else null,
            sources = sources, off = MugiExtensionRules.isOff(sources.map { it.id }, disabled),
            // its code is kept until you leave the bar, so a plugin can always come back
            comesBack = true,
        )
    }

    private fun fromUntrusted(e: Extension.Untrusted) = MugiExtItem(
        key = "untrusted-${e.pkgName}", extension = e, plugin = null, name = e.name, novels = e.isNovel, version = e.versionName,
        update = null, sources = emptyList(), off = false, comesBack = false,
    )

    /** The books Home had for one of these sources: what's on screen now, else what it remembered. Never asks the source. */
    private suspend fun rememberedCovers(ids: List<Long>): List<MangaCover> = withContext(Dispatchers.IO) {
        val saved = runCatching { app.getSharedPreferences(MugiProfileData.scopedName(HOME_LAST), Context.MODE_PRIVATE) }.getOrNull()
        val getManga = Injekt.get<GetManga>()
        for (id in ids) {
            for (latest in listOf(false, true)) {
                val key = MugiDiscoverBooks.key(id, latest)
                val books = (MugiDiscoverBooks.rows[key] as? MugiDiscoverBooks.Row.Books)?.books
                    ?: saved?.getString(key, null)?.split(",")?.mapNotNull { it.toLongOrNull() }.orEmpty().take(COVERS + 2)
                        .mapNotNull { book -> runCatching { getManga.await(book) }.getOrNull() }
                val covers = books.filter { !it.thumbnailUrl.isNullOrBlank() }.map { it.asMangaCover() }.take(COVERS)
                if (covers.isNotEmpty()) return@withContext covers
            }
        }
        emptyList()
    }

    fun refresh(quiet: Boolean = false) {
        viewModelScope.launchIO {
            if (!quiet) mutableState.update { it.copy(refreshing = true) }
            askedAt = System.currentTimeMillis()
            try {
                extensions.findAvailableExtensions()
                plugins.refreshAvailablePlugins(forceRefresh = true)
            } finally {
                mutableState.update { it.copy(refreshing = false) }
            }
        }
    }

    // ------------------------------------------------------------------ on and off

    fun turnOff(items: List<MugiExtItem>) {
        val on = items.filter { !it.off && it.sources.isNotEmpty() }
        if (on.isEmpty()) return
        on.forEach { item ->
            val ids = MugiExtensionRules.toTurnOff(item.ids, preferences.disabledSources.get())
            offPrefs()?.edit()?.putStringSet(item.key, ids.map { it.toString() }.toSet())?.apply()
            toggleSource.await(ids, false)
        }
        say(if (on.size == 1) "${on[0].name} is off" else "${on.size} are off", "Undo") { turnOn(on, tell = false) }
    }

    fun turnOn(items: List<MugiExtItem>, tell: Boolean = true) {
        items.forEach { item ->
            val before = offPrefs()?.getStringSet(item.key, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
            val ids = MugiExtensionRules.toTurnOn(item.ids, before)
            offPrefs()?.edit()?.remove(item.key)?.apply()
            toggleSource.await(ids, true)
            // also off the old "Not working" list, when it's on there
            FenrirReadHealth.turnedOff.value.filter { it.id in ids }.forEach { FenrirReadHealth.turnOn(it.id) }
        }
        if (tell && items.isNotEmpty()) say(if (items.size == 1) "${items[0].name} is on" else "${items.size} are on")
    }

    /** One language of it. */
    fun switchSource(id: Long, on: Boolean) = toggleSource.await(id, on)

    fun switchAll(item: MugiExtItem, on: Boolean) = toggleSource.await(item.ids, on)

    // ------------------------------------------------------------------ update

    fun update(items: List<MugiExtItem>) {
        val waiting = items.filter { it.update != null }
        MugiExtensionUpdates.updateAll(waiting.mapNotNull { it.extension as? Extension.Installed }, waiting.mapNotNull { it.plugin })
    }

    fun trust(item: MugiExtItem) {
        val e = item.extension as? Extension.Untrusted ?: return
        viewModelScope.launch { extensions.trust(e) }
    }

    // ------------------------------------------------------------------ delete and add back

    fun howDeleted(item: MugiExtItem): MugiExtDelete = when {
        item.plugin == null && app.isPackageInstalled(item.extension.pkgName) -> MugiExtDelete.ANDROID
        item.comesBack -> MugiExtDelete.AT_ONCE
        else -> MugiExtDelete.FOR_GOOD
    }

    fun delete(items: List<MugiExtItem>) {
        if (items.isEmpty()) return
        val how = items.associateWith { howDeleted(it) }
        work.launch {
            // Android's own question comes on top of the page, one for each
            how.filterValues { it == MugiExtDelete.ANDROID }.keys.forEach { item ->
                withContext(Dispatchers.Main) { extensions.uninstallExtension(item.extension) }
            }
            val ours = how.filterValues { it != MugiExtDelete.ANDROID }.keys.toList()
            val gone = ours.filter { item ->
                if (item.plugin != null) {
                    plugins.uninstallPlugin(item.plugin.plugin.id)
                } else {
                    runCatching { extensions.uninstallExtension(item.extension) }.isSuccess
                }
            }
            val failed = ours - gone.toSet()
            if (failed.isNotEmpty()) say("Couldn't delete ${failed.joinToString { it.name }}")
            if (gone.isEmpty()) return@launch
            val back = gone.filter { how[it] == MugiExtDelete.AT_ONCE }
            val text = if (gone.size == 1) "${gone[0].name} deleted" else "${gone.size} deleted"
            if (failed.isEmpty()) {
                if (back.isEmpty()) say(text) else say(text, "Add back") { addBack(back) }
            }
        }
    }

    private fun addBack(items: List<MugiExtItem>) {
        say(if (items.size == 1) "Adding ${items[0].name} back…" else "Adding ${items.size} back…")
        work.launch {
            val failed = items.filterNot { runCatching { addBackOne(it) }.getOrDefault(false) }
            if (failed.isEmpty()) {
                say(if (items.size == 1) "${items[0].name} is back" else "All ${items.size} are back")
            } else {
                say("Couldn't add ${failed.joinToString { it.name }} back", "Try again") { addBack(failed) }
            }
        }
    }

    private suspend fun addBackOne(item: MugiExtItem): Boolean {
        val p = item.plugin
        if (p != null) {
            if (p.repositoryUrl == JsPluginManager.CUSTOM_REPO || p.plugin.repositoryUrl == JsPluginManager.CUSTOM_REPO) {
                return plugins.installCustomPlugin(p.code).isSuccess
            }
            val fresh = plugins.availablePlugins.value.firstOrNull { it.id == p.plugin.id } ?: p.plugin
            val store = p.repositoryUrl.ifBlank { fresh.repositoryUrl.orEmpty() }
            // its store first; no answer there: the very copy that was deleted
            return (fresh.url.isNotBlank() && plugins.installPlugin(fresh, store)) || plugins.installPluginFromCode(p.plugin.id, p.code)
        }
        val inStore = extensions.availableExtensionsFlow.value.firstOrNull { it.pkgName == item.extension.pkgName } ?: return false
        val end = withTimeoutOrNull(180_000) {
            extensions.installExtension(inStore).first { it == InstallStep.Installed || it == InstallStep.Error }
        }
        if (end == null) extensions.cancelInstallUpdateExtension(inStore)
        return end == InstallStep.Installed
    }

    // ------------------------------------------------------------------ your books, cookies, history

    /**
     * Your books from it, or null when they may not be shown: the Library is kept closed. A book in the Private Library is
     * never in here, also not while it's open.
     */
    suspend fun booksFrom(ids: List<Long>): List<Manga>? = withContext(Dispatchers.IO) {
        if (Vault.readHidden()) return@withContext null
        val favorites = Injekt.get<GetFavorites>()
        val books = ids.flatMap { id -> favorites.subscribe(id).first() }.filter { it.favorite && !Vault.isPrivate(it.id) }.distinctBy { it.id }
        // closed while we were looking
        if (Vault.readHidden()) null else books.sortedBy { it.title.lowercase() }
    }

    fun siteOf(item: MugiExtItem): String? = item.plugin?.plugin?.site?.ifBlank { null }
        ?: (item.extension as? Extension.Installed)?.sources?.filterIsInstance<HttpSource>()?.firstNotNullOfOrNull { s ->
            runCatching { s.getHomeUrl() }.getOrNull()?.ifBlank { null } ?: s.baseUrl.ifBlank { null }
        }

    fun clearCookies(item: MugiExtItem) {
        val urls = item.plugin?.plugin?.site?.let { listOf(it) }
            ?: (item.extension as? Extension.Installed)?.sources?.filterIsInstance<HttpSource>()
                ?.flatMap { s -> listOfNotNull(s.baseUrl, runCatching { s.getHomeUrl() }.getOrNull()) }.orEmpty()
        val jar = Injekt.get<NetworkHelper>().cookieJar
        urls.distinct().mapNotNull { it.toHttpUrlOrNull() }.forEach { url -> runCatching { jar.remove(url) } }
        say("Its cookies are cleared")
    }

    val withoutHistory = preferences.incognitoExtensions.changes()

    fun readWithoutHistory(item: MugiExtItem, on: Boolean) = toggleIncognito.await(item.extension.pkgName, on)

    /** The source to open, see [MugiExtensionRules.toOpen]. */
    fun toOpen(item: MugiExtItem): Long? =
        MugiExtensionRules.toOpen(item.sources, { it.id }, { it.lang }, preferences.disabledSources.get(), preferences.enabledLanguages.get())?.id

    // ------------------------------------------------------------------ the bar

    private fun say(text: String, action: String? = null, run: () -> Unit = {}) = MugiExtBars.say(text, action, run)

    private fun offPrefs() = runCatching { app.getSharedPreferences(MugiProfileData.scopedName("mugi_ext_off"), Context.MODE_PRIVATE) }.getOrNull()

    companion object {
        /** As many covers as fit on a card, the last one running off its edge. */
        const val COVERS = 6
        private const val HOME_LAST = "mugi_home_last"
        private const val ASK_AGAIN_MS = 10 * 60_000L

        @Volatile private var askedAt = 0L

        /** Deleting and adding back go on when you leave the page. */
        private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
