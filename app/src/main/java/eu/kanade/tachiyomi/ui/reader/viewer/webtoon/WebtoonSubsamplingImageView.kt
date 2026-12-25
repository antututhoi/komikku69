package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.content.Context
import android.util.AttributeSet
import android.util.Size
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.widget.AppCompatImageView
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView

/**
 * Implementation of subsampling scale image view that ignores all touch events, because the
 * webtoon viewer handles all the gestures.
 */
class WebtoonSubsamplingImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SubsamplingScaleImageView(context, attrs) {

    // KMK -->
    /** 69 mod: how big the page is in the strip; null = as wide as the strip (as high, when it runs sideways). */
    var mod69Fit: Mod69StripFit? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = mod69Fit?.measure(widthMeasureSpec, heightMeasureSpec, sWidth, sHeight)
        if (size == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        } else {
            setMeasuredDimension(size.width, size.height)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // the zoom of the size before would be kept, and a small page would be cut off
        if (mod69Fit != null && isReady) resetScaleAndCenter()
    }
    // KMK <--

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return false
    }
}

// KMK -->
/** Moving pictures in a strip, with the same choice of size. */
class Mod69StripImageView(context: Context, private val fit: Mod69StripFit) : AppCompatImageView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val picture = drawable
        val size = fit.measure(
            widthMeasureSpec,
            heightMeasureSpec,
            picture?.intrinsicWidth ?: 0,
            picture?.intrinsicHeight ?: 0,
        )
        if (size == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        } else {
            setMeasuredDimension(size.width, size.height)
        }
    }
}

/**
 * @param isOriginal true: one dot of the picture is one dot of the screen. False: the whole page fits on the screen
 * @param room the length of the screen in the direction the strip runs
 * @param isSideways true when the strip runs from left to right
 */
class Mod69StripFit(private val isOriginal: Boolean, private val room: Int, private val isSideways: Boolean) {

    /** Pages keep their shape and are never wider than the strip, which can't move to the side. */
    fun measure(widthSpec: Int, heightSpec: Int, pageWidth: Int, pageHeight: Int): Size? {
        if (pageWidth <= 0 || pageHeight <= 0) return null
        val across = View.MeasureSpec.getSize(if (isSideways) heightSpec else widthSpec)
        if (across <= 0) return null
        val pageAcross = if (isSideways) pageHeight else pageWidth
        val pageAlong = if (isSideways) pageWidth else pageHeight
        val wanted = if (isOriginal) pageAcross.toLong() else room.toLong() * pageAcross / pageAlong
        val shown = wanted.coerceIn(1L, across.toLong())
        val along = (shown * pageAlong / pageAcross).coerceAtLeast(1L).toInt()
        return if (isSideways) Size(along, across) else Size(across, along)
    }
}
// KMK <--
