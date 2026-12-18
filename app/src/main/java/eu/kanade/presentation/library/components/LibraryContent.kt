package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.tachiyomi.ui.library.LibraryItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.api.get
import kotlin.time.Duration.Companion.seconds

@Composable
fun LibraryContent(
    categories: List<Category>,
    // KMK -->
    activeCategoryIndex: Int,
    // KMK <--
    searchQuery: String?,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    currentPage: Int,
    hasActiveFilters: Boolean,
    showPageTabs: Boolean,
    onChangeCurrentPage: (Int) -> Unit,
    onClickManga: (Long) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onToggleSelection: (Category, LibraryManga) -> Unit,
    onToggleRangeSelection: (Category, LibraryManga) -> Unit,
    onRefresh: () -> Boolean,
    onGlobalSearchClicked: () -> Unit,
    getItemCountForCategory: (Category) -> Int?,
    getDisplayMode: (Int) -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    getItemsForCategory: (Category) -> List<LibraryItem>,
    // KMK -->
    onSearchQueryChange: (String?) -> Unit = {},
    // KMK <--
) {
    // KMK --> 69 mod: half-screen category panel over the library
    var mod69PanelOpen by Mod69LibraryPanel::open
    val pagerState = rememberPagerState(currentPage) { categories.size }
    // 69 mod L1: all categories on one page (not while searching)
    val mod69OnePagePref by androidx.compose.runtime.remember {
        uy.kohesive.injekt.Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>().mod69OnePageLibrary()
    }.collectAsState()
    val mod69OnePage = mod69OnePagePref && searchQuery.isNullOrEmpty() && categories.size > 1
    val mod69GridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // S6: entries that are in the library more than once (same title), for the "Duplicate" badge
    val mod69DupBadge by androidx.compose.runtime.remember {
        uy.kohesive.injekt.Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>().mod69BadgeDuplicate()
    }.collectAsState()
    val mod69AllItems = if (mod69DupBadge) categories.flatMap(getItemsForCategory) else emptyList()
    val mod69Duplicates = androidx.compose.runtime.remember(mod69AllItems.map { it.id }) {
        mod69AllItems.distinctBy { it.id }
            .groupBy { mod69DuplicateKey(it.libraryManga.manga.title) }
            .filter { (key, group) -> key.isNotEmpty() && group.size > 1 }
            .values.flatten().map { it.id }.toSet()
    }
    // LB-2 / LB-5 / VIS-2 / VIS-4
    val mod69Prefs = remember { uy.kohesive.injekt.Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>() }
    val mod69ChipsOn by mod69Prefs.mod69QuickChips().collectAsState()
    val mod69TilesOn by mod69Prefs.mod69CategoryTiles().collectAsState()
    val mod69SwitcherOn by mod69Prefs.mod69FloatingSwitcher().collectAsState()
    val mod69BigTitleOn by mod69Prefs.mod69BigTitle().collectAsState()
    val mod69TilesMode = mod69TilesOn && !mod69OnePage && searchQuery.isNullOrEmpty() && categories.size > 1
    val mod69OpenTile = if (mod69TilesMode) {
        categories.indexOfFirst { it.id == Mod69LibraryState.openTile }
    } else {
        -1
    }
    val mod69TilePager = rememberPagerState(0) { 1 }
    val mod69Header = remember { Mod69CollapsingHeader() }
    androidx.activity.compose.BackHandler(enabled = mod69TilesMode && mod69OpenTile >= 0) {
        Mod69LibraryState.openTile = null
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalMod69Duplicates provides mod69Duplicates) {
        Box(modifier = Modifier.fillMaxSize()) {
            // KMK <--
            Column(
                modifier = Modifier.padding(
                    top = contentPadding.calculateTopPadding(),
                    start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
                )
                    // KMK -->
                    .then(
                        if (mod69BigTitleOn && selection.isEmpty()) {
                            Modifier.nestedScroll(mod69Header.connection)
                        } else {
                            Modifier
                        },
                    ),
                // KMK <--
            ) {
                val scope = rememberCoroutineScope()
                var isRefreshing by remember(pagerState.currentPage) { mutableStateOf(false) }

                // KMK -->
                if (mod69BigTitleOn && selection.isEmpty()) {
                    Mod69BigTitleHeader(
                        searchQuery = searchQuery,
                        onSearchQueryChange = onSearchQueryChange,
                        modifier = mod69Header.modifier(),
                    )
                }
                if (mod69ChipsOn) {
                    Mod69QuickChips(modifier = Modifier.padding(vertical = 4.dp))
                }
                if (mod69TilesMode && mod69OpenTile < 0) {
                    Mod69CategoryTiles(
                        categories = categories,
                        getItemsForCategory = getItemsForCategory,
                        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                        onOpen = { index ->
                            Mod69LibraryState.openTile = categories[index].id
                            onChangeCurrentPage(index)
                        },
                    )
                    return@Column
                }
                // KMK <--

                if (!mod69OnePage && /* KMK --> */ !mod69TilesMode && /* KMK <-- */ showPageTabs && categories.isNotEmpty() && (categories.size > 1 || !categories.first().isSystemCategory)) {
                    LaunchedEffect(categories) {
                        // KMK -->
                        val targetPage = when {
                            categories.isEmpty() -> 0
                            activeCategoryIndex != pagerState.currentPage -> activeCategoryIndex.coerceAtMost(categories.size - 1)
                            pagerState.currentPage >= categories.size -> categories.size - 1
                            else -> pagerState.currentPage
                        }
                        if (targetPage != pagerState.currentPage) {
                            pagerState.scrollToPage(targetPage)
                        }
                        // KMK <--
                    }
                    LibraryTabs(
                        categories = categories,
                        pagerState = pagerState,
                        getItemCountForCategory = getItemCountForCategory,
                        onTabItemClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(it)
                            }
                        },
                        // KMK -->
                        onOpenCategoryPanel = { mod69PanelOpen = !mod69PanelOpen },
                        // KMK <--
                    )
                }

                PullRefresh(
                    refreshing = isRefreshing,
                    enabled = selection.isEmpty(),
                    onRefresh = {
                        val started = onRefresh()
                        if (!started) return@PullRefresh
                        scope.launch {
                            // Fake refresh status but hide it after a second as it's a long running task
                            isRefreshing = true
                            delay(1.seconds)
                            isRefreshing = false
                        }
                    },
                ) {
                    // KMK -->
                    if (mod69OnePage) {
                        Mod69OnePageLibrary(
                            categories = categories,
                            gridState = mod69GridState,
                            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                            selection = selection,
                            getDisplayMode = getDisplayMode,
                            getColumnsForOrientation = getColumnsForOrientation,
                            getItemsForCategory = getItemsForCategory,
                            onClickContinueReading = onContinueReadingClicked,
                            onClickManga = { category, manga ->
                                if (selection.isNotEmpty()) {
                                    onToggleSelection(category, manga)
                                } else {
                                    onClickManga(manga.manga.id)
                                }
                            },
                            onLongClickManga = onToggleRangeSelection,
                        )
                        return@PullRefresh
                    }
                    if (mod69TilesMode && mod69OpenTile >= 0) {
                        LibraryPager(
                            state = mod69TilePager,
                            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                            hasActiveFilters = hasActiveFilters,
                            selection = selection,
                            searchQuery = searchQuery,
                            onGlobalSearchClicked = onGlobalSearchClicked,
                            getCategoryForPage = { categories[mod69OpenTile] },
                            getDisplayMode = getDisplayMode,
                            getColumnsForOrientation = getColumnsForOrientation,
                            getItemsForCategory = getItemsForCategory,
                            onClickManga = { category, manga ->
                                if (selection.isNotEmpty()) {
                                    onToggleSelection(category, manga)
                                } else {
                                    onClickManga(manga.manga.id)
                                }
                            },
                            onLongClickManga = onToggleRangeSelection,
                            onClickContinueReading = onContinueReadingClicked,
                        )
                        return@PullRefresh
                    }
                    // KMK <--
                    LibraryPager(
                        state = pagerState,
                        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                        hasActiveFilters = hasActiveFilters,
                        selection = selection,
                        searchQuery = searchQuery,
                        onGlobalSearchClicked = onGlobalSearchClicked,
                        getCategoryForPage = { page -> categories[page] },
                        getDisplayMode = getDisplayMode,
                        getColumnsForOrientation = getColumnsForOrientation,
                        getItemsForCategory = getItemsForCategory,
                        onClickManga = { category, manga ->
                            if (selection.isNotEmpty()) {
                                onToggleSelection(category, manga)
                            } else {
                                onClickManga(manga.manga.id)
                            }
                        },
                        onLongClickManga = onToggleRangeSelection,
                        onClickContinueReading = onContinueReadingClicked,
                    )
                }

                LaunchedEffect(pagerState.currentPage) {
                    // KMK -->
                    if (mod69TilesMode) return@LaunchedEffect
                    // KMK <--
                    onChangeCurrentPage(pagerState.currentPage)
                }
            }
            // KMK -->
            val mod69Scope = rememberCoroutineScope()
            val mod69OnePageIndex by androidx.compose.runtime.remember(categories, mod69OnePage) {
                androidx.compose.runtime.derivedStateOf {
                    val first = mod69GridState.firstVisibleItemIndex
                    categories.indices.lastOrNull { i ->
                        (Mod69OnePage.headerIndex[categories[i].id] ?: Int.MAX_VALUE) <= first
                    } ?: 0
                }
            }
            val mod69CurrentIndex = when {
                mod69TilesMode -> mod69OpenTile
                mod69OnePage -> mod69OnePageIndex
                else -> pagerState.currentPage
            }.coerceIn(0, categories.lastIndex.coerceAtLeast(0))
            val mod69Go: (Int) -> Unit = { index ->
                val target = index.coerceIn(0, categories.lastIndex)
                when {
                    mod69TilesMode -> {
                        Mod69LibraryState.openTile = categories[target].id
                        onChangeCurrentPage(target)
                    }
                    mod69OnePage -> mod69Scope.launch {
                        categories.getOrNull(target)?.let { category ->
                            Mod69OnePage.headerIndex[category.id]?.let { mod69GridState.scrollToItem(it) }
                        }
                    }
                    else -> mod69Scope.launch { pagerState.animateScrollToPage(target) }
                }
            }
            if (mod69SwitcherOn && categories.size > 1 && selection.isEmpty() && searchQuery.isNullOrEmpty() &&
                !(mod69TilesMode && mod69OpenTile < 0) && !mod69PanelOpen
            ) {
                Mod69FloatingSwitcher(
                    name = categories[mod69CurrentIndex].name.ifBlank {
                        tachiyomi.presentation.core.i18n.stringResource(tachiyomi.i18n.MR.strings.label_default)
                    },
                    canGoUp = mod69CurrentIndex > 0,
                    canGoDown = mod69CurrentIndex < categories.lastIndex,
                    onUp = { mod69Go(mod69CurrentIndex - 1) },
                    onDown = { mod69Go(mod69CurrentIndex + 1) },
                    onName = { mod69PanelOpen = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
                )
            }
            if (mod69PanelOpen && categories.size > 1) {
                Mod69CategoryPanel(
                    categories = categories,
                    currentIndex = mod69CurrentIndex,
                    getItemCountForCategory = getItemCountForCategory,
                    onPick = { index ->
                        mod69Scope.launch {
                            if (mod69TilesMode) {
                                mod69Go(index)
                            } else if (mod69OnePage) {
                                categories.getOrNull(index)?.let { category ->
                                    Mod69OnePage.headerIndex[category.id]?.let { mod69GridState.scrollToItem(it) }
                                }
                            } else {
                                pagerState.scrollToPage(index)
                            }
                        }
                    },
                    onDismiss = { mod69PanelOpen = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = contentPadding.calculateBottomPadding()),
                )
            }
        }
    }
    // KMK <--
}

// KMK -->
/** Same rule as "Find duplicates": title without (...) / [...] and without spaces or punctuation. */
internal fun mod69DuplicateKey(title: String): String = title.lowercase()
    .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
    .replace(Regex("[^\\p{L}\\p{N}]"), "")
// KMK <--
