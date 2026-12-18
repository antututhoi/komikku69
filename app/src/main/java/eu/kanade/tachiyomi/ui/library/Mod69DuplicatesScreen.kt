package eu.kanade.tachiyomi.ui.library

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.library.DeleteLibraryMangaDialog
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.util.removeCovers
import kotlinx.coroutines.flow.update
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

// KMK -->
/** 69 mod LB-4: full screen for entries that are in the library more than once. */
class Mod69DuplicatesScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel { Mod69DuplicatesScreenModel() }
        val state by screenModel.state.collectAsState()
        var ruleMenu by remember { mutableStateOf(false) }
        var askDelete by remember { mutableStateOf(false) }
        var askMove by remember { mutableStateOf(false) }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.mod69_dup_title),
                    subtitle = stringResource(KMR.strings.mod69_dup_subtitle, state.groups.size, state.selected.size),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        Box {
                            IconButton(onClick = { ruleMenu = true }) {
                                Icon(Icons.Outlined.Checklist, contentDescription = null)
                            }
                            DropdownMenu(expanded = ruleMenu, onDismissRequest = { ruleMenu = false }) {
                                Mod69DupRule.entries.forEach { rule ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(rule.label)) },
                                        onClick = {
                                            ruleMenu = false
                                            screenModel.selectBy(rule)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(KMR.strings.mod69_dup_select_none)) },
                                    onClick = {
                                        ruleMenu = false
                                        screenModel.clearSelection()
                                    },
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (state.selected.isNotEmpty()) {
                    Surface(tonalElevation = 3.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(onClick = { askMove = true }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(KMR.strings.mod69_dup_move, state.selected.size))
                            }
                            Button(onClick = { askDelete = true }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(KMR.strings.mod69_dup_remove, state.selected.size))
                            }
                        }
                    }
                }
            },
        ) { padding ->
            if (state.loading) {
                LoadingScreen(Modifier.padding(padding))
                return@Scaffold
            }
            LazyColumn(
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "modes") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        items(Mod69DupMatch.entries) { mode ->
                            FilterChip(
                                selected = state.match == mode,
                                onClick = { screenModel.setMatch(mode) },
                                label = { Text(stringResource(mode.label)) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(KMR.strings.mod69_dup_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (state.groups.isEmpty()) {
                    item(key = "empty") {
                        EmptyScreen(
                            message = stringResource(KMR.strings.mod69_no_duplicates),
                            modifier = Modifier.height(320.dp),
                        )
                    }
                }
                state.groups.forEachIndexed { index, group ->
                    item(key = "group-$index-${group.first().manga.id}") {
                        Text(
                            text = stringResource(KMR.strings.mod69_dup_group, index + 1, group.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                        )
                    }
                    items(group, key = { "entry-$index-${it.manga.id}" }) { entry ->
                        DuplicateRow(
                            entry = entry,
                            selected = entry.manga.id in state.selected,
                            onToggle = { screenModel.toggle(entry.manga.id) },
                            onOpen = { navigator.push(MangaScreen(entry.manga.id)) },
                        )
                    }
                    item(key = "divider-$index") { HorizontalDivider(modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        }

        if (askDelete) {
            val chosen = state.groups.flatten().filter { it.manga.id in state.selected }
            DeleteLibraryMangaDialog(
                containsLocalManga = chosen.any { it.manga.isLocal() },
                onDismissRequest = { askDelete = false },
                onConfirm = { fromLibrary, chapters ->
                    askDelete = false
                    screenModel.remove(fromLibrary, chapters)
                },
            )
        }
        if (askMove) {
            AlertDialog(
                onDismissRequest = { askMove = false },
                title = { Text(stringResource(KMR.strings.mod69_dup_move_title)) },
                text = {
                    LazyColumn {
                        items(state.categories) { category ->
                            Text(
                                text = category.name.ifBlank { stringResource(MR.strings.label_default) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        askMove = false
                                        screenModel.moveTo(category)
                                    }
                                    .padding(vertical = 12.dp),
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { askMove = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }

    @Composable
    private fun DuplicateRow(
        entry: Mod69DupEntry,
        selected: Boolean,
        onToggle: () -> Unit,
        onOpen: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            MangaCover.Book(
                data = DomainMangaCover(
                    mangaId = entry.manga.id,
                    sourceId = entry.manga.source,
                    isMangaFavorite = entry.manga.favorite,
                    ogUrl = entry.manga.thumbnailUrl,
                    lastModified = entry.manga.coverLastModified,
                ),
                modifier = Modifier.height(64.dp),
                shape = RoundedCornerShape(4.dp),
                onClick = onOpen,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.manga.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.sourceName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(
                        KMR.strings.mod69_dup_counts,
                        entry.libraryManga.totalChapters,
                        entry.libraryManga.readCount,
                        entry.downloads,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

enum class Mod69DupMatch(val label: StringResource) {
    Similar(KMR.strings.mod69_dup_match_similar),
    Exact(KMR.strings.mod69_dup_match_exact),
    Link(KMR.strings.mod69_dup_match_link),
}

enum class Mod69DupRule(val label: StringResource) {
    AllButFirst(KMR.strings.mod69_dup_rule_first),
    MostChapters(KMR.strings.mod69_dup_rule_chapters),
    MostDownloads(KMR.strings.mod69_dup_rule_downloads),
    MostRead(KMR.strings.mod69_dup_rule_read),
    SourcePriority(KMR.strings.mod69_dup_rule_source),
}

@Immutable
data class Mod69DupEntry(
    val libraryManga: LibraryManga,
    val sourceName: String,
    val downloads: Int,
) {
    val manga get() = libraryManga.manga
}

@Immutable
data class Mod69DupState(
    val loading: Boolean = true,
    val match: Mod69DupMatch = Mod69DupMatch.Similar,
    val groups: List<List<Mod69DupEntry>> = emptyList(),
    val selected: Set<Long> = emptySet(),
    val categories: List<Category> = emptyList(),
)

class Mod69DuplicatesScreenModel(
    private val getLibraryManga: GetLibraryManga = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val downloadManager: DownloadManager = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val coverCache: CoverCache = Injekt.get(),
) : StateScreenModel<Mod69DupState>(Mod69DupState()) {

    private var all: List<Mod69DupEntry> = emptyList()

    init {
        reload()
    }

    private fun reload() {
        screenModelScope.launchIO {
            all = getLibraryManga.await().distinctBy { it.id }.map {
                Mod69DupEntry(
                    libraryManga = it,
                    sourceName = sourceManager.getOrStub(it.manga.source).name,
                    downloads = runCatching { downloadManager.getDownloadCount(it.manga) }.getOrDefault(0),
                )
            }
            val categories = getCategories.await().filterNot { it.isSystemCategory }
            mutableState.update {
                it.copy(
                    loading = false,
                    groups = group(all, it.match),
                    categories = categories,
                    selected = emptySet(),
                )
            }
        }
    }

    private fun group(entries: List<Mod69DupEntry>, match: Mod69DupMatch): List<List<Mod69DupEntry>> {
        return entries
            .groupBy { key(it, match) }
            .filter { (key, list) -> key.isNotEmpty() && list.size > 1 }
            .values
            .map { list -> list.sortedBy { it.manga.dateAdded } }
            .sortedBy { it.first().manga.title.lowercase() }
    }

    private fun key(entry: Mod69DupEntry, match: Mod69DupMatch): String = when (match) {
        Mod69DupMatch.Exact -> entry.manga.title.trim().lowercase()
        Mod69DupMatch.Similar -> entry.manga.title.lowercase()
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
            .replace(Regex("[^\\p{L}\\p{N}]"), "")
        Mod69DupMatch.Link ->
            entry.manga.url
                .substringAfter("://", entry.manga.url)
                .let { if (entry.manga.url.contains("://")) it.substringAfter('/', it) else it }
                .trim('/')
                .lowercase()
    }

    fun setMatch(match: Mod69DupMatch) {
        mutableState.update { it.copy(match = match, groups = group(all, match), selected = emptySet()) }
    }

    fun toggle(id: Long) {
        mutableState.update {
            it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id)
        }
    }

    fun clearSelection() {
        mutableState.update { it.copy(selected = emptySet()) }
    }

    /** Selects every copy except the one the rule keeps, in each group. */
    fun selectBy(rule: Mod69DupRule) {
        val priority = sourcePreferences.migrationSources.get()
            .ifEmpty { sourcePreferences.pinnedSources.get().mapNotNull(String::toLongOrNull) }
        val selected = state.value.groups.flatMap { group ->
            val keep = when (rule) {
                Mod69DupRule.AllButFirst -> group.first()
                Mod69DupRule.MostChapters -> group.maxBy { it.libraryManga.totalChapters }
                Mod69DupRule.MostDownloads -> group.maxBy { it.downloads }
                Mod69DupRule.MostRead -> group.maxBy { it.libraryManga.readCount }
                Mod69DupRule.SourcePriority -> group.minBy { entry ->
                    priority.indexOf(entry.manga.source).let { if (it < 0) Int.MAX_VALUE else it }
                }
            }
            group.filter { it.manga.id != keep.manga.id }.map { it.manga.id }
        }.toSet()
        mutableState.update { it.copy(selected = selected) }
    }

    fun remove(fromLibrary: Boolean, chapters: Boolean) {
        val chosen = all.filter { it.manga.id in state.value.selected }.map { it.manga }
        screenModelScope.launchNonCancellable {
            if (fromLibrary) {
                updateManga.awaitAll(
                    chosen.map {
                        it.removeCovers(coverCache)
                        MangaUpdate(id = it.id, favorite = false)
                    },
                )
            }
            if (chapters) {
                chosen.forEach { manga ->
                    val source = sourceManager.get(manga.source) as? HttpSource ?: return@forEach
                    downloadManager.deleteManga(manga, source)
                }
            }
            reload()
        }
    }

    fun moveTo(category: Category) {
        val chosen = state.value.selected.toList()
        screenModelScope.launchIO {
            chosen.forEach { setMangaCategories.await(it, listOf(category.id)) }
            reload()
        }
    }
}
// KMK <--
