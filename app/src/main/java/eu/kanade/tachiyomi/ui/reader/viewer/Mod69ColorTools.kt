package eu.kanade.tachiyomi.ui.reader.viewer

import android.graphics.ColorMatrix
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// KMK -->
/** 69 mod P4: colour correction for everything in the reader. Values go from -100 to 100, 0 changes nothing. */
object Mod69ColorTools {

    /** Tools that work on every Android version. */
    val simple = listOf("brightness", "contrast", "lightness", "saturation", "hue", "warm", "sepia")

    /** Tools that need a shader (Android 13). */
    val balance = listOf("shadows", "mid", "high").flatMap { part -> listOf("r", "g", "b").map { "${part}_$it" } }
    val shader = listOf("gamma") + balance
    val all = simple + shader

    val hasShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Tools that only go up from 0. */
    val oneSided = setOf("warm", "sepia")

    fun changes(preferences: ReaderPreferences): Flow<Unit> = combine(
        all.map { preferences.mod69Color(it).changes().map { } } +
            preferences.mod69ColorOn().changes().map { } + preferences.mod69ColorKeep().changes().map { },
    ) { }

    /** The simple tools as one matrix, or null when nothing is changed. */
    fun matrix(preferences: ReaderPreferences): ColorMatrix? {
        if (!preferences.mod69ColorOn().get()) return null
        val value = simple.associateWith { preferences.mod69Color(it).get() / 100f }
        if (value.values.all { it == 0f }) return null
        val out = ColorMatrix()

        fun add(vararg m: Float) = out.postConcat(ColorMatrix(m))

        fun scale(r: Float, g: Float, b: Float, plus: Float = 0f) = add(
            r, 0f, 0f, 0f, plus,
            0f, g, 0f, 0f, plus,
            0f, 0f, b, 0f, plus,
            0f, 0f, 0f, 1f, 0f,
        )
        value.getValue("saturation").takeIf { it != 0f }?.let { out.postConcat(ColorMatrix().apply { setSaturation(1f + it) }) }
        value.getValue("hue").takeIf { it != 0f }?.let {
            val angle = it * Math.PI.toFloat()
            val c = cos(angle)
            val s = sin(angle)
            add(
                0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        }
        value.getValue("contrast").takeIf { it != 0f }?.let {
            val k = if (it > 0f) 1f + it * 2f else 1f + it * 0.9f
            scale(k, k, k, (1f - k) * 127.5f)
        }
        value.getValue("brightness").takeIf { it != 0f }?.let { scale(1f, 1f, 1f, it * 127.5f) }
        value.getValue("lightness").takeIf { it != 0f }?.let {
            val k = 1f - abs(it) * 0.9f
            scale(k, k, k, if (it > 0f) (1f - k) * 255f else 0f)
        }
        value.getValue("sepia").takeIf { it > 0f }?.let {
            val k = 1f - it
            add(
                k + it * 0.393f, it * 0.769f, it * 0.189f, 0f, 0f,
                it * 0.349f, k + it * 0.686f, it * 0.168f, 0f, 0f,
                it * 0.272f, it * 0.534f, k + it * 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        }
        value.getValue("warm").takeIf { it > 0f }?.let { scale(1f, 1f - it * 0.25f, 1f - it * 0.7f) }
        return out
    }

    private const val SHADER = """
        uniform shader content;
        uniform float gamma;
        uniform float keep;
        uniform float3 dark;
        uniform float3 middle;
        uniform float3 light;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            if (c.a <= 0.0) return c;
            float3 v = c.rgb / c.a;
            float3 w = float3(0.299, 0.587, 0.114);
            float l = dot(v, w);
            float d = 1.0 - smoothstep(0.0, 0.5, l);
            float h = smoothstep(0.5, 1.0, l);
            v = clamp(v + dark * d + middle * (1.0 - d - h) + light * h, 0.0, 1.0);
            if (keep > 0.5) v = clamp(v + (l - dot(v, w)), 0.0, 1.0);
            v = pow(v, float3(1.0 / gamma));
            return half4(half3(v) * c.a, c.a);
        }
    """

    fun applyShader(view: View, preferences: ReaderPreferences) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val value = shader.associateWith { preferences.mod69Color(it).get() / 100f }
        if (!preferences.mod69ColorOn().get() || value.values.all { it == 0f }) {
            view.setRenderEffect(null)
            return
        }
        val effect = RuntimeShader(SHADER)
        val gamma = value.getValue("gamma")
        effect.setFloatUniform("gamma", if (gamma >= 0f) 1f + gamma * 1.5f else 1f + gamma * 0.7f)
        effect.setFloatUniform("keep", if (preferences.mod69ColorKeep().get()) 1f else 0f)
        listOf("dark" to "shadows", "middle" to "mid", "light" to "high").forEach { (uniform, part) ->
            effect.setFloatUniform(
                uniform,
                value.getValue("${part}_r") * 0.35f,
                value.getValue("${part}_g") * 0.35f,
                value.getValue("${part}_b") * 0.35f,
            )
        }
        view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(effect, "content"))
    }
}
// KMK <--
