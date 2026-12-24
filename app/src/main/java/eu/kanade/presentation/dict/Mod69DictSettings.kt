package eu.kanade.presentation.dict

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Anki
import eu.kanade.tachiyomi.data.mod69.dict.Mod69Dictionary
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
private val Mod69Dictionary.Free.title: StringResource
    get() = when (this) {
        Mod69Dictionary.Free.MEANINGS -> KMR.strings.mod69_dict_free_meanings
        Mod69Dictionary.Free.PITCH -> KMR.strings.mod69_dict_free_pitch
        Mod69Dictionary.Free.FREQUENCY -> KMR.strings.mod69_dict_free_frequency
    }

private val Mod69Dictionary.Free.icon: ImageVector
    get() = when (this) {
        Mod69Dictionary.Free.MEANINGS -> Icons.Rounded.Translate
        Mod69Dictionary.Free.PITCH -> Icons.Rounded.GraphicEq
        Mod69Dictionary.Free.FREQUENCY -> Icons.Rounded.BarChart
    }

private fun Mod69Dictionary.Free.isIn(list: List<Mod69Dictionary.Dict>) = list.any { it.title.startsWith(sign, ignoreCase = true) }

private val Mod69Dictionary.Free.sign: String
    get() = when (this) {
        Mod69Dictionary.Free.MEANINGS -> "JMdict"
        Mod69Dictionary.Free.PITCH -> "Kanjium"
        Mod69Dictionary.Free.FREQUENCY -> "JPDB"
    }

@Composable
fun rememberMod69Dictionaries(): List<Mod69Dictionary.Dict>? {
    val version by Mod69Dictionary.version.collectAsState()
    var list by remember { mutableStateOf<List<Mod69Dictionary.Dict>?>(null) }
    LaunchedEffect(version) { list = withIOContext { Mod69Dictionary.all() } }
    return list
}

/** The import that is running, if any. */
@Composable
fun Mod69DictionaryProgress(modifier: Modifier = Modifier) {
    val progress by Mod69Dictionary.progress.collectAsState()
    progress?.let { now ->
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(now.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val part = now.part
            if (part == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { part }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** One tap for each free dictionary. */
@Composable
fun Mod69FreeDictionaries(installed: List<Mod69Dictionary.Dict>, modifier: Modifier = Modifier) {
    val progress by Mod69Dictionary.progress.collectAsState()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Mod69Dictionary.Free.entries.forEach { free ->
            val has = free.isIn(installed)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(enabled = progress == null) { Mod69Dictionary.download(listOf(free)) }
                    .padding(12.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        free.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(free.title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (has) stringResource(KMR.strings.mod69_dict_have) else "${free.sign} · ${free.megabytes} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (has) Icons.Rounded.Check else Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Mod69DictionaryProgress()
    }
}

/** Deck, note type and what goes into each field. */
@Composable
fun Mod69AnkiSettings(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var checks by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { checks++ }
    val isInstalled = remember(checks) { Mod69Anki.isInstalled(context) }
    val isAllowed = remember(checks) { Mod69Anki.isAllowed(context) }
    var decks by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var types by remember { mutableStateOf<List<Mod69Anki.NoteType>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val deck by remember { Mod69Anki.deck() }.collectAsState()
    val typeId by remember { Mod69Anki.noteType() }.collectAsState()
    LaunchedEffect(checks) {
        if (!isInstalled || !isAllowed) return@LaunchedEffect
        runCatching {
            withIOContext {
                val foundDecks = Mod69Anki.decks(context)
                foundDecks to Mod69Anki.noteTypes(context)
            }
        }.onSuccess {
            decks = it.first
            types = it.second
            error = null
        }.onFailure { error = it.message ?: it.toString() }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            !isInstalled -> Text(stringResource(KMR.strings.mod69_jp_no_anki))
            !isAllowed -> {
                Text(stringResource(KMR.strings.mod69_anki_allow_text))
                FilledTonalButton(onClick = { ask.launch(Mod69Anki.PERMISSION) }) {
                    Text(stringResource(KMR.strings.mod69_anki_allow))
                }
            }
            else -> {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Choice(
                    stringResource(KMR.strings.mod69_anki_deck),
                    decks.firstOrNull { it.first == deck }?.second,
                    decks.map { it.second },
                ) { Mod69Anki.deck().set(decks[it].first) }
                val type = types.firstOrNull { it.id == typeId }
                Choice(
                    stringResource(KMR.strings.mod69_anki_type),
                    type?.name,
                    types.map { it.name },
                ) { Mod69Anki.noteType().set(types[it].id) }
                if (type != null) {
                    Text(
                        stringResource(KMR.strings.mod69_anki_fields),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                    var changes by remember { mutableIntStateOf(0) }
                    type.fields.forEach { field ->
                        val content = remember(type, field, changes) { Mod69Anki.contentOf(type, field) }
                        Choice(
                            field,
                            stringResource(content.title),
                            Mod69Anki.Content.entries.map { stringResource(it.title) },
                        ) {
                            Mod69Anki.setContent(type, field, Mod69Anki.Content.entries[it])
                            changes++
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(name: String, value: String?, options: List<String>, onPick: (Int) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable { isOpen = true }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(modifier = Modifier.weight(1.3f)) {
            Text(
                value ?: stringResource(KMR.strings.mod69_anki_choose),
                style = MaterialTheme.typography.bodyLarge,
                color = if (value == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                options.forEachIndexed { i, option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = {
                        isOpen = false
                        onPick(i)
                    })
                }
            }
        }
        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Mod69AnkiDialog(onDismissRequest: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.mod69_anki_title)) },
        text = {
            Mod69AnkiSettings(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_close)) } },
    )
}
// KMK <--
