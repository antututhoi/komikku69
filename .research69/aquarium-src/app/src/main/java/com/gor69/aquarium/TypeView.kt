package com.gor69.aquarium

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** One fish type, big and swimming on the spot: shows the colors you give it. */
@SuppressLint("ViewConstructor")
class TypeView(ctx: Context, private val type: Species) : View(ctx) {
    private val pond = Pond(ctx)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    init {
        reload()
        // a lot of room, so it never has to turn away from an edge
        val big = pond.density * 6000f
        pond.setBounds(0f, 0f, big, big)
        repeat(20) { pond.update(0.05f) }
    }

    private fun reload() {
        pond.setSettings(AquaSettings.load(context).copy(species = listOf(type), count = 1, plantCount = 0, decorCount = 0, schools = 0, viewMode = 0, pixel = 0,
            sizeMin = 1f, sizeMax = 1f, sizeStyle = 1, ripples = false, koiJump = false, wind = 0, chase = false, surface = false, kiss = false, rest = false))
    }

    /** the colors it has without yours */
    fun plainLook(): FishLook {
        val s = pond.settings
        pond.setSettings(s.copy(typeColors = emptyMap()))
        val l = pond.fish[0].look
        pond.setSettings(s)
        return l
    }

    private val tick = object : Runnable {
        override fun run() {
            if (isShown) { pond.update(0.05f); invalidate() }
            postDelayed(this, 50)
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val f = pond.fish.firstOrNull() ?: return
        f.z = 0.9f
        f.shape(pond)
        val k = minOf(width * 0.62f, height * 1.7f) / f.length
        c.save()
        c.translate(width / 2f, height / 2f)
        c.scale(k, k)
        c.rotate(-f.heading * 57.29578f)
        c.translate(-f.pointX(0.45f, 0f), -f.pointY(0.45f, 0f))
        f.draw(c, fill, stroke, pond)
        c.restore()
    }
}
