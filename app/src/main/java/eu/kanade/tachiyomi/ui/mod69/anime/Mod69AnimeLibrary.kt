package eu.kanade.tachiyomi.ui.mod69.anime

import eu.kanade.tachiyomi.util.system.Mod69AppIcon
import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.data.notification.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.kmk.KMR
import java.io.File
import java.util.concurrent.TimeUnit

// KMK -->
/**
 * 69 mod CMP-UI-4 (step 1b): the anime library. It lives in its own file (not the manga database), so the manga
 * library is never touched. It holds the saved anime, their categories, unwatched counts and the new episodes the
 * background check found.
 */
object Mod69AnimeLibrary {

    @Serializable
    data class Entry(
        val sourceId: Long,
        val url: String,
        val title: String,
        val thumbnail: String? = null,
        val categories: List<String> = emptyList(),
        val addedAt: Long = 0L,
        val episodes: Int = 0,
        val unwatched: Int = 0,
        val lastChecked: Long = 0L,
        val lastWatched: Long = 0L,
    ) {
        val key get() = "$sourceId|$url"
    }

    @Serializable
    data class NewEpisode(
        val sourceId: Long,
        val url: String,
        val title: String,
        val thumbnail: String? = null,
        val episodeUrl: String,
        val episodeName: String,
        val uploaded: Long = 0L,
        val foundAt: Long = 0L,
    )

    @Serializable
    data class Store(
        val entries: List<Entry> = emptyList(),
        val categories: List<String> = emptyList(),
        val updates: List<NewEpisode> = emptyList(),
        /** Hashes of the episode links each anime had at its last check, to spot new ones. */
        val known: Map<String, List<Int>> = emptyMap(),
        val sort: String = SORT_TITLE,
        val unwatchedOnly: Boolean = false,
        val autoCheck: Boolean = true,
    )

    const val SORT_TITLE = "title"
    const val SORT_ADDED = "added"
    const val SORT_UNWATCHED = "unwatched"
    const val SORT_WATCHED = "watched"

    private val json = Json { ignoreUnknownKeys = true }
    private val stateFlow = MutableStateFlow<Store?>(null)
    private val lock = Mutex()

    private fun file(context: Context) = File(context.filesDir, "mod69_anime_library.json")

    /** Loads the library once; the first time it moves the old saved list over. */
    fun state(context: Context): StateFlow<Store?> {
        if (stateFlow.value == null) {
            synchronized(this) {
                if (stateFlow.value == null) stateFlow.value = read(context.applicationContext)
            }
        }
        return stateFlow.asStateFlow()
    }

    fun get(context: Context): Store = state(context).value ?: Store()

    /** Reads the file again (after a restore). */
    fun reload(context: Context) {
        stateFlow.value = read(context.applicationContext)
    }

    private fun read(context: Context): Store {
        val f = file(context)
        if (f.exists()) {
            runCatching { return json.decodeFromString<Store>(f.readText()) }
        }
        // move the old saved list (step 1a and before) over
        val now = System.currentTimeMillis()
        val old = Mod69Anime.legacySaved(context).map { Entry(it.sourceId, it.url, it.title, it.thumbnail, addedAt = now) }
        return Store(entries = old).also { write(context, it) }
    }

    private fun write(context: Context, store: Store) {
        runCatching {
            val f = file(context)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(store))
            tmp.renameTo(f)
        }
    }

    @Synchronized
    fun edit(context: Context, change: (Store) -> Store) {
        val new = change(get(context))
        stateFlow.value = new
        write(context.applicationContext, new)
    }

    // ---------- entries ----------

    fun isSaved(context: Context, sourceId: Long, url: String) = get(context).entries.any { it.sourceId == sourceId && it.url == url }

    fun toggle(context: Context, sourceId: Long, anime: SAnime) = edit(context) { s ->
        if (s.entries.any { it.sourceId == sourceId && it.url == anime.url }) {
            val key = "$sourceId|${anime.url}"
            s.copy(
                entries = s.entries.filterNot { it.key == key },
                updates = s.updates.filterNot { it.sourceId == sourceId && it.url == anime.url },
                known = s.known - key,
            )
        } else {
            s.copy(entries = s.entries + Entry(sourceId, anime.url, anime.title, anime.thumbnail_url, addedAt = System.currentTimeMillis()))
        }
    }

    fun remove(context: Context, entry: Entry) = edit(context) { s ->
        s.copy(
            entries = s.entries.filterNot { it.key == entry.key },
            updates = s.updates.filterNot { it.sourceId == entry.sourceId && it.url == entry.url },
            known = s.known - entry.key,
        )
    }

    fun setCategories(context: Context, entry: Entry, categories: List<String>) = edit(context) { s ->
        s.copy(entries = s.entries.map { if (it.key == entry.key) it.copy(categories = categories) else it })
    }

    /** Called when an episode is played: counts it down and remembers when. */
    fun onWatched(context: Context, sourceId: Long, url: String, episodeUrl: String) {
        val countDown = if (Mod69Anime.isWatched(context, sourceId, episodeUrl)) 0 else 1
        edit(context) { s -> onWatched(s, sourceId, url, episodeUrl, countDown) }
    }

    private fun onWatched(s: Store, sourceId: Long, url: String, episodeUrl: String, countDown: Int) =
        s.copy(
            entries = s.entries.map {
                if (it.sourceId == sourceId && it.url == url) {
                    it.copy(lastWatched = System.currentTimeMillis(), unwatched = (it.unwatched - countDown).coerceAtLeast(0))
                } else {
                    it
                }
            },
            updates = s.updates.filterNot { it.episodeUrl == episodeUrl && it.sourceId == sourceId },
        )

    /** After the episode list was loaded on the details page, the unwatched count is exact. */
    fun setCounts(context: Context, sourceId: Long, url: String, episodes: List<SEpisode>) {
        if (!isSaved(context, sourceId, url)) return
        val unwatched = episodes.count { !Mod69Anime.isWatched(context, sourceId, it.url) }
        edit(context) { s ->
            s.copy(
                entries = s.entries.map {
                    if (it.sourceId == sourceId && it.url == url) it.copy(episodes = episodes.size, unwatched = unwatched) else it
                },
            )
        }
    }

    // ---------- categories ----------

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
                entries = s.entries.map { e -> e.copy(categories = e.categories.map { if (it == old) n else it }) },
            )
        }
    }

    fun deleteCategory(context: Context, name: String) = edit(context) { s ->
        s.copy(categories = s.categories - name, entries = s.entries.map { it.copy(categories = it.categories - name) })
    }

    fun moveCategory(context: Context, name: String, up: Boolean) = edit(context) { s ->
        val list = s.categories.toMutableList()
        val i = list.indexOf(name)
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) s else s.copy(categories = list.apply { add(j, removeAt(i)) })
    }

    fun setSort(context: Context, sort: String) = edit(context) { it.copy(sort = sort) }

    fun setUnwatchedOnly(context: Context, value: Boolean) = edit(context) { it.copy(unwatchedOnly = value) }

    fun setAutoCheck(context: Context, value: Boolean) {
        edit(context) { it.copy(autoCheck = value) }
        schedule(context)
    }

    fun clearUpdates(context: Context) = edit(context) { it.copy(updates = emptyList()) }

    // ---------- checking for new episodes ----------

    data class CheckResult(val newEpisodes: List<NewEpisode>, val failed: List<String>)

    private val _checking = MutableStateFlow<Pair<Int, Int>?>(null)
    val checking: StateFlow<Pair<Int, Int>?> = _checking.asStateFlow()

    /** Loads the episode list of every saved anime, updates the counts and keeps the new episodes. */
    suspend fun check(context: Context): CheckResult? {
        if (lock.isLocked) return null
        return lock.withLock {
            withIOContext {
                val app = context.applicationContext
                Mod69Anime.load(app)
                val entries = get(app).entries
                val found = mutableListOf<NewEpisode>()
                val failed = mutableListOf<String>()
                entries.forEachIndexed { i, entry ->
                    _checking.value = i to entries.size
                    val source = Mod69Anime.source(entry.sourceId)
                    if (source == null) {
                        failed += entry.title
                        return@forEachIndexed
                    }
                    val anime = SAnime.create().apply {
                        url = entry.url
                        title = entry.title
                    }
                    val episodes = runCatching { source.getEpisodeList(anime) }.getOrElse {
                        failed += entry.title
                        return@forEachIndexed
                    }
                    val hashes = episodes.map { it.url.hashCode() }
                    val now = System.currentTimeMillis()
                    edit(app) { s ->
                        val before = s.known[entry.key]
                        // the first check only learns the list; later checks report what is new
                        val newOnes = if (before == null) {
                            emptyList()
                        } else {
                            val old = before.toHashSet()
                            episodes.filter { it.url.hashCode() !in old && !Mod69Anime.isWatched(app, entry.sourceId, it.url) }
                                .map {
                                    NewEpisode(entry.sourceId, entry.url, entry.title, entry.thumbnail, it.url, it.name, it.date_upload, now)
                                }
                        }
                        found += newOnes
                        s.copy(
                            entries = s.entries.map {
                                if (it.key == entry.key) {
                                    it.copy(
                                        episodes = episodes.size,
                                        unwatched = episodes.count { e -> !Mod69Anime.isWatched(app, entry.sourceId, e.url) },
                                        lastChecked = now,
                                    )
                                } else {
                                    it
                                }
                            },
                            updates = (newOnes + s.updates).take(300),
                            known = s.known + (entry.key to hashes),
                        )
                    }
                }
                _checking.value = null
                CheckResult(found, failed)
            }
        }
    }

    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (!get(context).autoCheck) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<Mod69AnimeUpdateJob>(12, TimeUnit.HOURS, 2, TimeUnit.HOURS)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private const val WORK_NAME = "mod69_anime_update"
    private const val NOTIFICATION_ID = -6919

    fun notifyNew(context: Context, result: CheckResult) {
        if (result.newEpisodes.isEmpty()) return
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, NOTIFICATION_ID, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val lines = result.newEpisodes.groupBy { it.title }.map { (title, eps) -> "$title: ${eps.size}" }
        val notification = NotificationCompat.Builder(context, Notifications.CHANNEL_NEW_CHAPTERS)
            .setSmallIcon(/* KMK --> */ Mod69AppIcon.notification() /* KMK <-- */)
            .setContentTitle(context.stringResource(KMR.strings.mod69_anime_new_episodes, result.newEpisodes.size))
            .setContentText(lines.joinToString())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }
}

/** 69 mod CMP-UI-4: checks the anime library for new episodes every 12 hours. */
class Mod69AnimeUpdateJob(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Mod69AnimeLibrary.get(applicationContext).autoCheck) return Result.success()
        val result = runCatching { Mod69AnimeLibrary.check(applicationContext) }.getOrNull() ?: return Result.retry()
        Mod69AnimeLibrary.notifyNew(applicationContext, result)
        return Result.success()
    }
}
// KMK <--
