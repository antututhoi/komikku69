package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.view.MotionEvent
import android.view.ViewConfiguration
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale
import kotlin.math.abs

// KMK -->
/** 69 mod RD-3: autoscroll is paused by a tap (shared with the autoscroll loop in the reader). */
object Mod69AutoscrollState {
    @Volatile
    var paused = false
}

/**
 * 69 mod RD-3: touch controls while autoscroll runs in a long strip.
 * Tap = pause / resume · swipe up = faster · swipe down = slower · swipe sideways = stop ·
 * two fingers = scroll by hand · long press = menu.
 */
class Mod69AutoscrollGestures(
    private val activity: ReaderActivity,
    private val recycler: WebtoonRecyclerView,
) {
    private val prefs = Injekt.get<ReaderPreferences>()
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private val swipe = 60f * activity.resources.displayMetrics.density

    private var active = false
    private var twoFingers = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var lastY = 0f

    private fun shouldHandle(): Boolean {
        val state = activity.viewModel.state.value
        return prefs.mod69AutoscrollGestures().get() && state.autoScroll && !state.menuVisible
    }

    /** Returns true when the event was used here (the strip then doesn't see it). */
    fun onTouch(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                active = shouldHandle()
                if (!active) return false
                twoFingers = false
                downX = ev.x
                downY = ev.y
                downTime = ev.eventTime
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!active) return false
                twoFingers = true
                lastY = averageY(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!active) return false
                if (twoFingers && ev.pointerCount >= 2) {
                    val y = averageY(ev)
                    recycler.scrollBy(0, (lastY - y).toInt())
                    lastY = y
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (!active) return false
                if (ev.pointerCount >= 2) lastY = averageY(ev, skip = ev.actionIndex)
            }
            MotionEvent.ACTION_UP -> {
                if (!active) return false
                active = false
                if (!twoFingers) onGesture(ev.x - downX, ev.y - downY, ev.eventTime - downTime)
            }
            MotionEvent.ACTION_CANCEL -> {
                if (!active) return false
                active = false
            }
            else -> if (!active) return false
        }
        return true
    }

    private fun onGesture(dx: Float, dy: Float, time: Long) {
        val small = abs(dx) < slop * 2 && abs(dy) < slop * 2
        when {
            small && time >= ViewConfiguration.getLongPressTimeout() -> activity.toggleMenu()
            small -> {
                Mod69AutoscrollState.paused = !Mod69AutoscrollState.paused
                if (Mod69AutoscrollState.paused) recycler.stopScroll()
                hint(if (Mod69AutoscrollState.paused) KMR.strings.mod69_as_paused else KMR.strings.mod69_as_resumed)
            }
            abs(dx) > abs(dy) && abs(dx) > swipe -> {
                Mod69AutoscrollState.paused = false
                recycler.stopScroll()
                activity.viewModel.toggleAutoScroll(false)
                hint(KMR.strings.mod69_as_stopped)
            }
            abs(dy) > swipe -> changeSpeed(faster = dy < 0)
        }
    }

    private fun changeSpeed(faster: Boolean) {
        val now = prefs.autoscrollInterval.get().takeIf { it > 0f } ?: 3f
        val next = (if (faster) now / 1.25f else now * 1.25f).coerceIn(0.5f, 60f)
        val text = String.format(Locale.ROOT, "%.1f", next)
        activity.viewModel.setAutoScrollFrequency(text)
        if (prefs.mod69AutoscrollHints().get()) {
            activity.toast(
                activity.stringResource(
                    if (faster) KMR.strings.mod69_as_faster else KMR.strings.mod69_as_slower,
                    text,
                ),
            )
        }
    }

    private fun hint(res: dev.icerock.moko.resources.StringResource) {
        if (prefs.mod69AutoscrollHints().get()) activity.toast(activity.stringResource(res))
    }

    private fun averageY(ev: MotionEvent, skip: Int = -1): Float {
        var sum = 0f
        var n = 0
        for (i in 0 until ev.pointerCount) {
            if (i == skip) continue
            sum += ev.getY(i)
            n++
        }
        return if (n == 0) ev.y else sum / n
    }
}
// KMK <--
