package com.gor69.aquarium

import kotlin.math.abs

/**
 * Keeps the drawing order of swimmers steady.
 * Sorting by depth every frame makes two fish that overlap "snap" over each other the moment
 * their depths cross. Here the old order is kept and two neighbours only change places when
 * they no longer overlap, so one fish really passes under the other.
 */
object Layering {
    /**
     * [order] is last frame's order (back to front), [now] the swimmers this frame.
     * [depth] bigger = further back. [overlap] true while the two touch on screen.
     */
    fun <T> update(order: MutableList<T>, now: List<T>, depth: (T) -> Float, overlap: (T, T) -> Boolean) {
        // drop the ones that left, put new ones at their place by depth
        order.retainAll(now.toSet())
        for (t in now) if (!order.contains(t)) {
            val d = depth(t)
            var i = 0
            while (i < order.size && depth(order[i]) > d) i++
            order.add(i, t)
        }
        // a few bubble passes: swap neighbours that are in the wrong depth order, but only when apart
        val n = order.size
        for (pass in 0 until 3) {
            var swapped = false
            for (i in 0 until n - 1) {
                val a = order[i]; val b = order[i + 1]
                // a is drawn first (behind). Wrong when a is clearly nearer than b.
                if (depth(a) < depth(b) - 0.02f && !overlap(a, b)) {
                    order[i] = b; order[i + 1] = a; swapped = true
                }
            }
            if (!swapped) break
        }
    }

    /** true while two round shapes at (ax,ay) and (bx,by) with these sizes touch */
    fun near(ax: Float, ay: Float, ar: Float, bx: Float, by: Float, br: Float): Boolean {
        val r = ar + br
        val dx = abs(ax - bx); val dy = abs(ay - by)
        return dx < r && dy < r && dx * dx + dy * dy < r * r
    }
}
