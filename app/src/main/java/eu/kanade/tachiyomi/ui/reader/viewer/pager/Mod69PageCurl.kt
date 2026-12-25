package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView

// KMK -->
/**
 * 69 mod: turns a page like paper. The page is cut at the fold, its back is drawn over it, and the page below gets
 * the shadow of the fold. Everything is worked out along the reading direction ("along"), so the same steps
 * turn a page to the left, to the right or up.
 */
internal class Mod69PageCurl private constructor(private val page: View) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var turned = 0f
    private var isHorizontal = true
    private var isRtl = false

    /** @param amount 0 = lies flat, up to 1 = turned over; below 0 = the page under the turning one */
    fun show(amount: Float, horizontal: Boolean, rtl: Boolean) {
        turned = amount
        isHorizontal = horizontal
        isRtl = rtl
        page.alpha = if (amount >= 1f || amount <= -1f) 0f else 1f
        val isMoving = amount != 0f && amount > -1f && amount < 1f
        setBounds(0, 0, page.width, page.height)
        page.clipBounds = if (isMoving && amount > 0f) {
            val fold = fold(amount)
            when {
                !horizontal -> Rect(0, 0, page.width, fold.toInt())
                rtl -> Rect((page.width - fold).toInt(), 0, page.width, page.height)
                else -> Rect(0, 0, fold.toInt(), page.height)
            }
        } else {
            null
        }
        setVisible(isMoving, false)
        page.invalidate()
    }

    /** The picture without the black around it, along the turning direction. */
    private fun paper(): RectF {
        val full = RectF(0f, 0f, page.width.toFloat(), page.height.toFloat())
        val picture = (page as? ReaderPageImageView)?.mod69PictureBox()?.takeIf { it.intersect(full) } ?: full
        return when {
            !isHorizontal -> RectF(picture.top, picture.left, picture.bottom, picture.right)
            isRtl -> RectF(page.width - picture.right, picture.top, page.width - picture.left, picture.bottom)
            else -> picture
        }
    }

    private fun fold(amount: Float): Float = paper().let { it.right - it.width() * amount }

    override fun draw(canvas: Canvas) {
        if (turned == 0f || turned <= -1f || turned >= 1f) return
        canvas.save()
        if (!isHorizontal) {
            // swaps along and across
            canvas.concat(android.graphics.Matrix().apply { setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)) })
        } else if (isRtl) {
            canvas.scale(-1f, 1f, page.width / 2f, 0f)
        }
        val paper = paper()
        if (turned > 0f) drawBack(canvas, paper) else drawShadow(canvas, paper)
        canvas.restore()
    }

    private fun drawBack(canvas: Canvas, paper: RectF) {
        val fold = paper.right - paper.width() * turned
        val width = paper.width() * turned
        val edge = fold - width
        // fades at the end, when the page lies next to the book
        val alpha = (255 * (1f - ((turned - 0.75f) / 0.25f).coerceIn(0f, 1f))).toInt()
        // the shadow it throws on its own front
        val reach = (width * 0.35f).coerceAtMost(paper.width() * 0.12f)
        gradient(edge - reach, edge, intArrayOf(Color.TRANSPARENT, Color.argb(90 * alpha / 255, 0, 0, 0)), null)
        canvas.drawRect((edge - reach).coerceAtLeast(paper.left), paper.top, edge.coerceAtLeast(paper.left), paper.bottom, paint)
        // the back: bright where it bends towards you, darker at the fold
        gradient(
            edge,
            fold,
            intArrayOf(0xFFDAD6CE.toInt(), 0xFFF3F0EA.toInt(), 0xFFFFFFFF.toInt(), 0xFFC9C4BA.toInt(), 0xFF8E897F.toInt()),
            floatArrayOf(0f, 0.35f, 0.7f, 0.92f, 1f),
        )
        paint.alpha = alpha
        canvas.drawRect(edge, paper.top, fold, paper.bottom, paint)
        paint.alpha = 255
    }

    private fun drawShadow(canvas: Canvas, paper: RectF) {
        // this page comes out from under the fold: turned runs from -1 to 0
        val amount = 1f + turned
        val fold = paper.right - paper.width() * amount
        val reach = paper.width() * 0.14f * (1f - amount * 0.7f)
        gradient(fold, fold + reach, intArrayOf(Color.argb((130 * (1f - amount)).toInt() + 20, 0, 0, 0), Color.TRANSPARENT), null)
        canvas.drawRect(fold, paper.top, (fold + reach).coerceAtMost(paper.right), paper.bottom, paint)
    }

    private fun gradient(from: Float, to: Float, colours: IntArray, stops: FloatArray?) {
        paint.shader = LinearGradient(from, 0f, maxOf(to, from + 1f), 0f, colours, stops, Shader.TileMode.CLAMP)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        fun of(page: View): Mod69PageCurl = page.getTag(R.id.mod69_page_curl) as? Mod69PageCurl
            ?: Mod69PageCurl(page).also {
                page.setTag(R.id.mod69_page_curl, it)
                page.overlay.add(it)
            }
    }
}
// KMK <--
