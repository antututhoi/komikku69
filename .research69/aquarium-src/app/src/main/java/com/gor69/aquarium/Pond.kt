package com.gor69.aquarium

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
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
    private val baseDensity = ctx.resources.displayMetrics.density
    /** the preview is a small copy of the screen: everything is drawn [scale] times smaller */
    var scale = 1f
        private set
    var density = baseDensity
        private set

    fun setScale(k: Float) {
        if (kotlin.math.abs(k - scale) < 0.001f) return
        scale = k
        density = baseDensity * k
        syncFish()
        placePlants()
        placeDecor()
    }

    var settings: AquaSettings = AquaSettings.load(ctx)
        private set

    val fish = ArrayList<Fish>()
    private val order = ArrayList<Fish>()
    private val plants = ArrayList<Plant>()
    private val drawPlants = ArrayList<Plant>()
    private val lotus = ArrayList<Plant>()
    /** lotus leaves and lily pads: close together, never on each other */
    private val hardPlants = ArrayList<Plant>()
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
    private var sideT = true
    private var sideB = true
    private var sideL = true
    private var sideR = true
    /** the empty middle of the frame (reaches the outer edge on sides that are turned off) */
    val holeL get() = if (sideL) left + ring else left
    val holeT get() = if (sideT) top + ring else top
    val holeR get() = if (sideR) right - ring else right
    val holeB get() = if (sideB) bottom - ring else bottom
    /** the frame's strips (left, top, right, bottom of each), only the sides that are on */
    private val strips = ArrayList<FloatArray>()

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
    /** the real pixel look: flat solid shapes made for dots */
    val pix get() = art
    /** a line in the pixel look is never thinner than one dot */
    fun thick(w: Float) = if (pix) max(w, artPx) else w
    /** ripples move the fish's body points (the smooth look; the pixel looks bend the dots instead) */
    val bendsPoints get() = settings.rippleBend && !pixel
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
        if (plantPlaceNow != s.plantPlace) placePlants()
        syncDecor()
        WaterSound.check()
    }

    fun setBounds(l: Float, t: Float, r: Float, b: Float, ringPx: Float = 0f) {
        val nr = if (ringPx > 0f && ringPx * 2.2f < min(r - l, b - t)) ringPx else 0f
        val s = settings
        var st = s.edgeTop; var sb = s.edgeBottom; var sl = s.edgeLeft; var sr = s.edgeRight
        if (!st && !sb && !sl && !sr) { st = true; sb = true; sl = true; sr = true }
        val changed = l != left || t != top || r != right || b != bottom || nr != ring || st != sideT || sb != sideB || sl != sideL || sr != sideR
        val sidesChanged0 = st != sideT || sb != sideB || sl != sideL || sr != sideR
        left = l; top = t; right = max(l + 1f, r); bottom = max(t + 1f, b); ring = nr
        sideT = st; sideB = sb; sideL = sl; sideR = sr
        strips.clear()
        if (isRing) {
            if (sideT) strips.add(floatArrayOf(left, top, right, top + ring))
            if (sideB) strips.add(floatArrayOf(left, bottom - ring, right, bottom))
            if (sideL) strips.add(floatArrayOf(left, top, left + ring, bottom))
            if (sideR) strips.add(floatArrayOf(right - ring, top, right, bottom))
        }
        if (changed) {
            val sidesChanged = sidesChanged0
            for (f in fish) {
                if (!inside(f.x, f.y) || sidesChanged) {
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

    private fun stripLong(st: FloatArray) = max(st[2] - st[0], st[3] - st[1])

    /** a spot inside strip [st], [u] along it, [v] across it, [m] px away from its sides when it fits */
    private fun inStrip(st: FloatArray, u: Float, v: Float, m: Float): FloatArray {
        val w = st[2] - st[0]
        val h = st[3] - st[1]
        val mx = min(m, w * 0.35f)
        val my = min(m, h * 0.35f)
        if (w >= h) {
            tmp[0] = st[0] + mx + u * (w - 2 * mx); tmp[1] = st[1] + my + v * (h - 2 * my)
        } else {
            tmp[0] = st[0] + mx + v * (w - 2 * mx); tmp[1] = st[1] + my + u * (h - 2 * my)
        }
        return tmp
    }

    /** a spot from two 0..1 numbers. [edge] < 0.75 = near an edge (in a rectangle), [side] picks which one */
    fun pointFromUnit(u: Float, v: Float, edge: Float, side: Float, margin: Float = 0f): FloatArray {
        if (isRing) {
            // all strips one after the other, [u] walks along them
            var total = 0f
            for (st in strips) total += stripLong(st)
            var pos = (((u % 1f) + 1f) % 1f) * total
            for (st in strips) {
                val len = stripLong(st)
                if (pos <= len) return inStrip(st, pos / len, v, margin)
                pos -= len
            }
            return inStrip(strips.last(), 1f, v, margin)
        }
        var rx = u
        var ry = v
        if (edge < 0.75f) {
            // near one of the edges that are on
            val on = ArrayList<Int>(4)
            if (sideL) on.add(0); if (sideR) on.add(1); if (sideT) on.add(2); if (sideB) on.add(3)
            when (on[(side * on.size).toInt().coerceIn(0, on.size - 1)]) {
                0 -> rx = u * 0.18f
                1 -> rx = 1f - u * 0.18f
                2 -> ry = v * 0.14f
                else -> ry = 1f - v * 0.14f
            }
        }
        val m = min(margin, min(width, height) * 0.3f)
        tmp[0] = left + m + rx * max(1f, width - 2 * m)
        tmp[1] = top + m + ry * max(1f, height - 2 * m)
        return tmp
    }

    private fun stripAt(x: Float, y: Float): FloatArray? {
        var best: FloatArray? = null
        var bd = Float.MAX_VALUE
        for (st in strips) {
            val dx = max(0f, max(st[0] - x, x - st[2]))
            val dy = max(0f, max(st[1] - y, y - st[3]))
            val d = dx + dy
            if (d < bd) { bd = d; best = st }
        }
        return best
    }

    /** somewhere to swim to. In the frame: mostly along the same strip, sometimes round a corner */
    fun target(r: Random, x: Float, y: Float, margin: Float): FloatArray {
        if (isRing && strips.isNotEmpty()) {
            var st = stripAt(x, y) ?: strips[0]
            if (r.nextFloat() < 0.45f) {
                val near = strips.filter { it !== st && it[0] < st[2] && it[2] > st[0] && it[1] < st[3] && it[3] > st[1] }
                if (near.isNotEmpty()) st = near[r.nextInt(near.size)]
            }
            return inStrip(st, r.nextFloat(), r.nextFloat(), margin)
        }
        return randomPoint(r, margin)
    }

    fun randomPoint(r: Random, margin: Float): FloatArray {
        if (isRing && strips.isNotEmpty()) return pointFromUnit(r.nextFloat(), r.nextFloat(), 1f, 0f, margin)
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
            val l = holeL - (if (sideL) m else 0f); val t = holeT - (if (sideT) m else 0f)
            val r = holeR + (if (sideR) m else 0f); val b = holeB + (if (sideB) m else 0f)
            if (x > l && x < r && y > t && y < b) {
                // out of the middle, towards the nearest strip that is on
                val a = if (sideL) x - l else Float.MAX_VALUE
                val bb = if (sideR) r - x else Float.MAX_VALUE
                val c = if (sideT) y - t else Float.MAX_VALUE
                val d = if (sideB) b - y else Float.MAX_VALUE
                val k = min(min(a, bb), min(c, d))
                when (k) {
                    a -> dx -= 1f + a / m
                    bb -> dx += 1f + bb / m
                    c -> dy -= 1f + c / m
                    else -> dy += 1f + d / m
                }
            }
        }
        pushX = dx
        pushY = dy
    }

    /** "along the edges": a plant that floated to the middle is drawn back to the nearest edge that is on */
    private fun edgePull(p: Plant, dt: Float) {
        if (settings.plantPlace != 1 || isRing || settings.side) return
        val a = if (sideL) p.x - left else Float.MAX_VALUE
        val b = if (sideR) right - p.x else Float.MAX_VALUE
        val c = if (sideT) p.y - top else Float.MAX_VALUE
        val d = if (sideB) bottom - p.y else Float.MAX_VALUE
        val k = min(min(a, b), min(c, d))
        if (k < p.radius + min(width, height) * 0.1f) return
        val f = density * 6f * dt
        when (k) { a -> p.vx -= f; b -> p.vx += f; c -> p.vy -= f; else -> p.vy += f }
    }

    /** the wind moves what floats, and leans on what is rooted */
    private fun blow(p: Plant, dt: Float) {
        val k = density * dt * (if (p.type.floating) 13f else 3f)
        if (p.type.floating) { p.x += weather.windX * k; p.y += weather.windY * k }
        else { p.vx += weather.windX * k; p.vy += weather.windY * k }
    }

    /** keep a plant's middle inside the area; it may hang over the outer edge by [slack] */
    private fun keepIn(p: Plant) {
        val r = p.radius
        // may hang over the edge a little, never past the hidden margin (so it is never cut)
        val o = max(0f, r - min(r * 0.6f, slack * 0.65f))
        val x0 = left + o; val x1 = right - o; val y0 = top + o; val y1 = bottom - o
        p.x = if (x0 < x1) p.x.coerceIn(x0, x1) else (left + right) / 2f
        p.y = if (y0 < y1) p.y.coerceIn(y0, y1) else (top + bottom) / 2f
        if (isRing && p.x > holeL && p.x < holeR && p.y > holeT && p.y < holeB) {
            val a = if (sideL) p.x - holeL else Float.MAX_VALUE
            val b = if (sideR) holeR - p.x else Float.MAX_VALUE
            val c = if (sideT) p.y - holeT else Float.MAX_VALUE
            val d = if (sideB) holeB - p.y else Float.MAX_VALUE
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
        val seed = settings.fishSeed
        if (settings.mix == 0) {
            // even mix: groups take turns (koi, goldfish, tropical, ...), then the types inside each group
            val key = "${on.joinToString(",") { it.id }}|${settings.count}|$seed|${settings.randomShares}"
            if (key != assignKey) {
                assignKey = key
                val groups = on.map { it.group }.distinct()
                val gCount = IntArray(groups.size)
                val sCount = IntArray(on.size)
                assign = Array(settings.count) { n ->
                    var g = 0
                    var gk = -Float.MAX_VALUE
                    for (k in groups.indices) {
                        // Randomize: each group gets its own random share
                        val share = if (settings.randomShares) 0.25f + 2f * unit(hash(seed, 8000, groups[k].hashCode())) else 1f
                        val score = -gCount[k] * 10f / share + unit(hash(seed, n, 7000 + k))
                        if (score > gk) { gk = score; g = k }
                    }
                    gCount[g]++
                    var best = 0
                    var bestKey = -Float.MAX_VALUE
                    for ((k, sp) in on.withIndex()) {
                        if (sp.group != groups[g]) continue
                        val score = -sCount[k] * 10f + unit(hash(seed, n, 100 + Fishes.all.indexOf(sp)))
                        if (score > bestKey) { bestKey = score; best = k }
                    }
                    sCount[best]++
                    on[best]
                }
            }
            return assign.getOrElse(i) { on[0] }
        }
        var best = on[0]
        var bestKey = -1f
        for ((k, sp) in Fishes.all.withIndex()) {
            if (sp !in on) continue
            val key = unit(hash(seed, i, 100 + k)).pow(1f / sp.weight)
            if (key > bestKey) { bestKey = key; best = sp }
        }
        return best
    }

    private fun lengthFor(i: Int, sp: Species): Float {
        val r1 = unit(hash(settings.fishSeed, i, 1))
        val r2 = unit(hash(settings.fishSeed, i, 2))
        val s = settings
        var t = sp.lenMin + (sp.lenMax - sp.lenMin) * r1
        if (s.sizeStyle == 1 && sp.kind != Kind.SERPENT) {
            // similar sizes: small types are drawn bigger, big types a bit smaller
            val mid = (sp.lenMin + sp.lenMax) / 2f
            t = t / mid.pow(0.8f)
        }
        val len = baseLen * t * (s.sizeMin + (s.sizeMax - s.sizeMin) * r2)
        return max(len, baseLen * 0.46f * s.sizeMin)
    }

    /** what is swimming now, e.g. "2 Kohaku koi, 1 Betta" */
    fun summary(): String = fish.groupingBy { it.species.label }.eachCount().entries
        .sortedByDescending { it.value }.joinToString(", ") { "${it.value} ${it.key}" }

    private fun lookFor(i: Int, sp: Species): FishLook {
        val r = Random(hash(settings.fishSeed, i, 3))
        val cols = settings.colors
        val l = if (cols == null) sp.looks(r) else Looks.tinted(sp, cols, r)
        val own = settings.typeColors[sp.id] ?: return l
        // your own colors for this type (fins stay as see-through as they were)
        fun pick(k: Int, old: Int) = if (own[k] == 0) old else if (k < 3 || old == 0) own[k] or 0xFF000000.toInt() else (own[k] and 0x00FFFFFF) or (old and 0xFF000000.toInt())
        return FishLook(pick(0, l.body), pick(3, l.fin), pick(1, l.mark), pick(2, l.mark2), pick(3, l.tail))
    }

    private fun syncFish() {
        if (width <= 2f) return
        val s = settings
        val newLookKey = "${s.palette}|${AquaSettings.encode(s.custom)}|${s.typeColors}"
        val recolor = newLookKey != lookKey
        lookKey = newLookKey
        visitorFish?.let { fish.remove(it) }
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
                    seed = hash(settings.fishSeed, i, 4).toInt(),
                )
                if (i < fish.size) fish[i] = f else fish.add(f)
            }
        }
        visitorFish?.let { fish.add(it) }
    }

    private fun syncPlants() {
        val s = settings
        val key = "${s.plantCount}|${s.plantTypes.joinToString(",")}|${s.plantSeed}"
        if (key == plantKey) return
        plantKey = key
        plants.clear()
        if (s.plantCount > 0 && s.plantTypes.isNotEmpty()) {
            val born = AquaSettings.plantBirths(ctx, s.plantCount)
            for (i in 0 until s.plantCount) {
                var best = s.plantTypes[0]
                var bestKey = -1f
                for (t in s.plantTypes) {
                    val k = unit(hash(s.plantSeed, 5000 + i, t.ordinal)).pow(1f / t.weight)
                    if (k > bestKey) { bestKey = k; best = t }
                }
                plants.add(
                    Plant(
                        best,
                        unit(hash(s.plantSeed, 5000 + i, 50)),
                        unit(hash(s.plantSeed, 5000 + i, 51)),
                        if (best == PlantType.PETALS) 1f else unit(hash(s.plantSeed, 5000 + i, 52)),
                        unit(hash(s.plantSeed, 5000 + i, 53)),
                        0.65f + 0.7f * unit(hash(s.plantSeed, 5000 + i, 54)),
                        hash(s.plantSeed, 5000 + i, 55).toInt(),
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
        lotus.addAll(plants.filter { it.type.tall })
        hardPlants.clear()
        hardPlants.addAll(plants.filter { it.type.hard })
        placePlants()
    }

    private fun fullRadius(p: Plant) = plantBase * p.type.scale * p.sizeRand * settings.plantSize

    /** put plants on their home spots; lotus leaves are moved apart so they never overlap */
    private var plantPlaceNow = 0
    private fun placePlants() {
        plantPlaceNow = settings.plantPlace
        if (width <= 2f) return
        for (p in plants) {
            val pt = pointFromUnit(p.u, p.v, if (plantPlaceNow == 1) 0f else p.edge, p.side, fullRadius(p) * 0.4f)
            p.ax = pt[0]; p.ay = pt[1]
            p.x = p.ax; p.y = p.ay; p.vx = 0f; p.vy = 0f
            p.placed = true
        }
        repeat(60) {
            for (i in hardPlants.indices) for (j in i + 1 until hardPlants.size) {
                val a = hardPlants[i]; val b = hardPlants[j]
                if (a.type != b.type && (a.type == PlantType.LOTUS || b.type == PlantType.LOTUS)) continue
                val need = fullRadius(a) + fullRadius(b) + density
                var dx = b.ax - a.ax; var dy = b.ay - a.ay
                var d = hypot(dx, dy)
                if (d < 0.01f) { dx = 1f; dy = 0f; d = 1f }
                if (d < need) {
                    val k = (need - d) / 2f / d
                    a.ax -= dx * k; a.ay -= dy * k; b.ax += dx * k; b.ay += dy * k
                }
            }
            for (p in hardPlants) { p.x = p.ax; p.y = p.ay; p.update(0f, this); keepIn(p); p.ax = p.x; p.ay = p.y }
        }
    }

    private fun syncDecor() {
        val s = settings
        val key = "${s.decorCount}|${s.decorTypes.joinToString(",")}|${s.floorSeed}"
        if (key == decorKey) return
        decorKey = key
        decor.clear()
        if (s.decorCount == 0 || s.decorTypes.isEmpty()) return
        for (i in 0 until s.decorCount) {
            var best = s.decorTypes[0]
            var bestKey = -1f
            for (t in s.decorTypes) {
                val k = unit(hash(s.floorSeed, 9000 + i, t.ordinal)).pow(1f / t.weight)
                if (k > bestKey) { bestKey = k; best = t }
            }
            decor.add(Decor(best, unit(hash(s.floorSeed, 9000 + i, 50)), unit(hash(s.floorSeed, 9000 + i, 51)),
                unit(hash(s.floorSeed, 9000 + i, 53)), 0.6f + 0.8f * unit(hash(s.floorSeed, 9000 + i, 54)), hash(s.floorSeed, 9000 + i, 55).toInt()))
        }
        placeDecor()
    }

    private var decorPlaceKey = ""

    /**
     * Rocks and corals along the edges (or anywhere), spread out so they don't pile up.
     * Along the edges they sit right on the edge line, partly past it (cut there, like the tank wall).
     */
    private fun placeDecor() {
        if (width <= 2f) return
        decorPlaceKey = "${settings.decorPlace}|${settings.decorSize}|${settings.decorHang}"
        val edgeOnly = settings.decorPlace == 0
        val hang = settings.decorHang / 100f
        // edges: (x0, y0, x1, y1, inward x, inward y)
        val edges = ArrayList<FloatArray>()
        if (isRing) {
            if (sideT) edges.add(floatArrayOf(left, top, right, top, 0f, 1f))
            if (sideB) edges.add(floatArrayOf(left, bottom, right, bottom, 0f, -1f))
            if (sideL) edges.add(floatArrayOf(left, top, left, bottom, 1f, 0f))
            if (sideR) edges.add(floatArrayOf(right, top, right, bottom, -1f, 0f))
        } else {
            if (sideT) edges.add(floatArrayOf(left, top, right, top, 0f, 1f))
            if (sideB) edges.add(floatArrayOf(left, bottom, right, bottom, 0f, -1f))
            if (sideL) edges.add(floatArrayOf(left, top, left, bottom, 1f, 0f))
            if (sideR) edges.add(floatArrayOf(right, top, right, bottom, -1f, 0f))
        }
        var total = 0f
        for (e in edges) total += hypot(e[2] - e[0], e[3] - e[1])
        for (d in decor) {
            d.update(this)
            if (edgeOnly && total > 0f) {
                var pos = d.u * total
                var e = edges.last()
                for (ed in edges) { val len = hypot(ed[2] - ed[0], ed[3] - ed[1]); if (pos <= len) { e = ed; break }; pos -= len }
                val len = max(1f, hypot(e[2] - e[0], e[3] - e[1]))
                // around the edge, a little past it at most (never further than the hidden margin)
                val inward = max(d.radius * (1f - 2f * hang) + d.v * d.radius * 0.5f, d.radius - slack * 0.85f)
                d.edge = e
                d.inward = inward
                d.x = e[0] + (e[2] - e[0]) * pos / len + e[4] * inward
                d.y = e[1] + (e[3] - e[1]) * pos / len + e[5] * inward
            } else {
                d.edge = null
                val pt = pointFromUnit(d.u, d.v, 1f, d.side, d.radius * 0.6f)
                d.x = pt[0]; d.y = pt[1]
            }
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
                val e = d.edge
                if (e != null) {
                    // stay on the edge line: only slide along it
                    if (e[4] != 0f) d.x = e[0] + e[4] * d.inward else d.y = e[1] + e[5] * d.inward
                    d.x = d.x.coerceIn(left - d.radius, right + d.radius); d.y = d.y.coerceIn(top - d.radius, bottom + d.radius)
                } else {
                    d.x = d.x.coerceIn(left, right); d.y = d.y.coerceIn(top, bottom)
                    if (isRing && d.x > holeL && d.x < holeR && d.y > holeT && d.y < holeB) {
                        val pt = randomPoint(Random(d.seed), d.radius * 0.6f); d.x = pt[0]; d.y = pt[1]
                    }
                }
            }
        }
    }

    fun plantCount() = plants.count { it.type != PlantType.PETALS }
    fun plantList(): List<Plant> = drawPlants
    fun decorList(): List<Decor> = decor
    val side get() = settings.side

    /** side view: only the plants move here (fish and the rest are moved by the tank) */
    fun updatePlants(dt: Float) {
        time += dt
        now = System.currentTimeMillis()
        if (fish.size != settings.count) syncFish()
        for (p in plants) { p.update(dt, this); edgePull(p, dt); blow(p, dt) }
        separatePlants(dt)
        for (p in plants) keepIn(p)
        for (d in decor) d.update(this)
    }

    /** push plants away from a finger at x (and y; null = only sideways, for the side view) */
    fun pushPlants(x: Float, y: Float?, power: Int) {
        for (p in plants) {
            val py = y ?: p.y
            p.push(x, py, power, density)
            if (y == null) p.vy = 0f
        }
    }

    /** moving light patterns on what is already drawn in the current layer (SRC_ATOP) */
    private val atop = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)

    /** light lines over all the water (not only on what is drawn), slow and faint */
    fun waterLight(c: Canvas, amount: Int) {
        val k = (1f - 0.75f * night) * (1f - 0.7f * weather.clouds)
        c.save()
        c.clipRect(left, if (side) (life.tank?.surface ?: top) else top, right, bottom)
        if (isRing) c.clipOutRect(holeL, holeT, holeR, holeB)
        light(c, left, top, right, bottom, (amount * 6 * k).toInt(), null)
        c.restore()
    }

    fun light(c: Canvas, l: Float, t: Float, r: Float, b: Float, alpha: Int, mode: android.graphics.Xfermode? = atop) {
        caustic()
        causticPaint.xfermode = mode
        causticPaint.alpha = alpha.coerceIn(0, 120)
        val k = density * 1.2f
        for (layer in 0..1) {
            causticM.reset()
            causticM.setScale(k * (if (layer == 0) 1f else 1.37f), k * (if (layer == 0) 1f else 1.37f))
            causticM.postTranslate(time * density * (if (layer == 0) 9f else -6f), time * density * (if (layer == 0) 5f else 8f))
            causticPaint.shader.setLocalMatrix(causticM)
            c.drawRect(l, t, r, b, causticPaint)
        }
    }
    private fun plantAt(k: Int): Plant {
        var j = 0
        for (p in plants) { if (p.type == PlantType.PETALS) continue; if (j == k) return p; j++ }
        return plants[0]
    }
    fun plantX(k: Int) = plantAt(k).let { it.x + cos(it.seed.toFloat()) * it.radius * 0.8f }
    fun plantY(k: Int) = plantAt(k).let { it.y + sin(it.seed.toFloat()) * it.radius * 0.8f }

    // ================================================================ touches

    /** a finger touched the water at (x, y) */
    private var lastFx = 0L

    /** touch effects (ripple, scare, push) at most once per cooldown, to keep it light */
    private fun fxReady(): Boolean {
        val t = android.os.SystemClock.uptimeMillis()
        if (t - lastFx < settings.touchCooldown) return false
        lastFx = t
        return true
    }

    private var lastCall = 0L

    /**
     * A tap calls the fish. Each one answers after its own moment: near and bold fish first, far and
     * shy ones later. While you only use your phone ([play] = false) they come at most every 6 s.
     * (The delays are adapted from Nagomi by Mayank Kadam, see Schools.kt.)
     */
    private fun call(x: Float, y: Float, play: Boolean) {
        val t = android.os.SystemClock.uptimeMillis()
        if (!play && t - lastCall < 6000) return
        lastCall = t
        val far = hypot(width, height) * 0.65f
        for (f in fish) f.call(x, y, far, settings.touchStyle == 2)
    }

    fun touchDown(x: Float, y: Float, play: Boolean = true) {
        val s = settings
        fingerX = x; fingerY = y
        fingerDown = s.reactTouch
        if (!inside(x, y) && !nearArea(x, y)) return
        if (!fxReady()) return
        if (s.reactTouch) schools.scare(x, y)
        if (s.reactTouch && s.touchStyle != 2) {
            // a tap scares the fish that are very close (all of them further away in "flee")
            for (f in fish) if (hypot(f.x - x, f.y - y) < f.length * (if (s.touchStyle == 1) 3.5f else 1.6f)) f.startle(x, y, true, this)
        }
        if (s.reactTouch && s.tapCall && s.touchStyle != 1) call(x, y, play)
        if (s.touchRipple) ripple(x, y, density * 32f, attract = s.touchStyle != 1 && !s.tapCall)
        if (s.plantPush) for (p in plants) p.push(x, y, s.plantPushPower, density)
    }

    private var lastPushX = 0f
    private var lastPushY = 0f

    fun touchMove(x: Float, y: Float) {
        fingerX = x; fingerY = y
        val s = settings
        if (s.plantPush && hypot(x - lastPushX, y - lastPushY) > density * 8f && fxReady()) {
            lastPushX = x; lastPushY = y
            for (p in plants) p.push(x, y, (s.plantPushPower + 1) / 2, density)
        }
    }

    fun touchUp() {
        fingerDown = false
    }

    private fun nearArea(x: Float, y: Float) = x > left - slack && x < right + slack && y > top - slack && y < bottom + slack

    // ================================================================ ripples / particles / food

    private val RP = 40
    private val rpX = FloatArray(RP); private val rpY = FloatArray(RP); private val rpAge = FloatArray(RP)
    private val rpMax = FloatArray(RP); private val rpOn = BooleanArray(RP)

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

    /** a body goes through the surface: rings and drops flying off in small arcs */
    fun splash(x: Float, y: Float, len: Float, dir: Float, power: Float) {
        ripple(x, y, len * (0.45f + 0.75f * power), attract = false)
        schools.scare(x, y, len * 3f)
        if (power > 0.5f) ripple(x, y, len * 0.45f * power, attract = false)
        repeat((5 + 11 * power).toInt()) {
            val i = ptNext
            particle(x, y, 0xFFE8F6FF.toInt(), DROP, density * (1.3f + rnd.nextFloat() * 1.9f))
            val a = dir + (rnd.nextFloat() - 0.5f) * 4.4f
            val v = len * (0.35f + rnd.nextFloat() * 0.75f) * (0.5f + 0.5f * power)
            ptVx[i] = cos(a) * v; ptVy[i] = sin(a) * v
            ptLife[i] = 0.45f + rnd.nextFloat() * 0.4f
        }
    }

    /**
     * How the ripples move the water at (x, y): out[0], out[1] = slope (which way it tilts),
     * returns the height (about -1..1). Floating things bob and tilt with it.
     */
    fun wave(x: Float, y: Float, reach: Float, out: FloatArray): Float {
        var h = 0f
        out[0] = 0f; out[1] = 0f
        val life = rippleLife
        for (i in rpOn.indices) if (rpOn[i]) {
            val t = rpAge[i] / life
            // the push goes on further than the ring you see
            val r = rpMax[i] * (0.15f + 1.6f * sqrt(t))
            val dx = x - rpX[i]; val dy = y - rpY[i]
            val dist = hypot(dx, dy)
            val w = rpMax[i] * 0.45f + reach * 0.6f
            val q = (dist - r) / w
            if (q > 1.6f || q < -1.6f) continue
            val k = exp(-q * q * 2f) * (1f - t) * min(1.4f, rpMax[i] / (density * 34f))
            h += k
            val s = -q * k
            if (dist > 1f) { out[0] += dx / dist * s; out[1] += dy / dist * s }
        }
        return h
    }

    /** how far ring [i] has come: its radius now */
    private fun rpRad(i: Int) = rpMax[i] * (0.15f + 0.85f * sqrt((rpAge[i] / rippleLife).coerceIn(0f, 1f)))
    /** how strong ring [i] still is, 0..1.3 (small rings are weaker) */
    private fun rpPow(i: Int): Float { val t = rpAge[i] / rippleLife; return (1f - t * t) * (1f - 0.35f * t) * min(1.3f, rpMax[i] / (density * 30f)) }

    /** where the ripples push a point of a fish at (x, y): soft to both sides of every ring */
    fun bend(x: Float, y: Float, out: FloatArray) {
        out[0] = 0f; out[1] = 0f
        val w = density * 9f
        for (i in rpOn.indices) if (rpOn[i]) {
            val dx = x - rpX[i]; val dy = y - rpY[i]
            val reach = rpMax[i] + w * 2f
            if (abs(dx) > reach || abs(dy) > reach) continue
            val d = max(0.5f, hypot(dx, dy))
            val q = (d - rpRad(i)) / w
            if (q > 2f || q < -2f) continue
            val k = q * exp(-q * q) * 2.33f * density * 4.2f * rpPow(i) / d
            out[0] += dx * k; out[1] += dy * k
        }
    }

    /** how the ripples push one duckweed leaf at (x, y); out[2] = how much it turns. false = no ripple here */
    fun leafPush(x: Float, y: Float, out: FloatArray): Boolean {
        out[0] = 0f; out[1] = 0f; out[2] = 0f
        var hit = false
        val w = density * 10f
        for (i in rpOn.indices) if (rpOn[i]) {
            val dx = x - rpX[i]; val dy = y - rpY[i]
            // the push runs on further than the ring you see
            val r = rpRad(i) * 1.6f
            val d = max(0.5f, hypot(dx, dy))
            val q = (d - r) / w
            if (q > 2.2f || q < -2.2f) continue
            hit = true
            val env = exp(-q * q) * rpPow(i)
            val k = env * (0.55f + q) * density * 6.5f / d
            out[0] += dx * k; out[1] += dy * k
            out[2] += env * 40f
        }
        val l = hypot(out[0], out[1]); val most = density * 9f
        if (l > most) { out[0] *= most / l; out[1] *= most / l }
        return hit
    }

    /** is any ripple passing through this patch of water? */
    fun rippleNear(x: Float, y: Float, radius: Float): Boolean {
        val w = density * 22f + radius
        for (i in rpOn.indices) if (rpOn[i] && abs(hypot(x - rpX[i], y - rpY[i]) - rpRad(i) * 1.6f) < w) return true
        return false
    }

    private val ringPt = FloatArray(2)

    /** pixel looks: every ring bends the dots under it. [m] = pond to picture */
    fun refract(r: Refract, bmp: android.graphics.Bitmap, m: android.graphics.Matrix) {
        val k = m.mapRadius(1f)
        for (i in rpOn.indices) if (rpOn[i]) {
            ringPt[0] = rpX[i]; ringPt[1] = rpY[i]
            m.mapPoints(ringPt)
            val rad = rpRad(i) * k
            r.ring(bmp, ringPt[0], ringPt[1], rad, density * 3.8f * k, min(density * 5.6f * rpPow(i) * k, rad * 0.3f))
        }
    }

    /**
     * The camera looks straight down at the middle of the pond: things that stand up out of the
     * water lean away from the middle, more near the edges. out = shift in px for something [h] px high.
     */
    fun lean(x: Float, y: Float, h: Float, out: FloatArray) {
        if (!settings.depth25) { out[0] = 0f; out[1] = 0f; return }
        val k = h / (max(width, height) * (1.55f - 0.09f * settings.persp))
        out[0] = (x - (left + right) / 2f) * k
        out[1] = (y - (top + bottom) / 2f) * k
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

    /** a pellet the tiny fish may take: the big fish have the first few seconds for themselves */
    fun looseFood(x: Float, y: Float, within: Float): Int {
        var best = -1
        var bd = within
        for (i in fdOn.indices) if (fdOn[i] && fdAge[i] > 2.5f) { val d = hypot(fdX[i] - x, fdY[i] - y); if (d < bd) { bd = d; best = i } }
        return best
    }

    /** all fish burst away in every direction */
    fun scatter() {
        for (f in fish) f.startle(0f, 0f, false, this)
        schools.scareAll()
        repeat(3) { val p = randomPoint(rnd, density * 20f); ripple(p[0], p[1], density * (24f + rnd.nextFloat() * 20f), attract = false) }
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
        if (rnd.nextFloat() < 0.6f) schools.scareAnywhere()
    }

    // ================================================================ step

    /** life around the pond: seasons, visitors, jumps, day colors */
    val life = Life(this)

    val weather = Weather(this)

    /** the schools of tiny fish */
    val schools = Schools(this)

    /** phone tilt (-1..1), moves the water a little */
    var tiltX = 0f
    var tiltY = 0f

    /** a rare fish visiting now (also in [fish], at the end) */
    var visitorFish: Fish? = null
        private set

    fun spawnVisitor(r: Random): Boolean {
        if (visitorFish != null || width <= 2f) return false
        val chosen = settings.species.toSet()
        val pool = Fishes.all.filter { it.group == "Fantasy" && it !in chosen && it.kind != Kind.SERPENT }
            .ifEmpty { Fishes.all.filter { it.group == "Fantasy" } }
        if (pool.isEmpty()) return false
        val sp = pool[r.nextInt(pool.size)]
        val pt = randomPoint(r, baseLen)
        val f = Fish(x = pt[0], y = pt[1], species = sp, length = baseLen * ((sp.lenMin + sp.lenMax) / 2f), look = lookFor(999, sp), seed = r.nextInt())
        f.visitor = true
        f.fade = 0f
        fish.add(f)
        visitorFish = f
        return true
    }

    fun removeVisitor() {
        visitorFish?.let { fish.remove(it) }
        visitorFish = null
    }

    /** keeps the clock, the night and the life around the pond going (both views) */
    fun tickLife(dt: Float) {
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
        weather.update(dt)
        life.update(dt)
    }

    fun update(dt: Float) {
        time += dt
        now = System.currentTimeMillis()
        if (fish.size - (if (visitorFish != null) 1 else 0) != settings.count) syncFish()
        for (f in fish) f.update(dt, this)
        schools.update(dt)
        // the tilted phone: the water (and all in it) drifts a little to the low side
        if (tiltX != 0f || tiltY != 0f) {
            val k = density * 10f * dt
            for (f in fish) { f.x += tiltX * k; f.y += tiltY * k }
            for (p in plants) if (p.type.floating) { p.x += tiltX * k * 1.6f; p.y += tiltY * k * 1.6f }
        }
        for (p in plants) { p.update(dt, this); edgePull(p, dt); blow(p, dt) }
        separatePlants(dt)
        for (p in plants) keepIn(p)
        if (decor.isNotEmpty() && decorPlaceKey != "${settings.decorPlace}|${settings.decorSize}|${settings.decorHang}") placeDecor()
        updateBubbles(dt)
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
                val hard = a.type.hard && b.type.hard && (a.type == b.type || (a.type != PlantType.LOTUS && b.type != PlantType.LOTUS))
                val f = when {
                    hard -> 1f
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

    /** a fish does something fast now (jump, dart, chase): it needs all frames to look smooth */
    fun busy(): Boolean = fish.any { it.jumpT >= 0f || it.runUp > 0f || it.mode == Fish.DART || it.mode == Fish.FLEE || it.mode == Fish.CHASE }

    /** a plant was pushed and moves fast */
    fun plantsPushed(): Boolean = plants.any { kotlin.math.abs(it.vx) + kotlin.math.abs(it.vy) > density * 16f }

    /** call once per frame before the drawing passes */
    fun prepare() {
        // steady order: overlapping fish never snap over each other (lower z = deeper = drawn first)
        Layering.update(order, fish, { -it.z }) { a, b -> Layering.near(a.x, a.y, a.length * 0.6f, b.x, b.y, b.length * 0.6f) }
        for (f in order) f.shape(this)
    }

    // ---- pond floor: deep water look, light patterns, bubbles

    private val bbX = FloatArray(40); private val bbY = FloatArray(40); private val bbAge = FloatArray(40)
    private val bbLife = FloatArray(40); private val bbOn = BooleanArray(40)

    private fun updateBubbles(dt: Float) {
        val s = settings
        if (s.bubbles > 0 && decor.isNotEmpty() && rnd.nextFloat() < s.bubbles * 0.12f * dt) {
            val d = decor[rnd.nextInt(decor.size)]
            if (d.type == DecorType.ROCK || d.type == DecorType.MOSS || d.type == DecorType.ANEMONE || d.type == DecorType.CORAL) {
                for (i in bbOn.indices) if (!bbOn[i]) {
                    bbOn[i] = true; bbAge[i] = 0f; bbLife[i] = 1.6f + rnd.nextFloat() * 1.4f
                    bbX[i] = d.x + (rnd.nextFloat() - 0.5f) * d.radius * 0.6f
                    bbY[i] = d.y + (rnd.nextFloat() - 0.5f) * d.radius * 0.6f
                    break
                }
            }
        }
        for (i in bbOn.indices) if (bbOn[i]) {
            bbAge[i] += dt
            bbX[i] += sin(time * 3f + i) * density * 4f * dt
            if (bbAge[i] > bbLife[i]) {
                bbOn[i] = false
                if (inside(bbX[i], bbY[i])) ripple(bbX[i], bbY[i], density * 10f, attract = false)
            }
        }
    }

    private var causticTile: android.graphics.Bitmap? = null
    private val causticPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val causticM = android.graphics.Matrix()
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** a tile of soft light lines, like sunlight through moving water (made once) */
    private fun caustic(): android.graphics.Bitmap {
        causticTile?.let { return it }
        val n = 128
        val small = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(small)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND }
        val r = Random(69)
        val path = android.graphics.Path()
        repeat(14) {
            val y0 = r.nextFloat() * n
            val a = r.nextFloat() * 6f
            path.rewind()
            for (k in -1..3) {
                for (x in 0..n step 4) {
                    val yy = y0 + sin(x / n.toFloat() * 6.283f * 2f + a) * 9f
                    if (x == 0) path.moveTo(x.toFloat(), yy + k * n) else path.lineTo(x.toFloat(), yy + k * n)
                }
            }
            p.alpha = 90 + r.nextInt(120)
            c.save(); c.rotate(r.nextFloat() * 180f, n / 2f, n / 2f); c.drawPath(path, p); c.restore()
        }
        // blur a little: down and up again
        val big = android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createScaledBitmap(small, n / 2, n / 2, true), n * 2, n * 2, true)
        causticTile = big
        causticPaint.shader = android.graphics.BitmapShader(big, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
        return big
    }

    /** the pond floor: rocks, coral, shells, under the fish (one see-through piece) */
    fun drawFloor(c: Canvas) {
        if (decor.isEmpty()) return
        val s = settings
        c.save()
        val fo = s.floorOpacity
        if (fo < 0.99f) c.saveLayerAlpha(left - slack, top - slack, right + slack, bottom + slack, (fo * 255).toInt())
        val light = s.caustics > 0 && !art
        if (light) c.saveLayer(left - slack, top - slack, right + slack, bottom + slack, null)
        for (d in decor) d.draw(c, this)
        if (light) {
            // moving light only on the floor things (SRC_ATOP keeps it off the empty water)
            light(c, left - slack, top - slack, right + slack, bottom + slack, s.caustics * 9)
            c.restore()
        }
        if (fo < 0.99f) c.restore()
        c.restore()
        // bubbles rising from the bottom
        for (i in bbOn.indices) if (bbOn[i]) {
            val t = bbAge[i] / bbLife[i]
            val r = density * (1.2f + 2.4f * t)
            bubblePaint.color = Color.WHITE
            bubblePaint.strokeWidth = if (art) artPx else max(1f, density * 0.7f)
            bubblePaint.alpha = (160 * (if (t < 0.2f) t / 0.2f else 1f - (t - 0.2f) / 0.8f * 0.6f)).toInt().coerceIn(0, 255)
            c.drawCircle(bbX[i], bbY[i], r, bubblePaint)
        }
    }

    /** shadow direction (screen space angle + any turn of the screen) */
    var shadowTurn = 0f
    fun shadowVec(k: Float, out: FloatArray) {
        val a = Math.toRadians(settings.shadowAngle.toDouble()).toFloat() + shadowTurn
        out[0] = cos(a) * k * 1.17f
        out[1] = sin(a) * k * 1.17f
    }
    private val sv = FloatArray(2)

    /** fish silhouettes for the shadow, already moved by the shadow distance (higher = further) */
    fun drawFishShadows(c: Canvas, p: Paint) {
        val d = settings.shadowDist * density
        for (f in order) {
            val lift = if (f.jumpT >= 0f) max(0f, f.midHeight() / f.length) else 0f
            shadowVec(d * (0.4f + 0.8f * f.z + 4f * lift), sv)
            c.save()
            c.translate(sv[0], sv[1])
            val k = depthScale(f)
            if (k != 1f) c.scale(k, k, f.x, f.y)
            f.drawShadow(c, p)
            c.restore()
        }
        // tiny fish swim close to the surface of their own little shadow
        shadowVec(d * 0.55f, sv)
        c.save(); c.translate(sv[0], sv[1]); schools.drawShadows(c, p); c.restore()
    }

    /** plant silhouettes for the shadow (lotus leaves and flowers stand higher, so further away) */
    fun drawPlantShadows(c: Canvas, p: Paint) {
        val d = settings.shadowDist * density
        for (pl in drawPlants) {
            shadowVec(d * (1.15f + 0.12f * pl.type.layer), sv)
            c.save()
            c.translate(sv[0], sv[1])
            pl.draw(c, this, true)
            c.restore()
        }
        for (pl in lotus) {
            shadowVec(d * (if (pl.type == PlantType.LOTUS || pl.type == PlantType.HYACINTH) 2.1f else 1.5f), sv)
            c.save()
            c.translate(sv[0], sv[1])
            pl.draw(c, this, true, 1)
            c.restore()
        }
    }

    /** 2.5D: a deep fish looks a little smaller than one near the surface */
    fun depthScale(f: Fish) = if (settings.depth25 && f.species.kind == Kind.FISH) 0.8f + 0.22f * f.z else 1f

    fun drawFish(c: Canvas, fill: Paint, stroke: Paint) {
        for (f in order) if (f.jumpT < 0f) {
            val k = depthScale(f)
            if (k != 1f) { c.save(); c.scale(k, k, f.x, f.y); f.draw(c, fill, stroke, this); c.restore() }
            else f.draw(c, fill, stroke, this)
        } else drawJumper(c, f, fill, stroke, true)
        schools.draw(c, fill)
    }

    /**
     * A fish jumping out of the water: the part above the surface is drawn over the plants, the part
     * still under it ([under] = true) with the other fish. The head comes out first and dives in first.
     */
    fun drawJumper(c: Canvas, f: Fish, fill: Paint, stroke: Paint, under: Boolean = false) {
        val i = f.waterline()
        if (i < 0 && f.headOut() == under) return
        val k = depthScale(f)
        c.save()
        c.scale(k, k, f.x, f.y)
        if (i >= 0) {
            val far = f.length * 4f
            val deg = f.lineAngle(i) * 57.29578f
            c.translate(f.lineX(i), f.lineY(i))
            c.rotate(deg)
            // the head side of the waterline, or the tail side
            if (f.headOut() != under) c.clipRect(0f, -far, far, far) else c.clipRect(-far, -far, 0f, far)
            c.rotate(-deg)
            c.translate(-f.lineX(i), -f.lineY(i))
        }
        f.draw(c, fill, stroke, this)
        c.restore()
    }

    /** everything above the fish: sparkles and food */
    fun drawTop(c: Canvas, fill: Paint, stroke: Paint) {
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
            } else if (ptType[i] == DROP) {
                // a drop flies up toward you and falls back: bigger in the middle of its way
                val q = ptAge[i] / ptLife[i]
                val up = 4f * q * (1f - q)
                fill.alpha = 210
                c.drawCircle(ptX[i], ptY[i] - up * density * 9f, r * (0.45f + 0.7f * up), fill)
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
    }

    /** the rings on the surface (fainter when they also bend what is under them) */
    fun drawRipples(c: Canvas, stroke: Paint) {
        weather.drawRings(c, stroke)
        val life = rippleLife
        val soft = settings.rippleBend
        for (i in rpOn.indices) if (rpOn[i]) {
            val t = (rpAge[i] / life).coerceIn(0f, 1f)
            val r = rpMax[i] * (0.15f + 0.85f * sqrt(t))
            stroke.color = Color.WHITE
            stroke.strokeWidth = if (art) artPx else max(1f, density * 1.1f * (1f - t))
            stroke.alpha = ((if (soft) 80 else 110) * (1f - t) * (1f - t)).toInt()
            c.drawCircle(rpX[i], rpY[i], r, stroke)
            if (soft) continue
            stroke.alpha = (60 * (1f - t) * (1f - t)).toInt()
            c.drawCircle(rpX[i], rpY[i], r * 0.65f, stroke)
        }
    }

    /** plants float on the surface, above the fish; lotus leaves and then lotus flowers on top */
    fun drawPlants(c: Canvas) {
        for (pl in drawPlants) pl.draw(c, this, false)
        for (pl in lotus) pl.draw(c, this, false, 1)
    }

    companion object {
        const val SPARK = 0
        const val EMBER = 1
        const val DROP = 2
    }
}
