package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
private val titles = mapOf(
    "tl" to KMR.strings.mod69_slot_tl,
    "tc" to KMR.strings.mod69_slot_tc,
    "tr" to KMR.strings.mod69_slot_tr,
    "bl" to KMR.strings.mod69_slot_bl,
    "bc" to KMR.strings.mod69_slot_bc,
    "br" to KMR.strings.mod69_slot_br,
)

private val examples = mapOf(
    "none" to "+",
    "page" to "3 / 20",
    "percent" to "15%",
    "chapters" to "Ch 5 / 40",
    "clock" to "2:31",
    "battery" to "80%",
    "clock_battery" to "2:31 80%",
)

/** 69 mod: a small page with six places for text. Tap one to choose what stands there. */
@Composable
fun Mod69TextPlacesPreference(preferences: ReaderPreferences, choices: Map<String, String>) {
    var editing by remember { mutableStateOf<String?>(null) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(PrefsHorizontalPadding),
    ) {
        Text(
            stringResource(KMR.strings.mod69_text_places),
            style = MaterialTheme.typography.titleLarge,
            fontSize = TitleFontSize,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(KMR.strings.mod69_text_places_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        )
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .width(270.dp)
                .height(320.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(12.dp),
        ) {
            listOf(listOf("tl", "tc", "tr"), listOf("bl", "bc", "br")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { place ->
                        val what by remember(place) { preferences.mod69Slot(place) }.collectAsState()
                        Place(
                            text = if (what == "left") {
                                stringResource(KMR.strings.mod69_left_text, 17)
                            } else {
                                examples[what] ?: choices[what].orEmpty()
                            },
                            isUsed = what != "none",
                            onClick = { editing = place },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
    editing?.let { place ->
        val preference = remember(place) { preferences.mod69Slot(place) }
        val current by preference.collectAsState()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(titles.getValue(place))) },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    choices.forEach { (value, name) ->
                        val pick = {
                            preference.set(value)
                            editing = null
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = pick),
                        ) {
                            RadioButton(selected = value == current, onClick = pick)
                            Text(name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editing = null }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

@Composable
private fun Place(text: String, isUsed: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isUsed) scheme.primaryContainer else scheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (isUsed) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
// KMK <--
