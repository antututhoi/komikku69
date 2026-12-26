package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PIf = PI.toFloat()
private const val DEG = (180.0 / PI).toFloat()

/**
 * One fish in the side view. It moves in 3D: along the tank (x), up and down (y) and away from the
 * glass (depth). It turns around like a real fish: while turning it is seen from the front or the
 * back for a moment, so a U-turn looks round instead of a flip.
 */
class SideFish(val f: Fish) {
    private val r = Random(f.seed xor 0x51de)
    var x = 0f
    var y = 0f
    /** distance from the front glass in px */
    var dz = 0f
    /** 0 = front glass, 1 = back of the tank */
    var z = 0f
    /** where it faces, in the floor plane: 0 = right, PI = left, PI/2 = away from you */
    var yaw = if (r.nextBoolean()) 0f else PIf
    var yawVel = 0f
    var speed = 0f
    var vy = 0f
    var tx = 0f
    var ty = 0f
    var tz = 0f
    var pitch = 0f
    var mode = 0
    var timer = r.nextFloat() * 3f
    /** tail beat */
    var phase = r.nextFloat() * 10f
    /** side fins */
    var finPhase = r.nextFloat() * 10f
    var thrust = 0.4f
    var thrustGoal = 0.4f
    var kick = r.nextFloat()
    var placed = false
    var food = -1
    var gulped = false
    var hover = 0f
    val pace = 0.8f + r.nextFloat() * 0.4f
    val curious = r.nextFloat() < 0.55f
    fun rnd() = r.nextFloat()
    var jumping = false
    var leader: SideFish? = null
    var turnSide = 0f
    var zigT = 1f

    companion object {
        const val CRUISE = 0
        const val HOVER = 1
        const val DART = 2
        const val SURFACE = 3
        const val EAT = 4
        const val REST = 5
        const val FOLLOW = 6
        const val LOOK = 7
        const val FORAGE = 8
        const val LEAD = 9
    }
}

/**
 * The side view: an aquarium tank seen through the glass. Fish swim in the water below the surface
 * line, floating plants lie on the surface (lily pads, duckweed...), lotus and reeds grow up from the
 * bottom, and the pond floor things sit on the bottom, stacked on each other.
 * It uses the same fish, plants and floor things as the top view (same settings and look).
 */
class Tank(private val pond: Pond) {
    private val fish = ArrayList<SideFish>()
    private val byFish = HashMap<Fish, SideFish>()
    private val order = ArrayList<SideFish>()
    private val rnd = Random(System.nanoTime())
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val rect = RectF()
    private var time = 0f

    val surface get() = pond.top + pond.height * pond.settings.waterLevel / 100f
    val floor get() = pond.bottom - pond.density * 4f

    // ---------------------------------------------------------------- floor things, stacked

    private val dx = FloatArray(40)
    private val dy = FloatArray(40)
    private val dr = FloatArray(40)
    private var stackKey = ""

    /** drop the floor things one by one: each one rests on the bottom or on top of the others */
    private fun stack() {
        val list = pond.decorList()
        val key = "${list.size}|${pond.left}|${pond.right}|${pond.bottom}|${pond.settings.decorSize}|${pond.settings.floorSeed}|${pond.scale}"
        if (key == stackKey) return
        stackKey = key
        for ((i, d) in list.withIndex()) {
            if (i >= dx.size) break
            d.update(pond)
            val rs = d.radius * 0.72f
            val x = pond.left + rs + d.u * max(1f, pond.width - 2 * rs)
            var y = floor - rs
            for (j in 0 until i) {
                val ddx = x - dx[j]
                val need = rs + dr[j]
                if (abs(ddx) < need) y = min(y, dy[j] - sqrt(need * need - ddx * ddx))
            }
            dx[i] = x; dy[i] = max(y, surface + rs); dr[i] = rs
        }
    }

    /** the top of the bottom (or of the stack of floor things) at x */
    fun ground(x: Float): Float {
        var g = floor
        val n = min(pond.decorList().size, dx.size)
        for (i in 0 until n) {
            val ddx = x - dx[i]
            if (abs(ddx) < dr[i]) g = min(g, dy[i] - sqrt(dr[i] * dr[i] - ddx * ddx) * 0.9f)
        }
        return g
    }

    // ---------------------------------------------------------------- fish

    private fun sync() {
        if (fish.size == pond.fish.size && fish.indices.all { fish[it].f === pond.fish[it] }) return
        fish.clear()
        for (f in pond.fish) {
            val sf = byFish[f] ?: SideFish(f).also { byFish[f] = it }
            fish.add(sf)
        }
        byFish.keys.retainAll(pond.fish.toSet())
    }

    private fun bottomDweller(f: Fish) = f.species.kind.crawls || (f.species.group == "Bottom" && f.species.kind != Kind.JELLY) ||
        f.species.kind == Kind.SHRIMP

    /** how deep the tank is (front glass to back), px */
    private val depth get() = max(pond.density * 60f, pond.width * 0.45f)

    private fun newTarget(sf: SideFish) {
        val f = sf.f
        val m = f.length * 0.7f
        val st = pond.settings
        val homeBias = if (st.motPersonality) 0.18f + 0.3f * (1f - f.pers.bold) else 0.3f
        if (st.motHome && sf.rnd() < homeBias) {
            // around its favorite spot
            val top = surface + f.length * 0.5f
            val bot = floor - f.length * 0.3f
            sf.tx = (pond.left + m + f.pers.homeU * max(1f, pond.width - 2 * m) + (sf.rnd() - 0.5f) * f.length * 3f).coerceIn(pond.left + m, pond.right - m)
            sf.tz = (f.pers.homeV * depth + (sf.rnd() - 0.5f) * f.length * 2f).coerceIn(0f, depth)
            sf.ty = if (bottomDweller(f)) bot - sf.rnd() * f.length * 0.6f
            else (top + (1f - f.pers.homeV) * max(1f, bot - top) + (sf.rnd() - 0.5f) * f.length * 2f).coerceIn(top, bot)
            return
        }
        sf.tx = pond.left + m + sf.rnd() * max(1f, pond.width - 2 * m)
        sf.tz = sf.rnd() * depth
        val top = surface + f.length * 0.5f
        val bot = floor - f.length * 0.3f
        sf.ty = when {
            bottomDweller(f) -> bot - sf.rnd() * f.length * 0.6f
            f.species.kind == Kind.TURTLE -> top + sf.rnd() * (bot - top) * 0.6f
            else -> top + sf.rnd() * max(1f, bot - top)
        }
    }

    private fun choose(sf: SideFish) {
        val f = sf.f
        val st = pond.settings
        sf.gulped = false
        sf.food = -1
        sf.leader = null
        val g = if (st.motStyle) f.gaitBase else Gait.PLAIN
        val pe = st.motPersonality
        val en = energyOf(f)
        val fishy = f.species.kind == Kind.FISH
        val w = FloatArray(9)
        if (fishy && st.surface) w[0] = 0.1f
        if (st.rest) w[1] = (0.1f + f.species.calm * 0.15f) * g.rest * (if (pe) f.pers.restful else 1f) / en
        w[2] = (0.05f + f.species.calm * 0.3f) * g.hover
        if (fishy) w[3] = 0.06f * g.dart * en
        w[4] = 0.55f * en
        if (st.motIdle && fishy) { w[5] = 0.1f * g.hover; w[6] = 0.08f * (if (g == Gait.BOTTOM) 4f else 1f) }
        if (st.motSocial && fishy && fish.size > 1) w[7] = 0.1f * (if (pe) f.pers.social * 2f else 1f) * (if (f.species.school > 0f) 0.4f else 1f)
        var sum = 0f; for (x in w) sum += x
        var r = sf.rnd() * sum
        var pick = 4
        for (i in w.indices) { r -= w[i]; if (r <= 0f) { pick = i; break } }
        when (pick) {
            0 -> { sf.mode = SideFish.SURFACE; sf.timer = 6f; sf.tx = sf.x + (sf.rnd() - 0.5f) * f.length * 3f; sf.ty = surface + f.length * 0.15f; sf.tz = sf.dz }
            1 -> { sf.mode = SideFish.REST; sf.timer = (3f + sf.rnd() * 6f) / en.coerceAtLeast(0.4f); sf.tx = sf.x + (sf.rnd() - 0.5f) * f.length * 2f; sf.ty = floor - f.length * 0.35f; sf.tz = sf.dz }
            2 -> { sf.mode = SideFish.HOVER; sf.timer = 1.5f + sf.rnd() * 3f }
            3 -> { sf.mode = SideFish.DART; sf.timer = 0.5f + sf.rnd() * 0.5f; newTarget(sf) }
            5 -> { sf.mode = SideFish.LOOK; sf.timer = 2f + sf.rnd() * 3f }
            6 -> {
                // sniff along the bottom
                sf.mode = SideFish.FORAGE; sf.timer = 5f + sf.rnd() * 6f
                sf.tx = (sf.x + (sf.rnd() - 0.5f) * f.length * 4f).coerceIn(pond.left + f.length, pond.right - f.length)
                sf.ty = ground(sf.tx) - f.length * 0.35f; sf.tz = sf.dz
            }
            7 -> {
                val o = fish.filter { it !== sf && it.f.species.kind == Kind.FISH && it.leader !== sf }.minByOrNull { abs(it.x - sf.x) + abs(it.y - sf.y) }
                if (o != null) { sf.leader = o; sf.mode = SideFish.LEAD; sf.timer = 5f + sf.rnd() * 8f } else { sf.mode = SideFish.CRUISE; sf.timer = 4f; newTarget(sf) }
            }
            else -> { sf.mode = SideFish.CRUISE; sf.timer = 5f + sf.rnd() * 8f; newTarget(sf) }
        }
    }

    private fun energyOf(f: Fish): Float {
        val st = pond.settings
        return (if (st.motPersonality) f.pers.energy else 1f) * (if (st.motEnergy) Daily.energy(pond.hour, pond.night) else 1f)
    }

    fun update(dt: Float) {
        time += dt
        sync()
        stack()
        val st = pond.settings
        val top = surface
        val D = depth
        for (sf in fish) {
            val f = sf.f
            val L = f.length
            val kind = f.species.kind
            if (!sf.placed) {
                sf.placed = true
                sf.x = pond.left + L + sf.rnd() * max(1f, pond.width - 2 * L)
                sf.dz = sf.rnd() * D
                sf.y = if (bottomDweller(f)) ground(sf.x) - L * 0.2f else top + L + sf.rnd() * max(1f, floor - top - 2 * L)
                newTarget(sf)
            }
            sf.timer -= dt
            if (sf.timer <= 0f) choose(sf)
            if (sf.food < 0 && kind == Kind.FISH) {
                val k = nearestFood(sf.x, sf.y, L * 8f)
                if (k >= 0 && sf.rnd() < 2.5f * dt) { sf.food = k; sf.mode = SideFish.EAT; sf.timer = 6f }
            }
            if (sf.mode == SideFish.EAT) {
                if (!fdOn.getOrElse(sf.food) { false }) { sf.food = -1; sf.timer = 0f } else {
                    sf.tx = fdX[sf.food]; sf.ty = fdY[sf.food]; sf.tz = sf.dz * 0.9f
                    if (abs(sf.tx - sf.x) < L * 0.4f && abs(sf.ty - sf.y) < L * 0.3f) { fdOn[sf.food] = false; sf.food = -1; sf.timer = 0.5f }
                }
            }
            if (fingerDown && kind != Kind.JELLY) {
                val d = hypot(fingerX - sf.x, fingerY - sf.y)
                val style = st.touchStyle
                val comes = style == 2 || (style == 0 && sf.curious)
                if (comes && d < L * (if (style == 2) 12f else 6f)) { sf.tx = fingerX; sf.ty = max(fingerY, top + L * 0.3f); sf.tz = 0f; sf.mode = SideFish.FOLLOW; sf.timer = 0.6f }
                else if (!comes && d < L * (if (style == 1) 4f else 2.5f) && sf.mode != SideFish.DART) scare(sf, fingerX, fingerY)
            }
            if (sf.mode == SideFish.SURFACE && !sf.gulped && sf.y < top + L * 0.35f) {
                sf.gulped = true
                ripple(sf.x + cos(sf.yaw) * L * 0.4f, L * 0.8f)
                bubble(sf.x + cos(sf.yaw) * L * 0.45f, top + L * 0.25f, true)
                sf.timer = min(sf.timer, 0.6f)
                sf.ty = top + L * (1f + sf.rnd() * 2f)
            }
            if (sf.mode == SideFish.CRUISE && abs(sf.tx - sf.x) < L * 0.8f && abs(sf.tz - sf.dz) < L) newTarget(sf)
            val g = if (st.motStyle) f.gaitBase else Gait.PLAIN
            val en = energyOf(f)
            if (sf.mode == SideFish.LEAD) {
                val o = sf.leader
                if (o == null) sf.timer = 0f else {
                    sf.tx = o.x - cos(o.yaw) * o.f.length * 1.3f; sf.ty = o.y + f.pers.handed * o.f.length * 0.25f; sf.tz = (o.dz - sin(o.yaw) * o.f.length).coerceIn(0f, D)
                }
            }
            if (sf.mode == SideFish.FORAGE && abs(sf.tx - sf.x) < L * 0.6f) {
                sf.tx = (sf.x + (sf.rnd() - 0.5f) * L * 2.5f).coerceIn(pond.left + L, pond.right - L)
                sf.ty = ground(sf.tx) - L * (0.25f + sf.rnd() * 0.2f)
            }

            // ---- thrust: burst and coast, like a real fish
            sf.kick -= dt
            if (sf.kick <= 0f) {
                if (sf.thrustGoal < 0.3f) { sf.thrustGoal = g.burstPow * (0.8f + 0.4f * sf.rnd()) * en.coerceIn(0.5f, 1.4f); sf.kick = g.burst + sf.rnd() * g.burstVar }
                else { sf.thrustGoal = g.coastPow * (0.5f + sf.rnd()); sf.kick = (g.coast + sf.rnd() * g.coastVar) / en.coerceIn(0.5f, 1.5f) }
            }
            val near = abs(sf.tx - sf.x) < L && abs(sf.ty - sf.y) < L
            val goal = when (sf.mode) {
                SideFish.HOVER, SideFish.LOOK -> 0.04f
                SideFish.FORAGE -> if (near) 0.06f else 0.3f
                SideFish.LEAD -> if (near) 0.2f else 0.55f
                SideFish.REST -> if (near) 0.03f else 0.3f
                SideFish.DART -> 1f
                SideFish.FOLLOW, SideFish.EAT, SideFish.SURFACE -> 0.6f
                else -> sf.thrustGoal
            }
            sf.thrust += (goal - sf.thrust) * min(1f, 3f * dt)
            sf.hover += ((if (sf.thrust < 0.15f) 1f else 0f) - sf.hover) * min(1f, 2f * dt)
            var want = L * f.species.speed * sf.pace * (0.12f + sf.thrust) * (if (sf.mode == SideFish.DART) 2.4f else en.coerceIn(0.5f, 1.5f))
            if (kind == Kind.JELLY) want = 0f
            sf.speed += (want - sf.speed) * min(1f, (if (want > sf.speed) 1.8f else 0.7f) * dt)

            // ---- turn toward the target in the floor plane (eases in and out)
            if (kind != Kind.JELLY && !(sf.mode == SideFish.HOVER && sf.speed < L * 0.05f)) {
                var gx = sf.tx - sf.x
                var gz = sf.tz - sf.dz
                // stay away from the glass, the back and the sides
                val m = L * 1.2f
                if (sf.dz < m) gz += (m - sf.dz) * 2f
                if (sf.dz > D - m) gz -= (sf.dz - (D - m)) * 2f
                if (sf.x < pond.left + m) gx += (pond.left + m - sf.x) * 2f
                if (sf.x > pond.right - m) gx -= (sf.x - (pond.right - m)) * 2f
                // keep a little room from the others, swim along with the own kind
                for (o in fish) {
                    if (o === sf) continue
                    val ox = o.x - sf.x; val oz = o.dz - sf.dz; val oy = o.y - sf.y
                    val d = hypot(hypot(ox, oz), oy)
                    val nr = (L + o.f.length) * 0.5f
                    if (d > 0.01f && d < nr) { gx -= ox / d * L * 2f; gz -= oz / d * L * 2f }
                    if (f.species.school > 0f && o.f.species === f.species && d < L * 4f) { gx += cos(o.yaw) * L * f.species.school * 1.5f; gz += sin(o.yaw) * L * f.species.school * 1.5f }
                }
                if (kind.crawls) gz = 0f
                // slow S-curves in the floor plane
                if (st.motCurves && sf.mode != SideFish.EAT && !kind.crawls) {
                    val bend = g.curve * sin(time * g.curveFreq * (if (st.motPersonality) f.pers.curveSpeed else 1f) + (if (st.motPersonality) f.pers.curvePhase else 0f))
                    val ca = cos(bend); val sa = sin(bend)
                    val nx = gx * ca - gz * sa; gz = gx * sa + gz * ca; gx = nx
                }
                var diff = atan2(gz, gx) - sf.yaw
                while (diff > PIf) diff -= 2 * PIf
                while (diff < -PIf) diff += 2 * PIf
                var maxRate = (if (sf.mode == SideFish.DART) 3.2f else 0.7f + 1.3f * sf.thrust) * (if (kind == Kind.SERPENT) 0.6f else 1f) * g.turn
                if (st.motCurves) {
                    // a big turn keeps one direction; fast fish turn in a wider arc
                    if (abs(diff) > 1.9f && sf.turnSide == 0f) sf.turnSide = if (diff > 0) 1f else -1f
                    if (abs(diff) < 0.5f) sf.turnSide = 0f
                    if (sf.turnSide != 0f && diff * sf.turnSide < 0f) diff += sf.turnSide * 2 * PIf
                    maxRate *= 1.3f - 0.55f * (sf.speed / (L * 0.9f)).coerceIn(0f, 1f)
                }
                val w = (diff * 2f).coerceIn(-maxRate, maxRate)
                sf.yawVel += (w - sf.yawVel) * min(1f, 3f * dt)
            } else sf.yawVel *= 1f - min(1f, 2f * dt)
            // looking around, darting zigzags, waddling
            if (sf.mode == SideFish.LOOK) sf.yawVel += (sin(time * 1.2f + f.seed % 5) * 0.5f - sf.yawVel) * min(1f, 2f * dt)
            if (st.motStyle && sf.mode != SideFish.REST && kind == Kind.FISH) {
                if (g.zig > 0f) { sf.zigT -= dt; if (sf.zigT <= 0f) { sf.zigT = 0.35f + sf.rnd() * 0.9f; if (sf.speed > L * 0.3f) { sf.yawVel += (sf.rnd() - 0.5f) * 3f * g.zig; sf.vy += (sf.rnd() - 0.5f) * L * 0.8f * g.zig } } }
                if (g.wobble > 0f) sf.vy += sin(time * 4f + f.seed % 7) * L * 0.25f * g.wobble * dt
            }
            sf.yaw += sf.yawVel * dt
            if (sf.yaw > PIf) sf.yaw -= 2 * PIf
            if (sf.yaw < -PIf) sf.yaw += 2 * PIf
            sf.speed *= 1f - min(0.3f, abs(sf.yawVel) * dt * 0.4f)

            // ---- move
            sf.x += cos(sf.yaw) * sf.speed * dt
            sf.dz = (sf.dz + sin(sf.yaw) * sf.speed * dt * 0.6f).coerceIn(0f, D)
            sf.z = sf.dz / D
            val wantVy = when (kind) {
                Kind.JELLY -> -L * 0.3f * max(0f, sin(f.phase)) + L * 0.07f
                Kind.SEAHORSE -> sin(time * 0.5f + sf.phase) * L * 0.08f
                else -> ((sf.ty - sf.y) * 1.2f).coerceIn(-L * 0.8f, L * 0.8f) * (0.3f + sf.thrust)
            }
            val bob = if (st.motCurves && kind == Kind.FISH && (sf.mode == SideFish.CRUISE || sf.mode == SideFish.LEAD))
                sin(time * g.curveFreq * 0.8f + (if (st.motPersonality) f.pers.curvePhase else 0f)) * L * 0.18f * g.curve else 0f
            sf.vy += (wantVy + bob - sf.vy) * min(1f, 2f * dt)
            sf.y += sf.vy * dt
            sf.x = sf.x.coerceIn(pond.left + L * 0.3f, pond.right - L * 0.3f)
            val gr = ground(sf.x)
            sf.y = if (kind.crawls) gr - L * (if (kind == Kind.CRAB) 0.18f else 0.08f)
            else sf.y.coerceIn(top + L * 0.18f, gr - L * 0.15f)
            val wantPitch = if (kind.crawls || kind == Kind.JELLY || kind == Kind.SEAHORSE) 0f
            else atan2(sf.vy, sf.speed + L * 0.3f).coerceIn(-0.45f, 0.45f)
            sf.pitch += (wantPitch - sf.pitch) * min(1f, 2.5f * dt)
            // ---- a jump out of the water: an arc above the surface, nose up then down, splash
            if (f.jumpT >= 0f) {
                if (!sf.jumping) { sf.jumping = true; ripple(sf.x, L * 0.5f); sf.yaw = if (cos(sf.yaw) >= 0f) 0f else PIf; sf.yawVel = 0f; sf.speed = max(sf.speed, L * 2.2f) }
                val u = f.jumpT
                sf.y = top + L * 0.25f - sin(u * PIf) * L * 2.4f
                sf.pitch = -0.85f * cos(u * PIf)
                sf.vy = 0f
            } else if (sf.jumping) {
                sf.jumping = false
                sf.y = top + L * 0.4f
                ripple(sf.x, L * 1.2f)
                repeat(5) { bubble(sf.x + (rnd.nextFloat() - 0.5f) * L, top + L * (0.3f + rnd.nextFloat() * 0.6f), true) }
            }
            // tail beats faster when swimming faster; side fins fan more when it stays still
            val sizeF = sqrt(pond.baseLen / max(1f, L)).coerceIn(0.55f, 1.6f)
            sf.phase += dt * (0.7f + 2.6f * sf.thrust + abs(sf.yawVel) * 0.6f) * sizeF * 2f * PIf
            sf.finPhase += dt * (1.2f + 1.8f * sf.hover) * 2f * PIf
        }
        // ---- plants drift along the surface (same plants as the top view)
        pond.updatePlants(dt)
        // ---- bubbles, food, ripples
        if (st.bubbles > 0 && rnd.nextFloat() < st.bubbles * 0.15f * dt) {
            val n = min(pond.decorList().size, dx.size)
            if (n > 0) { val i = rnd.nextInt(n); bubble(dx[i] + (rnd.nextFloat() - 0.5f) * dr[i], dy[i] - dr[i] * 0.6f, false) }
            else bubble(pond.left + rnd.nextFloat() * pond.width, floor, false)
        }
        if (st.ripples && rnd.nextFloat() < st.rippleRate / 60f * dt) ripple(pond.left + rnd.nextFloat() * pond.width, pond.density * (14f + rnd.nextFloat() * 20f))
        for (i in bbOn.indices) if (bbOn[i]) {
            bbY[i] -= pond.density * (26f + bbS[i] * 14f) * dt
            bbX[i] += sin(time * 3f + i) * pond.density * 6f * dt
            if (bbY[i] < top) { bbOn[i] = false; ripple(bbX[i], pond.density * 8f) }
        }
        val life = 2.4f * (1.6f - st.rippleSpeed * 0.11f)
        for (i in rpOn.indices) if (rpOn[i]) { rpAge[i] += dt; if (rpAge[i] > life) rpOn[i] = false }
        for (i in fdOn.indices) if (fdOn[i]) {
            val g = ground(fdX[i])
            if (fdY[i] < g - pond.density * 2f) fdY[i] += pond.density * 14f * dt
            fdX[i] += sin(time + i) * pond.density * 2f * dt
            fdAge[i] += dt
            if (fdAge[i] > 30f) fdOn[i] = false
        }
    }

    private fun scare(sf: SideFish, px: Float, py: Float) {
        val a = atan2(sf.y - py, sf.x - px)
        sf.mode = SideFish.DART
        sf.timer = 0.6f + sf.rnd() * 0.4f
        sf.tx = sf.x + cos(a) * sf.f.length * 4f
        sf.tz = (sf.dz + sf.f.length * 2f).coerceAtMost(depth)
        sf.ty = (sf.y + sin(a) * sf.f.length * 3f).coerceIn(surface + sf.f.length, floor - sf.f.length * 0.3f)
    }

    // ---------------------------------------------------------------- touches, food, bubbles, ripples

    var fingerDown = false
    private var fingerX = 0f
    private var fingerY = 0f
    private var lastFx = 0L

    fun touchDown(x: Float, y: Float) {
        val st = pond.settings
        fingerX = x; fingerY = y
        fingerDown = st.reactTouch
        if (x < pond.left - pond.slack || x > pond.right + pond.slack || y < pond.top - pond.slack || y > pond.bottom + pond.slack) return
        val t = android.os.SystemClock.uptimeMillis()
        if (t - lastFx < st.touchCooldown) return
        lastFx = t
        if (st.touchRipple) ripple(x, pond.density * 30f)
        if (st.reactTouch && st.touchStyle != 2) for (sf in fish) if (hypot(sf.x - x, sf.y - y) < sf.f.length * (if (st.touchStyle == 1) 3.5f else 1.6f)) scare(sf, x, y)
        if (st.plantPush) pond.pushPlants(x, null, st.plantPushPower)
    }

    fun touchMove(x: Float, y: Float) { fingerX = x; fingerY = y }
    fun touchUp() { fingerDown = false }

    private val fdX = FloatArray(30); private val fdY = FloatArray(30); private val fdAge = FloatArray(30); private val fdOn = BooleanArray(30)

    /** food is dropped on the surface and sinks to the bottom */
    fun dropFood(x: Float) {
        repeat(5) {
            for (i in fdOn.indices) if (!fdOn[i]) {
                fdOn[i] = true; fdAge[i] = 0f
                fdX[i] = x + (rnd.nextFloat() - 0.5f) * pond.density * 28f
                fdY[i] = surface + rnd.nextFloat() * pond.density * 6f
                break
            }
        }
        ripple(x, pond.density * 24f)
    }

    private fun nearestFood(x: Float, y: Float, within: Float): Int {
        var best = -1
        var bd = within
        for (i in fdOn.indices) if (fdOn[i]) { val d = hypot(fdX[i] - x, fdY[i] - y); if (d < bd) { bd = d; best = i } }
        return best
    }

    private val bbX = FloatArray(50); private val bbY = FloatArray(50); private val bbS = FloatArray(50); private val bbOn = BooleanArray(50)

    private fun bubble(x: Float, y: Float, small: Boolean) {
        for (i in bbOn.indices) if (!bbOn[i]) { bbOn[i] = true; bbX[i] = x; bbY[i] = y; bbS[i] = if (small) rnd.nextFloat() * 0.5f else 0.4f + rnd.nextFloat(); return }
    }

    private val rpX = FloatArray(16); private val rpAge = FloatArray(16); private val rpMax = FloatArray(16); private val rpOn = BooleanArray(16)

    fun ripple(x: Float, size: Float) {
        if (!pond.settings.ripples) return
        for (i in rpOn.indices) if (!rpOn[i]) { rpOn[i] = true; rpX[i] = x; rpAge[i] = 0f; rpMax[i] = size; return }
    }

    /** the water surface height at x (ripples make small waves) */
    fun waveAt(x: Float): Float {
        var h = sin(x * 0.02f / pond.scale.coerceAtLeast(0.1f) + time * 1.3f) * pond.density * 0.8f
        val life = 2.4f * (1.6f - pond.settings.rippleSpeed * 0.11f)
        for (i in rpOn.indices) if (rpOn[i]) {
            val t = rpAge[i] / life
            val dist = abs(x - rpX[i])
            val front = rpMax[i] * 3f * t
            val k = 1f - abs(dist - front) / (rpMax[i] * 0.8f)
            if (k > 0f) h += sin((dist - front) * 0.4f / pond.density) * pond.density * 2.5f * k * (1f - t)
        }
        return h
    }

    // ---------------------------------------------------------------- drawing

    private var rayShader: LinearGradient? = null
    private var rayKey = 0f

    /** water color, light rays from the surface, the floor (stacked), plant stems: behind the fish */
    fun drawBack(c: Canvas) {
        val st = pond.settings
        val top = surface
        val d = pond.density
        if (st.tankTint > 0) {
            // the water itself, a little darker at the bottom
            if (rayShader == null || rayKey != top + pond.bottom + st.waterColor + st.tankTint + st.style * 0.5f) {
                rayKey = top + pond.bottom + st.waterColor + st.tankTint + st.style * 0.5f
                val a = st.tankTint * 7
                rayShader = LinearGradient(0f, top, 0f, pond.bottom,
                    (st.waterColor and 0x00FFFFFF) or ((a * (if (st.minimal) 0.8f else 0.6f)).toInt() shl 24), (st.waterColor and 0x00FFFFFF) or ((if (st.minimal) (a * 0.8f).toInt() else a) shl 24), Shader.TileMode.CLAMP)
            }
            p.shader = rayShader
            c.drawRect(pond.left, top, pond.right, pond.bottom, p)
            p.shader = null
        }
        if (st.rays > 0 && !pond.art) {
            // soft light rays coming down from the surface
            p.color = Color.WHITE
            for (k in 0 until 6) {
                val x0 = pond.left + pond.width * (((k * 0.19f + time * 0.008f * (if (k % 2 == 0) 1f else -0.7f)) % 1f + 1f) % 1f)
                val w = pond.width * (0.05f + 0.03f * sin(time * 0.3f + k))
                // fades near both sides, so a beam never pops in or out; four layers make soft edges
                val ends = min(1f, 4f * min(x0 - pond.left, pond.right - x0) / pond.width)
                val a = st.rays * (0.95f + 0.75f * sin(time * 0.5f + k * 1.7f)) * ends
                if (a < 0.8f) continue
                p.alpha = a.toInt().coerceIn(1, 14)
                val mid = x0 + w / 2f
                for (q in 0..3) {
                    val b = w * (1f - 0.22f * q) / 2f
                    path.rewind()
                    path.moveTo(mid - b, top); path.lineTo(mid + b, top)
                    path.lineTo(mid + b * 3.2f + pond.height * 0.15f, pond.bottom); path.lineTo(mid - b * 3.2f + pond.height * 0.15f, pond.bottom)
                    path.close()
                    c.drawPath(path, p)
                }
            }
            p.alpha = 255
        }
        // stems and reeds grow from the bottom (behind the fish)
        val po = st.plantOpacity
        if (po < 0.99f) c.saveLayerAlpha(pond.left - pond.slack, pond.top - pond.slack, pond.right + pond.slack, pond.bottom + pond.slack, (po * 255).toInt())
        for (pl in pond.plantList()) stem(c, pl)
        if (po < 0.99f) c.restore()
        if (!st.minimal) drawFloorThings(c)
        drawBottom(c)
    }

    /** floor things, stacked, with moving light on them (one see-through piece) */
    fun drawFloorThings(c: Canvas) {
        val st = pond.settings
        val top = surface
        val list = pond.decorList()
        val n = min(list.size, dx.size)
        if (n > 0) {
            val light = st.caustics > 0 && !pond.art
            val fo = st.floorOpacity
            if (fo < 0.99f) c.saveLayerAlpha(pond.left - pond.slack, top, pond.right + pond.slack, pond.bottom + pond.slack, (fo * 255).toInt())
            if (light) c.saveLayer(pond.left - pond.slack, top, pond.right + pond.slack, pond.bottom + pond.slack, null)
            for (i in 0 until n) list[i].drawAt(c, pond, dx[i], dy[i])
            if (light) { pond.light(c, pond.left - pond.slack, top, pond.right + pond.slack, pond.bottom + pond.slack, st.caustics * 9); c.restore() }
            if (fo < 0.99f) c.restore()
        }
    }

    /** fish shadows on the bottom, bubbles and food */
    private fun drawBottom(c: Canvas) {
        val st = pond.settings
        val top = surface
        val d = pond.density
        // soft shadows on the tank bottom under each fish (when chosen)
        if (st.shadowOn && st.sideShadow == 1 && st.shadowDark > 0f) {
            p.color = Color.BLACK
            for (sf in fish) {
                val L = sf.f.length * (1f - 0.32f * sf.z)
                val g = ground(sf.x)
                val hgt = ((g - sf.y) / max(1f, g - top)).coerceIn(0f, 1f)
                val w = L * (0.45f + 0.35f * hgt) * (0.35f + 0.65f * abs(cos(sf.yaw)))
                val a = st.shadowDark * (1f - 0.7f * hgt) * 160f
                for (k in 0..2) {
                    p.alpha = (a * (0.35f + 0.25f * k)).toInt().coerceIn(0, 255)
                    val kk = 1f - k * 0.25f
                    rect.set(sf.x - w * kk, g - L * 0.05f * kk, sf.x + w * kk, g + L * 0.05f * kk)
                    c.drawOval(rect, p)
                }
            }
            p.alpha = 255
        }
        // bubbles rising
        s.color = Color.WHITE
        s.strokeWidth = if (pond.art) pond.artPx else max(1f, d * 0.7f)
        for (i in bbOn.indices) if (bbOn[i]) {
            s.alpha = 150
            c.drawCircle(bbX[i], bbY[i], d * (1.2f + 2f * bbS[i]), s)
        }
        // food sinking
        for (i in fdOn.indices) if (fdOn[i]) {
            p.color = 0xFF8A5A2B.toInt()
            c.drawCircle(fdX[i], fdY[i], d * 2.4f, p)
        }
    }

    fun prepare() {
        // far ones first; overlapping fish keep their order until they are apart (no snapping)
        Layering.update(order, fish, { it.z }) { a, b ->
            Layering.near(a.x, a.y, a.f.length * 0.62f * (1f - 0.32f * a.z), b.x, b.y, b.f.length * 0.62f * (1f - 0.32f * b.z))
        }
    }

    /** the water color on the fish */
    fun setFilter(f: android.graphics.ColorFilter?) { p.colorFilter = f; s.colorFilter = f }

    fun drawFish(c: Canvas) {
        val aa = !pond.art
        p.isAntiAlias = aa; s.isAntiAlias = aa
        SideArt.water = pond.settings.let { if (it.fishLink) it.waterColor else it.fishWater }
        for (sf in order) {
            val f = sf.f
            val k = 1f - 0.32f * sf.z
            val am = f.fade * (if (pond.art) 1f else 1f - 0.25f * sf.z) * (if (f.species.special == Special.GHOST) 0.5f + 0.3f * sin(time * 0.35f + f.seed % 7) else 1f)
            SideArt.fog = (sf.z * 0.35f * 25f).toInt() / 25f
            c.save()
            // whole dots, so a slow fish doesn't flicker
            if (pond.art) c.translate(Math.round(sf.x / pond.artPx) * pond.artPx, Math.round(sf.y / pond.artPx) * pond.artPx) else c.translate(sf.x, sf.y)
            c.scale(k, k)
            SideArt.draw(c, p, s, path, rect, f, sf, pond, am)
            c.restore()
        }
        SideArt.fog = 0f
    }

    /** what casts the drop shadow: floor things, fish and the floating plants */
    fun drawCasters(c: Canvas) {
        if (!pond.settings.minimal) drawFloorCasters(c)
        drawFish(c)
        for (pl in pond.plantList()) floatPart(c, pl)
    }

    fun drawFloorCasters(c: Canvas) {
        val list = pond.decorList()
        val n = min(list.size, dx.size)
        for (i in 0 until n) list[i].drawAt(c, pond, dx[i], dy[i])
    }

    /** the surface line with its waves (in front of the fish) */
    fun drawSurface(c: Canvas) {
        val top = surface
        val d = pond.density
        s.color = Color.WHITE
        s.alpha = if (pond.art) 170 else 110
        s.strokeWidth = if (pond.art) pond.artPx else max(1f, d * 1.2f)
        path.rewind()
        var x = pond.left
        val step = max(4f, d * 6f)
        path.moveTo(x, top + waveAt(x))
        while (x < pond.right) { x = min(pond.right, x + step); path.lineTo(x, top + waveAt(x)) }
        c.drawPath(path, s)
        s.alpha = 40
        if (!pond.art) { c.save(); c.translate(0f, d * 3f); c.drawPath(path, s); c.restore() }
        pond.weather.drawRings(c, s)
    }

    /** the plants floating on the surface (lily pads, lotus, duckweed...) */
    fun drawFloating(c: Canvas) {
        for (pl in pond.plantList()) floatPart(c, pl)
    }

    /** where a plant is in the tank: x along it, z = how far back (from the top view's y) */
    private fun plantX(pl: Plant) = pl.x
    private fun plantK(pl: Plant) = 1f - 0.3f * ((pl.y - pond.top) / max(1f, pond.height)).coerceIn(0f, 1f)

    private fun green(pl: Plant) = Plant.GREENS[(pl.seed and 0x7fffffff) % Plant.GREENS.size].let { if (pond.art) Pix.tone(Palettes.mix(it, Color.BLACK, 0.12f)) else it }

    /** where a butterfly sits: the top of its flower, or the leaf */
    fun perch(pl: Plant, out: FloatArray) {
        val r = pl.radius * plantK(pl)
        out[0] = pl.x + when (pl.type) { PlantType.LOTUS -> r * 0.45f + sin(time * 0.6f + pl.seed % 9) * r * 0.15f; PlantType.BUDS -> r * 0.35f; else -> 0f }
        out[1] = surface - r * when (pl.type) { PlantType.LOTUS -> 1.5f; PlantType.HYACINTH -> 1.55f; PlantType.BUDS -> 0.8f; PlantType.POPPY, PlantType.HEART, PlantType.FROGBIT -> 0.36f; else -> 0.14f }
    }

    /** all fish burst away */
    fun scatter() {
        for (sf in fish) { val a = rnd.nextFloat() * 6.28f; scare(sf, sf.x + cos(a) * 10f, sf.y + sin(a) * 10f) }
        repeat(3) { ripple(pond.left + rnd.nextFloat() * pond.width, pond.density * 26f) }
        pond.schools.scareAll()
    }

    private val flatLook get() = pond.settings.minimal || pond.art

    private fun stem(c: Canvas, pl: Plant) {
        val top = surface
        val x = plantX(pl)
        val k = plantK(pl)
        val r = pl.radius * k
        if (r < 1f) return
        val g = ground(x)
        val sway = sin(time * 0.6f + pl.seed % 9) * r * 0.15f
        val d = pond.density
        when (pl.type) {
            PlantType.LILY, PlantType.CLOVER, PlantType.BUDS, PlantType.POPPY, PlantType.HEART -> {
                s.color = Palettes.mix(green(pl), Color.BLACK, 0.25f); s.alpha = 200
                s.strokeWidth = pond.thick(max(1f, d * 1.2f * k))
                path.rewind(); path.moveTo(x + sway, top); path.quadTo(x - sway * 2f, (top + g) / 2f, x + r * 0.2f, g)
                c.drawPath(path, s)
            }
            PlantType.LOTUS -> {
                s.color = Palettes.mix(green(pl), Color.BLACK, 0.2f); s.alpha = 230
                s.strokeWidth = pond.thick(max(1.2f, d * 1.8f * k))
                path.rewind(); path.moveTo(x + r * 0.15f, g); path.quadTo(x + r * 0.4f + sway, (top + g) / 2f, x + r * 0.45f + sway, top - r * 1.15f)
                c.drawPath(path, s)
            }
            PlantType.REEDS -> {
                s.strokeWidth = pond.thick(max(1.2f, d * 1.6f * k))
                val rr = Random(pl.seed)
                for (i in 0 until 9) {
                    s.color = Palettes.mix(0xFF4E7A2E.toInt(), 0xFF8DB35A.toInt(), rr.nextFloat()); s.alpha = 235
                    val bx = x + (rr.nextFloat() - 0.5f) * r * 0.8f
                    // reach above the surface in a shallow tank, stay as tall grass in a deep one
                    val h = min((g - top) + r * (0.6f + rr.nextFloat() * 1.2f), r * (3.5f + rr.nextFloat() * 2.5f))
                    val bend = (rr.nextFloat() - 0.5f) * r * 0.8f + sin(time * 0.7f + i) * r * 0.12f
                    path.rewind(); path.moveTo(bx, g); path.quadTo(bx + bend * 0.3f, g - h * 0.5f, bx + bend, g - h)
                    c.drawPath(path, s)
                }
            }
            PlantType.CATTAIL -> {
                val rr = Random(pl.seed)
                for (i in 0 until 9) {
                    val stalk = i >= 5
                    val bx = x + (rr.nextFloat() - 0.5f) * r * 0.9f
                    val h = (g - top) + r * (if (stalk) 1.5f + rr.nextFloat() * 0.7f else 0.8f + rr.nextFloat() * 0.8f)
                    val bend = (rr.nextFloat() - 0.5f) * r * (if (stalk) 0.3f else 0.9f) + sin(time * 0.7f + i) * r * 0.08f
                    s.color = if (stalk) 0xFF6F8F45.toInt() else Palettes.mix(0xFF45722A.toInt(), 0xFF93BA5E.toInt(), rr.nextFloat()); s.alpha = 240
                    s.strokeWidth = pond.thick(max(1.2f, if (stalk) d * 1.4f * k else r * 0.07f))
                    path.rewind(); path.moveTo(bx, g); path.quadTo(bx + bend * 0.2f, g - h * 0.5f, bx + bend, g - h)
                    c.drawPath(path, s)
                    if (stalk) {
                        s.color = 0xFF5A3A20.toInt(); s.strokeWidth = pond.thick(r * 0.15f)
                        c.drawLine(bx + bend * 0.92f, g - h * 0.96f + r * 0.28f, bx + bend * 0.97f, g - h * 0.985f + r * 0.1f, s)
                        s.color = 0xFF8E6238.toInt(); s.strokeWidth = pond.thick(r * 0.05f)
                        if (!flatLook) c.drawLine(bx + bend * 0.92f - r * 0.03f, g - h * 0.96f + r * 0.26f, bx + bend * 0.97f - r * 0.03f, g - h * 0.985f + r * 0.12f, s)
                    }
                }
            }
            PlantType.LETTUCE, PlantType.DUCKWEED, PlantType.HYACINTH, PlantType.FROGBIT -> {
                // roots hanging in the water
                s.color = 0xFFCFC6A8.toInt(); s.alpha = 120
                s.strokeWidth = pond.thick(max(0.8f, d * 0.6f))
                val n = if (pl.type == PlantType.LETTUCE) 9 else 5
                for (i in 0 until n) {
                    val bx = x + (i - n / 2f) * r * (if (pl.type == PlantType.LETTUCE) 0.12f else 0.3f)
                    val len = r * (if (pl.type == PlantType.LETTUCE) 0.9f else 0.3f) * (0.6f + 0.4f * sin(i * 2.1f))
                    c.drawLine(bx, top, bx + sin(time + i) * r * 0.08f, top + len, s)
                }
            }
            else -> {}
        }
    }

    private fun floatPart(c: Canvas, pl: Plant) {
        val top = surface
        val x = plantX(pl)
        val k = plantK(pl)
        val r = pl.radius * k
        if (r < 1f) return
        val d = pond.density
        val gcol = green(pl)
        val bob = sin(time * 0.8f + pl.seed % 7) * d * 0.8f
        p.alpha = 255
        when (pl.type) {
            PlantType.LILY, PlantType.BUDS -> {
                val flat = flatLook
                p.color = Palettes.mix(gcol, Color.BLACK, 0.3f)
                rect.set(x - r, top - r * 0.08f + bob, x + r, top + r * 0.12f + bob); if (!flat) c.drawOval(rect, p)
                p.color = gcol
                rect.set(x - r, top - r * 0.13f + bob, x + r, top + r * 0.05f + bob); c.drawOval(rect, p)
                p.color = Palettes.mix(gcol, Color.WHITE, 0.2f)
                rect.set(x - r * 0.6f, top - r * 0.12f + bob, x + r * 0.5f, top - r * 0.04f + bob); if (!flat) c.drawOval(rect, p)
                rect.set(x - r, top - r * 0.13f + bob, x + r, top + r * 0.05f + bob)
                outline(c, gcol)
                if (pl.type == PlantType.BUDS) {
                    // a pink bud on a short stem, more open around noon
                    val open = pl.openNow(pond.hour)
                    val bx = x + r * 0.35f; val by = top + bob - r * 0.45f
                    s.color = 0xFF6E8F45.toInt(); s.alpha = 255; s.strokeWidth = pond.thick(max(1f, r * 0.05f)); c.drawLine(x + r * 0.3f, top + bob, bx, by, s)
                    val col = Plant.FLOWERS[(pl.seed ushr 3 and 0x7fffffff) % Plant.FLOWERS.size]
                    for (i in -2..2) {
                        p.color = if (abs(i) == 2) 0xFF5E8E3A.toInt() else if (i == 0 && !flat) Palettes.mix(col, Color.WHITE, 0.4f) else col
                        c.save(); c.rotate(i * (7f + 24f * open), bx, by)
                        rect.set(bx - r * 0.1f, by - r * (if (abs(i) == 2) 0.3f else 0.42f), bx + r * 0.1f, by + r * 0.02f); c.drawOval(rect, p)
                        c.restore()
                    }
                }
            }
            PlantType.HYACINTH -> {
                for (i in -3..3) {
                    p.color = 0xFFA9CF6E.toInt()
                    c.save(); c.rotate(i * 22f, x, top + bob)
                    rect.set(x - r * 0.09f, top - r * 0.42f + bob, x + r * 0.09f, top + r * 0.05f + bob); c.drawOval(rect, p)
                    p.color = Palettes.mix(0xFF4F9A3A.toInt(), 0xFF2F7A34.toInt(), if (flatLook) 0.5f else (i + 3) / 6f)
                    rect.set(x - r * 0.18f, top - r * 0.78f + bob, x + r * 0.18f, top - r * 0.35f + bob); c.drawOval(rect, p)
                    c.restore()
                }
                val rr = Random(pl.seed)
                for (i in 0 until 34) {
                    val q = i / 33f
                    p.color = Palettes.mix(0xFFA88BE8.toInt(), 0xFFD6C4FA.toInt(), if (flatLook) 0.3f else rr.nextFloat())
                    c.drawCircle(x + (rr.nextFloat() - 0.5f) * r * 0.42f * (1.1f - q * 0.7f), top + bob - r * (0.75f + 0.75f * q), r * 0.09f, p)
                }
            }
            PlantType.POPPY, PlantType.HEART, PlantType.FROGBIT -> {
                val rr = Random(pl.seed)
                val n = if (pl.type == PlantType.POPPY) 5 else 7
                val lw = r * (if (pl.type == PlantType.POPPY) 0.26f else 0.19f)
                for (i in 0 until n) {
                    p.color = Palettes.mix(0xFF5FA63C.toInt(), 0xFF3F8A34.toInt(), rr.nextFloat())
                    val px = x + ((i + 0.5f) / n - 0.5f) * r * 1.9f
                    rect.set(px - lw, top - r * 0.07f + bob, px + lw, top + r * 0.04f + bob); c.drawOval(rect, p)
                }
                val fcol = if (pl.type == PlantType.POPPY) 0xFFF7D23E.toInt() else Color.WHITE
                for (q in 0 until (if (pl.type == PlantType.HEART) 3 else 1)) {
                    val fx = x + (rr.nextFloat() - 0.5f) * r * 1.3f
                    val fy = top + bob - r * 0.26f
                    s.color = 0xFF6E8F45.toInt(); s.alpha = 255; s.strokeWidth = pond.thick(max(1f, r * 0.03f)); c.drawLine(fx, top + bob, fx, fy, s)
                    p.color = fcol
                    for (i in -1..1) { c.save(); c.rotate(i * 48f, fx, fy); rect.set(fx - r * 0.07f, fy - r * 0.2f, fx + r * 0.07f, fy); c.drawOval(rect, p); c.restore() }
                    p.color = 0xFFE0A52A.toInt(); c.drawCircle(fx, fy - r * 0.03f, r * 0.045f, p)
                }
            }
            PlantType.LOTUS -> {
                // only the flower on its stem (no leaf)
                // the flower on its own stem
                val fx = x + r * 0.45f + sin(time * 0.6f + pl.seed % 9) * r * 0.15f
                val fy = top - r * 1.15f
                val col = Plant.FLOWERS[(pl.seed ushr 3 and 0x7fffffff) % Plant.FLOWERS.size]
                for (i in -3..3) {
                    p.color = if (abs(i) % 2 == 0) col else Palettes.mix(col, Color.WHITE, 0.4f)
                    c.save(); c.rotate(i * 16f, fx, fy)
                    rect.set(fx - r * 0.09f, fy - r * 0.42f, fx + r * 0.09f, fy); c.drawOval(rect, p)
                    c.restore()
                }
                p.color = 0xFFF2C94C.toInt(); c.drawCircle(fx, fy - r * 0.05f, r * 0.07f, p)
            }
            PlantType.DUCKWEED -> {
                val rr = Random(pl.seed)
                for (i in 0 until 14) {
                    p.color = Palettes.mix(0xFF8FD14F.toInt(), 0xFF5DAA2E.toInt(), rr.nextFloat())
                    val px = x + (rr.nextFloat() - 0.5f) * r * 2f
                    rect.set(px - r * 0.08f, top - r * 0.03f + bob, px + r * 0.08f, top + r * 0.03f + bob); c.drawOval(rect, p)
                }
            }
            PlantType.LETTUCE -> {
                for (i in -3..3) {
                    p.color = Palettes.mix(0xFFB5D98A.toInt(), 0xFF8CBF5A.toInt(), if (flatLook) (if (i % 2 == 0) 0.4f else 0.6f) else (i + 3) / 6f)
                    c.save(); c.rotate(i * 18f, x, top + bob)
                    rect.set(x - r * 0.12f, top - r * 0.5f + bob, x + r * 0.12f, top + bob); c.drawOval(rect, p)
                    c.restore()
                }
            }
            PlantType.CLOVER -> {
                p.color = gcol
                for (i in -1..1) { rect.set(x + i * r * 0.35f - r * 0.2f, top - r * 0.06f + bob, x + i * r * 0.35f + r * 0.2f, top + r * 0.04f + bob); c.drawOval(rect, p) }
            }
            PlantType.PETALS -> {
                p.color = 0xFFF7C6D4.toInt()
                rect.set(x - r, top - r * 0.25f + bob, x + r, top + r * 0.1f + bob); c.drawOval(rect, p)
            }
            PlantType.CATTAIL -> {}
            PlantType.REEDS -> if (ground(x) - top < pl.radius * 3.5f) {
                // seed heads above the water (only when the reeds reach the surface)
                p.color = 0xFF7A5A3A.toInt()
                val rr = Random(pl.seed)
                for (i in 0 until 3) {
                    val bx = x + (rr.nextFloat() - 0.5f) * r * 0.8f
                    rect.set(bx - r * 0.05f, top - r * 1.4f - i * r * 0.2f, bx + r * 0.05f, top - r * 1.0f - i * r * 0.2f); c.drawOval(rect, p)
                }
            } else {}
        }
    }

    private fun outline(c: Canvas, col: Int) {
        val st = pond.settings
        if (st.plantOutline <= 0f) return
        val w = pond.thick(st.plantOutline * pond.density)
        s.color = if (st.plantOutlineColor != 0) st.plantOutlineColor else Palettes.mix(col, Color.BLACK, 0.55f)
        s.alpha = 230
        s.strokeWidth = w
        if (!path.isEmpty) c.drawPath(path, s) else c.drawOval(rect, s)
    }
}

/** side-on drawings of every kind of fish and sea life, nose pointing right (+x), centered */
object SideArt {
    private val qa = FloatArray(8)
    private val qb = FloatArray(8)
    private val qm = android.graphics.Matrix()

    /** how far back the fish is: its colors fade toward the water color */
    var fog = 0f
    var water = 0xFF1E5A64.toInt()
    /** the real pixel look: the size of one dot (0 = smooth), how deep the fish looks, its own visibility */
    private var dots = 0f
    private var deep = 0f
    private var full = 1f
    private fun fogged(col: Int) = if (dots > 0f) Pix.tone(if (fog <= 0f) col else Palettes.mix(col, water, fog * 0.35f), deep) else if (fog <= 0f) col else Palettes.mix(col, water, fog)
    /** dots are solid: only really faint things (glow, glass) stay see-through */
    private fun seen(col: Int, a: Float) = (if (dots > 0f && Color.alpha(col) / 255f * a > full * 0.5f) 255 * full else Color.alpha(col) * a).toInt().coerceIn(0, 255)
    private fun fill(p: Paint, col: Int, a: Float) { val al = seen(col, a); p.color = fogged(col); p.alpha = al }
    private fun line(s: Paint, col: Int, a: Float, w: Float) { val al = seen(col, a); s.color = fogged(col); s.alpha = al; s.strokeWidth = max(w, dots) }
    /**
     * A soft see-through fin: drawn faint, then two smaller copies toward its base, so it is strong
     * where it grows from the body and fades toward its edge (no gradients: cheap and safe on every GPU).
     */
    /** minimal look: flat colors, no shading or fine lines */
    private var plain = false

    private fun soft(c: Canvas, p: Paint, path: Path, col: Int, a: Float, bx: Float, by: Float) {
        if (plain) { fill(p, col, a * 0.75f); c.drawPath(path, p); return }
        fill(p, col, a * 0.34f); c.drawPath(path, p)
        c.save(); c.scale(0.7f, 0.7f, bx, by); fill(p, col, a * 0.3f); c.drawPath(path, p); c.restore()
        c.save(); c.scale(0.42f, 0.42f, bx, by); fill(p, col, a * 0.32f); c.drawPath(path, p); c.restore()
    }


    private fun smooth(e0: Float, e1: Float, x: Float): Float { val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    fun draw(c: Canvas, p: Paint, s: Paint, path: Path, r: RectF, f: Fish, sf: SideFish, pond: Pond, am: Float) {
        val sp = f.species
        val L = f.length
        val lk = f.look
        val d = pond.density
        val st = pond.settings
        val ph = sf.phase
        dots = if (pond.art) pond.artPx else 0f
        deep = Pix.deep(1f - sf.z * 0.85f)
        full = am
        plain = st.minimal || pond.art
        Critters.plain = plain
        Critters.thin = 0f
        val ow = if (st.fishOutline > 0f) pond.thick(st.fishOutline * d) else 0f
        val oc = if (st.fishOutlineColor != 0) st.fishOutlineColor else Palettes.mix(lk.body, Color.BLACK, 0.65f)
        if (sp.kind == Kind.FISH) { fish(c, p, s, path, r, f, sf, L, lk, d, am, ow, oc, st); return }
        // other kinds: turn by squeezing (seen from the front for a moment)
        val cy = cos(sf.yaw)
        c.rotate(sf.pitch * DEG * (if (cy >= 0f) 1f else -1f))
        if (sp.kind != Kind.CRAB) c.scale((if (cy >= 0f) 1f else -1f) * max(abs(cy), 0.3f), 1f)
        when (sp.kind) {
            Kind.FISH -> {}
            Kind.SERPENT -> {
                // a long wavy body, head in front
                val n = 22
                for (i in n downTo 0) {
                    val t = i / n.toFloat()
                    val px = L * 0.5f - t * L
                    val py = sin(ph * 0.5f - t * 9f) * L * 0.06f * t
                    val w = L * sp.width * (if (t < 0.08f) 1.2f else 1f - t * 0.7f)
                    fill(p, if (i % 3 == 0 && sp.pattern == Pattern.SCALES) lk.mark else lk.body, am * (if (sp.special == Special.SHADOW) 0.6f else 1f))
                    c.drawCircle(px, py, w, p)
                }
                if (sp.barbels > 0f) { line(s, lk.mark, am, max(d, L * 0.006f)); c.drawLine(L * 0.52f, 0f, L * 0.62f, -L * 0.06f + sin(ph) * L * 0.02f, s); c.drawLine(L * 0.52f, L * 0.01f, L * 0.64f, L * 0.05f, s) }
                fill(p, 0xFF141414.toInt(), am); c.drawCircle(L * 0.52f, -L * sp.width * 0.3f, max(d, L * 0.012f), p)
            }
            Kind.RAY -> {
                val wv = sin(ph) * L * 0.04f
                path.rewind()
                path.moveTo(L * 0.4f, 0f)
                path.quadTo(L * 0.1f, -L * 0.08f + wv, -L * 0.3f, -L * 0.02f)
                path.quadTo(L * 0.1f, L * 0.05f - wv, L * 0.4f, 0f)
                fill(p, lk.body, am); c.drawPath(path, p)
                line(s, lk.body, am, max(d, L * 0.012f)); c.drawLine(-L * 0.3f, -L * 0.01f, -L * 0.75f, sin(ph * 0.7f) * L * 0.03f, s)
                fill(p, 0xFF141414.toInt(), am); c.drawCircle(L * 0.22f, -L * 0.04f, max(d, L * 0.012f), p)
            }
            Kind.JELLY -> jelly(c, p, s, path, r, f, L, lk, d, ph, am)
            Kind.CRAB -> crab(c, p, s, path, r, f, L, lk, d, ph, am, ow, oc)
            Kind.SHRIMP -> {
                val lob = sp.variant == 1
                // curled segmented body, tail fan at the back, legs below, long antennae in front
                fill(p, lk.body, am)
                for (k in 0..7) {
                    val t = k / 7f
                    val a = -0.3f + t * 1.7f
                    val px = L * 0.3f - t * L * 0.65f
                    val py = sin(a) * L * 0.08f - L * 0.02f
                    c.drawCircle(px, py, L * (if (lob) 0.09f else 0.075f) * (1f - t * 0.45f), p)
                }
                fill(p, lk.fin, am)
                r.set(-L * 0.48f, L * 0.0f, -L * 0.3f, L * 0.16f); c.drawOval(r, p)
                line(s, lk.fin, am, max(d * 0.7f, L * 0.01f))
                for (k in 0..4) { val lx = L * 0.2f - k * L * 0.1f; c.drawLine(lx, L * 0.05f, lx + sin(ph * 2f + k) * L * 0.03f, L * 0.15f, s) }
                for (k in 0..1) c.drawLine(L * 0.35f, -L * 0.05f, L * (0.9f + 0.1f * k), -L * (0.25f - 0.12f * k) + sin(ph * 0.7f + k) * L * 0.04f, s)
                if (lob) {
                    line(s, lk.body, am, max(d, L * 0.04f)); c.drawLine(L * 0.3f, L * 0.03f, L * 0.48f, L * 0.06f, s)
                    fill(p, lk.body, am); r.set(L * 0.45f, -L * 0.02f, L * 0.68f, L * 0.12f); c.drawOval(r, p)
                }
                fill(p, 0xFF141414.toInt(), am); c.drawCircle(L * 0.33f, -L * 0.06f, max(d, L * 0.018f), p)
            }
            Kind.OCTOPUS -> {
                // eight arms waving below, the head (mantle) up and behind
                for (i in 0 until 8) {
                    var px = L * 0.05f; var py = L * 0.06f
                    var a = PIf / 2f + (i - 3.5f) * 0.28f
                    for (k in 1..6) {
                        a += sin(ph * 0.6f + i * 1.1f + k * 0.8f) * 0.25f
                        val nx = px + cos(a) * L * 0.1f; val ny = py + sin(a) * L * 0.1f
                        line(s, lk.body, am, max(d, L * 0.06f * (1f - k / 7f)))
                        c.drawLine(px, py, nx, ny, s); px = nx; py = ny
                    }
                }
                fill(p, lk.body, am)
                r.set(-L * 0.25f, -L * 0.3f, L * 0.18f, L * 0.1f); c.drawOval(r, p)
                if (!plain) { fill(p, lk.mark, am * 0.5f); c.drawCircle(-L * 0.05f, -L * 0.15f, L * 0.05f, p) }
                fill(p, 0xFF141414.toInt(), am); c.drawCircle(L * 0.1f, -L * 0.02f, max(d, L * 0.025f), p)
            }
            Kind.TURTLE -> {
                val stroke = sin(ph * 0.5f)
                fill(p, lk.fin, am)
                c.save(); c.rotate(20f + 30f * stroke, L * 0.12f, L * 0.02f); r.set(L * 0.05f, -L * 0.02f, L * 0.4f, L * 0.06f); c.drawOval(r, p); c.restore()
                c.save(); c.rotate(-10f - 15f * stroke, -L * 0.25f, L * 0.03f); r.set(-L * 0.42f, 0f, -L * 0.2f, L * 0.05f); c.drawOval(r, p); c.restore()
                c.drawCircle(L * 0.38f, -L * 0.02f, L * 0.07f, p)
                fill(p, lk.body, am)
                path.rewind(); path.moveTo(-L * 0.32f, L * 0.03f); path.cubicTo(-L * 0.25f, -L * 0.28f, L * 0.25f, -L * 0.28f, L * 0.32f, L * 0.03f); path.close()
                c.drawPath(path, p)
                line(s, lk.mark, am, max(d * 0.8f, L * 0.012f))
                if (!plain) for (k in -2..2) c.drawLine(k * L * 0.1f, -L * 0.2f + abs(k) * L * 0.03f, k * L * 0.12f, L * 0.02f, s)
                fill(p, lk.mark2, am); r.set(-L * 0.3f, L * 0.01f, L * 0.3f, L * 0.07f); c.drawOval(r, p)
                fill(p, 0xFF141414.toInt(), am); c.drawCircle(L * 0.41f, -L * 0.04f, max(d, L * 0.014f), p)
            }
            Kind.SQUID -> {
                fill(p, lk.body, am)
                path.rewind(); path.moveTo(L * 0.45f, 0f); path.quadTo(L * 0.1f, -L * 0.12f, -L * 0.1f, -L * 0.06f); path.lineTo(-L * 0.1f, L * 0.06f); path.quadTo(L * 0.1f, L * 0.12f, L * 0.45f, 0f)
                c.drawPath(path, p)
                fill(p, lk.fin, am)
                path.rewind(); path.moveTo(L * 0.45f, 0f); path.lineTo(L * 0.28f, -L * 0.13f + sin(ph) * L * 0.02f); path.lineTo(L * 0.2f, 0f); path.lineTo(L * 0.28f, L * 0.13f - sin(ph) * L * 0.02f); path.close()
                c.drawPath(path, p)
                line(s, lk.fin, am, max(d * 0.8f, L * 0.02f))
                for (i in 0 until 8) { val off = (i - 3.5f) * L * 0.012f; val len = if (i == 2 || i == 5) 0.6f else 0.35f
                    c.drawLine(-L * 0.1f, off, -L * (0.1f + len), off * 2f + sin(ph + i) * L * 0.04f, s) }
                fill(p, 0xFF141414.toInt(), am); c.drawCircle(-L * 0.06f, -L * 0.02f, max(d, L * 0.025f), p)
            }
            Kind.SEAHORSE -> Critters.seahorse(c, p, s, L, d, lk, am, ph, ow, oc)
            Kind.SLUG -> {
                fill(p, lk.body, am)
                r.set(-L * 0.45f, -L * 0.1f, L * 0.45f, L * 0.06f); c.drawOval(r, p)
                fill(p, lk.fin, am)
                for (k in 0 until 8) { val px = -L * 0.32f + k * L * 0.08f; r.set(px - L * 0.025f, -L * (0.16f + 0.03f * sin(ph + k)), px + L * 0.025f, -L * 0.06f); c.drawOval(r, p) }
                line(s, lk.fin, am, max(d, L * 0.025f)); c.drawLine(L * 0.35f, -L * 0.06f, L * 0.42f, -L * 0.18f, s)
            }
            Kind.SNAIL -> {
                fill(p, lk.body, am)
                r.set(-L * 0.45f, -L * 0.06f, L * 0.5f, L * 0.05f); c.drawOval(r, p)
                line(s, lk.body, am, max(d, L * 0.025f)); c.drawLine(L * 0.42f, -L * 0.03f, L * 0.52f, -L * 0.18f, s)
                fill(p, lk.mark, am); c.drawCircle(-L * 0.05f, -L * 0.2f, L * 0.22f, p)
                if (plain) { fill(p, lk.mark2, am); c.drawCircle(-L * 0.05f, -L * 0.2f, L * 0.1f, p); return }
                line(s, lk.mark2, am, max(d * 0.8f, L * 0.02f))
                path.rewind(); var a = 0f; var rr = L * 0.19f
                path.moveTo(-L * 0.05f + rr, -L * 0.2f)
                while (rr > L * 0.02f) { a += 0.3f; rr *= 0.955f; path.lineTo(-L * 0.05f + cos(a) * rr, -L * 0.2f + sin(a) * rr) }
                c.drawPath(path, s)
            }
        }
    }

    private fun crab(c: Canvas, p: Paint, s: Paint, path: Path, r: RectF, f: Fish, L: Float, lk: FishLook, d: Float, ph: Float, am: Float, ow: Float, oc: Int) {
        val v = f.species.variant
        val leg = if (v == 3) 1.7f else 1f
        line(s, lk.fin, am, max(d, L * (if (v == 3) 0.02f else 0.035f)))
        for (i in 0 until 4) {
            val bx = -L * 0.2f + i * L * 0.13f
            val step = sin(ph * 1.6f + i * 1.7f) * L * 0.04f
            val kx = bx + (i - 1.5f) * L * 0.08f * leg + step
            c.drawLine(bx, L * 0.02f, kx, -L * 0.06f * leg, s)
            c.drawLine(kx, -L * 0.06f * leg, kx + (i - 1.5f) * L * 0.06f * leg, L * 0.18f, s)
        }
        if (v == 2) {
            fill(p, lk.body, am); r.set(-L * 0.05f, -L * 0.08f, L * 0.28f, L * 0.08f); c.drawOval(r, p)
            fill(p, lk.mark, am); c.drawCircle(-L * 0.12f, -L * 0.12f, L * 0.22f, p)
            if (plain) { fill(p, lk.mark2, am); c.drawCircle(-L * 0.12f, -L * 0.12f, L * 0.1f, p) }
            line(s, lk.mark2, am, max(d * 0.8f, L * 0.02f))
            path.rewind(); var a = 0f; var rr = L * 0.19f
            path.moveTo(-L * 0.12f + rr, -L * 0.12f)
            while (rr > L * 0.02f) { a += 0.3f; rr *= 0.955f; path.lineTo(-L * 0.12f + cos(a) * rr, -L * 0.12f + sin(a) * rr) }
            if (!plain) c.drawPath(path, s)
        } else {
            fill(p, lk.body, am)
            r.set(-L * 0.3f, -L * 0.14f, L * 0.3f, L * 0.06f); c.drawOval(r, p)
            if (!plain) { fill(p, lk.mark, am * 0.4f); r.set(-L * 0.2f, -L * 0.12f, L * 0.2f, -L * 0.04f); c.drawOval(r, p) }
            if (ow > 0f) { line(s, oc, am, ow); r.set(-L * 0.3f, -L * 0.14f, L * 0.3f, L * 0.06f); c.drawOval(r, s) }
        }
        // a claw held up, snapping
        val open = 0.3f + 0.3f * sin(f.time * 2.2f + f.seed % 5)
        line(s, lk.fin, am, max(d, L * 0.04f))
        c.drawLine(L * 0.25f, -L * 0.02f, L * 0.36f, -L * 0.18f, s)
        fill(p, if (v == 1) lk.mark else lk.body, am)
        r.set(L * 0.3f, -L * 0.3f, L * 0.46f, -L * 0.16f); c.drawOval(r, p)
        line(s, if (v == 1) lk.mark else lk.body, am, max(d, L * 0.03f))
        c.drawLine(L * 0.44f, -L * 0.26f, L * (0.52f + open * 0.05f), -L * (0.32f + open * 0.08f), s)
        // eyes on stalks
        line(s, lk.fin, am, max(d * 0.7f, L * 0.015f)); c.drawLine(L * 0.12f, -L * 0.12f, L * 0.14f, -L * 0.22f, s)
        fill(p, lk.mark2, am); c.drawCircle(L * 0.14f, -L * 0.23f, L * 0.03f, p)
    }

    private fun jelly(c: Canvas, p: Paint, s: Paint, path: Path, r: RectF, f: Fish, L: Float, lk: FishLook, d: Float, ph: Float, am: Float) {
        val v = f.species.variant
        val pulse = 1f + 0.12f * sin(ph)
        val w = L * f.species.width * pulse
        val h = w * (if (v == 2) 1.1f else 0.75f) / pulse
        // tentacles hang below and trail
        val n = if (v == 3) 22 else if (v == 2) 4 else 8
        line(s, lk.fin, am, max(d * 0.6f, L * (if (v == 3) 0.006f else 0.01f)))
        for (i in 0 until n) {
            val bx = -w * 0.9f + i * (w * 1.8f / max(1, n - 1))
            var px = bx; var py = 0f
            val len = L * (if (v == 2) 0.9f else if (v == 3) 1.1f else 0.5f) * (0.7f + 0.3f * sin(i * 1.7f))
            for (k in 1..6) {
                val ny = py + len / 6f
                val nx = bx + sin(ph * 0.7f - k * 0.8f + i) * w * 0.15f * k / 3f
                c.drawLine(px, py, nx, ny, s); px = nx; py = ny
            }
        }
        if (v == 0 || v == 1) {
            line(s, lk.fin, am * 0.8f, max(d, L * 0.02f))
            for (i in 0 until 4) { val bx = -w * 0.3f + i * w * 0.2f; c.drawLine(bx, 0f, bx + sin(ph + i) * w * 0.1f, L * 0.25f, s) }
        }
        // the bell
        fill(p, lk.body, am)
        path.rewind()
        if (v == 2) { r.set(-w, -h, w, h * 0.2f); c.drawRoundRect(r, w * 0.3f, w * 0.3f, p) }
        else { path.moveTo(-w, 0f); path.cubicTo(-w, -h * 1.3f, w, -h * 1.3f, w, 0f); path.quadTo(0f, h * 0.2f, -w, 0f); c.drawPath(path, p) }
        fill(p, lk.mark, am * 0.7f)
        if (v == 1) { line(s, lk.mark, am, max(d, w * 0.07f)); for (i in 0 until 2) c.drawCircle(-w * 0.3f + i * w * 0.6f, -h * 0.4f, w * 0.18f, s) }
        else c.drawCircle(0f, -h * 0.45f, w * 0.35f, p)
    }

    /**
     * How a fish type looks from the side. Sizes are parts of the length (H = height).
     * hump = where it is highest (0 nose .. 1 tail base), belly = how deep the belly is,
     * snout = 0 round .. 1 pointed, ped = tail base height, d* / a* = back fin and belly fin
     * (start, end, height), tailK = tail size, mouth = -1 down, 0 front, 1 up.
     */
    class Shape(
        val H: Float, val hump: Float = 0.35f, val belly: Float = 0.95f, val snout: Float = 0.5f, val ped: Float = 0.3f,
        val dS: Float = 0.35f, val dE: Float = 0.6f, val dH: Float = 0.35f, val sail: Boolean = false,
        val aS: Float = 0.68f, val aE: Float = 0.82f, val aH: Float = 0.28f,
        val pelv: Float = 0.12f, val pelvLong: Boolean = false, val pect: Float = 0.13f,
        val tailK: Float = 1f, val mouth: Int = 0, val flat: Boolean = false, val scales: Boolean = false,
    )

    private val shapes = HashMap<String, Shape>().apply {
        val koi = Shape(0.25f, 0.36f, 0.9f, 0.55f, 0.32f, 0.28f, 0.62f, 0.32f, aS = 0.7f, aE = 0.8f, aH = 0.3f, scales = true)
        for (k in listOf("koi_kohaku", "koi_sanke", "koi_showa", "koi_tancho", "koi_ogon", "koi_asagi", "f_ghost", "f_fire", "f_lucky")) put(k, koi)
        put("koi_butterfly", Shape(0.24f, 0.36f, 0.9f, 0.55f, 0.3f, 0.28f, 0.66f, 0.55f, true, 0.66f, 0.82f, 0.45f, 0.16f, true, 0.18f, 1.7f, scales = true))
        put("gold_common", Shape(0.36f, 0.38f, 1.05f, 0.4f, 0.35f, 0.3f, 0.6f, 0.42f, scales = true))
        put("gold_comet", Shape(0.3f, 0.36f, 1f, 0.45f, 0.3f, 0.3f, 0.6f, 0.45f, tailK = 1.8f, scales = true))
        put("gold_fantail", Shape(0.5f, 0.45f, 1.15f, 0.3f, 0.28f, 0.3f, 0.55f, 0.5f, tailK = 1.4f, scales = true))
        put("gold_oranda", Shape(0.52f, 0.45f, 1.15f, 0.25f, 0.28f, 0.3f, 0.55f, 0.5f, tailK = 1.5f, scales = true))
        put("gold_bubble", Shape(0.5f, 0.5f, 1.15f, 0.25f, 0.28f, 0.4f, 0.4f, 0f, tailK = 1.3f, scales = true))
        put("gold_moor", Shape(0.5f, 0.45f, 1.15f, 0.3f, 0.28f, 0.3f, 0.55f, 0.5f, tailK = 1.4f))
        put("betta", Shape(0.26f, 0.35f, 0.95f, 0.5f, 0.3f, 0.48f, 0.8f, 0.75f, true, 0.35f, 0.85f, 0.8f, 0.2f, true, 0.12f, 2f, mouth = 1))
        put("neon", Shape(0.22f, 0.4f, 0.9f, 0.6f, 0.28f, 0.45f, 0.56f, 0.35f, aS = 0.62f, aE = 0.76f, aH = 0.25f))
        put("guppy", Shape(0.22f, 0.38f, 0.95f, 0.55f, 0.3f, 0.45f, 0.66f, 0.4f, tailK = 2.2f, mouth = 1))
        put("clown", Shape(0.42f, 0.4f, 1f, 0.35f, 0.45f, 0.22f, 0.78f, 0.32f, aS = 0.6f, aE = 0.82f, aH = 0.35f, pect = 0.2f))
        put("danio", Shape(0.2f, 0.4f, 0.9f, 0.6f, 0.3f, 0.5f, 0.62f, 0.3f, aS = 0.6f, aE = 0.8f, aH = 0.25f))
        put("angel", Shape(0.95f, 0.45f, 1f, 0.5f, 0.2f, 0.3f, 0.55f, 1.1f, true, 0.4f, 0.65f, 1.1f, 0.2f, true, 0.12f, 1.1f))
        put("molly", Shape(0.32f, 0.38f, 1f, 0.45f, 0.36f, 0.25f, 0.65f, 0.55f, true, 0.6f, 0.75f, 0.3f, mouth = 1))
        put("puffer", Shape(0.62f, 0.45f, 1.1f, 0.3f, 0.3f, 0.72f, 0.82f, 0.25f, aS = 0.72f, aE = 0.82f, aH = 0.25f, pect = 0.18f))
        put("arowana", Shape(0.2f, 0.3f, 0.95f, 0.7f, 0.4f, 0.72f, 0.92f, 0.35f, aS = 0.62f, aE = 0.92f, aH = 0.35f, mouth = 1, scales = true))
        put("cory", Shape(0.34f, 0.28f, 0.7f, 0.3f, 0.35f, 0.22f, 0.4f, 0.55f, aS = 0.68f, aE = 0.8f, aH = 0.25f, pect = 0.18f, mouth = -1, flat = true))
        put("pleco", Shape(0.24f, 0.3f, 0.55f, 0.35f, 0.35f, 0.2f, 0.5f, 0.7f, true, 0.68f, 0.8f, 0.22f, pect = 0.22f, mouth = -1, flat = true))
        put("f_star", Shape(0.28f, 0.38f, 0.95f, 0.5f, 0.3f, 0.35f, 0.7f, 0.5f, true, 0.55f, 0.8f, 0.45f, tailK = 1.8f))
        put("f_crystal", Shape(0.35f, 0.4f, 1f, 0.45f, 0.3f, 0.35f, 0.6f, 0.4f))
        put("f_rainbow", Shape(0.34f, 0.4f, 1f, 0.5f, 0.32f, 0.35f, 0.62f, 0.4f, scales = true))
        put("f_moon", Shape(0.4f, 0.42f, 1.05f, 0.4f, 0.3f, 0.35f, 0.58f, 0.4f, tailK = 1.4f))
    }

    private fun shapeOf(sp: Species): Shape = shapes[sp.id] ?: Shape(
        if (sp.tall > 0f) sp.tall else (sp.width * 2.1f + 0.06f).coerceIn(0.16f, 0.5f),
        dH = if (sp.dorsal > 0.03f) 0.4f else 0.3f, pelvLong = sp.ribbons, tailK = if (sp.ribbons) 1.6f else 1f,
    )

    private val tx = FloatArray(17)
    private val ty = FloatArray(17)
    private val by = FloatArray(17)

    /**
     * A fish seen from the side, nose to the right. It is turned in 3D by its yaw: the length is
     * squeezed when it swims toward you or away, and around the middle of a turn you see it
     * from the front (eyes and mouth) or the back (the tail), so it never just flips.
     * The tail sweeps toward you and away (it gets shorter and longer), the side fins fan.
     */
    private fun fish(c: Canvas, p: Paint, s: Paint, path: Path, r: RectF, f: Fish, sf: SideFish, L: Float, lk: FishLook, d: Float, am: Float, ow: Float, oc: Int, st: AquaSettings) {
        val sp = f.species
        val sh = shapeOf(sp)
        val cy = cos(sf.yaw)
        val side = abs(cy)
        val dirS = if (cy >= 0f) 1f else -1f
        val toward = sin(sf.yaw) < 0f
        val sideA = smooth(0.12f, 0.42f, side)
        val frontA = 1f - smooth(0.08f, 0.32f, side)
        val puff = sp.special == Special.PUFF
        val H = L * sh.H * (if (puff) 1.15f else 1f)
        val bodyCol = if (sp.special == Special.RAINBOW) Color.HSVToColor(floatArrayOf((f.time * 25f + (f.seed and 0xFFFF) % 360) % 360f, 0.55f, 0.95f)) else lk.body
        c.rotate(sf.pitch * DEG * dirS)
        if (frontA > 0.01f) front(c, p, s, r, f, sh, L, H, lk, bodyCol, d, am * frontA, toward, sf, st)
        if (sideA <= 0.01f) return
        val a = am * sideA
        c.save()
        if (st.depth25) {
            // real perspective while it turns: the end that is closer to the glass is bigger
            val dist = L * (3.3f - 0.21f * st.persp)
            val q = L * 0.8f
            for (i in 0..3) {
                val qx = if (i == 1 || i == 2) q else -q
                val qy = if (i >= 2) q else -q
                val k = dist / (dist + qx * sin(sf.yaw))
                qa[i * 2] = qx; qa[i * 2 + 1] = qy
                qb[i * 2] = qx * max(side, 0.12f) * k * dirS; qb[i * 2 + 1] = qy * k
            }
            qm.setPolyToPoly(qa, 0, qb, 0, 4)
            c.concat(qm)
        } else c.scale(dirS * max(side, 0.12f), 1f)

        // ---- body outline: nose (t = 0) to tail base (t = 1); the back half swings a little
        val nose = L * 0.42f
        val bodyLen = L * 0.74f
        val swing = sin(sf.phase)
        val n = tx.size - 1
        for (i in 0..n) {
            val t = i / n.toFloat()
            val e = if (t < sh.hump) {
                val q = t / sh.hump
                (1f - (1f - q) * (1f - q)).toDouble().pow(0.45 + sh.snout * 0.9).toFloat()
            } else {
                val q = (t - sh.hump) / (1f - sh.hump)
                1f - (1f - sh.ped) * q.toDouble().pow(1.5).toFloat()
            }
            // the tail half bends away and back (seen from the side it looks shorter for a moment)
            val bend = if (t > 0.5f) (t - 0.5f) * (t - 0.5f) * L * 0.18f * swing * swing else 0f
            tx[i] = nose - t * bodyLen + bend
            ty[i] = -H / 2f * e * (if (t < sh.hump) 1f else 1f + 0.05f * (1f - t))
            by[i] = if (sh.flat) H / 2f * min(1f, e * 1.7f) * sh.belly else H / 2f * e * sh.belly
        }
        val pedX = tx[n]
        val pedH = H / 2f * sh.ped

        // ---- tail fin (behind the body): sweeps toward you and away, so its length changes.
        // Soft and see-through: strong at the base, fading toward the edge, the edge ripples.
        val fancy = sp.tail == Tail.VEIL || sp.tail == Tail.TWIN || sh.tailK >= 1.6f
        val fs = 0.45f + 0.55f * abs(cos(sf.phase))
        val tlFull = min(L * sp.tailLen.coerceAtLeast(0.15f) * sh.tailK * 0.85f, L * (if (fancy) 0.4f else 0.28f))
        val tl = tlFull * fs
        val spread = min(L * sp.tailLen.coerceAtLeast(0.15f) * sh.tailK * (0.5f + sp.tailSpread) * 0.6f, H * (if (fancy) 0.95f else 0.7f)).coerceAtLeast(H * 0.4f)
        val lag = sin(sf.phase - 1.2f)
        val wt = f.time * 3.2f + sf.phase * 0.4f
        val bx = pedX + L * 0.03f
        path.rewind()
        when (sp.tail) {
            Tail.FORK -> {
                // two lobes, the edge between them cut in
                val tipU = -spread + lag * spread * 0.12f
                val tipD = spread + lag * spread * 0.12f
                path.moveTo(bx, -pedH)
                path.cubicTo(pedX - tl * 0.35f, -pedH - spread * 0.25f, pedX - tl * 0.8f, tipU * 0.85f, pedX - tl, tipU)
                path.cubicTo(pedX - tl * 0.78f, tipU * 0.55f, pedX - tl * 0.5f, -spread * 0.12f, pedX - tl * 0.46f, lag * spread * 0.05f)
                path.cubicTo(pedX - tl * 0.5f, spread * 0.12f, pedX - tl * 0.78f, tipD * 0.55f, pedX - tl, tipD)
                path.cubicTo(pedX - tl * 0.8f, tipD * 0.85f, pedX - tl * 0.35f, pedH + spread * 0.25f, bx, pedH)
                path.close()
            }
            Tail.FAN, Tail.TWIN, Tail.VEIL -> {
                // a wide soft fan; its back edge waves. Veil tails hang down a little, twin tails have a small notch
                val drop = if (sp.tail == Tail.VEIL) spread * 0.25f else 0f
                path.moveTo(bx, -pedH)
                path.cubicTo(pedX - tl * 0.3f, -pedH - spread * 0.35f, pedX - tl * 0.75f, -spread * 1.02f + drop * 0.3f, pedX - tl * 0.95f, -spread + drop * 0.4f + lag * spread * 0.08f)
                val m = 4
                var px = pedX - tl * 0.95f
                var py = -spread + drop * 0.4f + lag * spread * 0.08f
                for (k in 1..m) {
                    val q = k / m.toFloat()
                    val yy = -spread + q * 2f * spread + drop * (0.4f + 0.6f * q) + lag * spread * 0.08f * (1f - 2f * q)
                    val bulge = (if (sp.tail == Tail.TWIN && k == m / 2) 0.78f else 1.05f) + 0.07f * sin(wt - k * 1.3f)
                    val xx = pedX - tl * (if (sp.tail == Tail.TWIN && k == m / 2) 0.72f else 0.95f + 0.08f * sin(q * PIf))
                    val cx = pedX - tl * bulge
                    path.cubicTo(cx, py + (yy - py) * 0.3f, cx, py + (yy - py) * 0.7f, xx, yy)
                    px = xx; py = yy
                }
                path.cubicTo(pedX - tl * 0.75f, spread * 1.02f + drop, pedX - tl * 0.3f, pedH + spread * 0.35f + drop * 0.5f, bx, pedH)
                path.close()
            }
            Tail.WHIP -> { line(s, lk.tail, a, max(d, L * 0.012f)); c.drawLine(pedX, 0f, pedX - tl * 1.6f, lag * L * 0.05f, s) }
            Tail.NONE -> {}
        }
        if (!path.isEmpty) {
            soft(c, p, path, lk.tail, a, bx, 0f)
            // fin rays, fading out
            line(s, Palettes.mix(lk.tail, Color.BLACK, 0.3f), a * 0.22f, max(0.5f, d * 0.4f))
            val rays = if (fancy) 9 else 7
            if (!plain) for (k in 0 until rays) {
                val q = k / (rays - 1f) * 2f - 1f
                val endY = q * spread * 0.92f + lag * spread * 0.08f * -q
                c.drawLine(pedX, q * pedH * 0.8f, pedX - tl * (if (sp.tail == Tail.FORK) 0.92f - (1f - abs(q)) * 0.4f else 0.88f), endY, s)
            }
            if (ow > 0f) { line(s, oc, a, ow); c.drawPath(path, s) }
        }

        // ---- back fin and belly fin (see-through, with rays, fluttering, soft edges)
        val flut = sin(sf.finPhase) * 0.04f
        fun fin(t0: Float, t1: Float, h: Float, top: Boolean, sail: Boolean) {
            if (h <= 0f) return
            val i0 = (t0 * n).toInt().coerceIn(0, n); val i1 = (t1 * n).toInt().coerceIn(0, n)
            val sgn = if (top) -1f else 1f
            val ys = if (top) ty else by
            val hh = min(H * h, L * 0.4f) * (1f + flut * 3f)
            val peakX = tx[i0] + (tx[i1] - tx[i0]) * (if (sail) 0.7f else 0.35f)
            val peakY = ys[i0] + sgn * hh
            val endX = tx[i1] - L * (if (sail) 0.07f else 0.03f)
            val endY = ys[i1] + sgn * hh * (if (sail) 0.45f else 0.12f)
            val wv = sin(f.time * 2.6f + (if (top) 0f else 1.7f)) * hh * 0.06f
            path.rewind()
            path.moveTo(tx[i0] + L * 0.01f, ys[i0] - sgn * H * 0.02f)
            // leading edge bows out, the back edge curves in
            path.cubicTo(tx[i0] - L * 0.005f, ys[i0] + sgn * hh * 0.55f, peakX + (tx[i0] - peakX) * 0.35f, peakY, peakX, peakY + wv)
            path.cubicTo(peakX + (endX - peakX) * 0.4f, peakY + sgn * hh * 0.05f - wv, endX + L * 0.02f, endY - sgn * hh * 0.25f, endX, endY)
            path.quadTo((endX + tx[i1]) / 2f + L * 0.01f, (endY + ys[i1]) / 2f, tx[i1], ys[i1] - sgn * H * 0.02f)
            path.close()
            soft(c, p, path, lk.fin, a, (tx[i0] + tx[i1]) / 2f, (ys[i0] + ys[i1]) / 2f)
            line(s, Palettes.mix(lk.fin, Color.BLACK, 0.3f), a * 0.22f, max(0.5f, d * 0.4f))
            if (!plain) for (k in 0..5) {
                val q = k / 5f
                val rx = tx[i0] + (tx[i1] - tx[i0]) * q
                val rY = ys[i0] + (ys[i1] - ys[i0]) * q
                val reach = 0.9f - abs(q - (if (sail) 0.6f else 0.3f)) * 0.7f
                c.drawLine(rx, rY, rx - L * 0.025f + (peakX - rx) * 0.2f, rY + sgn * hh * reach, s)
            }
            if (ow > 0f) { line(s, oc, a, ow); c.drawPath(path, s) }
        }
        fin(sh.dS, sh.dE, sh.dH, true, sh.sail)
        fin(sh.aS, sh.aE, sh.aH, false, sh.pelvLong && sh.aH > 0.6f)
        // belly (pelvic) fins: small soft drops, or long threads
        val iP = (0.32f * n).toInt()
        if (sh.pelvLong) {
            line(s, lk.fin, a * 0.7f, max(0.8f, d * 0.8f))
            path.rewind(); path.moveTo(tx[iP], by[iP])
            path.quadTo(tx[iP] - L * 0.08f, by[iP] + H * 0.5f, tx[iP] - L * 0.22f, by[iP] + H * 0.85f + flut * H * 2f)
            c.drawPath(path, s)
        } else {
            val pl = L * sh.pelv
            path.rewind(); path.moveTo(tx[iP] + L * 0.01f, by[iP] * 0.92f)
            path.cubicTo(tx[iP] - pl * 0.3f, by[iP] + H * 0.12f, tx[iP] - pl * 0.8f, by[iP] + H * (0.2f + flut), tx[iP] - pl, by[iP] + H * (0.16f + flut))
            path.quadTo(tx[iP] - pl * 0.6f, by[iP] + H * 0.02f, tx[iP] - pl * 0.4f, by[iP] * 0.95f)
            path.close()
            soft(c, p, path, lk.fin, a, tx[iP], by[iP])
        }

        // ---- the body
        path.rewind()
        path.moveTo(tx[0], 0f)
        for (i in 1..n) path.quadTo(tx[i - 1], ty[i - 1], (tx[i - 1] + tx[i]) / 2f, (ty[i - 1] + ty[i]) / 2f)
        path.lineTo(tx[n], ty[n]); path.lineTo(tx[n], by[n])
        for (i in n downTo 1) path.quadTo(tx[i], by[i], (tx[i] + tx[i - 1]) / 2f, (by[i] + by[i - 1]) / 2f)
        path.lineTo(tx[0], 0f)
        path.close()
        fill(p, bodyCol, a * (if (sp.special == Special.CRYSTAL) 0.5f else 1f))
        c.drawPath(path, p)
        if (!plain) {
        // dark back, pale belly (light from above): the body shape squeezed toward its back and its belly,
        // drawn faint on top, so the shading follows the body's own curves with no hard lines
        val topY = -H / 2f
        val botY = H / 2f * sh.belly
        fill(p, Palettes.mix(bodyCol, Color.BLACK, 0.5f), a * 0.16f)
        c.save(); c.scale(1f, 0.55f, 0f, topY); c.drawPath(path, p); c.restore()
        c.save(); c.scale(1f, 0.3f, 0f, topY); c.drawPath(path, p); c.restore()
        fill(p, Palettes.mix(bodyCol, Color.WHITE, 0.55f), a * 0.2f)
        c.save(); c.scale(0.96f, 0.5f, nose * 0.3f, botY); c.drawPath(path, p); c.restore()
        c.save(); c.scale(0.9f, 0.26f, nose * 0.3f, botY); c.drawPath(path, p); c.restore()
        }
        c.save()
        c.clipPath(path)
        pattern(c, p, s, r, f, sh, L, H, lk, nose, pedX, d, a)
        if (sh.scales && !plain) {
            // scales, with a shimmer moving along the body
            line(s, Color.WHITE, a * 0.12f, max(0.5f, d * 0.4f))
            val step = max(H * 0.14f, d * 2f)
            var x = nose - L * 0.22f
            var row = 0
            while (x > pedX) {
                var yy = -H * 0.4f + (row % 2) * step * 0.5f
                while (yy < H * 0.4f) { c.drawArc(x - step * 0.6f, yy - step * 0.5f, x + step * 0.4f, yy + step * 0.5f, 100f, 160f, false, s); yy += step }
                x -= step * 0.8f; row++
            }
            val band = nose - ((f.time * 0.3f) % 1.6f) * bodyLen
            fill(p, Color.WHITE, a * 0.14f)
            c.drawRect(band - L * 0.06f, -H, band + L * 0.06f, H, p)
        }
        if (!plain) {
        // shine on the upper side
        fill(p, Color.WHITE, a * 0.16f)
        r.set(nose - L * 0.55f, -H * 0.34f, nose - L * 0.12f, -H * 0.16f); c.drawOval(r, p)
        // side line
        line(s, Palettes.mix(bodyCol, Color.BLACK, 0.4f), a * 0.18f, max(0.5f, d * 0.5f))
        c.drawLine(nose - L * 0.22f, -H * 0.06f, pedX, 0f, s)
        }
        c.restore()
        if (ow > 0f) { line(s, oc, a, ow); c.drawPath(path, s) }
        else if (!plain) { line(s, Palettes.mix(bodyCol, Color.BLACK, 0.55f), a * 0.3f, max(0.6f, d * 0.55f)); c.drawPath(path, s) }

        // ---- side fin (pectoral), a soft drop that fans
        val iC = (0.22f * n).toInt()
        c.save()
        c.rotate(22f + sin(sf.finPhase) * 22f, tx[iC], H * 0.08f)
        val pk = L * sh.pect
        path.rewind(); path.moveTo(tx[iC], H * 0.02f)
        path.cubicTo(tx[iC] - pk * 0.4f, -H * 0.03f, tx[iC] - pk * 0.95f, H * 0.03f, tx[iC] - pk, H * 0.1f)
        path.cubicTo(tx[iC] - pk * 0.8f, H * 0.12f + pk * 0.3f, tx[iC] - pk * 0.3f, H * 0.12f, tx[iC], H * 0.1f)
        path.close()
        soft(c, p, path, lk.fin, a, tx[iC], H * 0.06f)
        c.restore()

        // ---- head: gill cover, mouth, whiskers, eye
        line(s, Palettes.mix(bodyCol, Color.BLACK, 0.5f), a * 0.35f, max(0.6f, d * 0.6f))
        val gx = nose - L * 0.2f
        if (!plain) c.drawArc(gx - L * 0.06f, -H * 0.3f, gx + L * 0.04f, H * 0.3f, -70f, 140f, false, s)
        if (st.mouth) {
            line(s, 0xFF2A1A1A.toInt(), a * 0.8f, max(0.6f, d * 0.7f))
            val open = 0.5f + 0.5f * sin(f.time * 3f)
            when (sh.mouth) {
                1 -> c.drawLine(nose + L * 0.01f, -H * 0.06f, nose - L * 0.05f, -H * (0.0f - 0.03f * open), s)
                -1 -> { fill(p, Palettes.mix(bodyCol, Color.BLACK, 0.4f), a); r.set(nose - L * 0.08f, by[1] * 0.7f, nose - L * 0.01f, by[1] * 0.7f + H * 0.06f); c.drawOval(r, p) }
                else -> c.drawLine(nose, H * 0.02f, nose - L * 0.05f, H * (0.02f + 0.04f * open), s)
            }
        }
        if (sp.barbels > 0f) {
            line(s, Palettes.mix(lk.body, Color.BLACK, 0.3f), a, max(0.8f, d * 0.8f))
            val sw = sin(sf.finPhase * 0.7f) * H * 0.05f
            c.drawLine(nose - L * 0.02f, H * 0.06f, nose - L * 0.04f + sw, H * 0.32f, s)
            c.drawLine(nose - L * 0.04f, H * 0.04f, nose - L * 0.1f + sw, H * 0.26f, s)
        }
        if (st.eyes) {
            val er = max(1.2f * d, L * sp.eye * 1.15f * (if (sp.special == Special.BUBBLE_EYE) 1.2f else 1f))
            val ex = nose - L * 0.1f
            val ey = -H * 0.1f
            if (sp.special == Special.BUBBLE_EYE) { fill(p, lk.mark, a * 0.6f); c.drawCircle(ex, H * 0.14f, H * 0.3f, p) }
            fill(p, Palettes.mix(bodyCol, 0xFFE8D080.toInt(), 0.6f), a)
            if (dots <= 0f || er > dots * 1.2f) c.drawCircle(ex, ey, er * 1.3f, p)
            fill(p, 0xFF0E1012.toInt(), a)
            if (dots > 0f && er < dots * 1.2f) c.drawRect(ex - dots * 0.5f, ey - dots * 0.5f, ex + dots * 0.5f, ey + dots * 0.5f, p) else c.drawCircle(ex + er * 0.1f, ey, er * 0.85f, p)
            if (!plain) { fill(p, Color.WHITE, a * 0.85f)
            c.drawCircle(ex - er * 0.15f, ey - er * 0.35f, er * 0.32f, p) }
        }
        if (puff) {
            line(s, Palettes.mix(lk.body, Color.BLACK, 0.4f), a * 0.8f, max(0.8f, d * 0.8f))
            for (k in 0 until 14) { val an = k * PIf / 7f; val cx = nose - L * 0.35f; c.drawLine(cx + cos(an) * H * 0.48f, sin(an) * H * 0.48f, cx + cos(an) * H * 0.57f, sin(an) * H * 0.57f, s) }
        }
        if (sp.special == Special.WEN) { fill(p, lk.mark, a); c.drawCircle(nose - L * 0.08f, -H * 0.32f, H * 0.26f, p) }
        if (sp.special == Special.GLOW) { fill(p, lk.mark, a * 0.22f * (0.5f + 0.5f * pond_night)); c.drawCircle(0f, 0f, L * 0.45f, p) }
        c.restore()
    }

    /** seen from the front (eyes and mouth) or the back (the tail), during a turn */
    private fun front(c: Canvas, p: Paint, s: Paint, r: RectF, f: Fish, sh: Shape, L: Float, H: Float, lk: FishLook, bodyCol: Int, d: Float, a: Float, toward: Boolean, sf: SideFish, st: AquaSettings) {
        val sp = f.species
        val w = max(L * sp.width * 1.9f, L * 0.11f) * (if (sp.special == Special.PUFF) 1.6f else 1f)
        if (!toward) {
            // the tail, edge on, behind the body
            fill(p, lk.tail, a * 0.75f)
            val tl = (L * sp.tailLen.coerceAtLeast(0.15f) * sh.tailK * (0.5f + sp.tailSpread) * 0.7f).coerceAtMost(H * 0.95f)
            r.set(-w * 0.18f + sin(sf.phase) * w * 0.5f, -tl, w * 0.18f + sin(sf.phase) * w * 0.5f, tl); c.drawOval(r, p)
        }
        // side fins sticking out
        fill(p, lk.fin, a * 0.6f)
        for (sd in floatArrayOf(-1f, 1f)) {
            c.save(); c.rotate(sd * (30f + sin(sf.finPhase) * 18f), sd * w * 0.45f, H * 0.1f)
            r.set(sd * w * 0.45f - (if (sd > 0) 0f else L * sh.pect), H * 0.05f, sd * w * 0.45f + (if (sd > 0) L * sh.pect else 0f), H * 0.05f + L * sh.pect * 0.4f); c.drawOval(r, p); c.restore()
        }
        // back fin and belly fin, edge on
        if (sh.dH > 0f) { r.set(-w * 0.08f, -H / 2f - H * sh.dH, w * 0.08f, -H * 0.3f); c.drawOval(r, p) }
        if (sh.aH > 0.4f) { r.set(-w * 0.08f, H * 0.3f, w * 0.08f, H / 2f + H * sh.aH); c.drawOval(r, p) }
        // body, round
        fill(p, bodyCol, a)
        r.set(-w / 2f, -H / 2f, w / 2f, H / 2f * sh.belly); c.drawOval(r, p)
        if (!plain) {
        fill(p, Palettes.mix(bodyCol, Color.WHITE, 0.5f), a * 0.45f)
        r.set(-w * 0.35f, H * 0.05f, w * 0.35f, H / 2f * sh.belly * 0.95f); c.drawOval(r, p)
        fill(p, Palettes.mix(bodyCol, Color.BLACK, 0.4f), a * 0.3f)
        r.set(-w * 0.4f, -H / 2f, w * 0.4f, -H * 0.2f); c.drawOval(r, p)
        }
        if (toward) {
            // eyes on both sides and the mouth in the middle
            if (st.eyes) {
                val er = max(1.2f * d, L * sp.eye * 1.15f)
                for (sd in floatArrayOf(-1f, 1f)) {
                    fill(p, Palettes.mix(bodyCol, 0xFFE8D080.toInt(), 0.6f), a); c.drawCircle(sd * w * 0.46f, -H * 0.1f, er * 1.25f, p)
                    fill(p, 0xFF0E1012.toInt(), a); c.drawCircle(sd * w * 0.48f, -H * 0.1f, er * 0.8f, p)
                }
            }
            if (st.mouth) { fill(p, 0xFF2A1A1A.toInt(), a * 0.85f); r.set(-w * 0.1f, H * 0.02f, w * 0.1f, H * 0.02f + w * 0.12f * (1f + 0.5f * sin(f.time * 3f))); c.drawOval(r, p) }
        }
    }

    private fun pattern(c: Canvas, p: Paint, s: Paint, r: RectF, f: Fish, sh: Shape, L: Float, H: Float, lk: FishLook, nose: Float, pedX: Float, d: Float, a: Float) {
        val sp = f.species
        val rr = Random(f.seed xor 0x5f3759)
        when (sp.pattern) {
            Pattern.BANDS -> for (k in 0..2) {
                val bx = nose - L * (0.2f + k * 0.22f)
                fill(p, lk.mark2, a); c.drawRect(bx - L * 0.05f, -H, bx + L * 0.05f, H, p)
                fill(p, lk.mark, a); c.drawRect(bx - L * 0.035f, -H, bx + L * 0.035f, H, p)
            }
            Pattern.NEON -> {
                fill(p, lk.mark2, a); c.drawRect(pedX, H * 0.04f, nose - L * 0.3f, H, p)
                fill(p, lk.mark, a); c.drawRect(pedX + L * 0.08f, -H * 0.14f, nose - L * 0.12f, -H * 0.02f, p)
                if (!plain) fill(p, Color.WHITE, a * 0.35f); if (!plain) c.drawRect(pedX + L * 0.08f, -H * 0.12f, nose - L * 0.12f, -H * 0.09f, p)
            }
            Pattern.STRIPES -> { line(s, lk.mark, a, H * 0.07f); for (k in -1..1) c.drawLine(pedX, k * H * 0.2f, nose - L * 0.08f, k * H * 0.2f, s) }
            Pattern.ASAGI -> { fill(p, lk.mark2, a * 0.8f); c.drawRect(-L, H * 0.05f, L, H, p) }
            Pattern.DOTS, Pattern.SPECKLE -> { fill(p, lk.mark, a); repeat(12) { c.drawCircle(pedX + rr.nextFloat() * (nose - pedX), (rr.nextFloat() - 0.5f) * H, H * 0.055f, p) } }
            Pattern.TANCHO -> { fill(p, lk.mark, a); c.drawCircle(nose - L * 0.17f, -H * 0.36f, H * 0.2f, p) }
            Pattern.KOHAKU, Pattern.SANKE, Pattern.SHOWA, Pattern.CALICO -> if (dots > 0f) {
                // bold spots over the back, like in the top view
                val pt = Pix.patches(sp.pattern) ?: return
                val turn = (f.seed and 0x7fffffff) % 5 * 0.02f
                for (i in pt.indices step 5) {
                    val col = if (pt[i + 4] < 0.5f) lk.mark else lk.mark2
                    if (col == 0) continue
                    val t = pt[i] + turn
                    val x = nose - t * (nose - pedX); val hw = pt[i + 1] * L * 0.95f
                    val low = -H * 0.5f + H * pt[i + 2] * (0.85f + pt[i + 3])
                    fill(p, col, a)
                    r.set(x - hw, -H * 0.8f, x + hw, low); c.drawOval(r, p)
                }
            } else {
                if (lk.mark != 0) { fill(p, lk.mark, a); repeat(3) { r.set(0f, 0f, L * (0.14f + rr.nextFloat() * 0.14f), H * (0.35f + rr.nextFloat() * 0.3f)); r.offset(pedX + rr.nextFloat() * (nose - pedX - r.width()), -H * 0.6f + rr.nextFloat() * H * 0.3f); c.drawOval(r, p) } }
                if (lk.mark2 != 0 && sp.pattern != Pattern.KOHAKU) { fill(p, lk.mark2, a); repeat(4) { c.drawCircle(pedX + rr.nextFloat() * (nose - pedX), (rr.nextFloat() - 0.65f) * H, H * 0.09f, p) } }
            }
            Pattern.OGON -> if (!plain) { fill(p, Color.WHITE, a * 0.3f); r.set(pedX + L * 0.1f, -H * 0.42f, nose - L * 0.1f, -H * 0.18f); c.drawOval(r, p) }
            else -> {}
        }
    }

    /** set by the view each frame (night glow) */
    var pond_night = 0f
}
