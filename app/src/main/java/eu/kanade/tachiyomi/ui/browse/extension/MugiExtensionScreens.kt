package eu.kanade.tachiyomi.ui.browse.extension

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.FenrirReadAddSheet
import eu.kanade.presentation.browse.MugiExtensionBooks
import eu.kanade.presentation.browse.MugiExtensionPage
import eu.kanade.presentation.browse.MugiExtensionPageNav
import eu.kanade.presentation.browse.MugiExtensionsNav
import eu.kanade.presentation.browse.MugiExtensionsPage
import eu.kanade.presentation.browse.MugiGetMoreActions
import eu.kanade.presentation.browse.MugiGetMorePage
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.library.components.MugiRecentSources
import eu.kanade.presentation.more.settings.screen.browse.ExtensionStoresScreen
import eu.kanade.presentation.util.OpenWhileClosed
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.mugi.MugiSafety
import eu.kanade.tachiyomi.ui.browse.extension.details.SourcePreferencesScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.webview.WebViewScreen
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Extensions on a page of its own (Home's ⋯ > Extensions, the update notice, Settings). Shown by MugiSourcesScreen. */
@Composable
internal fun MugiExtensionsAlone(navigateUp: () -> Unit) {
    val vm = viewModel<MugiExtensionsViewModel>()
    MugiExtensionsPage(vm, mugiExtensionsNav(vm, LocalNavigator.currentOrThrow, navigateUp), alone = true)
}

/** The same list inside the Sources page's Extensions tab: one side of it, found with that page's search. */
@Composable
internal fun MugiExtensionsInTab(novels: Boolean, query: String?) {
    val vm = viewModel<MugiExtensionsViewModel>()
    MugiExtensionsPage(vm, mugiExtensionsNav(vm, LocalNavigator.currentOrThrow) {}, alone = false, novels = novels, query = query)
}

private fun openSource(navigator: Navigator, id: Long) {
    MugiRecentSources.opened(id)
    navigator.push(BrowseSourceScreen(id, GetRemoteManga.QUERY_POPULAR))
}

private fun mugiExtensionsNav(vm: MugiExtensionsViewModel, navigator: Navigator, back: () -> Unit) = MugiExtensionsNav(
    back = back,
    getMore = { navigator.push(MugiGetMoreScreen()) },
    page = { navigator.push(MugiExtensionScreen(it.key)) },
    source = { item -> vm.toOpen(item)?.let { openSource(navigator, it) } },
    // several languages have settings each: its page lists them
    settings = { item -> navigator.push(item.ids.singleOrNull()?.let { SourcePreferencesScreen(it) } ?: MugiExtensionScreen(item.key)) },
)

/** An extension's or novel plugin's own page. [pkgName] is the same name both managers use. */
internal class MugiExtensionScreen(private val pkgName: String) : Screen(), OpenWhileClosed {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = viewModel<MugiExtensionsViewModel>()
        val state by vm.state.collectAsState()
        val item = state.items.firstOrNull { it.key == pkgName }
        // deleted, here or by Android: back to where you came from
        LaunchedEffect(item == null, state.loading) {
            if (item != null || state.loading) return@LaunchedEffect
            delay(400)
            if (navigator.lastItem == this@MugiExtensionScreen) navigator.pop()
        }
        if (item == null) {
            Box(Modifier.fillMaxSize().mugiIslandPage())
            return
        }
        MugiExtensionPage(
            vm, item,
            MugiExtensionPageNav(
                back = { navigator.pop() },
                source = { openSource(navigator, it) },
                settings = { navigator.push(SourcePreferencesScreen(it)) },
                book = { navigator.push(MangaScreen(it)) },
                allBooks = { navigator.push(MugiExtensionBooksScreen(pkgName)) },
                website = { url, name, id -> navigator.push(WebViewScreen(url = url, initialTitle = name, sourceId = id)) },
            ),
        )
    }
}

/** All your books from one extension. */
internal class MugiExtensionBooksScreen(private val pkgName: String) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = viewModel<MugiExtensionsViewModel>()
        val state by vm.state.collectAsState()
        val item = state.items.firstOrNull { it.key == pkgName }
        if (item == null) {
            Box(Modifier.fillMaxSize().mugiIslandPage())
            return
        }
        MugiExtensionBooks(vm, item, onBack = { navigator.pop() }) { navigator.push(MangaScreen(it)) }
    }
}

/** The + on Extensions: what your stores have, stores, a pasted link, languages and 18+. */
internal class MugiGetMoreScreen : Screen(), OpenWhileClosed {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val hideManga by remember { Injekt.get<BasePreferences>() }.hideMangaUi.collectAsState()
        val preferences = remember { Injekt.get<SourcePreferences>() }
        val adultOn by preferences.showNsfwSource.collectAsState()
        var picked by rememberSaveable { mutableStateOf(MugiRecentSources.novels.value) }
        val novels = picked || hideManga
        var pasting by remember { mutableStateOf(false) }

        val manga = viewModel<ExtensionsViewModel>()
        val novel = viewModel<NovelExtensionsViewModel>()
        val mangaState by manga.state.collectAsState()
        val novelState by novel.state.collectAsState()

        fun website(e: Extension) {
            val source = when (e) {
                is Extension.Available -> e.sources.firstOrNull()
                is Extension.JsPlugin -> e.sources.firstOrNull()
                else -> null
            } ?: return
            navigator.push(WebViewScreen(url = source.baseUrl, initialTitle = source.name, sourceId = source.id))
        }

        // the same question the setting in Settings asks
        val adult: (Boolean) -> Unit = { on ->
            scope.launch {
                val ok = (context as? FragmentActivity)?.authenticate(title = "Show 18+") ?: false
                if (ok) preferences.showNsfwSource.set(on)
            }
        }

        MugiGetMorePage(
            state = if (novels) novelState else mangaState, novels = novels, sides = !hideManga, adultOn = adultOn,
            actions = MugiGetMoreActions(
                back = { navigator.pop() },
                side = { picked = it },
                // the words stay when you switch sides
                search = { manga.search(it); novel.search(it) },
                stores = { navigator.push(if (novels) NovelExtensionReposScreen() else ExtensionStoresScreen()) },
                paste = { pasting = true },
                languages = { navigator.push(ExtensionFilterScreen()) },
                adult = adult.takeIf { MugiSafety.adultAllowed },
                install = { e ->
                    when (e) {
                        is Extension.JsPlugin -> novel.installJsPlugin(e)
                        is Extension.Available -> if (novels) novel.installExtension(e) else manga.installExtension(e)
                        else -> Unit
                    }
                },
                cancel = { if (novels) novel.cancelInstallUpdateExtension(it) else manga.cancelInstallUpdateExtension(it) },
                website = { website(it) },
                page = { e -> if (e !is Extension.Untrusted) navigator.push(MugiExtensionScreen(e.pkgName)) },
                refresh = { if (novels) novel.findAvailableExtensions() else manga.findAvailableExtensions() },
            ),
        )
        if (pasting) FenrirReadAddSheet(novelSide = novels, onDismiss = { pasting = false })
    }
}
