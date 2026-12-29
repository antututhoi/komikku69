package eu.kanade.tachiyomi.ui.reader.setting

import android.os.Build
import androidx.compose.ui.graphics.BlendMode
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerConfig
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR

class ReaderPreferences(
    // KMK --> 69 mod: kept as a property for the 69 settings
    private val preferenceStore: PreferenceStore,
    // KMK <--
) {

    // region General

    // SY -->
    val pageTransitionsPager: Preference<Boolean> = preferenceStore.getBoolean("pref_enable_transitions_pager_key", true)

    val pageTransitionsWebtoon: Preference<Boolean> = preferenceStore.getBoolean("pref_enable_transitions_webtoon_key", true)
    // SY <--

    val flashOnPageChange: Preference<Boolean> = preferenceStore.getBoolean("pref_reader_flash", false)

    val flashDurationMillis: Preference<Int> = preferenceStore.getInt("pref_reader_flash_duration", MILLI_CONVERSION)

    val flashPageInterval: Preference<Int> = preferenceStore.getInt("pref_reader_flash_interval", 1)

    val flashColor: Preference<FlashColor> = preferenceStore.getEnum("pref_reader_flash_mode", FlashColor.BLACK)

    val doubleTapAnimSpeed: Preference<Int> = preferenceStore.getInt("pref_double_tap_anim_speed", 500)

    val showPageNumber: Preference<Boolean> = preferenceStore.getBoolean("pref_show_page_number_key", true)

    val showReadingMode: Preference<Boolean> = preferenceStore.getBoolean("pref_show_reading_mode", true)

    val fullscreen: Preference<Boolean> = preferenceStore.getBoolean("fullscreen", true)

    val drawUnderCutout: Preference<Boolean> = preferenceStore.getBoolean("cutout_short", true)

    val keepScreenOn: Preference<Boolean> = preferenceStore.getBoolean("pref_keep_screen_on_key", false)

    val defaultReadingMode: Preference<Int> = preferenceStore.getInt(
        "pref_default_reading_mode_key",
        ReadingMode.RIGHT_TO_LEFT.flagValue,
    )

    val defaultOrientationType: Preference<Int> = preferenceStore.getInt(
        "pref_default_orientation_type_key",
        ReaderOrientation.FREE.flagValue,
    )

    val webtoonDoubleTapZoomEnabled: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_enable_double_tap_zoom_webtoon",
        true,
    )

    // KMK -->
    val pagedDoubleTapZoomEnabled: Preference<Boolean> = preferenceStore.getBoolean("pref_enable_double_tap_zoom_paged", true)

    val webtoonPinchToZoomEnabled: Preference<Boolean> = preferenceStore.getBoolean("pref_enable_pinch_to_zoom_webtoon", true)
    // KMK <--

    val imageScaleType: Preference<Int> = preferenceStore.getInt("pref_image_scale_type_key", 1)

    // KMK -->
    val webtoonScaleType: Preference<WebtoonScaleType> = preferenceStore.getEnum("pref_webtoon_scale_type_key", WebtoonScaleType.FIT)
    val longStripGapSmartScale: Preference<Boolean> = preferenceStore.getBoolean("pref_webtoon_smart_scale_long_strip_gap", false)
    // KMK <--

    val zoomStart: Preference<Int> = preferenceStore.getInt("pref_zoom_start_key", 1)

    val readerTheme: Preference<Int> = preferenceStore.getInt("pref_reader_theme_key", 1)

    val alwaysShowChapterTransition: Preference<Boolean> = preferenceStore.getBoolean(
        "always_show_chapter_transition",
        true,
    )

    val cropBorders: Preference<Boolean> = preferenceStore.getBoolean("crop_borders", false)

    val navigateToPan: Preference<Boolean> = preferenceStore.getBoolean("navigate_pan", true)

    val landscapeZoom: Preference<Boolean> = preferenceStore.getBoolean("landscape_zoom", true)

    // KMK -->
    val landscapeZoomType: Preference<LandscapeZoomScaleType> = preferenceStore.getEnum("landscape_zoom_type", LandscapeZoomScaleType.FIT)
    // KMK <--

    val cropBordersWebtoon: Preference<Boolean> = preferenceStore.getBoolean("crop_borders_webtoon", false)

    val webtoonSidePadding: Preference<Int> = preferenceStore.getInt("webtoon_side_padding", WEBTOON_PADDING_MIN)

    val readerHideThreshold: Preference<ReaderHideThreshold> = preferenceStore.getEnum(
        "reader_hide_threshold",
        ReaderHideThreshold.LOW,
    )

    val folderPerManga: Preference<Boolean> = preferenceStore.getBoolean("create_folder_per_manga", false)

    val skipRead: Preference<Boolean> = preferenceStore.getBoolean("skip_read", false)

    val skipFiltered: Preference<Boolean> = preferenceStore.getBoolean("skip_filtered", true)

    val skipDupe: Preference<Boolean> = preferenceStore.getBoolean("skip_dupe", false)

    val webtoonDisableZoomOut: Preference<Boolean> = preferenceStore.getBoolean("webtoon_disable_zoom_out", false)

    // KMK -->
    val pagedDisableZoomIn: Preference<Boolean> = preferenceStore.getBoolean("paged_disable_zoom_in", false)
    // KMK <--

    // endregion

    // region Split two-page spread

    val dualPageSplitPaged: Preference<Boolean> = preferenceStore.getBoolean("pref_dual_page_split", false)

    val dualPageInvertPaged: Preference<Boolean> = preferenceStore.getBoolean("pref_dual_page_invert", false)

    val dualPageSplitWebtoon: Preference<Boolean> = preferenceStore.getBoolean("pref_dual_page_split_webtoon", false)

    val dualPageInvertWebtoon: Preference<Boolean> = preferenceStore.getBoolean("pref_dual_page_invert_webtoon", false)

    val dualPageRotateToFit: Preference<Boolean> = preferenceStore.getBoolean("pref_dual_page_rotate", false)

    val dualPageRotateToFitInvert: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_dual_page_rotate_invert",
        false,
    )

    val dualPageRotateToFitWebtoon: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_dual_page_rotate_webtoon",
        false,
    )

    val dualPageRotateToFitInvertWebtoon: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_dual_page_rotate_invert_webtoon",
        false,
    )

    // endregion

    // region Color filter

    val customBrightness: Preference<Boolean> = preferenceStore.getBoolean("pref_custom_brightness_key", false)

    val customBrightnessValue: Preference<Int> = preferenceStore.getInt("custom_brightness_value", 0)

    val colorFilter: Preference<Boolean> = preferenceStore.getBoolean("pref_color_filter_key", false)

    val colorFilterValue: Preference<Int> = preferenceStore.getInt("color_filter_value", 0)

    val colorFilterMode: Preference<Int> = preferenceStore.getInt("color_filter_mode", 0)

    val grayscale: Preference<Boolean> = preferenceStore.getBoolean("pref_grayscale", false)

    val invertedColors: Preference<Boolean> = preferenceStore.getBoolean("pref_inverted_colors", false)

    // endregion

    // region Controls

    val readWithLongTap: Preference<Boolean> = preferenceStore.getBoolean("reader_long_tap", true)

    val readWithVolumeKeys: Preference<Boolean> = preferenceStore.getBoolean("reader_volume_keys", false)

    val readWithVolumeKeysInverted: Preference<Boolean> = preferenceStore.getBoolean(
        "reader_volume_keys_inverted",
        false,
    )

    val navigationModePager: Preference<Int> = preferenceStore.getInt("reader_navigation_mode_pager", 0)

    val navigationModeWebtoon: Preference<Int> = preferenceStore.getInt("reader_navigation_mode_webtoon", 0)

    val pagerNavInverted: Preference<TappingInvertMode> = preferenceStore.getEnum(
        "reader_tapping_inverted",
        TappingInvertMode.NONE,
    )

    val webtoonNavInverted: Preference<TappingInvertMode> = preferenceStore.getEnum(
        "reader_tapping_inverted_webtoon",
        TappingInvertMode.NONE,
    )

    val showNavigationOverlayNewUser: Preference<Boolean> = preferenceStore.getBoolean(
        "reader_navigation_overlay_new_user",
        true,
    )

    val showNavigationOverlayOnStart: Preference<Boolean> = preferenceStore.getBoolean(
        "reader_navigation_overlay_on_start",
        false,
    )

    // KMK -->
    val smallerTapZone: Preference<Boolean> = preferenceStore.getBoolean("reader_navigation_smaller_tap_zone", false)
    // KMK <--

    // endregion

    // SY -->

    val readerThreads: Preference<Int> = preferenceStore.getInt("eh_reader_threads", 2)

    val readerInstantRetry: Preference<Boolean> = preferenceStore.getBoolean("eh_reader_instant_retry", true)

    val aggressivePageLoading: Preference<Boolean> = preferenceStore.getBoolean("eh_aggressive_page_loading", false)

    val cacheSize: Preference<String> = preferenceStore.getString("eh_cache_size", "75")

    val autoscrollInterval: Preference<Float> = preferenceStore.getFloat("eh_util_autoscroll_interval", 3f)

    val smoothAutoScroll: Preference<Boolean> = preferenceStore.getBoolean("smooth_auto_scroll", true)

    val preserveReadingPosition: Preference<Boolean> = preferenceStore.getBoolean("eh_preserve_reading_position", false)

    val preloadSize: Preference<Int> = preferenceStore.getInt("eh_preload_size", 10)

    // KMK --> 69 mod
    /**
     * Low memory mode for weak phones: fewer pages kept and preloaded, one loading thread,
     * pages you've scrolled past are let go sooner, and lighter tiles when zooming.
     */
    fun mod69LowMemory() = preferenceStore.getBoolean("mod69_low_memory_reader", false)

    /** R5: avoid the camera notch only when the phone is held sideways. */
    fun mod69CutoutAvoidSideways() = preferenceStore.getBoolean("mod69_cutout_avoid_sideways", false)

    /** R8: on mobile data only the next 2 pages are loaded in advance. */
    fun mod69PreloadWifiOnly() = preferenceStore.getBoolean("mod69_preload_wifi_only", false)

    /** R12: small line with time, battery, chapter and page. */
    fun mod69InfoBar() = preferenceStore.getBoolean("mod69_info_bar", false)

    fun mod69InfoBarClock() = preferenceStore.getBoolean("mod69_info_bar_clock", true)

    fun mod69InfoBarBattery() = preferenceStore.getBoolean("mod69_info_bar_battery", true)

    fun mod69InfoBarChapter() = preferenceStore.getBoolean("mod69_info_bar_chapter", true)

    fun mod69InfoBarPage() = preferenceStore.getBoolean("mod69_info_bar_page", true)

    /** "top" or "bottom". */
    fun mod69InfoBarPosition() = preferenceStore.getString("mod69_info_bar_position", "top")

    /** 0 = solid, 100 = see-through. */
    fun mod69InfoBarTransparent() = preferenceStore.getBoolean("mod69_info_bar_transparent", true)

    /** U9: "system", "12" or "24" hour clock (reader info bar and elsewhere). */
    fun mod69ClockFormat() = preferenceStore.getString("mod69_clock_format", "system")

    /** P4: order of the buttons in the reader's bottom bar (comma separated keys). */
    fun mod69BottomButtonOrder() = preferenceStore.getString("mod69_bottom_button_order", "")

    /** R14: on-screen + and - zoom buttons. */
    fun mod69ZoomButtons() = preferenceStore.getBoolean("mod69_zoom_buttons", false)

    /** R20: the reader opens as its own window in the recent apps list. */
    fun mod69ReaderOwnWindow() = preferenceStore.getBoolean("mod69_reader_own_window", false)

    fun mod69ReaderWindowLimit() = preferenceStore.getInt("mod69_reader_window_limit", 3)

    /** N20: maximum zoom multiplier (5 = default). */
    fun mod69MaxZoom() = preferenceStore.getInt("mod69_max_zoom", 5)

    /** R4: page translation. Engine "google" (free, on the phone) or "ai" (your own key). */
    fun mod69TranslateEngine() = preferenceStore.getString("mod69_translate_engine", "google")
    fun mod69TranslateTo() = preferenceStore.getString("mod69_translate_to", "en")
    fun mod69AiProvider() = preferenceStore.getString("mod69_ai_provider", "gemini")
    fun mod69AiKey() = preferenceStore.getString("mod69_ai_key", "")
    fun mod69AiModel() = preferenceStore.getString("mod69_ai_model", "")
    fun mod69AiBaseUrl() = preferenceStore.getString("mod69_ai_base_url", "")

    /** P2: long strip runs sideways: "off", "ltr" (left to right) or "rtl" (right to left). */
    fun mod69SidewaysStrip() = preferenceStore.getString("mod69_sideways_strip", "off")

    /** R2: picture filter on pages: none, sharpen, strong, smooth. */
    fun mod69PageFilter() = preferenceStore.getString("mod69_page_filter", "none")

    /** R22: taps move from panel to panel before turning the page (page-by-page modes). */
    fun mod69PanelMode() = preferenceStore.getBoolean("mod69_panel_mode", false)

    /** N2: pages show a blurry first look while downloading and sharpen as they arrive. */
    fun mod69ProgressivePages() = preferenceStore.getBoolean("mod69_progressive_pages", false)

    /** R1: page turn animation for page-by-page reading: none, fade, stack, cube, zoom, flip. */
    fun mod69PageTransition() = preferenceStore.getString("mod69_page_transition", "none")

    /** R16: the first version of the user's own 3 x 3 grid (letters), still the start value of [mod69TouchFunctions]. */
    fun mod69TapGrid() = preferenceStore.getString("mod69_tap_grid", "PPPPMNNNN")

    /** P2: what each touch zone does, see Mod69TouchFunctions. */
    fun mod69TouchFunctions() = preferenceStore.getString("mod69_touch_functions", "")

    /** P2: left and right zones change places when reading right to left. */
    fun mod69TouchMirror() = preferenceStore.getBoolean("mod69_touch_mirror", true)

    /** Where the touch zones are, drawn over the page: "off", "boxes" or "lines". */
    fun mod69ZonesShow() = preferenceStore.getString("mod69_zones_show", "off")

    /** Colour of these frames: "auto", "theme" or "#RRGGBB". */
    fun mod69ZonesColour() = preferenceStore.getString("mod69_zones_colour", "auto")

    /** Percent, 100 = can't be seen through. */
    fun mod69ZonesStrength() = preferenceStore.getInt("mod69_zones_strength", 40)

    /** The tapped zone lights up for a moment. */
    fun mod69ZonesFlash() = preferenceStore.getBoolean("mod69_zones_flash", false)

    fun mod69ZonesFlashStrength() = preferenceStore.getInt("mod69_zones_flash_strength", 45)

    /** Colour of the tapped zone: "theme" or "#RRGGBB". */
    fun mod69ZonesFlashColour() = preferenceStore.getString("mod69_zones_flash_colour", "#FFFFFF")

    /** How long the tapped zone is lit, in milliseconds. */
    fun mod69ZonesFlashTime() = preferenceStore.getInt("mod69_zones_flash_time", 500)

    /** A thin line at the bottom of the screen that shows how far you are in the chapter. */
    fun mod69ReadLine() = preferenceStore.getBoolean("mod69_read_line", true)

    fun mod69ReadLineSize() = preferenceStore.getInt("mod69_read_line_size", 3)

    /** Taps this near to the edge of the screen do nothing, in dp. */
    fun mod69EdgeGuard() = preferenceStore.getInt("mod69_edge_guard", 0)

    /** FRK-02: pictures per second of the screen while reading, see Mod69ScreenHz. */
    fun mod69ScreenHz() = preferenceStore.getInt("mod69_screen_hz", 0)

    /** FRK-18: "category id:reading mode", used for entries without a reading mode of their own. */
    fun mod69CategoryModes() = preferenceStore.getStringSet("mod69_category_modes", emptySet())

    /** P2: zones stay on the same spot of the glass when the phone turns. */
    fun mod69TouchKeepRotation() = preferenceStore.getBoolean("mod69_touch_keep_rotation", false)

    /** R15: how solid the reader's top and bottom bars are, in percent. 0 = normal. */
    fun mod69BarOpacity() = preferenceStore.getInt("mod69_bar_opacity", 0)

    /** R15: a small round button that shows / hides the reader menu. */
    fun mod69FloatingMenuButton() = preferenceStore.getBoolean("mod69_floating_menu_button", false)

    /** S1: a chapter counts as read once this share of its pages is passed (100 = last page, as normal). */
    fun mod69ReadAtPercent() = preferenceStore.getInt("mod69_read_at_percent", 100)

    /** D1: folder (picked with the phone's picker) where saved pages go. Empty = Pictures/69-Komikku. */
    fun mod69SaveFolder() = preferenceStore.getString("mod69_save_folder", "")

    /** Asks for the folder every time a page is saved. */
    fun mod69SaveAsk() = preferenceStore.getBoolean("mod69_save_ask", false)

    /** N23: show a small picture of the page while dragging the page slider. */
    fun mod69SliderPreview() = preferenceStore.getBoolean("mod69_slider_preview", true)

    /** RD-3: touch controls while autoscroll runs in a long strip. */
    fun mod69AutoscrollGestures() = preferenceStore.getBoolean("mod69_autoscroll_gestures", true)

    /** RD-3: small messages saying what each autoscroll gesture did. */
    fun mod69AutoscrollHints() = preferenceStore.getBoolean("mod69_autoscroll_hints", true)

    /** S5: pages hidden for good, as "chapterId:pageIndex". */
    fun mod69HiddenPages() = preferenceStore.getStringSet("mod69_hidden_pages", emptySet())

    /** FRK-03: pictures hidden in all chapters, see Mod69SamePicture. */
    fun mod69HiddenPictures() = preferenceStore.getString("mod69_hidden_pictures", "[]")

    // Perfect Viewer P3: keys ("24=next;25=prev"), extra bottom buttons ("grey,crop"), touch
    fun mod69Keys() = preferenceStore.getString("mod69_keys", "")

    fun mod69BarFunctions() = preferenceStore.getString("mod69_bar_functions", "")

    fun mod69MenuPlace() = preferenceStore.getString("mod69_menu_place", "bottom_right")

    fun mod69EdgeBrightness() = preferenceStore.getBoolean("mod69_edge_brightness", false)

    fun mod69EdgeProgress() = preferenceStore.getBoolean("mod69_edge_progress", false)

    fun mod69TouchDot() = preferenceStore.getBoolean("mod69_touch_dot", false)

    fun mod69HoldScroll() = preferenceStore.getBoolean("mod69_hold_scroll", false)

    fun mod69Gesture() = preferenceStore.getString("mod69_gesture", "drag")

    fun mod69SwipeDistance() = preferenceStore.getInt("mod69_swipe_distance", 15)

    /** Size of a page in long strip, with the numbers of [imageScaleType]: 3 fit width, 1 fit screen, 5 original. */
    fun mod69StripFit() = preferenceStore.getInt("mod69_strip_fit", 3)

    // P5: moving over a zoomed page
    fun mod69Walk() = preferenceStore.getString("mod69_walk", "off")

    fun mod69WalkDistance() = preferenceStore.getInt("mod69_walk_distance", 80)

    fun mod69ForceMove() = preferenceStore.getString("mod69_force_move", "free")

    fun mod69FixedZoom() = preferenceStore.getBoolean("mod69_fixed_zoom", false)

    fun mod69ZoomStep() = preferenceStore.getInt("mod69_zoom_step", 150)

    // P6
    fun mod69MagnifierZoom() = preferenceStore.getInt("mod69_magnifier_zoom", 200)

    // P7: text on the page. The four old switches decide what is shown until a place is chosen
    fun mod69Slot(place: String) = preferenceStore.getString(
        "mod69_slot_$place",
        when (place) {
            "tc" -> if (mod69InfoBarChapter().get()) "title_chapter" else "none"
            "bl" -> if (mod69InfoBarBattery().get()) "battery" else "none"
            "bc" -> if (mod69InfoBarPage().get()) "chapters" else "none"
            "br" -> if (mod69InfoBarClock().get()) "clock" else "none"
            else -> "none"
        },
    )

    fun mod69HeaderFades() = preferenceStore.getBoolean("mod69_header_fades_away", false)

    fun mod69TextSize() = preferenceStore.getInt("mod69_text_size", 100)

    fun mod69TextColour() = preferenceStore.getString("mod69_text_colour", "theme")

    fun mod69FullKind() = preferenceStore.getString("mod69_full_kind", "all")

    fun mod69TurnSpeed() = preferenceStore.getInt("mod69_turn_speed", 0)

    fun mod69SlideRandom() = preferenceStore.getBoolean("mod69_slide_random", false)

    fun mod69SlideRepeat() = preferenceStore.getBoolean("mod69_slide_repeat", false)

    fun mod69FirstPage() = preferenceStore.getBoolean("mod69_first_page", false)

    fun mod69OneBookmark() = preferenceStore.getBoolean("mod69_one_bookmark", false)

    fun mod69StripGap() = preferenceStore.getInt("mod69_strip_gap", 15)

    fun mod69Background() = preferenceStore.getInt("mod69_background", 0xFFF4ECD8.toInt())

    // P4: colour tools, one setting for everything
    fun mod69ColorOn() = preferenceStore.getBoolean("mod69_color_on", false)

    fun mod69Color(tool: String) = preferenceStore.getInt("mod69_color_$tool", 0)

    fun mod69ColorKeep() = preferenceStore.getBoolean("mod69_color_keep", true)

    fun mod69FilterStrength() = preferenceStore.getInt("mod69_filter_strength", 50)

    fun mod69Levels() = preferenceStore.getString("mod69_levels", "off")

    // P8: "mangaId=left,top,right,bottom;…" in percent, and the saved presets as JSON
    fun mod69ManualCrop() = preferenceStore.getString("mod69_manual_crop", "")

    fun mod69Presets() = preferenceStore.getString("mod69_reader_presets", "{}")

    /** Automatic border crop leaves this much of the border, in percent of the page. */
    fun mod69CropOffset() = preferenceStore.getInt("mod69_crop_offset", 0)

    fun mod69PageShadow() = preferenceStore.getBoolean("mod69_page_shadow", false)

    /** Everything a reader preset saves: how reading looks and works, not downloads, keys of AI services or hidden pages. */
    fun mod69PresetSettings(): List<Preference<*>> = listOf<Preference<*>>(
        pageTransitionsPager,
        pageTransitionsWebtoon,
        flashOnPageChange,
        flashDurationMillis,
        flashPageInterval,
        flashColor,
        doubleTapAnimSpeed,
        showPageNumber,
        showReadingMode,
        fullscreen,
        drawUnderCutout,
        keepScreenOn,
        defaultReadingMode,
        defaultOrientationType,
        webtoonDoubleTapZoomEnabled,
        pagedDoubleTapZoomEnabled,
        webtoonPinchToZoomEnabled,
        imageScaleType,
        webtoonScaleType,
        mod69StripFit(),
        longStripGapSmartScale,
        zoomStart,
        readerTheme,
        alwaysShowChapterTransition,
        cropBorders,
        navigateToPan,
        landscapeZoom,
        landscapeZoomType,
        cropBordersWebtoon,
        webtoonSidePadding,
        readerHideThreshold,
        webtoonDisableZoomOut,
        pagedDisableZoomIn,
        dualPageSplitPaged,
        dualPageInvertPaged,
        dualPageSplitWebtoon,
        dualPageInvertWebtoon,
        dualPageRotateToFit,
        dualPageRotateToFitInvert,
        dualPageRotateToFitWebtoon,
        dualPageRotateToFitInvertWebtoon,
        customBrightness,
        customBrightnessValue,
        colorFilter,
        colorFilterValue,
        colorFilterMode,
        grayscale,
        invertedColors,
        readWithLongTap,
        readWithVolumeKeys,
        readWithVolumeKeysInverted,
        navigationModePager,
        navigationModeWebtoon,
        pagerNavInverted,
        webtoonNavInverted,
        showNavigationOverlayOnStart,
        smallerTapZone,
        autoscrollInterval,
        smoothAutoScroll,
        preserveReadingPosition,
        useAutoWebtoon,
        continuousVerticalTappingByPage,
        cropBordersContinuousVertical,
        forceHorizontalSeekbar,
        landscapeVerticalSeekbar,
        leftVerticalSeekbar,
        readerBottomButtons,
        pageLayout,
        invertDoublePages,
        centerMarginType,
        archiveReaderMode,
        mod69CutoutAvoidSideways(),
        mod69InfoBar(),
        mod69InfoBarClock(),
        mod69InfoBarBattery(),
        mod69InfoBarChapter(),
        mod69InfoBarPage(),
        mod69InfoBarPosition(),
        mod69InfoBarTransparent(),
        mod69ClockFormat(),
        mod69BottomButtonOrder(),
        mod69ZoomButtons(),
        mod69ReaderOwnWindow(),
        mod69ReaderWindowLimit(),
        mod69MaxZoom(),
        mod69SidewaysStrip(),
        mod69PageFilter(),
        mod69PanelMode(),
        mod69ProgressivePages(),
        mod69PageTransition(),
        mod69TapGrid(),
        mod69TouchFunctions(),
        mod69TouchMirror(),
        mod69TouchKeepRotation(),
        mod69ZonesShow(),
        mod69ZonesStrength(),
        mod69ZonesFlash(),
        mod69ZonesFlashStrength(),
        mod69EdgeGuard(),
        mod69BarOpacity(),
        mod69FloatingMenuButton(),
        mod69ReadAtPercent(),
        mod69SliderPreview(),
        mod69AutoscrollGestures(),
        mod69AutoscrollHints(),
        mod69Keys(),
        mod69BarFunctions(),
        mod69MenuPlace(),
        mod69EdgeBrightness(),
        mod69EdgeProgress(),
        mod69TouchDot(),
        mod69HoldScroll(),
        mod69Gesture(),
        mod69SwipeDistance(),
        mod69Walk(),
        mod69WalkDistance(),
        mod69ForceMove(),
        mod69FixedZoom(),
        mod69ZoomStep(),
        mod69MagnifierZoom(),
        mod69HeaderFades(),
        mod69TextSize(),
        mod69TextColour(),
        mod69FullKind(),
        mod69TurnSpeed(),
        mod69SlideRandom(),
        mod69SlideRepeat(),
        mod69FirstPage(),
        mod69OneBookmark(),
        mod69StripGap(),
        mod69Background(),
        mod69ColorOn(),
        mod69ColorKeep(),
        mod69FilterStrength(),
        mod69Levels(),
        mod69CropOffset(),
        mod69PageShadow(),
    ) + listOf("tl", "tc", "tr", "bl", "bc", "br").map(::mod69Slot) +
        eu.kanade.tachiyomi.ui.reader.viewer.Mod69ColorTools.all.map(::mod69Color)
    // KMK <--

    val useAutoWebtoon: Preference<Boolean> = preferenceStore.getBoolean("eh_use_auto_webtoon", true)

    val continuousVerticalTappingByPage: Preference<Boolean> = preferenceStore.getBoolean("continuous_vertical_tapping_by_page", false)

    val cropBordersContinuousVertical: Preference<Boolean> = preferenceStore.getBoolean("crop_borders_continues_vertical", false)

    val forceHorizontalSeekbar: Preference<Boolean> = preferenceStore.getBoolean("pref_force_horz_seekbar", false)

    val landscapeVerticalSeekbar: Preference<Boolean> = preferenceStore.getBoolean("pref_show_vert_seekbar_landscape", false)

    val leftVerticalSeekbar: Preference<Boolean> = preferenceStore.getBoolean("pref_left_handed_vertical_seekbar", false)

    val readerBottomButtons: Preference<Set<String>> = preferenceStore.getStringSet("reader_bottom_buttons", ReaderBottomButton.BUTTONS_DEFAULTS)

    val pageLayout: Preference<Int> = preferenceStore.getInt("page_layout", PagerConfig.PageLayout.AUTOMATIC)

    val invertDoublePages: Preference<Boolean> = preferenceStore.getBoolean("invert_double_pages", false)

    val centerMarginType: Preference<Int> = preferenceStore.getInt("center_margin_type", PagerConfig.CenterMarginType.NONE)

    val archiveReaderMode: Preference<Int> = preferenceStore.getInt("archive_reader_mode", ArchiveReaderMode.LOAD_FROM_FILE)
    // SY <--

    enum class FlashColor {
        BLACK,
        WHITE,
        WHITE_BLACK,
    }

    enum class TappingInvertMode(
        val titleRes: StringResource,
        val shouldInvertHorizontal: Boolean = false,
        val shouldInvertVertical: Boolean = false,
    ) {
        NONE(MR.strings.tapping_inverted_none),
        HORIZONTAL(MR.strings.tapping_inverted_horizontal, shouldInvertHorizontal = true),
        VERTICAL(MR.strings.tapping_inverted_vertical, shouldInvertVertical = true),
        BOTH(MR.strings.tapping_inverted_both, shouldInvertHorizontal = true, shouldInvertVertical = true),
    }

    enum class ReaderHideThreshold(val threshold: Int) {
        HIGHEST(5),
        HIGH(13),
        LOW(31),
        LOWEST(47),
    }

    // KMK -->
    enum class LandscapeZoomScaleType(
        val titleRes: StringResource,
    ) {
        FIT(MR.strings.scale_type_fit_screen),
        DOUBLE(KMR.strings.scale_type_double),
    }

    enum class WebtoonScaleType(
        val titleRes: StringResource,
        val ratio: Float,
    ) {
        FIT(MR.strings.scale_type_fit_screen, 0f),
        R4_3(KMR.strings.scale_type_4_3, 3f / 4f),
        R3_2(KMR.strings.scale_type_3_2, 2f / 3f),
        R16_9(KMR.strings.scale_type_16_9, 9f / 16f),
        R20_9(KMR.strings.scale_type_20_9, 9f / 20f),
    }
    // KMK <--

    object ArchiveReaderMode {
        const val LOAD_FROM_FILE = 0
        const val LOAD_INTO_MEMORY = 1
        const val CACHE_TO_DISK = 2
    }

    companion object {
        const val WEBTOON_PADDING_MIN = 0
        const val WEBTOON_PADDING_MAX = 25

        const val MILLI_CONVERSION = 100

        val TapZones = listOf(
            MR.strings.label_default,
            MR.strings.l_nav,
            MR.strings.kindlish_nav,
            MR.strings.edge_nav,
            MR.strings.right_and_left_nav,
            MR.strings.disabled_nav,
            // KMK -->
            KMR.strings.mod69_custom_nav,
            // P2: numbers 7 to 11, see Mod69TouchLayout
            KMR.strings.mod69_zones_1,
            KMR.strings.mod69_zones_2,
            KMR.strings.mod69_zones_3,
            KMR.strings.mod69_zones_4,
            KMR.strings.mod69_zones_5,
            // KMK <--
        )

        val ImageScaleType = listOf(
            MR.strings.scale_type_fit_screen,
            MR.strings.scale_type_stretch,
            MR.strings.scale_type_fit_width,
            MR.strings.scale_type_fit_height,
            MR.strings.scale_type_original_size,
            MR.strings.scale_type_smart_fit,
        )

        val ZoomStart = listOf(
            MR.strings.zoom_start_automatic,
            MR.strings.zoom_start_left,
            MR.strings.zoom_start_right,
            MR.strings.zoom_start_center,
        )

        // KMK -->
        /** The sizes that differ in a long strip. */
        val Mod69StripFits = listOf(
            3 to MR.strings.scale_type_fit_width,
            4 to MR.strings.scale_type_fit_height,
            1 to MR.strings.scale_type_fit_screen,
            5 to MR.strings.scale_type_original_size,
        )

        val zoomWideImagesAllowedList = listOf(
            SubsamplingScaleImageView.SCALE_TYPE_CENTER_INSIDE,
            SubsamplingScaleImageView.SCALE_TYPE_ORIGINAL_SIZE,
        )
        // KMK <--

        val ColorFilterMode = buildList {
            addAll(
                listOf(
                    MR.strings.label_default to BlendMode.SrcOver,
                    MR.strings.filter_mode_multiply to BlendMode.Modulate,
                    MR.strings.filter_mode_screen to BlendMode.Screen,
                ),
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                addAll(
                    listOf(
                        MR.strings.filter_mode_overlay to BlendMode.Overlay,
                        MR.strings.filter_mode_lighten to BlendMode.Lighten,
                        MR.strings.filter_mode_darken to BlendMode.Darken,
                    ),
                )
            }
        }

        // SY -->
        val PageLayouts = listOf(
            SYMR.strings.single_page,
            SYMR.strings.double_pages,
            SYMR.strings.automatic_orientation,
        )

        val CenterMarginTypes = listOf(
            SYMR.strings.center_margin_none,
            SYMR.strings.center_margin_double_page,
            SYMR.strings.center_margin_wide_page,
            SYMR.strings.center_margin_double_and_wide_page,
        )

        val archiveModeTypes = listOf(
            SYMR.strings.archive_mode_load_from_file,
            SYMR.strings.archive_mode_load_into_memory,
            SYMR.strings.archive_mode_cache_to_disk,
        )
        // SY <--
    }
}
