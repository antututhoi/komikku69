package eu.kanade.tachiyomi.ui.browse.source.globalsearch

import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.source.Source
import exh.log.xLogE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import tachiyomi.domain.chapter.service.ChapterRecognition
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Duration.Companion.seconds

// KMK -->
/** 69 mod FRK-06: how many chapters a search result has and which one is the newest. */
object Mod69SearchChapters {

    /** [count] is -1 when the source could not tell. */
    data class Info(val count: Int, val newest: Double?)

    private val requests = Semaphore(4)
    private val state = MutableStateFlow<Map<Long, Info>>(emptyMap())

    /** By entry id, kept until the app is closed or a new check is asked for. */
    val known = state.asStateFlow()

    suspend fun load(manga: Manga) {
        if (manga.id in state.value) return
        requests.withPermit {
            if (manga.id in state.value) return
            val info = withContext(Dispatchers.IO) { ask(manga) }
            state.update { it + (manga.id to info) }
        }
    }

    /** Forgets answers of an older search, so new chapters are seen and the list stays small. */
    fun clear() {
        state.value = emptyMap()
    }

    private suspend fun ask(manga: Manga): Info = try {
        val source = Injekt.get<SourceManager>().get(manga.source) ?: return UNKNOWN
        val chapters = withTimeout(30.seconds) {
            source.getMangaUpdate(manga.toSManga(), emptyList(), fetchDetails = false, fetchChapters = true).chapters
        }
        val numbers = chapters
            .map { ChapterRecognition.parseChapterNumber(manga.title, it.name, it.chapter_number.toDouble()) }
        val real = numbers.filter { it >= 0 }.distinct()
        // The same chapter from two groups counts once; chapters without a number count one each
        Info(count = real.size + numbers.count { it < 0 }, newest = real.maxOrNull())
    } catch (e: TimeoutCancellationException) {
        UNKNOWN
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        xLogE("Chapters of a search result could not be read (source ${manga.source})", e)
        UNKNOWN
    }

    private val UNKNOWN = Info(-1, null)

    /** The result that is most likely the one searched for. */
    fun best(result: SearchItemResult?, query: String?): Manga? {
        val list = (result as? SearchItemResult.Success)?.result ?: return null
        val wanted = query.orEmpty().trim()
        return list.firstOrNull { it.title.equals(wanted, ignoreCase = true) }
            ?: list.firstOrNull { wanted.isNotEmpty() && it.title.contains(wanted, ignoreCase = true) }
            ?: list.firstOrNull()
    }

    /** Sources whose best result has the most chapters first. */
    fun sort(
        items: Map<Source, SearchItemResult>,
        query: String?,
        known: Map<Long, Info>,
    ): List<Pair<Source, SearchItemResult>> = items.toList()
        .sortedByDescending { (_, result) -> best(result, query)?.let { known[it.id]?.count } ?: -2 }
}
// KMK <--
