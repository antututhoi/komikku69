package eu.kanade.tachiyomi.data.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import kotlin.math.abs

// KMK -->
/**
 * 69 mod: makes moving pages (GIF, moving WebP, moving AVIF) smaller, as moving WebP.
 *
 * Android has no function for this, so every picture is saved as a WebP and [Mod69WebpWriter] puts them together.
 * Only the part that changed since the picture before is saved.
 */
internal object Mod69MovingPages {

    private class Shown(val bitmap: Bitmap, val time: Int)

    private interface Pictures : AutoCloseable {
        val width: Int
        val height: Int

        /** 0 = without end. */
        val plays: Int

        /** The next whole picture, or null after the last one. The bitmap is used again for the one after it. */
        fun next(): Shown?

        override fun close() = Unit
    }

    /**
     * @param size gives the wanted size for a width and height, null = leave this page alone
     * @param rest called after every picture with the milliseconds its work took, to keep the phone cool
     * @return the new file, or null when it can't be read or would not be smaller
     */
    fun shrink(bytes: ByteArray, quality: Int, size: (Int, Int) -> Pair<Int, Int>?, rest: (Long) -> Unit): ByteArray? {
        // older phones show only the first picture of a moving WebP
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return open(bytes)?.use { shrink(it, bytes.size, quality, size, rest) }
    }

    private fun shrink(
        pictures: Pictures,
        oldSize: Int,
        quality: Int,
        size: (Int, Int) -> Pair<Int, Int>?,
        rest: (Long) -> Unit,
    ): ByteArray? {
        val (width, height) = size(pictures.width, pictures.height) ?: return null
        val writer = Mod69WebpWriter(width, height)
        val small = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val now = IntArray(width * height)
        // what the new file shows at this moment
        val shown = IntArray(width * height)
        try {
            while (true) {
                val startedAt = System.nanoTime()
                val picture = pictures.next() ?: break
                // more than about 30 pictures a second only costs space
                if (writer.count > 0 && writer.lastTime < MIN_TIME) {
                    writer.extend(picture.time)
                    continue
                }
                scale(picture.bitmap, small)
                small.getPixels(now, 0, width, 0, 0, width, height)
                val area = if (writer.count == 0) intArrayOf(0, 0, width, height) else changed(now, shown, width, height)
                if (area == null) {
                    writer.extend(picture.time)
                    continue
                }
                val (x, y, w, h) = area
                writer.add(x, y, w, h, picture.time, encode(small, x, y, w, h, quality))
                for (line in y until y + h) now.copyInto(shown, line * width + x, line * width + x, line * width + x + w)
                if (writer.size >= oldSize) return null
                rest((System.nanoTime() - startedAt) / 1_000_000)
            }
        } finally {
            small.recycle()
        }
        // one picture only: something went wrong while reading, or it does not move
        if (writer.count < 2) return null
        return writer.finish(pictures.plays).takeIf { it.size < oldSize }
    }

    private fun scale(from: Bitmap, to: Bitmap) {
        var source = from
        // in halves first, else thin lines get lost
        while (source.width >= to.width * 2 && source.height >= to.height * 2) {
            val half = Bitmap.createScaledBitmap(source, (source.width / 2).coerceAtLeast(1), (source.height / 2).coerceAtLeast(1), true)
            if (source !== from) source.recycle()
            source = half
        }
        to.eraseColor(Color.TRANSPARENT)
        val target = android.graphics.Rect(0, 0, to.width, to.height)
        Canvas(to).drawBitmap(source, null, target, Paint(Paint.FILTER_BITMAP_FLAG))
        if (source !== from) source.recycle()
    }

    /** The box around everything that is different: x, y, width, height. Null when nothing is. */
    private fun changed(now: IntArray, shown: IntArray, width: Int, height: Int): IntArray? {
        fun differs(at: Int): Boolean {
            val a = now[at]
            val b = shown[at]
            if (a == b) return false
            return abs((a ushr 24) - (b ushr 24)) > NOISE ||
                abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) > NOISE ||
                abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) > NOISE ||
                abs((a and 0xFF) - (b and 0xFF)) > NOISE
        }
        var top = 0
        while (top < height && (0 until width).none { differs(top * width + it) }) top++
        if (top == height) return null
        var bottom = height - 1
        while ((0 until width).none { differs(bottom * width + it) }) bottom--
        var left = 0
        while ((top..bottom).none { differs(it * width + left) }) left++
        var right = width - 1
        while ((top..bottom).none { differs(it * width + right) }) right--
        // a moving WebP can only place its parts at even numbers
        left = left and 1.inv()
        top = top and 1.inv()
        return intArrayOf(left, top, right - left + 1, bottom - top + 1)
    }

    private fun encode(bitmap: Bitmap, x: Int, y: Int, w: Int, h: Int, quality: Int): ByteArray {
        val isWhole = w == bitmap.width && h == bitmap.height
        val part = if (isWhole) bitmap else Bitmap.createBitmap(bitmap, x, y, w, h)
        val out = ByteArrayOutputStream()

        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        part.compress(format, quality.coerceIn(1, if (Build.VERSION.SDK_INT >= 30) 100 else 99), out)
        if (part !== bitmap) part.recycle()
        return out.toByteArray()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun open(bytes: ByteArray): Pictures? = runCatching {
        when {
            bytes[0] == 'G'.code.toByte() -> GifPictures(Mod69Gif(bytes))
            bytes[0] == 'R'.code.toByte() -> WebpPictures(Mod69WebpReader(bytes))
            else -> AvifPictures(bytes)
        }
    }.getOrNull()

    private class GifPictures(private val gif: Mod69Gif) : Pictures {
        override val width = gif.width
        override val height = gif.height
        override val plays get() = gif.plays
        private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        override fun next(): Shown? {
            // a file that is cut off ends with its last whole picture
            val time = runCatching { gif.next() }.getOrDefault(-1)
            if (time < 0) return null
            bitmap.setPixels(gif.canvas, 0, width, 0, 0, width, height)
            return Shown(bitmap, time)
        }

        override fun close() = bitmap.recycle()
    }

    private class WebpPictures(private val file: Mod69WebpReader) : Pictures {
        override val width = file.width
        override val height = file.height
        override val plays = file.plays
        private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private val replace = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
        private val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        private var index = 0
        private var toClear: android.graphics.Rect? = null

        override fun next(): Shown? {
            val part = file.parts.getOrNull(index++) ?: return null
            toClear?.let { canvas.drawRect(it, clear) }
            toClear = null
            val still = BitmapFactory.decodeByteArray(part.file, 0, part.file.size) ?: return null
            canvas.drawBitmap(still, part.x.toFloat(), part.y.toFloat(), if (part.isBlended) null else replace)
            if (part.isCleared) {
                toClear = android.graphics.Rect(part.x, part.y, part.x + still.width, part.y + still.height)
            }
            still.recycle()
            return Shown(bitmap, part.time)
        }

        override fun close() = bitmap.recycle()
    }

    /** A moving AVIF is a small video inside a picture file; Android's video reader can take it apart. */
    @RequiresApi(Build.VERSION_CODES.P)
    private class AvifPictures(bytes: ByteArray) : Pictures {
        private val reader = MediaMetadataRetriever()
        private val count: Int
        private val time: Int
        private var index = 0
        private var ready = ArrayDeque<Bitmap>()
        private var last: Bitmap? = null
        override val width: Int
        override val height: Int
        override val plays = 0

        init {
            reader.setDataSource(
                object : MediaDataSource() {
                    override fun getSize() = bytes.size.toLong()
                    override fun close() = Unit
                    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                        if (position >= bytes.size) return -1
                        val length = minOf(size, bytes.size - position.toInt())
                        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + length)
                        return length
                    }
                },
            )
            fun number(key: Int) = reader.extractMetadata(key)?.toIntOrNull() ?: 0
            count = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
            require(count > 1) { "no moving pictures found" }
            time = (number(MediaMetadataRetriever.METADATA_KEY_DURATION) / count).let { if (it <= 10) 100 else it }
            fill()
            width = ready.first().width
            height = ready.first().height
        }

        private fun fill() {
            // some at once: every call has to start the video reader again
            val more = minOf(4, count - index)
            if (more <= 0) return
            ready.addAll(reader.getFramesAtIndex(index, more))
            index += more
        }

        override fun next(): Shown? {
            last?.recycle()
            if (ready.isEmpty()) runCatching { fill() }
            return ready.removeFirstOrNull()?.let {
                last = it
                Shown(it, time)
            }
        }

        override fun close() {
            last?.recycle()
            ready.forEach { it.recycle() }
            reader.release()
        }
    }

    private const val MIN_TIME = 33
    private const val NOISE = 10
}
// KMK <--
