package com.gor69.aquarium

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Small one-color icons for the setting buttons: each fish type gets its own silhouette (body,
 * tail, pattern), each plant and pond-floor thing its own little picture.
 * [color] is the icon color, [mark] the color for patterns and eyes (the button's background).
 */
class ThingIcon(private val thing: Any, var color: Int, var mark: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r = RectF()

    override fun draw(c: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        c.save()
        c.translate(b.left + (b.width() - s) / 2f, b.top + (b.height() - s) / 2f)
        p.color = color
        p.style = Paint.Style.FILL
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        when (thing) {
            is Species -> fish(c, thing, s)
            is PlantType -> plant(c, thing, s)
            is DecorType -> decor(c, thing, s)
        }
        c.restore()
    }

    private fun fill(col: Int = color) { p.style = Paint.Style.FILL; p.color = col }
    private fun line(w: Float, col: Int = color) { p.style = Paint.Style.STROKE; p.strokeWidth = w; p.color = col }

    private fun fish(c: Canvas, sp: Species, s: Float) {
        val cy = s / 2f
        when (sp.kind) {
            Kind.JELLY -> {
                path.reset()
                path.addArc(RectF(s * 0.22f, s * 0.12f, s * 0.78f, s * 0.68f), 180f, 180f)
                path.close()
                fill(); c.drawPath(path, p)
                line(s * 0.05f)
                for (k in 0..3) {
                    val x = s * (0.3f + k * 0.13f)
                    path.reset(); path.moveTo(x, s * 0.42f)
                    path.quadTo(x - s * 0.06f, s * 0.6f, x, s * 0.72f); path.quadTo(x + s * 0.06f, s * 0.82f, x, s * 0.9f)
                    c.drawPath(path, p)
                }
                return
            }
            Kind.SERPENT -> {
                line(s * 0.1f)
                path.reset()
                path.moveTo(s * 0.08f, cy)
                for (i in 1..20) { val t = i / 20f; path.lineTo(s * (0.08f + 0.72f * t), cy + sin(t * 3f * PI.toFloat()) * s * 0.14f * (1f - t * 0.5f)) }
                c.drawPath(path, p)
                fill(); c.drawCircle(s * 0.82f, cy, s * 0.1f, p)
                line(s * 0.03f); c.drawLine(s * 0.86f, cy - s * 0.06f, s * 0.95f, cy - s * 0.16f, p); c.drawLine(s * 0.86f, cy + s * 0.06f, s * 0.95f, cy + s * 0.16f, p)
                fill(mark); c.drawCircle(s * 0.85f, cy - s * 0.03f, s * 0.025f, p)
                return
            }
            Kind.CRAB, Kind.SHRIMP, Kind.OCTOPUS, Kind.TURTLE, Kind.SQUID, Kind.SEAHORSE, Kind.SLUG, Kind.SNAIL -> { critter(c, sp, s); return }
            Kind.RAY -> {
                path.reset()
                path.moveTo(s * 0.88f, cy)
                path.quadTo(s * 0.6f, s * 0.08f, s * 0.36f, cy)
                path.quadTo(s * 0.6f, s * 0.92f, s * 0.88f, cy)
                path.close()
                fill(); c.drawPath(path, p)
                line(s * 0.04f); c.drawLine(s * 0.38f, cy, s * 0.06f, cy + s * 0.05f, p)
                fill(mark); c.drawCircle(s * 0.74f, cy - s * 0.06f, s * 0.03f, p); c.drawCircle(s * 0.74f, cy + s * 0.06f, s * 0.03f, p)
                return
            }
            else -> {}
        }
        val x1 = s * 0.92f
        val x0 = s * 0.36f
        val len = x1 - x0
        val hh = (len * sp.width * 1.7f).coerceIn(s * 0.08f, s * 0.24f) * (if (sp.special == Special.PUFF) 1.25f else 1f)
        val xw = x1 - len * sp.widePos
        val ht = hh * 0.28f
        // tail
        val tl = (s * 0.3f * (sp.tailLen / 0.3f)).coerceIn(s * 0.16f, s * 0.34f)
        val ts = (tl * (0.5f + sp.tailSpread)).coerceAtMost(s * 0.32f)
        fill()
        path.reset()
        when (sp.tail) {
            Tail.FORK -> { path.moveTo(x0 + s * 0.03f, cy); path.lineTo(x0 - tl, cy - ts); path.lineTo(x0 - tl * 0.55f, cy); path.lineTo(x0 - tl, cy + ts); path.close() }
            Tail.FAN -> { path.moveTo(x0 + s * 0.03f, cy); path.arcTo(RectF(x0 - tl, cy - ts, x0 + tl, cy + ts), 140f, 80f); path.close() }
            Tail.VEIL -> {
                path.moveTo(x0 + s * 0.03f, cy - ht)
                path.cubicTo(x0 - tl * 0.4f, cy - ts, x0 - tl, cy - ts * 0.6f, x0 - tl * 1.05f, cy + ts * 0.2f)
                path.cubicTo(x0 - tl * 0.7f, cy + ts * 0.1f, x0 - tl * 0.6f, cy + ts * 0.9f, x0 - tl * 0.9f, cy + ts)
                path.cubicTo(x0 - tl * 0.4f, cy + ts * 0.7f, x0 - tl * 0.1f, cy + ht, x0 + s * 0.03f, cy + ht)
                path.close()
            }
            Tail.TWIN -> {
                c.drawOval(RectF(x0 - tl, cy - ts, x0 + s * 0.02f, cy - ts * 0.05f), p)
                c.drawOval(RectF(x0 - tl, cy + ts * 0.05f, x0 + s * 0.02f, cy + ts), p)
            }
            Tail.WHIP -> { line(s * 0.04f); c.drawLine(x0, cy, x0 - tl * 1.2f, cy, p); fill() }
            Tail.NONE -> {}
        }
        if (!path.isEmpty) c.drawPath(path, p)
        // fins
        if (sp.pectoral > 0.12f) {
            val fl = len * sp.pectoral * 1.2f
            c.save(); c.rotate(35f, xw + len * 0.08f, cy - hh * 0.8f)
            c.drawOval(RectF(xw - fl * 0.5f, cy - hh * 0.8f - fl * 0.25f, xw + fl * 0.5f, cy - hh * 0.8f + fl * 0.25f), p); c.restore()
            c.save(); c.rotate(-35f, xw + len * 0.08f, cy + hh * 0.8f)
            c.drawOval(RectF(xw - fl * 0.5f, cy + hh * 0.8f - fl * 0.25f, xw + fl * 0.5f, cy + hh * 0.8f + fl * 0.25f), p); c.restore()
        }
        // body
        path.reset()
        path.moveTo(x1, cy)
        path.cubicTo(x1, cy - hh * 0.85f, xw + len * 0.12f, cy - hh, xw, cy - hh)
        path.cubicTo(xw - len * 0.3f, cy - hh, x0 + len * 0.12f, cy - ht, x0, cy - ht)
        path.lineTo(x0, cy + ht)
        path.cubicTo(x0 + len * 0.12f, cy + ht, xw - len * 0.3f, cy + hh, xw, cy + hh)
        path.cubicTo(xw + len * 0.12f, cy + hh, x1, cy + hh * 0.85f, x1, cy)
        path.close()
        c.drawPath(path, p)
        // pattern
        c.save()
        c.clipPath(path)
        when (sp.pattern) {
            Pattern.BANDS -> { line(s * 0.05f, mark); for (t in floatArrayOf(0.25f, 0.55f)) c.drawLine(x1 - len * t, 0f, x1 - len * t, s, p) }
            Pattern.STRIPES, Pattern.NEON, Pattern.ASAGI -> { line(s * 0.035f, mark); c.drawLine(x0, cy, x1 - len * 0.15f, cy, p) }
            Pattern.KOHAKU, Pattern.SANKE, Pattern.SHOWA, Pattern.CALICO -> { fill(mark); c.drawCircle(xw, cy - hh * 0.3f, hh * 0.45f, p); c.drawCircle(x0 + len * 0.22f, cy + hh * 0.2f, hh * 0.35f, p) }
            Pattern.TANCHO -> { fill(mark); c.drawCircle(x1 - len * 0.12f, cy, hh * 0.45f, p) }
            Pattern.DOTS, Pattern.SPECKLE -> { fill(mark); for (k in 0..4) c.drawCircle(x0 + len * (0.15f + k * 0.15f), cy + (if (k % 2 == 0) -1 else 1) * hh * 0.35f, s * 0.022f, p) }
            Pattern.SCALES -> { line(s * 0.02f, mark); for (k in 0..3) c.drawCircle(x0 + len * (0.2f + k * 0.15f), cy, hh * 0.35f, p) }
            else -> {}
        }
        c.restore()
        // specials
        when (sp.special) {
            Special.PUFF -> { line(s * 0.03f); for (k in 0..7) { val a = k / 8f * 2f * PI.toFloat(); c.drawLine(xw + cos(a) * hh * 0.95f, cy + sin(a) * hh * 0.95f, xw + cos(a) * hh * 1.25f, cy + sin(a) * hh * 1.25f, p) } }
            Special.BUBBLE_EYE -> { line(s * 0.03f); c.drawCircle(x1 - len * 0.12f, cy - hh * 0.95f, s * 0.07f, p); c.drawCircle(x1 - len * 0.12f, cy + hh * 0.95f, s * 0.07f, p) }
            Special.WEN -> { fill(); c.drawCircle(x1 - len * 0.1f, cy, hh * 0.75f, p) }
            Special.SPARKLE, Special.LUCKY, Special.CRYSTAL, Special.GLOW, Special.RAINBOW -> star(c, s * 0.16f, s * 0.2f, s * 0.08f)
            Special.EMBER -> { fill(); c.drawCircle(s * 0.1f, s * 0.18f, s * 0.035f, p); c.drawCircle(s * 0.18f, s * 0.1f, s * 0.025f, p) }
            else -> {}
        }
        // eyes
        if (sp.special != Special.GHOST) {
            fill(mark)
            c.drawCircle(x1 - len * 0.1f, cy - hh * 0.42f, s * 0.028f, p)
            c.drawCircle(x1 - len * 0.1f, cy + hh * 0.42f, s * 0.028f, p)
        } else {
            line(s * 0.02f, mark); c.drawPath(path, p)
        }
    }

    private fun critter(c: Canvas, sp: Species, s: Float) {
        val cx = s / 2f
        val cy = s / 2f
        when (sp.kind) {
            Kind.CRAB -> {
                line(s * 0.05f)
                for (side in floatArrayOf(-1f, 1f)) for (i in 0..2) c.drawLine(cx + side * s * 0.15f, cy + (i - 1) * s * 0.08f, cx + side * s * 0.4f, cy + (i - 1) * s * 0.14f + s * 0.05f, p)
                c.drawLine(cx - s * 0.1f, cy - s * 0.1f, cx - s * 0.2f, cy - s * 0.3f, p); c.drawLine(cx + s * 0.1f, cy - s * 0.1f, cx + s * 0.2f, cy - s * 0.3f, p)
                fill(); c.drawCircle(cx - s * 0.2f, cy - s * 0.33f, s * 0.08f, p); c.drawCircle(cx + s * 0.2f, cy - s * 0.33f, s * 0.08f, p)
                if (sp.variant == 2) { c.drawCircle(cx, cy + s * 0.05f, s * 0.22f, p); line(s * 0.035f, mark); c.drawCircle(cx, cy + s * 0.05f, s * 0.1f, p) }
                else { c.drawOval(RectF(cx - s * 0.2f, cy - s * 0.13f, cx + s * 0.2f, cy + s * 0.13f), p) }
                fill(mark); c.drawCircle(cx - s * 0.06f, cy - s * 0.05f, s * 0.025f, p); c.drawCircle(cx + s * 0.06f, cy - s * 0.05f, s * 0.025f, p)
            }
            Kind.SHRIMP -> {
                fill()
                for (k in 0..6) { val a = 3.6f - k * 0.38f; c.drawCircle(cx + cos(a) * s * 0.22f, cy + sin(a) * s * 0.22f, s * (0.08f - k * 0.006f), p) }
                line(s * 0.025f); c.drawLine(cx - s * 0.2f, cy - s * 0.1f, cx - s * 0.45f, cy - s * 0.35f, p); c.drawLine(cx - s * 0.2f, cy - s * 0.08f, cx - s * 0.48f, cy - s * 0.15f, p)
                if (sp.variant == 1) { fill(); c.drawOval(RectF(cx - s * 0.48f, cy - s * 0.05f, cx - s * 0.3f, cy + s * 0.08f), p) }
            }
            Kind.OCTOPUS -> {
                line(s * 0.06f)
                for (i in 0 until 6) { val x0 = cx + (i - 2.5f) * s * 0.07f; path.reset(); path.moveTo(x0, cy); path.quadTo(x0 + (i - 2.5f) * s * 0.08f, cy + s * 0.25f, x0 + (i - 2.5f) * s * 0.04f, cy + s * 0.38f); c.drawPath(path, p) }
                fill(); c.drawOval(RectF(cx - s * 0.22f, cy - s * 0.38f, cx + s * 0.22f, cy + s * 0.06f), p)
                fill(mark); c.drawCircle(cx - s * 0.08f, cy - s * 0.06f, s * 0.03f, p); c.drawCircle(cx + s * 0.08f, cy - s * 0.06f, s * 0.03f, p)
            }
            Kind.TURTLE -> {
                fill()
                c.drawOval(RectF(cx - s * 0.44f, cy - s * 0.32f, cx - s * 0.12f, cy - s * 0.2f), p); c.drawOval(RectF(cx - s * 0.44f, cy + s * 0.2f, cx - s * 0.12f, cy + s * 0.32f), p)
                c.drawCircle(cx + s * 0.34f, cy, s * 0.08f, p)
                c.drawOval(RectF(cx - s * 0.28f, cy - s * 0.22f, cx + s * 0.26f, cy + s * 0.22f), p)
                line(s * 0.025f, mark); c.drawOval(RectF(cx - s * 0.13f, cy - s * 0.1f, cx + s * 0.11f, cy + s * 0.1f), p)
            }
            Kind.SQUID -> {
                fill(); path.reset(); path.moveTo(cx + s * 0.42f, cy); path.lineTo(cx + s * 0.22f, cy - s * 0.15f); path.lineTo(cx - s * 0.1f, cy - s * 0.08f); path.lineTo(cx - s * 0.1f, cy + s * 0.08f); path.lineTo(cx + s * 0.22f, cy + s * 0.15f); path.close(); c.drawPath(path, p)
                line(s * 0.03f); for (i in -2..2) c.drawLine(cx - s * 0.1f, cy + i * s * 0.03f, cx - s * 0.42f, cy + i * s * 0.07f, p)
            }
            Kind.SEAHORSE -> { c.save(); c.translate(cx, cy); val lk = FishLook(color, color, mark); Critters.seahorse(c, p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }, s * 0.9f, 1f, lk, 1f, 0f, 0f, 0); c.restore() }
            Kind.SLUG -> {
                fill(); c.drawOval(RectF(cx - s * 0.4f, cy - s * 0.1f, cx + s * 0.4f, cy + s * 0.12f), p)
                for (k in 0 until 6) c.drawCircle(cx - s * 0.25f + k * s * 0.1f, cy - s * 0.14f, s * 0.05f, p)
            }
            else -> {
                fill(); c.drawOval(RectF(cx - s * 0.42f, cy + s * 0.08f, cx + s * 0.42f, cy + s * 0.2f), p)
                c.drawCircle(cx - s * 0.02f, cy - s * 0.06f, s * 0.24f, p)
                line(s * 0.03f, mark); c.drawCircle(cx - s * 0.02f, cy - s * 0.06f, s * 0.12f, p)
            }
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float) {
        fill()
        path.reset()
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4f
            val rad = if (i % 2 == 0) r else r * 0.35f
            if (i == 0) path.moveTo(x + cos(a) * rad, y + sin(a) * rad) else path.lineTo(x + cos(a) * rad, y + sin(a) * rad)
        }
        path.close()
        c.drawPath(path, p)
    }

    private fun plant(c: Canvas, t: PlantType, s: Float) {
        val cx = s / 2f
        val cy = s / 2f
        when (t) {
            PlantType.LILY -> {
                fill(); r.set(s * 0.12f, s * 0.12f, s * 0.88f, s * 0.88f)
                c.drawArc(r, 20f, 320f, true, p)
                line(s * 0.025f, mark); for (a in 0 until 5) { val ang = (60 + a * 60) * PI.toFloat() / 180f; c.drawLine(cx, cy, cx + cos(ang) * s * 0.3f, cy + sin(ang) * s * 0.3f, p) }
            }
            PlantType.LOTUS -> {
                fill()
                for (i in 0 until 8) {
                    c.save(); c.rotate(i * 45f, cx, cy)
                    path.reset(); path.moveTo(cx, cy)
                    path.cubicTo(cx + s * 0.13f, cy - s * 0.12f, cx + s * 0.1f, cy - s * 0.32f, cx, cy - s * 0.4f)
                    path.cubicTo(cx - s * 0.1f, cy - s * 0.32f, cx - s * 0.13f, cy - s * 0.12f, cx, cy)
                    c.drawPath(path, p); c.restore()
                }
                fill(mark); c.drawCircle(cx, cy, s * 0.08f, p)
            }
            PlantType.DUCKWEED -> {
                fill()
                val pts = floatArrayOf(0.3f, 0.3f, 0.55f, 0.25f, 0.72f, 0.42f, 0.4f, 0.52f, 0.62f, 0.66f, 0.28f, 0.72f, 0.48f, 0.8f, 0.8f, 0.7f)
                for (i in pts.indices step 2) c.drawOval(RectF(s * pts[i] - s * 0.07f, s * pts[i + 1] - s * 0.055f, s * pts[i] + s * 0.07f, s * pts[i + 1] + s * 0.055f), p)
            }
            PlantType.LETTUCE -> {
                fill()
                for (i in 0 until 7) {
                    c.save(); c.rotate(i * 360f / 7, cx, cy)
                    c.drawOval(RectF(cx - s * 0.1f, cy - s * 0.42f, cx + s * 0.1f, cy - s * 0.02f), p); c.restore()
                }
                line(s * 0.02f, mark); for (i in 0 until 7) { c.save(); c.rotate(i * 360f / 7, cx, cy); c.drawLine(cx, cy - s * 0.06f, cx, cy - s * 0.36f, p); c.restore() }
            }
            PlantType.CLOVER -> {
                fill()
                for (k in 0..3) { val a = (45 + k * 90) * PI.toFloat() / 180f; c.drawCircle(cx + cos(a) * s * 0.17f, cy + sin(a) * s * 0.17f, s * 0.17f, p) }
                fill(mark); c.drawCircle(cx, cy, s * 0.04f, p)
            }
            PlantType.REEDS -> {
                line(s * 0.06f)
                for (k in 0 until 7) { val a = (k / 7f) * 2f * PI.toFloat() + 0.3f; c.drawLine(cx, cy, cx + cos(a) * s * 0.4f, cy + sin(a) * s * 0.4f, p) }
                fill(); c.drawCircle(cx, cy, s * 0.08f, p)
            }
            PlantType.HYACINTH -> {
                fill()
                for (k in 0 until 5) { c.save(); c.rotate(-90f + k * 45f, cx, s * 0.8f); c.drawOval(RectF(cx - s * 0.08f, s * 0.42f, cx + s * 0.08f, s * 0.8f), p); c.restore() }
                for ((dx, dy) in listOf(0f to 0.14f, -0.08f to 0.22f, 0.08f to 0.22f, 0f to 0.3f, -0.1f to 0.34f, 0.1f to 0.34f)) c.drawCircle(cx + s * dx, s * dy, s * 0.065f, p)
            }
            PlantType.POPPY -> {
                fill()
                for (i in 0 until 3) { c.save(); c.rotate(i * 120f, cx, cy); c.drawOval(RectF(cx - s * 0.19f, cy - s * 0.42f, cx + s * 0.19f, cy - s * 0.02f), p); c.restore() }
                fill(mark); c.drawCircle(cx, cy, s * 0.1f, p)
            }
            PlantType.HEART -> {
                fill()
                path.reset(); path.moveTo(cx, s * 0.84f)
                path.cubicTo(s * 0.02f, s * 0.5f, s * 0.2f, s * 0.1f, cx, s * 0.34f)
                path.cubicTo(s * 0.8f, s * 0.1f, s * 0.98f, s * 0.5f, cx, s * 0.84f)
                c.drawPath(path, p)
                line(s * 0.025f, mark); c.drawLine(cx, s * 0.42f, cx, s * 0.72f, p)
            }
            PlantType.CATTAIL -> {
                line(s * 0.05f)
                c.drawLine(s * 0.38f, s * 0.9f, s * 0.36f, s * 0.12f, p); c.drawLine(s * 0.62f, s * 0.9f, s * 0.66f, s * 0.26f, p); c.drawLine(cx, s * 0.9f, s * 0.86f, s * 0.5f, p)
                line(s * 0.13f)
                c.drawLine(s * 0.365f, s * 0.24f, s * 0.37f, s * 0.42f, p); c.drawLine(s * 0.65f, s * 0.38f, s * 0.64f, s * 0.54f, p)
            }
            PlantType.FROGBIT -> {
                fill()
                for ((dx, dy, rr) in listOf(Triple(0.32f, 0.34f, 0.17f), Triple(0.66f, 0.3f, 0.14f), Triple(0.72f, 0.62f, 0.17f), Triple(0.38f, 0.7f, 0.15f))) c.drawCircle(s * dx, s * dy, s * rr, p)
                line(s * 0.03f); c.drawLine(s * 0.32f, s * 0.34f, s * 0.72f, s * 0.62f, p); c.drawLine(s * 0.66f, s * 0.3f, s * 0.38f, s * 0.7f, p)
            }
            PlantType.BUDS -> {
                fill()
                path.reset(); path.moveTo(cx, s * 0.1f)
                path.cubicTo(s * 0.78f, s * 0.36f, s * 0.68f, s * 0.68f, cx, s * 0.7f)
                path.cubicTo(s * 0.32f, s * 0.68f, s * 0.22f, s * 0.36f, cx, s * 0.1f)
                c.drawPath(path, p)
                line(s * 0.05f); c.drawLine(cx, s * 0.7f, cx, s * 0.92f, p)
                line(s * 0.03f, mark); c.drawLine(cx, s * 0.24f, cx, s * 0.62f, p)
            }
            PlantType.PETALS -> {
                fill()
                for ((dx, dy, rot) in listOf(Triple(0.38f, 0.42f, 20f), Triple(0.64f, 0.6f, -40f))) {
                    c.save(); c.rotate(rot, s * dx, s * dy)
                    path.reset(); path.moveTo(s * dx, s * dy - s * 0.2f)
                    path.cubicTo(s * dx + s * 0.18f, s * dy - s * 0.1f, s * dx + s * 0.12f, s * dy + s * 0.16f, s * dx, s * dy + s * 0.2f)
                    path.cubicTo(s * dx - s * 0.12f, s * dy + s * 0.16f, s * dx - s * 0.18f, s * dy - s * 0.1f, s * dx, s * dy - s * 0.2f)
                    c.drawPath(path, p); c.restore()
                }
            }
        }
    }

    private fun decor(c: Canvas, t: DecorType, s: Float) {
        val cx = s / 2f
        val cy = s / 2f
        fun rock() {
            path.reset()
            val pts = floatArrayOf(0.2f, 0.55f, 0.28f, 0.3f, 0.5f, 0.2f, 0.74f, 0.28f, 0.84f, 0.52f, 0.72f, 0.76f, 0.42f, 0.8f)
            path.moveTo(s * pts[0], s * pts[1])
            for (i in 2 until pts.size step 2) path.lineTo(s * pts[i], s * pts[i + 1])
            path.close()
            fill(); c.drawPath(path, p)
        }
        when (t) {
            DecorType.ROCK -> { rock(); fill(mark); c.drawCircle(s * 0.42f, s * 0.38f, s * 0.07f, p) }
            DecorType.MOSS -> { rock(); fill(mark); for ((x, y) in listOf(0.4f to 0.4f, 0.6f to 0.5f, 0.45f to 0.62f, 0.66f to 0.34f)) c.drawCircle(s * x, s * y, s * 0.05f, p) }
            DecorType.PEBBLES -> { fill(); for ((x, y, rr) in listOf(Triple(0.32f, 0.4f, 0.14f), Triple(0.62f, 0.36f, 0.12f), Triple(0.48f, 0.66f, 0.16f), Triple(0.76f, 0.66f, 0.09f))) c.drawOval(RectF(s * (x - rr), s * (y - rr * 0.75f), s * (x + rr), s * (y + rr * 0.75f)), p) }
            DecorType.CORAL -> {
                line(s * 0.07f)
                c.drawLine(cx, s * 0.88f, cx, s * 0.45f, p)
                c.drawLine(cx, s * 0.6f, s * 0.28f, s * 0.36f, p); c.drawLine(s * 0.28f, s * 0.36f, s * 0.24f, s * 0.16f, p)
                c.drawLine(cx, s * 0.52f, s * 0.74f, s * 0.3f, p); c.drawLine(s * 0.74f, s * 0.3f, s * 0.82f, s * 0.14f, p)
                c.drawLine(cx, s * 0.45f, s * 0.52f, s * 0.14f, p)
            }
            DecorType.SHELL -> {
                fill(); path.reset(); path.moveTo(cx, s * 0.84f)
                path.arcTo(RectF(s * 0.12f, s * 0.14f, s * 0.88f, s * 0.9f), 200f, 140f); path.close(); c.drawPath(path, p)
                line(s * 0.025f, mark); for (k in 0..4) { val a = (205 + k * 32) * PI.toFloat() / 180f; c.drawLine(cx, s * 0.8f, cx + cos(a) * s * 0.36f, s * 0.52f + sin(a) * s * 0.36f, p) }
            }
            DecorType.STARFISH -> {
                fill(); path.reset()
                for (i in 0 until 10) { val a = i * PI.toFloat() / 5f - PI.toFloat() / 2f; val rad = if (i % 2 == 0) s * 0.42f else s * 0.17f; if (i == 0) path.moveTo(cx + cos(a) * rad, cy + sin(a) * rad) else path.lineTo(cx + cos(a) * rad, cy + sin(a) * rad) }
                path.close(); c.drawPath(path, p)
            }
            DecorType.ANEMONE -> {
                line(s * 0.05f)
                for (k in 0 until 12) { val a = k / 12f * 2f * PI.toFloat(); c.drawLine(cx, cy, cx + cos(a) * s * 0.38f, cy + sin(a) * s * 0.38f, p) }
                fill(); c.drawCircle(cx, cy, s * 0.16f, p)
                fill(mark); c.drawCircle(cx, cy, s * 0.06f, p)
            }
            DecorType.URCHIN -> {
                line(s * 0.03f)
                for (k in 0 until 20) { val a = k / 20f * 2f * PI.toFloat(); c.drawLine(cx, cy, cx + cos(a) * s * 0.42f, cy + sin(a) * s * 0.42f, p) }
                fill(); c.drawCircle(cx, cy, s * 0.2f, p)
            }
        }
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * A little phone picture for the layout buttons: the outline of the screen with the part the
 * fish use filled in, so each button sits where its area really is.
 * [area] = top, bottom, left, right kept free (0..1). [ring] = edge layout.
 */
class AreaThumb(ctx: Context, private val area: FloatArray, private val ring: Boolean) : View(ctx) {
    var on = false
        set(v) { field = v; invalidate() }
    var fg = Color.WHITE
    var bg = Color.GRAY
    var line = Color.GRAY
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val h = height - 8 * d
        val w = h * 0.5f
        val x0 = (width - w) / 2f
        val y0 = 4 * d
        p.style = Paint.Style.FILL
        p.color = bg
        r.set(x0, y0, x0 + w, y0 + h); c.drawRoundRect(r, 4 * d, 4 * d, p)
        p.color = fg
        if (ring) {
            val t = w * 0.2f
            r.set(x0, y0, x0 + w, y0 + t); c.drawRect(r, p)
            r.set(x0, y0 + h - t, x0 + w, y0 + h); c.drawRect(r, p)
            r.set(x0, y0, x0 + t, y0 + h); c.drawRect(r, p)
            r.set(x0 + w - t, y0, x0 + w, y0 + h); c.drawRect(r, p)
        } else {
            r.set(x0 + w * area[2], y0 + h * area[0], x0 + w * (1f - area[3]), y0 + h * (1f - area[1]))
            c.drawRoundRect(r, 2 * d, 2 * d, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f * d
        p.color = line
        r.set(x0, y0, x0 + w, y0 + h); c.drawRoundRect(r, 4 * d, 4 * d, p)
    }
}
