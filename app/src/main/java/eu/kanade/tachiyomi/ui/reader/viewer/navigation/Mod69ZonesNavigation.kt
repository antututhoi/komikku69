package eu.kanade.tachiyomi.ui.reader.viewer.navigation

import android.app.Application
import android.graphics.PointF
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.core.content.getSystemService
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchFunctions
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchGesture
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchLayout
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod P2: touch zones where every zone has a function for tap, long press and double tap. */
class Mod69ZonesNavigation(
    private val layout: Mod69TouchLayout,
    rightToLeft: Boolean,
) : ViewerNavigation() {

    private val preferences = Injekt.get<ReaderPreferences>()
    private val saved = Mod69TouchFunctions.parse(preferences.mod69TouchFunctions().get())
    private val mirror = rightToLeft && layout != Mod69TouchLayout.GRID && preferences.mod69TouchMirror().get()
    private val keepInPlace = preferences.mod69TouchKeepRotation().get()

    override var regionList: List<Region> = emptyList()
        get() = zones().mapIndexed { zone, rect ->
            val function = Mod69TouchFunctions.chosen(saved, layout, Mod69TouchGesture.TAP, zone)
                ?: layout.defaultTap(zone)
            Region(rect, regionOf(function))
        }

    /** The function chosen for a long press or double tap at [pos], or null for the normal behaviour. */
    fun functionAt(pos: PointF, gesture: Mod69TouchGesture): Mod69ReaderFunction? {
        val zone = getRegions().indexOfFirst { it.rectF.contains(pos.x, pos.y) }
        return if (zone < 0) null else Mod69TouchFunctions.chosen(saved, layout, gesture, zone)
    }

    private fun zones(): List<RectF> {
        val mirrored = if (mirror) layout.zones.map { RectF(1f - it.right, it.top, 1f - it.left, it.bottom) } else layout.zones
        if (!keepInPlace) return mirrored
        val display = Injekt.get<Application>().getSystemService<DisplayManager>()?.getDisplay(Display.DEFAULT_DISPLAY)
        return when (display?.rotation) {
            Surface.ROTATION_90 -> mirrored.map { RectF(it.top, 1f - it.right, it.bottom, 1f - it.left) }
            Surface.ROTATION_270 -> mirrored.map { RectF(1f - it.bottom, it.left, 1f - it.top, it.right) }
            Surface.ROTATION_180 -> mirrored.map { RectF(1f - it.right, 1f - it.bottom, 1f - it.left, 1f - it.top) }
            else -> mirrored
        }
    }

    // the basic ones stay what they are, so panel-by-panel reading and long strips treat them as before
    private fun regionOf(function: Mod69ReaderFunction): NavigationRegion = when (function) {
        Mod69ReaderFunction.MENU -> NavigationRegion.MENU
        Mod69ReaderFunction.NEXT -> NavigationRegion.NEXT
        Mod69ReaderFunction.PREV -> NavigationRegion.PREV
        Mod69ReaderFunction.LEFT -> NavigationRegion.LEFT
        Mod69ReaderFunction.RIGHT -> NavigationRegion.RIGHT
        else -> NavigationRegion.FUNCTION(function)
    }
}
// KMK <--
