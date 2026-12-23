package eu.kanade.tachiyomi.ui.mod69.web

import android.content.Context
import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import mihon.domain.manga.model.toDomainManga
import okhttp3.Request
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.chapter.interactor.GetChapterByUrlAndMangaId
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod CMP-SR-6: chapters opened from any website, as a normal source, so the reader, History,
 * the library and downloads work with them. New chapters are not found by themselves.
 */
class Mod69WebSource(context: Context) : HttpSource() {
    override val id: Long = ID
    override val name: String = context.stringResource(KMR.strings.mod69_web_source)
    override val lang: String = "all"
    override val baseUrl: String = ""
    override val supportsLatest: Boolean = false

    private fun Mod69WebStore.Entry.toSManga() = SManga.create().also {
        it.url = key
        it.title = title
        it.thumbnail_url = cover
        it.author = key.substringBefore("/")
        it.initialized = true
    }

    private fun list(query: String) = MangasPage(
        Mod69WebStore.data.value.entries
            .filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
            .sortedByDescending { e -> e.chapters.maxOf { it.addedAt } }
            .map { it.toSManga() },
        hasNextPage = false,
    )

    override suspend fun getPopularManga(page: Int): MangasPage = list("")

    override suspend fun getLatestUpdates(page: Int): MangasPage = list("")

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage = list(query)

    override fun getFilterList() = FilterList()

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val entry = Mod69WebStore.entry(manga.url) ?: return SMangaUpdate(manga, chapters)
        return SMangaUpdate(entry.toSManga(), chaptersOf(entry))
    }

    fun chaptersOf(entry: Mod69WebStore.Entry): List<SChapter> = entry.chapters
        .sortedByDescending { it.addedAt }
        .map { chapter ->
            SChapter.create().also {
                it.url = chapter.url
                it.name = chapter.name
                it.date_upload = chapter.addedAt
            }
        }

    override suspend fun getPageList(chapter: SChapter): List<Page> = Mod69WebStore.chapter(chapter.url)
        ?.images.orEmpty()
        .mapIndexed { i, image -> Page(i, chapter.url, image) }

    override fun imageRequest(page: Page): Request =
        GET(page.imageUrl!!, headers.newBuilder().set("Referer", page.url).build())

    override fun getMangaUrl(manga: SManga): String =
        Mod69WebStore.entry(manga.url)?.chapters?.maxByOrNull { it.addedAt }?.url
            ?: "https://${manga.url.substringBefore("/")}"

    override fun getChapterUrl(chapter: SChapter): String = chapter.url

    companion object {
        const val ID = 6900001L

        /** Saves the page as a chapter and opens it in the reader. Returns false when that didn't work. */
        suspend fun open(
            context: Context,
            pageUrl: String,
            title: String,
            chapterName: String,
            cover: String?,
            images: List<String>,
        ): Boolean {
            val ids = withIOContext {
                val source = Mod69WebSource(context)
                val entry = Mod69WebStore.addChapter(pageUrl, title, chapterName, cover ?: images.firstOrNull(), images)
                val manga = Injekt.get<NetworkToLocalManga>()(
                    with(source) { entry.toSManga() }.toDomainManga(ID),
                )
                Injekt.get<SyncChaptersWithSource>().await(source.chaptersOf(entry), manga, source)
                val chapter = Injekt.get<GetChapterByUrlAndMangaId>().await(pageUrl, manga.id) ?: return@withIOContext null
                manga.id to chapter.id
            } ?: return false
            context.startActivity(ReaderActivity.newIntent(context, ids.first, ids.second))
            return true
        }
    }
}
// KMK <--
