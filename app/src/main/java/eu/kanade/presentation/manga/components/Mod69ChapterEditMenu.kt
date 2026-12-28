package eu.kanade.presentation.manga.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import eu.kanade.domain.chapter.Mod69ChapterEdits
import eu.kanade.domain.chapter.mod69Name
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod FRK-19: what the bar of selected chapters offers under its last button. */
@Composable
fun Mod69ChapterEditMenu(entryId: Long, chapters: List<Chapter>, onClose: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var renaming by remember { mutableStateOf(false) }
    val single = chapters.singleOrNull()

    DropdownMenu(expanded = !renaming, onDismissRequest = onClose) {
        if (single != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.mod69_chapter_rename)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = { renaming = true },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(KMR.strings.mod69_chapter_hide, chapters.size)) },
            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
            onClick = {
                launchIO { Mod69ChapterEdits.hide(entryId, chapters) }
                context.toast(context.stringResource(KMR.strings.mod69_chapter_hidden, chapters.size))
                onClose()
                onDone()
            },
        )
    }

    if (renaming && single != null) {
        var name by remember {
            mutableStateOf(TextFieldValue(single.mod69Name, TextRange(single.mod69Name.length)))
        }
        fun save(new: String) {
            launchIO { Mod69ChapterEdits.rename(entryId, single, new) }
            onClose()
            onDone()
        }
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(KMR.strings.mod69_chapter_rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    supportingText = { Text(stringResource(KMR.strings.mod69_chapter_rename_help, single.name)) },
                )
            },
            confirmButton = {
                TextButton(onClick = { save(name.text) }) { Text(stringResource(MR.strings.action_ok)) }
            },
            dismissButton = {
                if (Mod69ChapterEdits.hasName(single)) {
                    TextButton(onClick = { save("") }) { Text(stringResource(KMR.strings.mod69_chapter_real_name)) }
                } else {
                    TextButton(onClick = onClose) { Text(stringResource(MR.strings.action_cancel)) }
                }
            },
        )
    }
}

/** 69 mod FRK-19: the hidden chapters of an entry, opened from its menu. */
@Composable
fun Mod69HiddenChaptersDialog(entryId: Long, onDismiss: () -> Unit) {
    val hidden = Mod69ChapterEdits.hiddenOf(entryId)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.mod69_hidden_chapters, hidden.size)) },
        text = {
            Column {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    itemsIndexed(hidden, key = { _, it -> "${it.mangaId}|${it.edit.chapter}" }) { i, item ->
                        Mod69Line(
                            isFirst = i == 0,
                            isLast = i == hidden.lastIndex,
                            title = item.edit.name ?: item.edit.realName,
                            titleLines = 2,
                            end = {
                                IconButton(onClick = { launchIO { Mod69ChapterEdits.show(listOf(item)) } }) {
                                    Icon(
                                        Icons.Outlined.Visibility,
                                        contentDescription = stringResource(KMR.strings.mod69_chapter_show),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_ok)) } },
        dismissButton = {
            if (hidden.size > 1) {
                TextButton(
                    onClick = {
                        launchIO { Mod69ChapterEdits.show(hidden) }
                        onDismiss()
                    },
                ) { Text(stringResource(KMR.strings.mod69_chapter_show_all)) }
            }
        },
    )
}
// KMK <--
