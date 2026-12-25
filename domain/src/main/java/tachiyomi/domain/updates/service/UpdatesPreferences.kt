package tachiyomi.domain.updates.service

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getEnum

class UpdatesPreferences(
    // KMK --> 69 mod: kept as a property for the 69 settings
    private val preferenceStore: PreferenceStore,
    // KMK <--
) {

    val filterDownloaded: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_updates_downloaded",
        TriState.DISABLED,
    )

    val filterUnread: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_updates_unread",
        TriState.DISABLED,
    )

    val filterStarted: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_updates_started",
        TriState.DISABLED,
    )

    val filterBookmarked: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_updates_bookmarked",
        TriState.DISABLED,
    )

    val filterExcludedScanlators: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_filter_updates_hide_excluded_scanlators",
        false,
    )

    // KMK -->
    val usePanoramaCover: Preference<Boolean> = preferenceStore.getBoolean(
        USE_PANORAMA_COVER_PREF,
        false,
    )

    /** U4: category ids whose entries are hidden in Updates. */
    fun mod69HiddenCategories() = preferenceStore.getStringSet("mod69_updates_hidden_categories", emptySet())

    /** Same for the Upcoming calendar. */
    fun mod69UpcomingHiddenCategories() = preferenceStore.getStringSet("mod69_upcoming_hidden_categories", emptySet())

    /** VIS-11: one simple row per title, a row of covers, and quick filters. */
    fun mod69Cards() = preferenceStore.getBoolean("mod69_updates_cards", false)

    fun mod69Covers() = preferenceStore.getBoolean("mod69_updates_covers", false)

    fun mod69Chips() = preferenceStore.getBoolean("mod69_updates_chips", false)

    // 69 mod: cover size in percent
    fun mod69CoverScale() = preferenceStore.getInt("mod69_updates_cover_scale", 100)
    // KMK <--
}

// KMK -->
const val USE_PANORAMA_COVER_PREF = "pref_updates_history_screen_use_panorama_cover"
// KMK <--
