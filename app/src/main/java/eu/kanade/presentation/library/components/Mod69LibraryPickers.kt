package eu.kanade.presentation.library.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
/**
 * 69 mod LB-3: every tag in the library as a chip with its count.
 * Tap = only show entries with it, tap again = hide entries with it, tap again = clear.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Mod69TagsPage(
    libraryPreferences: LibraryPreferences,
    getTagCounts: () -> List<Triple<String, String, Int>>,
) {
    val tags = remember { getTagCounts() }
    val tagsIn by libraryPreferences.mod69FilterTagsIn().collectAsState()
    val tagsOut by libraryPreferences.mod69FilterTagsOut().collectAsState()
    var query by remember { mutableStateOf("") }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(KMR.strings.mod69_tags_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (tagsIn.isNotEmpty() || tagsOut.isNotEmpty()) {
            TextButton(
                onClick = {
                    libraryPreferences.mod69FilterTagsIn().set(emptySet())
                    libraryPreferences.mod69FilterTagsOut().set(emptySet())
                },
            ) { Text(stringResource(KMR.strings.mod69_chip_clear)) }
        }
    }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 4.dp),
        placeholder = { Text(stringResource(KMR.strings.mod69_tags_search)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
    )
    if (tags.isEmpty()) {
        Text(
            text = stringResource(KMR.strings.mod69_tags_none),
            modifier = Modifier.padding(SettingsItemsPaddings.Horizontal),
        )
        return
    }
    val shown = tags.filter { query.isBlank() || it.first.contains(query.trim(), ignoreCase = true) }
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        shown.forEach { (label, key, count) ->
            val isIn = key in tagsIn
            val isOut = key in tagsOut
            FilterChip(
                selected = isIn || isOut,
                onClick = {
                    when {
                        isIn -> {
                            libraryPreferences.mod69FilterTagsIn().set(tagsIn - key)
                            libraryPreferences.mod69FilterTagsOut().set(tagsOut + key)
                        }
                        isOut -> libraryPreferences.mod69FilterTagsOut().set(tagsOut - key)
                        else -> libraryPreferences.mod69FilterTagsIn().set(tagsIn + key)
                    }
                },
                label = { Text("$label ($count)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = when {
                    isIn -> {
                        { Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(16.dp)) }
                    }
                    isOut -> {
                        { Icon(Icons.Outlined.Block, contentDescription = null, Modifier.size(16.dp)) }
                    }
                    else -> null
                },
                colors = if (isOut) {
                    FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                } else {
                    FilterChipDefaults.filterChipColors()
                },
            )
        }
    }
}

/** 69 mod LB-3: tick the sources to show. Nothing ticked = every source. */
@Composable
fun Mod69SourcesPage(
    libraryPreferences: LibraryPreferences,
    getSourceCounts: () -> List<Triple<Long, String, Int>>,
) {
    val sources = remember { getSourceCounts() }
    val picked by libraryPreferences.mod69FilterSources().collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(KMR.strings.mod69_sources_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (picked.isNotEmpty()) {
            TextButton(onClick = { libraryPreferences.mod69FilterSources().set(emptySet()) }) {
                Text(stringResource(KMR.strings.mod69_sources_all))
            }
        }
    }
    sources.forEach { (id, name, count) ->
        val key = id.toString()
        val checked = key in picked
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    libraryPreferences.mod69FilterSources().set(if (checked) picked - key else picked + key)
                }
                .padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Spacer(Modifier.size(16.dp))
            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(count.toString(), style = MaterialTheme.typography.labelMedium)
        }
    }
}
// KMK <--
