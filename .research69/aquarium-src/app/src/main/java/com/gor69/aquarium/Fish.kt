package com.gor69.aquarium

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

/**
 * One fish. Movement is "burst and coast" like real small fish: a few tail kicks, then a glide.
 * The body is a chain of points that follows the head (so it bends naturally in turns),
 * plus a travelling wave toward the tail whose strength follows how hard the fish is pushing.
 * Nothing is allocated per frame.
 */
class Fish(
    var x: Float,
    var y: Float,
    /** body length in px */
    val length: Float,
    var color: Int,
    seed: Int,
) {
    private val rnd = Random(seed)

    // movement
    var heading = rnd.nextFloat() * 2f * PI.toFloat()
    var speed = length * 0.6f
    private var wander = heading
    private var thrust = 0.6f // 0 = gliding, 1 = full kick
    private var kickTimer = rnd.nextFloat() * 2f
    private var cruise = 0.5f + rnd.nextFloat() * 0.5f // personal pace

    // body
    private val n = SEGMENTS
    private val segLen = length / n
    val sx = FloatArray(n + 1)
    val sy = FloatArray(n + 1)
    private var phase = rnd.nextFloat() * 10f
    private val lx = FloatArray(n + 1)
    private val ly = FloatArray(n + 1)
    private val rx = FloatArray(n + 1)
    private val ry = FloatArray(n + 1)
    val path = Path()
    val tailPath = Path()

    init {
        for (i in 0..n) {
            sx[i] = x - cos(heading) * segLen * i
            sy[i] = y - sin(heading) * segLen * i
        }
    }

    /** Steering + movement for [dt] seconds. [fish] = all fish (for schooling). */
    fun update(dt: Float, w: Float, h: Float, fish: List<Fish>) {
        // ---- burst and coast ----
        kickTimer -= dt
        if (kickTimer <= 0f) {
            // either a burst of kicks or a glide; sometimes a quick dart
            val r = rnd.nextFloat()
            if (thrust < 0.3f) {
                thrust = if (r < 0.12f) 1f else 0.45f + 0.35f * cruise
                kickTimer = 0.6f + rnd.nextFloat() * 1.6f
            } else {
                thrust = if (r < 0.5f) 0.05f else 0.25f
                kickTimer = 0.5f + rnd.nextFloat() * 1.4f
            }
        }
        val targetSpeed = length * (0.25f + 1.6f * thrust * (0.6f + 0.4f * cruise))
        // water drag: speeds up quickly when kicking, slows gently when gliding
        val k = if (targetSpeed > speed) 2.2f else 0.7f
        speed += (targetSpeed - speed) * min(1f, k * dt)

        // ---- where it wants to go ----
        wander += (rnd.nextFloat() - 0.5f) * 2.4f * dt
        var dx = cos(wander)
        var dy = sin(wander)

        // schooling (light): stay a bit apart, roughly follow neighbours
        var sepX = 0f; var sepY = 0f; var aliX = 0f; var aliY = 0f; var cohX = 0f; var cohY = 0f; var c = 0
        val view = length * 4f
        for (o in fish) {
            if (o === this) continue
            val ox = o.x - x
            val oy = o.y - y
            val d = hypot(ox, oy)
            if (d < view && d > 0.01f) {
                c++
                aliX += cos(o.heading); aliY += sin(o.heading)
                cohX += ox; cohY += oy
                val near = length * 1.2f
                if (d < near) {
                    val s = (near - d) / near
                    sepX -= ox / d * s; sepY -= oy / d * s
                }
            }
        }
        if (c > 0) {
            dx += aliX / c * 0.35f + cohX / c / view * 0.4f + sepX * 1.6f
            dy += aliY / c * 0.35f + cohY / c / view * 0.4f + sepY * 1.6f
        }

        // stay inside the screen: turn away smoothly near the edges
        val m = length * 1.5f
        if (x < m) dx += (m - x) / m * 2.5f
        if (x > w - m) dx -= (x - (w - m)) / m * 2.5f
        if (y < m) dy += (m - y) / m * 2.5f
        if (y > h - m) dy -= (y - (h - m)) / m * 2.5f
        // fish mostly swim level, not straight up or down
        dy *= 0.65f

        // ---- turn, limited so it stays smooth ----
        val want = atan2(dy, dx)
        var diff = want - heading
        while (diff > PI) diff -= (2 * PI).toFloat()
        while (diff < -PI) diff += (2 * PI).toFloat()
        val maxTurn = (1.2f + 2.2f * thrust) * dt
        val turn = diff.coerceIn(-maxTurn, maxTurn)
        heading += turn
        // turning hard costs a bit of speed, and makes the tail work
        speed *= 1f - min(0.5f, abs(turn) * 0.6f)
        wander += (heading - wander) * min(1f, 0.6f * dt)

        // ---- move head, body follows ----
        x += cos(heading) * speed * dt
        y += sin(heading) * speed * dt
        x = x.coerceIn(-length, w + length)
        y = y.coerceIn(-length, h + length)
        sx[0] = x; sy[0] = y
        for (i in 1..n) {
            val vx = sx[i] - sx[i - 1]
            val vy = sy[i] - sy[i - 1]
            val d = max(0.001f, hypot(vx, vy))
            sx[i] = sx[i - 1] + vx / d * segLen
            sy[i] = sy[i - 1] + vy / d * segLen
        }

        // tail beat: faster when pushing harder or swimming faster
        val freq = 1.2f + 3.2f * thrust + 0.8f * speed / length
        phase += dt * freq * 2f * PI.toFloat()
        bodyWave = 0.15f + 0.85f * thrust + abs(turn) * 2f / max(dt, 0.001f) * 0.02f
    }

    private var bodyWave = 0.5f

    /** Builds the body and tail shapes (reused paths). */
    fun buildPaths() {
        val amp = length * 0.085f * bodyWave.coerceIn(0.1f, 1.2f)
        for (i in 0..n) {
            val t = i / n.toFloat()
            // direction of the spine here
            val a = if (i == 0) i else i - 1
            val b = if (i == 0) 1 else i
            var tx = sx[a] - sx[b]
            var ty = sy[a] - sy[b]
            val d = max(0.001f, hypot(tx, ty))
            tx /= d; ty /= d
            val nx = -ty
            val ny = tx
            // travelling wave, stronger toward the tail
            val wave = amp * t.pow(1.6f) * sin(phase - t * 5.2f)
            val cx = sx[i] + nx * wave
            val cy = sy[i] + ny * wave
            // body width: rounded head, widest at ~30%, thin at the tail
            val half = length * 0.13f * widthAt(t)
            lx[i] = cx + nx * half; ly[i] = cy + ny * half
            rx[i] = cx - nx * half; ry[i] = cy - ny * half
        }
        path.rewind()
        // nose
        val hx = sx[0] + (sx[0] - sx[1]) * 0.45f
        val hy = sy[0] + (sy[0] - sy[1]) * 0.45f
        path.moveTo(hx, hy)
        path.quadTo(lx[0], ly[0], (lx[0] + lx[1]) / 2, (ly[0] + ly[1]) / 2)
        for (i in 1 until n) path.quadTo(lx[i], ly[i], (lx[i] + lx[i + 1]) / 2, (ly[i] + ly[i + 1]) / 2)
        path.lineTo(lx[n], ly[n])
        path.lineTo(rx[n], ry[n])
        path.lineTo((rx[n - 1] + rx[n]) / 2, (ry[n - 1] + ry[n]) / 2)
        for (i in n - 1 downTo 1) path.quadTo(rx[i], ry[i], (rx[i - 1] + rx[i]) / 2, (ry[i - 1] + ry[i]) / 2)
        path.quadTo(rx[0], ry[0], hx, hy)
        path.close()

        // tail fin: a soft fork that follows the last segment and lags a little
        tailPath.rewind()
        var tx = sx[n] - sx[n - 1]
        var ty = sy[n] - sy[n - 1]
        val d = max(0.001f, hypot(tx, ty))
        tx /= d; ty /= d
        val flick = sin(phase - 5.9f) * 0.45f * bodyWave.coerceIn(0.1f, 1f)
        val c0 = cos(flick); val s0 = sin(flick)
        val fx = tx * c0 - ty * s0
        val fy = tx * s0 + ty * c0
        val nx = -fy; val ny = fx
        val ex = (lx[n] + rx[n]) / 2
        val ey = (ly[n] + ry[n]) / 2
        val fl = length * 0.26f
        val fw = length * 0.17f
        tailPath.moveTo(ex, ey)
        tailPath.quadTo(ex + fx * fl * 0.5f + nx * fw * 0.3f, ey + fy * fl * 0.5f + ny * fw * 0.3f, ex + fx * fl + nx * fw, ey + fy * fl + ny * fw)
        tailPath.quadTo(ex + fx * fl * 0.62f, ey + fy * fl * 0.62f, ex + fx * fl - nx * fw, ey + fy * fl - ny * fw)
        tailPath.quadTo(ex + fx * fl * 0.5f - nx * fw * 0.3f, ey + fy * fl * 0.5f - ny * fw * 0.3f, ex, ey)
        tailPath.close()
    }

    fun recolor(c: Int): Fish {
        color = c
        return this
    }

    private fun widthAt(t: Float): Float = when {
        t < 0.3f -> 0.55f + 0.45f * sin(t / 0.3f * (PI / 2).toFloat())
        else -> 1f - ((t - 0.3f) / 0.7f).pow(1.3f) * 0.86f
    }

    companion object {
        const val SEGMENTS = 9
    }
}
