package tachiyomi.domain.manga.interactor

import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaWithChapterCount
import tachiyomi.domain.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class GetDuplicateLibraryManga(
    private val mangaRepository: MangaRepository,
) {

    suspend operator fun invoke(manga: Manga): List<MangaWithChapterCount> {
        // KMK --> 69 mod L1: the warning can be turned off, and its list ordered
        val prefs = Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>()
        if (!prefs.mod69DuplicateWarning().get()) return emptyList()
        val found = mangaRepository.getDuplicateLibraryManga(manga.id, manga.title.lowercase())
        return when (prefs.mod69DuplicateOrder().get()) {
            "az" -> found.sortedBy { it.manga.title.lowercase() }
            "chapters" -> found.sortedByDescending { it.chapterCount }
            else -> found
        }
        // KMK <--
    }
}
