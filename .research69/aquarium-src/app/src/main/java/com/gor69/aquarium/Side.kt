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
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PIf = PI.toFloat()
private const val DEG = (180.0 / PI).toFloat()

/** one fish in the side view: where it is and how it moves (its type and colors come from [f]) */
class SideFish(val f: Fish) {
    private val r = Random(f.seed xor 0x51de)
    var x = 0f
    var y = 0f
    /** 0 = front glass, 1 = back of the tank */
    var z = r.nextFloat()
    private var zGoal = z
    var vx = 0f
    var vy = 0f
    var tx = 0f
    var ty = 0f
    /** +1 faces right, -1 faces left */
    var dir = if (r.nextBoolean()) 1f else -1f
    /** current facing, turns smoothly between -1 and 1 */
    var turn = dir
    var pitch = 0f
    var mode = 0
    var timer = r.nextFloat() * 3f
    var phase = r.nextFloat() * 10f
    var placed = false
    var food = -1
    var gulped = false
    val pace = 0.8f + r.nextFloat() * 0.4f
    val curious = r.nextFloat() < 0.55f
    fun rnd() = r.nextFloat()

    companion object {
        const val CRUISE = 0
        const val HOVER = 1
        const val DART = 2
        const val SURFACE = 3
        const val EAT = 4
        const val REST = 5
        const val FOLLOW = 6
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

    private fun bottomDweller(f: Fish) = f.species.kind.crawls || f.species.group == "Bottom" && f.species.kind != Kind.JELLY ||
        f.species.kind == Kind.SHRIMP

    private fun newTarget(sf: SideFish) {
        val f = sf.f
        val m = f.length * 0.7f
        sf.tx = pond.left + m + sf.rnd() * max(1f, pond.width - 2 * m)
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
        val r = sf.rnd()
        sf.gulped = false
        sf.food = -1
        when {
            f.species.kind == Kind.FISH && st.surface && r < 0.1f -> { sf.mode = SideFish.SURFACE; sf.timer = 5f; sf.tx = sf.x + (sf.rnd() - 0.5f) * f.length * 3f; sf.ty = surface + f.length * 0.15f }
            st.rest && r < 0.22f + f.species.calm * 0.15f -> { sf.mode = SideFish.REST; sf.timer = 3f + sf.rnd() * 6f; sf.tx = sf.x + (sf.rnd() - 0.5f) * f.length * 2f; sf.ty = floor - f.length * 0.35f }
            r < 0.3f + f.species.calm * 0.3f -> { sf.mode = SideFish.HOVER; sf.timer = 1.5f + sf.rnd() * 3f }
            f.species.kind == Kind.FISH && r < 0.36f + f.species.calm * 0.3f -> { sf.mode = SideFish.DART; sf.timer = 0.5f + sf.rnd() * 0.5f; newTarget(sf) }
            else -> { sf.mode = SideFish.CRUISE; sf.timer = 4f + sf.rnd() * 7f; newTarget(sf) }
        }
    }

    fun update(dt: Float) {
        time += dt
        sync()
        stack()
        val st = pond.settings
        val top = surface
        for (sf in fish) {
            val f = sf.f
            val L = f.length
            if (!sf.placed) {
                sf.placed = true
                sf.x = pond.left + L + sf.rnd() * max(1f, pond.width - 2 * L)
                sf.y = if (bottomDweller(f)) ground(sf.x) - L * 0.2f else top + L + sf.rnd() * max(1f, floor - top - 2 * L)
                newTarget(sf)
            }
            sf.timer -= dt
            if (sf.timer <= 0f) choose(sf)
            // food sinking nearby: go and eat it
            if (sf.food < 0 && f.species.kind == Kind.FISH) {
                val k = nearestFood(sf.x, sf.y, L * 8f)
                if (k >= 0 && sf.rnd() < 2.5f * dt) { sf.food = k; sf.mode = SideFish.EAT; sf.timer = 6f }
            }
            if (sf.mode == SideFish.EAT) {
                if (!fdOn.getOrElse(sf.food) { false }) { sf.food = -1; sf.timer = 0f } else {
                    sf.tx = fdX[sf.food]; sf.ty = fdY[sf.food]
                    if (hypot(sf.tx - sf.x, sf.ty - sf.y) < L * 0.35f) { fdOn[sf.food] = false; sf.food = -1; sf.timer = 0.5f }
                }
            }
            // a finger in the water
            if (fingerDown && f.species.kind != Kind.JELLY) {
                val d = hypot(fingerX - sf.x, fingerY - sf.y)
                val style = st.touchStyle
                val comes = style == 2 || (style == 0 && sf.curious)
                if (comes && d < L * (if (style == 2) 12f else 6f)) { sf.tx = fingerX; sf.ty = max(fingerY, top + L * 0.3f); sf.mode = SideFish.FOLLOW; sf.timer = 0.6f }
                else if (!comes && d < L * (if (style == 1) 4f else 2.5f) && sf.mode != SideFish.DART) scare(sf, fingerX, fingerY)
            }
            if (sf.mode == SideFish.SURFACE && !sf.gulped && sf.y < top + L * 0.35f) {
                sf.gulped = true
                ripple(sf.x + sf.turn * L * 0.4f, L * 0.8f)
                bubble(sf.x + sf.turn * L * 0.45f, top + L * 0.25f, true)
                sf.timer = min(sf.timer, 0.6f)
                sf.ty = top + L * (1f + sf.rnd() * 2f)
            }
            if (sf.mode == SideFish.CRUISE && hypot(sf.tx - sf.x, sf.ty - sf.y) < L * 0.8f) newTarget(sf)

            // ---- move toward the target (eased), with a little wander
            val calmGoal = when (sf.mode) { SideFish.HOVER -> 0.08f; SideFish.REST -> 0.15f; SideFish.DART -> 2.2f; SideFish.FOLLOW, SideFish.EAT -> 0.9f; SideFish.SURFACE -> 0.7f; else -> 0.5f }
            val maxSp = L * f.species.speed * sf.pace * (0.3f + calmGoal)
            var ax = sf.tx - sf.x
            var ay = sf.ty - sf.y
            val d = max(1f, hypot(ax, ay))
            ax = ax / d * maxSp
            ay = ay / d * maxSp * (if (f.species.kind.crawls) 0f else 0.7f)
            if (sf.mode == SideFish.HOVER) { ax = 0f; ay = sin(time + sf.phase) * L * 0.05f }
            val k = if (sf.mode == SideFish.DART) 3f else 1.2f
            sf.vx += (ax - sf.vx) * min(1f, k * dt)
            sf.vy += (ay - sf.vy) * min(1f, k * dt)
            when (f.species.kind) {
                Kind.JELLY -> { sf.vy = -L * 0.25f * max(0f, sin(f.phase)) + L * 0.06f; sf.vx *= 0.4f }
                Kind.SEAHORSE -> { sf.vx *= 0.5f; sf.vy = sin(time * 0.5f + sf.phase) * L * 0.08f }
                else -> {}
            }
            sf.x += sf.vx * dt
            sf.y += sf.vy * dt
            // keep in the water / on the ground
            sf.x = sf.x.coerceIn(pond.left + L * 0.3f, pond.right - L * 0.3f)
            val g = ground(sf.x)
            sf.y = if (f.species.kind.crawls) g - L * (if (f.species.kind == Kind.CRAB) 0.18f else 0.08f)
            else sf.y.coerceIn(top + L * 0.18f, g - L * 0.15f)
            // facing and tilt
            if (abs(sf.vx) > L * 0.05f && f.species.kind != Kind.JELLY) sf.dir = sign(sf.vx)
            if (f.species.kind == Kind.CRAB) sf.dir = 1f // crabs walk sideways: always shown from the side
            sf.turn += (sf.dir - sf.turn) * min(1f, 4f * dt)
            val wantPitch = if (f.species.kind.crawls || f.species.kind == Kind.JELLY || f.species.kind == Kind.SEAHORSE) 0f
            else atan2(sf.vy, abs(sf.vx) + L * 0.2f).coerceIn(-0.5f, 0.5f)
            sf.pitch += (wantPitch - sf.pitch) * min(1f, 3f * dt)
            sf.phase += dt * (1.2f + 3f * min(1f, hypot(sf.vx, sf.vy) / max(1f, L))) * 2f * PIf
            if (sf.rnd() < 0.05f * dt) sfDepth(sf)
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

    private fun sfDepth(sf: SideFish) { sf.z = (sf.z + (sf.rnd() - 0.5f) * 0.4f).coerceIn(0f, 1f) }

    private fun scare(sf: SideFish, px: Float, py: Float) {
        val a = atan2(sf.y - py, sf.x - px)
        sf.mode = SideFish.DART
        sf.timer = 0.6f + sf.rnd() * 0.4f
        sf.tx = sf.x + cos(a) * sf.f.length * 4f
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

    private fun ripple(x: Float, size: Float) {
        if (!pond.settings.ripples) return
        for (i in rpOn.indices) if (!rpOn[i]) { rpOn[i] = true; rpX[i] = x; rpAge[i] = 0f; rpMax[i] = size; return }
    }

    /** the water surface height at x (ripples make small waves) */
    private fun waveAt(x: Float): Float {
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
            if (rayShader == null || rayKey != top + pond.bottom + st.waterColor + st.tankTint) {
                rayKey = top + pond.bottom + st.waterColor + st.tankTint
                val a = st.tankTint * 7
                rayShader = LinearGradient(0f, top, 0f, pond.bottom,
                    (st.waterColor and 0x00FFFFFF) or ((a * 0.6f).toInt() shl 24), (st.waterColor and 0x00FFFFFF) or (a shl 24), Shader.TileMode.CLAMP)
            }
            p.shader = rayShader
            c.drawRect(pond.left, top, pond.right, pond.bottom, p)
            p.shader = null
        }
        if (st.caustics > 0 && !pond.art) {
            // soft light rays coming down from the surface
            p.color = Color.WHITE
            for (k in 0 until 6) {
                val x0 = pond.left + pond.width * ((k * 0.19f + time * 0.008f * (if (k % 2 == 0) 1f else -0.7f)) % 1f + 1f) % 1f
                val w = pond.width * (0.05f + 0.03f * sin(time * 0.3f + k))
                p.alpha = (st.caustics * (2.2f + 1.8f * sin(time * 0.5f + k * 1.7f))).toInt().coerceIn(0, 40)
                path.rewind()
                path.moveTo(x0, top); path.lineTo(x0 + w, top)
                path.lineTo(x0 + w * 2.2f + pond.height * 0.15f, pond.bottom); path.lineTo(x0 + pond.height * 0.15f, pond.bottom)
                path.close()
                c.drawPath(path, p)
            }
            p.alpha = 255
        }
        // stems and reeds grow from the bottom (behind the fish)
        for (pl in pond.plantList()) stem(c, pl)
        // floor things, stacked, with moving light on them
        val list = pond.decorList()
        val n = min(list.size, dx.size)
        if (n > 0) {
            val light = st.caustics > 0 && !pond.art
            if (light) c.saveLayer(pond.left - pond.slack, top, pond.right + pond.slack, pond.bottom + pond.slack, null)
            for (i in 0 until n) list[i].drawAt(c, pond, dx[i], dy[i])
            if (light) { pond.light(c, pond.left - pond.slack, top, pond.right + pond.slack, pond.bottom + pond.slack, st.caustics * 9); c.restore() }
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
        order.clear()
        order.addAll(fish)
        order.sortByDescending { it.z } // far ones first
    }

    fun drawFish(c: Canvas) {
        val st = pond.settings
        val aa = !pond.art
        p.isAntiAlias = aa; s.isAntiAlias = aa
        for (sf in order) {
            val f = sf.f
            val k = 1f - 0.32f * sf.z
            val am = (1f - 0.35f * sf.z) * st.fishOpacity * (if (f.species.special == Special.GHOST) 0.5f + 0.3f * sin(time * 0.35f + f.seed % 7) else 1f)
            c.save()
            c.translate(sf.x, sf.y)
            if (f.species.kind != Kind.SEAHORSE) c.rotate(sf.pitch * DEG * sign(sf.turn).let { if (it == 0f) 1f else it })
            c.scale(k * (if (abs(sf.turn) < 0.08f) 0.08f * sign(sf.turn + 0.0001f) else sf.turn), k)
            SideArt.draw(c, p, s, path, rect, f, sf, pond, am)
            c.restore()
        }
    }

    /** the surface line with its waves, and everything floating on it (in front of the fish) */
    fun drawFront(c: Canvas) {
        val top = surface
        val d = pond.density
        s.color = Color.WHITE
        s.alpha = 110
        s.strokeWidth = if (pond.art) pond.artPx else max(1f, d * 1.2f)
        path.rewind()
        var x = pond.left
        val step = max(4f, d * 6f)
        path.moveTo(x, top + waveAt(x))
        while (x < pond.right) { x = min(pond.right, x + step); path.lineTo(x, top + waveAt(x)) }
        c.drawPath(path, s)
        s.alpha = 40
        c.save(); c.translate(0f, d * 3f); c.drawPath(path, s); c.restore()
        val po = pond.settings.plantOpacity
        if (po < 0.99f) c.saveLayerAlpha(pond.left - pond.slack, pond.top - pond.slack, pond.right + pond.slack, pond.bottom + pond.slack, (po * 255).toInt())
        val list = pond.plantList()
        for (pl in list) floatPart(c, pl)
        if (po < 0.99f) c.restore()
    }

    /** where a plant is in the tank: x along it, z = how far back (from the top view's y) */
    private fun plantX(pl: Plant) = pl.x
    private fun plantK(pl: Plant) = 1f - 0.3f * ((pl.y - pond.top) / max(1f, pond.height)).coerceIn(0f, 1f)

    private fun green(pl: Plant) = Plant.GREENS[(pl.seed and 0x7fffffff) % Plant.GREENS.size]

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
            PlantType.LILY, PlantType.CLOVER -> {
                s.color = Palettes.mix(green(pl), Color.BLACK, 0.25f); s.alpha = 200
                s.strokeWidth = max(1f, d * 1.2f * k)
                path.rewind(); path.moveTo(x + sway, top); path.quadTo(x - sway * 2f, (top + g) / 2f, x + r * 0.2f, g)
                c.drawPath(path, s)
            }
            PlantType.LOTUS -> {
                s.color = Palettes.mix(green(pl), Color.BLACK, 0.2f); s.alpha = 230
                s.strokeWidth = max(1.2f, d * 1.8f * k)
                path.rewind(); path.moveTo(x, g); path.quadTo(x + sway, (top + g) / 2f, x + sway * 0.5f, top - r * 0.6f)
                c.drawPath(path, s)
                path.rewind(); path.moveTo(x + r * 0.15f, g); path.quadTo(x + r * 0.4f + sway, (top + g) / 2f, x + r * 0.45f + sway, top - r * 1.15f)
                c.drawPath(path, s)
            }
            PlantType.REEDS -> {
                s.strokeWidth = max(1.2f, d * 1.6f * k)
                val rr = Random(pl.seed)
                for (i in 0 until 9) {
                    s.color = Palettes.mix(0xFF4E7A2E.toInt(), 0xFF8DB35A.toInt(), rr.nextFloat()); s.alpha = 235
                    val bx = x + (rr.nextFloat() - 0.5f) * r * 0.8f
                    val h = (g - top) + r * (0.6f + rr.nextFloat() * 1.2f)
                    val bend = (rr.nextFloat() - 0.5f) * r * 0.8f + sin(time * 0.7f + i) * r * 0.12f
                    path.rewind(); path.moveTo(bx, g); path.quadTo(bx + bend * 0.3f, g - h * 0.5f, bx + bend, g - h)
                    c.drawPath(path, s)
                }
            }
            PlantType.LETTUCE, PlantType.DUCKWEED -> {
                // roots hanging in the water
                s.color = 0xFFCFC6A8.toInt(); s.alpha = 120
                s.strokeWidth = max(0.8f, d * 0.6f)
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
            PlantType.LILY -> {
                p.color = Palettes.mix(gcol, Color.BLACK, 0.3f)
                rect.set(x - r, top - r * 0.08f + bob, x + r, top + r * 0.12f + bob); c.drawOval(rect, p)
                p.color = gcol
                rect.set(x - r, top - r * 0.13f + bob, x + r, top + r * 0.05f + bob); c.drawOval(rect, p)
                p.color = Palettes.mix(gcol, Color.WHITE, 0.2f)
                rect.set(x - r * 0.6f, top - r * 0.12f + bob, x + r * 0.5f, top - r * 0.04f + bob); c.drawOval(rect, p)
                outline(c, gcol)
            }
            PlantType.LOTUS -> {
                val lx = x + sin(time * 0.6f + pl.seed % 9) * r * 0.075f
                val ly = top - r * 0.6f
                // a cupped leaf held above the water
                p.color = Palettes.mix(gcol, 0xFF6FA88A.toInt(), 0.45f)
                path.rewind()
                path.moveTo(lx - r, ly - r * 0.12f)
                path.quadTo(lx, ly + r * 0.32f, lx + r, ly - r * 0.12f)
                path.quadTo(lx, ly + r * 0.05f, lx - r, ly - r * 0.12f)
                c.drawPath(path, p)
                outline(c, p.color)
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
                    p.color = Palettes.mix(0xFFB5D98A.toInt(), 0xFF8CBF5A.toInt(), (i + 3) / 6f)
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
            PlantType.REEDS -> {
                // seed heads above the water
                p.color = 0xFF7A5A3A.toInt()
                val rr = Random(pl.seed)
                for (i in 0 until 3) {
                    val bx = x + (rr.nextFloat() - 0.5f) * r * 0.8f
                    rect.set(bx - r * 0.05f, top - r * 1.4f - i * r * 0.2f, bx + r * 0.05f, top - r * 1.0f - i * r * 0.2f); c.drawOval(rect, p)
                }
            }
        }
    }

    private fun outline(c: Canvas, col: Int) {
        val st = pond.settings
        val w = max(st.plantOutline * pond.density, if (pond.art) pond.artPx else 0f)
        if (w <= 0f) return
        s.color = if (st.plantOutlineColor != 0) st.plantOutlineColor else Palettes.mix(col, Color.BLACK, 0.55f)
        s.alpha = 230
        s.strokeWidth = w
        if (!path.isEmpty) c.drawPath(path, s) else c.drawOval(rect, s)
    }
}

/** side-on drawings of every kind of fish and sea life, nose pointing right (+x), centered */
object SideArt {
    private fun fill(p: Paint, col: Int, a: Float) { p.color = col; p.alpha = (Color.alpha(col) * a).toInt().coerceIn(0, 255) }
    private fun line(s: Paint, col: Int, a: Float, w: Float) { s.color = col; s.alpha = (Color.alpha(col) * a).toInt().coerceIn(0, 255); s.strokeWidth = w }

    fun draw(c: Canvas, p: Paint, s: Paint, path: Path, r: RectF, f: Fish, sf: SideFish, pond: Pond, am: Float) {
        val sp = f.species
        val L = f.length
        val lk = f.look
        val d = pond.density
        val st = pond.settings
        val ph = sf.phase
        val ow = if (pond.art) max(st.fishOutline * d, pond.artPx) else st.fishOutline * d
        val oc = if (st.fishOutlineColor != 0) st.fishOutlineColor else Palettes.mix(lk.body, Color.BLACK, 0.65f)
        when (sp.kind) {
            Kind.FISH -> fish(c, p, s, path, r, f, L, lk, d, ph, am, ow, oc, st)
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
                fill(p, lk.mark, am * 0.5f); c.drawCircle(-L * 0.05f, -L * 0.15f, L * 0.05f, p)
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
                for (k in -2..2) c.drawLine(k * L * 0.1f, -L * 0.2f + abs(k) * L * 0.03f, k * L * 0.12f, L * 0.02f, s)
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
            line(s, lk.mark2, am, max(d * 0.8f, L * 0.02f))
            path.rewind(); var a = 0f; var rr = L * 0.19f
            path.moveTo(-L * 0.12f + rr, -L * 0.12f)
            while (rr > L * 0.02f) { a += 0.3f; rr *= 0.955f; path.lineTo(-L * 0.12f + cos(a) * rr, -L * 0.12f + sin(a) * rr) }
            c.drawPath(path, s)
        } else {
            fill(p, lk.body, am)
            r.set(-L * 0.3f, -L * 0.14f, L * 0.3f, L * 0.06f); c.drawOval(r, p)
            fill(p, lk.mark, am * 0.4f); r.set(-L * 0.2f, -L * 0.12f, L * 0.2f, -L * 0.04f); c.drawOval(r, p)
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

    private fun fish(c: Canvas, p: Paint, s: Paint, path: Path, r: RectF, f: Fish, L: Float, lk: FishLook, d: Float, ph: Float, am: Float, ow: Float, oc: Int, st: AquaSettings) {
        val sp = f.species
        val puff = sp.special == Special.PUFF
        val H = L * (if (sp.tall > 0f) sp.tall else (sp.width * 2.1f + 0.06f).coerceIn(0.16f, 0.5f)) * (if (puff) 1.2f else 1f)
        val nose = L * 0.5f
        val tailX = -L * 0.3f
        val wideX = nose - L * (sp.widePos + 0.05f)
        val flap = sin(ph) * 0.35f
        val bodyCol = if (sp.special == Special.RAINBOW) Color.HSVToColor(floatArrayOf((f.time * 25f + (f.seed and 0xFFFF) % 360) % 360f, 0.55f, 0.95f)) else lk.body

        // tail (flaps)
        val tl = L * sp.tailLen.coerceAtLeast(0.15f)
        val ts = tl * (0.5f + sp.tailSpread) * 0.8f
        c.save()
        c.rotate(flap * 18f, tailX, 0f)
        fill(p, lk.tail, am * 0.9f)
        path.rewind()
        when (sp.tail) {
            Tail.FORK -> { path.moveTo(tailX + L * 0.03f, 0f); path.lineTo(tailX - tl, -ts); path.lineTo(tailX - tl * 0.6f, 0f); path.lineTo(tailX - tl, ts); path.close() }
            Tail.FAN, Tail.TWIN -> { path.moveTo(tailX + L * 0.03f, 0f); path.lineTo(tailX - tl, -ts); path.quadTo(tailX - tl * 1.25f, 0f, tailX - tl, ts); path.close() }
            Tail.VEIL -> {
                path.moveTo(tailX + L * 0.03f, -H * 0.08f)
                path.cubicTo(tailX - tl * 0.5f, -ts * 1.1f, tailX - tl * 1.2f, -ts * 0.6f + flap * ts * 0.3f, tailX - tl * 1.3f, ts * 0.3f)
                path.cubicTo(tailX - tl * 0.9f, ts * 0.9f, tailX - tl * 0.4f, ts, tailX + L * 0.03f, H * 0.08f)
                path.close()
            }
            Tail.WHIP -> { line(s, lk.tail, am, max(d, L * 0.012f)); c.drawLine(tailX, 0f, tailX - tl, flap * L * 0.05f, s) }
            Tail.NONE -> {}
        }
        if (!path.isEmpty) c.drawPath(path, p)
        if (ow > 0f && !path.isEmpty) { line(s, oc, am, ow); c.drawPath(path, s) }
        c.restore()

        // fins: back (dorsal), belly (anal, pelvic)
        fill(p, lk.fin, am * 0.88f)
        val dorsalLen = if (sp.dorsal > 0.03f) L * 0.45f else L * 0.22f
        val dh = H * (if (sp.tall > 0.6f) 0.7f else if (sp.ribbons) 0.55f else 0.32f)
        path.rewind()
        path.moveTo(wideX + L * 0.05f, -H * 0.45f)
        path.quadTo(wideX - dorsalLen * 0.3f, -H * 0.5f - dh, wideX - dorsalLen, -H * 0.3f + flap * H * 0.04f)
        path.lineTo(wideX - dorsalLen * 0.9f, -H * 0.2f)
        path.close()
        c.drawPath(path, p)
        path.rewind()
        val ah = H * (if (sp.tall > 0.6f) 0.65f else if (sp.ribbons) 0.5f else 0.22f)
        path.moveTo(tailX + L * 0.2f, H * 0.35f)
        path.quadTo(tailX + L * 0.08f, H * 0.4f + ah, tailX + L * 0.02f, H * 0.15f)
        path.close()
        c.drawPath(path, p)
        if (sp.pelvic > 0f || sp.ribbons) { c.save(); c.rotate(25f + flap * 10f, wideX, H * 0.4f); r.set(wideX - L * 0.12f, H * 0.35f, wideX, H * 0.45f); c.drawOval(r, p); c.restore() }

        // body
        path.rewind()
        path.moveTo(nose, 0f)
        path.cubicTo(nose, -H * 0.38f, wideX + L * 0.12f, -H * 0.5f, wideX, -H * 0.5f)
        path.cubicTo(wideX - L * 0.25f, -H * 0.5f, tailX + L * 0.1f, -H * 0.13f, tailX, -H * 0.1f)
        path.lineTo(tailX, H * 0.1f)
        path.cubicTo(tailX + L * 0.1f, H * 0.13f, wideX - L * 0.25f, H * 0.52f, wideX, H * 0.52f)
        path.cubicTo(wideX + L * 0.12f, H * 0.52f, nose, H * 0.36f, nose, 0f)
        path.close()
        fill(p, bodyCol, am * (if (sp.special == Special.CRYSTAL) 0.5f else 1f))
        c.drawPath(path, p)
        c.save()
        c.clipPath(path)
        // pale belly (fish are darker on top, lighter below)
        fill(p, Palettes.mix(bodyCol, Color.WHITE, 0.3f), am * 0.55f)
        c.drawRect(-L, H * 0.12f, L, H, p)
        fill(p, Palettes.mix(bodyCol, Color.BLACK, 0.3f), am * 0.25f)
        c.drawRect(-L, -H, L, -H * 0.3f, p)
        // pattern
        val rr = Random(f.seed xor 0x5f3759)
        when (sp.pattern) {
            Pattern.BANDS -> { fill(p, lk.mark2, am); for (k in 0..2) { val bx = nose - L * (0.2f + k * 0.25f); c.drawRect(bx - L * 0.05f, -H, bx + L * 0.05f, H, p) }
                fill(p, lk.mark, am); for (k in 0..2) { val bx = nose - L * (0.2f + k * 0.25f); c.drawRect(bx - L * 0.035f, -H, bx + L * 0.035f, H, p) } }
            Pattern.NEON -> { fill(p, lk.mark, am); c.drawRect(tailX, -H * 0.12f, nose - L * 0.15f, H * 0.02f, p); fill(p, lk.mark2, am); c.drawRect(tailX, H * 0.05f, wideX, H, p) }
            Pattern.STRIPES -> { line(s, lk.mark, am, H * 0.07f); for (k in -1..1) c.drawLine(tailX, k * H * 0.22f, nose - L * 0.1f, k * H * 0.22f, s) }
            Pattern.SCALES, Pattern.ASAGI -> { line(s, lk.mark, am * 0.5f, max(d * 0.5f, L * 0.004f)); var x = nose - L * 0.25f; while (x > tailX) { for (k in -2..2) c.drawCircle(x, k * H * 0.18f, H * 0.11f, s); x -= H * 0.16f } }
            Pattern.DOTS, Pattern.SPECKLE -> { fill(p, lk.mark, am); repeat(10) { c.drawCircle(tailX + rr.nextFloat() * (nose - tailX), (rr.nextFloat() - 0.5f) * H, H * 0.06f, p) } }
            Pattern.TANCHO -> { fill(p, lk.mark, am); c.drawCircle(nose - L * 0.18f, -H * 0.35f, H * 0.2f, p) }
            Pattern.KOHAKU, Pattern.SANKE, Pattern.SHOWA, Pattern.CALICO -> {
                if (lk.mark != 0) { fill(p, lk.mark, am); repeat(3) { r.set(0f, 0f, L * (0.15f + rr.nextFloat() * 0.15f), H * (0.3f + rr.nextFloat() * 0.3f)); r.offset(tailX + rr.nextFloat() * (nose - tailX - r.width()), -H * 0.55f + rr.nextFloat() * H * 0.3f); c.drawOval(r, p) } }
                if (lk.mark2 != 0 && sp.pattern != Pattern.KOHAKU) { fill(p, lk.mark2, am); repeat(3) { c.drawCircle(tailX + rr.nextFloat() * (nose - tailX), (rr.nextFloat() - 0.6f) * H, H * 0.1f, p) } }
            }
            Pattern.OGON -> { fill(p, Color.WHITE, am * 0.35f); r.set(tailX + L * 0.1f, -H * 0.4f, nose - L * 0.1f, -H * 0.2f); c.drawOval(r, p) }
            else -> {}
        }
        c.restore()
        if (ow > 0f) { line(s, oc, am, ow); c.drawPath(path, s) }
        // side fin (pectoral), gill, mouth, eye
        fill(p, lk.fin, am * 0.8f)
        c.save(); c.rotate(20f + sin(ph * 0.8f) * 15f, nose - L * 0.25f, H * 0.12f)
        r.set(nose - L * 0.25f - L * 0.13f, H * 0.08f, nose - L * 0.25f, H * 0.18f); c.drawOval(r, p); c.restore()
        if (st.mouth) {
            line(s, Palettes.mix(bodyCol, Color.BLACK, 0.5f), am * 0.4f, max(0.6f, d * 0.6f))
            c.drawArc(nose - L * 0.28f, -H * 0.3f, nose - L * 0.16f, H * 0.3f, -60f, 120f, false, s)
            line(s, 0xFF2A1A1A.toInt(), am * 0.8f, max(0.6f, d * 0.7f))
            c.drawLine(nose - L * 0.02f, H * 0.04f, nose - L * 0.07f, H * (0.04f + 0.04f * (0.5f + 0.5f * sin(f.time * 3f))), s)
        }
        if (sp.barbels > 0f) { line(s, Palettes.mix(lk.body, Color.BLACK, 0.3f), am, max(0.8f, d * 0.8f)); c.drawLine(nose - L * 0.03f, H * 0.08f, nose - L * 0.01f, H * 0.3f + sin(ph) * H * 0.05f, s) }
        if (st.eyes) {
            val er = max(1.2f * d, L * sp.eye * (if (sp.special == Special.BUBBLE_EYE) 1.2f else 1f))
            if (sp.special == Special.BUBBLE_EYE) { fill(p, lk.mark, am * 0.7f); c.drawCircle(nose - L * 0.12f, H * 0.12f, H * 0.3f, p) }
            fill(p, Color.WHITE, am * 0.9f); c.drawCircle(nose - L * 0.12f, -H * 0.1f, er * 1.25f, p)
            fill(p, 0xFF121416.toInt(), am); c.drawCircle(nose - L * 0.115f, -H * 0.1f, er, p)
            fill(p, Color.WHITE, am * 0.8f); c.drawCircle(nose - L * 0.125f, -H * 0.1f - er * 0.35f, er * 0.35f, p)
        }
        if (puff && f.phase > 0f) {
            line(s, Palettes.mix(lk.body, Color.BLACK, 0.4f), am * 0.8f, max(0.8f, d * 0.8f))
            for (k in 0 until 12) { val a = k * PIf / 6f; c.drawLine(wideX + cos(a) * H * 0.48f, sin(a) * H * 0.48f, wideX + cos(a) * H * 0.58f, sin(a) * H * 0.58f, s) }
        }
        if (sp.special == Special.WEN) { fill(p, lk.mark, am); c.drawCircle(nose - L * 0.08f, -H * 0.3f, H * 0.28f, p) }
        if (sp.special == Special.GLOW) { fill(p, lk.mark, am * 0.25f * (0.5f + 0.5f * pond_night)); c.drawCircle(0f, 0f, L * 0.45f, p) }
    }

    /** set by the view each frame (night glow) */
    var pond_night = 0f
}
