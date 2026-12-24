package eu.kanade.presentation.more.settings.widget

import androidx.compose.runtime.Composable
import eu.kanade.domain.ui.model.ThemeMode
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.Mod69PillTabs
import tachiyomi.presentation.core.i18n.stringResource

private val options = mapOf(
    ThemeMode.SYSTEM to MR.strings.theme_system,
    ThemeMode.LIGHT to MR.strings.theme_light,
    ThemeMode.DARK to MR.strings.theme_dark,
)

@Composable
internal fun AppThemeModePreferenceWidget(
    value: ThemeMode,
    onItemClick: (ThemeMode) -> Unit,
) {
    BasePreferenceWidget(
        subcomponent = {
            // KMK -->
            Mod69PillTabs(
                titles = options.values.map { stringResource(it) },
                selected = options.keys.indexOf(value),
                onPick = { onItemClick(options.keys.elementAt(it)) },
            )
            // KMK <--
        },
    )
}
