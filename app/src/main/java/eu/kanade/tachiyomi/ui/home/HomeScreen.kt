package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastForEach
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.core.preference.asState
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.presentation.util.mod69OnHold
import eu.kanade.presentation.util.rememberMod69Tick
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.library.LibraryTab
import eu.kanade.tachiyomi.ui.libraryUpdateError.LibraryUpdateErrorScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsScreen
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.LocalMod69PureBlack
import tachiyomi.presentation.core.components.material.LocalMod69FloatingBar
import tachiyomi.presentation.core.components.material.NavigationBar
import tachiyomi.presentation.core.components.material.NavigationRail
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.mod69OutlineOnBlack
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object HomeScreen : Screen() {
    @Suppress("unused")
    private fun readResolve(): Any = HomeScreen

    private val librarySearchEvent = Channel<String>()
    private val openTabEvent = Channel<Tab>()
    private val showBottomNavEvent = Channel<Boolean>()

    @Suppress("ConstPropertyName")
    private const val TabFadeDuration = 200

    @Suppress("ConstPropertyName")
    private const val TabNavigatorKey = "HomeTabs"

    private val TABS = listOf(
        LibraryTab,
        UpdatesTab,
        HistoryTab,
        BrowseTab,
        MoreTab,
    )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        // SY -->
        val scope = rememberCoroutineScope()
        val alwaysShowLabel by remember {
            Injekt.get<UiPreferences>().bottomBarLabels.asState(scope)
        }
        // SY <--

        // KMK --> 69 mod UI-3: starting screen and "Back goes to the starting screen"
        val mod69Prefs = remember { Injekt.get<UiPreferences>() }
        val mod69Enabled = TABS.fastFilter { it.isEnabled() }
        val mod69StartTab = remember {
            val wanted = mod69Prefs.mod69StartScreen().get().let {
                if (it == "last") mod69Prefs.mod69LastScreen().get() else it
            }
            when (wanted) {
                "updates" -> UpdatesTab
                "history" -> HistoryTab
                "browse" -> BrowseTab
                "more" -> MoreTab
                else -> LibraryTab
            }.takeIf { it in mod69Enabled } ?: LibraryTab
        }
        val mod69BackToStart by remember { mod69Prefs.mod69BackToStart() }.collectAsState()
        // KMK <--
        TabNavigator(
            tab = /* KMK --> */ mod69StartTab, /* KMK <-- */
            key = TabNavigatorKey,
        ) { tabNavigator ->
            // Provide usable navigator to content screen
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Scaffold(
                    // KMK -->
                    mod69Art = false,
                    // KMK <--
                    startBar = {
                        if (isTabletUi()) {
                            NavigationRail {
                                TABS
                                    // SY -->
                                    .fastFilter { it.isEnabled() }
                                    // SY <--
                                    .fastForEach {
                                        NavigationRailItem(it/* SY --> */, alwaysShowLabel/* SY <-- */)
                                    }
                            }
                        }
                    },
                    bottomBar = {
                        if (!isTabletUi()) {
                            val bottomNavVisible by produceState(initialValue = true) {
                                showBottomNavEvent.receiveAsFlow().collectLatest { value = it }
                            }
                            AnimatedVisibility(
                                visible = bottomNavVisible,
                                enter = expandVertically(),
                                exit = shrinkVertically(),
                            ) {
                                // KMK --> 69 mod U2: floating bottom bar, height
                                val mod69Floating by remember {
                                    Injekt.get<UiPreferences>().mod69FloatingNavBar()
                                }.collectAsState()
                                val mod69Height by remember {
                                    Injekt.get<UiPreferences>().mod69NavBarHeight()
                                }.collectAsState()
                                val mod69BarShape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
                                val mod69Black = LocalMod69PureBlack.current
                                NavigationBar(
                                    containerColor = when {
                                        !mod69Floating -> NavigationBarDefaults.containerColor
                                        mod69Black -> Color.Black
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .then(
                                            if (mod69Floating) {
                                                Modifier
                                                    .navigationBarsPadding()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                                    .shadow(8.dp, mod69BarShape)
                                                    .then(mod69OutlineOnBlack()?.let { Modifier.border(it, mod69BarShape) } ?: Modifier)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .then(
                                            if (mod69Height > 0) {
                                                // the normal bar also holds the phone's navigation area
                                                val insets = if (mod69Floating) {
                                                    0.dp
                                                } else {
                                                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                                                }
                                                Modifier.height(mod69Height.dp + insets)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    tonalElevation = if (mod69Floating) 6.dp else NavigationBarDefaults.Elevation,
                                    windowInsets = if (mod69Floating) WindowInsets(0) else NavigationBarDefaults.windowInsets,
                                ) {
                                    // KMK <--
                                    TABS
                                        // SY -->
                                        .fastFilter { it.isEnabled() }
                                        // SY <--
                                        .fastForEach {
                                            NavigationBarItem(it/* SY --> */, alwaysShowLabel/* SY <-- */)
                                        }
                                }
                            }
                        }
                    },
                    contentWindowInsets = WindowInsets(0),
                ) { contentPadding ->
                    // KMK --> 69 mod U2: the page runs on under a floating bar
                    val mod69Floats by remember { Injekt.get<UiPreferences>().mod69FloatingNavBar() }.collectAsState()
                    val mod69BarHeight = if (mod69Floats) contentPadding.calculateBottomPadding() else 0.dp
                    val mod69Direction = LocalLayoutDirection.current
                    CompositionLocalProvider(LocalMod69FloatingBar provides mod69BarHeight) {
                        Box(
                            modifier = Modifier
                                .padding(
                                    start = contentPadding.calculateStartPadding(mod69Direction),
                                    top = contentPadding.calculateTopPadding(),
                                    end = contentPadding.calculateEndPadding(mod69Direction),
                                    bottom = contentPadding.calculateBottomPadding() - mod69BarHeight,
                                )
                                // KMK <--
                                .consumeWindowInsets(contentPadding),
                        ) {
                            AnimatedContent(
                                targetState = tabNavigator.current,
                                transitionSpec = {
                                    materialFadeThroughIn(initialScale = 1f, durationMillis = TabFadeDuration) togetherWith
                                        materialFadeThroughOut(durationMillis = TabFadeDuration)
                                },
                                label = "tabContent",
                                contentKey = { it.key },
                            ) {
                                tabNavigator.saveableState(key = "currentTab", it) {
                                    it.Content()
                                }
                            }
                        }
                    }
                }
            }

            val goToLibraryTab = { tabNavigator.current = LibraryTab }

            // KMK -->
            BackHandler(
                enabled = mod69BackToStart && tabNavigator.current != mod69StartTab,
                onBack = { tabNavigator.current = mod69StartTab },
            )
            LaunchedEffect(tabNavigator.current) {
                mod69Prefs.mod69LastScreen().set(
                    when (tabNavigator.current) {
                        UpdatesTab -> "updates"
                        HistoryTab -> "history"
                        BrowseTab -> "browse"
                        MoreTab -> "more"
                        else -> "library"
                    },
                )
            }
            // KMK <--

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        goToLibraryTab()
                        LibraryTab.search(it)
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest {
                        tabNavigator.current = when (it) {
                            is Tab.Library -> LibraryTab
                            Tab.Updates -> UpdatesTab
                            Tab.History -> HistoryTab
                            is Tab.Browse -> {
                                if (it.toExtensions) {
                                    BrowseTab.showExtension()
                                }
                                BrowseTab
                            }
                            is Tab.More -> MoreTab
                        }

                        if (it is Tab.Library && it.mangaIdToOpen != null) {
                            navigator.push(MangaScreen(it.mangaIdToOpen))
                        }
                        if (it is Tab.More) {
                            if (it.toDownloads) {
                                navigator.push(DownloadQueueScreen)
                                // KMK -->
                            } else if (it.toLibraryUpdateErrors) {
                                navigator.push(LibraryUpdateErrorScreen())
                            } else if (it.toMangadexSettings) {
                                navigator.push(SettingsScreen(SettingsScreen.Destination.Mangadex))
                                // KMK <--
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RowScope.NavigationBarItem(
        tab: eu.kanade.presentation.util.Tab,
        // SY -->
        alwaysShowLabel: Boolean,
        // SY <--
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        // KMK -->
        val mod69Tick = rememberMod69Tick()
        val mod69Hold = rememberMod69TabHold(tab)
        // KMK <--
        ShortNavigationBarItem(
            // KMK -->
            modifier = Modifier.weight(1f).mod69OnHold(mod69Hold),
            // KMK <--
            selected = selected,
            onClick = {
                // KMK -->
                mod69Tick()
                // KMK <--
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = if (alwaysShowLabel || selected) {
                {
                    Text(
                        text = tab.options.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                null
            },
        )
    }

    @Composable
    fun NavigationRailItem(
        tab: eu.kanade.presentation.util.Tab,
        // SY -->
        alwaysShowLabel: Boolean,
        // SY <--
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        // KMK -->
        val mod69Tick = rememberMod69Tick()
        val mod69Hold = rememberMod69TabHold(tab)
        // KMK <--
        NavigationRailItem(
            // KMK -->
            modifier = Modifier.mod69OnHold(mod69Hold),
            // KMK <--
            selected = selected,
            onClick = {
                // KMK -->
                mod69Tick()
                // KMK <--
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = {
                Text(
                    text = tab.options.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = /* SY --> */alwaysShowLabel, /* SY <-- */
        )
    }

    // KMK --> 69 mod CMP-UI-7: hold a tab for a shortcut
    @Composable
    private fun rememberMod69TabHold(tab: eu.kanade.presentation.util.Tab): () -> Unit {
        val navigator = LocalNavigator.currentOrThrow
        val tabNavigator = LocalTabNavigator.current
        val context = androidx.compose.ui.platform.LocalContext.current
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        val name = when (tab) {
            UpdatesTab -> "updates"
            HistoryTab -> "history"
            BrowseTab -> "browse"
            MoreTab -> "more"
            else -> "library"
        }
        return {
            val action = Injekt.get<UiPreferences>().mod69TabHold(name).get()
            if (action != "none") {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            }
            when (action) {
                "resume" -> scope.launch {
                    val chapter = withIOContext {
                        Injekt.get<GetNextChapters>().await(onlyUnread = false).firstOrNull()
                    }
                    if (chapter == null) {
                        context.toast(MR.strings.no_next_chapter)
                    } else {
                        context.startActivity(ReaderActivity.newIntent(context, chapter.mangaId, chapter.id))
                    }
                }
                "downloads" -> navigator.push(DownloadQueueScreen)
                "search" -> navigator.push(GlobalSearchScreen())
                "extensions" -> {
                    BrowseTab.showExtension()
                    tabNavigator.current = BrowseTab
                }
                "update" -> {
                    val started = LibraryUpdateJob.startNow(context)
                    context.toast(if (started) MR.strings.updating_library else MR.strings.update_already_running)
                }
                "settings" -> navigator.push(SettingsScreen())
                "stats" -> navigator.push(StatsScreen())
                "incognito" -> {
                    val incognito = Injekt.get<BasePreferences>().incognitoMode
                    incognito.set(!incognito.get())
                }
            }
        }
    }
    // KMK <--

    @Composable
    private fun NavigationIconItem(tab: eu.kanade.presentation.util.Tab) {
        BadgedBox(
            badge = {
                when {
                    tab is UpdatesTab -> {
                        val count by produceState(initialValue = 0) {
                            val pref = Injekt.get<LibraryPreferences>()
                            combine(
                                pref.newShowUpdatesCount.changes(),
                                pref.newUpdatesCount.changes(),
                            ) { show, count -> if (show) count else 0 }
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.notification_chapters_generic,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                    BrowseTab::class.isInstance(tab) -> {
                        val count by produceState(initialValue = 0) {
                            Injekt.get<SourcePreferences>().extensionUpdatesCount.changes()
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.update_check_notification_ext_updates,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                }
            },
        ) {
            Icon(
                painter = tab.options.icon!!,
                contentDescription = tab.options.title,
            )
        }
    }

    suspend fun search(query: String) {
        librarySearchEvent.send(query)
    }

    suspend fun openTab(tab: Tab) {
        openTabEvent.send(tab)
    }

    suspend fun showBottomNav(show: Boolean) {
        showBottomNavEvent.send(show)
    }

    sealed interface Tab {
        data class Library(val mangaIdToOpen: Long? = null) : Tab
        data object Updates : Tab
        data object History : Tab
        data class Browse(val toExtensions: Boolean = false) : Tab
        data class More(
            val toDownloads: Boolean,
            // KMK -->
            val toLibraryUpdateErrors: Boolean = false,
            val toMangadexSettings: Boolean = false,
            // KMK <--
        ) : Tab
    }
}
