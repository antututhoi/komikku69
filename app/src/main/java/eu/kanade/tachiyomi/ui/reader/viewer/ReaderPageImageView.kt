package eu.kanade.tachiyomi.ui.reader.viewer

import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.AttrRes
import androidx.annotation.CallSuper
import androidx.annotation.StyleRes
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.os.postDelayed
import androidx.core.view.isVisible
import coil3.BitmapImage
import coil3.asDrawable
import coil3.dispose
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.ViewSizeResolver
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView.EASE_IN_OUT_QUAD
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView.EASE_OUT_QUAD
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView.SCALE_TYPE_CENTER_INSIDE
import com.github.chrisbanes.photoview.PhotoView
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.coil.cropBorders
import eu.kanade.tachiyomi.data.coil.customDecoder
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.LandscapeZoomScaleType
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.Mod69StripFit
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.Mod69StripImageView
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonSubsamplingImageView
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import eu.kanade.tachiyomi.util.view.isVisibleOnScreen
import okio.BufferedSource
import tachiyomi.core.common.util.system.ImageUtil
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * A wrapper view for showing page image.
 *
 * Animated image will be drawn by [PhotoView] while [SubsamplingScaleImageView] will take non-animated image.
 *
 * @param isWebtoon if true, [WebtoonSubsamplingImageView] will be used instead of [SubsamplingScaleImageView]
 * and [AppCompatImageView] will be used instead of [PhotoView]
 */
open class ReaderPageImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    @AttrRes defStyleAttrs: Int = 0,
    @StyleRes defStyleRes: Int = 0,
    private val isWebtoon: Boolean = false,
) : FrameLayout(context, attrs, defStyleAttrs, defStyleRes) {

    private val alwaysDecodeLongStripWithSSIV by lazy {
        Injekt.get<BasePreferences>().alwaysDecodeLongStripWithSSIV.get()
    }

    private var pageView: View? = null

    private var config: Config? = null

    // KMK --> 69 mod P4 / P5
    private val mod69Prefs by lazy { Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>() }

    /** Automatic correction of this page, see [Mod69PageAdjust.levels]. */
    var mod69Levels: FloatArray? = null
        set(value) {
            field = value
            (pageView as? SubsamplingScaleImageView)?.let(::mod69ApplyFilter)
        }

    private fun mod69ApplyFilter(view: View) = Mod69PageFilter.apply(
        view,
        mod69Prefs.mod69PageFilter().get(),
        mod69Prefs.mod69FilterStrength().get(),
        mod69Levels,
    )

    fun mod69SetFlip(mirrored: Boolean, flipped: Boolean) {
        pageView?.scaleX = if (mirrored) -1f else 1f
        pageView?.scaleY = if (flipped) -1f else 1f
    }

    /** Where the picture is on this view, without the empty space around it. */
    fun mod69PictureBox(): android.graphics.RectF? {
        val view = pageView as? SubsamplingScaleImageView ?: return null
        if (!view.isReady) return null
        val start = view.sourceToViewCoord(0f, 0f) ?: return null
        val end = view.sourceToViewCoord(view.sWidth.toFloat(), view.sHeight.toFloat()) ?: return null
        return android.graphics.RectF(start.x, start.y, end.x, end.y)
    }

    // a zoomed page that only moves sideways or only up and down
    private var mod69Down: PointF? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val lock = if (isWebtoon) "free" else mod69Prefs.mod69ForceMove().get()
        if (lock == "free") return super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) mod69Down = PointF(ev.x, ev.y)
        val view = pageView as? SubsamplingScaleImageView
        val down = mod69Down
        if (ev.pointerCount > 1) mod69Down = null
        if (view != null && view.isReady && down != null && ev.pointerCount == 1 && view.scale > view.minScale * 1.01f) {
            if (lock == "h") ev.setLocation(ev.x, down.y) else ev.setLocation(down.x, ev.y)
        }
        return super.dispatchTouchEvent(ev)
    }

    /** Where a page starts (or ends, when coming from the page after it), and how much it is zoomed. */
    private fun SubsamplingScaleImageView.mod69Place(forward: Boolean) {
        val config = config ?: return
        if (isWebtoon) return
        val walk = mod69Prefs.mod69Walk().get()
        val factor = if (mod69Prefs.mod69FixedZoom().get()) mod69ZoomFactor else 1f
        if (walk == "off" && factor <= 1.01f) return
        val target = if (factor > 1.01f) (minScale * factor).coerceAtMost(maxScale) else scale
        val point = when (walk) {
            "off" -> when (config.zoomStartPosition) {
                ZoomStartPosition.LEFT -> PointF(0f, 0f)
                ZoomStartPosition.RIGHT -> PointF(sWidth.toFloat(), 0f)
                ZoomStartPosition.CENTER -> PointF(sWidth / 2f, 0f)
            }
            "down" -> PointF(sWidth / 2f, if (forward) 0f else sHeight.toFloat())
            else -> PointF(
                if (forward == config.mod69RightToLeft) sWidth.toFloat() else 0f,
                if (forward) 0f else sHeight.toFloat(),
            )
        }
        setScaleAndCenter(target, point)
    }

    /** One step over the page. False when its end is reached (then the page turns). */
    fun mod69WalkStep(forward: Boolean): Boolean {
        val view = pageView as? SubsamplingScaleImageView ?: return false
        val config = config ?: return false
        val walk = mod69Prefs.mod69Walk().get()
        if (walk == "off" || !view.isReady) return false
        val center = view.center ?: return false
        val part = mod69Prefs.mod69WalkDistance().get() / 100f
        val halfW = view.width / view.scale / 2f
        val halfH = view.height / view.scale / 2f
        val x = Walk(center.x, halfW, view.sWidth.toFloat(), part, reversed = config.mod69RightToLeft == forward)
        val y = Walk(center.y, halfH, view.sHeight.toFloat(), part, reversed = !forward)
        val target = when {
            walk == "down" -> if (y.isAtEnd) return false else PointF(center.x, y.next)
            walk == "rows" && !x.isAtEnd -> PointF(x.next, center.y)
            walk == "rows" && !y.isAtEnd -> PointF(x.start, y.next)
            walk == "cols" && !y.isAtEnd -> PointF(center.x, y.next)
            walk == "cols" && !x.isAtEnd -> PointF(x.next, y.start)
            else -> return false
        }
        view.animateCenter(target)?.withEasing(EASE_OUT_QUAD)?.withDuration(200)?.withInterruptible(true)?.start()
        return true
    }

    /** One direction of the walk: from [start] in steps to the end. */
    private class Walk(now: Float, half: Float, size: Float, part: Float, reversed: Boolean) {
        private val low = minOf(half, size / 2f)
        private val high = maxOf(size - half, size / 2f)
        val start = if (reversed) high else low
        private val end = if (reversed) low else high
        val isAtEnd = kotlin.math.abs(now - end) < 2f
        val next = (if (reversed) now - half * 2f * part else now + half * 2f * part).coerceIn(low, high)
    }
    // KMK <--

    var onImageLoaded: (() -> Unit)? = null

    // KMK -->
    fun mod69PictureSize(): android.util.Size? = when (val view = pageView) {
        is SubsamplingScaleImageView -> android.util.Size(view.sWidth, view.sHeight)
        is android.widget.ImageView -> view.drawable?.let { android.util.Size(it.intrinsicWidth, it.intrinsicHeight) }
        else -> null
    }?.takeIf { it.width > 0 && it.height > 0 }
    // KMK <--
    var onImageLoadError: ((Throwable?) -> Unit)? = null
    var onScaleChanged: ((newScale: Float) -> Unit)? = null
    var onViewClicked: (() -> Unit)? = null

    /**
     * For automatic background. Will be set as background color when [onImageLoaded] is called.
     */
    var pageBackground: Drawable? = null

    @CallSuper
    open fun onImageLoaded() {
        onImageLoaded?.invoke()
        background = pageBackground
    }

    @CallSuper
    open fun onImageLoadError(error: Throwable?) {
        onImageLoadError?.invoke(error)
    }

    @CallSuper
    open fun onScaleChanged(newScale: Float) {
        onScaleChanged?.invoke(newScale)
    }

    @CallSuper
    open fun onViewClicked() {
        onViewClicked?.invoke()
    }

    open fun onPageSelected(forward: Boolean) {
        with(pageView as? SubsamplingScaleImageView) {
            if (this == null) return
            if (isReady) {
                landscapeZoom(forward)
                // KMK -->
                mod69Place(forward)
                // KMK <--
            } else {
                setOnImageEventListener(
                    object : SubsamplingScaleImageView.DefaultOnImageEventListener() {
                        override fun onReady() {
                            setupZoom(config)
                            landscapeZoom(forward)
                            // KMK -->
                            mod69Place(forward)
                            // KMK <--
                            this@ReaderPageImageView.onImageLoaded()
                        }

                        override fun onImageLoadError(e: Exception) {
                            onImageLoadError(e)
                        }
                    },
                )
            }
        }
    }

    private fun SubsamplingScaleImageView.landscapeZoom(forward: Boolean) {
        val config = config
        if (config != null &&
            config.landscapeZoom &&
            config.minimumScaleType == SCALE_TYPE_CENTER_INSIDE &&
            sWidth > sHeight &&
            scale == minScale
        ) {
            handler?.postDelayed(500) {
                val point = when (config.zoomStartPosition) {
                    ZoomStartPosition.LEFT -> if (forward) PointF(0F, 0F) else PointF(sWidth.toFloat(), 0F)
                    ZoomStartPosition.RIGHT -> if (forward) PointF(sWidth.toFloat(), 0F) else PointF(0F, 0F)
                    ZoomStartPosition.CENTER -> center
                }

                val targetScale = /* KMK --> */ when (config.landscapeZoomScaleType) {
                    LandscapeZoomScaleType.DOUBLE -> scale * 2
                    // KMK <--
                    else -> height.toFloat() / sHeight.toFloat()
                }
                (animateScaleAndCenter(targetScale, point) ?: return@postDelayed)
                    .withDuration(500)
                    .withEasing(EASE_IN_OUT_QUAD)
                    .withInterruptible(true)
                    .start()
            }
        }
    }

    fun setImage(drawable: Drawable, config: Config) {
        this.config = config
        if (drawable is Animatable) {
            prepareAnimatedImageView()
            setAnimatedImage(drawable, config)
        } else {
            prepareNonAnimatedImageView()
            setNonAnimatedImage(drawable, config)
        }
    }

    fun setImage(source: BufferedSource, isAnimated: Boolean, config: Config) {
        this.config = config
        if (isAnimated) {
            prepareAnimatedImageView()
            setAnimatedImage(source, config)
        } else {
            prepareNonAnimatedImageView()
            setNonAnimatedImage(source, config)
        }
    }

    fun recycle() = pageView?.let {
        when (it) {
            is SubsamplingScaleImageView -> it.recycle()
            is AppCompatImageView -> it.dispose()
        }
        it.isVisible = false
    }

    /**
     * Check if the image can be panned to the left
     */
    fun canPanLeft(): Boolean = canPan { it.left }

    /**
     * Check if the image can be panned to the right
     */
    fun canPanRight(): Boolean = canPan { it.right }

    // KMK -->
    /**
     * Check if the image can be panned up
     */
    fun canPanUp(): Boolean = canPan { it.top }

    /**
     * Check if the image can be panned down
     */
    fun canPanDown(): Boolean = canPan { it.bottom }
    // KMK <--

    /**
     * Check whether the image can be panned.
     * @param fn a function that returns the direction to check for
     */
    private fun canPan(fn: (RectF) -> Float): Boolean {
        (pageView as? SubsamplingScaleImageView)?.let { view ->
            RectF().let {
                view.getPanRemaining(it)
                return fn(it) > 1
            }
        }
        return false
    }

    /**
     * Pans the image to the left by a screen's width worth.
     */
    fun panLeft() {
        pan { center, view -> center.also { it.x -= view.width / view.scale } }
    }

    /**
     * Pans the image to the right by a screen's width worth.
     */
    fun panRight() {
        pan { center, view -> center.also { it.x += view.width / view.scale } }
    }

    // KMK -->
    /**
     * Pans the image down by a screen's height worth.
     */
    fun panDown() {
        pan { center, view -> center.also { it.y += view.height / view.scale } }
    }

    /**
     * Pans the image up by a screen's height worth.
     */
    fun panUp() {
        pan { center, view -> center.also { it.y -= view.height / view.scale } }
    }
    // KMK <--

    // KMK --> 69 mod R14: zoom button
    /** R22: zooms onto [rect] (fractions of the page), or back to the whole page when null. */
    fun mod69ShowRect(rect: android.graphics.RectF?) {
        (pageView as? SubsamplingScaleImageView)?.let { view ->
            if (!view.isReady) return
            val sw = view.sWidth.toFloat()
            val sh = view.sHeight.toFloat()
            if (rect == null) {
                view.animateScaleAndCenter(view.minScale, PointF(sw / 2f, sh / 2f))
                    ?.withDuration(250)
                    ?.withInterruptible(true)
                    ?.start()
                return
            }
            val rw = rect.width() * sw
            val rh = rect.height() * sh
            val target = minOf(view.width / rw, view.height / rh).coerceIn(view.minScale, view.maxScale)
            view.animateScaleAndCenter(target, PointF(rect.centerX() * sw, rect.centerY() * sh))
                ?.withDuration(300)
                ?.withInterruptible(true)
                ?.start()
        }
    }

    /** Zoom of the page, the point of the picture under the finger, and the finger, when a drag began. */
    private class DragZoom(val scale: Float, val source: PointF?, val finger: PointF)
    private var mod69Drag: DragZoom? = null

    /** Tap, then hold and drag: call this first, then [mod69DragZoom] with every move. */
    fun mod69DragZoomStart(x: Float, y: Float): Boolean {
        mod69Drag = null
        if (config?.disableZoomIn == true) return false
        mod69Drag = when (val view = pageView) {
            is SubsamplingScaleImageView -> if (view.isReady) DragZoom(view.scale, view.viewToSourceCoord(x, y), PointF(x, y)) else null
            is PhotoView -> DragZoom(view.scale, null, PointF(x, y))
            else -> null
        }
        return mod69Drag != null
    }

    /** Down = bigger, up = smaller; a quarter of the screen doubles or halves it. */
    fun mod69DragZoom(dy: Float) {
        val drag = mod69Drag ?: return
        val factor = Math.pow(2.0, dy / (height.coerceAtLeast(1) / 4.0)).toFloat()
        when (val view = pageView) {
            is SubsamplingScaleImageView -> {
                val point = drag.source ?: return
                val target = (drag.scale * factor).coerceIn(view.minScale, view.maxScale.coerceAtLeast(view.minScale))
                // the same point of the picture stays under the finger
                val center = PointF(
                    point.x + (view.width / 2f - drag.finger.x) / target,
                    point.y + (view.height / 2f - drag.finger.y) / target,
                )
                view.setScaleAndCenter(target, center)
                mod69ZoomFactor = target / view.minScale
                onScaleChanged(target)
            }
            is PhotoView -> {
                val target = (drag.scale * factor).coerceIn(view.minimumScale, view.maximumScale)
                view.setScale(target, drag.finger.x, drag.finger.y, false)
            }
        }
    }

    fun mod69ZoomBy(factor: Float) {
        (pageView as? SubsamplingScaleImageView)?.let { view ->
            val center = view.center ?: return
            val target = (view.scale * factor).coerceIn(view.minScale, view.maxScale)
            mod69ZoomFactor = target / view.minScale
            view.animateScaleAndCenter(target, center)
                ?.withDuration(200)
                ?.withInterruptible(true)
                ?.start()
        }
    }
    // KMK <--

    /**
     * Pans the image.
     * @param fn a function that computes the new center of the image
     */
    private fun pan(fn: (PointF, SubsamplingScaleImageView) -> PointF) {
        (pageView as? SubsamplingScaleImageView)?.let { view ->

            val target = fn(view.center ?: return, view)
            view.animateCenter(target)!!
                .withEasing(EASE_OUT_QUAD)
                .withDuration(250)
                .withInterruptible(true)
                .start()
        }
    }

    private fun prepareNonAnimatedImageView() {
        if (pageView is SubsamplingScaleImageView) return
        removeView(pageView)

        pageView = if (isWebtoon) {
            WebtoonSubsamplingImageView(context) // KMK: its size is set in setNonAnimatedImage
        } else {
            SubsamplingScaleImageView(context)
        }.apply {
            setMaxTileSize(ImageUtil.hardwareBitmapThreshold)
            setDoubleTapZoomStyle(SubsamplingScaleImageView.ZOOM_FOCUS_CENTER)
            setPanLimit(SubsamplingScaleImageView.PAN_LIMIT_INSIDE)
            setMinimumTileDpi(
                // KMK --> 69 mod: lighter zoom tiles in low memory mode
                if (Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>().mod69LowMemory().get()) 120 else 180,
                // KMK <--
            )
            setOnStateChangedListener(
                object : SubsamplingScaleImageView.OnStateChangedListener {
                    override fun onScaleChanged(newScale: Float, origin: Int) {
                        // KMK -->
                        if (origin == SubsamplingScaleImageView.ORIGIN_TOUCH ||
                            origin == SubsamplingScaleImageView.ORIGIN_DOUBLE_TAP_ZOOM
                        ) {
                            mod69ZoomFactor = newScale / minScale
                        }
                        // KMK <--
                        this@ReaderPageImageView.onScaleChanged(newScale)
                    }

                    override fun onCenterChanged(newCenter: PointF?, origin: Int) {
                        // Not used
                    }
                },
            )
            setOnClickListener { this@ReaderPageImageView.onViewClicked() }
            // KMK --> 69 mod R2: sharpen / smooth filter
            mod69ApplyFilter(this)
            // KMK <--
        }
        addView(pageView, MATCH_PARENT, MATCH_PARENT)
    }

    private fun SubsamplingScaleImageView.setupZoom(config: Config?) {
        // 5x zoom
        maxScale = scale * MAX_ZOOM_SCALE
        // KMK -->
        if (config?.disableZoomIn == true) {
            isZoomEnabled = false
        } else {
            if (config?.doubleTapZoom == false) {
                setDoubleTapZoomScale(scale)
            } else {
                // KMK <--
                setDoubleTapZoomScale(scale * 2)
            }
        }

        when (config?.zoomStartPosition) {
            ZoomStartPosition.LEFT -> setScaleAndCenter(scale, PointF(0F, 0F))
            ZoomStartPosition.RIGHT -> setScaleAndCenter(scale, PointF(sWidth.toFloat(), 0F))
            ZoomStartPosition.CENTER -> setScaleAndCenter(scale, center)
            null -> {}
        }
        // KMK -->
        mod69Place(true)
        // KMK <--
    }

    private fun setNonAnimatedImage(
        data: Any,
        config: Config,
    ) = (pageView as? SubsamplingScaleImageView)?.apply {
        // KMK -->
        (this as? WebtoonSubsamplingImageView)?.mod69Fit = config.mod69StripFit
        // KMK <--
        setDoubleTapZoomDuration(config.zoomDuration.getSystemScaledDuration())
        setMinimumScaleType(config.minimumScaleType)
        setMinimumDpi(1) // Just so that very small image will be fit for initial load
        setCropBorders(config.cropBorders)
        setOnImageEventListener(
            object : SubsamplingScaleImageView.DefaultOnImageEventListener() {
                override fun onReady() {
                    setupZoom(config)
                    if (isVisibleOnScreen()) landscapeZoom(true)
                    this@ReaderPageImageView.onImageLoaded()
                }

                override fun onImageLoadError(e: Exception) {
                    this@ReaderPageImageView.onImageLoadError(e)
                }
            },
        )

        when (data) {
            is BitmapDrawable -> {
                setImage(ImageSource.bitmap(data.bitmap))
                isVisible = true
            }
            is BufferedSource -> {
                if (!isWebtoon || alwaysDecodeLongStripWithSSIV) {
                    setHardwareConfig(ImageUtil.canUseHardwareBitmap(data))
                    setImage(ImageSource.inputStream(data.inputStream()))
                    isVisible = true
                    return@apply
                }

                ImageRequest.Builder(context)
                    .data(data)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .target(
                        onSuccess = { result ->
                            val image = result as BitmapImage
                            setImage(ImageSource.bitmap(image.bitmap))
                            isVisible = true
                        },
                    )
                    .listener(
                        onError = { _, result ->
                            onImageLoadError(result.throwable)
                        },
                    )
                    .size(ViewSizeResolver(this@ReaderPageImageView))
                    .precision(Precision.INEXACT)
                    .cropBorders(config.cropBorders)
                    .customDecoder(true)
                    .crossfade(false)
                    .build()
                    .let(context.imageLoader::enqueue)
            }
            else -> {
                throw IllegalArgumentException("Not implemented for class ${data::class.simpleName}")
            }
        }
    }

    private fun prepareAnimatedImageView() {
        // KMK --> a strip with another size of page needs its own view
        val mod69Fit = config?.mod69StripFit
        if (pageView is AppCompatImageView && mod69Fit == null && pageView !is Mod69StripImageView) return
        // KMK <--
        removeView(pageView)

        pageView = if (isWebtoon) {
            // KMK -->
            mod69Fit?.let { Mod69StripImageView(context, it) } ?: AppCompatImageView(context)
            // KMK <--
        } else {
            PhotoView(context)
        }.apply {
            adjustViewBounds = true

            if (this is PhotoView) {
                setScaleLevels(1F, 2F, MAX_ZOOM_SCALE)
                // Force 2 scale levels on double tap
                setOnDoubleTapListener(
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDoubleTap(e: MotionEvent): Boolean {
                            if (scale > 1F) {
                                setScale(1F, e.x, e.y, true)
                            } else {
                                setScale(2F, e.x, e.y, true)
                            }
                            return true
                        }

                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            this@ReaderPageImageView.onViewClicked()
                            return super.onSingleTapConfirmed(e)
                        }
                    },
                )
                setOnScaleChangeListener { _, _, _ ->
                    this@ReaderPageImageView.onScaleChanged(scale)
                }
            }
        }
        addView(pageView, MATCH_PARENT, MATCH_PARENT)
    }

    private fun setAnimatedImage(
        data: Any,
        config: Config,
    ) = (pageView as? AppCompatImageView)?.apply {
        if (this is PhotoView) {
            setZoomTransitionDuration(config.zoomDuration.getSystemScaledDuration())
        }

        val request = ImageRequest.Builder(context)
            .data(data)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .target(
                onSuccess = { result ->
                    val drawable = result.asDrawable(context.resources)
                    setImageDrawable(drawable)
                    (drawable as? Animatable)?.start()
                    isVisible = true
                    this@ReaderPageImageView.onImageLoaded()
                },
            )
            .listener(
                onError = { _, result ->
                    onImageLoadError(result.throwable)
                },
            )
            .crossfade(false)
            // KMK -->
            .allowHardware(false) // Disable hardware bitmaps for GIFs
            // KMK <--
            .build()
        context.imageLoader.enqueue(request)
    }

    private fun Int.getSystemScaledDuration(): Int {
        return (this * context.animatorDurationScale).toInt().coerceAtLeast(1)
    }

    /**
     * All of the config except [zoomDuration] will only be used for non-animated image.
     */
    data class Config(
        val zoomDuration: Int,
        val minimumScaleType: Int = SCALE_TYPE_CENTER_INSIDE,
        val cropBorders: Boolean = false,
        val zoomStartPosition: ZoomStartPosition = ZoomStartPosition.CENTER,
        val landscapeZoom: Boolean = false,
        // KMK -->
        val disableZoomIn: Boolean = false,
        val doubleTapZoom: Boolean = true,
        val landscapeZoomScaleType: LandscapeZoomScaleType = LandscapeZoomScaleType.FIT,
        val mod69RightToLeft: Boolean = false,
        val mod69StripFit: Mod69StripFit? = null,
        // KMK <--
    )

    enum class ZoomStartPosition {
        LEFT,
        CENTER,
        RIGHT,
    }
}

// KMK --> 69 mod P5: how much the last page was zoomed by hand
private var mod69ZoomFactor = 1f
// KMK <--

// KMK --> 69 mod N20: the zoom limit can be raised in settings
private val MAX_ZOOM_SCALE: Float
    get() = uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>()
        .mod69MaxZoom().get().coerceIn(5, 30).toFloat()
// KMK <--
