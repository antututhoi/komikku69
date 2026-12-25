package eu.kanade.tachiyomi.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.widget.Mod69ShortOptions
import eu.kanade.tachiyomi.data.download.Mod69Cooler
import eu.kanade.tachiyomi.ui.mod69.Mod69Heading
import eu.kanade.tachiyomi.ui.mod69.Mod69Sheet
import kotlinx.coroutines.delay
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod: how warm the phone is, what the downloads wait for, and the settings that keep it cool. */
@Composable
fun Mod69CoolCard(isRunning: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val pause by Mod69Cooler.state.collectAsState()
    val warmth by produceState(Mod69Cooler.temperature(context)) {
        while (true) {
            delay(5000)
            value = Mod69Cooler.temperature(context)
        }
    }
    val prefs = remember { Injekt.get<DownloadPreferences>() }
    val limit by prefs.mod69MaxTemperature().collectAsState()
    var isOpen by remember { mutableStateOf(false) }
    val now = pause.takeIf { isRunning }
    val secondsLeft by produceState(0L, now) {
        while (now is Mod69Cooler.Break.Rest) {
            value = ((now.until - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            delay(500)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .mod69Fill(if (now == null) scheme.surfaceContainer else scheme.tertiaryContainer, RoundedCornerShape(20.dp), isPlain = now == null)
            .clickable { isOpen = true }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(38.dp).background(if (now == null) scheme.secondaryContainer else scheme.tertiary, CircleShape),
        ) {
            Icon(
                when (now) {
                    null -> Icons.Rounded.DeviceThermostat
                    is Mod69Cooler.Break.Rest -> Icons.Rounded.HourglassTop
                    is Mod69Cooler.Break.Warm -> Icons.Rounded.AcUnit
                },
                contentDescription = null,
                tint = if (now == null) scheme.onSecondaryContainer else scheme.onTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            val degrees = warmth?.let { "%.0f °C".format(it) } ?: "–"
            Text(
                when (now) {
                    null -> stringResource(KMR.strings.mod69_cool_now, degrees)
                    is Mod69Cooler.Break.Rest -> stringResource(KMR.strings.mod69_cool_resting, secondsLeft.toInt())
                    is Mod69Cooler.Break.Warm -> stringResource(KMR.strings.mod69_cool_warm, degrees)
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                when {
                    now is Mod69Cooler.Break.Warm -> stringResource(KMR.strings.mod69_cool_goes_on, now.goOnBelow.toInt())
                    limit > 0 -> stringResource(KMR.strings.mod69_cool_limit_on, limit)
                    else -> stringResource(KMR.strings.mod69_cool_limit_off)
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Rounded.Tune, contentDescription = stringResource(KMR.strings.mod69_cool_title), tint = scheme.onSurfaceVariant)
    }

    if (isOpen) {
        Mod69Sheet(
            title = stringResource(KMR.strings.mod69_cool_title),
            subtitle = stringResource(KMR.strings.mod69_cool_subtitle),
            onDismissRequest = { isOpen = false },
        ) {
            val off = stringResource(KMR.strings.mod69_cool_off)
            Options(stringResource(KMR.strings.mod69_cool_max), prefs.mod69MaxTemperature(), listOf(0 to off) + listOf(36, 38, 40, 42).map { it to "$it °C" })
            Options(
                stringResource(KMR.strings.mod69_cool_rest),
                prefs.mod69RestSeconds(),
                listOf(0 to off, 15 to "15 s", 30 to "30 s", 60 to "1 min", 120 to "2 min", 300 to "5 min"),
            )
            Options(
                stringResource(KMR.strings.mod69_cool_together),
                prefs.parallelPageLimit,
                listOf(1, 2, 3, 5).map { it to "$it" },
            )
            Options(
                stringResource(KMR.strings.mod69_cool_quality),
                prefs.mod69PageQuality(),
                listOf(
                    "original" to stringResource(KMR.strings.mod69_cool_original),
                    "smaller" to stringResource(KMR.strings.mod69_cool_smaller),
                ),
            )
            Text(
                stringResource(KMR.strings.mod69_cool_help),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            )
        }
    }
}

@Composable
private fun <T : Any> Options(title: String, preference: Preference<T>, options: List<Pair<T, String>>) {
    val value by preference.collectAsState()
    Mod69Heading(title)
    Mod69ShortOptions(options = options, selected = value, onPick = { preference.set(it) }, modifier = Modifier.padding(horizontal = 16.dp))
}
// KMK <--
