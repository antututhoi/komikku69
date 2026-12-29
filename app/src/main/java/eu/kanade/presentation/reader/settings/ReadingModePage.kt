package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import eu.kanade.domain.manga.model.readerOrientation
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.presentation.reader.Mod69ZoneButtons
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsScreenModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonViewer
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.text.NumberFormat

@Composable
internal fun ReadingModePage(
    screenModel: ReaderSettingsScreenModel,
    // KMK -->
    onMod69EditZones: () -> Unit,
    onMod69AssignZones: () -> Unit,
    // KMK <--
) {
    HeadingItem(MR.strings.pref_category_for_this_series)
    val manga by screenModel.mangaFlow.collectAsState()

    val readingMode = remember(manga) { ReadingMode.fromPreference(manga?.readingMode?.toInt()) }
    // KMK -->
    Mod69PictureRow(
        title = MR.strings.pref_category_reading_mode,
        key = "pref_default_reading_mode_key",
        options = ReadingMode.entries.map { it.flagValue to it.stringRes },
        selected = readingMode.flagValue,
        onPick = { screenModel.onChangeReadingMode(ReadingMode.fromPreference(it)) },
    )
    // KMK <--

    val orientation = remember(manga) { ReaderOrientation.fromPreference(manga?.readerOrientation?.toInt()) }
    // KMK -->
    Mod69PictureRow(
        title = MR.strings.rotation_type,
        key = "pref_default_orientation_type_key",
        options = ReaderOrientation.entries.map { it.flagValue to it.stringRes },
        selected = orientation.flagValue,
        onPick = { screenModel.onChangeOrientation(ReaderOrientation.fromPreference(it)) },
    )
    // KMK <--

    // KMK --> 69 mod P2
    Mod69ZoneButtons(screenModel.preferences, onChange = onMod69EditZones, onAssign = onMod69AssignZones)
    // KMK <--

    val viewer by screenModel.viewerFlow.collectAsState()
    if (viewer is WebtoonViewer) {
        WebtoonViewerSettings(
            screenModel,
            // KMK -->
            readingMode,
            // KMK <--
        )
        // SY -->
        WebtoonWithGapsViewerSettings(screenModel)
        // SY <--
    } else {
        PagerViewerSettings(screenModel)
    }

    // KMK --> 69 mod
    manga?.let {
        eu.kanade.presentation.more.settings.Mod69FoldPart("reading mode", KMR.strings.mod69_crop_hand, "crop") {
            eu.kanade.presentation.reader.Mod69ManualCropSliders(screenModel.preferences, it.id)
        }
    }
    // KMK <--
}

@Composable
private fun PagerViewerSettings(screenModel: ReaderSettingsScreenModel) {
    HeadingItem(MR.strings.pager_viewer)

    val navigationModePager by screenModel.preferences.navigationModePager.collectAsState()
    val pagerNavInverted by screenModel.preferences.pagerNavInverted.collectAsState()
    TapZonesItems(
        selected = navigationModePager,
        onSelect = screenModel.preferences.navigationModePager::set,
        invertMode = pagerNavInverted,
        onSelectInvertMode = screenModel.preferences.pagerNavInverted::set,
        // KMK -->
        isStrip = false,
        // KMK <--
    )

    val imageScaleType by screenModel.preferences.imageScaleType.collectAsState()
    // KMK -->
    Mod69PictureRow(
        title = MR.strings.pref_image_scale_type,
        key = "pref_image_scale_type_key",
        options = ReaderPreferences.ImageScaleType.mapIndexed { index, it -> index + 1 to it },
        selected = imageScaleType,
        onPick = screenModel.preferences.imageScaleType::set,
    )
    // KMK <--

    val zoomStart by screenModel.preferences.zoomStart.collectAsState()
    // KMK -->
    Mod69PictureRow(
        title = MR.strings.pref_zoom_start,
        key = "pref_zoom_start_key",
        options = ReaderPreferences.ZoomStart.mapIndexed { index, it -> index + 1 to it },
        selected = zoomStart,
        onPick = screenModel.preferences.zoomStart::set,
    )
    // KMK <--

    // SY -->
    val pageLayout by screenModel.preferences.pageLayout.collectAsState()
    // KMK -->
    Mod69PictureRow(
        title = SYMR.strings.page_layout,
        key = "page_layout",
        options = ReaderPreferences.PageLayouts.mapIndexed { index, it -> index to it },
        selected = pageLayout,
        onPick = screenModel.preferences.pageLayout::set,
    )
    // KMK <--
    // SY <--

    // KMK -->
    CheckboxItem(
        label = stringResource(KMR.strings.pref_viewer_nav_smaller_tap_zone),
        pref = screenModel.preferences.smallerTapZone,
    )
    // KMK <--

    CheckboxItem(
        label = stringResource(MR.strings.pref_crop_borders),
        pref = screenModel.preferences.cropBorders,
    )

    // KMK -->
    if (imageScaleType in ReaderPreferences.zoomWideImagesAllowedList) {
        // KMK <--
        CheckboxItem(
            label = stringResource(MR.strings.pref_landscape_zoom),
            pref = screenModel.preferences.landscapeZoom,
        )
    }

    CheckboxItem(
        label = stringResource(MR.strings.pref_navigate_pan),
        pref = screenModel.preferences.navigateToPan,
    )

    val dualPageSplitPaged by screenModel.preferences.dualPageSplitPaged.collectAsState()
    CheckboxItem(
        label = stringResource(MR.strings.pref_dual_page_split),
        pref = screenModel.preferences.dualPageSplitPaged,
    )

    if (dualPageSplitPaged) {
        CheckboxItem(
            label = stringResource(MR.strings.pref_dual_page_invert),
            pref = screenModel.preferences.dualPageInvertPaged,
        )
    }

    val dualPageRotateToFit by screenModel.preferences.dualPageRotateToFit.collectAsState()
    CheckboxItem(
        label = stringResource(MR.strings.pref_page_rotate),
        pref = screenModel.preferences.dualPageRotateToFit,
    )

    if (dualPageRotateToFit) {
        CheckboxItem(
            label = stringResource(MR.strings.pref_page_rotate_invert),
            pref = screenModel.preferences.dualPageRotateToFitInvert,
        )
    }

    // SY -->
    CheckboxItem(
        label = stringResource(MR.strings.pref_page_transitions),
        pref = screenModel.preferences.pageTransitionsPager,
    )

    CheckboxItem(
        label = stringResource(SYMR.strings.invert_double_pages),
        pref = screenModel.preferences.invertDoublePages,
    )

    // KMK -->
    CheckboxItem(
        label = stringResource(KMR.strings.pref_paged_disable_zoom_in),
        pref = screenModel.preferences.pagedDisableZoomIn,
    )
    val pagedDisableZoomIn by screenModel.preferences.pagedDisableZoomIn.collectAsState()
    if (!pagedDisableZoomIn) {
        CheckboxItem(
            label = stringResource(MR.strings.pref_double_tap_zoom),
            pref = screenModel.preferences.pagedDoubleTapZoomEnabled,
        )
    }
    // KMK <--

    val centerMarginType by screenModel.preferences.centerMarginType.collectAsState()
    // KMK -->
    Mod69PictureRow(
        title = SYMR.strings.pref_center_margin,
        key = "center_margin_type",
        options = ReaderPreferences.CenterMarginTypes.mapIndexed { index, it -> index to it },
        selected = centerMarginType,
        onPick = screenModel.preferences.centerMarginType::set,
    )
    // KMK <--
    // SY <--
}

@Composable
private fun WebtoonViewerSettings(
    screenModel: ReaderSettingsScreenModel,
    // KMK -->
    readingMode: ReadingMode,
    // KMK <--
) {
    val numberFormat = remember { NumberFormat.getPercentInstance() }

    HeadingItem(MR.strings.webtoon_viewer)

    val navigationModeWebtoon by screenModel.preferences.navigationModeWebtoon.collectAsState()
    val webtoonNavInverted by screenModel.preferences.webtoonNavInverted.collectAsState()
    TapZonesItems(
        selected = navigationModeWebtoon,
        onSelect = screenModel.preferences.navigationModeWebtoon::set,
        invertMode = webtoonNavInverted,
        onSelectInvertMode = screenModel.preferences.webtoonNavInverted::set,
        // KMK -->
        isStrip = true,
        // KMK <--
    )

    // KMK -->
    val mod69StripFit by screenModel.preferences.mod69StripFit().collectAsState()
    Mod69PictureRow(
        title = KMR.strings.mod69_strip_fit,
        key = "mod69_strip_fit",
        options = ReaderPreferences.Mod69StripFits,
        selected = mod69StripFit,
        onPick = screenModel.preferences.mod69StripFit()::set,
    )

    val webtoonScaleTypePref = screenModel.preferences.webtoonScaleType
    val webtoonScaleType by webtoonScaleTypePref.collectAsState()
    val webtoonSmartScaleLongStripGap = screenModel.preferences.longStripGapSmartScale.get()
    if (readingMode != ReadingMode.CONTINUOUS_VERTICAL || webtoonSmartScaleLongStripGap) {
        // KMK -->
        Mod69PictureRow(
            title = KMR.strings.pref_webtoon_scale_type,
            key = "pref_webtoon_scale_type_key",
            options = ReaderPreferences.WebtoonScaleType.entries.map { it to it.titleRes },
            selected = webtoonScaleType,
            onPick = webtoonScaleTypePref::set,
        )
        // KMK <--
    }
    // KMK <--

    val webtoonSidePadding by screenModel.preferences.webtoonSidePadding.collectAsState()
    SliderItem(
        value = webtoonSidePadding,
        valueRange = ReaderPreferences.let { it.WEBTOON_PADDING_MIN..it.WEBTOON_PADDING_MAX },
        label = stringResource(MR.strings.pref_webtoon_side_padding),
        valueString = numberFormat.format(webtoonSidePadding / 100f),
        onChange = {
            screenModel.preferences.webtoonSidePadding.set(it)
        },
        pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )

    // KMK -->
    CheckboxItem(
        label = stringResource(KMR.strings.pref_viewer_nav_smaller_tap_zone),
        pref = screenModel.preferences.smallerTapZone,
    )
    // KMK <--

    CheckboxItem(
        label = stringResource(MR.strings.pref_crop_borders),
        pref = screenModel.preferences.cropBordersWebtoon,
    )

    // SY -->
    CheckboxItem(
        label = stringResource(SYMR.strings.pref_smooth_scroll),
        pref = screenModel.preferences.smoothAutoScroll,
    )

    CheckboxItem(
        label = stringResource(MR.strings.pref_page_transitions),
        pref = screenModel.preferences.pageTransitionsWebtoon,
    )
    // SY <--

    val dualPageSplitWebtoon by screenModel.preferences.dualPageSplitWebtoon.collectAsState()
    CheckboxItem(
        label = stringResource(MR.strings.pref_dual_page_split),
        pref = screenModel.preferences.dualPageSplitWebtoon,
    )

    if (dualPageSplitWebtoon) {
        CheckboxItem(
            label = stringResource(MR.strings.pref_dual_page_invert),
            pref = screenModel.preferences.dualPageInvertWebtoon,
        )
    }

    val dualPageRotateToFitWebtoon by screenModel.preferences.dualPageRotateToFitWebtoon.collectAsState()
    CheckboxItem(
        label = stringResource(MR.strings.pref_page_rotate),
        pref = screenModel.preferences.dualPageRotateToFitWebtoon,
    )

    if (dualPageRotateToFitWebtoon) {
        CheckboxItem(
            label = stringResource(MR.strings.pref_page_rotate_invert),
            pref = screenModel.preferences.dualPageRotateToFitInvertWebtoon,
        )
    }

    CheckboxItem(
        label = stringResource(MR.strings.pref_double_tap_zoom),
        pref = screenModel.preferences.webtoonDoubleTapZoomEnabled,
    )
    // KMK -->
    CheckboxItem(
        label = stringResource(KMR.strings.pref_pinch_to_zoom),
        pref = screenModel.preferences.webtoonPinchToZoomEnabled,
    )
    // KMK <--
    CheckboxItem(
        label = stringResource(MR.strings.pref_webtoon_disable_zoom_out),
        pref = screenModel.preferences.webtoonDisableZoomOut,
    )
}

// SY -->
@Composable
private fun WebtoonWithGapsViewerSettings(screenModel: ReaderSettingsScreenModel) {
    HeadingItem(MR.strings.vertical_plus_viewer)

    CheckboxItem(
        label = stringResource(MR.strings.pref_crop_borders),
        pref = screenModel.preferences.cropBordersContinuousVertical,
    )
}
// SY <--

@Composable
private fun TapZonesItems(
    selected: Int,
    onSelect: (Int) -> Unit,
    invertMode: ReaderPreferences.TappingInvertMode,
    onSelectInvertMode: (ReaderPreferences.TappingInvertMode) -> Unit,
    // KMK -->
    isStrip: Boolean,
    // KMK <--
) {
    // KMK -->
    val place = if (isStrip) "webtoon" else "pager"
    val invertPlace = if (isStrip) "_webtoon" else ""
    // KMK <--
    // KMK -->
    Mod69PictureRow(
        title = MR.strings.pref_viewer_nav,
        key = "reader_navigation_mode_$place",
        options = ReaderPreferences.TapZones.mapIndexed { index, it -> index to it },
        selected = selected,
        onPick = onSelect,
    )
    // KMK <--

    if (selected != 5) {
        // KMK -->
        Mod69PictureRow(
            title = MR.strings.pref_read_with_tapping_inverted,
            key = "reader_tapping_inverted$invertPlace",
            options = ReaderPreferences.TappingInvertMode.entries.map { it to it.titleRes },
            selected = invertMode,
            onPick = onSelectInvertMode,
        )
        // KMK <--
    }
}
