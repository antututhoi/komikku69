package eu.kanade.tachiyomi.util.system

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.ViewGroup
import kotlin.math.roundToInt

// KMK -->
/** 69 mod FRK-02: how often the screen draws a new picture while reading. Fewer pictures = less heat and battery. */
object Mod69ScreenHz {

    const val AUTO = 0
    const val HIGHEST = -1

    private fun modes(activity: Activity): List<Display.Mode> {
        val display = display(activity) ?: return emptyList()
        val now = display.mode
        return display.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
    }

    @Suppress("DEPRECATION")
    private fun display(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else activity.windowManager.defaultDisplay

    /** The speeds this screen can really show, lowest first. */
    fun speeds(activity: Activity): List<Int> =
        modes(activity).map { it.refreshRate.roundToInt() }.distinct().sorted()

    fun apply(activity: Activity, hz: Int) {
        val modes = modes(activity)
        val mode = when (hz) {
            AUTO -> null
            HIGHEST -> modes.maxByOrNull { it.refreshRate }
            // A screen that can't go as low is set to its lowest speed that shows each picture equally long
            else ->
                modes.filter { it.refreshRate.roundToInt() >= hz }
                    .minWithOrNull(compareBy({ it.refreshRate.roundToInt() % hz != 0 }, { it.refreshRate }))
                    ?: modes.maxByOrNull { it.refreshRate }
        }
        activity.window.attributes = activity.window.attributes.apply {
            preferredDisplayModeId = mode?.modeId ?: 0
        }
        // Android 15 can also draw the app slower than the screen itself
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val rate = if (hz > 0) hz.toFloat() else 0f
            (activity.window.decorView as? ViewGroup)?.propagateRequestedFrameRate(rate, true)
        }
    }
}
// KMK <--
