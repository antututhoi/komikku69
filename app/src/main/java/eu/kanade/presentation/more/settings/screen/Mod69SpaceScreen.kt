package eu.kanade.presentation.more.settings.screen

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.more.settings.widget.Mod69ShortOptions
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.Mod69PageQuality
import eu.kanade.tachiyomi.data.download.Mod69SpaceUsed
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.mod69.Mod69Dot
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-09: which entries and categories take the most space, with delete and "make smaller" right there. */
class Mod69SpaceScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var again by remember { mutableIntStateOf(0) }
        var state by remember { mutableStateOf(Mod69SpaceUsed.State()) }
        var gone by remember { mutableStateOf(emptySet<Long>()) }
        var byCategory by rememberSaveable { mutableStateOf(false) }
        var deleting by remember { mutableStateOf<Mod69SpaceUsed.Item?>(null) }
        val categories by remember { Injekt.get<GetCategories>().subscribe() }.collectAsState(emptyList())

        LaunchedEffect(again) { Mod69SpaceUsed.measure().collect { state = it } }

        fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
        val items = remember(state, gone) { state.items.filter { it.manga.id !in gone }.sortedByDescending { it.bytes } }
        val total = items.sumOf { it.bytes }
        val isReady = state.total >= 0 && state.items.size >= state.total

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.mod69_space),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            if (isReady && items.isEmpty()) {
                EmptyScreen(KMR.strings.mod69_space_empty, modifier = Modifier.padding(contentPadding))
                return@Scaffold
            }
            LazyColumn(contentPadding = contentPadding) {
                item(key = "head") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(size(total), style = MaterialTheme.typography.displaySmall)
                        Text(
                            if (isReady) {
                                stringResource(KMR.strings.mod69_space_all, items.size)
                            } else {
                                stringResource(KMR.strings.mod69_space_busy, state.items.size, state.total.coerceAtLeast(0))
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isReady) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Mod69ShortOptions(
                            options = listOf(
                                false to stringResource(KMR.strings.mod69_space_entries),
                                true to stringResource(KMR.strings.mod69_space_categories),
                            ),
                            selected = byCategory,
                            onPick = { byCategory = it },
                        )
                    }
                }
                if (byCategory) {
                    val groups = items.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.bytes } to list.size }
                        .toList().sortedByDescending { it.second.first }
                    val biggest = groups.firstOrNull()?.second?.first?.coerceAtLeast(1) ?: 1
                    itemsIndexed(groups, key = { _, it -> "category-${it.first}" }) { i, (id, sum) ->
                        Mod69Line(
                            isFirst = i == 0,
                            isLast = i == groups.lastIndex,
                            modifier = Modifier.animateItem(),
                            title = categories.firstOrNull { it.id == id }?.visualName ?: stringResource(MR.strings.label_default),
                            subtitle = size(sum.first) + " · " + stringResource(KMR.strings.mod69_space_all, sum.second),
                            progress = sum.first.toFloat() / biggest,
                        ) { Mod69Dot(Icons.AutoMirrored.Outlined.Label) }
                    }
                } else {
                    val biggest = items.firstOrNull()?.bytes?.coerceAtLeast(1) ?: 1
                    itemsIndexed(items, key = { _, it -> it.manga.id }) { i, item ->
                        var open by remember { mutableStateOf(false) }
                        Mod69Line(
                            isFirst = i == 0,
                            isLast = i == items.lastIndex,
                            modifier = Modifier.animateItem(),
                            title = item.manga.title,
                            subtitle = size(item.bytes) + " · " +
                                stringResource(KMR.strings.mod69_search_chapters_count, item.chapters),
                            progress = item.bytes.toFloat() / biggest,
                            onClick = { navigator.push(MangaScreen(item.manga.id)) },
                            end = {
                                IconButton(onClick = { open = true }) {
                                    Icon(
                                        Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(MR.strings.action_menu_overflow_description),
                                    )
                                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(KMR.strings.mod69_convert_here)) },
                                            onClick = {
                                                open = false
                                                context.toast(KMR.strings.mod69_space_smaller_started)
                                                scope.launch {
                                                    Mod69PageQuality.convertLocal(downloaded(item.manga)) { again++ }
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(KMR.strings.mod69_space_delete)) },
                                            onClick = {
                                                open = false
                                                deleting = item
                                            },
                                        )
                                    }
                                }
                            },
                        ) {
                            MangaCover.Book(data = item.manga.asMangaCover(), modifier = Modifier.width(44.dp))
                        }
                    }
                }
            }
        }

        deleting?.let { item ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text(stringResource(KMR.strings.mod69_space_delete)) },
                text = {
                    Text(
                        stringResource(KMR.strings.mod69_space_delete_ask, item.chapters, item.manga.title, size(item.bytes)),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            deleting = null
                            Injekt.get<DownloadManager>()
                                .deleteManga(item.manga, Injekt.get<SourceManager>().getOrStub(item.manga.source))
                            gone = gone + item.manga.id
                        },
                    ) { Text(stringResource(MR.strings.action_delete)) }
                },
                dismissButton = {
                    TextButton(onClick = { deleting = null }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }

    private suspend fun downloaded(manga: Manga) = withContext(Dispatchers.IO) {
        val manager = Injekt.get<DownloadManager>()
        Injekt.get<GetChaptersByMangaId>().await(manga.id).filter {
            manager.isChapterDownloaded(it.name, it.scanlator, it.url, manga.ogTitle, manga.source)
        }
    }
}
// KMK <--
