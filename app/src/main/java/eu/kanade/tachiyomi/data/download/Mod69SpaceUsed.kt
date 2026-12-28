package eu.kanade.tachiyomi.data.download

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import com.hippo.unifile.UniFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.manga.interactor.GetAllManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import kotlin.coroutines.coroutineContext

// KMK -->
/** 69 mod FRK-09: how much space the downloads of each entry take. */
object Mod69SpaceUsed {

    data class Item(val manga: Manga, val chapters: Int, val bytes: Long, val categoryId: Long)

    /** [total] is the number of entries to measure, [items] those that are done. */
    data class State(val items: List<Item> = emptyList(), val total: Int = -1)

    private val context by lazy { Injekt.get<Application>() }

    fun measure(): Flow<State> = flow {
        val manager = Injekt.get<DownloadManager>()
        val provider = Injekt.get<DownloadProvider>()
        val sources = Injekt.get<SourceManager>()
        val getCategories = Injekt.get<GetCategories>()
        val entries = Injekt.get<GetAllManga>().await()
            .filter { !it.isLocal() }
            .map { it to manager.getDownloadCount(it) }
            .filter { it.second > 0 }
            // Most chapters first, so the big ones show up early
            .sortedByDescending { it.second }
        emit(State(total = entries.size))
        val seen = mutableSetOf<Uri>()
        val items = mutableListOf<Item>()
        var shownAt = 0L
        entries.forEach { (manga, chapters) ->
            val folder = provider.findMangaDir(manga.ogTitle, sources.getOrStub(manga.source))
            // The same title twice in one source shares one folder
            if (folder != null && seen.add(folder.uri)) {
                val category = getCategories.await(manga.id).minByOrNull { it.order }?.id ?: 0L
                items += Item(manga, chapters, size(folder), category)
            }
            val now = System.currentTimeMillis()
            if (now - shownAt > 300) {
                shownAt = now
                emit(State(items.toList(), entries.size))
            }
        }
        emit(State(items.toList(), items.size))
    }.flowOn(Dispatchers.IO)

    /** Asks for each folder once instead of for each file, which is many times faster with a picked folder. */
    suspend fun size(folder: UniFile): Long {
        folder.filePath?.let(::File)?.takeIf { it.canRead() && it.listFiles() != null }?.let { return size(it) }
        if (!DocumentsContract.isDocumentUri(context, folder.uri)) {
            return folder.listFiles().orEmpty().sumOf { if (it.isDirectory) size(it) else it.length() }
        }
        return size(folder.uri, DocumentsContract.getDocumentId(folder.uri))
    }

    private suspend fun size(folder: File): Long {
        coroutineContext.ensureActive()
        return folder.listFiles().orEmpty().sumOf { if (it.isDirectory) size(it) else it.length() }
    }

    private suspend fun size(tree: Uri, id: String): Long {
        coroutineContext.ensureActive()
        var bytes = 0L
        val folders = mutableListOf<String>()
        try {
            context.contentResolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        folders += cursor.getString(0)
                    } else {
                        bytes += cursor.getLong(2)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Removed while it was measured
        }
        return bytes + folders.sumOf { size(tree, it) }
    }
}
// KMK <--
