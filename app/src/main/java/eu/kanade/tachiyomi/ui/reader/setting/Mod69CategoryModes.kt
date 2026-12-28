package eu.kanade.tachiyomi.ui.reader.setting

import tachiyomi.domain.category.interactor.GetCategories
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-18: a reading mode for every category. */
object Mod69CategoryModes {

    fun all(prefs: ReaderPreferences): Map<Long, Int> = parse(prefs.mod69CategoryModes().get())

    fun parse(saved: Set<String>): Map<Long, Int> = saved.mapNotNull {
        val id = it.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
        val mode = it.substringAfter(':').toIntOrNull() ?: return@mapNotNull null
        id to mode
    }.toMap()

    /** [ReadingMode.DEFAULT] = no mode of its own. */
    fun set(prefs: ReaderPreferences, categoryId: Long, mode: ReadingMode) {
        val new = all(prefs) - categoryId +
            if (mode == ReadingMode.DEFAULT) emptyMap() else mapOf(categoryId to mode.flagValue)
        prefs.mod69CategoryModes().set(new.map { (id, value) -> "$id:$value" }.toSet())
    }

    /** With more than one category, the first one in the library's order that has a mode counts. */
    suspend fun of(mangaId: Long, prefs: ReaderPreferences): Int? {
        val modes = all(prefs).ifEmpty { return null }
        return Injekt.get<GetCategories>().await(mangaId)
            .sortedBy { it.order }
            // An entry without a category is in "Default"
            .map { it.id }
            .ifEmpty { listOf(0L) }
            .firstNotNullOfOrNull { modes[it] }
    }
}
// KMK <--
