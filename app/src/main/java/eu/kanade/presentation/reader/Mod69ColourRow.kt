package eu.kanade.presentation.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tachiyomi.core.common.preference.Preference
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
private val colours = listOf(
    "#FFFFFF", "#000000", "#F44336", "#FF9800", "#FFEB3B", "#4CAF50", "#00BCD4", "#2196F3", "#7C4DFF", "#F06292",
)

/**
 * 69 mod: a row of colours for [preference], see [mod69ZoneColour].
 *
 * @param hasAuto also offers "auto", which is dark next to light
 */
@Composable
fun Mod69ColourRow(title: String, preference: Preference<String>, hasAuto: Boolean) {
    val saved by preference.collectAsState()
    var isMixing by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val isOwn = saved.startsWith("#") && saved !in colours
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 24.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            if (hasAuto) {
                Swatch(saved == "auto", stringResource(KMR.strings.mod69_colour_auto), { preference.set("auto") }) {
                    Modifier.background(Brush.horizontalGradient(0.5f to Color.Black, 0.5f to Color.White))
                }
            }
            Swatch(saved == "theme", stringResource(KMR.strings.mod69_colour_theme), { preference.set("theme") }) {
                Modifier.background(scheme.primary)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(56.dp).clickable { isMixing = true },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .border(3.dp, if (isOwn) scheme.primary else Color.Transparent, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(if (isOwn) mod69ZoneColour(saved, scheme.primary) ?: scheme.surface else scheme.surfaceVariant),
                ) {
                    if (!isOwn) Icon(Icons.Outlined.Colorize, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Text(stringResource(KMR.strings.mod69_colour_own), style = MaterialTheme.typography.labelSmall)
            }
            colours.forEach { colour ->
                Swatch(saved == colour, "", { preference.set(colour) }) {
                    Modifier.background(mod69ZoneColour(colour, scheme.primary) ?: scheme.surface)
                }
            }
        }
    }
    if (isMixing) {
        ColourMixer(
            start = mod69ZoneColour(saved, scheme.primary) ?: scheme.primary,
            onPick = {
                isMixing = false
                preference.set("#%06X".format(java.util.Locale.ROOT, it.toArgb() and 0xFFFFFF))
            },
            onDismissRequest = { isMixing = false },
        )
    }
}

@Composable
private fun Swatch(isPicked: Boolean, name: String, onClick: () -> Unit, fill: () -> Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(if (name.isEmpty()) 44.dp else 56.dp).clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .border(3.dp, if (isPicked) scheme.primary else Color.Transparent, CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .then(fill())
                .border(1.dp, scheme.outline, CircleShape),
        )
        Text(name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun ColourMixer(start: Color, onPick: (Color) -> Unit, onDismissRequest: () -> Unit) {
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) } }
    var hue by remember { mutableIntStateOf(first[0].toInt()) }
    var full by remember { mutableIntStateOf((first[1] * 100).toInt()) }
    var bright by remember { mutableIntStateOf((first[2] * 100).toInt()) }
    val colour = Color.hsv(hue.toFloat().coerceIn(0f, 360f), full / 100f, bright / 100f)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.mod69_colour_own)) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(56.dp).background(colour, RoundedCornerShape(16.dp)))
                Box(
                    Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 1f, 1f) }), CircleShape),
                )
                SliderItem(hue, 0..360, stringResource(KMR.strings.mod69_colour_hue), { hue = it }, steps = 0, valueString = "$hue°")
                SliderItem(full, 0..100, stringResource(KMR.strings.mod69_colour_full), { full = it }, steps = 0, valueString = "$full %")
                SliderItem(bright, 0..100, stringResource(KMR.strings.mod69_colour_bright), { bright = it }, steps = 0, valueString = "$bright %")
            }
        },
        confirmButton = { TextButton(onClick = { onPick(colour) }) { Text(stringResource(MR.strings.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}
// KMK <--
