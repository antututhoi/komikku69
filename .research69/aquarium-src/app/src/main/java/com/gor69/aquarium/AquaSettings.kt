package com.gor69.aquarium

import android.content.Context
import android.content.SharedPreferences

data class AquaSettings(
    val count: Int,
    val size: Float,
    val fps: Int,
    /** 0.2..1. Normal mode is held at 0.8 (Android blocks touches through more solid layers). */
    val opacity: Float,
    val palette: String,
    val pauseInSaver: Boolean,
    /** your own fish colors (used when palette = "Custom") */
    val custom: List<Int>,
    /** "System", "Light" or "Black" (settings screen only) */
    val theme: String,
    /** fish types that may appear */
    val species: List<Species>,
    val shadowOn: Boolean,
    /** dp */
    val shadowDist: Float,
    /** dp */
    val shadowBlur: Float,
    /** 0..1 */
    val shadowDark: Float,
    /** draw through the accessibility service: 100% visible and touches still pass */
    val fullMode: Boolean,
    /** user pressed Start */
    val running: Boolean,
) {
    /** colors for tinted color sets (null = natural colors) */
    val colors: IntArray?
        get() = when (palette) {
            "Natural" -> null
            "Custom" -> custom.toIntArray().takeIf { it.isNotEmpty() } ?: Palettes.colors("Ocean")
            else -> Palettes.colors(palette)
        }

    /** what decides the fish themselves (rebuild when it changes) */
    fun fishKey() = "$count|$size|$palette|${encode(custom)}|${species.joinToString(",")}"

    companion object {
        const val PREFS = "aquarium69"
        const val NORMAL_MAX_OPACITY = 0.8f

        val DEFAULT_CUSTOM = listOf(0xFF7FD8E6.toInt(), 0xFFFFB37A.toInt(), 0xFFF2F2F2.toInt())

        fun encode(c: List<Int>) = c.joinToString(",") { Integer.toHexString(it) }

        fun decode(s: String?): List<Int> =
            s?.split(',')?.mapNotNull { it.trim().takeIf { t -> t.isNotEmpty() }?.toLongOrNull(16)?.toInt() }
                ?.take(8) ?: emptyList()

        fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun load(c: Context): AquaSettings {
            val p = prefs(c)
            val sp = (p.getString("species", null) ?: Species.entries.joinToString(",") { it.name })
                .split(',').mapNotNull { Species.byName(it.trim()) }
            return AquaSettings(
                count = p.getInt("count", 10).coerceIn(1, 40),
                size = p.getFloat("size", 1f).coerceIn(0.5f, 2f),
                fps = p.getInt("fps", 30).let { if (it == 60) 60 else 30 },
                opacity = p.getFloat("opacity", 0.8f).coerceIn(0.2f, 1f),
                palette = p.getString("palette", "Natural") ?: "Natural",
                pauseInSaver = p.getBoolean("pauseInSaver", true),
                custom = decode(p.getString("custom", null)).ifEmpty { DEFAULT_CUSTOM },
                theme = p.getString("theme", "System") ?: "System",
                species = sp.ifEmpty { Species.entries.toList() },
                shadowOn = p.getBoolean("shadowOn", true),
                shadowDist = p.getFloat("shadowDist", 10f).coerceIn(0f, 40f),
                shadowBlur = p.getFloat("shadowBlur", 4f).coerceIn(0f, 20f),
                shadowDark = p.getFloat("shadowDark", 0.3f).coerceIn(0f, 0.9f),
                fullMode = p.getBoolean("fullMode", false),
                running = p.getBoolean("running", false),
            )
        }
    }
}
