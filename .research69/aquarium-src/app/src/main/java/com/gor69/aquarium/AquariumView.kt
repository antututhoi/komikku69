package com.gor69.aquarium

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Choreographer
import android.view.View
import kotlin.random.Random

/**
 * Draws the fish. Frame rate is capped (30 fps by default) and drawing stops completely
 * while paused (screen off, battery saver, overlay hidden).
 */
class AquariumView(context: Context) : View(context), Choreographer.FrameCallback {

    private val fish = ArrayList<Fish>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rnd = Random(System.nanoTime())

    private var running = false
    private var lastFrame = 0L
    private var lastStep = 0L
    private var frameInterval = 1_000_000_000L / 30

    var settings: AquaSettings = AquaSettings.defaults()
        set(value) {
            val rebuild = value.count != field.count || value.size != field.size ||
                !value.colors.contentEquals(field.colors)
            field = value
            frameInterval = 1_000_000_000L / value.fps
            if (rebuild) rebuildFish()
        }

    private fun rebuildFish() {
        val w = width.toFloat().takeIf { it > 0 } ?: return
        val h = height.toFloat()
        val base = resources.displayMetrics.density * 46f * settings.size
        val colors = settings.colors
        // keep the fish that are already there, add or remove the difference
        while (fish.size > settings.count) fish.removeAt(fish.size - 1)
        // fish whose color is no longer in the set get a new color, but keep swimming
        val keep = fish.filter { it.length in base * 0.6f..base * 1.45f }.map { f ->
            if (f.color in colors) f else f.recolor(colors[rnd.nextInt(colors.size)])
        }
        fish.clear()
        fish.addAll(keep)
        while (fish.size < settings.count) {
            val scale = 0.7f + rnd.nextFloat() * 0.6f
            fish.add(
                Fish(
                    x = rnd.nextFloat() * w,
                    y = h * 0.15f + rnd.nextFloat() * h * 0.7f,
                    length = base * scale,
                    color = colors[rnd.nextInt(colors.size)],
                    seed = rnd.nextInt(),
                ),
            )
        }
        // small fish further away: drawn first and a bit fainter
        fish.sortBy { it.length }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (fish.isEmpty()) rebuildFish()
    }

    fun start() {
        if (running) return
        running = true
        lastFrame = 0L
        lastStep = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        // frame cap: skip vsyncs until it is time (2 ms slack for vsync jitter)
        if (lastFrame != 0L && frameTimeNanos - lastFrame < frameInterval - 2_000_000L) return
        lastFrame = frameTimeNanos
        val dt = if (lastStep == 0L) 1f / settings.fps else ((frameTimeNanos - lastStep) / 1e9f).coerceIn(0.001f, 0.1f)
        lastStep = frameTimeNanos
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        if (fish.size != settings.count) rebuildFish()
        for (f in fish) f.update(dt, w, h, fish)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (fish.isEmpty()) return
        val maxLen = fish.last().length
        for (f in fish) {
            f.buildPaths()
            // depth: smaller = further = fainter
            val depth = 0.55f + 0.45f * (f.length / maxLen)
            paint.color = f.color
            paint.alpha = (255 * depth).toInt()
            canvas.drawPath(f.path, paint)
            paint.alpha = (255 * depth * 0.75f).toInt()
            canvas.drawPath(f.tailPath, paint)
        }
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }
}

object Palettes {
    val names = listOf("Mono", "Pastel", "Ocean", "Koi", "Custom")

    fun colors(name: String): IntArray = when (name) {
        "Pastel" -> intArrayOf(0xFFF7C5CC.toInt(), 0xFFC9E4DE.toInt(), 0xFFFDE2B3.toInt(), 0xFFC6DEF1.toInt(), 0xFFDBCDF0.toInt())
        "Ocean" -> intArrayOf(0xFF7FD8E6.toInt(), 0xFF4FA3C7.toInt(), 0xFFB8F1F8.toInt(), 0xFF3B7EA1.toInt())
        "Koi" -> intArrayOf(0xFFFF8A4C.toInt(), 0xFFF2F2F2.toInt(), 0xFFFFB37A.toInt(), 0xFFE8503A.toInt())
        else -> intArrayOf(Color.WHITE, 0xFFDDE6EA.toInt(), 0xFFBFCACF.toInt())
    }
}
