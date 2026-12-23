package eu.kanade.tachiyomi.util.storage

import android.content.Context
import com.hippo.unifile.UniFile
import eu.kanade.domain.source.service.SourcePreferences
import tachiyomi.source.local.io.Mod69ExtraLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KMK -->
/** 69 mod CMP-SR-7: finds "local" folders on SD cards and USB drives. */
object Mod69ExternalLocal {

    private val parents = listOf("", "69-Komikku", "Komikku", "Mihon", "Tachiyomi")

    fun install(context: Context) {
        val app = context.applicationContext
        Mod69ExtraLocal.dirs = {
            if (Injekt.get<SourcePreferences>().mod69ExternalLocal().get()) find(app) else emptyList()
        }
    }

    private fun find(context: Context): List<UniFile> = context.getExternalFilesDirs(null)
        // the first one is the phone's own storage
        .drop(1)
        .filterNotNull()
        .map { File(it.path.substringBefore("/Android/")) }
        .flatMap { root -> parents.map { File(if (it.isEmpty()) root else File(root, it), "local") } }
        .filter { it.isDirectory }
        .mapNotNull(UniFile::fromFile)
}
// KMK <--
