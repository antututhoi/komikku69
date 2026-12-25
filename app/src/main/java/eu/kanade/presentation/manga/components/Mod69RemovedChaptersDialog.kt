package eu.kanade.presentation.manga.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod D5: the source removed chapters you have downloaded. Tapping beside it asks again next time. */
@Composable
fun Mod69RemovedChaptersDialog(chapters: List<Chapter>, onAnswer: (keep: Boolean) -> Unit, onDismissRequest: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = { Icon(Icons.Rounded.FolderOff, contentDescription = null) },
        title = { Text(stringResource(KMR.strings.mod69_removed_ask_title, chapters.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(KMR.strings.mod69_removed_ask_text), modifier = Modifier.padding(bottom = 6.dp))
                chapters.take(30).forEach {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Text(it.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = scheme.onSurface)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onAnswer(true) }) { Text(stringResource(KMR.strings.mod69_removed_ask_keep)) } },
        dismissButton = {
            TextButton(onClick = { onAnswer(false) }) {
                Text(stringResource(KMR.strings.mod69_removed_ask_delete), color = scheme.error)
            }
        },
    )
}
// KMK <--
