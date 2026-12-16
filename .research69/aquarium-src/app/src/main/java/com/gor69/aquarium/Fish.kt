package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()
private const val PIf = PI.toFloat()

/**
 * One fish, seen from above.
 *
 * Movement: each fish picks its own random places to go, sometimes stops and hovers (fanning its
 * side fins), sometimes darts. Swimming is "burst and coast": a few tail kicks, then a glide.
 * Only schooling types (neon tetras, a little guppies) stay together.
 *
 * Body: a chain of points that follows the head (bends in turns) + a travelling wave to the tail.
 * Tail and long fins lag behind with a spring, so they flow. Nothing is allocated per frame.
 */
class Fish(
    var x: Float,
    var y: Float,
    val species: Species,
    /** body length in px */
    val length: Float,
    var look: FishLook,
    seed: Int,
) {
    private val rnd = Random(seed)

    // ---------------------------------------------------------------- movement state
    var heading = rnd.nextFloat() * TAU
    var speed = length * 0.4f
    /** 0 = deep (far from the glass), 1 = near the glass: bigger shadow offset, drawn on top */
    var z = rnd.nextFloat()
    private var zTarget = z
    private var tx = x
    private var ty = y
    private var mode = CRUISE
    private var modeTimer = rnd.nextFloat() * 3f
    private var thrust = 0.5f
    private var kickTimer = rnd.nextFloat()
    private var wanderAng = rnd.nextFloat() * TAU
    private val pace = 0.75f + rnd.nextFloat() * 0.5f

    // ---------------------------------------------------------------- body
    private val n = SEGMENTS
    private val segLen = length / n
    private val sx = FloatArray(n + 1)
    private val sy = FloatArray(n + 1)
    private var phase = rnd.nextFloat() * 10f
    private var finPhase = rnd.nextFloat() * 10f
    private var bodyWave = 0.5f
    private var turnRate = 0f
    // tail spring (flowing fins)
    private var tailOff = 0f
    private var tailVel = 0f
    private var finOpen = 0.6f

    // per-frame outline (reused)
    private val cx = FloatArray(n + 1)
    private val cy = FloatArray(n + 1)
    private val nx = FloatArray(n + 1)
    private val ny = FloatArray(n + 1)
    private val half = FloatArray(n + 1)

    // paths (reused)
    val body = Path()
    val tail = Path()
    private val ridge = Path()
    private val finL = Path()
    private val finR = Path()
    private val pelL = Path()
    private val pelR = Path()
    private val line = Path()

    // pattern (fixed per fish)
    private val spotT = FloatArray(5)
    private val spotS = FloatArray(5)
    private val spotR = FloatArray(5)
    private val spotDark = BooleanArray(5)
    private var spots = 0

    init {
        for (i in 0..n) {
            sx[i] = x - cos(heading) * segLen * i
            sy[i] = y - sin(heading) * segLen * i
        }
        spots = when (species.pattern) {
            Pattern.KOI -> 2 + rnd.nextInt(3)
            Pattern.SPECKLE -> 5
            else -> if (species == Species.GOLDFISH && rnd.nextFloat() < 0.35f) 3 else 0
        }
        for (i in 0 until spots) {
            spotT[i] = 0.12f + rnd.nextFloat() * 0.68f
            spotS[i] = (rnd.nextFloat() - 0.5f) * 1.2f
            spotR[i] = if (species.pattern == Pattern.SPECKLE) 0.25f + rnd.nextFloat() * 0.2f else 0.55f + rnd.nextFloat() * 0.6f
            spotDark[i] = species.pattern == Pattern.KOI && look.mark2 != 0 && rnd.nextFloat() < 0.3f
        }
    }

    fun recolor(l: FishLook): Fish {
        look = l
        return this
    }

    // ================================================================ behaviour

    private fun newTarget(w: Float, h: Float) {
        val m = length * 1.2f
        tx = m + rnd.nextFloat() * max(1f, w - 2 * m)
        ty = m + rnd.nextFloat() * max(1f, h - 2 * m)
    }

    fun update(dt: Float, w: Float, h: Float, fish: List<Fish>) {
        // ---- what to do next ----
        modeTimer -= dt
        if (modeTimer <= 0f) {
            val r = rnd.nextFloat()
            when {
                mode != HOVER && r < species.calm * 0.35f -> { mode = HOVER; modeTimer = 1.5f + rnd.nextFloat() * 4f }
                r < 0.07f -> { mode = DART; modeTimer = 0.35f + rnd.nextFloat() * 0.5f; newTarget(w, h) }
                else -> { mode = CRUISE; modeTimer = 3f + rnd.nextFloat() * 7f; newTarget(w, h) }
            }
            if (rnd.nextFloat() < 0.3f) zTarget = rnd.nextFloat()
        }
        if (mode == CRUISE && hypot(tx - x, ty - y) < length * 1.2f) {
            if (rnd.nextFloat() < species.calm * 0.5f) { mode = HOVER; modeTimer = 1f + rnd.nextFloat() * 3f } else newTarget(w, h)
        }
        z += (zTarget - z) * min(1f, 0.25f * dt)

        // ---- thrust: burst and coast ----
        kickTimer -= dt
        if (kickTimer <= 0f) {
            if (thrust < 0.3f) {
                thrust = 0.45f + 0.4f * rnd.nextFloat()
                kickTimer = 0.5f + rnd.nextFloat() * 1.4f
            } else {
                thrust = if (rnd.nextFloat() < 0.5f) 0.06f else 0.22f
                kickTimer = 0.4f + rnd.nextFloat() * 1.3f
            }
        }
        val push = when (mode) {
            HOVER -> 0.05f
            DART -> 1f
            else -> thrust
        }
        val targetSpeed = length * species.speed * pace * when (mode) {
            HOVER -> 0.08f
            DART -> 3.2f
            else -> 0.25f + 1.5f * push
        }
        val k = if (targetSpeed > speed) 2.5f else 0.8f
        speed += (targetSpeed - speed) * min(1f, k * dt)

        // ---- where to steer ----
        wanderAng += (rnd.nextFloat() - 0.5f) * 3f * dt
        var dx = 0f
        var dy = 0f
        if (mode != HOVER) {
            val d = max(1f, hypot(tx - x, ty - y))
            dx += (tx - x) / d
            dy += (ty - y) / d
        }
        dx += cos(wanderAng) * 0.45f
        dy += sin(wanderAng) * 0.45f

        var sepX = 0f; var sepY = 0f; var aliX = 0f; var aliY = 0f; var cohX = 0f; var cohY = 0f; var c = 0
        val view = length * 4f
        for (o in fish) {
            if (o === this) continue
            val ox = o.x - x
            val oy = o.y - y
            val d = hypot(ox, oy)
            if (d < 0.01f) continue
            // keep a little space (more when at the same depth)
            val near = (length + o.length) * 0.55f * (1.2f - 0.6f * abs(z - o.z))
            if (d < near) {
                val s = (near - d) / near
                sepX -= ox / d * s
                sepY -= oy / d * s
            }
            if (species.school > 0f && o.species == species && d < view) {
                c++
                aliX += cos(o.heading); aliY += sin(o.heading)
                cohX += ox; cohY += oy
            }
        }
        if (c > 0) {
            val s = species.school
            dx += (aliX / c * 0.6f + cohX / c / view * 0.8f) * s
            dy += (aliY / c * 0.6f + cohY / c / view * 0.8f) * s
        }
        dx += sepX * 1.8f
        dy += sepY * 1.8f

        val m = length * 1.3f
        if (x < m) dx += (m - x) / m * 3f
        if (x > w - m) dx -= (x - (w - m)) / m * 3f
        if (y < m) dy += (m - y) / m * 3f
        if (y > h - m) dy -= (y - (h - m)) / m * 3f

        // ---- turn (limited so it stays smooth) ----
        var turn = 0f
        if (dx != 0f || dy != 0f) {
            var diff = atan2(dy, dx) - heading
            while (diff > PIf) diff -= TAU
            while (diff < -PIf) diff += TAU
            val maxTurn = when (mode) {
                HOVER -> 0.7f
                DART -> 4.5f
                else -> 1.1f + 2f * push
            } * dt
            turn = diff.coerceIn(-maxTurn, maxTurn)
            heading += turn
        }
        turnRate += (turn / max(dt, 0.001f) - turnRate) * min(1f, 6f * dt)
        speed *= 1f - min(0.4f, abs(turn) * 0.5f)

        // ---- move: head first, body follows ----
        x += cos(heading) * speed * dt
        y += sin(heading) * speed * dt
        x = x.coerceIn(-length, w + length)
        y = y.coerceIn(-length, h + length)
        sx[0] = x; sy[0] = y
        // body follows the head, but each joint can only bend so far (no curling into a U)
        var pdx = -cos(heading)
        var pdy = -sin(heading)
        for (i in 1..n) {
            var vx = sx[i] - sx[i - 1]
            var vy = sy[i] - sy[i - 1]
            val d = max(0.001f, hypot(vx, vy))
            vx /= d; vy /= d
            val cross = pdx * vy - pdy * vx
            val dot = pdx * vx + pdy * vy
            val ang = atan2(cross, dot)
            if (abs(ang) > MAX_BEND) {
                val a = if (ang > 0) MAX_BEND else -MAX_BEND
                val ca = cos(a); val sa = sin(a)
                vx = pdx * ca - pdy * sa
                vy = pdx * sa + pdy * ca
            }
            sx[i] = sx[i - 1] + vx * segLen
            sy[i] = sy[i - 1] + vy * segLen
            pdx = vx; pdy = vy
        }

        // ---- tail beat, side fins, flowing fins ----
        val freq = (1.0f + 3.4f * push + 0.6f * speed / length) * (1.2f - 0.25f * (length / (length + 60f)))
        phase += dt * freq * TAU
        bodyWave = 0.12f + 0.9f * push + min(0.6f, abs(turnRate) * 0.12f)
        // side fins: paddle when slow, fold back when fast
        val slow = 1f - min(1f, speed / (length * 1.2f))
        finPhase += dt * (1.2f + 2.4f * slow) * TAU
        finOpen += ((0.25f + 0.95f * slow) - finOpen) * min(1f, 3f * dt)
        // tail spring: follows the beat and swings out in turns
        val flick = sin(phase - 5.6f) * 0.5f * bodyWave.coerceIn(0.15f, 1f) - turnRate * 0.08f
        val stiff = if (species.tail == Tail.VEIL || species.tail == Tail.TWIN) 55f else 120f
        tailVel += ((flick - tailOff) * stiff - tailVel * 9f) * dt
        tailOff += tailVel * dt
    }

    // ================================================================ shapes

    private fun widthAt(t: Float): Float {
        val p = species.widePos
        return if (t < p) 0.5f + 0.5f * sin(t / p * PIf / 2) else 1f - ((t - p) / (1 - p)).pow(1.4f) * 0.84f
    }

    /** Works out the outline for this frame (call once before drawing). */
    fun shape() {
        val amp = length * 0.08f * bodyWave.coerceIn(0.1f, 1.2f)
        for (i in 0..n) {
            val t = i / n.toFloat()
            val a = if (i == 0) 0 else i - 1
            val b = if (i == 0) 1 else i
            var dx = sx[a] - sx[b]
            var dy = sy[a] - sy[b]
            val d = max(0.001f, hypot(dx, dy))
            dx /= d; dy /= d
            nx[i] = -dy; ny[i] = dx
            val wave = amp * t.pow(1.6f) * sin(phase - t * 5.2f)
            cx[i] = sx[i] + nx[i] * wave
            cy[i] = sy[i] + ny[i] * wave
            half[i] = length * species.width * widthAt(t)
        }
        outline(body, 1f)
        outline(ridge, 0.36f)
        buildTail()
        buildFin(finL, species.widePos * 0.65f, 1f, species.pectoral, 0f)
        buildFin(finR, species.widePos * 0.65f, -1f, species.pectoral, PIf)
        if (species.pelvic > 0f) {
            val ribbon = species.pelvic > 0.2f
            buildFin(pelL, 0.5f, 1f, species.pelvic, 0.8f, ribbon)
            buildFin(pelR, 0.5f, -1f, species.pelvic, 0.8f + PIf, ribbon)
        }
    }

    private fun outline(p: Path, scale: Float) {
        p.rewind()
        val hx = cx[0] + (cx[0] - cx[1]) * 0.42f
        val hy = cy[0] + (cy[0] - cy[1]) * 0.42f
        fun lx(i: Int) = cx[i] + nx[i] * half[i] * scale
        fun ly(i: Int) = cy[i] + ny[i] * half[i] * scale
        fun rx(i: Int) = cx[i] - nx[i] * half[i] * scale
        fun ry(i: Int) = cy[i] - ny[i] * half[i] * scale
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

    private val ex = FloatArray(11)
    private val ey = FloatArray(11)

    private fun buildTail() {
        tail.rewind()
        var dx = cx[n] - cx[n - 1]
        var dy = cy[n] - cy[n - 1]
        val d = max(0.001f, hypot(dx, dy))
        dx /= d; dy /= d
        val base = atan2(dy, dx) + tailOff
        val fork: Float
        val round: Float
        val ripple: Float
        when (species.tail) {
            Tail.FORK -> { fork = 0.5f; round = 0.08f; ripple = 0.03f }
            Tail.FAN -> { fork = 0f; round = 0.3f; ripple = 0.05f }
            Tail.VEIL -> { fork = 0.06f; round = 0.18f; ripple = 0.12f }
            Tail.TWIN -> { fork = 0.38f; round = 0.05f; ripple = 0.09f }
        }
        val len = length * species.tailLen
        val spread = species.tailSpread * (0.85f + 0.15f * finOpen)
        val rootX = cx[n]
        val rootY = cy[n]
        val m = ex.size - 1
        for (i in 0..m) {
            val u = i / (m / 2f) - 1f // -1..1
            val au = abs(u)
            val r = len * (1f - fork * (1f - au).pow(1.5f)) * (1f - round * u * u)
            // outer parts flow behind more (cloth-like) and ripple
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

    /** side fin: teardrop from the body edge; [side] 1 = left, -1 = right */
    private fun buildFin(p: Path, t: Float, side: Float, size: Float, phaseOff: Float, ribbon: Boolean = false) {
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
        // backwards along the body
        val backX = -(ny[i])
        val backY = nx[i]
        val paddle = sin(finPhase + phaseOff) * 0.35f * finOpen
        val open = if (ribbon) 0.25f + 0.2f * finOpen else finOpen * 1.05f + paddle
        val ca = cos(open); val sa = sin(open)
        // rotate "back" toward the outside by `open`
        var dx = backX * ca + ox * sa
        var dy = backY * ca + oy * sa
        if (ribbon) {
            // long trailing ribbon (betta): bends with the tail swing
            val b = tailOff * side * 0.6f
            val cb = cos(b); val sb = sin(b)
            val rx = dx * cb - dy * sb
            dy = dx * sb + dy * cb
            dx = rx
        }
        val len = length * size
        val wid = len * (if (ribbon) 0.28f else 0.45f)
        val tipX = rootX + dx * len
        val tipY = rootY + dy * len
        // perpendicular to the fin
        val px = -dy
        val py = dx
        p.moveTo(rootX - backX * wid * 0.3f, rootY - backY * wid * 0.3f)
        p.quadTo(rootX + dx * len * 0.5f + px * wid, rootY + dy * len * 0.5f + py * wid, tipX, tipY)
        p.quadTo(rootX + dx * len * 0.45f - px * wid * 0.35f, rootY + dy * len * 0.45f - py * wid * 0.35f, rootX + backX * wid * 0.4f, rootY + backY * wid * 0.4f)
        p.close()
    }

    // ================================================================ drawing

    private fun pointX(t: Float, side: Float): Float {
        val fi = (t * n).coerceIn(0f, n - 0.001f); val i = fi.toInt(); val f = fi - i
        val hw = half[i] + (half[i + 1] - half[i]) * f
        return cx[i] + (cx[i + 1] - cx[i]) * f + nx[i] * hw * side
    }

    private fun pointY(t: Float, side: Float): Float {
        val fi = (t * n).coerceIn(0f, n - 0.001f); val i = fi.toInt(); val f = fi - i
        val hw = half[i] + (half[i + 1] - half[i]) * f
        return cy[i] + (cy[i + 1] - cy[i]) * f + ny[i] * hw * side
    }

    private fun halfAt(t: Float): Float {
        val fi = (t * n).coerceIn(0f, n - 0.001f); val i = fi.toInt(); val f = fi - i
        return half[i] + (half[i + 1] - half[i]) * f
    }

    /** Draws the fish (after [shape]). [p] fill paint, [s] stroke paint. */
    fun draw(c: Canvas, p: Paint, s: Paint, density: Float) {
        val lk = look
        // fins and tail under the body
        p.color = lk.tail
        p.alpha = 215
        c.drawPath(tail, p)
        p.color = lk.fin
        p.alpha = 200
        if (species.pelvic > 0f) {
            c.drawPath(pelL, p)
            c.drawPath(pelR, p)
        }
        c.drawPath(finL, p)
        c.drawPath(finR, p)
        // fin rays on the tail (fine detail)
        s.color = Palettes.mix(lk.tail, Color.BLACK, 0.25f)
        s.alpha = 70
        s.strokeWidth = max(0.6f, density * 0.6f)
        val m = ex.size - 1
        val rx = cx[n]
        val ry = cy[n]
        var i = 1
        while (i < m) {
            c.drawLine(rx, ry, rx + (ex[i] - rx) * 0.92f, ry + (ey[i] - ry) * 0.92f, s)
            i += 2
        }

        // body
        p.color = lk.body
        p.alpha = 255
        c.drawPath(body, p)

        // pattern, kept inside the body
        if (spots > 0 || species.pattern == Pattern.BANDS || species.pattern == Pattern.NEON) {
            c.save()
            c.clipPath(body)
            drawPattern(c, p, s, density)
            c.restore()
        }

        // shading: darker back ridge, light sheen on the front
        p.color = Palettes.mix(lk.body, Color.BLACK, 0.35f)
        p.alpha = 95
        c.drawPath(ridge, p)
        p.color = Color.WHITE
        p.alpha = 34
        c.drawCircle(pointX(0.22f, 0.3f), pointY(0.22f, 0.3f), halfAt(0.22f) * 0.4f, p)
        p.alpha = 18
        c.drawCircle(pointX(0.4f, 0.35f), pointY(0.4f, 0.35f), halfAt(0.4f) * 0.3f, p)

        // eyes
        val er = max(1.3f * density, length * 0.028f)
        for (side in EYE_SIDES) {
            val ex0 = pointX(0.09f, side)
            val ey0 = pointY(0.09f, side)
            p.color = 0xFF121416.toInt()
            p.alpha = 255
            c.drawCircle(ex0, ey0, er, p)
            p.color = Color.WHITE
            p.alpha = 200
            c.drawCircle(ex0 - er * 0.3f, ey0 - er * 0.3f, er * 0.35f, p)
        }

        // barbels (whiskers), swaying
        if (species.barbels > 0f) {
            s.color = Palettes.mix(lk.body, Color.BLACK, 0.3f)
            s.alpha = 200
            s.strokeWidth = max(0.8f, density * 0.9f)
            val hx = cx[0] + (cx[0] - cx[1]) * 0.35f
            val hy = cy[0] + (cy[0] - cy[1]) * 0.35f
            val fx = (cx[0] - cx[1]) / segLen
            val fy = (cy[0] - cy[1]) / segLen
            val bl = length * species.barbels
            for (side in BARBEL_SIDES) {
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

    private fun drawPattern(c: Canvas, p: Paint, s: Paint, density: Float) {
        val lk = look
        when (species.pattern) {
            Pattern.BANDS -> {
                for (k in 0..2) {
                    val t = BAND_T[k]
                    val w = length * (if (k == 2) 0.05f else 0.075f)
                    val x0 = pointX(t, 1.3f)
                    val y0 = pointY(t, 1.3f)
                    val x1 = pointX(t, -1.3f)
                    val y1 = pointY(t, -1.3f)
                    s.color = lk.mark2
                    s.alpha = 255
                    s.strokeWidth = w + max(1.5f, density * 1.6f)
                    c.drawLine(x0, y0, x1, y1, s)
                    s.color = lk.mark
                    s.strokeWidth = w
                    c.drawLine(x0, y0, x1, y1, s)
                }
            }
            Pattern.NEON -> {
                // red back half, glowing line along the back
                s.color = lk.mark2
                s.alpha = 230
                s.strokeWidth = halfAt(0.6f) * 2.2f
                spine(0.55f, 1f)
                c.drawPath(line, s)
                s.color = lk.mark
                s.alpha = 255
                s.strokeWidth = halfAt(0.3f) * 0.55f
                spine(0.1f, 0.72f)
                c.drawPath(line, s)
            }
            else -> {
                for (k in 0 until spots) {
                    val t = spotT[k]
                    p.color = if (spotDark[k]) lk.mark2 else lk.mark
                    p.alpha = if (species.pattern == Pattern.SPECKLE) 170 else 255
                    c.drawCircle(pointX(t, spotS[k]), pointY(t, spotS[k]), halfAt(t) * spotR[k], p)
                }
            }
        }
    }

    private fun spine(t0: Float, t1: Float) {
        line.rewind()
        var t = t0
        line.moveTo(pointX(t, 0f), pointY(t, 0f))
        while (t < t1) {
            t = min(t1, t + 0.08f)
            line.lineTo(pointX(t, 0f), pointY(t, 0f))
        }
    }

    companion object {
        const val SEGMENTS = 10
        private const val CRUISE = 0
        private const val HOVER = 1
        private const val DART = 2
        /** max bend per body joint (radians) */
        private const val MAX_BEND = 0.2f
        private val EYE_SIDES = floatArrayOf(0.78f, -0.78f)
        private val BARBEL_SIDES = floatArrayOf(1f, -1f)
        private val BAND_T = floatArrayOf(0.2f, 0.47f, 0.76f)
    }
}
