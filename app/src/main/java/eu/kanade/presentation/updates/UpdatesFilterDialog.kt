package eu.kanade.presentation.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.Mod69Filter
import eu.kanade.presentation.components.Mod69FilterButtons
import eu.kanade.presentation.components.Mod69FilterTitle
import eu.kanade.presentation.components.Mod69SwitchGroup
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.more.settings.widget.Mod69Picture
import eu.kanade.presentation.more.settings.widget.Mod69PictureOptions
import eu.kanade.tachiyomi.ui.updates.UpdatesSettingsScreenModel
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.updates.service.UpdatesPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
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
        // KMK --> 69 mod: filters as buttons, looks as pictures
        Column(
            modifier = Modifier
                .padding(top = 12.dp, bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            FilterSheet(screenModel = screenModel)
        }
        // KMK <--
    }
}

@Composable
private fun FilterSheet(
    screenModel: UpdatesSettingsScreenModel,
) {
    // KMK -->
    val preferences = screenModel.updatesPreferences
    // KMK <--
    val filterDownloaded by screenModel.updatesPreferences.filterDownloaded.collectAsState()
    val filterUnread by screenModel.updatesPreferences.filterUnread.collectAsState()
    val filterStarted by screenModel.updatesPreferences.filterStarted.collectAsState()
    val filterBookmarked by screenModel.updatesPreferences.filterBookmarked.collectAsState()
    // KMK -->
    Mod69FilterButtons(
        listOf(
            Mod69Filter(stringResource(MR.strings.label_downloaded), Icons.Rounded.DownloadDone, filterDownloaded) {
                screenModel.toggleFilter(UpdatesPreferences::filterDownloaded)
            },
            Mod69Filter(stringResource(MR.strings.action_filter_unread), Icons.Rounded.MarkEmailUnread, filterUnread) {
                screenModel.toggleFilter(UpdatesPreferences::filterUnread)
            },
            Mod69Filter(stringResource(MR.strings.label_started), Icons.Rounded.HourglassBottom, filterStarted) {
                screenModel.toggleFilter(UpdatesPreferences::filterStarted)
            },
            Mod69Filter(stringResource(MR.strings.action_filter_bookmarked), Icons.Rounded.Bookmark, filterBookmarked) {
                screenModel.toggleFilter(UpdatesPreferences::filterBookmarked)
            },
        ),
    )
    // KMK <--

    // KMK -->
    Mod69FilterTitle(stringResource(KMR.strings.mod69_cover_size))
    val scale by preferences.mod69CoverScale().collectAsState()
    Mod69Picture.of("mod69_row_cover")?.let { picture ->
        Mod69PictureOptions(
            options = listOf(75, 100, 125, 150, 200).map { it to "$it%" },
            selected = scale,
            picture = picture,
            onPick = { preferences.mod69CoverScale().set(it) },
            isLow = true,
            perRow = 5,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }

    Mod69FilterTitle(stringResource(KMR.strings.mod69_look))
    Mod69SwitchGroup(
        listOf(
            stringResource(KMR.strings.mod69_updates_cards) to preferences.mod69Cards(),
            stringResource(KMR.strings.mod69_updates_covers) to preferences.mod69Covers(),
            stringResource(KMR.strings.mod69_updates_chips) to preferences.mod69Chips(),
            stringResource(KMR.strings.action_panorama_cover) to preferences.usePanoramaCover,
        ),
    )

    // 69 mod U4: hide the new chapters of some categories
    Mod69FilterTitle(stringResource(KMR.strings.mod69_updates_hide_categories))
    val categories by produceState(emptyList<Category>()) { value = Injekt.get<GetCategories>().await() }
    val hidden by preferences.mod69HiddenCategories().collectAsState()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        categories.forEach { category ->
            val key = category.id.toString()
            val isHidden = key in hidden
            FilterChip(
                selected = isHidden,
                onClick = {
                    val now = preferences.mod69HiddenCategories().get()
                    preferences.mod69HiddenCategories().set(if (key in now) now - key else now + key)
                },
                label = { Text(if (category.isSystemCategory) stringResource(MR.strings.label_default) else category.name) },
                leadingIcon = if (isHidden) {
                    { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
    Mod69SwitchGroup(
        listOf(stringResource(MR.strings.action_filter_excluded_scanlators) to preferences.filterExcludedScanlators),
    )
    // KMK <--
}
