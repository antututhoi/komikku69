package eu.kanade.tachiyomi.extension

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.notification.Mod69Progress
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.util.system.isShizukuInstalled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

// KMK -->
/**
 * 69 mod: extension jobs that run by themselves.
 * - Auto update: every extension with an update is updated, with a progress and a finished notification.
 * - Install missing extensions: after restoring a backup, the extensions your library needs are installed
 *   from your extension stores.
 */
object Mod69Extensions {

    private val lock = Mutex()

    private val manager by lazy { Injekt.get<ExtensionManager>() }

    /** Waits for one install / update to finish. Null = it waits for a tap from you (Android asks). */
    private suspend fun runInstall(flow: kotlinx.coroutines.flow.Flow<InstallStep>): InstallStep? {
        return withTimeoutOrNull(120_000) {
            flow.first { it == InstallStep.Installed || it == InstallStep.Error }
        }
    }

    private fun usesShizuku(): Boolean = runCatching {
        Injekt.get<BasePreferences>().extensionInstaller.get().name == "SHIZUKU"
    }.getOrDefault(false)

    /** Updates every extension that has an update. [force] = also when the 69 setting is off (button). */
    suspend fun updateAll(context: Context, force: Boolean = false) {
        if (!force && !Injekt.get<SourcePreferences>().mod69AutoUpdateExtensions().get()) return
        if (lock.isLocked) return
        lock.withLock {
            val pending = manager.installedExtensionsFlow.first()
                .filter { it.hasUpdate && (force || !manager.mod69IsHeld(it)) }
            if (pending.isEmpty()) return
            val id = Mod69Progress.ID_EXT_UPDATE
            val title = "Updating extensions"
            Mod69Progress.start(context, id, title)
            val updated = mutableListOf<String>()
            val waiting = mutableListOf<String>()
            val failed = mutableListOf<String>()
            pending.forEachIndexed { index, ext ->
                if (Mod69Progress.isStopped(id)) return@forEachIndexed
                Mod69Progress.update(context, id, title, ext.name, index, pending.size, force = true)
                val result = runCatching { runInstall(manager.updateExtension(ext)) }
                    .onFailure { logcat(LogPriority.ERROR, it) { "69: update of ${ext.name} failed" } }
                    .getOrNull()
                when (result) {
                    InstallStep.Installed -> updated += ext.name
                    null -> waiting += ext.name
                    else -> failed += ext.name
                }
            }
            Mod69Progress.finish(
                context,
                id,
                "Extensions updated: ${updated.size} of ${pending.size}",
                buildList {
                    if (updated.isNotEmpty()) add("Updated: ${updated.joinToString()}")
                    if (waiting.isNotEmpty()) add("Waiting for your tap: ${waiting.joinToString()}")
                    if (failed.isNotEmpty()) add("Failed: ${failed.joinToString()}")
                    if (waiting.isNotEmpty() && !usesShizuku() && context.isShizukuInstalled) {
                        add("Tip: Settings → Advanced → Extension installer → Shizuku updates without taps")
                    }
                },
            )
        }
    }

    /** Library sources whose extension isn't installed. */
    private suspend fun missingSourceIds(): Set<Long> {
        val sourceManager = Injekt.get<SourceManager>()
        val installed = sourceManager.getOnlineSources().map { it.id }.toSet()
        return Injekt.get<GetFavorites>().await()
            .map { it.source }
            .filter { it !in installed && it != tachiyomi.source.local.LocalSource.ID && it != exh.source.MERGED_SOURCE_ID }
            .toSet()
    }

    /** Installs the extensions the library needs but that are not installed. Returns how many were found. */
    suspend fun installMissing(context: Context): Int {
        if (lock.isLocked) return 0
        return lock.withLock {
            val missing = missingSourceIds()
            if (missing.isEmpty()) return@withLock 0
            runCatching { manager.findAvailableExtensions() }
            val available = manager.availableExtensionsFlow.first()
            val toInstall = available
                .filter { ext -> ext.sources.any { it.id in missing } }
                .distinctBy { it.pkgName }
            val notFound = missing.filter { id -> available.none { ext -> ext.sources.any { it.id == id } } }
            val id = Mod69Progress.ID_EXT_INSTALL
            val title = "Installing missing extensions"
            Mod69Progress.start(context, id, title)
            val done = mutableListOf<String>()
            val waiting = mutableListOf<String>()
            val failed = mutableListOf<String>()
            toInstall.forEachIndexed { index, ext ->
                if (Mod69Progress.isStopped(id)) return@forEachIndexed
                Mod69Progress.update(context, id, title, ext.name, index, toInstall.size, force = true)
                when (runCatching { runInstall(manager.installExtension(ext)) }.getOrNull()) {
                    InstallStep.Installed -> done += ext.name
                    null -> waiting += ext.name
                    else -> failed += ext.name
                }
            }
            val names = Injekt.get<SourceManager>().let { sm ->
                notFound.map { id -> sm.getOrStub(id).name.ifBlank { "source $id" } }
            }
            val untrusted = manager.untrustedExtensionsFlow.first().map { it.name }
            val noStores = runCatching {
                Injekt.get<mihon.domain.extension.repository.ExtensionStoreRepository>().getAll().isEmpty()
            }.getOrDefault(false)
            if (toInstall.isEmpty() && untrusted.isEmpty() && !noStores && names.isEmpty()) {
                context.cancelMod69(id)
                return@withLock 0
            }
            Mod69Progress.finish(
                context,
                id,
                "Missing extensions: ${done.size} installed",
                buildList {
                    if (done.isNotEmpty()) add("Installed: ${done.joinToString()}")
                    if (waiting.isNotEmpty()) add("Waiting for your tap: ${waiting.joinToString()}")
                    if (failed.isNotEmpty()) add("Failed: ${failed.joinToString()}")
                    if (untrusted.isNotEmpty()) {
                        add("Installed but waiting for Trust: ${untrusted.joinToString()} (Browse → Extensions → Trust)")
                    }
                    if (noStores) add("No extension stores added yet: add one in Browse → Extensions, then tap Install missing extensions")
                    if (names.isNotEmpty() && !noStores) add("Not in your extension stores: ${names.joinToString()}")
                },
            )
            toInstall.size + notFound.size
        }
    }

    private fun Context.cancelMod69(id: Int) {
        runCatching { androidx.core.app.NotificationManagerCompat.from(this).cancel(id) }
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<Mod69ExtensionUpdateJob>(12, TimeUnit.HOURS, 2, TimeUnit.HOURS)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("mod69_extension_update", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

/** 69 mod: checks for extension updates every 12 hours and updates them when the 69 setting is on. */
class Mod69ExtensionUpdateJob(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Injekt.get<SourcePreferences>().mod69AutoUpdateExtensions().get()) return Result.success()
        return try {
            Injekt.get<ExtensionManager>().findAvailableExtensions()
            Mod69Extensions.updateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "69: background extension update failed" }
            Result.retry()
        }
    }
}
// KMK <--
