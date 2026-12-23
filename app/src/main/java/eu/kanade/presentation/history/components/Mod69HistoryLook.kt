package eu.kanade.presentation.history.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.history.HistoryUiModel
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.data.Mod69PageCounts
import eu.kanade.tachiyomi.data.download.DownloadManager
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.history.service.HistoryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.selectedBackground
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod CMP-H1 / VIS-12: how the History tab looks. */
class Mod69HistoryLook(
    private val preferences: HistoryPreferences,
    val everyChapter: Boolean,
    val look: String,
    val perRow: Int,
    val byDay: Boolean,
    val titleOver: Boolean,
    val wide: Boolean,
    val showChips: Boolean,
    val continueButton: Boolean,
    private val chips: Set<String>,
    private val onChips: (Set<String>) -> Unit,
) {
    fun toggleEveryChapter() = preferences.mod69EveryChapter().set(!everyChapter)

    @Composable
    fun filter(list: List<HistoryWithRelations>): List<HistoryWithRelations> {
        if (!showChips || chips.isEmpty()) return list
        return remember(list, chips) {
            list.filter { item ->
                ("reading" !in chips || !item.read) &&
                    ("new" !in chips || item.unreadCount > 0) &&
                    ("done" !in chips || item.unreadCount <= 0) &&
                    ("device" !in chips || isOnDevice(item))
            }
        }
    }

    private fun isOnDevice(item: HistoryWithRelations): Boolean = Injekt.get<DownloadManager>().getDownloadCount(
        Manga.create().copy(id = item.mangaId, ogTitle = item.ogTitle, source = item.coverData.sourceId),
    ) > 0

    @Composable
    fun Chips() {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            listOf(
                "reading" to KMR.strings.mod69_chip_reading,
                "device" to KMR.strings.mod69_chip_device,
                "new" to KMR.strings.mod69_chip_new,
                "done" to KMR.strings.mod69_chip_done,
            ).forEach { (key, name) ->
                FilterChip(
                    selected = key in chips,
                    onClick = { onChips(if (key in chips) chips - key else chips + key) },
                    label = { Text(stringResource(name)) },
                )
            }
        }
    }
}

@Composable
fun rememberMod69HistoryLook(): Mod69HistoryLook {
    val preferences = remember { Injekt.get<HistoryPreferences>() }
    val everyChapter by remember { preferences.mod69EveryChapter() }.collectAsState()
    val look by remember { preferences.mod69Look() }.collectAsState()
    val perRow by remember { preferences.mod69PerRow() }.collectAsState()
    val byDay by remember { preferences.mod69ByDay() }.collectAsState()
    val titleOver by remember { preferences.mod69TitleOver() }.collectAsState()
    val wide by remember { preferences.mod69Wide() }.collectAsState()
    val showChips by remember { preferences.mod69Chips() }.collectAsState()
    val continueButton by remember { preferences.mod69Continue() }.collectAsState()
    var chips by rememberSaveable { mutableStateOf("") }
    return Mod69HistoryLook(
        preferences = preferences,
        everyChapter = everyChapter,
        look = look,
        perRow = perRow,
        byDay = byDay,
        titleOver = titleOver,
        wide = wide,
        showChips = showChips,
        continueButton = continueButton,
        chips = chips.split(",").filter(String::isNotEmpty).toSet(),
        onChips = { chips = it.joinToString(",") },
    )
}

/** The compact list, the grid and the covers-only grid. */
@Composable
fun Mod69HistoryItems(
    look: Mod69HistoryLook,
    history: List<HistoryUiModel>,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    onClickEntry: (HistoryWithRelations) -> Unit,
    onClickResume: (HistoryWithRelations) -> Unit,
    onSelect: (HistoryWithRelations, byHold: Boolean) -> Unit,
    selectionMode: Boolean,
) {
    val isList = look.look == "compact"
    val gap = if (look.wide) 14.dp else 6.dp
    val haptic = LocalHapticFeedback.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isList) 1 else look.perRow.coerceIn(2, 6)),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(if (isList) 0.dp else gap),
        verticalArrangement = Arrangement.spacedBy(if (isList) 0.dp else gap),
        modifier = Modifier.padding(horizontal = if (isList) 0.dp else 12.dp),
    ) {
        items(
            items = history,
            key = { "history-${it.hashCode()}" },
            contentType = { it::class },
            span = { GridItemSpan(if (it is HistoryUiModel.Header) maxLineSpan else 1) },
        ) { model ->
            when (model) {
                is HistoryUiModel.Header -> ListGroupHeader(text = relativeDateText(model.date))
                is HistoryUiModel.Item -> {
                    val item = model.item
                    val isSelected = item.chapterId in selection
                    val percent = remember(item) {
                        Mod69PageCounts.percent(item.chapterId, item.read, item.lastPageRead)
                    }
                    val onHold = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelect(item, true)
                    }
                    val onRead = { if (selectionMode) onSelect(item, false) else onClickResume(item) }
                    val onEntry = { if (selectionMode) onSelect(item, false) else onClickEntry(item) }
                    if (isList) {
                        CompactRow(item, percent, isSelected, onRead, onEntry, onHold)
                    } else {
                        GridCell(
                            item = item,
                            percent = percent,
                            isSelected = isSelected,
                            showTitle = look.look == "grid",
                            titleOver = look.titleOver,
                            onRead = onRead,
                            onEntry = onEntry,
                            onHold = onHold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactRow(
    item: HistoryWithRelations,
    percent: Int?,
    isSelected: Boolean,
    onRead: () -> Unit,
    onEntry: () -> Unit,
    onHold: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectedBackground(isSelected)
            .combinedClickable(onClick = onRead, onLongClick = onHold)
            .height(52.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        MangaCover.Square(data = item.coverData, modifier = Modifier.size(44.dp), onClick = onEntry)
        Text(
            text = item.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        Text(
            text = chapterText(item, percent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (item.unreadCount > 0) Badge(modifier = Modifier.padding(start = 8.dp)) { Text("${item.unreadCount}") }
    }
}

@Composable
private fun chapterText(item: HistoryWithRelations, percent: Int?): String {
    val chapter = if (item.chapterNumber > -1) {
        stringResource(KMR.strings.mod69_window_chapter, formatChapterNumber(item.chapterNumber))
    } else {
        ""
    }
    return listOfNotNull(chapter.ifEmpty { null }, percent?.let { "$it%" }).joinToString(" · ")
}

@Composable
private fun GridCell(
    item: HistoryWithRelations,
    percent: Int?,
    isSelected: Boolean,
    showTitle: Boolean,
    titleOver: Boolean,
    onRead: () -> Unit,
    onEntry: () -> Unit,
    onHold: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column {
        Box(
            modifier = Modifier
                .clip(shape)
                .border(3.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                .combinedClickable(onClick = onRead, onLongClick = onHold),
        ) {
            MangaCover.Book(data = item.coverData, modifier = Modifier.fillMaxWidth(), shape = shape)
            if (item.unreadCount > 0) {
                Badge(modifier = Modifier.align(Alignment.TopStart).padding(6.dp)) { Text("${item.unreadCount}") }
            }
            if (percent != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                ) {
                    CircularProgressIndicator(
                        progress = { percent / 100f },
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        gapSize = 0.dp,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = if (percent >= 100) "✓" else "$percent",
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (showTitle && titleOver) {
                Text(
                    text = item.title,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                        .combinedClickable(onClick = onEntry, onLongClick = onHold)
                        .padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 6.dp),
                )
            }
        }
        if (showTitle && !titleOver) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onEntry, onLongClick = onHold)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Text(
                    text = item.title,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = chapterText(item, null),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
// KMK <--
