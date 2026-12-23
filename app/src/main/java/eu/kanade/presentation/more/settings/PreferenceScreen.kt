package eu.kanade.presentation.more.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import eu.kanade.presentation.more.settings.widget.mod69CardRow
import eu.kanade.presentation.more.settings.widget.mod69IsSoftLook
import kotlinx.coroutines.delay
import tachiyomi.presentation.core.components.LocalMod69Expressive
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import kotlin.time.Duration.Companion.seconds

/**
 * Preference Screen composable which contains a list of [Preference] items
 * @param items [Preference] items which should be displayed on the preference screen. An item can be a single [PreferenceItem] or a group ([Preference.PreferenceGroup])
 * @param modifier [Modifier] to be applied to the preferenceScreen layout
 */
@Composable
fun PreferenceScreen(
    items: List<Preference>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val state = rememberLazyListState()
    // KMK -->
    val isExpressive = LocalMod69Expressive.current
    val isSoftLook = mod69IsSoftLook() || isExpressive
    // KMK <--
    val highlightKey = SearchableSettings.highlightKey
    if (highlightKey != null) {
        LaunchedEffect(Unit) {
            // KMK --> the free space at the top counts as one row
            val found = items.findHighlightedIndex(highlightKey)
            val i = if (found >= 0 && isExpressive && items.firstOrNull() is Preference.PreferenceItem<*, *>) found + 1 else found
            // KMK <--
            if (i >= 0) {
                delay(0.5.seconds)
                state.animateScrollToItem(i)
            }
            SearchableSettings.highlightKey = null
        }
    }

    ScrollbarLazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
    ) {
        // KMK -->
        if (isExpressive && items.firstOrNull() is Preference.PreferenceItem<*, *>) {
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
        // KMK <--
        items.fastForEachIndexed { i, preference ->
            when (preference) {
                // Create Preference Group
                is Preference.PreferenceGroup -> {
                    if (!preference.enabled) return@fastForEachIndexed

                    item {
                        Column {
                            PreferenceGroupHeader(title = preference.title)
                        }
                    }
                    // KMK --> 69 mod VIS-8: cards with the soft look
                    itemsIndexed(preference.preferenceItems) { index, item ->
                        Column(
                            modifier = Modifier.mod69CardRow(
                                isSoft = isSoftLook,
                                isFirst = index <= preference.preferenceItems.indexOfFirst { it.enabled },
                                isLast = index >= preference.preferenceItems.indexOfLast { it.enabled },
                            ),
                        ) {
                            PreferenceItem(
                                item = item,
                                highlightKey = highlightKey,
                            )
                        }
                    }
                    // KMK <--
                    item {
                        if (i < items.lastIndex) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }

                // Create Preference Item
                is Preference.PreferenceItem<*, *> -> item {
                    // KMK --> rows without a group form a card of their own
                    Column(
                        modifier = Modifier.mod69CardRow(
                            isSoft = isExpressive,
                            isFirst = items.getOrNull(i - 1) !is Preference.PreferenceItem<*, *>,
                            isLast = items.getOrNull(i + 1) !is Preference.PreferenceItem<*, *>,
                        ),
                    ) {
                        // KMK <--
                        PreferenceItem(
                            item = preference,
                            highlightKey = highlightKey,
                        )
                    }
                }
            }
        }
    }
}

private fun List<Preference>.findHighlightedIndex(highlightKey: String): Int {
    return flatMap {
        if (it is Preference.PreferenceGroup) {
            buildList<String?> {
                add(null) // Header
                addAll(it.preferenceItems.map { groupItem -> groupItem.title })
                add(null) // Spacer
            }
        } else {
            listOf(it.title)
        }
    }.indexOfFirst { it == highlightKey }
}
