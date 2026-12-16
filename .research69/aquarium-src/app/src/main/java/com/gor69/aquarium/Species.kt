package com.gor69.aquarium

import android.graphics.Color
import kotlin.random.Random

enum class Tail { FORK, FAN, VEIL, TWIN }
enum class Pattern { NONE, KOI, BANDS, NEON, SPECKLE }

/**
 * A fish type. Sizes are relative to the "Fish size" setting; every fish gets a random size
 * inside [lenMin]..[lenMax]. Seen from above (like a pond / looking down into a tank).
 */
enum class Species(
    val label: String,
    val lenMin: Float,
    val lenMax: Float,
    /** half body width at the widest point, relative to length */
    val width: Float,
    /** where the body is widest (0 = nose, 1 = tail root) */
    val widePos: Float,
    val tail: Tail,
    val tailLen: Float,
    /** tail opening angle (radians, each side) */
    val tailSpread: Float,
    val pectoral: Float,
    val pelvic: Float,
    val barbels: Float,
    val pattern: Pattern,
    /** 0 = loner, 1 = always in a group */
    val school: Float,
    val speed: Float,
    /** how often it stops to hover */
    val calm: Float,
) {
    KOI("Koi", 1.0f, 1.6f, 0.13f, 0.33f, Tail.FORK, 0.30f, 0.55f, 0.17f, 0.09f, 0.05f, Pattern.KOI, 0f, 0.8f, 0.6f),
    GOLDFISH("Goldfish", 0.65f, 1.05f, 0.21f, 0.40f, Tail.TWIN, 0.45f, 0.95f, 0.13f, 0.07f, 0f, Pattern.NONE, 0.05f, 0.55f, 0.8f),
    BETTA("Betta", 0.6f, 0.85f, 0.12f, 0.36f, Tail.VEIL, 0.60f, 1.05f, 0.14f, 0.30f, 0f, Pattern.NONE, 0f, 0.5f, 0.9f),
    NEON("Neon tetra", 0.32f, 0.45f, 0.10f, 0.36f, Tail.FORK, 0.24f, 0.5f, 0.11f, 0f, 0f, Pattern.NEON, 0.65f, 1.1f, 0.3f),
    GUPPY("Guppy", 0.34f, 0.5f, 0.10f, 0.30f, Tail.FAN, 0.48f, 0.75f, 0.10f, 0f, 0f, Pattern.NONE, 0.2f, 0.9f, 0.5f),
    CLOWN("Clownfish", 0.45f, 0.7f, 0.17f, 0.40f, Tail.FAN, 0.24f, 0.6f, 0.16f, 0.06f, 0f, Pattern.BANDS, 0f, 0.7f, 0.6f),
    CATFISH("Catfish", 0.5f, 0.9f, 0.15f, 0.30f, Tail.FORK, 0.26f, 0.5f, 0.15f, 0.05f, 0.28f, Pattern.SPECKLE, 0.15f, 0.6f, 0.6f);

    companion object {
        fun byName(n: String) = entries.firstOrNull { it.name == n }
    }
}

/** Colors of one fish. */
class FishLook(val body: Int, val fin: Int, val mark: Int, val mark2: Int, val tail: Int = fin)

object Looks {
    private fun pick(r: Random, vararg c: Long) = c[r.nextInt(c.size)].toInt()

    /** Natural colors for the species. */
    fun natural(s: Species, r: Random): FishLook = when (s) {
        Species.KOI -> when (r.nextInt(5)) {
            0 -> FishLook(0xFFF4F1EA.toInt(), 0xFFF7F4EE.toInt(), 0xFFE8562C.toInt(), 0xFF1E1E22.toInt()) // kohaku / sanke
            1 -> FishLook(0xFFF39A2B.toInt(), 0xFFF7C27A.toInt(), 0xFFFFE4B8.toInt(), 0xFFE0562A.toInt()) // orange
            2 -> FishLook(0xFFE9C46A.toInt(), 0xFFF2DDA0.toInt(), 0xFFFFF5DA.toInt(), 0xFFD06A2A.toInt()) // gold
            3 -> FishLook(0xFF26272B.toInt(), 0xFF3A3B40.toInt(), 0xFFF2F0EA.toInt(), 0xFFE35B2E.toInt()) // black
            else -> FishLook(0xFFF2F0EA.toInt(), 0xFFF5F2EC.toInt(), 0xFF2A2A2E.toInt(), 0xFFE35B2E.toInt()) // white + black
        }
        Species.GOLDFISH -> {
            val b = pick(r, 0xFFF08A24, 0xFFF4A93B, 0xFFE2542B, 0xFFFFD37A, 0xFFF3EFE6, 0xFF2C2A2E)
            FishLook(b, (b and 0x00FFFFFF) or 0xCC000000.toInt(), pick(r, 0xFFFFFFFF, 0xFFE2542B, 0xFF2C2A2E), 0)
        }
        Species.BETTA -> {
            val b = pick(r, 0xFF2F5BD3, 0xFFC1272D, 0xFF7B3FC4, 0xFF1C9C9C, 0xFFE6E2F0, 0xFFE0457B)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.15f), 0, 0, Palettes.mix(b, pick(r, 0xFF000000, 0xFFFFFFFF, 0xFF3A1E80), 0.25f))
        }
        Species.NEON -> FishLook(0xFF9DB3C2.toInt(), 0x99C8D6DE.toInt(), 0xFF2FE0F5.toInt(), 0xFFE8343F.toInt())
        Species.GUPPY -> {
            val t = pick(r, 0xFFFF7A2F, 0xFF3D7BFF, 0xFFFFC93C, 0xFFE33DA8, 0xFF2CC7A0)
            FishLook(pick(r, 0xFFB8B49A, 0xFFC9C3B0, 0xFF9DA7A0), (t and 0x00FFFFFF) or 0xDD000000.toInt(), 0xFF1E1E22.toInt(), Palettes.mix(t, Color.WHITE, 0.4f), t)
        }
        Species.CLOWN -> FishLook(0xFFF26B1D.toInt(), 0xFFF58A42.toInt(), 0xFFFFFFFF.toInt(), 0xFF1A1A1A.toInt())
        Species.CATFISH -> {
            val b = pick(r, 0xFFC9B48E, 0xFF9C9182, 0xFFE0D2B4, 0xFF6F6A60)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.2f), Palettes.mix(b, Color.BLACK, 0.55f), 0)
        }
    }

    /** One color set (Mono / Pastel / ... / Custom): shades and marks made from those colors. */
    fun tinted(s: Species, colors: IntArray, r: Random): FishLook {
        val b = colors[r.nextInt(colors.size)]
        val other = if (colors.size > 1) colors.filter { it != b }.let { it[r.nextInt(it.size)] } else Palettes.mix(b, Color.WHITE, 0.6f)
        return when (s.pattern) {
            Pattern.BANDS -> FishLook(b, Palettes.mix(b, Color.WHITE, 0.2f), Palettes.mix(b, Color.WHITE, 0.85f), Palettes.mix(b, Color.BLACK, 0.7f))
            Pattern.NEON -> FishLook(Palettes.mix(b, Color.WHITE, 0.35f), Palettes.mix(b, Color.WHITE, 0.5f), other, Palettes.mix(other, Color.BLACK, 0.2f))
            else -> FishLook(b, Palettes.mix(b, Color.WHITE, 0.25f), other, Palettes.mix(b, Color.BLACK, 0.6f), Palettes.mix(b, other, 0.35f))
        }
    }
}
