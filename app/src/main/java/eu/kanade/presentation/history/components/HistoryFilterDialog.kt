package eu.kanade.presentation.history.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.HourglassBottom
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
import eu.kanade.presentation.more.settings.widget.Mod69ShortOptions
import eu.kanade.tachiyomi.ui.history.HistorySettingsScreenModel
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.domain.history.service.HistoryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun HistoryFilterDialog(
    onDismissRequest: () -> Unit,
    screenModel: HistorySettingsScreenModel,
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
    screenModel: HistorySettingsScreenModel,
) {
    val filterUnfinishedManga by screenModel.historyPreferences.filterUnfinishedManga.collectAsState()
    val filterUnfinishedChapter by screenModel.historyPreferences.filterUnfinishedChapter.collectAsState()
    val filterNonLibraryManga by screenModel.historyPreferences.filterNonLibraryManga.collectAsState()
    // KMK -->
    val preferences = screenModel.historyPreferences
    Mod69FilterButtons(
        listOf(
            Mod69Filter(stringResource(KMR.strings.action_filter_unfinished_manga), Icons.Rounded.AutoStories, filterUnfinishedManga) {
                screenModel.toggleFilter(HistoryPreferences::filterUnfinishedManga)
            },
            Mod69Filter(stringResource(KMR.strings.action_filter_unfinished_chapter), Icons.Rounded.HourglassBottom, filterUnfinishedChapter) {
                screenModel.toggleFilter(HistoryPreferences::filterUnfinishedChapter)
            },
            Mod69Filter(stringResource(KMR.strings.action_filter_non_library_entries), Icons.Rounded.HeartBroken, filterNonLibraryManga) {
                screenModel.toggleFilter(HistoryPreferences::filterNonLibraryManga)
            },
        ),
    )

    // 69 mod VIS-12: look of the History tab
    val look by preferences.mod69Look().collectAsState()
    Mod69FilterTitle(stringResource(KMR.strings.mod69_look))
    Mod69Picture.of("mod69_history_look")?.let { picture ->
        Mod69PictureOptions(
            options = listOf(
                "detailed" to stringResource(KMR.strings.mod69_look_detailed),
                "compact" to stringResource(KMR.strings.mod69_look_compact),
                "grid" to stringResource(KMR.strings.mod69_look_grid),
                "cover" to stringResource(KMR.strings.mod69_look_cover),
            ),
            selected = look,
            picture = picture,
            onPick = { preferences.mod69Look().set(it) },
            isLow = true,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
    if (look == "grid" || look == "cover") {
        val perRow by preferences.mod69PerRow().collectAsState()
        Mod69FilterTitle(stringResource(KMR.strings.mod69_look_per_row, perRow))
        Mod69ShortOptions(
            options = (2..6).map { it to "$it" },
            selected = perRow,
            onPick = { preferences.mod69PerRow().set(it) },
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    } else {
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
    }
    Spacer(Modifier.height(16.dp))
    Mod69SwitchGroup(
        listOfNotNull(
            stringResource(KMR.strings.mod69_look_by_day) to preferences.mod69ByDay(),
            (stringResource(KMR.strings.mod69_look_title_over) to preferences.mod69TitleOver()).takeIf { look == "grid" },
            (stringResource(KMR.strings.mod69_look_wide) to preferences.mod69Wide()).takeIf { look == "grid" || look == "cover" },
            stringResource(KMR.strings.mod69_look_chips) to preferences.mod69Chips(),
            stringResource(KMR.strings.mod69_look_continue) to preferences.mod69Continue(),
            stringResource(KMR.strings.action_panorama_cover) to preferences.usePanoramaCover,
        ),
    )
    // KMK <--
}
