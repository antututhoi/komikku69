package eu.kanade.tachiyomi.ui.reader

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inspector.WindowInspector
import android.widget.FrameLayout
import android.widget.TextView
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

    /**
     * A strip with [label] at the top of [activity]. It is only shown while you leave the window, so it ends up on
     * the small picture in the recent apps: some phones (Samsung) always write the app's own name there.
     */
    fun strip(activity: Activity, label: String): View {
        val density = activity.resources.displayMetrics.density
        val pad = (14 * density).toInt()
        val text = TextView(activity).apply {
            text = label
            textSize = 20f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(pad, pad * 2 / 3, pad, pad * 2 / 3)
            background = GradientDrawable().apply {
                cornerRadius = 20 * density
                setColor(0xE6101010.toInt())
                setStroke(density.toInt().coerceAtLeast(1), 0xFFA6A6A6.toInt())
            }
            visibility = View.INVISIBLE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val place = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        place.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        place.setMargins(pad, (56 * density).toInt(), pad, 0)
        activity.addContentView(text, place)
        return text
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

    /** Whether [task] is a reader window, opened by its own name or by one of the numbered ones. */
    private fun isReader(task: ActivityManager.AppTask): Boolean {
        val info = task.taskInfo ?: return false
        val name = Mod69ReaderWindowActivity::class.java.name
        val component = info.baseIntent.component?.className
        return info.baseActivity?.className == name || component == name || component?.startsWith(NUMBERED) == true
    }

    /**
     * The first of the names "Reader 1" to "Reader 10" that no open window has. Some home screens write the name from
     * the app's manifest above a window, which can't be changed while the app runs.
     */
    fun freeReader(context: Context): ComponentName {
        val used = runCatching {
            context.getSystemService<ActivityManager>()!!.appTasks.mapNotNull { it.taskInfo?.baseIntent?.component?.className }
        }.getOrDefault(emptyList())
        val number = (1..10).firstOrNull { "$NUMBERED$it" !in used } ?: 10
        return ComponentName(context, "$NUMBERED$number")
    }

    private const val NUMBERED = "eu.kanade.tachiyomi.ui.reader.Mod69Reader_"

    /** Whether one of the app's own windows (a dialog, a menu) has the focus now. */
    fun hasOwnFocus(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && WindowInspector.getGlobalWindowViews().any { it.hasWindowFocus() }

    /** Closes the oldest reader windows until only [limit] are left. */
    fun closeOldest(context: Context, limit: Int) {
        runCatching {
            // the list starts with the window used last
            context.getSystemService<ActivityManager>()!!.appTasks
                .filter { isReader(it) }
                .drop(limit.coerceAtLeast(1))
                .forEach { it.finishAndRemoveTask() }
        }
    }
}
// KMK <--
