package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Sea life seen from above: crabs (walk sideways), shrimp and lobsters, octopus, sea turtle, squid,
 * seahorse, sea slug, snail, and the jellyfish kinds. Each moves its own way (legs, arms, flippers).
 * Nothing is allocated per frame.
 */
object Critters {
    private val path = Path()
    private val r = RectF()
    /** minimal look: flat colors, no shine, spots or fine lines */
    var plain = false
    /** pixel look: no line thinner than one dot */
    var thin = 0f
    private const val DEG = (180.0 / PI).toFloat()

    private fun fill(c: Canvas, p: Paint, col: Int, a: Float, block: () -> Unit) {
        p.color = col
        p.alpha = (Color.alpha(col) * a).toInt().coerceIn(0, 255)
        block()
    }

    private fun line(s: Paint, col: Int, a: Float, w: Float) {
        s.color = col
        s.alpha = (Color.alpha(col) * a).toInt().coerceIn(0, 255)
        s.strokeWidth = max(w, thin)
    }

    /** draw sea life [f] seen from above */
    fun top(f: Fish, c: Canvas, p: Paint, s: Paint, pond: Pond, am: Float, ow: Float, oc: Int) {
        val L = f.length
        val lk = f.look
        val d = pond.density
        plain = pond.settings.minimal || pond.pix
        thin = pond.thick(0f)
        when (f.species.kind) {
            Kind.CRAB -> {
                c.save()
                c.translate(f.x, f.y)
                // a crab walks sideways: its side points where it goes
                c.rotate(f.heading * DEG + 90f)
                crabTop(f, c, p, s, L, d, am, ow, oc)
                c.restore()
            }
            Kind.SHRIMP -> shrimpTop(f, c, p, s, L, d, am, ow, oc)
            Kind.OCTOPUS -> {
                c.save(); c.translate(f.x, f.y); c.rotate(f.heading * DEG)
                val ph = f.phase
                val hsv = FloatArray(3)
                Color.colorToHSV(lk.body, hsv)
                hsv[0] = (hsv[0] + 18f * sin(f.time * 0.3f)) % 360f
                val col = Color.HSVToColor(Color.alpha(lk.body), hsv)
                // eight arms trail behind and curl
                s.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 8) {
                    val base = PI.toFloat() + (i - 3.5f) * 0.32f
                    var px = 0f; var py = 0f; var a = base
                    for (k in 1..6) {
                        a += sin(ph * 0.8f + i * 1.3f + k * 0.7f) * 0.22f
                        val nx = px + cos(a) * L * 0.12f
                        val ny = py + sin(a) * L * 0.12f
                        line(s, col, am, max(d, L * 0.075f * (1f - k / 7f)))
                        c.drawLine(px, py, nx, ny, s)
                        px = nx; py = ny
                    }
                }
                fill(c, p, col, am) { c.drawOval(-L * 0.1f, -L * 0.17f, L * 0.32f, L * 0.17f, p) }
                if (!plain) fill(c, p, lk.mark, am * 0.6f) { c.drawCircle(L * 0.16f, -L * 0.04f, L * 0.06f, p); c.drawCircle(L * 0.05f, L * 0.07f, L * 0.04f, p) }
                fill(c, p, 0xFF141414.toInt(), am) { c.drawCircle(L * 0.02f, -L * 0.13f, L * 0.025f, p); c.drawCircle(L * 0.02f, L * 0.13f, L * 0.025f, p) }
                if (ow > 0f) { line(s, oc, am, ow); c.drawOval(-L * 0.1f, -L * 0.17f, L * 0.32f, L * 0.17f, s) }
                c.restore()
            }
            Kind.TURTLE -> {
                c.save(); c.translate(f.x, f.y); c.rotate(f.heading * DEG)
                val stroke = sin(f.phase * 0.5f)
                fill(c, p, lk.fin, am) {
                    for (side in floatArrayOf(-1f, 1f)) {
                        c.save(); c.translate(L * 0.14f, side * L * 0.22f); c.rotate(side * (35f + 28f * stroke))
                        c.drawOval(-L * 0.05f, -L * 0.05f, L * 0.32f, L * 0.05f, p); c.restore()
                        c.save(); c.translate(-L * 0.22f, side * L * 0.16f); c.rotate(side * (140f + 15f * stroke))
                        c.drawOval(-L * 0.03f, -L * 0.035f, L * 0.13f, L * 0.035f, p); c.restore()
                    }
                    c.drawCircle(L * 0.38f, 0f, L * 0.09f, p)
                }
                fill(c, p, lk.body, am) { c.drawOval(-L * 0.3f, -L * 0.22f, L * 0.3f, L * 0.22f, p) }
                line(s, lk.mark, am, max(d * 0.8f, L * 0.015f))
                if (plain) fill(c, p, lk.mark, am) { c.drawOval(-L * 0.17f, -L * 0.115f, L * 0.17f, L * 0.115f, p) }
                else c.drawOval(-L * 0.16f, -L * 0.1f, L * 0.16f, L * 0.1f, s)
                if (!plain) for (k in 0 until 6) {
                    val a = k * PI.toFloat() / 3f
                    c.drawLine(cos(a) * L * 0.17f, sin(a) * L * 0.105f, cos(a) * L * 0.28f, sin(a) * L * 0.2f, s)
                }
                fill(c, p, 0xFF141414.toInt(), am) { c.drawCircle(L * 0.42f, -L * 0.04f, L * 0.018f, p); c.drawCircle(L * 0.42f, L * 0.04f, L * 0.018f, p) }
                if (ow > 0f) { line(s, oc, am, ow); c.drawOval(-L * 0.3f, -L * 0.22f, L * 0.3f, L * 0.22f, s) }
                c.restore()
            }
            Kind.SQUID -> {
                // body (mantle) first, arms trailing behind
                fill(c, p, lk.body, am) { c.drawPath(f.body, p) }
                fill(c, p, lk.fin, am) {
                    for (side in floatArrayOf(-1f, 1f)) {
                        path.rewind()
                        path.moveTo(f.pointX(0.02f, 0f), f.pointY(0.02f, 0f))
                        path.lineTo(f.pointX(0.12f, side * 2.6f), f.pointY(0.12f, side * 2.6f))
                        path.lineTo(f.pointX(0.26f, side * 0.9f), f.pointY(0.26f, side * 0.9f))
                        path.close()
                        c.drawPath(path, p)
                    }
                }
                line(s, lk.fin, am, max(d * 0.8f, L * 0.025f))
                val tx = f.pointX(0.95f, 0f); val ty = f.pointY(0.95f, 0f)
                val bx = tx - f.pointX(0.7f, 0f); val by = ty - f.pointY(0.7f, 0f)
                val bl = max(0.01f, kotlin.math.hypot(bx, by))
                for (i in 0 until 8) {
                    val off = (i - 3.5f) / 3.5f
                    val wave = sin(f.phase + i) * L * 0.05f
                    val nx = -by / bl; val ny = bx / bl
                    val len = if (i == 2 || i == 5) 0.55f else 0.3f
                    c.drawLine(tx + nx * off * L * 0.05f, ty + ny * off * L * 0.05f,
                        tx + bx / bl * L * len + nx * (off * L * 0.1f + wave), ty + by / bl * L * len + ny * (off * L * 0.1f + wave), s)
                }
                fill(c, p, 0xFF141414.toInt(), am) {
                    c.drawCircle(f.pointX(0.72f, 0.9f), f.pointY(0.72f, 0.9f), L * 0.025f, p)
                    c.drawCircle(f.pointX(0.72f, -0.9f), f.pointY(0.72f, -0.9f), L * 0.025f, p)
                }
                if (!plain) fill(c, p, lk.mark, am * 0.5f) { for (k in 1..4) c.drawCircle(f.pointX(k * 0.12f, 0.2f), f.pointY(k * 0.12f, 0.2f), L * 0.02f, p) }
            }
            Kind.SEAHORSE -> {
                c.save(); c.translate(f.x, f.y); c.rotate(f.heading * DEG)
                seahorse(c, p, s, L, d, lk, am, f.phase, ow, oc)
                c.restore()
            }
            Kind.SLUG -> {
                fill(c, p, lk.body, am) { c.drawPath(f.body, p) }
                fill(c, p, lk.fin, am) {
                    var t = 0.25f
                    var k = 0
                    while (t < 0.92f) {
                        for (side in floatArrayOf(-0.7f, 0f, 0.7f)) c.drawCircle(f.pointX(t, side), f.pointY(t, side), f.halfAt(t) * 0.28f * (1f + 0.15f * sin(f.phase + k)), p)
                        t += 0.1f; k++
                    }
                }
                if (!plain) fill(c, p, lk.mark, am) {
                    var t = 0.25f
                    while (t < 0.92f) { for (side in floatArrayOf(-0.7f, 0f, 0.7f)) c.drawCircle(f.pointX(t, side), f.pointY(t, side), f.halfAt(t) * 0.1f, p); t += 0.1f }
                }
                line(s, lk.fin, am, max(d, L * 0.03f))
                val hx = f.pointX(0f, 0f); val hy = f.pointY(0f, 0f)
                for (side in floatArrayOf(-1f, 1f)) c.drawLine(f.pointX(0.06f, side * 0.5f), f.pointY(0.06f, side * 0.5f), hx + (f.pointX(0.06f, side * 1.6f) - f.pointX(0.06f, 0f)) * 0.8f + (hx - f.pointX(0.1f, 0f)) * 1.2f,
                    hy + (f.pointY(0.06f, side * 1.6f) - f.pointY(0.06f, 0f)) * 0.8f + (hy - f.pointY(0.1f, 0f)) * 1.2f, s)
                if (ow > 0f) { line(s, oc, am, ow); c.drawPath(f.body, s) }
            }
            Kind.SNAIL -> {
                c.save(); c.translate(f.x, f.y); c.rotate(f.heading * DEG)
                fill(c, p, lk.body, am) { c.drawOval(-L * 0.42f, -L * 0.12f, L * 0.48f, L * 0.12f, p) }
                line(s, lk.body, am, max(d, L * 0.03f))
                c.drawLine(L * 0.42f, -L * 0.05f, L * 0.6f, -L * 0.13f, s)
                c.drawLine(L * 0.42f, L * 0.05f, L * 0.6f, L * 0.13f, s)
                shell(c, p, s, -L * 0.05f, 0f, L * 0.3f, lk, am, d)
                if (ow > 0f) { line(s, oc, am, ow); c.drawCircle(-L * 0.05f, 0f, L * 0.3f, s) }
                c.restore()
            }
            else -> {}
        }
    }

    private fun shell(c: Canvas, p: Paint, s: Paint, x: Float, y: Float, rad: Float, lk: FishLook, am: Float, d: Float) {
        fill(c, p, lk.mark, am) { c.drawCircle(x, y, rad, p) }
        if (plain) { fill(c, p, lk.mark2, am) { c.drawCircle(x, y, rad * 0.45f, p) }; return }
        line(s, lk.mark2, am, max(d * 0.8f, rad * 0.09f))
        path.rewind()
        var a = 0f
        var rr = rad * 0.9f
        path.moveTo(x + rr, y)
        while (rr > rad * 0.08f) {
            a += 0.3f
            rr *= 0.955f
            path.lineTo(x + cos(a) * rr, y + sin(a) * rr)
        }
        c.drawPath(path, s)
    }

    private fun crabTop(f: Fish, c: Canvas, p: Paint, s: Paint, L: Float, d: Float, am: Float, ow: Float, oc: Int) {
        val lk = f.look
        val v = f.species.variant
        val spider = v == 3
        val hermit = v == 2
        val legLen = if (spider) 1.7f else 1f
        val bw = if (spider) 0.36f else 0.6f
        val bh = if (spider) 0.36f else 0.42f
        // legs: four on each side, stepping in turn
        s.strokeCap = Paint.Cap.ROUND
        line(s, lk.fin, am, max(d, L * (if (spider) 0.025f else 0.045f)))
        val legs = if (hermit) 3 else 4
        for (side in floatArrayOf(-1f, 1f)) {
            for (i in 0 until legs) {
                val step = sin(f.phase * 1.6f + i * 1.7f + (if (side > 0) PI.toFloat() else 0f))
                val by = -L * 0.08f + i * L * 0.1f
                val bx = side * L * bw * 0.42f
                val kx = side * L * (bw * 0.5f + 0.18f * legLen)
                val ky = by - L * 0.06f + step * L * 0.03f
                val fx = side * L * (bw * 0.5f + 0.34f * legLen)
                val fy = by + L * 0.1f + step * L * 0.05f
                c.drawLine(bx, by, kx, ky, s)
                c.drawLine(kx, ky, fx, fy, s)
            }
        }
        if (hermit) {
            fill(c, p, lk.body, am) { c.drawOval(-L * 0.2f, -L * 0.3f, L * 0.2f, L * 0.02f, p) }
            shell(c, p, s, 0f, L * 0.16f, L * 0.3f, lk, am, d)
        } else {
            fill(c, p, lk.body, am) { c.drawOval(-L * bw / 2f, -L * bh / 2f, L * bw / 2f, L * bh / 2f, p) }
            if (!plain) fill(c, p, lk.mark, am * 0.45f) { c.drawOval(-L * bw * 0.3f, -L * bh * 0.28f, L * bw * 0.3f, L * bh * 0.12f, p) }
            if (ow > 0f) { line(s, oc, am, ow); c.drawOval(-L * bw / 2f, -L * bh / 2f, L * bw / 2f, L * bh / 2f, s) }
        }
        // claws in front, opening and closing
        val open = 0.35f + 0.3f * sin(f.time * 2.2f + f.seed % 5)
        for (side in floatArrayOf(-1f, 1f)) {
            val ax = side * L * 0.12f
            val ay = -L * bh * 0.45f
            val cx = side * L * (if (spider) 0.2f else 0.24f)
            val cy = -L * (bh * 0.5f + 0.2f)
            line(s, lk.fin, am, max(d, L * 0.05f))
            c.drawLine(ax, ay, cx, cy, s)
            val cr = L * (if (spider) 0.05f else 0.085f) * (if (f.species.variant == 1) 1.15f else 1f)
            fill(c, p, if (f.species.variant == 1) lk.mark else lk.body, am) { c.drawOval(cx - cr, cy - cr * 1.3f, cx + cr, cy + cr * 0.6f, p) }
            line(s, if (f.species.variant == 1) lk.mark else lk.body, am, max(d, cr * 0.5f))
            c.drawLine(cx - side * cr * 0.3f, cy - cr, cx - side * cr * (0.3f + open), cy - cr * 2.1f, s)
            c.drawLine(cx + side * cr * 0.4f, cy - cr, cx + side * cr * 0.2f, cy - cr * 2.2f, s)
        }
        // eyes on stalks
        fill(c, p, lk.mark2, am) { c.drawCircle(-L * 0.06f, -L * bh * 0.55f, L * 0.03f, p); c.drawCircle(L * 0.06f, -L * bh * 0.55f, L * 0.03f, p) }
    }

    private fun shrimpTop(f: Fish, c: Canvas, p: Paint, s: Paint, L: Float, d: Float, am: Float, ow: Float, oc: Int) {
        val lk = f.look
        val lobster = f.species.variant == 1
        // segments along the body, the tail fan at the end
        fill(c, p, lk.body, am) {
            for (k in 0..7) {
                val t = k / 8f * 0.86f
                c.drawCircle(f.pointX(t, 0f), f.pointY(t, 0f), L * (if (lobster) 0.085f else 0.07f) * (1f - t * 0.45f), p)
            }
        }
        fill(c, p, lk.fin, am) {
            for (side in floatArrayOf(-1f, 0f, 1f)) c.drawCircle(f.pointX(0.95f, side * 1.6f), f.pointY(0.95f, side * 1.6f), L * 0.05f, p)
        }
        if (!lobster && !plain) fill(c, p, lk.mark, am * 0.5f) { for (k in 1..6) c.drawCircle(f.pointX(k * 0.12f, 0.3f), f.pointY(k * 0.12f, 0.3f), L * 0.015f, p) }
        // long antennae waving in front
        val hx = f.pointX(0f, 0f); val hy = f.pointY(0f, 0f)
        val fx = hx - f.pointX(0.1f, 0f); val fy = hy - f.pointY(0.1f, 0f)
        val fl = max(0.01f, kotlin.math.hypot(fx, fy))
        val ux = fx / fl; val uy = fy / fl
        line(s, lk.fin, am, max(d * 0.7f, L * 0.012f))
        for (side in floatArrayOf(-1f, 1f)) {
            val w = sin(f.phase * 0.7f + side) * 0.35f
            val ex = hx + (ux * cos(side * 0.5f + w) - uy * sin(side * 0.5f + w)) * L * 0.9f
            val ey = hy + (uy * cos(side * 0.5f + w) + ux * sin(side * 0.5f + w)) * L * 0.9f
            c.drawLine(hx, hy, ex, ey, s)
        }
        if (lobster) {
            for (side in floatArrayOf(-1f, 1f)) {
                val nx = -uy * side; val ny = ux * side
                val ax = hx + nx * L * 0.08f; val ay = hy + ny * L * 0.08f
                val bx = hx + ux * L * 0.22f + nx * L * 0.2f; val by = hy + uy * L * 0.22f + ny * L * 0.2f
                line(s, lk.body, am, max(d, L * 0.045f))
                c.drawLine(ax, ay, bx, by, s)
                fill(c, p, lk.body, am) { c.drawCircle(bx + ux * L * 0.08f, by + uy * L * 0.08f, L * 0.08f, p) }
            }
        } else {
            line(s, lk.fin, am, max(d * 0.6f, L * 0.01f))
            for (k in 1..4) for (side in floatArrayOf(-1f, 1f)) {
                val t = k * 0.1f
                c.drawLine(f.pointX(t, side * 0.6f), f.pointY(t, side * 0.6f), f.pointX(t + 0.04f, side * 2.2f), f.pointY(t + 0.04f, side * 2.2f), s)
            }
        }
        fill(c, p, 0xFF141414.toInt(), am) { c.drawCircle(f.pointX(0.04f, 0.9f), f.pointY(0.04f, 0.9f), L * 0.022f, p); c.drawCircle(f.pointX(0.04f, -0.9f), f.pointY(0.04f, -0.9f), L * 0.022f, p) }
        if (ow > 0f) { line(s, oc, am * 0.7f, ow); for (k in 0..7) { val t = k / 8f * 0.86f; c.drawCircle(f.pointX(t, 0f), f.pointY(t, 0f), L * 0.07f * (1f - t * 0.45f), s) } }
    }

    /** seahorse silhouette, nose to +x, standing up (-y) */
    fun seahorse(c: Canvas, p: Paint, s: Paint, L: Float, d: Float, lk: FishLook, am: Float, ph: Float, ow: Float, oc: Int) {
        path.rewind()
        path.moveTo(L * 0.42f, -L * 0.36f) // snout tip
        path.lineTo(L * 0.18f, -L * 0.38f)
        path.cubicTo(L * 0.1f, -L * 0.52f, -L * 0.12f, -L * 0.5f, -L * 0.08f, -L * 0.3f) // head, back of head
        path.cubicTo(-L * 0.2f, -L * 0.12f, -L * 0.22f, L * 0.12f, -L * 0.06f, L * 0.22f) // back
        path.cubicTo(L * 0.06f, L * 0.32f, -L * 0.02f, L * 0.48f, -L * 0.12f, L * 0.46f) // tail
        path.cubicTo(-L * 0.22f, L * 0.44f, -L * 0.2f, L * 0.36f, -L * 0.12f, L * 0.36f)
        path.cubicTo(-L * 0.06f, L * 0.36f, -L * 0.06f, L * 0.42f, -L * 0.1f, L * 0.41f)
        path.cubicTo(-L * 0.02f, L * 0.42f, L * 0.04f, L * 0.3f, -L * 0.0f, L * 0.24f)
        path.cubicTo(L * 0.14f, L * 0.12f, L * 0.12f, -L * 0.14f, L * 0.06f, -L * 0.26f) // belly
        path.lineTo(L * 0.18f, -L * 0.3f)
        path.close()
        fill(c, p, lk.body, am) { c.drawPath(path, p) }
        // fluttering back fin
        fill(c, p, lk.fin, am) {
            val fl = 0.06f + 0.03f * sin(ph * 3f)
            c.drawOval(-L * (0.18f + fl), -L * 0.08f, -L * 0.12f, L * 0.08f, p)
        }
        line(s, lk.mark, am, max(d * 0.7f, L * 0.015f))
        if (!plain) for (k in 0..5) c.drawLine(-L * 0.12f + k * L * 0.01f, -L * 0.2f + k * L * 0.08f, L * 0.06f, -L * 0.18f + k * L * 0.08f, s)
        fill(c, p, 0xFF141414.toInt(), am) { c.drawCircle(L * 0.06f, -L * 0.4f, L * 0.025f, p) }
        if (ow > 0f) { line(s, oc, am, ow); c.drawPath(path, s) }
    }

    /** the jellyfish kinds from above: moon (4 rings), box (square bell), lion's mane (long hair) */
    fun jellyTop(f: Fish, c: Canvas, p: Paint, s: Paint, pond: Pond, am: Float) {
        val lk = f.look
        val L = f.length
        val d = pond.density
        plain = pond.settings.minimal || pond.pix
        thin = pond.thick(0f)
        val rad = L * f.species.width * (1f + 0.14f * sin(f.phase))
        val bx = f.x
        val by = f.y
        // the tentacles hang below the bell and trail behind it while it drifts (the bell itself doesn't turn)
        val drift = (f.speed / max(1f, L * 0.4f)).coerceIn(0f, 1f)
        val trX = -cos(f.heading) * rad * 0.7f * drift
        val trY = -sin(f.heading) * rad * 0.7f * drift
        when (f.species.variant) {
            1 -> { // moon jelly
                line(s, lk.fin, am, max(d * 0.6f, L * 0.01f))
                if (!plain) for (k in 0 until 24) { val a = k * PI.toFloat() / 12f; c.drawLine(bx + cos(a) * rad, by + sin(a) * rad, bx + cos(a) * rad * (1.1f + 0.05f * sin(f.phase + k)), by + sin(a) * rad * (1.1f + 0.05f * sin(f.phase + k)), s) }
                fill(c, p, lk.body, am) { c.drawCircle(bx, by, rad, p) }
                line(s, lk.mark, am, max(d, rad * 0.08f))
                for (k in 0 until 4) { val a = k * PI.toFloat() / 2f + f.time * 0.05f; c.drawCircle(bx + cos(a) * rad * 0.3f, by + sin(a) * rad * 0.3f, rad * 0.18f, s) }
            }
            2 -> { // box jelly
                line(s, lk.fin, am, max(d * 0.6f, L * 0.012f))
                for (k in 0 until 4) {
                    val a = k * PI.toFloat() / 2f + PI.toFloat() / 4f
                    var px = bx + cos(a) * rad; var py = by + sin(a) * rad
                    for (j in 1..6) {
                        val w = sin(f.phase * 0.7f - j * 0.8f + k) * rad * 0.25f
                        val nx = px + cos(a) * rad * 0.22f - sin(a) * w * 0.3f + trX * 0.3f
                        val ny = py + sin(a) * rad * 0.22f + cos(a) * w * 0.3f + trY * 0.3f
                        c.drawLine(px, py, nx, ny, s); px = nx; py = ny
                    }
                }
                fill(c, p, lk.body, am) { r.set(bx - rad, by - rad, bx + rad, by + rad); c.drawRoundRect(r, rad * 0.35f, rad * 0.35f, p) }
                line(s, lk.mark, am, max(d * 0.7f, rad * 0.05f))
                if (!plain) c.drawRoundRect(r, rad * 0.35f, rad * 0.35f, s)
            }
            else -> { // lion's mane
                line(s, lk.fin, am, max(d * 0.5f, L * 0.008f))
                for (k in 0 until 40) {
                    val a = k * PI.toFloat() / 20f
                    val len = rad * (1.6f + 0.6f * sin(k * 1.7f)) + sin(f.phase * 0.6f + k) * rad * 0.2f
                    c.drawLine(bx + cos(a) * rad * 0.5f, by + sin(a) * rad * 0.5f, bx + cos(a + 0.15f * sin(f.phase + k)) * len + trX * 1.4f, by + sin(a + 0.15f * sin(f.phase + k)) * len + trY * 1.4f, s)
                }
                fill(c, p, lk.body, am) {
                    for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; c.drawCircle(bx + cos(a) * rad * 0.55f, by + sin(a) * rad * 0.55f, rad * 0.5f, p) }
                }
                fill(c, p, lk.mark, am * 0.7f) { c.drawCircle(bx, by, rad * 0.4f, p) }
            }
        }
    }
}
