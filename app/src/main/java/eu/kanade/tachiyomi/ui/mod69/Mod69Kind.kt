package eu.kanade.tachiyomi.ui.mod69

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.widget.Mod69ShortOptions
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.ui.mod69.anime.AnimeCover
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69Anime
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeCategoriesDialog
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeDetailsScreen
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeLibraryActions
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeLibraryBody
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeSourcesList
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeUpdatesActions
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeUpdatesBody
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69CategoriesDialog
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelBookList
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelChapterActivity
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelLibrary
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelReaderScreen
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69Novels
import eu.kanade.tachiyomi.ui.mod69.novel.rememberMod69NovelFolderPicker
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.DateFormat
import java.util.Date

// KMK -->
/**
 * 69 mod CMP-UI-4 (step 1a): one switch picks what the Library, Updates, History and Browse tabs show.
 * Manga is the normal app; Anime and Novels use their own lists for now.
 */
object Mod69Kind {
    const val MANGA = "manga"
    const val ANIME = "anime"
    const val NOVELS = "novels"

    enum class Tab { LIBRARY, UPDATES, HISTORY, BROWSE }

    private val prefs by lazy { Injekt.get<UiPreferences>() }

    fun set(kind: String) = prefs.mod69ContentKind().set(kind)

    /** The kind the tabs show now. Turning the switch off always goes back to manga. */
    @Composable
    fun current(): String {
        val switchPref = remember { prefs.mod69KindSwitch() }
        val kindPref = remember { prefs.mod69ContentKind() }
        val on by remember { switchPref.changes() }.collectAsState(switchPref.get())
        val kind by remember { kindPref.changes() }.collectAsState(kindPref.get())
        return if (on) kind else MANGA
    }

    @Composable
    fun switchShown(): Boolean {
        val switchPref = remember { prefs.mod69KindSwitch() }
        val on by remember { switchPref.changes() }.collectAsState(switchPref.get())
        return on
    }
}

@Composable
private fun kindLabel(kind: String) = stringResource(
    when (kind) {
        Mod69Kind.ANIME -> KMR.strings.mod69_kind_anime
        Mod69Kind.NOVELS -> KMR.strings.mod69_kind_novels
        else -> KMR.strings.mod69_kind_manga
    },
)

/** "Manga ▾": tap to switch to Anime or Novels. */
@Composable
fun Mod69KindButton(modifier: Modifier = Modifier) {
    val kind = Mod69Kind.current()
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { open = true }
                .padding(start = 4.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
        ) {
            Text(kindLabel(kind), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(Mod69Kind.MANGA, Mod69Kind.ANIME, Mod69Kind.NOVELS).forEach { k ->
                DropdownMenuItem(
                    text = { Text(kindLabel(k)) },
                    trailingIcon = { if (k == kind) Icon(Icons.Outlined.Check, contentDescription = null) },
                    onClick = {
                        open = false
                        Mod69Kind.set(k)
                    },
                )
            }
        }
    }
}

/** What a tab shows when Anime or Novels is picked. */
@Composable
fun Mod69KindTabContent(kind: String, tab: Mod69Kind.Tab) {
    when (kind) {
        Mod69Kind.ANIME -> when (tab) {
            Mod69Kind.Tab.LIBRARY -> AnimeLibrary()
            Mod69Kind.Tab.UPDATES -> AnimeUpdates()
            Mod69Kind.Tab.HISTORY -> AnimeHistory()
            Mod69Kind.Tab.BROWSE -> AnimeBrowse()
        }
        else -> when (tab) {
            Mod69Kind.Tab.LIBRARY -> NovelLibrary()
            Mod69Kind.Tab.UPDATES -> NovelUpdates()
            Mod69Kind.Tab.HISTORY -> NovelHistory()
            Mod69Kind.Tab.BROWSE -> NovelBrowse()
        }
    }
}

@Composable
private fun tabLabel(tab: Mod69Kind.Tab) = stringResource(
    when (tab) {
        Mod69Kind.Tab.LIBRARY -> MR.strings.label_library
        Mod69Kind.Tab.UPDATES -> MR.strings.label_recent_updates
        Mod69Kind.Tab.HISTORY -> MR.strings.label_recent_manga
        Mod69Kind.Tab.BROWSE -> MR.strings.browse
    },
)

@Composable
private fun KindScaffold(
    tab: Mod69Kind.Tab,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                titleContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Mod69KindButton()
                        Text(
                            " · " + tabLabel(tab),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = actions,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        CompositionLocalProvider(LocalMod69ListEnd provides padding.calculateBottomPadding()) {
            content(
                PaddingValues(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                ),
            )
        }
    }
}

/** Loads the anime extensions once, then shows [content]. */
@Composable
private fun WithAnimeSources(reload: Int, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(reload) {
        loading = true
        runCatching { Mod69Anime.load(context, force = reload > 0) }
        loading = false
    }
    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        content()
    }
}

// ---------- Anime ----------

@Composable
private fun AnimeLibrary() {
    var searching by remember { mutableStateOf(false) }
    var editCategories by remember { mutableStateOf(false) }
    KindScaffold(
        tab = Mod69Kind.Tab.LIBRARY,
        actions = {
            Mod69AnimeLibraryActions(onSearch = { searching = !searching }, onEditCategories = { editCategories = true })
        },
    ) { padding ->
        WithAnimeSources(0) {
            Mod69AnimeLibraryBody(padding, searching, onCloseSearch = { searching = false })
        }
    }
    if (editCategories) Mod69AnimeCategoriesDialog { editCategories = false }
}

@Composable
private fun AnimeBrowse() {
    var reload by remember { mutableIntStateOf(0) }
    KindScaffold(
        tab = Mod69Kind.Tab.BROWSE,
        actions = {
            IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, contentDescription = null) }
        },
    ) { padding ->
        WithAnimeSources(reload) {
            Mod69AnimeSourcesList(Modifier.padding(padding).fillMaxSize())
        }
    }
}

private fun formatDate(time: Long): String =
    if (time <= 0L) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))

private fun sAnimeOf(sourceUrl: String, title: String, thumbnail: String?) = SAnime.create().apply {
    url = sourceUrl
    this.title = title
    thumbnail_url = thumbnail
}

@Composable
private fun AnimeUpdates() {
    KindScaffold(tab = Mod69Kind.Tab.UPDATES, actions = { Mod69AnimeUpdatesActions() }) { padding ->
        WithAnimeSources(0) { Mod69AnimeUpdatesBody(padding) }
    }
}

@Composable
private fun AnimeHistory() {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    var tick by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val list = remember(tick) { Mod69Anime.history(context) }
    KindScaffold(
        tab = Mod69Kind.Tab.HISTORY,
        actions = {
            if (list.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(KMR.strings.mod69_clear_history))
                }
            }
        },
    ) { padding ->
        WithAnimeSources(0) {
            if (list.isEmpty()) {
                Mod69Empty(Icons.Rounded.History, stringResource(KMR.strings.mod69_history_empty_anime), Modifier.padding(padding))
                return@WithAnimeSources
            }
            LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = Mod69Look.listPadding) {
                list.groupBy { formatDate(it.at) }.forEach { (day, group) ->
                    item(key = "day $day") { Mod69Heading(day) }
                    itemsIndexed(group, key = { _, it -> "${it.sourceId}|${it.url}" }) { i, item ->
                        Mod69Line(
                            isFirst = i == 0,
                            isLast = i == group.lastIndex,
                            title = item.title,
                            subtitle = item.episodeName,
                            modifier = Modifier.animateItem(),
                            onClick = {
                                navigator.push(Mod69AnimeDetailsScreen(item.sourceId, sAnimeOf(item.url, item.title, item.thumbnail)))
                            },
                            end = {
                                IconButton(onClick = {
                                    Mod69Anime.removeHistory(context, item)
                                    tick++
                                }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(MR.strings.action_delete)) }
                            },
                        ) { AnimeCover(item.thumbnail, item.sourceId, Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp))) }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        ClearDialog(
            onDismiss = { confirmClear = false },
            onConfirm = {
                Mod69Anime.clearHistory(context)
                confirmClear = false
                tick++
            },
        )
    }
}

@Composable
private fun ClearDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.mod69_clear_history)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(MR.strings.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}

// ---------- Novels ----------

@Composable
private fun NovelLibrary() {
    val context = LocalContext.current
    val pick = rememberMod69NovelFolderPicker()
    val store by Mod69NovelLibrary.state(context).collectAsState()
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var editCategories by remember { mutableStateOf(false) }
    val s = store ?: Mod69NovelLibrary.Store()
    KindScaffold(
        tab = Mod69Kind.Tab.LIBRARY,
        actions = {
            IconButton(onClick = {
                searching = !searching
                if (!searching) query = ""
            }) { Icon(Icons.Outlined.Search, contentDescription = stringResource(MR.strings.action_search)) }
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Outlined.FilterList, contentDescription = stringResource(MR.strings.action_filter))
            }
            IconButton(onClick = pick) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(KMR.strings.mod69_novels_pick))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (searching) {
                Mod69SearchField(
                    value = query,
                    onValueChange = { query = it },
                    onClose = { searching = false },
                )
            }
            // 69 mod CMP-OT-2: online novels (from plugins) and your own books
            var mode by rememberSaveable { mutableIntStateOf(0) }
            NovelKinds(mode) { mode = it }
            if (mode == 0) {
                eu.kanade.tachiyomi.ui.mod69.novel.Mod69OnlineNovelsGrid(query)
            } else {
                Mod69NovelBookList(PaddingValues(0.dp), query = query)
            }
        }
    }
    if (menu) {
        Mod69Sheet(
            title = stringResource(MR.strings.action_filter),
            subtitle = stringResource(KMR.strings.mod69_novels_books_tab),
            onDismissRequest = { menu = false },
        ) {
            Mod69Heading(stringResource(MR.strings.action_sort))
            Mod69ShortOptions(
                options = listOf(
                    Mod69NovelLibrary.SORT_TITLE to stringResource(KMR.strings.mod69_anime_sort_title),
                    Mod69NovelLibrary.SORT_RECENT to stringResource(KMR.strings.mod69_novels_sort_recent),
                    Mod69NovelLibrary.SORT_PROGRESS to stringResource(KMR.strings.mod69_novels_sort_progress),
                ),
                selected = s.sort,
                onPick = { Mod69NovelLibrary.setSort(context, it) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Mod69Heading(stringResource(MR.strings.action_filter))
            Mod69ShortOptions(
                options = listOf(
                    Mod69NovelLibrary.FILTER_ALL to stringResource(KMR.strings.mod69_anime_all),
                    Mod69NovelLibrary.FILTER_UNREAD to stringResource(KMR.strings.mod69_novels_filter_unread),
                    Mod69NovelLibrary.FILTER_READING to stringResource(KMR.strings.mod69_novels_filter_reading),
                    Mod69NovelLibrary.FILTER_FINISHED to stringResource(KMR.strings.mod69_novels_filter_finished),
                ),
                selected = s.filter,
                onPick = { Mod69NovelLibrary.setFilter(context, it) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            FilledTonalButton(
                onClick = {
                    menu = false
                    editCategories = true
                },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                Text(stringResource(KMR.strings.mod69_anime_edit_categories))
            }
        }
    }
    if (editCategories) {
        Mod69CategoriesDialog(
            categories = s.categories,
            onAdd = { Mod69NovelLibrary.addCategory(context, it) },
            onRename = { old, new -> Mod69NovelLibrary.renameCategory(context, old, new) },
            onDelete = { Mod69NovelLibrary.deleteCategory(context, it) },
            onMove = { name, up -> Mod69NovelLibrary.moveCategory(context, name, up) },
            onDismiss = { editCategories = false },
        )
    }
}

@Composable
private fun NovelKinds(mode: Int, onPick: (Int) -> Unit) {
    Mod69Tabs(
        options = listOf(
            0 to stringResource(KMR.strings.mod69_novels_online),
            1 to stringResource(KMR.strings.mod69_novels_books_tab),
        ),
        selected = mode,
        onPick = onPick,
        icon = { if (it == 0) Icons.Rounded.Public else Icons.Rounded.Folder },
    )
}

@Composable
private fun NovelUpdates() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    KindScaffold(
        tab = Mod69Kind.Tab.UPDATES,
        actions = {
            IconButton(
                onClick = {
                    scope.launch {
                        val ids = withIOContext {
                            Injekt.get<GetLibraryManga>().await().map { it.manga }
                                .filter { Mod69NovelChapterActivity.isNovelSource(it.source) }.map { it.id }.distinct()
                        }
                        if (ids.isEmpty()) return@launch
                        val hasStarted = LibraryUpdateJob.startNow(context, mangaIds = ids)
                        context.toast(if (hasStarted) MR.strings.updating_library else MR.strings.update_already_running)
                    }
                },
            ) { Icon(Icons.Outlined.Refresh, contentDescription = stringResource(MR.strings.action_update_library)) }
        },
    ) { padding ->
        eu.kanade.tachiyomi.ui.mod69.novel.Mod69OnlineNovelUpdates(Modifier.padding(padding))
    }
}

@Composable
private fun NovelHistory() {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    var tick by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val list = remember(tick) { Mod69Novels.recent(context) }
    KindScaffold(
        tab = Mod69Kind.Tab.HISTORY,
        actions = {
            if (list.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(KMR.strings.mod69_clear_history))
                }
            }
        },
    ) { padding ->
        var mode by rememberSaveable { mutableIntStateOf(0) }
        Column(Modifier.padding(padding).fillMaxSize()) {
            NovelKinds(mode) { mode = it }
            if (mode == 0) {
                eu.kanade.tachiyomi.ui.mod69.novel.Mod69OnlineNovelHistory()
                return@Column
            }
            if (list.isEmpty()) {
                Mod69Empty(Icons.Rounded.History, stringResource(KMR.strings.mod69_history_empty_novels))
                return@Column
            }
            LazyColumn(contentPadding = Mod69Look.listPadding) {
                list.groupBy { formatDate(it.third) }.forEach { (day, group) ->
                    item(key = "day $day") { Mod69Heading(day) }
                    itemsIndexed(group, key = { _, it -> it.first }) { i, (uri, name) ->
                        val progress = Mod69Novels.progress(context, uri)
                        val title = name.substringBeforeLast('.')
                        Mod69Line(
                            isFirst = i == 0,
                            isLast = i == group.lastIndex,
                            title = title,
                            titleLines = 2,
                            note = "$progress%".takeIf { progress > 0 },
                            progress = progress / 100f,
                            modifier = Modifier.animateItem(),
                            onClick = { navigator.push(Mod69NovelReaderScreen(uri, name)) },
                            end = {
                                IconButton(onClick = {
                                    Mod69Novels.removeRecent(context, uri)
                                    tick++
                                }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(MR.strings.action_delete)) }
                            },
                        ) { Mod69BookPicture(title) }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        ClearDialog(
            onDismiss = { confirmClear = false },
            onConfirm = {
                Mod69Novels.clearRecent(context)
                confirmClear = false
                tick++
            },
        )
    }
}

@Composable
private fun NovelBrowse() {
    KindScaffold(tab = Mod69Kind.Tab.BROWSE) { padding ->
        eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelBrowseBody(padding)
    }
}
// KMK <--
