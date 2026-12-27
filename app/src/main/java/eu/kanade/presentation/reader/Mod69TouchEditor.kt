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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
 *
 * @param isAssigning false: pick how the screen is divided. True: the real zones in full screen, tap one to choose
 * what it does
 */
@Composable
fun Mod69TouchEditorOverlay(
    preferences: ReaderPreferences,
    navigationMode: Preference<Int>,
    rightToLeft: Boolean,
    isAssigning: Boolean,
    onSwitch: () -> Unit,
    onDone: () -> Unit,
) {
    val mode by navigationMode.collectAsState()
    if (isAssigning) {
        Mod69AssignZones(
            preferences = preferences,
            layout = Mod69TouchLayout.of(mode) ?: Mod69TouchLayout.ZONES_11,
            rightToLeft = rightToLeft,
            onUse = { navigationMode.set(it.mode) },
            onSwitch = onSwitch,
            onDone = onDone,
        )
        return
    }
    val layout = Mod69TouchLayout.of(mode)
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            layout?.let { ZoneMap(preferences, it, Mod69TouchGesture.TAP, rightToLeft, isBig = true, onZone = null) }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Title(Icons.Outlined.GridView, stringResource(KMR.strings.mod69_fn_touch))
                LayoutRow(layout) { navigationMode.set(it.mode) }
                Row(modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onSwitch, enabled = layout != null) {
                        Icon(Icons.Outlined.TouchApp, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(stringResource(KMR.strings.mod69_fn_assign))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDone) { Text(stringResource(KMR.strings.mod69_touch_done)) }
                }
            }
        }
    }
}

/** Settings → Reader: how the screen is divided, with a small screen instead of the page. */
@Composable
fun Mod69TouchEditorPreference(preferences: ReaderPreferences) {
    val modes = listOf(preferences.navigationModePager, preferences.navigationModeWebtoon)
    var layout by remember {
        mutableStateOf(modes.firstNotNullOfOrNull { Mod69TouchLayout.of(it.get()) } ?: Mod69TouchLayout.ZONES_11)
    }
    var isAssigning by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Title(Icons.Outlined.GridView, stringResource(KMR.strings.mod69_touch_zones))
            Text(
                stringResource(KMR.strings.mod69_touch_zones_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.padding(vertical = 8.dp).size(width = 200.dp, height = 340.dp)) {
            ZoneMap(preferences, layout, Mod69TouchGesture.TAP, rightToLeft = false, isBig = false, onZone = { isAssigning = true })
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            LayoutRow(layout) { layout = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val titles = listOf(KMR.strings.mod69_touch_use_paged, KMR.strings.mod69_touch_use_strip)
                modes.forEachIndexed { index, preference ->
                    val mode by preference.collectAsState()
                    FilterChip(
                        selected = mode == layout.mode,
                        onClick = { preference.set(if (mode == layout.mode) 0 else layout.mode) },
                        label = { Text(stringResource(titles[index])) },
                    )
                }
            }
        }
        // the second one: what every zone does
        Surface(
            onClick = { isAssigning = true },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                Icon(Icons.Outlined.TouchApp, contentDescription = null, modifier = Modifier.padding(end = 14.dp).size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(KMR.strings.mod69_touch_assign), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(KMR.strings.mod69_touch_assign_summary), style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.Outlined.Fullscreen, contentDescription = stringResource(KMR.strings.mod69_touch_open))
            }
        }
    }
    if (isAssigning) {
        Dialog(
            onDismissRequest = { isAssigning = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color(0xFF202020))) {
                Mod69AssignZones(
                    preferences = preferences,
                    layout = layout,
                    rightToLeft = false,
                    onUse = {},
                    onSwitch = { isAssigning = false },
                    onDone = { isAssigning = false },
                )
            }
        }
    }
}

/** The zones in their real size. The small panel jumps to the other end of the screen when it is in the way. */
@Composable
private fun Mod69AssignZones(
    preferences: ReaderPreferences,
    layout: Mod69TouchLayout,
    rightToLeft: Boolean,
    onUse: (Mod69TouchLayout) -> Unit,
    onSwitch: () -> Unit,
    onDone: () -> Unit,
) {
    var gesture by remember { mutableStateOf(Mod69TouchGesture.TAP) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var isOnTop by remember { mutableStateOf(false) }
    val raw by preferences.mod69TouchFunctions().collectAsState()
    val saved = remember(raw) { Mod69TouchFunctions.parse(raw) }
    Box(Modifier.fillMaxSize()) {
        ZoneMap(preferences, layout, gesture, rightToLeft, isBig = true, onZone = { editing = it })
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(if (isOnTop) Alignment.TopCenter else Alignment.BottomCenter)
                .then(if (isOnTop) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
                .padding(12.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(
                    stringResource(KMR.strings.mod69_touch_assign_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Mod69TouchGesture.entries.forEach {
                        FilterChip(selected = gesture == it, onClick = { gesture = it }, label = { Text(stringResource(it.titleRes)) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSwitch) {
                        Icon(Icons.Outlined.GridView, contentDescription = stringResource(KMR.strings.mod69_fn_touch))
                    }
                    IconButton(onClick = { isOnTop = !isOnTop }) { Icon(Icons.Outlined.SwapVert, contentDescription = null) }
                    TextButton(onClick = { Mod69TouchFunctions.reset(preferences, layout) }) {
                        Text(stringResource(MR.strings.action_reset))
                    }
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
                onUse(layout)
                editing = null
            },
            onDismissRequest = { editing = null },
        )
    }
}

/** Every zone as a coloured box with the name of its function. */
@Composable
private fun ZoneMap(
    preferences: ReaderPreferences,
    layout: Mod69TouchLayout,
    gesture: Mod69TouchGesture,
    rightToLeft: Boolean,
    isBig: Boolean,
    onZone: ((Int) -> Unit)?,
) {
    val raw by preferences.mod69TouchFunctions().collectAsState()
    val oldGrid by preferences.mod69TapGrid().collectAsState()
    val saved = remember(raw) { Mod69TouchFunctions.parse(raw) }
    val mirrorOn by preferences.mod69TouchMirror().collectAsState()
    val mirror = rightToLeft && mirrorOn && layout != Mod69TouchLayout.GRID
    val gap = if (isBig) 3.dp else 1.5.dp
    val shape = RoundedCornerShape(if (isBig) 16.dp else 8.dp)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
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
                    .padding(gap)
                    .clip(shape)
                    .background(color.copy(alpha = if (function == null) 0.45f else 0.66f))
                    .border(1.dp, Color.White.copy(alpha = 0.85f), shape)
                    .then(if (onZone != null) Modifier.clickable { onZone(zone) } else Modifier)
                    .padding(4.dp),
                contentAlignment = zoneTextAlignment(layout, zone, mirror),
            ) {
                Text(
                    text = stringResource(function?.titleRes ?: gesture.defaultRes),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    style = (if (isBig) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall)
                        .copy(shadow = Shadow(Color.Black, blurRadius = 6f)),
                )
            }
        }
    }
}

@Composable
private fun LayoutRow(selected: Mod69TouchLayout?, onPick: (Mod69TouchLayout) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Mod69TouchLayout.entries.forEach { item -> Mod69LayoutPicture(item, selected = item == selected, onClick = { onPick(item) }) }
    }
}

@Composable
private fun Title(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 10.dp).size(22.dp))
        Text(text, style = MaterialTheme.typography.titleLarge, fontSize = 16.sp)
    }
}

/** The two buttons in the reader panel. */
@Composable
internal fun Mod69ZoneButtons(preferences: ReaderPreferences, onChange: () -> Unit, onAssign: () -> Unit) {
    val mode by preferences.navigationModePager.collectAsState()
    val picture = Mod69Picture.of("reader_navigation_mode_pager")
    val colours = mod69PictureColours()
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        listOf(
            Triple(Icons.Outlined.GridView, KMR.strings.mod69_fn_touch, onChange),
            Triple(Icons.Outlined.TouchApp, KMR.strings.mod69_fn_assign, onAssign),
        ).forEach { (icon, title, action) ->
            Surface(
                onClick = action,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.weight(1f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(end = 10.dp).size(width = 36.dp, height = 50.dp)) {
                        Canvas(Modifier.fillMaxSize()) { picture?.draw?.invoke(this, mode, colours, 0f) }
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)).padding(4.dp),
                        )
                    }
                    Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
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
