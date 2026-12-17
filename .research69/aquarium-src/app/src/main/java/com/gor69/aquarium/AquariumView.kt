package com.gor69.aquarium

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max

/**
 * Draws the pond. Light on battery:
 * - wakes up only at the chosen frame rate (a timer, not every screen refresh) and tells
 *   Android 15+ that it only needs that rate
 * - stops completely while paused (screen off, battery saver)
 * - the shadow blur runs on the GPU at a quarter of the size
 * - pixel style draws a small picture and scales it up
 *
 * [preview] = the tank inside the app: you can touch the fish and tap to feed them.
 */
class AquariumView(context: Context, private val preview: Boolean = false) : View(context) {

    val pond = Pond(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.BLACK }
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x66FFFFFF
        strokeWidth = resources.displayMetrics.density
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val pixelPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private var shadowNode: Any? = null
    private var shadowBlurSet = -1f
    private var pixelBmp: Bitmap? = null
    private var pixelCanvas: Canvas? = null
    private val dst = Rect()

    private var running = false
    private var lastStep = 0L

    /** last time a frame was worked on (for the "frozen?" check) */
    @Volatile
    var lastFrameUptime = 0L
        private set
    val isRunning get() = running

    var settings: AquaSettings
        get() = pond.settings
        set(value) {
            pond.setSettings(value)
            if (Build.VERSION.SDK_INT >= 35) runCatching { requestedFrameRate = value.fps.toFloat() }
            updateBounds()
            invalidate()
        }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            val dt = if (lastStep == 0L) 1f / pond.settings.fps else ((now - lastStep) / 1000f).coerceIn(0.001f, 0.12f)
            lastStep = now
            lastFrameUptime = now
            if (width > 0) {
                pond.update(dt)
                invalidate()
            }
            postDelayed(this, (1000L / pond.settings.fps).coerceAtLeast(8L))
        }
    }

    /** overlay only: where the area sits inside this window (the window is a bit bigger, so nothing gets cut) */
    var insetL = 0f
    var insetT = 0f
    var insetR = 0f
    var insetB = 0f
    /** overlay only: edge layout frame thickness in px (0 = plain area) */
    var ringPx = 0f
    /** overlay only: touch mode, this window takes the touches */
    var touchable = false

    fun updateBounds() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        val s = pond.settings
        if (preview) {
            // show the chosen area inside the preview
            pond.slack = 40f * resources.displayMetrics.density
            if (s.edgeRing) pond.setBounds(0f, 0f, w, h, s.edgeThick / 100f * w)
            else pond.setBounds(w * s.areaLeft, h * s.areaTop, w * (1f - s.areaRight), h * (1f - s.areaBottom))
        } else {
            pond.slack = if (s.fullArea || s.edgeRing) 48f * resources.displayMetrics.density else minOf(insetL, insetT, insetR, insetB).coerceAtLeast(0f)
            pond.setBounds(insetL, insetT, w - insetR, h - insetB, ringPx)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBounds()
    }

    fun start() {
        if (running) return
        running = true
        lastStep = 0L
        lastFrameUptime = SystemClock.uptimeMillis()
        removeCallbacks(tick)
        post(tick)
    }

    fun stop() {
        running = false
        removeCallbacks(tick)
    }

    /** Restart the frame loop (used when frames stopped coming). */
    fun kick() {
        stop()
        start()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (pond.fish.isEmpty()) return
        val s = pond.settings
        pond.prepare()
        val px = s.pixel
        if (px > 1) {
            // pixel filter: a smooth picture made blocky; pixel art: hard pixels, outlines, flat colors
            pond.pixel = true
            pond.art = s.pixelMode == 1
            pond.artPx = px.toFloat()
            val bw = max(1, width / px)
            val bh = max(1, height / px)
            var bmp = pixelBmp
            if (bmp == null || bmp.width != bw || bmp.height != bh) {
                bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                pixelBmp = bmp
                pixelCanvas = Canvas(bmp)
            }
            bmp.eraseColor(Color.TRANSPARENT)
            val c = pixelCanvas!!
            c.save()
            c.scale(1f / px, 1f / px)
            drawScene(c, false)
            c.restore()
            dst.set(0, 0, bw * px, bh * px)
            canvas.drawBitmap(bmp, null, dst, pixelPaint)
        } else {
            pond.pixel = false
            pond.art = false
            pond.artPx = 1f
            pixelBmp = null
            pixelCanvas = null
            drawScene(canvas, canvas.isHardwareAccelerated)
        }
        if (preview && !s.fullArea) {
            canvas.drawRect(pond.left, pond.top, pond.right, pond.bottom, areaPaint)
            if (pond.isRing) canvas.drawRect(pond.holeL, pond.holeT, pond.holeR, pond.holeB, areaPaint)
        }
    }

    private fun drawScene(c: Canvas, hw: Boolean) {
        val s = pond.settings
        val aa = !pond.art
        fill.isAntiAlias = aa
        stroke.isAntiAlias = aa
        shadowPaint.isAntiAlias = aa
        pond.drawFloor(c)
        if (s.shadowOn && s.shadowDark > 0f) {
            if (hw && Build.VERSION.SDK_INT >= 31 && s.shadowBlur >= 0.5f && !pond.pixel) gpuShadow(c, s) else {
                // all shadows in one see-through layer, so plant shadows follow the darkness too
                val a = (255 * s.shadowDark).toInt().coerceIn(0, 255)
                c.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), a)
                shadowPaint.alpha = 255
                pond.drawShadows(c, shadowPaint)
                c.restore()
            }
        }
        pond.drawScene(c, fill, stroke)
    }

    /** shadows drawn small, blurred on the GPU, then scaled up (soft and cheap) */
    @SuppressLint("NewApi")
    private fun gpuShadow(c: Canvas, s: AquaSettings) {
        val q = 4f
        val node = (shadowNode as? RenderNode) ?: RenderNode("shadow").also { shadowNode = it }
        node.setPosition(0, 0, max(1, (width / q).toInt()), max(1, (height / q).toInt()))
        val blur = s.shadowBlur * resources.displayMetrics.density / q
        if (blur != shadowBlurSet) {
            shadowBlurSet = blur
            node.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL))
        }
        node.alpha = s.shadowDark
        val rc = node.beginRecording()
        rc.scale(1f / q, 1f / q)
        shadowPaint.alpha = 255
        pond.drawShadows(rc, shadowPaint)
        node.endRecording()
        c.save()
        c.scale(q, q)
        c.drawRenderNode(node)
        c.restore()
    }

    // ---------------------------------------------------------------- touch

    private var downX = 0f
    private var downY = 0f
    private var downT = 0L

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!preview && !touchable) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downX = e.x; downY = e.y; downT = SystemClock.uptimeMillis()
                pond.touchDown(e.x, e.y)
            }
            MotionEvent.ACTION_MOVE -> pond.touchMove(e.x, e.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pond.touchUp()
                val tap = SystemClock.uptimeMillis() - downT < 300 && hypot(e.x - downX, e.y - downY) < 24 * resources.displayMetrics.density
                if (tap && e.actionMasked == MotionEvent.ACTION_UP && pond.inside(e.x, e.y)) pond.dropFood(e.x, e.y)
            }
        }
        return true
    }

    /** a touch read from the screen through Shizuku (x, y inside this window); touches still reach the apps */
    fun externalTouch(action: Int, x: Float, y: Float) {
        when (action) {
            MotionEvent.ACTION_DOWN -> pond.touchDown(x, y)
            MotionEvent.ACTION_MOVE -> pond.touchMove(x, y)
            else -> pond.touchUp()
        }
    }

    /** a tap somewhere on the phone (overlay: we only know that it happened) */
    fun tapAnywhere() {
        if (pond.settings.reactTouch) pond.startle()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }
}

object Palettes {
    val names = listOf("Natural", "Mono", "Pastel", "Ocean", "Koi", "Custom")

    fun colors(name: String): IntArray = when (name) {
        "Pastel" -> intArrayOf(0xFFF7C5CC.toInt(), 0xFFC9E4DE.toInt(), 0xFFFDE2B3.toInt(), 0xFFC6DEF1.toInt(), 0xFFDBCDF0.toInt())
        "Ocean" -> intArrayOf(0xFF7FD8E6.toInt(), 0xFF4FA3C7.toInt(), 0xFFB8F1F8.toInt(), 0xFF3B7EA1.toInt())
        "Koi" -> intArrayOf(0xFFFF8A4C.toInt(), 0xFFF2F2F2.toInt(), 0xFFFFB37A.toInt(), 0xFFE8503A.toInt())
        "Natural" -> intArrayOf(0xFFF39A2B.toInt(), 0xFF2F5BD3.toInt(), 0xFFF2F0EA.toInt(), 0xFFE2452B.toInt())
        else -> intArrayOf(Color.WHITE, 0xFFDDE6EA.toInt(), 0xFFBFCACF.toInt())
    }

    /** blend a with b by f (0 = a, 1 = b), keeps a's alpha */
    fun mix(a: Int, b: Int, f: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        return Color.argb(Color.alpha(a), r, g, bl)
    }
}
