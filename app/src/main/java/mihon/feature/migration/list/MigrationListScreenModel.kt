package mihon.feature.migration.list

import androidx.annotation.FloatRange
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.getNameForMangaInfo
import exh.log.xLogE
import exh.source.MERGED_SOURCE_ID
import exh.util.ThrottleManager
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import mihon.domain.migration.usecases.MigrateMangaUseCase
import mihon.domain.source.interactor.UpdateMangaFromRemote
import mihon.feature.migration.list.models.MigratingManga
import mihon.feature.migration.list.models.MigratingManga.SearchResult
import mihon.feature.migration.list.search.SmartSourceSearchEngine
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

class MigrationListScreenModel(
    mangaIds: Collection<Long>,
    extraSearchQuery: String?,
    // KMK -->
    runManually: Boolean = false,
    // KMK <--
    val preferences: SourcePreferences = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val getChaptersByMangaId: GetChaptersByMangaId = Injekt.get(),
    private val migrateManga: MigrateMangaUseCase = Injekt.get(),
    private val updateMangaFromRemote: UpdateMangaFromRemote = Injekt.get(),
) : StateScreenModel<MigrationListScreenModel.State>(State()) {

    private val smartSearchEngine = SmartSourceSearchEngine(extraSearchQuery)

    // SY -->
    private val throttleManager = ThrottleManager()
    // SY <--

    val items
        inline get() = state.value.items

    private var hideUnmatched = preferences.migrationHideUnmatched.get()
    private var hideWithoutUpdates = preferences.migrationHideWithoutUpdates.get()
    // KMK -->
    private var prioritizeByChapters = preferences.migrationPrioritizeByChapters.get()
    private var deepSearchMode = preferences.migrationDeepSearchMode.get()
    // KMK <--

    private val navigateBackChannel = Channel<Unit>()
    val navigateBackEvent = navigateBackChannel.receiveAsFlow()

    // KMK -->
    private val migrationFailedChannel = Channel<Manga>(Channel.UNLIMITED)

    /** An entry whose migration (or copy) failed; it stays in the list. */
    val migrationFailedEvent = migrationFailedChannel.receiveAsFlow()

    /** The target of the last successful migration (or copy), shown afterwards when there was one entry. */
    @Volatile
    var lastMigratedTargetId: Long? = null
        private set
    // KMK <--

    private var migrateJob: Job? = null

    init {
        screenModelScope.launchIO {
            val manga = mangaIds
                .map {
                    async {
                        val manga = getManga.await(it) ?: return@async null
                        val chapterInfo = getChapterInfo(it)
                        MigratingManga(
                            manga = manga,
                            chapterCount = chapterInfo.chapterCount,
                            latestChapter = chapterInfo.latestChapter,
                            source = sourceManager.getOrStub(manga.source).getNameForMangaInfo(
                                // KMK -->
                                if (manga.source == MERGED_SOURCE_ID) {
                                    sourceManager.getMergedSources(manga.id)
                                } else {
                                    null
                                },
                                // KMK <--
                            ),
                            parentContext = screenModelScope.coroutineContext,
                            // KMK -->
                        ).apply {
                            if (runManually) searchResult.value = SearchResult.NotFound
                            // KMK <--
                        }
                    }
                }
                .awaitAll()
                .filterNotNull()
            mutableState.update { it.copy(items = manga.toImmutableList()) }
            // KMK -->
            if (runManually) return@launchIO
            // KMK <--
            runMigrations(manga)
        }
    }

    private suspend fun getChapterInfo(id: Long) = getChaptersByMangaId.await(id).let { chapters ->
        ChapterInfo(
            latestChapter = chapters.maxOfOrNull { it.chapterNumber },
            chapterCount = chapters.size,
        )
    }

    private suspend fun Manga.toSuccessSearchResult(): SearchResult.Success {
        val chapterInfo = getChapterInfo(id)
        val source = sourceManager.getOrStub(source).getNameForMangaInfo()
        return SearchResult.Success(
            manga = this,
            chapterCount = chapterInfo.chapterCount,
            latestChapter = chapterInfo.latestChapter,
            source = source,
        )
    }

    private suspend fun runMigrations(mangas: List<MigratingManga>) {
        // SY -->
        throttleManager.resetThrottle()
        // SY <--
        // KMK -->
        // val prioritizeByChapters = preferences.migrationPrioritizeByChapters.get()
        // val deepSearchMode = preferences.migrationDeepSearchMode.get()
        // KMK <--

        val sources = preferences.migrationSources.get()
            .mapNotNull { sourceManager.get(it) }

        // KMK --> 69 mod: a few entries at once, so one slow website does not hold up the others
        coroutineScope {
            val slots = Semaphore(3)
            mangas.forEach { manga -> launch { slots.withPermit { mod69RunMigration(manga, sources) } } }
        }
    }

    private suspend fun mod69RunMigration(manga: MigratingManga, sources: List<Source>) {
        if (manga.manga.id !in state.value.mangaIds) return
        if (manga.searchResult.value != SearchResult.Searching) return
        if (!manga.migrationScope.isActive) return

        val result = try {
            val job = manga.migrationScope.async { mod69Find(manga, sources) }
            manga.searchingJob = job
            job.await()
        } catch (_: CancellationException) {
            // the search of this entry was stopped, unless the whole screen is closed
            currentCoroutineContext().ensureActive()
            return
        }

        if (result != null && result.first.thumbnailUrl == null) {
            // Without an answer only the cover is missing
            mod69Limited {
                updateMangaFromRemote(result.first, fetchDetails = true, manualFetch = true).getOrThrow().manga
            }
        }

        // you may have picked another entry by hand in the meantime
        if (manga.searchResult.value != SearchResult.Searching) return
        manga.searchResult.value = result?.first?.toSuccessSearchResult() ?: SearchResult.NotFound

        if (result == null && hideUnmatched) {
            removeManga(manga)
        }
        if (result != null &&
            hideWithoutUpdates &&
            (result.second.latestChapter ?: 0.0) <= (manga.latestChapter ?: 0.0)
        ) {
            removeManga(manga)
        }

        updateMigrationProgress()
    }

    /** How often a source did not answer in time. After two times it is left out for the rest of this screen. */
    private val mod69Silent = ConcurrentHashMap<Long, Int>()

    /** Not more than two searches at a time for one website. */
    private val mod69SourceSlots = ConcurrentHashMap<Long, Semaphore>()

    /**
     * Runs [block] for at most [MOD69_TIME_LIMIT]; null when it takes longer or fails. An extension that waits for a dead
     * website often can't be stopped, so it is left behind and ends by itself.
     */
    private suspend fun <T> mod69Limited(onLate: () -> Unit = {}, block: suspend () -> T): T? {
        val job = screenModelScope.async(Dispatchers.IO) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
                // Throwable, not Exception: an Error from an extension would crash the app
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e)
                null
            }
        }
        try {
            return withTimeout(MOD69_TIME_LIMIT) { job.await() }
        } catch (_: TimeoutCancellationException) {
            onLate()
            return null
        } finally {
            job.cancel()
        }
    }

    private suspend fun mod69SearchSource(manga: Manga, source: Source): Pair<Manga, ChapterInfo>? {
        return mod69SourceSlots.getOrPut(source.id) { Semaphore(2) }.withPermit {
            if ((mod69Silent[source.id] ?: 0) >= 2) return@withPermit null
            mod69Limited(onLate = { mod69Silent.merge(source.id, 1, Int::plus) }) {
                searchSource(manga, source, deepSearchMode)
            }
        }
    }

    /** "Title" and "Title: Side Story" are different entries, though a search for one often finds only the other. */
    private fun mod69IsOtherStory(wanted: String, found: String): Boolean {
        fun String.plain() = lowercase().filter { it.isLetterOrDigit() }
        val a = wanted.plain()
        val b = found.plain()
        val short = if (a.length <= b.length) a else b
        val long = if (a.length <= b.length) b else a
        return short.length >= 4 && long.length > short.length + 3 && long.startsWith(short)
    }

    /** Asks up to six sources at the same time. */
    private suspend fun mod69Find(item: MigratingManga, sources: List<Source>): Pair<Manga, ChapterInfo>? = coroutineScope {
        val found = arrayOfNulls<Pair<Manga, ChapterInfo>>(sources.size)
        val isDone = BooleanArray(sources.size)
        val answers = Channel<Pair<Int, Pair<Manga, ChapterInfo>?>>(Channel.UNLIMITED)
        val slots = Semaphore(6)
        item.mod69Progress.value = 0 to sources.size
        val jobs = sources.mapIndexed { index, source ->
            launch { slots.withPermit { answers.send(index to mod69SearchSource(item.manga, source)) } }
        }
        fun isGood(result: Pair<Manga, ChapterInfo>) =
            result.second.chapterCount > 0 && !mod69IsOtherStory(item.manga.title, result.first.title)
        var latest = Long.MAX_VALUE
        while (isDone.any { !it }) {
            val left = latest - System.currentTimeMillis()
            if (left <= 0) break
            val (index, answer) = withTimeoutOrNull(left) { answers.receive() } ?: break
            isDone[index] = true
            found[index] = answer
            item.mod69Progress.value = isDone.count { it } to sources.size
            if (prioritizeByChapters) continue
            // the first source of your order that has the entry wins: once a later one has it, the sources before it
            // get a few more seconds
            val first = found.indexOfFirst { it != null && isGood(it) }
            if (first < 0) continue
            if ((0 until first).all { isDone[it] }) break
            if (latest == Long.MAX_VALUE) latest = System.currentTimeMillis() + 6_000
        }
        jobs.forEach { it.cancel() }
        val good = found.filterNotNull().filter(::isGood)
        val withChapters = good.ifEmpty { found.filterNotNull().filter { it.second.chapterCount > 0 } }
        if (prioritizeByChapters) {
            withChapters.maxByOrNull { it.second.latestChapter ?: 0.0 }
        } else {
            withChapters.firstOrNull() ?: found.firstNotNullOfOrNull { it }
        }
    }
    // KMK <--

    private suspend fun searchSource(
        manga: Manga,
        source: Source,
        deepSearchMode: Boolean,
    ): Pair<Manga, ChapterInfo>? {
        return try {
            val searchResult = if (deepSearchMode) {
                smartSearchEngine.deepSearch(source, manga.title)
            } else {
                smartSearchEngine.regularSearch(source, manga.title)
            }

            if (searchResult == null || (searchResult.url == manga.url && source.id == manga.source)) return null

            val localManga = networkToLocalManga(searchResult)
            try {
                updateMangaFromRemote(
                    manga = localManga,
                    fetchChapters = true,
                    // SY -->
                    throttleFunc = throttleManager::throttle,
                    // SY <--
                ).getOrThrow()
                // KMK -->
                // Throwable, not Exception: getOrThrow() rethrows an Error from the extension (TODO(), a class missing
                // from the app), which would crash the app instead of keeping the title without its chapters
            } catch (e: Throwable) {
                // KMK <--
                logcat(LogPriority.ERROR, e)
            }
            localManga to getChapterInfo(localManga.id)
        } catch (e: CancellationException) {
            throw e
            // KMK -->
            // Throwable, not Exception: an Error from the extension's search (TODO(), a class missing from the app)
            // would crash the app. The source only counts as not found, so log the Error's stack trace.
        } catch (e: Throwable) {
            if (e is Error) {
                xLogE("Migration search failed in ${source.name} (${source.lang}, ${source.id})", e)
            }
            // KMK <--
            null
        }
    }

    private suspend fun updateMigrationProgress() {
        mutableState.update { state ->
            state.copy(
                // KMK -->
                finishedCount = state.items.count { it.searchResult.value != SearchResult.Searching },
                migrationComplete = state.migrationComplete(),
                // KMK <--
            )
        }
        if (items.isEmpty()) {
            navigateBack()
        }
    }

    // KMK -->
    private fun State.migrationComplete() =
        // KMK <--
        items.all { it.searchResult.value != SearchResult.Searching } &&
            items.any { it.searchResult.value is SearchResult.Success }

    /** Set a manga picked from manual search to be used as migration target */
    fun useMangaForMigration(current: Long, target: Long, onMissingChapters: () -> Unit) {
        val migratingManga = items.find { it.manga.id == current } ?: return
        migratingManga.searchResult.value = SearchResult.Searching
        screenModelScope.launchIO {
            val result = migratingManga.migrationScope.async {
                val manga = getManga.await(target) ?: return@async null
                try {
                    val source = sourceManager.get(manga.source)!!
                    updateMangaFromRemote(
                        source = source,
                        manga = manga,
                        fetchChapters = true,
                        // SY -->
                        throttleFunc = throttleManager::throttle,
                        // SY <--
                    ).getOrThrow().manga
                    // KMK -->
                    // Throwable, not Exception: getOrThrow() rethrows an Error from the extension (TODO(), a class
                    // missing from the app), which would crash the app instead of showing the title as not found
                } catch (_: Throwable) {
                    // KMK <--
                    null
                }
            }
                .await()

            if (result == null) {
                migratingManga.searchResult.value = SearchResult.NotFound
                withUIContext { onMissingChapters() }
                return@launchIO
            }

            migratingManga.searchResult.value = result.toSuccessSearchResult()
            updateMigrationProgress()
        }
    }

    fun migrateMangas() {
        migrateMangas(replace = true)
    }

    fun copyMangas() {
        migrateMangas(replace = false)
    }

    private fun migrateMangas(replace: Boolean) {
        migrateJob = screenModelScope.launchIO {
            mutableState.update { it.copy(dialog = Dialog.Progress(0f)) }
            val items = items
            // KMK -->
            val failed = mutableListOf<MigratingManga>()
            // KMK <--
            try {
                items.forEachIndexed { index, manga ->
                    try {
                        ensureActive()
                        val target = manga.searchResult.value.let {
                            if (it is SearchResult.Success) {
                                it.manga
                            } else {
                                null
                            }
                        }
                        if (target != null) {
                            // KMK -->
                            val migrated =
                                // KMK <--
                                migrateManga(
                                    current = manga.manga,
                                    target = target,
                                    replace = replace,
                                    // SY -->
                                    throttleFunc = throttleManager::throttle,
                                    // SY <--
                                )
                            // KMK -->
                            if (migrated) lastMigratedTargetId = target.id else failed += manga
                            // KMK <--
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        logcat(LogPriority.WARN, throwable = e)
                        // KMK -->
                        failed += manga
                        // KMK <--
                    }
                    mutableState.update {
                        it.copy(dialog = Dialog.Progress((index.toFloat() / items.size).coerceAtMost(1f)))
                    }
                }

                // KMK -->
                if (failed.isEmpty()) {
                    // KMK <--
                    navigateBack()
                    // KMK -->
                } else {
                    // Keep only the failed entries, to retry or skip them; the others are done
                    items.filterNot { it in failed }.forEach { it.migrationScope.cancel() }
                    mutableState.update { it.copy(items = failed.toImmutableList()) }
                    failed.forEach { migrationFailedChannel.send(it.manga) }
                    updateMigrationProgress()
                }
                // KMK <--
            } finally {
                mutableState.update { it.copy(dialog = null) }
                migrateJob = null
            }
        }
    }

    fun cancelMigrate() {
        migrateJob?.cancel()
        migrateJob = null
    }

    private suspend fun navigateBack() {
        navigateBackChannel.send(Unit)
    }

    fun migrateNow(mangaId: Long, replace: Boolean) {
        screenModelScope.launchIO {
            val manga = items.find { it.manga.id == mangaId } ?: return@launchIO
            val target = (manga.searchResult.value as? SearchResult.Success)?.manga ?: return@launchIO
            // KMK -->
            val migrated = migrateManga(current = manga.manga, target = target, replace = replace)
            if (!migrated) {
                // The entry stays in the list, to retry or skip it
                migrationFailedChannel.send(manga.manga)
                return@launchIO
            }
            lastMigratedTargetId = target.id
            // KMK <--

            removeManga(mangaId)
        }
    }

    // KMK -->
    /** Cancel searching without remove it from list so user can perform manual search */
    fun cancelManga(mangaId: Long) {
        screenModelScope.launchIO {
            val item = items.find { it.manga.id == mangaId } ?: return@launchIO
            item.searchingJob?.cancel()
            item.searchingJob = null
            item.searchResult.value = SearchResult.NotFound
            updateMigrationProgress()
        }
    }
    // KMK <--

    fun removeManga(mangaId: Long) {
        screenModelScope.launchIO {
            val item = items.find { it.manga.id == mangaId } ?: return@launchIO
            removeManga(item)
            item.migrationScope.cancel()
            updateMigrationProgress()
        }
    }

    private fun removeManga(item: MigratingManga) {
        mutableState.update { it.copy(items = items.toPersistentList().remove(item)) }
    }

    override fun onDispose() {
        super.onDispose()
        items.forEach {
            it.migrationScope.cancel()
        }
    }

    fun showMigrateDialog(copy: Boolean) {
        mutableState.update { state ->
            state.copy(
                dialog = Dialog.Migrate(
                    copy = copy,
                    // KMK -->
                    totalCount = state.items.size,
                    skippedCount = state.items.count { it.searchResult.value == SearchResult.NotFound },
                    // KMK <--
                ),
            )
        }
    }

    fun showExitDialog() {
        mutableState.update {
            it.copy(dialog = Dialog.Exit)
        }
    }

    fun dismissDialog() {
        mutableState.update { it.copy(dialog = null) }
    }

    // KMK -->
    fun openOptionsDialog() {
        mutableState.update {
            it.copy(dialog = Dialog.Options)
        }
    }

    fun updateOptions() {
        hideUnmatched = preferences.migrationHideUnmatched.get()
        hideWithoutUpdates = preferences.migrationHideWithoutUpdates.get()
        prioritizeByChapters = preferences.migrationPrioritizeByChapters.get()
        deepSearchMode = preferences.migrationDeepSearchMode.get()
    }
    // KMK <--

    // KMK -->
    private companion object {
        val MOD69_TIME_LIMIT = 25.seconds
    }
    // KMK <--

    data class ChapterInfo(
        val latestChapter: Double?,
        val chapterCount: Int,
    )

    sealed interface Dialog {
        data class Migrate(val copy: Boolean, val totalCount: Int, val skippedCount: Int) : Dialog
        data class Progress(@FloatRange(0.0, 1.0) val progress: Float) : Dialog
        data object Exit : Dialog

        // KMK -->
        data object Options : Dialog
        // KMK <--
    }

    data class State(
        val items: ImmutableList<MigratingManga> = persistentListOf(),
        val finishedCount: Int = 0,
        val migrationComplete: Boolean = false,
        val dialog: Dialog? = null,
    ) {
        val mangaIds: List<Long> = items.map { it.manga.id }
    }
}
