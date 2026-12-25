package eu.kanade.tachiyomi.ui.reader.viewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import okio.Buffer
import okio.BufferedSource
import tachiyomi.core.common.util.system.ImageUtil
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod P4 / P5 / P8: things done to the picture of a page before it is shown. */
object Mod69PageAdjust {
    private val preferences by lazy { Injekt.get<ReaderPreferences>() }

    // ---- turned and mirrored pages, until the app is closed
    private data class Turn(val degrees: Int = 0, val mirrored: Boolean = false, val flipped: Boolean = false)

    private val turns = java.util.concurrent.ConcurrentHashMap<String, Turn>()

    private fun key(page: ReaderPage) = "${page.chapter.chapter.id}|${page.index}"

    fun rotate(page: ReaderPage) = change(page) { it.copy(degrees = (it.degrees + 90) % 360) }

    fun mirror(page: ReaderPage) = change(page) { it.copy(mirrored = !it.mirrored) }

    fun flip(page: ReaderPage) = change(page) { it.copy(flipped = !it.flipped) }

    private fun change(page: ReaderPage, block: (Turn) -> Turn) {
        turns[key(page)] = block(turns[key(page)] ?: Turn())
    }

    fun isMirrored(page: ReaderPage) = turns[key(page)]?.mirrored == true

    fun isFlipped(page: ReaderPage) = turns[key(page)]?.flipped == true

    // ---- crop by hand, per entry
    fun cropOf(mangaId: Long): List<Int> = preferences.mod69ManualCrop().get().split(";")
        .firstOrNull { it.startsWith("$mangaId=") }
        ?.substringAfter("=")?.split(",")?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 4 }
        ?: listOf(0, 0, 0, 0)

    fun setCrop(mangaId: Long, crop: List<Int>) {
        val others = preferences.mod69ManualCrop().get().split(";").filter { it.isNotEmpty() && !it.startsWith("$mangaId=") }
        val own = if (crop.all { it == 0 }) emptyList() else listOf("$mangaId=${crop.joinToString(",")}")
        preferences.mod69ManualCrop().set((others + own).joinToString(";"))
    }

    /** True when the borders are cut here (leaving a margin) and not by the picture view. */
    val cropsHere get() = preferences.mod69CropOffset().get() > 0

    /** Applies the crop and the rotation. Moving pictures are left alone. */
    fun apply(page: ReaderPage, original: BufferedSource, autoCrop: Boolean = false): BufferedSource {
        val source = if (autoCrop && cropsHere && !ImageUtil.isAnimatedAndSupported(original)) {
            cropBorders(original, preferences.mod69CropOffset().get()) ?: original
        } else {
            original
        }
        val crop = page.chapter.chapter.manga_id?.let(::cropOf) ?: listOf(0, 0, 0, 0)
        val degrees = turns[key(page)]?.degrees ?: 0
        if ((degrees == 0 && crop.all { it == 0 }) || ImageUtil.isAnimatedAndSupported(source)) return source
        val cropped = if (crop.any { it > 0 }) cropPicture(source, crop) ?: source else source
        return if (degrees != 0) ImageUtil.rotateImage(cropped, degrees.toFloat()) else cropped
    }

    /** Cuts even borders of any colour, but leaves [margin] percent of the page around what was found. */
    private fun cropBorders(source: BufferedSource, margin: Int): BufferedSource? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(source.peek().inputStream(), null, bounds)
        val sample = Integer.highestOneBit((maxOf(bounds.outWidth, bounds.outHeight) / 700).coerceAtLeast(1))
        val small = BitmapFactory.decodeStream(
            source.peek().inputStream(),
            null,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        val w = small.width
        val h = small.height
        val light = IntArray(w * h)
        small.getPixels(light, 0, w, 0, 0, w, h)
        small.recycle()
        for (i in light.indices) {
            val p = light[i]
            light[i] = ((p shr 16 and 255) * 299 + (p shr 8 and 255) * 587 + (p and 255) * 114) / 1000
        }

        /** How many lines from this side are nothing but border. */
        fun border(lines: Int, length: Int, at: (line: Int, i: Int) -> Int): Int {
            val outer = IntArray(length) { light[at(0, it)] }.apply { sort() }
            val colour = outer[length / 2]
            val allowed = length / 150
            for (line in 0 until lines) {
                var other = 0
                for (i in 0 until length) if (kotlin.math.abs(light[at(line, i)] - colour) > 40 && ++other > allowed) return line
            }
            return lines
        }
        val left = border(w, h) { x, y -> y * w + x }
        val top = border(h, w) { y, x -> y * w + x }
        // an empty page stays as it is
        if (left >= w || top >= h) return null
        val right = border(w, h) { x, y -> y * w + (w - 1 - x) }
        val bottom = border(h, w) { y, x -> (h - 1 - y) * w + x }
        val keep = maxOf(w, h) * margin / 100

        /** In real pixels, never less than nothing. */
        fun cut(found: Int, size: Int, small: Int) = ((found - keep).coerceAtLeast(0).toLong() * size / small).toInt()
        val rect = Rect(
            cut(left, bounds.outWidth, w),
            cut(top, bounds.outHeight, h),
            bounds.outWidth - cut(right, bounds.outWidth, w),
            bounds.outHeight - cut(bottom, bounds.outHeight, h),
        )
        if (rect.width() < bounds.outWidth / 10 || rect.height() < bounds.outHeight / 10) return null
        if (rect.width() == bounds.outWidth && rect.height() == bounds.outHeight) return null
        cutOut(source) { _, _ -> rect }
    }.getOrNull()

    private fun cropPicture(source: BufferedSource, crop: List<Int>): BufferedSource? = runCatching {
        cutOut(source) { w, h ->
            Rect(w * crop[0] / 100, h * crop[1] / 100, w - w * crop[2] / 100, h - h * crop[3] / 100)
        }
    }.getOrNull()

    private fun cutOut(source: BufferedSource, part: (w: Int, h: Int) -> Rect): BufferedSource? {
        val input = source.peek().inputStream()
        val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(input)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(input, false)
        } ?: return null
        val picture = decoder.decodeRegion(part(decoder.width, decoder.height), null)
        decoder.recycle()
        return Buffer().also { picture.compress(Bitmap.CompressFormat.JPEG, 97, it.outputStream()) }
    }

    // ---- automatic correction
    /** Scale and offset for red, green and blue, or null to leave the page as it is. */
    fun levels(source: BufferedSource): FloatArray? {
        val mode = preferences.mod69Levels().get()
        if (mode == "off") return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(source.peek().inputStream(), null, bounds)
            val sample = Integer.highestOneBit((maxOf(bounds.outWidth, bounds.outHeight) / 300).coerceAtLeast(1))
            val small = BitmapFactory.decodeStream(
                source.peek().inputStream(),
                null,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: return null
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            val counts = Array(3) { IntArray(256) }
            pixels.forEach { p ->
                val r = p shr 16 and 255
                val g = p shr 8 and 255
                val b = p and 255
                if (mode == "colour") {
                    counts[0][r]++
                    counts[1][g]++
                    counts[2][b]++
                } else {
                    val l = (r * 299 + g * 587 + b * 114) / 1000
                    counts.forEach { it[l]++ }
                }
            }
            val cut = pixels.size / 200
            val out = FloatArray(6)
            counts.forEachIndexed { i, count ->
                var low = 0
                var sum = count[0]
                while (sum < cut && low < 254) sum += count[++low]
                var high = 255
                sum = count[255]
                while (sum < cut && high > 1) sum += count[--high]
                // never pull an almost even page apart
                if (high - low < 60) return null
                val k = 255f / (high - low)
                out[i * 2] = k
                out[i * 2 + 1] = -low * k
            }
            out.takeIf { it[0] > 1.01f || it[2] > 1.01f || it[4] > 1.01f }
        }.getOrNull()
    }
}
// KMK <--
