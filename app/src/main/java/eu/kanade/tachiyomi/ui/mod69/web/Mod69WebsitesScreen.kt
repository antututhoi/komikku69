package eu.kanade.tachiyomi.ui.mod69.web

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.mod69.Mod69Dot
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.ui.webview.WebViewActivity
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod CMP-SR-6: the list of websites without an extension. */
class Mod69WebsitesScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val data by Mod69WebStore.data.collectAsState()
        var adding by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.mod69_web_sites),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(KMR.strings.mod69_web_add)) },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    onClick = { adding = true },
                )
            },
        ) { contentPadding ->
            LazyColumn(contentPadding = contentPadding) {
                item {
                    Text(
                        stringResource(KMR.strings.mod69_web_sites_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                itemsIndexed(data.sites, key = { _, it -> it.url }) { i, site ->
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == data.sites.lastIndex,
                        title = site.name,
                        subtitle = site.url,
                        onClick = { context.startActivity(WebViewActivity.newIntent(context, site.url, Mod69WebSource.ID, site.name)) },
                        end = {
                            IconButton(onClick = { Mod69WebStore.removeSite(site) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                            }
                        },
                    ) { Mod69Dot(Icons.Outlined.Public) }
                }
            }
        }

        if (adding) {
            var address by remember { mutableStateOf("") }
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { adding = false },
                title = { Text(stringResource(KMR.strings.mod69_web_add)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            singleLine = true,
                            label = { Text(stringResource(KMR.strings.mod69_web_address)) },
                            placeholder = { Text("example.com") },
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            label = { Text(stringResource(KMR.strings.mod69_web_name)) },
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = "." in address,
                        onClick = {
                            Mod69WebStore.addSite(address, name)
                            adding = false
                        },
                    ) { Text(stringResource(MR.strings.action_add)) }
                },
                dismissButton = {
                    TextButton(onClick = { adding = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }
}
// KMK <--
