package com.gor69.aquarium

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Smooth (near Gaussian) blur done once on a small picture: a "stack blur" in two passes.
 * Much nicer than scaling down and up, and it costs nothing per frame because the result is kept.
 */
object Blur {
    fun stack(bmp: Bitmap, radius: Int) {
        if (radius < 1) return
        val w = bmp.width
        val h = bmp.height
        val pix = IntArray(w * h)
        bmp.getPixels(pix, 0, w, 0, 0, w, h)
        // premultiply, so see-through edges don't turn dark
        for (i in pix.indices) {
            val p = pix[i]; val al = p ushr 24
            if (al < 255) pix[i] = (al shl 24) or ((((p shr 16) and 0xff) * al / 255) shl 16) or ((((p shr 8) and 0xff) * al / 255) shl 8) or ((p and 0xff) * al / 255)
        }
        val a = IntArray(w * h); val r = IntArray(w * h); val g = IntArray(w * h); val b = IntArray(w * h)
        val div = radius * 2 + 1
        val sum = (div + 1) / 2
        val dv = IntArray(256 * sum * sum) { it / (sum * sum) }
        val stack = Array(div) { IntArray(4) }
        val wm = w - 1
        val hm = h - 1
        // horizontal
        for (y in 0 until h) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            var ia = 0; var ir = 0; var ig = 0; var ib = 0
            var oa = 0; var or2 = 0; var og = 0; var ob = 0
            val yw = y * w
            for (i in -radius..radius) {
                val p = pix[yw + min(wm, max(i, 0))]
                val sir = stack[i + radius]
                sir[0] = p ushr 24; sir[1] = (p shr 16) and 0xff; sir[2] = (p shr 8) and 0xff; sir[3] = p and 0xff
                val rbs = radius + 1 - kotlin.math.abs(i)
                sa += sir[0] * rbs; sr += sir[1] * rbs; sg += sir[2] * rbs; sb += sir[3] * rbs
                if (i > 0) { ia += sir[0]; ir += sir[1]; ig += sir[2]; ib += sir[3] } else { oa += sir[0]; or2 += sir[1]; og += sir[2]; ob += sir[3] }
            }
            var sp = radius
            for (x in 0 until w) {
                val i = yw + x
                a[i] = dv[min(sa, dv.size - 1)]; r[i] = dv[min(sr, dv.size - 1)]; g[i] = dv[min(sg, dv.size - 1)]; b[i] = dv[min(sb, dv.size - 1)]
                sa -= oa; sr -= or2; sg -= og; sb -= ob
                var start = sp - radius + div
                var sir = stack[start % div]
                oa -= sir[0]; or2 -= sir[1]; og -= sir[2]; ob -= sir[3]
                val p = pix[yw + min(x + radius + 1, wm)]
                sir[0] = p ushr 24; sir[1] = (p shr 16) and 0xff; sir[2] = (p shr 8) and 0xff; sir[3] = p and 0xff
                ia += sir[0]; ir += sir[1]; ig += sir[2]; ib += sir[3]
                sa += ia; sr += ir; sg += ig; sb += ib
                sp = (sp + 1) % div
                sir = stack[sp]
                oa += sir[0]; or2 += sir[1]; og += sir[2]; ob += sir[3]
                ia -= sir[0]; ir -= sir[1]; ig -= sir[2]; ib -= sir[3]
                start = 0
            }
        }
        // vertical
        for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            var ia = 0; var ir = 0; var ig = 0; var ib = 0
            var oa = 0; var or2 = 0; var og = 0; var ob = 0
            for (i in -radius..radius) {
                val yi = min(hm, max(i, 0)) * w + x
                val sir = stack[i + radius]
                sir[0] = a[yi]; sir[1] = r[yi]; sir[2] = g[yi]; sir[3] = b[yi]
                val rbs = radius + 1 - kotlin.math.abs(i)
                sa += sir[0] * rbs; sr += sir[1] * rbs; sg += sir[2] * rbs; sb += sir[3] * rbs
                if (i > 0) { ia += sir[0]; ir += sir[1]; ig += sir[2]; ib += sir[3] } else { oa += sir[0]; or2 += sir[1]; og += sir[2]; ob += sir[3] }
            }
            var sp = radius
            for (y in 0 until h) {
                val i = y * w + x
                val na = dv[min(sa, dv.size - 1)]
                pix[i] = (na shl 24) or (min(na, dv[min(sr, dv.size - 1)]) shl 16) or (min(na, dv[min(sg, dv.size - 1)]) shl 8) or min(na, dv[min(sb, dv.size - 1)])
                sa -= oa; sr -= or2; sg -= og; sb -= ob
                var sir = stack[(sp - radius + div) % div]
                oa -= sir[0]; or2 -= sir[1]; og -= sir[2]; ob -= sir[3]
                val yi = min(y + radius + 1, hm) * w + x
                sir[0] = a[yi]; sir[1] = r[yi]; sir[2] = g[yi]; sir[3] = b[yi]
                ia += sir[0]; ir += sir[1]; ig += sir[2]; ib += sir[3]
                sa += ia; sr += ir; sg += ig; sb += ib
                sp = (sp + 1) % div
                sir = stack[sp]
                oa += sir[0]; or2 += sir[1]; og += sir[2]; ob += sir[3]
                ia -= sir[0]; ir -= sir[1]; ig -= sir[2]; ib -= sir[3]
            }
        }
        for (i in pix.indices) {
            val p = pix[i]; val al = p ushr 24
            pix[i] = if (al == 0) 0 else if (al == 255) p else (al shl 24) or (min(255, ((p shr 16) and 0xff) * 255 / al) shl 16) or (min(255, ((p shr 8) and 0xff) * 255 / al) shl 8) or min(255, (p and 0xff) * 255 / al)
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h)
    }

    /** color matrix for the deep water look: less color, mixed toward [water], a bit darker; [k] 0..1 */
    fun water(water: Int, k: Float): android.graphics.ColorMatrix {
        val cm = android.graphics.ColorMatrix().apply { setSaturation(1f - 0.55f * k) }
        val f = 0.6f * k
        val dark = 1f - 0.15f * k
        val tint = android.graphics.ColorMatrix(floatArrayOf(
            (1f - f) * dark, 0f, 0f, 0f, android.graphics.Color.red(water) * f,
            0f, (1f - f) * dark, 0f, 0f, android.graphics.Color.green(water) * f,
            0f, 0f, (1f - f) * dark, 0f, android.graphics.Color.blue(water) * f,
            0f, 0f, 0f, 1f, 0f,
        ))
        cm.postConcat(tint)
        return cm
    }
}
