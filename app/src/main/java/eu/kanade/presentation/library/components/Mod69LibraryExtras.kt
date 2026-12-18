package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.ui.library.LibraryItem
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryUpdate
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.LibrarySort
import tachiyomi.domain.library.model.plus
import tachiyomi.domain.library.model.sort
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.roundToInt
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

// KMK -->
/** 69 mod: small library extras (quick chips, category tiles, floating switcher, big title, header tools). */
object Mod69LibraryState {
    /** LB-5: id of the category opened from the tiles page, or null while the tiles are shown. */
    var openTile by mutableStateOf<Long?>(null)

    /** VIS-4: true while the big title is folded away (the top bar then shows the title again). */
    var bigTitleFolded by mutableStateOf(false)
}

/** LB-2: one-tap chips for the usual filters. Each chip sets one filter, tapping it again clears it. */
@Composable
fun Mod69QuickChips(modifier: Modifier = Modifier) {
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val unread by prefs.filterUnread.collectAsState()
    val started by prefs.filterStarted.collectAsState()
    val downloaded by prefs.filterDownloaded.collectAsState()
    val completed by prefs.filterCompleted.collectAsState()
    val bookmarked by prefs.filterBookmarked.collectAsState()
    val tagsIn by prefs.mod69FilterTagsIn().collectAsState()
    val tagsOut by prefs.mod69FilterTagsOut().collectAsState()
    val sources by prefs.mod69FilterSources().collectAsState()

    data class Chip(val label: StringResource, val pref: Preference<TriState>, val value: TriState, val now: TriState)
    val chips = listOf(
        Chip(MR.strings.action_filter_unread, prefs.filterUnread, TriState.ENABLED_IS, unread),
        Chip(KMR.strings.mod69_chip_in_progress, prefs.filterStarted, TriState.ENABLED_IS, started),
        Chip(KMR.strings.mod69_chip_not_started, prefs.filterStarted, TriState.ENABLED_NOT, started),
        Chip(MR.strings.label_downloaded, prefs.filterDownloaded, TriState.ENABLED_IS, downloaded),
        Chip(MR.strings.completed, prefs.filterCompleted, TriState.ENABLED_IS, completed),
        Chip(MR.strings.action_filter_bookmarked, prefs.filterBookmarked, TriState.ENABLED_IS, bookmarked),
    )
    val anyOn = chips.any { it.now != TriState.DISABLED } ||
        tagsIn.isNotEmpty() || tagsOut.isNotEmpty() || sources.isNotEmpty()

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        if (anyOn) {
            item(key = "mod69-chip-clear") {
                FilterChip(
                    selected = false,
                    onClick = {
                        chips.forEach { it.pref.set(TriState.DISABLED) }
                        prefs.mod69FilterTagsIn().set(emptySet())
                        prefs.mod69FilterTagsOut().set(emptySet())
                        prefs.mod69FilterSources().set(emptySet())
                    },
                    label = { Text(stringResource(KMR.strings.mod69_chip_clear)) },
                    leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, Modifier.size(16.dp)) },
                )
            }
        }
        chips.forEach { chip ->
            item(key = "mod69-chip-${chip.label.hashCode()}-${chip.value}") {
                val on = chip.now == chip.value
                FilterChip(
                    selected = on,
                    onClick = { chip.pref.set(if (on) TriState.DISABLED else chip.value) },
                    label = { Text(stringResource(chip.label)) },
                )
            }
        }
        if (tagsIn.isNotEmpty() || tagsOut.isNotEmpty()) {
            item(key = "mod69-chip-tags") {
                FilterChip(
                    selected = true,
                    onClick = {
                        prefs.mod69FilterTagsIn().set(emptySet())
                        prefs.mod69FilterTagsOut().set(emptySet())
                    },
                    label = { Text(stringResource(KMR.strings.mod69_chip_tags, tagsIn.size + tagsOut.size)) },
                    trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, Modifier.size(16.dp)) },
                )
            }
        }
        if (sources.isNotEmpty()) {
            item(key = "mod69-chip-sources") {
                FilterChip(
                    selected = true,
                    onClick = { prefs.mod69FilterSources().set(emptySet()) },
                    label = { Text(stringResource(KMR.strings.mod69_chip_sources, sources.size)) },
                    trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, Modifier.size(16.dp)) },
                )
            }
        }
    }
}

/** LB-5: one tile per category with its name, count and a few covers. */
@Composable
fun Mod69CategoryTiles(
    categories: List<Category>,
    getItemsForCategory: (Category) -> List<LibraryItem>,
    contentPadding: PaddingValues,
    onOpen: (Int) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 8.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(categories, key = { _, it -> "mod69-tile-${it.id}" }) { index, category ->
            val items = getItemsForCategory(category)
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpen(index) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(3) { slot ->
                        val manga = items.getOrNull(slot)?.libraryManga?.manga
                        Box(modifier = Modifier.weight(1f)) {
                            if (manga != null) {
                                MangaCover.Book(
                                    data = DomainMangaCover(
                                        mangaId = manga.id,
                                        sourceId = manga.source,
                                        isMangaFavorite = manga.favorite,
                                        ogUrl = manga.thumbnailUrl,
                                        lastModified = manga.coverLastModified,
                                    ),
                                    shape = RoundedCornerShape(6.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = category.name.ifBlank { stringResource(MR.strings.label_default) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = items.size.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** VIS-2: floating ↑ name ↓ pill to step through categories. Tapping the name opens the category list. */
@Composable
fun Mod69FloatingSwitcher(
    name: String,
    canGoUp: Boolean,
    canGoDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onName: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onUp, enabled = canGoUp) {
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = null)
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onName)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
            IconButton(onClick = onDown, enabled = canGoDown) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null)
            }
        }
    }
}

/**
 * VIS-4: folds the big title away while the list scrolls down and brings it back when scrolling up.
 * The header is moved up and cut, so the list below gets the space.
 */
class Mod69CollapsingHeader {
    init {
        // a new header starts open, so the small title must hide again
        Mod69LibraryState.bigTitleFolded = false
    }

    private var height = 0
    private var offset by mutableFloatStateOf(0f)

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val h = height.toFloat()
            if (h <= 0f) return Offset.Zero
            val new = (offset + available.y).coerceIn(-h, 0f)
            val used = new - offset
            offset = new
            Mod69LibraryState.bigTitleFolded = new <= -h + 1f
            return Offset(0f, used)
        }
    }

    fun modifier(): Modifier = Modifier
        .clipToBounds()
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            height = placeable.height
            val shift = offset.roundToInt().coerceAtLeast(-placeable.height)
            layout(placeable.width, placeable.height + shift) {
                placeable.place(0, shift)
            }
        }
}

/** VIS-4: big "Library" title with the search box right under it. */
@Composable
fun Mod69BigTitleHeader(
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(MR.strings.label_library),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        OutlinedTextField(
            value = searchQuery.orEmpty(),
            onValueChange = { onSearchQueryChange(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(MR.strings.action_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (!searchQuery.isNullOrEmpty()) {
                    IconButton(
                        onClick = {
                            onSearchQueryChange(null)
                            focusManager.clearFocus()
                        },
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        )
    }
}

/** The library's sort choices, in the same order as the Sort tab. */
internal fun mod69SortChoices(): List<Pair<StringResource, LibrarySort.Type>> = listOf(
    MR.strings.action_sort_alpha to LibrarySort.Type.Alphabetical,
    MR.strings.action_sort_total to LibrarySort.Type.TotalChapters,
    MR.strings.action_sort_last_read to LibrarySort.Type.LastRead,
    MR.strings.action_sort_last_manga_update to LibrarySort.Type.LastUpdate,
    MR.strings.action_sort_unread_count to LibrarySort.Type.UnreadCount,
    MR.strings.action_sort_latest_chapter to LibrarySort.Type.LatestChapter,
    MR.strings.action_sort_chapter_fetch_date to LibrarySort.Type.ChapterFetchDate,
    MR.strings.action_sort_date_added to LibrarySort.Type.DateAdded,
    KMR.strings.mod69_sort_downloaded to LibrarySort.Type.Mod69Downloaded,
    KMR.strings.mod69_sort_source to LibrarySort.Type.Mod69SourceName,
    MR.strings.action_sort_random to LibrarySort.Type.Random,
)

/** VIS-3: sort button (e.g. "Title ↓") and refresh button for one category header. */
@Composable
fun Mod69HeaderTools(category: Category) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val enabled by prefs.mod69HeaderTools().collectAsState()
    val grouping by prefs.groupLibraryBy.collectAsState()
    if (!enabled || grouping != LibraryGroup.BY_DEFAULT || category.id < 0) return
    var menuOpen by remember { mutableStateOf(false) }
    val sort = category.sort
    val choices = remember { mod69SortChoices() }
    val label = choices.firstOrNull { it.second == sort.type }?.first ?: MR.strings.action_sort_alpha
    val arrow = when {
        sort.type == LibrarySort.Type.Random -> ""
        sort.isAscending -> " ↑"
        else -> " ↓"
    }

    fun setSort(type: LibrarySort.Type, direction: LibrarySort.Direction) {
        scope.launch {
            withIOContext {
                Injekt.get<CategoryRepository>().updatePartial(
                    CategoryUpdate(id = category.id, flags = category.flags + type + direction),
                )
            }
        }
    }

    Box {
        TextButton(onClick = { menuOpen = true }) {
            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                text = stringResource(label) + arrow,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            choices.forEach { (res, type) ->
                val current = sort.type == type
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(res) + if (current && type != LibrarySort.Type.Random) arrow else "",
                            fontWeight = if (current) FontWeight.Bold else null,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        val direction = when {
                            type == LibrarySort.Type.Random -> LibrarySort.Direction.Ascending
                            current -> if (sort.isAscending) LibrarySort.Direction.Descending else LibrarySort.Direction.Ascending
                            else -> sort.direction
                        }
                        setSort(type, direction)
                    },
                )
            }
        }
    }
    IconButton(
        onClick = {
            val started = LibraryUpdateJob.startNow(context, category)
            context.toast(
                if (started) {
                    context.stringResource(KMR.strings.mod69_updating_category, category.name)
                } else {
                    context.stringResource(MR.strings.update_already_running)
                },
            )
        },
    ) {
        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}
// KMK <--
