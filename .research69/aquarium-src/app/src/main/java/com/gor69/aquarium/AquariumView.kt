package com.gor69.aquarium

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import kotlin.random.Random

/**
 * Draws the fish. Frame rate is capped (30 fps by default) and drawing stops completely
 * while paused (screen off, battery saver, overlay hidden).
 */
class AquariumView(context: Context) : View(context), Choreographer.FrameCallback {

    private val fish = ArrayList<Fish>()
    private val order = ArrayList<Fish>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.BLACK }
    private var shadowBlurPx = -1f
    private val rnd = Random(System.nanoTime())
    private val density = resources.displayMetrics.density

    private var running = false
    private var lastFrame = 0L
    private var lastStep = 0L
    private var frameInterval = 1_000_000_000L / 30
    private var builtKey = ""

    /** last time a frame was really worked on (for the "frozen?" check) */
    @Volatile
    var lastFrameUptime = 0L
        private set

    val isRunning get() = running

    var settings: AquaSettings = AquaSettings.load(context)
        set(value) {
            field = value
            frameInterval = 1_000_000_000L / value.fps
            if (value.fishKey() != builtKey) rebuildFish()
            invalidate()
        }

    private fun lookFor(s: Species): FishLook {
        val cols = settings.colors
        return if (cols == null) Looks.natural(s, rnd) else Looks.tinted(s, cols, rnd)
    }

    private fun rebuildFish() {
        val w = width.toFloat().takeIf { it > 0 } ?: return
        val h = height.toFloat()
        val s = settings
        val oldKey = builtKey
        builtKey = s.fishKey()
        val base = density * 46f * s.size
        val sameLookAndSize = oldKey.isNotEmpty() && oldKey.substringAfter('|') == builtKey.substringAfter('|')
        if (!sameLookAndSize) fish.clear() // new types / colors / size: start fresh
        while (fish.size > s.count) fish.removeAt(fish.size - 1)
        while (fish.size < s.count) {
            val sp = s.species[rnd.nextInt(s.species.size)]
            val len = base * (sp.lenMin + rnd.nextFloat() * (sp.lenMax - sp.lenMin))
            fish.add(
                Fish(
                    x = len + rnd.nextFloat() * (w - 2 * len).coerceAtLeast(1f),
                    y = len + rnd.nextFloat() * (h - 2 * len).coerceAtLeast(1f),
                    species = sp,
                    length = len,
                    look = lookFor(sp),
                    seed = rnd.nextInt(),
                ),
            )
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (fish.isEmpty() || builtKey != settings.fishKey()) rebuildFish()
    }

    fun start() {
        if (running) return
        running = true
        lastFrame = 0L
        lastStep = 0L
        lastFrameUptime = SystemClock.uptimeMillis()
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    /** Restart the frame loop (used when frames stopped coming). */
    fun kick() {
        stop()
        start()
        invalidate()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        // frame cap: skip vsyncs until it is time (2 ms slack for vsync jitter)
        if (lastFrame != 0L && frameTimeNanos - lastFrame < frameInterval - 2_000_000L) return
        lastFrame = frameTimeNanos
        lastFrameUptime = SystemClock.uptimeMillis()
        val dt = if (lastStep == 0L) 1f / settings.fps else ((frameTimeNanos - lastStep) / 1e9f).coerceIn(0.001f, 0.1f)
        lastStep = frameTimeNanos
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        if (fish.size != settings.count || builtKey != settings.fishKey()) rebuildFish()
        for (f in fish) f.update(dt, w, h, fish)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (fish.isEmpty()) return
        val s = settings
        // deeper fish first, nearer fish on top
        order.clear()
        order.addAll(fish)
        order.sortBy { it.z }
        for (f in order) f.shape()

        // shadows on the screen below (all first, so no shadow covers a fish)
        if (s.shadowOn && s.shadowDark > 0f) {
            val blur = s.shadowBlur * density
            if (blur != shadowBlurPx) {
                shadowBlurPx = blur
                shadow.maskFilter = if (blur >= 0.5f) BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) else null
            }
            shadow.alpha = (255 * s.shadowDark).toInt()
            for (f in order) {
                // light from the top-left; fish near the glass throw their shadow further
                val d = s.shadowDist * density * (0.45f + 0.75f * f.z)
                canvas.save()
                canvas.translate(d * 0.6f, d)
                canvas.drawPath(f.tail, shadow)
                canvas.drawPath(f.body, shadow)
                canvas.restore()
            }
        }
        for (f in order) f.draw(canvas, paint, stroke, density)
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
        "Natural" -> intArrayOf(0xFFF39A2B.toInt(), 0xFF2F5BD3.toInt(), 0xFFF2F0EA.toInt(), 0xFF2FE0F5.toInt())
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
