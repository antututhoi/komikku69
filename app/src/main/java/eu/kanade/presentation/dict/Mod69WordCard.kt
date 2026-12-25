package eu.kanade.presentation.dict

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Anki
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Dictionary
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale

// KMK -->
/** Reads words aloud with the voice of the phone. */
class Mod69Voice(private val context: Context) {
    private var engine: TextToSpeech? = null
    private var isReady = false
    private var waiting: String? = null

    fun say(text: String) {
        if (isReady) {
            speak(text)
            return
        }
        waiting = text
        if (engine != null) return
        engine = TextToSpeech(context.applicationContext) { status ->
            val language = if (status == TextToSpeech.SUCCESS) engine?.setLanguage(Locale.JAPANESE) else null
            if (language == null || language < TextToSpeech.LANG_AVAILABLE) {
                context.toast(KMR.strings.mod69_dict_no_voice)
                close()
            } else {
                isReady = true
                waiting?.let(::speak)
            }
        }
    }

    private fun speak(text: String) {
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mod69")
    }

    fun close() {
        engine?.shutdown()
        engine = null
        isReady = false
    }
}

@Composable
fun rememberMod69Voice(): Mod69Voice {
    val context = LocalContext.current
    val voice = remember { Mod69Voice(context) }
    DisposableEffect(Unit) { onDispose { voice.close() } }
    return voice
}

/** The old way to AnkiDroid: opens its "add note" window with the text filled in. */
fun mod69ShareToAnki(context: Context, entry: Mod69Dictionary.Entry, sentence: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage(Mod69Anki.PACKAGE)
        putExtra(Intent.EXTRA_SUBJECT, entry.word)
        putExtra(Intent.EXTRA_TEXT, "${entry.reading}\n${entry.senses.joinToString("\n") { it.text }}\n\n$sentence")
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.toast(KMR.strings.mod69_jp_no_anki)
    }
}

enum class Mod69AnkiState { NONE, BUSY, DONE }

@Composable
fun Mod69WordCard(
    entry: Mod69Dictionary.Entry,
    ankiState: Mod69AnkiState,
    onSpeak: () -> Unit,
    onAnki: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colours = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .mod69Fill(colours.surfaceContainerHighest, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Mod69Reading(entry.reading, entry.pitches.firstOrNull())
                Text(entry.word, style = MaterialTheme.typography.headlineMedium, color = colours.onSurface)
            }
            Mod69SmallButton(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(KMR.strings.mod69_dict_listen), onSpeak)
            Mod69SmallButton(Icons.Rounded.ContentCopy, stringResource(KMR.strings.mod69_dict_copy)) {
                context.copyToClipboard(entry.word, entry.word)
            }
            when (ankiState) {
                Mod69AnkiState.BUSY -> CircularProgressIndicator(modifier = Modifier.padding(10.dp).size(20.dp), strokeWidth = 2.dp)
                Mod69AnkiState.DONE -> Mod69SmallButton(Icons.Rounded.Check, stringResource(KMR.strings.mod69_anki_added), onAnki)
                Mod69AnkiState.NONE -> Mod69SmallButton(Icons.Rounded.LibraryAdd, stringResource(KMR.strings.mod69_jp_anki), onAnki)
            }
        }
        if (entry.reasons.isNotEmpty() || entry.isCommon || entry.frequencies.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (entry.reasons.isNotEmpty()) {
                    Label(entry.reasons.joinToString(" › "), colours.tertiaryContainer, colours.onTertiaryContainer)
                }
                if (entry.isCommon) {
                    Label(stringResource(KMR.strings.mod69_dict_common), colours.primaryContainer, colours.onPrimaryContainer)
                }
                entry.frequencies.take(3).forEach { (name, value) ->
                    Label("$name $value", colours.secondaryContainer, colours.onSecondaryContainer)
                }
            }
        }
        val showNames = entry.senses.map { it.dictionary }.distinct().size > 1
        entry.senses.forEachIndexed { i, sense ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (entry.senses.size > 1) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = colours.primary,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
                Column {
                    Text(sense.text, style = MaterialTheme.typography.bodyMedium, color = colours.onSurface)
                    val note = listOfNotNull(sense.tags.ifEmpty { null }, sense.dictionary.takeIf { showNames }).joinToString(" · ")
                    if (note.isNotEmpty()) {
                        Text(note, style = MaterialTheme.typography.labelSmall, color = colours.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun Mod69SmallButton(icon: ImageVector, name: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = name, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Label(text: String, colour: Color, onColour: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = onColour,
        modifier = Modifier.clip(CircleShape).background(colour).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** The reading with a line over its high part, the way Japanese dictionaries draw the pitch. */
@Composable
private fun Mod69Reading(reading: String, pitch: Int?) {
    val colour = MaterialTheme.colorScheme.primary
    val style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
    if (pitch == null) {
        Text(reading, style = style, color = colour)
        return
    }
    val parts = remember(reading) {
        buildList<String> {
            reading.forEach { c -> if (c in "ゃゅょぁぃぅぇぉャュョァィゥェォ" && isNotEmpty()) add(removeAt(lastIndex) + c) else add(c.toString()) }
        }
    }

    fun isHigh(i: Int) = when (pitch) {
        0 -> i > 0
        1 -> i == 0
        else -> i in 1..<pitch
    }
    FlowRow {
        parts.forEachIndexed { i, part ->
            // the step down at the end is what tells flat words from falling ones
            val drops = pitch == i + 1
            Text(
                part,
                style = style,
                color = colour,
                modifier = Modifier
                    .drawBehind {
                        val line = 1.5.dp.toPx()
                        val top = line
                        if (isHigh(i)) drawLine(colour, Offset(0f, top), Offset(size.width, top), line)
                        val x = size.width - line / 2
                        if (drops) drawLine(colour, Offset(x, top), Offset(x, size.height * 0.45f), line)
                        if (!isHigh(i) && isHigh(i + 1) && i < parts.lastIndex) {
                            drawLine(colour, Offset(x, top), Offset(x, size.height * 0.45f), line)
                        }
                    }
                    .padding(top = 4.dp, start = 1.dp, end = 1.dp),
            )
        }
    }
}
// KMK <--
