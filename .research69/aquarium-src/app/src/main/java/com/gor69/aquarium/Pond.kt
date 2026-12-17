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
 * Everything in the water: fish, plants, ripples, sparkles and food.
 *
 * Fish and plants are made from fixed "genes" (from a seed saved once), so the same fish come back
 * every time and changing a setting never swaps one fish for another: a size change resizes them,
 * a color change recolors them, a fish type that is turned off is replaced only for those fish.
 */
class Pond(private val ctx: Context) {
    val density = ctx.resources.displayMetrics.density
    var settings: AquaSettings = AquaSettings.load(ctx)
        private set

    val fish = ArrayList<Fish>()
    private val order = ArrayList<Fish>()
    private val plants = ArrayList<Plant>()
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

    val baseLen get() = density * 46f
    val plantBase get() = density * 48f
    var pixel = false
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

    // finger (preview only)
    var fingerDown = false
    var fingerX = 0f
    var fingerY = 0f

    private var lookKey = ""
    private var plantKey = ""

    fun setSettings(s: AquaSettings) {
        settings = s
        syncFish()
        syncPlants()
    }

    fun setBounds(l: Float, t: Float, r: Float, b: Float) {
        val changed = l != left || t != top || r != right || b != bottom
        left = l; top = t; right = max(l + 1f, r); bottom = max(t + 1f, b)
        if (changed) {
            for (f in fish) {
                if (f.x < left || f.x > right || f.y < top || f.y > bottom) {
                    f.x = left + rnd.nextFloat() * width
                    f.y = top + rnd.nextFloat() * height
                }
            }
            syncFish()
        }
    }

    // ================================================================ population

    private fun hash(a: Long, b: Int, c: Int): Long {
        var h = a xor (b.toLong() * -0x61c8864680b583ebL) xor (c.toLong() * 0x5851f42d4c957f2dL)
        h = (h xor (h ushr 33)) * -0xae502812aa7333L
        h = (h xor (h ushr 33)) * -0x3b314601e57a13adL
        return h xor (h ushr 33)
    }

    private fun unit(h: Long) = ((h ushr 11).toDouble() / (1L shl 53).toDouble()).toFloat().coerceIn(1e-6f, 1f)

    /** which fish type fish number [i] is: its favourite among the types that are turned on */
    private fun speciesFor(i: Int): Species {
        val on = settings.species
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
        return baseLen * (sp.lenMin + (sp.lenMax - sp.lenMin) * r1) * (s.sizeMin + (s.sizeMax - s.sizeMin) * r2)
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
                val f = Fish(
                    x = old?.x ?: (left + len + rnd.nextFloat() * (width - 2 * len).coerceAtLeast(1f)),
                    y = old?.y ?: (top + len + rnd.nextFloat() * (height - 2 * len).coerceAtLeast(1f)),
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
        if (s.plantCount == 0 || s.plantTypes.isEmpty()) return
        val born = AquaSettings.plantBirths(ctx, s.plantCount)
        for (i in 0 until s.plantCount) {
            var best = s.plantTypes[0]
            var bestKey = -1f
            for (t in s.plantTypes) {
                val k = unit(hash(s.popSeed, 5000 + i, t.ordinal)).pow(1f / t.weight)
                if (k > bestKey) { bestKey = k; best = t }
            }
            val u = unit(hash(s.popSeed, 5000 + i, 50))
            val v = unit(hash(s.popSeed, 5000 + i, 51))
            var rx = u
            var ry = v
            // most plants float near the edges, like a real pond
            val e = unit(hash(s.popSeed, 5000 + i, 52))
            if (best != PlantType.PETALS && e < 0.75f) {
                val side = unit(hash(s.popSeed, 5000 + i, 53))
                when {
                    side < 0.25f -> rx = u * 0.18f
                    side < 0.5f -> rx = 1f - u * 0.18f
                    side < 0.75f -> ry = v * 0.14f
                    else -> ry = 1f - v * 0.14f
                }
            }
            plants.add(
                Plant(best, rx, ry, 0.65f + 0.7f * unit(hash(s.popSeed, 5000 + i, 54)), hash(s.popSeed, 5000 + i, 55).toInt(), born.getOrElse(i) { now }),
            )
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

    // ================================================================ ripples / particles / food

    private val rpX = FloatArray(24); private val rpY = FloatArray(24); private val rpAge = FloatArray(24)
    private val rpMax = FloatArray(24); private val rpOn = BooleanArray(24)

    fun ripple(x: Float, y: Float, size: Float) {
        if (!settings.ripples) return
        for (i in rpOn.indices) if (!rpOn[i]) { rpOn[i] = true; rpX[i] = x; rpY[i] = y; rpAge[i] = 0f; rpMax[i] = size; return }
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
        ripple(x, y, density * 26f)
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
        ripple(x, y, density * 14f)
    }

    /** tap on the glass: [hasPoint] false = somewhere on the screen (we don't know where) */
    fun startle(x: Float, y: Float, hasPoint: Boolean) {
        for (f in fish) {
            if (hasPoint) { if (hypot(f.x - x, f.y - y) < f.length * 4f) f.startle(x, y, true, this) }
            else if (rnd.nextFloat() < 0.6f) f.startle(0f, 0f, false, this)
        }
        if (hasPoint) ripple(x, y, density * 30f)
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

        // random ripples, like fish touching the surface
        if (settings.ripples && rnd.nextFloat() < settings.rippleRate / 60f * dt) {
            ripple(left + rnd.nextFloat() * width, top + rnd.nextFloat() * height, density * (16f + rnd.nextFloat() * 30f))
        }
        for (i in rpOn.indices) if (rpOn[i]) { rpAge[i] += dt; if (rpAge[i] > 2.4f) rpOn[i] = false }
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

    // ================================================================ draw

    /** call once per frame before the shadow and scene passes */
    fun prepare() {
        order.clear()
        order.addAll(fish)
        order.sortBy { it.z }
        for (f in order) f.shape()
    }

    /** silhouettes for the shadow, already moved by the shadow distance */
    fun drawShadows(c: Canvas, p: Paint) {
        val d = settings.shadowDist * density
        for (f in order) {
            val k = d * (0.4f + 0.8f * f.z)
            c.save()
            c.translate(k * 0.6f, k)
            f.drawShadow(c, p)
            c.restore()
        }
        val k = d * 1.25f
        c.save()
        c.translate(k * 0.6f, k)
        for (pl in plants) pl.draw(c, this, true)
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
        for (i in rpOn.indices) if (rpOn[i]) {
            val t = rpAge[i] / 2.4f
            val r = rpMax[i] * (0.15f + 0.85f * sqrt(t))
            stroke.color = Color.WHITE
            stroke.strokeWidth = max(1f, density * 1.1f * (1f - t))
            stroke.alpha = (110 * (1f - t) * (1f - t)).toInt()
            c.drawCircle(rpX[i], rpY[i], r, stroke)
            stroke.alpha = (60 * (1f - t) * (1f - t)).toInt()
            c.drawCircle(rpX[i], rpY[i], r * 0.65f, stroke)
        }
        // plants float on the surface, above the fish
        for (pl in plants) pl.draw(c, this, false)
    }

    companion object {
        const val SPARK = 0
        const val EMBER = 1

        @Suppress("unused")
        private fun near(a: Float, b: Float) = abs(a - b) < 0.5f
    }
}
