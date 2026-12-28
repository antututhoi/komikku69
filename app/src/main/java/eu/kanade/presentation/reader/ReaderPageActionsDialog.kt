package eu.kanade.presentation.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.kanade.presentation.components.AdaptiveSheet
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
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
    onMod69Japanese: (() -> Unit)? = null,
    onMod69HidePage: (() -> Unit)? = null,
    onMod69HidePicture: (() -> Unit)? = null,
    mod69HiddenHere: List<Int> = emptyList(),
    onMod69ShowPage: (Int) -> Unit = {},
    // KMK <--
) {
    // KMK -->
    var showMod69List by remember { mutableStateOf(false) }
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
    // KMK --> 69 mod: the whole menu in the newer look; with two pages side by side you first choose which one
    // 0 = first page, 1 = second page, 2 = both joined
    var mod69Page by remember { mutableIntStateOf(0) }

    fun mod69Do(action: () -> Unit): () -> Unit = {
        action()
        onDismissRequest()
    }
    val mod69Items = buildList {
        if (mod69MangaId > 0) {
            add(
                Mod69PageMenuItem(
                    label = stringResource(if (mod69Marked) KMR.strings.mod69_unbookmark_page else KMR.strings.mod69_bookmark_page),
                    icon = if (mod69Marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    kind = if (mod69Marked) Mod69PageMenuItem.Kind.ON else Mod69PageMenuItem.Kind.NORMAL,
                ) {
                    mod69Marked = Mod69PageBookmarks.toggle(
                        Mod69PageBookmarks.Item(mod69MangaId, mod69ChapterId, mod69PageIndex, mod69ChapterName),
                    )
                },
            )
            add(
                Mod69PageMenuItem(stringResource(KMR.strings.mod69_page_bookmarks), Icons.Rounded.Bookmarks) {
                    showMod69List = true
                },
            )
        }
        val tool = Mod69PageMenuItem.Kind.TOOL
        onMod69Translate?.let {
            add(Mod69PageMenuItem(stringResource(KMR.strings.mod69_translate_page), Icons.Rounded.Translate, tool, onClick = mod69Do(it)))
        }
        onMod69Japanese?.let {
            add(Mod69PageMenuItem(stringResource(KMR.strings.mod69_jp_title), Icons.Rounded.School, tool, onClick = mod69Do(it)))
        }
        onMod69AiSharpen?.let {
            add(Mod69PageMenuItem(stringResource(KMR.strings.mod69_ai_sharpen), Icons.Rounded.AutoFixHigh, tool, onClick = mod69Do(it)))
        }
        add(
            Mod69PageMenuItem(
                stringResource(KMR.strings.mod69_all_pages),
                Icons.Rounded.GridView,
                onClick = mod69Do(onMod69AllPages),
            ),
        )
        if (onMod69HidePage != null) {
            if (mod69HiddenHere.isNotEmpty()) {
                add(
                    Mod69PageMenuItem(
                        stringResource(KMR.strings.mod69_hidden_pages_n, mod69HiddenHere.size),
                        Icons.Rounded.Visibility,
                    ) { showMod69Hidden = true },
                )
            }
            add(
                Mod69PageMenuItem(
                    stringResource(KMR.strings.mod69_hide_page),
                    Icons.Rounded.VisibilityOff,
                    Mod69PageMenuItem.Kind.REMOVE,
                    onClick = mod69Do(onMod69HidePage),
                ),
            )
            if (onMod69HidePicture != null) {
                add(
                    Mod69PageMenuItem(
                        stringResource(KMR.strings.mod69_hide_picture),
                        Icons.Rounded.VisibilityOff,
                        Mod69PageMenuItem.Kind.REMOVE,
                        onClick = mod69Do(onMod69HidePicture),
                    ),
                )
            }
        }
    }
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Mod69PageMenu(
            title = stringResource(KMR.strings.mod69_page_n, mod69PageIndex + 1),
            subtitle = mod69ChapterName,
            pages = if (hasExtraPage) {
                listOf(
                    stringResource(KMR.strings.mod69_pm_first),
                    stringResource(KMR.strings.mod69_pm_second),
                    stringResource(KMR.strings.mod69_pm_both),
                )
            } else {
                emptyList()
            },
            page = mod69Page,
            onPage = { mod69Page = it },
            quick = listOf(
                Mod69PageMenuItem(
                    stringResource(MR.strings.action_save),
                    Icons.Rounded.Save,
                    onClick = mod69Do { if (mod69Page == 2) onSaveCombined() else onSave(mod69Page == 1) },
                ),
                Mod69PageMenuItem(
                    stringResource(MR.strings.action_share),
                    Icons.Rounded.Share,
                    onClick = mod69Do { if (mod69Page == 2) onShareCombined(false) else onShare(false, mod69Page == 1) },
                ),
                Mod69PageMenuItem(
                    stringResource(KMR.strings.mod69_dict_copy),
                    Icons.Rounded.ContentCopy,
                    onClick = mod69Do { if (mod69Page == 2) onShareCombined(true) else onShare(true, mod69Page == 1) },
                ),
                Mod69PageMenuItem(
                    stringResource(KMR.strings.mod69_pm_cover),
                    Icons.Rounded.Photo,
                    isEnabled = mod69Page != 2,
                ) {
                    useExtraPage = mod69Page == 1
                    showSetCoverDialog = true
                },
            ),
            items = mod69Items,
        )
    }
    // KMK <--

    // KMK -->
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
