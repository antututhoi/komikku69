package eu.kanade.presentation.reader.settings

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.FilterBAndW
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.more.settings.Mod69FoldPart
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import eu.kanade.presentation.reader.Mod69BookmarkPicture
import eu.kanade.presentation.reader.Mod69ColourRow
import eu.kanade.presentation.reader.Mod69PageBookmarks
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsScreenModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonViewer
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.map
import tachiyomi.core.common.preference.toggle
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.core.common.preference.Preference as StoredPreference

// KMK -->
/** 69 mod P1: the first tab of the reader panel. Everything here changes the page behind it at once. */
@Composable
internal fun Mod69QuickPage(
    screenModel: ReaderSettingsScreenModel,
    onFunction: (Mod69ReaderFunction) -> Unit,
) {
    val prefs = screenModel.preferences
    val manga by screenModel.mangaFlow.collectAsState()
    val viewer by screenModel.viewerFlow.collectAsState()
    val strip = viewer is WebtoonViewer

    val readingMode = remember(manga) { ReadingMode.fromPreference(manga?.readingMode?.toInt()) }
    Mod69PictureRow(
        title = MR.strings.pref_category_reading_mode,
        key = "pref_default_reading_mode_key",
        options = ReadingMode.entries.map { it.flagValue to it.stringRes },
        selected = readingMode.flagValue,
        onPick = { screenModel.onChangeReadingMode(ReadingMode.fromPreference(it)) },
    )

    if (!strip) {
        val scale by prefs.imageScaleType.collectAsState()
        Mod69PictureRow(
            title = MR.strings.pref_image_scale_type,
            key = "pref_image_scale_type_key",
            options = ReaderPreferences.ImageScaleType.mapIndexed { index, it -> index + 1 to it },
            selected = scale,
            onPick = prefs.imageScaleType::set,
        )
    } else {
        val fit by prefs.mod69StripFit().collectAsState()
        Mod69PictureRow(
            title = KMR.strings.mod69_strip_fit,
            key = "mod69_strip_fit",
            options = ReaderPreferences.Mod69StripFits,
            selected = fit,
            onPick = prefs.mod69StripFit()::set,
        )
    }

    Mod69FoldPart("quick", KMR.strings.mod69_panel_switches, "switches") {
        val crop = when {
            !strip -> prefs.cropBorders
            readingMode == ReadingMode.CONTINUOUS_VERTICAL -> prefs.cropBordersContinuousVertical
            else -> prefs.cropBordersWebtoon
        }
        Mod69Tiles {
            Mod69SwitchTile(Icons.Outlined.Crop, MR.strings.pref_crop_borders, crop)
            Mod69SwitchTile(Icons.Outlined.FilterBAndW, KMR.strings.mod69_fn_grey, prefs.grayscale)
            Mod69SwitchTile(Icons.Outlined.InvertColors, KMR.strings.mod69_fn_invert, prefs.invertedColors)
            Mod69SwitchTile(Icons.Outlined.Palette, KMR.strings.mod69_fn_colorfilter, prefs.colorFilter)
            Mod69SwitchTile(Icons.Outlined.Fullscreen, KMR.strings.mod69_fn_fullscreen, prefs.fullscreen)
            Mod69SwitchTile(Icons.Outlined.LightMode, MR.strings.pref_keep_screen_on, prefs.keepScreenOn)
            Mod69SwitchTile(Icons.Outlined.Numbers, MR.strings.pref_show_page_number, prefs.showPageNumber)
            Mod69SwitchTile(Icons.Outlined.LinearScale, KMR.strings.mod69_read_line, prefs.mod69ReadLine())
            Mod69SwitchTile(Icons.Outlined.BatteryStd, KMR.strings.mod69_info_bar, prefs.mod69InfoBar())
            Mod69SwitchTile(Icons.Outlined.VolumeUp, MR.strings.pref_read_with_volume_keys, prefs.readWithVolumeKeys)
            if (!strip) {
                Mod69SwitchTile(Icons.Outlined.GridOn, KMR.strings.mod69_fn_panels, prefs.mod69PanelMode())
                Mod69SwitchTile(Icons.Outlined.ViewCarousel, MR.strings.pref_page_transitions, prefs.pageTransitionsPager)
                Mod69SwitchTile(Icons.Outlined.AspectRatio, MR.strings.pref_landscape_zoom, prefs.landscapeZoom)
            }
            Mod69SwitchTile(Icons.Outlined.Brightness6, MR.strings.pref_custom_brightness, prefs.customBrightness)
        }
        val isCropping by crop.collectAsState()
        if (isCropping) {
            val offset by prefs.mod69CropOffset().collectAsState()
            SliderItem(
                value = offset,
                valueRange = 0..10,
                steps = 0,
                valueString = "$offset %",
                label = stringResource(KMR.strings.mod69_crop_offset),
                onChange = { prefs.mod69CropOffset().set(it) },
                pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
        val customBrightness by prefs.customBrightness.collectAsState()
        if (customBrightness) {
            val brightness by prefs.customBrightnessValue.collectAsState()
            SliderItem(
                value = brightness,
                valueRange = -75..100,
                steps = 0,
                label = stringResource(MR.strings.pref_custom_brightness),
                onChange = { prefs.customBrightnessValue.set(it) },
                pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }

    Mod69FoldPart("quick", KMR.strings.mod69_panel_zones, "zones") { QuickZones(prefs) }

    Mod69FoldPart("quick", KMR.strings.mod69_panel_actions, "actions") {
        Mod69Tiles {
            listOf(
                Icons.Outlined.GridView to Mod69ReaderFunction.TOUCH_EDITOR,
                Icons.Outlined.TouchApp to Mod69ReaderFunction.TOUCH_ASSIGN,
                Icons.Outlined.PhotoLibrary to Mod69ReaderFunction.ALL_PAGES,
                Icons.Outlined.FormatListNumbered to Mod69ReaderFunction.CHAPTER_LIST,
                Icons.Outlined.ViewModule to Mod69ReaderFunction.GOTO,
                Icons.Outlined.PlayArrow to Mod69ReaderFunction.AUTOSCROLL,
                Icons.Outlined.AutoAwesome to Mod69ReaderFunction.SHARPEN,
                Icons.Outlined.BookmarkAdd to Mod69ReaderFunction.BOOKMARK_PAGE,
                Icons.Outlined.Refresh to Mod69ReaderFunction.RETRY,
                Icons.Outlined.ZoomIn to Mod69ReaderFunction.MAGNIFIER,
                Icons.Outlined.Rotate90DegreesCw to Mod69ReaderFunction.ROTATE_PAGE,
                Icons.Outlined.Wallpaper to Mod69ReaderFunction.WALLPAPER,
                Icons.Outlined.Tune to Mod69ReaderFunction.PRESETS,
            ).forEach { (icon, function) ->
                Mod69Tile(icon, stringResource(function.titleRes), selected = false) { onFunction(function) }
            }
        }
    }
}

/** The touch zones over the page, and the light on the one you tap. */
@Composable
private fun QuickZones(prefs: ReaderPreferences) {
    val show by prefs.mod69ZonesShow().collectAsState()
    val strength by prefs.mod69ZonesStrength().collectAsState()
    val flash by prefs.mod69ZonesFlash().collectAsState()
    val flashStrength by prefs.mod69ZonesFlashStrength().collectAsState()
    val flashTime by prefs.mod69ZonesFlashTime().collectAsState()
    val pill = MaterialTheme.colorScheme.surfaceContainerHighest
    Mod69PictureRow(
        title = KMR.strings.mod69_zones_show,
        key = "mod69_zones_show",
        options = listOf(
            "off" to KMR.strings.mod69_zones_off,
            "boxes" to KMR.strings.mod69_zones_boxes,
            "lines" to KMR.strings.mod69_zones_lines,
        ),
        selected = show,
        onPick = prefs.mod69ZonesShow()::set,
    )
    if (show != "off") {
        SliderItem(
            value = strength,
            valueRange = 5..100,
            steps = 18,
            valueString = "$strength %",
            label = stringResource(KMR.strings.mod69_zones_show_strength),
            onChange = { prefs.mod69ZonesStrength().set(it) },
            pillColor = pill,
        )
        Mod69ColourRow(stringResource(KMR.strings.mod69_zones_colour), prefs.mod69ZonesColour(), hasAuto = true)
    }
    CheckboxItem(stringResource(KMR.strings.mod69_zones_flash), prefs.mod69ZonesFlash())
    if (flash) {
        SliderItem(
            value = flashStrength,
            valueRange = 5..100,
            steps = 18,
            valueString = "$flashStrength %",
            label = stringResource(KMR.strings.mod69_zones_flash_strength),
            onChange = { prefs.mod69ZonesFlashStrength().set(it) },
            pillColor = pill,
        )
        SliderItem(
            value = flashTime,
            valueRange = 100..2000,
            steps = 18,
            valueString = stringResource(KMR.strings.mod69_ms, flashTime),
            label = stringResource(KMR.strings.mod69_zones_flash_time),
            onChange = { prefs.mod69ZonesFlashTime().set(it) },
            pillColor = pill,
        )
        Mod69ColourRow(stringResource(KMR.strings.mod69_zones_flash_colour), prefs.mod69ZonesFlashColour(), hasAuto = false)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mod69Tiles(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 4,
    ) { content() }
}

@Composable
private fun Mod69SwitchTile(icon: ImageVector, title: StringResource, preference: StoredPreference<Boolean>) {
    val on by preference.collectAsState()
    Mod69Tile(icon, stringResource(title).removePrefix("69- "), on) { preference.toggle() }
}

@Composable
private fun Mod69Tile(icon: ImageVector, title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        targetValue = if (selected) 24.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "corner",
    )
    Surface(
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        modifier = Modifier.fillMaxWidth(0.23f),
        onClick = onClick,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        ) {
            Icon(icon, contentDescription = null)
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 69 mod P1: the real Settings → Reader page inside the reader, so nothing is missing and both always agree. */
@Composable
internal fun Mod69AllSettingsPage() {
    var query by remember { mutableStateOf("") }
    val all = SettingsReaderScreen.getPreferences()
    val words = query.trim()
    val shown = if (words.isEmpty()) {
        all
    } else {
        all.mapNotNull { item ->
            when (item) {
                is Preference.PreferenceGroup -> {
                    val inTitle = item.title.contains(words, ignoreCase = true)
                    val rows = item.preferenceItems.filter { inTitle || it.title.contains(words, ignoreCase = true) }
                    item.copy(preferenceItems = rows.toImmutableList()).takeIf { rows.isNotEmpty() }
                }
                is Preference.PreferenceItem<*, *> -> item.takeIf { it.title.contains(words, ignoreCase = true) }
            }
        }
    }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text(stringResource(KMR.strings.mod69_panel_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        // the same folded groups as in Settings → Reader; a search shows everything
        PreferenceScreen(
            allItems = shown,
            mod69Place = "reader panel all".takeIf { words.isEmpty() },
            mod69Page = stringResource(MR.strings.pref_category_reader).takeIf { words.isEmpty() },
        )
    }
}

/** 69 mod P1: bookmarked pages of this entry and the entries read last. */
@Composable
internal fun Mod69PlacesPage(
    screenModel: ReaderSettingsScreenModel,
    onOpenPage: (chapterId: Long, pageIndex: Int) -> Unit,
    onOpenEntry: (mangaId: Long, chapterId: Long) -> Unit,
) {
    val manga by screenModel.mangaFlow.collectAsState()
    val mangaId = manga?.id ?: -1L
    val bookmarks = remember(mangaId) { Mod69PageBookmarks.forManga(mangaId) }
    val recent by remember(mangaId) {
        Injekt.get<GetHistory>()
            .subscribe("", unfinishedManga = null, unfinishedChapter = null, nonLibraryEntries = null)
            .map { list -> list.filter { it.mangaId != mangaId }.distinctBy { it.mangaId }.take(20) }
    }.collectAsState(emptyList<HistoryWithRelations>())

    HeadingItem(KMR.strings.mod69_panel_page_bookmarks)
    if (bookmarks.isEmpty()) {
        Text(
            stringResource(KMR.strings.mod69_panel_no_bookmarks),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
    bookmarks.forEach { item ->
        Mod69PlaceRow(
            title = item.chapterName,
            detail = stringResource(KMR.strings.mod69_page_number, item.pageIndex + 1),
            picture = { Mod69BookmarkPicture(item, manga, it) },
        ) {
            onOpenPage(item.chapterId, item.pageIndex)
        }
    }
    HeadingItem(KMR.strings.mod69_panel_recent)
    recent.forEach { item ->
        val chapter = item.chapterNumber.toString().removeSuffix(".0")
        Mod69PlaceRow(
            title = item.title,
            detail = "Ch. $chapter",
            picture = { MangaCover.Book(data = item.coverData, modifier = it) },
        ) { onOpenEntry(item.mangaId, item.chapterId) }
    }
}

@Composable
private fun Mod69PlaceRow(title: String, detail: String, picture: @Composable (Modifier) -> Unit, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 6.dp),
    ) {
        picture(Modifier.size(width = 44.dp, height = 64.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
// KMK <--
