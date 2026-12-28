package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.ui.reader.model.InsertPage
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod S5: pages hidden for good (credits, ads, notes). They are left out of the reader every
 * time that chapter is read, and can be brought back from the page menu or from Settings → Reader.
 */
object Mod69HiddenPages {

    private val pref by lazy { Injekt.get<ReaderPreferences>().mod69HiddenPages() }

    private val pictures by lazy { Injekt.get<ReaderPreferences>().mod69HiddenPictures() }

    private fun key(chapterId: Long?, index: Int) = "${chapterId ?: -1}:$index"

    fun isHidden(page: ReaderPage): Boolean {
        val chapterId = runCatching { page.chapter.chapter.id }.getOrNull() ?: return false
        val index = (page as? InsertPage)?.parent?.index ?: page.index
        return key(chapterId, index) in pref.get() || Mod69SamePicture.isHidden(chapterId, index)
    }

    fun hide(page: ReaderPage) {
        val chapterId = page.chapter.chapter.id ?: return
        pref.set(pref.get() + key(chapterId, page.index))
    }

    fun show(chapterId: Long, index: Int) {
        pref.set(pref.get() - key(chapterId, index))
        Mod69SamePicture.show(chapterId, index)
    }

    /** Nothing was ever hidden, by page or by picture. */
    private fun isUnused() = pref.get().isEmpty() && pictures.get().length < 5

    fun showAll() = pref.set(emptySet())

    fun count(): Int = pref.get().size

    /** Page numbers (0-based) hidden in this chapter. */
    fun hiddenIn(chapterId: Long?): List<Int> {
        val prefix = "${chapterId ?: return emptyList()}:"
        return pref.get().filter { it.startsWith(prefix) }
            .mapNotNull { it.substringAfter(':').toIntOrNull() }
            .plus(Mod69SamePicture.hiddenIn(chapterId))
            .distinct()
            .sorted()
    }

    /** The pages of a chapter without the hidden ones (all of them when every page is hidden). */
    fun <T : ReaderPage> visible(pages: List<T>?): List<T>? {
        if (pages.isNullOrEmpty() || isUnused()) return pages
        return pages.filterNot(::isHidden).ifEmpty { pages }
    }

    /** True when every page after [index] in this chapter is hidden (so [index] is the last one shown). */
    fun restHidden(chapter: ReaderChapter, index: Int): Boolean {
        val pages = chapter.pages ?: return false
        if (isUnused() || index >= pages.lastIndex) return false
        return pages.drop(index + 1).all(::isHidden)
    }

    /** The first page at or after [index] that is shown (or before it, when the rest is hidden). */
    fun nearestShown(pages: List<ReaderPage>, index: Int): Int {
        if (isUnused()) return index
        val start = index.coerceIn(0, pages.lastIndex)
        return (start..pages.lastIndex).firstOrNull { !isHidden(pages[it]) }
            ?: (start downTo 0).firstOrNull { !isHidden(pages[it]) }
            ?: start
    }
}
// KMK <--
