package eu.kanade.tachiyomi.ui.mod69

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.animesource.model.SAnime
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
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelLibrary
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelReaderScreen
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69Novels
import eu.kanade.tachiyomi.ui.mod69.novel.rememberMod69NovelFolderPicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = actions,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding -> content(padding) }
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
                Text(stringResource(KMR.strings.mod69_history_empty_anime), modifier = Modifier.padding(padding).padding(16.dp))
            }
            LazyColumn(contentPadding = padding) {
                items(list, key = { "${it.sourceId}|${it.url}" }) { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                navigator.push(Mod69AnimeDetailsScreen(item.sourceId, sAnimeOf(item.url, item.title, item.thumbnail)))
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        AnimeCover(item.thumbnail, item.sourceId, Modifier.width(44.dp).height(62.dp).clip(RoundedCornerShape(4.dp)))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${item.episodeName} · ${formatDate(item.at)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = {
                            Mod69Anime.removeHistory(context, item)
                            tick++
                        }) { Icon(Icons.Outlined.Close, contentDescription = null) }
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
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.FilterList, contentDescription = stringResource(MR.strings.action_filter))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuLabel(stringResource(MR.strings.action_sort))
                    listOf(
                        Mod69NovelLibrary.SORT_TITLE to KMR.strings.mod69_anime_sort_title,
                        Mod69NovelLibrary.SORT_RECENT to KMR.strings.mod69_novels_sort_recent,
                        Mod69NovelLibrary.SORT_PROGRESS to KMR.strings.mod69_novels_sort_progress,
                    ).forEach { (key, label) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            leadingIcon = { RadioButton(selected = s.sort == key, onClick = null) },
                            onClick = { Mod69NovelLibrary.setSort(context, key) },
                        )
                    }
                    HorizontalDivider()
                    MenuLabel(stringResource(MR.strings.action_filter))
                    listOf(
                        Mod69NovelLibrary.FILTER_ALL to KMR.strings.mod69_anime_all,
                        Mod69NovelLibrary.FILTER_UNREAD to KMR.strings.mod69_novels_filter_unread,
                        Mod69NovelLibrary.FILTER_READING to KMR.strings.mod69_novels_filter_reading,
                        Mod69NovelLibrary.FILTER_FINISHED to KMR.strings.mod69_novels_filter_finished,
                    ).forEach { (key, label) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            leadingIcon = { RadioButton(selected = s.filter == key, onClick = null) },
                            onClick = { Mod69NovelLibrary.setFilter(context, key) },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(KMR.strings.mod69_anime_edit_categories)) },
                        onClick = {
                            menu = false
                            editCategories = true
                        },
                    )
                }
            }
            IconButton(onClick = pick) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(KMR.strings.mod69_novels_pick))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(MR.strings.action_search_hint)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            // 69 mod CMP-OT-2: online novels (from plugins) and your own books
            var mode by remember { mutableIntStateOf(0) }
            androidx.compose.material3.PrimaryTabRow(selectedTabIndex = mode) {
                androidx.compose.material3.Tab(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    text = { Text(stringResource(KMR.strings.mod69_novels_online)) },
                )
                androidx.compose.material3.Tab(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    text = { Text(stringResource(KMR.strings.mod69_novels_books_tab)) },
                )
            }
            if (mode == 0) {
                eu.kanade.tachiyomi.ui.mod69.novel.Mod69OnlineNovelsGrid(query)
            } else {
                Mod69NovelBookList(PaddingValues(0.dp), query = query)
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
private fun MenuLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun NovelUpdates() {
    KindScaffold(tab = Mod69Kind.Tab.UPDATES) { padding ->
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
        var mode by remember { mutableIntStateOf(0) }
        Column(Modifier.padding(padding).fillMaxSize()) {
            androidx.compose.material3.PrimaryTabRow(selectedTabIndex = mode) {
                androidx.compose.material3.Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text(stringResource(KMR.strings.mod69_novels_online)) })
                androidx.compose.material3.Tab(selected = mode == 1, onClick = { mode = 1 }, text = { Text(stringResource(KMR.strings.mod69_novels_books_tab)) })
            }
            if (mode == 0) {
                eu.kanade.tachiyomi.ui.mod69.novel.Mod69OnlineNovelHistory()
                return@Column
            }
            if (list.isEmpty()) {
                Text(stringResource(KMR.strings.mod69_history_empty_novels), modifier = Modifier.padding(16.dp))
            }
            LazyColumn {
                items(list, key = { it.first }) { (uri, name, at) ->
                    val progress = Mod69Novels.progress(context, uri)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { navigator.push(Mod69NovelReaderScreen(uri, name)) }
                            .padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name.substringBeforeLast('.'), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                formatDate(at) + if (progress > 0) " · $progress%" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = {
                            Mod69Novels.removeRecent(context, uri)
                            tick++
                        }) { Icon(Icons.Outlined.Close, contentDescription = null) }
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
