package tachiyomi.domain.history.service

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.updates.service.USE_PANORAMA_COVER_PREF

class HistoryPreferences(
    private val preferenceStore: PreferenceStore,
) {

    val filterUnfinishedManga: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_history_unfinished_manga",
        TriState.DISABLED,
    )

    val filterUnfinishedChapter: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_history_unfinished_chapter",
        TriState.DISABLED,
    )

    val filterNonLibraryManga: Preference<TriState> = preferenceStore.getEnum(
        "pref_filter_history_non_library_manga",
        TriState.DISABLED,
    )

    val usePanoramaCover: Preference<Boolean> = preferenceStore.getBoolean(
        USE_PANORAMA_COVER_PREF,
        false,
    )

    // KMK --> 69 mod: cover size in percent
    fun mod69CoverScale() = preferenceStore.getInt("mod69_history_cover_scale", 100)

    /** CMP-H1: every chapter you read, or only the latest one of each title. */
    fun mod69EveryChapter() = preferenceStore.getBoolean("mod69_history_every_chapter", false)

    /** VIS-12: "detailed", "compact", "grid" or "cover". */
    fun mod69Look() = preferenceStore.getString("mod69_history_look", "detailed")

    fun mod69PerRow() = preferenceStore.getInt("mod69_history_per_row", 3)

    fun mod69ByDay() = preferenceStore.getBoolean("mod69_history_by_day", true)

    fun mod69TitleOver() = preferenceStore.getBoolean("mod69_history_title_over", false)

    fun mod69Wide() = preferenceStore.getBoolean("mod69_history_wide", false)

    fun mod69Chips() = preferenceStore.getBoolean("mod69_history_chips", false)

    fun mod69Continue() = preferenceStore.getBoolean("mod69_history_continue", false)
    // KMK <--
}
