package eu.kanade.tachiyomi.jsplugin

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod CMP-OT-2: which sources are novel plugins. Remembered on the phone too, so entries keep counting as novels
 * after their plugin is uninstalled (they stay on the Novels side instead of moving into the manga library).
 */
object Mod69NovelSources {
    private val prefs by lazy {
        Injekt.get<Application>().getSharedPreferences("mod69_novel_sources", Context.MODE_PRIVATE)
    }

    @Volatile
    private var known: Set<Long>? = null

    fun ids(): Set<Long> {
        val saved = known ?: prefs.getStringSet("ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
            .also { known = it }
        val live = runCatching { Injekt.get<JsPluginManager>().jsSources.value.map { it.id } }.getOrDefault(emptyList())
        if (live.any { it !in saved }) remember(live)
        return saved + live
    }

    fun isNovel(sourceId: Long) = sourceId in ids()

    @Synchronized
    fun remember(ids: Collection<Long>) {
        val all = (known ?: emptySet()) + prefs.getStringSet("ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() } + ids
        known = all
        prefs.edit { putStringSet("ids", all.map { it.toString() }.toSet()) }
    }
}
// KMK <--
