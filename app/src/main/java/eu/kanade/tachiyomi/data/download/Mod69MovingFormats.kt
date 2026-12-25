package eu.kanade.tachiyomi.data.download

import java.io.ByteArrayOutputStream

// KMK -->
/** 69 mod: reads a GIF picture by picture. Plain Kotlin, so it can be tested without a phone. */
internal class Mod69Gif(private val data: ByteArray) {

    private var at = 0
    val width: Int
    val height: Int

    /** How often it is played, 0 = without end. Known after the first [next]. */
    var plays = 1
        private set

    /** What is shown now, as ARGB. */
    val canvas: IntArray
    private val globalColours: IntArray?

    private var before: IntArray? = null
    private var lastDisposal = 0
    private var lastArea = intArrayOf(0, 0, 0, 0)

    init {
        require(data.size > 13 && data[0] == 'G'.code.toByte() && data[1] == 'I'.code.toByte() && data[2] == 'F'.code.toByte())
        at = 6
        width = short()
        height = short()
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_DOTS)
        val packed = byte()
        at += 2
        globalColours = if (packed and 0x80 != 0) colours(2 shl (packed and 7)) else null
        canvas = IntArray(width * height)
    }

    private fun byte() = data[at++].toInt() and 0xFF
    private fun short() = byte() or (byte() shl 8)
    private fun colours(count: Int) = IntArray(count) { (0xFF shl 24) or (byte() shl 16) or (byte() shl 8) or byte() }

    private fun skipBlocks() {
        while (true) {
            val size = byte()
            if (size == 0) return
            at += size
        }
    }

    /** Puts the next picture on [canvas]. Returns how many milliseconds it is shown, or -1 after the last one. */
    fun next(): Int {
        var time = 100
        var clear = -1
        var disposal = 0
        while (at < data.size) {
            when (byte()) {
                0x21 -> when (byte()) {
                    0xF9 -> {
                        val end = at + 1 + (data[at].toInt() and 0xFF)
                        at++
                        val packed = byte()
                        val delay = short() * 10
                        // like every browser: 0 and 10 ms mean "normal speed"
                        time = if (delay <= 10) 100 else delay
                        val index = byte()
                        clear = if (packed and 1 != 0) index else -1
                        disposal = (packed shr 2) and 7
                        at = end
                        skipBlocks()
                    }
                    0xFF -> {
                        val size = byte()
                        val name = String(data, at, size.coerceAtMost(11), Charsets.ISO_8859_1)
                        at += size
                        if (name == "NETSCAPE2.0" && data[at].toInt() == 3 && data[at + 1].toInt() == 1) {
                            val again = (data[at + 2].toInt() and 0xFF) or ((data[at + 3].toInt() and 0xFF) shl 8)
                            plays = if (again == 0) 0 else again + 1
                        }
                        skipBlocks()
                    }
                    else -> skipBlocks()
                }
                0x2C -> {
                    picture(clear, disposal)
                    return time
                }
                0x3B -> return -1
            }
        }
        return -1
    }

    private fun picture(clear: Int, disposal: Int) {
        // first tidy up after the picture before
        val (oldX, oldY, oldW, oldH) = lastArea
        when (lastDisposal) {
            2 -> for (y in oldY until oldY + oldH) canvas.fill(0, y * width + oldX, y * width + oldX + oldW)
            3 -> before?.copyInto(canvas)
        }
        if (disposal == 3) before = canvas.copyOf()

        val x = short()
        val y = short()
        val w = short()
        val h = short()
        val packed = byte()
        val table = if (packed and 0x80 != 0) colours(2 shl (packed and 7)) else globalColours ?: IntArray(256)
        val dots = unpack(w * h)
        val isInterlaced = packed and 0x40 != 0
        var line = 0
        var pass = 0
        for (row in 0 until h) {
            val target = if (isInterlaced) line else row
            if (isInterlaced) {
                line += STEPS[pass]
                while (line >= h && pass < 3) {
                    pass++
                    line = STARTS[pass]
                }
            }
            val shownY = y + target
            if (shownY >= height) continue
            for (column in 0 until minOf(w, width - x)) {
                val colour = dots[row * w + column].toInt() and 0xFF
                if (colour != clear && colour < table.size) canvas[shownY * width + x + column] = table[colour]
            }
        }
        lastDisposal = disposal
        lastArea = intArrayOf(x.coerceAtMost(width), y.coerceAtMost(height), minOf(w, width - x).coerceAtLeast(0), minOf(h, height - y).coerceAtLeast(0))
    }

    /** The packed colour numbers of one picture (LZW). */
    private fun unpack(count: Int): ByteArray {
        require(count.toLong() <= MAX_DOTS)
        val out = ByteArray(count)
        val firstSize = byte()
        val clearCode = 1 shl firstSize
        val endCode = clearCode + 1
        val prefix = ShortArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4097)
        for (i in 0 until clearCode.coerceAtMost(4096)) suffix[i] = i.toByte()
        var size = firstSize + 1
        var available = clearCode + 2
        var old = -1
        var first = 0
        var bits = 0
        var bitCount = 0
        var left = 0
        var written = 0
        var isOver = false
        while (true) {
            if (left == 0) {
                left = byte()
                if (left == 0) return out
            }
            bits = bits or (byte() shl bitCount)
            left--
            bitCount += 8
            while (bitCount >= size && !isOver) {
                var code = bits and ((1 shl size) - 1)
                bits = bits ushr size
                bitCount -= size
                if (code == clearCode) {
                    size = firstSize + 1
                    available = clearCode + 2
                    old = -1
                    continue
                }
                if (code == endCode || code > available) {
                    isOver = true
                    break
                }
                if (old == -1) {
                    first = suffix[code].toInt() and 0xFF
                    if (written < count) out[written++] = suffix[code]
                    old = code
                    continue
                }
                val now = code
                var top = 0
                if (code == available) {
                    stack[top++] = first.toByte()
                    code = old
                }
                while (code >= clearCode + 2) {
                    stack[top++] = suffix[code]
                    code = prefix[code].toInt() and 0xFFFF
                }
                first = suffix[code].toInt() and 0xFF
                stack[top++] = first.toByte()
                if (available < 4096) {
                    prefix[available] = old.toShort()
                    suffix[available] = first.toByte()
                    available++
                    if (available and ((1 shl size) - 1) == 0 && available < 4096) size++
                }
                old = now
                while (top > 0) {
                    val dot = stack[--top]
                    if (written < count) out[written++] = dot
                }
            }
            if (isOver) {
                bitCount = 0
                bits = 0
            }
        }
    }

    private companion object {
        const val MAX_DOTS = 40_000_000L
        val STARTS = intArrayOf(0, 4, 2, 1)
        val STEPS = intArrayOf(8, 8, 4, 2)
    }
}

/** 69 mod: the pictures inside a moving WebP, each as a WebP file of its own. */
internal class Mod69WebpReader(private val data: ByteArray) {

    class Part(val x: Int, val y: Int, val time: Int, val isBlended: Boolean, val isCleared: Boolean, val file: ByteArray)

    var width = 0
        private set
    var height = 0
        private set
    var plays = 0
        private set
    val parts = mutableListOf<Part>()

    private fun number(at: Int, bytes: Int) = (0 until bytes).sumOf { (data[at + it].toInt() and 0xFF) shl (8 * it) }
    private fun name(at: Int) = String(data, at, 4, Charsets.ISO_8859_1)

    init {
        require(data.size > 30 && name(0) == "RIFF" && name(8) == "WEBP")
        var at = 12
        while (at + 8 <= data.size) {
            val size = number(at + 4, 4)
            val body = at + 8
            if (size < 0 || body + size > data.size) break
            when (name(at)) {
                "VP8X" -> {
                    width = number(body + 4, 3) + 1
                    height = number(body + 7, 3) + 1
                }
                "ANIM" -> plays = number(body + 4, 2)
                "ANMF" -> part(body, size)
            }
            at = body + size + (size and 1)
        }
    }

    private fun part(at: Int, size: Int) {
        val w = number(at + 6, 3) + 1
        val h = number(at + 9, 3) + 1
        val flags = data[at + 15].toInt()
        val chunks = data.copyOfRange(at + 16, at + size)
        val file = ByteArrayOutputStream()
        val hasAlpha = String(chunks, 0, 4, Charsets.ISO_8859_1) == "ALPH"
        file.text("RIFF")
        file.number(4 + chunks.size + if (hasAlpha) 18 else 0, 4)
        file.text("WEBP")
        if (hasAlpha) file.extended(0x10, w, h)
        file.write(chunks)
        parts += Part(
            x = number(at, 3) * 2,
            y = number(at + 3, 3) * 2,
            time = number(at + 12, 3).let { if (it <= 10) 100 else it },
            isBlended = flags and 2 == 0,
            isCleared = flags and 1 != 0,
            file = file.toByteArray(),
        )
    }
}

/** 69 mod: puts single WebP pictures together to a moving one. */
internal class Mod69WebpWriter(private val width: Int, private val height: Int) {

    private class Part(val x: Int, val y: Int, val w: Int, val h: Int, var time: Int, val chunks: ByteArray)

    private val parts = mutableListOf<Part>()
    private var hasAlpha = false

    val count get() = parts.size
    var size = 44
        private set
    val lastTime get() = parts.lastOrNull()?.time ?: 0

    /** @param still a whole WebP file with the changed part of the picture; [x] and [y] must be even */
    fun add(x: Int, y: Int, w: Int, h: Int, time: Int, still: ByteArray) {
        val chunks = ByteArrayOutputStream()
        var at = 12
        while (at + 8 <= still.size) {
            val name = String(still, at, 4, Charsets.ISO_8859_1)
            val length = (0 until 4).sumOf { (still[at + 4 + it].toInt() and 0xFF) shl (8 * it) }
            val end = (at + 8 + length + (length and 1))
            if (name == "ALPH" || name == "VP8 " || name == "VP8L") {
                if (name != "VP8 ") hasAlpha = true
                chunks.write(still, at, minOf(end, still.size) - at)
                if (end > still.size) chunks.write(0)
            }
            at = end
        }
        parts += Part(x, y, w, h, time, chunks.toByteArray())
        size += 24 + chunks.size()
    }

    /** Shows the last picture [ms] longer. */
    fun extend(ms: Int) {
        parts.last().let { it.time = (it.time + ms).coerceAtMost(0xFFFFFF) }
    }

    /** @param plays 0 = without end */
    fun finish(plays: Int): ByteArray {
        val body = ByteArrayOutputStream(size)
        body.text("WEBP")
        body.extended(0x02 or if (hasAlpha) 0x10 else 0, width, height)
        body.text("ANIM")
        body.number(6, 4)
        body.number(0, 4)
        body.number(plays.coerceIn(0, 0xFFFF), 2)
        parts.forEach {
            body.text("ANMF")
            body.number(16 + it.chunks.size, 4)
            body.number(it.x / 2, 3)
            body.number(it.y / 2, 3)
            body.number(it.w - 1, 3)
            body.number(it.h - 1, 3)
            body.number(it.time.coerceIn(1, 0xFFFFFF), 3)
            // replace what is below, leave it there afterwards
            body.write(2)
            body.write(it.chunks)
        }
        val file = ByteArrayOutputStream(body.size() + 8)
        file.text("RIFF")
        file.number(body.size(), 4)
        body.writeTo(file)
        return file.toByteArray()
    }
}

private fun ByteArrayOutputStream.text(value: String) = write(value.toByteArray(Charsets.ISO_8859_1))

private fun ByteArrayOutputStream.number(value: Int, bytes: Int) = repeat(bytes) { write((value ushr (8 * it)) and 0xFF) }

private fun ByteArrayOutputStream.extended(flags: Int, width: Int, height: Int) {
    text("VP8X")
    number(10, 4)
    number(flags, 4)
    number(width - 1, 3)
    number(height - 1, 3)
}
// KMK <--
