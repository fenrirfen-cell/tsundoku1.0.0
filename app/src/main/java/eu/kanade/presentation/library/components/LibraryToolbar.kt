package eu.kanade.presentation.library.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.SearchToolbar
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun LibraryToolbar(
    hasActiveFilters: Boolean,
    selectedCount: Int,
    title: LibraryToolbarTitle,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomManga: () -> Unit,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    onSearch: (String) -> Unit,
    onSearchClear: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    onClickMassImport: (() -> Unit)? = null,
    onClickImportEpub: (() -> Unit)? = null,
    onClickFindDuplicates: (() -> Unit)? = null,
    onClickCategoryActions: (() -> Unit)? = null,
) = when {
    selectedCount > 0 -> LibrarySelectionToolbar(
        selectedCount = selectedCount,
        onClickUnselectAll = onClickUnselectAll,
        onClickSelectAll = onClickSelectAll,
        onClickInvertSelection = onClickInvertSelection,
    )
    else -> LibraryRegularToolbar(
        title = title,
        hasFilters = hasActiveFilters,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        onSearch = onSearch,
        onSearchClear = onSearchClear,
        onClickFilter = onClickFilter,
        onClickRefresh = onClickRefresh,
        onClickGlobalUpdate = onClickGlobalUpdate,
        onClickOpenRandomManga = onClickOpenRandomManga,
        scrollBehavior = scrollBehavior,
        onClickMassImport = onClickMassImport,
        onClickImportEpub = onClickImportEpub,
        onClickFindDuplicates = onClickFindDuplicates,
        onClickCategoryActions = onClickCategoryActions,
    )
}

@Composable
private fun LibraryRegularToolbar(
    title: LibraryToolbarTitle,
    hasFilters: Boolean,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    onSearch: (String) -> Unit,
    onSearchClear: () -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomManga: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    onClickMassImport: (() -> Unit)? = null,
    onClickImportEpub: (() -> Unit)? = null,
    onClickFindDuplicates: (() -> Unit)? = null,
    onClickCategoryActions: (() -> Unit)? = null,
) {
    // Fenrir: no "Library" title row. Its buttons move into the FENRIR READ ▾ menu at the top;
    // the search bar still shows here while searching.
    if (eu.kanade.tachiyomi.EmbeddedHost.isFenrirStyle) {
        val entry = androidx.compose.runtime.remember { eu.kanade.presentation.components.FenrirReadMenu.Entry() }
        val reload = "Reload library"
        entry.search = { onSearchQueryChange("") }
        entry.forYou = { FenrirReadForYou.show() }
        entry.filter = onClickFilter
        entry.hasFilters = hasFilters
        entry.random = onClickOpenRandomManga
        entry.checkNew = onClickGlobalUpdate
        entry.more = buildList {
            add(reload to onClickRefresh)
            onClickImportEpub?.let { add("Import EPUB" to it) }
            onClickMassImport?.let { add("Mass import" to it) }
            onClickFindDuplicates?.let { add("Find duplicates" to it) }
            onClickCategoryActions?.let { add("Clear this category" to it) }
        }
        androidx.compose.runtime.DisposableEffect(entry) {
            eu.kanade.presentation.components.FenrirReadMenu.register(entry)
            onDispose { eu.kanade.presentation.components.FenrirReadMenu.unregister(entry) }
        }
        if (searchQuery == null) return
    }
    val pillAlpha = if (isSystemInDarkTheme()) 0.12f else 0.08f
    SearchToolbar(
        titleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title.text,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, false),
                    overflow = TextOverflow.Ellipsis,
                )
                if (title.numberOfManga != null) {
                    Pill(
                        text = "${title.numberOfManga}",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = pillAlpha),
                        fontSize = 14.sp,
                    )
                }
            }
        },
        searchQuery = searchQuery,
        onChangeSearchQuery = onSearchQueryChange,
        onSearch = onSearch,
        onClickCloseSearch = onSearchClear,
        // Modern (owner Dec 19): the island's own colour, not a black strip (plum in the Private Library)
        backgroundColor = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) eu.kanade.presentation.components.MugiIslandLook.base() else null,
        actions = {
            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
            val actions = mutableListOf(
                // Fenrir: ✨ For you (suggestions from your sources).
                AppBar.Action(
                    title = "For you",
                    icon = androidx.compose.material.icons.Icons.Filled.AutoAwesome,
                    iconTint = androidx.compose.ui.graphics.Color(0xFFFF6B73),
                    onClick = { FenrirReadForYou.show() },
                ),
                AppBar.Action(
                    title = stringResource(MR.strings.action_filter),
                    icon = Icons.Outlined.FilterList,
                    iconTint = filterTint,
                    onClick = onClickFilter,
                ),
                AppBar.OverflowAction(
                    title = stringResource(MR.strings.action_update_library),
                    onClick = onClickGlobalUpdate, // still triggers full update (sources)
                ),
                AppBar.OverflowAction(
                    title = "Reload Library",
                    onClick = onClickRefresh, // now triggers local DB reload
                ),
                AppBar.OverflowAction(
                    title = stringResource(MR.strings.action_open_random_manga),
                    onClick = onClickOpenRandomManga,
                ),
            )

            if (onClickMassImport != null) {
                actions.add(
                    AppBar.OverflowAction(
                        title = stringResource(TDMR.strings.action_mass_import),
                        onClick = onClickMassImport,
                    ),
                )
            }

            if (onClickImportEpub != null) {
                actions.add(
                    AppBar.OverflowAction(
                        title = "Import EPUB",
                        onClick = onClickImportEpub,
                    ),
                )
            }

            if (onClickFindDuplicates != null) {
                actions.add(
                    AppBar.OverflowAction(
                        title = "Find Duplicates",
                        onClick = onClickFindDuplicates,
                    ),
                )
            }

            if (onClickCategoryActions != null) {
                actions.add(
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_clear_category),
                        onClick = onClickCategoryActions,
                    ),
                )
            }

            // Fenrir Read: the calendar now lives in Updates (New chapters / Calendar switch).

            AppBarActions(actions.toList())
        },
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun LibrarySelectionToolbar(
    selectedCount: Int,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    if (modern) {
        eu.kanade.presentation.components.MugiPickedBar("$selectedCount picked", onClickUnselectAll, onClickSelectAll, onClickInvertSelection)
        return
    }
    AppBar(
        // owner (Dec 16): Modern — the island's dark navy with one thin light edge along the bottom (no glow)
        modifier = if (modern) {
            Modifier.drawBehind {
                drawLine(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(androidx.compose.ui.graphics.Color(0x008E9096), androidx.compose.ui.graphics.Color(0x99FF8A8F), androidx.compose.ui.graphics.Color(0x008E9096)),
                    ),
                    androidx.compose.ui.geometry.Offset(0f, size.height - 0.5f), androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5f), 1f,
                )
            }
        } else {
            Modifier
        },
        backgroundColor = if (modern) androidx.compose.ui.graphics.Color(0xF517171A) else null,
        titleContent = { Text(text = "$selectedCount") },
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_all),
                        icon = Icons.Outlined.SelectAll,
                        onClick = onClickSelectAll,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_inverse),
                        icon = Icons.Outlined.FlipToBack,
                        onClick = onClickInvertSelection,
                    ),
                ),
            )
        },
        isActionMode = true,
        onCancelActionMode = onClickUnselectAll,
    )
}

@Immutable
data class LibraryToolbarTitle(
    val text: String,
    val numberOfManga: Int? = null,
)
