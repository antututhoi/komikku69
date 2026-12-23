package eu.kanade.tachiyomi.ui.reader

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.getSystemService
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.util.formatChapterNumber
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod: names for the app's windows in the recent apps list, and a limit for the reader windows. */
object Mod69Windows {

    private val volume = Regex("""\bvol(?:ume)?\.?\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    /** Chapter first: Android cuts the end of long names. */
    fun chapterLabel(context: Context, chapterName: String, chapterNumber: Double, title: String): String {
        val vol = volume.find(chapterName)?.groupValues?.get(1)
        val chapter = when {
            chapterNumber < 0 -> chapterName
            vol != null -> context.stringResource(
                KMR.strings.mod69_window_volume,
                vol,
                formatChapterNumber(chapterNumber),
            )
            else -> context.stringResource(KMR.strings.mod69_window_chapter, formatChapterNumber(chapterNumber))
        }
        return "$chapter · $title"
    }

    /** Shows [label] and the cover of [manga] for this window. Nothing is shown in incognito mode. */
    suspend fun name(activity: Activity, label: String, manga: Manga) {
        if (Injekt.get<BasePreferences>().incognitoMode.get()) return
        set(activity, label, null)
        val request = ImageRequest.Builder(activity).data(manga).size(192).allowHardware(false).build()
        val cover = runCatching { activity.imageLoader.execute(request).image?.toBitmap() }.getOrNull() ?: return
        set(activity, label, square(cover))
    }

    fun clear(activity: Activity) = set(activity, null, null)

    @Suppress("DEPRECATION")
    private fun set(activity: Activity, label: String?, icon: Bitmap?) {
        runCatching { activity.setTaskDescription(ActivityManager.TaskDescription(label, icon)) }
    }

    private fun square(cover: Bitmap): Bitmap {
        val side = minOf(cover.width, cover.height)
        return Bitmap.createBitmap(cover, (cover.width - side) / 2, 0, side, side)
    }

    /** Closes the oldest reader windows until only [limit] are left. */
    fun closeOldest(context: Context, limit: Int) {
        runCatching {
            // the list starts with the window used last
            context.getSystemService<ActivityManager>()!!.appTasks
                .filter {
                    it.taskInfo?.baseActivity?.className == Mod69ReaderWindowActivity::class.java.name ||
                        it.taskInfo?.baseIntent?.component?.className == Mod69ReaderWindowActivity::class.java.name
                }
                .drop(limit.coerceAtLeast(1))
                .forEach { it.finishAndRemoveTask() }
        }
    }
}
// KMK <--
