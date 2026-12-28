package eu.kanade.tachiyomi.ui.mod69.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.jsplugin.model.JsPlugin
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.mod69.Mod69CoverTile
import eu.kanade.tachiyomi.ui.mod69.Mod69Dot
import eu.kanade.tachiyomi.ui.mod69.Mod69Empty
import eu.kanade.tachiyomi.ui.mod69.Mod69Heading
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.ui.mod69.Mod69Look
import eu.kanade.tachiyomi.ui.mod69.Mod69SearchField
import eu.kanade.tachiyomi.ui.mod69.Mod69Tabs
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.Mod69Loading
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod CMP-OT-2 (step 2a): the Browse tab while Novels is picked.
 * Sources = installed novel plugins; Extensions = plugin repos and the plugins they offer.
 */
private const val LNREADER_REPO = "https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"

@Composable
fun Mod69NovelBrowseBody(padding: PaddingValues) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.padding(padding).fillMaxSize()) {
        Mod69Tabs(
            options = listOf(
                0 to stringResource(MR.strings.label_sources),
                1 to stringResource(MR.strings.label_extensions),
                2 to stringResource(KMR.strings.mod69_novels_books_tab),
            ),
            selected = tab,
            onPick = { tab = it },
            icon = {
                when (it) {
                    0 -> Icons.Rounded.Public
                    1 -> Icons.Rounded.Extension
                    else -> Icons.Rounded.Folder
                }
            },
        )
        when (tab) {
            0 -> SourcesList(onExtensions = { tab = 1 })
            1 -> ExtensionsList()
            else -> BooksFolder()
        }
    }
}

@Composable
private fun SourcesList(onExtensions: () -> Unit) {
    val manager = remember { Injekt.get<JsPluginManager>() }
    val navigator = LocalNavigator.currentOrThrow
    val sources by manager.jsSources.collectAsState()
    if (sources.isEmpty()) {
        Mod69Empty(
            Icons.Rounded.Extension,
            stringResource(KMR.strings.mod69_novels_no_sources),
            action = stringResource(MR.strings.label_extensions),
            onAction = onExtensions,
        )
        return
    }
    val sorted = sources.sortedBy { it.name.lowercase() }
    LazyColumn(contentPadding = Mod69Look.listPadding) {
        itemsIndexed(sorted, key = { _, it -> it.id }) { i, source ->
            Mod69Line(
                isFirst = i == 0,
                isLast = i == sorted.lastIndex,
                title = source.name,
                subtitle = LocaleHelper.getLocalizedDisplayName(source.lang),
                onClick = { navigator.push(BrowseSourceScreen(source.id, GetRemoteManga.QUERY_POPULAR)) },
                end = {
                    if (source.supportsLatest) {
                        FilledTonalButton(onClick = { navigator.push(BrowseSourceScreen(source.id, GetRemoteManga.QUERY_LATEST)) }) {
                            Text(stringResource(MR.strings.latest))
                        }
                    }
                },
            ) {
                val plugin = (source as? eu.kanade.tachiyomi.jsplugin.source.JsSource)?.plugin
                if (plugin != null) PluginIcon(manager.getIconUrl(plugin), source.name) else Mod69Dot(name = source.name)
            }
        }
    }
}

@Composable
private fun ExtensionsList() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { Injekt.get<JsPluginManager>() }
    val repos by manager.repositories.collectAsState()
    val available by manager.availablePlugins.collectAsState()
    val installed by manager.installedPlugins.collectAsState()
    val loading by manager.isLoading.collectAsState()
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var addRepo by remember { mutableStateOf(false) }

    LaunchedEffect(repos.size) { if (repos.isNotEmpty()) manager.refreshAvailablePlugins() }

    fun run(id: String, action: suspend () -> Boolean) {
        busy = id
        scope.launch {
            val result = runCatching { action() }
            if (result.getOrDefault(false) != true) {
                val why = result.exceptionOrNull()?.let { "\n${it::class.simpleName}: ${it.message}" }.orEmpty()
                context.toast(context.stringResource(KMR.strings.mod69_novels_ext_failed) + why, android.widget.Toast.LENGTH_LONG)
            }
            busy = null
        }
    }

    // installed first (with updates), then the rest grouped by language
    val installedIds = installed.map { it.plugin.id }.toSet()
    val installedShown = installed.filter { query.isBlank() || it.plugin.name.contains(query, true) }
    val rest = available
        .filter { it.id !in installedIds }
        .filter { query.isBlank() || it.name.contains(query, true) || it.site.contains(query, true) }
        .groupBy { it.lang.trim().ifBlank { "?" } }
        .toSortedMap()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = Mod69Look.listPadding) {
        if (repos.isEmpty()) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(20.dp),
                ) {
                    val ink = MaterialTheme.colorScheme.onPrimaryContainer
                    Text(stringResource(KMR.strings.mod69_novels_no_repos), color = ink, style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { manager.addRepository("LNReader", LNREADER_REPO) }) {
                        Text(stringResource(KMR.strings.mod69_novels_add_lnreader))
                    }
                    Text(LNREADER_REPO, style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.7f))
                }
            }
        } else {
            item { Mod69SearchField(value = query, onValueChange = { query = it }) }
        }
        if (installedShown.isNotEmpty()) {
            item { Mod69Heading(stringResource(KMR.strings.mod69_novels_installed, installedShown.size)) }
            itemsIndexed(installedShown, key = { _, it -> "inst:" + it.plugin.id }) { i, inst ->
                PluginRow(
                    plugin = inst.plugin,
                    iconUrl = manager.getIconUrl(inst.plugin),
                    version = inst.installedVersion,
                    busy = busy == inst.plugin.id,
                    isFirst = i == 0,
                    isLast = i == installedShown.lastIndex,
                ) {
                    if (manager.hasUpdate(inst)) {
                        FilledTonalButton(onClick = { run(inst.plugin.id) { manager.updatePlugin(inst) } }) {
                            Text(stringResource(MR.strings.ext_update))
                        }
                    }
                    IconButton(onClick = { run(inst.plugin.id) { manager.uninstallPlugin(inst.plugin.id) } }) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.ext_uninstall))
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
                Mod69Heading(stringResource(KMR.strings.mod69_novels_repos), Modifier.weight(1f))
                if (loading) {
                    CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), strokeWidth = 2.dp)
                } else if (repos.isNotEmpty()) {
                    IconButton(onClick = { scope.launch { manager.refreshAvailablePlugins(forceRefresh = true) } }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(MR.strings.ext_update))
                    }
                }
            }
        }
        itemsIndexed(repos, key = { _, it -> "repo:" + it.url }) { i, repo ->
            Mod69Line(
                isFirst = i == 0,
                isLast = false,
                title = repo.name,
                subtitle = repo.url,
                end = {
                    IconButton(onClick = { manager.removeRepository(repo.url) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                    }
                    Switch(checked = repo.enabled, onCheckedChange = { manager.setRepositoryEnabled(repo.url, it) })
                },
            )
        }
        item {
            Mod69Line(
                isFirst = repos.isEmpty(),
                isLast = true,
                title = stringResource(KMR.strings.mod69_novels_add_repo),
                onClick = { addRepo = true },
            ) { Mod69Dot(Icons.Rounded.Add) }
        }
        rest.forEach { (lang, plugins) ->
            val sorted = plugins.sortedBy { it.name.lowercase() }
            item(key = "lang:$lang") { Mod69Heading("$lang (${plugins.size})") }
            itemsIndexed(sorted, key = { _, it -> "av:" + it.id + it.lang }) { i, plugin ->
                PluginRow(
                    plugin = plugin,
                    iconUrl = manager.getIconUrl(plugin),
                    version = plugin.version,
                    busy = busy == plugin.id,
                    isFirst = i == 0,
                    isLast = i == sorted.lastIndex,
                ) {
                    FilledTonalIconButton(onClick = {
                        val repoUrl = repos.firstOrNull { it.enabled }?.url.orEmpty()
                        run(plugin.id) { manager.installPlugin(plugin, repoUrl) }
                    }) { Icon(Icons.Rounded.Download, contentDescription = stringResource(MR.strings.ext_install)) }
                }
            }
        }
    }

    if (addRepo) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addRepo = false },
            title = { Text(stringResource(KMR.strings.mod69_novels_add_repo)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(stringResource(MR.strings.name)) })
                    OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = true, label = { Text("URL (plugins.min.json)") })
                }
            },
            confirmButton = {
                TextButton(
                    enabled = url.startsWith("http"),
                    onClick = {
                        manager.addRepository(name.ifBlank { url.substringAfter("//").substringBefore('/') }, url.trim())
                        addRepo = false
                    },
                ) { Text(stringResource(MR.strings.action_add)) }
            },
            dismissButton = { TextButton(onClick = { addRepo = false }) { Text(stringResource(MR.strings.action_cancel)) } },
        )
    }
}

@Composable
private fun PluginIcon(url: String, name: String) {
    Box(Modifier.size(42.dp)) {
        // the letter shows while there is no picture
        Mod69Dot(name = name)
        AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize().clip(CircleShape))
    }
}

@Composable
private fun PluginRow(
    plugin: JsPlugin,
    iconUrl: String,
    version: String,
    busy: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    actions: @Composable () -> Unit,
) {
    Mod69Line(
        isFirst = isFirst,
        isLast = isLast,
        title = plugin.name,
        subtitle = plugin.site.substringAfter("//").trimEnd('/'),
        note = "${plugin.lang.trim()} · v$version",
        end = {
            if (busy) {
                Box(Modifier.padding(12.dp)) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
            } else {
                actions()
            }
        },
    ) { PluginIcon(iconUrl, plugin.name) }
}

@Composable
private fun BooksFolder() {
    Mod69Empty(
        Icons.Rounded.Folder,
        stringResource(KMR.strings.mod69_novels_books_text),
        action = stringResource(KMR.strings.mod69_novels_pick),
        onAction = rememberMod69NovelFolderPicker(),
    )
}
// KMK <--

// KMK -->
/** 69 mod CMP-OT-2 (step 2b): novels from plugins that are in your library (the normal library database). */
@Composable
fun Mod69OnlineNovelsGrid(query: String, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.currentOrThrow
    val library by remember {
        Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().subscribe()
    }.collectAsState(initial = null)
    val sources by remember { Injekt.get<JsPluginManager>().jsSources }.collectAsState()
    val sourceIds = sources.map { it.id }.toSet()
    val all = library ?: run {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mod69Loading() }
        return
    }
    val novels = all
        .filter { it.manga.source in sourceIds }
        .distinctBy { it.manga.id }
        .filter { query.isBlank() || it.manga.title.contains(query.trim(), ignoreCase = true) }
        .sortedBy { it.manga.title.lowercase() }
    if (novels.isEmpty()) {
        Mod69Empty(
            if (query.isBlank()) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.SearchOff,
            stringResource(if (query.isBlank()) KMR.strings.mod69_novels_online_empty else KMR.strings.mod69_anime_nothing_here),
            modifier,
        )
        return
    }
    LazyVerticalGrid(
        columns = Mod69Look.coverCells,
        contentPadding = Mod69Look.gridPadding,
        horizontalArrangement = Mod69Look.gap,
        verticalArrangement = Mod69Look.gap,
        modifier = modifier,
    ) {
        items(novels.size, key = { novels[it].manga.id }) { i ->
            val item = novels[i]
            Mod69CoverTile(
                title = item.manga.title,
                badge = item.unreadCount.toInt(),
                onClick = { navigator.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(item.manga.id)) },
            ) { eu.kanade.presentation.manga.components.MangaCover.Book(data = item.manga, modifier = it) }
        }
    }
}
// KMK <--

// KMK -->
/** 69 mod CMP-OT-2: new chapters of online novels in your library (Novels → Updates). */
@Composable
fun Mod69OnlineNovelUpdates(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val updates by remember {
        Injekt.get<tachiyomi.domain.updates.interactor.GetUpdates>().subscribe(
            java.time.Instant.now().minus(java.time.Duration.ofDays(90)),
            unread = null,
            started = null,
            bookmarked = null,
            hideExcludedScanlators = false,
        )
    }.collectAsState(initial = null)
    val list = updates?.filter { eu.kanade.tachiyomi.jsplugin.Mod69NovelSources.isNovel(it.sourceId) }
    when {
        list == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mod69Loading() }
        list.isEmpty() -> Mod69Empty(Icons.Rounded.NewReleases, stringResource(KMR.strings.mod69_novels_updates_empty), modifier)
        else -> LazyColumn(modifier, contentPadding = Mod69Look.listPadding) {
            list.groupBy { day(it.dateFetch) }.forEach { (day, group) ->
                item(key = "day $day") { Mod69Heading(day) }
                itemsIndexed(group, key = { _, it -> it.chapterId }) { i, u ->
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == group.lastIndex,
                        title = u.mangaTitle,
                        subtitle = u.chapterName,
                        isFaded = u.read,
                        onClick = { context.startActivity(Mod69NovelChapterActivity.newIntent(context, u.mangaId, u.chapterId)) },
                    ) { SmallCover(u.coverData) }
                }
            }
        }
    }
}

private fun day(time: Long): String = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(time))

@Composable
private fun SmallCover(data: tachiyomi.domain.manga.model.MangaCover) {
    eu.kanade.presentation.manga.components.MangaCover.Book(
        data = data,
        modifier = Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp)),
    )
}

/** 69 mod CMP-OT-2: reading history of online novels (Novels → History). */
@Composable
fun Mod69OnlineNovelHistory(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val history by remember {
        Injekt.get<tachiyomi.domain.history.interactor.GetHistory>().subscribe(
            "",
            unfinishedManga = null,
            unfinishedChapter = null,
            nonLibraryEntries = null,
        )
    }.collectAsState(initial = null)
    val list = history?.filter { eu.kanade.tachiyomi.jsplugin.Mod69NovelSources.isNovel(it.coverData.sourceId) }
    when {
        list == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mod69Loading() }
        list.isEmpty() -> Mod69Empty(Icons.Rounded.History, stringResource(KMR.strings.mod69_history_empty_novels), modifier)
        else -> LazyColumn(modifier, contentPadding = Mod69Look.listPadding) {
            list.groupBy { h -> h.readAt?.let { day(it.time) }.orEmpty() }.forEach { (day, group) ->
                item(key = "day $day") { Mod69Heading(day) }
                itemsIndexed(group, key = { _, it -> it.id }) { i, h ->
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == group.lastIndex,
                        title = h.title,
                        subtitle = if (h.chapterNumber >= 0) "Ch. ${h.chapterNumber.toString().removeSuffix(".0")}" else null,
                        onClick = { context.startActivity(Mod69NovelChapterActivity.newIntent(context, h.mangaId, h.chapterId)) },
                        end = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    ) { SmallCover(h.coverData) }
                }
            }
        }
    }
}
// KMK <--
