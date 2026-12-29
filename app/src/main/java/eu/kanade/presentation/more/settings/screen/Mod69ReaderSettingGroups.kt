package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.Mod69TextPlacesPreference
import eu.kanade.presentation.reader.Mod69BackgroundPicker
import eu.kanade.presentation.reader.Mod69BarFunctionsPreference
import eu.kanade.presentation.reader.Mod69ColourRow
import eu.kanade.presentation.reader.Mod69KeysPreference
import eu.kanade.presentation.reader.Mod69PresetsPreference
import eu.kanade.presentation.reader.Mod69SetupPreference
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
@Composable
internal fun mod69TouchGroup(prefs: ReaderPreferences): Preference.PreferenceGroup {
    val menuButton by prefs.mod69FloatingMenuButton().collectAsState()
    val gesture by prefs.mod69Gesture().collectAsState()
    return Preference.PreferenceGroup(
        title = stringResource(KMR.strings.mod69_group_touch),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.CustomPreference(
                title = stringResource(KMR.strings.mod69_keys),
            ) {
                Mod69KeysPreference(prefs)
            },
            Preference.PreferenceItem.CustomPreference(
                title = stringResource(KMR.strings.mod69_bar_functions),
            ) {
                Mod69BarFunctionsPreference(prefs)
            },
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69MenuPlace(),
                entries = persistentMapOf(
                    "bottom_right" to stringResource(KMR.strings.mod69_place_bottom_right),
                    "bottom_left" to stringResource(KMR.strings.mod69_place_bottom_left),
                    "bottom" to stringResource(KMR.strings.mod69_place_bottom),
                    "right" to stringResource(KMR.strings.mod69_place_right),
                    "left" to stringResource(KMR.strings.mod69_place_left),
                    "top_right" to stringResource(KMR.strings.mod69_place_top_right),
                    "top_left" to stringResource(KMR.strings.mod69_place_top_left),
                ),
                title = stringResource(KMR.strings.mod69_menu_place),
                enabled = menuButton,
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69EdgeBrightness(),
                title = stringResource(KMR.strings.mod69_edge_brightness),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69EdgeProgress(),
                title = stringResource(KMR.strings.mod69_edge_progress),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69HoldScroll(),
                title = stringResource(KMR.strings.mod69_hold_scroll),
                subtitle = stringResource(KMR.strings.mod69_hold_scroll_summary),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69TouchDot(),
                title = stringResource(KMR.strings.mod69_touch_dot),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69Gesture(),
                entries = persistentMapOf(
                    "drag" to stringResource(KMR.strings.mod69_gesture_drag),
                    "swipe" to stringResource(KMR.strings.mod69_gesture_swipe),
                    "none" to stringResource(KMR.strings.mod69_gesture_none),
                ),
                title = stringResource(KMR.strings.mod69_gesture),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69SwipeDistance(),
                entries = persistentMapOf(
                    5 to "5%",
                    10 to "10%",
                    15 to "15%",
                    25 to "25%",
                    40 to "40%",
                ),
                title = stringResource(KMR.strings.mod69_swipe_distance),
                enabled = gesture == "swipe",
            ),
        ),
    )
}

@Composable
internal fun mod69MoveGroup(prefs: ReaderPreferences): Preference.PreferenceGroup {
    return Preference.PreferenceGroup(
        title = stringResource(KMR.strings.mod69_group_move),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69Walk(),
                entries = persistentMapOf(
                    "off" to stringResource(KMR.strings.mod69_walk_off),
                    "rows" to stringResource(KMR.strings.mod69_walk_rows),
                    "cols" to stringResource(KMR.strings.mod69_walk_cols),
                    "down" to stringResource(KMR.strings.mod69_walk_down),
                ),
                title = stringResource(KMR.strings.mod69_walk),
                subtitle = "%s · " + stringResource(KMR.strings.mod69_walk_note),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69WalkDistance(),
                entries = persistentMapOf(
                    30 to "30%",
                    40 to "40%",
                    50 to "50%",
                    60 to "60%",
                    70 to "70%",
                    80 to "80%",
                    90 to "90%",
                    100 to "100%",
                ),
                title = stringResource(KMR.strings.mod69_walk_distance),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69ForceMove(),
                entries = persistentMapOf(
                    "free" to stringResource(KMR.strings.mod69_force_free),
                    "h" to stringResource(KMR.strings.mod69_force_h),
                    "v" to stringResource(KMR.strings.mod69_force_v),
                ),
                title = stringResource(KMR.strings.mod69_force_move),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69FixedZoom(),
                title = stringResource(KMR.strings.mod69_fixed_zoom),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69ZoomStep(),
                entries = persistentMapOf(
                    110 to "1.1x",
                    125 to "1.25x",
                    140 to "1.4x",
                    150 to "1.5x",
                    200 to "2x",
                    300 to "3x",
                ),
                title = stringResource(KMR.strings.mod69_zoom_step),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69MagnifierZoom(),
                entries = persistentMapOf(
                    150 to "1.5x",
                    200 to "2x",
                    300 to "3x",
                    400 to "4x",
                ),
                title = stringResource(KMR.strings.mod69_magnifier_zoom),
                subtitle = "%s · " + stringResource(KMR.strings.mod69_magnifier_help),
            ),
        ),
    )
}

/** 69 mod: showing the touch zones over the page. */
@Composable
internal fun mod69ZoneItems(prefs: ReaderPreferences): List<Preference.PreferenceItem<out Any, out Any>> {
    val show by prefs.mod69ZonesShow().collectAsState()
    val strength by prefs.mod69ZonesStrength().collectAsState()
    val flash by prefs.mod69ZonesFlash().collectAsState()
    val flashStrength by prefs.mod69ZonesFlashStrength().collectAsState()
    val flashTime by prefs.mod69ZonesFlashTime().collectAsState()
    val guard by prefs.mod69EdgeGuard().collectAsState()
    return listOf(
        Preference.PreferenceItem.ListPreference(
            preference = prefs.mod69ZonesShow(),
            entries = persistentMapOf(
                "off" to stringResource(KMR.strings.mod69_zones_off),
                "boxes" to stringResource(KMR.strings.mod69_zones_boxes),
                "lines" to stringResource(KMR.strings.mod69_zones_lines),
            ),
            title = stringResource(KMR.strings.mod69_zones_show),
        ),
        Preference.PreferenceItem.SliderPreference(
            value = strength,
            valueRange = 5..100,
            steps = 18,
            title = stringResource(KMR.strings.mod69_zones_show_strength),
            valueString = "$strength %",
            enabled = show != "off",
            onValueChanged = { prefs.mod69ZonesStrength().set(it) },
        ),
        Preference.PreferenceItem.CustomPreference(
            title = stringResource(KMR.strings.mod69_zones_colour),
        ) {
            Mod69ColourRow(stringResource(KMR.strings.mod69_zones_colour), prefs.mod69ZonesColour(), hasAuto = true)
        },
        Preference.PreferenceItem.SwitchPreference(
            preference = prefs.mod69ZonesFlash(),
            title = stringResource(KMR.strings.mod69_zones_flash),
        ),
        Preference.PreferenceItem.SliderPreference(
            value = flashStrength,
            valueRange = 5..100,
            steps = 18,
            title = stringResource(KMR.strings.mod69_zones_flash_strength),
            valueString = "$flashStrength %",
            enabled = flash,
            onValueChanged = { prefs.mod69ZonesFlashStrength().set(it) },
        ),
        Preference.PreferenceItem.CustomPreference(
            title = stringResource(KMR.strings.mod69_zones_flash_colour),
        ) {
            Mod69ColourRow(stringResource(KMR.strings.mod69_zones_flash_colour), prefs.mod69ZonesFlashColour(), hasAuto = false)
        },
        Preference.PreferenceItem.SliderPreference(
            value = flashTime,
            valueRange = 100..2000,
            steps = 18,
            title = stringResource(KMR.strings.mod69_zones_flash_time),
            valueString = stringResource(KMR.strings.mod69_ms, flashTime),
            enabled = flash,
            onValueChanged = { prefs.mod69ZonesFlashTime().set(it) },
        ),
        Preference.PreferenceItem.SliderPreference(
            value = guard,
            valueRange = 0..48,
            steps = 11,
            title = stringResource(KMR.strings.mod69_edge_guard),
            valueString = if (guard == 0) {
                stringResource(KMR.strings.mod69_zones_off)
            } else {
                stringResource(KMR.strings.mod69_edge_guard_value, guard)
            },
            onValueChanged = { prefs.mod69EdgeGuard().set(it) },
        ),
    )
}

@Composable
internal fun mod69TextGroup(prefs: ReaderPreferences): Preference.PreferenceGroup {
    val on by prefs.mod69InfoBar().collectAsState()
    val hasLine by prefs.mod69ReadLine().collectAsState()
    val lineSize by prefs.mod69ReadLineSize().collectAsState()
    val choices = persistentMapOf(
        "none" to stringResource(KMR.strings.mod69_slot_none),
        "title" to stringResource(KMR.strings.mod69_slot_title),
        "chapter" to stringResource(KMR.strings.mod69_slot_chapter),
        "title_chapter" to stringResource(KMR.strings.mod69_slot_title_chapter),
        "page" to stringResource(KMR.strings.mod69_slot_page),
        "percent" to stringResource(KMR.strings.mod69_slot_percent),
        "left" to stringResource(KMR.strings.mod69_slot_left),
        "chapters" to stringResource(KMR.strings.mod69_slot_chapters),
        "clock" to stringResource(KMR.strings.mod69_slot_clock),
        "battery" to stringResource(KMR.strings.mod69_slot_battery),
        "clock_battery" to stringResource(KMR.strings.mod69_slot_clock_battery),
    )
    return Preference.PreferenceGroup(
        title = stringResource(KMR.strings.mod69_group_text),
        preferenceItems = (
            listOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(KMR.strings.mod69_text_places),
                ) {
                    Mod69TextPlacesPreference(prefs, choices)
                },
            ).filter { on } + listOf<Preference.PreferenceItem<out Any, out Any>>(
                Preference.PreferenceItem.SwitchPreference(
                    preference = prefs.mod69ReadLine(),
                    title = stringResource(KMR.strings.mod69_read_line),
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = lineSize,
                    valueRange = 2..10,
                    steps = 7,
                    title = stringResource(KMR.strings.mod69_read_line_size),
                    valueString = "$lineSize",
                    enabled = hasLine,
                    onValueChanged = { prefs.mod69ReadLineSize().set(it) },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = prefs.mod69HeaderFades(),
                    title = stringResource(KMR.strings.mod69_header_top),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = prefs.mod69TextSize(),
                    entries = persistentMapOf(
                        75 to "75%",
                        100 to "100%",
                        125 to "125%",
                        150 to "150%",
                        200 to "200%",
                    ),
                    title = stringResource(KMR.strings.mod69_text_size),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = prefs.mod69TextColour(),
                    entries = persistentMapOf(
                        "theme" to stringResource(KMR.strings.mod69_colour_theme),
                        "white" to stringResource(KMR.strings.mod69_colour_white),
                        "grey" to stringResource(KMR.strings.mod69_colour_grey),
                        "black" to stringResource(KMR.strings.mod69_colour_black),
                    ),
                    title = stringResource(KMR.strings.mod69_text_colour),
                ),
            )
            ).toImmutableList(),
    )
}

@Composable
internal fun mod69TurnGroup(prefs: ReaderPreferences): Preference.PreferenceGroup {
    val theme by prefs.readerTheme.collectAsState()
    return Preference.PreferenceGroup(
        title = stringResource(KMR.strings.mod69_group_turn),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69TurnSpeed(),
                entries = persistentMapOf(
                    0 to stringResource(KMR.strings.mod69_turn_speed_normal),
                    100 to stringResource(KMR.strings.mod69_ms, 100),
                    200 to stringResource(KMR.strings.mod69_ms, 200),
                    400 to stringResource(KMR.strings.mod69_ms, 400),
                    700 to stringResource(KMR.strings.mod69_ms, 700),
                    1000 to stringResource(KMR.strings.mod69_ms, 1000),
                ),
                title = stringResource(KMR.strings.mod69_turn_speed),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69SlideRandom(),
                title = stringResource(KMR.strings.mod69_slide_random),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69SlideRepeat(),
                title = stringResource(KMR.strings.mod69_slide_repeat),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69FirstPage(),
                title = stringResource(KMR.strings.mod69_first_page),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69OneBookmark(),
                title = stringResource(KMR.strings.mod69_one_bookmark),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69PageShadow(),
                title = stringResource(KMR.strings.mod69_page_shadow),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69StripGap(),
                entries = persistentMapOf(
                    2 to stringResource(KMR.strings.mod69_dp, 2),
                    5 to stringResource(KMR.strings.mod69_dp, 5),
                    10 to stringResource(KMR.strings.mod69_dp, 10),
                    15 to stringResource(KMR.strings.mod69_dp, 15),
                    25 to stringResource(KMR.strings.mod69_dp, 25),
                    40 to stringResource(KMR.strings.mod69_dp, 40),
                ),
                title = stringResource(KMR.strings.mod69_strip_gap),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = prefs.mod69FullKind(),
                entries = persistentMapOf(
                    "all" to stringResource(KMR.strings.mod69_full_all),
                    "status" to stringResource(KMR.strings.mod69_full_status),
                    "nav" to stringResource(KMR.strings.mod69_full_nav),
                ),
                title = stringResource(KMR.strings.mod69_full_kind),
            ),
            Preference.PreferenceItem.CustomPreference(
                title = stringResource(KMR.strings.mod69_background_pick),
            ) {
                if (theme == 4) Mod69BackgroundPicker(prefs)
            },
        ),
    )
}

@Composable
internal fun mod69PresetGroup(prefs: ReaderPreferences): Preference.PreferenceGroup {
    return Preference.PreferenceGroup(
        title = stringResource(KMR.strings.mod69_group_presets),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.CustomPreference(
                title = stringResource(KMR.strings.mod69_presets),
            ) {
                Mod69PresetsPreference(prefs)
            },
            Preference.PreferenceItem.CustomPreference(
                title = stringResource(KMR.strings.mod69_setup),
            ) {
                Mod69SetupPreference(prefs)
            },
        ),
    )
}
// KMK <--
