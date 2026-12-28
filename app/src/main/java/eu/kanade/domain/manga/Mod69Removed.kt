package eu.kanade.domain.manga

import android.app.Application
import android.content.Context
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-08: entries that were taken out of the library, so they can be put back. */
object Mod69Removed {

    @Serializable
    data class Entry(
        val id: Long,
        val source: Long,
        val url: String,
        val title: String,
        val cover: String? = null,
        val dateAdded: Long = 0,
        val categories: List<Long> = emptyList(),
        val removedAt: Long = 0,
    )

    private const val KEY = "list"
    private const val MAX = 500

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs by lazy {
        Injekt.get<Application>().getSharedPreferences("mod69_removed", Context.MODE_PRIVATE)
    }
    private val state by lazy {
        MutableStateFlow(
            runCatching { json.decodeFromString<List<Entry>>(prefs.getString(KEY, null) ?: "[]") }.getOrDefault(emptyList()),
        )
    }

    /** The last removed first. */
    val entries get() = state.asStateFlow()

    private fun change(block: (List<Entry>) -> List<Entry>) {
        state.update(block)
        prefs.edit().putString(KEY, json.encodeToString(state.value)).apply()
    }

    /** What has to be remembered of these entries, read before they are removed. Skips those not in the library. */
    internal suspend fun read(repository: MangaRepository, ids: List<Long>): List<Entry> = runCatching {
        val getCategories = Injekt.get<GetCategories>()
        val now = System.currentTimeMillis()
        ids.map { repository.getMangaById(it) }
            .filter { it.favorite }
            .map { manga ->
                Entry(
                    id = manga.id,
                    source = manga.source,
                    url = manga.url,
                    title = manga.title,
                    cover = manga.thumbnailUrl,
                    dateAdded = manga.dateAdded,
                    categories = getCategories.await(manga.id).map { it.id }.filter { it != 0L },
                    removedAt = now,
                )
            }
    }.getOrDefault(emptyList())

    internal fun add(new: List<Entry>) {
        if (new.isEmpty()) return
        val keys = new.map { it.source to it.url }.toSet()
        change { old -> (new + old.filterNot { it.source to it.url in keys }).take(MAX) }
    }

    fun forget(entry: Entry) = change { old -> old - entry }

    fun forgetAll() = change { emptyList() }

    /** Entries that came back some other way don't belong in the list anymore. */
    suspend fun tidy() {
        val repository = Injekt.get<MangaRepository>()
        val back = state.value.filter { repository.getMangaByUrlAndSourceId(it.url, it.source)?.favorite == true }
        if (back.isNotEmpty()) change { old -> old - back.toSet() }
    }

    suspend fun restoreIds(ids: Collection<Long>) = restore(state.value.filter { it.id in ids })

    /** Puts them back with their categories and the date they were added. */
    suspend fun restore(list: List<Entry>) {
        val repository = Injekt.get<MangaRepository>()
        val existing = Injekt.get<GetCategories>().await().map { it.id }.toSet()
        list.forEach { entry ->
            // "Clear database" may have deleted it
            val manga = repository.getMangaByUrlAndSourceId(entry.url, entry.source)
                ?: Injekt.get<NetworkToLocalManga>()(
                    Manga.create().copy(
                        source = entry.source,
                        url = entry.url,
                        ogTitle = entry.title,
                        ogThumbnailUrl = entry.cover,
                        updateStrategy = UpdateStrategy.ALWAYS_UPDATE,
                    ),
                )
            repository.update(
                MangaUpdate(
                    id = manga.id,
                    favorite = true,
                    dateAdded = entry.dateAdded.takeIf { it > 0 } ?: System.currentTimeMillis(),
                ),
            )
            Injekt.get<SetMangaCategories>().await(manga.id, entry.categories.filter { it in existing })
        }
        change { old -> old - list.toSet() }
    }
}
// KMK <--
