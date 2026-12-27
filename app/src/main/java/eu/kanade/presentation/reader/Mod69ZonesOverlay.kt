package eu.kanade.presentation.reader

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.delay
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
    val flashStrength by preferences.mod69ZonesFlashStrength().collectAsState()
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
                mod69Zone(r, style)
            }
            if (style == "crosses") crosses(zones)
        }
    }
    val light = remember { Animatable(0f) }
    LaunchedEffect(tapped) {
        // an old tap must not light up again when the reader comes back
        if (tapped == null || android.os.SystemClock.uptimeMillis() - tapped.second > 400) return@LaunchedEffect
        light.snapTo(1f)
        delay(120)
        light.animateTo(0f, tween(280))
    }
    val at = tapped?.first ?: return
    if (light.value > 0f) {
        val index = zones.indexOfFirst { it.contains(at.x, at.y) }
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = light.value * flashStrength / 100f
            },
        ) {
            val r = placeOf(zones.getOrNull(index) ?: RectF(0f, 0f, 1f, 1f))
            val gap = GAP.toPx()
            drawRoundRect(
                Color.White,
                r.topLeft + Offset(gap, gap),
                Size(r.width - 2 * gap, r.height - 2 * gap),
                CornerRadius(CORNER.toPx()),
            )
            // zones that lie on top of this one keep their place
            val above = if (index < 0) zones else zones.take(index)
            above.map { placeOf(it) }.forEach { drawRect(Color.Transparent, it.topLeft, it.size, blendMode = BlendMode.Clear) }
        }
    }
}

private fun DrawScope.placeOf(zone: RectF) =
    Rect(zone.left * size.width, zone.top * size.height, zone.right * size.width, zone.bottom * size.height)

/** One zone in one of the looks; also used for the small pictures in the settings. */
internal fun DrawScope.mod69Zone(r: Rect, style: String, gap: Float = GAP.toPx(), corner: Float = CORNER.toPx()) {
    val place = r.topLeft + Offset(gap, gap)
    val room = Size(r.width - 2 * gap, r.height - 2 * gap)
    when (style) {
        "boxes" -> {
            drawRoundRect(Color(0xFF4A4A4A), place, room, CornerRadius(corner))
            // a lighter edge, so the box can be seen on a black page as well
            drawRoundRect(Color(0xFF8A8A8A), place, room, CornerRadius(corner), style = Stroke(gap / 3))
        }
        "lines" -> {
            // dark next to light: one of them can always be seen
            drawRect(Color.Black, r.topLeft, r.size, style = Stroke(gap))
            drawRect(Color.White, r.topLeft, r.size, style = Stroke(gap / 2.2f))
        }
    }
}

private fun DrawScope.crosses(zones: List<RectF>) {
    val arm = 9.dp.toPx()
    zones.flatMap { zone ->
        val r = placeOf(zone)
        listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight)
    }.distinct().forEach { mod69Cross(it, arm) }
}

internal fun DrawScope.mod69Cross(at: Offset, arm: Float) {
    listOf(Color.Black to arm / 2.2f, Color.White to arm / 4.5f).forEach { (colour, width) ->
        drawLine(colour, at - Offset(arm, 0f), at + Offset(arm, 0f), width, StrokeCap.Round)
        drawLine(colour, at - Offset(0f, arm), at + Offset(0f, arm), width, StrokeCap.Round)
    }
}

private val GAP = 4.dp
private val CORNER = 18.dp
// KMK <--
