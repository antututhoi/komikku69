package com.gor69.aquarium

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Everything in the water: fish, plants, the pond floor, ripples, sparkles and food.
 *
 * Fish and plants are made from fixed "genes" (from a seed saved once), so the same fish come back
 * every time and changing a setting never swaps one fish for another: a size change resizes them,
 * a color change recolors them, a fish type that is turned off is replaced only for those fish.
 *
 * The area is a rectangle, or (edge layout) a frame along the screen edges: the middle is a "hole"
 * the fish swim around.
 */
class Pond(private val ctx: Context) {
    val density = ctx.resources.displayMetrics.density
    var settings: AquaSettings = AquaSettings.load(ctx)
        private set

    val fish = ArrayList<Fish>()
    private val order = ArrayList<Fish>()
    private val plants = ArrayList<Plant>()
    private val drawPlants = ArrayList<Plant>()
    private val lotus = ArrayList<Plant>()
    private val decor = ArrayList<Decor>()
    private val rnd = Random(System.nanoTime())

    // area the fish live in (px)
    var left = 0f
        private set
    var top = 0f
        private set
    var right = 1f
        private set
    var bottom = 1f
        private set
    val width get() = right - left
    val height get() = bottom - top

    /** edge layout: thickness of the frame (0 = plain rectangle) */
    var ring = 0f
        private set
    val isRing get() = ring > 0f
    val holeL get() = left + ring
    val holeT get() = top + ring
    val holeR get() = right - ring
    val holeB get() = bottom - ring

    /** how far things may hang over the edge of the area without being cut */
    var slack = 40f

    val baseLen get() = density * 46f
    val plantBase get() = density * 48f
    /** drawing into the small pixel picture */
    var pixel = false
    /** pixel art look (no smoothing, hard outlines, flat colors) */
    var art = false
    /** one art pixel, in normal screen pixels */
    var artPx = 1f
    var time = 0f
        private set
    var now = System.currentTimeMillis()
        private set
    var hour = 12f
        private set
    /** 0 = day, 1 = night */
    var night = 0f
        private set
    private var clockTimer = 0f

    // finger (preview, Shizuku or touch mode)
    var fingerDown = false
    var fingerX = 0f
    var fingerY = 0f

    private var lookKey = ""
    private var plantKey = ""
    private var decorKey = ""
    private var assignKey = ""
    private var assign: Array<Species> = emptyArray()

    // steering result (no allocation per frame)
    var pushX = 0f
        private set
    var pushY = 0f
        private set

    fun setSettings(s: AquaSettings) {
        settings = s
        syncFish()
        syncPlants()
        syncDecor()
    }

    fun setBounds(l: Float, t: Float, r: Float, b: Float, ringPx: Float = 0f) {
        val nr = if (ringPx > 0f && ringPx * 2.2f < min(r - l, b - t)) ringPx else 0f
        val changed = l != left || t != top || r != right || b != bottom || nr != ring
        left = l; top = t; right = max(l + 1f, r); bottom = max(t + 1f, b); ring = nr
        if (changed) {
            for (f in fish) {
                if (!inside(f.x, f.y)) {
                    val pt = randomPoint(rnd, f.length)
                    f.x = pt[0]; f.y = pt[1]
                }
            }
            syncFish()
            placePlants()
            placeDecor()
        }
    }

    // ================================================================ area shape

    fun inside(x: Float, y: Float): Boolean {
        if (x < left || x > right || y < top || y > bottom) return false
        return !(isRing && x > holeL && x < holeR && y > holeT && y < holeB)
    }

    private val tmp = FloatArray(2)

    /** a spot from two 0..1 numbers. [edge] < 0.75 = near an edge (in a rectangle), [side] picks which one */
    fun pointFromUnit(u: Float, v: Float, edge: Float, side: Float, margin: Float = 0f): FloatArray {
        if (isRing) return ringPoint(u, v, margin)
        var rx = u
        var ry = v
        if (edge < 0.75f) {
            when {
                side < 0.25f -> rx = u * 0.18f
                side < 0.5f -> rx = 1f - u * 0.18f
                side < 0.75f -> ry = v * 0.14f
                else -> ry = 1f - v * 0.14f
            }
        }
        val m = min(margin, min(width, height) * 0.3f)
        tmp[0] = left + m + rx * max(1f, width - 2 * m)
        tmp[1] = top + m + ry * max(1f, height - 2 * m)
        return tmp
    }

    /** a spot in the frame: [u] = how far around (clockwise from top left), [v] = across the frame */
    private fun ringPoint(u: Float, v: Float, margin: Float): FloatArray {
        val h = ring / 2f
        val l = left + h; val t = top + h; val r = right - h; val b = bottom - h
        val w = r - l; val hh = b - t
        val per = 2f * (w + hh)
        var s = (((u % 1f) + 1f) % 1f) * per
        val o = (v - 0.5f) * max(0f, ring - 2f * min(margin, ring * 0.35f))
        when {
            s < w -> { tmp[0] = l + s; tmp[1] = t + o }
            s < w + hh -> { s -= w; tmp[0] = r - o; tmp[1] = t + s }
            s < 2 * w + hh -> { s -= w + hh; tmp[0] = r - s; tmp[1] = b - o }
            else -> { s -= 2 * w + hh; tmp[0] = l + o; tmp[1] = b - s }
        }
        return tmp
    }

    /** how far around the frame a spot is (0..1) */
    private fun ringParam(x: Float, y: Float): Float {
        val h = ring / 2f
        val l = left + h; val t = top + h; val r = right - h; val b = bottom - h
        val w = r - l; val hh = b - t
        val per = 2f * (w + hh)
        val dTop = abs(y - t); val dRight = abs(x - r); val dBottom = abs(y - b); val dLeft = abs(x - l)
        val m = min(min(dTop, dRight), min(dBottom, dLeft))
        val s = when (m) {
            dTop -> (x - l).coerceIn(0f, w)
            dRight -> w + (y - t).coerceIn(0f, hh)
            dBottom -> w + hh + (r - x).coerceIn(0f, w)
            else -> 2 * w + hh + (b - y).coerceIn(0f, hh)
        }
        return s / per
    }

    /** somewhere to swim to (in the frame: not too far around it, so fish follow the edges) */
    fun target(r: Random, x: Float, y: Float, margin: Float): FloatArray {
        if (isRing) return ringPoint(ringParam(x, y) + (r.nextFloat() - 0.5f) * 0.3f, r.nextFloat(), margin)
        return randomPoint(r, margin)
    }

    fun randomPoint(r: Random, margin: Float): FloatArray {
        if (isRing) return ringPoint(r.nextFloat(), r.nextFloat(), margin)
        val m = min(margin, min(width, height) * 0.3f)
        tmp[0] = left + m + r.nextFloat() * max(1f, width - 2 * m)
        tmp[1] = top + m + r.nextFloat() * max(1f, height - 2 * m)
        return tmp
    }

    /** gentle push back into the area for something at (x, y) that wants [m] px of room */
    fun steer(x: Float, y: Float, m: Float) {
        var dx = 0f
        var dy = 0f
        if (x < left + m) dx += (left + m - x) / m
        if (x > right - m) dx -= (x - (right - m)) / m
        if (y < top + m) dy += (top + m - y) / m
        if (y > bottom - m) dy -= (y - (bottom - m)) / m
        if (isRing) {
            val l = holeL - m; val t = holeT - m; val r = holeR + m; val b = holeB + m
            if (x > l && x < r && y > t && y < b) {
                val a = x - l; val bb = r - x; val c = y - t; val d = b - y
                val k = min(min(a, bb), min(c, d))
                when (k) {
                    a -> dx -= a / m
                    bb -> dx += bb / m
                    c -> dy -= c / m
                    else -> dy += d / m
                }
            }
        }
        pushX = dx
        pushY = dy
    }

    /** keep a plant's middle inside the area; it may hang over the outer edge by [slack] */
    private fun keepIn(p: Plant) {
        val r = p.radius
        val o = max(0f, r - slack)
        val x0 = left + o; val x1 = right - o; val y0 = top + o; val y1 = bottom - o
        p.x = if (x0 < x1) p.x.coerceIn(x0, x1) else (left + right) / 2f
        p.y = if (y0 < y1) p.y.coerceIn(y0, y1) else (top + bottom) / 2f
        if (isRing && p.x > holeL && p.x < holeR && p.y > holeT && p.y < holeB) {
            val a = p.x - holeL; val b = holeR - p.x; val c = p.y - holeT; val d = holeB - p.y
            when (min(min(a, b), min(c, d))) {
                a -> { p.x = holeL; p.vx = min(0f, p.vx) }
                b -> { p.x = holeR; p.vx = max(0f, p.vx) }
                c -> { p.y = holeT; p.vy = min(0f, p.vy) }
                else -> { p.y = holeB; p.vy = max(0f, p.vy) }
            }
        }
        if (p.x <= x0 || p.x >= x1) p.vx *= -0.5f
        if (p.y <= y0 || p.y >= y1) p.vy *= -0.5f
    }

    // ================================================================ population

    private fun hash(a: Long, b: Int, c: Int): Long {
        var h = a xor (b.toLong() * -0x61c8864680b583ebL) xor (c.toLong() * 0x5851f42d4c957f2dL)
        h = (h xor (h ushr 33)) * -0xae502812aa7333L
        h = (h xor (h ushr 33)) * -0x3b314601e57a13adL
        return h xor (h ushr 33)
    }

    private fun unit(h: Long) = ((h ushr 11).toDouble() / (1L shl 53).toDouble()).toFloat().coerceIn(1e-6f, 1f)

    /** which fish type fish number [i] is */
    private fun speciesFor(i: Int): Species {
        val on = settings.species
        if (settings.mix == 0) {
            // even mix: every chosen type shows up before any type comes twice
            val key = "${on.joinToString(",") { it.id }}|${settings.count}|${settings.popSeed}"
            if (key != assignKey) {
                assignKey = key
                val counts = IntArray(on.size)
                assign = Array(settings.count) { n ->
                    var best = 0
                    var bestKey = -1f
                    for ((k, sp) in on.withIndex()) {
                        val pref = unit(hash(settings.popSeed, n, 100 + Fishes.all.indexOf(sp)))
                        val score = -counts[k] * 10f + pref
                        if (score > bestKey) { bestKey = score; best = k }
                    }
                    counts[best]++
                    on[best]
                }
            }
            return assign.getOrElse(i) { on[0] }
        }
        var best = on[0]
        var bestKey = -1f
        for ((k, sp) in Fishes.all.withIndex()) {
            if (sp !in on) continue
            val key = unit(hash(settings.popSeed, i, 100 + k)).pow(1f / sp.weight)
            if (key > bestKey) { bestKey = key; best = sp }
        }
        return best
    }

    private fun lengthFor(i: Int, sp: Species): Float {
        val r1 = unit(hash(settings.popSeed, i, 1))
        val r2 = unit(hash(settings.popSeed, i, 2))
        val s = settings
        val len = baseLen * (sp.lenMin + (sp.lenMax - sp.lenMin) * r1) * (s.sizeMin + (s.sizeMax - s.sizeMin) * r2)
        // tiny fish stay big enough to see what they are
        return max(len, baseLen * 0.46f * s.sizeMin)
    }

    private fun lookFor(i: Int, sp: Species): FishLook {
        val r = Random(hash(settings.popSeed, i, 3))
        val cols = settings.colors
        return if (cols == null) sp.looks(r) else Looks.tinted(sp, cols, r)
    }

    private fun syncFish() {
        if (width <= 2f) return
        val s = settings
        val newLookKey = "${s.palette}|${AquaSettings.encode(s.custom)}"
        val recolor = newLookKey != lookKey
        lookKey = newLookKey
        while (fish.size > s.count) fish.removeAt(fish.size - 1)
        for (i in 0 until s.count) {
            val sp = speciesFor(i)
            val len = lengthFor(i, sp)
            if (i < fish.size && fish[i].species === sp) {
                fish[i].resize(len)
                if (recolor) fish[i].recolor(lookFor(i, sp))
            } else {
                val old = fish.getOrNull(i)
                val pt = if (old == null) randomPoint(rnd, len) else null
                val f = Fish(
                    x = old?.x ?: pt!![0],
                    y = old?.y ?: pt!![1],
                    species = sp,
                    length = len,
                    look = lookFor(i, sp),
                    seed = hash(settings.popSeed, i, 4).toInt(),
                )
                if (i < fish.size) fish[i] = f else fish.add(f)
            }
        }
    }

    private fun syncPlants() {
        val s = settings
        val key = "${s.plantCount}|${s.plantTypes.joinToString(",")}|${s.popSeed}"
        if (key == plantKey) return
        plantKey = key
        plants.clear()
        if (s.plantCount > 0 && s.plantTypes.isNotEmpty()) {
            val born = AquaSettings.plantBirths(ctx, s.plantCount)
            for (i in 0 until s.plantCount) {
                var best = s.plantTypes[0]
                var bestKey = -1f
                for (t in s.plantTypes) {
                    val k = unit(hash(s.popSeed, 5000 + i, t.ordinal)).pow(1f / t.weight)
                    if (k > bestKey) { bestKey = k; best = t }
                }
                plants.add(
                    Plant(
                        best,
                        unit(hash(s.popSeed, 5000 + i, 50)),
                        unit(hash(s.popSeed, 5000 + i, 51)),
                        if (best == PlantType.PETALS) 1f else unit(hash(s.popSeed, 5000 + i, 52)),
                        unit(hash(s.popSeed, 5000 + i, 53)),
                        0.65f + 0.7f * unit(hash(s.popSeed, 5000 + i, 54)),
                        hash(s.popSeed, 5000 + i, 55).toInt(),
                        born.getOrElse(i) { now },
                    ),
                )
            }
        }
        // bottom to top: duckweed, lily pads, petals, clover/lettuce, reeds, lotus
        drawPlants.clear()
        drawPlants.addAll(plants)
        drawPlants.sortBy { it.type.layer }
        lotus.clear()
        lotus.addAll(plants.filter { it.type == PlantType.LOTUS })
        placePlants()
    }

    private fun fullRadius(p: Plant) = plantBase * p.type.scale * p.sizeRand * settings.plantSize

    /** put plants on their home spots; lotus leaves are moved apart so they never overlap */
    private fun placePlants() {
        if (width <= 2f) return
        for (p in plants) {
            val pt = pointFromUnit(p.u, p.v, p.edge, p.side, fullRadius(p) * 0.4f)
            p.ax = pt[0]; p.ay = pt[1]
            p.x = p.ax; p.y = p.ay; p.vx = 0f; p.vy = 0f
            p.placed = true
        }
        repeat(60) {
            for (i in lotus.indices) for (j in i + 1 until lotus.size) {
                val a = lotus[i]; val b = lotus[j]
                val need = fullRadius(a) + fullRadius(b) + density
                var dx = b.ax - a.ax; var dy = b.ay - a.ay
                var d = hypot(dx, dy)
                if (d < 0.01f) { dx = 1f; dy = 0f; d = 1f }
                if (d < need) {
                    val k = (need - d) / 2f / d
                    a.ax -= dx * k; a.ay -= dy * k; b.ax += dx * k; b.ay += dy * k
                }
            }
            for (p in lotus) { p.x = p.ax; p.y = p.ay; p.update(0f, this); keepIn(p); p.ax = p.x; p.ay = p.y }
        }
    }

    private fun syncDecor() {
        val s = settings
        val key = "${s.decorCount}|${s.decorTypes.joinToString(",")}|${s.popSeed}"
        if (key == decorKey) return
        decorKey = key
        decor.clear()
        if (s.decorCount == 0 || s.decorTypes.isEmpty()) return
        for (i in 0 until s.decorCount) {
            var best = s.decorTypes[0]
            var bestKey = -1f
            for (t in s.decorTypes) {
                val k = unit(hash(s.popSeed, 9000 + i, t.ordinal)).pow(1f / t.weight)
                if (k > bestKey) { bestKey = k; best = t }
            }
            decor.add(Decor(best, unit(hash(s.popSeed, 9000 + i, 50)), unit(hash(s.popSeed, 9000 + i, 51)),
                unit(hash(s.popSeed, 9000 + i, 53)), 0.6f + 0.8f * unit(hash(s.popSeed, 9000 + i, 54)), hash(s.popSeed, 9000 + i, 55).toInt()))
        }
        placeDecor()
    }

    private var decorPlaceKey = ""

    /** rocks and corals along the edges (or anywhere), spread out so they don't pile up */
    private fun placeDecor() {
        if (width <= 2f) return
        decorPlaceKey = "${settings.decorPlace}|${settings.decorSize}"
        val edgeOnly = settings.decorPlace == 0
        for (d in decor) {
            d.update(this)
            val pt = pointFromUnit(d.u, d.v, if (edgeOnly) 0f else 1f, d.side, d.radius * 0.6f)
            d.x = pt[0]; d.y = pt[1]
        }
        repeat(30) {
            for (i in decor.indices) for (j in i + 1 until decor.size) {
                val a = decor[i]; val b = decor[j]
                val need = (a.radius + b.radius) * 0.8f
                val dx = b.x - a.x; val dy = b.y - a.y
                val d = max(0.01f, hypot(dx, dy))
                if (d < need) {
                    val k = (need - d) / 2f / d
                    a.x -= dx * k; a.y -= dy * k; b.x += dx * k; b.y += dy * k
                }
            }
            for (d in decor) {
                d.x = d.x.coerceIn(left, right); d.y = d.y.coerceIn(top, bottom)
                if (isRing && d.x > holeL && d.x < holeR && d.y > holeT && d.y < holeB) {
                    val pt = ringPoint(ringParam(d.x, d.y), 0.5f, 0f); d.x = pt[0]; d.y = pt[1]
                }
            }
        }
    }

    fun plantCount() = plants.count { it.type != PlantType.PETALS }
    private fun plantAt(k: Int): Plant {
        var j = 0
        for (p in plants) { if (p.type == PlantType.PETALS) continue; if (j == k) return p; j++ }
        return plants[0]
    }
    fun plantX(k: Int) = plantAt(k).let { it.x + cos(it.seed.toFloat()) * it.radius * 0.8f }
    fun plantY(k: Int) = plantAt(k).let { it.y + sin(it.seed.toFloat()) * it.radius * 0.8f }

    // ================================================================ touches

    /** a finger touched the water at (x, y) */
    fun touchDown(x: Float, y: Float) {
        val s = settings
        fingerX = x; fingerY = y
        fingerDown = s.reactTouch
        if (!inside(x, y) && !nearArea(x, y)) return
        if (s.reactTouch && s.touchStyle != 2) {
            // a tap scares the fish that are very close (all of them further away in "flee")
            for (f in fish) if (hypot(f.x - x, f.y - y) < f.length * (if (s.touchStyle == 1) 3.5f else 1.6f)) f.startle(x, y, true, this)
        }
        if (s.touchRipple) ripple(x, y, density * 32f, attract = s.touchStyle != 1)
        if (s.plantPush) for (p in plants) p.push(x, y, s.plantPushPower, density)
    }

    private var lastPushX = 0f
    private var lastPushY = 0f

    fun touchMove(x: Float, y: Float) {
        fingerX = x; fingerY = y
        val s = settings
        if (s.plantPush && hypot(x - lastPushX, y - lastPushY) > density * 8f) {
            lastPushX = x; lastPushY = y
            for (p in plants) p.push(x, y, (s.plantPushPower + 1) / 2, density)
        }
    }

    fun touchUp() {
        fingerDown = false
    }

    private fun nearArea(x: Float, y: Float) = x > left - slack && x < right + slack && y > top - slack && y < bottom + slack

    // ================================================================ ripples / particles / food

    private val rpX = FloatArray(24); private val rpY = FloatArray(24); private val rpAge = FloatArray(24)
    private val rpMax = FloatArray(24); private val rpOn = BooleanArray(24)

    private val rippleLife get() = 2.4f * (1.6f - settings.rippleSpeed * 0.11f)

    /** a ripple; if [attract], fish nearby may come up to it to breathe */
    fun ripple(x: Float, y: Float, size: Float, attract: Boolean = true) {
        if (!settings.ripples) return
        for (i in rpOn.indices) if (!rpOn[i]) { rpOn[i] = true; rpX[i] = x; rpY[i] = y; rpAge[i] = 0f; rpMax[i] = size; break }
        if (!settings.fishToRipple || !attract) return
        var sent = 0
        for (f in fish) {
            if (sent >= 2) break
            if (hypot(f.x - x, f.y - y) < f.length * 7f && rnd.nextFloat() < 0.6f && f.goSurfaceAt(x, y)) sent++
        }
    }

    private val ptX = FloatArray(140); private val ptY = FloatArray(140); private val ptVx = FloatArray(140); private val ptVy = FloatArray(140)
    private val ptAge = FloatArray(140); private val ptLife = FloatArray(140); private val ptCol = IntArray(140)
    private val ptType = IntArray(140); private val ptSize = FloatArray(140); private val ptOn = BooleanArray(140)
    private var ptNext = 0

    fun particle(x: Float, y: Float, col: Int, type: Int, size: Float) {
        val i = ptNext
        ptNext = (ptNext + 1) % ptOn.size
        ptOn[i] = true; ptX[i] = x; ptY[i] = y; ptAge[i] = 0f; ptCol[i] = col; ptType[i] = type
        ptSize[i] = max(density * 1.2f, size)
        ptLife[i] = if (type == EMBER) 1.2f + rnd.nextFloat() * 0.8f else 0.9f + rnd.nextFloat() * 1.2f
        ptVx[i] = (rnd.nextFloat() - 0.5f) * density * 10f
        ptVy[i] = (rnd.nextFloat() - 0.5f) * density * 10f - (if (type == EMBER) density * 12f else 0f)
    }

    private val fdX = FloatArray(30); private val fdY = FloatArray(30); private val fdAge = FloatArray(30); private val fdOn = BooleanArray(30)

    fun dropFood(x: Float, y: Float) {
        repeat(5) {
            for (i in fdOn.indices) if (!fdOn[i]) {
                fdOn[i] = true; fdAge[i] = 0f
                fdX[i] = x + (rnd.nextFloat() - 0.5f) * density * 28f
                fdY[i] = y + (rnd.nextFloat() - 0.5f) * density * 28f
                break
            }
        }
        ripple(x, y, density * 26f, attract = false)
    }

    fun nearestFood(x: Float, y: Float, within: Float): Int {
        var best = -1
        var bd = within
        for (i in fdOn.indices) if (fdOn[i]) { val d = hypot(fdX[i] - x, fdY[i] - y); if (d < bd) { bd = d; best = i } }
        return best
    }
    fun foodAlive(i: Int) = i in fdOn.indices && fdOn[i]
    fun foodX(i: Int) = fdX[i]
    fun foodY(i: Int) = fdY[i]
    fun eatFood(i: Int, x: Float, y: Float) {
        if (!foodAlive(i)) return
        fdOn[i] = false
        ripple(x, y, density * 14f, attract = false)
    }

    /** tap somewhere on the phone, place unknown */
    fun startle() {
        for (f in fish) if (rnd.nextFloat() < 0.6f) f.startle(0f, 0f, false, this)
    }

    // ================================================================ step

    fun update(dt: Float) {
        time += dt
        now = System.currentTimeMillis()
        clockTimer -= dt
        if (clockTimer <= 0f) {
            clockTimer = 15f
            val c = Calendar.getInstance()
            hour = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f
            night = when {
                hour < 5f || hour > 20.5f -> 1f
                hour < 7f -> 1f - (hour - 5f) / 2f
                hour > 18.5f -> (hour - 18.5f) / 2f
                else -> 0f
            }
        }
        if (fish.size != settings.count) syncFish()
        for (f in fish) f.update(dt, this)
        for (p in plants) p.update(dt, this)
        separatePlants(dt)
        for (p in plants) keepIn(p)
        if (decor.isNotEmpty() && decorPlaceKey != "${settings.decorPlace}|${settings.decorSize}") placeDecor()
        for (d in decor) d.update(this)

        // random ripples, like fish touching the surface
        if (settings.ripples && rnd.nextFloat() < settings.rippleRate / 60f * dt) {
            val pt = randomPoint(rnd, 0f)
            ripple(pt[0], pt[1], density * (16f + rnd.nextFloat() * 30f))
        }
        val life = rippleLife
        for (i in rpOn.indices) if (rpOn[i]) { rpAge[i] += dt; if (rpAge[i] > life) rpOn[i] = false }
        for (i in ptOn.indices) if (ptOn[i]) {
            ptAge[i] += dt
            if (ptAge[i] > ptLife[i]) { ptOn[i] = false; continue }
            ptX[i] += ptVx[i] * dt; ptY[i] += ptVy[i] * dt
            ptVx[i] *= 1f - min(1f, dt); ptVy[i] *= 1f - min(1f, dt * 0.5f)
        }
        for (i in fdOn.indices) if (fdOn[i]) {
            fdAge[i] += dt
            fdX[i] += sin(time + i) * density * 2f * dt
            if (fdAge[i] > 25f) fdOn[i] = false
        }
    }

    /**
     * Lotus leaves never overlap each other (they may sit very close). Lily pads and the small
     * clumps may touch a little. Everything else can float over or under the others.
     */
    private fun separatePlants(dt: Float) {
        val n = plants.size
        for (i in 0 until n) {
            val a = plants[i]
            for (j in i + 1 until n) {
                val b = plants[j]
                val hard = a.type == PlantType.LOTUS && b.type == PlantType.LOTUS
                val f = when {
                    hard -> 1f
                    a.type == PlantType.LILY && b.type == PlantType.LILY -> 0.85f
                    a.type.layer == 3 && b.type.layer == 3 -> 0.75f
                    else -> continue
                }
                val need = (a.radius + b.radius) * f + (if (hard) density else 0f)
                var dx = b.x - a.x
                var dy = b.y - a.y
                var d = hypot(dx, dy)
                if (d >= need) continue
                if (d < 0.01f) { dx = 1f; dy = 0f; d = 1f }
                val nx = dx / d
                val ny = dy / d
                if (hard) {
                    val k = (need - d) / 2f
                    a.x -= nx * k; a.y -= ny * k; b.x += nx * k; b.y += ny * k
                    val rv = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
                    if (rv < 0f) { a.vx += nx * rv * 0.5f; a.vy += ny * rv * 0.5f; b.vx -= nx * rv * 0.5f; b.vy -= ny * rv * 0.5f }
                } else {
                    val k = (need - d) * 2f * dt
                    a.vx -= nx * k; a.vy -= ny * k; b.vx += nx * k; b.vy += ny * k
                }
            }
        }
    }

    // ================================================================ draw

    /** call once per frame before the drawing passes */
    fun prepare() {
        order.clear()
        order.addAll(fish)
        order.sortBy { it.z }
        for (f in order) f.shape()
    }

    /** the pond floor: rocks, coral, shells (under the fish and their shadows) */
    fun drawFloor(c: Canvas) {
        for (d in decor) d.draw(c, this)
    }

    /** silhouettes for the shadow, already moved by the shadow distance (higher = further) */
    fun drawShadows(c: Canvas, p: Paint) {
        val d = settings.shadowDist * density
        for (f in order) {
            val k = d * (0.4f + 0.8f * f.z)
            c.save()
            c.translate(k * 0.6f, k)
            f.drawShadow(c, p)
            c.restore()
        }
        for (pl in drawPlants) {
            val k = d * (1.15f + 0.12f * pl.type.layer)
            c.save()
            c.translate(k * 0.6f, k)
            pl.draw(c, this, true)
            c.restore()
        }
        val k = d * 2.1f
        c.save()
        c.translate(k * 0.6f, k)
        for (pl in lotus) pl.draw(c, this, true, 1)
        c.restore()
    }

    fun drawScene(c: Canvas, fill: Paint, stroke: Paint) {
        for (f in order) f.draw(c, fill, stroke, this)

        // sparkles and embers
        for (i in ptOn.indices) if (ptOn[i]) {
            val a = 1f - ptAge[i] / ptLife[i]
            fill.color = ptCol[i]
            fill.alpha = (255 * a * (if (ptType[i] == SPARK) 0.6f + 0.4f * sin(ptAge[i] * 20f) else 1f)).toInt().coerceIn(0, 255)
            val r = ptSize[i] * (if (ptType[i] == EMBER) 0.6f + 0.4f * a else 1f)
            if (ptType[i] == SPARK) {
                stroke.color = ptCol[i]; stroke.alpha = fill.alpha; stroke.strokeWidth = max(1f, density * 0.8f)
                c.drawLine(ptX[i] - r, ptY[i], ptX[i] + r, ptY[i], stroke)
                c.drawLine(ptX[i], ptY[i] - r, ptX[i], ptY[i] + r, stroke)
            } else {
                c.drawCircle(ptX[i], ptY[i], r * 0.6f, fill)
            }
        }
        // food pellets
        for (i in fdOn.indices) if (fdOn[i]) {
            fill.color = 0xFF8A5A2B.toInt(); fill.alpha = 255
            c.drawCircle(fdX[i], fdY[i], density * 2.4f, fill)
            fill.color = 0x66FFFFFF
            c.drawCircle(fdX[i] - density * 0.7f, fdY[i] - density * 0.7f, density * 0.8f, fill)
        }
        // ripples on the surface
        val life = rippleLife
        for (i in rpOn.indices) if (rpOn[i]) {
            val t = (rpAge[i] / life).coerceIn(0f, 1f)
            val r = rpMax[i] * (0.15f + 0.85f * sqrt(t))
            stroke.color = Color.WHITE
            stroke.strokeWidth = if (art) artPx else max(1f, density * 1.1f * (1f - t))
            stroke.alpha = (110 * (1f - t) * (1f - t)).toInt()
            c.drawCircle(rpX[i], rpY[i], r, stroke)
            stroke.alpha = (60 * (1f - t) * (1f - t)).toInt()
            c.drawCircle(rpX[i], rpY[i], r * 0.65f, stroke)
        }
        // plants float on the surface, above the fish; lotus leaves and then lotus flowers on top
        for (pl in drawPlants) pl.draw(c, this, false)
        for (pl in lotus) pl.draw(c, this, false, 1)
    }

    companion object {
        const val SPARK = 0
        const val EMBER = 1
    }
}
