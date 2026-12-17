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

    private fun screenOn(): Boolean {
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val stateOn = d == null || d.state == Display.STATE_ON || d.state == Display.STATE_UNKNOWN
        return pm.isInteractive && stateOn
    }

    private fun shouldDraw() = screenOn() && !(settings.pauseInSaver && pm.isPowerSaveMode)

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

    /** the window covers only the area the fish may use (less to draw = less battery) */
    private fun params(): WindowManager.LayoutParams {
        val (sw, sh) = screen()
        val s = settings
        val full = s.fullArea
        return WindowManager.LayoutParams(
        if (full) WindowManager.LayoutParams.MATCH_PARENT else (sw * (1f - s.areaLeft - s.areaRight)).toInt().coerceAtLeast(48),
        if (full) WindowManager.LayoutParams.MATCH_PARENT else (sh * (1f - s.areaTop - s.areaBottom)).toInt().coerceAtLeast(48),
        windowType,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        alpha = layerAlpha()
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        title = "69-Aquarium"
        if (!full) {
            x = (sw * s.areaLeft).toInt()
            y = (sh * s.areaTop).toInt()
        }
    }
    }

    // ---- taps anywhere on the phone (fish get startled). Android only tells us *that* a tap
    // happened, not where, and the tap still goes to the app below.
    private var watcher: View? = null

    private fun watchTaps(on: Boolean) {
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
        wm.addView(v, params())
        view = v
        watchTaps(settings.reactTouch)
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
        runCatching { wm.addView(v, params()) }
        view = v
        applyRunState()
    }

    fun hide() {
        main.removeCallbacks(watchdog)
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
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        settings = AquaSettings.load(ctx)
        val v = view ?: return
        v.settings = settings
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val want = params()
        if (lp.alpha != want.alpha || lp.width != want.width || lp.height != want.height || lp.x != want.x || lp.y != want.y) {
            lp.alpha = want.alpha; lp.width = want.width; lp.height = want.height; lp.x = want.x; lp.y = want.y
            runCatching { wm.updateViewLayout(v, lp) }
        }
        watchTaps(settings.reactTouch)
        applyRunState()
    }
}
