package tachiyomi.domain.history.interactor

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.history.model.History
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.history.repository.HistoryRepository

class GetHistory(
    private val repository: HistoryRepository,
) {

    suspend fun await(mangaId: Long): List<History> {
        return repository.getHistoryByMangaId(mangaId)
    }

    // KMK -->
    fun mod69Subscribe(mangaId: Long): Flow<List<History>> = repository.mod69SubscribeByMangaId(mangaId)
    // KMK <--

    fun subscribe(
        query: String,
        // KMK -->
        unfinishedManga: Boolean?,
        unfinishedChapter: Boolean?,
        nonLibraryEntries: Boolean?,
        mod69EveryChapter: Boolean = false,
        // KMK <--
    ): Flow<List<HistoryWithRelations>> {
        return repository.getHistory(
            query,
            // KMK -->
            unfinishedManga,
            unfinishedChapter,
            nonLibraryEntries,
            mod69EveryChapter,
            // KMK <--
        )
    }
}
