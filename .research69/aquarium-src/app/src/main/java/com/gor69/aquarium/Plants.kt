package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Plant types, drawn from bottom to top by [layer]:
 * duckweed (slides under everything) → lily pads (flat on the water) → petals → clover / lettuce
 * (sit a bit higher) → reeds (stand tall) → lotus leaves (held above the water) → lotus flowers.
 * [floating] plants are free in the water; the others are rooted in the bottom.
 */
enum class PlantType(val label: String, val weight: Float, val scale: Float, val layer: Int, val floating: Boolean) {
    LILY("Lily pads", 3f, 1f, 1, false),
    LOTUS("Lotus", 1.5f, 1.1f, 5, false),
    DUCKWEED("Duckweed", 2f, 0.8f, 0, true),
    LETTUCE("Water lettuce", 1.2f, 0.7f, 3, true),
    CLOVER("Water clover", 1f, 0.6f, 3, false),
    REEDS("Reeds", 1f, 0.9f, 4, false),
    PETALS("Petals", 1f, 0.18f, 2, true),
}

/** Things on the pond floor, drawn under the fish. */
enum class DecorType(val label: String, val weight: Float, val scale: Float) {
    ROCK("Rocks", 3f, 1f),
    MOSS("Moss rocks", 2f, 1f),
    PEBBLES("Pebbles", 2f, 0.7f),
    CORAL("Coral", 1.2f, 0.9f),
    SHELL("Shells", 1.5f, 0.45f),
    STARFISH("Starfish", 1f, 0.5f),
    ANEMONE("Anemone", 1f, 0.6f),
    URCHIN("Sea urchin", 0.8f, 0.4f),
}

private const val TAUF = (2 * PI).toFloat()

/**
 * A floating plant (seen from above). It is drawn once into a Picture and re-drawn only when it
 * grows, a lotus opens or closes, or a setting changes, so it costs almost nothing per frame.
 * Plants grow in real time from when they appeared, drift around slowly and get pushed by touches.
 */
class Plant(
    val type: PlantType,
    /** where it lives inside the area (0..1 values, turned into a spot by the pond) */
    val u: Float,
    val v: Float,
    /** < 0.75 = likes the edges of the pond */
    val edge: Float,
    val side: Float,
    val sizeRand: Float,
    val seed: Int,
    val born: Long,
) {
    private val rnd = Random(seed)
    private val rot = rnd.nextFloat() * 360f
    private val swayPhase = rnd.nextFloat() * 10f
    private val green = GREENS[rnd.nextInt(GREENS.size)]
    private val flowerCol = FLOWERS[rnd.nextInt(FLOWERS.size)]
    private val randomRoam = rnd.nextBoolean()
    private var picture: Picture? = null
    private var shadowPic: Picture? = null
    private var flowerPic: Picture? = null
    private var flowerShadow: Picture? = null
    private var picKey = ""
    var radius = 0f
        private set
    var x = 0f
    var y = 0f
    /** home spot (rooted plants stay near it) */
    var ax = 0f
    var ay = 0f
    var vx = 0f
    var vy = 0f
    var placed = false
    private var spin = rnd.nextFloat() * 360f
    private var wander = rnd.nextFloat() * TAUF
    private val noise = rnd.nextFloat() * 50f

    fun roams(style: Int) = when (style) {
        1 -> false
        2 -> true
        3 -> randomRoam
        else -> type.floating
    }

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
        val s = pond.settings
        val g = growth(pond.now, s.growth)
        radius = pond.plantBase * type.scale * sizeRand * s.plantSize * g
        val drift = s.plantDrift / 10f
        val d = pond.density
        if (roams(s.driftStyle)) {
            // floats around on the water, turning slowly
            wander += sin(pond.time * 0.11f + noise) * dt * 0.5f
            val sp = drift * d * (if (type == PlantType.PETALS) 9f else 5f)
            vx += (cos(wander) * sp - vx) * min(1f, 0.35f * dt)
            vy += (sin(wander) * sp - vy) * min(1f, 0.35f * dt)
            spin += dt * (if (type == PlantType.PETALS) 8f else 1.2f) * (0.3f + drift)
        } else {
            // rooted: moves a little around its home spot, comes back after a push
            val reach = radius * 0.35f * drift
            val hx = ax + sin(pond.time * 0.05f * (0.5f + drift) + noise) * reach
            val hy = ay + cos(pond.time * 0.04f * (0.5f + drift) + noise * 1.3f) * reach
            vx += (hx - x) * 1.2f * dt
            vy += (hy - y) * 1.2f * dt
            vx *= 1f - min(1f, 1.6f * dt)
            vy *= 1f - min(1f, 1.6f * dt)
        }
        x += vx * dt
        y += vy * dt
    }

    /** pushed away by a finger at (px, py) */
    fun push(px: Float, py: Float, power: Int, density: Float) {
        val reach = radius + density * (30f + 8f * power)
        val dx = x - px
        val dy = y - py
        val dist = max(1f, hypot(dx, dy))
        if (dist > reach) return
        val f = (1f - dist / reach) * density * (12f + 14f * power)
        vx += dx / dist * f
        vy += dy / dist * f
    }

    /** part 0 = the plant (lotus: its leaf), part 1 = the lotus flower */
    fun draw(c: Canvas, pond: Pond, shadow: Boolean, part: Int = 0) {
        if (radius < 1f) return
        if (part == 1 && type != PlantType.LOTUS) return
        val st = pond.settings
        val bl = if (type == PlantType.LOTUS) (bloom(pond.hour) * 20).toInt() else 0
        val key = "${(radius * 2).toInt()}|$bl|${st.plantOutline}|${st.plantOutlineColor}|${pond.pixel}|${pond.art}"
        if (key != picKey) {
            picKey = key
            picture = record(pond, false, bl / 20f, 0)
            shadowPic = record(pond, true, bl / 20f, 0)
            if (type == PlantType.LOTUS) {
                flowerPic = record(pond, false, bl / 20f, 1)
                flowerShadow = record(pond, true, bl / 20f, 1)
            }
        }
        val pic = (if (part == 1) { if (shadow) flowerShadow else flowerPic } else { if (shadow) shadowPic else picture }) ?: return
        val pad = radius * 1.6f
        val sway = sin(pond.time * 0.4f + swayPhase) * 2.5f
        c.save()
        c.translate(x, y)
        c.rotate(rot + sway + spin * (if (type == PlantType.PETALS || type.floating) 1f else 0f))
        c.translate(-pad, -pad)
        c.drawPicture(pic)
        c.restore()
    }

    private fun record(pond: Pond, shadow: Boolean, bloom: Float, part: Int): Picture {
        val pad = radius * 1.6f
        val pic = Picture()
        val c = pic.beginRecording((pad * 2).toInt() + 2, (pad * 2).toInt() + 2)
        c.translate(pad, pad)
        val aa = !pond.art
        val p = Paint(if (aa) Paint.ANTI_ALIAS_FLAG else 0).apply { style = Paint.Style.FILL }
        val s = Paint(if (aa) Paint.ANTI_ALIAS_FLAG else 0).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        if (shadow) { p.color = Color.BLACK; s.color = Color.BLACK }
        val r = radius
        val rr = Random(seed)
        val st = pond.settings
        var ow = st.plantOutline * pond.density
        if (pond.art) ow = max(ow, pond.artPx)
        val oc = st.plantOutlineColor
        fun oCol(auto: Int) = if (oc != 0) oc else if (pond.art) Palettes.mix(auto, Color.BLACK, 0.35f) else auto
        val d = pond.density
        if (part == 1) {
            flower(c, p, s, r * 0.55f, r * 0.42f, -r * 0.3f, bloom, shadow, ow, ::oCol)
            pic.endRecording()
            return pic
        }
        when (type) {
            PlantType.LILY -> lily(c, p, s, r, rr, shadow, ow, d, pond.art, ::oCol)
            PlantType.LOTUS -> lotusLeaf(c, p, s, r, rr, shadow, ow, d, pond.art, ::oCol)
            PlantType.DUCKWEED -> {
                val count = (12 + 40 * (r / (pond.plantBase * type.scale))).toInt().coerceAtMost(60)
                for (i in 0 until count) {
                    val a = rr.nextFloat() * TAUF
                    val dist = r * sqrt(rr.nextFloat())
                    val lr = r * (0.07f + rr.nextFloat() * 0.05f)
                    val px = cos(a) * dist
                    val py = sin(a) * dist
                    if (!shadow) p.color = Palettes.mix(0xFF8FD14F.toInt(), 0xFF5DAA2E.toInt(), rr.nextFloat())
                    c.drawOval(RectF(px - lr, py - lr * 0.8f, px + lr, py + lr * 0.8f), p)
                    if (!shadow && !pond.art) {
                        p.color = 0x55FFFFFF
                        c.drawCircle(px - lr * 0.3f, py - lr * 0.3f, lr * 0.3f, p)
                    }
                    if (ow > 0f && !shadow) { s.color = oCol(0xFF2F5A1A.toInt()); s.strokeWidth = ow * 0.6f; c.drawOval(RectF(px - lr, py - lr * 0.8f, px + lr, py + lr * 0.8f), s) }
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
                        if (!pond.art) {
                            s.color = 0x55FFFFFF; s.strokeWidth = max(0.6f, d * 0.6f)
                            for (k in 1..3) c.drawLine(r * 0.1f, 0f, r * 0.85f, (k - 2) * r * 0.18f, s)
                        }
                        if (ow > 0f) { s.color = oCol(0xFF3D6A22.toInt()); s.strokeWidth = ow; c.drawPath(path, s) }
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
                        if (ow > 0f && !shadow) { s.color = oCol(0xFF24521A.toInt()); s.strokeWidth = ow * 0.7f; c.drawCircle(lx, ly, lr * 0.55f, s) }
                    }
                }
            }
            PlantType.REEDS -> {
                val blades = 16 + rr.nextInt(10)
                s.strokeWidth = max(1.2f, d * 1.6f)
                for (i in 0 until blades) {
                    val a = rr.nextFloat() * TAUF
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
                if (!shadow && !pond.art) { p.color = 0x66FFFFFF; c.drawCircle(-r * 0.2f, -r * 0.2f, r * 0.3f, p) }
                if (ow > 0f && !shadow) { s.color = oCol(0xFFC27A90.toInt()); s.strokeWidth = ow; c.drawPath(path, s) }
            }
        }
        pic.endRecording()
        return pic
    }

    /** water lily pad: round leaf with a notch, flat on the water */
    private fun lily(c: Canvas, p: Paint, s: Paint, r: Float, rr: Random, shadow: Boolean, ow: Float, d: Float, art: Boolean, oCol: (Int) -> Int) {
        val notch = 34f
        val start = rr.nextFloat() * 360f
        val path = Path()
        path.moveTo(0f, 0f)
        path.arcTo(RectF(-r, -r, r, r), start + notch / 2f, 360f - notch)
        path.close()
        if (!shadow) p.color = green
        c.drawPath(path, p)
        if (shadow) return
        p.color = Palettes.mix(green, Color.WHITE, 0.12f)
        c.drawCircle(r * -0.08f, r * -0.08f, r * 0.55f, p)
        s.color = Palettes.mix(green, Color.BLACK, 0.3f)
        s.strokeWidth = max(1f, r * 0.05f)
        c.drawArc(RectF(-r * 0.96f, -r * 0.96f, r * 0.96f, r * 0.96f), start + notch / 2f, 360f - notch, false, s)
        if (!art) {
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
        }
        if (ow > 0f) {
            s.color = oCol(Palettes.mix(green, Color.BLACK, 0.6f))
            s.strokeWidth = ow
            c.drawPath(path, s)
        }
    }

    /** lotus leaf: round, no notch, a little wavy, veins from the middle (held above the water) */
    private fun lotusLeaf(c: Canvas, p: Paint, s: Paint, r: Float, rr: Random, shadow: Boolean, ow: Float, d: Float, art: Boolean, oCol: (Int) -> Int) {
        val col = Palettes.mix(green, 0xFF6FA88A.toInt(), 0.45f)
        val path = Path()
        val ph = rr.nextFloat() * 6f
        val pts = 40
        for (i in 0..pts) {
            val a = i * TAUF / pts
            val rad = r * (1f + 0.035f * sin(a * 7f + ph))
            if (i == 0) path.moveTo(cos(a) * rad, sin(a) * rad) else path.lineTo(cos(a) * rad, sin(a) * rad)
        }
        path.close()
        if (!shadow) p.color = col
        c.drawPath(path, p)
        if (shadow) return
        p.color = Palettes.mix(col, Color.WHITE, 0.15f)
        c.drawCircle(0f, 0f, r * 0.62f, p)
        s.color = Palettes.mix(col, Color.BLACK, 0.25f)
        s.strokeWidth = max(1f, r * 0.045f)
        c.drawCircle(0f, 0f, r * 0.95f, s)
        if (!art) {
            s.color = Palettes.mix(col, Color.WHITE, 0.35f)
            s.strokeWidth = max(0.6f, d * 0.7f)
            for (i in 0 until 13) {
                val a = i * TAUF / 13 + ph
                c.drawLine(cos(a) * r * 0.1f, sin(a) * r * 0.1f, cos(a) * r * 0.9f, sin(a) * r * 0.9f, s)
            }
            p.color = 0x26FFFFFF
            c.drawCircle(-r * 0.32f, -r * 0.32f, r * 0.22f, p)
        }
        p.color = Palettes.mix(col, 0xFFE8E2A0.toInt(), 0.5f)
        c.drawCircle(0f, 0f, r * 0.1f, p)
        if (ow > 0f) {
            s.color = oCol(Palettes.mix(col, Color.BLACK, 0.6f))
            s.strokeWidth = ow
            c.drawPath(path, s)
        }
    }

    /** lotus flower: two rings of petals that open in the day */
    private fun flower(c: Canvas, p: Paint, s: Paint, size: Float, ox: Float, oy: Float, bloom: Float, shadow: Boolean, ow: Float, oCol: (Int) -> Int) {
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
                    if (ow > 0f) { s.color = oCol(Palettes.mix(col, Color.BLACK, 0.55f)); s.strokeWidth = ow * 0.8f; c.drawPath(petal, s) }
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
        val GREENS = intArrayOf(0xFF2F7A3B.toInt(), 0xFF3C8C42.toInt(), 0xFF2A6B45.toInt(), 0xFF4A9A4A.toInt(), 0xFF35764A.toInt())
        val FLOWERS = intArrayOf(0xFFF28DB2.toInt(), 0xFFF6B0C8.toInt(), 0xFFFFFFFF.toInt(), 0xFFF7D4E2.toInt())
    }
}

/** A rock, coral, shell... on the pond floor. Drawn once into a Picture. */
class Decor(
    val type: DecorType,
    val u: Float,
    val v: Float,
    val side: Float,
    val sizeRand: Float,
    val seed: Int,
) {
    private val rot = Random(seed).nextFloat() * 360f
    private var picture: Picture? = null
    private var bmp: android.graphics.Bitmap? = null
    private var bmpScale = 1f
    private var picKey = ""
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    var radius = 0f
        private set
    var x = 0f
    var y = 0f
    /** placed on this edge line (x0, y0, x1, y1, inward x, inward y), or null = anywhere */
    var edge: FloatArray? = null
    var inward = 0f

    fun update(pond: Pond) {
        radius = pond.plantBase * 0.8f * type.scale * sizeRand * pond.settings.decorSize
    }

    /**
     * Deep water look, all made once into a small picture (no cost per frame):
     * tint = blue-green water color over it and less color, blur = drawn smaller and scaled up.
     * Wobble = it shifts slowly, like seen through moving water (tiny cost).
     */
    fun draw(c: Canvas, pond: Pond) {
        if (radius < 1f) return
        val st = pond.settings
        val blur = if (pond.art) 0 else st.floorBlur
        val key = "${(radius * 2).toInt()}|${st.plantOutline}|${st.plantOutlineColor}|${pond.pixel}|${pond.art}|$blur|${st.floorTint}|${st.waterColor}|${pond.side}"
        if (key != picKey) {
            picKey = key
            picture = record(pond)
            val size = radius * 2.8f
            bmpScale = min(1f, 400f / size)
            val n = max(2, (size * bmpScale).toInt())
            val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
            val bc = Canvas(b)
            bc.scale(bmpScale, bmpScale)
            picture?.let { bc.drawPicture(it) }
            // smooth blur, done once
            if (blur > 0) Blur.stack(b, (blur * 1.2f * pond.density * bmpScale).toInt().coerceIn(1, 40))
            bmp?.recycle()
            bmp = b
            paint.colorFilter = if (st.floorTint > 0) android.graphics.ColorMatrixColorFilter(Blur.water(st.waterColor, st.floorTint / 10f)) else null
        }
        val b = bmp ?: return
        paint.isFilterBitmap = !pond.art
        paint.alpha = (st.floorOpacity * 255).toInt()
        val pad = radius * 1.4f
        val sway = if (type == DecorType.ANEMONE) sin(pond.time * 0.8f + seed) * 4f else 0f
        val wob = st.floorWobble * 0.35f * pond.density
        val ox = if (wob > 0f) sin(pond.time * 0.9f + seed % 13) * wob else 0f
        val oy = if (wob > 0f) cos(pond.time * 0.7f + seed % 7 * 1.3f) * wob else 0f
        val k = if (wob > 0f) 1f + sin(pond.time * 0.6f + seed % 5) * 0.004f * st.floorWobble else 1f
        c.save()
        c.translate(x + ox, y + oy)
        c.rotate(if (sideTilt) (if (type == DecorType.CORAL || type == DecorType.ANEMONE) sway * 0.5f else (rot % 30f) - 15f) else rot + sway)
        c.scale(k, k)
        dst.set(-pad, -pad, -pad + b.width / bmpScale, -pad + b.height / bmpScale)
        c.drawBitmap(b, null, dst, paint)
        c.restore()
    }

    /** side view: drawn upright at (px, py), only a small tilt */
    fun drawAt(c: Canvas, pond: Pond, px: Float, py: Float) {
        val ox = x; val oy = y
        x = px; y = py
        sideTilt = true
        draw(c, pond)
        sideTilt = false
        x = ox; y = oy
    }

    private var sideTilt = false

    private fun blobPath(rr: Random, r: Float, pts: Int, jit: Float): Path {
        val path = Path()
        for (i in 0 until pts) {
            val a = i * TAUF / pts
            val rad = r * (1f - jit + rr.nextFloat() * jit)
            val px = cos(a) * rad
            val py = sin(a) * rad * 0.85f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }

    private fun record(pond: Pond): Picture {
        val r = radius
        val pad = r * 1.4f
        val pic = Picture()
        val c = pic.beginRecording((pad * 2).toInt() + 2, (pad * 2).toInt() + 2)
        c.translate(pad, pad)
        val aa = !pond.art
        val p = Paint(if (aa) Paint.ANTI_ALIAS_FLAG else 0).apply { style = Paint.Style.FILL }
        val s = Paint(if (aa) Paint.ANTI_ALIAS_FLAG else 0).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val rr = Random(seed)
        val st = pond.settings
        var ow = st.plantOutline * pond.density
        if (pond.art) ow = max(ow, pond.artPx)
        fun outline(path: Path, base: Int) {
            if (ow <= 0f) return
            s.color = if (st.plantOutlineColor != 0) st.plantOutlineColor else Palettes.mix(base, Color.BLACK, 0.55f)
            s.strokeWidth = ow
            c.drawPath(path, s)
        }
        val d = pond.density
        when (type) {
            DecorType.ROCK, DecorType.MOSS -> {
                val base = ROCKS[rr.nextInt(ROCKS.size)]
                val path = blobPath(rr, r, 9, 0.3f)
                p.color = Palettes.mix(base, Color.BLACK, 0.3f)
                c.save(); c.translate(r * 0.06f, r * 0.08f); c.drawPath(path, p); c.restore()
                p.color = base
                c.drawPath(path, p)
                p.color = Palettes.mix(base, Color.WHITE, 0.22f)
                c.save(); c.translate(-r * 0.15f, -r * 0.15f); c.scale(0.6f, 0.6f); c.drawPath(path, p); c.restore()
                if (type == DecorType.MOSS) {
                    c.save()
                    c.clipPath(path)
                    repeat(4 + rr.nextInt(3)) {
                        p.color = Palettes.mix(0xFF4F8A2E.toInt(), 0xFF8DBA4A.toInt(), rr.nextFloat())
                        c.drawCircle((rr.nextFloat() - 0.5f) * r * 1.4f, (rr.nextFloat() - 0.5f) * r * 1.2f - r * 0.2f, r * (0.25f + rr.nextFloat() * 0.25f), p)
                    }
                    if (!pond.art) {
                        p.color = 0xFFB6D77A.toInt()
                        repeat(10) { c.drawCircle((rr.nextFloat() - 0.5f) * r * 1.4f, (rr.nextFloat() - 0.6f) * r * 1.2f, max(d * 0.8f, r * 0.04f), p) }
                    }
                    c.restore()
                }
                outline(path, base)
            }
            DecorType.PEBBLES -> repeat(4 + rr.nextInt(3)) {
                val col = PEBBLE[rr.nextInt(PEBBLE.size)]
                val pr = r * (0.18f + rr.nextFloat() * 0.18f)
                val px = (rr.nextFloat() - 0.5f) * r * 1.4f
                val py = (rr.nextFloat() - 0.5f) * r * 1.2f
                val rect = RectF(px - pr, py - pr * 0.75f, px + pr, py + pr * 0.75f)
                p.color = col
                c.drawOval(rect, p)
                if (!pond.art) { p.color = 0x40FFFFFF; c.drawCircle(px - pr * 0.3f, py - pr * 0.25f, pr * 0.35f, p) }
                if (ow > 0f) { s.color = if (st.plantOutlineColor != 0) st.plantOutlineColor else Palettes.mix(col, Color.BLACK, 0.55f); s.strokeWidth = ow; c.drawOval(rect, s) }
            }
            DecorType.CORAL -> if (pond.side) {
                // side view: branches grow up from the bottom
                val col = CORALS[rr.nextInt(CORALS.size)]
                s.color = col
                fun branch(x0: Float, y0: Float, a: Float, len: Float, w: Float, depth: Int) {
                    val x1 = x0 + cos(a) * len
                    val y1 = y0 + sin(a) * len
                    s.strokeWidth = w
                    c.drawLine(x0, y0, x1, y1, s)
                    if (depth <= 0) { p.color = Palettes.mix(col, Color.WHITE, 0.3f); c.drawCircle(x1, y1, w * 0.6f, p); return }
                    branch(x1, y1, a - 0.4f + rr.nextFloat() * 0.15f, len * 0.75f, w * 0.75f, depth - 1)
                    branch(x1, y1, a + 0.3f + rr.nextFloat() * 0.15f, len * 0.75f, w * 0.75f, depth - 1)
                }
                val up = -PI.toFloat() / 2f
                for (i in 0 until 3) branch((i - 1) * r * 0.25f, r * 0.7f, up + (i - 1) * 0.35f, r * 0.55f, max(d * 1.5f, r * 0.14f), 2)
            } else {
                val col = CORALS[rr.nextInt(CORALS.size)]
                s.color = col
                fun branch(x0: Float, y0: Float, a: Float, len: Float, w: Float, depth: Int) {
                    val x1 = x0 + cos(a) * len
                    val y1 = y0 + sin(a) * len
                    s.strokeWidth = w
                    c.drawLine(x0, y0, x1, y1, s)
                    if (depth <= 0) { p.color = Palettes.mix(col, Color.WHITE, 0.3f); c.drawCircle(x1, y1, w * 0.6f, p); return }
                    branch(x1, y1, a - 0.5f + rr.nextFloat() * 0.2f, len * 0.72f, w * 0.75f, depth - 1)
                    branch(x1, y1, a + 0.3f + rr.nextFloat() * 0.2f, len * 0.72f, w * 0.75f, depth - 1)
                }
                val arms = 4 + rr.nextInt(3)
                for (i in 0 until arms) branch(0f, 0f, i * TAUF / arms + rr.nextFloat() * 0.4f, r * 0.42f, max(d * 1.5f, r * 0.14f), 2)
                p.color = Palettes.mix(col, Color.BLACK, 0.2f)
                c.drawCircle(0f, 0f, r * 0.14f, p)
            }
            DecorType.SHELL -> {
                val col = SHELLS[rr.nextInt(SHELLS.size)]
                val path = Path()
                path.moveTo(0f, r * 0.7f)
                path.lineTo(-r * 0.25f, r * 0.5f)
                path.arcTo(RectF(-r, -r * 0.8f, r, r * 0.9f), 160f, 220f)
                path.lineTo(r * 0.25f, r * 0.5f)
                path.close()
                p.color = col
                c.drawPath(path, p)
                s.color = Palettes.mix(col, Color.BLACK, 0.25f)
                s.strokeWidth = max(d * 0.8f, r * 0.05f)
                for (i in 0..6) {
                    val a = Math.toRadians(200.0 + i * 23.0)
                    c.drawLine(0f, r * 0.55f, cos(a).toFloat() * r * 0.92f, sin(a).toFloat() * r * 0.82f + r * 0.05f, s)
                }
                outline(path, col)
            }
            DecorType.STARFISH -> {
                if (pond.side) { c.translate(0f, r * 0.5f); c.scale(1f, 0.4f) }
                val col = STARS[rr.nextInt(STARS.size)]
                val path = Path()
                for (i in 0 until 10) {
                    val a = i * TAUF / 10 - PI.toFloat() / 2f
                    val rad = if (i % 2 == 0) r else r * 0.42f
                    if (i == 0) path.moveTo(cos(a) * rad, sin(a) * rad) else path.lineTo(cos(a) * rad, sin(a) * rad)
                }
                path.close()
                p.color = col
                c.drawPath(path, p)
                s.color = col; s.strokeWidth = r * 0.12f
                c.drawPath(path, s)
                if (!pond.art) {
                    p.color = Palettes.mix(col, Color.WHITE, 0.45f)
                    for (i in 0 until 5) {
                        val a = i * TAUF / 5 - PI.toFloat() / 2f
                        for (k in 1..3) c.drawCircle(cos(a) * r * 0.22f * k, sin(a) * r * 0.22f * k, max(d * 0.7f, r * 0.04f), p)
                    }
                }
                outline(path, col)
            }
            DecorType.ANEMONE -> if (pond.side) {
                // side view: a short column with tentacles waving up
                val col = ANEMONES[rr.nextInt(ANEMONES.size)]
                p.color = Palettes.mix(col, Color.BLACK, 0.25f)
                c.drawRoundRect(-r * 0.3f, -r * 0.05f, r * 0.3f, r * 0.7f, r * 0.15f, r * 0.15f, p)
                s.color = col
                s.strokeWidth = max(d * 1.4f, r * 0.1f)
                for (i in 0 until 14) {
                    val a = -PI.toFloat() / 2f + (i - 6.5f) * 0.14f
                    c.drawLine((i - 6.5f) * r * 0.04f, 0f, cos(a) * r * 0.8f, sin(a) * r * 0.8f, s)
                }
            } else {
                val col = ANEMONES[rr.nextInt(ANEMONES.size)]
                s.color = col
                s.strokeWidth = max(d * 1.4f, r * 0.11f)
                val n = 18 + rr.nextInt(8)
                for (i in 0 until n) {
                    val a = i * TAUF / n + rr.nextFloat() * 0.2f
                    val len = r * (0.75f + rr.nextFloat() * 0.25f)
                    val bend = (rr.nextFloat() - 0.5f) * 0.5f
                    c.drawLine(0f, 0f, cos(a + bend) * len, sin(a + bend) * len, s)
                    p.color = Palettes.mix(col, Color.WHITE, 0.45f)
                    c.drawCircle(cos(a + bend) * len, sin(a + bend) * len, s.strokeWidth * 0.55f, p)
                }
                p.color = Palettes.mix(col, Color.BLACK, 0.25f)
                c.drawCircle(0f, 0f, r * 0.3f, p)
                p.color = Palettes.mix(col, Color.BLACK, 0.5f)
                c.drawCircle(0f, 0f, r * 0.1f, p)
            }
            DecorType.URCHIN -> {
                val col = if (rr.nextBoolean()) 0xFF3B2A4A.toInt() else 0xFF2A2F3A.toInt()
                s.color = Palettes.mix(col, Color.WHITE, 0.1f)
                s.strokeWidth = max(d * 0.8f, r * 0.05f)
                for (i in 0 until 36) {
                    val a = i * TAUF / 36
                    val len = r * (0.85f + rr.nextFloat() * 0.25f)
                    c.drawLine(0f, 0f, cos(a) * len, sin(a) * len, s)
                }
                p.color = col
                c.drawCircle(0f, 0f, r * 0.5f, p)
                if (!pond.art) { p.color = 0x30FFFFFF; c.drawCircle(-r * 0.15f, -r * 0.15f, r * 0.2f, p) }
            }
        }
        pic.endRecording()
        return pic
    }

    companion object {
        private val ROCKS = intArrayOf(0xFF7D7A73.toInt(), 0xFF8E8778.toInt(), 0xFF6B6F72.toInt(), 0xFF9A9183.toInt(), 0xFF5E5A55.toInt())
        private val PEBBLE = intArrayOf(0xFFB8AE9C.toInt(), 0xFF8D8576.toInt(), 0xFFD2C9B6.toInt(), 0xFF6F6A63.toInt(), 0xFFA39079.toInt())
        private val CORALS = intArrayOf(0xFFF27D62.toInt(), 0xFFE85C8C.toInt(), 0xFFB57BE0.toInt(), 0xFFF5A742.toInt(), 0xFF5CC6C0.toInt())
        private val SHELLS = intArrayOf(0xFFF3E2C8.toInt(), 0xFFF0C9B0.toInt(), 0xFFE9D7E4.toInt(), 0xFFFFF4E0.toInt())
        private val STARS = intArrayOf(0xFFF07A3A.toInt(), 0xFFE5484D.toInt(), 0xFFF2B33D.toInt(), 0xFF8E5AD6.toInt())
        private val ANEMONES = intArrayOf(0xFFF28DB2.toInt(), 0xFF8ED16A.toInt(), 0xFFB98AE8.toInt(), 0xFFF5A55A.toInt())
    }
}
