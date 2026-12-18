package eu.kanade.tachiyomi.ui.mod69.anime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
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
import eu.kanade.tachiyomi.animesource.model.SAnime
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
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Outlined.FilterList, contentDescription = stringResource(MR.strings.action_filter))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            Text(
                stringResource(MR.strings.action_sort),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            listOf(
                Mod69AnimeLibrary.SORT_TITLE to KMR.strings.mod69_anime_sort_title,
                Mod69AnimeLibrary.SORT_ADDED to KMR.strings.mod69_anime_sort_added,
                Mod69AnimeLibrary.SORT_UNWATCHED to KMR.strings.mod69_anime_sort_unwatched,
                Mod69AnimeLibrary.SORT_WATCHED to KMR.strings.mod69_anime_sort_watched,
            ).forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { RadioButton(selected = s.sort == key, onClick = null) },
                    onClick = { Mod69AnimeLibrary.setSort(context, key) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.mod69_anime_unwatched_only)) },
                leadingIcon = { Checkbox(checked = s.unwatchedOnly, onCheckedChange = null) },
                onClick = { Mod69AnimeLibrary.setUnwatchedOnly(context, !s.unwatchedOnly) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.mod69_anime_auto_check)) },
                leadingIcon = { Checkbox(checked = s.autoCheck, onCheckedChange = null) },
                onClick = { Mod69AnimeLibrary.setAutoCheck(context, !s.autoCheck) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.mod69_anime_edit_categories)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = {
                    menu = false
                    onEditCategories()
                },
            )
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
    var tab by remember { mutableIntStateOf(0) }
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
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(MR.strings.action_search_hint)) },
                trailingIcon = {
                    IconButton(onClick = {
                        query = ""
                        onCloseSearch()
                    }) { Icon(Icons.Outlined.Close, contentDescription = null) }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (s.categories.isNotEmpty()) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, name ->
                    val count = s.entries.count { name == null || name in it.categories }
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text("${name ?: stringResource(KMR.strings.mod69_anime_all)} ($count)") },
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            Text(
                stringResource(if (s.entries.isEmpty()) KMR.strings.mod69_anime_my_empty else KMR.strings.mod69_anime_nothing_here),
                modifier = Modifier.padding(16.dp),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(shown, key = { it.key }) { entry ->
                Column(
                    Modifier.combinedClickable(
                        onClick = { navigator.push(Mod69AnimeDetailsScreen(entry.sourceId, animeOf(entry))) },
                        onLongClick = { editing = entry },
                    ),
                ) {
                    Box {
                        AnimeCover(
                            entry.thumbnail,
                            entry.sourceId,
                            Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(6.dp)),
                        )
                        if (entry.unwatched > 0) {
                            Text(
                                entry.unwatched.toString(),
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
                    Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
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
    var picked by remember { mutableStateOf(entry.categories.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                if (categories.isEmpty()) {
                    Text(stringResource(KMR.strings.mod69_anime_no_categories), style = MaterialTheme.typography.bodySmall)
                }
                categories.forEach { name ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { picked = if (name in picked) picked - name else picked + name },
                    ) {
                        Checkbox(checked = name in picked, onCheckedChange = null)
                        Text(name, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                TextButton(onClick = {
                    Mod69AnimeLibrary.remove(context, entry)
                    onDismiss()
                }) {
                    Icon(Icons.Outlined.Delete, contentDescription = null)
                    Text(stringResource(KMR.strings.mod69_anime_remove), modifier = Modifier.padding(start = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Mod69AnimeLibrary.setCategories(context, entry, categories.filter { it in picked })
                onDismiss()
            }) { Text(stringResource(MR.strings.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) } },
    )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.mod69_anime_edit_categories)) },
        text = {
            Column {
                LazyColumn(Modifier.height((categories.size.coerceAtMost(6) * 48).dp)) {
                    items(categories, key = { it }) { name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (renaming == name) {
                                OutlinedTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = {
                                    onRename(name, renameText)
                                    renaming = null
                                }) { Icon(Icons.Outlined.Check, contentDescription = null) }
                            } else {
                                Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { onMove(name, true) }) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = null)
                                }
                                IconButton(onClick = { onMove(name, false) }) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = null)
                                }
                                IconButton(onClick = {
                                    renaming = name
                                    renameText = name
                                }) { Icon(Icons.Outlined.Edit, contentDescription = null) }
                                IconButton(onClick = { onDelete(name) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null)
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(KMR.strings.mod69_anime_new_category)) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        onAdd(newName)
                        newName = ""
                    }) { Text(stringResource(MR.strings.action_add)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_close)) } },
    )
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
            Text(
                stringResource(
                    if (neverChecked) KMR.strings.mod69_anime_updates_first else KMR.strings.mod69_anime_updates_empty,
                ),
                modifier = Modifier.padding(16.dp),
            )
        }
        LazyColumn {
            items(shown, key = { "${it.sourceId}|${it.episodeUrl}" }) { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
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
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    AnimeCover(item.thumbnail, item.sourceId, Modifier.width(44.dp).height(62.dp).clip(RoundedCornerShape(4.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(item.episodeName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        Text(
                            formatDate(item.uploaded.takeIf { it > 0 } ?: item.foundAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = {
                        Mod69AnimeLibrary.onWatched(context, item.sourceId, item.url, item.episodeUrl)
                        Mod69Anime.setWatched(context, item.sourceId, item.episodeUrl, true)
                        tick++
                    }) {
                        Icon(Icons.Outlined.Check, contentDescription = stringResource(KMR.strings.mod69_anime_mark_watched))
                    }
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
