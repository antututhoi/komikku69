package eu.kanade.tachiyomi.extension

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// KMK -->
/**
 * 69 mod SR-2: extensions that are installed but could not be loaded, with the reason,
 * so Browse → Extensions can show them instead of leaving them out silently.
 */
object Mod69BrokenExtensions {

    enum class Reason {
        NoVersion,
        WrongLib,
        NotSigned,
        Adult,
        LoadFailed,
        Crashed,
        NotFound,
    }

    data class Item(
        val pkgName: String,
        val name: String,
        val version: String,
        val reason: Reason,
        val detail: String,
    )

    private val items = MutableStateFlow<Map<String, Item>>(emptyMap())
    val flow: StateFlow<Map<String, Item>> = items.asStateFlow()

    fun report(pkgName: String, name: String, version: String?, reason: Reason, detail: String) {
        items.update { it + (pkgName to Item(pkgName, name, version.orEmpty(), reason, detail)) }
    }

    fun loaded(pkgName: String) {
        items.update { it - pkgName }
    }

    fun clear() {
        items.value = emptyMap()
    }

    fun errorText(e: Throwable): String =
        e.stackTraceToString().lineSequence().take(12).joinToString("\n")
}
// KMK <--
