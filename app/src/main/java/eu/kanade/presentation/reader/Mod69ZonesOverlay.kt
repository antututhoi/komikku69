package eu.kanade.presentation.reader

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
/**
 * 69 mod: shows where the touch zones are while reading, and lights up the tapped one. Touches go through.
 *
 * @param zones 0 to 1 across the reader; the first one that contains the finger counts
 * @param tapped where and when the last tap was
 */
@Composable
fun Mod69ZonesOverlay(preferences: ReaderPreferences, zones: List<RectF>, tapped: Pair<PointF, Long>?) {
    val style by preferences.mod69ZonesShow().collectAsState()
    val strength by preferences.mod69ZonesStrength().collectAsState()
    val frame by preferences.mod69ZonesColour().collectAsState()
    val flashStrength by preferences.mod69ZonesFlashStrength().collectAsState()
    val flashColour by preferences.mod69ZonesFlashColour().collectAsState()
    val flashTime by preferences.mod69ZonesFlashTime().collectAsState()
    val theme = MaterialTheme.colorScheme.primary
    if (style != "off") {
        // the zones lie over each other: every one first wipes its place, so nothing gets darker twice
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = strength / 100f
            },
        ) {
            // what is left over opens the menu
            (zones + RectF(0f, 0f, 1f, 1f)).reversed().forEach { zone ->
                val r = placeOf(zone)
                drawRect(Color.Transparent, r.topLeft, r.size, blendMode = BlendMode.Clear)
                mod69Zone(r, style, mod69ZoneColour(frame, theme))
            }
        }
    }
    val light = remember { Animatable(0f) }
    val size = remember { Animatable(1f) }
    // A new tap starts this again, which ends the old light at once
    LaunchedEffect(tapped) {
        light.snapTo(0f)
        // an old tap must not light up again when the reader comes back
        if (tapped == null || android.os.SystemClock.uptimeMillis() - tapped.second > 400) return@LaunchedEffect
        size.snapTo(0f)
        launch { size.animateTo(1f, tween(220, easing = LinearOutSlowInEasing)) }
        light.animateTo(1f, tween(FADE_IN, easing = LinearOutSlowInEasing))
        delay((flashTime * 0.3f - FADE_IN).toLong().coerceAtLeast(0))
        light.animateTo(0f, tween((flashTime * 0.7f).toInt(), easing = FastOutSlowInEasing))
    }
    val at = tapped?.first ?: return
    val colour = mod69ZoneColour(flashColour, theme) ?: Color.White
    val index = remember(zones, at) { zones.indexOfFirst { it.contains(at.x, at.y) } }
    // only the drawing reads the animation, so nothing is measured or built again while it runs
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            alpha = light.value * flashStrength / 100f
        },
    ) {
        if (light.value == 0f) return@Canvas
        val r = placeOf(zones.getOrNull(index) ?: RectF(0f, 0f, 1f, 1f))
        val gap = GAP.toPx() + (1f - size.value) * 14.dp.toPx()
        drawRoundRect(
            colour,
            r.topLeft + Offset(gap, gap),
            Size((r.width - 2 * gap).coerceAtLeast(0f), (r.height - 2 * gap).coerceAtLeast(0f)),
            CornerRadius(CORNER.toPx()),
        )
        // zones that lie on top of this one keep their place
        val above = if (index < 0) zones else zones.take(index)
        above.map { placeOf(it) }.forEach { drawRect(Color.Transparent, it.topLeft, it.size, blendMode = BlendMode.Clear) }
    }
}

/** A saved colour: "theme", "#RRGGBB", or null for "auto". */
internal fun mod69ZoneColour(saved: String, theme: Color): Color? = when {
    saved == "theme" -> theme
    saved.startsWith("#") -> runCatching { Color(android.graphics.Color.parseColor(saved)) }.getOrNull()
    else -> null
}

private fun DrawScope.placeOf(zone: RectF) =
    Rect(zone.left * size.width, zone.top * size.height, zone.right * size.width, zone.bottom * size.height)

/** One zone in one of the looks; also used for the small pictures in the settings. */
internal fun DrawScope.mod69Zone(
    r: Rect,
    style: String,
    colour: Color? = null,
    gap: Float = GAP.toPx(),
    corner: Float = CORNER.toPx(),
) {
    val place = r.topLeft + Offset(gap, gap)
    val room = Size(r.width - 2 * gap, r.height - 2 * gap)
    when (style) {
        "off" -> Unit
        "boxes" -> {
            drawRoundRect(colour?.copy(alpha = 0.45f) ?: Color(0xFF4A4A4A), place, room, CornerRadius(corner))
            // a lighter edge, so the box can be seen on a black page as well
            drawRoundRect(colour ?: Color(0xFF8A8A8A), place, room, CornerRadius(corner), style = Stroke(gap / 2))
        }
        else -> {
            // dark next to light: one of them can always be seen
            drawRect(Color.Black, r.topLeft, r.size, style = Stroke(gap))
            drawRect(colour ?: Color.White, r.topLeft, r.size, style = Stroke(gap / if (colour == null) 2.2f else 1.5f))
        }
    }
}

private const val FADE_IN = 80
private val GAP = 4.dp
private val CORNER = 18.dp
// KMK <--
