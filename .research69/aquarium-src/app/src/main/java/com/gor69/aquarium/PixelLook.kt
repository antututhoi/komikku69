package com.gor69.aquarium

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * The real pixel look (v14): everything is drawn with few, flat, solid shapes made for dots.
 *
 * The koi patches, the way colors get deeper with the depth, the flat lotus leaves and flowers and
 * the bending ripples are adapted from Nagomi by Mayank Kadam.
 * Required Notice: Copyright 2026 Mayank Kadam (https://github.com/msk1039)
 * License: https://polyformproject.org/licenses/noncommercial/1.0.0
 */
object Pix {
    /**
     * A color for the pixel look: richer than the soft colors of the detailed look, white becomes
     * cream (a white fish without an outline would vanish on a white app), and [deep] (0 near the
     * surface .. 1 far down) makes it darker, greyer and a little blue-green.
     */
    fun tone(col: Int, deep: Float = 0f): Int {
        var r = Color.red(col) / 255f
        var g = Color.green(col) / 255f
        var b = Color.blue(col) / 255f
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val pale = if (hi > 0.7f) (1f - (hi - lo) / 0.16f).coerceIn(0f, 1f) * ((hi - 0.7f) / 0.2f).coerceIn(0f, 1f) else 0f
        // pale = white-ish: cream
        r += (hi * 0.93f - r) * pale; g += (hi * 0.86f - g) * pale; b += (hi * 0.72f - b) * pale
        val light = r * 0.2126f + g * 0.7152f + b * 0.0722f
        val sat = (1.28f - 0.28f * pale) * (1f - 0.26f * deep)
        val bright = 0.95f * (1f - 0.36f * deep)
        r = (light + (r - light) * sat) * bright * (1f - 0.26f * deep)
        g = (light + (g - light) * sat) * bright * (1f - 0.1f * deep)
        b = (light + (b - light) * sat) * bright * (1f - 0.12f * deep)
        return Color.argb(255, (r * 255).toInt().coerceIn(0, 255), (g * 255).toInt().coerceIn(0, 255), (b * 255).toInt().coerceIn(0, 255))
    }

    /** z (1 = at the surface) -> how deep it looks, 0..1, soft at both ends */
    fun deep(z: Float): Float {
        val u = ((0.72f - z) / 0.62f).coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }

    /** bold koi patches: position along the body, length, width, sideways, color (0 = first, 1 = second) */
    private val KOHAKU = floatArrayOf(0.17f, 0.09f, 0.74f, 0.04f, 0f, 0.48f, 0.115f, 0.69f, -0.12f, 0f, 0.76f, 0.085f, 0.62f, 0.16f, 0f)
    private val SANKE = floatArrayOf(0.19f, 0.095f, 0.7f, 0.04f, 0f, 0.58f, 0.105f, 0.66f, -0.14f, 0f, 0.38f, 0.045f, 0.3f, 0.38f, 1f, 0.79f, 0.04f, 0.28f, -0.36f, 1f)
    private val SHOWA = floatArrayOf(0.15f, 0.082f, 0.63f, -0.05f, 0f, 0.53f, 0.092f, 0.58f, 0.17f, 0f, 0.32f, 0.09f, 0.72f, 0.1f, 1f, 0.73f, 0.105f, 0.67f, -0.14f, 1f)
    private val TANCHO = floatArrayOf(0.1f, 0.07f, 0.6f, 0f, 0f)
    private val CALICO = floatArrayOf(0.2f, 0.09f, 0.68f, 0.08f, 0f, 0.5f, 0.09f, 0.6f, -0.18f, 0f, 0.77f, 0.074f, 0.54f, 0.22f, 0f)

    fun patches(p: Pattern): FloatArray? = when (p) {
        Pattern.KOHAKU -> KOHAKU
        Pattern.SANKE -> SANKE
        Pattern.SHOWA -> SHOWA
        Pattern.TANCHO -> TANCHO
        Pattern.CALICO -> CALICO
        else -> null
    }

    // ---- lotus leaves: base, light side, shaded side, veins, middle
    val PADS = arrayOf(
        intArrayOf(0xFF23623A.toInt(), 0xFF347445.toInt(), 0xFF15402B.toInt(), 0xFF0F3221.toInt(), 0xFF19492D.toInt()),
        intArrayOf(0xFF1D5534.toInt(), 0xFF2C683C.toInt(), 0xFF123626.toInt(), 0xFF0D2C1C.toInt(), 0xFF153F28.toInt()),
        intArrayOf(0xFF2F6E34.toInt(), 0xFF458540.toInt(), 0xFF1C4A28.toInt(), 0xFF133A1E.toInt(), 0xFF22552C.toInt()),
    )
    /** lotus flowers: outer petals, inner petals, light petals */
    val FLOWERS = arrayOf(
        intArrayOf(0xFFE25267.toInt(), 0xFFFF8D9A.toInt(), 0xFFFFC0C2.toInt()),
        intArrayOf(0xFFD03C69.toInt(), 0xFFF4799D.toInt(), 0xFFFFB7CA.toInt()),
        intArrayOf(0xFFEAD9DE.toInt(), 0xFFFFF4F2.toInt(), 0xFFF7B9C6.toInt()),
        intArrayOf(0xFFF08A78.toInt(), 0xFFFFB79C.toInt(), 0xFFFFDCC2.toInt()),
    )
    const val FLOWER_MID = 0xFFE2820F.toInt()
    const val FLOWER_DARK = 0xFF7C2708.toInt()
    /** duckweed: base, light, shade, middle */
    val WEED = arrayOf(
        intArrayOf(0xFF2F9A1B.toInt(), 0xFF5CCB30.toInt(), 0xFF145613.toInt(), 0xFF97DD3A.toInt()),
        intArrayOf(0xFF43AB22.toInt(), 0xFF78D836.toInt(), 0xFF1C6414.toInt(), 0xFFAAE24A.toInt()),
    )
}

/**
 * Ripples that bend the picture under them, dot by dot: every ring looks up its dots a little
 * further in or out, like light bending in a real ring of water. Works on the small pixel picture
 * and only on the square around each ring, so it stays light.
 */
class Refract {
    private var src = IntArray(0)
    private var out = IntArray(0)

    /** a ring with its middle at ([cx], [cy]) and radius [rad]; [band] = its thickness, [amp] = how strong (all in dots) */
    fun ring(bmp: Bitmap, cx: Float, cy: Float, rad: Float, band: Float, amp: Float) {
        if (amp < 0.45f) return
        val reach = rad + band * 3.4f
        val x0 = max(0, (cx - reach).toInt())
        val y0 = max(0, (cy - reach).toInt())
        val x1 = min(bmp.width, (cx + reach).toInt() + 2)
        val y1 = min(bmp.height, (cy + reach).toInt() + 2)
        val w = x1 - x0
        val h = y1 - y0
        if (w < 3 || h < 3) return
        if (src.size < w * h) { src = IntArray(w * h); out = IntArray(w * h) }
        bmp.getPixels(src, 0, w, x0, y0, w, h)
        val inner = max(0f, rad - band * 3.4f)
        val in2 = inner * inner
        val out2 = reach * reach
        for (y in 0 until h) {
            val dy = y + y0 + 0.5f - cy
            val row = y * w
            for (x in 0 until w) {
                val dx = x + x0 + 0.5f - cx
                val d2 = dx * dx + dy * dy
                if (d2 < in2 || d2 > out2) { out[row + x] = src[row + x]; continue }
                val d = max(0.001f, sqrt(d2))
                val sd = d - rad
                val k = exp(-abs(sd) / band) * amp * (if (sd < 0f) -1f else 1f) / d
                val sx = (x + dx * k + 0.5f).toInt().coerceIn(0, w - 1)
                val sy = (y + dy * k + 0.5f).toInt().coerceIn(0, h - 1)
                out[row + x] = src[sy * w + sx]
            }
        }
        bmp.setPixels(out, 0, w, x0, y0, w, h)
    }
}
