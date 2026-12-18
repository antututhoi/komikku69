package eu.kanade.tachiyomi.ui.updates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.library.Mod69UpdateLog
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import java.text.DateFormat
import java.util.Date

// KMK -->
/** 69 mod U2: what the last library update checks did, entry by entry. */
class Mod69UpdateLogScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        var runs by remember { mutableStateOf(Mod69UpdateLog.read(context)) }
        var filter by remember { mutableStateOf("all") }
        var open by remember { mutableStateOf(setOf(0)) }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.mod69_update_log),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        IconButton(
                            onClick = {
                                Mod69UpdateLog.clear(context)
                                runs = emptyList()
                            },
                        ) { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) }
                    },
                )
            },
        ) { padding ->
            if (runs.isEmpty()) {
                EmptyScreen(
                    message = stringResource(KMR.strings.mod69_update_log_empty),
                    modifier = Modifier.padding(padding),
                )
                return@Scaffold
            }
            val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
            ) {
                item(key = "filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        items(
                            listOf(
                                "all" to KMR.strings.mod69_log_all,
                                "new" to KMR.strings.mod69_log_new,
                                "failed" to KMR.strings.mod69_log_failed,
                                "skipped" to KMR.strings.mod69_log_skipped,
                                "none" to KMR.strings.mod69_log_none,
                            ),
                        ) { (key, label) ->
                            FilterChip(
                                selected = filter == key,
                                onClick = { filter = key },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                }
                runs.forEachIndexed { index, run ->
                    val isOpen = index in open
                    item(key = "run-$index-${run.start}") {
                        val newCount = run.entries.count { it.result == "new" }
                        val failedCount = run.entries.count { it.result == "failed" }
                        val skippedCount = run.entries.count { it.result == "skipped" }
                        val checkedCount = run.entries.count { it.result == "new" || it.result == "none" }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { open = if (isOpen) open - index else open + index }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = format.format(Date(run.start)) +
                                        if (run.stopped) " · " + stringResource(KMR.strings.mod69_log_stopped) else "",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = stringResource(
                                        KMR.strings.mod69_log_summary,
                                        checkedCount,
                                        newCount,
                                        failedCount,
                                        skippedCount,
                                        ((run.end - run.start).coerceAtLeast(0) / 1000).toInt(),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                            )
                        }
                    }
                    if (isOpen) {
                        val shown = run.entries
                            .filter { filter == "all" || it.result == filter }
                            .sortedWith(compareBy({ order(it.result) }, { it.title.lowercase() }))
                        itemsIndexed(shown, key = { i, _ -> "run-$index-entry-$i" }) { _, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navigator.push(MangaScreen(entry.mangaId)) }
                                    .padding(horizontal = 24.dp, vertical = 6.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (entry.note.isNotBlank()) {
                                        Text(
                                            text = entry.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = when (entry.result) {
                                        "new" -> stringResource(KMR.strings.mod69_log_new_n, entry.count)
                                        "failed" -> stringResource(KMR.strings.mod69_log_failed)
                                        "skipped" -> stringResource(KMR.strings.mod69_log_skipped)
                                        else -> stringResource(KMR.strings.mod69_log_none)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when (entry.result) {
                                        "new" -> MaterialTheme.colorScheme.primary
                                        "failed" -> MaterialTheme.colorScheme.error
                                        "skipped" -> MaterialTheme.colorScheme.tertiary
                                        else -> Color.Unspecified
                                    },
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                    item(key = "run-div-$index") { HorizontalDivider() }
                }
            }
        }
    }

    private fun order(result: String) = when (result) {
        "failed" -> 0
        "new" -> 1
        "skipped" -> 2
        else -> 3
    }
}
// KMK <--
