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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeDetailsScreen
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeSavedGrid
import eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeSourcesList
import eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelBookList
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
    var reload by remember { mutableIntStateOf(0) }
    KindScaffold(
        tab = Mod69Kind.Tab.LIBRARY,
        actions = {
            IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, contentDescription = null) }
        },
    ) { padding ->
        WithAnimeSources(reload) {
            Mod69AnimeSavedGrid(reload, Modifier.padding(padding).fillMaxSize())
        }
    }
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

/** New episodes of your saved anime; kept while you switch tabs. */
private object AnimeUpdatesState {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var job: Job? = null
    var items by mutableStateOf<List<Mod69Anime.NewEpisode>?>(null)
    var failed by mutableStateOf<List<String>>(emptyList())
    var progress by mutableStateOf<Pair<Int, Int>?>(null)

    fun check(context: android.content.Context) {
        if (job?.isActive == true) return
        job = scope.launch {
            progress = 0 to 0
            val (list, bad) = runCatching { Mod69Anime.unwatched(context) { i, n -> progress = i to n } }
                .getOrDefault(emptyList<Mod69Anime.NewEpisode>() to emptyList())
            items = list
            failed = bad
            progress = null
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
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        if (AnimeUpdatesState.items == null) AnimeUpdatesState.check(context.applicationContext)
    }
    KindScaffold(
        tab = Mod69Kind.Tab.UPDATES,
        actions = {
            IconButton(onClick = { AnimeUpdatesState.check(context.applicationContext) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
            }
        },
    ) { padding ->
        val progress = AnimeUpdatesState.progress
        val items = AnimeUpdatesState.items
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (progress != null) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(KMR.strings.mod69_anime_updates_checking, progress.first + 1, progress.second),
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            AnimeUpdatesState.failed.takeIf { it.isNotEmpty() }?.let {
                Text(
                    stringResource(KMR.strings.mod69_anime_updates_failed, it.joinToString()),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            val shown = remember(items, tick) {
                items.orEmpty().filterNot { Mod69Anime.isWatched(context, it.saved.sourceId, it.episode.url) }
            }
            if (items != null && shown.isEmpty() && progress == null) {
                Text(stringResource(KMR.strings.mod69_anime_updates_empty), modifier = Modifier.padding(16.dp))
            }
            LazyColumn {
                items(shown, key = { "${it.saved.sourceId}|${it.saved.url}|${it.episode.url}" }) { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                navigator.push(
                                    Mod69AnimeDetailsScreen(
                                        item.saved.sourceId,
                                        sAnimeOf(item.saved.url, item.saved.title, item.saved.thumbnail),
                                    ),
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        AnimeCover(
                            item.saved.thumbnail,
                            item.saved.sourceId,
                            Modifier.width(44.dp).height(62.dp).clip(RoundedCornerShape(4.dp)),
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(item.saved.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(item.episode.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            formatDate(item.episode.date_upload).takeIf { it.isNotEmpty() }?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = {
                            Mod69Anime.setWatched(context, item.saved.sourceId, item.episode.url, true)
                            tick++
                        }) {
                            Icon(Icons.Outlined.Check, contentDescription = stringResource(KMR.strings.mod69_anime_mark_watched))
                        }
                    }
                }
            }
        }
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
    val pick = rememberMod69NovelFolderPicker()
    KindScaffold(
        tab = Mod69Kind.Tab.LIBRARY,
        actions = {
            IconButton(onClick = pick) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(KMR.strings.mod69_novels_pick))
            }
        },
    ) { padding ->
        Mod69NovelBookList(padding)
    }
}

@Composable
private fun NovelUpdates() {
    KindScaffold(tab = Mod69Kind.Tab.UPDATES) { padding ->
        Text(stringResource(KMR.strings.mod69_novels_no_updates), modifier = Modifier.padding(padding).padding(16.dp))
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
        if (list.isEmpty()) {
            Text(stringResource(KMR.strings.mod69_history_empty_novels), modifier = Modifier.padding(padding).padding(16.dp))
        }
        LazyColumn(contentPadding = padding) {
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
    val pick = rememberMod69NovelFolderPicker()
    KindScaffold(tab = Mod69Kind.Tab.BROWSE) { padding ->
        Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(KMR.strings.mod69_novels_browse_text))
            TextButton(onClick = pick) { Text(stringResource(KMR.strings.mod69_novels_pick)) }
        }
    }
}
// KMK <--
