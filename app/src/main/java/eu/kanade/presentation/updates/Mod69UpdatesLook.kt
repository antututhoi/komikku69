package eu.kanade.presentation.updates

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import eu.kanade.tachiyomi.util.lang.toLocalDate
import me.saket.swipe.SwipeAction
import me.saket.swipe.SwipeableActionsBox
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.updates.service.UpdatesPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.mod69ListCard
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.selectedBackground
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

// KMK -->
/** 69 mod VIS-11: the optional parts of the Updates tab. */
class Mod69UpdatesLook(
    val cards: Boolean,
    val showCovers: Boolean,
    val showChips: Boolean,
    private val library: Map<Long, LibraryManga>,
    private val categories: List<Category>,
    private val chips: Set<String>,
    private val onChips: (Set<String>) -> Unit,
) {
    @Composable
    fun filter(items: List<UpdatesItem>): List<UpdatesItem> {
        if (!showChips || chips.isEmpty()) return items
        return remember(items, chips, library) {
            val wanted = chips.mapNotNull(String::toLongOrNull).toSet()
            items.filter { item ->
                val own = library[item.update.mangaId]?.categories.orEmpty()
                ("unread" !in chips || !item.update.read) &&
                    (wanted.isEmpty() || own.any { it in wanted } || (own.isEmpty() && 0L in wanted))
            }
        }
    }

    @Composable
    fun Chips() {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            val names = listOf("unread" to stringResource(MR.strings.action_filter_unread)) +
                categories.map {
                    it.id.toString() to if (it.isSystemCategory) stringResource(MR.strings.label_default) else it.name
                }
            names.forEach { (key, name) ->
                FilterChip(
                    selected = key in chips,
                    onClick = { onChips(if (key in chips) chips - key else chips + key) },
                    label = { Text(name) },
                )
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    fun Covers(items: List<UpdatesItem>, onClick: (UpdatesItem) -> Unit) {
        var isOpen by rememberSaveable { mutableStateOf(false) }
        val titles = remember(items) {
            items.filter { !it.update.read }.groupBy { it.update.mangaId }.values.toList()
        }
        if (titles.isEmpty()) return
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            ) {
                Text(
                    stringResource(KMR.strings.mod69_updates_titles),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { isOpen = !isOpen }) {
                    Text(
                        stringResource(if (isOpen) KMR.strings.mod69_updates_less else KMR.strings.mod69_updates_more),
                    )
                }
            }
            if (isOpen) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) { titles.forEach { CoverCell(it, onClick) } }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                ) { items(titles, key = { it.first().update.mangaId }) { CoverCell(it, onClick) } }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    @Composable
    private fun CoverCell(chapters: List<UpdatesItem>, onClick: (UpdatesItem) -> Unit) {
        val first = chapters.first()
        val entry = library[first.update.mangaId]
        Column(modifier = Modifier.width(82.dp)) {
            Box {
                MangaCover.Book(
                    data = first.update.coverData,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    onClick = { onClick(first) },
                )
                Badge(modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)) { Text("${chapters.size}") }
                if (entry != null && entry.totalChapters > 0) {
                    CircularProgressIndicator(
                        progress = { entry.readCount.toFloat() / entry.totalChapters },
                        strokeWidth = 3.dp,
                        gapSize = 0.dp,
                        trackColor = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(20.dp),
                    )
                }
            }
            Text(
                first.update.mangaTitle,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun rememberMod69UpdatesLook(): Mod69UpdatesLook {
    val preferences = remember { Injekt.get<UpdatesPreferences>() }
    val cards by remember { preferences.mod69Cards() }.collectAsState()
    val covers by remember { preferences.mod69Covers() }.collectAsState()
    val showChips by remember { preferences.mod69Chips() }.collectAsState()
    val library by remember { Injekt.get<GetLibraryManga>().subscribe() }.collectAsState(emptyList())
    val categories by remember { Injekt.get<GetCategories>().subscribe() }.collectAsState(emptyList())
    var chips by rememberSaveable { mutableStateOf("") }
    return Mod69UpdatesLook(
        cards = cards,
        showCovers = covers,
        showChips = showChips,
        library = remember(library) { library.associateBy { it.id } },
        categories = categories,
        chips = chips.split(",").filter(String::isNotEmpty).toSet(),
        onChips = { chips = it.joinToString(",") },
    )
}

/** New chapters per day, and per title within a day; the newest chapter of a title comes first. */
fun mod69GroupUpdates(items: List<UpdatesItem>): List<Pair<LocalDate, List<List<UpdatesItem>>>> = items
    .groupBy { it.update.dateFetch.toLocalDate() }
    .map { (day, list) -> day to list.groupBy { it.update.mangaId }.values.toList() }

fun LazyListScope.mod69UpdateCards(
    groups: List<Pair<LocalDate, List<List<UpdatesItem>>>>,
    selectionMode: Boolean,
    onOpenEntry: (UpdatesItem) -> Unit,
    onRead: (UpdatesItem) -> Unit,
    onSelect: (List<UpdatesItem>) -> Unit,
    onMarkRead: (List<UpdatesItem>) -> Unit,
) {
    groups.forEach { (day, titles) ->
        item(key = "mod69-day-$day") { ListGroupHeader(text = relativeDateText(day)) }
        items(titles, key = { "mod69-card-$day-${it.first().update.mangaId}" }) { chapters ->
            Card(chapters, selectionMode, onOpenEntry, onRead, onSelect, onMarkRead)
        }
    }
}

@Composable
private fun Card(
    chapters: List<UpdatesItem>,
    selectionMode: Boolean,
    onOpenEntry: (UpdatesItem) -> Unit,
    onRead: (UpdatesItem) -> Unit,
    onSelect: (List<UpdatesItem>) -> Unit,
    onMarkRead: (List<UpdatesItem>) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val newest = chapters.first()
    // the oldest unread one is where you go on
    val next = chapters.lastOrNull { !it.update.read } ?: newest
    val unread = chapters.count { !it.update.read }
    val mark = SwipeAction(
        icon = rememberVectorPainter(Icons.Outlined.Done),
        background = MaterialTheme.colorScheme.primaryContainer,
        isUndo = unread == 0,
        onSwipe = { onMarkRead(chapters) },
    )
    SwipeableActionsBox(
        modifier = Modifier.mod69ListCard().clipToBounds(),
        startActions = listOf(mark),
        endActions = listOf(mark),
        swipeThreshold = 80.dp,
        backgroundUntilSwipeThreshold = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .selectedBackground(chapters.all { it.selected })
                .combinedClickable(
                    onClick = { if (selectionMode) onSelect(chapters) else onOpenEntry(newest) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelect(chapters)
                    },
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            MangaCover.Square(
                data = newest.update.coverData,
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(10.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    newest.update.mangaTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (unread > 0) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (unread > 0) Badge(modifier = Modifier.padding(end = 6.dp).size(8.dp))
                    Text(
                        text = when (unread) {
                            0 -> stringResource(KMR.strings.mod69_updates_all_read)
                            1 -> stringResource(KMR.strings.mod69_updates_new_one)
                            else -> stringResource(KMR.strings.mod69_updates_new, unread)
                        } + " · " + eu.kanade.domain.chapter.Mod69ChapterEdits.name(next.update.mangaId, next.update.chapterUrl, next.update.chapterName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FilledTonalIconButton(onClick = { onRead(next) }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(MR.strings.action_start))
            }
        }
    }
}
// KMK <--
