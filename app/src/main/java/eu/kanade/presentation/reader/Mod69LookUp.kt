package eu.kanade.presentation.reader

import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import eu.kanade.presentation.dict.Mod69FreeDictionaries
import eu.kanade.presentation.dict.Mod69SmallButton
import eu.kanade.presentation.dict.Mod69WordCard
import eu.kanade.presentation.dict.mod69Jisho
import eu.kanade.presentation.dict.mod69TranslateSentence
import eu.kanade.presentation.dict.rememberMod69AnkiButton
import eu.kanade.presentation.dict.rememberMod69Dictionaries
import eu.kanade.presentation.dict.rememberMod69Voice
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Deinflect
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Dictionary
import eu.kanade.tachiyomi.data.mod69.dict.Mod69PageText
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.mod69OutlineOnBlack
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.hypot

// KMK -->
/** 69 mod, Japanese study: reads what is on the screen, so it works in every reading mode and at every zoom. */
class Mod69LookUpState(private val activity: ComponentActivity) {
    var isOpen by mutableStateOf(false)
        private set
    var picture by mutableStateOf<Bitmap?>(null)
        private set

    /** null = still reading */
    var bubbles by mutableStateOf<List<Mod69PageText.Bubble>?>(null)
        private set
    private var job: Job? = null

    /** True from the tap until the picture of the screen is taken: buttons must not be on it. */
    var isWorking by mutableStateOf(false)
        private set

    fun open() {
        if (isOpen || job?.isActive == true) return
        isWorking = true
        job = activity.lifecycleScope.launch {
            // the menu or window that started this must be gone from the picture
            delay(450)
            val root = activity.window.decorView
            if (root.width <= 0 || root.height <= 0) {
                isWorking = false
                return@launch
            }
            val shot = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(activity.window, shot, { result ->
                isWorking = false
                if (result == PixelCopy.SUCCESS) read(shot) else activity.toast(KMR.strings.mod69_jp_none)
            }, Handler(Looper.getMainLooper()))
        }
    }

    private fun read(shot: Bitmap) {
        picture = shot
        bubbles = null
        isOpen = true
        job = activity.lifecycleScope.launch {
            try {
                bubbles = Mod69PageText.read(shot)
                if (bubbles.isNullOrEmpty()) {
                    activity.toast(KMR.strings.mod69_jp_none)
                    close()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                activity.toast(e.message ?: e.toString())
                close()
            }
        }
    }

    fun close() {
        isOpen = false
        picture = null
        bubbles = null
        job?.cancel()
    }
}

private class Spot(val bubble: Mod69PageText.Bubble, val index: Int)

@Composable
fun Mod69LookUpOverlay(state: Mod69LookUpState, title: String) {
    if (!state.isOpen) return
    BackHandler { state.close() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var height by remember { mutableStateOf(1f) }
    var spot by remember { mutableStateOf<Spot?>(null) }
    var length by remember { mutableStateOf(0) }
    val colours = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin = it.positionInWindow()
                height = it.size.height.toFloat()
            }
            .pointerInput(state.bubbles) {
                val reach = 14.dp.toPx()
                detectTapGestures { tap ->
                    val found = state.bubbles?.let { spotAt(it, tap + origin, reach) }
                    when {
                        found != null -> {
                            length = 0
                            spot = found
                        }
                        spot != null -> spot = null
                        else -> state.close()
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Color.Black.copy(alpha = 0.18f))
            val pad = 5.dp.toPx()
            state.bubbles.orEmpty().forEach { bubble ->
                val isPicked = spot?.bubble === bubble
                val at = Offset(bubble.box.left - origin.x - pad, bubble.box.top - origin.y - pad)
                val size = Size(bubble.box.width() + pad * 2, bubble.box.height() + pad * 2)
                val corner = CornerRadius(8.dp.toPx())
                drawRoundRect(colours.primary.copy(alpha = if (isPicked) 0.05f else 0.12f), at, size, corner)
                drawRoundRect(colours.primary, at, size, corner, style = Stroke((if (isPicked) 2.5f else 1.5f).dp.toPx()))
            }
            spot?.let { now ->
                now.bubble.letters.drop(now.index).take(length.coerceAtLeast(1)).forEach { letter ->
                    drawRoundRect(
                        colours.tertiary.copy(alpha = 0.4f),
                        Offset(letter.box.left - origin.x, letter.box.top - origin.y),
                        Size(letter.box.width(), letter.box.height()),
                        CornerRadius(4.dp.toPx()),
                    )
                }
            }
        }
        val now = spot
        if (now == null) {
            Hint(isReading = state.bubbles == null, onClose = state::close, modifier = Modifier.align(Alignment.BottomCenter))
        } else {
            // the card goes to the half where the word is not
            val isAbove = now.bubble.letters[now.index].box.centerY() - origin.y > height / 2
            Card(
                spot = now,
                title = title,
                picture = state.picture,
                onPick = {
                    length = 0
                    spot = Spot(now.bubble, it)
                },
                onLength = { length = it },
                onClose = { spot = null },
                modifier = Modifier.align(if (isAbove) Alignment.TopCenter else Alignment.BottomCenter),
            )
        }
    }
}

private fun spotAt(bubbles: List<Mod69PageText.Bubble>, tap: Offset, reach: Float): Spot? {
    val bubble = bubbles.filter { RectF(it.box).apply { inset(-reach, -reach) }.contains(tap.x, tap.y) }
        .minByOrNull { it.box.width() * it.box.height() } ?: return null
    val index = bubble.letters.indices.minByOrNull { i ->
        val box = bubble.letters[i].box
        val dx = maxOf(box.left - tap.x, tap.x - box.right, 0f)
        val dy = maxOf(box.top - tap.y, tap.y - box.bottom, 0f)
        hypot(dx, dy)
    } ?: return null
    return Spot(bubble, index)
}

@Composable
private fun Hint(isReading: Boolean, onClose: () -> Unit, modifier: Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = mod69OutlineOnBlack(),
        shadowElevation = 6.dp,
        modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            if (isReading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(
                stringResource(if (isReading) KMR.strings.mod69_jp_reading else KMR.strings.mod69_jp_tap_word),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false),
            )
            Mod69SmallButton(Icons.Rounded.Close, stringResource(KMR.strings.mod69_jp_close), onClose)
        }
    }
}

@Composable
private fun Card(
    spot: Spot,
    title: String,
    picture: Bitmap?,
    onPick: (Int) -> Unit,
    onLength: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voice = rememberMod69Voice()
    val anki = rememberMod69AnkiButton()
    val dictionaries = rememberMod69Dictionaries()
    val sentence = spot.bubble.text
    val hasWords = dictionaries?.any { it.isOn && it.terms > 0 }
    var entries by remember(spot, hasWords) { mutableStateOf<List<Mod69Dictionary.Entry>?>(null) }
    var translation by remember(spot.bubble) { mutableStateOf<String?>(null) }
    var isTranslating by remember(spot.bubble) { mutableStateOf(false) }
    LaunchedEffect(spot, hasWords) {
        if (hasWords == null) return@LaunchedEffect
        val rest = sentence.drop(spot.index)
        val found = if (hasWords) {
            Mod69Dictionary.lookUp(rest)
        } else {
            // Jisho wants one word: the run of kanji with its ending
            val end = rest.indices.firstOrNull { i -> i > 0 && Mod69Deinflect.isKana(rest[i - 1].toString()) && !Mod69Deinflect.isKana(rest[i].toString()) }
            runCatching { mod69Jisho(rest.take(minOf(end ?: rest.length, 8))) }.getOrDefault(emptyList())
        }
        onLength(found.firstOrNull()?.length ?: 1)
        entries = found
    }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = mod69OutlineOnBlack(),
        shadowElevation = 8.dp,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(10.dp)
            .fillMaxWidth()
            .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.46f).dp)
            // taps on the card itself must not close it
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Sentence(
                    text = sentence,
                    from = spot.index,
                    to = (spot.index + (entries?.firstOrNull()?.length ?: 1)).coerceAtMost(sentence.length),
                    onPick = onPick,
                    modifier = Modifier.weight(1f),
                )
                Mod69SmallButton(Icons.Rounded.Translate, stringResource(KMR.strings.mod69_jp_translate)) {
                    if (isTranslating || translation != null) return@Mod69SmallButton
                    isTranslating = true
                    scope.launch {
                        translation = runCatching { mod69TranslateSentence(sentence) }.getOrElse { it.message ?: it.toString() }
                        isTranslating = false
                    }
                }
                Mod69SmallButton(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(KMR.strings.mod69_dict_listen)) { voice.say(sentence) }
                Mod69SmallButton(Icons.Rounded.ContentCopy, stringResource(KMR.strings.mod69_dict_copy)) {
                    context.copyToClipboard(sentence, sentence)
                }
                Mod69SmallButton(Icons.Rounded.Close, stringResource(KMR.strings.mod69_jp_close), onClose)
            }
            if (isTranslating) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(stringResource(KMR.strings.mod69_jp_translating), style = MaterialTheme.typography.bodySmall)
                }
            }
            translation?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
            }
            val list = entries
            if (list == null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally).padding(16.dp).size(28.dp))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 4.dp),
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                ) {
                    if (hasWords == false) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    stringResource(KMR.strings.mod69_dict_missing),
                                    // clear of the round corners of the list
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Mod69FreeDictionaries(dictionaries.orEmpty())
                            }
                        }
                    }
                    if (list.isEmpty()) {
                        item {
                            Text(
                                stringResource(KMR.strings.mod69_dict_nothing),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                    items(list) { entry ->
                        Mod69WordCard(
                            entry = entry,
                            ankiState = anki.state(entry),
                            onSpeak = { voice.say(entry.reading) },
                            onAnki = {
                                anki.press(
                                    entry,
                                    sentence,
                                    sentence.drop(spot.index).take(entry.length),
                                    title,
                                    picture,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Tap another letter of the sentence to look up from there. */
@Composable
private fun Sentence(text: String, from: Int, to: Int, onPick: (Int) -> Unit, modifier: Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val colours = MaterialTheme.colorScheme
    Text(
        buildAnnotatedString {
            append(text.take(from))
            withStyle(SpanStyle(background = colours.tertiaryContainer, color = colours.onTertiaryContainer)) {
                append(text.substring(from, to))
            }
            append(text.drop(to))
        },
        style = MaterialTheme.typography.titleMedium,
        maxLines = 3,
        onTextLayout = { layout = it },
        modifier = modifier.padding(horizontal = 4.dp).pointerInput(text) {
            detectTapGestures { tap ->
                val result = layout ?: return@detectTapGestures
                // the offset is between two letters: take the one under the finger
                val near = result.getOffsetForPosition(tap)
                val index = if (near > 0 && result.getBoundingBox(near - 1).contains(tap)) near - 1 else near
                if (index in text.indices) onPick(index)
            }
        },
    )
}
// KMK <--
