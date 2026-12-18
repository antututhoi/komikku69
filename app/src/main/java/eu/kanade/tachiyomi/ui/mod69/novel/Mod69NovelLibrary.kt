package eu.kanade.tachiyomi.ui.mod69.novel

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

// KMK -->
/**
 * 69 mod CMP-UI-4 (step 1c): the novel library's own data (categories, sort and filter) in its own file.
 * Books still come from your novel folder; progress and history stay where the reader keeps them.
 */
object Mod69NovelLibrary {

    @Serializable
    data class Store(
        val categories: List<String> = emptyList(),
        /** Book link → its categories. */
        val books: Map<String, List<String>> = emptyMap(),
        val sort: String = SORT_TITLE,
        val filter: String = FILTER_ALL,
    )

    const val SORT_TITLE = "title"
    const val SORT_RECENT = "recent"
    const val SORT_PROGRESS = "progress"

    const val FILTER_ALL = "all"
    const val FILTER_UNREAD = "unread"
    const val FILTER_READING = "reading"
    const val FILTER_FINISHED = "finished"

    private val json = Json { ignoreUnknownKeys = true }
    private val stateFlow = MutableStateFlow<Store?>(null)

    fun file(context: Context) = File(context.filesDir, "mod69_novel_library.json")

    fun state(context: Context): StateFlow<Store?> {
        if (stateFlow.value == null) {
            synchronized(this) {
                if (stateFlow.value == null) {
                    stateFlow.value = runCatching { json.decodeFromString<Store>(file(context).readText()) }.getOrDefault(Store())
                }
            }
        }
        return stateFlow.asStateFlow()
    }

    fun get(context: Context) = state(context).value ?: Store()

    /** Reads the file again (after a restore). */
    fun reload(context: Context) {
        stateFlow.value = runCatching { json.decodeFromString<Store>(file(context).readText()) }.getOrDefault(Store())
    }

    @Synchronized
    private fun edit(context: Context, change: (Store) -> Store) {
        val new = change(get(context))
        stateFlow.value = new
        runCatching {
            val f = file(context)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(new))
            tmp.renameTo(f)
        }
    }

    fun categoriesOf(context: Context, uri: String) = get(context).books[uri].orEmpty()

    fun setCategories(context: Context, uri: String, categories: List<String>) = edit(context) { s ->
        s.copy(books = if (categories.isEmpty()) s.books - uri else s.books + (uri to categories))
    }

    fun addCategory(context: Context, name: String) = edit(context) { s ->
        val n = name.trim()
        if (n.isEmpty() || n in s.categories) s else s.copy(categories = s.categories + n)
    }

    fun renameCategory(context: Context, old: String, new: String) = edit(context) { s ->
        val n = new.trim()
        if (n.isEmpty() || n in s.categories) {
            s
        } else {
            s.copy(
                categories = s.categories.map { if (it == old) n else it },
                books = s.books.mapValues { (_, cats) -> cats.map { if (it == old) n else it } },
            )
        }
    }

    fun deleteCategory(context: Context, name: String) = edit(context) { s ->
        s.copy(
            categories = s.categories - name,
            books = s.books.mapValues { (_, cats) -> cats - name }.filterValues { it.isNotEmpty() },
        )
    }

    fun moveCategory(context: Context, name: String, up: Boolean) = edit(context) { s ->
        val list = s.categories.toMutableList()
        val i = list.indexOf(name)
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) s else s.copy(categories = list.apply { add(j, removeAt(i)) })
    }

    fun setSort(context: Context, sort: String) = edit(context) { it.copy(sort = sort) }

    fun setFilter(context: Context, filter: String) = edit(context) { it.copy(filter = filter) }
}
// KMK <--
