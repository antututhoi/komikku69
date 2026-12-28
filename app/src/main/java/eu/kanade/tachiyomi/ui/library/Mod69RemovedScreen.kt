package eu.kanade.tachiyomi.ui.library

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.manga.Mod69Removed
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.domain.manga.model.MangaCover as MangaCoverData

// KMK -->
/** 69 mod FRK-08: entries taken out of the library, with a button to put each one back. */
class Mod69RemovedScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val entries by Mod69Removed.entries.collectAsState()
        val sources = remember { Injekt.get<SourceManager>() }
        var clearing by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Mod69Removed.tidy() } }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.mod69_removed),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                    actions = {
                        if (entries.isNotEmpty()) {
                            AppBarActions(
                                persistentListOf(
                                    AppBar.Action(
                                        title = stringResource(KMR.strings.mod69_removed_clear),
                                        icon = Icons.Outlined.DeleteSweep,
                                        onClick = { clearing = true },
                                    ),
                                ),
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { contentPadding ->
            if (entries.isEmpty()) {
                EmptyScreen(KMR.strings.mod69_removed_empty, modifier = Modifier.padding(contentPadding))
                return@Scaffold
            }
            LazyColumn(contentPadding = contentPadding) {
                item {
                    Text(
                        stringResource(KMR.strings.mod69_removed_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                itemsIndexed(entries, key = { _, it -> "${it.source}|${it.url}" }) { i, entry ->
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == entries.lastIndex,
                        modifier = Modifier.animateItem(),
                        title = entry.title,
                        titleLines = 2,
                        subtitle = sources.getOrStub(entry.source).name,
                        note = DateUtils.getRelativeTimeSpanString(entry.removedAt).toString(),
                        onClick = {
                            scope.launch {
                                val manga = withContext(Dispatchers.IO) {
                                    Injekt.get<MangaRepository>().getMangaByUrlAndSourceId(entry.url, entry.source)
                                }
                                if (manga != null) navigator.push(MangaScreen(manga.id))
                            }
                        },
                        end = {
                            Row {
                                IconButton(
                                    onClick = {
                                        scope.launchNonCancellable { Mod69Removed.restore(listOf(entry)) }
                                        scope.launch {
                                            snackbar.currentSnackbarData?.dismiss()
                                            snackbar.showSnackbar(
                                                context.stringResource(KMR.strings.mod69_removed_restored, entry.title),
                                            )
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Outlined.Restore,
                                        contentDescription = stringResource(KMR.strings.mod69_removed_restore),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = { Mod69Removed.forget(entry) }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(KMR.strings.mod69_removed_forget),
                                    )
                                }
                            }
                        },
                    ) {
                        MangaCover.Book(
                            data = MangaCoverData(
                                mangaId = entry.id,
                                sourceId = entry.source,
                                isMangaFavorite = false,
                                ogUrl = entry.cover,
                                lastModified = 0L,
                            ),
                            modifier = Modifier.width(44.dp),
                        )
                    }
                }
            }
        }

        if (clearing) {
            AlertDialog(
                onDismissRequest = { clearing = false },
                title = { Text(stringResource(KMR.strings.mod69_removed_clear)) },
                text = { Text(stringResource(KMR.strings.mod69_removed_clear_text)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            Mod69Removed.forgetAll()
                            clearing = false
                        },
                    ) { Text(stringResource(MR.strings.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { clearing = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }
}
// KMK <--
