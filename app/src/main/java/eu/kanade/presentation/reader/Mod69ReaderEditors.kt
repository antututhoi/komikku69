package eu.kanade.presentation.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.setting.Mod69ReaderPresets
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.touch.Mod69Keys
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.viewer.Mod69PageAdjust
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
@Composable
private fun Title(title: StringResource, summary: StringResource? = null) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontSize = 16.sp)
        if (summary != null) {
            Text(
                stringResource(summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 69 mod P3: the list of keys with their functions. */
@Composable
fun Mod69KeysPreference(preferences: ReaderPreferences) {
    val saved by preferences.mod69Keys().collectAsState()
    val keys = Mod69Keys.parse(saved)
    var waiting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }

    Column {
        Title(KMR.strings.mod69_keys, KMR.strings.mod69_keys_summary)
        keys.forEach { (code, function) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { editing = code }.padding(start = 24.dp, end = 8.dp),
            ) {
                Text("${Mod69Keys.name(code)} ($code)", modifier = Modifier.weight(1f))
                Text(stringResource(function.titleRes), color = MaterialTheme.colorScheme.primary)
                IconButton(onClick = { Mod69Keys.set(preferences, code, null) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                }
            }
        }
        TextButton(onClick = { waiting = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(stringResource(KMR.strings.mod69_keys_add))
        }
    }

    if (waiting) {
        val focus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { waiting = false },
            title = { Text(stringResource(KMR.strings.mod69_keys_add)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            if (!Mod69Keys.canUse(code)) return@onPreviewKeyEvent false
                            if (event.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP) {
                                waiting = false
                                editing = code
                            }
                            true
                        }
                        .focusRequester(focus)
                        .focusable()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(KMR.strings.mod69_keys_press), style = MaterialTheme.typography.titleMedium)
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            },
            confirmButton = {
                TextButton(onClick = { waiting = false }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
    editing?.let { code ->
        Mod69FunctionPicker(
            title = Mod69Keys.name(code),
            normalText = stringResource(MR.strings.label_default),
            selected = keys[code],
            onPick = {
                Mod69Keys.set(preferences, code, it)
                editing = null
            },
            onDismissRequest = { editing = null },
        )
    }
}

private fun barFunctions(saved: String) = saved.split(",").mapNotNull { Mod69ReaderFunction.of(it) }

/** 69 mod P3: which functions are extra buttons in the reader's bottom bar. */
@Composable
fun Mod69BarFunctionsPreference(preferences: ReaderPreferences) {
    val saved by preferences.mod69BarFunctions().collectAsState()
    val functions = barFunctions(saved)
    var adding by remember { mutableStateOf(false) }

    fun save(list: List<Mod69ReaderFunction>) = preferences.mod69BarFunctions().set(list.distinct().joinToString(",") { it.id })

    Column {
        Title(KMR.strings.mod69_bar_functions)
        functions.forEachIndexed { index, function ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp),
            ) {
                Text(stringResource(function.titleRes), modifier = Modifier.weight(1f))
                if (index > 0) {
                    IconButton(
                        onClick = {
                            save(functions.toMutableList().apply { add(index - 1, removeAt(index)) })
                        },
                    ) {
                        Icon(Icons.Outlined.ArrowUpward, contentDescription = null)
                    }
                }
                IconButton(onClick = { save(functions - function) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                }
            }
        }
        TextButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(stringResource(KMR.strings.mod69_bar_functions_add))
        }
    }
    if (adding) {
        Mod69FunctionPicker(
            title = stringResource(KMR.strings.mod69_bar_functions_add),
            normalText = stringResource(MR.strings.action_cancel),
            selected = null,
            onPick = {
                if (it != null) save(functions + it)
                adding = false
            },
            onDismissRequest = { adding = false },
        )
    }
}

/** The extra buttons themselves, one row that can be pushed sideways. */
@Composable
fun Mod69BarFunctionsRow(
    preferences: ReaderPreferences,
    onFunction: (Mod69ReaderFunction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val saved by preferences.mod69BarFunctions().collectAsState()
    val functions = barFunctions(saved)
    if (functions.isEmpty()) return
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        functions.forEach { function ->
            AssistChip(onClick = { onFunction(function) }, label = { Text(stringResource(function.titleRes)) })
        }
    }
}

/** 69 mod P7: own background colour. */
@Composable
fun Mod69BackgroundPicker(preferences: ReaderPreferences) {
    val colour by preferences.mod69Background().collectAsState()
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                KMR.strings.mod69_bg_paper to 0xFFF4ECD8,
                KMR.strings.mod69_bg_green to 0xFFCCE8CF,
                KMR.strings.mod69_bg_night to 0xFF121212,
                KMR.strings.mod69_bg_navy to 0xFF0F1B2D,
                KMR.strings.mod69_bg_brown to 0xFF2B211A,
            ).forEach { (name, value) ->
                FilterChip(
                    selected = colour == value.toInt(),
                    onClick = { preferences.mod69Background().set(value.toInt()) },
                    label = { Text(stringResource(name)) },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(colour))
                .padding(vertical = 14.dp),
        )
        listOf(
            KMR.strings.mod69_background_custom_r to 16,
            KMR.strings.mod69_background_custom_g to 8,
            KMR.strings.mod69_background_custom_b to 0,
        ).forEach { (name, shift) ->
            SliderItem(
                value = colour shr shift and 255,
                valueRange = 0..255,
                steps = 0,
                label = stringResource(name),
                onChange = {
                    val now = preferences.mod69Background().get()
                    preferences.mod69Background().set((now and (255 shl shift).inv()) or (it shl shift))
                },
                pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }
}

/** 69 mod P8: crop by hand, remembered for this entry. */
@Composable
fun Mod69ManualCropSliders(preferences: ReaderPreferences, mangaId: Long) {
    val saved by preferences.mod69ManualCrop().collectAsState()
    val crop = remember(saved, mangaId) { Mod69PageAdjust.cropOf(mangaId) }
    listOf(
        KMR.strings.mod69_crop_left,
        KMR.strings.mod69_crop_top,
        KMR.strings.mod69_crop_right,
        KMR.strings.mod69_crop_bottom,
    ).forEachIndexed { index, name ->
        SliderItem(
            value = crop[index],
            valueRange = 0..30,
            steps = 0,
            label = stringResource(name),
            valueString = "${crop[index]}%",
            onChange = { value -> Mod69PageAdjust.setCrop(mangaId, crop.toMutableList().apply { set(index, value) }) },
            pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
fun Mod69PresetsPreference(preferences: ReaderPreferences) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = Modifier.clickable { open = true }) {
        Title(KMR.strings.mod69_presets, KMR.strings.mod69_presets_summary)
    }
    if (open) Mod69PresetsDialog(preferences) { open = false }
}

/** 69 mod P8: save, load and delete named sets of reader settings. */
@Composable
fun Mod69PresetsDialog(preferences: ReaderPreferences, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val presets = remember { Mod69ReaderPresets(preferences) }
    val saved by preferences.mod69Presets().collectAsState()
    val names = remember(saved) { presets.names() }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.mod69_fn_presets)) },
        text = {
            Column {
                Column(modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    if (names.isEmpty()) Text(stringResource(KMR.strings.mod69_preset_none))
                    names.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                presets.load(item)
                                context.toast(context.stringResource(KMR.strings.mod69_preset_loaded, item))
                                onDismissRequest()
                            },
                        ) {
                            Text(item, modifier = Modifier.weight(1f))
                            IconButton(onClick = { presets.delete(item) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(KMR.strings.mod69_preset_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    presets.save(name.trim())
                    name = ""
                },
            ) { Text(stringResource(KMR.strings.mod69_preset_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}

/** 69 mod P8: seven short questions; each answer is one of the normal reader settings. */
@Composable
fun Mod69SetupPreference(preferences: ReaderPreferences) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = Modifier.clickable { open = true }) {
        Title(KMR.strings.mod69_setup, KMR.strings.mod69_setup_summary)
    }
    if (!open) return

    val yesNo = listOf(KMR.strings.mod69_yes, KMR.strings.mod69_no)
    val questions: List<Triple<StringResource, List<StringResource>, (Int) -> Unit>> = listOf(
        Triple(
            KMR.strings.mod69_setup_what,
            listOf(KMR.strings.mod69_setup_manga, KMR.strings.mod69_setup_comic, KMR.strings.mod69_setup_webtoon),
        ) {
            val mode = listOf(ReadingMode.RIGHT_TO_LEFT, ReadingMode.LEFT_TO_RIGHT, ReadingMode.WEBTOON)[it]
            preferences.defaultReadingMode.set(mode.flagValue)
        },
        Triple(KMR.strings.mod69_setup_page, ReaderPreferences.ImageScaleType) { preferences.imageScaleType.set(it + 1) },
        Triple(KMR.strings.mod69_setup_zones, ReaderPreferences.TapZones) {
            preferences.navigationModePager.set(it)
            preferences.navigationModeWebtoon.set(it)
        },
        Triple(
            KMR.strings.mod69_setup_long,
            listOf(KMR.strings.mod69_setup_pagemenu, KMR.strings.mod69_setup_keepgoing, KMR.strings.mod69_setup_off),
        ) {
            preferences.readWithLongTap.set(it != 2)
            preferences.mod69HoldScroll().set(it == 1)
        },
        Triple(KMR.strings.mod69_setup_double, listOf(KMR.strings.mod69_setup_zoom, KMR.strings.mod69_setup_off)) {
            preferences.pagedDoubleTapZoomEnabled.set(it == 0)
            preferences.webtoonDoubleTapZoomEnabled.set(it == 0)
        },
        Triple(KMR.strings.mod69_setup_keys, yesNo) { preferences.readWithVolumeKeys.set(it == 0) },
        Triple(KMR.strings.mod69_setup_full, yesNo) { preferences.fullscreen.set(it == 0) },
    )
    var step by remember { mutableIntStateOf(0) }
    val (question, answers, onAnswer) = questions[step]

    fun next() {
        if (step == questions.lastIndex) open = false else step++
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("${step + 1} / ${questions.size}  ${stringResource(question)}") },
        text = {
            Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                answers.forEachIndexed { index, answer ->
                    TextButton(
                        onClick = {
                            onAnswer(index)
                            next()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(answer)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = ::next) { Text(stringResource(MR.strings.onboarding_action_skip)) } },
        dismissButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}
// KMK <--
