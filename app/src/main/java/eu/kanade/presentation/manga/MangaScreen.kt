package eu.kanade.presentation.manga

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastMap
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import eu.kanade.domain.chapter.mod69Name
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.browse.RelatedMangaTitle
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.manga.components.ChapterDownloadAction
import eu.kanade.presentation.manga.components.ChapterHeader
import eu.kanade.presentation.manga.components.ExpandableMangaDescription
import eu.kanade.presentation.manga.components.MangaActionRow
import eu.kanade.presentation.manga.components.MangaBottomActionMenu
import eu.kanade.presentation.manga.components.MangaChapterListItem
import eu.kanade.presentation.manga.components.MangaInfoBox
import eu.kanade.presentation.manga.components.MangaInfoButtons
import eu.kanade.presentation.manga.components.MangaToolbar
import eu.kanade.presentation.manga.components.MissingChapterCountListItem
import eu.kanade.presentation.manga.components.Mod69JumpButton
import eu.kanade.presentation.manga.components.Mod69ReadBar
import eu.kanade.presentation.manga.components.OutlinedButtonWithArrow
import eu.kanade.presentation.manga.components.PagePreviewItems
import eu.kanade.presentation.manga.components.PagePreviews
import eu.kanade.presentation.manga.components.RelatedMangasRow
import eu.kanade.presentation.manga.components.SearchMetadataChips
import eu.kanade.presentation.manga.components.mod69RowOf
import eu.kanade.presentation.manga.components.rememberMod69CurrentChapter
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.getNameForMangaInfo
import eu.kanade.tachiyomi.source.online.MetadataSource
import eu.kanade.tachiyomi.source.online.all.EHentai
import eu.kanade.tachiyomi.source.online.all.Lanraragi
import eu.kanade.tachiyomi.source.online.all.MangaDex
import eu.kanade.tachiyomi.source.online.all.NHentai
import eu.kanade.tachiyomi.source.online.all.Pururin
import eu.kanade.tachiyomi.source.online.english.EightMuses
import eu.kanade.tachiyomi.ui.manga.ChapterList
import eu.kanade.tachiyomi.ui.manga.MangaScreenModel
import eu.kanade.tachiyomi.ui.manga.MergedMangaData
import eu.kanade.tachiyomi.ui.manga.PagePreviewState
import eu.kanade.tachiyomi.util.system.copyToClipboard
import exh.metadata.MetadataUtil
import exh.source.MERGED_SOURCE_ID
import exh.source.getMainSource
import exh.source.isEhBasedManga
import exh.ui.metadata.adapters.EHentaiDescription
import exh.ui.metadata.adapters.EightMusesDescription
import exh.ui.metadata.adapters.LanraragiDescription
import exh.ui.metadata.adapters.MangaDexDescription
import exh.ui.metadata.adapters.NHentaiDescription
import exh.ui.metadata.adapters.PururinDescription
import kotlinx.coroutines.launch
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.missingChaptersCount
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69InSheet
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.VerticalFastScroller
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

@Composable
fun MangaScreen(
    state: MangaScreenModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    isTabletUi: Boolean,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditFetchIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,
    // SY -->
    onMetadataViewerClicked: () -> Unit,
    onEditInfoClicked: () -> Unit,
    onRecommendClicked: () -> Unit,
    onMergedSettingsClicked: () -> Unit,
    onMergeClicked: () -> Unit,
    onMergeWithAnotherClicked: () -> Unit,
    onOpenPagePreview: (Int) -> Unit,
    onMorePreviewsClicked: () -> Unit,
    previewsRowCount: Int,
    // SY <--

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,

    // KMK -->
    getMangaState: @Composable (Manga) -> State<Manga>,
    onClickSourceSettingsClicked: (() -> Unit)?,
    onClearManga: () -> Unit,
    onOpenMangaFolder: (() -> Unit)?,
    onRelatedMangasScreenClick: () -> Unit,
    onRelatedMangaClick: (Manga) -> Unit,
    onRelatedMangaLongClick: (Manga) -> Unit,
    librarySearch: (query: String) -> Unit,
    onSourceClick: () -> Unit,
    onCoverLoaded: (MangaCover) -> Unit,
    coverRatio: MutableFloatState,
    onPaletteScreenClick: () -> Unit,
    hazeState: HazeState,
    // KMK <--
) {
    val context = LocalContext.current
    val onCopyTagToClipboard: (tag: String) -> Unit = {
        if (it.isNotEmpty()) {
            context.copyToClipboard(it, it)
        }
    }

    if (!isTabletUi) {
        MangaScreenSmallImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            nextUpdate = nextUpdate,
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            navigateUp = navigateUp,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onWebViewClicked = onWebViewClicked,
            onWebViewLongClicked = onWebViewLongClicked,
            onTrackingClicked = onTrackingClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterClicked = onFilterButtonClicked,
            onRefresh = onRefresh,
            onContinueReading = onContinueReading,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onDownloadActionClicked = onDownloadActionClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            onEditNotesClicked = onEditNotesClicked,
            // SY -->
            onMetadataViewerClicked = onMetadataViewerClicked,
            onEditInfoClicked = onEditInfoClicked,
            onRecommendClicked = onRecommendClicked,
            onMergedSettingsClicked = onMergedSettingsClicked,
            onMergeClicked = onMergeClicked,
            onMergeWithAnotherClicked = onMergeWithAnotherClicked,
            onOpenPagePreview = onOpenPagePreview,
            onMorePreviewsClicked = onMorePreviewsClicked,
            previewsRowCount = previewsRowCount,
            // SY <--
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
            onMultiDeleteClicked = onMultiDeleteClicked,
            onChapterSwipe = onChapterSwipe,
            onChapterSelected = onChapterSelected,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
            // KMK -->
            getMangaState = getMangaState,
            onClickSourceSettingsClicked = onClickSourceSettingsClicked,
            onClearManga = onClearManga,
            onOpenMangaFolder = onOpenMangaFolder,
            onRelatedMangasScreenClick = onRelatedMangasScreenClick,
            onRelatedMangaClick = onRelatedMangaClick,
            onRelatedMangaLongClick = onRelatedMangaLongClick,
            librarySearch = librarySearch,
            onSourceClick = onSourceClick,
            onCoverLoaded = onCoverLoaded,
            coverRatio = coverRatio,
            onPaletteScreenClick = onPaletteScreenClick,
            hazeState = hazeState,
            // KMK <--
        )
    } else {
        MangaScreenLargeImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            nextUpdate = nextUpdate,
            navigateUp = navigateUp,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onWebViewClicked = onWebViewClicked,
            onWebViewLongClicked = onWebViewLongClicked,
            onTrackingClicked = onTrackingClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterButtonClicked = onFilterButtonClicked,
            onRefresh = onRefresh,
            onContinueReading = onContinueReading,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onDownloadActionClicked = onDownloadActionClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            onEditNotesClicked = onEditNotesClicked,
            // SY -->
            onMetadataViewerClicked = onMetadataViewerClicked,
            onEditInfoClicked = onEditInfoClicked,
            onRecommendClicked = onRecommendClicked,
            onMergedSettingsClicked = onMergedSettingsClicked,
            onMergeClicked = onMergeClicked,
            onMergeWithAnotherClicked = onMergeWithAnotherClicked,
            onOpenPagePreview = onOpenPagePreview,
            onMorePreviewsClicked = onMorePreviewsClicked,
            previewsRowCount = previewsRowCount,
            // SY <--
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
            onMultiDeleteClicked = onMultiDeleteClicked,
            onChapterSwipe = onChapterSwipe,
            onChapterSelected = onChapterSelected,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
            // KMK -->
            getMangaState = getMangaState,
            onClickSourceSettingsClicked = onClickSourceSettingsClicked,
            onClearManga = onClearManga,
            onOpenMangaFolder = onOpenMangaFolder,
            onRelatedMangasScreenClick = onRelatedMangasScreenClick,
            onRelatedMangaClick = onRelatedMangaClick,
            onRelatedMangaLongClick = onRelatedMangaLongClick,
            librarySearch = librarySearch,
            onSourceClick = onSourceClick,
            onCoverLoaded = onCoverLoaded,
            coverRatio = coverRatio,
            onPaletteScreenClick = onPaletteScreenClick,
            hazeState = hazeState,
            // KMK <--
        )
    }
}

@Composable
private fun MangaScreenSmallImpl(
    state: MangaScreenModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,
    // SY -->
    onMetadataViewerClicked: () -> Unit,
    onEditInfoClicked: () -> Unit,
    onRecommendClicked: () -> Unit,
    onMergedSettingsClicked: () -> Unit,
    onMergeClicked: () -> Unit,
    onMergeWithAnotherClicked: () -> Unit,
    onOpenPagePreview: (Int) -> Unit,
    onMorePreviewsClicked: () -> Unit,
    previewsRowCount: Int,
    // SY <--

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,

    // KMK -->
    getMangaState: @Composable ((Manga) -> State<Manga>),
    onClickSourceSettingsClicked: (() -> Unit)?,
    onClearManga: () -> Unit,
    onOpenMangaFolder: (() -> Unit)?,
    onRelatedMangasScreenClick: () -> Unit,
    onRelatedMangaClick: (Manga) -> Unit,
    onRelatedMangaLongClick: (Manga) -> Unit,
    librarySearch: (query: String) -> Unit,
    onSourceClick: () -> Unit,
    onCoverLoaded: (MangaCover) -> Unit,
    coverRatio: MutableFloatState,
    onPaletteScreenClick: () -> Unit,
    hazeState: HazeState,
    // KMK <--
) {
    val chapterListState = rememberLazyListState()

    val (chapters, listItem, isAnySelected) = remember(state) {
        Triple(
            first = state.processedChapters,
            second = state.chapterListItems,
            third = state.isAnySelected,
        )
    }
    // SY -->
    val metadataDescription = metadataDescription(state.source)
    var maxWidth by remember {
        mutableStateOf(Dp.Hairline)
    }
    // SY <--
    // KMK -->
    val uiPreferences = Injekt.get<UiPreferences>()
    val relatedMangasEnabled by Injekt.get<SourcePreferences>().relatedMangas.collectAsState()
    val expandRelatedMangas by uiPreferences.expandRelatedMangas.collectAsState()
    val showRelatedMangasInOverflow by uiPreferences.relatedMangasInOverflow.collectAsState()

    // 69 mod VIS-6 / VIS-10 / VIS-7: entry page looks and the pull-up panel
    val mod69LookPref by uiPreferences.mod69EntryLook().collectAsState()
    // the J2K style was removed: anyone who had it gets the normal look
    val mod69Look = if (mod69LookPref == "kaisoku") "kaisoku" else "default"
    val mod69Panel by uiPreferences.mod69EntryPanel().collectAsState()
    // saved, so the panel is still open after coming back from the reader
    var mod69PanelOpen by rememberSaveable { mutableStateOf(false) }
    val mod69CurrentId = rememberMod69CurrentChapter(state.chapters, chapters)
    val mod69Density = LocalDensity.current
    // KMK <--

    BackHandler(enabled = isAnySelected) {
        onAllChapterSelected(false)
    }

    Scaffold(
        topBar = {
            val selectedChapterCount: Int = remember(chapters) {
                chapters.count { it.selected }
            }
            val isFirstItemVisible by remember {
                derivedStateOf { chapterListState.firstVisibleItemIndex == 0 }
            }
            val isFirstItemScrolled by remember {
                derivedStateOf { chapterListState.firstVisibleItemScrollOffset > 0 }
            }
            val titleAlpha by animateFloatAsState(
                if (!isFirstItemVisible) 1f else 0f,
                label = "Top Bar Title",
            )
            val backgroundAlpha by animateFloatAsState(
                if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
                label = "Top Bar Background",
            )
            MangaToolbar(
                title = state.manga.title,
                hasFilters = state.filterActive,
                navigateUp = navigateUp,
                onClickFilter = onFilterClicked,
                onClickShare = onShareClicked,
                onClickDownload = onDownloadActionClicked,
                onClickEditCategory = onEditCategoryClicked,
                onClickRefresh = onRefresh,
                onClickMigrate = onMigrateClicked,
                onClickEditNotes = onEditNotesClicked,
                // KMK -->
                mod69MangaId = state.manga.id,
                // KMK <--
                // SY -->
                onClickEditInfo = onEditInfoClicked.takeIf { state.manga.favorite },
                // KMK -->
                onClickSourceSettings = onClickSourceSettingsClicked,
                onClearManga = onClearManga,
                onOpenMangaFolder = onOpenMangaFolder,
                onClickRelatedMangas = onRelatedMangasScreenClick.takeIf {
                    !expandRelatedMangas &&
                        showRelatedMangasInOverflow &&
                        state.manga.source != MERGED_SOURCE_ID
                },
                // KMK <--
                onClickRecommend = onRecommendClicked.takeIf { state.showRecommendationsInOverflow },
                onClickMergedSettings = onMergedSettingsClicked.takeIf { state.manga.source == MERGED_SOURCE_ID },
                onClickMerge = onMergeClicked.takeIf { state.showMergeInOverflow },
                // SY <--
                actionModeCounter = selectedChapterCount,
                onCancelActionMode = { onAllChapterSelected(false) },
                onSelectAll = { onAllChapterSelected(true) },
                onInvertSelection = { onInvertSelection() },
                titleAlphaProvider = { titleAlpha },
                backgroundAlphaProvider = { backgroundAlpha },
                // KMK -->
                onPaletteScreenClick = onPaletteScreenClick,
                // KMK --> 69 mod
                onMod69Downloads = LocalContext.current.let { ctx -> { mode -> mod69Downloads(ctx, state, mode) } },
                // KMK <--
                // KMK <--
            )
        },
        bottomBar = {
            val selectedChapters = remember(chapters) {
                chapters.filter { it.selected }
            }
            // KMK --> 69 mod VIS-7: bar to pull the chapters panel up
            if (!isAnySelected) {
                Mod69ReadBar(
                    manga = state.manga,
                    chapters = chapters,
                    onRead = onContinueReading,
                    onReadChapter = onChapterClicked,
                    onOpenPanel = { mod69PanelOpen = true }.takeIf { mod69Panel },
                )
            } else {
                // KMK <--
                SharedMangaBottomActionMenu(
                    selected = selectedChapters,
                    onMultiBookmarkClicked = onMultiBookmarkClicked,
                    onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                    onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                    onDownloadChapter = onDownloadChapter,
                    onMultiDeleteClicked = onMultiDeleteClicked,
                    fillFraction = 1f,
                    // KMK -->
                    mod69EntryId = state.manga.id,
                    onMod69ClearSelection = { onAllChapterSelected(false) },
                    // KMK <--
                )
                // KMK -->
            }
            // KMK <--
        },
        // KMK --> 69 mod: back to the chapter you are on
        floatingActionButton = {
            if (!mod69Panel && !isAnySelected) {
                Mod69JumpButton(
                    list = chapterListState,
                    row = {
                        // the chapters are the last rows of the page
                        val (row, rows) = mod69RowOf(listItem, mod69CurrentId)
                        if (row < 0) -1 else chapterListState.layoutInfo.totalItemsCount - rows + row
                    },
                    above = { with(mod69Density) { 100.dp.roundToPx() } },
                )
            }
        },
        // KMK <--
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        // KMK --> 69 mod: the read button is a bar at the bottom now, see Mod69ReadBar
        modifier = Modifier
            .hazeSource(state = hazeState),
        // KMK <--
    ) { contentPadding ->
        val topPadding = contentPadding.calculateTopPadding()
        // KMK --> 69 mod VIS-10: blurred cover behind the whole page
        if (mod69Look == "kaisoku") {
            eu.kanade.presentation.manga.components.Mod69EntryBackdrop(state.manga)
        }
        // KMK <--

        PullRefresh(
            refreshing = state.isRefreshingData,
            onRefresh = onRefresh,
            enabled = !isAnySelected,
            indicatorPadding = PaddingValues(top = topPadding),
        ) {
            val layoutDirection = LocalLayoutDirection.current
            VerticalFastScroller(
                listState = chapterListState,
                topContentPadding = topPadding,
                endContentPadding = contentPadding.calculateEndPadding(layoutDirection),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxHeight(),
                    state = chapterListState,
                    contentPadding = PaddingValues(
                        start = contentPadding.calculateStartPadding(layoutDirection),
                        end = contentPadding.calculateEndPadding(layoutDirection),
                        bottom = contentPadding.calculateBottomPadding(),
                    ),
                ) {
                    item(
                        key = MangaScreenItem.INFO_BOX,
                        contentType = MangaScreenItem.INFO_BOX,
                    ) {
                        // KMK --> 69 mod VIS-10
                        if (mod69Look == "kaisoku") {
                            eu.kanade.presentation.manga.components.Mod69KaisokuHeader(
                                appBarPadding = topPadding,
                                manga = state.manga,
                                sourceName = remember { state.source.getNameForMangaInfo(state.mergedData?.sources) },
                                language = remember {
                                    eu.kanade.presentation.manga.components.mod69LanguageName(state.source.lang)
                                },
                                chapters = remember(chapters) { chapters.map { it.chapter } },
                                onCoverClick = onCoverClicked,
                                onLibraryClick = onAddToLibraryClicked,
                                onLibraryLongClick = onEditCategoryClicked,
                                onSourceClick = onSourceClick,
                                onAuthorClick = { onSearch(it, true) },
                                doSearch = onSearch,
                                librarySearch = librarySearch,
                            )
                            return@item
                        }
                        // KMK <--
                        MangaInfoBox(
                            isTabletUi = false,
                            appBarPadding = topPadding,
                            manga = state.manga,
                            sourceName = remember { state.source.getNameForMangaInfo(state.mergedData?.sources) },
                            isStubSource = remember { state.source is StubSource },
                            // KMK -->
                            isSourceIncognito = remember(state.source, state.mergedData) { state.isSourceIncognito() },
                            // KMK <--
                            onCoverClick = onCoverClicked,
                            doSearch = onSearch,
                            // KMK -->
                            librarySearch = librarySearch,
                            onSourceClick = onSourceClick,
                            onCoverLoaded = onCoverLoaded,
                            coverRatio = coverRatio,
                            // KMK <--
                        )
                    }

                    item(
                        key = MangaScreenItem.ACTION_ROW,
                        contentType = MangaScreenItem.ACTION_ROW,
                    ) {
                        MangaActionRow(
                            favorite = state.manga.favorite,
                            trackingCount = state.trackingCount,
                            nextUpdate = nextUpdate,
                            isUserIntervalMode = state.manga.fetchInterval < 0,
                            onAddToLibraryClicked = onAddToLibraryClicked,
                            onWebViewClicked = onWebViewClicked,
                            onWebViewLongClicked = onWebViewLongClicked,
                            onTrackingClicked = onTrackingClicked,
                            onEditIntervalClicked = onEditIntervalClicked,
                            onEditCategory = onEditCategoryClicked,
                            // SY -->
                            onMergeClicked = onMergeClicked.takeUnless { state.showMergeInOverflow },
                            // SY <--
                            // KMK -->
                            status = state.manga.status,
                            interval = state.manga.fetchInterval,
                            mangaId = state.manga.id,
                            mod69HideLibrary = mod69Look == "kaisoku",
                            // KMK <--
                        )
                    }

                    // SY -->
                    if (metadataDescription != null) {
                        item(
                            key = MangaScreenItem.METADATA_INFO,
                            contentType = MangaScreenItem.METADATA_INFO,
                        ) {
                            metadataDescription(
                                state,
                                onMetadataViewerClicked,
                            ) {
                                onSearch(it, false)
                            }
                        }
                    }
                    // SY <--

                    item(
                        key = MangaScreenItem.DESCRIPTION_WITH_TAG,
                        contentType = MangaScreenItem.DESCRIPTION_WITH_TAG,
                    ) {
                        ExpandableMangaDescription(
                            // KMK: 69 mod, with the pull-up panel the page has room, so the info opens by itself
                            defaultExpandState = mod69Panel || (state.isFromSource && !state.manga.favorite),
                            description = state.manga.description,
                            tagsProvider = { state.manga.genre },
                            notes = state.manga.notes,
                            onTagSearch = onTagSearch,
                            onCopyTagToClipboard = onCopyTagToClipboard,
                            onEditNotes = onEditNotesClicked,
                            // KMK -->
                            dateAdded = state.manga.dateAdded,
                            // KMK <--
                            // SY -->
                            doSearch = onSearch,
                            searchMetadataChips = remember(state.meta, state.source.id, state.manga.genre) {
                                SearchMetadataChips(state.meta, state.source.id, state.manga.genre)
                            },
                            // SY <--
                        )
                    }

                    // KMK -->
                    if (state.source !is StubSource &&
                        relatedMangasEnabled &&
                        state.manga.source != MERGED_SOURCE_ID
                    ) {
                        if (expandRelatedMangas) {
                            if (state.relatedMangasSorted?.isNotEmpty() != false) {
                                item { HorizontalDivider() }
                                item(
                                    key = MangaScreenItem.RELATED_MANGAS,
                                    contentType = MangaScreenItem.RELATED_MANGAS,
                                ) {
                                    Column {
                                        RelatedMangaTitle(
                                            title = stringResource(KMR.strings.pref_source_related_mangas),
                                            subtitle = null,
                                            onClick = onRelatedMangasScreenClick,
                                            onLongClick = null,
                                            modifier = Modifier
                                                .padding(horizontal = MaterialTheme.padding.medium),
                                        )
                                        RelatedMangasRow(
                                            relatedMangas = state.relatedMangasSorted,
                                            getMangaState = getMangaState,
                                            onMangaClick = onRelatedMangaClick,
                                            onMangaLongClick = onRelatedMangaLongClick,
                                        )
                                    }
                                }
                                item { HorizontalDivider() }
                            }
                        } else if (!showRelatedMangasInOverflow) {
                            item(
                                key = MangaScreenItem.RELATED_MANGAS,
                                contentType = MangaScreenItem.RELATED_MANGAS,
                            ) {
                                OutlinedButtonWithArrow(
                                    text = stringResource(KMR.strings.pref_source_related_mangas)
                                        .uppercase(),
                                    onClick = onRelatedMangasScreenClick,
                                )
                            }
                        }
                    }
                    // KMK <--

                    // SY -->
                    if (!state.showRecommendationsInOverflow || state.showMergeWithAnother) {
                        item(
                            key = MangaScreenItem.INFO_BUTTONS,
                            contentType = MangaScreenItem.INFO_BUTTONS,
                        ) {
                            MangaInfoButtons(
                                showRecommendsButton = !state.showRecommendationsInOverflow,
                                showMergeWithAnotherButton = state.showMergeWithAnother,
                                onRecommendClicked = onRecommendClicked,
                                onMergeWithAnotherClicked = onMergeWithAnotherClicked,
                            )
                        }
                    }

                    if (state.pagePreviewsState !is PagePreviewState.Unused && previewsRowCount > 0) {
                        PagePreviewItems(
                            pagePreviewState = state.pagePreviewsState,
                            onOpenPage = onOpenPagePreview,
                            onMorePreviewsClicked = onMorePreviewsClicked,
                            maxWidth = maxWidth,
                            setMaxWidth = { maxWidth = it },
                            rowCount = previewsRowCount,
                        )
                    }
                    // SY <--

                    // KMK --> 69 mod VIS-7: chapters live in the pull-up panel
                    if (mod69Panel) {
                        item(key = "mod69-panel-space") { Spacer(Modifier.height(24.dp)) }
                        return@LazyColumn
                    }
                    // KMK <--
                    item(
                        key = MangaScreenItem.CHAPTER_HEADER,
                        contentType = MangaScreenItem.CHAPTER_HEADER,
                    ) {
                        val missingChapterCount = remember(chapters) {
                            chapters.map { it.chapter.chapterNumber }.missingChaptersCount()
                        }
                        ChapterHeader(
                            enabled = !isAnySelected,
                            chapterCount = chapters.size,
                            missingChapterCount = missingChapterCount,
                            onClick = onFilterClicked,
                        )
                        // KMK --> 69 mod D5
                        if (chapters.size >= 10) {
                            eu.kanade.presentation.manga.components.Mod69ChapterSearchField()
                        }
                        // KMK <--
                    }

                    sharedChapterItems(
                        manga = state.manga,
                        mergedData = state.mergedData,
                        chapters = listItem,
                        isAnyChapterSelected = chapters.fastAny { it.selected },
                        chapterSwipeStartAction = chapterSwipeStartAction,
                        chapterSwipeEndAction = chapterSwipeEndAction,
                        // SY -->
                        alwaysShowReadingProgress = state.alwaysShowReadingProgress,
                        // SY <--
                        onChapterClicked = onChapterClicked,
                        onDownloadChapter = onDownloadChapter,
                        onChapterSelected = onChapterSelected,
                        onChapterSwipe = onChapterSwipe,
                        // KMK -->
                        mod69CurrentId = mod69CurrentId,
                        // KMK <--
                    )
                }
            }
        }
    }

    // KMK --> 69 mod VIS-7
    if (mod69PanelOpen) {
        Mod69EntryPanelSheet(
            state = state,
            chapters = listItem,
            currentId = mod69CurrentId,
            onDismiss = { mod69PanelOpen = false },
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            onChapterSelected = onChapterSelected,
            onChapterSwipe = onChapterSwipe,
            onFilterClicked = onFilterClicked,
            onContinueReading = onContinueReading,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
            selectionMenu = { selected ->
                SharedMangaBottomActionMenu(
                    selected = selected,
                    onMultiBookmarkClicked = onMultiBookmarkClicked,
                    onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                    onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                    onDownloadChapter = onDownloadChapter,
                    onMultiDeleteClicked = onMultiDeleteClicked,
                    fillFraction = 1f,
                    // KMK -->
                    mod69EntryId = state.manga.id,
                    onMod69ClearSelection = { onAllChapterSelected(false) },
                    // KMK <--
                )
            },
        )
    }
    // KMK <--
}

@Composable
private fun MangaScreenLargeImpl(
    state: MangaScreenModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,
    // SY -->
    onMetadataViewerClicked: () -> Unit,
    onEditInfoClicked: () -> Unit,
    onRecommendClicked: () -> Unit,
    onMergedSettingsClicked: () -> Unit,
    onMergeClicked: () -> Unit,
    onMergeWithAnotherClicked: () -> Unit,
    onOpenPagePreview: (Int) -> Unit,
    onMorePreviewsClicked: () -> Unit,
    previewsRowCount: Int,
    // SY <--

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For swipe actions
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,

    // KMK -->
    getMangaState: @Composable ((Manga) -> State<Manga>),
    onClickSourceSettingsClicked: (() -> Unit)?,
    onClearManga: () -> Unit,
    onOpenMangaFolder: (() -> Unit)?,
    onRelatedMangasScreenClick: () -> Unit,
    onRelatedMangaClick: (Manga) -> Unit,
    onRelatedMangaLongClick: (Manga) -> Unit,
    librarySearch: (query: String) -> Unit,
    onSourceClick: () -> Unit,
    onCoverLoaded: (MangaCover) -> Unit,
    coverRatio: MutableFloatState,
    onPaletteScreenClick: () -> Unit,
    hazeState: HazeState,
    // KMK <--
) {
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val (chapters, listItem, isAnySelected) = remember(state) {
        Triple(
            first = state.processedChapters,
            second = state.chapterListItems,
            third = state.isAnySelected,
        )
    }
    // KMK -->
    val mod69CurrentId = rememberMod69CurrentChapter(state.chapters, chapters)
    // KMK <--

    // SY -->
    val metadataDescription = metadataDescription(state.source)
    // SY <--
    // KMK -->
    val uiPreferences = Injekt.get<UiPreferences>()
    val relatedMangasEnabled by Injekt.get<SourcePreferences>().relatedMangas.collectAsState()
    val expandRelatedMangas by uiPreferences.expandRelatedMangas.collectAsState()
    val showRelatedMangasInOverflow by uiPreferences.relatedMangasInOverflow.collectAsState()

    // KMK <--

    val insetPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues()
    var topBarHeight by remember { mutableIntStateOf(0) }

    val chapterListState = rememberLazyListState()

    BackHandler(enabled = isAnySelected) {
        onAllChapterSelected(false)
    }

    Scaffold(
        topBar = {
            val selectedChapterCount = remember(chapters) {
                chapters.count { it.selected }
            }
            MangaToolbar(
                modifier = Modifier.onSizeChanged { topBarHeight = it.height },
                title = state.manga.title,
                hasFilters = state.filterActive,
                navigateUp = navigateUp,
                onClickFilter = onFilterButtonClicked,
                onClickShare = onShareClicked,
                onClickDownload = onDownloadActionClicked,
                onClickEditCategory = onEditCategoryClicked,
                onClickRefresh = onRefresh,
                onClickMigrate = onMigrateClicked,
                onClickEditNotes = onEditNotesClicked,
                // KMK -->
                mod69MangaId = state.manga.id,
                // KMK <--
                onCancelActionMode = { onAllChapterSelected(false) },
                // SY -->
                onClickEditInfo = onEditInfoClicked.takeIf { state.manga.favorite },
                // KMK -->
                onClickSourceSettings = onClickSourceSettingsClicked,
                onClearManga = onClearManga,
                onOpenMangaFolder = onOpenMangaFolder,
                onClickRelatedMangas = onRelatedMangasScreenClick.takeIf {
                    !expandRelatedMangas &&
                        showRelatedMangasInOverflow &&
                        state.manga.source != MERGED_SOURCE_ID
                },
                // KMK <--
                onClickRecommend = onRecommendClicked.takeIf { state.showRecommendationsInOverflow },
                onClickMergedSettings = onMergedSettingsClicked.takeIf { state.manga.source == MERGED_SOURCE_ID },
                onClickMerge = onMergeClicked.takeIf { state.showMergeInOverflow },
                // SY <--
                actionModeCounter = selectedChapterCount,
                onSelectAll = { onAllChapterSelected(true) },
                onInvertSelection = { onInvertSelection() },
                titleAlphaProvider = { 1f },
                backgroundAlphaProvider = { 1f },
                // KMK -->
                onPaletteScreenClick = onPaletteScreenClick,
                // KMK --> 69 mod
                onMod69Downloads = LocalContext.current.let { ctx -> { mode -> mod69Downloads(ctx, state, mode) } },
                // KMK <--
                // KMK <--
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.BottomEnd,
            ) {
                val selectedChapters = remember(chapters) {
                    chapters.filter { it.selected }
                }
                SharedMangaBottomActionMenu(
                    selected = selectedChapters,
                    onMultiBookmarkClicked = onMultiBookmarkClicked,
                    onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                    onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                    onDownloadChapter = onDownloadChapter,
                    onMultiDeleteClicked = onMultiDeleteClicked,
                    fillFraction = 0.5f,
                    // KMK -->
                    mod69EntryId = state.manga.id,
                    onMod69ClearSelection = { onAllChapterSelected(false) },
                    // KMK <--
                )
                // KMK --> 69 mod
                if (!isAnySelected) {
                    Mod69ReadBar(
                        manga = state.manga,
                        chapters = chapters,
                        onRead = onContinueReading,
                        onReadChapter = onChapterClicked,
                    )
                }
                // KMK <--
            }
        },
        // KMK --> 69 mod: back to the chapter you are on
        floatingActionButton = {
            if (!isAnySelected) {
                Mod69JumpButton(
                    list = chapterListState,
                    row = {
                        // the chapters are the last rows of the page
                        val (row, rows) = mod69RowOf(listItem, mod69CurrentId)
                        if (row < 0) -1 else chapterListState.layoutInfo.totalItemsCount - rows + row
                    },
                )
            }
        },
        // KMK <--
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        // KMK --> 69 mod: the read button is a bar at the bottom now, see Mod69ReadBar
        modifier = Modifier
            .hazeSource(state = hazeState),
        // KMK <--
    ) { contentPadding ->
        PullRefresh(
            refreshing = state.isRefreshingData,
            onRefresh = onRefresh,
            enabled = !isAnySelected,
            indicatorPadding = PaddingValues(
                start = insetPadding.calculateStartPadding(layoutDirection),
                top = with(density) { topBarHeight.toDp() },
                end = insetPadding.calculateEndPadding(layoutDirection),
            ),
        ) {
            TwoPanelBox(
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                ),
                startContent = {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = contentPadding.calculateBottomPadding()),
                    ) {
                        MangaInfoBox(
                            isTabletUi = true,
                            appBarPadding = contentPadding.calculateTopPadding(),
                            manga = state.manga,
                            sourceName = remember { state.source.getNameForMangaInfo(state.mergedData?.sources) },
                            isStubSource = remember { state.source is StubSource },
                            // KMK -->
                            isSourceIncognito = remember(state.source, state.mergedData) { state.isSourceIncognito() },
                            // KMK <--
                            onCoverClick = onCoverClicked,
                            doSearch = onSearch,
                            // KMK -->
                            librarySearch = librarySearch,
                            onSourceClick = onSourceClick,
                            onCoverLoaded = onCoverLoaded,
                            coverRatio = coverRatio,
                            // KMK <--
                        )
                        MangaActionRow(
                            favorite = state.manga.favorite,
                            trackingCount = state.trackingCount,
                            nextUpdate = nextUpdate,
                            isUserIntervalMode = state.manga.fetchInterval < 0,
                            onAddToLibraryClicked = onAddToLibraryClicked,
                            onWebViewClicked = onWebViewClicked,
                            onWebViewLongClicked = onWebViewLongClicked,
                            onTrackingClicked = onTrackingClicked,
                            onEditIntervalClicked = onEditIntervalClicked,
                            onEditCategory = onEditCategoryClicked,
                            // SY -->
                            onMergeClicked = onMergeClicked.takeUnless { state.showMergeInOverflow },
                            // SY <--
                            // KMK -->
                            status = state.manga.status,
                            interval = state.manga.fetchInterval,
                            mangaId = state.manga.id,
                            // KMK <--
                        )
                        // SY -->
                        metadataDescription?.invoke(
                            state,
                            onMetadataViewerClicked,
                        ) {
                            onSearch(it, false)
                        }
                        // SY <--
                        ExpandableMangaDescription(
                            defaultExpandState = true,
                            description = state.manga.description,
                            tagsProvider = { state.manga.genre },
                            notes = state.manga.notes,
                            onTagSearch = onTagSearch,
                            onCopyTagToClipboard = onCopyTagToClipboard,
                            onEditNotes = onEditNotesClicked,
                            // KMK -->
                            dateAdded = state.manga.dateAdded,
                            // KMK <--
                            // SY -->
                            doSearch = onSearch,
                            searchMetadataChips = remember(state.meta, state.source.id, state.manga.genre) {
                                SearchMetadataChips(state.meta, state.source.id, state.manga.genre)
                            },
                            // SY <--
                        )
                        // SY -->
                        if (!state.showRecommendationsInOverflow || state.showMergeWithAnother) {
                            MangaInfoButtons(
                                showRecommendsButton = !state.showRecommendationsInOverflow,
                                showMergeWithAnotherButton = state.showMergeWithAnother,
                                onRecommendClicked = onRecommendClicked,
                                onMergeWithAnotherClicked = onMergeWithAnotherClicked,
                            )
                        }
                        if (state.pagePreviewsState !is PagePreviewState.Unused && previewsRowCount > 0) {
                            PagePreviews(
                                pagePreviewState = state.pagePreviewsState,
                                onOpenPage = onOpenPagePreview,
                                onMorePreviewsClicked = onMorePreviewsClicked,
                                rowCount = previewsRowCount,
                            )
                        }
                        // SY <--
                    }
                },
                endContent = {
                    VerticalFastScroller(
                        listState = chapterListState,
                        topContentPadding = contentPadding.calculateTopPadding(),
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxHeight(),
                            state = chapterListState,
                            contentPadding = PaddingValues(
                                top = contentPadding.calculateTopPadding(),
                                bottom = contentPadding.calculateBottomPadding(),
                            ),
                        ) {
                            // KMK -->
                            if (state.source !is StubSource &&
                                relatedMangasEnabled &&
                                state.manga.source != MERGED_SOURCE_ID
                            ) {
                                if (expandRelatedMangas) {
                                    if (state.relatedMangasSorted?.isNotEmpty() != false) {
                                        item(
                                            key = MangaScreenItem.RELATED_MANGAS,
                                            contentType = MangaScreenItem.RELATED_MANGAS,
                                        ) {
                                            Column {
                                                RelatedMangaTitle(
                                                    title = stringResource(KMR.strings.pref_source_related_mangas)
                                                        .uppercase(),
                                                    subtitle = null,
                                                    onClick = onRelatedMangasScreenClick,
                                                    onLongClick = null,
                                                    modifier = Modifier
                                                        .padding(horizontal = MaterialTheme.padding.medium),
                                                )
                                                RelatedMangasRow(
                                                    relatedMangas = state.relatedMangasSorted,
                                                    getMangaState = getMangaState,
                                                    onMangaClick = onRelatedMangaClick,
                                                    onMangaLongClick = onRelatedMangaLongClick,
                                                )
                                            }
                                        }
                                        item { HorizontalDivider() }
                                    }
                                } else if (!showRelatedMangasInOverflow) {
                                    item(
                                        key = MangaScreenItem.RELATED_MANGAS,
                                        contentType = MangaScreenItem.RELATED_MANGAS,
                                    ) {
                                        OutlinedButtonWithArrow(
                                            text = stringResource(KMR.strings.pref_source_related_mangas),
                                            onClick = onRelatedMangasScreenClick,
                                        )
                                    }
                                }
                            }
                            // KMK <--

                            item(
                                key = MangaScreenItem.CHAPTER_HEADER,
                                contentType = MangaScreenItem.CHAPTER_HEADER,
                            ) {
                                val missingChapterCount = remember(chapters) {
                                    chapters.map { it.chapter.chapterNumber }.missingChaptersCount()
                                }
                                ChapterHeader(
                                    enabled = !isAnySelected,
                                    chapterCount = chapters.size,
                                    missingChapterCount = missingChapterCount,
                                    onClick = onFilterButtonClicked,
                                )
                                // KMK --> 69 mod D5
                                if (chapters.size >= 10) {
                                    eu.kanade.presentation.manga.components.Mod69ChapterSearchField()
                                }
                                // KMK <--
                            }

                            sharedChapterItems(
                                manga = state.manga,
                                mergedData = state.mergedData,
                                chapters = listItem,
                                isAnyChapterSelected = chapters.fastAny { it.selected },
                                chapterSwipeStartAction = chapterSwipeStartAction,
                                chapterSwipeEndAction = chapterSwipeEndAction,
                                // SY -->
                                alwaysShowReadingProgress = state.alwaysShowReadingProgress,
                                // SY <--
                                onChapterClicked = onChapterClicked,
                                onDownloadChapter = onDownloadChapter,
                                onChapterSelected = onChapterSelected,
                                onChapterSwipe = onChapterSwipe,
                                // KMK -->
                                mod69CurrentId = mod69CurrentId,
                                // KMK <--
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun SharedMangaBottomActionMenu(
    selected: List<ChapterList.Item>,
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,
    fillFraction: Float,
    modifier: Modifier = Modifier,
    // KMK -->
    mod69EntryId: Long,
    onMod69ClearSelection: () -> Unit,
    // KMK <--
) {
    MangaBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = modifier.fillMaxWidth(fillFraction),
        onBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.chapter }, true)
        }.takeIf { selected.fastAny { !it.chapter.bookmark } },
        onRemoveBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.chapter }, false)
        }.takeIf { selected.fastAll { it.chapter.bookmark } },
        onMarkAsReadClicked = {
            onMultiMarkAsReadClicked(selected.fastMap { it.chapter }, true)
        }.takeIf { selected.fastAny { !it.chapter.read } },
        onMarkAsUnreadClicked = {
            onMultiMarkAsReadClicked(selected.fastMap { it.chapter }, false)
        }.takeIf { selected.fastAny { it.chapter.read || it.chapter.lastPageRead > 0L } },
        onMarkPreviousAsReadClicked = {
            onMarkPreviousAsReadClicked(selected[0].chapter)
        }.takeIf { selected.size == 1 },
        onDownloadClicked = {
            onDownloadChapter!!(selected.toList(), ChapterDownloadAction.START)
        }.takeIf {
            onDownloadChapter != null && selected.fastAny { it.downloadState != Download.State.DOWNLOADED }
        },
        onDeleteClicked = {
            onMultiDeleteClicked(selected.fastMap { it.chapter })
        }.takeIf {
            selected.fastAny { it.downloadState == Download.State.DOWNLOADED }
        },
        // KMK --> 69 mod: redownload / make smaller on the phone
        onMod69RedownloadClicked = { action: ChapterDownloadAction ->
            onDownloadChapter!!(selected.filter { it.downloadState == Download.State.DOWNLOADED }, action)
        }.takeIf {
            onDownloadChapter != null && selected.fastAny { it.downloadState == Download.State.DOWNLOADED }
        },
        // FRK-19
        mod69More = { close ->
            eu.kanade.presentation.manga.components.Mod69ChapterEditMenu(
                entryId = mod69EntryId,
                chapters = selected.fastMap { it.chapter },
                onClose = close,
                onDone = onMod69ClearSelection,
            )
        },
        // KMK <--
    )
}

private fun LazyListScope.sharedChapterItems(
    manga: Manga,
    mergedData: MergedMangaData?,
    chapters: List<ChapterList>,
    isAnyChapterSelected: Boolean,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    // SY -->
    alwaysShowReadingProgress: Boolean,
    // SY <--
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,
    // KMK --> 69 mod VIS-7
    mod69CurrentId: Long? = null,
    // KMK <--
) {
    // KMK --> 69 mod D4: chapters as a grid of numbered tiles
    val mod69Columns = uy.kohesive.injekt.Injekt
        .get<LibraryPreferences>()
        .mod69ChapterGridColumns()
        .get()
    if (mod69Columns > 0) {
        val rows = eu.kanade.presentation.manga.components.Mod69ChapterSearch.filter(chapters)
            .filterIsInstance<ChapterList.Item>()
            .chunked(mod69Columns)
        items(
            items = rows,
            key = { row -> "chapter-grid-${row.first().id}" },
            contentType = { MangaScreenItem.CHAPTER },
        ) { row ->
            val haptic = LocalHapticFeedback.current
            eu.kanade.presentation.manga.components.Mod69ChapterGridRow(
                items = row,
                columns = mod69Columns,
                label = { item ->
                    if (item.chapter.chapterNumber >= 0) {
                        formatChapterNumber(item.chapter.chapterNumber)
                    } else {
                        item.chapter.mod69Name.take(6)
                    }
                },
                onClick = { item ->
                    onChapterItemClick(
                        chapterItem = item,
                        isAnyChapterSelected = isAnyChapterSelected,
                        onToggleSelection = { onChapterSelected(item, !item.selected, false) },
                        onChapterClicked = onChapterClicked,
                    )
                },
                onLongClick = { item ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onChapterSelected(item, !item.selected, true)
                },
                currentId = mod69CurrentId,
            )
        }
        return
    }
    val mod69ChapterThumbs = uy.kohesive.injekt.Injekt
        .get<LibraryPreferences>()
        .mod69ChapterThumbs()
        .get()
    // KMK <--
    items(
        // KMK --> 69 mod D5
        items = eu.kanade.presentation.manga.components.Mod69ChapterSearch.filter(chapters),
        // KMK <--
        key = { item ->
            when (item) {
                // KMK: using hashcode to prevent edge-cases where the missing count might duplicate,
                // especially on merged manga
                is ChapterList.MissingCount -> "missing-count-${item.hashCode()}"
                is ChapterList.Item -> "chapter-${item.id}"
            }
        },
        contentType = { MangaScreenItem.CHAPTER },
    ) { item ->
        val haptic = LocalHapticFeedback.current

        when (item) {
            is ChapterList.MissingCount -> {
                MissingChapterCountListItem(count = item.count)
            }
            is ChapterList.Item -> {
                // KMK --> 69 mod P14: first-page picture of downloaded chapters
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    if (mod69ChapterThumbs && item.downloadState == Download.State.DOWNLOADED) {
                        eu.kanade.presentation.manga.components.Mod69ChapterThumb(
                            manga = (mergedData?.manga?.get(item.chapter.mangaId) ?: manga),
                            chapter = item.chapter,
                        )
                    }
                    // KMK <--
                    MangaChapterListItem(
                        // KMK -->
                        modifier = Modifier.weight(1f),
                        // KMK <--
                        mod69IsCurrent = item.id == mod69CurrentId,
                        title = if (manga.displayMode == Manga.CHAPTER_DISPLAY_NUMBER) {
                            stringResource(
                                MR.strings.display_mode_chapter,
                                formatChapterNumber(item.chapter.chapterNumber),
                            )
                        } else {
                            /* KMK --> */ item.chapter.mod69Name /* KMK <-- */
                        },
                        date = item.chapter.dateUpload
                            .takeIf { it > 0L }
                            ?.let {
                                // SY -->
                                if (manga.isEhBasedManga()) {
                                    MetadataUtil.EX_DATE_FORMAT
                                        .format(ZonedDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()))
                                } else {
                                    relativeDateText(item.chapter.dateUpload)
                                }
                                // SY <--
                            },
                        readProgress = item.chapter.lastPageRead
                            .takeIf {
                                /* SY --> */(!item.chapter.read || alwaysShowReadingProgress)/* SY <-- */ && it > 0L
                            }
                            ?.let {
                                stringResource(
                                    MR.strings.chapter_progress,
                                    it + 1,
                                )
                            },
                        scanlator = item.chapter.scanlator.takeIf {
                            !it.isNullOrBlank() /* SY --> */ && item.showScanlator /* SY <-- */
                        },
                        // SY -->
                        sourceName = item.sourceName,
                        // SY <--
                        read = item.chapter.read,
                        bookmark = item.chapter.bookmark,
                        selected = item.selected,
                        downloadIndicatorEnabled =
                        !isAnyChapterSelected && !(mergedData?.manga?.get(item.chapter.mangaId) ?: manga).isLocal(),
                        downloadStateProvider = { item.downloadState },
                        downloadProgressProvider = { item.downloadProgress },
                        chapterSwipeStartAction = chapterSwipeStartAction,
                        chapterSwipeEndAction = chapterSwipeEndAction,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onChapterSelected(item, !item.selected, true)
                        },
                        onClick = {
                            onChapterItemClick(
                                chapterItem = item,
                                isAnyChapterSelected = isAnyChapterSelected,
                                onToggleSelection = { onChapterSelected(item, !item.selected, false) },
                                onChapterClicked = onChapterClicked,
                            )
                        },
                        onDownloadClick = if (onDownloadChapter != null) {
                            { onDownloadChapter(listOf(item), it) }
                        } else {
                            null
                        },
                        onChapterSwipe = {
                            onChapterSwipe(item, it)
                        },
                    )
                    // KMK -->
                }
                // KMK <--
            }
        }
    }
}

private fun onChapterItemClick(
    chapterItem: ChapterList.Item,
    isAnyChapterSelected: Boolean,
    onToggleSelection: (Boolean) -> Unit,
    onChapterClicked: (Chapter) -> Unit,
) {
    when {
        chapterItem.selected -> onToggleSelection(false)
        isAnyChapterSelected -> onToggleSelection(true)
        else -> onChapterClicked(chapterItem.chapter)
    }
}

// SY -->
typealias MetadataDescriptionComposable = @Composable (
    state: MangaScreenModel.State.Success,
    openMetadataViewer: () -> Unit,
    search: (String) -> Unit,
) -> Unit

@Composable
fun metadataDescription(source: Source): MetadataDescriptionComposable? {
    val metadataSource = remember(source.id) { source.getMainSource<MetadataSource<*, *>>() }
    return remember(metadataSource) {
        when (metadataSource) {
            is EHentai -> { state, openMetadataViewer, search ->
                EHentaiDescription(state, openMetadataViewer, search)
            }
            is MangaDex -> { state, openMetadataViewer, _ ->
                MangaDexDescription(state, openMetadataViewer)
            }
            is NHentai -> { state, openMetadataViewer, _ ->
                NHentaiDescription(state, openMetadataViewer)
            }
            is EightMuses -> { state, openMetadataViewer, _ ->
                EightMusesDescription(state, openMetadataViewer)
            }
            is Pururin -> { state, openMetadataViewer, _ ->
                PururinDescription(state, openMetadataViewer)
            }
            is Lanraragi -> { state, openMetadataViewer, _ ->
                LanraragiDescription(state, openMetadataViewer)
            }
            else -> null
        }
    }
}
// SY <--

// KMK --> 69 mod
private fun mod69Downloads(context: android.content.Context, state: MangaScreenModel.State.Success, mode: String) {
    if (mode == "folder") {
        mod69PickDownloadFolder(context, state.manga)
        return
    }
    if (mode == "noresize") {
        val excluded = eu.kanade.tachiyomi.data.download.Mod69PageQuality.toggleEntryExcluded(state.manga.id)
        android.widget.Toast.makeText(
            context,
            if (excluded) "This entry's downloads won't be made smaller" else "This entry's downloads can be made smaller again",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
        return
    }
    val downloaded = state.chapters
        .filter { it.downloadState == Download.State.DOWNLOADED }
        .map { it.chapter }
    if (downloaded.isEmpty()) return
    when (mode) {
        "convert" -> eu.kanade.tachiyomi.data.download.Mod69PageQuality.convertLocal(downloaded)
        else -> eu.kanade.tachiyomi.data.download.Mod69PageQuality.redownload(downloaded, mode)
    }
}
// KMK <--

// KMK --> 69 mod: choose the entry's download folder (one of its categories or the source folder)
private fun mod69PickDownloadFolder(context: android.content.Context, manga: tachiyomi.domain.manga.model.Manga) {
    val folders = eu.kanade.tachiyomi.data.download.Mod69DownloadFolders
    kotlinx.coroutines.MainScope().launch {
        val choices = folders.choices(manga)
        val current = folders.folderOf(manga.source, manga.ogTitle)
        val checked = choices.indexOfFirst { it.second == current }.coerceAtLeast(0)
        com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
            .setTitle("Download folder")
            .setSingleChoiceItems(choices.map { it.first }.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                val source = uy.kohesive.injekt.Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(manga.source)
                    ?: return@setSingleChoiceItems
                kotlinx.coroutines.MainScope().launch {
                    val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { folders.moveEntry(context, manga, source, choices[which].second) }.getOrDefault(false)
                    }
                    uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.data.download.DownloadCache>().invalidateCache()
                    android.widget.Toast.makeText(
                        context,
                        if (ok) "Downloads are now in: " + choices[which].first else "Moving failed",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
// KMK <--

// KMK --> 69 mod VIS-7: Kaisoku-style panel with Chapters / Pages / Bookmarks

private val mod69VolumeRegex = Regex("""(?i)\bvol(?:ume)?\.?\s*(\d+(?:\.\d+)?)""")

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Mod69EntryPanelSheet(
    state: MangaScreenModel.State.Success,
    chapters: List<ChapterList>,
    currentId: Long?,
    onDismiss: () -> Unit,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,
    onFilterClicked: () -> Unit,
    onContinueReading: () -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
    selectionMenu: @Composable (List<ChapterList.Item>) -> Unit,
) {
    val context = LocalContext.current
    val items = remember(chapters) { chapters.filterIsInstance<ChapterList.Item>() }
    var tab by rememberSaveable { mutableStateOf(0) }
    val groups = remember(chapters) {
        val out = mutableListOf<Pair<String?, MutableList<ChapterList>>>()
        chapters.forEach { entry ->
            val vol = (entry as? ChapterList.Item)?.chapter?.name
                ?.let { mod69VolumeRegex.find(it)?.groupValues?.get(1) }
            if (out.isEmpty() || (entry is ChapterList.Item && out.last().first != vol)) {
                out.add(vol to mutableListOf())
            }
            out.last().second.add(entry)
        }
        out
    }
    fun openPage(chapterId: Long, page: Int) {
        // the panel stays open behind the reader, so Back returns to it
        context.startActivity(
            eu.kanade.tachiyomi.ui.reader.ReaderActivity.newIntent(context, state.manga.id, chapterId, page),
        )
    }
    val listState = rememberLazyListState()
    // hold a chapter to select: the panel stays open and shows the selection itself
    val selected = remember(items) { items.filter { it.selected } }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = false)
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = {
            if (selected.isNotEmpty()) onAllChapterSelected(false)
            onDismiss()
        },
        sheetState = sheetState,
        // Back first ends the selection, only then closes the panel
        properties = androidx.compose.material3.ModalBottomSheetProperties(shouldDismissOnBackPress = selected.isEmpty()),
        contentWindowInsets = { WindowInsets(0) },
    ) {
        BackHandler(enabled = selected.isNotEmpty()) { onAllChapterSelected(false) }
        CompositionLocalProvider(LocalMod69InSheet provides true) {
            // the lower end of the panel is below the screen while it is only pulled up halfway;
            // the read button and the selection buttons stay at the end you can see
            // How far that end is below the screen while the panel is at the very top. The rest is read from the panel
            // itself while things are placed: a measured place is always one frame late, which made the button shake
            var atTop by remember { mutableIntStateOf(0) }
            fun sheetTop() = runCatching { sheetState.requireOffset() }.getOrDefault(0f).roundToInt()
            fun below() = atTop + sheetTop()
            var barHeight by remember { mutableIntStateOf(0) }
            var panelHeight by remember { mutableIntStateOf(0) }
            val barSpace = with(LocalDensity.current) { barHeight.toDp() }
            val root = LocalView.current
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.92f)
                    .onGloballyPositioned { place ->
                        panelHeight = place.size.height
                        atTop = place.positionInWindow().y.roundToInt() + place.size.height - root.rootView.height - sheetTop()
                    },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (selected.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { onAllChapterSelected(false) }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(MR.strings.action_cancel))
                            }
                            Text(
                                stringResource(KMR.strings.mod69_selected_n, selected.size),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f).padding(start = 4.dp),
                            )
                            IconButton(onClick = { onAllChapterSelected(true) }) {
                                Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(MR.strings.action_select_all))
                            }
                            IconButton(onClick = onInvertSelection) {
                                Icon(Icons.Rounded.FlipToBack, contentDescription = stringResource(MR.strings.action_select_inverse))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            eu.kanade.tachiyomi.ui.mod69.Mod69Tabs(
                                options = listOf(
                                    0 to stringResource(KMR.strings.mod69_panel_tab_chapters),
                                    1 to stringResource(KMR.strings.mod69_panel_tab_pages),
                                    2 to stringResource(KMR.strings.mod69_panel_tab_bookmarks),
                                ),
                                selected = tab,
                                onPick = { tab = it },
                                modifier = Modifier.weight(1f),
                            )
                            androidx.compose.material3.IconButton(onClick = onFilterClicked) {
                                Icon(Icons.Outlined.FilterList, contentDescription = null)
                            }
                        }
                    }
                    when (tab) {
                        0 -> Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = barSpace),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                item(key = "mod69-panel-search") {
                                    eu.kanade.presentation.manga.components.Mod69ChapterSearchField()
                                }
                                groups.forEachIndexed { index, (vol, list) ->
                                    if (vol != null) {
                                        item(key = "mod69-vol-$index-$vol") {
                                            Text(
                                                text = stringResource(KMR.strings.mod69_panel_volume, vol),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                                            )
                                        }
                                    }
                                    sharedChapterItems(
                                        manga = state.manga,
                                        mergedData = state.mergedData,
                                        chapters = list,
                                        isAnyChapterSelected = selected.isNotEmpty(),
                                        chapterSwipeStartAction = chapterSwipeStartAction,
                                        chapterSwipeEndAction = chapterSwipeEndAction,
                                        alwaysShowReadingProgress = state.alwaysShowReadingProgress,
                                        onChapterClicked = onChapterClicked,
                                        onDownloadChapter = onDownloadChapter,
                                        onChapterSelected = onChapterSelected,
                                        onChapterSwipe = onChapterSwipe,
                                        mod69CurrentId = currentId,
                                    )
                                }
                            }
                            if (selected.isEmpty()) {
                                Mod69JumpButton(
                                    list = listState,
                                    row = {
                                        // the search box, then every volume with its title
                                        var before = 1
                                        var found = -1
                                        for ((vol, list) in groups) {
                                            if (vol != null) before++
                                            val (row, rows) = mod69RowOf(list, currentId)
                                            if (row >= 0) {
                                                found = before + row
                                                break
                                            }
                                            before += rows
                                        }
                                        found
                                    },
                                    below = ::below,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset { IntOffset(0, -(below().coerceIn(0, (panelHeight - barHeight).coerceAtLeast(0)))) }
                                        .padding(end = 16.dp, bottom = barSpace + 12.dp),
                                )
                            }
                        }
                        1 -> Box(modifier = Modifier.weight(1f).padding(bottom = barSpace)) {
                            eu.kanade.presentation.manga.components.Mod69PagesTab(
                                manga = state.manga,
                                chapters = remember(items) { items.map { it.chapter } },
                                isDownloaded = { chapter ->
                                    items.firstOrNull { it.id == chapter.id }?.downloadState == Download.State.DOWNLOADED
                                },
                                onOpenPage = { chapter, page -> openPage(chapter.id, page) },
                            )
                        }
                        else -> Box(modifier = Modifier.weight(1f).padding(bottom = barSpace)) {
                            eu.kanade.presentation.manga.components.Mod69BookmarksTab(
                                mangaId = state.manga.id,
                                onOpenPage = ::openPage,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset { IntOffset(0, -(below().coerceIn(0, (panelHeight - barHeight).coerceAtLeast(0)))) }
                        .fillMaxWidth()
                        .onSizeChanged { barHeight = it.height },
                ) {
                    if (selected.isEmpty()) {
                        Mod69ReadBar(
                            manga = state.manga,
                            chapters = items,
                            onRead = onContinueReading,
                            onReadChapter = onChapterClicked,
                            isPlain = true,
                        )
                    } else {
                        selectionMenu(selected)
                    }
                }
            }
        }
    }
}
// KMK <--
