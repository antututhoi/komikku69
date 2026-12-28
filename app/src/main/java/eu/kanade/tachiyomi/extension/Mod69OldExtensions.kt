package eu.kanade.tachiyomi.extension

import android.app.Application
import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import exh.log.xLogE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

// KMK -->
/** 69 mod FRK-33: keeps the version an extension had before an update, to go back to it when the new one is broken. */
object Mod69OldExtensions {

    data class Old(val file: File, val versionCode: Long, val versionName: String)

    private const val KEEP = 2

    private val context by lazy { Injekt.get<Application>() }
    private val held by lazy { Injekt.get<SourcePreferences>().mod69HeldExtensions() }

    /** Goes up when something was saved or used. */
    private val state = MutableStateFlow(0)
    val changes = state.asStateFlow()

    /** Waiting for Android to remove the newer version: package name to the file to install after that. */
    private val waiting by lazy { context.getSharedPreferences("mod69_old_extensions", Context.MODE_PRIVATE) }

    private fun folder(pkgName: String) = File(File(context.filesDir, "mod69_old_extensions"), pkgName)

    /** The saved versions, newest first. */
    fun of(pkgName: String): List<Old> = folder(pkgName).listFiles().orEmpty()
        .filter { it.extension == "apk" }
        .mapNotNull { file ->
            val code = file.name.substringBefore('_').toLongOrNull() ?: return@mapNotNull null
            Old(file, code, file.nameWithoutExtension.substringAfter('_'))
        }
        .sortedByDescending { it.versionCode }

    /** Called right before [newFile] is installed. */
    fun save(pkgName: String, newFile: File) {
        try {
            val now = ExtensionLoader.getExtensionPackageInfoFromPkgName(context, pkgName) ?: return
            val new = context.packageManager.getPackageArchiveInfo(newFile.absolutePath, 0) ?: return
            val code = PackageInfoCompat.getLongVersionCode(now)
            if (code >= PackageInfoCompat.getLongVersionCode(new)) return
            val source = File(now.applicationInfo?.sourceDir ?: return)
            val target = File(folder(pkgName), "${code}_${now.versionName}.apk")
            if (!target.exists()) {
                target.parentFile?.mkdirs()
                val part = File(target.parentFile, "part")
                source.copyTo(part, overwrite = true)
                part.renameTo(target)
            }
            of(pkgName).drop(KEEP).forEach { it.file.delete() }
            // An update you start yourself ends the pause of the automatic ones
            held.set(held.get().filterNot { it.startsWith("$pkgName:") }.toSet())
            state.value++
        } catch (e: Exception) {
            xLogE("The old version of $pkgName could not be kept", e)
        }
    }

    /** True while automatic updates leave this extension alone: you went back from [available] or a newer one. */
    fun isHeld(pkgName: String, available: Long): Boolean =
        held.get().any { it.substringBefore(':') == pkgName && (it.substringAfter(':').toLongOrNull() ?: 0) >= available }

    /** @return false when it could not be started. An extension of Android itself asks two times: remove, then install. */
    fun goBack(extension: Extension.Installed, old: Old): Boolean {
        val manager = Injekt.get<ExtensionManager>()
        val pkgName = extension.pkgName
        val started = if (extension.isShared) {
            waiting.edit().putString(pkgName, old.file.name).apply()
            manager.mod69Uninstall(pkgName)
            true
        } else {
            ExtensionLoader.installPrivateExtensionFile(context, old.file, mod69Older = true)
        }
        if (started) {
            held.set(held.get().filterNot { it.startsWith("$pkgName:") }.toSet() + "$pkgName:${extension.versionCode}")
            state.value++
        }
        return started
    }

    /** The newer version is gone: the old one to install now, if you asked for it. */
    internal fun takeWaiting(pkgName: String): File? {
        val name = waiting.getString(pkgName, null) ?: return null
        waiting.edit().remove(pkgName).apply()
        return File(folder(pkgName), name).takeIf { it.isFile }
    }

    /** Stop waiting, for example when removing was cancelled. */
    fun cancelWaiting(pkgName: String) = waiting.edit().remove(pkgName).apply()
}
// KMK <--
