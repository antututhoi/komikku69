package eu.kanade.presentation.reader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.delay
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// KMK -->
/** 69 mod: formats the time of day according to the "Clock format" setting (U9). */
fun mod69TimeText(context: Context, format: String, now: Long = System.currentTimeMillis()): String {
    val use24 = when (format) {
        "12" -> false
        "24" -> true
        else -> android.text.format.DateFormat.is24HourFormat(context)
    }
    return SimpleDateFormat(if (use24) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(now))
}

/** 69 mod: a thin line at the bottom that fills up while you read the chapter, in the reading direction. */
@Composable
fun Mod69ReadLine(preferences: ReaderPreferences, page: Int, pages: Int, isRightToLeft: Boolean, modifier: Modifier = Modifier) {
    val isOn by preferences.mod69ReadLine().collectAsState()
    if (!isOn || pages <= 0) return
    val size by preferences.mod69ReadLineSize().collectAsState()
    val part by animateFloatAsState((page.toFloat() / pages).coerceIn(0f, 1f), tween(250), label = "read")
    val colour = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(size.dp)) {
        drawRect(Color.Black.copy(alpha = 0.35f))
        drawRect(colour.copy(alpha = 0.25f))
        val width = this.size.width * part
        drawRect(colour, Offset(if (isRightToLeft) this.size.width - width else 0f, 0f), Size(width, this.size.height))
    }
}

/**
 * 69 mod R12 / P7: text on the page in six places, in the same look as the page number (with a dark outline).
 * The top line can fade after a few seconds. Clock and battery only show when the status bar is hidden.
 */
@Composable
fun Mod69ReaderInfoBar(
    readerPreferences: ReaderPreferences,
    mangaTitle: String?,
    chapterName: String?,
    chapterPosition: Pair<Int, Int>?,
    page: Int,
    pages: Int,
) {
    val enabled by readerPreferences.mod69InfoBar().collectAsState()
    if (!enabled) return
    val places = listOf("tl", "tc", "tr", "bl", "bc", "br").associateWith { place ->
        remember(place) { readerPreferences.mod69Slot(place) }.collectAsState().value
    }
    val fullscreen by readerPreferences.fullscreen.collectAsState()
    val fullKind by readerPreferences.mod69FullKind().collectAsState()
    val clockFormat by readerPreferences.mod69ClockFormat().collectAsState()
    val fades by readerPreferences.mod69HeaderFades().collectAsState()
    val showsPageNumber by readerPreferences.showPageNumber.collectAsState()
    val context = LocalContext.current
    val statusHidden = fullscreen && fullKind != "nav"
    val batteryOn = statusHidden && places.values.any { it == "battery" || it == "clock_battery" }

    val time by produceState(initialValue = mod69TimeText(context, clockFormat), clockFormat) {
        while (true) {
            value = mod69TimeText(context, clockFormat)
            delay(15_000)
        }
    }

    var battery by remember { mutableIntStateOf(-1) }
    DisposableEffect(batteryOn) {
        if (!batteryOn) return@DisposableEffect onDispose { }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (level >= 0 && scale > 0) battery = level * 100 / scale
            }
        }
        val sticky = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        sticky?.let { receiver.onReceive(context, it) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val leftText = stringResource(KMR.strings.mod69_left_text, (pages - page).coerceAtLeast(0))
    val texts = places.mapValues { (_, what) ->
        val clock = time.takeIf { statusHidden }
        val power = "$battery%".takeIf { statusHidden && battery >= 0 }
        when (what) {
            "title" -> mangaTitle
            "chapter" -> chapterName
            "title_chapter" -> listOfNotNull(mangaTitle, chapterName).filter { it.isNotBlank() }.joinToString("  ·  ")
            "page" -> "$page / $pages".takeIf { pages > 0 }
            "percent" -> "${page * 100 / pages.coerceAtLeast(1)}%".takeIf { pages > 0 }
            "left" -> leftText.takeIf { pages > 0 }
            "chapters" -> chapterPosition?.takeIf { it.second > 0 }?.let { "Ch ${it.first} / ${it.second}" }
            "clock" -> clock
            "battery" -> power
            "clock_battery" -> listOfNotNull(clock, power).joinToString("  ")
            else -> null
        }.orEmpty()
    }

    Box(modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 8.dp, vertical = 2.dp)) {
        // The top line is shown for a few seconds when a chapter opens or the menu closes, then it fades away
        var titleVisible by remember { mutableStateOf(true) }
        LaunchedEffect(chapterName, fades) {
            titleVisible = true
            delay(4_000)
            if (fades) titleVisible = false
        }
        AnimatedVisibility(
            visible = titleVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        ) {
            Mod69TextLine(texts.getValue("tl"), texts.getValue("tc"), texts.getValue("tr"))
        }
        // the middle sits one line above the app's own page number
        Mod69TextLine(
            texts.getValue("bl"),
            texts.getValue("bc"),
            texts.getValue("br"),
            modifier = Modifier.align(Alignment.BottomCenter),
            middlePadding = if (showsPageNumber) 18.dp else 0.dp,
        )
    }
}

@Composable
private fun Mod69TextLine(
    left: String,
    middle: String,
    right: String,
    modifier: Modifier = Modifier,
    middlePadding: Dp = 0.dp,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        val sides = left.isNotBlank() || right.isNotBlank()
        if (sides) Mod69OutlinedText(left, Modifier.weight(1f), TextAlign.Start)
        if (middle.isNotBlank()) Mod69OutlinedText(middle, Modifier.weight(2f).padding(bottom = middlePadding))
        if (sides) Mod69OutlinedText(right, Modifier.weight(1f), TextAlign.End)
    }
}

/** Text in the same style as the reader's page number: bold with an outline, colour and size from the settings. */
@Composable
private fun Mod69OutlinedText(text: String, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Center) {
    val preferences = remember { Injekt.get<ReaderPreferences>() }
    val size by preferences.mod69TextSize().collectAsState()
    val colour by preferences.mod69TextColour().collectAsState()
    val style = TextStyle(
        color = when (colour) {
            "white" -> Color.White
            "black" -> Color.Black
            "grey" -> Color(0xFF9E9E9E)
            else -> MaterialTheme.colorScheme.primary
        },
        fontSize = MaterialTheme.typography.bodySmall.fontSize * (size / 100f),
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        textAlign = textAlign,
    )
    val outline = style.copy(
        color = if (colour == "black") Color(230, 230, 230) else Color(45, 45, 45),
        drawStyle = Stroke(width = 4f),
    )
    Box(modifier = modifier) {
        Text(text = text, style = outline, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        Text(text = text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}

/** 69 mod R14: round + and - zoom buttons on the right edge. */
@Composable
fun Mod69ZoomButtons(
    readerPreferences: ReaderPreferences,
    onZoom: (Float) -> Unit,
) {
    val enabled by readerPreferences.mod69ZoomButtons().collectAsState()
    if (!enabled) return
    Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val step by readerPreferences.mod69ZoomStep().collectAsState()
            listOf(Icons.Filled.Add to step / 100f, Icons.Filled.Remove to 100f / step).forEach { (icon, factor) ->
                IconButton(
                    onClick = { onZoom(factor) },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** 69 mod R15: how see-through the reader bars are. */
@Composable
fun mod69BarAlpha(default: Float): Float {
    val percent by remember { Injekt.get<ReaderPreferences>().mod69BarOpacity() }.collectAsState()
    return if (percent in 1..100) percent / 100f else default
}

/** 69 mod N23: true while the page slider is being dragged. */
object Mod69SliderDrag {
    var dragging by mutableStateOf(false)
}

/** 69 mod R15: a small round button in the corner that shows / hides the menu. */
@Composable
fun Mod69FloatingMenuButton(
    readerPreferences: ReaderPreferences,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDoubleClick: () -> Unit,
) {
    val enabled by readerPreferences.mod69FloatingMenuButton().collectAsState()
    val place by readerPreferences.mod69MenuPlace().collectAsState()
    if (!enabled) return
    Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        Box(
            modifier = Modifier
                .align(
                    when (place) {
                        "bottom_left" -> Alignment.BottomStart
                        "bottom" -> Alignment.BottomCenter
                        "top_left" -> Alignment.TopStart
                        "top_right" -> Alignment.TopEnd
                        "left" -> Alignment.CenterStart
                        "right" -> Alignment.CenterEnd
                        else -> Alignment.BottomEnd
                    },
                )
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick, onDoubleClick = onDoubleClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Menu,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
// KMK <--
