package eu.kanade.presentation.manga.components

import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.DownloadDropdownMenu
import eu.kanade.presentation.library.components.Mod69Marked
import eu.kanade.presentation.manga.DownloadAction
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.feed.SourceFeedScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.util.system.isDebugBuildType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active
import tachiyomi.presentation.core.util.collectAsState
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
    onClickEditNotes: () -> Unit,
    // KMK -->
    mod69MangaId: Long = -1L,
    // KMK <--
    // SY -->
    onClickEditInfo: (() -> Unit)?,
    // KMK -->
    onClickRelatedMangas: (() -> Unit)?,
    onClickSourceSettings: (() -> Unit)?,
    onClearManga: () -> Unit,
    onOpenMangaFolder: (() -> Unit)?,
    // KMK <--
    onClickRecommend: (() -> Unit)?,
    onClickMerge: (() -> Unit)?,
    onClickMergedSettings: (() -> Unit)?,
    // SY <--

    // For action mode
    actionModeCounter: Int,
    onCancelActionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,

    titleAlphaProvider: () -> Float,
    backgroundAlphaProvider: () -> Float,
    // KMK -->
    onPaletteScreenClick: () -> Unit,
    // KMK <--
    modifier: Modifier = Modifier,
    // KMK --> 69 mod: "smaller" / "original" / "convert" for all downloaded chapters of this entry
    onMod69Downloads: ((String) -> Unit)? = null,
    // KMK <--
) {
    // KMK --> 69 mod FRK-19
    var mod69HiddenOpen by remember { mutableStateOf(false) }
    if (mod69HiddenOpen) Mod69HiddenChaptersDialog(entryId = mod69MangaId, onDismiss = { mod69HiddenOpen = false })
    // KMK <--
    // KMK -->
    val navigator = LocalNavigator.current
    fun onHomeClicked() = navigator?.popUntil { screen ->
        screen is SourceFeedScreen || screen is BrowseSourceScreen
    }
    val isHomeEnabled = Injekt.get<UiPreferences>().showHomeOnRelatedMangas.get()
    // KMK <--

    val isActionMode = actionModeCounter > 0
    AppBar(
        titleContent = {
            if (isActionMode) {
                AppBarTitle(actionModeCounter.toString())
            } else {
                AppBarTitle(title, modifier = Modifier.alpha(titleAlphaProvider()))
            }
        },
        modifier = modifier,
        backgroundColor = MaterialTheme.colorScheme
            .surfaceColorAtElevation(3.dp)
            .copy(alpha = if (isActionMode) 1f else backgroundAlphaProvider()),
        // KMK -->
        goHome = { onHomeClicked() }.takeIf {
            isHomeEnabled &&
                navigator != null &&
                (
                    navigator.size >= 5 ||
                        (navigator.size >= 2 && navigator.items[navigator.size - 2] is MangaScreen)
                    )
        },
        // KMK <--
        navigateUp = navigateUp,
        actions = {
            var downloadExpanded by remember { mutableStateOf(false) }
            if (onClickDownload != null) {
                val onDismissRequest = { downloadExpanded = false }
                DownloadDropdownMenu(
                    expanded = downloadExpanded,
                    onDismissRequest = onDismissRequest,
                    onDownloadClicked = onClickDownload,
                    // KMK -->
                    includeAll = true,
                    // KMK <--
                )
            }

            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            AppBarActions(
                actions = persistentListOf<AppBar.AppBarAction>().builder().apply {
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
                        return@apply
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
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.action_filter),
                            icon = Icons.Outlined.FilterList,
                            iconTint = filterTint,
                            onClick = onClickFilter,
                        ),
                    )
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
                    if (onClickShare != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_share),
                                onClick = onClickShare,
                            ),
                        )
                    }
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_notes),
                            onClick = onClickEditNotes,
                        ),
                    )
                    // SY -->
                    if (onClickMerge != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(SYMR.strings.merge),
                                onClick = onClickMerge,
                            ),
                        )
                    }
                    if (onClickEditInfo != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(SYMR.strings.action_edit_info),
                                onClick = onClickEditInfo,
                            ),
                        )
                    }
                    // KMK -->
                    if (onClickRelatedMangas != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.pref_source_related_mangas),
                                onClick = onClickRelatedMangas,
                            ),
                        )
                    }
                    // KMK <--
                    if (onClickRecommend != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(SYMR.strings.az_recommends),
                                onClick = onClickRecommend,
                            ),
                        )
                    }
                    if (onClickMergedSettings != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(SYMR.strings.merge_settings),
                                onClick = onClickMergedSettings,
                            ),
                        )
                    }
                    // SY <--
                    // KMK -->
                    if (onOpenMangaFolder != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.action_open_folder),
                                onClick = onOpenMangaFolder,
                            ),
                        )
                    }
                    // KMK -->
                    if (mod69MangaId > 0) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.mod69_reading_record),
                                onClick = { Mod69ReadingRecord.openFor = mod69MangaId },
                            ),
                        )
                        // 69 mod FRK-19
                        val mod69HiddenCount = eu.kanade.domain.chapter.Mod69ChapterEdits.hiddenOf(mod69MangaId).size
                        if (mod69HiddenCount > 0) {
                            add(
                                AppBar.OverflowAction(
                                    title = stringResource(KMR.strings.mod69_hidden_chapters, mod69HiddenCount),
                                    onClick = { mod69HiddenOpen = true },
                                ),
                            )
                        }
                        // 69 mod S4: icon for this entry on the home screen
                        val mod69Context = androidx.compose.ui.platform.LocalContext.current
                        val mod69Scope = androidx.compose.runtime.rememberCoroutineScope()
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.mod69_add_to_home),
                                onClick = {
                                    mod69Scope.launch {
                                        eu.kanade.tachiyomi.ui.main.Mod69Shortcuts.pinManga(mod69Context, mod69MangaId, title)
                                    }
                                },
                            ),
                        )
                    }
                    if (mod69MangaId > 0) {
                        var marked by remember { mutableStateOf(Mod69Marked.isMarked(mod69MangaId)) }
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(
                                    if (marked) KMR.strings.mod69_unmark_for_update else KMR.strings.mod69_mark_for_update,
                                ),
                                onClick = {
                                    marked = !marked
                                    Mod69Marked.set(listOf(mod69MangaId), marked)
                                },
                            ),
                        )
                    }
                    // KMK <--
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(KMR.strings.action_clear_manga),
                            onClick = onClearManga,
                        ),
                    )
                    if (onMod69Downloads != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.mod69_redownload_all_entry_smaller),
                                onClick = { onMod69Downloads("smaller") },
                            ),
                        )
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.mod69_redownload_all_entry_original),
                                onClick = { onMod69Downloads("original") },
                            ),
                        )
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.mod69_convert_entry),
                                onClick = { onMod69Downloads("convert") },
                            ),
                        )
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(KMR.strings.mod69_download_folder),
                                onClick = { onMod69Downloads("folder") },
                            ),
                        )
                        if (mod69MangaId > 0) {
                            val noResize by remember {
                                Injekt.get<tachiyomi.domain.download.service.DownloadPreferences>().mod69NoResizeEntries()
                            }.collectAsState()
                            val excluded = mod69MangaId.toString() in noResize
                            add(
                                AppBar.OverflowAction(
                                    title = stringResource(
                                        if (excluded) KMR.strings.mod69_resize_entry_again else KMR.strings.mod69_no_resize_entry,
                                    ),
                                    onClick = { onMod69Downloads("noresize") },
                                ),
                            )
                        }
                    }
                    if (onClickSourceSettings != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.source_settings),
                                onClick = onClickSourceSettings,
                            ),
                        )
                    }
                    if (isDebugBuildType) {
                        add(
                            AppBar.OverflowAction(
                                title = "Colors Palette",
                                onClick = onPaletteScreenClick,
                            ),
                        )
                    }
                    // KMK <--
                }
                    .build(),
            )
        },
        isActionMode = isActionMode,
        onCancelActionMode = onCancelActionMode,
    )
}
