package eu.kanade.tachiyomi.ui.mod69.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.jsplugin.model.JsPlugin
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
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
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.padding(padding).fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(MR.strings.label_sources)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(MR.strings.label_extensions)) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(KMR.strings.mod69_novels_books_tab)) })
        }
        when (tab) {
            0 -> SourcesList()
            1 -> ExtensionsList()
            else -> BooksFolder()
        }
    }
}

@Composable
private fun SourcesList() {
    val manager = remember { Injekt.get<JsPluginManager>() }
    val navigator = LocalNavigator.currentOrThrow
    val sources by manager.jsSources.collectAsState()
    if (sources.isEmpty()) {
        Text(stringResource(KMR.strings.mod69_novels_no_sources), modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn {
        items(sources.sortedBy { it.name.lowercase() }, key = { it.id }) { source ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { navigator.push(BrowseSourceScreen(source.id, GetRemoteManga.QUERY_POPULAR)) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(source.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(source.lang, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (source.supportsLatest) {
                    TextButton(onClick = { navigator.push(BrowseSourceScreen(source.id, GetRemoteManga.QUERY_LATEST)) }) {
                        Text(stringResource(MR.strings.latest))
                    }
                }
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

    LazyColumn(Modifier.fillMaxSize()) {
        // repos
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
                Text(
                    stringResource(KMR.strings.mod69_novels_repos),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                IconButton(onClick = { scope.launch { manager.refreshAvailablePlugins(forceRefresh = true) } }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                }
            }
        }
        if (repos.isEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(KMR.strings.mod69_novels_no_repos))
                    OutlinedButton(onClick = { manager.addRepository("LNReader", LNREADER_REPO) }) {
                        Text(stringResource(KMR.strings.mod69_novels_add_lnreader))
                    }
                    Text(LNREADER_REPO, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(repos, key = { "repo:" + it.url }) { repo ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(repo.name, maxLines = 1)
                    Text(
                        repo.url,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = repo.enabled, onCheckedChange = { manager.setRepositoryEnabled(repo.url, it) })
                IconButton(onClick = { manager.removeRepository(repo.url) }) { Icon(Icons.Outlined.Delete, contentDescription = null) }
            }
        }
        item {
            TextButton(onClick = { addRepo = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(KMR.strings.mod69_novels_add_repo))
            }
            HorizontalDivider()
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(MR.strings.action_search_hint)) },
                modifier = Modifier.fillMaxWidth().padding(8.dp),
            )
        }
        // installed first (with updates), then the rest grouped by language
        val installedIds = installed.map { it.plugin.id }.toSet()
        val installedShown = installed.filter { query.isBlank() || it.plugin.name.contains(query, true) }
        if (installedShown.isNotEmpty()) {
            item { SectionTitle(stringResource(KMR.strings.mod69_novels_installed, installedShown.size)) }
            items(installedShown, key = { "inst:" + it.plugin.id }) { inst ->
                PluginRow(
                    plugin = inst.plugin,
                    iconUrl = manager.getIconUrl(inst.plugin),
                    version = inst.installedVersion,
                    busy = busy == inst.plugin.id,
                ) {
                    if (manager.hasUpdate(inst)) {
                        TextButton(onClick = { run(inst.plugin.id) { manager.updatePlugin(inst) } }) {
                            Text(stringResource(MR.strings.ext_update))
                        }
                    }
                    TextButton(onClick = { run(inst.plugin.id) { manager.uninstallPlugin(inst.plugin.id) } }) {
                        Text(stringResource(MR.strings.ext_uninstall))
                    }
                }
            }
        }
        val rest = available
            .filter { it.id !in installedIds }
            .filter { query.isBlank() || it.name.contains(query, true) || it.site.contains(query, true) }
            .groupBy { it.lang.trim().ifBlank { "?" } }
            .toSortedMap()
        rest.forEach { (lang, plugins) ->
            item(key = "lang:$lang") { SectionTitle("$lang (${plugins.size})") }
            items(plugins.sortedBy { it.name.lowercase() }, key = { "av:" + it.id + it.lang }) { plugin ->
                PluginRow(plugin = plugin, iconUrl = manager.getIconUrl(plugin), version = plugin.version, busy = busy == plugin.id) {
                    TextButton(onClick = {
                        val repoUrl = repos.firstOrNull { it.enabled }?.url.orEmpty()
                        run(plugin.id) { manager.installPlugin(plugin, repoUrl) }
                    }) { Text(stringResource(MR.strings.ext_install)) }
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
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun PluginRow(
    plugin: JsPlugin,
    iconUrl: String,
    version: String,
    busy: Boolean,
    actions: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
        AsyncImage(
            model = iconUrl,
            contentDescription = null,
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(plugin.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${plugin.lang.trim()} · v$version · ${plugin.site.substringAfter("//").trimEnd('/')}",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            Box(Modifier.padding(12.dp)) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
        } else {
            actions()
        }
    }
}

@Composable
private fun BooksFolder() {
    val pick = rememberMod69NovelFolderPicker()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(KMR.strings.mod69_novels_books_text))
        TextButton(onClick = pick) { Text(stringResource(KMR.strings.mod69_novels_pick)) }
    }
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
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val novels = all
        .filter { it.manga.source in sourceIds }
        .distinctBy { it.manga.id }
        .filter { query.isBlank() || it.manga.title.contains(query.trim(), ignoreCase = true) }
        .sortedBy { it.manga.title.lowercase() }
    if (novels.isEmpty()) {
        Text(stringResource(KMR.strings.mod69_novels_online_empty), modifier = modifier.padding(16.dp))
        return
    }
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(110.dp),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        items(novels.size, key = { novels[it].manga.id }) { i ->
            val item = novels[i]
            Column(Modifier.clickable { navigator.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(item.manga.id)) }) {
                Box {
                    eu.kanade.presentation.manga.components.MangaCover.Book(
                        data = item.manga,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (item.unreadCount > 0) {
                        Text(
                            item.unreadCount.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(item.manga.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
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
        list == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        list.isEmpty() -> Text(stringResource(KMR.strings.mod69_novels_updates_empty), modifier = modifier.padding(16.dp))
        else -> LazyColumn(modifier) {
            items(list, key = { it.chapterId }) { u ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { context.startActivity(Mod69NovelChapterActivity.newIntent(context, u.mangaId, u.chapterId)) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    eu.kanade.presentation.manga.components.MangaCover.Book(data = u.coverData, modifier = Modifier.size(44.dp, 62.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(u.mangaTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            u.chapterName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (u.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(u.dateFetch)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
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
        list == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        list.isEmpty() -> Text(stringResource(KMR.strings.mod69_history_empty_novels), modifier = modifier.padding(16.dp))
        else -> LazyColumn(modifier) {
            items(list, key = { it.id }) { h ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { context.startActivity(Mod69NovelChapterActivity.newIntent(context, h.mangaId, h.chapterId)) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    eu.kanade.presentation.manga.components.MangaCover.Book(data = h.coverData, modifier = Modifier.size(44.dp, 62.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        val chapter = if (h.chapterNumber >= 0) "Ch. ${h.chapterNumber.toString().removeSuffix(".0")}" else ""
                        val date = h.readAt?.let { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(it) }.orEmpty()
                        Text(
                            listOf(chapter, date).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
// KMK <--
