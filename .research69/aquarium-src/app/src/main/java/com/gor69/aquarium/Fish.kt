package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()
private const val PIf = PI.toFloat()

/**
 * One fish (or ray, jellyfish, dragon...), seen from above.
 *
 * Movement is smooth on purpose: turning has momentum (eases in and out), speed eases, the tail
 * beats slower for big fish. Each fish picks its own places to go and switches between cruising,
 * hovering, darting, resting, playing chase, coming up for air, nibbling plants and eating.
 * The body is a chain of points that follows the head; each joint can only bend so far.
 * Tails and long fins lag behind with springs, so they flow. Nothing is allocated per frame.
 */
class Fish(
    var x: Float,
    var y: Float,
    val species: Species,
    length: Float,
    var look: FishLook,
    val seed: Int,
) {
    private val rnd = Random(seed)
    var length = length
        private set

    // ---------------------------------------------------------------- movement
    var heading = rnd.nextFloat() * TAU
    var speed = length * 0.3f
    private var angVel = 0f
    /** 0 = deep, 1 = at the surface (shadow further away, drawn on top) */
    var z = rnd.nextFloat() * 0.7f
    private var zTarget = z
    private var tx = x
    private var ty = y
    var mode = CRUISE
        private set
    private var modeTimer = rnd.nextFloat() * 3f
    private var thrust = 0.4f
    private var thrustGoal = 0.4f
    private var kickTimer = rnd.nextFloat()
    private var wanderAng = rnd.nextFloat() * TAU
    private var wanderVel = 0f
    private val pace = 0.8f + rnd.nextFloat() * 0.4f
    /** curious fish come to your finger, shy ones swim away */
    private val curious = rnd.nextFloat() < 0.55f
    private var other: Fish? = null
    private var food = -1

    // ---- how this fish moves (v9): its kind's way of swimming and its own character
    val gaitBase = Gait.of(species)
    val pers = Personality(seed)
    private var gNow = Gait.PLAIN
    private var enNow = 1f
    /** a little extra energy after eating */
    private var fed = 0f
    private var zigT = 1f
    private var backT = 0f
    /** a big turn keeps its direction (no flip-flopping): +1 / -1, 0 = none */
    private var turnSide = 0f
    private var circleA = 0f
    private var circleOff = 0f
    /** leaning into a turn (2.5D) */
    private var roll = 0f
    private var gulped = false
    /** going up to a ripple at (tx, ty) to breathe */
    private var toRipple = false

    // ---- v14: calm waves, turns on the spot, calls (adapted from Nagomi by Mayank Kadam, see Schools.kt)
    /** how hard the tail works, 0 resting .. 1.2 bursting; everything about the swimming wave follows it */
    private var effort = 0.5f
    private val lively0 = species.kind == Kind.FISH
    /** seconds until this fish answers a tap (-1 = not called), and where the tap was */
    private var callWait = -1f
    private var callX = 0f; private var callY = 0f; private var callAge = 0f
    /** seconds to the next tiny gulp at the surface */
    private var kissT = 1f + rnd.nextFloat() * 5f
    var time = rnd.nextFloat() * 100f
        private set

    // ---------------------------------------------------------------- body
    private val n = species.segments
    private var segLen = length / n
    private val sx = FloatArray(n + 1)
    private val sy = FloatArray(n + 1)
    var phase = rnd.nextFloat() * 10f
        private set
    private var finPhase = rnd.nextFloat() * 10f
    private var breath = rnd.nextFloat() * 10f
    private var mouthOpen = 0f
    private var bodyWave = 0.4f
    private var tailOff = 0f
    private var tailVel = 0f
    private var finOpen = 0.6f
    private var puff = 0f
    private var puffGoal = 0f
    private var sparkTimer = 0f

    private val cx = FloatArray(n + 1)
    private val cy = FloatArray(n + 1)
    private val nx = FloatArray(n + 1)
    private val ny = FloatArray(n + 1)
    private val half = FloatArray(n + 1)

    // ---------------------------------------------------------------- 3D (seen from above, with perspective)
    /** does this kind have a body that bends in 3D (not jellyfish, crabs...) */
    private val solid3d = species.kind != Kind.JELLY && !species.kind.critter
    /** how much each body joint points up (+) or down (-); the head leads, the body follows a moment later */
    private val pit = FloatArray(n + 1)
    /** height of each body point in px (+ = closer to you), and its size from perspective (1 = flat) */
    private val hz = FloatArray(n + 1)
    private val pk = FloatArray(n + 1) { 1f }
    /** speed of going up / down (depth per second) */
    private var zVel = 0f
    /** seconds left with the mouth at the surface, taking air */
    private var gulpT = 0f
    /** swimming up fast, about to jump */
    var runUp = 0f
    /** screen direction that "up" leans to (away from the shadow) */
    private var upX = 0f
    private var upY = 0f
    private var viewD = 2f
    private var flat = true

    val body = Path()
    val tail = Path()
    private val ridge = Path()
    private val finL = Path()
    private val finR = Path()
    private val pelL = Path()
    private val pelR = Path()
    private val dorsalP = Path()
    private val line = Path()
    private val ex = FloatArray(11)
    private val ey = FloatArray(11)
    private val hsv = FloatArray(3)

    // pattern (fixed per fish): blobs at (t, side, radius, color 0 = mark / 1 = mark2 / 2 = light)
    private val bt = FloatArray(16)
    private val bs = FloatArray(16)
    private val br = FloatArray(16)
    private val bc = IntArray(16)
    private var blobs = 0
    /** pixel look: this fish's own version of its kind's bold patches (5 numbers each, see [Pix.patches]) */
    private var bold: FloatArray? = null
    private var pr = Random(0)

    init {
        for (i in 0..n) {
            sx[i] = x - cos(heading) * segLen * i
            sy[i] = y - sin(heading) * segLen * i
        }
        makePattern()
    }

    private fun blob(t: Float, s: Float, r: Float, col: Int) {
        if (blobs >= bt.size) return
        bt[blobs] = t; bs[blobs] = s; br[blobs] = r; bc[blobs] = col; blobs++
    }

    /** a patch made of 3 overlapping circles, so its edge looks natural */
    private fun patch(t: Float, s: Float, r: Float, col: Int) {
        blob(t, s, r, col)
        blob(t + (pr.nextFloat() - 0.5f) * 0.09f, s + (pr.nextFloat() - 0.5f) * 0.6f, r * (0.6f + pr.nextFloat() * 0.3f), col)
        blob(t + (pr.nextFloat() - 0.5f) * 0.09f, s + (pr.nextFloat() - 0.5f) * 0.6f, r * (0.5f + pr.nextFloat() * 0.3f), col)
    }

    private fun makePattern() {
        blobs = 0
        bold = Pix.patches(species.pattern)?.copyOf()?.also { b ->
            val r = Random(seed xor 0x2b1d)
            val flip = if (r.nextBoolean()) 1f else -1f
            for (i in b.indices step 5) {
                b[i] = (b[i] + (r.nextFloat() - 0.5f) * 0.1f).coerceIn(0.08f, 0.85f)
                b[i + 1] *= 0.8f + r.nextFloat() * 0.5f
                b[i + 2] *= 0.85f + r.nextFloat() * 0.35f
                b[i + 3] = b[i + 3] * flip + (r.nextFloat() - 0.5f) * 0.25f
            }
        }
        pr = Random(seed xor 0x5f3759) // same pattern every time for this fish
        fun f() = pr.nextFloat()
        when (species.pattern) {
            Pattern.KOHAKU -> repeat(2 + pr.nextInt(2)) { patch(0.12f + f() * 0.6f, (f() - 0.5f) * 0.8f, 0.7f + f() * 0.5f, 0) }
            Pattern.SANKE -> {
                repeat(2) { patch(0.12f + f() * 0.6f, (f() - 0.5f) * 0.8f, 0.6f + f() * 0.5f, 0) }
                repeat(3) { blob(0.2f + f() * 0.6f, (f() - 0.5f) * 1.4f, 0.25f + f() * 0.2f, 1) }
            }
            Pattern.SHOWA -> {
                repeat(2) { patch(0.1f + f() * 0.6f, (f() - 0.5f) * 0.8f, 0.6f + f() * 0.4f, 0) }
                repeat(2) { patch(0.2f + f() * 0.6f, (f() - 0.5f) * 1.2f, 0.4f + f() * 0.3f, 1) }
            }
            Pattern.TANCHO -> blob(0.09f, 0f, 0.75f, 0)
            Pattern.CALICO -> if (look.mark != 0) {
                repeat(2 + pr.nextInt(2)) { patch(0.1f + f() * 0.7f, (f() - 0.5f) * 1f, 0.45f + f() * 0.4f, 0) }
            }
            Pattern.SPECKLE -> repeat(8) { blob(0.15f + f() * 0.75f, (f() - 0.5f) * 1.5f, 0.2f + f() * 0.18f, 0) }
            Pattern.DOTS -> repeat(12) { blob(0.1f + f() * 0.85f, (f() - 0.5f) * 1.6f, 0.14f + f() * 0.12f, if (f() < 0.3f && look.mark2 != 0) 1 else 0) }
            else -> {}
        }
    }

    fun recolor(l: FishLook) {
        look = l
        makePattern()
    }

    /** new size, same fish and same place */
    fun resize(newLen: Float) {
        if (abs(newLen - length) < 0.5f) return
        length = newLen
        segLen = newLen / n
        for (i in 1..n) {
            val vx = sx[i] - sx[i - 1]
            val vy = sy[i] - sy[i - 1]
            val d = max(0.001f, hypot(vx, vy))
            sx[i] = sx[i - 1] + vx / d * segLen
            sy[i] = sy[i - 1] + vy / d * segLen
        }
    }

    // ================================================================ reactions from outside

    /** a tap on the glass: dart away (from a point, or anywhere), puffers puff up */
    fun startle(px: Float, py: Float, hasPoint: Boolean, pond: Pond) {
        if (species.special == Special.PUFF) puffGoal = 1f
        if (species.kind == Kind.JELLY) return
        val away = if (hasPoint) atan2(y - py, x - px) else heading + (rnd.nextFloat() - 0.5f) * 2f
        mode = DART
        modeTimer = 0.5f + rnd.nextFloat() * 0.5f
        tx = (x + cos(away) * length * 4f).coerceIn(pond.left, pond.right)
        ty = (y + sin(away) * length * 4f).coerceIn(pond.top, pond.bottom)
        zTarget = rnd.nextFloat() * 0.4f
    }

    /** come up to breathe at a ripple. false = busy (eating, fleeing, playing...) */
    fun goSurfaceAt(px: Float, py: Float): Boolean {
        if (species.kind != Kind.FISH || mode == DART || mode == FLEE || mode == CHASE || mode == EAT || mode == SURFACE) return false
        mode = SURFACE
        toRipple = true
        gulped = false
        tx = px; ty = py
        zTarget = 1f
        modeTimer = 5f
        return true
    }

    /** a tap at (px, py) calls this fish; [far] = how far away the slowest one is */
    fun call(px: Float, py: Float, far: Float, all: Boolean) {
        if (species.kind != Kind.FISH || jumpT >= 0f || runUp > 0f || mode == DART) return
        if (!all && !curious) return
        val d = (hypot(x - px, y - py) / max(1f, far)).coerceIn(0f, 1f)
        callX = px; callY = py
        callWait = 0.04f + d.pow(1.5f) * 1.05f + rnd.nextFloat() * 0.18f + (1f - pers.bold) * 0.3f
    }

    fun beChased(by: Fish, seconds: Float) {
        if (mode == REST || species.kind != Kind.FISH) return
        other = by
        mode = FLEE
        modeTimer = seconds
    }

    // ================================================================ behaviour

    private fun newTarget(p: Pond) {
        val s = p.settings
        // favorite spot: shy fish go home more often
        val homeBias = if (s.motPersonality) 0.18f + 0.3f * (1f - pers.bold) else 0.3f
        if (s.motHome && rnd.nextFloat() < homeBias) { homeTarget(p); return }
        // look at a few places and mostly pick one ahead and not too close: fewer sudden U-turns,
        // most of all in the narrow edge layout
        var bx = x; var by = y; var best = Float.MAX_VALUE
        for (k in 0 until 3) {
            val pt = p.target(rnd, x, y, length * 0.8f)
            val ddx = pt[0] - x; val ddy = pt[1] - y
            val dist = hypot(ddx, ddy)
            var turn = abs(atan2(ddy, ddx) - heading)
            if (turn > PIf) turn = TAU - turn
            val score = turn + (if (dist < length * 2.5f) 1.5f else 0f) + rnd.nextFloat() * 0.8f
            if (score < best) { best = score; bx = pt[0]; by = pt[1] }
        }
        tx = bx
        ty = by
    }

    /** somewhere near its favorite spot (a plant it likes, or a place in the pond) */
    private fun homeTarget(p: Pond) {
        val n = p.plantCount()
        if (pers.homeOnPlant && n > 0) {
            val k = (seed and 0x7fffffff) % n
            tx = p.plantX(k); ty = p.plantY(k)
        } else {
            val pt = p.randomPoint(Random(seed xor 0x40e), length)
            tx = pt[0]; ty = pt[1]
        }
        val a = rnd.nextFloat() * TAU
        val r = length * (0.4f + rnd.nextFloat() * 1.6f)
        tx = (tx + cos(a) * r).coerceIn(p.left, p.right)
        ty = (ty + sin(a) * r).coerceIn(p.top, p.bottom)
    }

    /** a fish to meet: near and of a kind that swims */
    private fun someoneNear(p: Pond, within: Float): Fish? {
        var best: Fish? = null
        var bd = within
        for (o in p.fish) {
            if (o === this || o.species.kind != Kind.FISH || o.jumpT >= 0f) continue
            val d = hypot(o.x - x, o.y - y)
            if (d < bd && rnd.nextFloat() < 0.7f) { bd = d; best = o }
        }
        return best
    }

    /** Up and down in the water, and how much the body points up or down while doing it. */
    private fun moveDepth(dt: Float, p: Pond) {
        gulpT = max(0f, gulpT - dt)
        if (runUp > 0f) { runUp -= dt; zTarget = 1f }
        if (jumpT >= 0f) { zTarget = if (jumpT < 0.7f) 1f else 0.45f }
        val quick = mode == SURFACE || mode == EAT || runUp > 0f || jumpT >= 0f
        val maxV = if (runUp > 0f || jumpT >= 0f) 1.6f else if (quick) 0.55f else 0.2f
        val want = ((zTarget - z) * (if (quick) 2.2f else 0.8f)).coerceIn(-maxV, maxV)
        zVel += (want - zVel) * min(1f, 3f * dt)
        z = (z + zVel * dt).coerceIn(0f, 1f)
        if (!p.settings.depth25 || !solid3d) { flat = true; return }

        // the way it goes: forward speed against up / down speed
        val v = max(speed, length * 0.22f)
        var goal = atan2(zVel * length * 1.5f, v)
        when {
            runUp > 0f -> goal = 0.95f
            gulpT > 0f -> goal = 0.85f
            mode == SURFACE && !gulped && z > 0.45f -> goal = max(goal, 0.7f)
            mode == SURFACE && gulped && z > 0.45f -> goal = -0.9f
            mode == EAT && z > 0.6f -> goal = max(goal, 0.35f)
            mode == FORAGE && speed < length * 0.3f -> goal = -0.4f
        }
        // round slow fish and bottom fish point up and down less
        goal = goal.coerceIn(-0.95f, 0.95f) * (if (species.kind == Kind.RAY || species.kind == Kind.SERPENT) 0.6f else 1f)
        if (jumpT < 0f) {
            pit[0] += (goal - pit[0]) * min(1f, 3.4f * dt)
            // the body follows the head a moment later, joint by joint
            val follow = min(1f, 1.9f * n * dt)
            for (i in 1..n) pit[i] += (pit[i - 1] - pit[i]) * follow
        }
        p.shadowVec(1f, tmp2)
        val l = max(0.001f, hypot(tmp2[0], tmp2[1]))
        upX = -tmp2[0] / l; upY = -tmp2[1] / l
        viewD = 3.3f - 0.21f * p.settings.persp
        heights()
    }

    private val tmp2 = FloatArray(2)

    /** the arc of a jump: 0 at the surface, below it before and after */
    private fun arc(u: Float) = length * JUMP_H * (if (u < 0f) 4f * u else if (u > 1f) 4f * (1f - u) else 4f * u * (1f - u))

    /** where the head is on the arc (0 leaves the water .. 1 back in; goes on until the tail is in too) */
    private fun arcU() = jumpT * (1f + JUMP_LAG)

    /** height of every body point, from how the body points (swimming) or from the arc (jumping) */
    private fun heights() {
        hz[0] = 0f
        for (i in 1..n) hz[i] = hz[i - 1] - segLen * sin(pit[i])
        val piv = (n * 0.42f).toInt()
        val h0 = hz[piv]
        for (i in 0..n) hz[i] -= h0
        if (jumpT >= 0f) {
            // every point flies the same arc, the tail later than the head
            val u = arcU()
            val mixIn = (min(jumpT / 0.14f, (1f - jumpT) / 0.14f)).coerceIn(0f, 1f)
            var prev = arc(u)
            for (i in 0..n) {
                var h = arc(u - JUMP_LAG * i / n)
                if (i > 0) h = h.coerceIn(prev - segLen * 0.9f, prev + segLen * 0.9f)
                // how it points now, so it goes on smoothly when the jump is over
                if (i > 0) pit[i] = asin(((prev - h) / segLen).coerceIn(-0.9f, 0.9f))
                prev = h
                hz[i] += (h - hz[i]) * mixIn
            }
            pit[0] = pit[1]
        }
        flat = true
        for (i in 0..n) {
            if (abs(hz[i]) > length * 0.012f) flat = false
            pk[i] = 1f / (1f - (hz[i] / (length * viewD)).coerceIn(-1.5f, 0.62f))
        }
    }

    val lastJoint get() = n

    /** the joint where a jumping body goes through the water surface (-1 = all of it is out, or in) */
    fun waterline(): Int {
        if (jumpT < 0f) return -1
        for (i in 1..n) if ((hz[i] >= 0f) != (hz[i - 1] >= 0f)) return i
        return -1
    }
    fun headOut() = hz[0] >= 0f
    fun lineX(i: Int) = (cx[i] + cx[max(0, i - 1)]) / 2f
    fun lineY(i: Int) = (cy[i] + cy[max(0, i - 1)]) / 2f
    fun lineAngle(i: Int) = atan2(cy[i - 1] - cy[i], cx[i - 1] - cx[i])
    fun midHeight() = hz[n / 2]

    /** another fish asks to circle with it (on the other side of the circle) */
    fun circleWith(by: Fish, seconds: Float, angle: Float) {
        if (mode == REST || mode == EAT || mode == CHASE || mode == FLEE || species.kind != Kind.FISH) return
        other = by; mode = CIRCLE; modeTimer = seconds; circleA = angle; circleOff = PIf
    }

    private val wts = FloatArray(14)

    /** a sharp turn on the spot, toward free water */
    private fun pivot(p: Pond) {
        var side = if (rnd.nextFloat() < 0.5f) 1f else -1f
        val ang = 0.85f + rnd.nextFloat() * 1.5f
        // when one way leads out of the pond, take the other
        if (!p.inside(x + cos(heading + ang * side) * length * 2f, y + sin(heading + ang * side) * length * 2f)) side = -side
        tx = x + cos(heading + ang * side) * length * 4f
        ty = y + sin(heading + ang * side) * length * 4f
        mode = PIVOT
        modeTimer = 0.32f + rnd.nextFloat() * 0.46f
    }

    private fun choose(p: Pond) {
        val s = p.settings
        val before = mode
        other = null
        food = -1
        gulped = false
        toRipple = false
        val g = gNow
        val pe = s.motPersonality
        val en = enNow
        val fish = species.kind == Kind.FISH
        val many = p.fish.size > 1
        if (s.motLively && fish && jumpT < 0f && runUp <= 0f) {
            // out of a turn: a quick burst or calmly on. After hanging still: often a turn first
            if (before == PIVOT && rnd.nextFloat() < 0.38f) {
                mode = DART; modeTimer = 0.32f + rnd.nextFloat() * 0.5f
                tx = (x + cos(heading) * length * 4f).coerceIn(p.left, p.right); ty = (y + sin(heading) * length * 4f).coerceIn(p.top, p.bottom)
                return
            }
            if ((before == HOVER || before == LOOK) && rnd.nextFloat() < 0.34f) { pivot(p); return }
        }
        java.util.Arrays.fill(wts, 0f)
        if (s.surface && fish) wts[0] = 0.10f
        if (s.chase && fish && species.school < 0.5f && many) wts[1] = 0.07f * (if (pe) 0.4f + pers.bold else 1f) * en
        if (s.nibble && p.plantCount() > 0 && fish) wts[2] = 0.10f * (if (pe) 0.5f + pers.curious else 1f)
        if (s.rest) wts[3] = (0.08f + species.calm * 0.12f) * g.rest * (if (pe) pers.restful else 1f) / en
        wts[4] = (0.03f + species.calm * 0.3f) * g.hover
        if (fish) wts[5] = 0.06f * g.dart * en
        wts[6] = 0.5f * en
        if (s.motIdle && fish) {
            wts[7] = 0.1f * g.hover * (if (pe) 0.5f + pers.curious else 1f) // look around
            wts[8] = 0.08f * (if (g == Gait.BOTTOM) 4f else 1f) // forage / sniff along
        }
        if (s.motSocial && fish && many) {
            val soc = if (pe) pers.social * 2f else 1f
            wts[9] = 0.035f * soc // circle together
            wts[10] = 0.08f * soc * (if (species.school > 0f) 0.4f else 1f) // follow the leader
            wts[11] = 0.05f * (if (pe) pers.curious * 2f else 1f) // look at another fish
        }
        if (s.motHome) wts[12] = 0.08f * (if (pe) 1.5f - pers.bold else 1f) // go home
        if (s.motLively && fish) wts[13] = 0.09f * g.turn * en // turn on the spot
        var sum = 0f
        for (w in wts) sum += w
        var r = rnd.nextFloat() * sum
        var pick = 6
        for (i in wts.indices) { r -= wts[i]; if (r <= 0f) { pick = i; break } }
        val slow = 1f / en.coerceAtLeast(0.4f)
        when (pick) {
            0 -> { mode = SURFACE; modeTimer = 3f + rnd.nextFloat() * 2f; zTarget = 1f; newTarget(p) }
            1 -> {
                val o = p.fish[rnd.nextInt(p.fish.size)]
                if (o !== this && o.species.kind == Kind.FISH && o.mode != CHASE) {
                    val secs = 2.5f + rnd.nextFloat() * 3f
                    other = o; mode = CHASE; modeTimer = secs
                    o.beChased(this, secs)
                } else { mode = CRUISE; modeTimer = 3f; newTarget(p) }
            }
            2 -> { val k = rnd.nextInt(p.plantCount()); tx = p.plantX(k); ty = p.plantY(k); mode = PECK; modeTimer = 6f + rnd.nextFloat() * 3f }
            3 -> {
                mode = REST; modeTimer = (4f + rnd.nextFloat() * 7f) * slow; zTarget = rnd.nextFloat() * 0.2f
                if (s.motHome && rnd.nextFloat() < 0.6f) homeTarget(p)
                else if (p.plantCount() > 0 && rnd.nextBoolean()) { val k = rnd.nextInt(p.plantCount()); tx = p.plantX(k); ty = p.plantY(k) } else newTarget(p)
            }
            4 -> { mode = HOVER; modeTimer = (1.5f + rnd.nextFloat() * 3.5f) * (0.6f + 0.4f * g.hover) }
            5 -> { mode = DART; modeTimer = 0.4f + rnd.nextFloat() * 0.5f; newTarget(p) }
            7 -> { mode = LOOK; modeTimer = 2f + rnd.nextFloat() * 3f }
            8 -> {
                mode = FORAGE; modeTimer = 5f + rnd.nextFloat() * 6f; zTarget = 0.05f
                if (s.motHome && rnd.nextBoolean()) homeTarget(p) else newTarget(p)
            }
            9 -> {
                val o = someoneNear(p, length * 8f)
                if (o != null) {
                    val secs = 4f + rnd.nextFloat() * 4f
                    other = o; mode = CIRCLE; modeTimer = secs; circleA = atan2(y - o.y, x - o.x); circleOff = 0f
                    o.circleWith(this, secs, circleA)
                } else { mode = CRUISE; modeTimer = 4f; newTarget(p) }
            }
            10 -> {
                val o = someoneNear(p, length * 10f)
                if (o != null && o.other !== this) { other = o; mode = LEAD; modeTimer = 5f + rnd.nextFloat() * 8f }
                else { mode = CRUISE; modeTimer = 4f; newTarget(p) }
            }
            11 -> {
                val o = someoneNear(p, length * 9f)
                if (o != null) { other = o; mode = INSPECT; modeTimer = 2f + rnd.nextFloat() * 2.5f } else { mode = HOVER; modeTimer = 2f }
            }
            12 -> { mode = CRUISE; modeTimer = 5f + rnd.nextFloat() * 6f; homeTarget(p) }
            13 -> pivot(p)
            else -> { mode = CRUISE; modeTimer = (4f + rnd.nextFloat() * 8f) * (0.7f + 0.3f * g.coast); newTarget(p) }
        }
        if (mode != SURFACE && mode != REST && mode != FORAGE && rnd.nextFloat() < 0.4f) zTarget = 0.15f + rnd.nextFloat() * 0.6f
    }

    fun update(dt: Float, p: Pond) {
        time += dt
        val st = p.settings
        gNow = if (st.motStyle) gaitBase else Gait.PLAIN
        fed = max(0f, fed - dt)
        enNow = (if (st.motPersonality) pers.energy else 1f) *
            (if (st.motEnergy) Daily.energy(p.hour, p.night) * (if (fed > 0f) 1.3f else 1f) else 1f)
        val lively = st.motLively && lively0
        modeTimer -= dt
        if (modeTimer <= 0f) choose(p)
        if (callWait >= 0f) {
            callWait -= dt
            if (callWait < 0f && jumpT < 0f && runUp <= 0f && mode != EAT) {
                mode = CALLED; modeTimer = 4.4f; callAge = 0f; zTarget = 0.95f; other = null
            }
        }

        // food close by? go eat
        if (food < 0 && mode != CHASE && mode != FLEE && (mode != CALLED || callAge > 1f) && species.kind == Kind.FISH) {
            val k = p.nearestFood(x, y, length * 8f)
            if (k >= 0 && rnd.nextFloat() < 2.5f * dt) { food = k; mode = EAT; modeTimer = 6f }
        }
        if (mode == EAT) {
            if (!p.foodAlive(food)) { food = -1; modeTimer = 0f } else {
                tx = p.foodX(food); ty = p.foodY(food); zTarget = 0.9f
                if (hypot(tx - x, ty - y) < length * 0.3f) { p.eatFood(food, x, y); mouthOpen = 1f; food = -1; modeTimer = 0.5f; fed = 25f }
            }
        }
        // a finger on the water: come to it or swim away (mixed: curious fish come, shy ones flee)
        if (p.fingerDown && species.kind != Kind.JELLY && mode != CHASE) {
            val d = hypot(p.fingerX - x, p.fingerY - y)
            val style = p.settings.touchStyle
            val comes = style == 2 || (style == 0 && curious)
            if (comes) {
                if (d < length * (if (style == 2) 12f else 6f) && mode != DART && mode != CALLED) {
                    tx = p.fingerX; ty = p.fingerY
                    if (mode != EAT) { mode = FOLLOW; modeTimer = 0.6f; zTarget = 0.8f }
                }
            } else if (d < length * (if (style == 1) 4f else 2.5f) && mode != DART) startle(p.fingerX, p.fingerY, true, p)
        }
        when (mode) {
            CHASE -> { val o = other; if (o != null) { tx = o.x; ty = o.y } else modeTimer = 0f }
            FLEE -> { val o = other; if (o != null) {
                val a = atan2(y - o.y, x - o.x)
                tx = (x + cos(a) * length * 3f).coerceIn(p.left, p.right)
                ty = (y + sin(a) * length * 3f).coerceIn(p.top, p.bottom)
            } }
            SURFACE -> if (z > 0.9f && !gulped && (!toRipple || hypot(tx - x, ty - y) < length * 0.9f)) {
                // a gulp of air at the surface: stays a moment with the head up, then dives head first
                gulped = true; mouthOpen = 1f
                gulpT = 0.9f
                p.ripple(headX(), headY(), length * 0.9f, attract = false)
                modeTimer = 2.6f
                toRipple = false
            } else if (gulped && gulpT <= 0f) zTarget = 0.25f
            CRUISE -> if (hypot(tx - x, ty - y) < length * 0.9f) {
                if (rnd.nextFloat() < species.calm * 0.5f * gNow.hover) { mode = HOVER; modeTimer = 1f + rnd.nextFloat() * 2.5f } else newTarget(p)
            }
            // called by a tap: straight there, then round and round it
            CALLED -> {
                callAge += dt
                val dx = callX - x; val dy = callY - y; val d = max(1f, hypot(dx, dy))
                if (d > length * 0.75f) { tx = callX; ty = callY } else {
                    val h = pers.handed
                    tx = x + (-dy / d * h - dx / d * 0.3f) * length * 3f
                    ty = y + (dx / d * h - dy / d * 0.3f) * length * 3f
                }
            }
            // two fish swim round each other
            CIRCLE -> { val o = other; if (o == null || o.jumpT >= 0f) modeTimer = 0f else {
                circleA += dt * 1.1f * pers.handed
                val mx = (x + o.x) / 2f; val my = (y + o.y) / 2f
                val rr = (length + o.length) * 0.55f
                tx = mx + cos(circleA + circleOff) * rr; ty = my + sin(circleA + circleOff) * rr
            } }
            // follow the leader, a little behind and to the side
            LEAD -> { val o = other; if (o == null) modeTimer = 0f else {
                val side = pers.handed * o.length * 0.35f
                tx = o.x - cos(o.heading) * o.length * 1.3f - sin(o.heading) * side
                ty = o.y - sin(o.heading) * o.length * 1.3f + cos(o.heading) * side
            } }
            // swim up to another fish and look at it, nose to nose
            INSPECT -> { val o = other; if (o == null) modeTimer = 0f else {
                val a = atan2(y - o.y, x - o.x)
                tx = o.x + cos(a) * (o.length * 0.5f + length * 0.7f); ty = o.y + sin(a) * (o.length * 0.5f + length * 0.7f)
            } }
            // sniffing along slowly, small stops and nudges
            FORAGE -> if (hypot(tx - x, ty - y) < length * 0.7f) {
                val a = heading + (rnd.nextFloat() - 0.5f) * 2.2f
                tx = (x + cos(a) * length * (0.8f + rnd.nextFloat())).coerceIn(p.left, p.right)
                ty = (y + sin(a) * length * (0.8f + rnd.nextFloat())).coerceIn(p.top, p.bottom)
            }
            else -> {}
        }
        moveDepth(dt, p)

        // ---- thrust (eased): burst and coast ----
        kickTimer -= dt
        val g = gNow
        if (kickTimer <= 0f) {
            // each kind has its own rhythm of tail kicks and glides
            if (thrustGoal < 0.3f) { thrustGoal = g.burstPow * (0.8f + 0.4f * rnd.nextFloat()) * enNow.coerceIn(0.5f, 1.4f); kickTimer = g.burst + rnd.nextFloat() * g.burstVar }
            else { thrustGoal = g.coastPow * (0.5f + rnd.nextFloat()); kickTimer = (g.coast + rnd.nextFloat() * g.coastVar) / enNow.coerceIn(0.5f, 1.5f) }
        }
        val near = hypot(tx - x, ty - y) < length
        val goal = when (mode) {
            LOOK -> 0.03f
            FORAGE -> if (near) 0.05f else min(0.35f, thrustGoal)
            CIRCLE -> 0.35f
            LEAD -> if (near) 0.2f else 0.55f
            INSPECT -> if (hypot(tx - x, ty - y) < length * 0.5f) 0.03f else 0.4f
            HOVER -> 0.06f
            REST -> if (near) 0.03f else 0.3f
            DART, FLEE -> 1f
            PIVOT -> 0.05f
            CALLED -> if (hypot(callX - x, callY - y) < length * 1.4f) 0.5f else 1f
            CHASE -> 0.8f
            PECK -> if (near) 0.1f else thrustGoal
            FOLLOW, EAT -> 0.6f
            SURFACE -> if (toRipple) 0.7f else thrustGoal
            else -> thrustGoal
        }
        thrust += (goal - thrust) * min(1f, 3f * dt)
        var targetSpeed = length * species.speed * pace * (0.12f + 1.0f * thrust) * (if (mode == DART || mode == FLEE) 2.4f else 1f) *
            (if (mode == DART || mode == FLEE || mode == EAT) 1f else enNow.coerceIn(0.5f, 1.5f))
        // a little faster on the way, and a real standstill when hanging in the water
        if (lively && mode != DART && mode != FLEE) targetSpeed *= if (mode == HOVER || mode == LOOK) 0.35f else 1.25f
        if (mode == CALLED) targetSpeed = length * (if (hypot(callX - x, callY - y) < length * 1.4f) 0.7f else 1.75f - 0.35f * min(1f, callAge / 2.6f))
        if (species.kind == Kind.JELLY) targetSpeed *= 0.4f + 1.6f * max(0f, sin(phase))
        if (mode == PECK && near) targetSpeed = length * 0.15f * max(0f, sin(time * 7f))
        if (runUp > 0f || jumpT >= 0f) targetSpeed = length * 1.7f
        if (gulpT > 0f) targetSpeed = length * 0.12f
        val k = if (jumpT >= 0f || runUp > 0f || mode == CALLED) 5f else if (mode == PIVOT) 4.2f else if (targetSpeed > speed) 1.8f else 0.7f
        speed += (targetSpeed - speed) * min(1f, k * dt)

        // ---- where to go ----
        wanderVel += ((rnd.nextFloat() - 0.5f) * 3f - wanderVel * 1.5f) * dt
        wanderAng += wanderVel * dt
        var dx = 0f
        var dy = 0f
        if ((mode != HOVER && mode != REST) || !near) {
            val d = max(1f, hypot(tx - x, ty - y))
            dx += (tx - x) / d
            dy += (ty - y) / d
        }
        val wanderW = (if (mode == CHASE || mode == EAT || mode == FOLLOW || mode == PIVOT || mode == CALLED) 0.1f else 0.35f) *
            (if (st.motPersonality) pers.wander else 1f) * (if (species.kind == Kind.JELLY) 0.2f else 1f)
        dx += cos(wanderAng) * wanderW
        dy += sin(wanderAng) * wanderW
        // natural curves: the route bends in slow S-curves instead of a straight line to the goal
        if (st.motCurves && mode != EAT && mode != CHASE && mode != FLEE && mode != INSPECT && mode != PIVOT && mode != CALLED && species.kind != Kind.JELLY) {
            val ph = if (st.motPersonality) pers.curvePhase else 0f
            val sp = if (st.motPersonality) pers.curveSpeed else 1f
            val bend = g.curve * sin(time * g.curveFreq * sp + ph) * (if (st.motPersonality) pers.wander else 1f) *
                (if (p.isRing) 0.4f else 1f) // narrow edges: gentler curves
            val ca = cos(bend); val sa = sin(bend)
            val ndx = dx * ca - dy * sa
            dy = dx * sa + dy * ca
            dx = ndx
        }

        var sepX = 0f; var sepY = 0f; var aliX = 0f; var aliY = 0f; var cohX = 0f; var cohY = 0f; var c = 0
        val view = length * 4f
        val ghost = species.special == Special.GHOST
        for (o in p.fish) {
            if (o === this) continue
            val ox = o.x - x
            val oy = o.y - y
            val d = hypot(ox, oy)
            if (d < 0.01f) continue
            if (!ghost && o !== other) {
                val nr = (length + o.length) * 0.45f * (1.1f - 0.7f * abs(z - o.z))
                if (d < nr) { val s = (nr - d) / nr; sepX -= ox / d * s * s; sepY -= oy / d * s * s }
            }
            if (species.school > 0f && o.species === species && d < view) {
                c++; aliX += cos(o.heading); aliY += sin(o.heading); cohX += ox; cohY += oy
            }
            // everyone likes the lucky golden fish a little
            if (o.species.special == Special.LUCKY && species.special != Special.LUCKY && d < view * 2f && d > length * 2f) {
                dx += ox / d * 0.12f; dy += oy / d * 0.12f
            }
        }
        if (c > 0) {
            val s = species.school
            dx += (aliX / c * 0.6f + cohX / c / view * 0.8f) * s
            dy += (aliY / c * 0.6f + cohY / c / view * 0.8f) * s
        }
        dx += sepX * 1.5f
        dy += sepY * 1.5f
        p.steer(x, y, length * 1.1f)
        dx += p.pushX * 2.5f
        dy += p.pushY * 2.5f

        // ---- turn with momentum (eases in and out) ----
        if (dx != 0f || dy != 0f) {
            var diff = atan2(dy, dx) - heading
            while (diff > PIf) diff -= TAU
            while (diff < -PIf) diff += TAU
            val maxRate = when (mode) {
                HOVER, REST -> 0.6f
                DART, FLEE -> 3.5f
                PIVOT -> 4.6f
                CALLED -> 3.2f
                CHASE -> 2.4f
                else -> 0.8f + 1.4f * thrust
            } * (if (species.kind == Kind.SERPENT) 0.6f else 1f)
            var rate = maxRate * (if (mode == PIVOT) min(1.2f, sqrt(g.turn)) else g.turn)
            if (st.motCurves && mode != PIVOT) {
                // a big turn: fast fish bank round in a wide arc and keep that direction (no flip-flop),
                // slow fish can turn on the spot
                val fast = (speed / (length * 0.9f)).coerceIn(0f, 1f)
                if (abs(diff) > 1.9f && turnSide == 0f) turnSide = if (st.motPersonality && abs(diff) > 2.8f) pers.handed else if (diff > 0) 1f else -1f
                if (abs(diff) < 0.5f) turnSide = 0f
                if (turnSide != 0f && diff * turnSide < 0f) diff += turnSide * TAU
                rate *= 1.3f - 0.55f * fast
            }
            // a jellyfish just drifts: it hardly turns at all (its tentacles trail behind on their own)
            if (species.kind == Kind.JELLY) rate = min(rate, 0.3f)
            val want = (diff * (if (mode == PIVOT) 4.5f else 2.2f)).coerceIn(-rate, rate)
            angVel += (want - angVel) * min(1f, (if (species.kind == Kind.JELLY) 1f else if (mode == PIVOT) 8f else 3.5f) * dt)
        } else {
            angVel *= 1f - min(1f, 2f * dt)
        }
        // looking around while hanging still: the head turns one way, then the other
        if (mode == LOOK) angVel += (sin(time * 1.3f + seed % 5) * 0.9f - angVel) * min(1f, 2f * dt)
        // small darters zigzag; round goldfish waddle
        if (st.motStyle && mode != REST && mode != LOOK) {
            if (g.zig > 0f) {
                zigT -= dt
                if (zigT <= 0f) { zigT = 0.35f + rnd.nextFloat() * 0.9f; if (speed > length * 0.3f) angVel += (rnd.nextFloat() - 0.5f) * 5f * g.zig }
            }
            if (g.wobble > 0f) angVel += sin(time * 4.2f + seed % 7) * 0.6f * g.wobble * dt * 6f
        }
        // in the air it can't steer
        if (jumpT >= 0f) angVel *= 1f - min(1f, 6f * dt)
        heading += angVel * dt
        speed *= 1f - min(0.3f, abs(angVel) * dt * 0.4f)
        // 2.5D: the fish leans (rolls) into its turns
        val rollGoal = if (st.depth25 && species.kind == Kind.FISH) (angVel * 0.35f).coerceIn(-0.5f, 0.5f) else 0f
        roll += (rollGoal - roll) * min(1f, 4f * dt)

        // ---- move: head first, body follows (joints bend only so far) ----
        if (st.motIdle && g.backs && backT <= 0f && speed < length * 0.15f && mode != REST && rnd.nextFloat() < dt * 0.15f) {
            val behind = abs(atan2(ty - y, tx - x) - heading).let { if (it > PIf) TAU - it else it }
            if (behind > 2.2f) backT = 0.7f + rnd.nextFloat() * 0.6f
        }
        val back = if (backT > 0f) { backT -= dt; -length * 0.12f } else 0f
        x = (x + cos(heading) * (speed + back) * dt).coerceIn(p.left - length, p.right + length)
        y = (y + sin(heading) * (speed + back) * dt).coerceIn(p.top - length, p.bottom + length)
        sx[0] = x; sy[0] = y
        var pdx = -cos(heading)
        var pdy = -sin(heading)
        val maxBend = if (species.kind == Kind.SERPENT) 0.32f else 0.2f
        for (i in 1..n) {
            var vx = sx[i] - sx[i - 1]
            var vy = sy[i] - sy[i - 1]
            val d = max(0.001f, hypot(vx, vy))
            vx /= d; vy /= d
            val ang = atan2(pdx * vy - pdy * vx, pdx * vx + pdy * vy)
            // steep = less room to curl sideways (a wide body would fold over itself)
            val most = if (flat) maxBend else maxBend * max(0.25f, cos(pit[i]) * cos(pit[i]))
            if (abs(ang) > most) {
                val a = if (ang > 0) most else -most
                val ca = cos(a); val sa = sin(a)
                vx = pdx * ca - pdy * sa
                vy = pdx * sa + pdy * ca
            }
            // a joint that points up or down looks shorter from above
            val seg = if (flat) segLen else segLen * max(0.6f, cos(pit[i]))
            sx[i] = sx[i - 1] + vx * seg
            sy[i] = sy[i - 1] + vy * seg
            pdx = vx; pdy = vy
        }

        // ---- tail beat (slower for big fish), fins, breathing ----
        val sizeF = sqrt(p.baseLen / max(1f, length)).coerceIn(0.55f, 1.6f)
        val freq = when (species.kind) {
            Kind.JELLY -> 0.6f
            Kind.SERPENT -> 0.5f + 0.8f * thrust
            Kind.RAY -> 0.5f + 0.9f * thrust
            else -> (0.8f + 2.4f * thrust) * sizeF
        }
        if (lively) {
            // a tail that rests, strolls or works hard: slow and wide, not a fast little wiggle
            val goalE = when {
                jumpT >= 0f || runUp > 0f -> 1.2f
                mode == DART || mode == FLEE -> 1.2f
                mode == CALLED -> if (thrust > 0.7f) 1.15f else 0.6f
                mode == PIVOT -> 1f
                mode == HOVER || mode == LOOK || mode == REST -> 0.07f
                else -> 0.13f + 0.8f * thrust
            }
            effort += (goalE - effort) * (1f - exp(-4.5f * dt))
            val rush = (speed / (length * 1.1f)).coerceIn(0f, 1.6f)
            phase += dt * (0.22f + 0.85f * rush + 0.4f * effort) * sizeF * TAU
            bodyWave = effort
        } else {
            phase += dt * freq * TAU
            bodyWave = 0.15f + 0.85f * thrust + min(0.5f, abs(angVel) * 0.25f)
        }
        // calm near the surface: a tiny gulp now and then, with a tiny ring
        if (lively0 && st.kiss && st.ripples) {
            kissT -= dt
            if (kissT <= 0f) {
                val calmNow = mode == HOVER || mode == LOOK || mode == REST || (mode == CRUISE && thrust < 0.3f)
                if (calmNow && z > 0.45f && speed < length * 0.32f && jumpT < 0f && gulpT <= 0f) {
                    p.ripple(headX(), headY(), p.density * 13f, attract = false)
                    mouthOpen = 1f
                    finPhase += 0.6f
                    kissT = 1.6f + rnd.nextFloat() * 4f
                } else kissT = 0.6f + rnd.nextFloat() * 0.9f
            }
        }
        val slow = 1f - min(1f, speed / (length * 0.9f))
        finPhase += dt * (0.9f + 1.6f * slow) * TAU
        finOpen += ((0.3f + 0.9f * slow) - finOpen) * min(1f, 2.5f * dt)
        breath += dt * (if (mode == DART || mode == FLEE) 2.2f else 1.1f) * TAU
        mouthOpen = if (gulpT > 0f) 0.75f + 0.25f * sin(gulpT * 14f) else max(0f, mouthOpen - dt * 1.6f)
        val flick = sin(phase - (if (lively) 6.6f else 5.6f)) * (if (lively) 0.55f * min(1f, bodyWave) else 0.45f * bodyWave.coerceIn(0.15f, 1f)) - angVel * 0.18f
        val stiff = if (species.tail == Tail.VEIL || species.tail == Tail.TWIN) 45f else 100f
        tailVel += ((flick - tailOff) * stiff - tailVel * 8f) * dt
        tailOff += tailVel * dt
        if (puffGoal > 0f && puff > 0.95f && rnd.nextFloat() < 0.4f * dt) puffGoal = 0f
        puff += (puffGoal - puff) * min(1f, (if (puffGoal > puff) 4f else 0.7f) * dt)
        if (species.special == Special.PUFF && puffGoal == 0f && rnd.nextFloat() < 0.01f * dt) puffGoal = 1f

        // ---- particles of special fish ----
        sparkTimer -= dt
        if (sparkTimer <= 0f) {
            when (species.special) {
                Special.SPARKLE -> { p.particle(tailX(), tailY(), look.mark, Pond.SPARK, length * 0.06f); sparkTimer = 0.12f }
                Special.EMBER -> { p.particle(tailX(), tailY(), if (rnd.nextBoolean()) 0xFFFFB347.toInt() else 0xFFFF6A2A.toInt(), Pond.EMBER, length * 0.05f); sparkTimer = 0.15f }
                Special.LUCKY -> { p.particle(x + (rnd.nextFloat() - 0.5f) * length * 0.4f, y + (rnd.nextFloat() - 0.5f) * length * 0.4f, 0xFFFFF0A0.toInt(), Pond.SPARK, length * 0.04f); sparkTimer = 0.5f }
                else -> sparkTimer = 10f
            }
        }
    }

    private fun headX() = cx[0] + (cx[0] - cx[1]) * 0.5f
    private fun headY() = cy[0] + (cy[0] - cy[1]) * 0.5f
    private fun tailX() = sx[n]
    private fun tailY() = sy[n]

    // ================================================================ shapes

    private fun widthAt(t: Float): Float {
        val p = species.widePos
        return when (species.kind) {
            Kind.SERPENT -> if (t < 0.08f) 0.7f + 0.3f * (t / 0.08f) else 1f - ((t - 0.08f) / 0.92f).pow(2f) * 0.75f
            Kind.RAY -> if (t < p) 0.25f + 0.75f * sin(t / p * PIf / 2) else max(0.05f, 1f - ((t - p) / (0.72f - p)).coerceIn(0f, 1f).pow(0.9f) * 0.95f)
            else -> if (t < p) 0.55f + 0.45f * sin(t / p * PIf / 2) else 1f - ((t - p) / (1 - p)).pow(1.35f) * 0.82f
        }
    }

    /** Works out the outline for this frame (call once before drawing). */
    fun shape(pond: Pond) {
        val pix = pond.pix
        val lively = pond.settings.motLively && lively0
        val waveK = when (species.kind) {
            Kind.SERPENT -> 0.11f
            Kind.RAY -> 0.015f
            Kind.JELLY -> 0.06f
            else -> 0.065f
        }
        // the calm look: a wide slow wave that is almost nothing at the head and big at the tail
        val amp = if (lively) length * 0.125f * min(1f, 0.14f / species.width) * (0.06f + 0.94f * bodyWave.coerceIn(0f, 1.25f))
        else length * waveK * bodyWave.coerceIn(0.1f, 1.2f)
        val wavelen = if (species.kind == Kind.SERPENT) 9f else if (lively) 6.1f else 5.2f
        val fat = if (!pix || species.kind != Kind.FISH || species.special == Special.PUFF) 1f else if (species.width <= 0.145f) 1.25f else 1.08f
        val bends = pond.bendsPoints && !species.kind.critter
        // deep down it is seen through moving water: the outline sways a little
        val wob = if (pond.settings.deepWobble && jumpT < 0f && !species.kind.critter) pond.density * 1.7f * Pix.deep(z) else 0f
        val wq = 1f / (pond.density * 8f)
        val puffW = 1f + 0.85f * puff
        for (i in 0..n) {
            val t = i / n.toFloat()
            val a = if (i == 0) 0 else i - 1
            val b = if (i == 0) 1 else i
            var dx = sx[a] - sx[b]
            var dy = sy[a] - sy[b]
            val d = max(0.001f, hypot(dx, dy))
            dx /= d; dy /= d
            nx[i] = -dy; ny[i] = dx
            // most of the wave is in the back; the head yaws a little the other way
            val wave = amp * (if (lively) t.pow(1.72f) - 0.03f * (1f - t) else t.pow(1.6f) - 0.06f * (1f - t)) * sin(phase - t * wavelen)
            cx[i] = sx[i] + nx[i] * wave
            cy[i] = sy[i] + ny[i] * wave
            if (bends) { pond.bend(cx[i], cy[i], tmp2); cx[i] += tmp2[0]; cy[i] += tmp2[1] }
            if (wob > 0.1f) {
                val ox = cx[i]
                cx[i] += sin(cy[i] * wq + pond.time * 1.9f) * wob
                cy[i] += sin(ox * wq * 1.2f + pond.time * 1.5f + 2f) * wob
            }
            var h = length * species.width * widthAt(t) * fat
            if (species.kind == Kind.RAY) h *= 1f + 0.1f * sin(phase * 1.3f - t * 7f)
            if (species.special == Special.PUFF) h *= 1f + (puffW - 1f) * (1f - abs(t - 0.4f) * 1.6f).coerceIn(0f, 1f)
            if (species.kind == Kind.FISH && species.special != Special.PUFF && t < 0.25f) h *= 1f + 0.03f * sin(breath)
            // leaning over: seen a bit from the side, so it looks narrower
            h *= 1f - 0.22f * abs(roll)
            if (wob > 0.1f) h *= 1f + 0.05f * sin(pond.time * 2.3f + t * 9f) * min(1f, wob / pond.density)
            half[i] = if (pix) max(h, pond.artPx * 0.7f) else h
        }
        if (species.kind == Kind.JELLY) return
        if (lively || bends || wob > 0.1f) sides()
        if (!flat) {
            // perspective: what is closer to you gets bigger and moves outward, the rest gets smaller
            val piv = (n * 0.42f).toInt()
            val px = cx[piv]; val py = cy[piv]
            for (i in 0..n) {
                val k = pk[i]
                cx[i] = px + (cx[i] - px) * k + upX * hz[i] * 0.3f
                cy[i] = py + (cy[i] - py) * k + upY * hz[i] * 0.3f
                half[i] *= k
            }
            // the bends changed the directions a little
            sides()
        } else for (i in 0..n) pk[i] = 1f
        outline(body, 1f, 0f)
        // the back (ridge) moves toward the inside of the turn when the fish leans
        outline(ridge, 0.34f, roll * 0.55f)
        buildTail()
        val fp = species.widePos * 0.65f
        if (species.pectoral > 0f) {
            buildFin(finL, fp, 1f, species.pectoral, 0f, false)
            buildFin(finR, fp, -1f, species.pectoral, PIf, false)
        }
        if (species.pelvic > 0f) {
            buildFin(pelL, 0.5f, 1f, species.pelvic, 0.8f, species.ribbons)
            buildFin(pelR, 0.5f, -1f, species.pelvic, 0.8f + PIf, species.ribbons)
        }
        if (species.dorsal > 0f) buildDorsal()
    }

    /** which way "sideways" is at every joint, from the finished points */
    private fun sides() {
        for (i in 0..n) {
            val a = if (i == 0) 0 else i - 1
            val b = if (i == 0) 1 else if (i == n) n else i + 1
            val dx = cx[a] - cx[b]; val dy = cy[a] - cy[b]
            val d = hypot(dx, dy)
            if (d > segLen * 0.12f) { nx[i] = -dy / d; ny[i] = dx / d }
        }
    }

    private fun outline(p: Path, scale: Float, shift: Float) {
        p.rewind()
        val nose = if (species.kind == Kind.SERPENT) 0.3f else 0.42f
        val hx = cx[0] + (cx[0] - cx[1]) * nose
        val hy = cy[0] + (cy[0] - cy[1]) * nose
        fun lx(i: Int) = cx[i] + nx[i] * half[i] * (scale + shift)
        fun ly(i: Int) = cy[i] + ny[i] * half[i] * (scale + shift)
        fun rx(i: Int) = cx[i] - nx[i] * half[i] * (scale - shift)
        fun ry(i: Int) = cy[i] - ny[i] * half[i] * (scale - shift)
        p.moveTo(hx, hy)
        p.quadTo(lx(0), ly(0), (lx(0) + lx(1)) / 2, (ly(0) + ly(1)) / 2)
        for (i in 1 until n) p.quadTo(lx(i), ly(i), (lx(i) + lx(i + 1)) / 2, (ly(i) + ly(i + 1)) / 2)
        p.lineTo(lx(n), ly(n))
        p.lineTo(rx(n), ry(n))
        p.lineTo((rx(n - 1) + rx(n)) / 2, (ry(n - 1) + ry(n)) / 2)
        for (i in n - 1 downTo 1) p.quadTo(rx(i), ry(i), (rx(i - 1) + rx(i)) / 2, (ry(i - 1) + ry(i)) / 2)
        p.quadTo(rx(0), ry(0), hx, hy)
        p.close()
    }

    private fun buildTail() {
        tail.rewind()
        if (species.tail == Tail.NONE) return
        var dx = cx[n] - cx[n - 1]
        var dy = cy[n] - cy[n - 1]
        val d = max(0.001f, hypot(dx, dy))
        dx /= d; dy /= d
        val rootX = cx[n]
        val rootY = cy[n]
        // a tail that points up or down looks shorter, a close one bigger
        val len = length * species.tailLen * pk[n] * (if (flat) 1f else 0.35f + 0.65f * cos(pit[n]))
        if (species.tail == Tail.WHIP) {
            val a = atan2(dy, dx) + tailOff * 0.6f
            val mx = rootX + cos(a) * len * 0.5f
            val my = rootY + sin(a) * len * 0.5f
            val a2 = a + tailOff * 0.8f
            val w = max(half[n], length * 0.012f)
            tail.moveTo(rootX + nx[n] * w, rootY + ny[n] * w)
            tail.quadTo(mx, my, rootX + cos(a2) * len, rootY + sin(a2) * len)
            tail.quadTo(mx, my, rootX - nx[n] * w, rootY - ny[n] * w)
            tail.close()
            return
        }
        val base = atan2(dy, dx) + tailOff
        val fork: Float
        val round: Float
        val ripple: Float
        when (species.tail) {
            Tail.FORK -> { fork = 0.5f; round = 0.08f; ripple = 0.03f }
            Tail.FAN -> { fork = 0f; round = 0.3f; ripple = 0.05f }
            Tail.VEIL -> { fork = 0.06f; round = 0.18f; ripple = 0.12f }
            else -> { fork = 0.38f; round = 0.05f; ripple = 0.09f }
        }
        val spread = species.tailSpread * (0.85f + 0.15f * finOpen)
        val m = ex.size - 1
        for (i in 0..m) {
            val u = i / (m / 2f) - 1f
            val au = abs(u)
            val r = len * (1f - fork * (1f - au).pow(1.5f)) * (1f - round * u * u)
            val bend = tailOff * (0.5f * au) + sin(phase * 0.8f - au * 3f + u) * ripple * (0.4f + au)
            val a = base + u * spread + bend
            ex[i] = rootX + cos(a) * r
            ey[i] = rootY + sin(a) * r
        }
        val w0 = max(half[n] * 1.3f, length * 0.02f)
        tail.moveTo(rootX + nx[n] * w0, rootY + ny[n] * w0)
        tail.quadTo((rootX + ex[m]) / 2 + nx[n] * w0, (rootY + ey[m]) / 2 + ny[n] * w0, ex[m], ey[m])
        for (i in m - 1 downTo 1) tail.quadTo(ex[i], ey[i], (ex[i] + ex[i - 1]) / 2, (ey[i] + ey[i - 1]) / 2)
        tail.lineTo(ex[0], ey[0])
        tail.quadTo((rootX + ex[0]) / 2 - nx[n] * w0, (rootY + ey[0]) / 2 - ny[n] * w0, rootX - nx[n] * w0, rootY - ny[n] * w0)
        tail.close()
    }

    private fun buildFin(p: Path, t: Float, side: Float, size: Float, phaseOff: Float, ribbon: Boolean) {
        p.rewind()
        val fi = (t * n).coerceIn(0f, n - 0.001f)
        val i = fi.toInt()
        val f = fi - i
        val bx = cx[i] + (cx[i + 1] - cx[i]) * f
        val by = cy[i] + (cy[i + 1] - cy[i]) * f
        val ox = nx[i] * side
        val oy = ny[i] * side
        val hw = half[i] + (half[i + 1] - half[i]) * f
        val rootX = bx + ox * hw * 0.85f
        val rootY = by + oy * hw * 0.85f
        val backX = -ny[i]
        val backY = nx[i]
        val paddle = sin(finPhase + phaseOff) * 0.32f * finOpen
        val open = if (ribbon) 0.22f + 0.2f * finOpen + paddle * 0.3f else finOpen * 1.05f + paddle
        val ca = cos(open); val sa = sin(open)
        var dx = backX * ca + ox * sa
        var dy = backY * ca + oy * sa
        if (ribbon) {
            val b = tailOff * side * 0.7f
            val cb = cos(b); val sb = sin(b)
            val rx = dx * cb - dy * sb
            dy = dx * sb + dy * cb
            dx = rx
        }
        // leaning into a turn: the fin on the outside comes up and opens, the inside one tucks under
        val len = length * size * pk[i] * (1f - 0.5f * roll * side)
        val wid = len * (if (ribbon) 0.26f else 0.45f)
        val tipX = rootX + dx * len
        val tipY = rootY + dy * len
        val px = -dy
        val py = dx
        p.moveTo(rootX - backX * wid * 0.3f, rootY - backY * wid * 0.3f)
        p.quadTo(rootX + dx * len * 0.5f + px * wid, rootY + dy * len * 0.5f + py * wid, tipX, tipY)
        p.quadTo(rootX + dx * len * 0.45f - px * wid * 0.35f, rootY + dy * len * 0.45f - py * wid * 0.35f, rootX + backX * wid * 0.4f, rootY + backY * wid * 0.4f)
        p.close()
    }

    /** thin fin along the back (seen from above), sways a little */
    private fun buildDorsal() {
        dorsalP.rewind()
        val w = length * species.dorsal * pk[n / 2]
        val t0 = 0.28f
        val t1 = 0.68f
        var t = t0
        dorsalP.moveTo(pointX(t, 0f), pointY(t, 0f))
        while (t < t1) {
            t += 0.05f
            val k = sin((t - t0) / (t1 - t0) * PIf)
            val sway = sin(phase - t * 4f) * 0.4f * k
            dorsalP.lineTo(pointX(t, 0f) + nxAt(t) * w * (k * 0.5f + sway), pointY(t, 0f) + nyAt(t) * w * (k * 0.5f + sway))
        }
        while (t > t0) {
            t -= 0.05f
            val k = sin((t - t0) / (t1 - t0) * PIf)
            val sway = sin(phase - t * 4f) * 0.4f * k
            dorsalP.lineTo(pointX(t, 0f) + nxAt(t) * w * (-k * 0.5f + sway), pointY(t, 0f) + nyAt(t) * w * (-k * 0.5f + sway))
        }
        dorsalP.close()
    }

    // ================================================================ drawing helpers

    private fun idx(t: Float): Int = (t * n).coerceIn(0f, n - 0.001f).toInt()
    private fun frac(t: Float): Float = (t * n).coerceIn(0f, n - 0.001f) - idx(t)
    private fun nxAt(t: Float) = nx[idx(t)]
    private fun nyAt(t: Float) = ny[idx(t)]

    fun pointX(t: Float, side: Float): Float {
        val i = idx(t); val f = frac(t)
        val hw = half[i] + (half[i + 1] - half[i]) * f
        return cx[i] + (cx[i + 1] - cx[i]) * f + nx[i] * hw * side
    }

    fun pointY(t: Float, side: Float): Float {
        val i = idx(t); val f = frac(t)
        val hw = half[i] + (half[i + 1] - half[i]) * f
        return cy[i] + (cy[i + 1] - cy[i]) * f + ny[i] * hw * side
    }

    fun halfAt(t: Float): Float {
        val i = idx(t); val f = frac(t)
        return half[i] + (half[i + 1] - half[i]) * f
    }

    /** how see-through this fish is right now (ghost koi / shadow eel) */
    /** jumping out of the water: 0..1 while in the air, -1 = in the water */
    var jumpT = -1f
    /** a rare visitor (comes and goes) */
    var visitor = false
    /** fades in and out (visitors) */
    var fade = 1f

    private fun alphaMul(): Float = fade * when (species.special) {
        Special.GHOST -> 0.2f + 0.6f * (0.5f + 0.5f * sin(time * 0.35f + seed % 7))
        Special.SHADOW -> 0.3f + 0.7f * z
        else -> 1f
    }

    private fun bodyColor(): Int {
        if (species.special != Special.RAINBOW) return look.body
        hsv[0] = (time * 25f + (seed and 0xFFFF) % 360) % 360f
        hsv[1] = 0.55f
        hsv[2] = 0.95f
        return Color.HSVToColor(hsv)
    }

    private fun fill(c: Canvas, path: Path, p: Paint, col: Int, alpha: Float) {
        p.color = col
        p.alpha = (Color.alpha(col) * alpha).toInt().coerceIn(0, 255)
        c.drawPath(path, p)
    }

    // ================================================================ drawing

    /** The fish's shadow on the screen below. */
    fun drawShadow(c: Canvas, p: Paint) {
        if (fade < 0.5f) return
        if (species.kind.critter) {
            c.drawCircle(x, y, length * (if (species.kind == Kind.TURTLE || species.kind == Kind.OCTOPUS) 0.36f else 0.26f), p)
            return
        }
        if (species.kind == Kind.JELLY) {
            c.drawCircle(cx[0], cy[0], length * species.width, p)
            return
        }
        c.drawPath(tail, p)
        c.drawPath(body, p)
        if (species.pectoral > 0f) { c.drawPath(finL, p); c.drawPath(finR, p) }
    }

    fun draw(c: Canvas, p: Paint, s: Paint, pond: Pond) {
        val st = pond.settings
        val dens = pond.density
        val am = alphaMul()
        val lk = look
        val bodyCol = bodyColor()
        val art = pond.art
        // minimal look: flat colors only, no light, shade, shine or fine lines
        val plain = st.minimal
        val outlineW = st.fishOutline * dens
        val outlineCol = if (st.fishOutlineColor != 0) st.fishOutlineColor else Palettes.mix(bodyCol, Color.BLACK, 0.65f)

        if (species.kind == Kind.JELLY) { drawJelly(c, p, s, pond, am); return }
        if (species.kind.critter) { Critters.top(this, c, p, s, pond, am, if (outlineW > 0f) pond.thick(outlineW) else 0f, outlineCol); return }
        if (pond.pix) { drawPix(c, p, s, pond, am); return }

        if (species.special == Special.GLOW) {
            val k = 0.5f + 0.5f * pond.night
            p.color = lk.mark
            for (r in 3 downTo 1) {
                p.alpha = (18 * k * (4 - r) * am).toInt()
                c.drawCircle(pointX(0.4f, 0f), pointY(0.4f, 0f), length * (0.25f + 0.18f * r), p)
            }
        }

        // fins and tail under the body
        if (species.tail != Tail.NONE) fill(c, tail, p, if (species.special == Special.RAINBOW) Palettes.mix(bodyCol, Color.WHITE, 0.3f) else lk.tail, 0.88f * am)
        if (species.pelvic > 0f) { fill(c, pelL, p, lk.fin, 0.8f * am); fill(c, pelR, p, lk.fin, 0.8f * am) }
        if (species.pectoral > 0f) { fill(c, finL, p, lk.fin, 0.85f * am); fill(c, finR, p, lk.fin, 0.85f * am) }
        if (outlineW > 0f) {
            s.color = outlineCol; s.alpha = (220 * am).toInt(); s.strokeWidth = outlineW
            if (species.tail != Tail.NONE) c.drawPath(tail, s)
            if (species.pectoral > 0f) { c.drawPath(finL, s); c.drawPath(finR, s) }
            if (species.pelvic > 0f) { c.drawPath(pelL, s); c.drawPath(pelR, s) }
        }
        if (!art && !plain && species.tail != Tail.WHIP && species.tail != Tail.NONE) {
            s.color = Palettes.mix(lk.tail, Color.BLACK, 0.3f)
            s.alpha = (60 * am).toInt()
            s.strokeWidth = max(0.6f, dens * 0.6f)
            val m = ex.size - 1
            var i = 1
            while (i < m) {
                c.drawLine(cx[n], cy[n], cx[n] + (ex[i] - cx[n]) * 0.9f, cy[n] + (ey[i] - cy[n]) * 0.9f, s)
                i += 2
            }
        }

        // body
        val crystal = species.special == Special.CRYSTAL
        fill(c, body, p, bodyCol, (if (crystal) 0.45f else 1f) * am)

        if (blobs > 0 || species.pattern in CLIPPED) {
            c.save()
            c.clipPath(body)
            drawPattern(c, p, s, pond, am)
            c.restore()
        }

        // round body: the side toward the light is lighter, the other side darker
        val round = st.depth25 && !art && !plain && species.kind != Kind.RAY
        if (round) {
            val li = ((nx[n / 3] * upX + ny[n / 3] * upY)).coerceIn(-1f, 1f) * 0.5f
            s.color = Palettes.mix(bodyCol, Color.BLACK, 0.7f); s.alpha = (46 * am).toInt(); s.strokeWidth = halfAt(0.35f) * 0.75f
            spine(0.12f, 0.8f, (-li * 1.3f + roll * 0.6f).coerceIn(-0.62f, 0.62f)); c.save(); c.clipPath(body); c.drawPath(line, s)
            s.strokeWidth = halfAt(0.35f) * 0.4f; s.alpha = (40 * am).toInt(); c.drawPath(line, s)
            s.color = Color.WHITE; s.alpha = (44 * am).toInt(); s.strokeWidth = halfAt(0.35f) * 0.5f
            spine(0.1f, 0.7f, (li * 1.1f + roll * 0.6f).coerceIn(-0.6f, 0.6f)); c.drawPath(line, s)
            s.strokeWidth = halfAt(0.35f) * 0.2f; s.alpha = (60 * am).toInt(); c.drawPath(line, s)
            c.restore()
        }
        // shading: darker back, soft shine
        if (!plain) {
            fill(c, ridge, p, Palettes.mix(bodyCol, Color.BLACK, 0.4f), (if (round) 0.2f else 0.32f) * am)
            p.color = Color.WHITE
            p.alpha = ((if (art) 60 else 30) * am).toInt()
            c.drawCircle(pointX(0.22f, 0.3f), pointY(0.22f, 0.3f), halfAt(0.22f) * 0.4f, p)
        }
        p.color = Color.WHITE
        if (!plain && (crystal || species.pattern == Pattern.OGON)) {
            val t = 0.15f + ((time * 0.25f) % 1f) * 0.7f
            p.alpha = (70 * am).toInt()
            c.drawCircle(pointX(t, 0.2f), pointY(t, 0.2f), halfAt(t) * 0.35f, p)
        }
        if (species.dorsal > 0f) fill(c, dorsalP, p, Palettes.mix(lk.fin, Color.BLACK, 0.12f), 0.85f * am)

        if (species.special == Special.WEN) {
            p.color = lk.mark
            p.alpha = (235 * am).toInt()
            for (k in 0..3) {
                val sd = (k - 1.5f) * 0.35f
                val t = 0.06f + (k % 2) * 0.05f
                c.drawCircle(pointX(t, sd), pointY(t, sd), halfAt(0.08f) * 0.45f, p)
            }
        }
        if (outlineW > 0f || crystal) {
            s.color = if (crystal) Color.WHITE else outlineCol
            s.alpha = ((if (crystal) 170 else 230) * am).toInt()
            s.strokeWidth = max(outlineW, if (crystal) dens else 0f)
            c.drawPath(body, s)
        }

        // gills + mouth (breathing)
        if (st.mouth && species.kind != Kind.RAY) {
            val open = 0.35f + 0.25f * (0.5f + 0.5f * sin(breath)) + 0.6f * mouthOpen
            s.color = Palettes.mix(bodyCol, Color.BLACK, 0.5f)
            s.alpha = (80 * am).toInt()
            s.strokeWidth = max(0.6f, dens * 0.7f)
            val gt = 0.16f + 0.01f * sin(breath)
            if (!plain) for (side in SIDES) {
                c.drawLine(pointX(gt, side * 0.95f), pointY(gt, side * 0.95f), pointX(gt + 0.03f, side * 0.45f), pointY(gt + 0.03f, side * 0.45f), s)
            }
            p.color = 0xFF2A1A1A.toInt()
            p.alpha = (200 * am).toInt()
            // head up: the mouth faces you, a round open "O" with a lip; head down: you can't see it
            val face = if (flat) 0f else sin(pit[0])
            if (face > -0.25f) {
                val mr = max(dens * 0.7f, half[0] * 0.24f) * open * (1f + 1.1f * max(0f, face))
                val mx = cx[0] + (cx[0] - cx[1]) * (0.38f - 0.25f * max(0f, face))
                val my = cy[0] + (cy[0] - cy[1]) * (0.38f - 0.25f * max(0f, face))
                if (face > 0.25f) {
                    p.color = Palettes.mix(bodyCol, 0xFFF2B8A0.toInt(), 0.55f); p.alpha = (255 * am).toInt()
                    c.drawCircle(mx, my, mr * 1.45f, p)
                    p.color = 0xFF2A1A1A.toInt(); p.alpha = (230 * am).toInt()
                }
                c.drawCircle(mx, my, mr, p)
            }
        }

        if (st.eyes) {
            if (species.special == Special.BUBBLE_EYE) {
                val wob = 1f + 0.08f * sin(phase * 1.3f)
                p.color = lk.mark
                for (side in SIDES) {
                    p.alpha = (170 * am).toInt()
                    c.drawCircle(pointX(0.12f, side * 1.05f), pointY(0.12f, side * 1.05f), halfAt(0.12f) * 0.62f * wob, p)
                }
            }
            val er = max(1.2f * dens, length * species.eye) * pk[0]
            val et = if (species.kind == Kind.RAY) 0.16f else 0.09f
            val es = if (species.kind == Kind.RAY) 0.3f else 0.78f
            for (side in SIDES) {
                // leaning over: the outside eye comes to the top, the inside one goes out of sight
                val sd = side * es + roll * 0.75f
                if (abs(sd) > 1.04f) continue
                val ex0 = pointX(et, sd)
                val ey0 = pointY(et, sd)
                p.color = 0xFF121416.toInt()
                p.alpha = (255 * am).toInt()
                c.drawCircle(ex0, ey0, er, p)
                if (plain) continue
                p.color = Color.WHITE
                p.alpha = (200 * am).toInt()
                c.drawCircle(ex0 - er * 0.3f, ey0 - er * 0.3f, er * 0.35f, p)
            }
        }

        if (species.special == Special.PUFF && puff > 0.3f) {
            s.color = Palettes.mix(lk.body, Color.BLACK, 0.4f)
            s.alpha = (200 * puff * am).toInt()
            s.strokeWidth = max(0.8f, dens * 0.8f)
            var t = 0.12f
            while (t < 0.8f) {
                for (side in SIDES) {
                    val x0 = pointX(t, side)
                    val y0 = pointY(t, side)
                    c.drawLine(x0, y0, x0 + nxAt(t) * side * length * 0.06f * puff, y0 + nyAt(t) * side * length * 0.06f * puff, s)
                }
                t += 0.09f
            }
        }

        if (st.depth25 && !art) deepTint(c, p, pond, am)

        if (species.barbels > 0f) {
            s.color = Palettes.mix(lk.body, Color.BLACK, 0.3f)
            s.alpha = (200 * am).toInt()
            s.strokeWidth = max(0.8f, dens * 0.9f)
            val hx = cx[0] + (cx[0] - cx[1]) * 0.35f
            val hy = cy[0] + (cy[0] - cy[1]) * 0.35f
            val fx = (cx[0] - cx[1]) / segLen
            val fy = (cy[0] - cy[1]) / segLen
            val bl = length * species.barbels
            for (side in SIDES) {
                val sway = sin(finPhase * 0.7f + side) * 0.25f
                val ox = nx[0] * side
                val oy = ny[0] * side
                line.rewind()
                line.moveTo(hx + ox * half[0] * 0.4f, hy + oy * half[0] * 0.4f)
                line.quadTo(
                    hx + fx * bl * 0.3f + ox * bl * 0.5f, hy + fy * bl * 0.3f + oy * bl * 0.5f,
                    hx + ox * bl * (0.8f + sway) - fx * bl * 0.3f, hy + oy * bl * (0.8f + sway) - fy * bl * 0.3f,
                )
                c.drawPath(line, s)
            }
        }
    }

    /**
     * The real pixel look: a few flat, solid shapes made for dots. No outline, no shine, no
     * see-through fins; bold patches, eyes of one dot, and richer colors that get darker with the depth.
     */
    private fun drawPix(c: Canvas, p: Paint, s: Paint, pond: Pond, am: Float) {
        val st = pond.settings
        val px = pond.artPx
        val lk = look
        val dz = if (jumpT >= 0f) 0f else Pix.deep(z)
        val raw = bodyColor() or 0xFF000000.toInt()
        val bodyC = Pix.tone(raw, dz)
        val finC = Pix.tone(Palettes.mix(lk.fin or 0xFF000000.toInt(), Color.BLACK, 0.07f), dz)
        val tailC = Pix.tone(if (species.special == Special.RAINBOW) Palettes.mix(raw, Color.WHITE, 0.3f) else Palettes.mix(lk.tail or 0xFF000000.toInt(), Color.BLACK, 0.07f), dz)
        val m1 = Pix.tone(lk.mark or 0xFF000000.toInt(), dz)
        val m2 = Pix.tone(lk.mark2 or 0xFF000000.toInt(), dz)
        val glass = species.special == Special.CRYSTAL

        if (species.special == Special.GLOW) {
            val k = 0.5f + 0.5f * pond.night
            p.color = lk.mark
            for (r in 3 downTo 1) { p.alpha = (18 * k * (4 - r) * am).toInt(); c.drawCircle(pointX(0.4f, 0f), pointY(0.4f, 0f), length * (0.25f + 0.18f * r), p) }
        }
        // your own outline (off = none): one dot around everything
        if (st.fishOutline > 0f || glass) {
            s.color = if (glass) Color.WHITE else if (st.fishOutlineColor != 0) st.fishOutlineColor else Palettes.mix(bodyC, Color.BLACK, 0.65f)
            s.alpha = ((if (glass) 170 else 255) * am).toInt()
            s.strokeWidth = px * 2f
            if (species.tail != Tail.NONE) c.drawPath(tail, s)
            if (species.pectoral > 0f) { c.drawPath(finL, s); c.drawPath(finR, s) }
            c.drawPath(body, s)
        }
        if (species.pelvic > 0f) { fill(c, pelL, p, finC, am); fill(c, pelR, p, finC, am) }
        if (species.pectoral > 0f) { fill(c, finL, p, finC, am); fill(c, finR, p, finC, am) }
        if (species.tail != Tail.NONE) {
            fill(c, tail, p, tailC, am)
            if (species.tail == Tail.WHIP) { s.color = tailC; s.alpha = (255 * am).toInt(); s.strokeWidth = px; c.drawPath(tail, s) }
        }
        fill(c, body, p, bodyC, (if (glass) 0.55f else 1f) * am)
        // the thin end of the body never breaks into loose dots
        s.color = bodyC; s.alpha = ((if (glass) 140 else 255) * am).toInt(); s.strokeWidth = px * 1.2f
        spine(0.6f, 1f, 0f); c.drawPath(line, s)

        val patches = bold
        if (patches != null) {
            for (i in patches.indices step 5) {
                p.color = if (patches[i + 4] < 0.5f) m1 else m2
                if (species.pattern == Pattern.CALICO && lk.mark == 0) break
                p.alpha = (255 * am).toInt()
                patchPix(c, p, patches[i], patches[i + 1], patches[i + 2], patches[i + 3] + roll * 0.7f, i * 0.35f + patches[i] * 5.1f)
            }
        } else if (blobs > 0 || species.pattern in CLIPPED) {
            c.save()
            c.clipPath(body)
            when (species.pattern) {
                Pattern.BANDS -> for (k in 0..2) {
                    val t = BAND_T[k]
                    val w = max(px * 1.2f, length * (if (k == 2) 0.05f else 0.075f))
                    if (length > px * 24f) { s.color = m2; s.alpha = (255 * am).toInt(); s.strokeWidth = w + px * 2f; c.drawLine(pointX(t, 1.4f), pointY(t, 1.4f), pointX(t, -1.4f), pointY(t, -1.4f), s) }
                    s.color = m1; s.alpha = (255 * am).toInt(); s.strokeWidth = w
                    c.drawLine(pointX(t, 1.4f), pointY(t, 1.4f), pointX(t, -1.4f), pointY(t, -1.4f), s)
                }
                Pattern.NEON -> {
                    s.color = m2; s.alpha = (255 * am).toInt(); s.strokeWidth = halfAt(0.6f) * 2.4f
                    spine(0.58f, 1f, 0f); c.drawPath(line, s)
                    s.color = m1; s.strokeWidth = max(px, halfAt(0.3f) * 0.7f)
                    spine(0.12f, 0.75f, 0f); c.drawPath(line, s)
                }
                Pattern.STRIPES -> {
                    s.color = m1; s.alpha = (255 * am).toInt(); s.strokeWidth = px
                    spine(0.14f, 0.95f, 0.5f); c.drawPath(line, s)
                    spine(0.14f, 0.95f, -0.5f); c.drawPath(line, s)
                }
                Pattern.ASAGI -> {
                    s.color = m2; s.alpha = (255 * am).toInt(); s.strokeWidth = max(px, halfAt(0.4f) * 0.5f)
                    spine(0.15f, 0.85f, 1f); c.drawPath(line, s)
                    spine(0.15f, 0.85f, -1f); c.drawPath(line, s)
                }
                // a light back instead of tiny scales
                Pattern.SCALES, Pattern.OGON -> {
                    s.color = Palettes.mix(bodyC, m1, 0.45f); s.alpha = (255 * am).toInt(); s.strokeWidth = max(px, halfAt(0.35f) * 0.55f)
                    spine(0.16f, 0.72f, 0f); c.drawPath(line, s)
                }
                else -> {}
            }
            // dots and speckles: fewer, at least one dot big
            for (k in 0 until blobs) {
                if (k % 2 == 1 && length < px * 30f) continue
                p.color = if (bc[k] == 1) m2 else m1
                p.alpha = (255 * am).toInt()
                val sd = bs[k] + roll * 0.7f
                val bx = pointX(bt[k], sd); val by = pointY(bt[k], sd)
                val r = max(px * 0.55f, halfAt(bt[k]) * br[k] * (if (species.pattern == Pattern.SPECKLE) 0.62f else 0.8f))
                c.drawRect(bx - r, by - r, bx + r, by + r, p)
            }
            c.restore()
        }
        if (species.special == Special.WEN) {
            p.color = m1; p.alpha = (255 * am).toInt()
            for (k in 0..3) { val sd = (k - 1.5f) * 0.4f; val t = 0.05f + (k % 2) * 0.05f; c.drawCircle(pointX(t, sd), pointY(t, sd), max(px * 0.8f, halfAt(0.08f) * 0.5f), p) }
        }
        if (species.special == Special.PUFF && puff > 0.3f) {
            s.color = Palettes.mix(bodyC, Color.BLACK, 0.4f); s.alpha = (255 * am).toInt(); s.strokeWidth = px
            var t = 0.12f
            while (t < 0.8f) {
                for (side in SIDES) { val x0 = pointX(t, side); val y0 = pointY(t, side); c.drawLine(x0, y0, x0 + nxAt(t) * side * length * 0.07f * puff, y0 + nyAt(t) * side * length * 0.07f * puff, s) }
                t += 0.16f
            }
        }
        if (st.mouth && species.kind != Kind.RAY && mouthOpen > 0.35f) {
            p.color = Pix.tone(0xFF3A1A16.toInt(), dz); p.alpha = (255 * am).toInt()
            val mx = cx[0] + (cx[0] - cx[1]) * 0.3f; val my = cy[0] + (cy[0] - cy[1]) * 0.3f
            val r = max(px * 0.5f, half[0] * 0.2f)
            c.drawRect(mx - r, my - r, mx + r, my + r, p)
        }
        if (st.eyes) {
            if (species.special == Special.BUBBLE_EYE) {
                p.color = m1; p.alpha = (255 * am).toInt()
                for (side in SIDES) c.drawCircle(pointX(0.12f, side * 1.05f), pointY(0.12f, side * 1.05f), halfAt(0.12f) * 0.62f, p)
            }
            val r = (if (length * pk[0] > px * 62f) px else px * 0.5f)
            val et = if (species.kind == Kind.RAY) 0.16f else 0.06f
            val es = if (species.kind == Kind.RAY) 0.3f else 0.66f
            // a dark fish gets light eyes
            val dark = Color.red(raw) * 0.3f + Color.green(raw) * 0.59f + Color.blue(raw) * 0.11f < 62f
            for (side in SIDES) {
                val sd = side * es + roll * 0.75f
                if (abs(sd) > 1.04f) continue
                val ex0 = pointX(et, sd); val ey0 = pointY(et, sd)
                p.color = if (dark) Pix.tone(0xFFE9C46A.toInt(), dz) else 0xFF171815.toInt()
                p.alpha = (255 * am).toInt()
                c.drawRect(ex0 - r, ey0 - r, ex0 + r, ey0 + r, p)
            }
        }
    }

    /** one bold patch: a slightly wobbly oval that sits on the body and bends with it */
    private fun patchPix(c: Canvas, p: Paint, t: Float, len: Float, wid: Float, off: Float, ph: Float) {
        val hw = halfAt(t)
        val mx = pointX(t, off); val my = pointY(t, off)
        val sx = nxAt(t); val sy = nyAt(t)
        val fx = -sy; val fy = sx
        line.rewind()
        for (i in 0 until 10) {
            val a = i * TAU / 10f
            val w = 1f + sin(a * 3f + ph) * 0.08f + cos(a * 2f - ph * 0.7f) * 0.045f
            val u = cos(a) * length * len * pk[idx(t)] * w; val v = sin(a) * hw * wid * w
            val qx = mx + fx * u + sx * v; val qy = my + fy * u + sy * v
            if (i == 0) line.moveTo(qx, qy) else line.lineTo(qx, qy)
        }
        line.close()
        c.drawPath(line, p)
    }

    /**
     * Water between you and the fish: a deep fish takes more of the water color and gets clearer and
     * brighter as it comes up. On a fish that points up or down, the lower end is deeper than the other.
     */
    private fun deepTint(c: Canvas, p: Paint, pond: Pond, am: Float) {
        val water = Palettes.mix(pond.settings.let { if (it.fishLink) it.waterColor else it.fishWater }, Color.BLACK, 0.3f)
        val a = (1f - z) * 0.3f * am
        if (a > 0.02f) {
            fill(c, body, p, water, a)
            if (species.tail != Tail.NONE) fill(c, tail, p, water, a)
            if (species.pectoral > 0f) { fill(c, finL, p, water, a); fill(c, finR, p, water, a) }
        }
        val slope = (hz[0] - hz[n]) / length
        if (flat || pond.settings.minimal || abs(slope) < 0.08f) return
        // many faint steps toward the lower end = a smooth fade
        val tailLow = slope > 0f
        val k = min(1f, abs(slope) * 1.6f) * 0.42f * am / (n - 2)
        for (m in 1 until n - 1) {
            part(if (tailLow) m else 0, if (tailLow) n else n - m)
            fill(c, line, p, water, k)
        }
        if (tailLow && species.tail != Tail.NONE) fill(c, tail, p, water, k * (n - 2))
    }

    /** the outline of a piece of the body, joints a..b, into [line] */
    private fun part(a: Int, b: Int) {
        line.rewind()
        if (a == 0) {
            line.moveTo(cx[0] + (cx[0] - cx[1]) * 0.42f, cy[0] + (cy[0] - cy[1]) * 0.42f)
            line.lineTo(cx[0] + nx[0] * half[0] * 0.9f, cy[0] + ny[0] * half[0] * 0.9f)
        } else line.moveTo(cx[a] + nx[a] * half[a], cy[a] + ny[a] * half[a])
        for (i in max(a, 1)..b) line.lineTo(cx[i] + nx[i] * half[i], cy[i] + ny[i] * half[i])
        for (i in b downTo max(a, 1)) line.lineTo(cx[i] - nx[i] * half[i], cy[i] - ny[i] * half[i])
        if (a == 0) line.lineTo(cx[0] - nx[0] * half[0] * 0.9f, cy[0] - ny[0] * half[0] * 0.9f)
        line.close()
    }

    private fun drawPattern(c: Canvas, p: Paint, s: Paint, pond: Pond, am: Float) {
        val lk = look
        val dens = pond.density
        when (species.pattern) {
            Pattern.BANDS -> for (k in 0..2) {
                val t = BAND_T[k]
                val w = length * (if (k == 2) 0.05f else 0.075f)
                val x0 = pointX(t, 1.3f)
                val y0 = pointY(t, 1.3f)
                val x1 = pointX(t, -1.3f)
                val y1 = pointY(t, -1.3f)
                s.color = lk.mark2; s.alpha = (255 * am).toInt(); s.strokeWidth = w + max(1.5f, dens * 1.6f)
                c.drawLine(x0, y0, x1, y1, s)
                s.color = lk.mark; s.alpha = (255 * am).toInt(); s.strokeWidth = w
                c.drawLine(x0, y0, x1, y1, s)
            }
            Pattern.NEON -> {
                s.color = lk.mark2; s.alpha = (230 * am).toInt(); s.strokeWidth = halfAt(0.6f) * 2.2f
                spine(0.55f, 1f, 0f); c.drawPath(line, s)
                s.color = lk.mark; s.alpha = (255 * am).toInt(); s.strokeWidth = halfAt(0.3f) * 0.55f
                spine(0.1f, 0.72f, 0f); c.drawPath(line, s)
            }
            Pattern.STRIPES -> {
                s.color = lk.mark; s.alpha = (220 * am).toInt(); s.strokeWidth = halfAt(0.35f) * 0.28f
                for (side in STRIPE_SIDES) { spine(0.12f, 0.95f, side); c.drawPath(line, s) }
            }
            Pattern.OGON -> if (!pond.settings.minimal) {
                s.color = lk.mark; s.alpha = (110 * am).toInt(); s.strokeWidth = halfAt(0.3f) * 0.6f
                spine(0.05f, 0.9f, 0f); c.drawPath(line, s)
            }
            Pattern.ASAGI -> {
                s.color = lk.mark2; s.alpha = (230 * am).toInt(); s.strokeWidth = halfAt(0.4f) * 0.5f
                spine(0.15f, 0.85f, 1f); c.drawPath(line, s)
                spine(0.15f, 0.85f, -1f); c.drawPath(line, s)
                if (!pond.settings.minimal) scales(c, s, lk.mark, 150, am, dens)
            }
            Pattern.SCALES -> if (!pond.settings.minimal) scales(c, s, lk.mark, 90, am, dens)
            else -> {}
        }
        for (k in 0 until blobs) {
            val t = bt[k]
            p.color = when (bc[k]) { 0 -> lk.mark; 1 -> lk.mark2; else -> Palettes.mix(lk.body, Color.WHITE, 0.5f) }
            p.alpha = ((if (species.pattern == Pattern.SPECKLE) 170 else 245) * am).toInt()
            val sd = bs[k] + roll * 0.7f // the pattern turns with the body
            c.drawCircle(pointX(t, sd), pointY(t, sd), halfAt(t) * br[k], p)
        }
    }

    /** scale texture: rows of small rings */
    private fun scales(c: Canvas, s: Paint, col: Int, alpha: Int, am: Float, dens: Float) {
        s.color = col
        s.alpha = (alpha * am).toInt()
        s.strokeWidth = max(0.5f, dens * 0.5f)
        var t = 0.18f
        var row = 0
        while (t < 0.88f) {
            val r = halfAt(t) * 0.32f
            if (r < dens * 0.8f) break
            var side = -0.75f + (row % 2) * 0.3f
            while (side <= 0.8f) {
                c.drawCircle(pointX(t, side), pointY(t, side), r, s)
                side += 0.6f
            }
            t += 0.07f
            row++
        }
    }

    private fun spine(t0: Float, t1: Float, side: Float) {
        line.rewind()
        var t = t0
        line.moveTo(pointX(t, side), pointY(t, side))
        while (t < t1) {
            t = min(t1, t + 0.06f)
            line.lineTo(pointX(t, side), pointY(t, side))
        }
    }

    private fun drawJelly(c: Canvas, p: Paint, s: Paint, pond: Pond, am: Float) {
        if (species.variant > 0) { Critters.jellyTop(this, c, p, s, pond, am); return }
        val lk = look
        val r = length * species.width * (1f + 0.14f * sin(phase))
        val bx = cx[0]
        val by = cy[0]
        if (species.special == Special.GLOW) {
            p.color = lk.mark
            for (k in 3 downTo 1) { p.alpha = (16 * k * (0.5f + 0.5f * pond.night) * am).toInt(); c.drawCircle(bx, by, r * (1.2f + 0.35f * k), p) }
        }
        s.color = lk.fin
        s.strokeWidth = pond.thick(max(0.8f, pond.density * 0.9f))
        for (k in 0..4) {
            val off = (k - 2) * 0.35f
            line.rewind()
            line.moveTo(bx + nx[0] * r * off, by + ny[0] * r * off)
            for (i in 1..n) {
                val w = sin(phase * 0.7f - i * 0.8f + k) * r * 0.25f
                val o = r * off * (1f - i / n.toFloat()) + w
                line.lineTo(cx[i] + nx[i] * o, cy[i] + ny[i] * o)
            }
            s.alpha = (150 * am).toInt()
            c.drawPath(line, s)
        }
        p.color = lk.body
        p.alpha = (Color.alpha(lk.body) * am).toInt()
        c.drawCircle(bx, by, r, p)
        p.color = lk.mark
        p.alpha = (110 * am).toInt()
        c.drawCircle(bx, by, r * 0.45f, p)
        s.color = Color.WHITE
        s.alpha = (90 * am).toInt()
        if (!pond.settings.minimal && !pond.pix) c.drawCircle(bx, by, r * 0.8f, s)
        if (pond.settings.fishOutline > 0f) {
            s.color = if (pond.settings.fishOutlineColor != 0) pond.settings.fishOutlineColor else Palettes.mix(lk.body, Color.BLACK, 0.5f)
            s.alpha = (200 * am).toInt()
            s.strokeWidth = pond.thick(pond.settings.fishOutline * pond.density)
            c.drawCircle(bx, by, r, s)
        }
    }

    companion object {
        const val CRUISE = 0
        const val HOVER = 1
        const val DART = 2
        const val CHASE = 3
        const val FLEE = 4
        const val PECK = 5
        const val SURFACE = 6
        const val REST = 7
        const val EAT = 8
        const val FOLLOW = 9
        const val LOOK = 10
        const val FORAGE = 11
        const val CIRCLE = 12
        const val LEAD = 13
        const val INSPECT = 14
        /** a sharp turn on the spot */
        const val PIVOT = 15
        /** on the way to a tap */
        const val CALLED = 16
        /** a jump: how high (body lengths), and how much later the tail flies than the head */
        const val JUMP_H = 0.62f
        const val JUMP_LAG = 0.55f
        private val SIDES = floatArrayOf(1f, -1f)
        private val STRIPE_SIDES = floatArrayOf(-0.55f, 0f, 0.55f)
        private val BAND_T = floatArrayOf(0.2f, 0.47f, 0.76f)
        private val CLIPPED = setOf(Pattern.BANDS, Pattern.NEON, Pattern.STRIPES, Pattern.OGON, Pattern.ASAGI, Pattern.SCALES)
    }
}
