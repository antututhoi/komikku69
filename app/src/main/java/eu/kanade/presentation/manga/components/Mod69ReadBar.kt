package eu.kanade.presentation.manga.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.chapter.mod69Name
import eu.kanade.tachiyomi.ui.manga.ChapterList
import eu.kanade.tachiyomi.util.chapter.getNextUnread
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69NewParts
import tachiyomi.presentation.core.components.LocalMod69PureBlack
import tachiyomi.presentation.core.components.mod69OutlineOnBlack
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** "One Piece - Chapter 5" → "Chapter 5": the name of the entry is already on the screen. */
internal fun mod69WithoutTitle(name: String, title: String): String {
    if (title.length < 2 || !name.startsWith(title, ignoreCase = true)) return name
    return name.drop(title.length).trimStart(' ', '-', '–', '—', ':', '|', ',', '.', '~', '_').ifBlank { name }
}

/**
 * 69 mod: the read button, always at the bottom of the entry page, with the chapter it opens.
 *
 * @param isPlain only the button, without a bar behind it
 * @param onOpenPanel opens the pull-up panel with the chapters; null when the panel is off
 */
@Composable
fun Mod69ReadBar(
    manga: Manga,
    chapters: List<ChapterList.Item>,
    onRead: () -> Unit,
    onReadChapter: (Chapter) -> Unit,
    isPlain: Boolean = false,
    onOpenPanel: (() -> Unit)? = null,
) {
    if (chapters.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val next = remember(chapters, manga) { chapters.getNextUnread(manga) }
    val first = remember(chapters) { chapters.maxBy { it.chapter.sourceOrder }.chapter }
    val isStarted = remember(chapters) { chapters.any { it.chapter.read || it.chapter.lastPageRead > 0 } }
    val shown = next ?: first
    // FRK-10: other places to start from, without the one the button opens anyway
    val others = remember(chapters, shown) {
        val sorted = chapters.map { it.chapter }.sortedByDescending { it.sourceOrder }
        listOf(
            KMR.strings.mod69_bar_first to sorted.first(),
            KMR.strings.mod69_bar_last_read to sorted.takeWhile { it.id != shown.id }.lastOrNull { it.read },
            KMR.strings.mod69_bar_newest to sorted.last(),
        ).filter { (_, chapter) -> chapter != null && chapter.id != shown.id }.distinctBy { it.second?.id }
    }
    val isSplit = LocalMod69NewParts.current && others.isNotEmpty()
    var isOpen by remember { mutableStateOf(false) }
    val drag = rememberDraggableState { if (it < -6f) onOpenPanel?.invoke() }

    Surface(
        color = when {
            isPlain -> Color.Transparent
            LocalMod69PureBlack.current -> Color.Black
            else -> scheme.surfaceContainer
        },
        border = if (isPlain) null else mod69OutlineOnBlack(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = if (isPlain) 0.dp else 6.dp,
        modifier = Modifier.draggable(drag, Orientation.Vertical, enabled = onOpenPanel != null),
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            if (onOpenPanel != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .align(Alignment.CenterHorizontally)
                        .size(width = 32.dp, height = 4.dp)
                        .background(scheme.outlineVariant, CircleShape),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isSplit) 3.dp else 8.dp),
                modifier = Modifier.height(IntrinsicSize.Min).padding(start = 12.dp, end = 12.dp, top = if (onOpenPanel != null) 8.dp else 10.dp, bottom = 10.dp),
            ) {
                if (onOpenPanel != null) {
                    Surface(
                        onClick = onOpenPanel,
                        color = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.padding(end = if (isSplit) 5.dp else 0.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = stringResource(KMR.strings.mod69_panel_chapters, chapters.size),
                                modifier = Modifier.size(22.dp),
                            )
                            Text("${chapters.size}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Surface(
                    onClick = { if (next != null) onRead() else onReadChapter(first) },
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                    shape = if (isSplit) {
                        RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                    } else {
                        RoundedCornerShape(30.dp)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.heightIn(min = 60.dp).padding(start = 10.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp).background(scheme.onPrimary, CircleShape)) {
                            Icon(
                                if (next == null) Icons.Rounded.Replay else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    next == null -> stringResource(KMR.strings.mod69_read_again)
                                    next.lastPageRead > 0 ->
                                        stringResource(KMR.strings.mod69_bar_continue_page, (next.lastPageRead + 1).toInt())
                                    isStarted -> stringResource(KMR.strings.mod69_bar_continue)
                                    else -> stringResource(KMR.strings.mod69_bar_start)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = mod69WithoutTitle(shown.mod69Name, manga.title),
                                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp),
                                color = scheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (isSplit) {
                    ReadMenu(
                        choices = others.mapNotNull { (label, chapter) -> chapter?.let { stringResource(label) to it } },
                        title = manga.title,
                        isOpen = isOpen,
                        onOpen = { isOpen = it },
                        onPick = onReadChapter,
                    )
                }
            }
        }
    }
}

/** FRK-10: the small second half of the read button. Its corners get round and the arrow turns while the menu is open. */
@Composable
private fun ReadMenu(
    choices: List<Pair<String, Chapter>>,
    title: String,
    isOpen: Boolean,
    onOpen: (Boolean) -> Unit,
    onPick: (Chapter) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val inner by animateDpAsState(if (isOpen) 30.dp else 8.dp, label = "corner")
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, label = "arrow")
    Surface(
        onClick = { onOpen(!isOpen) },
        color = scheme.primary,
        contentColor = scheme.onPrimary,
        shape = RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = 30.dp, bottomEnd = 30.dp),
        modifier = Modifier.width(56.dp).fillMaxHeight(),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(KMR.strings.mod69_bar_more),
                modifier = Modifier.size(26.dp).rotate(turn),
            )
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { onOpen(false) }) {
            choices.forEach { (label, chapter) ->
                DropdownMenuItem(
                    text = {
                        Column(modifier = Modifier.widthIn(max = 260.dp).padding(vertical = 4.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                mod69WithoutTitle(chapter.mod69Name, title),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onClick = {
                        onOpen(false)
                        onPick(chapter)
                    },
                )
            }
        }
    }
}
// KMK <--
