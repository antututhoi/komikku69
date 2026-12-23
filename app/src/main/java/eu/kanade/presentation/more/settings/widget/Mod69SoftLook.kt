package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
@Composable
fun mod69IsSoftLook(): Boolean {
    val on by remember { Injekt.get<UiPreferences>().mod69SoftLook() }.collectAsState()
    return on
}

/** 69 mod VIS-8: rows of one group look like a single rounded card. */
fun mod69CardShape(isFirst: Boolean, isLast: Boolean): Shape {
    val top = if (isFirst) 20.dp else 5.dp
    val bottom = if (isLast) 20.dp else 5.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** A row of the card; does nothing when the soft look is off. */
@Composable
fun Modifier.mod69CardRow(isSoft: Boolean, isFirst: Boolean, isLast: Boolean): Modifier = if (!isSoft) {
    this
} else {
    this
        .padding(horizontal = 12.dp, vertical = 1.dp)
        .clip(mod69CardShape(isFirst, isLast))
        .background(MaterialTheme.colorScheme.surfaceContainer)
}

private val iconColors = listOf(
    0xFF4C8DF6,
    0xFFE0685E,
    0xFF3FA66B,
    0xFFE29A2D,
    0xFF8E6CE0,
    0xFF2BA5A5,
    0xFFD660A0,
    0xFF7A8694,
)

/** A line of the main settings list with a round coloured icon. */
@Composable
fun Mod69SoftSettingsRow(
    index: Int,
    title: String,
    subtitle: String,
    icon: ImageVector,
    isFirst: Boolean,
    isLast: Boolean,
    isColourful: Boolean,
    onClick: () -> Unit,
) {
    val circle = if (isColourful) Color(iconColors[index % iconColors.size]) else MaterialTheme.colorScheme.primaryContainer
    val tint = if (isColourful) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .mod69CardRow(true, isFirst, isLast)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).background(circle, CircleShape),
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
        Column(modifier = Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
// KMK <--
