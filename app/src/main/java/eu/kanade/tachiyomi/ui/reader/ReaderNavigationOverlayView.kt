package eu.kanade.tachiyomi.ui.reader

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewPropertyAnimator
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.DisabledNavigation
import tachiyomi.core.common.i18n.stringResource
import kotlin.math.abs

class ReaderNavigationOverlayView(context: Context, attributeSet: AttributeSet) : View(context, attributeSet) {

    private var viewPropertyAnimator: ViewPropertyAnimator? = null

    private var navigation: ViewerNavigation? = null

    // KMK -->
    /** 69 mod: the touch zone editor draws its own zones; two layers over each other would get darker and darker. */
    var mod69IsBlocked = false
        set(value) {
            field = value
            if (value) mod69Hide()
        }

    fun mod69Hide() {
        viewPropertyAnimator = null
        animate().cancel()
        alpha = 0f
        isVisible = false
    }
    // KMK <--

    fun setNavigation(navigation: ViewerNavigation, showOnStart: Boolean) {
        val firstLaunch = this.navigation == null
        this.navigation = navigation
        invalidate()
        // KMK -->
        if (mod69IsBlocked) return
        // KMK <--

        if (isVisible || (!showOnStart && firstLaunch) || navigation is DisabledNavigation) {
            return
        }

        viewPropertyAnimator = animate()
            .alpha(1f)
            .setDuration(FADE_DURATION)
            .withStartAction {
                isVisible = true
            }
            .withEndAction {
                viewPropertyAnimator = null
            }
        viewPropertyAnimator?.start()
    }

    private val regionPaint = Paint()

    private val textPaint = Paint().apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        textSize = 64f
    }

    private val textBorderPaint = Paint().apply {
        textAlign = Paint.Align.CENTER
        color = Color.BLACK
        textSize = 64f
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }

    override fun onDraw(canvas: Canvas) {
        if (navigation == null) return

        // KMK: last to first, the first zone wins when two overlap
        navigation?.getRegions()?.reversed()?.forEach { region ->
            val rect = region.rectF

            // Scale rect from 1f,1f to screen width and height
            canvas.withScale(width.toFloat(), height.toFloat()) {
                regionPaint.color = region.type.color
                drawRect(rect, regionPaint)
            }

            // Don't want scale anymore because it messes with drawText
            // Translate origin to rect start (left, top)
            canvas.withTranslation(x = (width * rect.left), y = (height * rect.top)) {
                // Calculate center of rect width on screen
                val x = width * (abs(rect.left - rect.right) / 2)

                // Calculate center of rect height on screen
                val y = height * (abs(rect.top - rect.bottom) / 2)

                // KMK --> 69 mod P2: long names go on several lines and get smaller until they fit the zone
                val zoneWidth = width * abs(rect.left - rect.right) * 0.92f
                val words = context.stringResource(region.type.nameRes).split(" ")
                textPaint.textSize = MOD69_TEXT_SIZE
                val lines = mutableListOf<String>()
                words.forEach { word ->
                    val joined = lines.lastOrNull()?.let { "$it $word" }
                    if (joined != null && textPaint.measureText(joined) <= zoneWidth) {
                        lines[lines.lastIndex] = joined
                    } else {
                        lines += word
                    }
                }
                val widest = lines.maxOf { textPaint.measureText(it) }
                val size = MOD69_TEXT_SIZE * (zoneWidth / widest).coerceAtMost(1f)
                textPaint.textSize = size
                textBorderPaint.textSize = size
                lines.forEachIndexed { i, line ->
                    val lineY = y + (i - (lines.size - 1) / 2f) * size * 1.15f
                    drawText(line, x, lineY, textBorderPaint)
                    drawText(line, x, lineY, textPaint)
                }
                // KMK <--
            }
        }
    }

    override fun performClick(): Boolean {
        super.performClick()

        if (viewPropertyAnimator == null && isVisible) {
            viewPropertyAnimator = animate()
                .alpha(0f)
                .setDuration(FADE_DURATION)
                .withEndAction {
                    isVisible = false
                    viewPropertyAnimator = null
                }
            viewPropertyAnimator?.start()
        }

        return true
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        // Hide overlay if user start tapping or swiping
        performClick()
        return super.onTouchEvent(event)
    }
}

private const val FADE_DURATION = 1000L
private const val MOD69_TEXT_SIZE = 56f
