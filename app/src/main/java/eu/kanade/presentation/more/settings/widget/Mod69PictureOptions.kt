package eu.kanade.presentation.more.settings.widget

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.LocalMod69PureBlack
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.components.mod69OutlineOnBlack
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/**
 * 69 mod: options shown as small pictures. Each picture has a free margin inside its frame and is cut at that margin,
 * so nothing can touch the frame, the label or the next option.
 *
 * @param isLow frames are square instead of tall, for the panel over the page
 */
@Composable
fun <T> Mod69PictureOptions(
    options: List<Pair<T, String>>,
    selected: T,
    picture: Mod69Picture,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    isLow: Boolean = false,
    perRow: Int? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = perRow ?: if (maxWidth >= 600.dp) 8 else 4
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            options.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (value, label) ->
                        PictureOption(
                            value = value,
                            label = label,
                            isSelected = value == selected,
                            picture = picture,
                            isLow = isLow,
                            onClick = { onPick(value) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (picture.hasZones) ZoneLegend()
        }
    }
}

@Composable
internal fun mod69PictureColours(): Mod69Picture.Colours {
    val scheme = MaterialTheme.colorScheme
    val frame = if (LocalMod69PureBlack.current) Color.Black else scheme.surfaceContainerHighest
    return Mod69Picture.Colours(
        frame = frame,
        line = scheme.onSurfaceVariant,
        page = scheme.primary.copy(alpha = 0.38f).compositeOver(frame),
        strong = scheme.primary,
        ink = scheme.onSurface,
    )
}

@Composable
private fun <T> PictureOption(
    value: T,
    label: String,
    isSelected: Boolean,
    picture: Mod69Picture,
    isLow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val bouncy = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
    val scale by animateFloatAsState(if (isPressed) 0.94f else 1f, bouncy, label = "press")
    val corner by animateDpAsState(
        targetValue = if (isSelected) 24.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "corner",
    )
    val line by animateColorAsState(if (isSelected) scheme.primary else Color.Transparent, label = "line")
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(REST) }
    val colours = mod69PictureColours()
    // the bounce must never make a corner smaller than nothing
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.selectable(
            selected = isSelected,
            interactionSource = interaction,
            indication = null,
            role = Role.RadioButton,
            onClick = {
                onClick()
                if (picture.isMoving) {
                    scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
                        progress.snapTo(REST)
                    }
                }
            },
        ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .scale(scale)
                .fillMaxWidth()
                .aspectRatio(if (isLow) 1f else 0.78f)
                .clip(shape)
                .background(colours.frame)
                .then(mod69OutlineOnBlack(isPlain = !isSelected)?.let { Modifier.border(it, shape) } ?: Modifier.border(2.dp, line, shape))
                .padding(10.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxHeight().aspectRatio(0.7f, matchHeightConstraintsFirst = true).clipToBounds()) {
                picture.draw(this, value, colours, progress.value)
            }
        }
        Text(
            text = label.removePrefix("69- "),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 4,
            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZoneLegend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Mod69Picture.zoneNames.forEach { (region, name) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(Mod69Picture.colourOf(region), CircleShape))
                Text(
                    stringResource(name),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/** 69 mod: a few short values (50%, 2x) as buttons next to each other instead of a list in a window. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Mod69ShortOptions(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val corner by animateDpAsState(
                targetValue = if (isSelected) 20.dp else 10.dp,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "corner",
            )
            val colour by animateColorAsState(if (isSelected) scheme.primary else scheme.surfaceContainerHighest, label = "fill")
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                    .mod69Fill(colour, RoundedCornerShape(corner.coerceAtLeast(0.dp)), isPlain = !isSelected)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onPick(value) })
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) scheme.onPrimary else scheme.onSurface,
                )
            }
        }
    }
}

/** Where a page animation stands still: in the middle, so its kind can be seen. */
private const val REST = 0.35f
// KMK <--
