package eu.kanade.tachiyomi.ui.download

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.NestedMenuItem
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69NewParts
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen

object DownloadQueueScreen : Screen() {
    @Suppress("unused")
    private fun readResolve(): Any = DownloadQueueScreen

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel {
            DownloadQueueScreenModel()
        }
        val downloadList by screenModel.state.collectAsState()
        // KMK -->
        val isRunning by screenModel.isDownloaderRunning.collectAsState()
        val open = remember { Mod69QueueFolds.open }
        // KMK <--
        val downloadCount by remember {
            derivedStateOf { downloadList.sumOf { it.downloads.size } }
        }

        val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
        var fabExpanded by remember { mutableStateOf(true) }
        val nestedScrollConnection = remember {
            // All this lines just for fab state :/
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    fabExpanded = available.y >= 0
                    return scrollBehavior.nestedScrollConnection.onPreScroll(available, source)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    return scrollBehavior.nestedScrollConnection.onPostScroll(consumed, available, source)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    return scrollBehavior.nestedScrollConnection.onPreFling(available)
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    return scrollBehavior.nestedScrollConnection.onPostFling(consumed, available)
                }
            }
        }

        Scaffold(
            topBar = {
                AppBar(
                    titleContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                // KMK -->
                                text = stringResource(KMR.strings.mod69_downloads_title),
                                fontWeight = FontWeight.SemiBold,
                                // KMK <--
                                maxLines = 1,
                                modifier = Modifier.weight(1f, false),
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (downloadCount > 0) {
                                val pillAlpha = if (isSystemInDarkTheme()) 0.12f else 0.08f
                                Pill(
                                    text = "$downloadCount",
                                    modifier = Modifier.padding(start = 4.dp),
                                    color = MaterialTheme.colorScheme.onBackground
                                        .copy(alpha = pillAlpha),
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    },
                    navigateUp = navigator::pop,
                    actions = {
                        if (downloadList.isNotEmpty()) {
                            // KMK -->
                            // With the newest parts these are in the floating tool bar, near the thumb
                            if (LocalMod69NewParts.current) return@AppBar
                            var sortExpanded by remember { mutableStateOf(false) }
                            SortMenu(sortExpanded, { sortExpanded = false }, screenModel)
                            // KMK <--

                            AppBarActions(
                                persistentListOf(
                                    AppBar.Action(
                                        title = stringResource(MR.strings.action_sort),
                                        icon = Icons.AutoMirrored.Outlined.Sort,
                                        onClick = { sortExpanded = true },
                                    ),
                                    // KMK -->
                                    if (downloadList.any { open[it.manga.id] ?: (downloadList.size == 1) }) {
                                        AppBar.Action(
                                            title = stringResource(KMR.strings.mod69_queue_fold_all),
                                            icon = Icons.Outlined.UnfoldLess,
                                            onClick = { downloadList.forEach { open[it.manga.id] = false } },
                                        )
                                    } else {
                                        AppBar.Action(
                                            title = stringResource(KMR.strings.mod69_queue_open_all),
                                            icon = Icons.Outlined.UnfoldMore,
                                            onClick = { downloadList.forEach { open[it.manga.id] = true } },
                                        )
                                    },
                                    // KMK <--
                                    AppBar.OverflowAction(
                                        title = stringResource(MR.strings.action_cancel_all),
                                        onClick = { screenModel.clearQueue() },
                                    ),
                                ),
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            floatingActionButton = {
                // KMK --> 69 mod FRK-10
                if (LocalMod69NewParts.current) {
                    if (downloadList.isNotEmpty()) {
                        Mod69QueueToolbar(
                            isRunning = isRunning,
                            isExpanded = fabExpanded,
                            isAnyOpen = downloadList.any { open[it.manga.id] ?: (downloadList.size == 1) },
                            onFold = { isOpen -> downloadList.forEach { open[it.manga.id] = isOpen } },
                            count = downloadCount,
                            screenModel = screenModel,
                        )
                    }
                    return@Scaffold
                }
                // KMK <--
                SmallExtendedFloatingActionButton(
                    text = {
                        val id = if (isRunning) {
                            MR.strings.action_pause
                        } else {
                            MR.strings.action_resume
                        }
                        Text(text = stringResource(id))
                    },
                    icon = {
                        val icon = if (isRunning) {
                            Icons.Outlined.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        }
                        Icon(imageVector = icon, contentDescription = null)
                    },
                    onClick = {
                        if (isRunning) {
                            screenModel.pauseDownloads()
                        } else {
                            screenModel.startDownloads()
                        }
                    },
                    expanded = fabExpanded,
                    modifier = Modifier.animateFloatingActionButton(
                        visible = downloadList.isNotEmpty(),
                        alignment = Alignment.BottomEnd,
                    ),
                )
            },
        ) { contentPadding ->
            if (downloadList.isEmpty()) {
                EmptyScreen(
                    stringRes = MR.strings.information_no_downloads,
                    modifier = Modifier.padding(contentPadding),
                )
                return@Scaffold
            }

            // KMK --> 69 mod: grouped by entry
            val paused by screenModel.paused.collectAsState()
            val done by screenModel.done.collectAsState()
            Mod69DownloadList(
                entries = downloadList,
                paused = paused,
                done = done,
                open = open,
                screenModel = screenModel,
                onShowEntry = { navigator.push(MangaScreen(it)) },
                isRunning = isRunning,
                contentPadding = contentPadding,
                modifier = Modifier.nestedScroll(nestedScrollConnection),
            )
            // KMK <--
        }
    }
}

// KMK -->
/** 69 mod FRK-10: everything for the queue in one floating bar; it shrinks to the pause button while you scroll. */
@Composable
private fun Mod69QueueToolbar(
    isRunning: Boolean,
    isExpanded: Boolean,
    isAnyOpen: Boolean,
    onFold: (Boolean) -> Unit,
    count: Int,
    screenModel: DownloadQueueScreenModel,
) {
    var isSorting by remember { mutableStateOf(false) }
    var isAsking by remember { mutableStateOf(false) }
    HorizontalFloatingToolbar(
        expanded = isExpanded,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        floatingActionButton = {
            FloatingToolbarDefaults.VibrantFloatingActionButton(
                onClick = { if (isRunning) screenModel.pauseDownloads() else screenModel.startDownloads() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    if (isRunning) Icons.Outlined.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (isRunning) MR.strings.action_pause else MR.strings.action_resume),
                )
            }
        },
    ) {
        IconButton(onClick = { isSorting = true }) {
            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = stringResource(MR.strings.action_sort))
            SortMenu(isSorting, { isSorting = false }, screenModel)
        }
        IconButton(onClick = { onFold(!isAnyOpen) }) {
            Icon(
                if (isAnyOpen) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                contentDescription = stringResource(
                    if (isAnyOpen) KMR.strings.mod69_queue_fold_all else KMR.strings.mod69_queue_open_all,
                ),
            )
        }
        IconButton(onClick = { isAsking = true }) {
            Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(MR.strings.action_cancel_all))
        }
    }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(MR.strings.action_cancel_all)) },
            text = { Text(stringResource(KMR.strings.mod69_queue_clear_ask, count)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        screenModel.clearQueue()
                    },
                ) { Text(stringResource(MR.strings.action_cancel_all)) }
            },
            dismissButton = {
                TextButton(onClick = { isAsking = false }) { Text(stringResource(KMR.strings.mod69_queue_clear_keep)) }
            },
        )
    }
}

@Composable
private fun SortMenu(sortExpanded: Boolean, onDismissRequest: () -> Unit, screenModel: DownloadQueueScreenModel) {
    DropdownMenu(
        expanded = sortExpanded,
        onDismissRequest = onDismissRequest,
    ) {
        NestedMenuItem(
            text = { Text(text = stringResource(MR.strings.action_order_by_upload_date)) },
            children = { closeMenu ->
                DropdownMenuItem(
                    text = { Text(text = stringResource(MR.strings.action_newest)) },
                    onClick = {
                        screenModel.sort(
                            { it.chapter.dateUpload },
                            true,
                        )
                        closeMenu()
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = stringResource(MR.strings.action_oldest)) },
                    onClick = {
                        screenModel.sort(
                            { it.chapter.dateUpload },
                            false,
                        )
                        closeMenu()
                    },
                )
            },
        )
        NestedMenuItem(
            text = { Text(text = stringResource(MR.strings.action_order_by_chapter_number)) },
            children = { closeMenu ->
                DropdownMenuItem(
                    text = { Text(text = stringResource(MR.strings.action_asc)) },
                    onClick = {
                        screenModel.sort(
                            { it.chapter.chapterNumber },
                            false,
                        )
                        closeMenu()
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = stringResource(MR.strings.action_desc)) },
                    onClick = {
                        screenModel.sort(
                            { it.chapter.chapterNumber },
                            true,
                        )
                        closeMenu()
                    },
                )
            },
        )
    }
}
// KMK <--
