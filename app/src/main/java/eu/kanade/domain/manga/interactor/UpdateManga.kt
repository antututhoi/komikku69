package eu.kanade.domain.manga.interactor

import eu.kanade.domain.manga.Mod69Removed
import tachiyomi.domain.manga.interactor.FetchInterval
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.repository.MangaRepository
import java.time.Instant
import java.time.ZonedDateTime

class UpdateManga(
    private val mangaRepository: MangaRepository,
    private val fetchInterval: FetchInterval,
) {

    suspend fun await(mangaUpdate: MangaUpdate): Boolean {
        // KMK --> 69 mod FRK-08
        return mod69Remember(listOf(mangaUpdate)) {
            // KMK <--
            mangaRepository.update(mangaUpdate)
        }
    }

    suspend fun awaitAll(mangaUpdates: List<MangaUpdate>): Boolean {
        // KMK --> 69 mod FRK-08
        return mod69Remember(mangaUpdates) {
            // KMK <--
            mangaRepository.updateAll(mangaUpdates)
        }
    }

    // KMK -->
    /** 69 mod FRK-08: notes the entries that [update] takes out of the library. */
    private suspend fun mod69Remember(updates: List<MangaUpdate>, update: suspend () -> Boolean): Boolean {
        val removed = updates.filter { it.favorite == false }.map { it.id }
        if (removed.isEmpty()) return update()
        val entries = Mod69Removed.read(mangaRepository, removed)
        return update().also { done -> if (done) Mod69Removed.add(entries) }
    }
    // KMK <--

    suspend fun awaitUpdateFetchInterval(
        manga: Manga,
        dateTime: ZonedDateTime = ZonedDateTime.now(),
        window: Pair<Long, Long> = fetchInterval.getWindow(dateTime),
    ): Boolean {
        return mangaRepository.update(
            fetchInterval.toMangaUpdate(manga, dateTime, window),
        )
    }

    suspend fun awaitUpdateLastUpdate(mangaId: Long): Boolean {
        return mangaRepository.update(MangaUpdate(id = mangaId, lastUpdate = Instant.now().toEpochMilli()))
    }

    suspend fun awaitUpdateCoverLastModified(mangaId: Long): Boolean {
        return mangaRepository.update(MangaUpdate(id = mangaId, coverLastModified = Instant.now().toEpochMilli()))
    }

    suspend fun awaitUpdateFavorite(mangaId: Long, favorite: Boolean): Boolean {
        val dateAdded = when (favorite) {
            true -> Instant.now().toEpochMilli()
            false -> 0
        }
        // KMK --> 69 mod FRK-08: await() also notes removed entries
        return await(
            // KMK <--
            MangaUpdate(id = mangaId, favorite = favorite, dateAdded = dateAdded),
        )
    }
}
