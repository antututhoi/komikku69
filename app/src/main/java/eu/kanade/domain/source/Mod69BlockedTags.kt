package eu.kanade.domain.source

import eu.kanade.domain.source.service.SourcePreferences
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod SR-4: tags you never want to see. Titles with one of them are hidden in source lists and
 * global search (titles in your library are never hidden). Only works when the source tells the tags
 * in its lists, or after the title was opened once.
 */
object Mod69BlockedTags {
    private val prefs by lazy { Injekt.get<SourcePreferences>() }

    @Volatile private var cacheRaw: String? = null

    @Volatile private var cache: Set<String> = emptySet()

    private fun blocked(preferences: SourcePreferences): Set<String> {
        val raw = preferences.mod69BlockedTags().get()
        if (raw != cacheRaw) {
            cache = raw.split(',', '\n').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
            cacheRaw = raw
        }
        return cache
    }

    fun isBlocked(manga: Manga, preferences: SourcePreferences = prefs): Boolean {
        if (manga.favorite) return false
        val tags = blocked(preferences)
        if (tags.isEmpty()) return false
        return manga.genre.orEmpty().any { it.trim().lowercase() in tags }
    }
}
// KMK <--
