package com.gor69.aquarium

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The weather over the pond: its colors, rain and wind. A change of weather blends in slowly.
 * (The idea of weather looks and rain rings comes from Nagomi by Mayank Kadam, see Schools.kt.)
 * Over other apps it only touches our own picture; clouds and dark edges are for the wallpaper.
 */
class Weather(private val pond: Pond) {
    private val rnd = Random(System.nanoTime())
    /** what is seen now: red, green, blue, color strength, contrast, rain, wind, clouds */
    private val cur = FloatArray(8).also { LOOKS[0].copyInto(it) }
    private var first = true
    private var autoNow = 0
    private var autoT = 0f

    val rain get() = cur[5]
    val clouds get() = cur[7]

    /** the weather that is on now (Auto picks one for a few minutes) */
    val kind get() = if (pond.settings.weather == AUTO) autoNow else pond.settings.weather

    // ---- wind: gusts that come and go, slowly turning
    var windX = 0f
        private set
    var windY = 0f
        private set
    private var time = rnd.nextFloat() * 500f

    fun update(dt: Float) {
        time += dt
        val st = pond.settings
        if (st.weather == AUTO) {
            autoT -= dt
            if (autoT <= 0f) {
                autoT = 180f + rnd.nextFloat() * 300f
                var k = autoNow
                while (k == autoNow) k = AUTO_PICK[rnd.nextInt(AUTO_PICK.size)]
                autoNow = k
            }
        }
        val goal = LOOKS[kind]
        val k = if (first) 1f else 1f - Math.exp(-dt / 1.8).toFloat()
        first = false
        for (i in cur.indices) {
            cur[i] += (goal[i] - cur[i]) * k
            if (abs(goal[i] - cur[i]) < 0.002f) cur[i] = goal[i]
        }
        val level = st.wind / 10f * 0.8f + cur[6]
        val gust = max(0f, sin(time * 0.23f) * 0.6f + sin(time * 0.61f + 1.3f) * 0.4f)
        val a = sin(time * 0.017f) * 2.6f + 0.4f
        val w = level * (0.15f + gust)
        windX = cos(a) * w
        windY = if (st.side) 0f else sin(a) * w
        updateRain(dt)
    }

    /** changes whenever the colors change enough to be seen */
    val colorKey: Int
        get() {
            var h = 0
            for (i in 0..4) h = h * 211 + (cur[i] * 100f + 0.5f).toInt()
            return h
        }
    val plain: Boolean get() { for (i in 0..4) if (abs(cur[i] - 1f) > 0.004f) return false; return true }

    /** puts the weather's colors on top of [m] */
    fun colors(m: ColorMatrix) {
        val s = ColorMatrix().apply { setSaturation(cur[3]) }
        val k = cur[4]
        val o = (1f - k) * 118f
        s.postConcat(ColorMatrix(floatArrayOf(
            cur[0] * k, 0f, 0f, 0f, o,
            0f, cur[1] * k, 0f, 0f, o,
            0f, 0f, cur[2] * k, 0f, o,
            0f, 0f, 0f, 1f, 0f)))
        m.postConcat(s)
    }

    // ------------------------------------------------------------ rain

    private val rx = FloatArray(N); private val ry = FloatArray(N); private val age = FloatArray(N); private val size = FloatArray(N)
    private val on = BooleanArray(N)
    private var owed = 0f

    private fun updateRain(dt: Float) {
        val st = pond.settings
        for (i in 0 until N) if (on[i]) { age[i] += dt; if (age[i] > FALL + RING) on[i] = false }
        if (rain < 0.03f || pond.width <= 2f) return
        val d = pond.density
        // as many drops for the same piece of water, whatever the area is
        val part = (if (st.side) pond.width * d * 420f else pond.width * pond.height) / (d * d * 411f * 914f)
        owed += rain * 26f * st.rainAmount / 5f * part.coerceIn(0.05f, 1.3f) * dt
        var guard = 0
        while (owed >= 1f && guard++ < 12) {
            owed -= 1f
            for (i in 0 until N) if (!on[i]) {
                on[i] = true; age[i] = -rnd.nextFloat() * 0.05f
                size[i] = d * (6f + rnd.nextFloat() * 8f)
                if (st.side) { rx[i] = pond.left + rnd.nextFloat() * pond.width; ry[i] = 0f }
                else { val p = pond.randomPoint(rnd, 0f); rx[i] = p[0]; ry[i] = p[1] }
                break
            }
        }
    }

    private val oval = RectF()

    /** the small rings where drops hit the water (under the plants) */
    fun drawRings(c: Canvas, s: Paint) {
        val d = pond.density
        val side = pond.settings.side
        val tank = pond.life.tank
        s.color = RAIN
        for (i in 0 until N) if (on[i] && age[i] > FALL) {
            val u = ((age[i] - FALL) / RING).coerceIn(0f, 1f)
            val r = size[i] * sqrt(u) + d
            s.strokeWidth = if (pond.art) pond.artPx else max(1f, d * 1.15f * (1f - 0.6f * u))
            s.alpha = ((if (pond.art) 235 else 230) * (1f - u)).toInt()
            if (side) {
                val y = (tank ?: return).let { it.surface + it.waveAt(rx[i]) }
                oval.set(rx[i] - r, y - r * 0.16f, rx[i] + r, y + r * 0.16f)
                c.drawOval(oval, s)
                // two tiny drops jump up
                if (u < 0.5f) for (k in -1..1 step 2) { val q = u * 2f; c.drawPoint(rx[i] + k * r * 0.6f, y - d * 7f * 4f * q * (1f - q), s) }
            } else {
                c.drawCircle(rx[i], ry[i], r, s)
                if (u in 0.12f..0.8f && !pond.art) { s.alpha /= 2; c.drawCircle(rx[i], ry[i], r * 0.5f, s) }
            }
        }
    }

    /** the falling drops, seen for a moment before they hit (above everything) */
    fun drawDrops(c: Canvas, s: Paint) {
        val d = pond.density
        val side = pond.settings.side
        val tank = pond.life.tank
        s.color = RAIN
        s.strokeWidth = if (pond.art) pond.artPx else max(1f, d * 1.1f)
        val lean = (windX * 9f).coerceIn(-9f, 9f) + 3f
        for (i in 0 until N) if (on[i] && age[i] in 0f..FALL) {
            val u = age[i] / FALL
            s.alpha = if (pond.art) 220 else 190
            val y1 = if (side) (tank ?: return).let { pond.top + (it.surface - pond.top) * u } else ry[i] - d * 46f * (1f - u)
            val x1 = rx[i] - lean * d * (1f - u)
            c.drawLine(x1 - lean * d * 0.28f, y1 - d * 12f, x1, y1, s)
        }
    }

    companion object {
        const val AUTO = 7
        private const val N = 90
        private const val FALL = 0.14f
        private const val RING = 0.75f
        private const val RAIN = 0xFFDDF1FB.toInt()
        val NAMES = listOf("Clear", "Sunny", "Golden evening", "Cloudy", "Misty", "Rain", "Storm", "Auto (changes by itself)")
        private val AUTO_PICK = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 5, 5, 6)
        /** red, green, blue, color strength, contrast, rain, wind, clouds */
        private val LOOKS = arrayOf(
            floatArrayOf(1f, 1f, 1f, 1f, 1f, 0f, 0f, 0f),
            floatArrayOf(1.07f, 1.04f, 0.95f, 1.16f, 1.06f, 0f, 0f, 0.12f),
            floatArrayOf(1.1f, 0.96f, 0.78f, 1.1f, 1.03f, 0f, 0.05f, 0.15f),
            floatArrayOf(0.9f, 0.94f, 0.98f, 0.8f, 0.95f, 0f, 0.2f, 0.8f),
            floatArrayOf(1.02f, 1.05f, 1.06f, 0.62f, 0.74f, 0f, 0f, 0.4f),
            floatArrayOf(0.82f, 0.9f, 0.98f, 0.78f, 0.96f, 0.55f, 0.3f, 0.9f),
            floatArrayOf(0.68f, 0.77f, 0.9f, 0.7f, 1f, 1f, 0.9f, 1f),
        )
    }
}

/**
 * The water itself, for the live wallpaper and the screen saver (over other apps it would hide them):
 * lighter in the shallow middle, deeper and darker to the edges, with specks floating in it.
 */
class SceneWater(private val pond: Pond) {
    private var bmp: Bitmap? = null
    private var key = ""
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = Rect()
    private val rnd = Random(69)
    private val sx = FloatArray(S) { rnd.nextFloat() }
    private val sy = FloatArray(S) { rnd.nextFloat() }
    private val dot = Paint()
    private val shade = Paint(Paint.FILTER_BITMAP_FLAG)
    private var cloud: Bitmap? = null
    private val cloudAt = RectF()

    fun draw(c: Canvas, w: Int, h: Int, color: Int, block: Int) {
        val side = pond.settings.side
        val k = "$w|$h|$color|$block|$side"
        if (k != key) { key = k; bmp = make(w, h, color, block, side) }
        val f = pond.life.dayTint()?.colorFilter
        p.colorFilter = f
        p.isFilterBitmap = block <= 1
        dst.set(0, 0, w, h)
        c.drawBitmap(bmp!!, null, dst, p)
        // specks drift with a slow current
        val d = pond.density
        dot.color = Palettes.mix(color, Color.WHITE, 0.45f)
        val t = pond.time
        val r = if (block > 1) block.toFloat() else d * 1.1f
        for (i in 0 until S) {
            val z = 0.4f + 0.6f * ((i * 37) % 100) / 100f
            var x = (sx[i] + t * 0.0022f * z + sin(t * 0.11f + i) * 0.012f) % 1f
            var y = (sy[i] + sin(t * 0.09f + i * 2f) * 0.015f + 1f) % 1f
            if (block > 1) { x = (x * w / block).toInt() * block / w.toFloat(); y = (y * h / block).toInt() * block / h.toFloat() }
            dot.alpha = (70 * z).toInt()
            c.drawRect(x * w, y * h, x * w + r * z, y * h + r * z, dot)
        }
    }

    /** soft shade of clouds passing over the whole pond */
    fun drawClouds(c: Canvas, w: Int, h: Int, amount: Float) {
        if (amount < 0.03f) return
        val b = cloud ?: Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also {
            val q = Paint()
            q.shader = RadialGradient(32f, 32f, 32f, intArrayOf(0xFF000814.toInt(), 0x90000814.toInt(), 0x00000814), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            Canvas(it).drawRect(0f, 0f, 64f, 64f, q)
            cloud = it
        }
        val big = hypot(w.toFloat(), h.toFloat())
        shade.alpha = (62 * amount).toInt()
        for (i in 0..3) {
            val u = ((pond.time * 0.0042f * (1f + 0.2f * i) + i * 0.27f) % 1f)
            val x = -big * 0.4f + u * (w + big * 0.8f)
            val y = h * (0.12f + 0.26f * i) + sin(pond.time * 0.02f + i) * h * 0.05f
            val r = big * (0.2f + 0.05f * ((i * 3) % 4))
            cloudAt.set(x - r * 1.4f, y - r * 0.8f, x + r * 1.4f, y + r * 0.8f)
            c.drawBitmap(b, null, cloudAt, shade)
        }
    }

    private fun make(w: Int, h: Int, color: Int, block: Int, side: Boolean): Bitmap {
        val q = if (block > 1) block * 2 else 12
        val bw = max(2, w / q); val bh = max(2, h / q)
        val px = IntArray(bw * bh)
        val light = Palettes.mix(color, 0xFF4FA39A.toInt(), 0.34f)
        val dark = Palettes.mix(color, 0xFF020A10.toInt(), 0.45f)
        for (y in 0 until bh) for (x in 0 until bw) {
            val u = x / (bw - 1f) * 2f - 1f
            val v = y / (bh - 1f) * 2f - 1f
            // the shallow part is not a perfect round: soft bumps
            val n = 0.09f * sin(u * 3.1f + v * 2.3f) + 0.07f * sin(v * 5.2f - u * 1.7f + 1f) + 0.04f * sin(u * 8f + v * 6f)
            var deep = if (side) (v + 1f) / 2f + n * 0.5f else sqrt(u * u * 0.8f + v * v * 0.75f) * 0.86f + n
            // in the pixel look the colors go in clear steps
            if (block > 1) deep = Math.round(deep * 9f) / 9f
            deep = deep.coerceIn(0f, 1f)
            px[y * bw + x] = (if (deep < 0.5f) Palettes.mix(light, color, deep * 2f) else Palettes.mix(color, dark, deep * 2f - 1f)) or 0xFF000000.toInt()
        }
        return Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888)
    }

    private companion object { const val S = 46 }
}
