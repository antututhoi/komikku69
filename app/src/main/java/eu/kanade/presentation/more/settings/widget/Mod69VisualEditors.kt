package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.ui.UiPreferences
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK -->
@Composable
private fun VisualRow(title: StringResource, summary: StringResource, content: @Composable () -> Unit) {
    BasePreferenceWidget(
        title = stringResource(title),
        subcomponent = {
            Column(modifier = Modifier.padding(horizontal = PrefsHorizontalPadding)) {
                Text(
                    stringResource(summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
                content()
            }
        },
    )
}

/** 69 mod: the bottom bar of the app; tap a tab to choose what holding it does. */
@Composable
fun Mod69TabHoldPreference(preferences: UiPreferences, choices: Map<String, String>) {
    val scheme = MaterialTheme.colorScheme
    val tabs = listOf(
        Triple("library", MR.strings.label_library, Icons.Outlined.CollectionsBookmark),
        Triple("updates", MR.strings.label_recent_updates, Icons.Outlined.NewReleases),
        Triple("history", MR.strings.label_recent_manga, Icons.Outlined.History),
        Triple("browse", MR.strings.browse, Icons.Outlined.Explore),
        Triple("more", MR.strings.label_more, Icons.Outlined.MoreHoriz),
    )
    var editing by remember { mutableStateOf<String?>(null) }
    VisualRow(KMR.strings.mod69_tab_hold_title, KMR.strings.mod69_tab_hold_summary) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEach { (tab, name, icon) ->
                val action by remember(tab) { preferences.mod69TabHold(tab) }.collectAsState()
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceContainerHighest)
                        .clickable { editing = tab }
                        .heightIn(min = 124.dp)
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = if (action == "none") scheme.onSurfaceVariant else scheme.primary)
                    Text(
                        stringResource(name),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                    )
                    Text(
                        choices[action].orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (action == "none") scheme.onSurfaceVariant else scheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    editing?.let { tab ->
        val preference = remember(tab) { preferences.mod69TabHold(tab) }
        val current by preference.collectAsState()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(KMR.strings.mod69_tab_hold_for, stringResource(tabs.first { it.first == tab }.second))) },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    choices.forEach { (value, name) ->
                        val pick = {
                            preference.set(value)
                            editing = null
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = pick),
                        ) {
                            RadioButton(selected = value == current, onClick = pick)
                            Text(name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editing = null }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

/** 69 mod: a cover with its badges, and next to it a corner for each of them. */
@Composable
fun Mod69BadgePlacesPreference(preferences: LibraryPreferences) {
    val scheme = MaterialTheme.colorScheme
    val badges = remember {
        listOf(
            Triple("4", KMR.strings.mod69_badge_name_downloads, preferences.mod69BadgeDownloads()),
            Triple("18", KMR.strings.mod69_badge_name_unread, preferences.mod69BadgeUnread()),
            Triple("EN", KMR.strings.mod69_badge_name_language, preferences.mod69BadgeLanguage()),
            Triple("S", KMR.strings.mod69_badge_name_source, preferences.mod69BadgeSource()),
        )
    }
    val colours = listOf(
        scheme.tertiary to scheme.onTertiary,
        scheme.primary to scheme.onPrimary,
        scheme.secondary to scheme.onSecondary,
        scheme.inverseSurface to scheme.inverseOnSurface,
    )
    val places = badges.map { it.third.collectAsState().value }
    VisualRow(KMR.strings.mod69_badge_places, KMR.strings.mod69_badge_places_summary) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(168.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(mod69PictureColours().page)
                    .padding(8.dp),
            ) {
                listOf("start" to Alignment.TopStart, "end" to Alignment.TopEnd).forEach { (corner, alignment) ->
                    Column(
                        horizontalAlignment = if (corner == "start") Alignment.Start else Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.align(alignment),
                    ) {
                        badges.forEachIndexed { i, (text) ->
                            if (places[i] == corner) {
                                Text(
                                    text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colours[i].second,
                                    modifier = Modifier
                                        .background(colours[i].first, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                badges.forEachIndexed { i, (_, name, preference) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(colours[i].first, CircleShape))
                        Text(
                            stringResource(name),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 2.dp),
                        )
                        listOf(
                            Triple("start", Icons.Outlined.NorthWest, KMR.strings.mod69_corner_left),
                            Triple("end", Icons.Outlined.NorthEast, KMR.strings.mod69_corner_right),
                            Triple("hide", Icons.Outlined.VisibilityOff, KMR.strings.mod69_corner_hide),
                        ).forEach { (value, icon, hint) ->
                            val isSelected = places[i] == value
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 38.dp, height = 36.dp)
                                    .clip(RoundedCornerShape(if (isSelected) 18.dp else 10.dp))
                                    .background(if (isSelected) scheme.primary else scheme.surfaceContainerHighest)
                                    .selectable(selected = isSelected, role = Role.RadioButton) { preference.set(value) },
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = stringResource(hint),
                                    tint = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
// KMK <--
