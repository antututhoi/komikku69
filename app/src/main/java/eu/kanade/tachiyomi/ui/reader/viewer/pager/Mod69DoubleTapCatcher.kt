package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.hypot

// KMK -->
/**
 * 69 mod P2: finds the second tap of a double tap before the page gets it. When [functionFor] has an action for that
 * place, the whole second tap is kept away from the page and the action runs when the finger leaves the screen.
 * When the finger moves instead (tap, then hold and drag), the page zooms with it and no action runs.
 *
 * @param zoomStart called where the drag began; false when the page can't be zoomed
 * @param zoomBy called with how far the finger is below that place
 */
class Mod69DoubleTapCatcher(
    context: Context,
    private val zoomStart: (x: Float, y: Float) -> Boolean,
    private val zoomBy: (dy: Float) -> Unit,
    private val functionFor: (MotionEvent) -> (() -> Unit)?,
) {

    private val configuration = ViewConfiguration.get(context)
    private val slop = configuration.scaledTouchSlop
    private val doubleTapSlop = configuration.scaledDoubleTapSlop
    private val doubleTapTime = ViewConfiguration.getDoubleTapTimeout()
    private val longPressTime = ViewConfiguration.getLongPressTimeout()

    private var downX = 0f
    private var downY = 0f
    private var isTap = false
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var action: (() -> Unit)? = null
    private var isZooming = false

    /** Returns true while the touch belongs to a caught double tap. */
    fun onTouch(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isTap = true
                val second = ev.eventTime - lastTapTime <= doubleTapTime &&
                    hypot(ev.x - lastTapX, ev.y - lastTapY) <= doubleTapSlop
                lastTapTime = 0L
                action = if (second) functionFor(ev) else null
                isZooming = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> isTap = false
            MotionEvent.ACTION_MOVE -> {
                if (isTap && hypot(ev.x - downX, ev.y - downY) > slop) {
                    isTap = false
                    // from here on, so the page does not jump by the first bit of the way
                    downY = ev.y
                    isZooming = action != null && zoomStart(downX, downY)
                }
                if (isZooming && ev.pointerCount == 1) zoomBy(ev.y - downY)
            }
            MotionEvent.ACTION_CANCEL -> {
                val caught = action != null
                action = null
                isTap = false
                return caught
            }
            MotionEvent.ACTION_UP -> {
                val run = action
                action = null
                if (run != null) {
                    if (isTap) run()
                    return true
                }
                if (isTap && ev.eventTime - ev.downTime < longPressTime) {
                    // like Android: counted from the first touch, else a slow double tap is a single tap as well
                    lastTapTime = ev.downTime
                    lastTapX = ev.x
                    lastTapY = ev.y
                }
            }
        }
        return action != null
    }
}
// KMK <--
