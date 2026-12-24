package eu.kanade.tachiyomi.data.mod69.dict

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// KMK -->
/** 69 mod, Japanese study: reads the Japanese text of a picture on the phone, with the place of every letter. */
object Mod69PageText {

    /** One speech bubble: its letters in reading order. */
    class Bubble(val box: RectF, val letters: List<Letter>) {
        val text = letters.joinToString("") { it.char.toString() }
    }

    class Letter(val char: Char, val box: RectF)

    private class Line(val box: RectF, val letters: List<Letter>) {
        val isUpright = box.height() > box.width()
        val thickness = if (isUpright) box.width() else box.height()
        var group = this

        fun top(): Line {
            var line = this
            while (line.group !== line) line = line.group
            return line
        }
    }

    suspend fun read(picture: Bitmap): List<Bubble> = withContext(Dispatchers.Default) {
        // small print is read better when it is enlarged a little
        val scale = (3200f / maxOf(picture.width, picture.height)).coerceIn(1f, 2f)
        val big = if (scale > 1.05f) {
            Bitmap.createScaledBitmap(picture, (picture.width * scale).toInt(), (picture.height * scale).toInt(), true)
        } else {
            picture
        }
        val reader = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        try {
            val lines = reader.process(InputImage.fromBitmap(big, 0)).await().textBlocks.flatMap { it.lines }.mapNotNull { line ->
                val letters = line.elements.flatMap { it.symbols }.flatMap { symbol ->
                    val box = symbol.boundingBox?.let(::RectF) ?: return@flatMap emptyList()
                    symbol.text.map { Letter(it, RectF(box.left / scale, box.top / scale, box.right / scale, box.bottom / scale)) }
                }
                if (letters.none { Mod69Deinflect.isJapanese(it.char) }) return@mapNotNull null
                Line(around(letters.map { it.box }), letters)
            }
            bubbles(lines)
        } finally {
            reader.close()
            if (big !== picture) big.recycle()
        }
    }

    /** The reader often returns every column of a bubble by itself; columns next to each other belong together. */
    private fun bubbles(lines: List<Line>): List<Bubble> {
        lines.forEachIndexed { i, a ->
            for (b in lines.drop(i + 1)) {
                if (a.top() !== b.top() && belong(a, b)) b.top().group = a.top()
            }
        }
        return lines.groupBy { it.top() }.values.map { group ->
            // the tiny kana next to kanji would be read twice
            val thick = group.maxOf { it.thickness }
            val real = group.filter { it.thickness >= thick * 0.55f }
            val upright = real.count { it.isUpright } * 2 >= real.size
            val ordered = if (upright) real.sortedByDescending { it.box.centerX() } else real.sortedBy { it.box.centerY() }
            Bubble(around(real.map { it.box }), ordered.flatMap { it.letters })
        }
    }

    private fun belong(a: Line, b: Line): Boolean {
        val upright = if (a.letters.size == 1) b.isUpright else a.isUpright
        if (a.letters.size > 1 && b.letters.size > 1 && a.isUpright != b.isUpright) return false
        val reach = maxOf(a.thickness, b.thickness) * 0.9f
        val (gap, shared, shorter) = if (upright) {
            Triple(
                maxOf(a.box.left, b.box.left) - minOf(a.box.right, b.box.right),
                minOf(a.box.bottom, b.box.bottom) - maxOf(a.box.top, b.box.top),
                minOf(a.box.height(), b.box.height()),
            )
        } else {
            Triple(
                maxOf(a.box.top, b.box.top) - minOf(a.box.bottom, b.box.bottom),
                minOf(a.box.right, b.box.right) - maxOf(a.box.left, b.box.left),
                minOf(a.box.width(), b.box.width()),
            )
        }
        return gap < reach && shared > shorter * 0.4f
    }

    private fun around(boxes: List<RectF>) = RectF(boxes.first()).apply { boxes.forEach { union(it) } }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }
}
// KMK <--
