package tachiyomi.source.local.io

import com.hippo.unifile.UniFile
import tachiyomi.domain.storage.service.StorageManager

// KMK -->
/** 69 mod CMP-SR-7: "local" folders on SD cards and USB drives; filled in by the app when the setting is on. */
object Mod69ExtraLocal {
    @Volatile
    var dirs: () -> List<UniFile> = { emptyList() }
}
// KMK <--

actual class LocalSourceFileSystem(
    private val storageManager: StorageManager,
) {

    actual fun getBaseDirectory(): UniFile? {
        return storageManager.getLocalSourceDirectory()
    }

    actual fun getFilesInBaseDirectory(): List<UniFile> {
        val files = getBaseDirectory()?.listFiles().orEmpty().toList()
        // KMK -->
        val extra = Mod69ExtraLocal.dirs().flatMap { it.listFiles().orEmpty().toList() }
        return if (extra.isEmpty()) files else (files + extra).distinctBy { it.name }
        // KMK <--
    }

    actual fun getMangaDirectory(name: String): UniFile? {
        return getBaseDirectory()
            ?.findFile(name)
            ?.takeIf { it.isDirectory }
            // KMK -->
            ?: Mod69ExtraLocal.dirs().firstNotNullOfOrNull { dir -> dir.findFile(name)?.takeIf { it.isDirectory } }
        // KMK <--
    }

    actual fun getFilesInMangaDirectory(name: String): List<UniFile> {
        return getMangaDirectory(name)?.listFiles().orEmpty().toList()
    }
}
