package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.system.Mod69AppIcon
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod CMP-UI-8: pick the app icon. */
@Composable
fun Mod69AppIconWidget() {
    val context = LocalContext.current
    var current by remember { mutableStateOf(Mod69AppIcon.current(context)) }
    BasePreferenceWidget(
        title = stringResource(KMR.strings.mod69_app_icon),
        subcomponent = {
            Column(modifier = Modifier.padding(horizontal = PrefsHorizontalPadding)) {
                Text(
                    text = stringResource(KMR.strings.mod69_app_icon_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Mod69AppIcon.entries.forEach { icon ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(72.dp).clickable {
                                Mod69AppIcon.use(context, icon)
                                current = icon
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .border(
                                        3.dp,
                                        if (icon == current) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        CircleShape,
                                    )
                                    .padding(4.dp)
                                    .clip(CircleShape),
                            ) {
                                // the outer third of these pictures is cut off by the home screen
                                Image(
                                    painterResource(icon.picture),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize().scale(1.45f),
                                )
                            }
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
            }
        },
    )
}
// KMK <--
