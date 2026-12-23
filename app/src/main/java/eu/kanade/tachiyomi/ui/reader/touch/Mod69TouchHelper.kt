package eu.kanade.tachiyomi.ui.reader.touch

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.widget.Magnifier
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerViewer
import eu.kanade.tachiyomi.ui.reader.viewer.pager.R2LPagerViewer
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonViewer
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.kmk.KMR
import kotlin.math.abs
import kotlin.math.roundToInt

// KMK -->
/** 69 mod P3 / P6: touches that belong to the reader itself (screen edges, magnifiers, holding a zone), before the page gets them. */
class Mod69TouchHelper(private val activity: ReaderActivity, private val preferences: ReaderPreferences) {

    enum class Result { PASS, TAKE, TAKE_AND_CANCEL }

    private enum class Edge { TOP, BOTTOM }

    /** Where the finger is, for the touch dot. */
    var dot by mutableStateOf<Offset?>(null)
        private set

    /** Short text in the middle of the screen while sliding along an edge. */
    var message by mutableStateOf<String?>(null)
        private set

    /** The enlarged speech balloon. */
    var balloon by mutableStateOf<Bitmap?>(null)
        private set

    private var isDown = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downAt = 0L

    private val view: View get() = activity.binding.viewerContainer
    private val density = activity.resources.displayMetrics.density

    fun onTouch(ev: MotionEvent, readerIsFree: Boolean): Result {
        val action = ev.actionMasked
        val isEnd = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
        lastX = ev.x
        lastY = ev.y
        if (action == MotionEvent.ACTION_DOWN) {
            isDown = true
            downX = ev.x
            downY = ev.y
            downAt = ev.eventTime
        }
        if (isEnd) isDown = false
        dot = if (isEnd || !preferences.mod69TouchDot().get()) null else Offset(ev.x, ev.y)

        if (balloon != null) {
            if (isEnd) balloon = null
            return Result.TAKE
        }
        magnifierTouch(ev, isEnd)?.let { return it }
        if (isHolding) {
            if (isEnd) isHolding = false
            return if (cancelSent) Result.TAKE else Result.TAKE_AND_CANCEL.also { cancelSent = true }
        }
        return if (readerIsFree || edgeActive) edgeTouch(ev, isEnd) else Result.PASS
    }

    // ---- edges
    private var edge: Edge? = null
    private var edgeActive = false
    private var edgeStart = 0
    private var edgeTarget = 0

    private fun edgeTouch(ev: MotionEvent, isEnd: Boolean): Result {
        val dx = ev.x - downX
        val dy = ev.y - downY
        when {
            ev.actionMasked == MotionEvent.ACTION_DOWN -> {
                edgeActive = false
                edge = when {
                    ev.y < 56 * density && preferences.mod69EdgeBrightness().get() -> Edge.TOP
                    ev.y > view.height - 72 * density && preferences.mod69EdgeProgress().get() -> Edge.BOTTOM
                    else -> null
                }
            }
            edge == null -> return Result.PASS
            isEnd -> {
                val wasActive = edgeActive
                if (wasActive && edge == Edge.BOTTOM && ev.actionMasked == MotionEvent.ACTION_UP) {
                    activity.moveToPageIndex(edgeTarget)
                }
                edge = null
                edgeActive = false
                message = null
                return if (wasActive) Result.TAKE else Result.PASS
            }
            ev.pointerCount > 1 && !edgeActive -> edge = null
            edgeActive -> {
                slide(dx)
                return Result.TAKE
            }
            abs(dy) > 24 * density -> edge = null
            abs(dx) > 20 * density && abs(dx) > abs(dy) * 2 -> {
                edgeActive = true
                edgeStart = when {
                    edge == Edge.BOTTOM -> activity.viewModel.state.value.currentPage - 1
                    preferences.customBrightness.get() -> preferences.customBrightnessValue.get()
                    else -> 40
                }
                slide(dx)
                return Result.TAKE_AND_CANCEL
            }
        }
        return Result.PASS
    }

    private fun slide(dx: Float) {
        val part = dx / view.width.coerceAtLeast(1)
        if (edge == Edge.TOP) {
            val value = (edgeStart + part * 120).roundToInt().coerceIn(-75, 100)
            preferences.customBrightnessValue.set(value)
            preferences.customBrightness.set(true)
            message = activity.stringResource(KMR.strings.mod69_brightness_now, value)
        } else {
            val state = activity.viewModel.state.value
            val last = (state.totalPages - 1).coerceAtLeast(0)
            val direction = if (state.viewer is R2LPagerViewer) -1 else 1
            edgeTarget = (edgeStart + direction * part * last * 1.2f).roundToInt().coerceIn(0, last)
            message = "${edgeTarget + 1} / ${last + 1}"
        }
    }

    // ---- hold a page-turn zone
    private var isHolding = false
    private var cancelSent = false

    fun startHold(region: NavigationRegion): Boolean {
        if (!isDown || !preferences.mod69HoldScroll().get()) return false
        val viewer = activity.viewModel.state.value.viewer
        val function = when (region) {
            NavigationRegion.NEXT -> Mod69ReaderFunction.NEXT
            NavigationRegion.PREV -> Mod69ReaderFunction.PREV
            NavigationRegion.LEFT -> Mod69ReaderFunction.LEFT
            NavigationRegion.RIGHT -> Mod69ReaderFunction.RIGHT
            else -> return false
        }
        isHolding = true
        cancelSent = false
        activity.lifecycleScope.launch {
            val forward = function == Mod69ReaderFunction.NEXT || function == Mod69ReaderFunction.RIGHT
            var last = SystemClock.uptimeMillis()
            while (isHolding && isDown) {
                when (viewer) {
                    is WebtoonViewer -> {
                        // by time, so the speed is the same on slow and fast phones
                        val now = SystemClock.uptimeMillis()
                        val step = (450 * density * (now - last).coerceAtMost(100) / 1000f).roundToInt()
                        last = now
                        viewer.mod69ScrollALittle(if (forward) step else -step)
                        delay(8)
                    }
                    is PagerViewer -> {
                        activity.mod69RunFunction(function)
                        delay(600)
                    }
                    else -> break
                }
            }
            isHolding = false
        }
        return true
    }

    // ---- magnifier: a box at the edge of the screen shows what is under the finger
    private var magnifier: Any? = null
    private var magnifierStays = false
    private var magnifierCancelled = false

    /** While a finger is down it works until that finger lifts, otherwise until the next short tap. */
    fun startMagnifier(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            activity.toast(KMR.strings.mod69_magnifier_old)
            return false
        }
        if (magnifier != null) {
            stopMagnifier()
            return false
        }
        magnifier = Magnifier.Builder(view)
            .setSize((view.width * 0.92f).roundToInt(), (minOf(view.height * 0.3f, view.width * 0.6f)).roundToInt())
            .setInitialZoom(preferences.mod69MagnifierZoom().get() / 100f)
            .setCornerRadius(12 * density)
            .setElevation(8 * density)
            .build()
        magnifierStays = !isDown
        magnifierCancelled = false
        if (isDown) showMagnifier(lastX, lastY)
        return true
    }

    private fun stopMagnifier() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) (magnifier as? Magnifier)?.dismiss()
        magnifier = null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun showMagnifier(x: Float, y: Float) {
        val glass = magnifier as? Magnifier ?: return
        val half = glass.height / 2f
        val middle = if (y > view.height / 2f) half + 24 * density else view.height - half - 24 * density
        glass.show(x, y, view.width / 2f, middle)
    }

    private fun magnifierTouch(ev: MotionEvent, isEnd: Boolean): Result? {
        if (magnifier == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (!isEnd) {
            showMagnifier(ev.x, ev.y)
        } else if (!magnifierStays) {
            stopMagnifier()
        } else {
            (magnifier as? Magnifier)?.dismiss()
            val isTap = ev.eventTime - downAt < 250 && abs(ev.x - downX) < 12 * density && abs(ev.y - downY) < 12 * density
            if (isTap) stopMagnifier()
        }
        if (magnifierStays || magnifierCancelled) return Result.TAKE
        magnifierCancelled = true
        return Result.TAKE_AND_CANCEL
    }

    // ---- balloon
    fun findBalloon() {
        val root = activity.window.decorView
        if (root.width <= 0 || root.height <= 0) return
        val x = lastX
        val y = lastY
        val shot = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(activity.window, shot, { result ->
            activity.lifecycleScope.launch {
                val part = if (result == PixelCopy.SUCCESS) {
                    withContext(Dispatchers.Default) { balloonAt(shot, x, y) }
                } else {
                    null
                }
                if (part == null) activity.toast(KMR.strings.mod69_no_balloon) else balloon = part
            }
        }, Handler(Looper.getMainLooper()))
    }

    /** The white area around the finger, if it is closed and not as big as the page. */
    private fun balloonAt(shot: Bitmap, x: Float, y: Float): Bitmap? {
        val scale = shot.width / 270f
        val w = 270
        val h = (shot.height / scale).roundToInt()
        val small = Bitmap.createScaledBitmap(shot, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        fun isLight(i: Int): Boolean {
            val p = pixels[i]
            return ((p shr 16 and 255) * 299 + (p shr 8 and 255) * 587 + (p and 255) * 114) / 1000 > 205
        }
        // the finger may be on a letter: take the nearest light spot
        val fx = (x / scale).roundToInt()
        val fy = (y / scale).roundToInt()
        var start = -1
        search@ for (r in 0..12) {
            for (dy in -r..r) {
                for (dx in -r..r) {
                    if (maxOf(abs(dx), abs(dy)) != r) continue
                    val cx = fx + dx
                    val cy = fy + dy
                    if (cx in 0 until w && cy in 0 until h && isLight(cy * w + cx)) {
                        start = cy * w + cx
                        break@search
                    }
                }
            }
        }
        if (start < 0) return null
        val seen = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        queue[tail++] = start
        seen[start] = true
        val box = Rect(start % w, start / w, start % w, start / w)
        while (head < tail) {
            val i = queue[head++]
            val px = i % w
            val py = i / w
            box.union(px, py)
            fun visit(ok: Boolean, n: Int) {
                if (ok && !seen[n] && isLight(n)) {
                    seen[n] = true
                    queue[tail++] = n
                }
            }
            visit(px > 0, i - 1)
            visit(px < w - 1, i + 1)
            visit(py > 0, i - w)
            visit(py < h - 1, i + w)
        }
        val tooSmall = box.width() < 12 || box.height() < 12
        val tooBig = box.width().toLong() * box.height() > w.toLong() * h * 45 / 100 || box.width() > w * 9 / 10
        if (tooSmall || tooBig) return null
        val edge = 4
        val left = ((box.left - edge) * scale).toInt().coerceAtLeast(0)
        val top = ((box.top - edge) * scale).toInt().coerceAtLeast(0)
        val right = ((box.right + edge) * scale).toInt().coerceAtMost(shot.width)
        val bottom = ((box.bottom + edge) * scale).toInt().coerceAtMost(shot.height)
        return Bitmap.createBitmap(shot, left, top, right - left, bottom - top)
    }
}
// KMK <--
