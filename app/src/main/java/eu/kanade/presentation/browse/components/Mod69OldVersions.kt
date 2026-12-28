package eu.kanade.presentation.browse.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.extension.Mod69OldExtensions
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.ui.mod69.Mod69Dot
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod FRK-33: the versions an extension had before its last updates. */
@Composable
fun Mod69OldVersions(extension: Extension.Installed) {
    val context = LocalContext.current
    val changes by Mod69OldExtensions.changes.collectAsState()
    val versions = remember(changes, extension) {
        Mod69OldExtensions.of(extension.pkgName).filter { it.versionCode < extension.versionCode }
    }
    var picked by remember { mutableStateOf<Mod69OldExtensions.Old?>(null) }
    // Still installed on this page: removing it was cancelled
    LaunchedEffect(Unit) { Mod69OldExtensions.cancelWaiting(extension.pkgName) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (versions.isEmpty()) {
            Text(
                stringResource(KMR.strings.mod69_old_versions_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        versions.forEachIndexed { i, old ->
            Mod69Line(
                isFirst = i == 0,
                isLast = i == versions.lastIndex,
                title = stringResource(KMR.strings.mod69_old_versions_go, old.versionName),
                subtitle = stringResource(KMR.strings.mod69_old_versions_summary),
                onClick = { picked = old },
            ) { Mod69Dot(Icons.Outlined.History) }
        }
    }

    picked?.let { old ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(stringResource(KMR.strings.mod69_old_versions_go, old.versionName)) },
            text = {
                Text(
                    stringResource(
                        if (extension.isShared) KMR.strings.mod69_old_versions_ask_two else KMR.strings.mod69_old_versions_ask,
                        extension.versionName,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        picked = null
                        if (!Mod69OldExtensions.goBack(extension, old)) context.toast(KMR.strings.mod69_old_versions_failed)
                    },
                ) { Text(stringResource(MR.strings.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picked = null }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}
// KMK <--
