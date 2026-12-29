package eu.kanade.presentation.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiPart
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTabs
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.WarningBanner
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.util.rememberRequestPackageInstallsPermissionState
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionScreenState
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionUiModel
import eu.kanade.tachiyomi.util.system.launchRequestPackageInstallsPermission
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.withToTop
import tachiyomi.presentation.core.i18n.stringResource

internal class MugiGetMoreActions(
    val back: () -> Unit,
    val side: (novels: Boolean) -> Unit,
    val search: (String?) -> Unit,
    val stores: () -> Unit,
    val paste: () -> Unit,
    val languages: () -> Unit,
    /** Null: not for this profile. */
    val adult: ((Boolean) -> Unit)?,
    val install: (Extension) -> Unit,
    val cancel: (Extension) -> Unit,
    val website: (Extension) -> Unit,
    /** Something you already have, found by searching. */
    val page: (Extension) -> Unit,
    val refresh: () -> Unit,
)

/**
 * Get more: everything in your stores you don't have yet, and where to add stores. The rows are the cards the app already
 * had (approved Dec 24); a look of its own was never picked.
 */
@Composable
internal fun MugiGetMorePage(state: ExtensionScreenState, novels: Boolean, sides: Boolean, adultOn: Boolean, actions: MugiGetMoreActions) {
    val context = LocalContext.current
    val searching = !state.searchQuery.isNullOrBlank()
    // what you have shows only when you search for it
    val groups = state.items.mapValues { (_, items) -> items.filter { !added(it.extension) || searching } }.filterValues { it.isNotEmpty() }
    val mayInstall = rememberRequestPackageInstallsPermissionState(initialValue = true)
    val list = rememberLazyListState().withToTop()

    Column(Modifier.fillMaxSize().mugiIslandPage()) {
        ExtTop("Get more", MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", actions.back), null)
        SearchField(state.searchQuery.orEmpty(), if (novels) "Search novel plugins" else "Search manga extensions") { actions.search(it.ifEmpty { null }) }
        if (sides) MugiTabs(listOf("Manga", "Novels"), if (novels) 1 else 0, { actions.side(it == 1) }, Modifier.padding(top = 10.dp))
        PullRefresh(refreshing = state.isRefreshing, enabled = !state.isLoading, onRefresh = actions.refresh) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = ExtIsland + 24.dp)) {
                if (!searching) {
                    item(key = "where") {
                        ExtGroup("Where they come from") {
                            ExtGoRow("Your stores", "See, add or remove them", first = true, onClick = actions.stores)
                            ExtGoRow("Paste a link", "Only from someone you trust", first = false, onClick = actions.paste)
                            ExtGoRow("Languages", "Which ones show here", first = false, onClick = actions.languages)
                            actions.adult?.let { ExtSwitchRow("Show 18+", "Changes when you open the app again", adultOn, first = false, onChange = it) }
                        }
                    }
                }
                if (!mayInstall && state.installer?.requiresSystemPermission == true && groups.values.any { g -> g.any { it.extension is Extension.Available } }) {
                    item(key = "permission") {
                        WarningBanner(textRes = MR.strings.ext_permission_install_apps_warning, modifier = Modifier.padding(top = 12.dp).clickable { context.launchRequestPackageInstallsPermission() })
                    }
                }
                when {
                    state.isLoading -> item(key = "wait") {
                        Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = ExtSoft) }
                    }
                    groups.isEmpty() && searching -> item(key = "none") { ExtNote("Nothing found", "Try another word, or add a store that has it.", "Your stores", actions.stores) }
                    groups.isEmpty() -> item(key = "empty") { ExtNote("Nothing to get yet", "Add a store and what it has shows up here.", "Your stores", actions.stores) }
                }
                groups.forEach { (header, items) ->
                    item(key = "h-${header.hashCode()}") {
                        MugiPart(
                            when (header) {
                                is ExtensionUiModel.Header.Text -> header.text
                                is ExtensionUiModel.Header.Resource -> stringResource(header.textRes)
                            },
                        )
                    }
                    items(items, key = { "${header.hashCode()}-${it.extension.pkgName}-${it.extension.versionCode}" }) { row ->
                        val tap: (Extension) -> Unit = { if (added(it)) actions.page(it) else actions.install(it) }
                        ExtensionItem(
                            modifier = Modifier.animateItem(), item = row, onClickItem = tap, onLongClickItem = tap, onClickItemCancel = actions.cancel,
                            onClickItemAction = tap, onClickItemSecondaryAction = { if (it is Extension.Installed) actions.page(it) else actions.website(it) },
                        )
                    }
                }
            }
        }
    }
}

private fun added(e: Extension) = when (e) {
    is Extension.Available -> false
    is Extension.JsPlugin -> e.isInstalled
    else -> true
}

@Composable
private fun SearchField(query: String, hint: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 13.dp).heightIn(min = 48.dp).clip(CircleShape).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, CircleShape).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = ExtSoft, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp)) {
            if (query.isEmpty()) Text(hint, color = ExtSoft, fontSize = 15.sp, maxLines = 1)
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true, textStyle = TextStyle(color = ExtWhite, fontSize = 15.sp), cursorBrush = SolidColor(MugiScreenColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }), modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = query.isNotEmpty(), onClickLabel = "Clear") { onChange("") }, contentAlignment = Alignment.Center) {
            if (query.isNotEmpty()) Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = ExtSoft, modifier = Modifier.size(20.dp))
        }
    }
}
