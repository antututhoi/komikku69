package eu.kanade.presentation.more

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.widget.Mod69QuickTile
import eu.kanade.presentation.more.settings.widget.Mod69SoftSettingsRow
import eu.kanade.presentation.more.settings.widget.mod69IsSoftLook
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.more.DownloadQueueState
import eu.kanade.tachiyomi.util.system.openInBrowser
import exh.pref.DelegateSourcePreferences
import exh.source.ExhPreferences
import tachiyomi.core.common.Constants
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TextButton
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun MoreScreen(
    downloadQueueStateProvider: () -> DownloadQueueState,
    downloadedOnly: Boolean,
    onDownloadedOnlyChange: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoModeChange: (Boolean) -> Unit,
    // SY -->
    showNavUpdates: Boolean,
    showNavHistory: Boolean,
    // SY <--
    onClickDownloadQueue: () -> Unit,
    onClickCategories: () -> Unit,
    onClickStats: () -> Unit,
    onClickDataAndStorage: () -> Unit,
    onClickSettings: () -> Unit,
    onClickAbout: () -> Unit,
    onClickBatchAdd: () -> Unit,
    onClickUpdates: () -> Unit,
    onClickHistory: () -> Unit,
    // KMK -->
    onClickLibraryUpdateErrors: () -> Unit,
    // KMK <--
) {
    val uriHandler = LocalUriHandler.current
    // SY -->
    val exhPreferences = remember { Injekt.get<ExhPreferences>() }
    val delegateSourcePreferences = remember { Injekt.get<DelegateSourcePreferences>() }
    // SY <--

    // KMK -->
    val hasBatchAdd = exhPreferences.isHentaiEnabled.get() || delegateSourcePreferences.delegateSources.get()
    // KMK <--

    Scaffold { contentPadding ->
        ScrollbarLazyColumn(
            // KMK --> 69 mod: the list ends below the clock instead of running through it
            modifier = Modifier.padding(top = contentPadding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            // KMK <--
        ) {
            item {
                LogoHeader()
                // KMK -->
                Spacer(Modifier.height(12.dp))
                // KMK <--
            }
            // KMK -->
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp).height(IntrinsicSize.Min),
                ) {
                    Mod69QuickTile(
                        title = stringResource(MR.strings.label_downloaded_only),
                        icon = rememberVectorPainter(Icons.Outlined.CloudOff),
                        isOn = downloadedOnly,
                        onChange = onDownloadedOnlyChange,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    Mod69QuickTile(
                        title = stringResource(MR.strings.pref_incognito_mode),
                        icon = rememberAnimatedVectorPainter(
                            AnimatedImageVector.animatedVectorResource(R.drawable.anim_incognito),
                            incognitoMode,
                        ),
                        isOn = incognitoMode,
                        onChange = onIncognitoModeChange,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            // KMK <--

            item { Spacer(Modifier.height(16.dp)) }

            // SY -->
            if (!showNavUpdates) {
                item {
                    Mod69MoreRow(
                        index = 0,
                        isFirst = true,
                        isLast = false,
                        title = stringResource(MR.strings.label_recent_updates),
                        icon = Icons.Outlined.NewReleases,
                        onClick = onClickUpdates,
                    )
                }
            }
            if (!showNavHistory) {
                item {
                    Mod69MoreRow(
                        index = 1,
                        isFirst = showNavUpdates,
                        isLast = false,
                        title = stringResource(MR.strings.label_recent_manga),
                        icon = Icons.Outlined.History,
                        onClick = onClickHistory,
                    )
                }
            }
            // SY <--

            item {
                val downloadQueueState = downloadQueueStateProvider()
                Mod69MoreRow(
                    index = 2,
                    isFirst = showNavUpdates && showNavHistory,
                    isLast = false,
                    title = stringResource(MR.strings.label_download_queue),
                    subtitle = when (downloadQueueState) {
                        DownloadQueueState.Stopped -> null
                        is DownloadQueueState.Paused -> {
                            val pending = downloadQueueState.pending
                            if (pending == 0) {
                                stringResource(MR.strings.paused)
                            } else {
                                "${stringResource(MR.strings.paused)} • ${
                                    pluralStringResource(
                                        MR.plurals.download_queue_summary,
                                        count = pending,
                                        pending,
                                    )
                                }"
                            }
                        }
                        is DownloadQueueState.Downloading -> {
                            val pending = downloadQueueState.pending
                            pluralStringResource(MR.plurals.download_queue_summary, count = pending, pending)
                        }
                    },
                    icon = Icons.Outlined.GetApp,
                    onClick = onClickDownloadQueue,
                )
            }
            item {
                Mod69MoreRow(
                    index = 3,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(MR.strings.categories),
                    icon = Icons.AutoMirrored.Outlined.Label,
                    onClick = onClickCategories,
                )
            }
            item {
                Mod69MoreRow(
                    index = 4,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(MR.strings.label_stats),
                    icon = Icons.Outlined.QueryStats,
                    onClick = onClickStats,
                )
            }
            // KMK --> 69 mod O2
            item {
                val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
                Mod69MoreRow(
                    index = 5,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(KMR.strings.mod69_anime),
                    icon = Icons.Outlined.Movie,
                    onClick = {
                        navigator?.push(eu.kanade.tachiyomi.ui.mod69.anime.Mod69AnimeHomeScreen())
                    },
                )
            }
            // KMK <--
            // KMK --> 69 mod O1
            item {
                val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
                Mod69MoreRow(
                    index = 6,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(KMR.strings.mod69_novels),
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    onClick = {
                        navigator?.push(eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelLibraryScreen())
                    },
                )
            }
            item {
                val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
                Mod69MoreRow(
                    index = 7,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(KMR.strings.mod69_dict_title),
                    icon = Icons.Outlined.School,
                    onClick = {
                        navigator?.push(eu.kanade.tachiyomi.ui.mod69.dict.Mod69DictionaryScreen())
                    },
                )
            }
            // KMK <--
            // KMK -->
            item {
                Mod69MoreRow(
                    index = 8,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(KMR.strings.option_label_library_update_errors),
                    icon = Icons.Outlined.NewReleases,
                    onClick = onClickLibraryUpdateErrors,
                )
            }
            // KMK <--
            item {
                Mod69MoreRow(
                    index = 9,
                    isFirst = false,
                    isLast = !hasBatchAdd,
                    title = stringResource(MR.strings.label_data_storage),
                    icon = Icons.Outlined.Storage,
                    onClick = onClickDataAndStorage,
                )
            }
            // SY -->
            // KMK -->
            if (hasBatchAdd) {
                // KMK <--
                item {
                    Mod69MoreRow(
                        index = 10,
                        isFirst = false,
                        isLast = true,
                        title = stringResource(SYMR.strings.eh_batch_add),
                        icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
                        onClick = onClickBatchAdd,
                    )
                }
            }
            // SY <--

            item { Spacer(Modifier.height(16.dp)) }

            item {
                Mod69MoreRow(
                    index = 11,
                    isFirst = true,
                    isLast = false,
                    title = stringResource(MR.strings.label_settings),
                    icon = Icons.Outlined.Settings,
                    onClick = onClickSettings,
                )
            }
            item {
                Mod69MoreRow(
                    index = 12,
                    isFirst = false,
                    isLast = false,
                    title = stringResource(MR.strings.pref_category_about),
                    icon = Icons.Outlined.Info,
                    onClick = onClickAbout,
                )
            }
            item {
                Mod69MoreRow(
                    index = 13,
                    isFirst = false,
                    isLast = true,
                    title = stringResource(MR.strings.label_help),
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    onClick = { uriHandler.openUri(Constants.URL_HELP) },
                )
            }
            // KMK -->
            item { Spacer(Modifier.height(16.dp)) }
            // KMK <--
            // KMK -->
            item {
                Sponsor()
            }
            // KMK <--
        }
    }
}

// KMK -->
@Composable
private fun Mod69MoreRow(
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
) = Mod69SoftSettingsRow(
    index = index,
    title = title,
    subtitle = subtitle,
    icon = icon,
    isFirst = isFirst,
    isLast = isLast,
    isColourful = mod69IsSoftLook(),
    onClick = onClick,
)

@Composable
fun Sponsor() {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = MaterialTheme.padding.medium),
        horizontalArrangement = Arrangement.Center,
    ) {
        TextButton(
            onClick = { context.openInBrowser(Constants.SPONSOR) },
            modifier = Modifier
                .border(
                    width = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.small,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = stringResource(KMR.strings.sponsor_me),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(KMR.strings.sponsor_me),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SponsorPreview() {
    TachiyomiPreviewTheme {
        Surface(
            modifier = Modifier
                .fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 0.dp,
        ) {
            Sponsor()
        }
    }
}
// KMK <--
