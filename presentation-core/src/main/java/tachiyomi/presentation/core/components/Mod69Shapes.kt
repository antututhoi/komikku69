package tachiyomi.presentation.core.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// KMK -->
/** True inside a panel, whose own colour is darker: cards are brighter there. */
val LocalMod69InSheet = compositionLocalOf { false }

/** True with "Pure black dark mode": frames are an outline there, because a dark grey can't be told from black. */
val LocalMod69PureBlack = staticCompositionLocalOf { false }

/** How much of the accent colour is left in those outlines, in percent. Settings → Appearance. */
val LocalMod69OutlineStrength = compositionLocalOf { 25 }

/** The outline of a frame on pure black: the accent colour of the theme, but dark, so it does not shout. */
@Composable
fun mod69FrameLine(): Color {
    val strength = LocalMod69OutlineStrength.current.coerceIn(5, 100) / 100f
    return MaterialTheme.colorScheme.primary.copy(alpha = strength).compositeOver(Color.Black)
}

/**
 * 69 mod: the inside of a frame. On pure black it stays empty and gets a thin outline instead.
 *
 * @param isPlain false for a chosen or coloured frame, which always keeps its colour
 */
@Composable
fun Modifier.mod69Fill(fill: Color, shape: Shape, isPlain: Boolean = true): Modifier =
    if (LocalMod69PureBlack.current && isPlain) {
        // with a wallpaper behind it a dark glass keeps the text readable
        (if (LocalMod69Art.current != null) background(Color.Black.copy(alpha = 0.6f), shape) else this)
            .border(1.dp, mod69FrameLine(), shape)
    } else {
        background(fill)
    }

/** Colour of windows, panels and menus: nearly black on pure black, whatever the theme of the entry is. */
@Composable
fun mod69WindowColor(): Color =
    if (LocalMod69PureBlack.current) Color(0xFF101010) else MaterialTheme.colorScheme.surfaceContainerHigh

/** Same for a [androidx.compose.material3.Surface] or a menu: its outline on pure black, else none. */
@Composable
fun mod69OutlineOnBlack(isPlain: Boolean = true): BorderStroke? =
    if (LocalMod69PureBlack.current && isPlain) BorderStroke(1.dp, mod69FrameLine()) else null

/** 69 mod: every line of a list is a soft rounded card. */
@Composable
fun Modifier.mod69ListCard(side: Dp = 12.dp, corner: Dp = 16.dp): Modifier {
    val scheme = MaterialTheme.colorScheme
    return this
        .padding(horizontal = side, vertical = 2.dp)
        .clip(RoundedCornerShape(corner))
        .mod69Fill(if (LocalMod69InSheet.current) scheme.surfaceBright else scheme.surfaceContainer, RoundedCornerShape(corner))
}

/**
 * 69 mod: tabs as rounded buttons; the chosen one is filled and rounder.
 *
 * @param isScrolling true when there can be many: they get the width of their name and scroll sideways
 */
@Composable
fun Mod69PillTabs(
    titles: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isScrolling: Boolean = titles.size > 3,
    count: (Int) -> Int? = { null },
) {
    if (!isScrolling) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).selectableGroup(),
        ) {
            titles.forEachIndexed { index, title ->
                Tab(title, count(index), index == selected, { onPick(index) }, Modifier.weight(1f), index == 0, index == titles.lastIndex, isFilling = true)
            }
        }
        return
    }
    val list = rememberLazyListState()
    LaunchedEffect(selected, titles.size) {
        val shown = list.layoutInfo.visibleItemsInfo.find { it.index == selected }
        if (shown == null) {
            list.animateScrollToItem((selected - 1).coerceAtLeast(0))
        } else {
            // bring it to the middle, so the next ones on both sides can be seen
            val info = list.layoutInfo
            list.animateScrollBy(shown.offset + shown.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f)
        }
    }
    LazyRow(
        state = list,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp).selectableGroup(),
    ) {
        itemsIndexed(titles) { index, title ->
            Tab(title, count(index), index == selected, { onPick(index) }, Modifier, index == 0, index == titles.lastIndex, isFilling = false)
        }
    }
}

@Composable
private fun Tab(
    title: String,
    count: Int?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    isFirst: Boolean,
    isLast: Boolean,
    isFilling: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        when {
            isSelected -> scheme.primary
            LocalMod69InSheet.current -> scheme.surfaceBright
            else -> scheme.surfaceContainerHigh
        },
        label = "fill",
    )
    val ink by animateColorAsState(if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant, label = "ink")
    val start by animateDpAsState(if (isSelected || isFirst) 20.dp else 8.dp, label = "start")
    val end by animateDpAsState(if (isSelected || isLast) 20.dp else 8.dp, label = "end")
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .clip(shape)
            .mod69Fill(fill, shape, isPlain = !isSelected)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // a scrolling row has no fixed width to share, so a weight would leave no room for the name
            modifier = if (isFilling) Modifier.weight(1f, fill = false) else Modifier,
        )
        if (count != null) Text("$count", style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.75f), maxLines = 1)
    }
}
// KMK <--
