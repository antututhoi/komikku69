package eu.kanade.presentation.updates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.Mod69Filter
import eu.kanade.presentation.components.Mod69FilterButtons
import eu.kanade.presentation.components.Mod69FilterTitle
import eu.kanade.presentation.components.Mod69SwitchGroup
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.more.settings.widget.Mod69Picture
import eu.kanade.presentation.more.settings.widget.Mod69PictureOptions
import eu.kanade.tachiyomi.ui.updates.Mod69HiddenCategoryChips
import eu.kanade.tachiyomi.ui.updates.UpdatesSettingsScreenModel
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.domain.updates.service.UpdatesPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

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
    Mod69HiddenCategoryChips(preferences.mod69HiddenCategories())
    Mod69SwitchGroup(
        listOf(stringResource(MR.strings.action_filter_excluded_scanlators) to preferences.filterExcludedScanlators),
    )
    // KMK <--
}
