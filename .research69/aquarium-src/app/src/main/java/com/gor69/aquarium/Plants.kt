package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class PlantType(val label: String, val weight: Float, val scale: Float) {
    LILY("Lily pads", 3f, 1f),
    LOTUS("Lotus", 1.5f, 1.1f),
    DUCKWEED("Duckweed", 2f, 0.8f),
    LETTUCE("Water lettuce", 1.2f, 0.7f),
    CLOVER("Water clover", 1f, 0.6f),
    REEDS("Reeds", 1f, 0.9f),
    PETALS("Petals", 1f, 0.18f),
}

/**
 * A floating plant (seen from above). It is drawn once into a Picture and re-drawn only when it
 * grows, a lotus opens or closes, or a setting changes, so it costs almost nothing per frame.
 * Plants grow in real time from when they appeared (see growth speed).
 */
class Plant(
    val type: PlantType,
    /** position inside the pond area, 0..1 */
    var rx: Float,
    var ry: Float,
    val sizeRand: Float,
    val seed: Int,
    val born: Long,
) {
    private val rnd = Random(seed)
    private val rot = rnd.nextFloat() * 360f
    private val swayPhase = rnd.nextFloat() * 10f
    private val green = GREENS[rnd.nextInt(GREENS.size)]
    private val flowerCol = FLOWERS[rnd.nextInt(FLOWERS.size)]
    private var picture: Picture? = null
    private var shadowPic: Picture? = null
    private var picKey = ""
    var radius = 0f
        private set
    var x = 0f
        private set
    var y = 0f
        private set
    private var spin = rnd.nextFloat() * 360f
    private val driftA = rnd.nextFloat() * 2f * PI.toFloat()

    /** 0.15..1: how grown it is */
    fun growth(now: Long, speed: Int): Float {
        val full = when (speed) {
            0 -> return 1f
            1 -> 3L * 24 * 3600_000 // slow: 3 days
            2 -> 12L * 3600_000 // normal: 12 hours
            else -> 20L * 60_000 // fast: 20 minutes
        }
        val g = ((now - born).toFloat() / full).coerceIn(0f, 1f)
        return 0.15f + 0.85f * (1f - (1f - g) * (1f - g))
    }

    /** lotus opens in the day, closes at night */
    private fun bloom(hour: Float): Float {
        val d = when {
            hour < 5.5f || hour > 20f -> 0f
            hour < 8f -> (hour - 5.5f) / 2.5f
            hour > 17.5f -> (20f - hour) / 2.5f
            else -> 1f
        }
        return 0.25f + 0.75f * d
    }

    fun update(dt: Float, pond: Pond) {
        val g = growth(pond.now, pond.settings.growth)
        radius = pond.plantBase * type.scale * sizeRand * pond.settings.plantSize * g
        if (type == PlantType.PETALS) {
            // petals drift slowly across the water and come back from the other side
            rx += cos(driftA) * dt * 0.006f
            ry += sin(driftA) * dt * 0.004f + dt * 0.002f
            if (rx < -0.05f) rx = 1.05f else if (rx > 1.05f) rx = -0.05f
            if (ry < -0.05f) ry = 1.05f else if (ry > 1.05f) ry = -0.05f
            spin += dt * 8f
        }
        x = pond.left + rx * pond.width
        y = pond.top + ry * pond.height
    }

    fun draw(c: Canvas, pond: Pond, shadow: Boolean) {
        if (radius < 1f) return
        val bl = if (type == PlantType.LOTUS) (bloom(pond.hour) * 20).toInt() else 0
        val key = "${(radius * 2).toInt()}|$bl|${pond.settings.plantOutline}|${pond.pixel}"
        if (key != picKey) {
            picKey = key
            picture = record(pond, false, bl / 20f)
            shadowPic = record(pond, true, bl / 20f)
        }
        val pic = (if (shadow) shadowPic else picture) ?: return
        val pad = radius * 1.6f
        val sway = sin(pond.time * 0.4f + swayPhase) * 2.5f
        c.save()
        c.translate(x, y)
        c.rotate(rot + sway + if (type == PlantType.PETALS) spin else 0f)
        c.translate(-pad, -pad)
        c.drawPicture(pic)
        c.restore()
    }

    private fun record(pond: Pond, shadow: Boolean, bloom: Float): Picture {
        val pad = radius * 1.6f
        val pic = Picture()
        val c = pic.beginRecording((pad * 2).toInt() + 2, (pad * 2).toInt() + 2)
        c.translate(pad, pad)
        val p = Paint(if (pond.pixel) 0 else Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val s = Paint(if (pond.pixel) 0 else Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        if (shadow) { p.color = Color.BLACK; s.color = Color.BLACK }
        val r = radius
        val rr = Random(seed)
        val ow = pond.settings.plantOutline * pond.density
        val d = pond.density
        when (type) {
            PlantType.LILY -> lily(c, p, s, r, rr, shadow, ow, d)
            PlantType.LOTUS -> {
                lily(c, p, s, r, rr, shadow, ow, d)
                flower(c, p, s, r * 0.55f, r * 0.12f, -r * 0.1f, bloom, shadow, ow)
            }
            PlantType.DUCKWEED -> {
                val count = (12 + 40 * (r / (pond.plantBase * type.scale))).toInt().coerceAtMost(60)
                for (i in 0 until count) {
                    val a = rr.nextFloat() * 6.283f
                    val dist = r * kotlin.math.sqrt(rr.nextFloat())
                    val lr = r * (0.07f + rr.nextFloat() * 0.05f)
                    val px = cos(a) * dist
                    val py = sin(a) * dist
                    if (!shadow) p.color = Palettes.mix(0xFF8FD14F.toInt(), 0xFF5DAA2E.toInt(), rr.nextFloat())
                    c.drawOval(RectF(px - lr, py - lr * 0.8f, px + lr, py + lr * 0.8f), p)
                    if (!shadow) {
                        p.color = 0x55FFFFFF
                        c.drawCircle(px - lr * 0.3f, py - lr * 0.3f, lr * 0.3f, p)
                    }
                    if (ow > 0f && !shadow) { s.color = 0xFF2F5A1A.toInt(); s.strokeWidth = ow * 0.6f; c.drawOval(RectF(px - lr, py - lr * 0.8f, px + lr, py + lr * 0.8f), s) }
                }
            }
            PlantType.LETTUCE -> {
                val leaves = 7 + rr.nextInt(3)
                for (i in 0 until leaves) {
                    val a = i * 360f / leaves + rr.nextFloat() * 10f
                    c.save()
                    c.rotate(a)
                    val path = Path()
                    path.moveTo(0f, 0f)
                    path.cubicTo(r * 0.25f, -r * 0.45f, r * 0.95f, -r * 0.4f, r * 0.95f, 0f)
                    path.cubicTo(r * 0.95f, r * 0.4f, r * 0.25f, r * 0.45f, 0f, 0f)
                    if (!shadow) p.color = Palettes.mix(0xFFB5D98A.toInt(), 0xFF8CBF5A.toInt(), rr.nextFloat())
                    c.drawPath(path, p)
                    if (!shadow) {
                        s.color = 0x55FFFFFF; s.strokeWidth = max(0.6f, d * 0.6f)
                        for (k in 1..3) c.drawLine(r * 0.1f, 0f, r * 0.85f, (k - 2) * r * 0.18f, s)
                        if (ow > 0f) { s.color = 0xFF3D6A22.toInt(); s.strokeWidth = ow; c.drawPath(path, s) }
                    }
                    c.restore()
                }
                if (!shadow) { p.color = 0xFF6E9E45.toInt(); c.drawCircle(0f, 0f, r * 0.12f, p) }
            }
            PlantType.CLOVER -> {
                val count = 4 + rr.nextInt(4)
                for (i in 0 until count) {
                    val px = (rr.nextFloat() - 0.5f) * r * 1.5f
                    val py = (rr.nextFloat() - 0.5f) * r * 1.5f
                    val lr = r * (0.18f + rr.nextFloat() * 0.08f)
                    if (!shadow) p.color = Palettes.mix(0xFF6CB33F.toInt(), 0xFF3F8A2A.toInt(), rr.nextFloat())
                    val ang = rr.nextFloat() * 90f
                    for (k in 0..3) {
                        val a = Math.toRadians((ang + k * 90).toDouble())
                        val lx = px + cos(a).toFloat() * lr * 0.55f
                        val ly = py + sin(a).toFloat() * lr * 0.55f
                        c.drawCircle(lx, ly, lr * 0.55f, p)
                        if (ow > 0f && !shadow) { s.color = 0xFF24521A.toInt(); s.strokeWidth = ow * 0.7f; c.drawCircle(lx, ly, lr * 0.55f, s) }
                    }
                }
            }
            PlantType.REEDS -> {
                val blades = 16 + rr.nextInt(10)
                s.strokeWidth = max(1.2f, d * 1.6f)
                for (i in 0 until blades) {
                    val a = rr.nextFloat() * 6.283f
                    val len = r * (0.5f + rr.nextFloat() * 0.6f)
                    val bend = (rr.nextFloat() - 0.5f) * 0.6f
                    if (!shadow) s.color = Palettes.mix(0xFF4E7A2E.toInt(), 0xFF8DB35A.toInt(), rr.nextFloat())
                    val path = Path()
                    path.moveTo(0f, 0f)
                    path.quadTo(cos(a) * len * 0.5f - sin(a) * len * bend, sin(a) * len * 0.5f + cos(a) * len * bend, cos(a + bend) * len, sin(a + bend) * len)
                    c.drawPath(path, s)
                }
                if (!shadow) { p.color = 0xFF3A5A22.toInt(); c.drawCircle(0f, 0f, r * 0.1f, p) }
            }
            PlantType.PETALS -> {
                val path = Path()
                path.moveTo(0f, -r)
                path.cubicTo(r * 0.9f, -r * 0.6f, r * 0.7f, r * 0.8f, 0f, r)
                path.cubicTo(-r * 0.7f, r * 0.8f, -r * 0.9f, -r * 0.6f, 0f, -r)
                if (!shadow) p.color = 0xFFF7C6D4.toInt()
                c.drawPath(path, p)
                if (!shadow) { p.color = 0x66FFFFFF; c.drawCircle(-r * 0.2f, -r * 0.2f, r * 0.3f, p) }
                if (ow > 0f && !shadow) { s.color = 0xFFC27A90.toInt(); s.strokeWidth = ow; c.drawPath(path, s) }
            }
        }
        pic.endRecording()
        return pic
    }

    /** round leaf with a notch, veins and a darker rim */
    private fun lily(c: Canvas, p: Paint, s: Paint, r: Float, rr: Random, shadow: Boolean, ow: Float, d: Float) {
        val notch = 34f
        val start = rr.nextFloat() * 360f
        val path = Path()
        path.moveTo(0f, 0f)
        path.arcTo(RectF(-r, -r, r, r), start + notch / 2f, 360f - notch)
        path.close()
        if (!shadow) p.color = green
        c.drawPath(path, p)
        if (shadow) return
        // lighter middle, darker rim
        p.color = Palettes.mix(green, Color.WHITE, 0.12f)
        c.drawCircle(r * -0.08f, r * -0.08f, r * 0.55f, p)
        s.color = Palettes.mix(green, Color.BLACK, 0.3f)
        s.strokeWidth = max(1f, r * 0.05f)
        c.drawArc(RectF(-r * 0.96f, -r * 0.96f, r * 0.96f, r * 0.96f), start + notch / 2f, 360f - notch, false, s)
        // veins
        s.color = Palettes.mix(green, Color.WHITE, 0.25f)
        s.strokeWidth = max(0.6f, d * 0.7f)
        var a = start + notch / 2f + 22f
        while (a < start + 360f - notch / 2f - 10f) {
            val rad = Math.toRadians(a.toDouble())
            c.drawLine(0f, 0f, cos(rad).toFloat() * r * 0.88f, sin(rad).toFloat() * r * 0.88f, s)
            a += 30f
        }
        p.color = 0x22FFFFFF
        c.drawCircle(-r * 0.3f, -r * 0.35f, r * 0.25f, p)
        if (ow > 0f) {
            s.color = Palettes.mix(green, Color.BLACK, 0.6f)
            s.strokeWidth = ow
            c.drawPath(path, s)
        }
    }

    /** lotus flower: two rings of petals that open in the day */
    private fun flower(c: Canvas, p: Paint, s: Paint, size: Float, ox: Float, oy: Float, bloom: Float, shadow: Boolean, ow: Float) {
        c.save()
        c.translate(ox, oy)
        val petal = Path()
        for (ring in 0..1) {
            val count = if (ring == 0) 8 else 6
            val len = size * (if (ring == 0) 1f else 0.7f) * (0.55f + 0.45f * bloom)
            val wid = len * (0.32f + 0.12f * bloom)
            val col = if (ring == 0) flowerCol else Palettes.mix(flowerCol, Color.WHITE, 0.45f)
            for (i in 0 until count) {
                c.save()
                c.rotate(i * 360f / count + ring * 22f)
                petal.rewind()
                petal.moveTo(0f, 0f)
                petal.cubicTo(wid, -len * 0.3f, wid * 0.8f, -len * 0.85f, 0f, -len)
                petal.cubicTo(-wid * 0.8f, -len * 0.85f, -wid, -len * 0.3f, 0f, 0f)
                if (!shadow) p.color = col
                c.drawPath(petal, p)
                if (!shadow) {
                    p.color = Palettes.mix(col, 0xFFB0306A.toInt(), 0.35f)
                    c.drawCircle(0f, -len * 0.86f, wid * 0.22f, p)
                    if (ow > 0f) { s.color = Palettes.mix(col, Color.BLACK, 0.55f); s.strokeWidth = ow * 0.8f; c.drawPath(petal, s) }
                }
                c.restore()
            }
        }
        if (!shadow) {
            p.color = 0xFFF2C94C.toInt()
            c.drawCircle(0f, 0f, size * 0.18f, p)
            p.color = 0xFFC9962C.toInt()
            for (i in 0..5) {
                val a = i * 1.047f
                c.drawCircle(cos(a) * size * 0.09f, sin(a) * size * 0.09f, size * 0.025f, p)
            }
        }
        c.restore()
    }

    companion object {
        private val GREENS = intArrayOf(0xFF2F7A3B.toInt(), 0xFF3C8C42.toInt(), 0xFF2A6B45.toInt(), 0xFF4A9A4A.toInt(), 0xFF35764A.toInt())
        private val FLOWERS = intArrayOf(0xFFF28DB2.toInt(), 0xFFF6B0C8.toInt(), 0xFFFFFFFF.toInt(), 0xFFF7D4E2.toInt())

        @Suppress("unused")
        private fun near(a: Float, b: Float) = abs(a - b) < 0.01f + min(a, b) * 0f
    }
}
