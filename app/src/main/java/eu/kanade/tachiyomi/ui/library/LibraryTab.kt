package eu.kanade.tachiyomi.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.library.DeleteLibraryMangaDialog
import eu.kanade.presentation.library.LibrarySettingsDialog
import eu.kanade.presentation.library.ResetInfoMangaDialog
import eu.kanade.presentation.library.components.LibraryContent
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.SyncFavoritesConfirmDialog
import eu.kanade.presentation.library.components.SyncFavoritesProgressDialog
import eu.kanade.presentation.library.components.SyncFavoritesWarningDialog
import eu.kanade.presentation.manga.components.LibraryBottomActionMenu
import eu.kanade.presentation.more.onboarding.GETTING_STARTED_URL
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.data.download.DownloadCache
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.ui.browse.source.SourcesScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import exh.favorites.FavoritesSyncStatus
import exh.recs.RecommendsScreen
import exh.recs.batch.RecommendationSearchBottomSheetDialog
import exh.recs.batch.RecommendationSearchProgressDialog
import exh.recs.batch.SearchStatus
import exh.source.MERGED_SOURCE_ID
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import mihon.feature.migration.config.MigrationConfigScreen
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object LibraryTab : Tab {
    private fun readResolve(): Any = LibraryTab

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_library_enter)
            return TabOptions(
                index = 0u,
                title = stringResource(MR.strings.label_library),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        requestOpenSettingsSheet()
    }

    @Composable
    override fun Content() {
        // KMK --> 69 mod CMP-UI-4: Anime / Novels picked with the "Manga ▾" switch
        val mod69Kind = eu.kanade.tachiyomi.ui.mod69.Mod69Kind.current()
        if (mod69Kind != eu.kanade.tachiyomi.ui.mod69.Mod69Kind.MANGA) {
            eu.kanade.tachiyomi.ui.mod69.Mod69KindTabContent(mod69Kind, eu.kanade.tachiyomi.ui.mod69.Mod69Kind.Tab.LIBRARY)
            return
        }
        // KMK <--
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current
        // KMK --> 69 mod N30
        var mod69TrackPick by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        // KMK <--

        val screenModel = rememberScreenModel { LibraryScreenModel() }
        val settingsScreenModel = rememberScreenModel { LibrarySettingsScreenModel() }
        val state by screenModel.state.collectAsState()

        val snackbarHostState = remember { SnackbarHostState() }

        val onClickRefresh: (Category?) -> Boolean = { category ->
            // SY -->
            // KMK -->
            // The grouping shown, not the preference: under a category filter the page is ungrouped
            val groupType = state.effectiveGroupType
            // KMK <--
            val started = LibraryUpdateJob.startNow(
                context = context,
                category = if (/* KMK --> */ groupType /* KMK <-- */ == LibraryGroup.BY_DEFAULT) category else null,
                group = /* KMK --> */ groupType /* KMK <-- */,
                groupExtra = when (/* KMK --> */ groupType /* KMK <-- */) {
                    LibraryGroup.BY_DEFAULT -> null
                    LibraryGroup.BY_SOURCE, LibraryGroup.BY_TRACK_STATUS -> category?.id?.toString()
                    LibraryGroup.BY_STATUS -> category?.id?.minus(1)?.toString()
                    else -> null
                },
            )
            // SY <--
            scope.launch {
                val msgRes = when {
                    !started -> MR.strings.update_already_running
                    category != null -> MR.strings.updating_category
                    else -> MR.strings.updating_library
                }
                snackbarHostState.showSnackbar(context.stringResource(msgRes))
            }
            started
        }

        Scaffold(
            topBar = { scrollBehavior ->
                val title = state.getToolbarTitle(
                    defaultTitle = stringResource(MR.strings.label_library),
                    defaultCategoryTitle = stringResource(MR.strings.label_default),
                    page = state.coercedActiveCategoryIndex,
                )
                // KMK --> 69 mod VIS-4: the big title replaces the small one until it is folded away
                val mod69BigTitlePref = remember {
                    Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>().mod69BigTitle()
                }
                val mod69BigTitle by remember { mod69BigTitlePref.changes() }.collectAsState(mod69BigTitlePref.get())
                val mod69BigTitleShown = mod69BigTitle && state.selection.isEmpty() &&
                    !eu.kanade.presentation.library.components.Mod69LibraryState.bigTitleFolded
                // KMK <--
                LibraryToolbar(
                    hasActiveFilters = state.hasActiveFilters,
                    selectedCount = state.selection.size,
                    title = /* KMK --> */ if (mod69BigTitleShown) title.copy(text = "") else /* KMK <-- */ title,
                    onClickUnselectAll = screenModel::clearSelection,
                    onClickSelectAll = screenModel::selectAll,
                    onClickInvertSelection = screenModel::invertSelection,
                    onClickFilter = screenModel::showSettingsDialog,
                    onClickRefresh = { onClickRefresh(state.activeCategory) },
                    onClickGlobalUpdate = { onClickRefresh(null) },
                    onClickOpenRandomManga = {
                        scope.launch {
                            val randomItem = screenModel.getRandomLibraryItemForCurrentCategory()
                            if (randomItem != null) {
                                navigator.push(MangaScreen(randomItem.libraryManga.manga.id))
                            } else {
                                snackbarHostState.showSnackbar(
                                    context.stringResource(MR.strings.information_no_entries_found),
                                )
                            }
                        }
                    },
                    // KMK -->
                    onClickUpdateMarked = {
                        val ids = eu.kanade.presentation.library.components.Mod69Marked.ids()
                        scope.launch {
                            if (ids.isEmpty()) {
                                snackbarHostState.showSnackbar(context.stringResource(KMR.strings.mod69_no_marked))
                            } else {
                                val started = LibraryUpdateJob.startNow(context = context, mangaIds = ids)
                                snackbarHostState.showSnackbar(
                                    context.stringResource(
                                        if (started) MR.strings.updating_library else MR.strings.update_already_running,
                                    ),
                                )
                            }
                        }
                    },
                    // LB-4: the full duplicates screen replaces the one-tap selection
                    onClickFindDuplicates = { navigator.push(Mod69DuplicatesScreen()) },
                    onClickTrackSelection = { mod69TrackPick = true },
                    onClickPinSelection = {
                        val pinned = screenModel.mod69TogglePin()
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.stringResource(if (pinned) KMR.strings.mod69_pinned else KMR.strings.mod69_unpinned),
                            )
                        }
                    },
                    onClickMarkSelection = { mark ->
                        val ids = state.selection.toList()
                        eu.kanade.presentation.library.components.Mod69Marked.set(ids, mark)
                        screenModel.clearSelection()
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.stringResource(
                                    if (mark) KMR.strings.mod69_marked_n else KMR.strings.mod69_unmarked_n,
                                    ids.size,
                                ),
                            )
                        }
                    },
                    // KMK <--
                    onClickSyncNow = {
                        if (!SyncDataJob.isRunning(context)) {
                            SyncDataJob.startNow(context, manual = true)
                        } else {
                            context.toast(SYMR.strings.sync_in_progress)
                        }
                    },
                    // SY -->
                    onClickSyncExh = screenModel::openFavoritesSyncDialog.takeIf { state.showSyncExh },
                    isSyncEnabled = state.isSyncEnabled,
                    // SY <--
                    searchQuery = /* KMK --> */ if (mod69BigTitle) null else /* KMK <-- */ state.searchQuery,
                    onSearchQueryChange = screenModel::search,
                    onInvalidateDownloadCache = { context ->
                        Injekt.get<DownloadCache>().invalidateCache()
                        context.toast(MR.strings.download_cache_invalidated)
                    },
                    // For scroll overlay when no tab
                    scrollBehavior = scrollBehavior.takeIf { !state.showCategoryTabs },
                )
            },
            bottomBar = {
                LibraryBottomActionMenu(
                    visible = state.selectionMode,
                    onChangeCategoryClicked = screenModel::openChangeCategoryDialog,
                    onMarkAsReadClicked = { screenModel.markReadSelection(true) },
                    onMarkAsUnreadClicked = { screenModel.markReadSelection(false) },
                    onDownloadClicked = screenModel::performDownloadAction
                        .takeIf { state.selectedManga.fastAll { !it.isLocal() } },
                    onDeleteClicked = screenModel::openDeleteMangaDialog,
                    onMigrateClicked = {
                        val selection = state
                            // KMK -->
                            .selectedManga
                            .filterNot { it.source == MERGED_SOURCE_ID }
                            .map { it.id }
                        // KMK <--
                        screenModel.clearSelection()
                        // KMK -->
                        if (selection.isEmpty()) {
                            context.toast(SYMR.strings.no_valid_entry)
                        } else {
                            // KMK <--
                            navigator.push(MigrationConfigScreen(selection))
                        }
                    },
                    // KMK -->
                    onMergeClicked = {
                        if (state.selection.size == 1) {
                            val manga = state.selectedManga.first()
                            // Invoke merging for this manga
                            screenModel.clearSelection()
                            val smartSearchConfig = SourcesScreen.SmartSearchConfig(manga.title, manga.id)
                            navigator.push(SourcesScreen(smartSearchConfig))
                        } else if (state.selection.isNotEmpty()) {
                            // Invoke multiple merge
                            val selectedManga = state.selectedManga
                            screenModel.clearSelection()
                            scope.launchIO {
                                val mergingMangas = selectedManga.filterNot { it.source == MERGED_SOURCE_ID }
                                val mergedMangaId = screenModel.smartSearchMerge(selectedManga.toPersistentList())
                                snackbarHostState.showSnackbar(context.stringResource(SYMR.strings.entry_merged))
                                if (mergedMangaId != null) {
                                    val result = snackbarHostState.showSnackbar(
                                        message = context.stringResource(KMR.strings.action_remove_merged),
                                        actionLabel = context.stringResource(MR.strings.action_remove),
                                        withDismissAction = true,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        screenModel.removeMangas(
                                            mangas = mergingMangas,
                                            deleteFromLibrary = true,
                                            deleteChapters = false,
                                        )
                                    }
                                    navigator.push(MangaScreen(mergedMangaId))
                                } else {
                                    snackbarHostState.showSnackbar(context.stringResource(SYMR.strings.merged_references_invalid))
                                }
                            }
                        } else {
                            screenModel.clearSelection()
                            context.toast(SYMR.strings.no_valid_entry)
                        }
                    },
                    onSelectionUpdateClicked = {
                        val started = screenModel.updateSelectedManga()
                        scope.launch {
                            val msgRes = if (started) {
                                KMR.strings.updating
                            } else {
                                MR.strings.update_already_running
                            }
                            if (started) {
                                screenModel.clearSelection()
                            }
                            snackbarHostState.showSnackbar(context.stringResource(msgRes))
                        }
                    },
                    // KMK <--
                    // SY -->
                    onClickCleanTitles = screenModel::cleanTitles.takeIf { state.showCleanTitles },
                    onClickCollectRecommendations = screenModel::showRecommendationSearchDialog.takeIf { state.selection.size > 1 },
                    onClickAddToMangaDex = screenModel::syncMangaToDex.takeIf { state.showAddToMangadex },
                    // KMK -->
                    // onClickResetInfo = screenModel::resetInfo.takeIf { state.showResetInfo },
                    onClickResetInfo = screenModel::openResetInfoMangaDialog.takeIf { state.showResetInfo },
                    // KMK <--
                    // SY <--
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { contentPadding ->
            when {
                state.isLoading -> {
                    LoadingScreen(Modifier.padding(contentPadding))
                }
                state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty -> {
                    val handler = LocalUriHandler.current
                    EmptyScreen(
                        stringRes = MR.strings.information_empty_library,
                        modifier = Modifier.padding(contentPadding),
                        actions = persistentListOf(
                            EmptyScreenAction(
                                stringRes = MR.strings.getting_started_guide,
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                onClick = { handler.openUri(GETTING_STARTED_URL) },
                            ),
                        ),
                    )
                }
                else -> {
                    // KMK --> 69 mod CMP-UI-6
                    val mod69Read = { it: LibraryManga ->
                        scope.launchIO {
                            val chapter = screenModel.getNextUnreadChapter(it.manga)
                            if (chapter != null) {
                                context.startActivity(
                                    ReaderActivity.newIntent(context, chapter.mangaId, chapter.id),
                                )
                            } else {
                                snackbarHostState.showSnackbar(context.stringResource(MR.strings.no_next_chapter))
                            }
                        }
                        Unit
                    }
                    val mod69TitleReads by remember {
                        Injekt.get<eu.kanade.domain.ui.UiPreferences>().mod69TitleReads()
                    }.collectAsState()
                    androidx.compose.runtime.CompositionLocalProvider(
                        eu.kanade.presentation.util.LocalMod69TitleReads provides
                            mod69Read.takeIf { mod69TitleReads && !state.selectionMode },
                    ) {
                        // KMK <--
                        LibraryContent(
                            categories = state.displayedCategories,
                            // KMK -->
                            activeCategoryIndex = state.coercedActiveCategoryIndex,
                            // KMK <--
                            searchQuery = state.searchQuery,
                            selection = state.selection,
                            contentPadding = contentPadding,
                            currentPage = state.coercedActiveCategoryIndex,
                            hasActiveFilters = state.hasActiveFilters,
                            showPageTabs = state.showCategoryTabs || !state.searchQuery.isNullOrEmpty(),
                            onChangeCurrentPage = screenModel::updateActiveCategoryIndex,
                            onClickManga = { navigator.push(MangaScreen(it)) },
                            onContinueReadingClicked = mod69Read.takeIf { state.showMangaContinueButton },
                            onToggleSelection = screenModel::toggleSelection,
                            onToggleRangeSelection = { category, manga ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                screenModel.toggleRangeSelection(category, manga)
                            },
                            onRefresh = { onClickRefresh(state.activeCategory) },
                            onGlobalSearchClicked = {
                                navigator.push(GlobalSearchScreen(screenModel.state.value.searchQuery ?: ""))
                            },
                            getItemCountForCategory = { state.getItemCountForCategory(it) },
                            getDisplayMode = { screenModel.getDisplayMode() },
                            getColumnsForOrientation = { screenModel.getColumnsForOrientation(it) },
                            getItemsForCategory = { state.getItemsForCategory(it) },
                            // KMK -->
                            onSearchQueryChange = screenModel::search,
                            // KMK <--
                        )
                        // KMK -->
                    }
                    // KMK <--
                    // KMK --> 69 mod P22: suggestion chips while searching
                    val mod69Suggestions = remember(state.searchQuery, state.libraryData.favorites) {
                        screenModel.mod69Suggestions(state.searchQuery)
                    }
                    if (mod69Suggestions.isNotEmpty()) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = contentPadding.calculateBottomPadding()),
                        ) {
                            androidx.compose.foundation.lazy.LazyRow(
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.BottomCenter)
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                            ) {
                                items(mod69Suggestions.size) { index ->
                                    val (label, fullQuery) = mod69Suggestions[index]
                                    androidx.compose.material3.SuggestionChip(
                                        onClick = { screenModel.search(fullQuery) },
                                        label = { androidx.compose.material3.Text(label, maxLines = 1) },
                                        colors = androidx.compose.material3.SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    // KMK <--
                }
            }
        }

        // KMK --> 69 mod N30: pick the tracker to link to the selected entries
        if (mod69TrackPick) {
            val trackers = remember { eu.kanade.tachiyomi.data.track.Mod69BulkTrack.trackers() }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { mod69TrackPick = false },
                title = { androidx.compose.material3.Text(stringResource(KMR.strings.mod69_bulk_track)) },
                text = {
                    androidx.compose.foundation.layout.Column {
                        if (trackers.isEmpty()) {
                            androidx.compose.material3.Text(stringResource(KMR.strings.mod69_bulk_track_none))
                        }
                        trackers.forEach { tracker ->
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    mod69TrackPick = false
                                    val mangas = state.selectedManga
                                    eu.kanade.tachiyomi.data.track.Mod69BulkTrack.start(context, tracker, mangas)
                                    screenModel.clearSelection()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.stringResource(KMR.strings.mod69_bulk_track_started, mangas.size),
                                        )
                                    }
                                },
                            ) { androidx.compose.material3.Text(tracker.name) }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { mod69TrackPick = false }) {
                        androidx.compose.material3.Text(stringResource(MR.strings.action_cancel))
                    }
                },
            )
        }
        // KMK <--
        val onDismissRequest = screenModel::closeDialog
        when (val dialog = state.dialog) {
            is LibraryScreenModel.Dialog.SettingsSheet -> run {
                LibrarySettingsDialog(
                    onDismissRequest = onDismissRequest,
                    screenModel = settingsScreenModel,
                    category = state.activeCategory,
                    // SY -->
                    hasCategories = state.libraryData.categories.fastAny { !it.isSystemCategory },
                    // SY <--
                    // KMK -->
                    categories = state.libraryData.categories.filterNot(Category::isSystemCategory),
                    mod69TagCounts = screenModel::mod69TagCounts,
                    mod69SourceCounts = screenModel::mod69SourceCounts,
                    // KMK <--
                )
            }
            is LibraryScreenModel.Dialog.ChangeCategory -> {
                ChangeCategoryDialog(
                    initialSelection = dialog.initialSelection,
                    onDismissRequest = onDismissRequest,
                    onEditCategories = {
                        // KMK -->
                        // screenModel.clearSelection()
                        // KMK <--
                        navigator.push(CategoryScreen())
                    },
                    onConfirm = { include, exclude ->
                        screenModel.clearSelection()
                        screenModel.setMangaCategories(dialog.manga, include, exclude)
                    },
                )
            }
            is LibraryScreenModel.Dialog.DeleteManga -> {
                DeleteLibraryMangaDialog(
                    containsLocalManga = dialog.manga.any(Manga::isLocal),
                    onDismissRequest = onDismissRequest,
                    onConfirm = { deleteManga, deleteChapter ->
                        screenModel.removeMangas(dialog.manga, deleteManga, deleteChapter)
                        screenModel.clearSelection()
                        // KMK --> 69 mod FRK-08
                        if (deleteManga) {
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = context.stringResource(KMR.strings.mod69_removed_n, dialog.manga.size),
                                    actionLabel = context.stringResource(MR.strings.action_undo),
                                    duration = androidx.compose.material3.SnackbarDuration.Long,
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    screenModel.mod69Undo(dialog.manga.map(Manga::id))
                                }
                            }
                        }
                        // KMK <--
                    },
                )
            }
            // KMK -->
            is LibraryScreenModel.Dialog.ResetInfoManga -> {
                ResetInfoMangaDialog(
                    onDismissRequest = onDismissRequest,
                    onConfirm = { screenModel.resetInfo(dialog.manga.map(Manga::id)) },
                )
            }
            // KMK <--
            // SY -->
            LibraryScreenModel.Dialog.SyncFavoritesWarning -> {
                SyncFavoritesWarningDialog(
                    onDismissRequest = onDismissRequest,
                    onAccept = {
                        onDismissRequest()
                        screenModel.onAcceptSyncWarning()
                    },
                )
            }
            LibraryScreenModel.Dialog.SyncFavoritesConfirm -> {
                SyncFavoritesConfirmDialog(
                    onDismissRequest = onDismissRequest,
                    onAccept = {
                        onDismissRequest()
                        screenModel.runSync()
                    },
                )
            }
            is LibraryScreenModel.Dialog.RecommendationSearchSheet -> {
                RecommendationSearchBottomSheetDialog(
                    onDismissRequest = onDismissRequest,
                    onSearchRequest = {
                        onDismissRequest()
                        screenModel.clearSelection()
                        screenModel.runRecommendationSearch(dialog.manga)
                    },
                )
            }
            // SY <--
            null -> {}
        }

        // SY -->
        SyncFavoritesProgressDialog(
            status = screenModel.favoritesSync.status.collectAsState().value,
            setStatusIdle = { screenModel.favoritesSync.status.value = FavoritesSyncStatus.Idle },
            openManga = { navigator.push(MangaScreen(it)) },
        )

        RecommendationSearchProgressDialog(
            status = screenModel.recommendationSearch.status.collectAsState().value,
            setStatusIdle = { screenModel.recommendationSearch.status.value = SearchStatus.Idle },
            setStatusCancelling = { screenModel.recommendationSearch.status.value = SearchStatus.Cancelling },
        )
        // SY <--

        BackHandler(enabled = state.selectionMode || state.searchQuery != null) {
            when {
                state.selectionMode -> screenModel.clearSelection()
                state.searchQuery != null -> screenModel.search(null)
            }
        }

        LaunchedEffect(state.selectionMode, state.dialog) {
            HomeScreen.showBottomNav(!state.selectionMode)
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true

                // AM (DISCORD) -->
                with(DiscordRPCService) {
                    // KMK -->
                    requestScreen(context, DiscordScreen.LIBRARY)
                    // KMK <--
                }
                // <-- AM (DISCORD)
            }
        }

        // SY -->
        val recSearchState by screenModel.recommendationSearch.status.collectAsState()
        LaunchedEffect(recSearchState) {
            when (val current = recSearchState) {
                is SearchStatus.Finished.WithResults -> {
                    RecommendsScreen.Args.MergedSourceMangas(current.results)
                        .let(::RecommendsScreen)
                        .let(navigator::push)

                    screenModel.recommendationSearch.status.value = SearchStatus.Idle
                }
                is SearchStatus.Finished.WithoutResults -> {
                    context.toast(SYMR.strings.rec_no_results)
                    screenModel.recommendationSearch.status.value = SearchStatus.Idle
                }
                is SearchStatus.Cancelling -> {
                    screenModel.cancelRecommendationSearch()
                    screenModel.recommendationSearch.status.value = SearchStatus.Idle
                }
                else -> {}
            }
        }
        // SY <--

        LaunchedEffect(Unit) {
            launch { queryEvent.receiveAsFlow().collect(screenModel::search) }
            launch { requestSettingsSheetEvent.receiveAsFlow().collectLatest { screenModel.showSettingsDialog() } }
        }
    }

    // For invoking search from other screen
    private val queryEvent = Channel<String>()
    suspend fun search(query: String) = queryEvent.send(query)

    // For opening settings sheet in LibraryController
    private val requestSettingsSheetEvent = Channel<Unit>()
    private suspend fun requestOpenSettingsSheet() = requestSettingsSheetEvent.send(Unit)
}
