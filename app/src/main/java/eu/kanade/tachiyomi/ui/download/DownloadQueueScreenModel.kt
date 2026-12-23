package eu.kanade.tachiyomi.ui.download

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.model.Download
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK --> 69 mod: the queue is grouped by entry (it was by source), each entry can be folded
class DownloadQueueScreenModel(
    private val downloadManager: DownloadManager = Injekt.get(),
) : ScreenModel {

    data class Entry(val manga: Manga, val sourceName: String, val downloads: List<Download>)

    val state = downloadManager.queueState
        .map(::group)
        .stateIn(screenModelScope, SharingStarted.Eagerly, group(downloadManager.queueState.value))

    val paused = downloadManager.mod69Paused
    val done = downloadManager.mod69Done

    val isDownloaderRunning = downloadManager.isDownloaderRunning
        .stateIn(screenModelScope, SharingStarted.WhileSubscribed(5000), false)

    private fun group(downloads: List<Download>): List<Entry> = downloads
        .groupBy { it.manga.id }
        .map { (_, list) -> Entry(list.first().manga, list.first().source.name, list) }

    fun startDownloads() = downloadManager.startDownloads()

    fun pauseDownloads() = downloadManager.pauseDownloads()

    fun clearQueue() = downloadManager.clearQueue()

    fun reorder(entries: List<Entry>) = downloadManager.reorderQueue(entries.flatMap { it.downloads })

    fun cancel(downloads: List<Download>) = downloadManager.cancelQueuedDownloads(downloads)

    fun setPaused(downloads: List<Download>, paused: Boolean) = downloadManager.mod69SetPaused(downloads, paused)

    fun moveEntry(entry: Entry, toTop: Boolean) {
        val others = state.value.filter { it.manga.id != entry.manga.id }
        val current = state.value.firstOrNull { it.manga.id == entry.manga.id } ?: return
        reorder(if (toTop) listOf(current) + others else others + current)
    }

    fun moveChapter(download: Download, toTop: Boolean) {
        reorder(
            state.value.map { entry ->
                if (entry.manga.id != download.manga.id) return@map entry
                val others = entry.downloads - download
                entry.copy(downloads = if (toTop) listOf(download) + others else others + download)
            },
        )
    }

    fun <R : Comparable<R>> sort(selector: (Download) -> R, reverse: Boolean) {
        reorder(
            state.value.map { entry ->
                val sorted = entry.downloads.sortedBy(selector)
                entry.copy(downloads = if (reverse) sorted.reversed() else sorted)
            },
        )
    }
}
// KMK <--
