package eu.kanade.presentation.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ReaderPageActionsDialog(
    onDismissRequest: () -> Unit,
    onSetAsCover: (/* SY --> */useExtraPage: Boolean/* SY <-- */) -> Unit,
    onShare: (copyToClipboard: Boolean, /* SY --> */useExtraPage: Boolean/* SY <-- */) -> Unit,
    onSave: (/* SY --> */useExtraPage: Boolean/* SY <-- */) -> Unit,
    // SY -->
    onShareCombined: (copyToClipboard: Boolean) -> Unit,
    onSaveCombined: () -> Unit,
    hasExtraPage: Boolean,
    // SY <--
    // KMK -->
    mod69MangaId: Long = -1L,
    mod69ChapterId: Long = -1L,
    mod69ChapterName: String = "",
    mod69PageIndex: Int = 0,
    onMod69Jump: (chapterId: Long, pageIndex: Int) -> Unit = { _, _ -> },
    onMod69AllPages: () -> Unit = {},
    onMod69AiSharpen: (() -> Unit)? = null,
    onMod69Translate: (() -> Unit)? = null,
    mod69Page: eu.kanade.tachiyomi.ui.reader.model.ReaderPage? = null,
    onMod69HidePage: (() -> Unit)? = null,
    mod69HiddenHere: List<Int> = emptyList(),
    onMod69ShowPage: (Int) -> Unit = {},
    // KMK <--
) {
    // KMK -->
    var showMod69List by remember { mutableStateOf(false) }
    var showMod69Japanese by remember { mutableStateOf(false) }
    var showMod69Hidden by remember { mutableStateOf(false) }
    var mod69Marked by remember {
        mutableStateOf(Mod69PageBookmarks.isBookmarked(mod69MangaId, mod69ChapterId, mod69PageIndex))
    }
    // KMK <--
    var showSetCoverDialog by remember { mutableStateOf(false) }
    // SY -->
    var useExtraPage by remember { mutableStateOf(false) }
    // SY <--

    // KMK --> S5: choose pages to show again
    if (showMod69Hidden) {
        AlertDialog(
            onDismissRequest = { showMod69Hidden = false },
            title = { Text(stringResource(KMR.strings.mod69_hidden_pages_title)) },
            text = {
                Column {
                    mod69HiddenHere.forEach { index ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(
                                stringResource(KMR.strings.mod69_page_n, index + 1),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    onMod69ShowPage(index)
                                    showMod69Hidden = false
                                    onDismissRequest()
                                },
                            ) { Text(stringResource(KMR.strings.mod69_show_again)) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMod69Hidden = false }) { Text(stringResource(MR.strings.action_close)) }
            },
        )
    }
    // KMK <--
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            SYMR.strings.action_set_first_page_cover
                        } else {
                            MR.strings.set_as_cover
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.Photo,
                    onClick = { showSetCoverDialog = true },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            KMR.strings.action_copy_to_clipboard_first_page
                        } else {
                            MR.strings.action_copy_to_clipboard
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.ContentCopy,
                    onClick = {
                        // SY -->
                        onShare(true, false)
                        // SY <--
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            SYMR.strings.action_share_first_page
                        } else {
                            MR.strings.action_share
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.Share,
                    onClick = {
                        // SY -->
                        onShare(false, false)
                        // SY <--
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            SYMR.strings.action_save_first_page
                        } else {
                            MR.strings.action_save
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.Save,
                    onClick = {
                        // SY -->
                        onSave(false)
                        // SY <--
                        onDismissRequest()
                    },
                )
            }
            // KMK --> 69 mod R17: bookmark this page, see the page bookmarks of this entry
            if (mod69MangaId > 0) {
                // four in a line at most, so the names stay readable
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    maxItemsInEachRow = 4,
                ) {
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(
                            if (mod69Marked) KMR.strings.mod69_unbookmark_page else KMR.strings.mod69_bookmark_page,
                        ),
                        icon = Icons.Outlined.Bookmark,
                        onClick = {
                            mod69Marked = Mod69PageBookmarks.toggle(
                                Mod69PageBookmarks.Item(mod69MangaId, mod69ChapterId, mod69PageIndex, mod69ChapterName),
                            )
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(KMR.strings.mod69_page_bookmarks),
                        icon = Icons.Outlined.Bookmarks,
                        onClick = { showMod69List = true },
                    )
                    // R4: translate
                    if (onMod69Translate != null) {
                        ActionButton(
                            modifier = Modifier.weight(1f),
                            title = stringResource(KMR.strings.mod69_translate_page),
                            icon = Icons.Outlined.Translate,
                            onClick = {
                                onMod69Translate()
                                onDismissRequest()
                            },
                        )
                    }
                    // O3: Japanese words
                    if (mod69Page != null) {
                        ActionButton(
                            modifier = Modifier.weight(1f),
                            title = stringResource(KMR.strings.mod69_jp_title),
                            icon = Icons.Outlined.School,
                            onClick = { showMod69Japanese = true },
                        )
                    }
                    // R3: AI sharpening
                    if (onMod69AiSharpen != null) {
                        ActionButton(
                            modifier = Modifier.weight(1f),
                            title = stringResource(KMR.strings.mod69_ai_sharpen),
                            icon = Icons.Outlined.AutoFixHigh,
                            onClick = {
                                onMod69AiSharpen()
                                onDismissRequest()
                            },
                        )
                    }
                    // R18: picture grid of all pages
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(KMR.strings.mod69_all_pages),
                        icon = Icons.Outlined.GridView,
                        onClick = {
                            onMod69AllPages()
                            onDismissRequest()
                        },
                    )
                    // S5: hide this page for good / bring hidden pages back
                    if (onMod69HidePage != null) {
                        ActionButton(
                            modifier = Modifier.weight(1f),
                            title = stringResource(KMR.strings.mod69_hide_page),
                            icon = Icons.Outlined.VisibilityOff,
                            onClick = {
                                onMod69HidePage()
                                onDismissRequest()
                            },
                        )
                        if (mod69HiddenHere.isNotEmpty()) {
                            ActionButton(
                                modifier = Modifier.weight(1f),
                                title = stringResource(KMR.strings.mod69_hidden_pages_n, mod69HiddenHere.size),
                                icon = Icons.Outlined.Visibility,
                                onClick = { showMod69Hidden = true },
                            )
                        }
                    }
                }
            }
            // KMK <--
            if (hasExtraPage) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_set_second_page_cover),
                        icon = Icons.Outlined.Photo,
                        onClick = {
                            showSetCoverDialog = true
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(KMR.strings.action_copy_to_clipboard_second_page),
                        icon = Icons.Outlined.ContentCopy,
                        onClick = {
                            onShare(true, true)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_share_second_page),
                        icon = Icons.Outlined.Share,
                        onClick = {
                            onShare(false, true)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_save_second_page),
                        icon = Icons.Outlined.Save,
                        onClick = {
                            onSave(true)
                            onDismissRequest()
                        },
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(KMR.strings.action_copy_to_clipboard_combined_page),
                        icon = Icons.Outlined.ContentCopy,
                        onClick = {
                            onShareCombined(true)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_share_combined_page),
                        icon = Icons.Outlined.Share,
                        onClick = {
                            onShareCombined(false)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_save_combined_page),
                        icon = Icons.Outlined.Save,
                        onClick = {
                            onSaveCombined()
                            onDismissRequest()
                        },
                    )
                }
            }
        }
    }

    // KMK -->
    if (showMod69Japanese && mod69Page != null) {
        Mod69JapaneseDialog(page = mod69Page, onDismissRequest = {
            showMod69Japanese = false
            onDismissRequest()
        })
    }
    if (showMod69List) {
        val items = remember { Mod69PageBookmarks.forManga(mod69MangaId) }
        AlertDialog(
            onDismissRequest = { showMod69List = false },
            title = { Text(stringResource(KMR.strings.mod69_page_bookmarks)) },
            text = {
                if (items.isEmpty()) {
                    Text(stringResource(KMR.strings.mod69_no_page_bookmarks))
                } else {
                    Column {
                        items.forEach { item ->
                            TextButton(
                                onClick = {
                                    showMod69List = false
                                    onMod69Jump(item.chapterId, item.pageIndex)
                                    onDismissRequest()
                                },
                            ) {
                                Text("${item.chapterName} - ${item.pageIndex + 1}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMod69List = false }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
    // KMK <--

    if (showSetCoverDialog) {
        SetCoverDialog(
            onConfirm = {
                // SY -->
                onSetAsCover(useExtraPage)
                showSetCoverDialog = false
                useExtraPage = false
                // SY <--
            },
            onDismiss = { showSetCoverDialog = false },
        )
    }
}

@Composable
private fun SetCoverDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        text = {
            Text(stringResource(MR.strings.confirm_set_image_as_cover))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
        onDismissRequest = onDismiss,
    )
}
