package eu.kanade.tachiyomi.ui.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod U4: entries that are only in categories hidden by [hidden]. */
internal fun mod69HiddenMangaIds(hidden: Preference<Set<String>>): Flow<Set<Long>> = combine(
    hidden.changes(),
    Injekt.get<GetLibraryManga>().subscribe(),
) { keys, library ->
    val ids = keys.mapNotNull { it.toLongOrNull() }.toSet()
    if (ids.isEmpty()) return@combine emptySet()
    library.filter { entry -> entry.categories.ifEmpty { listOf(0L) }.all { it in ids } }.map { it.manga.id }.toSet()
}.distinctUntilChanged()

/** 69 mod U4: a chip per category; a crossed-out eye = hidden. */
@Composable
internal fun Mod69HiddenCategoryChips(preference: Preference<Set<String>>, modifier: Modifier = Modifier) {
    val categories by produceState(emptyList<Category>()) { value = Injekt.get<GetCategories>().await() }
    val hidden by preference.collectAsState()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        categories.forEach { category ->
            val key = category.id.toString()
            val isHidden = key in hidden
            FilterChip(
                selected = isHidden,
                onClick = {
                    val now = preference.get()
                    preference.set(if (key in now) now - key else now + key)
                },
                label = { Text(if (category.isSystemCategory) stringResource(MR.strings.label_default) else category.name) },
                leadingIcon = if (isHidden) {
                    { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}
// KMK <--
