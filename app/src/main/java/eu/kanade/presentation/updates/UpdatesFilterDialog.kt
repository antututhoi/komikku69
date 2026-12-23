package eu.kanade.presentation.updates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import eu.kanade.tachiyomi.ui.updates.UpdatesSettingsScreenModel
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.domain.updates.service.UpdatesPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.api.get

@Composable
fun UpdatesFilterDialog(
    onDismissRequest: () -> Unit,
    screenModel: UpdatesSettingsScreenModel,
) {
    TabbedDialog(
        onDismissRequest = onDismissRequest,
        tabTitles = persistentListOf(
            stringResource(MR.strings.action_filter),
        ),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = TabbedDialogPaddings.Vertical)
                .verticalScroll(rememberScrollState()),
        ) {
            FilterSheet(screenModel = screenModel)
        }
    }
}

@Composable
private fun ColumnScope.FilterSheet(
    screenModel: UpdatesSettingsScreenModel,
) {
    val filterDownloaded by screenModel.updatesPreferences.filterDownloaded.collectAsState()
    TriStateItem(
        label = stringResource(MR.strings.label_downloaded),
        state = filterDownloaded,
        onClick = { screenModel.toggleFilter(UpdatesPreferences::filterDownloaded) },
    )

    val filterUnread by screenModel.updatesPreferences.filterUnread.collectAsState()
    TriStateItem(
        label = stringResource(MR.strings.action_filter_unread),
        state = filterUnread,
        onClick = { screenModel.toggleFilter(UpdatesPreferences::filterUnread) },
    )

    val filterStarted by screenModel.updatesPreferences.filterStarted.collectAsState()
    TriStateItem(
        label = stringResource(MR.strings.label_started),
        state = filterStarted,
        onClick = { screenModel.toggleFilter(UpdatesPreferences::filterStarted) },
    )

    val filterBookmarked by screenModel.updatesPreferences.filterBookmarked.collectAsState()
    TriStateItem(
        label = stringResource(MR.strings.action_filter_bookmarked),
        state = filterBookmarked,
        onClick = { screenModel.toggleFilter(UpdatesPreferences::filterBookmarked) },
    )

    HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.small))

    val filterExcludedScanlators by screenModel.updatesPreferences.filterExcludedScanlators.collectAsState()

    Row(
        modifier = Modifier
            // KMK -->
            .clickable { screenModel.toggleSwitch(UpdatesPreferences::filterExcludedScanlators) }
            // KMK <--
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(MR.strings.action_filter_excluded_scanlators),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )

        Switch(
            checked = filterExcludedScanlators,
            // KMK -->
            onCheckedChange = { screenModel.toggleSwitch(UpdatesPreferences::filterExcludedScanlators) },
            // KMK <--
        )
    }

    // KMK -->
    HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.small))

    val panoramaCover by screenModel.updatesPreferences.usePanoramaCover.collectAsState()

    Row(
        modifier = Modifier
            .clickable { screenModel.toggleSwitch(UpdatesPreferences::usePanoramaCover) }
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(KMR.strings.action_panorama_cover),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )

        Switch(
            checked = panoramaCover,
            onCheckedChange = { screenModel.toggleSwitch(UpdatesPreferences::usePanoramaCover) },
        )
    }
    // KMK <--

    // KMK --> 69 mod: cover size
    val mod69Scale by screenModel.updatesPreferences.mod69CoverScale().collectAsState()
    Text(
        text = stringResource(KMR.strings.mod69_cover_size),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 4.dp),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsItemsPaddings.Horizontal),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(75, 100, 125, 150, 200).forEach { v ->
            FilterChip(
                selected = mod69Scale == v,
                onClick = { screenModel.updatesPreferences.mod69CoverScale().set(v) },
                label = { Text("$v%") },
            )
        }
    }
    // KMK <--

    // KMK --> 69 mod VIS-11
    HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.small))
    listOf(
        KMR.strings.mod69_updates_cards to screenModel.updatesPreferences.mod69Cards(),
        KMR.strings.mod69_updates_covers to screenModel.updatesPreferences.mod69Covers(),
        KMR.strings.mod69_updates_chips to screenModel.updatesPreferences.mod69Chips(),
    ).forEach { (name, pref) ->
        val on by pref.collectAsState()
        tachiyomi.presentation.core.components.CheckboxItem(
            label = stringResource(name),
            checked = on,
            onClick = { pref.set(!on) },
        )
    }
    // KMK <--

    // KMK --> 69 mod U4: hide the new chapters of some categories
    HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.small))
    Text(
        text = stringResource(KMR.strings.mod69_updates_hide_categories),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = SettingsItemsPaddings.Horizontal, vertical = 4.dp),
    )
    val mod69Categories by androidx.compose.runtime.produceState(emptyList<tachiyomi.domain.category.model.Category>()) {
        value = uy.kohesive.injekt.Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await()
    }
    val mod69Hidden by screenModel.updatesPreferences.mod69HiddenCategories().collectAsState()
    mod69Categories.forEach { category ->
        val key = category.id.toString()
        Row(
            modifier = Modifier
                .clickable {
                    val pref = screenModel.updatesPreferences.mod69HiddenCategories()
                    pref.set(if (key in pref.get()) pref.get() - key else pref.get() + key)
                }
                .fillMaxWidth()
                .padding(horizontal = SettingsItemsPaddings.Horizontal),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (category.isSystemCategory) stringResource(MR.strings.label_default) else category.name,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            androidx.compose.material3.Checkbox(
                checked = key in mod69Hidden,
                onCheckedChange = null,
            )
        }
    }
    // KMK <--
}
