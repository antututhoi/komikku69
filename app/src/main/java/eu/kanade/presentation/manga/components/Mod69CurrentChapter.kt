package eu.kanade.presentation.manga.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.manga.ChapterList
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod: the chapter you are on: the one opened last. Without history (incognito, history deleted) it is the one
 * you stopped in the middle of. Null when nothing was read yet.
 *
 * @param all every chapter of the entry
 * @param shown the chapters of the list, after filters and "one row per chapter"
 */
@Composable
fun rememberMod69CurrentChapter(all: List<ChapterList.Item>, shown: List<ChapterList.Item>): Long? {
    // a merged entry has chapters of several entries
    val mangaIds = remember(all) { all.map { it.chapter.mangaId }.distinct() }
    val lastRead by remember(mangaIds) {
        val getHistory = Injekt.get<GetHistory>()
        if (mangaIds.isEmpty()) {
            flowOf(null)
        } else {
            combine(mangaIds.map(getHistory::mod69Subscribe)) { lists ->
                lists.flatMap { it }
                    .filter { (it.readAt?.time ?: 0L) > 0L }
                    .maxByOrNull { it.readAt!!.time }
                    ?.chapterId
            }.distinctUntilChanged()
        }
    }.collectAsState(null)
    return remember(lastRead, all, shown) {
        if (lastRead != null) {
            shown.find { it.id == lastRead }?.id ?: run {
                // the same chapter from another group or source is shown instead
                val number = all.find { it.id == lastRead }?.chapter?.chapterNumber
                shown.find { number != null && number >= 0 && it.chapter.chapterNumber == number }?.id
            }
        } else {
            shown.filter { !it.chapter.read && it.chapter.lastPageRead > 0 }.minByOrNull { it.chapter.sourceOrder }?.id
        }
    }
}

/** Where [id] is among the rows that [chapters] make in a list, and how many rows there are. */
internal fun mod69RowOf(chapters: List<ChapterList>, id: Long?): Pair<Int, Int> {
    val columns = Injekt.get<LibraryPreferences>().mod69ChapterGridColumns().get()
    val shown = Mod69ChapterSearch.filter(chapters)
    if (columns > 0) {
        val items = shown.filterIsInstance<ChapterList.Item>()
        val index = items.indexOfFirst { it.id == id }
        return (if (index < 0) -1 else index / columns) to (items.size + columns - 1) / columns
    }
    return shown.indexOfFirst { it is ChapterList.Item && it.id == id } to shown.size
}

/**
 * 69 mod: round button that brings the chapter you are on back to the middle. Only there when it is out of sight.
 *
 * @param row its place in the list, -1 when it is not in the list
 * @param above how much of the top of the list is covered by a title bar
 * @param below how much of its end is below the screen
 */
@Composable
fun Mod69JumpButton(
    list: LazyListState,
    row: () -> Int,
    modifier: Modifier = Modifier,
    above: () -> Int = { 0 },
    below: () -> Int = { 0 },
) {
    val scope = rememberCoroutineScope()
    val currentRow by rememberUpdatedState(row)
    val currentAbove by rememberUpdatedState(above)
    val currentBelow by rememberUpdatedState(below)
    val isAway by remember(list) {
        derivedStateOf {
            val target = currentRow()
            val info = list.layoutInfo
            val end = info.viewportEndOffset - info.afterContentPadding - currentBelow().coerceAtLeast(0)
            val start = currentAbove()
            target >= 0 && info.visibleItemsInfo.isNotEmpty() && info.visibleItemsInfo.none {
                // at least half of it can be seen
                it.index == target && it.offset + it.size / 2 in start..end
            }
        }
    }
    AnimatedVisibility(isAway, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut(), modifier = modifier) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            onClick = {
                scope.launch {
                    val info = list.layoutInfo
                    val start = currentAbove()
                    val end = info.viewportEndOffset - info.afterContentPadding - currentBelow().coerceAtLeast(0)
                    val place = start + ((end - start) / 3).coerceAtLeast(0)
                    // without the space the list itself keeps free at its top
                    list.animateScrollToItem(currentRow().coerceAtLeast(0), -(place - info.beforeContentPadding))
                }
            },
            shape = CircleShape,
            color = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.MyLocation, contentDescription = stringResource(KMR.strings.mod69_jump_current))
            }
        }
    }
}
// KMK <--
