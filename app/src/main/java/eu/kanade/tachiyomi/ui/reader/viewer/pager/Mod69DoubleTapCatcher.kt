package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.hypot

// KMK -->
/**
 * 69 mod P2: finds the second tap of a double tap before the page gets it. When [functionFor] has an action for that
 * place, the whole second tap is kept away from the page and the action runs when the finger leaves the screen.
 */
class Mod69DoubleTapCatcher(context: Context, private val functionFor: (MotionEvent) -> (() -> Unit)?) {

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
            }
            MotionEvent.ACTION_POINTER_DOWN -> isTap = false
            MotionEvent.ACTION_MOVE -> if (hypot(ev.x - downX, ev.y - downY) > slop) isTap = false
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
                    lastTapTime = ev.eventTime
                    lastTapX = ev.x
                    lastTapY = ev.y
                }
            }
        }
        return action != null
    }
}
// KMK <--
