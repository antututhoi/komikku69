package eu.kanade.presentation.more.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import eu.kanade.presentation.more.settings.widget.mod69CardRow
import eu.kanade.presentation.more.settings.widget.mod69IsSoftLook
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69Expressive
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import kotlin.time.Duration.Companion.seconds

/**
 * Preference Screen composable which contains a list of [Preference] items
 * @param allItems [Preference] items which should be displayed on the preference screen. An item can be a single [PreferenceItem] or a group ([Preference.PreferenceGroup])
 * @param modifier [Modifier] to be applied to the preferenceScreen layout
 */
@Composable
fun PreferenceScreen(
    /* KMK --> */
    allItems: List<Preference>, /* KMK <-- */
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    // KMK --> 69 mod: names under which the place and the folded groups are remembered
    mod69Place: String? = null,
    mod69Page: String? = null,
    // KMK <--
) {
    // KMK --> 69 mod: a long start without a title gets one, so it can be folded like the others
    val mainTitle = stringResource(KMR.strings.mod69_fold_main)
    val start = allItems.takeWhile { it is Preference.PreferenceItem<*, *> }.filterIsInstance<Preference.PreferenceItem<out Any, out Any>>()
    val items = if (mod69Page == null || start.size < 4 || start.size == allItems.size) {
        allItems
    } else {
        listOf(Preference.PreferenceGroup(mainTitle, preferenceItems = start.toImmutableList())) + allItems.drop(start.size)
    }
    // KMK <--
    val state = /* KMK --> */ rememberMod69ListState(mod69Place) /* KMK <-- */
    // KMK -->
    val isExpressive = LocalMod69Expressive.current
    val isSoftLook = mod69IsSoftLook() || isExpressive
    // KMK <--
    val highlightKey = SearchableSettings.highlightKey
    // KMK -->
    val folded by Mod69SettingsPlaces.folded.collectAsState()
    val groups = items.filterIsInstance<Preference.PreferenceGroup>().filter { it.enabled }
    val foldKeys = if (mod69Page == null) emptyList() else groups.map { "$mod69Page|${it.title}" }
    val hasFoldAll = foldKeys.size >= 3
    fun isFolded(group: Preference.PreferenceGroup) = mod69Page != null && "$mod69Page|${group.title}" in folded
    // KMK <--
    if (highlightKey != null) {
        LaunchedEffect(Unit) {
            // KMK --> open the group it is in; the free space and the buttons at the top count as rows
            groups.find { group -> group.preferenceItems.any { it.title == highlightKey } }?.let {
                if (isFolded(it)) Mod69SettingsPlaces.fold(listOf("$mod69Page|${it.title}"), false)
            }
            val found = items.findHighlightedIndex(highlightKey) {
                isFolded(it) && it.preferenceItems.none { row -> row.title == highlightKey }
            }
            val hasSpace = isExpressive && items.firstOrNull() is Preference.PreferenceItem<*, *>
            val i = if (found < 0) found else found + (if (hasSpace) 1 else 0) + (if (hasFoldAll) 1 else 0)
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
        // KMK -->
        if (hasFoldAll) item { Mod69FoldAll(foldKeys) }
        // KMK <--
        items.fastForEachIndexed { i, preference ->
            when (preference) {
                // Create Preference Group
                is Preference.PreferenceGroup -> {
                    if (!preference.enabled) return@fastForEachIndexed

                    item {
                        Column {
                            // KMK -->
                            if (mod69Page != null) {
                                Mod69FoldHeader(
                                    title = preference.title,
                                    isFolded = isFolded(preference),
                                    onClick = {
                                        Mod69SettingsPlaces.fold(listOf("$mod69Page|${preference.title}"), !isFolded(preference))
                                    },
                                )
                                return@Column
                            }
                            // KMK <--
                            PreferenceGroupHeader(title = preference.title)
                        }
                    }
                    // KMK --> 69 mod VIS-8: cards with the soft look
                    if (!isFolded(preference)) {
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

private fun List<Preference>.findHighlightedIndex(
    highlightKey: String,
    // KMK -->
    isFolded: (Preference.PreferenceGroup) -> Boolean,
    // KMK <--
): Int {
    return flatMap {
        if (it is Preference.PreferenceGroup) {
            // KMK -->
            if (!it.enabled) return@flatMap emptyList()
            // KMK <--
            buildList<String?> {
                add(null) // Header
                if (/* KMK --> */ !isFolded(it) /* KMK <-- */) addAll(it.preferenceItems.map { groupItem -> groupItem.title })
                add(null) // Spacer
            }
        } else {
            listOf(it.title)
        }
    }.indexOfFirst { it == highlightKey }
}
