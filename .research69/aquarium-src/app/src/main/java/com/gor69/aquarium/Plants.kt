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
enum class PlantType(
    val label: String, val weight: Float, val scale: Float, val layer: Int, val floating: Boolean,
    /** never overlaps its own kind / has flowers standing above everything / a flat leaf with a rim */
    val hard: Boolean = false, val tall: Boolean = false, val pad: Boolean = false,
) {
    LILY("Lily pads", 3f, 1f, 1, false, hard = true, pad = true),
    LOTUS("Lotus", 1.5f, 1.1f, 5, false, hard = true, tall = true),
    DUCKWEED("Duckweed", 2f, 0.8f, 0, true),
    LETTUCE("Water lettuce", 1.2f, 0.7f, 3, true),
    CLOVER("Water clover", 1f, 0.6f, 3, false),
    REEDS("Reeds", 1f, 0.9f, 4, false),
    PETALS("Petals", 1f, 0.18f, 2, true),
    // v11 (new ones go at the end, so the plants people already have stay the same)
    HYACINTH("Water hyacinth", 1.3f, 0.85f, 3, true, hard = true, tall = true),
    POPPY("Water poppy", 1.3f, 0.95f, 1, false, tall = true, pad = true),
    HEART("Floating heart", 1.3f, 0.9f, 1, false, tall = true, pad = true),
    CATTAIL("Cattail", 1f, 0.9f, 4, false),
    FROGBIT("Frogbit", 1.3f, 0.8f, 2, true, tall = true, pad = true),
    BUDS("Lily buds", 1.4f, 0.9f, 1, false, hard = true, tall = true, pad = true),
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
    /** flowers in up to 3 layers, each one higher than the last (they shift against each other: depth) */
    private val upPic = arrayOfNulls<Picture>(3)
    private var upShadow: Picture? = null
    /** the edge of a leaf seen from the side: makes a pad look thick */
    private var edgePic: Picture? = null

    // ---- 3D: floating things bob and tilt on the waves
    private var tiltX = 0f
    private var tiltY = 0f
    private var tvX = 0f
    private var tvY = 0f
    private var lift = 0f
    private val slope = FloatArray(2)
    private val off = FloatArray(2)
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
        if (!s.depth25) { tiltX = 0f; tiltY = 0f; lift = 0f; return }
        // the ripples lift and tilt it, then it rocks back (a soft spring); it also leans when it moves
        val h = pond.wave(x, y, radius, slope)
        lift += (h - lift) * min(1f, 6f * dt)
        val calm = sin(pond.time * 0.5f + noise) * 0.05f
        val gx = slope[0] * 0.75f - vx / (d * 90f) + calm
        val gy = slope[1] * 0.75f - vy / (d * 90f) + cos(pond.time * 0.43f + noise) * 0.05f
        val step = min(dt, 0.06f)
        tvX += ((gx - tiltX) * 38f - tvX * 4.5f) * step
        tvY += ((gy - tiltY) * 38f - tvY * 4.5f) * step
        tiltX = (tiltX + tvX * step).coerceIn(-0.6f, 0.6f)
        tiltY = (tiltY + tvY * step).coerceIn(-0.6f, 0.6f)
    }

    val flowers get() = type == PlantType.LOTUS || type == PlantType.BUDS || type == PlantType.HYACINTH || type == PlantType.POPPY || type == PlantType.HEART || type == PlantType.FROGBIT

    /** top view: where a butterfly sits on it (flowers stand up, so they lean away from the middle) */
    fun perch(pond: Pond, out: FloatArray) {
        pond.lean(x, y, radius * when (type) { PlantType.LOTUS -> 1.1f; PlantType.HYACINTH -> 1.2f; PlantType.BUDS -> 0.7f; else -> 0.2f }, out)
        out[0] += x; out[1] += y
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

    /**
     * part 0 = the plant on the water, part 1 = what stands above it (flowers).
     * Pads tilt in 3D with the waves and have a thick edge; flowers stand up and lean away from the
     * middle of the screen, the higher the more, like seen by a camera above the pond.
     */
    fun draw(c: Canvas, pond: Pond, shadow: Boolean, part: Int = 0) {
        if (radius < 1f) return
        if (part == 1 && !type.tall) return
        if (type == PlantType.CATTAIL || type == PlantType.REEDS) { blades(c, pond, shadow); return }
        val st = pond.settings
        val bl = when (type) {
            PlantType.LOTUS -> (bloom(pond.hour) * 20).toInt()
            PlantType.BUDS -> (budOpen(pond.hour) * 20).toInt()
            else -> 0
        }
        val pix = pond.pix
        val key = "${(radius * 2).toInt()}|$bl|${st.plantOutline}|${st.plantOutlineColor}|${pond.pixel}|${pond.artPx}|${pond.art}|$pix|${st.depth25}|${st.style}"
        if (key != picKey) {
            picKey = key
            picture = record(pond, false, bl / 20f, 0)
            shadowPic = record(pond, true, bl / 20f, 0)
            edgePic = if (type.pad && st.depth25 && !st.minimal && !pix) record(pond, true, bl / 20f, 0, Palettes.mix(green, Color.BLACK, 0.55f)) else null
            if (type.tall) {
                for (k in 0..2) upPic[k] = record(pond, false, bl / 20f, k + 1)
                upShadow = record(pond, true, bl / 20f, 4)
            }
        }
        val pad = radius * 1.6f
        var turn = rot + sin(pond.time * 0.4f + swayPhase) * 2.5f + spin * (if (type == PlantType.PETALS || type.floating) 1f else 0f)
        // pixel look: move in whole dots and turn in small steps, so the edges stay calm. A passing
        // ring lifts the leaf by a dot or two
        val x = if (pix) snap(this.x + (if (st.rippleBend) tiltX * pond.density * 9f else 0f), pond.artPx) else this.x
        val y = if (pix) snap(this.y + (if (st.rippleBend) tiltY * pond.density * 9f else 0f), pond.artPx) else this.y
        if (pix) turn = Math.round(turn / 4f) * 4f
        // duckweed: while a ring passes, every little leaf moves on its own
        if (type == PlantType.DUCKWEED && st.rippleBend && pond.rippleNear(x, y, radius)) {
            c.save()
            c.translate(x, y)
            c.rotate(turn)
            bladeP.isAntiAlias = !pond.art; bladeS.isAntiAlias = !pond.art
            duckweed(c, bladeP, bladeS, pond, radius, shadow, Color.BLACK, x, y, turn)
            c.restore()
            return
        }
        fun pic(p: Picture?, dx: Float, dy: Float, k: Float) {
            if (p == null) return
            c.save()
            c.translate(x + dx, y + dy)
            if (k != 1f) c.scale(k, k)
            c.rotate(turn)
            c.translate(-pad, -pad)
            c.drawPicture(p)
            c.restore()
        }
        val tilted = st.depth25 && !pix && type != PlantType.PETALS && (abs(tiltX) > 0.02f || abs(tiltY) > 0.02f)
        if (tilted) {
            c.save()
            tilt3d(m3, radius * 1.2f, tiltX, tiltY, radius * 3.2f)
            c.translate(x, y); c.concat(m3); c.translate(-x, -y)
        }
        val up = if (pix) 1f else 1f + 0.05f * lift
        if (part == 0) {
            if (shadow) pic(shadowPic, 0f, 0f, up)
            else {
                // the edge of the leaf shows on the side away from the light
                if (edgePic != null) {
                    pond.shadowVec(1f, off)
                    val l = max(0.001f, hypot(off[0], off[1]))
                    val th = max(pond.density * 1.1f, radius * (if (type.hard) 0.055f else 0.035f)) * (1f + 0.5f * max(0f, lift))
                    pic(edgePic, off[0] / l * th, off[1] / l * th, up)
                }
                pic(picture, 0f, 0f, up)
            }
        } else if (shadow) {
            pic(upShadow, 0f, 0f, up)
        } else {
            // each flower layer stands higher than the one before
            val tallness = radius * when (type) { PlantType.LOTUS -> 0.95f; PlantType.HYACINTH -> 1.1f; PlantType.BUDS -> 0.6f; else -> 0.35f }
            for (k in 0..2) {
                val h = tallness * (0.55f + 0.3f * k)
                pond.lean(x, y, h, off)
                if (pix) pic(upPic[k], snap(off[0], pond.artPx), snap(off[1], pond.artPx), 1f)
                else pic(upPic[k], off[0] - tiltX * h * 0.4f, off[1] - tiltY * h * 0.4f, up * (1f + 0.05f * k))
            }
        }
        if (tilted) c.restore()
    }

    private fun snap(v: Float, dot: Float) = Math.round(v / dot) * dot

    // ---- duckweed: a patch of tiny leaves (the leaf by leaf push is adapted from Nagomi, see Schools.kt)

    /** 7 numbers per leaf: x, y (-1..1), size, tone, twin (0/1), turn of the twin, which way it spins */
    private var dw: FloatArray? = null
    private val push3 = FloatArray(3)

    /** draws the patch at (0, 0), turned by [turn]. When [wx] is a number, ripples push every leaf */
    private fun duckweed(c: Canvas, p: Paint, s: Paint, pond: Pond, r: Float, shadow: Boolean, flat: Int, wx: Float = Float.NaN, wy: Float = 0f, turn: Float = 0f) {
        val d = dw ?: FloatArray(60 * 7).also {
            val rr = Random(seed)
            for (i in 0 until 60) {
                val a = rr.nextFloat() * TAUF
                val dist = rr.nextFloat().let { u -> Math.pow(u.toDouble(), 0.58).toFloat() }
                it[i * 7] = cos(a) * dist; it[i * 7 + 1] = sin(a) * dist * 0.86f
                it[i * 7 + 2] = 0.065f + rr.nextFloat() * 0.055f
                it[i * 7 + 3] = rr.nextFloat()
                it[i * 7 + 4] = if (rr.nextFloat() < 0.4f) 1f else 0f
                it[i * 7 + 5] = rr.nextFloat() * TAUF
                it[i * 7 + 6] = if (rr.nextBoolean()) 1f else -1f
            }
            dw = it
        }
        val pix = pond.pix
        val dot = pond.artPx
        val st = pond.settings
        val count = (12 + 40 * (r / (pond.plantBase * type.scale))).toInt().coerceAtMost(60)
        val live = !wx.isNaN()
        val ca = cos(Math.toRadians(turn.toDouble())).toFloat(); val sa = sin(Math.toRadians(turn.toDouble())).toFloat()
        val pal = Pix.WEED[(seed ushr 3) and 1]
        val ow = if (st.plantOutline > 0f) pond.thick(st.plantOutline * pond.density) else 0f
        for (i in 0 until count) {
            var px = d[i * 7] * r; var py = d[i * 7 + 1] * r
            var ta = d[i * 7 + 5]
            if (live) {
                if (pond.leafPush(wx + px * ca - py * sa, wy + px * sa + py * ca, push3)) {
                    px += push3[0] * ca + push3[1] * sa; py += -push3[0] * sa + push3[1] * ca
                    ta += Math.toRadians(push3[2].toDouble()).toFloat() * d[i * 7 + 6]
                }
            }
            val lr = if (pix) max(d[i * 7 + 2] * r * 1.05f, dot * 0.8f) else d[i * 7 + 2] * r
            val tone = d[i * 7 + 3]
            val col = when {
                shadow -> flat
                pix -> if (tone < 0.24f) pal[1] else if (tone > 0.82f) pal[2] else pal[0]
                else -> Palettes.mix(0xFF8FD14F.toInt(), 0xFF5DAA2E.toInt(), tone)
            }
            p.color = col
            c.drawOval(px - lr, py - lr * 0.8f, px + lr, py + lr * 0.8f, p)
            if (d[i * 7 + 4] > 0f) {
                // a smaller twin leaf hangs on to it
                val tx = px + cos(ta) * lr * 0.95f; val ty = py + sin(ta) * lr * 0.95f; val tr = lr * 0.7f
                if (!shadow) p.color = if (pix) pal[1] else Palettes.mix(col, Color.WHITE, 0.12f)
                c.drawOval(tx - tr, ty - tr * 0.8f, tx + tr, ty + tr * 0.8f, p)
            }
            if (shadow) continue
            if (pix) {
                if (lr > dot * 1.6f) { p.color = pal[3]; c.drawRect(px - dot / 2, py - dot / 2, px + dot / 2, py + dot / 2, p) }
            } else if (!st.minimal && !pond.art) {
                p.color = 0x55FFFFFF
                c.drawCircle(px - lr * 0.3f, py - lr * 0.3f, lr * 0.3f, p)
            }
            if (ow > 0f) {
                s.color = if (st.plantOutlineColor != 0) st.plantOutlineColor else 0xFF2F5A1A.toInt(); s.strokeWidth = if (pix) dot else ow * 0.6f
                c.drawOval(px - lr, py - lr * 0.8f, px + lr, py + lr * 0.8f, s)
            }
        }
    }

    // ---- pixel look: leaf and flower in flat pieces (shapes adapted from Nagomi, see PixelLook.kt)

    /** a round leaf with a notch: slices that go from a lit side to a shaded side, dark veins */
    private fun padPix(c: Canvas, p: Paint, s: Paint, r: Float, rr: Random, shadow: Boolean, dot: Float, ow: Float, oc: Int) {
        val pal = Pix.PADS[(seed ushr 2 and 0x7fffffff) % Pix.PADS.size]
        val start0 = rr.nextFloat() * TAUF
        val ph = rr.nextFloat() * TAUF
        val notch = 0.3f
        val start = start0 + notch
        val span = TAUF - notch * 2f
        fun ex(a: Float) = cos(a) * r * (1f + sin(a * 3f + ph) * 0.035f + cos(a * 5f - ph) * 0.025f)
        fun ey(a: Float) = sin(a) * r * (1f + sin(a * 3f + ph) * 0.035f + cos(a * 5f - ph) * 0.025f)
        val path = Path()
        if (shadow || ow > 0f) {
            path.moveTo(0f, 0f)
            for (i in 0..24) { val a = start + span * i / 24f; path.lineTo(ex(a), ey(a)) }
            path.close()
            if (shadow) { c.drawPath(path, p); return }
        }
        // the light comes from the upper left of the screen, whatever way the leaf is turned
        val lit = Math.toRadians(-rot.toDouble()).toFloat() - 2.2f
        val slices = 24
        for (i in 0 until slices) {
            val a0 = start + span * i / slices; val a1 = start + span * (i + 1) / slices
            val mid = (a0 + a1) / 2f
            // three to five clear steps of color instead of a soft fade
            var t = 0.5f + cos(mid - lit) * 0.46f + sin(mid * 3f + ph * 0.7f) * 0.05f
            t = Math.round(t * 5f) / 5f
            p.color = if (t < 0.5f) Palettes.mix(pal[2], pal[0], (t * 2f).coerceIn(0f, 1f)) else Palettes.mix(pal[0], pal[1], ((t - 0.5f) * 2f).coerceIn(0f, 1f))
            path.rewind(); path.moveTo(0f, 0f)
            path.lineTo(ex(a0 - 0.02f), ey(a0 - 0.02f)); path.lineTo(ex(mid), ey(mid)); path.lineTo(ex(a1), ey(a1)); path.close()
            c.drawPath(path, p)
        }
        // darker toward the middle
        p.color = Palettes.mix(pal[0], pal[4], 0.7f)
        path.rewind()
        path.moveTo(0f, 0f)
        for (i in 0..12) { val a = start + span * i / 12f; path.lineTo(ex(a) * 0.36f, ey(a) * 0.36f) }
        path.close(); c.drawPath(path, p)
        s.color = pal[3]; s.strokeWidth = dot; s.strokeCap = Paint.Cap.BUTT
        for (i in 1..5) { val a = start + span * i / 6f; c.drawLine(0f, 0f, ex(a) * 0.7f, ey(a) * 0.7f, s) }
        s.strokeCap = Paint.Cap.ROUND
        p.color = pal[3]; c.drawCircle(0f, 0f, max(dot * 0.6f, r * 0.07f), p)
        if (ow > 0f) {
            path.rewind(); path.moveTo(0f, 0f)
            for (i in 0..24) { val a = start + span * i / 24f; path.lineTo(ex(a), ey(a)) }
            path.close()
            s.color = oc; s.strokeWidth = ow; c.drawPath(path, s)
        }
    }

    /** a star of pointed petals: 8 long ones, 6 short ones, an orange middle */
    private fun flowerPix(c: Canvas, p: Paint, size: Float, bloom: Float, shadow: Boolean, layer: Int, dot: Float) {
        val pal = Pix.FLOWERS[(seed ushr 5 and 0x7fffffff) % Pix.FLOWERS.size]
        val r = size * (0.62f + 0.55f * bloom)
        val path = Path()
        fun ring(n: Int, len: Float, wid: Float, turn: Float, main: Int, light: Int) {
            for (i in 0 until n) {
                val a = turn + TAUF * i / n
                val dx = cos(a); val dy = sin(a)
                val w = r * wid * (0.7f + 0.3f * bloom)
                path.rewind()
                path.moveTo(dx * r * 0.1f - dy * w, dy * r * 0.1f + dx * w)
                path.lineTo(dx * r * len, dy * r * len)
                path.lineTo(dx * r * 0.1f + dy * w, dy * r * 0.1f - dx * w)
                path.close()
                if (!shadow) p.color = if (i % 3 == 0) light else main
                c.drawPath(path, p)
            }
        }
        if (layer <= 0) ring(8, 1f, 0.24f, 0.2f, pal[0], pal[2])
        if (layer < 0 || layer == 1) ring(6, 0.68f, 0.21f, 0.2f + PI.toFloat() / 6f, pal[1], pal[2])
        if (layer < 0 || layer == 2) {
            if (!shadow) p.color = Pix.FLOWER_DARK
            c.drawCircle(0f, 0f, max(dot * 1.2f, r * 0.26f * (0.5f + 0.5f * bloom)), p)
            if (!shadow) { p.color = Pix.FLOWER_MID; c.drawCircle(0f, 0f, max(dot * 0.7f, r * 0.17f * (0.5f + 0.5f * bloom)), p) }
        }
    }

    fun openNow(hour: Float) = budOpen(hour)

    /** closed until the morning, open around noon, closed again in the evening */
    private fun budOpen(hour: Float) = when {
        hour < 7f || hour > 19f -> 0f
        hour < 11f -> (hour - 7f) / 4f
        hour > 15f -> (19f - hour) / 4f
        else -> 1f
    } * (0.55f + 0.45f * ((seed ushr 5) and 7) / 7f)

    // ---- reeds and cattails: every blade stands up on its own and leans in 3D

    private var blA: FloatArray? = null

    private fun blades(c: Canvas, pond: Pond, shadow: Boolean) {
        val cat = type == PlantType.CATTAIL
        val count = if (cat) 11 else 18
        val data = blA ?: FloatArray(count * 5).also {
            val rr = Random(seed)
            for (i in 0 until count) {
                it[i * 5] = rr.nextFloat() * TAUF              // which way
                it[i * 5 + 1] = 0.5f + rr.nextFloat() * 0.6f   // how far out
                it[i * 5 + 2] = (rr.nextFloat() - 0.5f) * 0.7f // bend
                it[i * 5 + 3] = rr.nextFloat()                 // color
                it[i * 5 + 4] = 0.7f + rr.nextFloat() * 0.3f   // height
            }
            blA = it
        }
        val r = radius
        val d = pond.density
        val st = pond.settings
        val p = bladeP; val s = bladeS
        p.isAntiAlias = !pond.art; s.isAntiAlias = !pond.art
        pond.lean(x, y, r * (if (cat) 2.3f else 1.5f), off)
        val lx = off[0]; val ly = off[1]
        c.save()
        c.translate(x, y)
        for (i in 0 until count) {
            val stalk = cat && i >= count - 5
            val a = data[i * 5]
            val hgt = data[i * 5 + 4]
            val out = r * data[i * 5 + 1] * (if (stalk) 0.5f else if (cat) 0.85f else 1f)
            val sway = sin(pond.time * 0.8f + swayPhase + i * 0.7f) * r * 0.05f + lift * r * 0.05f
            val bend = data[i * 5 + 2] * (if (stalk) 0.3f else 1f)
            val tx = cos(a) * out + lx * hgt + sway - tiltX * r * 0.6f
            val ty = sin(a) * out + ly * hgt + sway * 0.5f - tiltY * r * 0.6f
            val mx = tx * 0.4f - ty * bend * 0.5f
            val my = ty * 0.4f + tx * bend * 0.5f
            var col = if (stalk) 0xFF6F8F45.toInt() else Palettes.mix(0xFF45722A.toInt(), 0xFF93BA5E.toInt(), data[i * 5 + 3])
            if (pond.pix) col = Pix.tone(Palettes.mix(col, Color.BLACK, 0.18f))
            val w = max(if (pond.pix) pond.artPx else 1.2f, if (stalk) r * 0.055f else r * 0.1f)
            blade.rewind()
            if (stalk) {
                s.color = if (shadow) Color.BLACK else col
                s.strokeWidth = w
                blade.moveTo(0f, 0f); blade.quadTo(mx, my, tx, ty)
                c.drawPath(blade, s)
                // the brown head: thick, with a thin tip
                val sx = tx - mx; val sy = ty - my
                val l = max(1f, hypot(sx, sy))
                val ux = sx / l; val uy = sy / l
                val hl = r * 0.34f
                val hw = max(r * 0.15f, if (pond.pix) pond.artPx * 1.8f else 0f)
                s.color = if (shadow) Color.BLACK else col
                s.strokeWidth = pond.thick(max(1f, r * 0.035f))
                c.drawLine(tx, ty, tx + ux * hl * 0.75f, ty + uy * hl * 0.75f, s)
                s.strokeWidth = hw
                s.color = if (shadow) Color.BLACK else 0xFF5A3A20.toInt()
                c.drawLine(tx - ux * hl * 0.6f, ty - uy * hl * 0.6f, tx + ux * hl * 0.3f, ty + uy * hl * 0.3f, s)
                if (!shadow && !st.minimal && !pond.pix) {
                    pond.shadowVec(1f, off)
                    val sl = max(0.001f, hypot(off[0], off[1]))
                    val hx = -off[0] / sl * hw * 0.2f; val hy = -off[1] / sl * hw * 0.2f
                    s.color = 0xFF8E6238.toInt(); s.strokeWidth = hw * 0.4f
                    c.drawLine(tx - ux * hl * 0.5f + hx, ty - uy * hl * 0.5f + hy, tx + ux * hl * 0.2f + hx, ty + uy * hl * 0.2f + hy, s)
                }
            } else {
                // a flat leaf: wide at the bottom, pointed tip
                val l = max(1f, hypot(tx, ty))
                val nx = -ty / l * w; val ny = tx / l * w
                blade.moveTo(nx * 0.5f, ny * 0.5f)
                blade.quadTo(mx + nx, my + ny, tx, ty)
                blade.quadTo(mx - nx, my - ny, -nx * 0.5f, -ny * 0.5f)
                blade.close()
                p.color = if (shadow) Color.BLACK else col
                c.drawPath(blade, p)
                if (!shadow) {
                    val ow = if (st.plantOutline > 0f) pond.thick(st.plantOutline * d) else 0f
                    s.color = if (ow > 0f) (if (st.plantOutlineColor != 0) st.plantOutlineColor else Palettes.mix(col, Color.BLACK, 0.5f)) else Palettes.mix(col, Color.WHITE, 0.3f)
                    s.strokeWidth = if (ow > 0f) ow else max(0.7f, d * 0.5f)
                    if (ow > 0f) c.drawPath(blade, s) else if (!st.minimal && !pond.pix) { blade.rewind(); blade.moveTo(0f, 0f); blade.quadTo(mx, my, tx * 0.92f, ty * 0.92f); c.drawPath(blade, s) }
                }
            }
        }
        if (!shadow) { p.color = 0xFF33501E.toInt(); c.drawCircle(0f, 0f, r * 0.1f, p) }
        c.restore()
    }

    /** minimal look while a picture is made */
    private var flatPic = false
    /** pixel look: one dot, the least a line can be */
    private var thin = 0f

    private fun record(pond: Pond, shadow: Boolean, bloom: Float, part: Int, flat: Int = Color.BLACK): Picture {
        val pad = radius * 1.6f
        val pic = Picture()
        val c = pic.beginRecording((pad * 2).toInt() + 2, (pad * 2).toInt() + 2)
        c.translate(pad, pad)
        val aa = !pond.art
        val p = Paint(if (aa) Paint.ANTI_ALIAS_FLAG else 0).apply { style = Paint.Style.FILL }
        val s = Paint(if (aa) Paint.ANTI_ALIAS_FLAG else 0).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        if (shadow) { p.color = flat; s.color = flat }
        val r = radius
        val rr = Random(seed)
        val st = pond.settings
        val plain = pond.art || st.minimal
        val pix = pond.pix
        flatPic = st.minimal || pix
        var ow = st.plantOutline * pond.density
        if (ow > 0f) ow = pond.thick(ow)
        // the soft greens of the detailed look become deep and clear
        if (pix && !shadow && type != PlantType.LILY && type != PlantType.BUDS && type != PlantType.LOTUS && type != PlantType.DUCKWEED) {
            p.colorFilter = pixColors; s.colorFilter = pixColors
        }
        thin = pond.thick(0f)
        val oc = st.plantOutlineColor
        fun oCol(auto: Int) = if (oc != 0) oc else if (pond.art) Palettes.mix(auto, Color.BLACK, 0.35f) else auto
        val d = pond.density
        if (part > 0) {
            if (pix && (type == PlantType.LOTUS || type == PlantType.BUDS)) {
                flowerPix(c, p, r * (if (type == PlantType.LOTUS) 0.6f else 0.45f), bloom, shadow, if (part == 4) -1 else part - 1, pond.artPx)
                pic.endRecording()
                return pic
            }
            // part 1..3 = a flower layer from low to high, 4 = all of them (for the shadow)
            blossoms(c, p, s, r, rr, bloom, shadow, ow, if (part == 4) -1 else part - 1, ::oCol)
            pic.endRecording()
            return pic
        }
        when (type) {
            PlantType.LILY -> if (pix) padPix(c, p, s, r, rr, shadow, pond.artPx, ow, oCol(0xFF0B2417.toInt())) else lily(c, p, s, r, rr, shadow, ow, d, plain, st.minimal, ::oCol)
            PlantType.LOTUS -> {} // only the flower (Gor: lotus without the leaves)
            PlantType.DUCKWEED -> {
                duckweed(c, p, s, pond, r, shadow, flat)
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
                        if (!plain) {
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
            PlantType.REEDS, PlantType.CATTAIL -> {} // drawn live, blade by blade
            PlantType.BUDS -> if (pix) padPix(c, p, s, r, rr, shadow, pond.artPx, ow, oCol(0xFF0B2417.toInt())) else lily(c, p, s, r, rr, shadow, ow, d, plain, st.minimal, ::oCol)
            PlantType.HYACINTH -> {
                // a rosette of round shiny leaves on fat stalks
                val n = 8 + rr.nextInt(3)
                for (i in 0 until n) {
                    c.save()
                    c.rotate(i * 360f / n + rr.nextFloat() * 14f)
                    val out = r * (if (i % 2 == 0) 0.7f else 0.5f)
                    if (!shadow) p.color = 0xFFA9CF6E.toInt()
                    c.drawOval(RectF(r * 0.06f, -r * 0.09f, out, r * 0.09f), p)
                    leafAt(c, p, s, out, r * 0.27f, Palettes.mix(0xFF4F9A3A.toInt(), 0xFF2F7A34.toInt(), rr.nextFloat()), shadow, ow, plain, oCol(0xFF1F4A1E.toInt()))
                    c.restore()
                }
            }
            PlantType.POPPY -> {
                val n = 6 + rr.nextInt(3)
                for (i in 0 until n) {
                    c.save()
                    c.rotate(i * 360f / n + rr.nextFloat() * 25f)
                    val out = r * (0.35f + rr.nextFloat() * 0.35f)
                    if (!shadow) { s.color = 0xFF7A8F3A.toInt(); s.strokeWidth = pond.thick(max(1f, d * 0.8f)); c.drawLine(0f, 0f, out, 0f, s) }
                    leafAt(c, p, s, out, r * (0.2f + rr.nextFloat() * 0.06f), Palettes.mix(0xFF5FA63C.toInt(), 0xFF3F8A34.toInt(), rr.nextFloat()), shadow, ow, plain, oCol(0xFF24521A.toInt()))
                    c.restore()
                }
            }
            PlantType.HEART -> {
                val n = 9 + rr.nextInt(4)
                val heart = Path()
                for (i in 0 until n) {
                    c.save()
                    c.rotate(i * 137.5f)
                    c.translate(r * 0.88f * sqrt((i + 0.4f) / n), 0f)
                    c.rotate(rr.nextFloat() * 70f - 35f)
                    val h = r * (0.17f + rr.nextFloat() * 0.07f)
                    val col = Palettes.mix(0xFF4C9A44.toInt(), 0xFF7A6A3A.toInt(), rr.nextFloat() * 0.6f)
                    heart.rewind()
                    heart.moveTo(-h * 0.45f, 0f)
                    heart.cubicTo(-h * 1.5f, -h * 1.1f, h * 0.2f, -h * 1.45f, h * 1.15f, 0f)
                    heart.cubicTo(h * 0.2f, h * 1.45f, -h * 1.5f, h * 1.1f, -h * 0.45f, 0f)
                    heart.close()
                    if (!shadow) p.color = col
                    c.drawPath(heart, p)
                    if (!shadow) {
                        if (!plain) {
                            s.color = Palettes.mix(col, Color.WHITE, 0.35f); s.strokeWidth = max(0.7f, d * 0.5f)
                            c.drawLine(-h * 0.4f, 0f, h * 0.8f, 0f, s)
                            c.drawLine(-h * 0.2f, 0f, h * 0.25f, -h * 0.6f, s); c.drawLine(-h * 0.2f, 0f, h * 0.25f, h * 0.6f, s)
                        }
                        if (ow > 0f) { s.color = oCol(Palettes.mix(col, Color.BLACK, 0.55f)); s.strokeWidth = ow * 0.8f; c.drawPath(heart, s) }
                    }
                    c.restore()
                }
            }
            PlantType.FROGBIT -> {
                // little plants of round leaves, joined by runners
                for (g in 0 until 3) {
                    c.save()
                    c.rotate(g * 120f + rr.nextFloat() * 30f)
                    if (!shadow) { s.color = 0xFF8FA65A.toInt(); s.strokeWidth = pond.thick(max(1f, d * 0.7f)); c.drawLine(0f, 0f, r * 0.55f, 0f, s) }
                    c.translate(r * (if (g == 0) 0.45f else 0.55f), 0f)
                    val n = 6
                    for (i in 0 until n) {
                        c.save(); c.rotate(i * 60f + rr.nextFloat() * 16f)
                        leafAt(c, p, s, r * 0.24f, r * (0.12f + rr.nextFloat() * 0.03f), Palettes.mix(0xFF79B84A.toInt(), 0xFF4E9440.toInt(), rr.nextFloat()), shadow, ow * 0.8f, plain, oCol(0xFF2A5A20.toInt()))
                        c.restore()
                    }
                    c.restore()
                }
            }
            PlantType.PETALS -> {
                val path = Path()
                path.moveTo(0f, -r)
                path.cubicTo(r * 0.9f, -r * 0.6f, r * 0.7f, r * 0.8f, 0f, r)
                path.cubicTo(-r * 0.7f, r * 0.8f, -r * 0.9f, -r * 0.6f, 0f, -r)
                if (!shadow) p.color = 0xFFF7C6D4.toInt()
                c.drawPath(path, p)
                if (!shadow && !plain) { p.color = 0x66FFFFFF; c.drawCircle(-r * 0.2f, -r * 0.2f, r * 0.3f, p) }
                if (ow > 0f && !shadow) { s.color = oCol(0xFFC27A90.toInt()); s.strokeWidth = ow; c.drawPath(path, s) }
            }
        }
        pic.endRecording()
        return pic
    }

    /** water lily pad: round leaf with a notch, flat on the water */
    private fun lily(c: Canvas, p: Paint, s: Paint, r: Float, rr: Random, shadow: Boolean, ow: Float, d: Float, art: Boolean, flatLook: Boolean, oCol: (Int) -> Int) {
        val notch = 34f
        val start = rr.nextFloat() * 360f
        val path = Path()
        path.moveTo(0f, 0f)
        path.arcTo(RectF(-r, -r, r, r), start + notch / 2f, 360f - notch)
        path.close()
        if (!shadow) p.color = green
        c.drawPath(path, p)
        if (shadow) return
        if (flatLook) {
            if (ow > 0f) { s.color = oCol(Palettes.mix(green, Color.BLACK, 0.6f)); s.strokeWidth = ow; c.drawPath(path, s) }
            return
        }
        // a shallow bowl: lighter toward the middle, a raised rim that curls up
        p.color = Palettes.mix(green, Color.WHITE, 0.06f)
        c.drawCircle(0f, 0f, r * 0.72f, p)
        p.color = Palettes.mix(green, Color.WHITE, 0.13f)
        c.drawCircle(r * -0.05f, r * -0.05f, r * 0.45f, p)
        s.color = Palettes.mix(green, Color.BLACK, 0.18f)
        s.strokeWidth = max(1f, r * 0.05f)
        c.drawArc(RectF(-r * 0.84f, -r * 0.84f, r * 0.84f, r * 0.84f), start + notch / 2f + 2f, 360f - notch - 4f, false, s)
        s.color = Palettes.mix(green, Color.WHITE, 0.28f)
        s.strokeWidth = max(1f, r * 0.06f)
        c.drawArc(RectF(-r * 0.9f, -r * 0.9f, r * 0.9f, r * 0.9f), start + notch / 2f + 1f, 360f - notch - 2f, false, s)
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

    /** a round shiny leaf with its middle at (out, 0), pointing outward */
    private fun leafAt(c: Canvas, p: Paint, s: Paint, out: Float, lr: Float, col: Int, shadow: Boolean, ow: Float, art: Boolean, oc: Int) {
        val box = RectF(out - lr, -lr * 0.9f, out + lr, lr * 0.9f)
        if (!shadow) p.color = col
        c.drawOval(box, p)
        if (shadow) return
        if (!art) {
            p.color = Palettes.mix(col, Color.WHITE, 0.16f)
            c.drawOval(RectF(out - lr * 0.7f, -lr * 0.6f, out + lr * 0.75f, lr * 0.6f), p)
            s.color = Palettes.mix(col, Color.WHITE, 0.38f); s.strokeWidth = max(0.7f, lr * 0.07f)
            c.drawLine(out - lr * 0.8f, 0f, out + lr * 0.7f, 0f, s)
            p.color = 0x3CFFFFFF
            c.drawOval(RectF(out - lr * 0.1f, -lr * 0.6f, out + lr * 0.5f, -lr * 0.25f), p)
        }
        if (thin > 0f && lr > thin * 2.2f) {
            // pixel look: the half away from the light a step darker, and one vein
            p.color = Palettes.mix(col, Color.BLACK, 0.2f)
            c.drawArc(box, 0f, 180f, true, p)
            s.color = Palettes.mix(col, Color.BLACK, 0.38f); s.strokeWidth = thin
            c.drawLine(out - lr * 0.7f, 0f, out + lr * 0.6f, 0f, s)
        }
        if (ow > 0f) { s.color = oc; s.strokeWidth = ow; c.drawOval(box, s) }
    }

    /** the flowers of a plant; [layer] 0..2 from low to high, -1 = all at once */
    private fun blossoms(c: Canvas, p: Paint, s: Paint, r: Float, rr: Random, bloom: Float, shadow: Boolean, ow: Float, layer: Int, oCol: (Int) -> Int) {
        val petal = Path()
        fun ring(n: Int, len: Float, wid: Float, col: Int, turn: Float, tip: Int = 0) {
            for (i in 0 until n) {
                c.save(); c.rotate(i * 360f / n + turn)
                petal.rewind(); petal.moveTo(0f, 0f)
                petal.cubicTo(wid, -len * 0.3f, wid * 0.85f, -len * 0.9f, 0f, -len)
                petal.cubicTo(-wid * 0.85f, -len * 0.9f, -wid, -len * 0.3f, 0f, 0f)
                if (!shadow) p.color = col
                c.drawPath(petal, p)
                if (!shadow) {
                    if (tip != 0) { p.color = tip; c.drawCircle(0f, -len * 0.55f, wid * 0.3f, p) }
                    if (ow > 0f) { s.color = oCol(Palettes.mix(col, Color.BLACK, 0.5f)); s.strokeWidth = ow * 0.7f; c.drawPath(petal, s) }
                }
                c.restore()
            }
        }
        fun dot(rad: Float, col: Int) { if (!shadow) p.color = col; c.drawCircle(0f, 0f, rad, p) }
        when (type) {
            PlantType.LOTUS -> flower(c, p, s, r * 0.6f, 0f, 0f, bloom, shadow, ow, layer, oCol)
            PlantType.BUDS -> {
                // green sepals, then the bud: a tight point at night, an open flower around noon
                if (layer <= 0) ring(4, r * (0.34f + 0.1f * bloom), r * 0.13f, 0xFF5E8E3A.toInt(), 45f)
                flower(c, p, s, r * (0.4f + 0.12f * bloom), 0f, 0f, bloom * 0.95f, shadow, ow, layer, oCol)
            }
            PlantType.HYACINTH -> {
                // a spike of violet flowers, seen from above: smaller rings, higher and higher
                for (k in 0..2) if (layer < 0 || layer == k) {
                    val n = intArrayOf(7, 5, 3)[k]
                    val out = r * floatArrayOf(0.3f, 0.19f, 0.08f)[k]
                    for (i in 0 until n) {
                        c.save()
                        c.rotate(i * 360f / n + k * 27f)
                        c.translate(0f, -out)
                        val col = Palettes.mix(0xFFA88BE8.toInt(), 0xFFD6C4FA.toInt(), k / 2.5f)
                        ring(6, r * 0.14f, r * 0.055f, col, 0f)
                        if (!shadow && !flatPic) { p.color = 0xFF6A4FC4.toInt(); c.drawCircle(0f, -r * 0.06f, r * 0.035f, p); p.color = 0xFFF7D33C.toInt(); c.drawCircle(0f, -r * 0.06f, r * 0.018f, p) }
                        c.restore()
                    }
                }
            }
            PlantType.POPPY -> repeat(2) { q ->
                val a = rr.nextFloat() * TAUF
                val out = r * (if (q == 0) 0.12f else 0.5f)
                c.save(); c.translate(cos(a) * out, sin(a) * out)
                if (layer <= 0) ring(3, r * 0.27f, r * 0.17f, 0xFFF7D23E.toInt(), q * 40f)
                if (layer < 0 || layer == 1) { if (!shadow) ring(3, r * 0.17f, r * 0.1f, 0xFFFBE36E.toInt(), q * 40f) ; dot(r * 0.075f, 0xFFB5482E.toInt()) }
                if (layer == 2) dot(r * 0.04f, 0xFF6E2A1E.toInt())
                c.restore()
            }
            PlantType.HEART -> repeat(3) { q ->
                val a = q * 2.1f + rr.nextFloat()
                val out = r * (0.2f + 0.22f * q)
                c.save(); c.translate(cos(a) * out, sin(a) * out)
                if (layer <= 0) {
                    ring(5, r * 0.17f, r * 0.07f, 0xFFFDFDF8.toInt(), q * 30f)
                    // fringed edges
                    s.color = if (shadow) Color.BLACK else 0xFFFFFFFF.toInt(); s.strokeWidth = max(max(0.8f, r * 0.014f), thin)
                    if (thin <= 0f) for (k in 0 until 25) { val b = k * TAUF / 25; c.drawLine(cos(b) * r * 0.11f, sin(b) * r * 0.11f, cos(b) * r * 0.185f, sin(b) * r * 0.185f, s) }
                }
                if (layer < 0 || layer == 1) dot(r * 0.05f, 0xFFF5C93A.toInt())
                c.restore()
            }
            PlantType.FROGBIT -> {
                val a = rr.nextFloat() * TAUF
                c.save(); c.translate(cos(a) * r * 0.5f, sin(a) * r * 0.5f)
                if (layer <= 0) ring(3, r * 0.16f, r * 0.11f, 0xFFFFFFFF.toInt(), 0f)
                if (layer < 0 || layer == 1) dot(r * 0.045f, 0xFFF3CF3C.toInt())
                c.restore()
            }
            else -> {}
        }
    }

    /** lotus flower: two rings of petals that open in the day */
    private fun flower(c: Canvas, p: Paint, s: Paint, size: Float, ox: Float, oy: Float, bloom: Float, shadow: Boolean, ow: Float, layer: Int, oCol: (Int) -> Int) {
        c.save()
        c.translate(ox, oy)
        val petal = Path()
        for (ring in 0..1) {
            if (layer >= 0 && layer != ring) continue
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
                    if (!flatPic) c.drawCircle(0f, -len * 0.86f, wid * 0.22f, p)
                    if (ow > 0f) { s.color = oCol(Palettes.mix(col, Color.BLACK, 0.55f)); s.strokeWidth = ow * 0.8f; c.drawPath(petal, s) }
                }
                c.restore()
            }
        }
        if (!shadow && layer == 2) {
            p.color = 0xFFF2C94C.toInt()
            c.drawCircle(0f, 0f, size * 0.18f, p)
            p.color = 0xFFC9962C.toInt()
            if (!flatPic) for (i in 0..5) {
                val a = i * 1.047f
                c.drawCircle(cos(a) * size * 0.09f, sin(a) * size * 0.09f, size * 0.025f, p)
            }
        }
        c.restore()
    }

    companion object {
        /** richer and deeper colors for the pixel look */
        private val pixColors = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
            setSaturation(1.3f)
            postConcat(android.graphics.ColorMatrix().apply { setScale(0.74f, 0.8f, 0.74f, 1f) })
        })
        private val m3 = android.graphics.Matrix()
        private val quadA = FloatArray(8)
        private val quadB = FloatArray(8)
        private val blade = Path()
        private val bladeP = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bladeS = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

        /**
         * A flat square of half size [h] tilted in 3D by (tx, ty) and seen from [dist] above:
         * the side that goes up gets bigger, the other side smaller.
         */
        fun tilt3d(m: android.graphics.Matrix, h: Float, tx: Float, ty: Float, dist: Float) {
            for (i in 0..3) {
                val px = if (i == 1 || i == 2) h else -h
                val py = if (i >= 2) h else -h
                val up = px * sin(tx) + py * sin(ty)
                val k = dist / (dist - up)
                quadA[i * 2] = px; quadA[i * 2 + 1] = py
                quadB[i * 2] = px * cos(tx) * k; quadB[i * 2 + 1] = py * cos(ty) * k
            }
            m.setPolyToPoly(quadA, 0, quadB, 0, 4)
        }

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
        val key = "${(radius * 2).toInt()}|${st.plantOutline}|${st.plantOutlineColor}|${pond.pixel}|${pond.artPx}|${pond.art}|$blur|${st.floorTint}|${st.waterColor}|${pond.side}|${st.style}"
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
        paint.alpha = 255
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
        // minimal look: one flat color per thing
        val flat = st.minimal
        val pix = pond.pix
        val thin = pond.thick(0f)
        var ow = st.plantOutline * pond.density
        if (ow > 0f) ow = pond.thick(ow)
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
                if (!flat) { c.save(); c.translate(r * 0.06f, r * 0.08f); c.drawPath(path, p); c.restore() }
                p.color = base
                c.drawPath(path, p)
                p.color = Palettes.mix(base, Color.WHITE, 0.22f)
                if (!flat) { c.save(); c.translate(-r * 0.15f, -r * 0.15f); c.scale(0.6f, 0.6f); c.drawPath(path, p); c.restore() }
                if (type == DecorType.MOSS) {
                    c.save()
                    c.clipPath(path)
                    repeat(4 + rr.nextInt(3)) {
                        p.color = Palettes.mix(0xFF4F8A2E.toInt(), 0xFF8DBA4A.toInt(), rr.nextFloat().let { if (flat) 0.4f else it })
                        c.drawCircle((rr.nextFloat() - 0.5f) * r * 1.4f, (rr.nextFloat() - 0.5f) * r * 1.2f - r * 0.2f, r * (0.25f + rr.nextFloat() * 0.25f), p)
                    }
                    if (!pond.art && !flat) {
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
                if (!pond.art && !flat) { p.color = 0x40FFFFFF; c.drawCircle(px - pr * 0.3f, py - pr * 0.25f, pr * 0.35f, p) }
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
                    if (depth <= 0) { p.color = if (flat) col else Palettes.mix(col, Color.WHITE, 0.3f); c.drawCircle(x1, y1, w * 0.6f, p); return }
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
                    if (depth <= 0) { p.color = if (flat) col else Palettes.mix(col, Color.WHITE, 0.3f); c.drawCircle(x1, y1, w * 0.6f, p); return }
                    branch(x1, y1, a - 0.5f + rr.nextFloat() * 0.2f, len * 0.72f, w * 0.75f, depth - 1)
                    branch(x1, y1, a + 0.3f + rr.nextFloat() * 0.2f, len * 0.72f, w * 0.75f, depth - 1)
                }
                val arms = 4 + rr.nextInt(3)
                for (i in 0 until arms) branch(0f, 0f, i * TAUF / arms + rr.nextFloat() * 0.4f, r * 0.42f, max(d * 1.5f, r * 0.14f), 2)
                p.color = if (flat) col else Palettes.mix(col, Color.BLACK, 0.2f)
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
                s.strokeWidth = max(max(d * 0.8f, r * 0.05f), thin)
                if (!flat) for (i in 0..6) {
                    if (pix && i % 2 == 0) continue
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
                if (!pond.art && !flat) {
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
                    p.color = if (flat) col else Palettes.mix(col, Color.WHITE, 0.45f)
                    c.drawCircle(cos(a + bend) * len, sin(a + bend) * len, s.strokeWidth * 0.55f, p)
                }
                p.color = Palettes.mix(col, Color.BLACK, 0.25f)
                c.drawCircle(0f, 0f, r * 0.3f, p)
                p.color = Palettes.mix(col, Color.BLACK, 0.5f)
                if (!flat) c.drawCircle(0f, 0f, r * 0.1f, p)
            }
            DecorType.URCHIN -> {
                val col = if (rr.nextBoolean()) 0xFF3B2A4A.toInt() else 0xFF2A2F3A.toInt()
                s.color = if (flat) col else Palettes.mix(col, Color.WHITE, 0.1f)
                s.strokeWidth = max(max(d * 0.8f, r * 0.05f), thin)
                for (i in 0 until 36) {
                    if (pix && i % 2 == 1) continue
                    val a = i * TAUF / 36
                    val len = r * (0.85f + rr.nextFloat() * 0.25f)
                    c.drawLine(0f, 0f, cos(a) * len, sin(a) * len, s)
                }
                p.color = col
                c.drawCircle(0f, 0f, r * 0.5f, p)
                if (!pond.art && !flat) { p.color = 0x30FFFFFF; c.drawCircle(-r * 0.15f, -r * 0.15f, r * 0.2f, p) }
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
