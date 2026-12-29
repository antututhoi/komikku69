package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import eu.kanade.presentation.more.settings.Mod69SettingsPlaces
import eu.kanade.presentation.more.settings.rememberMod69ScrollState
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsScreenModel
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.LocalMod69Expressive
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ReaderSettingsDialog(
    onDismissRequest: () -> Unit,
    onShowMenus: () -> Unit,
    onHideMenus: () -> Unit,
    screenModel: ReaderSettingsScreenModel,
    // KMK --> 69 mod P1
    onMod69Function: (Mod69ReaderFunction) -> Unit,
    onMod69OpenPage: (chapterId: Long, pageIndex: Int) -> Unit,
    onMod69OpenEntry: (mangaId: Long, chapterId: Long) -> Unit,
    // KMK <--
) {
    val tabTitles = persistentListOf(
        // KMK -->
        stringResource(KMR.strings.mod69_panel_quick),
        // KMK <--
        stringResource(MR.strings.pref_category_reading_mode),
        stringResource(MR.strings.pref_category_general),
        stringResource(MR.strings.custom_filter),
        // KMK -->
        stringResource(KMR.strings.mod69_panel_all),
        stringResource(KMR.strings.mod69_panel_places),
        // KMK <--
    )
    // KMK --> 69 mod: opens where it was left
    val pagerState = rememberPagerState(
        initialPage = remember { Mod69SettingsPlaces["reader panel"].first.coerceIn(0, tabTitles.lastIndex) },
    ) { tabTitles.size }
    LaunchedEffect(pagerState.settledPage) { Mod69SettingsPlaces["reader panel"] = pagerState.settledPage to 0 }
    // KMK <--

    BoxWithConstraints {
        TabbedDialog(
            // KMK: lower than before, so the page stays visible above it
            modifier = Modifier.heightIn(max = maxHeight * 0.6f),
            onDismissRequest = {
                onDismissRequest()
                onShowMenus()
            },
            tabTitles = tabTitles,
            pagerState = pagerState,
        ) { page ->
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window

            // KMK --> 69 mod P1: every tab changes the page live, so it is never darkened or covered by the bars
            LaunchedEffect(Unit) {
                window?.setDimAmount(0f)
                onHideMenus()
            }
            if (page == 4) {
                CompositionLocalProvider(LocalMod69Expressive provides true) { Mod69AllSettingsPage() }
                return@TabbedDialog
            }
            // KMK <--

            // KMK -->
            CompositionLocalProvider(LocalMod69Expressive provides true) {
                // KMK <--
                Column(
                    modifier = Modifier
                        .padding(vertical = TabbedDialogPaddings.Vertical)
                        .verticalScroll(/* KMK --> */ rememberMod69ScrollState("reader panel $page") /* KMK <-- */),
                ) {
                    when (page) {
                        // KMK -->
                        0 -> Mod69QuickPage(screenModel, onMod69Function)
                        1 -> ReadingModePage(
                            screenModel,
                            onMod69EditZones = { onMod69Function(Mod69ReaderFunction.TOUCH_EDITOR) },
                            onMod69AssignZones = { onMod69Function(Mod69ReaderFunction.TOUCH_ASSIGN) },
                        )
                        2 -> GeneralPage(screenModel)
                        3 -> ColorFilterPage(screenModel)
                        5 -> Mod69PlacesPage(screenModel, onMod69OpenPage, onMod69OpenEntry)
                        // KMK <--
                    }
                }
            }
        }
    }
}
