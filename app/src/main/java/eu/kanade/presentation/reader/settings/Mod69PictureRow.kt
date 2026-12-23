package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.more.settings.widget.Mod69Picture
import eu.kanade.presentation.more.settings.widget.Mod69PictureOptions
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod: a row of options with pictures in the panel over the page. [key] is the setting whose pictures are used. */
@Composable
internal fun <T> Mod69PictureRow(
    title: StringResource,
    key: String,
    options: List<Pair<T, StringResource>>,
    selected: T,
    onPick: (T) -> Unit,
) {
    val picture = Mod69Picture.of(key) ?: return
    Column {
        HeadingItem(title)
        Mod69PictureOptions(
            options = options.map { it.first to stringResource(it.second) },
            selected = selected,
            picture = picture,
            onPick = onPick,
            isLow = true,
            modifier = Modifier.padding(
                start = SettingsItemsPaddings.Horizontal,
                end = SettingsItemsPaddings.Horizontal,
                bottom = SettingsItemsPaddings.Vertical,
            ),
        )
    }
}
// KMK <--
