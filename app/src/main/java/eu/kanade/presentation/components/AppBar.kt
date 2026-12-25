package eu.kanade.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.mod69Fill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clearFocusOnSoftKeyboardHide
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.runOnEnterKeyPressed
import tachiyomi.presentation.core.util.secondaryItemAlpha
import tachiyomi.presentation.core.util.showSoftKeyboard
import uy.kohesive.injekt.api.get

const val SEARCH_DEBOUNCE_MILLIS = 250L

@Composable
fun AppBar(
    title: String?,

    modifier: Modifier = Modifier,
    backgroundColor: Color? = null,
    // Text
    subtitle: String? = null,
    // Up button
    navigateUp: (() -> Unit)? = null,
    navigationIcon: ImageVector? = null,
    // Menu
    actions: @Composable RowScope.() -> Unit = {},
    // Action mode
    actionModeCounter: Int = 0,
    onCancelActionMode: () -> Unit = {},
    actionModeActions: @Composable RowScope.() -> Unit = {},

    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val isActionMode by remember(actionModeCounter) {
        derivedStateOf { actionModeCounter > 0 }
    }

    AppBar(
        modifier = modifier,
        backgroundColor = backgroundColor,
        titleContent = {
            if (isActionMode) {
                AppBarTitle(actionModeCounter.toString())
            } else {
                AppBarTitle(title, subtitle = subtitle)
            }
        },
        navigateUp = navigateUp,
        navigationIcon = navigationIcon,
        actions = {
            if (isActionMode) {
                actionModeActions()
            } else {
                actions()
            }
        },
        isActionMode = isActionMode,
        onCancelActionMode = onCancelActionMode,
        scrollBehavior = scrollBehavior,
    )
}

@Composable
fun AppBar(
    // Title
    titleContent: @Composable () -> Unit,

    modifier: Modifier = Modifier,
    backgroundColor: Color? = null,
    // Up button
    navigateUp: (() -> Unit)? = null,
    navigationIcon: ImageVector? = null,
    // Menu
    actions: @Composable RowScope.() -> Unit = {},
    // Action mode
    isActionMode: Boolean = false,
    onCancelActionMode: () -> Unit = {},

    // KMK -->
    goHome: (() -> Boolean?)? = null,
    // KMK <--

    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    // KMK --> 69 mod U8: taller title bar
    val mod69Large by remember {
        uy.kohesive.injekt.Injekt.get<eu.kanade.domain.ui.UiPreferences>().mod69LargeTopBar()
    }.collectAsState()
    // KMK <--
    Column(
        modifier = modifier,
    ) {
        val navIcon: @Composable () -> Unit = {
            if (isActionMode) {
                IconButton(onClick = onCancelActionMode) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(MR.strings.action_cancel),
                    )
                }
            } else {
                // KMK -->
                Row {
                    // KMK <--
                    navigateUp?.let {
                        IconButton(onClick = it) {
                            UpIcon(navigationIcon = navigationIcon)
                        }
                    }
                    // KMK -->
                    goHome?.let {
                        IconButton(onClick = { it.invoke() }) {
                            UpIcon(navigationIcon = Icons.Filled.Home)
                        }
                    }
                    // KMK <--
                }
            }
        }
        // KMK --> 69 mod U1: see-through bar with the frosted look
        val mod69Alpha = tachiyomi.presentation.core.components.material.mod69FrostedAlpha(
            tachiyomi.presentation.core.components.material.LocalMod69Frosted.current,
        )
        val mod69Container = (
            backgroundColor ?: MaterialTheme.colorScheme.surfaceColorAtElevation(
                elevation = if (isActionMode) 3.dp else 0.dp,
            )
            ).let { if (mod69Alpha < 1f) it.copy(alpha = mod69Alpha) else it }
        val colors = TopAppBarDefaults.topAppBarColors(
            containerColor = mod69Container,
        ).let {
            if (mod69Alpha < 1f) it.copy(scrolledContainerColor = mod69Container) else it
        }
        // KMK <--
        // KMK -->
        if (mod69Large && !isActionMode) {
            androidx.compose.material3.MediumTopAppBar(
                navigationIcon = navIcon,
                title = titleContent,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
            return@Column
        }
        // KMK <--
        TopAppBar(
            navigationIcon = navIcon,
            title = titleContent,
            actions = actions,
            colors = colors,
            scrollBehavior = scrollBehavior,
        )
    }
}

@Composable
fun AppBarTitle(
    title: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(modifier = modifier) {
        title?.let {
            Text(
                text = it,
                // KMK -->
                fontWeight = FontWeight.SemiBold,
                // KMK <--
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(
                    repeatDelayMillis = 2_000,
                ),
            )
        }
    }
}

@Composable
fun AppBarActions(
    actions: ImmutableList<AppBar.AppBarAction>,
) {
    var showMenu by remember { mutableStateOf(false) }

    actions.filterIsInstance<AppBar.Action>().map {
        TooltipBox(
            positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
                PlainTooltip {
                    Text(it.title)
                }
            },
            state = rememberTooltipState(),
            focusable = false,
        ) {
            IconButton(
                onClick = it.onClick,
                enabled = it.enabled,
            ) {
                Icon(
                    imageVector = it.icon,
                    tint = it.iconTint ?: LocalContentColor.current,
                    contentDescription = it.title,
                )
            }
        }
    }

    // KMK -->
    actions.filterIsInstance<AppBar.ActionCompose>().map {
        TooltipBox(
            positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
                PlainTooltip {
                    Text(it.title)
                }
            },
            state = rememberTooltipState(),
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                it.content()
            }
        }
    }
    // KMK <--

    val overflowActions = actions.filterIsInstance<AppBar.OverflowAction>()
    if (overflowActions.isNotEmpty()) {
        // KMK --> 69 mod: the menu hangs on its own button, so it never touches the edge of the screen
        Box {
            TooltipBox(
                positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = {
                    PlainTooltip {
                        Text(stringResource(MR.strings.action_menu_overflow_description))
                    }
                },
                state = rememberTooltipState(),
                focusable = false,
            ) {
                IconButton(
                    onClick = { showMenu = !showMenu },
                ) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = stringResource(MR.strings.action_menu_overflow_description),
                    )
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                // KMK -->
                offset = DpOffset((-4).dp, (-56).dp),
                // KMK <--
            ) {
                overflowActions.map {
                    DropdownMenuItem(
                        onClick = {
                            it.onClick()
                            showMenu = false
                        },
                        // long names run over several lines: keep them apart
                        text = {
                            Text(it.title, fontWeight = FontWeight.Normal, modifier = Modifier.padding(vertical = 8.dp))
                        },
                    )
                }
            }
        }
        // KMK <--
    }
}

/**
 * @param searchEnabled Set to false if you don't want to show search action.
 * @param searchQuery If null, use normal toolbar.
 * @param placeholderText If null, [MR.strings.action_search_hint] is used.
 */
@Composable
fun SearchToolbar(
    searchQuery: String?,
    onChangeSearchQuery: (String?) -> Unit,
    modifier: Modifier = Modifier,
    titleContent: @Composable () -> Unit = {},
    navigateUp: (() -> Unit)? = null,
    searchEnabled: Boolean = true,
    placeholderText: String? = null,
    onSearch: (String) -> Unit = {},
    onClickCloseSearch: () -> Unit = { onChangeSearchQuery(null) },
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val focusRequester = remember { FocusRequester() }
    // KMK -->
    // Komikku's helper also ignores late echoes of what this field sent, so a screen model catching up
    // late can't overwrite what the user typed in the meantime (see SearchTextFieldState.kt)
    val searchFieldState = rememberSearchTextFieldState(
        query = searchQuery,
        onQueryChange = onChangeSearchQuery,
    )
    // KMK <--

    AppBar(
        modifier = modifier,
        titleContent = {
            if (searchQuery == null) return@AppBar titleContent()

            val keyboardController = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            // KMK -->
            val inputModeManager = LocalInputModeManager.current
            // KMK <--

            val searchAndClearFocus: () -> Unit = f@{
                val query = searchFieldState.text.toString()
                if (query.isBlank()) return@f
                // KMK -->
                // Make sure the latest text reached the caller before searching (the text collector
                // may send the same value again, which is harmless)
                if (query != searchQuery) onChangeSearchQuery(query)
                // KMK <--
                onSearch(query)
                // KMK --> 69 mod SR-3
                Mod69RecentSearches.add(query)
                // KMK <--
                focusManager.clearFocus()
                keyboardController?.hide()
                // KMK -->
                // Only a hardware Enter (keyboard input mode) leaves focus on the back button after clearFocus,
                // which moveFocus avoids. In touch mode nothing is focused, so Next lands on this field and
                // re-opens the soft keyboard.
                if (inputModeManager.inputMode == InputMode.Keyboard) {
                    // KMK <--
                    focusManager.moveFocus(FocusDirection.Next)
                    // KMK -->
                }
                // KMK <--
            }

            BasicTextField(
                state = searchFieldState,
                modifier = Modifier
                    .fillMaxWidth()
                    // KMK -->
                    .height(48.dp)
                    .clip(CircleShape)
                    .mod69Fill(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    // KMK <--
                    .focusRequester(focusRequester)
                    .runOnEnterKeyPressed(action = searchAndClearFocus)
                    .showSoftKeyboard(remember { searchQuery.isEmpty() })
                    .clearFocusOnSoftKeyboardHide(),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Normal,
                    fontSize = 18.sp,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { searchAndClearFocus() },
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                interactionSource = interactionSource,
                decorator = TextFieldDefaults.decorator(
                    state = searchFieldState,
                    enabled = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    outputTransformation = null,
                    interactionSource = interactionSource,
                    placeholder = {
                        Text(
                            modifier = Modifier.secondaryItemAlpha(),
                            text = (placeholderText ?: stringResource(MR.strings.action_search_hint)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                        )
                    },
                    container = {},
                    // KMK -->
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    // KMK <--
                ),
            )
            // KMK --> 69 mod SR-3: your last searches under the empty search box
            val mod69Focused by interactionSource.collectIsFocusedAsState()
            val mod69Recent by Mod69RecentSearches.listState()
            androidx.compose.material3.DropdownMenu(
                expanded = mod69Focused && searchFieldState.text.isEmpty() && mod69Recent.isNotEmpty(),
                onDismissRequest = {},
                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
            ) {
                mod69Recent.forEach { recent ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(recent, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                        onClick = {
                            searchFieldState.setTextAndPlaceCursorAtEnd(recent)
                            onChangeSearchQuery(recent)
                            onSearch(recent)
                            Mod69RecentSearches.add(recent)
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                    )
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(tachiyomi.i18n.kmk.KMR.strings.mod69_clear_recent_searches)) },
                    onClick = { Mod69RecentSearches.clear() },
                )
            }
            // KMK <--
        },
        navigateUp = if (searchQuery == null) navigateUp else onClickCloseSearch,
        actions = {
            key("search") {
                // KMK -->
                // val onClick = { onChangeSearchQuery("") }
                val onClick = {
                    // Clear the field right away instead of waiting for the query to come back
                    searchFieldState.clearText()
                    onChangeSearchQuery("")
                }
                // KMK <--

                if (!searchEnabled) {
                    // Don't show search action
                } else if (searchQuery == null) {
                    TooltipBox(
                        positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = {
                            PlainTooltip {
                                Text(stringResource(MR.strings.action_search))
                            }
                        },
                        state = rememberTooltipState(),
                        focusable = false,
                    ) {
                        IconButton(
                            onClick = onClick,
                        ) {
                            Icon(
                                Icons.Outlined.Search,
                                contentDescription = stringResource(MR.strings.action_search),
                            )
                        }
                    }
                    // KMK -->
                    // } else if (searchQuery.isNotEmpty()) {
                } else if (searchFieldState.text.isNotEmpty()) {
                    // KMK <--
                    TooltipBox(
                        positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = {
                            PlainTooltip {
                                Text(stringResource(MR.strings.action_reset))
                            }
                        },
                        state = rememberTooltipState(),
                        focusable = false,
                    ) {
                        IconButton(
                            onClick = {
                                searchFieldState.clearText()
                                onClick()
                                focusRequester.requestFocus()
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(MR.strings.action_reset),
                            )
                        }
                    }
                }
            }

            key("actions") { actions() }
        },
        isActionMode = false,
        scrollBehavior = scrollBehavior,
    )
}

@Composable
fun UpIcon(
    modifier: Modifier = Modifier,
    navigationIcon: ImageVector? = null,
) {
    val icon = navigationIcon
        ?: Icons.AutoMirrored.Outlined.ArrowBack
    Icon(
        imageVector = icon,
        contentDescription = stringResource(MR.strings.action_bar_up_description),
        modifier = modifier,
    )
}

sealed interface AppBar {
    sealed interface AppBarAction

    data class Action(
        val title: String,
        val icon: ImageVector,
        val iconTint: Color? = null,
        val onClick: () -> Unit,
        val enabled: Boolean = true,
    ) : AppBarAction

    // KMK -->
    data class ActionCompose(
        val title: String,
        val content: @Composable () -> Unit,
    ) : AppBarAction
    // KMK <--

    data class OverflowAction(
        val title: String,
        val onClick: () -> Unit,
    ) : AppBarAction
}

// KMK -->
/** 69 mod SR-3: the last 12 searches typed in any search box (can be turned off in Settings → Browse). */
object Mod69RecentSearches {
    private val prefs by lazy { uy.kohesive.injekt.Injekt.get<eu.kanade.domain.ui.UiPreferences>() }

    @Composable
    fun listState(): androidx.compose.runtime.State<List<String>> {
        val on by remember { prefs.mod69RecentSearchesOn() }.collectAsState()
        val raw by remember { prefs.mod69RecentSearches() }.collectAsState()
        return remember(on, raw) {
            mutableStateOf(if (on) raw.split('\n').filter { it.isNotBlank() } else emptyList())
        }
    }

    fun add(query: String) {
        if (!prefs.mod69RecentSearchesOn().get()) return
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        val list = listOf(q) + prefs.mod69RecentSearches().get().split('\n').filter { it.isNotBlank() && it != q }
        prefs.mod69RecentSearches().set(list.take(12).joinToString("\n"))
    }

    fun clear() = prefs.mod69RecentSearches().set("")
}
// KMK <--
