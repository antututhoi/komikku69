package eu.kanade.tachiyomi.data.sync.lan

import android.content.Context
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.sync.service.SyncData
import eu.kanade.tachiyomi.data.sync.service.SyncService
import kotlinx.serialization.json.Json

// KMK -->
/** 69 mod FRK-23: puts the libraries of two devices together with the same rules as the other sync services. */
internal class Mod69LanSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
) : SyncService(context, json, syncPreferences) {

    /** Not used: there is no server, see [Mod69Lan.sync]. */
    override suspend fun doSync(syncData: SyncData): Backup? = null

    fun merge(first: Backup, second: Backup, isFirstTime: Boolean): Backup {
        val other = second.mod69WithCategoryNumbersOf(first.backupCategories)
        if (isFirstTime) mod69KeepAll(first, other)
        val firstHistory = first.backupManga.associate { (it.source to it.url) to it.history }
        val otherHistory = other.backupManga.associate { (it.source to it.url) to it.history }

        val merged = mergeSyncData(SyncData(backup = first), SyncData(backup = other)).backup!!
        merged.backupManga.forEach {
            val key = it.source to it.url
            it.history = mod69JoinHistory(firstHistory[key].orEmpty(), otherHistory[key].orEmpty())
        }
        return merged.copy(
            backupExtensionStores = (first.backupExtensionStores + other.backupExtensionStores).distinctBy { it.indexUrl },
        )
    }
}
// KMK <--
