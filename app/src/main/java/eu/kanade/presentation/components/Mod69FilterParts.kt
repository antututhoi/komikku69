package eu.kanade.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.Mod69Switch
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
class Mod69Filter(val label: String, val icon: ImageVector, val state: TriState, val onClick: () -> Unit)

private val side = 20.dp

@Composable
fun Mod69FilterTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = side + 4.dp, end = side, top = 16.dp, bottom = 8.dp),
    )
}

/** Filters as buttons: one tap shows only these, a second tap hides them, a third turns the filter off. */
@Composable
fun Mod69FilterButtons(filters: List<Mod69Filter>) {
    val scheme = MaterialTheme.colorScheme
    val only = stringResource(KMR.strings.mod69_filter_only)
    val without = stringResource(KMR.strings.mod69_filter_without)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = side)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filters.forEach { filter ->
                val fill by animateColorAsState(
                    when (filter.state) {
                        TriState.DISABLED -> scheme.surfaceContainerHighest
                        TriState.ENABLED_IS -> scheme.primary
                        TriState.ENABLED_NOT -> scheme.errorContainer
                    },
                    label = "fill",
                )
                val ink = when (filter.state) {
                    TriState.DISABLED -> scheme.onSurface
                    TriState.ENABLED_IS -> scheme.onPrimary
                    TriState.ENABLED_NOT -> scheme.onErrorContainer
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(if (filter.state == TriState.DISABLED) 14.dp else 22.dp))
                        .background(fill)
                        .clickable(role = Role.Button, onClick = filter.onClick)
                        .semantics {
                            when (filter.state) {
                                TriState.ENABLED_IS -> stateDescription = only
                                TriState.ENABLED_NOT -> stateDescription = without
                                TriState.DISABLED -> Unit
                            }
                        }
                        .animateContentSize()
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        when (filter.state) {
                            TriState.DISABLED -> filter.icon
                            TriState.ENABLED_IS -> Icons.Rounded.Check
                            TriState.ENABLED_NOT -> Icons.Rounded.Close
                        },
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        filter.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = ink,
                        textDecoration = TextDecoration.LineThrough.takeIf { filter.state == TriState.ENABLED_NOT },
                    )
                }
            }
        }
        Text(
            stringResource(KMR.strings.mod69_filter_help),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** Switches in one rounded group. */
@Composable
fun Mod69SwitchGroup(items: List<Pair<String, Preference<Boolean>>>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(horizontal = side)) {
        items.forEachIndexed { i, (label, preference) ->
            val isOn by preference.collectAsState()
            val top = if (i == 0) 18.dp else 4.dp
            val bottom = if (i == items.lastIndex) 18.dp else 4.dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                    .mod69Fill(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                    .toggleable(value = isOn, role = Role.Switch) { preference.set(it) }
                    .heightIn(min = 52.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Mod69Switch(checked = isOn)
            }
        }
    }
}
// KMK <--
