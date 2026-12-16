package com.gor69.aquarium

import android.content.Context
import android.content.SharedPreferences

data class AquaSettings(
    val count: Int,
    val size: Float,
    val fps: Int,
    /** whole layer opacity, 0.2..0.8 (Android blocks touches through layers above 0.8) */
    val opacity: Float,
    val palette: String,
    val pauseInSaver: Boolean,
    /** your own fish colors (used when palette = "Custom") */
    val custom: List<Int>,
    /** "System", "Light" or "Black" (settings screen only) */
    val theme: String,
) {
    /** colors the fish are drawn with */
    val colors: IntArray
        get() = if (palette == "Custom" && custom.isNotEmpty()) custom.toIntArray() else Palettes.colors(palette)

    companion object {
        const val PREFS = "aquarium69"
        const val MAX_OPACITY = 0.8f

        val DEFAULT_CUSTOM = listOf(0xFF7FD8E6.toInt(), 0xFFFFB37A.toInt(), 0xFFF2F2F2.toInt())

        fun defaults() = AquaSettings(8, 1f, 30, 0.6f, "Ocean", true, DEFAULT_CUSTOM, "System")

        fun encode(c: List<Int>) = c.joinToString(",") { Integer.toHexString(it) }

        fun decode(s: String?): List<Int> =
            s?.split(',')?.mapNotNull { it.trim().takeIf { t -> t.isNotEmpty() }?.toLongOrNull(16)?.toInt() }
                ?.take(8) ?: emptyList()

        fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun load(c: Context): AquaSettings {
            val p = prefs(c)
            val d = defaults()
            return AquaSettings(
                count = p.getInt("count", d.count).coerceIn(1, 40),
                size = p.getFloat("size", d.size).coerceIn(0.5f, 2f),
                fps = p.getInt("fps", d.fps).let { if (it == 60) 60 else 30 },
                opacity = p.getFloat("opacity", d.opacity).coerceIn(0.2f, MAX_OPACITY),
                palette = p.getString("palette", d.palette) ?: d.palette,
                pauseInSaver = p.getBoolean("pauseInSaver", d.pauseInSaver),
                custom = decode(p.getString("custom", null)).ifEmpty { DEFAULT_CUSTOM },
                theme = p.getString("theme", d.theme) ?: d.theme,
            )
        }
    }
}
