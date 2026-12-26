package com.gor69.aquarium

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The fish layer on top of the screen, shared by both ways of showing it:
 * - normal overlay ("Display over other apps"): Android keeps it at most 80% visible
 * - accessibility overlay: can be 100% visible, touches still go through
 *
 * The fish layer itself never takes touches. Touch mode adds separate invisible "catcher" windows
 * over the aquarium area only, never over the status bar or the gesture bar, never over the middle
 * of the edge frame. Touch mode always ends: hold 2 s, screen off, the time limit, or a restart.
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
    /** 0 = fine or charging, 1 = getting low (simpler and slower), 2 = very low (pause) */
    private var power = 0
    private var settings = loadSettings()
    private fun loadSettings() = AquaSettings.load(ctx).let { if (power == 1) it.light() else it }
    private val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager

    /** the battery changed: under 30% simpler, under 15% pause, charging = everything back */
    private fun onBattery(i: Intent) {
        val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        batteryLevel = level
        plugged = i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
        checkPower()
    }

    private var batteryLevel = 100
    private var plugged = true

    private fun checkPower(): Boolean {
        val now = if (!AquaSettings.prefs(ctx).getBoolean("lowBattery", true) || plugged || batteryLevel < 0) 0
            else if (batteryLevel < 15) 2 else if (batteryLevel < 30) 1 else 0
        if (now == power) return false
        power = now
        powerState = now
        onSharedPreferenceChanged(null, null)
        Notif.post(ctx)
        return true
    }
    private var registered = false
    private var staleChecks = 0

    private val normal = windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private val events = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_BATTERY_CHANGED) { onBattery(i); return }
            // safety: the screen going off always ends touch mode
            if (i.action == Intent.ACTION_SCREEN_OFF) setTouchMode(false)
            // a new screen: forget the old "an app is full screen" (it is checked again right away)
            if (i.action == Intent.ACTION_SCREEN_ON) fullscreen = false
            applyRunState()
        }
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
            if (!screenOn() && !ambient()) { watching = false; return } // asleep: starts again with the screen
            // the phone locked itself while the screen was on
            if (v.isRunning && (!shouldDraw() || hiddenByLock())) applyRunState()
            if (shouldDraw() && !ambient() && !inFullscreenApp() && !hiddenByLock()) {
                if (!v.isRunning || v.visibility != View.VISIBLE) {
                    applyRunState()
                } else if (SystemClock.uptimeMillis() - v.lastFrameUptime > 1500) {
                    staleChecks++
                    if (staleChecks >= 2) reattach() else v.kick()
                } else {
                    staleChecks = 0
                }
                // Shizuku may have started after us: try again
                if (wantReader() && reader?.isRunning != true) syncTouch()
            }
            main.postDelayed(this, 2000)
        }
    }

    private var watching = false
    private fun watch() {
        if (watching) return
        watching = true
        main.postDelayed(watchdog, 2000)
    }

    val isShown get() = view != null

    companion object {
        /** for the app and the notification: 1 = battery is low (simple look), 2 = paused until charged */
        @Volatile var powerState = 0

        /** room around the area so nothing is cut at its edge */
        const val MARGIN_DP = 56f

        /** the hidden margin in px: big enough for the biggest plant or floor thing hanging over the edge */
        fun margin(density: Float, s: AquaSettings): Float {
            val plant = 48f * 1.1f * 1.35f * s.plantSize * 0.6f + 12f
            val floor = if (s.decorPlace == 0) 48f * 0.8f * 1.4f * s.decorSize * (2f * s.decorHang / 100f).coerceAtMost(1f) + 12f else 0f
            return maxOf(MARGIN_DP, plant, floor).coerceAtMost(220f) * density
        }
    }

    private fun screenOn(): Boolean {
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val stateOn = d == null || d.state == Display.STATE_ON || d.state == Display.STATE_UNKNOWN
        return pm.isInteractive && stateOn
    }

    /**
     * Always On Display / charging screen: the phone is "asleep" but the screen still shows the clock.
     * Only the accessibility layer (Full visibility) is allowed to stay there.
     */
    private fun ambient(): Boolean {
        if (normal || !settings.aodShow || pm.isInteractive) return false
        val st = dm.getDisplay(Display.DEFAULT_DISPLAY)?.state ?: return false
        return st == Display.STATE_DOZE || st == Display.STATE_DOZE_SUSPEND || st == Display.STATE_ON
    }

    /** an app is full screen (video, game): the status bar is hidden */
    private var fullscreen = false

    private fun shouldDraw(): Boolean {
        val amb = ambient()
        return (screenOn() || amb) && !(settings.pauseInSaver && pm.isPowerSaveMode) &&
            !paused() && power != 2 &&
            !(settings.hideInApp && AquaSettings.prefs(ctx).getBoolean("appOpen", false))
    }

    /** paused by you (app or notification): the fish stop and hide, nothing is closed */
    private fun paused() = AquaSettings.prefs(ctx).getBoolean("paused", false)

    /** hidden only because an app is full screen: the layer stays (empty) so it can see the app leave */
    private fun inFullscreenApp(): Boolean = !ambient() && settings.pauseFullscreen && fullscreen

    /** the normal layer can't be seen on the lock screen: don't draw for nothing */
    private fun hiddenByLock(): Boolean = normal && km.isKeyguardLocked

    // the accessibility layer is never told about the status bar, so it can't see that an app went
    // full screen. A tiny invisible normal window can.
    private var probe: View? = null
    // (the accessibility service's own window manager may only add accessibility windows)
    private val probeWm by lazy { ctx.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager }

    private fun syncProbe() {
        val want = !normal && view != null && settings.pauseFullscreen && Build.VERSION.SDK_INT >= 30 && android.provider.Settings.canDrawOverlays(ctx)
        if (want && probe == null) {
            val w = View(ctx.applicationContext)
            w.setOnApplyWindowInsetsListener { _, ins -> onInsets(ins); ins }
            val lp = WindowManager.LayoutParams(
                1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                alpha = 0f
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                title = "69-Aquarium full screen check"
            }
            if (runCatching { probeWm.addView(w, lp) }.isSuccess) probe = w
        } else if (!want && probe != null) {
            runCatching { probeWm.removeView(probe) }
            probe = null
            fullscreen = false
        }
    }

    private fun onInsets(ins: WindowInsets) {
        if (Build.VERSION.SDK_INT < 30) return
        // only when this window really knows about the status bar (the accessibility layer
        // gets no status bar at all: that must not count as "full screen")
        val bar = WindowInsets.Type.statusBars()
        if (ins.getInsetsIgnoringVisibility(bar).top <= 0) return
        val fs = !ins.isVisible(bar)
        if (fs != fullscreen) { fullscreen = fs; main.post { applyRunState() } }
    }

    /** a new fish view with its listeners */
    private fun newView(): AquariumView {
        val v = AquariumView(ctx, shared = true)
        SharedPond.overlay = v
        v.settings = settings
        v.setOnApplyWindowInsetsListener { _, ins ->
            if (normal) onInsets(ins)
            ins
        }
        v.onOutside = { onTap() }
        return v
    }

    // ---------------------------------------------------------------- where things go

    /** screen size now (read from the display itself, it is always up to date) */
    @Suppress("DEPRECATION")
    private fun screen(): Pair<Int, Int> {
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        if (d != null) {
            val p = android.graphics.Point()
            d.getRealSize(p)
            if (p.x > 0) return p.x to p.y
        }
        val b = wm.maximumWindowMetrics.bounds
        return b.width() to b.height()
    }

    /** top view keeps its picture when the phone turns; the side view (tank) re-arranges instead */
    private fun rotation() = if (settings.side) Surface.ROTATION_0 else dm.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

    /** the layout is made for the phone held upright; this is that size */
    private fun natural(): Pair<Int, Int> {
        val (sw, sh) = screen()
        return if (rotation() == Surface.ROTATION_90 || rotation() == Surface.ROTATION_270) sh to sw else sw to sh
    }

    /** upright phone point -> screen point now */
    private fun toScreen(x: Float, y: Float, out: FloatArray) {
        val (nw, nh) = natural()
        when (rotation()) {
            Surface.ROTATION_90 -> { out[0] = y; out[1] = nw - x }
            Surface.ROTATION_180 -> { out[0] = nw - x; out[1] = nh - y }
            Surface.ROTATION_270 -> { out[0] = nh - y; out[1] = x }
            else -> { out[0] = x; out[1] = y }
        }
    }

    private val p2 = FloatArray(2)

    /** an upright rectangle -> the rectangle it covers on the screen now */
    private fun rectToScreen(l: Float, t: Float, r: Float, b: Float): RectF {
        toScreen(l, t, p2); val x0 = p2[0]; val y0 = p2[1]
        toScreen(r, b, p2)
        return RectF(min(x0, p2[0]), min(y0, p2[1]), max(x0, p2[0]), max(y0, p2[1]))
    }

    /** the aquarium area, upright pixels */
    private fun areaRect(): RectF {
        val (nw, nh) = natural()
        val s = settings
        if (s.fullArea || s.frame) return RectF(0f, 0f, nw.toFloat(), nh.toFloat())
        return RectF(nw * s.areaLeft, nh * s.areaTop, max(nw * (1f - s.areaRight), nw * s.areaLeft + 48f), max(nh * (1f - s.areaBottom), nh * s.areaTop + 48f))
    }

    /**
     * The window covers the area plus a small margin around it, so fish and plants can hang over
     * the edge a little without being cut (less to draw = less battery). The edge frame and full
     * screen need the whole screen. It never takes touches.
     */
    private fun params(): WindowManager.LayoutParams {
        val s = settings
        val whole = s.fullArea || s.frame
        val (nw, nh) = natural()
        var x = 0; var y = 0; var w = 0; var h = 0
        if (!whole) {
            val a = areaRect()
            val m = margin(ctx.resources.displayMetrics.density, s)
            val r = rectToScreen(max(0f, a.left - m), max(0f, a.top - m), min(nw.toFloat(), a.right + m), min(nh.toFloat(), a.bottom + m))
            x = r.left.toInt(); y = r.top.toInt(); w = r.width().toInt(); h = r.height().toInt()
        }
        return WindowManager.LayoutParams(
            if (whole) WindowManager.LayoutParams.MATCH_PARENT else w,
            if (whole) WindowManager.LayoutParams.MATCH_PARENT else h,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = layerAlpha()
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            title = "69-Aquarium"
            this.x = x
            this.y = y
        }
    }

    /** tell the view where the area is (upright pixels) and where its window is */
    private fun placeArea(v: AquariumView, lp: WindowManager.LayoutParams) {
        val (nw, nh) = natural()
        val a = areaRect()
        val s = settings
        v.place(rotation(), nw, nh, lp.x, lp.y, a.left, a.top, a.right, a.bottom, if (s.frame) s.edgeThick / 100f * min(nw, nh) else 0f)
    }

    /** touches pass through a normal overlay only when it is at most 80% visible (Android 12+) */
    // Android lets touches pass through other apps' layers only up to 80% visible; stay a hair under
    // it so rounding can never make the fish block your taps
    private fun layerAlpha() = if (normal) settings.opacity.coerceAtMost(AquaSettings.NORMAL_MAX_OPACITY - 0.01f) else settings.opacity

    // ---------------------------------------------------------------- show / hide

    fun show() {
        if (view != null) return
        // safety: touch mode never survives a restart
        setTouchMode(false)
        settings = loadSettings()
        val v = newView()
        val lp = params()
        wm.addView(v, lp)
        view = v
        placeArea(v, lp)
        // the window changes size when the phone turns: place the pond again
        v.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or2, ob ->
            if (r - l != or2 - ol || b - t != ob - ot) (v.layoutParams as? WindowManager.LayoutParams)?.let { placeArea(v, it) }
        }
        if (!registered) {
            registered = true
            AquaSettings.prefs(ctx).registerOnSharedPreferenceChangeListener(this)
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(events, f, Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(events, f)
            dm.registerDisplayListener(displays, main)
            runCatching { rikka.shizuku.Shizuku.addBinderReceivedListenerSticky(binderListener) }
        }
        applyRunState()
    }

    private val binderListener = rikka.shizuku.Shizuku.OnBinderReceivedListener { main.post { syncTouch() } }

    /** new window for the same fish layer (if the old one stopped getting frames) */
    private fun reattach() {
        staleChecks = 0
        val old = view ?: return
        old.stop()
        runCatching { wm.removeView(old) }
        val v = newView()
        val lp = params()
        runCatching { wm.addView(v, lp) }
        view = v
        placeArea(v, lp)
        v.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or2, ob ->
            if (r - l != or2 - ol || b - t != ob - ot) (v.layoutParams as? WindowManager.LayoutParams)?.let { placeArea(v, it) }
        }
        applyRunState()
    }

    fun hide() {
        tilt.set(false)
        main.removeCallbacks(watchdog)
        watching = false
        powerState = 0
        main.removeCallbacks(autoOff)
        reader?.stop()
        reader = null
        removeCatchers()
        watchTaps(false)
        if (registered) {
            registered = false
            AquaSettings.prefs(ctx).unregisterOnSharedPreferenceChangeListener(this)
            runCatching { ctx.unregisterReceiver(events) }
            runCatching { dm.unregisterDisplayListener(displays) }
            runCatching { rikka.shizuku.Shizuku.removeBinderReceivedListener(binderListener) }
        }
        view?.let {
            it.stop()
            runCatching { wm.removeView(it) }
        }
        if (SharedPond.overlay === view) SharedPond.overlay = null
        // the simple low battery look ends with the overlay
        if (power == 1) view?.settings = AquaSettings.load(ctx)
        view = null
        syncProbe()
        setTouchMode(false)
    }

    fun applyRunState() {
        val v = view ?: return
        if (screenOn() || ambient()) watch()
        syncProbe()
        v.setAmbient(ambient(), settings.aodDim / 100f)
        tilt.set(settings.tilt && shouldDraw() && !ambient())
        if (shouldDraw() && (inFullscreenApp() || hiddenByLock())) {
            // keep the (empty) layer visible: a hidden layer would never hear that the video ended
            if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
            v.stop()
            v.blank = true
            v.invalidate()
        } else if (shouldDraw()) {
            v.blank = false
            if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
            if (!v.isRunning) v.start()
            v.invalidate()
        } else {
            v.stop()
            v.visibility = View.INVISIBLE
        }
        syncTouch()
    }

    private val tilt = Tilt(ctx) { x, y -> view?.pond?.let { it.tiltX = x; it.tiltY = y } }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "foodPing") { view?.feedRandom(); return }
        if (key == "scatterPing") { view?.scatter(); return }
        if (key == "lowBattery" && checkPower()) return // (comes back here with the new state)
        settings = loadSettings()
        val v = view ?: return
        v.settings = settings
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val want = params()
        if (lp.alpha != want.alpha || lp.width != want.width || lp.height != want.height || lp.x != want.x || lp.y != want.y) {
            lp.alpha = want.alpha; lp.width = want.width; lp.height = want.height; lp.x = want.x; lp.y = want.y
            runCatching { wm.updateViewLayout(v, lp) }
        }
        placeArea(v, lp)
        applyRunState()
    }

    // ---------------------------------------------------------------- touches

    // taps anywhere on the phone (fish get startled). Android only tells us *that* a tap
    // happened, not where, and the tap still goes to the app below.
    private var watcher: View? = null

    private var lastTap = 0L

    /** a touch somewhere (two windows may report the same one) */
    private fun onTap() {
        view?.wake()
        val now = SystemClock.uptimeMillis()
        if (now - lastTap < 60) return
        lastTap = now
        // (a moment later: a finger on the app's preview is a real touch there, it must not scare all fish)
        main.postDelayed({ if (reader?.isRunning != true && catchers.isEmpty() && !SharedPond.previewTouched()) view?.tapAnywhere() }, 60)
    }

    private fun watchTaps(want: Boolean) {
        // not needed when we know the exact place (Shizuku) or touch mode is on
        val on = want && reader?.isRunning != true && catchers.isEmpty()
        if (on && watcher == null) {
            val w = object : View(ctx) {
                @SuppressLint("ClickableViewAccessibility")
                override fun onTouchEvent(e: MotionEvent): Boolean {
                    if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) onTap()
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

    private var reader: TouchReader? = null
    private var touchModeWas = false

    /** the reader runs while the aquarium runs and the screen is on (also while hidden in the app) */
    private fun wantReader(): Boolean {
        val s = settings
        return s.shizukuTouch && (s.reactTouch || s.touchRipple || s.plantPush) && view != null && screenOn()
    }

    private fun readerOffReason(): String {
        val s = settings
        return when {
            !s.shizukuTouch -> "off (switch is off)"
            !(s.reactTouch || s.touchRipple || s.plantPush) -> "off (no touch reaction is on)"
            view == null -> "off (aquarium not running)"
            !screenOn() -> "off (screen off)"
            else -> "off"
        }
    }

    private val autoOff = Runnable { setTouchMode(false) }

    private fun setTouchMode(on: Boolean) {
        val p = AquaSettings.prefs(ctx)
        if (p.getBoolean("touchMode", false) != on) p.edit().putBoolean("touchMode", on).apply()
    }

    private fun syncTouch() {
        val s = settings
        if (wantReader()) {
            val r = reader ?: TouchReader(ctx) { action, x, y ->
                view?.externalTouch(action, x, y, false)
            }.also { reader = it }
            r.start()
        } else {
            reader?.stop()
            reader = null
            TouchReader.state = readerOffReason()
        }
        val tm = s.touchMode && view != null && shouldDraw()
        if (tm) placeCatchers() else removeCatchers()
        if (tm != touchModeWas) {
            touchModeWas = tm
            main.removeCallbacks(autoOff)
            // touch mode always ends by itself (at most 5 minutes)
            if (tm) main.postDelayed(autoOff, s.touchModeAuto.coerceIn(15, 300) * 1000L)
        }
        watchTaps(s.reactTouch || s.smartFps)
    }

    /** Shizuku permission was just given: start listening */
    fun shizukuReady() = syncTouch()

    // ---- touch mode catchers

    private val catchers = ArrayList<View>()
    private var catcherKey = ""

    /** the part of the screen that never gets covered: status bar, gesture/navigation bar, cutout */
    @Suppress("DEPRECATION")
    private fun safeRect(): RectF {
        val (sw, sh) = screen()
        val d = ctx.resources.displayMetrics.density
        if (Build.VERSION.SDK_INT >= 30) {
            val ins = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.tappableElement(),
            )
            return RectF(ins.left.toFloat(), max(ins.top.toFloat(), 24 * d), (sw - ins.right).toFloat(), sh - max(ins.bottom.toFloat(), 32 * d))
        }
        return RectF(0f, 32 * d, sw.toFloat(), sh - 56 * d)
    }

    private fun placeCatchers() {
        val s = settings
        val (nw, nh) = natural()
        val parts = ArrayList<RectF>()
        if (s.frame) {
            val t = s.edgeThick / 100f * min(nw, nh)
            val all = !s.edgeTop && !s.edgeBottom && !s.edgeLeft && !s.edgeRight
            if (s.edgeTop || all) parts.add(rectToScreen(0f, 0f, nw.toFloat(), t))
            if (s.edgeBottom || all) parts.add(rectToScreen(0f, nh - t, nw.toFloat(), nh.toFloat()))
            if (s.edgeLeft || all) parts.add(rectToScreen(0f, 0f, t, nh.toFloat()))
            if (s.edgeRight || all) parts.add(rectToScreen(nw - t, 0f, nw.toFloat(), nh.toFloat()))
        } else {
            val a = areaRect()
            parts.add(rectToScreen(a.left, a.top, a.right, a.bottom))
        }
        val safe = safeRect()
        val ok = parts.mapNotNull { r -> RectF(r).takeIf { it.intersect(safe) && it.width() > 8 && it.height() > 8 } }
        val key = ok.joinToString { "${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}" }
        if (key == catcherKey && catchers.isNotEmpty()) return
        removeCatchers()
        catcherKey = key
        for (r in ok) {
            val c = Catcher()
            val lp = WindowManager.LayoutParams(
                r.width().toInt(), r.height().toInt(), windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = r.left.toInt(); y = r.top.toInt()
                title = "69-Aquarium touch"
            }
            if (runCatching { wm.addView(c, lp) }.isSuccess) catchers.add(c)
        }
    }

    private fun removeCatchers() {
        for (c in catchers) runCatching { wm.removeView(c) }
        catchers.clear()
        catcherKey = ""
    }

    /** an invisible touch area: passes touches to the fish; hold 2 s to leave touch mode */
    @SuppressLint("ViewConstructor")
    private inner class Catcher : View(ctx) {
        private var downX = 0f
        private var downY = 0f
        private val hold = Runnable {
            setTouchMode(false)
            Toast.makeText(ctx, "Touch mode off", Toast.LENGTH_SHORT).show()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    postDelayed(hold, 2000)
                }
                MotionEvent.ACTION_MOVE -> if (hypot(e.rawX - downX, e.rawY - downY) > 40 * resources.displayMetrics.density) removeCallbacks(hold)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
                MotionEvent.ACTION_POINTER_DOWN -> {
                    // two fingers = leave touch mode too
                    removeCallbacks(hold)
                    setTouchMode(false)
                    return true
                }
            }
            view?.externalTouch(e.actionMasked, e.rawX, e.rawY, true)
            return true
        }
    }
}
