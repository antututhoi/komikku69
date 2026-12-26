package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Life around the pond (v8):
 * - day colors: dawn, day, dusk and night tint, from the real clock
 * - seasons: sakura petals (spring), leaves (autumn), snow (winter) on the water
 * - visitors: dragonflies, butterflies, a frog on a lily pad, fireflies at night
 * - koi jumps, and a rare fish visiting now and then
 * Everything is small, pooled (no new objects per frame) and only drawn when it exists.
 */
class Life(private val pond: Pond) {
    private val rnd = Random(System.nanoTime())
    var tank: Tank? = null

    private val st get() = pond.settings
    private val d get() = pond.density
    private val side get() = st.side
    /** flat colors only: the minimal look and the pixel look */
    private val plain get() = st.minimal || pond.pix

    // ------------------------------------------------------------ day colors

    private var dayKey = -1
    private var dayFilter: ColorMatrixColorFilter? = null
    val dayPaint = Paint()

    /** the tint for the time of day, or null at plain daytime (no extra work then) */
    fun dayTint(): Paint? {
        val w = pond.weather
        val day = st.dayCycle
        if (!day && w.plain) return null
        val h = pond.hour
        val key = (if (day) (h * 12).toInt() + 1 else 0) * 1_000_003 + (if (w.plain) 0 else w.colorKey)
        if (key != dayKey) {
            dayKey = key
            // warm at dawn and dusk, blue and darker at night
            val warm = when {
                !day -> 0f
                h in 5f..8f -> sin(((h - 5f) / 3f) * PI).toFloat()
                h in 16.5f..20f -> sin(((h - 16.5f) / 3.5f) * PI).toFloat()
                else -> 0f
            }
            val night = if (day) pond.night else 0f
            if (warm < 0.02f && night < 0.02f && w.plain) {
                dayFilter = null
            } else {
                val m = ColorMatrix()
                val r = 1f + 0.12f * warm - 0.3f * night
                val g = 1f - 0.04f * warm - 0.22f * night
                val b = 1f - 0.18f * warm - 0.02f * night
                m.setScale(r, g, b, 1f)
                // a little lift into blue at night, so dark fish stay visible
                val arr = m.array
                arr[14] += 14f * night
                arr[9] += 4f * night
                if (!w.plain) w.colors(m)
                dayFilter = ColorMatrixColorFilter(m)
            }
            dayPaint.colorFilter = dayFilter
        }
        return if (dayFilter == null) null else dayPaint
    }

    // ------------------------------------------------------------ seasons

    /** 1 spring, 2 summer, 3 autumn, 4 winter, 0 off */
    fun season(): Int {
        if (st.season == 5) return 0
        if (st.season in 1..4) return st.season
        return when (Calendar.getInstance().get(Calendar.MONTH)) {
            2, 3, 4 -> 1
            5, 6, 7 -> 2
            8, 9, 10 -> 3
            else -> 4
        }
    }

    private val N = 36
    private val sx = FloatArray(N); private val sy = FloatArray(N); private val sa = FloatArray(N); private val sv = FloatArray(N)
    private val sAge = FloatArray(N); private val sLife = FloatArray(N); private val sKind = IntArray(N); private val sCol = IntArray(N)
    private val sSize = FloatArray(N); private val sOn = BooleanArray(N); private val sVx = FloatArray(N); private val sVy = FloatArray(N)
    private var spawnT = 0f

    private val PETALS = intArrayOf(0xFFF7C6D3.toInt(), 0xFFF3B3C6.toInt(), 0xFFFBDDE6.toInt())
    private val LEAVES = intArrayOf(0xFFD9622B.toInt(), 0xFFE39B2F.toInt(), 0xFFB83A26.toInt(), 0xFFC98A3A.toInt(), 0xFF9C6B33.toInt())

    private fun updateSeason(dt: Float) {
        val se = season()
        val amount = st.seasonAmount
        val want = when (se) { 1 -> amount * 2; 3 -> amount * 2; 4 -> amount * 2; else -> 0 }
        var alive = 0
        for (i in 0 until N) if (sOn[i]) {
            alive++
            sAge[i] += dt
            if (sAge[i] > sLife[i]) { sOn[i] = false; continue }
            if (sKind[i] == SNOW) {
                if (side) {
                    // falls through the air, melts on the water
                    sy[i] += d * 22f * dt; sx[i] += sin(sAge[i] * 1.7f + i) * d * 6f * dt
                    val t = tank
                    if (t != null && sy[i] >= t.surface + t.waveAt(sx[i])) { t.ripple(sx[i], d * 6f); sOn[i] = false }
                } else if (sAge[i] >= sLife[i] - 0.05f) {
                    pond.ripple(sx[i], sy[i], d * 7f, attract = false)
                }
            } else {
                // floating: drifts slowly, turns, follows the tilt
                sx[i] += (sVx[i] + pond.tiltX * d * 6f + pond.weather.windX * d * 16f) * dt
                sy[i] += (sVy[i] + pond.tiltY * d * 6f + pond.weather.windY * d * 16f) * dt
                sa[i] += sv[i] * dt
                if (side) { val t = tank; if (t != null) sy[i] = t.surface + t.waveAt(sx[i]) }
                if (sx[i] < pond.left - d * 20 || sx[i] > pond.right + d * 20) sOn[i] = false
            }
        }
        if (want == 0) return
        spawnT -= dt
        if (alive < want && spawnT <= 0f) {
            spawnT = if (se == 4) 0.6f + rnd.nextFloat() * 1.2f else 2f + rnd.nextFloat() * 4f
            for (i in 0 until N) if (!sOn[i]) {
                sOn[i] = true; sAge[i] = 0f
                sKind[i] = when (se) { 1 -> PETAL; 3 -> LEAF; else -> SNOW }
                if (side) {
                    val t = tank
                    sx[i] = pond.left + rnd.nextFloat() * pond.width
                    sy[i] = if (sKind[i] == SNOW) pond.top - d * 10f else (t?.surface ?: pond.top)
                } else {
                    val p = pond.randomPoint(rnd, d * 10f)
                    sx[i] = p[0]; sy[i] = p[1]
                }
                sLife[i] = if (sKind[i] == SNOW) (if (side) 30f else 1.2f + rnd.nextFloat() * 0.8f) else 35f + rnd.nextFloat() * 45f
                sa[i] = rnd.nextFloat() * 360f
                sv[i] = (rnd.nextFloat() - 0.5f) * 14f
                sVx[i] = (rnd.nextFloat() - 0.5f) * d * 4f
                sVy[i] = if (side) 0f else (rnd.nextFloat() - 0.5f) * d * 4f
                sCol[i] = if (sKind[i] == PETAL) PETALS[rnd.nextInt(PETALS.size)] else if (sKind[i] == LEAF) LEAVES[rnd.nextInt(LEAVES.size)] else Color.WHITE
                sSize[i] = d * (if (sKind[i] == LEAF) 7f + rnd.nextFloat() * 4f else if (sKind[i] == PETAL) 5.5f + rnd.nextFloat() * 2f else 1.6f + rnd.nextFloat())
                break
            }
        }
    }

    private fun drawSeason(c: Canvas, p: Paint, s: Paint) {
        for (i in 0 until N) if (sOn[i]) {
            val inA = min(1f, sAge[i] / 1.5f)
            val outA = min(1f, (sLife[i] - sAge[i]) / 2f)
            var a = inA * outA
            val r = sSize[i]
            when (sKind[i]) {
                SNOW -> {
                    if (side) {
                        p.color = Color.WHITE; p.alpha = (200 * a).toInt()
                        c.drawCircle(sx[i], sy[i], r, p)
                    } else {
                        // falling toward the water: big and faint first, small and clear when it lands
                        val u = (sAge[i] / sLife[i]).coerceIn(0f, 1f)
                        p.color = Color.WHITE; p.alpha = (230 * (0.25f + 0.75f * u)).toInt()
                        c.drawCircle(sx[i] - (1f - u) * d * 10f, sy[i] - (1f - u) * d * 14f, r * (1f + 2.2f * (1f - u)), p)
                    }
                }
                else -> {
                    c.save()
                    c.translate(sx[i], sy[i])
                    if (side) c.scale(1f, 0.28f) // seen from the side: flat on the water
                    c.rotate(sa[i])
                    if (sKind[i] == PETAL) petal(c, p, r, sCol[i], a) else leaf(c, p, s, r, sCol[i], a)
                    c.restore()
                }
            }
        }
    }

    private val path = Path()
    private val rect = RectF()

    private fun petal(c: Canvas, p: Paint, r: Float, col: Int, a: Float) {
        // a sakura petal: soft oval with a small notch at the tip
        path.rewind()
        path.moveTo(-r, 0f)
        path.cubicTo(-r * 0.6f, -r * 0.75f, r * 0.7f, -r * 0.7f, r, -r * 0.12f)
        path.lineTo(r * 0.78f, 0f)
        path.lineTo(r, r * 0.12f)
        path.cubicTo(r * 0.7f, r * 0.7f, -r * 0.6f, r * 0.75f, -r, 0f)
        path.close()
        p.color = col; p.alpha = (235 * a).toInt()
        c.drawPath(path, p)
        if (pond.pix) return
        p.color = Color.WHITE; p.alpha = (70 * a).toInt()
        rect.set(-r * 0.6f, -r * 0.35f, r * 0.2f, r * 0.05f); c.drawOval(rect, p)
    }

    private fun leaf(c: Canvas, p: Paint, s: Paint, r: Float, col: Int, a: Float) {
        // a small leaf with a stem and a middle line
        path.rewind()
        path.moveTo(-r, 0f)
        path.quadTo(-r * 0.2f, -r * 0.75f, r, 0f)
        path.quadTo(-r * 0.2f, r * 0.75f, -r, 0f)
        path.close()
        p.color = col; p.alpha = (240 * a).toInt()
        c.drawPath(path, p)
        s.color = Palettes.mix(col, Color.BLACK, 0.35f); s.alpha = (200 * a).toInt(); s.strokeWidth = pond.thick(max(1f, d * 0.5f))
        c.drawLine(-r * 1.35f, 0f, r * 0.85f, 0f, s)
        if (pond.pix) return
        c.drawLine(-r * 0.2f, 0f, r * 0.2f, -r * 0.32f, s)
        c.drawLine(-r * 0.2f, 0f, r * 0.2f, r * 0.32f, s)
    }

    // ------------------------------------------------------------ visitors

    private class Flyer {
        var kind = 0
        var x = 0f; var y = 0f; var tx = 0f; var ty = 0f
        var ang = 0f
        var speed = 0f
        /** 0 come in, 1 hover / flutter, 2 landed, 3 leave */
        var state = 0
        var timer = 0f
        var phase = 0f
        var size = 0f
        var col = 0; var col2 = 0
        var on: Plant? = null
        var landX = 0f; var landY = 0f
        var dir = 1f
    }

    private val flyers = ArrayList<Flyer>()
    private var visitT = 20f

    // the frog
    private var frogOn: Plant? = null
    private var frogT = 0f
    private var frogJump = -1f
    private var frogX = 0f; private var frogY = 0f; private var frogAng = 0f
    private var frogJx = 0f; private var frogJy = 0f
    private var blink = 0f
    private var croak = 0f

    // fireflies
    private val FF = 10
    private val fx = FloatArray(FF); private val fy = FloatArray(FF); private val fph = FloatArray(FF); private val fvx = FloatArray(FF); private val fvy = FloatArray(FF)
    private var fireflyInit = false

    private fun pads(): List<Plant> = pond.plantList().filter { (it.type == PlantType.LILY || it.type == PlantType.BUDS) && it.radius > d * 9f }

    private fun airTop() = pond.top + d * 14f
    private fun airBottom(): Float = (tank?.surface ?: pond.top) - d * 10f

    private fun spawnVisitor() {
        val se = season()
        val day = pond.night < 0.5f
        val pads = pads()
        val r = rnd.nextFloat()
        when {
            // the frog sits on a pad (not in winter)
            r < 0.3f && se != 4 && frogOn == null && frogJump < 0f && pads.isNotEmpty() -> {
                val pl = pads[rnd.nextInt(pads.size)]
                frogOn = pl; frogT = 25f + rnd.nextFloat() * 50f; frogAng = rnd.nextFloat() * 360f
                pond.ripple(pl.x, pl.y, d * 18f, attract = false)
            }
            se == 4 -> {} // winter: only the snow
            r < 0.65f || !day -> { if (flyers.size < 2) flyers.add(newFlyer(DRAGONFLY)) }
            else -> { if (flyers.size < 2 && day) flyers.add(newFlyer(BUTTERFLY)) }
        }
    }

    private val DRAGON_COLS = intArrayOf(0xFF2E8FD6.toInt(), 0xFFD8432F.toInt(), 0xFF2FB38A.toInt(), 0xFF6A4FC9.toInt())
    private val BUTTER_COLS = intArrayOf(0xFFF09A2E.toInt(), 0xFF5CA8E6.toInt(), 0xFFF5F0D8.toInt(), 0xFFF2D43A.toInt(), 0xFFE86BA5.toInt())

    private fun newFlyer(kind: Int): Flyer {
        val f = Flyer()
        f.kind = kind
        f.size = d * (if (kind == DRAGONFLY) 30f else 22f) * (0.85f + rnd.nextFloat() * 0.3f)
        val ci = rnd.nextInt(if (kind == DRAGONFLY) DRAGON_COLS.size else BUTTER_COLS.size)
        f.col = if (kind == DRAGONFLY) DRAGON_COLS[ci] else BUTTER_COLS[ci]
        f.col2 = if (kind == BUTTERFLY && f.col == 0xFFF5F0D8.toInt()) 0xFF3A3A3A.toInt() else Palettes.mix(f.col, Color.BLACK, 0.6f)
        // in from a side
        val fromLeft = rnd.nextBoolean()
        f.dir = if (fromLeft) 1f else -1f
        if (side) {
            f.x = if (fromLeft) pond.left - f.size else pond.right + f.size
            f.y = airTop() + rnd.nextFloat() * max(1f, airBottom() - airTop())
        } else {
            f.x = if (fromLeft) pond.left - f.size else pond.right + f.size
            f.y = pond.top + rnd.nextFloat() * pond.height
        }
        f.speed = d * (if (kind == DRAGONFLY) 150f else 55f)
        f.timer = 6f + rnd.nextFloat() * 8f
        f.phase = rnd.nextFloat() * 10f
        pickTarget(f)
        return f
    }

    private fun pickTarget(f: Flyer) {
        if (side) {
            f.tx = pond.left + rnd.nextFloat() * pond.width
            f.ty = airTop() + rnd.nextFloat() * max(1f, airBottom() - airTop())
        } else {
            val p = pond.randomPoint(rnd, d * 10f)
            f.tx = p[0]; f.ty = p[1]
        }
    }

    private fun updateFlyers(dt: Float) {
        val it = flyers.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.phase += dt
            f.timer -= dt
            if (f.state == 2) {
                // landed: stay on the pad (it drifts), then leave
                val pl = f.on
                if (pl != null) { f.x = pl.x + f.landX; f.y = if (side) (tank?.surface ?: f.y) - pl.radius * 0.14f else pl.y + f.landY }
                if (f.timer <= 0f) { f.state = 3; f.on = null; f.tx = if (f.dir > 0) pond.right + f.size * 3 else pond.left - f.size * 3; f.ty = f.y - d * 40f }
                continue
            }
            val dx = f.tx - f.x; val dy = f.ty - f.y
            val dist = hypot(dx, dy)
            if (f.kind == DRAGONFLY) {
                // darts, then stops in the air
                if (dist > d * 4f) {
                    val sp = min(f.speed, dist * 4f)
                    f.x += dx / dist * sp * dt; f.y += dy / dist * sp * dt
                    if (!side) f.ang = atan2(dy, dx)
                    else if (abs(dx) > 1f) f.dir = if (dx > 0) 1f else -1f
                } else if (f.state == 3) {
                    it.remove(); continue
                } else {
                    // hovering: choose the next dart, or land on a pad
                    if (rnd.nextFloat() < dt * 0.9f) {
                        val pads = pads()
                        if (f.timer <= 0f) {
                            f.state = 3
                            f.tx = if (f.dir > 0) pond.right + f.size * 3 else pond.left - f.size * 3
                        } else if (pads.isNotEmpty() && rnd.nextFloat() < 0.35f) {
                            val pl = pads[rnd.nextInt(pads.size)]
                            f.on = pl; f.landX = (rnd.nextFloat() - 0.5f) * pl.radius * 0.8f; f.landY = (rnd.nextFloat() - 0.5f) * pl.radius * 0.8f
                            f.tx = pl.x + f.landX; f.ty = if (side) (tank?.surface ?: pl.y) - pl.radius * 0.14f else pl.y + f.landY
                            f.state = 1
                        } else pickTarget(f)
                    }
                    if (f.on != null && dist < d * 5f) { f.state = 2; f.timer = 5f + rnd.nextFloat() * 10f }
                }
            } else {
                // butterfly: wavy flight, never lands on water
                val sp = f.speed
                if (dist > d * 6f) {
                    val a = atan2(dy, dx) + sin(f.phase * 2.3f) * 0.6f
                    f.x += cos(a) * sp * dt; f.y += sin(a) * sp * dt + (if (side) sin(f.phase * 3.1f) * d * 18f * dt else 0f)
                    f.ang = a
                    if (side && abs(dx) > 1f) f.dir = if (dx > 0) 1f else -1f
                } else if (f.state == 3) { it.remove(); continue }
                else if (f.timer <= 0f) { f.state = 3; f.tx = if (f.dir > 0) pond.right + f.size * 3 else pond.left - f.size * 3 }
                else pickTarget(f)
            }
        }
    }

    // ------------------------------------------------------------ butterflies that live here

    private val homers = ArrayList<Flyer>()
    private val pp = FloatArray(2)

    /** where [pl] can be sat on (in the side view: the flower's top) */
    private fun perch(pl: Plant) {
        if (!side) { pl.perch(pond, pp); return }
        val t = tank ?: return
        t.perch(pl, pp)
    }

    private fun flowersNow(): List<Plant> {
        val l = pond.plantList().filter { it.flowers && it.radius > d * 9f }
        return l.ifEmpty { pads() }
    }

    /** fly to a flower, circle round it, sit there with slowly moving wings, go on to the next one */
    private fun updateHomers(dt: Float) {
        while (homers.size > st.butterflies) homers.removeAt(homers.size - 1)
        while (homers.size < st.butterflies) {
            val f = newFlyer(BUTTERFLY)
            f.size *= 0.9f; f.state = 0; f.timer = rnd.nextFloat() * 3f
            homers.add(f)
        }
        if (homers.isEmpty()) return
        val sleepy = pond.night > 0.6f || pond.weather.rain > 0.25f
        for (f in homers) {
            f.phase += dt
            f.timer -= dt
            val pl = f.on
            if (pl != null && !pond.plantList().contains(pl)) { f.on = null; f.state = 0 }
            if (f.on == null) {
                val l = flowersNow()
                // not two on the same flower when there are enough
                val free = l.filter { p -> homers.none { it.on === p } }.ifEmpty { l }
                if (free.isNotEmpty()) f.on = free[rnd.nextInt(free.size)]
                f.landX = (rnd.nextFloat() - 0.5f) * d * 5f
                f.dir = if (rnd.nextBoolean()) 1f else -1f
                f.timer = 2.5f + rnd.nextFloat() * 3f
                f.state = 0
            }
            val home = f.on
            if (home == null) {
                // no plants at all: it just flutters around
                if (hypot(f.tx - f.x, f.ty - f.y) < d * 8f || f.timer <= 0f) { pickTarget(f); f.timer = 8f }
            } else { perch(home); f.tx = pp[0] + f.landX; f.ty = pp[1] }
            when (f.state) {
                2 -> {
                    f.x = f.tx; f.y = f.ty
                    if (f.timer <= 0f && !sleepy) { f.on = null; f.state = 0 }
                    continue
                }
                1 -> {
                    // circles that get smaller until it lands
                    f.landY += f.dir * 2.6f * dt
                    val r = d * 26f * (f.timer / 3f).coerceIn(0f, 1f)
                    val gx = f.tx + cos(f.landY) * r; val gy = f.ty + sin(f.landY) * r * (if (side) 0.5f else 1f)
                    val k = min(1f, 5f * dt)
                    val ox = f.x; val oy = f.y
                    f.x += (gx - f.x) * k; f.y += (gy - f.y) * k + sin(f.phase * 7f) * d * 9f * dt
                    face(f, f.x - ox, f.y - oy)
                    if (f.timer <= 0f && hypot(f.tx - f.x, f.ty - f.y) < d * 3f) { f.state = 2; f.timer = 6f + rnd.nextFloat() * 14f }
                }
                else -> {
                    val dx = f.tx - f.x; val dy = f.ty - f.y
                    val dist = hypot(dx, dy)
                    if (dist < d * 28f && home != null) { f.state = 1; f.timer = 3f; f.landY = atan2(-dy, -dx) }
                    else {
                        val a = atan2(dy, dx) + sin(f.phase * 2.3f) * 0.7f + sin(f.phase * 5.1f) * 0.25f
                        val sp = f.speed * (0.8f + 0.3f * sin(f.phase * 1.7f))
                        val wx = pond.weather.windX * d * 14f; val wy = pond.weather.windY * d * 14f
                        f.x += (cos(a) * sp + wx) * dt; f.y += (sin(a) * sp + wy) * dt + sin(f.phase * 6f) * d * 14f * dt
                        face(f, cos(a), sin(a))
                    }
                }
            }
        }
    }

    private fun face(f: Flyer, dx: Float, dy: Float) {
        if (abs(dx) + abs(dy) < 0.001f) return
        if (side) { if (abs(dx) > 0.01f) f.dir = if (dx > 0) 1f else -1f; return }
        // turns softly
        var q = atan2(dy, dx) - f.ang
        while (q > PI) q -= (2 * PI).toFloat()
        while (q < -PI) q += (2 * PI).toFloat()
        f.ang += q * 0.2f
    }

    // ------------------------------------------------------------ a bird flies over, the fish follow it

    private var birdWait = 60f + rnd.nextFloat() * 120f
    private var birdU = -1f
    private val bx = FloatArray(3); private val by = FloatArray(3)
    private var birdX = 0f; private var birdY = 0f; private var birdA = 0f; private var birdCall = 0f; private var birdPh = 0f

    /** test: the bird comes now */
    fun birdNow() { birdWait = 0f }

    private fun updateBird(dt: Float) {
        if (birdU >= 0f) {
            birdPh += dt
            birdU += dt * d * 62f / max(1f, hypot(bx[2] - bx[0], by[2] - by[0]))
            if (birdU >= 1f) { birdU = -1f; birdWait = 120f + rnd.nextFloat() * 200f; return }
            val u = birdU; val v = 1f - u
            birdX = v * v * bx[0] + 2 * u * v * bx[1] + u * u * bx[2]
            birdY = v * v * by[0] + 2 * u * v * by[1] + u * u * by[2]
            birdA = atan2(v * (by[1] - by[0]) + u * (by[2] - by[1]), v * (bx[1] - bx[0]) + u * (bx[2] - bx[1]))
            birdCall -= dt
            if (birdCall <= 0f && pond.inside(birdX, birdY)) {
                birdCall = 1.1f
                // a few of the nearest fish swim after its shadow
                val ax = birdX + cos(birdA) * d * 50f; val ay = birdY + sin(birdA) * d * 50f
                var n = 0
                for (f in pond.fish) if (n < 5 && hypot(f.x - birdX, f.y - birdY) < d * 190f) { f.call(ax, ay, d * 400f, true); n++ }
            }
            return
        }
        if (!st.bird || side || pond.isRing || pond.width <= 2f) return
        birdWait -= dt
        if (birdWait > 0f || pond.night > 0.5f || pond.weather.rain > 0.3f) return
        birdU = 0f; birdCall = 0f; birdPh = 0f
        val left = rnd.nextBoolean()
        val m = d * 60f
        bx[0] = if (left) pond.left - m else pond.right + m; bx[2] = if (left) pond.right + m else pond.left - m
        by[0] = pond.top + pond.height * (0.1f + 0.8f * rnd.nextFloat()); by[2] = pond.top + pond.height * (0.1f + 0.8f * rnd.nextFloat())
        bx[1] = (bx[0] + bx[2]) / 2f; by[1] = pond.top + pond.height * rnd.nextFloat()
    }

    /** a white heron seen from above: long neck, wide wings with dark tips, legs behind */
    private fun drawBird(c: Canvas, p: Paint, s: Paint) {
        if (birdU < 0f) return
        val L = d * 58f
        // two slow strokes, then it glides
        val cyc = birdPh % 3.4f
        val flap = if (cyc < 1.8f) cos(cyc / 0.9f * 2f * PI.toFloat()) else 1f
        pond.shadowVec(d * 60f, sv2)
        for (pass in 0..1) {
            val sh = pass == 0
            if (sh && st.shadowDark <= 0f) continue
            c.save()
            c.translate(birdX + (if (sh) sv2[0] else 0f), birdY + (if (sh) sv2[1] else 0f))
            c.rotate(birdA * DEG)
            if (sh) c.scale(0.92f, 0.92f)
            fun col(v: Int) { p.color = if (sh) Color.BLACK else if (pond.pix) Pix.tone(v) else v; p.alpha = if (sh) (255 * st.shadowDark * 0.45f).toInt() else 255 }
            s.color = if (sh) Color.BLACK else 0xFF3C3A36.toInt(); s.alpha = if (sh) 0 else 255; s.strokeWidth = pond.thick(L * 0.03f)
            for (g in intArrayOf(-1, 1)) c.drawLine(-L * 0.3f, g * L * 0.03f, -L * 0.72f, g * L * 0.025f, s)
            for (g in intArrayOf(-1, 1)) {
                c.save(); c.scale(1f, g * (0.72f + 0.28f * flap))
                col(0xFFF4F3EE.toInt())
                path.rewind(); path.moveTo(L * 0.2f, 0f)
                path.cubicTo(L * 0.3f, L * 0.3f, L * 0.28f, L * 0.55f, L * 0.02f, L * 0.95f)
                path.cubicTo(-L * 0.06f, L * 0.7f, -L * 0.16f, L * 0.35f, -L * 0.2f, 0f); path.close()
                c.drawPath(path, p)
                col(0xFFB9C2C8.toInt())
                path.rewind(); path.moveTo(L * 0.17f, L * 0.7f); path.lineTo(L * 0.02f, L * 0.95f); path.lineTo(-L * 0.11f, L * 0.55f); path.close()
                if (!sh) c.drawPath(path, p)
                c.restore()
            }
            col(0xFFFFFFFF.toInt())
            path.rewind(); path.moveTo(-L * 0.32f, -L * 0.08f); path.lineTo(-L * 0.44f, 0f); path.lineTo(-L * 0.32f, L * 0.08f); path.close(); c.drawPath(path, p)
            rect.set(-L * 0.36f, -L * 0.1f, L * 0.26f, L * 0.1f); c.drawOval(rect, p)
            // the neck is folded back, the head right in front of the body
            rect.set(L * 0.2f, -L * 0.055f, L * 0.42f, L * 0.055f); c.drawOval(rect, p)
            col(0xFFE9A92C.toInt())
            path.rewind(); path.moveTo(L * 0.4f, -L * 0.025f); path.lineTo(L * 0.6f, 0f); path.lineTo(L * 0.4f, L * 0.025f); path.close(); c.drawPath(path, p)
            c.restore()
        }
    }

    private fun updateFrog(dt: Float) {
        val pl = frogOn
        if (frogJump >= 0f) {
            frogJump += dt / 0.7f
            if (frogJump >= 1f) {
                frogJump = -1f
                if (side) tank?.ripple(frogJx, d * 22f) else pond.ripple(frogJx, frogJy, d * 30f, attract = false)
                if (!side) repeat(5) { pond.particle(frogJx, frogJy, 0xCCFFFFFF.toInt(), Pond.SPARK, d * 1.6f) }
            }
            return
        }
        if (pl == null) return
        if (!pond.plantList().contains(pl)) { frogOn = null; return }
        frogX = pl.x; frogY = pl.y
        frogT -= dt
        blink = max(0f, blink - dt)
        if (rnd.nextFloat() < dt * 0.25f) blink = 0.18f
        croak = max(0f, croak - dt)
        if (rnd.nextFloat() < dt * 0.08f) croak = 0.9f
        if (frogT <= 0f) {
            // jump into the water
            frogOn = null
            frogJump = 0f
            val a = frogAng * PI.toFloat() / 180f
            frogJx = frogX + cos(a) * pl.radius * 1.8f
            frogJy = frogY + sin(a) * pl.radius * 1.8f
            if (side) frogJx = frogX + (if (cos(a) > 0) 1 else -1) * pl.radius * 2f
        }
    }

    private fun updateFireflies(dt: Float) {
        if (!fireflyInit) {
            fireflyInit = true
            for (i in 0 until FF) { fx[i] = pond.left + rnd.nextFloat() * pond.width; fy[i] = pond.top + rnd.nextFloat() * pond.height; fph[i] = rnd.nextFloat() * 10f }
        }
        for (i in 0 until FF) {
            fph[i] += dt
            fvx[i] += (rnd.nextFloat() - 0.5f) * d * 30f * dt; fvy[i] += (rnd.nextFloat() - 0.5f) * d * 30f * dt
            fvx[i] *= 0.97f; fvy[i] *= 0.97f
            fx[i] += fvx[i] * dt; fy[i] += fvy[i] * dt
            val lo = if (side) airTop() else pond.top; val hi = if (side) airBottom() else pond.bottom
            if (fx[i] < pond.left) fvx[i] = abs(fvx[i]); if (fx[i] > pond.right) fvx[i] = -abs(fvx[i])
            if (fy[i] < lo) fvy[i] = abs(fvy[i]); if (fy[i] > hi) fvy[i] = -abs(fvy[i])
        }
    }

    // ------------------------------------------------------------ koi jump + rare visitor

    private var jumpWait = 40f + rnd.nextFloat() * 60f
    private var jumper: Fish? = null
    private var splashed = 0
    private val splashAt = FloatArray(4)
    private var rareWait = 600f + rnd.nextFloat() * 1200f
    private var rareLeft = 0f

    private fun updateJump(dt: Float) {
        val j = jumper
        if (j != null) {
            if (j.jumpT < 0f) {
                // the run-up: swims up fast with the head up, then breaks through the surface
                if (!side && j.runUp > 0f && j.z < 0.88f) return
                j.runUp = 0f
                j.jumpT = 0f
                splashed = 0
            }
            val before = j.jumpT
            j.jumpT += dt / (if (side) 1.3f else 1.75f)
            if (!side) {
                // four moments at the surface: head out, tail out, head in, tail in
                val q = 1f + Fish.JUMP_LAG
                val at = splashAt
                at[0] = 0.02f; at[1] = Fish.JUMP_LAG / q; at[2] = 1f / q; at[3] = 0.98f
                while (splashed < 4 && j.jumpT >= at[splashed] && before <= 1f) {
                    // the end of the fish that goes through the water now
                    val i = if (splashed % 2 == 0) 0 else j.lastJoint
                    val wx = j.lineX(i)
                    val wy = j.lineY(i)
                    pond.splash(wx, wy, j.length, j.heading, floatArrayOf(0.55f, 0.35f, 1f, 0.6f)[splashed])
                    splashed++
                }
            }
            if (j.jumpT >= 1f) {
                j.jumpT = -1f
                jumper = null
            }
            return
        }
        if (!st.koiJump) return
        jumpWait -= if (st.jumpTest) dt * 20f else dt
        if (jumpWait > 0f) return
        jumpWait = if (st.jumpTest) 2f else 45f + rnd.nextFloat() * 90f
        // it needs free water ahead for the jump
        val can = pond.fish.filter { it.species.kind == Kind.FISH && it.species.group != "Bottom" && !it.visitor &&
            (side || pond.inside(it.x + cos(it.heading) * it.length * 3.2f, it.y + sin(it.heading) * it.length * 3.2f)) }
        if (can.isEmpty()) { jumpWait = 1.5f; return }
        val f = can[rnd.nextInt(can.size)]
        if (side) f.jumpT = 0f else f.runUp = 1.3f
        jumper = f
    }

    private fun updateRare(dt: Float) {
        val v = pond.visitorFish
        if (v != null) {
            rareLeft -= dt
            v.fade = when {
                rareLeft > 175f -> ((180f - rareLeft) / 5f).coerceIn(0f, 1f)
                rareLeft < 5f -> (rareLeft / 5f).coerceIn(0f, 1f)
                else -> 1f
            }
            if (rareLeft <= 0f) pond.removeVisitor()
            return
        }
        if (!st.rareVisitor) return
        rareWait -= dt
        if (rareWait > 0f) return
        rareWait = 900f + rnd.nextFloat() * 1500f
        if (pond.spawnVisitor(rnd)) rareLeft = 180f
    }

    // ------------------------------------------------------------ step + draw

    fun update(dt: Float) {
        if (st.glints && !side) updateGlints(dt)
        updateSeason(dt)
        updateJump(dt)
        updateRare(dt)
        updateHomers(dt)
        updateBird(dt)
        if (!st.visitors) { flyers.clear(); frogOn = null; return }
        visitT -= dt
        if (visitT <= 0f) {
            visitT = (if (season() == 2) 25f else 45f) + rnd.nextFloat() * 70f
            spawnVisitor()
        }
        updateFlyers(dt)
        updateFrog(dt)
        if (pond.night > 0.3f && season() != 4) updateFireflies(dt)
    }

    // ------------------------------------------------------------ surface glints (2.5D water)

    private val GN = 7
    private val gx = FloatArray(GN); private val gy = FloatArray(GN); private val gAge = FloatArray(GN); private val gLife = FloatArray(GN)
    private val gAng = FloatArray(GN); private val gLen = FloatArray(GN)
    private var glintInit = false

    /**
     * Sunbeams going down through the water: wide soft bands that come from the light's side, get
     * wider on their way down, slide slowly and glow up and down. (Several see-through layers on top
     * of each other make the soft edge.)
     */
    fun drawRays(c: Canvas, p: Paint) {
        val n = st.rays
        if (n <= 0 || pond.art || pond.width <= 2f) return
        val day = 1f - 0.85f * pond.night
        val w = pond.width; val h = pond.height
        val diag = hypot(w, h)
        pond.shadowVec(1f, sv2)
        val ang = atan2(sv2[1], sv2[0]) * DEG
        c.save()
        c.clipRect(pond.left - pond.slack, pond.top - pond.slack, pond.right + pond.slack, pond.bottom + pond.slack)
        c.translate((pond.left + pond.right) / 2f, (pond.top + pond.bottom) / 2f)
        c.rotate(ang)
        p.color = Color.WHITE
        for (i in 0 until 5) {
            val sp = if (i % 2 == 0) 1f else -0.7f
            val q = (((i * 0.23f + pond.time * 0.006f * sp) % 1f) + 1f) % 1f
            val y = (q - 0.5f) * diag * 1.1f
            val fade = sin(q * PI.toFloat())
            val pulse = 0.55f + 0.45f * sin(pond.time * (0.35f + 0.07f * i) + i * 1.9f)
            val a = n * 1.05f * fade * pulse * day
            if (a < 0.7f) continue
            val wid = diag * (0.022f + 0.012f * ((i * 7) % 3))
            for (k in 0..3) {
                val b = wid * (1f - 0.22f * k)
                p.alpha = a.toInt().coerceIn(1, 14)
                path.rewind()
                path.moveTo(-diag * 0.6f, y - b * 0.4f)
                path.lineTo(-diag * 0.6f, y + b * 0.4f)
                path.lineTo(diag * 0.6f, y * 1.35f + b * 2.2f)
                path.lineTo(diag * 0.6f, y * 1.35f - b * 2.2f)
                path.close()
                c.drawPath(path, p)
            }
        }
        c.restore()
    }

    private fun updateGlints(dt: Float) {
        for (i in 0 until GN) {
            gAge[i] += dt
            if (!glintInit || gAge[i] > gLife[i]) {
                val pt = pond.randomPoint(rnd, d * 10f)
                gx[i] = pt[0]; gy[i] = pt[1]
                gAge[i] = if (glintInit) 0f else rnd.nextFloat() * 5f
                gLife[i] = 4f + rnd.nextFloat() * 5f
                gAng[i] = -25f + rnd.nextFloat() * 50f
                gLen[i] = d * (14f + rnd.nextFloat() * 22f)
            }
            // slide slowly with the light
            gx[i] += d * 3f * dt; gy[i] += d * 1.2f * dt
        }
        glintInit = true
    }

    private fun drawGlints(c: Canvas, p: Paint) {
        val k = (1f - 0.8f * pond.night)
        for (i in 0 until GN) {
            val u = gAge[i] / gLife[i]
            val a = sin(u * PI.toFloat()) * k
            if (a <= 0.02f) continue
            c.save(); c.translate(gx[i], gy[i]); c.rotate(gAng[i])
            p.color = Color.WHITE
            p.alpha = (34 * a).toInt(); rect.set(-gLen[i], -d * 2.4f, gLen[i], d * 2.4f); c.drawOval(rect, p)
            p.alpha = (60 * a).toInt(); rect.set(-gLen[i] * 0.55f, -d * 0.9f, gLen[i] * 0.55f, d * 0.9f); c.drawOval(rect, p)
            c.restore()
        }
    }

    /** above the water: season things, the frog, jumping fish, flyers, fireflies */
    fun drawAir(c: Canvas, p: Paint, s: Paint, drawJumper: (Canvas, Fish) -> Unit) {
        if (st.glints && !side && !pond.art) drawGlints(c, p)
        drawSeason(c, p, s)
        drawFrog(c, p, s)
        jumper?.let { if (!side) drawJumper(c, it) }
        for (h in 0 until homers.size + flyers.size) {
            val f = if (h < homers.size) homers[h] else flyers[h - homers.size]
            if (!side) {
                // its shadow on the water, far below it
                pond.shadowVec(d * (if (f.state == 2) 4f else 26f), sv2)
                c.save(); c.translate(f.x + sv2[0], f.y + sv2[1]); c.rotate(f.ang * DEG)
                p.color = Color.BLACK; p.alpha = (255 * st.shadowDark * 0.5f).toInt()
                rect.set(-f.size * 0.5f, -f.size * 0.12f, f.size * 0.3f, f.size * 0.12f); c.drawOval(rect, p)
                c.restore()
            }
            if (f.kind == DRAGONFLY) dragonfly(c, p, s, f) else butterfly(c, p, s, f)
        }
        drawBird(c, p, s)
        if (pond.weather.rain > 0.01f) pond.weather.drawDrops(c, s)
        if (st.visitors && pond.night > 0.3f && season() != 4) {
            val k = ((pond.night - 0.3f) / 0.7f).coerceIn(0f, 1f)
            for (i in 0 until FF) {
                val glow = (0.5f + 0.5f * sin(fph[i] * 2.2f + i)).let { it * it }
                p.color = 0xFFD8F25C.toInt()
                p.alpha = (60 * glow * k).toInt(); c.drawCircle(fx[i], fy[i], d * 7f, p)
                p.alpha = (120 * glow * k).toInt(); c.drawCircle(fx[i], fy[i], d * 3.2f, p)
                p.color = 0xFFFFFFE0.toInt(); p.alpha = (230 * glow * k).toInt(); c.drawCircle(fx[i], fy[i], d * 1.3f, p)
            }
        }
    }

    private val sv2 = FloatArray(2)

    private fun dragonfly(c: Canvas, p: Paint, s: Paint, f: Flyer) {
        val L = f.size
        val flying = f.state != 2
        c.save()
        c.translate(f.x, f.y)
        if (side) {
            // side on: long body, wings above it
            c.scale(f.dir, 1f)
            val flick = if (flying) sin(f.phase * 70f) else 0f
            p.color = Color.WHITE
            for (k in 0..1) {
                c.save(); c.rotate(-25f - k * 12f + flick * 28f, L * 0.1f, 0f)
                p.alpha = if (flying) 55 else 80
                rect.set(-L * 0.38f, -L * 0.09f, L * 0.12f, L * 0.03f); c.drawOval(rect, p)
                c.restore()
            }
            s.color = f.col; s.alpha = 255; s.strokeWidth = pond.thick(L * 0.06f)
            c.drawLine(-L * 0.55f, L * 0.02f, L * 0.05f, 0f, s)
            p.color = Palettes.mix(f.col, Color.BLACK, 0.25f); p.alpha = 255
            rect.set(0f, -L * 0.06f, L * 0.22f, L * 0.06f); c.drawOval(rect, p)
            p.color = Palettes.mix(f.col, Color.BLACK, 0.5f)
            c.drawCircle(L * 0.26f, -L * 0.01f, L * 0.05f, p)
            c.restore()
            return
        }
        c.rotate(f.ang * DEG)
        // wings: still when landed, a quick flicker in the air
        val flick = if (flying) sin(f.phase * 80f) else 0f
        val wl = L * 0.5f
        for (k in 0..3) {
            val up = if (k % 2 == 0) -1f else 1f
            val back = k >= 2
            val base = if (back) 100f else 75f
            val angle = up * (base + flick * 10f)
            c.save()
            c.translate(L * (if (back) 0.08f else 0.15f), 0f)
            c.rotate(angle)
            p.color = Color.WHITE; p.alpha = if (flying) 45 + (20 * abs(flick)).toInt() else 70
            rect.set(0f, -L * 0.055f, wl * (if (back) 0.95f else 1f), L * 0.055f); c.drawOval(rect, p)
            s.color = Palettes.mix(f.col, Color.BLACK, 0.5f); s.alpha = 70; s.strokeWidth = pond.thick(max(0.6f, d * 0.35f))
            if (!plain) c.drawLine(0f, 0f, wl * 0.92f, 0f, s)
            if (flying) { p.alpha = 18; c.rotate(up * 10f); c.drawOval(rect, p) }
            c.restore()
        }
        // long thin abdomen with rings
        s.color = f.col; s.alpha = 255; s.strokeWidth = pond.thick(L * 0.065f); s.strokeCap = Paint.Cap.ROUND
        c.drawLine(-L * 0.55f, 0f, L * 0.06f, 0f, s)
        s.color = Palettes.mix(f.col, Color.BLACK, 0.5f); s.strokeWidth = pond.thick(max(0.6f, d * 0.4f))
        if (!plain) for (k in 1..6) { val x = -L * 0.08f * k; c.drawLine(x, -L * 0.03f, x, L * 0.03f, s) }
        // thorax and big eyes
        p.color = Palettes.mix(f.col, Color.BLACK, 0.25f); p.alpha = 255
        rect.set(L * 0.04f, -L * 0.065f, L * 0.24f, L * 0.065f); c.drawOval(rect, p)
        p.color = Palettes.mix(f.col, 0xFF102020.toInt(), 0.55f)
        c.drawCircle(L * 0.28f, -L * 0.045f, L * 0.05f, p); c.drawCircle(L * 0.28f, L * 0.045f, L * 0.05f, p)
        p.color = Color.WHITE; p.alpha = 120
        if (!plain) { c.drawCircle(L * 0.29f, -L * 0.055f, L * 0.014f, p); c.drawCircle(L * 0.29f, L * 0.035f, L * 0.014f, p) }
        c.restore()
    }

    private fun butterfly(c: Canvas, p: Paint, s: Paint, f: Flyer) {
        val L = f.size
        // sitting: the wings open and close slowly
        val flap = if (f.state == 2) 0.35f + 0.55f * (0.5f + 0.5f * sin(f.phase * 1.4f)) else abs(cos(f.phase * 9f))
        c.save()
        c.translate(f.x, f.y)
        if (side) {
            c.scale(f.dir, 1f)
            // seen from the side: the wings go up and down
            val up = -0.2f - 0.8f * flap
            for (k in 0..1) {
                path.rewind()
                path.moveTo(0f, 0f)
                path.lineTo(L * (0.25f - k * 0.3f), L * 0.55f * up)
                path.lineTo(L * (-0.15f - k * 0.2f), L * 0.4f * up)
                path.close()
                p.color = if (k == 0) f.col else Palettes.mix(f.col, Color.BLACK, 0.2f); p.alpha = 235
                c.drawPath(path, p)
            }
            p.color = 0xFF2A2420.toInt(); p.alpha = 255
            rect.set(-L * 0.18f, -L * 0.04f, L * 0.16f, L * 0.04f); c.drawOval(rect, p)
            c.restore()
            return
        }
        c.rotate(f.ang * DEG)
        // from above: the wings look narrower when they fold up
        val w = 0.25f + 0.75f * flap
        for (sideK in intArrayOf(-1, 1)) {
            c.save()
            c.scale(1f, sideK * w)
            // fore wing
            path.rewind()
            path.moveTo(L * 0.05f, 0f)
            path.cubicTo(L * 0.25f, L * 0.2f, L * 0.35f, L * 0.5f, L * 0.05f, L * 0.55f)
            path.cubicTo(-L * 0.12f, L * 0.55f, -L * 0.1f, L * 0.25f, -L * 0.02f, 0f)
            path.close()
            p.color = f.col; p.alpha = 240; c.drawPath(path, p)
            s.color = f.col2; s.alpha = 220; s.strokeWidth = pond.thick(max(1f, L * 0.035f)); if (!plain) c.drawPath(path, s)
            // hind wing
            path.rewind()
            path.moveTo(-L * 0.02f, 0f)
            path.cubicTo(-L * 0.05f, L * 0.3f, -L * 0.3f, L * 0.4f, -L * 0.32f, L * 0.22f)
            path.cubicTo(-L * 0.33f, L * 0.1f, -L * 0.2f, L * 0.03f, -L * 0.1f, 0f)
            path.close()
            p.color = Palettes.mix(f.col, Color.WHITE, 0.15f); c.drawPath(path, p)
            if (!plain) {
                c.drawPath(path, s)
                // spots
                p.color = f.col2; p.alpha = 220
                c.drawCircle(L * 0.08f, L * 0.42f, L * 0.035f, p)
                p.color = Color.WHITE; p.alpha = 200
                c.drawCircle(L * 0.02f, L * 0.47f, L * 0.025f, p)
            }
            c.restore()
        }
        p.color = 0xFF2A2420.toInt(); p.alpha = 255
        rect.set(-L * 0.2f, -L * 0.035f, L * 0.14f, L * 0.035f); c.drawOval(rect, p)
        s.color = 0xFF2A2420.toInt(); s.alpha = 220; s.strokeWidth = pond.thick(max(0.6f, d * 0.4f))
        c.drawLine(L * 0.12f, 0f, L * 0.26f, -L * 0.08f, s); c.drawLine(L * 0.12f, 0f, L * 0.26f, L * 0.08f, s)
        c.restore()
    }

    private fun drawFrog(c: Canvas, p: Paint, s: Paint) {
        val pl = frogOn
        if (pl == null && frogJump < 0f) return
        val L = d * 22f
        var x = frogX; var y = frogY; var k = 1f
        if (frogJump >= 0f) {
            val u = frogJump
            x = frogX + (frogJx - frogX) * u
            y = if (side) frogY - sin(u * PI.toFloat()) * L * 1.6f + (if (u > 0.5f) (u - 0.5f) * L * 0.8f else 0f) else frogY + (frogJy - frogY) * u
            k = if (side) 1f else 1f + 0.45f * sin(u * PI.toFloat())
            if (!side && u > 0.85f) k *= (1f - (u - 0.85f) / 0.15f).coerceIn(0.2f, 1f)
        }
        val green = 0xFF5E9E3C.toInt()
        c.save()
        if (side) {
            val surfaceY = (tank?.surface ?: y) - (pl?.radius ?: L) * 0.14f
            if (frogJump < 0f) { y = surfaceY; frogY = y }
            c.translate(x, y)
            c.scale(if (cos(frogAng * PI.toFloat() / 180f) > 0) 1f else -1f, 1f)
            // side: a hump, a folded back leg, the eye on top, a throat that puffs
            p.color = Palettes.mix(green, Color.BLACK, 0.25f); p.alpha = 255
            rect.set(-L * 0.5f, -L * 0.18f, -L * 0.05f, 0f); c.drawOval(rect, p)
            p.color = green
            path.rewind()
            path.moveTo(-L * 0.45f, 0f)
            path.cubicTo(-L * 0.45f, -L * 0.45f, L * 0.25f, -L * 0.45f, L * 0.42f, -L * 0.08f)
            path.lineTo(L * 0.3f, 0f); path.close()
            c.drawPath(path, p)
            if (croak > 0f) { p.color = 0xFFE8E2B0.toInt(); c.drawCircle(L * 0.25f, -L * 0.02f, L * 0.12f * sin(croak / 0.9f * PI.toFloat()), p) }
            p.color = Palettes.mix(green, Color.WHITE, 0.3f); c.drawCircle(L * 0.18f, -L * 0.3f, L * 0.09f, p)
            p.color = Color.BLACK; c.drawCircle(L * 0.2f, -L * 0.3f, if (blink > 0f) L * 0.015f else L * 0.05f, p)
            c.restore()
            return
        }
        c.translate(x, y)
        c.rotate(frogAng)
        c.scale(k, k)
        // shadow
        p.color = Color.BLACK; p.alpha = (255 * st.shadowDark * 0.6f).toInt()
        rect.set(-L * 0.45f + L * 0.08f, -L * 0.3f + L * 0.08f, L * 0.4f + L * 0.08f, L * 0.3f + L * 0.08f); c.drawOval(rect, p)
        // folded back legs
        p.color = Palettes.mix(green, Color.BLACK, 0.2f); p.alpha = 255
        for (sg in intArrayOf(-1, 1)) {
            rect.set(-L * 0.5f, sg * L * 0.12f - L * 0.13f, -L * 0.05f, sg * L * 0.12f + L * 0.13f)
            c.save(); c.rotate(sg * 25f, -L * 0.25f, sg * L * 0.2f); c.drawOval(rect, p); c.restore()
            // front feet
            c.drawCircle(L * 0.3f, sg * L * 0.26f, L * 0.06f, p)
        }
        // body
        p.color = green
        rect.set(-L * 0.4f, -L * 0.25f, L * 0.42f, L * 0.25f); c.drawOval(rect, p)
        p.color = Palettes.mix(green, Color.WHITE, 0.25f); p.alpha = 160
        rect.set(-L * 0.3f, -L * 0.07f, L * 0.3f, L * 0.07f); if (!plain) c.drawOval(rect, p)
        p.color = Palettes.mix(green, Color.BLACK, 0.45f); p.alpha = 200
        if (!plain) { c.drawCircle(-L * 0.15f, -L * 0.12f, L * 0.04f, p); c.drawCircle(-L * 0.05f, L * 0.14f, L * 0.035f, p); c.drawCircle(-L * 0.25f, L * 0.05f, L * 0.03f, p) }
        // eyes
        for (sg in intArrayOf(-1, 1)) {
            p.color = Palettes.mix(green, Color.WHITE, 0.15f); p.alpha = 255
            c.drawCircle(L * 0.26f, sg * L * 0.15f, L * 0.085f, p)
            p.color = if (blink > 0f) Palettes.mix(green, Color.BLACK, 0.2f) else 0xFF1A1A12.toInt()
            c.drawCircle(L * 0.28f, sg * L * 0.16f, L * 0.05f, p)
        }
        c.restore()
    }

    companion object {
        const val PETAL = 0
        const val LEAF = 1
        const val SNOW = 2
        const val DRAGONFLY = 0
        const val BUTTERFLY = 1
        private const val DEG = 57.29578f
    }
}
