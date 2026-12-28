package eu.kanade.domain.ui

import androidx.compose.material3.FabPosition
import com.materialkolor.PaletteStyle
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class UiPreferences(
    // KMK --> 69 mod: kept as a property for the 69 settings
    private val preferenceStore: PreferenceStore,
    // KMK <--
) {

    val themeMode: Preference<ThemeMode> = preferenceStore.getEnum("pref_theme_mode_key", ThemeMode.SYSTEM)

    val appTheme: Preference<AppTheme> = preferenceStore.getEnum(
        "pref_app_theme",
        AppTheme.MONET,
    )

    val themeDarkAmoled: Preference<Boolean> = preferenceStore.getBoolean("pref_theme_dark_amoled_key", false)

    // KMK -->
    // KMK --> 69 mod
    /** U7: "default", "serif", "mono", "cursive", "condensed", "light", "medium" or "casual". */
    fun mod69AppFont() = preferenceStore.getString("mod69_app_font", "default")

    /** U3: size of everything in the app, in percent (100 = normal). */
    fun mod69DisplaySize() = preferenceStore.getInt("mod69_display_size", 100)

    /** U2: bottom bar floats with rounded corners. */
    fun mod69FloatingNavBar() = preferenceStore.getBoolean("mod69_floating_nav_bar", false)

    /** U2: bottom bar height in dp (0 = normal). */
    fun mod69NavBarHeight() = preferenceStore.getInt("mod69_nav_bar_height", 0)

    /** U1 / U4: frosted glass bars: 0 off, 1 light, 2 strong. */
    fun mod69Frosted() = preferenceStore.getInt("mod69_frosted", 0)

    /** U11: the cover grows from the library into the entry page (restart to apply). */
    fun mod69CoverGrow() = preferenceStore.getBoolean("mod69_cover_grow", false)

    /** U8: taller title bar on most screens. */
    fun mod69LargeTopBar() = preferenceStore.getBoolean("mod69_large_top_bar", false)

    /** Custom theme: second color (0 = made from the main color). */
    fun mod69SecondaryColor() = preferenceStore.getInt("mod69_secondary_color", 0)

    /** UI-1: times in History, Updates and the entry page: "system", "12" or "24" hour. */
    fun mod69TimeFormat() = preferenceStore.getString("mod69_time_format", "system")

    /** UI-3: tab the app opens on: library, updates, history, browse, more or last. */
    fun mod69StartScreen() = preferenceStore.getString("mod69_start_screen", "library")

    fun mod69LastScreen() = preferenceStore.getString("mod69_last_screen", "library")

    /** UI-3: Back first returns to the starting tab before closing the app. */
    fun mod69BackToStart() = preferenceStore.getBoolean("mod69_back_to_start", true)

    /** SR-3: remember recent searches. */
    fun mod69RecentSearchesOn() = preferenceStore.getBoolean("mod69_recent_searches_on", true)

    fun mod69RecentSearches() = preferenceStore.getString("mod69_recent_searches", "")

    /** Custom themes saved with a name, as a JSON list. */
    fun mod69SavedThemes() = preferenceStore.getString("mod69_saved_themes", "[]")

    /** VIS-6 / VIS-10: look of the entry page: "default" or "kaisoku" (the old "j2k" counts as default). */
    fun mod69EntryLook() = preferenceStore.getString("mod69_entry_look", "default")

    /** VIS-7: chapters, pages and bookmarks in a panel you pull up from the bottom of the entry page. */
    fun mod69EntryPanel() = preferenceStore.getBoolean("mod69_entry_panel", false)

    /** CMP-UI-4: what the Library, Updates, History and Browse tabs show: "manga", "anime" or "novels". */
    fun mod69ContentKind() = preferenceStore.getString("mod69_content_kind", "manga")

    /** CMP-UI-4: show the "Manga ▾" switch in the Library title. */
    fun mod69KindSwitch() = preferenceStore.getBoolean("mod69_kind_switch", true)

    /** CMP-UI-6: "off", "normal" (long presses only) or "more" (also switches and bottom tabs). */
    fun mod69Haptics() = preferenceStore.getString("mod69_haptics", "normal")

    /** Last searches in the settings, one per line, newest first. */
    fun mod69SettingsSearches() = preferenceStore.getString("mod69_settings_searches", "")

    /** The Japanese look: pictures behind the screens and on empty ones. */
    fun mod69ArtOn() = preferenceStore.getBoolean("mod69_art_on", true)

    /** "modern", "real" or "both". */
    fun mod69ArtStyle() = preferenceStore.getString("mod69_art_style", "both")

    /** "wall", "pattern" or "both". */
    fun mod69ArtShow() = preferenceStore.getString("mod69_art_show", "both")

    /** Another picture on every "screen", app "start" or "day". */
    fun mod69ArtChange() = preferenceStore.getString("mod69_art_change", "screen")

    /** Codes of the pictures the user doesn't want to see. */
    fun mod69ArtHidden() = preferenceStore.getStringSet("mod69_art_hidden", emptySet())

    /** Percent of the picture that is lost in the background colour. */
    fun mod69ArtFade() = preferenceStore.getInt("mod69_art_fade", 70)

    /** In dp. */
    fun mod69ArtBlur() = preferenceStore.getInt("mod69_art_blur", 0)

    /** The name of the picture at the top of each screen. */
    fun mod69ArtNames() = preferenceStore.getBoolean("mod69_art_names", true)

    /** Pure black: how strong the outlines are, in percent of the accent colour. */
    fun mod69OutlineStrength() = preferenceStore.getInt("mod69_outline_strength", 25)

    /** FRK-10: wavy bars, loading shapes and the floating tool bar of the newest Android design. */
    fun mod69NewParts() = preferenceStore.getBoolean("mod69_new_parts", true)

    /** CMP-UI-6: a tap on a title in the library opens the reader. */
    fun mod69TitleReads() = preferenceStore.getBoolean("mod69_title_reads", false)

    /** VIS-8: settings as cards with coloured icons, rounder library covers. */
    fun mod69SoftLook() = preferenceStore.getBoolean("mod69_soft_look", false)

    /** CMP-UI-7: what holding a bottom tab does. */
    fun mod69TabHold(tab: String) = preferenceStore.getString(
        "mod69_tab_hold_$tab",
        when (tab) {
            "library" -> "update"
            "updates" -> "downloads"
            "history" -> "resume"
            "browse" -> "search"
            else -> "settings"
        },
    )
    // KMK <--

    val colorTheme: Preference<Int> = preferenceStore.getInt("pref_color_theme", 0xFFDF0090.toInt())

    val customThemeStyle: Preference<PaletteStyle> = preferenceStore.getEnum("pref_custom_theme_style_key", PaletteStyle.Fidelity)

    val themeCoverBased: Preference<Boolean> = preferenceStore.getBoolean("pref_theme_cover_based_key", true)

    val themeCoverBasedStyle: Preference<PaletteStyle> = preferenceStore.getEnum("pref_theme_cover_based_style_key", PaletteStyle.Vibrant)

    val preloadLibraryColor: Preference<Boolean> = preferenceStore.getBoolean("pref_preload_library_color_key", true)
    // KMK <--

    val relativeTime: Preference<Boolean> = preferenceStore.getBoolean("relative_time_v2", true)

    val dateFormat: Preference<String> = preferenceStore.getString("app_date_format", "")

    val tabletUiMode: Preference<TabletUiMode> = preferenceStore.getEnum("tablet_ui_mode", TabletUiMode.AUTOMATIC)

    val imagesInDescription: Preference<Boolean> = preferenceStore.getBoolean("pref_render_images_description", true)

    // SY -->

    val expandFilters: Preference<Boolean> = preferenceStore.getBoolean("eh_expand_filters", false)

    val hideFeedTab: Preference<Boolean> = preferenceStore.getBoolean("hide_latest_tab", false)

    val feedTabInFront: Preference<Boolean> = preferenceStore.getBoolean("latest_tab_position", false)

    // KMK -->
    val expandRelatedMangas: Preference<Boolean> = preferenceStore.getBoolean("expand_related_mangas", true)

    val relatedMangasInOverflow: Preference<Boolean> = preferenceStore.getBoolean("related_mangas_in_overflow", false)

    val showHomeOnRelatedMangas: Preference<Boolean> = preferenceStore.getBoolean("show_home_on_related_mangas", true)

    val readButtonPosition: Preference<String> = preferenceStore.getString("reading_button_position", FabPosition.End.toString())

    val usePanoramaCoverFlow: Preference<Boolean> = preferenceStore.getBoolean("use_panorama_cover_flow", false)

    val usePanoramaCoverAlways: Preference<Boolean> = preferenceStore.getBoolean("use_panorama_cover_grid", true)

    val usePanoramaCoverMangaInfo: Preference<Boolean> = preferenceStore.getBoolean("use_panorama_cover_manga_info", false)

    val topAlignCover: Preference<Boolean> = preferenceStore.getBoolean("top_align_cover", false)
    // KMK <--

    val recommendsInOverflow: Preference<Boolean> = preferenceStore.getBoolean("recommends_in_overflow", false)

    val mergeInOverflow: Preference<Boolean> = preferenceStore.getBoolean("merge_in_overflow", true)

    val previewsRowCount: Preference<Int> = preferenceStore.getInt("pref_previews_row_count", 4)

    val useNewSourceNavigation: Preference<Boolean> = preferenceStore.getBoolean("use_new_source_navigation", true)

    val bottomBarLabels: Preference<Boolean> = preferenceStore.getBoolean("pref_show_bottom_bar_labels", true)

    val showNavUpdates: Preference<Boolean> = preferenceStore.getBoolean("pref_show_updates_button", true)

    val showNavHistory: Preference<Boolean> = preferenceStore.getBoolean("pref_show_history_button", true)

    // SY <--

    companion object {
        fun dateFormat(format: String): DateTimeFormatter = when (format) {
            "" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            else -> DateTimeFormatter.ofPattern(format, Locale.getDefault())
        }
    }
}
