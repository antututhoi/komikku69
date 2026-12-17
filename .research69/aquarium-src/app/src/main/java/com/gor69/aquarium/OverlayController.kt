package com.gor69.aquarium

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * The fish layer on top of the screen, shared by both ways of showing it:
 * - normal overlay ("Display over other apps"): Android keeps it at most 80% visible
 * - accessibility overlay: can be 100% visible, touches still go through
 *
 * Pauses when the screen is off (and in battery saver if chosen) and makes sure the fish
 * start again when the screen comes back (screen events + display state + a frozen-check).
 */
class OverlayController(private val ctx: Context, private val windowType: Int) :
    SharedPreferences.OnSharedPreferenceChangeListener {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val main = Handler(Looper.getMainLooper())
    private var view: AquariumView? = null
    private var settings = AquaSettings.load(ctx)
    private var registered = false
    private var staleChecks = 0

    private val normal = windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private val events = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = applyRunState()
    }

    private val displays = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) {
            if (id == Display.DEFAULT_DISPLAY) {
                applyRunState()
                onSharedPreferenceChanged(null, null) // re-place the area after rotation
            }
        }
    }

    /** every 2 s: if the fish should be moving but no frame came for a while, restart them */
    private val watchdog = object : Runnable {
        override fun run() {
            val v = view ?: return
            if (shouldDraw()) {
                if (!v.isRunning || v.visibility != View.VISIBLE) {
                    applyRunState()
                } else if (SystemClock.uptimeMillis() - v.lastFrameUptime > 1500) {
                    staleChecks++
                    if (staleChecks >= 2) reattach() else v.kick()
                } else {
                    staleChecks = 0
                }
            }
            main.postDelayed(this, 2000)
        }
    }

    val isShown get() = view != null

    companion object {
        /** room around the area so nothing is cut at its edge */
        const val MARGIN_DP = 56f
    }

    private fun screenOn(): Boolean {
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val stateOn = d == null || d.state == Display.STATE_ON || d.state == Display.STATE_UNKNOWN
        return pm.isInteractive && stateOn
    }

    private fun shouldDraw() = screenOn() && !(settings.pauseInSaver && pm.isPowerSaveMode) &&
        !(settings.hideInApp && AquaSettings.prefs(ctx).getBoolean("appOpen", false))

    /** full screen size (to place the window on the chosen area) */
    private fun screen(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            return b.width() to b.height()
        }
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    /**
     * The window covers the area the fish may use plus a small margin around it, so fish and
     * plants can hang over the edge a little without being cut (less to draw = less battery).
     * The edge layout needs the whole screen (the middle stays empty).
     */
    private fun params(): WindowManager.LayoutParams {
        val (sw, sh) = screen()
        val s = settings
        val wholeScreen = s.fullArea || s.edgeRing
        var x = 0; var y = 0; var w = sw; var h = sh
        if (!wholeScreen) {
            val m = (MARGIN_DP * ctx.resources.displayMetrics.density).toInt()
            val l = (sw * s.areaLeft).toInt(); val t = (sh * s.areaTop).toInt()
            val r = (sw * (1f - s.areaRight)).toInt().coerceAtLeast(l + 48); val b = (sh * (1f - s.areaBottom)).toInt().coerceAtLeast(t + 48)
            x = (l - m).coerceAtLeast(0); y = (t - m).coerceAtLeast(0)
            w = (r + m).coerceAtMost(sw) - x; h = (b + m).coerceAtMost(sh) - y
        }
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!s.touchMode) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            if (wholeScreen) WindowManager.LayoutParams.MATCH_PARENT else w,
            if (wholeScreen) WindowManager.LayoutParams.MATCH_PARENT else h,
            windowType, flags, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = layerAlpha()
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            title = "69-Aquarium"
            this.x = x
            this.y = y
        }
    }

    /** tell the view where the area is inside its window */
    private fun placeArea(v: AquariumView, lp: WindowManager.LayoutParams) {
        val (sw, sh) = screen()
        val s = settings
        v.touchable = s.touchMode
        if (s.fullArea || s.edgeRing) {
            v.insetL = 0f; v.insetT = 0f; v.insetR = 0f; v.insetB = 0f
            v.ringPx = if (s.edgeRing) s.edgeThick / 100f * minOf(sw, sh) else 0f
        } else {
            val l = sw * s.areaLeft; val t = sh * s.areaTop
            val r = sw * (1f - s.areaRight); val b = sh * (1f - s.areaBottom)
            v.insetL = l - lp.x; v.insetT = t - lp.y
            v.insetR = (lp.x + lp.width) - r; v.insetB = (lp.y + lp.height) - b
            v.ringPx = 0f
        }
        v.updateBounds()
    }

    // ---- taps anywhere on the phone (fish get startled). Android only tells us *that* a tap
    // happened, not where, and the tap still goes to the app below.
    private var watcher: View? = null

    private fun watchTaps(want: Boolean) {
        // not needed when we know the exact place (Shizuku) or the window takes the touches
        val on = want && reader?.isRunning != true && !settings.touchMode
        if (on && watcher == null) {
            val w = object : View(ctx) {
                @android.annotation.SuppressLint("ClickableViewAccessibility")
                override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
                    if (e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) view?.tapAnywhere()
                    return false
                }
            }
            val lp = WindowManager.LayoutParams(
                1, 1, windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                alpha = 0f
                title = "69-Aquarium taps"
            }
            if (runCatching { wm.addView(w, lp) }.isSuccess) watcher = w
        } else if (!on && watcher != null) {
            runCatching { wm.removeView(watcher) }
            watcher = null
        }
    }

    /** touches pass through a normal overlay only when it is at most 80% visible (Android 12+) */
    private fun layerAlpha() = if (normal) settings.opacity.coerceAtMost(AquaSettings.NORMAL_MAX_OPACITY) else settings.opacity

    fun show() {
        if (view != null) return
        settings = AquaSettings.load(ctx)
        val v = AquariumView(ctx)
        v.settings = settings
        val lp = params()
        wm.addView(v, lp)
        placeArea(v, lp)
        view = v
        syncTouch()
        if (!registered) {
            registered = true
            AquaSettings.prefs(ctx).registerOnSharedPreferenceChangeListener(this)
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(events, f, Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(events, f)
            dm.registerDisplayListener(displays, main)
            main.postDelayed(watchdog, 2000)
        }
        applyRunState()
    }

    /** new window for the same fish layer (if the old one stopped getting frames) */
    private fun reattach() {
        staleChecks = 0
        val old = view ?: return
        old.stop()
        runCatching { wm.removeView(old) }
        val v = AquariumView(ctx)
        v.settings = settings
        val lp = params()
        runCatching { wm.addView(v, lp) }
        placeArea(v, lp)
        view = v
        applyRunState()
    }

    fun hide() {
        main.removeCallbacks(watchdog)
        main.removeCallbacks(autoOff)
        reader?.stop()
        reader = null
        watchTaps(false)
        if (registered) {
            registered = false
            AquaSettings.prefs(ctx).unregisterOnSharedPreferenceChangeListener(this)
            runCatching { ctx.unregisterReceiver(events) }
            runCatching { dm.unregisterDisplayListener(displays) }
        }
        view?.let {
            it.stop()
            runCatching { wm.removeView(it) }
        }
        view = null
    }

    fun applyRunState() {
        val v = view ?: return
        if (shouldDraw()) {
            if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
            if (!v.isRunning) v.start()
            v.invalidate()
        } else {
            v.stop()
            v.visibility = View.INVISIBLE
        }
        syncTouch()
    }

    // ---- exact touches (Shizuku) and touch mode

    private var reader: TouchReader? = null
    private var touchModeWas = false

    private val autoOff = Runnable {
        AquaSettings.prefs(ctx).edit().putBoolean("touchMode", false).apply()
    }

    private fun syncTouch() {
        val s = settings
        val want = s.shizukuTouch && (s.reactTouch || s.touchRipple || s.plantPush) && view != null && shouldDraw()
        if (want) {
            val r = reader ?: TouchReader(ctx) { action, x, y ->
                val v = view ?: return@TouchReader
                val lp = v.layoutParams as? WindowManager.LayoutParams
                v.externalTouch(action, x - (lp?.x ?: 0), y - (lp?.y ?: 0))
            }.also { reader = it }
            r.start()
        } else {
            reader?.stop()
            reader = null
        }
        if (s.touchMode != touchModeWas) {
            touchModeWas = s.touchMode
            main.removeCallbacks(autoOff)
            if (s.touchMode && s.touchModeAuto > 0) main.postDelayed(autoOff, s.touchModeAuto * 1000L)
        }
        watchTaps(s.reactTouch)
    }

    /** Shizuku permission was just given: start listening */
    fun shizukuReady() = syncTouch()

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        settings = AquaSettings.load(ctx)
        val v = view ?: return
        v.settings = settings
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val want = params()
        if (lp.alpha != want.alpha || lp.width != want.width || lp.height != want.height || lp.x != want.x || lp.y != want.y || lp.flags != want.flags) {
            lp.alpha = want.alpha; lp.width = want.width; lp.height = want.height; lp.x = want.x; lp.y = want.y; lp.flags = want.flags
            runCatching { wm.updateViewLayout(v, lp) }
        }
        placeArea(v, lp)
        applyRunState()
    }
}
