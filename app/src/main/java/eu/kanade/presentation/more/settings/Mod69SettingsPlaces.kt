package eu.kanade.presentation.more.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod: where you were in each settings page, and which groups you folded. Both stay until you change them. */
object Mod69SettingsPlaces {
    private val store by lazy { Injekt.get<PreferenceStore>() }
    private val saved by lazy { store.getStringSet(Preference.appStateKey("mod69_settings_places"), emptySet()) }

    /** "page|group" for every folded group. */
    val folded: Preference<Set<String>> by lazy {
        store.getStringSet(Preference.appStateKey("mod69_settings_folded"), emptySet())
    }

    private val places by lazy {
        saved.get().mapNotNull { line ->
            val parts = line.split('|')
            val first = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            parts[0] to (first to (parts.getOrNull(2)?.toIntOrNull() ?: 0))
        }.toMap().toMutableMap()
    }

    operator fun get(key: String): Pair<Int, Int> = places[key] ?: (0 to 0)

    operator fun set(key: String, place: Pair<Int, Int>) {
        if (places[key] == place) return
        places[key] = place
        saved.set(places.map { (name, at) -> "$name|${at.first}|${at.second}" }.toSet())
    }

    fun fold(keys: Collection<String>, isFolded: Boolean) {
        folded.set(if (isFolded) folded.get() + keys else folded.get() - keys.toSet())
    }
}

@Composable
private fun <T : Any> remembered(key: String?, make: (Pair<Int, Int>) -> T, read: (T) -> Pair<Int, Int>): T {
    val state = remember(key) { make(key?.let { Mod69SettingsPlaces[it] } ?: (0 to 0)) }
    if (key != null) {
        LaunchedEffect(state) {
            snapshotFlow { read(state) }.drop(1).collectLatest {
                delay(400)
                Mod69SettingsPlaces[key] = it
            }
        }
        DisposableEffect(state) { onDispose { Mod69SettingsPlaces[key] = read(state) } }
    }
    return state
}

/** A list that opens where it was left. [key] is the name of the page, null forgets the place. */
@Composable
fun rememberMod69ListState(key: String?): LazyListState = remembered(
    key,
    { (index, offset) -> LazyListState(index, offset) },
    { it.firstVisibleItemIndex to it.firstVisibleItemScrollOffset },
)

@Composable
fun rememberMod69ScrollState(key: String?): ScrollState = remembered(key, { ScrollState(it.first) }, { it.value to 0 })

/** The title of a group with an arrow; a tap folds the group or opens it. */
@Composable
fun Mod69FoldHeader(title: String, isFolded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (isFolded) -90f else 0f, label = "arrow")
    val colour = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(title, color = colour, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = stringResource(if (isFolded) KMR.strings.mod69_fold_open else KMR.strings.mod69_fold_close),
            tint = colour,
            modifier = Modifier.rotate(turn),
        )
    }
}

/** A part of a panel that can be folded; it stays the way it was left. */
@Composable
fun Mod69FoldPart(page: String, title: StringResource, name: String, content: @Composable () -> Unit) {
    val folded by Mod69SettingsPlaces.folded.collectAsState()
    val key = "$page|$name"
    Column {
        Mod69FoldHeader(stringResource(title), key in folded, { Mod69SettingsPlaces.fold(listOf(key), key !in folded) })
        if (key !in folded) content()
    }
}

/** Two buttons that fold or open all groups. */
@Composable
fun Mod69FoldAll(keys: List<String>, modifier: Modifier = Modifier) {
    val folded by Mod69SettingsPlaces.folded.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        listOf(
            Triple(true, Icons.Rounded.UnfoldLess, KMR.strings.mod69_queue_fold_all),
            Triple(false, Icons.Rounded.UnfoldMore, KMR.strings.mod69_queue_open_all),
        ).forEach { (isFolding, icon, title) ->
            FilledTonalButton(
                enabled = keys.any { (it in folded) != isFolding },
                onClick = { Mod69SettingsPlaces.fold(keys, isFolding) },
                modifier = Modifier.weight(1f),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(stringResource(title))
            }
        }
    }
}
// KMK <--
