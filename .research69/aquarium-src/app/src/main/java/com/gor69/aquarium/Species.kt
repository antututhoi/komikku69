package com.gor69.aquarium

import android.graphics.Color
import kotlin.random.Random

enum class Tail { FORK, FAN, VEIL, TWIN, WHIP, NONE }
enum class Kind {
    FISH, RAY, JELLY, SERPENT,
    // sea life: walk or crawl on the bottom, or move in their own way
    CRAB, SHRIMP, OCTOPUS, TURTLE, SQUID, SEAHORSE, SLUG, SNAIL;

    /** lives on the bottom and walks / crawls */
    val crawls get() = this == CRAB || this == SLUG || this == SNAIL
    /** not a fish shape: drawn by its own code */
    val critter get() = ordinal >= CRAB.ordinal
}
enum class Pattern { NONE, KOHAKU, SANKE, SHOWA, TANCHO, OGON, ASAGI, BANDS, NEON, SPECKLE, STRIPES, DOTS, SCALES, CALICO }

/** Extra things some fish do or show. */
enum class Special { NONE, PUFF, GHOST, SPARKLE, RAINBOW, EMBER, GLOW, CRYSTAL, LUCKY, BUBBLE_EYE, WEN, SHADOW }

/**
 * A fish type (seen from above). Sizes are relative to the base fish size; each fish gets its own
 * random size inside [lenMin]..[lenMax] (and inside the smallest / biggest size settings).
 */
class Species(
    val id: String,
    val label: String,
    val group: String,
    /** how often it appears compared to others (fantasy ones are rare) */
    val weight: Float = 1f,
    val kind: Kind = Kind.FISH,
    val lenMin: Float = 0.8f,
    val lenMax: Float = 1.2f,
    val segments: Int = 10,
    /** half body width at the widest point, relative to length */
    val width: Float = 0.13f,
    val widePos: Float = 0.33f,
    val tail: Tail = Tail.FORK,
    val tailLen: Float = 0.3f,
    val tailSpread: Float = 0.55f,
    val pectoral: Float = 0.15f,
    val pelvic: Float = 0f,
    /** long trailing fins (betta, angelfish, butterfly koi) */
    val ribbons: Boolean = false,
    val dorsal: Float = 0f,
    val barbels: Float = 0f,
    val eye: Float = 0.026f,
    val pattern: Pattern = Pattern.NONE,
    /** 0 = loner, 1 = always in a group */
    val school: Float = 0f,
    /** body lengths per second when cruising */
    val speed: Float = 0.5f,
    /** how often it stops to hover or rest */
    val calm: Float = 0.5f,
    val special: Special = Special.NONE,
    /** side view: body height from the side, relative to length (0 = worked out from [width]) */
    val tall: Float = 0f,
    /** sea life variant (crab kinds, jelly kinds...) */
    val variant: Int = 0,
    val looks: (Random) -> FishLook,
)

/** Colors of one fish. */
class FishLook(
    val body: Int,
    val fin: Int,
    val mark: Int = 0,
    val mark2: Int = 0,
    val tail: Int = fin,
)

private fun c(v: Long) = v.toInt()
private fun Random.pick(vararg v: Long) = v[nextInt(v.size)].toInt()
private fun a(col: Int, alpha: Int) = (col and 0x00FFFFFF) or (alpha shl 24)

object Fishes {
    private const val WHITE = 0xFFF4F1EAL
    private const val RED = 0xFFE2452BL
    private const val BLACK = 0xFF1E1E22L

    val all: List<Species> = listOf(
        // ---------------------------------------------------------------- koi
        Species("koi_kohaku", "Kohaku koi", "Koi", 3f, lenMin = 1.0f, lenMax = 1.7f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f, barbels = 0.05f,
            pattern = Pattern.KOHAKU, speed = 0.45f, calm = 0.6f) { FishLook(c(WHITE), c(0xE6F7F4EE), c(RED), c(BLACK)) },
        Species("koi_sanke", "Sanke koi", "Koi", 2f, lenMin = 1.0f, lenMax = 1.7f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f, barbels = 0.05f,
            pattern = Pattern.SANKE, speed = 0.45f, calm = 0.6f) { FishLook(c(WHITE), c(0xE6F5F2EC), c(RED), c(BLACK)) },
        Species("koi_showa", "Showa koi", "Koi", 2f, lenMin = 1.0f, lenMax = 1.7f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f, barbels = 0.05f,
            pattern = Pattern.SHOWA, speed = 0.45f, calm = 0.6f) { FishLook(c(0xFF232327), c(0xDD2E2E33), c(RED), c(WHITE)) },
        Species("koi_tancho", "Tancho koi", "Koi", 1.5f, lenMin = 1.0f, lenMax = 1.6f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f, barbels = 0.05f,
            pattern = Pattern.TANCHO, speed = 0.45f, calm = 0.6f) { FishLook(c(0xFFF7F5F0), c(0xE6FAF8F4), c(0xFFE0302A)) },
        Species("koi_ogon", "Ogon koi", "Koi", 1.5f, lenMin = 1.0f, lenMax = 1.7f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f, barbels = 0.05f,
            pattern = Pattern.OGON, speed = 0.45f, calm = 0.6f) { r ->
            val b = r.pick(0xFFE9B949, 0xFFF2A52E, 0xFFD9DCE0, 0xFFF0C674)
            FishLook(b, a(Palettes.mix(b, Color.WHITE, 0.25f), 230), Palettes.mix(b, Color.WHITE, 0.6f))
        },
        Species("koi_asagi", "Asagi koi", "Koi", 1.2f, lenMin = 1.0f, lenMax = 1.6f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f, barbels = 0.05f,
            pattern = Pattern.ASAGI, speed = 0.45f, calm = 0.6f) { FishLook(c(0xFF7C93A8), c(0xE6E7774A), c(0xFF3E5566), c(0xFFE7774A)) },
        Species("koi_butterfly", "Butterfly koi", "Koi", 1.2f, lenMin = 0.9f, lenMax = 1.5f, tail = Tail.VEIL, tailLen = 0.5f, tailSpread = 0.8f,
            pectoral = 0.27f, pelvic = 0.14f, ribbons = true, dorsal = 0.05f, barbels = 0.05f, pattern = Pattern.KOHAKU, speed = 0.4f, calm = 0.7f) { r ->
            if (r.nextBoolean()) FishLook(c(WHITE), c(0xCCF7F4EE), c(0xFFF08A24), c(BLACK)) else FishLook(c(0xFFF2B33D), c(0xCCF6D27E), c(0xFFFFF1CC))
        },
        // ---------------------------------------------------------------- goldfish
        Species("gold_common", "Goldfish", "Goldfish", 2f, lenMin = 0.6f, lenMax = 1.0f, width = 0.16f, widePos = 0.38f, tailLen = 0.32f,
            pectoral = 0.14f, pelvic = 0.07f, dorsal = 0.04f, pattern = Pattern.CALICO, speed = 0.5f, calm = 0.6f) { r ->
            val b = r.pick(0xFFF08A24, 0xFFF4A93B, 0xFFE2542B, 0xFFFFC96B)
            FishLook(b, a(b, 210), if (r.nextFloat() < 0.35f) c(0xFFFFFFFF) else 0)
        },
        Species("gold_comet", "Comet", "Goldfish", 1.2f, lenMin = 0.7f, lenMax = 1.1f, width = 0.12f, tailLen = 0.6f, tailSpread = 0.5f, tail = Tail.VEIL,
            pectoral = 0.13f, pelvic = 0.06f, dorsal = 0.03f, speed = 0.8f, calm = 0.3f) { r ->
            val b = r.pick(0xFFF26B1D, 0xFFF4A93B, 0xFFF7F2E8)
            FishLook(b, a(b, 200), tail = a(Palettes.mix(b, Color.WHITE, 0.2f), 200))
        },
        Species("gold_fantail", "Fantail", "Goldfish", 1.5f, lenMin = 0.6f, lenMax = 0.95f, width = 0.21f, widePos = 0.42f, tail = Tail.TWIN, tailLen = 0.45f,
            tailSpread = 0.95f, pectoral = 0.13f, pelvic = 0.07f, pattern = Pattern.CALICO, speed = 0.35f, calm = 0.8f) { r ->
            val b = r.pick(0xFFF08A24, 0xFFE2542B, 0xFFFFD37A, 0xFFF3EFE6)
            FishLook(b, a(b, 200), if (r.nextBoolean()) c(0xFFFFFFFF) else c(0xFFE2542B))
        },
        Species("gold_oranda", "Oranda", "Goldfish", 1.2f, lenMin = 0.65f, lenMax = 1.0f, width = 0.21f, widePos = 0.42f, tail = Tail.TWIN, tailLen = 0.5f,
            tailSpread = 1.0f, pectoral = 0.14f, pelvic = 0.07f, speed = 0.33f, calm = 0.8f, special = Special.WEN) { r ->
            val b = r.pick(0xFFF3EFE6, 0xFFF08A24, 0xFF2C2A2E)
            FishLook(b, a(b, 200), c(0xFFE53A2A))
        },
        Species("gold_bubble", "Bubble eye", "Goldfish", 0.8f, lenMin = 0.55f, lenMax = 0.85f, width = 0.19f, widePos = 0.45f, tail = Tail.TWIN, tailLen = 0.4f,
            tailSpread = 0.9f, pectoral = 0.12f, pelvic = 0.06f, speed = 0.25f, calm = 0.9f, special = Special.BUBBLE_EYE) { r ->
            val b = r.pick(0xFFF4A93B, 0xFFF08A24, 0xFFF3EFE6)
            FishLook(b, a(b, 190), c(0xFFF7E6C8))
        },
        Species("gold_moor", "Black moor", "Goldfish", 0.9f, lenMin = 0.6f, lenMax = 0.9f, width = 0.2f, widePos = 0.42f, tail = Tail.TWIN, tailLen = 0.48f,
            tailSpread = 0.95f, pectoral = 0.13f, pelvic = 0.07f, eye = 0.05f, speed = 0.3f, calm = 0.8f) { FishLook(c(0xFF1F1E24), c(0xCC2A2930)) },
        // ---------------------------------------------------------------- tropical
        Species("betta", "Betta", "Tropical", 1.5f, lenMin = 0.6f, lenMax = 0.85f, width = 0.12f, widePos = 0.36f, tail = Tail.VEIL, tailLen = 0.6f,
            tailSpread = 1.05f, pectoral = 0.14f, pelvic = 0.3f, ribbons = true, speed = 0.35f, calm = 0.9f) { r ->
            val b = r.pick(0xFF2F5BD3, 0xFFC1272D, 0xFF7B3FC4, 0xFF1C9C9C, 0xFFE6E2F0, 0xFFE0457B)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.15f), tail = Palettes.mix(b, r.pick(0xFF000000, 0xFFFFFFFF, 0xFF3A1E80), 0.25f))
        },
        Species("neon", "Neon tetra", "Tropical", 2.5f, lenMin = 0.3f, lenMax = 0.42f, width = 0.1f, widePos = 0.36f, tailLen = 0.24f, tailSpread = 0.5f,
            pectoral = 0.11f, pattern = Pattern.NEON, school = 0.7f, speed = 1.0f, calm = 0.3f) {
            FishLook(c(0xFF9DB3C2), c(0x99C8D6DE), c(0xFF2FE0F5), c(0xFFE8343F))
        },
        Species("guppy", "Guppy", "Tropical", 2f, lenMin = 0.32f, lenMax = 0.5f, width = 0.1f, widePos = 0.3f, tail = Tail.FAN, tailLen = 0.48f,
            tailSpread = 0.75f, pectoral = 0.1f, pattern = Pattern.DOTS, school = 0.2f, speed = 0.8f, calm = 0.5f) { r ->
            val t = r.pick(0xFFFF7A2F, 0xFF3D7BFF, 0xFFFFC93C, 0xFFE33DA8, 0xFF2CC7A0)
            FishLook(r.pick(0xFFB8B49A, 0xFFC9C3B0, 0xFF9DA7A0), a(t, 220), c(0xFF1E1E22), Palettes.mix(t, Color.WHITE, 0.4f), t)
        },
        Species("clown", "Clownfish", "Tropical", 1.5f, lenMin = 0.45f, lenMax = 0.7f, width = 0.17f, widePos = 0.4f, tail = Tail.FAN, tailLen = 0.24f,
            tailSpread = 0.6f, pectoral = 0.16f, pelvic = 0.06f, pattern = Pattern.BANDS, speed = 0.6f, calm = 0.6f) {
            FishLook(c(0xFFF26B1D), c(0xFFF58A42), c(0xFFFFFFFF), c(0xFF1A1A1A))
        },
        Species("danio", "Zebra danio", "Tropical", 1.5f, lenMin = 0.32f, lenMax = 0.45f, width = 0.09f, tailLen = 0.26f, tailSpread = 0.5f,
            pectoral = 0.1f, pattern = Pattern.STRIPES, school = 0.5f, speed = 1.1f, calm = 0.25f) {
            FishLook(c(0xFFD8D2B8), c(0x99E0DCC6), c(0xFF2C3E78))
        },
        Species("angel", "Angelfish", "Tropical", 1f, tall = 0.95f, lenMin = 0.55f, lenMax = 0.8f, width = 0.08f, widePos = 0.4f, tail = Tail.FAN, tailLen = 0.3f,
            tailSpread = 0.5f, pectoral = 0.1f, pelvic = 0.45f, ribbons = true, dorsal = 0.06f, pattern = Pattern.BANDS, speed = 0.35f, calm = 0.8f) { r ->
            val b = r.pick(0xFFE8E6DE, 0xFFF0D9A8, 0xFF2B2B30)
            FishLook(b, a(b, 180), Palettes.mix(b, Color.BLACK, 0.55f), Palettes.mix(b, Color.BLACK, 0.55f))
        },
        Species("molly", "Molly", "Tropical", 1f, tall = 0.32f, lenMin = 0.4f, lenMax = 0.6f, width = 0.12f, tail = Tail.FAN, tailLen = 0.3f, tailSpread = 0.6f,
            pectoral = 0.11f, dorsal = 0.05f, school = 0.2f, speed = 0.6f, calm = 0.5f) { r ->
            val b = r.pick(0xFF18181C, 0xFFF5C542, 0xFFF0EEE8)
            FishLook(b, a(b, 210))
        },
        Species("puffer", "Pufferfish", "Tropical", 1f, tall = 0.55f, lenMin = 0.45f, lenMax = 0.7f, width = 0.2f, widePos = 0.42f, tail = Tail.FAN, tailLen = 0.2f,
            tailSpread = 0.6f, pectoral = 0.14f, eye = 0.04f, pattern = Pattern.DOTS, speed = 0.35f, calm = 0.7f, special = Special.PUFF) {
            FishLook(c(0xFFE7D9A6), c(0xCCF0E6C4), c(0xFF5B5238), c(0xFFF8F4E6))
        },
        Species("arowana", "Arowana", "Tropical", 0.7f, lenMin = 1.4f, lenMax = 2.0f, segments = 12, width = 0.1f, widePos = 0.3f, tail = Tail.FAN,
            tailLen = 0.24f, tailSpread = 0.5f, pectoral = 0.14f, pelvic = 0.06f, dorsal = 0.03f, barbels = 0.12f, pattern = Pattern.SCALES,
            speed = 0.5f, calm = 0.4f) { r ->
            val b = r.pick(0xFFD9DEE2, 0xFFE24A3A, 0xFFE8C25A)
            FishLook(b, a(Palettes.mix(b, Color.BLACK, 0.1f), 210), Palettes.mix(b, Color.WHITE, 0.5f))
        },
        // ---------------------------------------------------------------- bottom & other
        Species("cory", "Catfish", "Bottom", 1.5f, lenMin = 0.5f, lenMax = 0.85f, width = 0.15f, widePos = 0.3f, tailLen = 0.26f, tailSpread = 0.5f,
            pectoral = 0.15f, pelvic = 0.05f, barbels = 0.28f, pattern = Pattern.SPECKLE, school = 0.15f, speed = 0.45f, calm = 0.7f) { r ->
            val b = r.pick(0xFFC9B48E, 0xFF9C9182, 0xFFE0D2B4, 0xFF6F6A60)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.2f), Palettes.mix(b, Color.BLACK, 0.55f))
        },
        Species("pleco", "Pleco", "Bottom", 0.8f, lenMin = 0.8f, lenMax = 1.2f, width = 0.2f, widePos = 0.25f, tail = Tail.FORK, tailLen = 0.22f,
            tailSpread = 0.5f, pectoral = 0.2f, pelvic = 0.12f, dorsal = 0.05f, pattern = Pattern.DOTS, speed = 0.25f, calm = 0.95f) {
            FishLook(c(0xFF4E4436), c(0xDD5A4F40), c(0xFFD9C79E), c(0xFF2A241C))
        },
        Species("ray", "Stingray", "Bottom", 0.6f, Kind.RAY, lenMin = 1.0f, lenMax = 1.5f, width = 0.42f, widePos = 0.35f, tail = Tail.WHIP,
            tailLen = 0.7f, pectoral = 0f, eye = 0.022f, pattern = Pattern.DOTS, speed = 0.35f, calm = 0.8f) { r ->
            val b = r.pick(0xFF8C7A62, 0xFF5E6B73, 0xFF3A3530)
            FishLook(b, b, Palettes.mix(b, Color.WHITE, 0.5f), Palettes.mix(b, Color.BLACK, 0.3f))
        },
        Species("jelly", "Jellyfish", "Bottom", 0.6f, Kind.JELLY, lenMin = 0.6f, lenMax = 1.0f, width = 0.25f, tail = Tail.NONE, speed = 0.2f,
            calm = 0.9f) { r ->
            val b = r.pick(0xCCF2D6F0, 0xCCCFE8F7, 0xCCF7E3C4)
            FishLook(b, a(b, 120))
        },
        // ---------------------------------------------------------------- sea life
        Species("crab_red", "Red crab", "Sea life", 1.2f, Kind.CRAB, lenMin = 0.45f, lenMax = 0.7f, width = 0.3f, tail = Tail.NONE, speed = 0.35f, calm = 0.7f, variant = 0) { r ->
            val b = r.pick(0xFFD8452E, 0xFFE0623A, 0xFFC23A2A)
            FishLook(b, Palettes.mix(b, Color.BLACK, 0.25f), Palettes.mix(b, Color.WHITE, 0.4f), c(0xFF1E1E22))
        },
        Species("crab_blue", "Blue crab", "Sea life", 1f, Kind.CRAB, lenMin = 0.5f, lenMax = 0.75f, width = 0.34f, tail = Tail.NONE, speed = 0.4f, calm = 0.6f, variant = 1) { r ->
            val b = r.pick(0xFF4F7FA8, 0xFF5A8C9E, 0xFF3E6E96)
            FishLook(b, c(0xFF7FB2E0), c(0xFFE8574A), c(0xFF1E1E22))
        },
        Species("crab_hermit", "Hermit crab", "Sea life", 1f, Kind.CRAB, lenMin = 0.4f, lenMax = 0.6f, width = 0.3f, tail = Tail.NONE, speed = 0.25f, calm = 0.8f, variant = 2) { r ->
            val sh = r.pick(0xFFE8D2B0, 0xFFD9B48A, 0xFFF0E2CC, 0xFFC9A0D8)
            FishLook(c(0xFFE07A3A), c(0xFFC4582A), sh, Palettes.mix(sh, Color.BLACK, 0.35f))
        },
        Species("crab_spider", "Spider crab", "Sea life", 0.7f, Kind.CRAB, lenMin = 0.45f, lenMax = 0.7f, width = 0.22f, tail = Tail.NONE, speed = 0.3f, calm = 0.7f, variant = 3) { r ->
            val b = r.pick(0xFFC98A4A, 0xFFB57A46, 0xFFD69B5C)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.25f), Palettes.mix(b, Color.WHITE, 0.5f), c(0xFF1E1E22))
        },
        Species("jelly_moon", "Moon jelly", "Sea life", 1f, Kind.JELLY, lenMin = 0.6f, lenMax = 1.0f, width = 0.27f, tail = Tail.NONE, speed = 0.2f, calm = 0.9f, variant = 1) { _ ->
            FishLook(c(0xAAE9F2FA), c(0x88DDE8F2), c(0xCCC8A8E0))
        },
        Species("jelly_box", "Box jelly", "Sea life", 0.7f, Kind.JELLY, lenMin = 0.5f, lenMax = 0.8f, width = 0.22f, tail = Tail.NONE, speed = 0.3f, calm = 0.7f, variant = 2) { _ ->
            FishLook(c(0x88D8F4F2), c(0x77BCEDEA), c(0xAAFFFFFF))
        },
        Species("jelly_lion", "Lion's mane", "Sea life", 0.6f, Kind.JELLY, lenMin = 0.8f, lenMax = 1.3f, width = 0.3f, tail = Tail.NONE, speed = 0.15f, calm = 0.9f, variant = 3) { r ->
            val b = r.pick(0xCCE8873A, 0xCCD9662E, 0xCCF0A048)
            FishLook(b, a(Palettes.mix(b, Color.WHITE, 0.3f), 150), c(0xCCFFD08A))
        },
        Species("shrimp", "Shrimp", "Sea life", 1.2f, Kind.SHRIMP, lenMin = 0.35f, lenMax = 0.55f, segments = 8, width = 0.1f, tail = Tail.FAN, tailLen = 0.15f, pectoral = 0f, speed = 0.35f, calm = 0.6f, variant = 0) { r ->
            val b = r.pick(0xCCF29A8A, 0xCCE8B8A0, 0xCCF2C0B0, 0xCCE05A4A)
            FishLook(b, a(Palettes.mix(b, Color.WHITE, 0.3f), 200), c(0xFFFFFFFF))
        },
        Species("lobster", "Lobster", "Sea life", 0.7f, Kind.SHRIMP, lenMin = 0.8f, lenMax = 1.2f, segments = 9, width = 0.12f, tail = Tail.FAN, tailLen = 0.15f, pectoral = 0.3f, speed = 0.3f, calm = 0.7f, variant = 1) { r ->
            val b = r.pick(0xFF2E4A6E, 0xFFB8442E, 0xFF3A5A7A)
            FishLook(b, Palettes.mix(b, Color.BLACK, 0.2f), Palettes.mix(b, Color.WHITE, 0.35f))
        },
        Species("octopus", "Octopus", "Sea life", 0.7f, Kind.OCTOPUS, lenMin = 0.8f, lenMax = 1.2f, width = 0.22f, tail = Tail.NONE, speed = 0.3f, calm = 0.6f) { r ->
            val b = r.pick(0xFFD86A4A, 0xFF9A5AB0, 0xFFC8504A, 0xFFE0A050)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.3f), Palettes.mix(b, Color.WHITE, 0.6f))
        },
        Species("turtle", "Sea turtle", "Sea life", 0.5f, Kind.TURTLE, lenMin = 1.2f, lenMax = 1.6f, width = 0.32f, tail = Tail.NONE, speed = 0.25f, calm = 0.6f) { r ->
            val sh = r.pick(0xFF6B7A3E, 0xFF7A6A3E, 0xFF5E6E46)
            FishLook(sh, c(0xFF9AA46A), Palettes.mix(sh, Color.BLACK, 0.35f), c(0xFFC8B880))
        },
        Species("squid", "Squid", "Sea life", 0.7f, Kind.SQUID, lenMin = 0.7f, lenMax = 1.1f, width = 0.11f, tail = Tail.NONE, speed = 0.5f, calm = 0.4f, school = 0.4f) { r ->
            val b = r.pick(0xDDF2D0C8, 0xDDE8B0A8, 0xDDD8C8E8)
            FishLook(b, a(Palettes.mix(b, Color.WHITE, 0.3f), 180), c(0xFFC0503A))
        },
        Species("seahorse", "Seahorse", "Sea life", 0.8f, Kind.SEAHORSE, lenMin = 0.4f, lenMax = 0.6f, width = 0.1f, tail = Tail.NONE, speed = 0.12f, calm = 0.9f) { r ->
            val b = r.pick(0xFFF0B03A, 0xFFE0703A, 0xFFF2D08A, 0xFF5AA0A0)
            FishLook(b, a(Palettes.mix(b, Color.WHITE, 0.4f), 200), Palettes.mix(b, Color.BLACK, 0.3f))
        },
        Species("slug", "Sea slug", "Sea life", 0.8f, Kind.SLUG, lenMin = 0.35f, lenMax = 0.55f, width = 0.14f, tail = Tail.NONE, speed = 0.12f, calm = 0.8f) { r ->
            val b = r.pick(0xFF6A3AB8, 0xFF2E6AD8, 0xFFE8E8F0)
            FishLook(b, c(0xFFF2A030), c(0xFFFFE070))
        },
        Species("snail", "Snail", "Sea life", 0.9f, Kind.SNAIL, lenMin = 0.3f, lenMax = 0.45f, width = 0.18f, tail = Tail.NONE, speed = 0.06f, calm = 0.9f) { r ->
            val sh = r.pick(0xFFB8864A, 0xFF8A6A4A, 0xFFE0C890, 0xFF6A4A3A)
            FishLook(c(0xFFD8C8A8), c(0xFFC0B090), sh, Palettes.mix(sh, Color.BLACK, 0.4f))
        },
        // ---------------------------------------------------------------- fantasy
        Species("f_dragon", "Dragon", "Fantasy", 0.35f, Kind.SERPENT, lenMin = 2.4f, lenMax = 3.4f, segments = 18, width = 0.045f, widePos = 0.12f,
            tail = Tail.FAN, tailLen = 0.08f, tailSpread = 0.7f, pectoral = 0.05f, dorsal = 0.03f, barbels = 0.16f, pattern = Pattern.SCALES,
            speed = 0.3f, calm = 0.3f, special = Special.LUCKY) { r ->
            val b = r.pick(0xFFE9B949, 0xFF2E9E7A, 0xFFD8403A)
            FishLook(b, Palettes.mix(b, Color.WHITE, 0.35f), Palettes.mix(b, Color.WHITE, 0.55f), Palettes.mix(b, Color.BLACK, 0.4f))
        },
        Species("f_ghost", "Ghost koi", "Fantasy", 0.6f, lenMin = 1.0f, lenMax = 1.5f, pectoral = 0.2f, pelvic = 0.09f, dorsal = 0.035f,
            tail = Tail.VEIL, tailLen = 0.4f, tailSpread = 0.7f, speed = 0.35f, calm = 0.5f, special = Special.GHOST) {
            FishLook(c(0xFFE8F4F8), c(0xAAF0FAFF), c(0xFFBDE7F2))
        },
        Species("f_star", "Starlight fish", "Fantasy", 0.6f, lenMin = 0.7f, lenMax = 1.1f, width = 0.12f, tail = Tail.VEIL, tailLen = 0.5f,
            tailSpread = 0.8f, pectoral = 0.16f, speed = 0.5f, calm = 0.4f, special = Special.SPARKLE) {
            FishLook(c(0xFF1C2246), c(0xCC2C3570), c(0xFFFFF4C2), tail = c(0xCC3A4A9A))
        },
        Species("f_fire", "Fire koi", "Fantasy", 0.6f, lenMin = 1.0f, lenMax = 1.5f, pectoral = 0.18f, pelvic = 0.08f, dorsal = 0.035f,
            pattern = Pattern.OGON, speed = 0.55f, calm = 0.4f, special = Special.EMBER) {
            FishLook(c(0xFFFF5A1F), c(0xDDFF9A3C), c(0xFFFFE08A), tail = c(0xDDFFB347))
        },
        Species("f_crystal", "Crystal fish", "Fantasy", 0.6f, lenMin = 0.7f, lenMax = 1.1f, width = 0.14f, tail = Tail.FAN, tailLen = 0.35f,
            tailSpread = 0.7f, pectoral = 0.16f, speed = 0.45f, calm = 0.6f, special = Special.CRYSTAL) {
            FishLook(c(0x66BFEFFF), c(0x55D8F6FF), c(0xFFFFFFFF))
        },
        Species("f_rainbow", "Rainbow fish", "Fantasy", 0.6f, lenMin = 0.6f, lenMax = 0.95f, width = 0.14f, tail = Tail.FAN, tailLen = 0.3f,
            tailSpread = 0.65f, pectoral = 0.14f, pattern = Pattern.SCALES, school = 0.3f, speed = 0.6f, calm = 0.4f, special = Special.RAINBOW) {
            FishLook(c(0xFF6FD3E8), c(0xCC9BE3F0), c(0xFFFFFFFF))
        },
        Species("f_moon", "Moon glow fish", "Fantasy", 0.6f, lenMin = 0.6f, lenMax = 1.0f, width = 0.13f, tail = Tail.TWIN, tailLen = 0.4f,
            tailSpread = 0.85f, pectoral = 0.14f, speed = 0.4f, calm = 0.6f, special = Special.GLOW) {
            FishLook(c(0xFFCFF7EE), c(0xAAE6FFF8), c(0xFF8FF0D6))
        },
        Species("f_eel", "Shadow eel", "Fantasy", 0.4f, Kind.SERPENT, lenMin = 1.8f, lenMax = 2.6f, segments = 16, width = 0.04f, widePos = 0.2f,
            tail = Tail.NONE, pectoral = 0.04f, eye = 0.02f, speed = 0.4f, calm = 0.4f, special = Special.SHADOW) {
            FishLook(c(0xFF15161C), c(0xFF22232C), c(0xFF6B52C8))
        },
        Species("f_lucky", "Golden carp", "Fantasy", 0.4f, lenMin = 1.2f, lenMax = 1.7f, pectoral = 0.2f, pelvic = 0.09f, dorsal = 0.04f,
            barbels = 0.07f, pattern = Pattern.SCALES, speed = 0.45f, calm = 0.5f, special = Special.LUCKY) {
            FishLook(c(0xFFF5C542), c(0xDDFFE08A), c(0xFFFFF4C8))
        },
        Species("f_spirit", "Spirit jelly", "Fantasy", 0.4f, Kind.JELLY, lenMin = 0.7f, lenMax = 1.1f, width = 0.28f, tail = Tail.NONE, speed = 0.2f,
            calm = 0.9f, special = Special.GLOW) {
            FishLook(c(0xCC9CF5FF), c(0x889CF5FF), c(0xFFE8FFFF))
        },
    )

    private val byId = all.associateBy { it.id }
    fun byId(id: String) = byId[id]
    val groups = all.map { it.group }.distinct()
}

object Looks {
    /** One color set (Mono / Pastel / ... / Custom): shades and marks made from those colors. */
    fun tinted(s: Species, colors: IntArray, r: Random): FishLook {
        val b = colors[r.nextInt(colors.size)]
        val others = colors.filter { it != b }
        val other = if (others.isNotEmpty()) others[r.nextInt(others.size)] else Palettes.mix(b, Color.WHITE, 0.6f)
        return when (s.pattern) {
            Pattern.BANDS -> FishLook(b, Palettes.mix(b, Color.WHITE, 0.2f), Palettes.mix(b, Color.WHITE, 0.85f), Palettes.mix(b, Color.BLACK, 0.7f))
            Pattern.NEON -> FishLook(Palettes.mix(b, Color.WHITE, 0.35f), Palettes.mix(b, Color.WHITE, 0.5f), other, Palettes.mix(other, Color.BLACK, 0.2f))
            else -> FishLook(b, a(Palettes.mix(b, Color.WHITE, 0.25f), 220), other, Palettes.mix(b, Color.BLACK, 0.6f), a(Palettes.mix(b, other, 0.35f), 220))
        }
    }
}
