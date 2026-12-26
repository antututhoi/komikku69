package com.gor69.aquarium

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Schools of tiny fish. Every fish follows a few simple wishes: stay with the others, swim the same
 * way, don't bump, wander a little, circle softly round the middle of the school, keep off the edges
 * and the big fish. Together that looks like one living cloud. A tap scares them in a wave that runs
 * outward, and a moment later they find each other again.
 *
 * The rules and their strengths are adapted from Nagomi (tiny-fish.ts) by Mayank Kadam.
 * Required Notice: Copyright 2026 Mayank Kadam (https://github.com/msk1039)
 * License: https://polyformproject.org/licenses/noncommercial/1.0.0
 *
 * All in plain number arrays: nothing is allocated per frame.
 */
class Schools(private val pond: Pond) {
    private val rnd = Random(System.nanoTime())
    private var n = 0
    private val x = FloatArray(MAX); private val y = FloatArray(MAX)
    private val vx = FloatArray(MAX); private val vy = FloatArray(MAX)
    private val len = FloatArray(MAX); private val wid = FloatArray(MAX)
    private val tail = FloatArray(MAX); private val ph = FloatArray(MAX)
    private val cruise = FloatArray(MAX)
    private val fleeWait = FloatArray(MAX); private val fleeT = FloatArray(MAX)

    private val first = IntArray(SCHOOLS + 1)
    private val sPh = FloatArray(SCHOOLS); private val swirl = FloatArray(SCHOOLS)
    /** where the school is slowly heading */
    private val tx = FloatArray(SCHOOLS); private val ty = FloatArray(SCHOOLS); private val tT = FloatArray(SCHOOLS)
    /** the middle of each school */
    private val mX = FloatArray(SCHOOLS); private val mY = FloatArray(SCHOOLS)
    private var schools = 0
    private var key = ""
    private val scX = FloatArray(SCHOOLS); private val scY = FloatArray(SCHOOLS)
    private var time = 0f
    /** middle length of these fish; all distances are measured in sevenths of it */
    private var mid = 1f

    val count get() = n

    private val side get() = pond.settings.side
    private val top get() = if (side) (pond.life.tank?.surface ?: pond.top) + mid else pond.top
    private val bottom get() = if (side) (pond.life.tank?.floor ?: pond.bottom) - mid * 0.5f else pond.bottom

    private fun spot(margin: Float): FloatArray {
        if (!side) return pond.randomPoint(rnd, margin)
        spotOut[0] = pond.left + margin + rnd.nextFloat() * max(1f, pond.width - 2 * margin)
        spotOut[1] = top + margin + rnd.nextFloat() * max(1f, bottom - top - 2 * margin)
        return spotOut
    }
    private val spotOut = FloatArray(2)

    /** make the fish again when their number, size or the area changed; fish that can stay, stay */
    private fun sync() {
        val s = pond.settings
        if (pond.width <= 2f) return
        val k = "${s.schools}|${s.schoolSize}|${s.schoolScale}|${pond.density}|${pond.left}|${pond.top}|${pond.right}|${pond.bottom}|${pond.ring}|$side"
        if (k == key) return
        key = k
        mid = pond.baseLen * 0.3f * s.schoolScale
        val per = s.schoolSize
        val old = n; val oldSchools = schools
        val ox = x.copyOf(old); val oy = y.copyOf(old); val ovx = vx.copyOf(old); val ovy = vy.copyOf(old)
        val oldFirst = first.copyOf()
        schools = s.schools
        n = min(MAX, schools * per)
        for (g in 0 until schools) {
            val from = g * per
            first[g] = from
            sPh[g] = rnd.nextFloat() * TAUF
            swirl[g] = if (g % 2 == 0) 1f else -1f
            tT[g] = 0f
            var cx = 0f; var cy = 0f; var best = -1f
            repeat(6) {
                val c = spot(mid * 3f); val qx = c[0]; val qy = c[1]
                var room = mid * 60f
                for (o in 0 until g) room = min(room, hypot(qx - mX[o], qy - mY[o]))
                if (room > best) { best = room; cx = qx; cy = qy }
            }
            mX[g] = cx; mY[g] = cy; tx[g] = cx; ty[g] = cy
            val head = rnd.nextFloat() * TAUF
            for (i in from until min(n, from + per)) {
                len[i] = mid * (0.82f + rnd.nextFloat() * 0.36f)
                wid[i] = len[i] * (0.13f + rnd.nextFloat() * 0.1f)
                cruise[i] = mid * (2.3f + rnd.nextFloat() * 1.1f)
                ph[i] = rnd.nextFloat() * TAUF; tail[i] = rnd.nextFloat() * TAUF
                fleeWait[i] = -1f; fleeT[i] = 0f
                val was = if (g < oldSchools) oldFirst[g] + (i - from) else -1
                if (was in 0 until old && was < oldFirst[g + 1] && inWater(ox[was], oy[was])) {
                    x[i] = ox[was]; y[i] = oy[was]; vx[i] = ovx[was]; vy[i] = ovy[was]
                } else {
                    val a = rnd.nextFloat() * TAUF; val r = sqrt(rnd.nextFloat()) * mid * 3f
                    x[i] = cx + cos(a) * r; y[i] = cy + sin(a) * r * 0.6f
                    val h = head + (rnd.nextFloat() - 0.5f) * 0.7f
                    vx[i] = cos(h) * cruise[i]; vy[i] = sin(h) * cruise[i]
                }
            }
        }
        first[schools] = n
    }

    private fun inWater(px: Float, py: Float) = if (side) px > pond.left && px < pond.right && py > top && py < bottom else pond.inside(px, py)

    /** something scary at (px, py): the fear runs outward as a wave */
    fun scare(px: Float, py: Float, reach: Float = mid * 22f) {
        scX.fill(px); scY.fill(py)
        for (i in 0 until n) {
            val d = hypot(x[i] - px, y[i] - py)
            if (d > reach) continue
            fleeWait[i] = d / (mid * 26f) + rnd.nextFloat() * 0.16f
        }
    }

    /** a tap somewhere, place unknown: one school gets a fright */
    fun scareAnywhere() {
        if (schools == 0) return
        val i = rnd.nextInt(n)
        scare(x[i] + (rnd.nextFloat() - 0.5f) * mid * 4f, y[i] + (rnd.nextFloat() - 0.5f) * mid * 4f, mid * 9f)
    }

    /** every school flees from its own middle */
    fun scareAll() {
        for (g in 0 until schools) { scX[g] = mX[g]; scY[g] = mY[g]; for (i in first[g] until first[g + 1]) fleeWait[i] = rnd.nextFloat() * 0.18f }
    }

    fun update(dtAll: Float) {
        sync()
        if (n == 0) return
        // small steps, so the school moves the same at a low frame rate
        val steps = max(1, Math.ceil((dtAll / 0.05f).toDouble()).toInt())
        repeat(steps) { step(dtAll / steps) }
    }

    private fun step(dt: Float) {
        time += dt
        for (g in 0 until schools) school(g, dt)
    }

    private fun school(g: Int, dt: Float) {
        val a = first[g]; val b = first[g + 1]
        if (b <= a) return
        val u = mid / 7f
        var cx = 0f; var cy = 0f; var ax = 0f; var ay = 0f
        for (i in a until b) { cx += x[i]; cy += y[i]; ax += vx[i]; ay += vy[i] }
        val cnt = (b - a).toFloat()
        cx /= cnt; cy /= cnt
        val al = max(0.001f, hypot(ax, ay))
        ax /= al; ay /= al
        mX[g] = cx; mY[g] = cy
        // two schools that come close swim apart again
        var apartX = 0f; var apartY = 0f
        for (o in 0 until schools) if (o != g) {
            val dx = cx - mX[o]; val dy = cy - mY[o]; val d = max(1f, hypot(dx, dy)); val r = mid * 11f
            if (d < r) { val k = (r - d) / r; apartX += dx / d * k; apartY += dy / d * k }
        }
        // a new place to go now and then, so the school travels through the whole pond
        tT[g] -= dt
        if (tT[g] <= 0f || hypot(tx[g] - cx, ty[g] - cy) < mid * 2.5f) {
            // of a few places take the one with the most room to the other schools
            var best = -1f
            repeat(5) {
                val p = if (side) spot(mid * 2f) else pond.target(rnd, cx, cy, mid * 2f)
                val qx = p[0]; val qy = p[1]
                var room = mid * 40f
                for (o in 0 until schools) if (o != g) room = min(room, min(hypot(qx - mX[o], qy - mY[o]), hypot(qx - tx[o], qy - ty[o])))
                if (room > best) { best = room; tx[g] = qx; ty[g] = qy }
            }
            tT[g] = 9f + rnd.nextFloat() * 12f
        }
        // food that nobody took: the school comes over, and the ones that reach it take a pellet
        var loot = -1
        if (!side && pond.settings.foodThief) {
            loot = pond.looseFood(cx, cy, mid * 16f)
            if (loot >= 0) { tx[g] = pond.foodX(loot); ty[g] = pond.foodY(loot); tT[g] = max(tT[g], 1.5f) }
        }
        val view = 25f * u; val close = 6.2f * u
        for (i in a until b) {
            val sp = max(0.001f, hypot(vx[i], vy[i]))
            val fx = vx[i] / sp; val fy = vy[i] / sp
            if (fleeWait[i] >= 0f) {
                fleeWait[i] -= dt
                if (fleeWait[i] < 0f) {
                    fleeT[i] = 1.45f + rnd.nextFloat() * 0.9f
                    val dx = x[i] - scX[g]; val dy = y[i] - scY[g]; val d = max(0.001f, hypot(dx, dy))
                    vx[i] += dx / d * 13f * u; vy[i] += dy / d * 13f * u
                }
            }
            var sepX = 0f; var sepY = 0f; var aliX = 0f; var aliY = 0f; var cohX = 0f; var cohY = 0f; var near = 0
            for (o in a until b) {
                if (o == i) continue
                val dx = x[i] - x[o]; val dy = y[i] - y[o]
                val d2 = dx * dx + dy * dy
                if (d2 >= view * view || d2 < 1e-6f) continue
                near++
                cohX += x[o]; cohY += y[o]
                val os = max(0.001f, hypot(vx[o], vy[o]))
                aliX += vx[o] / os; aliY += vy[o] / os
                if (d2 < close * close) {
                    val d = sqrt(d2)
                    val k = (close - d) / close / d
                    sepX += dx * k; sepY += dy * k
                }
            }
            if (near > 0) {
                cohX = cohX / near - x[i]; cohY = cohY / near - y[i]
                val cl = hypot(cohX, cohY)
                if (cl > 0.001f) { cohX /= cl; cohY /= cl } else { cohX = ax; cohY = ay }
                val l = hypot(aliX, aliY)
                if (l > 0.001f) { aliX /= l; aliY /= l } else { aliX = ax; aliY = ay }
            } else {
                // lost: back to the middle of the school
                cohX = cx - x[i]; cohY = cy - y[i]
                val cl = max(0.001f, hypot(cohX, cohY)); cohX /= cl; cohY /= cl
                aliX = ax; aliY = ay
            }
            val head = atan2(fy, fx)
            var sx: Float; var sy: Float
            var goal = cruise[i] * (1f + sin(time * 0.83f + ph[i]) * 0.42f)
            if (fleeT[i] > 0f) {
                fleeT[i] = max(0f, fleeT[i] - dt)
                var dx = x[i] - scX[g]; var dy = y[i] - scY[g]; var d = max(0.001f, hypot(dx, dy)); dx /= d; dy /= d
                var gx = cx - scX[g]; var gy = cy - scY[g]; d = max(0.001f, hypot(gx, gy)); gx /= d; gy /= d
                // the fear fades with the time and the way already gone
                val far = hypot(x[i] - scX[g], y[i] - scY[g]) / mid
                val fear = min(1f, fleeT[i] / 0.7f) * (1f - (far - 6f) / 16f).coerceIn(0.15f, 1f)
                sx = fx + dx * 4.8f * fear + gx * 0.58f + aliX * 0.58f + cohX * 0.5f * (1f - fear) + sepX * 2.8f
                sy = fy + dy * 4.8f * fear + gy * 0.58f + aliY * 0.58f + cohY * 0.5f * (1f - fear) + sepY * 2.8f
                goal = cruise[i] + ((49f + rnd.nextFloat() * 15f) * u - cruise[i]) * fear
            } else {
                val wa = head + sin(time * 0.62f + ph[i] + sPh[g]) * 0.58f + sin(time * 0.19f + ph[i] * 1.7f) * 0.31f
                var ox = x[i] - cx; var oy = y[i] - cy; val ol = hypot(ox, oy)
                if (ol > 0.001f) { ox /= ol; oy /= ol } else { ox = fx; oy = fy }
                val gx = tx[g] - x[i]; val gy = ty[g] - y[i]; val gl = max(0.001f, hypot(gx, gy)) / (if (loot >= 0) 3f else 1f)
                // far from the middle: hurry back, so the school stays one
                val lost = ((ol / mid - 3.2f) / 4f).coerceIn(0f, 1f)
                goal *= 1f + 0.6f * lost
                sx = fx * 0.82f + cos(wa) * 0.34f + cohX * 0.62f + aliX * 0.56f + sepX * 2.8f - oy * swirl[g] * 0.46f + gx / gl * 0.34f - ox * lost * 1.5f + apartX * 1.6f
                sy = fy * 0.82f + sin(wa) * 0.34f + cohY * 0.62f + aliY * 0.56f + sepY * 2.8f + ox * swirl[g] * 0.46f + gy / gl * 0.34f - oy * lost * 1.5f + apartY * 1.6f
                // make room for the big fish
                if (!side) for (f in pond.fish) {
                    val dx = x[i] - f.x; val dy = y[i] - f.y
                    val r = f.length * 0.62f + mid * 0.5f
                    val d2 = dx * dx + dy * dy
                    if (d2 < r * r) {
                        val d = max(0.001f, sqrt(d2)); val k = (r - d) / r
                        sx += dx / d * k * 5f; sy += dy / d * k * 5f
                        goal *= 1f + 0.8f * k
                    }
                }
            }
            val m = 2f * mid
            if (side) {
                if (x[i] < pond.left + m) sx += (pond.left + m - x[i]) / m * 4.8f
                if (x[i] > pond.right - m) sx -= (x[i] - (pond.right - m)) / m * 4.8f
                if (y[i] < top + m) sy += (top + m - y[i]) / m * 4.8f
                if (y[i] > bottom - m) sy -= (y[i] - (bottom - m)) / m * 4.8f
                sy *= 0.45f // fish in a tank swim mostly level
            } else {
                pond.steer(x[i], y[i], m)
                sx += pond.pushX * 6.5f; sy += pond.pushY * 6.5f
            }
            var diff = atan2(sy, sx) - head
            while (diff > PIF) diff -= TAUF
            while (diff < -PIF) diff += TAUF
            val most = (if (fleeT[i] > 0f) 5.5f else 2.4f) * dt
            val nh = head + diff.coerceIn(-most, most)
            val ns = sp + (goal - sp) * (1f - exp(-4.7f * dt))
            vx[i] = cos(nh) * ns; vy[i] = sin(nh) * ns
            x[i] = (x[i] + vx[i] * dt).coerceIn(pond.left - mid * 0.4f, pond.right + mid * 0.4f)
            y[i] = (y[i] + vy[i] * dt).coerceIn(top - mid * 0.4f, bottom + mid * 0.4f)
            tail[i] += (4.4f + ns / u * 0.16f) * dt
            if (loot >= 0 && fleeT[i] <= 0f && hypot(pond.foodX(loot) - x[i], pond.foodY(loot) - y[i]) < mid * 0.8f && rnd.nextFloat() < dt * 3f) { pond.eatFood(loot, x[i], y[i]); loot = -1 }
        }
    }

    // ================================================================ drawing (few paths, one per color)

    private val pBody = Path(); private val pLight = Path(); private val pFin = Path(); private val pMark = Path(); private val pEye = Path()
    private val bd = FloatArray(3)

    private fun build(g: Int, shadow: Boolean) {
        pBody.rewind(); pLight.rewind(); pFin.rewind(); pMark.rewind(); pEye.rewind()
        val pix = pond.pix
        val dot = pond.artPx
        val soft = !pond.art
        for (i in first[g] until first[g + 1]) {
            val sp = max(0.001f, hypot(vx[i], vy[i]))
            val fx = vx[i] / sp; val fy = vy[i] / sp
            val sx = -fy; val sy = fx
            if (pond.bendsPoints) pond.bend(x[i], y[i], bd) else { bd[0] = 0f; bd[1] = 0f }
            val px = x[i] + bd[0]; val py = y[i] + bd[1]
            val L = len[i]
            val w = if (pix) max(wid[i], dot * 0.95f) else wid[i]
            // where things are: a along the body (+ = nose), s sideways
            fun mx(a: Float, s: Float) = px + fx * a + sx * s
            fun my(a: Float, s: Float) = py + fy * a + sy * s
            val swing = sin(tail[i]) * w * 0.6f
            val tl = L * 0.36f
            val root = -L * 0.42f
            // tail (always the same turning direction, so overlapping fish don't cut holes)
            val pf = if (shadow) pBody else pFin
            pf.moveTo(mx(root + L * 0.06f, 0f), my(root + L * 0.06f, 0f))
            pf.lineTo(mx(root - tl, swing + w * 0.95f), my(root - tl, swing + w * 0.95f))
            pf.lineTo(mx(root - tl * 0.62f, swing * 0.5f), my(root - tl * 0.62f, swing * 0.5f))
            pf.lineTo(mx(root - tl, swing - w * 0.95f), my(root - tl, swing - w * 0.95f))
            pf.close()
            // side fins
            pf.moveTo(mx(L * 0.06f, 0f), my(L * 0.06f, 0f))
            pf.lineTo(mx(-L * 0.12f, w * 1.45f), my(-L * 0.12f, w * 1.45f))
            pf.lineTo(mx(-L * 0.12f, -w * 1.45f), my(-L * 0.12f, -w * 1.45f))
            pf.close()
            pBody.moveTo(mx(L * 0.5f, 0f), my(L * 0.5f, 0f))
            if (soft) {
                pBody.quadTo(mx(L * 0.36f, w), my(L * 0.36f, w), mx(L * 0.12f, w), my(L * 0.12f, w))
                pBody.quadTo(mx(-L * 0.18f, w * 0.95f), my(-L * 0.18f, w * 0.95f), mx(root, w * 0.16f), my(root, w * 0.16f))
                pBody.lineTo(mx(root, -w * 0.16f), my(root, -w * 0.16f))
                pBody.quadTo(mx(-L * 0.18f, -w * 0.95f), my(-L * 0.18f, -w * 0.95f), mx(L * 0.12f, -w), my(L * 0.12f, -w))
                pBody.quadTo(mx(L * 0.36f, -w), my(L * 0.36f, -w), mx(L * 0.5f, 0f), my(L * 0.5f, 0f))
            } else {
                pBody.lineTo(mx(L * 0.16f, w), my(L * 0.16f, w))
                pBody.lineTo(mx(-L * 0.34f, w * 0.58f), my(-L * 0.34f, w * 0.58f))
                pBody.lineTo(mx(root, 0f), my(root, 0f))
                pBody.lineTo(mx(-L * 0.34f, -w * 0.58f), my(-L * 0.34f, -w * 0.58f))
                pBody.lineTo(mx(L * 0.16f, -w), my(L * 0.16f, -w))
            }
            pBody.close()
            if (shadow) continue
            // the light front half
            pLight.moveTo(mx(L * 0.5f, 0f), my(L * 0.5f, 0f))
            if (soft) {
                pLight.quadTo(mx(L * 0.36f, w), my(L * 0.36f, w), mx(L * 0.14f, w * 0.98f), my(L * 0.14f, w * 0.98f))
                pLight.lineTo(mx(L * 0.14f, -w * 0.98f), my(L * 0.14f, -w * 0.98f))
                pLight.quadTo(mx(L * 0.36f, -w), my(L * 0.36f, -w), mx(L * 0.5f, 0f), my(L * 0.5f, 0f))
            } else {
                pLight.lineTo(mx(L * 0.16f, w), my(L * 0.16f, w))
                pLight.lineTo(mx(0f, 0f), my(0f, 0f))
                pLight.lineTo(mx(L * 0.16f, -w), my(L * 0.16f, -w))
            }
            pLight.close()
            // the stripe across the back
            pMark.moveTo(mx(L * 0.07f, w * 0.85f), my(L * 0.07f, w * 0.85f))
            pMark.lineTo(mx(-L * 0.1f, w * 0.8f), my(-L * 0.1f, w * 0.8f))
            pMark.lineTo(mx(-L * 0.1f, -w * 0.8f), my(-L * 0.1f, -w * 0.8f))
            pMark.lineTo(mx(L * 0.07f, -w * 0.85f), my(L * 0.07f, -w * 0.85f))
            pMark.close()
            if (!pond.settings.eyes) continue
            if (pix) {
                // one dot is enough for such a small head
                val ex = mx(L * 0.34f, 0f); val ey = my(L * 0.34f, 0f)
                if (L > dot * 7.5f) pEye.addRect(ex - dot / 2, ey - dot / 2, ex + dot / 2, ey + dot / 2, Path.Direction.CW)
            } else {
                val r = max(pond.density * 0.35f, L * 0.035f)
                pEye.addCircle(mx(L * 0.3f, w * 0.6f), my(L * 0.3f, w * 0.6f), r, Path.Direction.CW)
                pEye.addCircle(mx(L * 0.3f, -w * 0.6f), my(L * 0.3f, -w * 0.6f), r, Path.Direction.CW)
            }
        }
    }

    fun draw(c: Canvas, p: Paint) {
        for (g in 0 until schools) {
            val k = colorOf(g)
            build(g, false)
            p.color = COLORS[k][3]; c.drawPath(pFin, p)
            p.color = COLORS[k][0]; c.drawPath(pBody, p)
            p.color = COLORS[k][1]; c.drawPath(pLight, p)
            p.color = COLORS[k][2]; c.drawPath(pMark, p)
            p.color = COLORS[k][4]; c.drawPath(pEye, p)
        }
    }

    fun drawShadows(c: Canvas, p: Paint) {
        for (g in 0 until schools) { build(g, true); c.drawPath(pBody, p) }
    }

    private fun colorOf(g: Int): Int {
        val on = pond.settings.schoolColors
        return if (on.isEmpty()) g % COLORS.size else on[g % on.size]
    }

    companion object {
        const val SCHOOLS = 6
        const val PER_SCHOOL = 40
        private const val MAX = SCHOOLS * PER_SCHOOL
        private const val PIF = PI.toFloat()
        private const val TAUF = (2 * PI).toFloat()
        val NAMES = listOf("Gold", "Blue", "Pink", "Green", "Red", "Silver")
        /** body, light front, stripe, fins, eye */
        val COLORS = arrayOf(
            intArrayOf(0xFFFFCA27.toInt(), 0xFFFFE45A.toInt(), 0xFFFF430E.toInt(), 0xFFFF9318.toInt(), 0xFF1B2A2C.toInt()),
            intArrayOf(0xFF18BCF8.toInt(), 0xFF71E2FF.toInt(), 0xFF0A2FD8.toInt(), 0xFF3CD8FF.toInt(), 0xFF0E2436.toInt()),
            intArrayOf(0xFFFF2B6B.toInt(), 0xFFFF7DA4.toInt(), 0xFFFFA11D.toInt(), 0xFFFF5489.toInt(), 0xFF331A2A.toInt()),
            intArrayOf(0xFF64D810.toInt(), 0xFFB8FF43.toInt(), 0xFF0A7F30.toInt(), 0xFF8EE927.toInt(), 0xFF152B20.toInt()),
            intArrayOf(0xFFE23A1E.toInt(), 0xFFFF8352.toInt(), 0xFFFFD98A.toInt(), 0xFFF2602F.toInt(), 0xFF2B1210.toInt()),
            intArrayOf(0xFF8FA6B8.toInt(), 0xFFDCEAF2.toInt(), 0xFF19D3F0.toInt(), 0xFFE8343F.toInt(), 0xFF141C22.toInt()),
        )
    }
}
