package eu.kanade.domain.source.service

import eu.kanade.domain.source.interactor.SetMigrateSorting
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SourceFilter
import eu.kanade.tachiyomi.util.system.LocaleHelper
import mihon.domain.migration.models.MigrationFlag
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.core.common.preference.getLongArray
import tachiyomi.domain.library.model.LibraryDisplayMode

class SourcePreferences(
    // KMK --> 69 mod: kept as a property for the 69 settings
    private val preferenceStore: PreferenceStore,
    // KMK <--
) {

    val sourceDisplayMode: Preference<LibraryDisplayMode> = preferenceStore.getObjectFromString(
        "pref_display_mode_catalogue",
        LibraryDisplayMode.default,
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    val enabledLanguages: Preference<Set<String>> = preferenceStore.getStringSet(
        "source_languages",
        LocaleHelper.getDefaultEnabledLanguages(),
    )

    val disabledSources: Preference<Set<String>> = preferenceStore.getStringSet("hidden_catalogues", emptySet())

    val incognitoExtensions: Preference<Set<String>> = preferenceStore.getStringSet("incognito_extensions", emptySet())

    val pinnedSources: Preference<Set<String>> = preferenceStore.getStringSet(
        // KMK -->
        PINNED_SOURCES_PREF_KEY,
        // KMK <--
        emptySet(),
    )

    val lastUsedSource: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("last_catalogue_source"),
        -1,
    )

    val showNsfwSource: Preference<Boolean> = preferenceStore.getBoolean("show_nsfw_source", true)

    val migrationSortingMode: Preference<SetMigrateSorting.Mode> = preferenceStore.getEnum(
        "pref_migration_sorting",
        SetMigrateSorting.Mode.ALPHABETICAL,
    )

    val migrationSortingDirection: Preference<SetMigrateSorting.Direction> = preferenceStore.getEnum(
        "pref_migration_direction",
        SetMigrateSorting.Direction.ASCENDING,
    )

    val hideInLibraryItems: Preference<Boolean> = preferenceStore.getBoolean("browse_hide_in_library_items", false)

    // KMK -->
    val hideInLibraryFeedItems: Preference<Boolean> = preferenceStore.getBoolean("feed_hide_in_library_items", false)
    // KMK <--

    @Deprecated("Use ExtensionRepoRepository instead", replaceWith = ReplaceWith("ExtensionRepoRepository.getAll()"))
    val extensionRepos: Preference<Set<String>> = preferenceStore.getStringSet("extension_repos", emptySet())

    val extensionUpdatesCount: Preference<Int> = preferenceStore.getInt("ext_updates_count", 0)

    // KMK --> 69 mod
    /** SR-4: tags to hide, comma separated. */
    fun mod69BlockedTags() = preferenceStore.getString("mod69_blocked_tags", "")

    /** CMP-OT-2: LNReader novel plugin repos (JSON list). */
    fun mod69JsRepositories() = preferenceStore.getString("mod69_js_repositories", "")

    /** SR-5: saved sets of switched-on sources, as JSON {"name": [source ids]}. */
    fun mod69SourcePresets() = preferenceStore.getString("mod69_source_presets", "{}")

    /** Order of the sources to pick from in migrate: "name", "count" (most entries first) or "lang". */
    fun mod69MigrateSourceOrder() = preferenceStore.getString("mod69_migrate_source_order", "name")

    fun mod69AutoUpdateExtensions() = preferenceStore.getBoolean("mod69_auto_update_extensions", false)
    // KMK <--

    val trustedExtensions: Preference<Set<String>> = preferenceStore.getStringSet(
        Preference.appStateKey("trusted_extensions"),
        emptySet(),
    )

    // KMK -->
    /** 69 mod FRK-33: "package:version code" that was left for an older one, automatic updates skip it. */
    fun mod69HeldExtensions() = preferenceStore.getStringSet("mod69_held_extensions", emptySet())

    /** 69 mod FRK-06: chapter counts in the search over all sources: "off", "show" or "sort" (most chapters first). */
    fun mod69SearchChapters() = preferenceStore.getString(Preference.appStateKey("mod69_search_chapters"), "off")
    // KMK <--

    val globalSearchFilterState: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("has_filters_toggle_state"),
        false,
    )

    val migrationSources: Preference<List<Long>> = preferenceStore.getLongArray("migration_sources", emptyList())

    val migrationFlags: Preference<Set<MigrationFlag>> = preferenceStore.getObjectFromInt(
        key = "migration_flags",
        defaultValue = MigrationFlag.entries.toSet(),
        serializer = { MigrationFlag.toBit(it) },
        deserializer = { value: Int -> MigrationFlag.fromBit(value) },
    )

    val migrationDeepSearchMode: Preference<Boolean> = preferenceStore.getBoolean("migration_deep_search", false)

    val migrationPrioritizeByChapters: Preference<Boolean> = preferenceStore.getBoolean(
        "migration_prioritize_by_chapters",
        false,
    )

    val migrationHideUnmatched: Preference<Boolean> = preferenceStore.getBoolean("migration_hide_unmatched", false)

    val migrationHideWithoutUpdates: Preference<Boolean> = preferenceStore.getBoolean(
        "migration_hide_without_updates",
        false,
    )

    // KMK -->
    val migrationSmartSearchSingleEntry: Preference<Boolean> = preferenceStore.getBoolean(
        "migration_smart_search_single_entry",
        // 69 mod: one entry is searched in your sources too (was: straight to manual search)
        true,
    )

    val globalSearchPinnedState: Preference<SourceFilter> = preferenceStore.getEnum(
        Preference.appStateKey("global_search_pinned_toggle_state"),
        SourceFilter.PinnedOnly,
    )

    val disabledRepos: Preference<Set<String>> = preferenceStore.getStringSet("disabled_repos", emptySet())
    // KMK <--

    // SY -->
    val enableSourceBlacklist: Preference<Boolean> = preferenceStore.getBoolean("eh_enable_source_blacklist", true)

    val sourcesTabCategories: Preference<Set<String>> = preferenceStore.getStringSet("sources_tab_categories", mutableSetOf())

    val sourcesTabCategoriesFilter: Preference<Boolean> = preferenceStore.getBoolean("sources_tab_categories_filter", false)

    val sourcesTabSourcesInCategories: Preference<Set<String>> = preferenceStore.getStringSet("sources_tab_source_categories", mutableSetOf())

    val dataSaver: Preference<DataSaver> = preferenceStore.getEnum("data_saver", DataSaver.NONE)

    val dataSaverIgnoreJpeg: Preference<Boolean> = preferenceStore.getBoolean("ignore_jpeg", false)

    val dataSaverIgnoreGif: Preference<Boolean> = preferenceStore.getBoolean("ignore_gif", true)

    val dataSaverImageQuality: Preference<Int> = preferenceStore.getInt("data_saver_image_quality", 80)

    val dataSaverImageFormatJpeg: Preference<Boolean> = preferenceStore.getBoolean("data_saver_image_format_jpeg", false)

    val dataSaverServer: Preference<String> = preferenceStore.getString("data_saver_server", "")

    val dataSaverColorBW: Preference<Boolean> = preferenceStore.getBoolean("data_saver_color_bw", false)

    val dataSaverExcludedSources: Preference<Set<String>> = preferenceStore.getStringSet("data_saver_excluded", emptySet())

    val dataSaverDownloader: Preference<Boolean> = preferenceStore.getBoolean("data_saver_downloader", true)

    enum class DataSaver {
        NONE,
        BANDWIDTH_HERO,
        WSRV_NL,
    }

    val allowLocalSourceHiddenFolders: Preference<Boolean> = preferenceStore.getBoolean("allow_local_source_hidden_folders", false)

    val preferredMangaDexId: Preference<String> = preferenceStore.getString("preferred_mangaDex_id", "0")

    val mangadexSyncToLibraryIndexes: Preference<Set<String>> = preferenceStore.getStringSet(
        "pref_mangadex_sync_to_library_indexes",
        emptySet(),
    )

    val recommendationSearchFlags: Preference<Int> = preferenceStore.getInt("rec_search_flags", Int.MAX_VALUE)
    // SY <--

    // KMK --> 69 mod
    /** B8: sources that failed the last "Test all sources". */
    fun mod69BrokenSources() = preferenceStore.getStringSet("mod69_broken_sources", emptySet())

    /** B8: sources the user marked as 18+ (hidden when 18+ sources are hidden). */
    fun mod69NsfwSources() = preferenceStore.getStringSet("mod69_nsfw_sources", emptySet())

    /** P19: tapping a source opens its Latest list (when it has one) instead of Popular. */
    fun mod69ExternalLocal() = preferenceStore.getBoolean("mod69_external_local", false)

    fun mod69OpenLatestFirst() = preferenceStore.getBoolean("mod69_open_latest_first", false)

    /** P21: ids of sources whose chapter list comes oldest-first from the source, so it is flipped. */
    fun mod69ReverseChapterSources() = preferenceStore.getStringSet("mod69_reverse_chapter_sources", emptySet())
    // KMK <--

    // KMK -->
    val relatedMangas: Preference<Boolean> = preferenceStore.getBoolean("related_mangas", true)

    companion object {
        const val PINNED_SOURCES_PREF_KEY = "pinned_catalogues"
    }
    // KMK <--
}
