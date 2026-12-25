package eu.kanade.presentation.reader

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.widget.Mod69ShortOptions
import tachiyomi.presentation.core.components.mod69Fill

// KMK -->
class Mod69PageMenuItem(
    val label: String,
    val icon: ImageVector,
    val kind: Kind = Kind.NORMAL,
    val isEnabled: Boolean = true,
    val onClick: () -> Unit,
) {
    /** ON = a mark that is set, TOOL = changes or reads the page, REMOVE = takes it away. */
    enum class Kind { NORMAL, ON, TOOL, REMOVE }
}

/**
 * 69 mod: the menu of a page. What is used most sits on top as big buttons, the rest below in two equal columns,
 * so everything lines up however many there are.
 *
 * @param pages names to choose from when two pages are side by side
 */
@Composable
fun Mod69PageMenu(
    title: String,
    subtitle: String,
    pages: List<String>,
    page: Int,
    onPage: (Int) -> Unit,
    quick: List<Mod69PageMenuItem>,
    items: List<Mod69PageMenuItem>,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 32.dp, height = 4.dp)
                .background(scheme.outlineVariant, CircleShape),
        )
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (pages.isNotEmpty()) {
            Mod69ShortOptions(options = pages.mapIndexed { i, name -> i to name }, selected = page, onPick = onPage)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { QuickButton(it, Modifier.weight(1f)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val rows = items.chunked(2)
            rows.forEachIndexed { r, row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.height(IntrinsicSize.Min),
                ) {
                    row.forEachIndexed { c, item ->
                        val isTop = r == 0
                        val isBottom = r == rows.lastIndex
                        val isStart = c == 0
                        val isEnd = c == row.lastIndex
                        MenuTile(
                            item = item,
                            shape = RoundedCornerShape(
                                topStart = if (isTop && isStart) 24.dp else 6.dp,
                                topEnd = if (isTop && isEnd) 24.dp else 6.dp,
                                bottomStart = if (isBottom && isStart) 24.dp else 6.dp,
                                bottomEnd = if (isBottom && isEnd) 24.dp else 6.dp,
                            ),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickButton(item: Mod69PageMenuItem, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .alpha(if (item.isEnabled) 1f else 0.38f)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.primaryContainer)
            .clickable(enabled = item.isEnabled, role = Role.Button, onClick = item.onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
    ) {
        Icon(item.icon, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(26.dp))
        Text(
            item.label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onPrimaryContainer,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuTile(item: Mod69PageMenuItem, shape: RoundedCornerShape, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (circle, ink) = when (item.kind) {
        Mod69PageMenuItem.Kind.NORMAL -> scheme.secondaryContainer to scheme.onSecondaryContainer
        Mod69PageMenuItem.Kind.ON -> scheme.primary to scheme.onPrimary
        Mod69PageMenuItem.Kind.TOOL -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        Mod69PageMenuItem.Kind.REMOVE -> scheme.errorContainer to scheme.onErrorContainer
    }
    val fill by animateColorAsState(circle, label = "circle")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .clip(shape)
            .mod69Fill(scheme.surfaceBright, shape)
            .clickable(role = Role.Button, onClick = item.onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp).background(fill, CircleShape)) {
            Icon(item.icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        }
        Text(
            item.label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
// KMK <--
