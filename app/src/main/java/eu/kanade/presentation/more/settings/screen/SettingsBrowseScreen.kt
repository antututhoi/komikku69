package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.core.preference.asState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.browse.ExtensionStoresScreen
import eu.kanade.tachiyomi.ui.category.sources.SourceCategoryScreen
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import mihon.domain.extension.interactor.GetExtensionStoreCountAsFlow
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object SettingsBrowseScreen : SearchableSettings {
    @Suppress("unused")
    private fun readResolve(): Any = SettingsBrowseScreen

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.browse

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val sourcePreferences = remember { Injekt.get<SourcePreferences>() }
        val getExtensionStoreCountAsFlow = remember { Injekt.get<GetExtensionStoreCountAsFlow>() }

        val reposCount by getExtensionStoreCountAsFlow().collectAsState(0)

        // SY -->
        val scope = rememberCoroutineScope()
        val hideFeedTab by remember { Injekt.get<UiPreferences>().hideFeedTab.asState(scope) }
        val uiPreferences = remember { Injekt.get<UiPreferences>() }
        // SY <--
        // KMK -->
        val relatedMangasInOverflow by uiPreferences.expandRelatedMangas.collectAsState()
        // KMK <--
        return listOf(
            // SY -->
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = persistentListOf(
                    // KMK --> 69 mod SR-3 / SR-4 / SR-5
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.mod69RecentSearchesOn(),
                        title = stringResource(KMR.strings.mod69_recent_searches),
                        subtitle = stringResource(KMR.strings.mod69_recent_searches_summary),
                    ),
                    Preference.PreferenceItem.EditTextPreference(
                        preference = sourcePreferences.mod69BlockedTags(),
                        title = stringResource(KMR.strings.mod69_blocked_tags),
                        subtitle = stringResource(KMR.strings.mod69_blocked_tags_summary),
                    ),
                    Preference.PreferenceItem.CustomPreference(
                        title = stringResource(KMR.strings.mod69_source_presets),
                    ) {
                        Mod69SourcePresetsWidget(sourcePreferences)
                    },
                    // KMK <--
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.relatedMangas,
                        title = stringResource(KMR.strings.pref_source_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_source_related_mangas_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.expandRelatedMangas,
                        title = stringResource(KMR.strings.pref_expand_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_expand_related_mangas_summary),
                        enabled = sourcePreferences.relatedMangas.get(),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.relatedMangasInOverflow,
                        enabled = !relatedMangasInOverflow,
                        title = stringResource(KMR.strings.put_related_mangas_in_overflow),
                        subtitle = stringResource(KMR.strings.put_related_mangas_in_overflow_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showHomeOnRelatedMangas,
                        title = stringResource(KMR.strings.pref_show_home_on_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_show_home_on_related_mangas_summary),
                        enabled = sourcePreferences.relatedMangas.get(),
                    ),
                    // KMK <--
                    run {
                        val count by sourcePreferences.sourcesTabCategories.collectAsState()
                        Preference.PreferenceItem.TextPreference(
                            title = stringResource(MR.strings.action_edit_categories),
                            subtitle = pluralStringResource(MR.plurals.num_categories, count.size, count.size),
                            onClick = {
                                navigator.push(SourceCategoryScreen())
                            },
                        )
                    },
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.sourcesTabCategoriesFilter,
                        title = stringResource(SYMR.strings.pref_source_source_filtering),
                        subtitle = stringResource(SYMR.strings.pref_source_source_filtering_summery),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.useNewSourceNavigation,
                        title = stringResource(SYMR.strings.pref_source_navigation),
                        subtitle = stringResource(SYMR.strings.pref_source_navigation_summery),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.allowLocalSourceHiddenFolders,
                        title = stringResource(SYMR.strings.pref_local_source_hidden_folders),
                        subtitle = stringResource(SYMR.strings.pref_local_source_hidden_folders_summery),
                    ),
                    // KMK --> 69 mod CMP-SR-7
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.mod69ExternalLocal(),
                        title = stringResource(KMR.strings.mod69_external_local),
                        subtitle = stringResource(KMR.strings.mod69_external_local_summary),
                        onValueChanged = { on ->
                            if (on && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                                !android.os.Environment.isExternalStorageManager()
                            ) {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                            android.net.Uri.fromParts("package", context.packageName, null),
                                        ),
                                    )
                                }
                            }
                            true
                        },
                    ),
                    // KMK <--
                ),
            ),
            // KMK --> 69 mod P19 / P21
            run {
                val sourceManager = remember { Injekt.get<tachiyomi.domain.source.service.SourceManager>() }
                val entries = remember {
                    sourceManager.getOnlineSources()
                        .sortedBy { it.name.lowercase() }
                        .associate { it.id.toString() to "${it.name} (${it.lang})" }
                        .toImmutableMap()
                }
                Preference.PreferenceGroup(
                    title = stringResource(KMR.strings.mod69_browse_extras),
                    preferenceItems = persistentListOf(
                        Preference.PreferenceItem.SwitchPreference(
                            preference = sourcePreferences.mod69OpenLatestFirst(),
                            title = stringResource(KMR.strings.mod69_open_latest_first),
                            subtitle = stringResource(KMR.strings.mod69_open_latest_first_summary),
                        ),
                        Preference.PreferenceItem.MultiSelectListPreference(
                            preference = sourcePreferences.mod69ReverseChapterSources(),
                            entries = entries,
                            title = stringResource(KMR.strings.mod69_reverse_chapters),
                            subtitle = stringResource(KMR.strings.mod69_reverse_chapters_summary),
                        ),
                        // B8: source health
                        Preference.PreferenceItem.TextPreference(
                            title = stringResource(KMR.strings.mod69_test_sources),
                            subtitle = stringResource(KMR.strings.mod69_test_sources_summary),
                            onClick = {
                                eu.kanade.tachiyomi.data.Mod69SourceTest.start(context)
                                context.toast(KMR.strings.mod69_test_sources_started)
                            },
                        ),
                        Preference.PreferenceItem.TextPreference(
                            title = stringResource(KMR.strings.mod69_hide_broken),
                            subtitle = stringResource(KMR.strings.mod69_hide_broken_summary),
                            onClick = {
                                val count = eu.kanade.tachiyomi.data.Mod69SourceTest.hideBroken()
                                context.toast(context.stringResource(KMR.strings.mod69_hide_broken_done, count))
                            },
                        ),
                        Preference.PreferenceItem.MultiSelectListPreference(
                            preference = sourcePreferences.mod69NsfwSources(),
                            entries = entries,
                            title = stringResource(KMR.strings.mod69_nsfw_sources),
                            subtitle = stringResource(KMR.strings.mod69_nsfw_sources_summary),
                        ),
                    ),
                )
            },
            // KMK <--
            Preference.PreferenceGroup(
                title = stringResource(SYMR.strings.feed),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.hideFeedTab,
                        title = stringResource(SYMR.strings.pref_hide_feed),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.feedTabInFront,
                        title = stringResource(SYMR.strings.pref_feed_position),
                        subtitle = stringResource(SYMR.strings.pref_feed_position_summery),
                        enabled = hideFeedTab.not(),
                    ),
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryFeedItems,
                        title = stringResource(MR.strings.pref_hide_in_library_items),
                    ),
                    // KMK <--
                ),
            ),
            // SY <--
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryItems,
                        title = stringResource(MR.strings.pref_hide_in_library_items),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.extensionStores),
                        subtitle = pluralStringResource(MR.plurals.num_repos, reposCount.toInt(), reposCount),
                        onClick = {
                            navigator.push(ExtensionStoresScreen())
                        },
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_nsfw_content),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.showNsfwSource,
                        title = stringResource(MR.strings.pref_show_nsfw_source),
                        subtitle = stringResource(MR.strings.requires_app_restart),
                        onValueChanged = {
                            (context as FragmentActivity).authenticate(
                                title = context.stringResource(MR.strings.pref_category_nsfw_content),
                            )
                        },
                    ),
                    Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.parental_controls_info)),
                ),
            ),
        )
    }
}

// KMK -->
/** 69 mod SR-5: save the switched-on sources and languages under a name and switch between sets in one tap. */
@androidx.compose.runtime.Composable
private fun Mod69SourcePresetsWidget(prefs: SourcePreferences) {
    val context = LocalContext.current
    val raw by prefs.mod69SourcePresets().collectAsState()
    val presets = remember(raw) {
        runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonObject
        }.getOrNull() ?: kotlinx.serialization.json.JsonObject(emptyMap())
    }
    var showSave by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var showList by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    eu.kanade.presentation.more.settings.widget.TextPreferenceWidget(
        title = stringResource(KMR.strings.mod69_source_presets),
        subtitle = if (presets.isEmpty()) {
            stringResource(KMR.strings.mod69_source_presets_empty)
        } else {
            presets.keys.joinToString()
        },
        onPreferenceClick = { showList = true },
    )
    fun save(name: String) {
        val entry = kotlinx.serialization.json.buildJsonObject {
            put("langs", kotlinx.serialization.json.JsonArray(prefs.enabledLanguages.get().map { kotlinx.serialization.json.JsonPrimitive(it) }))
            put("disabled", kotlinx.serialization.json.JsonArray(prefs.disabledSources.get().map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }
        prefs.mod69SourcePresets().set(kotlinx.serialization.json.JsonObject(presets + (name to entry)).toString())
    }
    fun apply(name: String) {
        val entry = presets[name] as? kotlinx.serialization.json.JsonObject ?: return
        fun list(key: String) = (entry[key] as? kotlinx.serialization.json.JsonArray).orEmpty()
            .map { (it as kotlinx.serialization.json.JsonPrimitive).content }.toSet()
        prefs.enabledLanguages.set(list("langs"))
        prefs.disabledSources.set(list("disabled"))
        context.toast(context.stringResource(KMR.strings.mod69_source_preset_applied, name))
    }
    if (showList) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showList = false },
            title = { androidx.compose.material3.Text(stringResource(KMR.strings.mod69_source_presets)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    presets.keys.forEach { name ->
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    apply(name)
                                    showList = false
                                },
                                modifier = androidx.compose.ui.Modifier.weight(1f),
                            ) { androidx.compose.material3.Text(name) }
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    prefs.mod69SourcePresets().set(kotlinx.serialization.json.JsonObject(presets - name).toString())
                                },
                            ) { androidx.compose.material3.Text(stringResource(MR.strings.action_delete)) }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showList = false
                        showSave = true
                    },
                ) { androidx.compose.material3.Text(stringResource(KMR.strings.mod69_source_preset_save)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showList = false }) {
                    androidx.compose.material3.Text(stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
    if (showSave) {
        var name by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSave = false },
            title = { androidx.compose.material3.Text(stringResource(KMR.strings.mod69_source_preset_save)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { androidx.compose.material3.Text(stringResource(KMR.strings.mod69_source_preset_name)) },
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        save(name.trim())
                        showSave = false
                    },
                ) { androidx.compose.material3.Text(stringResource(MR.strings.action_save)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showSave = false }) {
                    androidx.compose.material3.Text(stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
}
// KMK <--
