package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.library.LibraryItem
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.Badge
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod L9: the badges of a library cover, each in the corner the user picked
 * ("start" = top left, "end" = top right, "hide").
 */
@Composable
internal fun RowScope.Mod69Badges(libraryItem: LibraryItem, side: String) {
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val downloads by prefs.mod69BadgeDownloads().collectAsState()
    val unread by prefs.mod69BadgeUnread().collectAsState()
    val language by prefs.mod69BadgeLanguage().collectAsState()
    val source by prefs.mod69BadgeSource().collectAsState()

    if (downloads == side) DownloadsBadge(count = libraryItem.downloadCount)
    if (unread == side) {
        UnreadBadge(
            count = libraryItem.unreadCount,
            readCount = libraryItem.libraryManga.readCount,
            totalChapters = libraryItem.libraryManga.totalChapters,
        )
    }
    if (language == side) {
        LanguageBadge(
            isLocal = libraryItem.isLocal,
            sourceLanguage = libraryItem.sourceLanguage,
            useLangIcon = libraryItem.useLangIcon,
        )
    }
    if (source == side) SourceIconBadge(source = libraryItem.source)
    // S6: in the library twice (same title)
    if (side == "start" && libraryItem.id in LocalMod69Duplicates.current) {
        Badge(
            text = stringResource(KMR.strings.mod69_badge_duplicate),
            color = MaterialTheme.colorScheme.error,
            textColor = MaterialTheme.colorScheme.onError,
        )
    }
    // pinned to the top of this category: a pin badge first in the top-left corner
    if (side == "start") {
        val pinned by prefs.mod69PinnedEntries().collectAsState()
        val categoryId = LocalMod69CategoryId.current
        if (categoryId != null && "$categoryId|${libraryItem.libraryManga.manga.id}" in pinned) {
            Badge(
                imageVector = Icons.Filled.PushPin,
                color = MaterialTheme.colorScheme.primary,
                iconColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

/** 69 mod S6: ids of library entries that are in the library more than once. */
val LocalMod69Duplicates = compositionLocalOf<Set<Long>> { emptySet() }

/** 69 mod: the category whose page is being drawn (for the pin badge). */
val LocalMod69CategoryId = compositionLocalOf<Long?> { null }
// KMK <--

// KMK -->
/** 69 mod: how far the entry is read (0..1), drawn as a bar under the cover. Null = no bar. */
val LocalMod69CoverProgress = compositionLocalOf<Float?> { null }

/** Gives the covers inside [content] the reading progress bar of [libraryItem] when "Progress bar" is picked. */
@Composable
fun Mod69CoverProgress(libraryItem: LibraryItem, content: @Composable () -> Unit) {
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val style by prefs.mod69BadgeStyle().collectAsState()
    val total = libraryItem.libraryManga.totalChapters
    val progress = if (style == "bar" && total > 0) {
        (libraryItem.libraryManga.readCount.toFloat() / total).coerceIn(0f, 1f)
    } else {
        null
    }
    CompositionLocalProvider(LocalMod69CoverProgress provides progress, content = content)
}

/** What lies at the bottom of a cover moves up by this, so the bar never touches it. */
@Composable
internal fun mod69BarRoom(): Dp = if (LocalMod69CoverProgress.current != null) 5.dp else 0.dp

/** The bar itself, at the bottom of a cover box. Uses the app theme colour. */
@Composable
fun BoxScope.Mod69CoverProgressBar(progress: Float?) {
    if (progress == null) return
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            // inside the outline of the cover and clear of its round corners
            .padding(start = 10.dp, end = 10.dp, bottom = 4.dp)
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.6f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
// KMK <--
