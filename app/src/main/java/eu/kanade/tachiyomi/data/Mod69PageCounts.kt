package eu.kanade.tachiyomi.data

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod CMP-H1: how many pages a chapter has, remembered when it is read, to show how far you are in percent. */
object Mod69PageCounts {
    private val prefs by lazy {
        Injekt.get<Application>().getSharedPreferences("mod69_page_counts", Context.MODE_PRIVATE)
    }

    fun save(chapterId: Long, pages: Int) {
        val key = chapterId.toString()
        if (pages > 0 && prefs.getInt(key, 0) != pages) prefs.edit { putInt(key, pages) }
    }

    /** 0..100, or null when the number of pages is not known. */
    fun percent(chapterId: Long, read: Boolean, lastPageRead: Long): Int? {
        if (read) return 100
        val pages = prefs.getInt(chapterId.toString(), 0)
        if (pages <= 0) return null
        return ((lastPageRead + 1) * 100 / pages).toInt().coerceIn(0, 100)
    }
}
// KMK <--
