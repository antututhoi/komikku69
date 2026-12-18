package com.gor69.aquarium

import kotlin.random.Random

/** How a kind of fish moves (real fish of each type swim in their own way). */
enum class Gait(
    /** how long a tail kick lasts / how long it coasts after, seconds (min, max) */
    val burst: Float, val burstVar: Float, val coast: Float, val coastVar: Float,
    /** power of a kick and of the coast (0..1) */
    val burstPow: Float, val coastPow: Float,
    /** how fast it can turn (x normal) */
    val turn: Float,
    /** how much it wanders off a straight line, and how slowly the S-curves come */
    val curve: Float, val curveFreq: Float,
    /** likes to hover / likes quick darts / likes to rest */
    val hover: Float, val dart: Float, val rest: Float,
    /** quick side to side zigzags (small darters) */
    val zig: Float,
    /** waddles side to side (round goldfish) */
    val wobble: Float,
    /** can back up a little with its fins */
    val backs: Boolean,
) {
    /** koi, comets, arowana: slow strong strokes, long glides, wide lazy S-curves */
    GLIDE(0.9f, 0.9f, 1.6f, 1.8f, 0.55f, 0.1f, 0.7f, 0.42f, 0.35f, 0.7f, 0.5f, 1f, 0f, 0f, false),
    /** fancy goldfish: bumbling, waddling, hovering with fins, backing up */
    WOBBLE(0.5f, 0.6f, 0.6f, 0.9f, 0.5f, 0.12f, 1.1f, 0.3f, 0.7f, 1.5f, 0.5f, 1f, 0f, 1f, true),
    /** neon, danio, guppy: quick darts, stops, zigzags */
    DARTER(0.25f, 0.3f, 0.35f, 0.7f, 0.9f, 0.05f, 1.8f, 0.2f, 1.6f, 0.8f, 1.8f, 0.6f, 1f, 0f, false),
    /** betta, angelfish, molly: slow, graceful, hangs in the water */
    DRIFTER(0.7f, 0.7f, 1.2f, 1.5f, 0.35f, 0.06f, 0.75f, 0.35f, 0.3f, 1.8f, 0.3f, 1f, 0f, 0.3f, true),
    /** puffer, clownfish: little paddling, turns on the spot, wiggles */
    HOVERER(0.35f, 0.4f, 0.4f, 0.6f, 0.5f, 0.1f, 1.6f, 0.25f, 1.1f, 2f, 0.5f, 0.8f, 0.3f, 0.6f, true),
    /** cory, pleco: short hops along the bottom, long stops */
    BOTTOM(0.22f, 0.25f, 1.2f, 2.2f, 0.85f, 0.02f, 1.3f, 0.15f, 0.8f, 1.2f, 1f, 2.2f, 0.3f, 0f, false),
    /** everything else: the old steady swimming */
    PLAIN(0.7f, 1.5f, 0.6f, 1.4f, 0.6f, 0.15f, 1f, 0.3f, 0.5f, 1f, 1f, 1f, 0f, 0f, false);

    companion object {
        fun of(sp: Species): Gait = when {
            sp.kind != Kind.FISH -> PLAIN
            sp.id.startsWith("koi_") || sp.id == "gold_common" || sp.id == "gold_comet" || sp.id == "arowana" -> GLIDE
            sp.id.startsWith("gold_") -> WOBBLE
            sp.id == "neon" || sp.id == "danio" || sp.id == "guppy" -> DARTER
            sp.id == "betta" || sp.id == "angel" || sp.id == "molly" -> DRIFTER
            sp.id == "puffer" || sp.id == "clown" -> HOVERER
            sp.id == "cory" || sp.id == "pleco" -> BOTTOM
            sp.group == "Fantasy" -> if (sp.tail == Tail.VEIL) DRIFTER else GLIDE
            else -> PLAIN
        }
    }
}

/**
 * Each fish's own character, fixed by its seed: two koi of the same type still move differently.
 * All values are 1 (or 0.5) when "Personality" is off.
 */
class Personality(seed: Int) {
    private val r = Random(seed xor 0x7a11)
    private fun around(spread: Float) = 1f + (r.nextFloat() * 2f - 1f) * spread
    /** busy (fast, often moving) or lazy */
    val energy = around(0.35f)
    /** 0 shy .. 1 bold: bold fish come to you and to others, shy ones hide near home */
    val bold = r.nextFloat()
    /** likes to look at things, other fish and plants */
    val curious = r.nextFloat()
    /** likes company: follows, circles, swims with others */
    val social = r.nextFloat()
    /** wanders off straight lines more or less */
    val wander = around(0.45f)
    /** how often it rests */
    val restful = around(0.4f)
    /** its own rhythm for the S-curves (no two fish curve in step) */
    val curvePhase = r.nextFloat() * 20f
    val curveSpeed = around(0.3f)
    /** prefers turning left or right */
    val handed = if (r.nextBoolean()) 1f else -1f
    /** where its favorite spot is (0..1 of the area) */
    val homeU = 0.1f + r.nextFloat() * 0.8f
    val homeV = 0.1f + r.nextFloat() * 0.8f
    val homeOnPlant = r.nextFloat() < 0.6f
}

/** the day's rhythm: sleepy at night, lively in the morning */
object Daily {
    fun energy(hour: Float, night: Float): Float {
        val morning = if (hour in 6f..9.5f) 1f - kotlin.math.abs(hour - 7.5f) / 2f else 0f
        return (1f - 0.45f * night) * (1f + 0.25f * morning.coerceAtLeast(0f))
    }
}
