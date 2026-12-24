package eu.kanade.tachiyomi.ui.mod69.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import eu.kanade.presentation.more.settings.widget.Mod69ShortOptions
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.ui.mod69.Mod69CoverTile
import eu.kanade.tachiyomi.ui.mod69.Mod69Empty
import eu.kanade.tachiyomi.ui.mod69.Mod69Heading
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.ui.mod69.Mod69Look
import eu.kanade.tachiyomi.ui.mod69.Mod69SearchField
import eu.kanade.tachiyomi.ui.mod69.Mod69Sheet
import eu.kanade.tachiyomi.ui.mod69.Mod69Tabs
import eu.kanade.tachiyomi.ui.mod69.Mod69Toggle
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.text.DateFormat
import java.util.Date

// KMK -->
/** 69 mod CMP-UI-4 step 1b: the anime Library tab (categories, sort, filter, search, unwatched badges). */

private fun animeOf(entry: Mod69AnimeLibrary.Entry) = SAnime.create().apply {
    url = entry.url
    title = entry.title
    thumbnail_url = entry.thumbnail
}

/** Runs a check for new episodes now and says how it went. */
@Composable
internal fun rememberAnimeCheck(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val result = Mod69AnimeLibrary.check(context.applicationContext) ?: return@launch
            context.toast(
                if (result.failed.isEmpty()) {
                    context.stringResource(KMR.strings.mod69_anime_check_done, result.newEpisodes.size)
                } else {
                    context.stringResource(KMR.strings.mod69_anime_check_done_failed, result.newEpisodes.size, result.failed.joinToString())
                },
            )
        }
    }
}

@Composable
internal fun Mod69AnimeLibraryActions(onSearch: () -> Unit, onEditCategories: () -> Unit) {
    val context = LocalContext.current
    val store by Mod69AnimeLibrary.state(context).collectAsState()
    val s = store ?: return
    var menu by remember { mutableStateOf(false) }
    val check = rememberAnimeCheck()
    IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = stringResource(MR.strings.action_search)) }
    IconButton(onClick = { menu = true }) {
        Icon(Icons.Outlined.FilterList, contentDescription = stringResource(MR.strings.action_filter))
    }
    if (menu) {
        Mod69Sheet(title = stringResource(MR.strings.action_filter), onDismissRequest = { menu = false }) {
            Mod69Heading(stringResource(MR.strings.action_sort))
            Mod69ShortOptions(
                options = listOf(
                    Mod69AnimeLibrary.SORT_TITLE to stringResource(KMR.strings.mod69_anime_sort_title),
                    Mod69AnimeLibrary.SORT_ADDED to stringResource(KMR.strings.mod69_anime_sort_added),
                    Mod69AnimeLibrary.SORT_UNWATCHED to stringResource(KMR.strings.mod69_anime_sort_unwatched),
                    Mod69AnimeLibrary.SORT_WATCHED to stringResource(KMR.strings.mod69_anime_sort_watched),
                ),
                selected = s.sort,
                onPick = { Mod69AnimeLibrary.setSort(context, it) },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
            Mod69Toggle(
                stringResource(KMR.strings.mod69_anime_unwatched_only),
                s.unwatchedOnly,
                { Mod69AnimeLibrary.setUnwatchedOnly(context, it) },
                isLast = false,
            )
            Mod69Toggle(
                stringResource(KMR.strings.mod69_anime_auto_check),
                s.autoCheck,
                { Mod69AnimeLibrary.setAutoCheck(context, it) },
                isFirst = false,
            )
            FilledTonalButton(
                onClick = {
                    menu = false
                    onEditCategories()
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                Text(stringResource(KMR.strings.mod69_anime_edit_categories))
            }
        }
    }
    IconButton(onClick = check) {
        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(KMR.strings.mod69_anime_check_now))
    }
}

@Composable
internal fun Mod69AnimeLibraryBody(padding: PaddingValues, searching: Boolean, onCloseSearch: () -> Unit) {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    val store by Mod69AnimeLibrary.state(context).collectAsState()
    val checking by Mod69AnimeLibrary.checking.collectAsState()
    val s = store ?: return
    var query by remember { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Mod69AnimeLibrary.Entry?>(null) }
    LaunchedEffect(Unit) { Mod69AnimeLibrary.schedule(context) }

    val tabs = listOf<String?>(null) + s.categories
    if (tab >= tabs.size) tab = 0
    val category = tabs[tab]
    val shown = s.entries
        .filter { category == null || category in it.categories }
        .filter { !s.unwatchedOnly || it.unwatched > 0 }
        .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
        .let { list ->
            when (s.sort) {
                Mod69AnimeLibrary.SORT_ADDED -> list.sortedByDescending { it.addedAt }
                Mod69AnimeLibrary.SORT_UNWATCHED -> list.sortedWith(compareByDescending<Mod69AnimeLibrary.Entry> { it.unwatched }.thenBy { it.title.lowercase() })
                Mod69AnimeLibrary.SORT_WATCHED -> list.sortedByDescending { it.lastWatched }
                else -> list.sortedBy { it.title.lowercase() }
            }
        }

    Column(Modifier.padding(padding).fillMaxSize()) {
        checking?.let { (i, n) ->
            LinearProgressIndicator(progress = { if (n == 0) 0f else (i + 1f) / n }, modifier = Modifier.fillMaxWidth())
        }
        if (searching) {
            Mod69SearchField(
                value = query,
                onValueChange = { query = it },
                onClose = onCloseSearch,
            )
        }
        if (s.categories.isNotEmpty()) {
            val everything = stringResource(KMR.strings.mod69_anime_all)
            Mod69Tabs(
                options = tabs.mapIndexed { i, name -> i to (name ?: everything) },
                selected = tab,
                onPick = { tab = it },
                count = { i -> s.entries.count { tabs[i] == null || tabs[i] in it.categories } },
            )
        }
        if (shown.isEmpty()) {
            Mod69Empty(
                if (s.entries.isEmpty()) Icons.Rounded.FavoriteBorder else Icons.Rounded.SearchOff,
                stringResource(if (s.entries.isEmpty()) KMR.strings.mod69_anime_my_empty else KMR.strings.mod69_anime_nothing_here),
            )
        } else {
            LazyVerticalGrid(
                columns = Mod69Look.coverCells,
                contentPadding = Mod69Look.gridPadding,
                horizontalArrangement = Mod69Look.gap,
                verticalArrangement = Mod69Look.gap,
            ) {
                items(shown, key = { it.key }) { entry ->
                    Mod69CoverTile(
                        title = entry.title,
                        badge = entry.unwatched,
                        onClick = { navigator.push(Mod69AnimeDetailsScreen(entry.sourceId, animeOf(entry))) },
                        onLongClick = { editing = entry },
                    ) { AnimeCover(entry.thumbnail, entry.sourceId, it) }
                }
            }
        }
    }

    editing?.let { entry -> EntryDialog(entry, s.categories) { editing = null } }
}

/** Long-press an anime: pick its categories or take it out of the library. */
@Composable
private fun EntryDialog(entry: Mod69AnimeLibrary.Entry, categories: List<String>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Mod69Sheet(
        title = entry.title,
        subtitle = stringResource(KMR.strings.mod69_anime_counts, entry.episodes, entry.unwatched),
        onDismissRequest = onDismiss,
    ) {
        Mod69CategoryPicker(categories, entry.categories, stringResource(KMR.strings.mod69_anime_no_categories)) {
            Mod69AnimeLibrary.setCategories(context, entry, it)
        }
        TextButton(
            onClick = {
                Mod69AnimeLibrary.remove(context, entry)
                onDismiss()
            },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(KMR.strings.mod69_anime_remove), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** Categories as buttons; every tap is saved at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Mod69CategoryPicker(categories: List<String>, start: List<String>, emptyText: String, onChange: (List<String>) -> Unit) {
    var picked by remember { mutableStateOf(start.toSet()) }
    if (categories.isEmpty()) {
        Text(
            emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        return
    }
    Mod69Heading(stringResource(MR.strings.categories))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
        categories.forEach { name ->
            FilterChip(
                selected = name in picked,
                onClick = {
                    picked = if (name in picked) picked - name else picked + name
                    onChange(categories.filter { it in picked })
                },
                label = { Text(name) },
                leadingIcon = if (name in picked) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

/** Add, rename, delete and reorder the anime categories. */
@Composable
internal fun Mod69AnimeCategoriesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val store by Mod69AnimeLibrary.state(context).collectAsState()
    Mod69CategoriesDialog(
        categories = store?.categories.orEmpty(),
        onAdd = { Mod69AnimeLibrary.addCategory(context, it) },
        onRename = { old, new -> Mod69AnimeLibrary.renameCategory(context, old, new) },
        onDelete = { Mod69AnimeLibrary.deleteCategory(context, it) },
        onMove = { name, up -> Mod69AnimeLibrary.moveCategory(context, name, up) },
        onDismiss = onDismiss,
    )
}

/** CMP-UI-4: the category editor shared by the anime and novel libraries. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Mod69CategoriesDialog(
    categories: List<String>,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    Mod69Sheet(title = stringResource(KMR.strings.mod69_anime_edit_categories), onDismissRequest = onDismiss, scrolls = false) {
        LazyColumn(modifier = Modifier.weight(1f, fill = false), contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(categories, key = { _, it -> it }) { i, name ->
                if (renaming == name) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = {
                            onRename(name, renameText)
                            renaming = null
                        }) { Icon(Icons.Outlined.Check, contentDescription = stringResource(MR.strings.action_ok)) }
                    }
                } else {
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == categories.lastIndex,
                        title = name,
                        modifier = Modifier.animateItem(),
                        end = {
                            Row {
                                if (i > 0) {
                                    IconButton(onClick = { onMove(name, true) }) {
                                        Icon(Icons.Outlined.ArrowUpward, contentDescription = stringResource(KMR.strings.mod69_dict_up))
                                    }
                                }
                                IconButton(onClick = {
                                    renaming = name
                                    renameText = name
                                }) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(MR.strings.action_edit)) }
                                IconButton(onClick = { onDelete(name) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                                }
                            }
                        },
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            // the panel moves up with the keyboard, but its lowest part stays behind it
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (WindowInsets.isImeVisible) 56.dp else 20.dp),
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text(stringResource(KMR.strings.mod69_anime_new_category)) },
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                enabled = newName.isNotBlank(),
                onClick = {
                    onAdd(newName)
                    newName = ""
                },
            ) { Text(stringResource(MR.strings.action_add)) }
        }
    }
}

private fun formatDate(time: Long): String =
    if (time <= 0L) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))

/** The anime Updates tab: new episodes found by the 12-hour check or ⟳. */
@Composable
internal fun Mod69AnimeUpdatesBody(padding: PaddingValues) {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    val store by Mod69AnimeLibrary.state(context).collectAsState()
    val checking by Mod69AnimeLibrary.checking.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val check = rememberAnimeCheck()
    val s = store ?: return
    val shown = remember(s.updates, tick) {
        s.updates.filterNot { Mod69Anime.isWatched(context, it.sourceId, it.episodeUrl) }
            .sortedWith(compareByDescending<Mod69AnimeLibrary.NewEpisode> { it.foundAt }.thenByDescending { it.uploaded })
    }
    Column(Modifier.padding(padding).fillMaxSize()) {
        checking?.let { (i, n) ->
            LinearProgressIndicator(progress = { if (n == 0) 0f else (i + 1f) / n }, modifier = Modifier.fillMaxWidth())
            Text(
                stringResource(KMR.strings.mod69_anime_updates_checking, i + 1, n),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (shown.isEmpty()) {
            val neverChecked = s.entries.none { it.lastChecked > 0 }
            Mod69Empty(
                Icons.Rounded.NewReleases,
                stringResource(if (neverChecked) KMR.strings.mod69_anime_updates_first else KMR.strings.mod69_anime_updates_empty),
                action = stringResource(KMR.strings.mod69_anime_check_now).takeIf { checking == null },
                onAction = check,
            )
            return@Column
        }
        LazyColumn(contentPadding = Mod69Look.listPadding) {
            shown.groupBy { formatDate(it.foundAt) }.forEach { (day, list) ->
                item(key = "day $day") { Mod69Heading(day) }
                itemsIndexed(list, key = { _, it -> "${it.sourceId}|${it.episodeUrl}" }) { i, item ->
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == list.lastIndex,
                        title = item.title,
                        subtitle = item.episodeName,
                        modifier = Modifier.animateItem(),
                        onClick = {
                            navigator.push(
                                Mod69AnimeDetailsScreen(
                                    item.sourceId,
                                    SAnime.create().apply {
                                        url = item.url
                                        title = item.title
                                        thumbnail_url = item.thumbnail
                                    },
                                ),
                            )
                        },
                        end = {
                            FilledTonalIconButton(onClick = {
                                Mod69AnimeLibrary.onWatched(context, item.sourceId, item.url, item.episodeUrl)
                                Mod69Anime.setWatched(context, item.sourceId, item.episodeUrl, true)
                                tick++
                            }) {
                                Icon(Icons.Outlined.Check, contentDescription = stringResource(KMR.strings.mod69_anime_mark_watched))
                            }
                        },
                    ) { AnimeCover(item.thumbnail, item.sourceId, Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp))) }
                }
            }
        }
    }
}

@Composable
internal fun Mod69AnimeUpdatesActions() {
    val context = LocalContext.current
    val check = rememberAnimeCheck()
    IconButton(onClick = { Mod69AnimeLibrary.clearUpdates(context) }) {
        Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(KMR.strings.mod69_anime_clear_updates))
    }
    IconButton(onClick = check) {
        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(KMR.strings.mod69_anime_check_now))
    }
}
// KMK <--
