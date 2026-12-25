package eu.kanade.tachiyomi.ui.mod69.dict

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.dict.Mod69AnkiSettings
import eu.kanade.presentation.dict.Mod69FreeDictionaries
import eu.kanade.presentation.dict.Mod69WordCard
import eu.kanade.presentation.dict.mod69Jisho
import eu.kanade.presentation.dict.rememberMod69AnkiButton
import eu.kanade.presentation.dict.rememberMod69Dictionaries
import eu.kanade.presentation.dict.rememberMod69Voice
import eu.kanade.presentation.more.settings.widget.mod69CardRow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Dictionary
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod, Japanese study: a dictionary to search in Japanese, romaji or English. */
class Mod69DictionaryScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val keyboard = LocalSoftwareKeyboardController.current
        val dictionaries = rememberMod69Dictionaries()
        val hasWords = dictionaries?.any { it.isOn && it.terms > 0 }
        val voice = rememberMod69Voice()
        val anki = rememberMod69AnkiButton()
        val scan = rememberMod69Scan { navigator.push(Mod69ScanScreen(it)) }
        var query by rememberSaveable { mutableStateOf("") }
        var results by remember { mutableStateOf<List<Mod69Dictionary.Entry>?>(null) }

        LaunchedEffect(query, hasWords) {
            if (query.isBlank() || hasWords == null) {
                results = null
                return@LaunchedEffect
            }
            delay(if (hasWords) 200 else 700)
            results = if (hasWords) {
                Mod69Dictionary.search(query)
            } else {
                runCatching { mod69Jisho(query.trim()) }.getOrDefault(emptyList())
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.mod69_dict_title),
                    navigateUp = navigator::pop,
                    actions = {
                        AppBarActions(
                            persistentListOf(
                                AppBar.Action(
                                    title = stringResource(KMR.strings.mod69_scan_camera),
                                    icon = Icons.Outlined.PhotoCamera,
                                    onClick = scan.takePhoto,
                                ),
                                AppBar.Action(
                                    title = stringResource(KMR.strings.mod69_scan_picture),
                                    icon = Icons.Outlined.Image,
                                    onClick = scan.pickPicture,
                                ),
                                AppBar.Action(
                                    title = stringResource(KMR.strings.mod69_dict_settings),
                                    icon = Icons.Outlined.Settings,
                                    onClick = { navigator.push(Mod69DictionarySettingsScreen()) },
                                ),
                            ),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            Column(modifier = Modifier.padding(padding).fillMaxSize().imePadding()) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(KMR.strings.mod69_dict_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(MR.strings.action_reset))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasWords == false) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(stringResource(KMR.strings.mod69_dict_missing), style = MaterialTheme.typography.bodyMedium)
                                Mod69FreeDictionaries(dictionaries.orEmpty())
                            }
                        }
                    }
                    val list = results
                    when {
                        list == null -> if (hasWords == true) {
                            item {
                                Text(
                                    stringResource(KMR.strings.mod69_dict_help),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                        list.isEmpty() -> item {
                            Text(stringResource(KMR.strings.mod69_dict_nothing), modifier = Modifier.padding(8.dp))
                        }
                        else -> items(list, key = { "${it.word}|${it.reading}" }) { entry ->
                            Mod69WordCard(
                                entry = entry,
                                ankiState = anki.state(entry),
                                onSpeak = { voice.say(entry.reading) },
                                onAnki = { anki.press(entry, "", "", "", null) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The dictionaries on the phone, and how cards are made in AnkiDroid. */
class Mod69DictionarySettingsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val dictionaries = rememberMod69Dictionaries().orEmpty()
        var toDelete by remember { mutableStateOf<Mod69Dictionary.Dict?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) Mod69Dictionary.import(uris)
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.mod69_dict_settings),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                if (dictionaries.isNotEmpty()) {
                    item { Header(stringResource(KMR.strings.mod69_dict_mine)) }
                }
                itemsIndexed(dictionaries, key = { _, dict -> dict.id }) { i, dict ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .animateItem()
                            .mod69CardRow(true, isFirst = i == 0, isLast = i == dictionaries.lastIndex)
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dict.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(
                                    dict.terms.takeIf { it > 0 }?.let { stringResource(KMR.strings.mod69_dict_count_words, it) },
                                    dict.frequencies.takeIf { it > 0 }?.let { stringResource(KMR.strings.mod69_dict_count_freq, it) },
                                    dict.pitches.takeIf { it > 0 }?.let { stringResource(KMR.strings.mod69_dict_count_pitch, it) },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (i > 0) {
                            IconButton(onClick = { scope.launch { Mod69Dictionary.moveUp(dict.id) } }) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(KMR.strings.mod69_dict_up))
                            }
                        }
                        IconButton(onClick = { toDelete = dict }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(MR.strings.action_delete))
                        }
                        Switch(
                            checked = dict.isOn,
                            onCheckedChange = { on -> scope.launch { Mod69Dictionary.setOn(dict.id, on) } },
                            thumbContent = {
                                Icon(
                                    if (dict.isOn) Icons.Rounded.Check else Icons.Rounded.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }
                item { Header(stringResource(KMR.strings.mod69_dict_free)) }
                item { Mod69FreeDictionaries(dictionaries, modifier = Modifier.padding(horizontal = 12.dp)) }
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilledTonalButton(onClick = { picker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(stringResource(KMR.strings.mod69_dict_import))
                        }
                        Text(
                            stringResource(KMR.strings.mod69_dict_import_text),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item { Header(stringResource(KMR.strings.mod69_anki_title)) }
                item { Mod69AnkiSettings(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 32.dp)) }
            }
        }
        toDelete?.let { dict ->
            AlertDialog(
                onDismissRequest = { toDelete = null },
                title = { Text(stringResource(KMR.strings.mod69_dict_delete)) },
                text = { Text(dict.title) },
                confirmButton = {
                    TextButton(onClick = {
                        toDelete = null
                        scope.launch { Mod69Dictionary.delete(dict.id) }
                    }) { Text(stringResource(MR.strings.action_delete)) }
                },
                dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(MR.strings.action_cancel)) } },
            )
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
    )
}
// KMK <--
