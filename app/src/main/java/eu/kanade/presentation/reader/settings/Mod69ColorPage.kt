package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.viewer.Mod69ColorTools
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SettingsChipRow
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
private val titles = mapOf(
    "brightness" to KMR.strings.mod69_color_brightness,
    "contrast" to KMR.strings.mod69_color_contrast,
    "lightness" to KMR.strings.mod69_color_lightness,
    "saturation" to KMR.strings.mod69_color_saturation,
    "hue" to KMR.strings.mod69_color_hue,
    "warm" to KMR.strings.mod69_color_warm,
    "sepia" to KMR.strings.mod69_color_sepia,
    "gamma" to KMR.strings.mod69_color_gamma,
    "r" to KMR.strings.mod69_color_r,
    "g" to KMR.strings.mod69_color_g,
    "b" to KMR.strings.mod69_color_b,
)

@Composable
private fun ToolSlider(preferences: ReaderPreferences, tool: String, title: StringResource) {
    val value by preferences.mod69Color(tool).collectAsState()
    SliderItem(
        value = value,
        valueRange = if (tool in Mod69ColorTools.oneSided) 0..100 else -100..100,
        steps = 0,
        label = stringResource(title),
        onChange = { preferences.mod69Color(tool).set(it) },
        pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}

/** 69 mod P4: colour tools in the reader panel, the page behind it changes at once. */
@Composable
internal fun Mod69ColorTools(preferences: ReaderPreferences) {
    val on by preferences.mod69ColorOn().collectAsState()
    HeadingItem(KMR.strings.mod69_color_tools)
    CheckboxItem(label = stringResource(KMR.strings.mod69_color_tools_summary), pref = preferences.mod69ColorOn())
    if (on) {
        (Mod69ColorTools.simple.take(2) + (if (Mod69ColorTools.hasShader) listOf("gamma") else emptyList()) + Mod69ColorTools.simple.drop(2))
            .forEach { ToolSlider(preferences, it, titles.getValue(it)) }
        if (Mod69ColorTools.hasShader) {
            listOf(
                "shadows" to KMR.strings.mod69_color_shadows,
                "mid" to KMR.strings.mod69_color_mid,
                "high" to KMR.strings.mod69_color_high,
            ).forEach { (part, title) ->
                Text(
                    "${stringResource(KMR.strings.mod69_color_balance)}: ${stringResource(title)}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                listOf("r", "g", "b").forEach { ToolSlider(preferences, "${part}_$it", titles.getValue(it)) }
            }
            CheckboxItem(label = stringResource(KMR.strings.mod69_color_keep), pref = preferences.mod69ColorKeep())
        } else {
            Text(
                stringResource(KMR.strings.mod69_color_a13),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        TextButton(
            onClick = { Mod69ColorTools.all.forEach { preferences.mod69Color(it).set(0) } },
            modifier = Modifier.padding(horizontal = 12.dp),
        ) { Text(stringResource(KMR.strings.mod69_color_reset)) }
    }

    val filter by preferences.mod69PageFilter().collectAsState()
    SettingsChipRow(KMR.strings.mod69_filter) {
        listOf(
            "none" to KMR.strings.mod69_filter_none,
            "sharpen" to KMR.strings.mod69_filter_sharpen,
            "strong" to KMR.strings.mod69_filter_strong,
            "smooth" to KMR.strings.mod69_filter_smooth,
            "clean" to KMR.strings.mod69_filter_clean,
        ).map { (value, title) ->
            FilterChip(
                selected = filter == value,
                onClick = { preferences.mod69PageFilter().set(value) },
                label = { Text(stringResource(title)) },
            )
        }
    }
    if (filter != "none") {
        val strength by preferences.mod69FilterStrength().collectAsState()
        SliderItem(
            value = strength,
            valueRange = 0..100,
            steps = 0,
            label = stringResource(KMR.strings.mod69_filter_strength),
            onChange = { preferences.mod69FilterStrength().set(it) },
            pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
    val levels by preferences.mod69Levels().collectAsState()
    SettingsChipRow(KMR.strings.mod69_levels) {
        listOf(
            "off" to KMR.strings.mod69_levels_off,
            "light" to KMR.strings.mod69_levels_light,
            "colour" to KMR.strings.mod69_levels_colour,
        ).map { (value, title) ->
            FilterChip(
                selected = levels == value,
                onClick = { preferences.mod69Levels().set(value) },
                label = { Text(stringResource(title)) },
            )
        }
    }
}
// KMK <--
