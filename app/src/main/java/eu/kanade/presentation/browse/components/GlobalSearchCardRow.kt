package eu.kanade.presentation.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.library.components.CommonMangaItemDefaults
import eu.kanade.presentation.library.components.MangaComfortableGridItem
import eu.kanade.presentation.manga.components.RatioSwitchToPanorama
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.Mod69SearchChapters
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun GlobalSearchCardRow(
    titles: List<Manga>,
    getManga: @Composable (Manga) -> State<Manga>,
    onClick: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
    // KMK -->
    selection: List<Manga>,
    mod69Chapters: Boolean = false,
    // KMK <--
) {
    if (titles.isEmpty()) {
        EmptyResultItem()
        return
    }

    LazyRow(
        contentPadding = PaddingValues(MaterialTheme.padding.small),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        items(titles) {
            val title by getManga(it)
            // KMK --> 69 mod FRK-06
            Column {
                // KMK <--
                MangaItem(
                    title = title.title,
                    cover = title.asMangaCover(),
                    isFavorite = title.favorite,
                    onClick = { onClick(title) },
                    onLongClick = { onLongClick(title) },
                    // KMK -->
                    isSelected = selection.fastAny { selected -> selected.id == title.id },
                )
                if (mod69Chapters) Mod69ChapterCount(title)
            }
            // KMK <--
        }
    }
}

// KMK -->
/** 69 mod FRK-06: "120 ch. · newest 118.5" under a search result. */
@Composable
private fun Mod69ChapterCount(manga: Manga) {
    val known by Mod69SearchChapters.known.collectAsState()
    LaunchedEffect(manga.id, known.isEmpty()) { Mod69SearchChapters.load(manga) }
    val info = known[manga.id]
    Text(
        text = when {
            info == null -> "…"
            info.count < 0 -> stringResource(KMR.strings.mod69_search_chapters_unknown)
            else -> buildString {
                append(stringResource(KMR.strings.mod69_search_chapters_count, info.count))
                info.newest?.let {
                    append("\n")
                    append(stringResource(KMR.strings.mod69_search_chapters_newest, formatChapterNumber(it)))
                }
            }
        },
        style = MaterialTheme.typography.labelSmall,
        color = if ((info?.count ?: -1) > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        minLines = 2,
        modifier = Modifier.width(96.dp).padding(horizontal = 4.dp),
    )
}
// KMK <--

@Composable
internal fun MangaItem(
    title: String,
    cover: MangaCover,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    // KMK -->
    isSelected: Boolean = false,
    usePanoramaCover: Boolean? = null,
    // KMK <--
) {
    // KMK -->
    val panoramaCover = usePanoramaCover ?: Injekt.get<UiPreferences>().usePanoramaCoverFlow.collectAsState().value
    val coverRatio = remember { mutableFloatStateOf(1f) }
    // KMK <--
    Box(
        modifier = Modifier.width(
            // KMK -->
            if (panoramaCover && coverRatio.floatValue <= RatioSwitchToPanorama) 205.dp else 96.dp,
            // KMK <--
        ),
    ) {
        MangaComfortableGridItem(
            title = title,
            titleMaxLines = 3,
            coverData = cover,
            coverBadgeStart = {
                InLibraryBadge(enabled = isFavorite)
            },
            // KMK -->
            isSelected = isSelected,
            coverRatio = coverRatio,
            usePanoramaCover = panoramaCover,
            fitToPanoramaCover = true,
            // KMK <--
            coverAlpha = if (isFavorite) CommonMangaItemDefaults.BrowseFavoriteCoverAlpha else 1f,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
}

@Composable
internal fun EmptyResultItem() {
    Text(
        text = stringResource(MR.strings.no_results_found),
        modifier = Modifier
            .padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.small,
            ),
    )
}
