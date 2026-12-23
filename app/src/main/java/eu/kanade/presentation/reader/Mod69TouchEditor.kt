package eu.kanade.presentation.reader

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.more.settings.widget.Mod69Picture
import eu.kanade.presentation.more.settings.widget.mod69PictureColours
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchFunctions
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchGesture
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchLayout
import tachiyomi.core.common.preference.Preference
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
/**
 * 69 mod P2: the touch zones drawn over the page. [navigationMode] is the "Tap zones" setting of the reading mode in
 * use; picking a layout here changes it.
 */
@Composable
fun Mod69TouchEditorOverlay(
    preferences: ReaderPreferences,
    navigationMode: Preference<Int>,
    rightToLeft: Boolean,
    onDone: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Mod69TouchEditor(
            preferences = preferences,
            navigationModes = listOf(navigationMode),
            rightToLeft = rightToLeft,
            mapModifier = Modifier.fillMaxWidth().weight(1f),
            controlsModifier = Modifier.navigationBarsPadding(),
            onDone = onDone,
        )
    }
}

/** The same editor inside Settings → Reader, with a small screen instead of the page. */
@Composable
fun Mod69TouchEditorPreference(preferences: ReaderPreferences) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(KMR.strings.mod69_touch_zones), style = MaterialTheme.typography.titleLarge, fontSize = 16.sp)
            Text(
                stringResource(KMR.strings.mod69_touch_zones_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Mod69TouchEditor(
            preferences = preferences,
            navigationModes = listOf(preferences.navigationModePager, preferences.navigationModeWebtoon),
            rightToLeft = false,
            mapModifier = Modifier.size(width = 230.dp, height = 400.dp),
            controlsModifier = Modifier,
            onDone = null,
        )
    }
}

@Composable
private fun Mod69TouchEditor(
    preferences: ReaderPreferences,
    navigationModes: List<Preference<Int>>,
    rightToLeft: Boolean,
    mapModifier: Modifier,
    controlsModifier: Modifier,
    onDone: (() -> Unit)?,
) {
    val firstMode by navigationModes.first().collectAsState()
    val inReader = onDone != null
    var layout by remember {
        mutableStateOf(navigationModes.firstNotNullOfOrNull { Mod69TouchLayout.of(it.get()) } ?: Mod69TouchLayout.ZONES_11)
    }
    var gesture by remember { mutableStateOf(Mod69TouchGesture.TAP) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val raw by preferences.mod69TouchFunctions().collectAsState()
    val oldGrid by preferences.mod69TapGrid().collectAsState()
    val saved = remember(raw) { Mod69TouchFunctions.parse(raw) }
    val mirrorOn by preferences.mod69TouchMirror().collectAsState()
    val mirror = rightToLeft && mirrorOn && layout != Mod69TouchLayout.GRID

    fun use(picked: Mod69TouchLayout) {
        layout = picked
        if (inReader) navigationModes.first().set(picked.mode)
    }

    BoxWithConstraints(modifier = mapModifier) {
        // drawn last to first: the first zone wins, so it has to be on top
        layout.zones.withIndex().reversed().forEach { (zone, rect) ->
            val shown = if (mirror) RectF(1f - rect.right, rect.top, 1f - rect.left, rect.bottom) else rect
            val chosen = Mod69TouchFunctions.chosen(saved, layout, gesture, zone)
            // oldGrid is read so the picture follows "Reset"
            val function = chosen ?: layout.takeIf { gesture == Mod69TouchGesture.TAP && oldGrid.isNotEmpty() }?.defaultTap(zone)
            val color = Color(function?.group?.color ?: 0xCC555555)
            Box(
                modifier = Modifier
                    .offset(x = maxWidth * shown.left, y = maxHeight * shown.top)
                    .size(width = maxWidth * shown.width(), height = maxHeight * shown.height())
                    .background(color.copy(alpha = if (function == null) 0.35f else 0.6f))
                    .border(1.dp, Color.White)
                    .clickable { editing = zone }
                    .padding(4.dp),
                contentAlignment = zoneTextAlignment(layout, zone, mirror),
            ) {
                Text(
                    text = stringResource(function?.titleRes ?: gesture.defaultRes),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    style = (if (inReader) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall)
                        .copy(shadow = Shadow(Color.Black, blurRadius = 6f)),
                )
            }
        }
    }

    Surface(color = if (inReader) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent) {
        Column(modifier = controlsModifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Mod69TouchLayout.entries.forEach { item ->
                    Mod69LayoutPicture(item, selected = item == layout, onClick = { use(item) })
                }
            }
            if (inReader && Mod69TouchLayout.of(firstMode) != layout) {
                Text(
                    stringResource(KMR.strings.mod69_touch_not_used),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Mod69TouchGesture.entries.forEach {
                    FilterChip(
                        selected = gesture == it,
                        onClick = { gesture = it },
                        label = { Text(stringResource(it.titleRes)) },
                    )
                }
            }
            if (!inReader) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val titles = listOf(KMR.strings.mod69_touch_use_paged, KMR.strings.mod69_touch_use_strip)
                    navigationModes.forEachIndexed { index, preference ->
                        val mode by preference.collectAsState()
                        FilterChip(
                            selected = mode == layout.mode,
                            onClick = { preference.set(if (mode == layout.mode) 0 else layout.mode) },
                            label = { Text(stringResource(titles[index])) },
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { Mod69TouchFunctions.reset(preferences, layout) }) {
                    Text(stringResource(MR.strings.action_reset))
                }
                Spacer(Modifier.weight(1f))
                if (onDone != null) {
                    TextButton(onClick = onDone) { Text(stringResource(KMR.strings.mod69_touch_done)) }
                }
            }
        }
    }

    editing?.let { zone ->
        Mod69FunctionPicker(
            title = stringResource(gesture.titleRes),
            normalText = stringResource(gesture.defaultRes),
            selected = Mod69TouchFunctions.chosen(saved, layout, gesture, zone),
            onPick = {
                Mod69TouchFunctions.set(preferences, layout, gesture, zone, it)
                if (inReader) use(layout)
                editing = null
            },
            onDismissRequest = { editing = null },
        )
    }
}

/** The big outer zones have the middle box on top of them, so their text goes to the free edge. */
private fun zoneTextAlignment(layout: Mod69TouchLayout, zone: Int, mirror: Boolean): Alignment = when (layout) {
    Mod69TouchLayout.MIDDLE_SIDES -> when (zone) {
        1 -> if (mirror) Alignment.CenterEnd else Alignment.CenterStart
        2 -> if (mirror) Alignment.CenterStart else Alignment.CenterEnd
        else -> Alignment.Center
    }
    Mod69TouchLayout.MIDDLE_HALVES -> when (zone) {
        1 -> Alignment.TopCenter
        2 -> Alignment.BottomCenter
        else -> Alignment.Center
    }
    else -> Alignment.Center
}

@Composable
private fun Mod69LayoutPicture(layout: Mod69TouchLayout, selected: Boolean, onClick: () -> Unit) {
    val picture = Mod69Picture.of("reader_navigation_mode_pager")
    val colours = mod69PictureColours()
    val shape = RoundedCornerShape(if (selected) 18.dp else 10.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .size(width = 58.dp, height = 78.dp)
                .background(colours.frame, shape)
                .border(2.dp, if (selected) colours.strong else Color.Transparent, shape)
                .padding(9.dp),
        ) { picture?.draw?.invoke(this, layout.mode, colours, 0f) }
        Text(
            stringResource(layout.titleRes).removePrefix("69- "),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).width(70.dp),
        )
    }
}

/** A searchable list of everything the reader can do. */
@Composable
fun Mod69FunctionPicker(
    title: String,
    normalText: String,
    selected: Mod69ReaderFunction?,
    onPick: (Mod69ReaderFunction?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val named = Mod69ReaderFunction.entries.map { it to stringResource(it.titleRes) }
    val shown = named.filter { it.second.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text(stringResource(MR.strings.action_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    if (query.isBlank()) {
                        item { Mod69FunctionRow(normalText, selected == null) { onPick(null) } }
                    }
                    Mod69ReaderFunction.Group.entries.forEach { group ->
                        val rows = shown.filter { it.first.group == group }
                        if (rows.isNotEmpty()) {
                            item {
                                Text(
                                    stringResource(group.titleRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                )
                            }
                            items(rows) { (function, name) ->
                                Mod69FunctionRow(name, selected == function) { onPick(function) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}

@Composable
private fun Mod69FunctionRow(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(name)
    }
}
// KMK <--
