package eu.kanade.domain.chapter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.chapter.repository.ChapterRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.repository.MangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import eu.kanade.tachiyomi.data.database.models.Chapter as DbChapter

// KMK -->
/**
 * 69 mod FRK-19: own names for chapters, and chapters that are hidden for good. Only what is shown changes: the real
 * name stays in the database, because the download folders are named after it.
 */
object Mod69ChapterEdits {

    /**
     * Addresses instead of database ids, so it still fits after restoring a backup. [entrySource] and [entry] are of
     * the entry it was done in, which is another one than [source] and [manga] for a merged entry.
     */
    @Serializable
    data class Edit(
        val source: Long,
        val manga: String,
        val chapter: String,
        val realName: String = "",
        val name: String? = null,
        val isHidden: Boolean = false,
        val wasUnread: Boolean = false,
        val entrySource: Long = source,
        val entry: String = manga,
    )

    /** An [edit] with the ids it has on this phone. */
    data class Found(val edit: Edit, val mangaId: Long, val entryId: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private val pref by lazy { Injekt.get<LibraryPreferences>().mod69ChapterEdits() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** By manga id and chapter address. A Compose state, so names change on the screen at once. */
    private var found by mutableStateOf<Map<Pair<Long, String>, Found>>(emptyMap())

    private val version = MutableStateFlow(0)
    val changes = version.asStateFlow()

    fun start() {
        scope.launch { pref.changes().collectLatest { load(parse(it)) } }
    }

    private fun parse(text: String) = runCatching { json.decodeFromString<List<Edit>>(text) }.getOrDefault(emptyList())

    private suspend fun load(edits: List<Edit>) {
        val repository = Injekt.get<MangaRepository>()
        val ids = mutableMapOf<Pair<Long, String>, Long?>()
        suspend fun id(source: Long, url: String) = ids.getOrPut(source to url) {
            repository.getMangaByUrlAndSourceId(url, source)?.id
        }
        found = edits.mapNotNull { edit ->
            val mangaId = id(edit.source, edit.manga) ?: return@mapNotNull null
            Found(edit, mangaId, id(edit.entrySource, edit.entry) ?: mangaId)
        }.associateBy { it.mangaId to it.edit.chapter }
        version.value++
    }

    private suspend fun save(edits: List<Edit>) {
        load(edits)
        pref.set(json.encodeToString(edits))
    }

    fun name(mangaId: Long, url: String, name: String): String = found[mangaId to url]?.edit?.name ?: name

    fun isHidden(mangaId: Long, url: String): Boolean = found[mangaId to url]?.edit?.isHidden == true

    fun hasName(chapter: Chapter): Boolean = found[chapter.mangaId to chapter.url]?.edit?.name != null

    /** The hidden chapters of the entry with this id. */
    fun hiddenOf(entryId: Long): List<Found> = found.values.filter { it.edit.isHidden && it.entryId == entryId }

    private suspend fun change(entryId: Long, chapters: List<Chapter>, change: (Edit, Chapter) -> Edit) {
        val repository = Injekt.get<MangaRepository>()
        val entry = repository.getMangaById(entryId)
        val all = parse(pref.get()).toMutableList()
        chapters.groupBy { it.mangaId }.forEach { (mangaId, list) ->
            val manga = if (mangaId == entryId) entry else repository.getMangaById(mangaId)
            list.forEach { chapter ->
                val at = all.indexOfFirst {
                    it.source == manga.source && it.manga == manga.url && it.chapter == chapter.url
                }
                val old = all.getOrNull(at) ?: Edit(
                    source = manga.source,
                    manga = manga.url,
                    chapter = chapter.url,
                    realName = chapter.name,
                    entrySource = entry.source,
                    entry = entry.url,
                )
                val new = change(old, chapter)
                if (at >= 0) all.removeAt(at)
                if (new.isHidden || new.name != null) all += new
            }
        }
        save(all)
    }

    /** An empty [name] brings the real one back. */
    suspend fun rename(entryId: Long, chapter: Chapter, name: String) = change(entryId, listOf(chapter)) { edit, real ->
        edit.copy(name = name.trim().takeIf { it.isNotEmpty() && it != real.name })
    }

    /** Hidden chapters also count as read, or the unread number would not fit what you see. */
    suspend fun hide(entryId: Long, chapters: List<Chapter>) {
        change(entryId, chapters) { edit, chapter ->
            if (edit.isHidden) edit else edit.copy(isHidden = true, wasUnread = !chapter.read, realName = chapter.name)
        }
        Injekt.get<UpdateChapter>().awaitAll(chapters.filterNot { it.read }.map { ChapterUpdate(id = it.id, read = true) })
    }

    suspend fun show(list: List<Found>) {
        val back = list.map { it.edit }.toSet()
        save(
            parse(pref.get()).mapNotNull { edit ->
                if (edit !in back) edit else edit.copy(isHidden = false).takeIf { it.name != null }
            },
        )
        val repository = Injekt.get<ChapterRepository>()
        Injekt.get<UpdateChapter>().awaitAll(
            list.filter { it.edit.wasUnread }.mapNotNull {
                val chapter = repository.getChapterByUrlAndMangaId(it.edit.chapter, it.mangaId) ?: return@mapNotNull null
                ChapterUpdate(id = chapter.id, read = false)
            },
        )
    }
}

/** 69 mod FRK-19: the name to show, never the one to look for a download with. */
val Chapter.mod69Name: String get() = Mod69ChapterEdits.name(mangaId, url, name)

val DbChapter.mod69Name: String get() = manga_id?.let { Mod69ChapterEdits.name(it, url, name) } ?: name
// KMK <--
