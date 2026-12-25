package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.content.Context
import android.os.Parcelable
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.viewpager.widget.DirectionalViewPager
import eu.kanade.tachiyomi.ui.reader.viewer.GestureDetectorWithLongTap
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView
import uy.kohesive.injekt.api.get

/**
 * Pager implementation that listens for tap and long tap and allows temporarily disabling touch
 * events in order to work with child views that need to disable touch events on this parent. The
 * pager can also be declared to be vertical by creating it with [isHorizontal] to false.
 */
open class Pager(
    context: Context,
    // KMK -->
    private val mod69IsHorizontal: Boolean = true,
    // KMK <--
) : DirectionalViewPager(context, mod69IsHorizontal) {

    /**
     * Tap listener function to execute when a tap is detected.
     */
    var tapListener: ((MotionEvent) -> Unit)? = null

    /**
     * Long tap listener function to execute when a long tap is detected.
     */
    var longTapListener: ((MotionEvent) -> Boolean)? = null

    // KMK --> 69 mod P2
    /** Gives the action chosen for a double tap at this place, or null to let the page zoom as usual. */
    var mod69DoubleTapFunction: ((MotionEvent) -> (() -> Unit)?)? = null

    // P3: "drag", "swipe" or "none"
    var mod69Gesture = "drag"
    var mod69SwipeDistance = 15

    /** Called after a swipe: true = to the next item of the pager. */
    var mod69SwipeListener: ((forward: Boolean) -> Unit)? = null

    /** Whether the zoomed page can still move that way, asked when the finger comes down. */
    var mod69CanPan: ((forward: Boolean) -> Boolean)? = null
    private var mod69Start: MotionEvent? = null
    private var mod69Blocked = false to false

    private fun mod69WatchSwipe(ev: MotionEvent) {
        if (mod69Gesture != "swipe") return
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mod69Start?.recycle()
                mod69Start = MotionEvent.obtain(ev)
                mod69Blocked = (mod69CanPan?.invoke(true) == true) to (mod69CanPan?.invoke(false) == true)
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> mod69Start = null
            MotionEvent.ACTION_UP -> {
                val start = mod69Start ?: return
                mod69Start = null
                val along = if (mod69IsHorizontal) ev.x - start.x else ev.y - start.y
                val across = if (mod69IsHorizontal) ev.y - start.y else ev.x - start.x
                val size = if (mod69IsHorizontal) width else height
                val forward = along < 0
                if (kotlin.math.abs(along) < size * mod69SwipeDistance / 100f) return
                if (kotlin.math.abs(along) < kotlin.math.abs(across) * 1.5f) return
                if (if (forward) mod69Blocked.first else mod69Blocked.second) return
                mod69SwipeListener?.invoke(forward)
            }
        }
    }

    /** P7: length of the page animation in milliseconds, 0 = normal. */
    fun mod69SetTurnSpeed(ms: Int) {
        if (ms <= 0) return
        runCatching {
            var type: Class<*>? = javaClass
            while (type != null) {
                type.declaredFields.filter { it.type == android.widget.Scroller::class.java }.forEach { field ->
                    field.isAccessible = true
                    field.set(
                        this,
                        object : android.widget.Scroller(context, android.view.animation.DecelerateInterpolator()) {
                            override fun startScroll(startX: Int, startY: Int, dx: Int, dy: Int, duration: Int) =
                                super.startScroll(startX, startY, dx, dy, ms)
                        },
                    )
                }
                type = type.superclass
            }
        }
    }

    /** The page to zoom when a second tap turns into a drag. */
    var mod69ZoomPage: (() -> ReaderPageImageView?)? = null

    private val mod69DoubleTap = Mod69DoubleTapCatcher(
        context,
        zoomStart = { x, y -> mod69ZoomPage?.invoke()?.mod69DragZoomStart(x, y) == true },
        zoomBy = { dy -> mod69ZoomPage?.invoke()?.mod69DragZoom(dy) },
    ) { mod69DoubleTapFunction?.invoke(it) }
    // KMK <--

    // SY -->
    var isRestoring = false

    override fun onRestoreInstanceState(state: Parcelable?) {
        isRestoring = true
        val currentItem = currentItem
        super.onRestoreInstanceState(state)
        setCurrentItem(currentItem, false)
        isRestoring = false
    }
    // SY <--

    /**
     * Gesture listener that implements tap and long tap events.
     */
    private val gestureListener = object : GestureDetectorWithLongTap.Listener() {
        override fun onSingleTapConfirmed(ev: MotionEvent): Boolean {
            tapListener?.invoke(ev)
            return true
        }

        override fun onLongTapConfirmed(ev: MotionEvent) {
            val listener = longTapListener
            if (listener != null && listener.invoke(ev)) {
                // KMK -->
                if (uy.kohesive.injekt.Injekt.get<eu.kanade.domain.ui.UiPreferences>().mod69Haptics().get() != "off") {
                    // KMK <--
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            }
        }
    }

    /**
     * Gesture detector which handles motion events.
     */
    private val gestureDetector = GestureDetectorWithLongTap(context, gestureListener)

    /**
     * Whether the gesture detector is currently enabled.
     */
    private var isGestureDetectorEnabled = true

    /**
     * Dispatches a touch event.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // KMK -->
        mod69WatchSwipe(ev)
        // KMK <--
        // KMK --> 69 mod P2: the page must not see the second tap, it would zoom
        if (isGestureDetectorEnabled && mod69DoubleTap.onTouch(ev)) {
            gestureDetector.onTouchEvent(ev)
            return true
        }
        // KMK <--
        val handled = super.dispatchTouchEvent(ev)
        if (isGestureDetectorEnabled) {
            gestureDetector.onTouchEvent(ev)
        }
        return handled
    }

    /**
     * Whether the given [ev] should be intercepted. Only used to prevent crashes when child
     * views manipulate [requestDisallowInterceptTouchEvent].
     */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // KMK -->
        if (mod69Gesture != "drag") return false
        // KMK <--
        return try {
            super.onInterceptTouchEvent(ev)
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    /**
     * Handles a touch event. Only used to prevent crashes when child views manipulate
     * [requestDisallowInterceptTouchEvent].
     */
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        // KMK -->
        if (mod69Gesture != "drag") return true
        // KMK <--
        return try {
            super.onTouchEvent(ev)
        } catch (e: NullPointerException) {
            false
        } catch (e: IndexOutOfBoundsException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    /**
     * Executes the given key event when this pager has focus. Just do nothing because the reader
     * already dispatches key events to the viewer and has more control than this method.
     */
    override fun executeKeyEvent(event: KeyEvent): Boolean {
        // Disable viewpager's default key event handling
        return false
    }

    /**
     * Enables or disables the gesture detector.
     */
    fun setGestureDetectorEnabled(enabled: Boolean) {
        isGestureDetectorEnabled = enabled
    }
}
