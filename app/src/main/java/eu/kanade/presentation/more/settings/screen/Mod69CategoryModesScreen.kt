package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.ui.reader.setting.Mod69CategoryModes
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-18: pick a reading mode for each category. */
class Mod69CategoryModesScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val prefs = remember { Injekt.get<ReaderPreferences>() }
        val categories by remember { Injekt.get<GetCategories>().subscribe() }.collectAsState(emptyList())
        val saved by remember { prefs.mod69CategoryModes().changes() }.collectAsState(prefs.mod69CategoryModes().get())
        val modes = Mod69CategoryModes.parse(saved)

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.mod69_category_modes),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            LazyColumn(contentPadding = contentPadding) {
                item {
                    Text(
                        stringResource(KMR.strings.mod69_category_modes_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                itemsIndexed(categories, key = { _, it -> it.id }) { i, category ->
                    var open by remember { mutableStateOf(false) }
                    val mode = ReadingMode.fromPreference(modes[category.id])
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == categories.lastIndex,
                        title = category.visualName,
                        subtitle = if (mode == ReadingMode.DEFAULT) {
                            stringResource(KMR.strings.mod69_category_modes_none)
                        } else {
                            stringResource(mode.stringRes)
                        },
                        onClick = { open = true },
                    ) {
                        Icon(
                            painter = painterResource(mode.iconRes),
                            contentDescription = null,
                            tint = if (mode == ReadingMode.DEFAULT) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(28.dp),
                        )
                        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                            ReadingMode.entries.forEach { choice ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (choice == ReadingMode.DEFAULT) {
                                                stringResource(KMR.strings.mod69_category_modes_none)
                                            } else {
                                                stringResource(choice.stringRes)
                                            },
                                        )
                                    },
                                    leadingIcon = { Icon(painterResource(choice.iconRes), contentDescription = null) },
                                    onClick = {
                                        Mod69CategoryModes.set(prefs, category.id, choice)
                                        open = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
// KMK <--
