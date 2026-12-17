package com.gor69.aquarium

import android.content.Context
import android.content.SharedPreferences
import kotlin.random.Random

/** All settings, read from one place. Every change is saved at once and shows live. */
data class AquaSettings(
    // fish
    val count: Int,
    /** smallest / biggest fish, as a factor of the normal size */
    val sizeMin: Float,
    val sizeMax: Float,
    val species: List<Species>,
    val eyes: Boolean,
    val mouth: Boolean,
    /** dp, 0 = no outline */
    val fishOutline: Float,
    // behaviour
    val reactTouch: Boolean,
    val chase: Boolean,
    val surface: Boolean,
    val nibble: Boolean,
    val rest: Boolean,
    // colors
    val palette: String,
    val custom: List<Int>,
    // plants
    val plantCount: Int,
    val plantSize: Float,
    val plantTypes: List<PlantType>,
    /** 0 off (full size), 1 slow, 2 normal, 3 fast */
    val growth: Int,
    val plantOutline: Float,
    // water
    val ripples: Boolean,
    /** random ripples per minute */
    val rippleRate: Int,
    // area (fractions of the screen kept free)
    val areaTop: Float,
    val areaBottom: Float,
    val areaLeft: Float,
    val areaRight: Float,
    // shadow (fish and plants)
    val shadowOn: Boolean,
    val shadowDist: Float,
    val shadowBlur: Float,
    val shadowDark: Float,
    // display
    /** 0.2..1. Normal mode is held at 0.8 (Android blocks touches through more solid layers). */
    val opacity: Float,
    val fullMode: Boolean,
    /** pixel size, 0 = smooth */
    val pixel: Int,
    // battery
    val fps: Int,
    val pauseInSaver: Boolean,
    // app
    val theme: String,
    val running: Boolean,
    val popSeed: Long,
) {
    /** colors for tinted color sets (null = natural colors) */
    val colors: IntArray?
        get() = when (palette) {
            "Natural" -> null
            "Custom" -> custom.toIntArray().takeIf { it.isNotEmpty() } ?: Palettes.colors("Ocean")
            else -> Palettes.colors(palette)
        }

    val fullArea get() = areaTop + areaBottom + areaLeft + areaRight < 0.001f

    companion object {
        const val PREFS = "aquarium69"
        const val NORMAL_MAX_OPACITY = 0.8f
        val FPS_STEPS = listOf(10, 15, 20, 24, 30, 45, 60)
        val PIXEL_STEPS = listOf(0, 2, 3, 4, 5, 6, 8)

        val DEFAULT_CUSTOM = listOf(0xFF7FD8E6.toInt(), 0xFFFFB37A.toInt(), 0xFFF2F2F2.toInt())
        val DEFAULT_SPECIES = listOf("koi_kohaku", "koi_sanke", "koi_showa", "koi_tancho", "koi_ogon", "koi_butterfly", "gold_common", "gold_fantail", "betta", "neon", "guppy", "clown", "cory")
        val DEFAULT_PLANTS = listOf(PlantType.LILY, PlantType.LOTUS, PlantType.DUCKWEED, PlantType.REEDS)

        fun encode(c: List<Int>) = c.joinToString(",") { Integer.toHexString(it) }

        fun decode(s: String?): List<Int> =
            s?.split(',')?.mapNotNull { it.trim().takeIf { t -> t.isNotEmpty() }?.toLongOrNull(16)?.toInt() }
                ?.take(8) ?: emptyList()

        fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /** when each plant appeared (they grow from then on); new ones are added as needed */
        @Synchronized
        fun plantBirths(c: Context, n: Int): List<Long> {
            val p = prefs(c)
            val list = (p.getString("plantBorn", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.toMutableList()
            if (list.size < n) {
                val now = System.currentTimeMillis()
                val first = list.isEmpty()
                val r = Random(now)
                // the first plants start at different stages, later ones start as sprouts
                while (list.size < n) list.add(if (first) now - (r.nextFloat() * 14 * 3600_000L).toLong() else now)
                p.edit().putString("plantBorn", list.joinToString(",")).apply()
            }
            return list
        }

        fun load(c: Context): AquaSettings {
            val p = prefs(c)
            if (!p.contains("popSeed")) p.edit().putLong("popSeed", Random.nextLong()).apply()
            val sp = (p.getString("species2", null)?.split(',') ?: DEFAULT_SPECIES)
                .mapNotNull { Fishes.byId(it.trim()) }
            val pt = (p.getString("plantTypes", null)?.split(',')?.mapNotNull { n -> PlantType.entries.firstOrNull { it.name == n.trim() } }
                ?: DEFAULT_PLANTS)
            val fps = p.getInt("fps", 20)
            val sizeMin = p.getFloat("sizeMin", 0.7f).coerceIn(0.2f, 3f)
            return AquaSettings(
                count = p.getInt("count", 12).coerceIn(1, 60),
                sizeMin = sizeMin,
                sizeMax = p.getFloat("sizeMax", 1.3f).coerceIn(sizeMin, 3f),
                species = sp.ifEmpty { Fishes.all.take(1) },
                eyes = p.getBoolean("eyes", true),
                mouth = p.getBoolean("mouth", true),
                fishOutline = p.getFloat("fishOutline", 0f).coerceIn(0f, 4f),
                reactTouch = p.getBoolean("reactTouch", true),
                chase = p.getBoolean("chase", true),
                surface = p.getBoolean("surface", true),
                nibble = p.getBoolean("nibble", true),
                rest = p.getBoolean("rest", true),
                palette = p.getString("palette", "Natural") ?: "Natural",
                custom = decode(p.getString("custom", null)).ifEmpty { DEFAULT_CUSTOM },
                plantCount = p.getInt("plantCount", 8).coerceIn(0, 40),
                plantSize = p.getFloat("plantSize", 1f).coerceIn(0.3f, 3f),
                plantTypes = pt,
                growth = p.getInt("growth", 2).coerceIn(0, 3),
                plantOutline = p.getFloat("plantOutline", 0f).coerceIn(0f, 4f),
                ripples = p.getBoolean("ripples", true),
                rippleRate = p.getInt("rippleRate", 6).coerceIn(0, 60),
                areaTop = p.getFloat("areaTop", 0f).coerceIn(0f, 0.9f),
                areaBottom = p.getFloat("areaBottom", 0f).coerceIn(0f, 0.9f),
                areaLeft = p.getFloat("areaLeft", 0f).coerceIn(0f, 0.9f),
                areaRight = p.getFloat("areaRight", 0f).coerceIn(0f, 0.9f),
                shadowOn = p.getBoolean("shadowOn", true),
                shadowDist = p.getFloat("shadowDist", 10f).coerceIn(0f, 40f),
                shadowBlur = p.getFloat("shadowBlur", 4f).coerceIn(0f, 20f),
                shadowDark = p.getFloat("shadowDark", 0.3f).coerceIn(0f, 0.9f),
                opacity = p.getFloat("opacity", 0.8f).coerceIn(0.2f, 1f),
                fullMode = p.getBoolean("fullMode", false),
                pixel = p.getInt("pixel", 0).let { if (it in PIXEL_STEPS) it else 0 },
                fps = if (fps in FPS_STEPS) fps else 20,
                pauseInSaver = p.getBoolean("pauseInSaver", true),
                theme = p.getString("theme", "System") ?: "System",
                running = p.getBoolean("running", false),
                popSeed = p.getLong("popSeed", 69L),
            )
        }
    }
}
