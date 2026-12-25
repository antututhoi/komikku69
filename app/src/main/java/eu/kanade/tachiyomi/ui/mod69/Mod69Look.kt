package eu.kanade.tachiyomi.ui.mod69

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.more.settings.widget.mod69CardShape
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69InSheet
import tachiyomi.presentation.core.components.Mod69Switch
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod: the parts the anime and novel screens share, so they all look alike. */
/** Room that lists leave at their end, see [Mod69Look.listPadding]. */
internal val LocalMod69ListEnd = compositionLocalOf { 0.dp }

internal object Mod69Look {
    val side = 16.dp
    val coverShape = RoundedCornerShape(14.dp)
    val coverCells = GridCells.Adaptive(104.dp)

    // lists run on under the floating bottom bar: their last line needs room above it
    val gridPadding: PaddingValues
        @Composable get() = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp + LocalMod69ListEnd.current)
    val listPadding: PaddingValues
        @Composable get() = PaddingValues(top = 4.dp, bottom = 24.dp + LocalMod69ListEnd.current)
    val gap = Arrangement.spacedBy(12.dp)
}

/** Nothing to show: a big round icon, the reason, and what to do about it. */
@Composable
internal fun Mod69Empty(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp).background(scheme.secondaryContainer, RoundedCornerShape(32.dp))) {
            Icon(icon, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(44.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) FilledTonalButton(onClick = onAction) { Text(action) }
    }
}

@Composable
internal fun Mod69SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(MR.strings.action_search_hint),
    onSearch: () -> Unit = {},
    onClose: (() -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    TextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        shape = CircleShape,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty() || onClose != null) {
                IconButton(onClick = { if (value.isNotEmpty()) onValueChange("") else onClose?.invoke() }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(MR.strings.action_close))
                }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboard?.hide()
                onSearch()
            },
        ),
        modifier = modifier.fillMaxWidth().padding(horizontal = Mod69Look.side, vertical = 6.dp),
    )
}

/** One of a few views or categories, each with its icon or number. */
@Composable
internal fun <T> Mod69Tabs(
    options: List<Pair<T, String>>,
    selected: T,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    icon: (T) -> ImageVector? = { null },
    count: (T) -> Int? = { null },
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Mod69Look.side, vertical = 6.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val fill by animateColorAsState(
                if (isSelected) {
                    scheme.primary
                } else if (LocalMod69InSheet.current) {
                    scheme.surfaceBright
                } else {
                    scheme.surfaceContainerHigh
                },
                label = "fill",
            )
            val ink = if (isSelected) scheme.onPrimary else scheme.onSurface
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(if (isSelected) 20.dp else 12.dp))
                    .mod69Fill(fill, RoundedCornerShape(if (isSelected) 20.dp else 12.dp), isPlain = !isSelected)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onPick(value) })
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp),
            ) {
                icon(value)?.let { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp)) }
                Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
                count(value)?.let {
                    Text("$it", style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.7f))
                }
            }
        }
    }
}

/** A cover with its title below; [cover] fills the frame it gets. */
@Composable
internal fun Mod69CoverTile(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    onLongClick: (() -> Unit)? = null,
    cover: @Composable (Modifier) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.clip(Mod69Look.coverShape).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box {
            cover(
                Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(Mod69Look.coverShape).background(scheme.surfaceContainerHighest),
            )
            if (badge > 0) {
                Text(
                    "$badge",
                    color = scheme.onPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(8.dp).background(scheme.primary, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            title,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** A line of a list; the lines of one group look like a single rounded card. */
@Composable
internal fun Mod69Line(
    isFirst: Boolean,
    isLast: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    note: String? = null,
    isFaded: Boolean = false,
    isMarked: Boolean = false,
    titleLines: Int = 1,
    progress: Float? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    end: @Composable RowScope.() -> Unit = {},
    start: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 1.dp)
            .fillMaxWidth()
            .clip(mod69CardShape(isFirst, isLast))
            .mod69Fill(
                if (isMarked) {
                    scheme.secondaryContainer
                } else if (LocalMod69InSheet.current) {
                    scheme.surfaceBright
                } else {
                    scheme.surfaceContainer
                },
                mod69CardShape(isFirst, isLast),
                isPlain = !isMarked,
            )
            .then(if (onClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier)
            .heightIn(min = 60.dp)
            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
    ) {
        start()
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isFaded) scheme.onSurface.copy(alpha = 0.5f) else scheme.onSurface,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isFaded) scheme.onSurfaceVariant.copy(alpha = 0.6f) else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            note?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (progress != null && progress > 0f) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp))
            }
        }
        end()
    }
}

/** The round picture at the start of a line: an icon, or the first letter of a name. */
@Composable
internal fun Mod69Dot(icon: ImageVector? = null, name: String = "", isStrong: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val (fill, ink) = if (isStrong) scheme.primary to scheme.onPrimary else scheme.secondaryContainer to scheme.onSecondaryContainer
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp).background(fill, CircleShape)) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        } else {
            Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = ink)
        }
    }
}

/** A small drawn book for files that have no cover; its colour comes from the name, so it stays the same. */
@Composable
internal fun Mod69BookPicture(name: String) {
    val scheme = MaterialTheme.colorScheme
    val (fill, ink) = when (name.hashCode().mod(3)) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Row(modifier = Modifier.size(width = 42.dp, height = 58.dp).clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp)).background(fill)) {
        Spacer(Modifier.width(5.dp).fillMaxHeight().background(ink.copy(alpha = 0.35f)))
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = ink, fontFamily = FontFamily.Serif)
        }
    }
}

@Composable
internal fun Mod69Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
internal fun Mod69Pill(text: String) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSecondaryContainer,
        maxLines = 1,
        modifier = Modifier.background(scheme.secondaryContainer, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** On / off in a rounded card. */
@Composable
internal fun Mod69Toggle(label: String, isOn: Boolean, onChange: (Boolean) -> Unit, isFirst: Boolean = true, isLast: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 1.dp)
            .fillMaxWidth()
            .clip(mod69CardShape(isFirst, isLast))
            .mod69Fill(MaterialTheme.colorScheme.surfaceBright, mod69CardShape(isFirst, isLast))
            .toggleable(value = isOn, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Mod69Switch(checked = isOn)
    }
}

/** A panel from the bottom with a title. [content] scrolls by itself when [scrolls] is true. */
@Composable
internal fun Mod69Sheet(
    title: String,
    onDismissRequest: () -> Unit,
    subtitle: String? = null,
    scrolls: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.padding(top = 12.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 32.dp, height = 4.dp)
                    .background(scheme.outlineVariant, CircleShape),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                actions()
            }
            Column(modifier = if (scrolls) Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp) else Modifier) {
                CompositionLocalProvider(LocalMod69InSheet provides true) { content() }
            }
        }
    }
}

// ---------- reading ----------

/** The colours of the page while reading a novel: paper and ink. */
internal fun mod69Paper(theme: String): Pair<Color, Color> = when (theme) {
    "light" -> Color(0xFFFFFFFF) to Color(0xFF1B1B1B)
    "dark" -> Color(0xFF1E1E1E) to Color(0xFFDADADA)
    "black" -> Color(0xFF000000) to Color(0xFFBDBDBD)
    else -> Color(0xFFF4ECD8) to Color(0xFF3B2F2F)
}

internal fun mod69Font(font: String): FontFamily = when (font) {
    "sans" -> FontFamily.SansSerif
    "mono" -> FontFamily.Monospace
    else -> FontFamily.Serif
}

/** How the text of a novel looks, with a piece of page on top that shows every change. */
@Composable
internal fun Mod69TextLookSheet(
    size: Float,
    onSize: (Float) -> Unit,
    spacing: Float,
    onSpacing: (Float) -> Unit,
    font: String,
    onFont: (String) -> Unit,
    theme: String,
    onTheme: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Mod69Sheet(title = stringResource(KMR.strings.mod69_novels_look), onDismissRequest = onDismissRequest) {
        val (paper, ink) = mod69Paper(theme)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(paper)
                .border(BorderStroke(1.dp, scheme.outlineVariant), RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            Text(
                stringResource(KMR.strings.mod69_look_sample),
                color = ink,
                fontFamily = mod69Font(font),
                fontSize = size.sp,
                lineHeight = (size * spacing).sp,
                overflow = TextOverflow.Clip,
            )
        }
        Mod69Heading(stringResource(KMR.strings.mod69_look_paper))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            listOf(
                "light" to KMR.strings.mod69_look_light,
                "sepia" to KMR.strings.mod69_look_sepia,
                "dark" to KMR.strings.mod69_look_dark,
                "black" to KMR.strings.mod69_look_black,
            ).forEach { (key, name) ->
                val (fill, text) = mod69Paper(key)
                Sample(stringResource(name), theme == key, fill, text, FontFamily.Default, Modifier.weight(1f)) { onTheme(key) }
            }
        }
        Mod69Heading(stringResource(KMR.strings.mod69_look_font))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            listOf("serif" to "Serif", "sans" to "Sans", "mono" to "Mono").forEach { (key, name) ->
                Sample(name, font == key, scheme.surfaceContainerHighest, scheme.onSurface, mod69Font(key), Modifier.weight(1f)) { onFont(key) }
            }
        }
        Mod69Heading(stringResource(KMR.strings.mod69_novels_size, size.toInt()))
        Slider(value = size, onValueChange = onSize, valueRange = 12f..32f, modifier = Modifier.padding(horizontal = 20.dp))
        Mod69Heading(stringResource(KMR.strings.mod69_novels_spacing, "%.1f".format(spacing)))
        Slider(value = spacing, onValueChange = onSpacing, valueRange = 1.1f..2.2f, modifier = Modifier.padding(horizontal = 20.dp))
    }
}

@Composable
private fun Sample(name: String, isSelected: Boolean, fill: Color, ink: Color, font: FontFamily, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (isSelected) 22.dp else 14.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.clip(shape).selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(shape)
                .background(fill)
                .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) scheme.primary else scheme.outlineVariant, shape),
        ) {
            Text("Aa", color = ink, fontFamily = font, fontSize = 20.sp)
        }
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
        )
    }
}

/** The chapters of a novel, opened at the one you read. */
@Composable
internal fun Mod69ChapterSheet(
    titles: List<String>,
    current: Int,
    onPick: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    isRead: (Int) -> Boolean = { it < current },
    isDownloaded: (Int) -> Boolean = { false },
    footer: (@Composable () -> Unit)? = null,
) {
    Mod69Sheet(
        title = stringResource(KMR.strings.mod69_novels_chapters),
        subtitle = "${current + 1} / ${titles.size}",
        onDismissRequest = onDismissRequest,
        scrolls = false,
    ) {
        LazyColumn(
            state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0)),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            itemsIndexed(titles) { i, title ->
                Mod69Line(
                    isFirst = i == 0,
                    isLast = i == titles.lastIndex,
                    title = title,
                    titleLines = 2,
                    isFaded = i != current && isRead(i),
                    isMarked = i == current,
                    onClick = { onPick(i) },
                    end = {
                        if (isDownloaded(i)) {
                            Icon(
                                Icons.Rounded.DownloadDone,
                                contentDescription = stringResource(MR.strings.label_downloaded),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )
            }
        }
        footer?.invoke()
    }
}

/** Previous and next chapter with how far you are; a tap on the middle opens the list of chapters. */
@Composable
internal fun Mod69ChapterBar(index: Int, count: Int, onGo: (Int) -> Unit, onList: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainer)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        FilledTonalIconButton(onClick = { onGo(index - 1) }, enabled = index > 0) {
            Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = stringResource(MR.strings.action_previous_chapter))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onList).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text("${index + 1} / $count", style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(progress = { (index + 1f) / count.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
        }
        FilledTonalIconButton(onClick = { onGo(index + 1) }, enabled = index < count - 1) {
            Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = stringResource(MR.strings.action_next_chapter))
        }
    }
}
// KMK <--
