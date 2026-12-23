package eu.kanade.tachiyomi.ui.reader.viewer

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View

// KMK -->
/**
 * 69 mod R2 / P4: GPU picture filters on reader pages, with a strength from 0 to 100.
 * "sharpen" / "strong": unsharp mask in a GPU shader (Android 13+).
 * "smooth": a light blur (Android 12+). "clean": evens out small noise and JPEG squares, lines stay sharp (Android 13+).
 */
object Mod69PageFilter {

    private const val SHARPEN = """
        uniform shader content;
        uniform float amount;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            half4 n = content.eval(p + float2(0, -1)) + content.eval(p + float2(0, 1)) +
                content.eval(p + float2(-1, 0)) + content.eval(p + float2(1, 0));
            half4 s = c + (c * 4.0 - n) * amount;
            return half4(clamp(s.rgb, 0.0, 1.0), c.a);
        }
    """

    private const val CLEAN = """
        uniform shader content;
        uniform float amount;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            float3 sum = c.rgb;
            float total = 1.0;
            for (int y = -2; y <= 2; y++) {
                for (int x = -2; x <= 2; x++) {
                    half4 n = content.eval(p + float2(float(x), float(y)) * 1.5);
                    float d = distance(float3(n.rgb), float3(c.rgb)) / amount;
                    float w = exp(-d * d);
                    sum += n.rgb * w;
                    total += w;
                }
            }
            return half4(half3(sum / total), c.a);
        }
    """

    fun apply(view: View, mode: String, strength: Int, levels: FloatArray?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val part = strength / 100f
        val filter = when (mode) {
            "sharpen", "strong" -> shader(SHARPEN, (if (mode == "strong") 1.2f else 0.6f) * part)
            "clean" -> shader(CLEAN, 0.02f + 0.16f * part)
            "smooth" -> (part * 1.8f).takeIf { it > 0.05f }?.let { RenderEffect.createBlurEffect(it, it, Shader.TileMode.CLAMP) }
            else -> null
        }
        val colours = levels?.let {
            RenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(
                            it[0], 0f, 0f, 0f, it[1],
                            0f, it[2], 0f, 0f, it[3],
                            0f, 0f, it[4], 0f, it[5],
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                ),
            )
        }
        view.setRenderEffect(
            when {
                filter != null && colours != null -> RenderEffect.createChainEffect(filter, colours)
                else -> filter ?: colours
            },
        )
    }

    private fun shader(code: String, amount: Float): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val shader = RuntimeShader(code)
        shader.setFloatUniform("amount", amount)
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }
}
// KMK <--
