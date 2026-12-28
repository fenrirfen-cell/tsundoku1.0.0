package eu.kanade.presentation.manga.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.kanade.presentation.manga.mugiBookTopButtons
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.DownloadDropdownMenu
import eu.kanade.presentation.manga.DownloadAction
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active
import tachiyomi.presentation.core.util.collectAsState
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun MangaToolbar(
    title: String,
    hasFilters: Boolean,
    navigateUp: () -> Unit,
    onClickFilter: () -> Unit,
    onClickShare: (() -> Unit)?,
    onClickDownload: ((DownloadAction) -> Unit)?,
    onClickEditCategory: (() -> Unit)?,
    onClickRefresh: () -> Unit,
    onClickMigrate: (() -> Unit)?,
    onClickSimilarNovels: (() -> Unit)?,
    onClickFindDuplicates: (() -> Unit)?,
    onClickEditNotes: () -> Unit,
    onClickEdit: (() -> Unit)?,
    onClickClearCustomInfo: (() -> Unit)? = null,
    onClickTranslate: (() -> Unit)? = null,
    onClickTranslateDownloaded: (() -> Unit)? = null,
    onClickExportEpub: (() -> Unit)? = null,
    onClickSearchChapters: (() -> Unit)? = null,
    onClickWordCount: (() -> Unit)? = null,
    onClickScrollToTop: (() -> Unit)? = null,
    onClickScrollToLastRead: (() -> Unit)? = null,
    onClickScrollToBottom: (() -> Unit)? = null,
    // MugiVerse: "Move to Private Library" / "Move to regular library" for a book in the library
    vaultMangaId: Long? = null,

    // For action mode
    actionModeCounter: Int,
    onCancelActionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,

    titleAlphaProvider: () -> Float,
    backgroundAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val vaultContext = androidx.compose.ui.platform.LocalContext.current
    val vaultScope = androidx.compose.runtime.rememberCoroutineScope()
    val vaultMover = eu.kanade.presentation.library.components.rememberMugiPrivacyMover()
    vaultMover.Host()
    val isActionMode = actionModeCounter > 0
    val scrollPref by remember { Injekt.get<UiPreferences>().mangaScrollActionsInOverflow }
        .collectAsState()
    // MugiVerse Modern: only Download and ⋮ in the bar (the title gets the room); the rest move to ⋮
    val modern = eu.kanade.presentation.manga.MugiBook.on
    val scrollActionsInOverflow = scrollPref || modern
    androidx.compose.runtime.CompositionLocalProvider(eu.kanade.presentation.components.LocalFenrirPlainIcons provides modern) {
    AppBar(
        titleContent = {
            if (isActionMode) {
                AppBarTitle(actionModeCounter.toString())
            } else {
                AppBarTitle(title, modifier = Modifier.alpha(titleAlphaProvider()))
            }
        },
        modifier = modifier.then(if (eu.kanade.presentation.manga.MugiBook.modern && !isActionMode) Modifier.mugiBookTopButtons((if (onClickDownload != null) 2 else 1)) { 1f - backgroundAlphaProvider() } else Modifier),
        // Modern (owner-approved Dec 27): see-through over the cover, black once you scroll
        backgroundColor = if (eu.kanade.presentation.manga.MugiBook.modern && !isActionMode) {
            eu.kanade.presentation.manga.MugiBook.Bg.copy(alpha = backgroundAlphaProvider())
        } else {
            MaterialTheme.colorScheme
                .surfaceColorAtElevation(3.dp)
                .copy(alpha = if (isActionMode) 1f else backgroundAlphaProvider())
        },
        navigateUp = navigateUp,
        actions = {
            var downloadExpanded by remember { mutableStateOf(false) }
            if (onClickDownload != null) {
                val onDismissRequest = { downloadExpanded = false }
                DownloadDropdownMenu(
                    expanded = downloadExpanded,
                    onDismissRequest = onDismissRequest,
                    onDownloadClicked = onClickDownload,
                )
            }

            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            AppBarActions(
                actions = buildList {
                    if (isActionMode) {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_select_all),
                                icon = Icons.Outlined.SelectAll,
                                onClick = onSelectAll,
                            ),
                        )
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_select_inverse),
                                icon = Icons.Outlined.FlipToBack,
                                onClick = onInvertSelection,
                            ),
                        )
                        return@buildList
                    }
                    if (onClickDownload != null) {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.manga_download),
                                icon = Icons.Outlined.Download,
                                onClick = { downloadExpanded = !downloadExpanded },
                            ),
                        )
                    }

                    if (!scrollActionsInOverflow) {
                        if (onClickScrollToTop != null) {
                            add(
                                AppBar.Action(
                                    title = stringResource(TDMR.strings.action_scroll_to_top),
                                    icon = Icons.Outlined.ArrowUpward,
                                    onClick = onClickScrollToTop,
                                ),
                            )
                        }
                        if (onClickScrollToLastRead != null) {
                            add(
                                AppBar.Action(
                                    title = stringResource(TDMR.strings.action_scroll_to_next_unread),
                                    icon = Icons.Outlined.Bookmark,
                                    onClick = onClickScrollToLastRead,
                                ),
                            )
                        }
                        if (onClickScrollToBottom != null) {
                            add(
                                AppBar.Action(
                                    title = stringResource(TDMR.strings.action_scroll_to_bottom),
                                    icon = Icons.Outlined.ArrowDownward,
                                    onClick = onClickScrollToBottom,
                                ),
                            )
                        }
                    }

                    if (modern) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_filter) + if (hasFilters) " (on)" else "",
                                onClick = onClickFilter,
                            ),
                        )
                    } else {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_filter),
                                icon = Icons.Outlined.FilterList,
                                iconTint = filterTint,
                                onClick = onClickFilter,
                            ),
                        )
                    }
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_webview_refresh),
                            onClick = onClickRefresh,
                        ),
                    )
                    if (onClickEditCategory != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_edit_categories),
                                onClick = onClickEditCategory,
                            ),
                        )
                    }
                    if (onClickMigrate != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_migrate),
                                onClick = onClickMigrate,
                            ),
                        )
                    }
                    if (onClickSimilarNovels != null) {
                        add(
                            AppBar.OverflowAction(
                                title = "Similar Novels",
                                onClick = onClickSimilarNovels,
                            ),
                        )
                    }
                    if (onClickEdit != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_edit),
                                onClick = onClickEdit,
                            ),
                        )
                    }
                    if (onClickClearCustomInfo != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(TDMR.strings.action_clear_custom_metadata),
                                onClick = onClickClearCustomInfo,
                            ),
                        )
                    }
                    if (onClickFindDuplicates != null) {
                        add(
                            AppBar.OverflowAction(
                                title = "Find Duplicates",
                                onClick = onClickFindDuplicates,
                            ),
                        )
                    }
                    if (vaultMangaId != null && eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                        val isPrivate = eu.kanade.tachiyomi.vault.Vault.isPrivate(vaultMangaId)
                        add(
                            AppBar.OverflowAction(
                                title = if (isPrivate) "Move to regular library" else "Move to Private Library",
                                onClick = {
                                    if (!isPrivate) {
                                        vaultMover.start(listOf(vaultMangaId), toSecret = true)
                                    } else {
                                        val act = generateSequence(vaultContext) { (it as? android.content.ContextWrapper)?.baseContext }
                                            .filterIsInstance<androidx.fragment.app.FragmentActivity>().firstOrNull()
                                        if (act != null) {
                                            vaultScope.launch {
                                                if (eu.kanade.tachiyomi.vault.Vault.authenticate(act, "Remove from Private Library") == null) {
                                                    vaultMover.start(listOf(vaultMangaId), toSecret = false)
                                                }
                                            }
                                        }
                                    }
                                },
                            ),
                        )
                    }
                    if (onClickShare != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_share),
                                onClick = onClickShare,
                            ),
                        )
                    }
                    if (onClickTranslate != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(TDMR.strings.action_translate),
                                onClick = onClickTranslate,
                            ),
                        )
                    }
                    if (onClickTranslateDownloaded != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(TDMR.strings.action_translate_downloaded),
                                onClick = onClickTranslateDownloaded,
                            ),
                        )
                    }
                    if (onClickSearchChapters != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(TDMR.strings.action_search_chapters),
                                onClick = onClickSearchChapters,
                            ),
                        )
                    }
                    if (onClickExportEpub != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(TDMR.strings.action_export_epub),
                                onClick = onClickExportEpub,
                            ),
                        )
                    }
                    if (onClickWordCount != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(TDMR.strings.action_word_count),
                                onClick = onClickWordCount,
                            ),
                        )
                    }
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_notes),
                            onClick = onClickEditNotes,
                        ),
                    )
                    if (scrollActionsInOverflow) {
                        if (onClickScrollToTop != null) {
                            add(
                                AppBar.OverflowAction(
                                    title = stringResource(TDMR.strings.action_scroll_to_top),
                                    onClick = onClickScrollToTop,
                                ),
                            )
                        }
                        if (onClickScrollToLastRead != null) {
                            add(
                                AppBar.OverflowAction(
                                    title = stringResource(TDMR.strings.action_scroll_to_next_unread),
                                    onClick = onClickScrollToLastRead,
                                ),
                            )
                        }
                        if (onClickScrollToBottom != null) {
                            add(
                                AppBar.OverflowAction(
                                    title = stringResource(TDMR.strings.action_scroll_to_bottom),
                                    onClick = onClickScrollToBottom,
                                ),
                            )
                        }
                    }
                },
            )
        },
        isActionMode = isActionMode,
        onCancelActionMode = onCancelActionMode,
    )
    }
}
