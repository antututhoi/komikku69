package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.system.Mod69AppIcon
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** The picture of an app icon, cut to [modifier] like the home screen does. */
@Composable
fun Mod69AppIconPicture(choice: Mod69AppIcon.Choice, modifier: Modifier = Modifier, zoom: Float = 1.45f) {
    val context = LocalContext.current
    val picture = remember(choice) { Mod69AppIcon.picture(context, choice, 256)?.asImageBitmap() } ?: return
    Box(modifier) {
        // the outer third of these pictures is cut off by the home screen
        Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize().scale(zoom))
    }
}

/** 69 mod CMP-UI-8: pick the app icon: first a colour, then a picture. Nothing changes until "Use this icon". */
@Composable
fun Mod69AppIconWidget() {
    val context = LocalContext.current
    var used by remember { mutableStateOf(Mod69AppIcon.current()) }
    var picked by remember { mutableStateOf(used) }
    val scheme = MaterialTheme.colorScheme
    BasePreferenceWidget(
        title = stringResource(KMR.strings.mod69_app_icon),
        subcomponent = {
            Column(modifier = Modifier.padding(horizontal = PrefsHorizontalPadding)) {
                Text(
                    text = stringResource(KMR.strings.mod69_app_icon_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                ) {
                    Mod69AppIcon.Style.entries.forEach { style ->
                        FilterChip(
                            selected = style == picked.colour.style,
                            onClick = {
                                if (style != picked.colour.style) {
                                    picked = picked.copy(colour = Mod69AppIcon.colourOf(style, scheme.primary.toArgb()))
                                }
                            },
                            label = { Text(stringResource(style.titleRes)) },
                        )
                    }
                }
                if (picked.colour.style == Mod69AppIcon.Style.Theme) {
                    Text(
                        text = stringResource(KMR.strings.mod69_icon_theme_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                ) {
                    val colours = Mod69AppIcon.Colour.entries.filter { it.style == Mod69AppIcon.Style.Coloured }
                    if (picked.colour in colours) {
                        colours.forEach { colour ->
                            val isPicked = colour == picked.colour
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(56.dp).clickable { picked = picked.copy(colour = colour) },
                            ) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .border(3.dp, if (isPicked) scheme.primary else Color.Transparent, CircleShape)
                                        .padding(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(colour.sample))
                                        .border(1.dp, scheme.outlineVariant, CircleShape),
                                )
                                Text(
                                    stringResource(colour.titleRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                    minLines = 2,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Mod69AppIcon.entries.forEach { icon ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(72.dp).clickable { picked = picked.copy(icon = icon) },
                        ) {
                            Mod69AppIconPicture(
                                Mod69AppIcon.Choice(icon, picked.colour),
                                Modifier
                                    .size(64.dp)
                                    .border(3.dp, if (icon == picked.icon) scheme.primary else Color.Transparent, CircleShape)
                                    .padding(5.dp)
                                    .clip(CircleShape),
                            )
                            Text(
                                stringResource(icon.titleRes),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                minLines = 2,
                                maxLines = 2,
                            )
                        }
                    }
                }
                Button(
                    enabled = picked != used,
                    onClick = {
                        used = picked
                        Mod69AppIcon.use(context, picked)
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text(stringResource(MR.strings.action_apply)) }
            }
        },
    )
}
// KMK <--
