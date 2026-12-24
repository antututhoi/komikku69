package eu.kanade.tachiyomi.ui.mod69.novel

import android.app.Application
import android.content.Context
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.notification.Mod69Progress
import eu.kanade.tachiyomi.jsplugin.source.JsSource
import eu.kanade.tachiyomi.source.model.Page
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

// KMK -->
/**
 * 69 mod CMP-OT-2 (step 2d): downloaded novel chapters. Text needs no page queue like manga, so novels have their own
 * small one: one chapter at a time, plain files in the app's storage, one per chapter.
 */
object Mod69NovelDownloads {

    private data class Task(val manga: Manga, val chapter: Chapter)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = ArrayDeque<Task>()
    private var worker: Job? = null

    /** State of the chapters that are waiting, downloading or failed. Also changes when a file is added or removed. */
    data class Snapshot(val active: Map<Long, Download.State> = emptyMap(), val version: Int = 0)

    private val _changes = MutableStateFlow(Snapshot())
    val changes: StateFlow<Snapshot> = _changes.asStateFlow()

    fun file(context: Context, mangaId: Long, chapterId: Long) =
        File(context.filesDir, "mod69_novel_chapters/$mangaId/$chapterId.html")

    fun isDownloaded(context: Context, mangaId: Long, chapterId: Long) = file(context, mangaId, chapterId).exists()

    fun count(context: Context, mangaId: Long): Int =
        File(context.filesDir, "mod69_novel_chapters/$mangaId").list()?.count { it.endsWith(".html") } ?: 0

    fun state(context: Context, chapter: Chapter): Download.State =
        _changes.value.active[chapter.id]
            ?: if (isDownloaded(context, chapter.mangaId, chapter.id)) {
                Download.State.DOWNLOADED
            } else {
                Download.State.NOT_DOWNLOADED
            }

    suspend fun fetch(source: JsSource, chapter: Chapter): String = source.fetchPageText(Page(0, chapter.url))

    /** Adds the chapters that aren't downloaded or waiting yet, in the given order. */
    fun download(manga: Manga, chapters: List<Chapter>, first: Boolean = false) {
        val context = Injekt.get<Application>()
        synchronized(queue) {
            if (first) queue.removeAll { task -> chapters.any { it.id == task.chapter.id } }
            val waiting = queue.mapTo(HashSet()) { it.chapter.id }
            val add = chapters.filter {
                it.id !in waiting &&
                    _changes.value.active[it.id] != Download.State.DOWNLOADING &&
                    !isDownloaded(context, manga.id, it.id)
            }.map { Task(manga, it) }
            if (first) queue.addAll(0, add) else queue.addAll(add)
            _changes.update { s -> s.copy(active = s.active + add.associate { it.chapter.id to Download.State.QUEUE }) }
            if (worker?.isActive != true && queue.isNotEmpty()) worker = scope.launch { work(context) }
        }
    }

    /** Waits until nothing is left to download, so a background update isn't stopped halfway. */
    suspend fun awaitAll() {
        while (true) {
            val job = synchronized(queue) { worker }?.takeIf { it.isActive } ?: return
            job.join()
        }
    }

    /** Takes a waiting (or failed) chapter off the list. One being downloaded right now is dropped when it arrives. */
    fun cancel(chapterIds: Collection<Long>) {
        synchronized(queue) {
            queue.removeAll { it.chapter.id in chapterIds }
            _changes.update { it.copy(active = it.active - chapterIds.toSet()) }
        }
    }

    fun delete(context: Context, mangaId: Long, chapterIds: Collection<Long>) {
        cancel(chapterIds)
        chapterIds.forEach { file(context, mangaId, it).delete() }
        _changes.update { it.copy(version = it.version + 1) }
    }

    fun deleteAll(context: Context, mangaId: Long) {
        cancel(synchronized(queue) { queue.filter { it.manga.id == mangaId }.map { it.chapter.id } })
        File(context.filesDir, "mod69_novel_chapters/$mangaId").deleteRecursively()
        _changes.update { it.copy(version = it.version + 1) }
    }

    private fun save(context: Context, mangaId: Long, chapterId: Long, html: String) {
        val target = file(context, mangaId, chapterId)
        target.parentFile?.mkdirs()
        // written beside it first, so a chapter cut off halfway never counts as downloaded
        val temp = File(target.parentFile, "$chapterId.tmp")
        temp.writeText(html)
        if (!temp.renameTo(target)) {
            temp.delete()
            error("Couldn't save the chapter")
        }
    }

    private suspend fun work(context: Context) {
        val p = Mod69Progress
        val id = p.ID_NOVEL_DOWNLOAD
        val title = "Downloading novel chapters"
        p.start(context, id, title)
        var done = 0
        val failed = mutableListOf<String>()
        var lastError = ""
        while (true) {
            val task = synchronized(queue) {
                if (p.isStopped(id)) {
                    val ids = queue.map { it.chapter.id }.toSet()
                    queue.clear()
                    _changes.update { it.copy(active = it.active - ids) }
                }
                queue.removeFirstOrNull()?.also { t ->
                    _changes.update { it.copy(active = it.active + (t.chapter.id to Download.State.DOWNLOADING)) }
                } ?: run {
                    worker = null
                    null
                }
            } ?: break
            val chapter = task.chapter
            val total = done + failed.size + 1 + synchronized(queue) { queue.size }
            p.update(context, id, title, "${task.manga.title}\n${chapter.name}", done + failed.size, total)
            val result = runCatching {
                val source = Injekt.get<SourceManager>().get(task.manga.source) as? JsSource
                    ?: error("The plugin of this novel isn't installed")
                val html = fetch(source, chapter)
                if (mod69Paragraphs(html).isEmpty()) error("The site sent an empty chapter")
                html
            }
            // cancelled or deleted while it was loading: don't keep it
            val wanted = _changes.value.active[chapter.id] == Download.State.DOWNLOADING
            val saved = result.mapCatching { if (wanted) save(context, task.manga.id, chapter.id, it) }
            if (saved.isSuccess) {
                if (wanted) done++
                _changes.update { it.copy(active = it.active - chapter.id, version = it.version + 1) }
            } else {
                val e = saved.exceptionOrNull()
                logcat(LogPriority.ERROR, e) { "69: novel chapter ${chapter.name} failed" }
                lastError = e?.message.orEmpty()
                failed += chapter.name
                if (wanted) _changes.update { it.copy(active = it.active + (chapter.id to Download.State.ERROR)) }
            }
            // a short rest between chapters: text sites block fast readers quickly
            delay(PAUSE)
        }
        p.finish(
            context,
            id,
            "Novel chapters downloaded",
            listOfNotNull(
                "Downloaded: $done",
                "Failed: ${failed.size}".takeIf { failed.isNotEmpty() },
                "Reason: $lastError".takeIf { failed.isNotEmpty() && lastError.isNotBlank() },
            ),
        )
    }

    private val PAUSE = 700.milliseconds
}
// KMK <--
