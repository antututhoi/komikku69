package eu.kanade.tachiyomi.data.library

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.domain.manga.model.Manga
import java.io.File

// KMK -->
/**
 * 69 mod U2: a log of the last library update checks: which entries were checked, which had new
 * chapters, which failed and why, and which were skipped and why. Kept in a small file (last 15 checks).
 */
object Mod69UpdateLog {

    @Serializable
    data class Entry(
        val mangaId: Long,
        val title: String,
        /** "new", "none", "failed" or "skipped". */
        val result: String,
        val count: Int = 0,
        val note: String = "",
    )

    @Serializable
    data class Run(
        val start: Long,
        val end: Long = 0,
        val stopped: Boolean = false,
        val entries: List<Entry> = emptyList(),
    )

    private const val MAX_RUNS = 15
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var current: MutableList<Entry>? = null
    private var currentStart = 0L

    private fun file(context: Context) = File(context.filesDir, "mod69_update_log.json")

    fun read(context: Context): List<Run> = synchronized(lock) {
        runCatching { json.decodeFromString<List<Run>>(file(context).readText()) }.getOrDefault(emptyList())
    }

    fun clear(context: Context) = synchronized(lock) {
        file(context).delete()
        Unit
    }

    fun begin(context: Context, skipped: List<Pair<Manga, String?>>) = synchronized(lock) {
        if (current != null) finishLocked(context, stopped = true)
        currentStart = System.currentTimeMillis()
        current = skipped.map { (manga, why) -> Entry(manga.id, manga.title, "skipped", note = why.orEmpty()) }
            .toMutableList()
    }

    fun discard() = synchronized(lock) {
        current = null
    }

    fun checked(manga: Manga, newChapters: Int) = synchronized(lock) {
        current?.add(Entry(manga.id, manga.title, if (newChapters > 0) "new" else "none", newChapters))
        Unit
    }

    fun failed(manga: Manga, error: String?) = synchronized(lock) {
        current?.add(Entry(manga.id, manga.title, "failed", note = error.orEmpty()))
        Unit
    }

    fun finish(context: Context, stopped: Boolean = false) = synchronized(lock) {
        finishLocked(context, stopped)
    }

    private fun finishLocked(context: Context, stopped: Boolean) {
        val entries = current ?: return
        current = null
        val run = Run(start = currentStart, end = System.currentTimeMillis(), stopped = stopped, entries = entries.toList())
        val runs = (listOf(run) + read(context)).take(MAX_RUNS)
        runCatching { file(context).writeText(json.encodeToString(runs)) }
    }
}
// KMK <--
