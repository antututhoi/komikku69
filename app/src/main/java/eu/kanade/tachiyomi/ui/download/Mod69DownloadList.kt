package eu.kanade.tachiyomi.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.manga.components.mod69WithoutTitle
import eu.kanade.tachiyomi.data.download.model.Download
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69NewParts
import tachiyomi.presentation.core.components.Mod69Progress
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** Which entries are unfolded; remembered until the app is closed. */
object Mod69QueueFolds {
    val open: SnapshotStateMap<Long, Boolean> = mutableStateMapOf()
}

private sealed interface QueueRow {
    val key: String

    data class Head(val entry: DownloadQueueScreenModel.Entry, val isOpen: Boolean) : QueueRow {
        override val key = "e${entry.manga.id}"
    }

    data class Chapter(val download: Download, val isLast: Boolean) : QueueRow {
        override val key = "c${download.chapter.id}"
    }
}

/**
 * 69 mod: the download queue, one foldable block per entry.
 * Hold and drag an entry (folded) or a chapter to change the order.
 */
@Composable
fun Mod69DownloadList(
    entries: List<DownloadQueueScreenModel.Entry>,
    paused: Set<Long>,
    done: Map<Long, Int>,
    open: SnapshotStateMap<Long, Boolean>,
    screenModel: DownloadQueueScreenModel,
    onShowEntry: (Long) -> Unit,
    isRunning: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var order by remember { mutableStateOf(entries) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(entries, dragging) { if (!dragging) order = entries }

    // a queue with a single entry has nothing to fold away
    fun isOpen(id: Long) = open[id] ?: (order.size == 1)

    val rows = order.flatMap { entry ->
        val isOpen = isOpen(entry.manga.id)
        listOf<QueueRow>(QueueRow.Head(entry, isOpen)) +
            if (isOpen) {
                entry.downloads.mapIndexed { i, it -> QueueRow.Chapter(it, i == entry.downloads.lastIndex) }
            } else {
                emptyList()
            }
    }
    val rowOwner = rows.associate { row ->
        row.key to when (row) {
            is QueueRow.Head -> row.entry.manga.id
            is QueueRow.Chapter -> row.download.manga.id
        }
    }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
        val toKey = to.key as? String ?: return@rememberReorderableLazyListState
        val fromEntry = order.indexOfFirst { it.manga.id == rowOwner[fromKey] }
        val toEntry = order.indexOfFirst { it.manga.id == rowOwner[toKey] }
        if (fromEntry < 0 || toEntry < 0) return@rememberReorderableLazyListState
        if (fromKey.startsWith("e")) {
            if (fromEntry != toEntry) order = order.toMutableList().apply { add(toEntry, removeAt(fromEntry)) }
        } else if (fromEntry == toEntry && toKey.startsWith("c")) {
            val entry = order[fromEntry]
            val list = entry.downloads.toMutableList()
            val a = list.indexOfFirst { "c${it.chapter.id}" == fromKey }
            val b = list.indexOfFirst { "c${it.chapter.id}" == toKey }
            if (a < 0 || b < 0) return@rememberReorderableLazyListState
            list.add(b, list.removeAt(a))
            order = order.toMutableList().apply { set(fromEntry, entry.copy(downloads = list)) }
        }
    }
    fun dropped() {
        screenModel.reorder(order)
        dragging = false
    }

    // the title of an open entry stops at the top of the list, so the list itself has to begin below the title bar
    val listPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())
    LazyColumn(
        state = listState,
        contentPadding = listPadding,
        modifier = modifier.padding(top = contentPadding.calculateTopPadding()).fillMaxSize(),
    ) {
        item(key = "cool") { Mod69CoolCard(isRunning = isRunning) }
        val show: @Composable LazyItemScope.(QueueRow) -> Unit = { row ->
            ReorderableItem(reorderState, key = row.key) { isDragged ->
                val background = if (isDragged) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
                when (row) {
                    is QueueRow.Head -> {
                        val id = row.entry.manga.id
                        EntryRow(
                            entry = row.entry,
                            isOpen = row.isOpen,
                            paused = paused,
                            done = done[id] ?: 0,
                            screenModel = screenModel,
                            onToggle = { open[id] = !row.isOpen },
                            onShowEntry = { onShowEntry(id) },
                            modifier = Modifier
                                // an unfolded entry stays on top while its chapters scroll below it
                                .background(MaterialTheme.colorScheme.background)
                                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = if (row.isOpen) 0.dp else 2.dp)
                                .clip(if (row.isOpen) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else RoundedCornerShape(20.dp))
                                .mod69Fill(
                                    if (row.isOpen) MaterialTheme.colorScheme.surfaceContainerHigh else background,
                                    RoundedCornerShape(20.dp),
                                    isPlain = !row.isOpen && !isDragged,
                                )
                                .longPressDraggableHandle(
                                    enabled = !row.isOpen,
                                    onDragStarted = { dragging = true },
                                    onDragStopped = { dropped() },
                                ),
                        )
                    }
                    is QueueRow.Chapter -> ChapterRow(
                        download = row.download,
                        isLast = row.isLast,
                        isPaused = row.download.chapter.id in paused,
                        screenModel = screenModel,
                        onFold = { open[row.download.manga.id] = false },
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .clip(if (row.isLast) RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp) else RectangleShape)
                            .background(background)
                            .longPressDraggableHandle(
                                onDragStarted = { dragging = true },
                                onDragStopped = { dropped() },
                            ),
                    )
                }
            }
        }
        rows.forEach { row ->
            if (row is QueueRow.Head && row.isOpen) {
                stickyHeader(key = row.key, contentType = "open") { show(row) }
            } else {
                item(key = row.key, contentType = row::class) { show(row) }
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: DownloadQueueScreenModel.Entry,
    isOpen: Boolean,
    paused: Set<Long>,
    done: Int,
    screenModel: DownloadQueueScreenModel,
    onToggle: () -> Unit,
    onShowEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = done + entry.downloads.size
    val allPaused = entry.downloads.all { it.chapter.id in paused }
    // the chapter being downloaded now also moves the entry's bar
    val statuses = entry.downloads.take(MAX_WATCHED).map { it.statusFlow.collectAsState().value }
    val current = entry.downloads.getOrNull(statuses.indexOf(Download.State.DOWNLOADING))
    val currentProgress = current?.let { progressOf(it) } ?: 0
    val failed = entry.downloads.count { it.status == Download.State.ERROR }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
        MangaCover.Book(
            data = entry.manga,
            modifier = Modifier.height(56.dp),
            onClick = onShowEntry,
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = entry.manga.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(stringResource(KMR.strings.mod69_queue_done, done, total))
                    if (allPaused) append(" · ").append(stringResource(KMR.strings.mod69_queue_paused))
                    if (failed > 0) append(" · ").append(stringResource(KMR.strings.mod69_queue_failed)).append(" $failed")
                    append(" · ").append(entry.sourceName)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (done > 0 || current != null) {
                Bar(
                    progress = (done + currentProgress / 100f) / total,
                    color = MaterialTheme.colorScheme.primary,
                    height = 4,
                    isMoving = current != null,
                )
            }
        }
        Action(
            icon = if (allPaused) Icons.Filled.PlayArrow else Icons.Outlined.Pause,
            label = if (allPaused) MR.strings.action_resume else MR.strings.action_pause,
            onClick = { screenModel.setPaused(entry.downloads, !allPaused) },
        )
        Action(Icons.Outlined.Close, MR.strings.cancel_all_for_series) { screenModel.cancel(entry.downloads) }
        Menu(
            listOf(
                MR.strings.action_move_to_top_all_for_series to { screenModel.moveEntry(entry, true) },
                MR.strings.action_move_to_bottom_all_for_series to { screenModel.moveEntry(entry, false) },
                MR.strings.action_show_manga to onShowEntry,
            ),
        )
        Icon(
            imageVector = if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}

@Composable
private fun ChapterRow(
    download: Download,
    isLast: Boolean,
    isPaused: Boolean,
    screenModel: DownloadQueueScreenModel,
    onFold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status by download.statusFlow.collectAsState()
    val isActive = status == Download.State.DOWNLOADING && !isPaused
    val isFailed = status == Download.State.ERROR
    val progress = progressOf(download)
    val pages = download.pages
    val ready = download.downloadedImages
    val accent = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 52.dp)) {
        // the strip that folds the entry from anywhere in its list
        val foldLabel = stringResource(KMR.strings.mod69_queue_fold)
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .width(36.dp)
                .fillMaxHeight()
                .clickable(onClickLabel = foldLabel, onClick = onFold),
        ) {
            Box(
                Modifier
                    .padding(bottom = if (isLast) 8.dp else 0.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(if (isActive) accent.copy(alpha = 0.14f) else Color.Transparent),
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (isActive || isFailed) accent else Color.Transparent),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, top = 6.dp, bottom = 6.dp)
                    .alpha(if (isPaused) 0.5f else 1f),
            ) {
                Text(
                    text = mod69WithoutTitle(download.chapter.name, download.manga.title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isActive) FontWeight.Bold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        isFailed -> stringResource(KMR.strings.mod69_queue_failed)
                        pages != null && (isActive || ready > 0) -> {
                            val count = "$ready / ${pages.size} · $progress%"
                            if (isPaused) "${stringResource(KMR.strings.mod69_queue_paused)} · $count" else count
                        }
                        isPaused -> stringResource(KMR.strings.mod69_queue_paused)
                        isActive -> stringResource(KMR.strings.mod69_queue_starting)
                        else -> stringResource(KMR.strings.mod69_queue_waiting)
                        // copies of one chapter often share a name: the group tells them apart
                    } + download.chapter.scanlator?.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFailed) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // waiting chapters show no bar, unless a part is already there
                if (isActive || (progress > 0 && !isFailed)) {
                    Bar(progress / 100f, accent, height = 8, isMoving = isActive)
                }
            }
            when {
                isFailed -> Action(Icons.Outlined.Refresh, MR.strings.action_retry) {
                    screenModel.setPaused(listOf(download), false)
                }
                isPaused -> Action(Icons.Filled.PlayArrow, MR.strings.action_resume) {
                    screenModel.setPaused(listOf(download), false)
                }
                else -> Action(Icons.Outlined.Pause, MR.strings.action_pause) {
                    screenModel.setPaused(listOf(download), true)
                }
            }
            Action(Icons.Outlined.Close, MR.strings.action_cancel) { screenModel.cancel(listOf(download)) }
            Menu(
                listOf(
                    MR.strings.action_move_to_top to { screenModel.moveChapter(download, true) },
                    MR.strings.action_move_to_bottom to { screenModel.moveChapter(download, false) },
                ),
            )
        }
    }
}

/** Progress in percent; only downloads that have started are watched. */
@Composable
private fun progressOf(download: Download): Int {
    val status by download.statusFlow.collectAsState()
    var progress by remember(download) { mutableIntStateOf(download.progress) }
    LaunchedEffect(download, status) {
        progress = download.progress
        if (status == Download.State.DOWNLOADING) download.progressFlow.collect { progress = it }
    }
    return progress
}

@Composable
private fun Bar(progress: Float, color: Color, height: Int, isMoving: Boolean) {
    // KMK --> 69 mod FRK-10
    if (LocalMod69NewParts.current) {
        Mod69Progress(
            progress = { progress },
            color = color,
            isMoving = isMoving,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        return
    }
    // KMK <--
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        color = color,
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .height(height.dp)
            .clip(RoundedCornerShape(50)),
    )
}

@Composable
private fun Action(icon: ImageVector, label: StringResource, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Menu(actions: List<Pair<StringResource, () -> Unit>>) {
    var isShown by remember { mutableStateOf(false) }
    Box {
        Action(Icons.Outlined.MoreVert, MR.strings.action_menu_overflow_description) { isShown = true }
        DropdownMenu(expanded = isShown, onDismissRequest = { isShown = false }) {
            actions.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        isShown = false
                        action()
                    },
                )
            }
        }
    }
}

private const val MAX_WATCHED = 30
// KMK <--
