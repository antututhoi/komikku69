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

    /** Applies the crop and the rotation. Moving pictures are left alone. */
    fun apply(page: ReaderPage, source: BufferedSource): BufferedSource {
        val crop = page.chapter.chapter.manga_id?.let(::cropOf) ?: listOf(0, 0, 0, 0)
        val degrees = turns[key(page)]?.degrees ?: 0
        if ((degrees == 0 && crop.all { it == 0 }) || ImageUtil.isAnimatedAndSupported(source)) return source
        val cropped = if (crop.any { it > 0 }) cropPicture(source, crop) ?: source else source
        return if (degrees != 0) ImageUtil.rotateImage(cropped, degrees.toFloat()) else cropped
    }

    private fun cropPicture(source: BufferedSource, crop: List<Int>): BufferedSource? = runCatching {
        val input = source.peek().inputStream()
        val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(input)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(input, false)
        } ?: return null
        val w = decoder.width
        val h = decoder.height
        val rect = Rect(w * crop[0] / 100, h * crop[1] / 100, w - w * crop[2] / 100, h - h * crop[3] / 100)
        val part = decoder.decodeRegion(rect, null)
        decoder.recycle()
        Buffer().also { part.compress(Bitmap.CompressFormat.JPEG, 97, it.outputStream()) }
    }.getOrNull()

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
