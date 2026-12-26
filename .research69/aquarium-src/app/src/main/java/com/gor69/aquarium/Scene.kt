package com.gor69.aquarium

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.dreams.DreamService
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.View

/**
 * Tilting the phone moves the water a little. Only the change of tilt counts (it settles again
 * after a few seconds), so holding the phone up does not pour all the fish to the bottom.
 */
class Tilt(ctx: Context, private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var on = false
    private var ax = Float.NaN
    private var ay = 0f
    private var last = 0L

    fun set(want: Boolean) {
        if (want == on || sensor == null) return
        on = want
        if (want) { ax = Float.NaN; sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI) }
        else { sm.unregisterListener(this); onTilt(0f, 0f) }
    }

    override fun onSensorChanged(e: SensorEvent) {
        val gx = e.values[0]; val gy = e.values[1]
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 0.05f else ((now - last) / 1000f).coerceIn(0.001f, 0.5f)
        last = now
        if (ax.isNaN()) { ax = gx; ay = gy }
        // the slow average follows the way you hold the phone
        val k = (dt / 3f).coerceAtMost(1f)
        ax += (gx - ax) * k; ay += (gy - ay) * k
        val tx = (-(gx - ax) / 9.81f * 3f).coerceIn(-1f, 1f)
        val ty = ((gy - ay) / 9.81f * 3f).coerceIn(-1f, 1f)
        onTilt(if (kotlin.math.abs(tx) < 0.03f) 0f else tx, if (kotlin.math.abs(ty) < 0.03f) 0f else ty)
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}

/** A new notification drops food in the pond (needs notification access; reads nothing else). */
class FoodListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        if (n.packageName == packageName || n.isOngoing) return
        val p = AquaSettings.prefs(this)
        if (!p.getBoolean("notifFood", false)) return
        p.edit().putLong("foodPing", System.currentTimeMillis()).apply()
    }
}

/**
 * The aquarium as a whole picture of its own (live wallpaper, screen saver): full screen, its own
 * background, its own frame loop, touches straight from the screen.
 */
class SceneHost(private val ctx: Context) : SharedPreferences.OnSharedPreferenceChangeListener {
    val view = AquariumView(ctx).also { it.scene = true }
    private val water = SceneWater(view.pond)
    private var w = 0
    private var h = 0
    private var lastStep = 0L
    private val tilt = Tilt(ctx) { x, y -> view.pond.tiltX = x; view.pond.tiltY = y }
    var bg = 0
        private set

    init {
        load()
        AquaSettings.prefs(ctx).registerOnSharedPreferenceChangeListener(this)
    }

    private fun load() {
        val s = AquaSettings.load(ctx)
        bg = s.sceneBg
        // always the whole screen
        view.settings = s.copy(edgeRing = false, areaTop = 0f, areaBottom = 0f, areaLeft = 0f, areaRight = 0f, hideInApp = false)
        tilt.set(s.tilt && active)
    }

    private var active = false

    fun setActive(on: Boolean) {
        active = on
        lastStep = 0L
        tilt.set(on && view.pond.settings.tilt)
    }

    fun size(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        w = width; h = height
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        view.place(Surface.ROTATION_0, w, h, 0, 0, 0f, 0f, w.toFloat(), h.toFloat(), 0f)
    }

    /** one frame: move, then draw onto [c] */
    fun frame(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastStep == 0L) 1f / fps else ((now - lastStep) / 1000f).coerceIn(0.001f, 0.12f)
        lastStep = now
        if (w > 0) view.step(dt)
        val s = view.pond.settings
        c.drawColor(bg)
        if (s.sceneWater && w > 0) water.draw(c, w, h, bg or 0xFF000000.toInt(), s.pixel)
        view.draw(c)
        if (s.sceneWater && w > 0) water.drawClouds(c, w, h, view.pond.weather.clouds)
    }

    val fps get() = view.pond.settings.fps

    fun touch(e: MotionEvent) {
        view.externalTouch(e.actionMasked, e.x, e.y, true)
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "foodPing") { view.feedRandom(); return }
        if (key == "scatterPing") { view.scatter(); return }
        if (key == "appOpen" || key == "touchMode") return
        load()
    }

    fun destroy() {
        tilt.set(false)
        AquaSettings.prefs(ctx).unregisterOnSharedPreferenceChangeListener(this)
    }
}

/** 69-Aquarium as the live wallpaper (home and lock screen). Touch the water to play, tap to feed. */
class AquaWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = AquaEngine()

    inner class AquaEngine : Engine() {
        private val main = Handler(Looper.getMainLooper())
        private var host: SceneHost? = null
        private var visible = false

        private val loop = object : Runnable {
            override fun run() {
                if (!visible) return
                drawFrame()
                main.postDelayed(this, (1000L / (host?.fps ?: 20)).coerceAtLeast(8L))
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
            host = SceneHost(this@AquaWallpaper)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            host?.size(width, height)
            drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            host?.setActive(v)
            main.removeCallbacks(loop)
            if (v) main.post(loop)
        }

        override fun onTouchEvent(event: MotionEvent) {
            host?.touch(event)
        }

        private fun drawFrame() {
            val h = host ?: return
            val holder = surfaceHolder
            val c = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try { h.frame(c) } finally { runCatching { holder.unlockCanvasAndPost(c) } }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            main.removeCallbacks(loop)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            main.removeCallbacks(loop)
            host?.destroy()
            host = null
            super.onDestroy()
        }
    }
}

/**
 * 69-Aquarium as the screen saver (shows while charging, if chosen in Settings → Display →
 * Screen saver). A night look and a slow drift keep the screen safe.
 */
class AquaDream : DreamService() {
    private var host: SceneHost? = null

    private inner class DreamView(ctx: Context) : View(ctx) {
        private var t = 0f
        private val tick = object : Runnable {
            override fun run() {
                invalidate()
                postDelayed(this, (1000L / (host?.fps ?: 20)).coerceAtLeast(8L))
            }
        }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { host?.size(w, h) }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); host?.setActive(true); post(tick) }
        override fun onDetachedFromWindow() { removeCallbacks(tick); host?.setActive(false); super.onDetachedFromWindow() }
        override fun onDraw(canvas: Canvas) {
            val h = host ?: return
            // drift a few pixels over minutes (no burn-in)
            t += 1f / h.fps
            val dd = resources.displayMetrics.density * 5f
            canvas.save()
            canvas.translate(kotlin.math.sin(t / 53f) * dd, kotlin.math.cos(t / 71f) * dd)
            h.frame(canvas)
            canvas.restore()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // any touch wakes the phone (an interactive screen saver could trap you)
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val h = SceneHost(this)
        host = h
        setContentView(DreamView(this))
    }

    override fun onDetachedFromWindow() {
        host?.destroy()
        host = null
        super.onDetachedFromWindow()
    }
}
