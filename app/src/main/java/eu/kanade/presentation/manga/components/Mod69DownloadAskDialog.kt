package eu.kanade.presentation.manga.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod CMP-D6: asks how many chapters to download, or from which group when [groups] is given. */
@Composable
fun Mod69DownloadAskDialog(
    groups: List<Pair<String, Int>>?,
    onNumber: (Int) -> Unit,
    onGroup: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val number = text.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                stringResource(
                    if (groups == null) KMR.strings.mod69_download_custom_label else KMR.strings.mod69_download_group,
                ),
            )
        },
        text = {
            when {
                groups == null -> OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(5) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                groups.isEmpty() -> Text(stringResource(MR.strings.no_results_found))
                else -> LazyColumn {
                    items(groups) { (group, count) ->
                        Text(
                            text = stringResource(
                                KMR.strings.mod69_download_group_count,
                                group.ifEmpty { stringResource(KMR.strings.mod69_download_no_group) },
                                count,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onGroup(group)
                                    onDismissRequest()
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (groups == null) {
                TextButton(
                    enabled = number != null,
                    onClick = {
                        number?.let(onNumber)
                        onDismissRequest()
                    },
                ) { Text(stringResource(MR.strings.action_ok)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}
// KMK <--
