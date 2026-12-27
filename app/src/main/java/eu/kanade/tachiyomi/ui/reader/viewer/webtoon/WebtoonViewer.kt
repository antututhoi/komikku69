package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.graphics.PointF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.LinearInterpolator
import androidx.annotation.ColorInt
import androidx.core.app.ActivityCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.WebtoonLayoutManager
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchGesture
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration

/**
 * Implementation of a [Viewer] to display pages with a [RecyclerView].
 */
class WebtoonViewer(
    val activity: ReaderActivity,
    val isContinuous: Boolean = true,
    private val tapByPage: Boolean = false,
    // KMK -->
    @param:ColorInt private val seedColor: Int? = null,
    private val readerPreferences: ReaderPreferences = Injekt.get(),
    // KMK <--
    // KMK --> 69 mod P2: the strip runs sideways ("ltr" / "rtl"), null = normal (downwards)
    val mod69Sideways: String? = null,
    // KMK <--
) : Viewer {

    // KMK -->
    val mod69IsSideways get() = mod69Sideways != null
    private val mod69Direction get() = if (mod69Sideways == "rtl") -1 else 1
    // KMK <--

    val downloadManager: DownloadManager by injectLazy()

    private val scope = MainScope()

    /**
     * Recycler view used by this viewer.
     */
    val recycler = WebtoonRecyclerView(activity)

    /**
     * Frame containing the recycler view.
     */
    private val frame = WebtoonFrame(activity)

    /**
     * Distance to scroll when the user taps on one side of the recycler view.
     */
    // KMK --> 69 mod P5: the step per tap can be chosen
    private val mod69Step = readerPreferences.mod69WalkDistance().let { if (it.isSet()) it.get() else 75 }
    private val scrollDistance = if (mod69Sideways != null) {
        activity.resources.displayMetrics.widthPixels * mod69Step / 100
    } else {
        activity.resources.displayMetrics.heightPixels * mod69Step / 100
    }

    /** Space between the pages of "Long strip with gaps". */
    val mod69Gap = (readerPreferences.mod69StripGap().get() * activity.resources.displayMetrics.density).toInt()

    /** P3: moves on a little, used while a page-turn zone is held. */
    fun mod69ScrollALittle(pixels: Int) {
        if (mod69Sideways != null) recycler.scrollBy(pixels * mod69Direction, 0) else recycler.scrollBy(0, pixels)
    }
    // KMK <--

    /**
     * Layout manager of the recycler view.
     */
    private val layoutManager = WebtoonLayoutManager(activity, scrollDistance)

    /**
     * Configuration used by this viewer, like allow taps, or crop image borders.
     */
    val config = WebtoonConfig(scope)

    /**
     * Adapter of the recycler view.
     */
    private val adapter = WebtoonAdapter(
        this,
        // KMK -->
        seedColor = seedColor,
        // KMK <--
    )

    /**
     * Currently active item. It can be a chapter page or a chapter transition.
     */
    /* [EXH] private */
    var currentPage: Any? = null

    private val threshold: Int =
        // KMK -->
        readerPreferences
            // KMK <--
            .readerHideThreshold
            .get()
            .threshold

    init {
        // KMK --> 69 mod RD-3: touch controls while autoscroll runs
        if (mod69Sideways == null) {
            frame.mod69Intercept = Mod69AutoscrollGestures(activity, recycler)::onTouch
        }
        // KMK <--
        recycler.setItemViewCacheSize(
            // KMK --> 69 mod: low memory mode keeps fewer pages you've scrolled past
            if (Injekt.get<ReaderPreferences>().mod69LowMemory().get()) {
                1
            } else {
                RECYCLER_VIEW_CACHE_SIZE
            },
            // KMK <--
        )
        recycler.isVisible = false // Don't let the recycler layout yet
        recycler.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        recycler.isFocusable = false
        recycler.itemAnimator = null
        // KMK --> 69 mod P2
        if (mod69Sideways != null) {
            layoutManager.orientation = RecyclerView.HORIZONTAL
            layoutManager.reverseLayout = mod69Sideways == "rtl"
        }
        // KMK <--
        recycler.layoutManager = layoutManager
        recycler.adapter = adapter
        recycler.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, rawDy: Int) {
                    onScrolled()
                    // KMK --> 69 mod P2: sideways strips move along x
                    val dy = if (mod69Sideways != null) dx * mod69Direction else rawDy
                    // KMK <--

                    if ((dy > threshold || dy < -threshold) && activity.viewModel.state.value.menuVisible) {
                        activity.hideMenu()
                    }

                    if (dy < 0) {
                        val firstIndex = layoutManager.findFirstVisibleItemPosition()
                        val firstItem = adapter.items.getOrNull(firstIndex)
                        if (firstItem is ChapterTransition.Prev && firstItem.to != null) {
                            activity.requestPreloadChapter(firstItem.to)
                        }
                    }

                    val lastIndex = layoutManager.findLastEndVisibleItemPosition()
                    val lastItem = adapter.items.getOrNull(lastIndex)
                    if (lastItem is ChapterTransition.Next && lastItem.to == null) {
                        activity.showMenu()
                    }
                }
            },
        )
        recycler.tapListener = tap@{ event ->
            // KMK -->
            val pos = mod69PositionOf(event)
            if (activity.mod69IsAtEdge(event)) return@tap
            activity.mod69Flash(pos)
            when (val action = config.navigator.getAction(pos)) {
                is NavigationRegion.FUNCTION -> activity.mod69RunFunction(action.function)
                // KMK <--
                NavigationRegion.MENU -> activity.toggleMenu()
                NavigationRegion.NEXT, NavigationRegion.RIGHT -> scrollDown()
                NavigationRegion.PREV, NavigationRegion.LEFT -> scrollUp()
            }
        }
        // KMK --> 69 mod P2
        recycler.mod69DoubleTapListener = { event ->
            val function = config.mod69FunctionAt(mod69PositionOf(event), Mod69TouchGesture.DOUBLE)
                ?.takeIf { !activity.mod69IsAtEdge(event) }
            if (function != null) {
                activity.mod69Flash(mod69PositionOf(event))
                activity.mod69RunFunction(function)
            }
            function != null
        }
        // KMK <--
        recycler.longTapListener = f@{ event ->
            // KMK --> 69 mod P2: a function chosen for this zone replaces the page menu
            if (!activity.viewModel.state.value.menuVisible) {
                val function = config.mod69FunctionAt(mod69PositionOf(event), Mod69TouchGesture.LONG)
                if (activity.mod69IsAtEdge(event)) return@f true
                if (function != null && function != Mod69ReaderFunction.PAGE_MENU) {
                    activity.mod69Flash(mod69PositionOf(event))
                    activity.mod69RunFunction(function)
                    return@f true
                }
                if (function == null && activity.mod69StartHold(config.navigator.getAction(mod69PositionOf(event)))) return@f true
            }
            // KMK <--
            if (activity.viewModel.state.value.menuVisible || config.longTapEnabled) {
                val child = recycler.findChildViewUnder(event.x, event.y)
                if (child != null) {
                    val position = recycler.getChildAdapterPosition(child)
                    val item = adapter.items.getOrNull(position)
                    if (item is ReaderPage) {
                        activity.onPageLongTap(item)
                        return@f true
                    }
                }
            }
            false
        }

        config.imagePropertyChangedListener = {
            refreshAdapter()
        }

        config.themeChangedListener = {
            ActivityCompat.recreate(activity)
        }

        config.doubleTapZoomChangedListener = {
            frame.doubleTapZoom = it /* KMK --> */ && mod69Sideways == null /* KMK <-- */
        }

        // KMK -->
        config.pinchToZoomChangedListener = {
            frame.pinchToZoom = it /* KMK --> */ && mod69Sideways == null /* KMK <-- */
        }

        config.webtoonScaleTypeChangedListener = f@{ scaleType ->
            if (!isContinuous && !readerPreferences.longStripGapSmartScale.get()) return@f
            // KMK --> 69 mod P2
            if (mod69Sideways != null) return@f
            // KMK <--

            recycler.post {
                recycler.doOnLayout doOnLayout@{
                    val currentWidth = recycler.width
                    val currentHeight = recycler.originalHeight
                    if (currentWidth <= 0 || currentHeight <= 0) return@doOnLayout

                    if (scaleType == ReaderPreferences.WebtoonScaleType.FIT) {
                        recycler.scaleTo(1f)
                        return@doOnLayout
                    }

                    val desiredRatio = scaleType.ratio
                    val screenRatio = currentWidth.toFloat() / currentHeight
                    val desiredWidth = currentHeight * desiredRatio
                    val desiredScale = desiredWidth / currentWidth

                    if (screenRatio > desiredRatio) {
                        recycler.scaleTo(desiredScale)
                    } else {
                        recycler.scaleTo(1f)
                    }
                }
            }
        }
        // KMK <--

        config.zoomPropertyChangedListener = {
            frame.zoomOutDisabled = it
        }

        config.navigationModeChangedListener = {
            val showOnStart = config.navigationOverlayOnStart || config.forceNavigationOverlay
            // KMK -->
            activity.mod69ZoneRects = config.navigator.getRegions().map { it.rectF }
            // KMK <--
            activity.binding.navigationOverlay.setNavigation(config.navigator, showOnStart)
        }

        frame.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        frame.addView(recycler)
    }

    // KMK --> 69 mod P2: where the finger is, 0 to 1 across the reader
    private fun mod69PositionOf(event: MotionEvent): PointF {
        val viewPosition = IntArray(2)
        recycler.getLocationOnScreen(viewPosition)
        val viewPositionRelativeToWindow = IntArray(2)
        recycler.getLocationInWindow(viewPositionRelativeToWindow)
        return PointF(
            (event.rawX - viewPosition[0] + viewPositionRelativeToWindow[0]) / recycler.width,
            (event.rawY - viewPosition[1] + viewPositionRelativeToWindow[1]) / recycler.originalHeight,
        )
    }
    // KMK <--

    private fun checkAllowPreload(page: ReaderPage?): Boolean {
        // Page is transition page - preload allowed
        page ?: return true

        // Initial opening - preload allowed
        currentPage ?: return true

        val nextItem = adapter.items.getOrNull(adapter.items.size - 1)
        val nextChapter = (nextItem as? ChapterTransition.Next)?.to ?: (nextItem as? ReaderPage)?.chapter

        // Allow preload for
        // 1. Going between pages of same chapter
        // 2. Next chapter page
        return when (page.chapter) {
            (currentPage as? ReaderPage)?.chapter -> true
            nextChapter -> true
            else -> false
        }
    }

    /**
     * Returns the view this viewer uses.
     */
    override fun getView(): View {
        return frame
    }

    /**
     * Destroys this viewer. Called when leaving the reader or swapping viewers.
     */
    override fun destroy() {
        super.destroy()
        scope.cancel()
    }

    /**
     * Called from the RecyclerView listener when a [page] is marked as active. It notifies the
     * activity of the change and requests the preload of the next chapter if this is the last page.
     */
    private fun onPageSelected(page: ReaderPage, allowPreload: Boolean) {
        val pages = page.chapter.pages ?: return
        logcat { "onPageSelected: ${page.number}/${pages.size}" }
        activity.onPageSelected(page)

        // Preload next chapter once we're within the last 5 pages of the current chapter
        val inPreloadRange = pages.size - page.number < 5
        if (inPreloadRange && allowPreload && page.chapter == adapter.currentChapter) {
            logcat { "Request preload next chapter because we're at page ${page.number} of ${pages.size}" }
            val nextItem = adapter.items.getOrNull(adapter.items.size - 1)
            val transitionChapter = (nextItem as? ChapterTransition.Next)?.to ?: (nextItem as?ReaderPage)?.chapter
            if (transitionChapter != null) {
                logcat { "Requesting to preload chapter ${transitionChapter.chapter.chapter_number}" }
                activity.requestPreloadChapter(transitionChapter)
            }
        }
    }

    /**
     * Called from the RecyclerView listener when a [transition] is marked as active. It request the
     * preload of the destination chapter of the transition.
     */
    private fun onTransitionSelected(transition: ChapterTransition) {
        logcat { "onTransitionSelected: $transition" }
        val toChapter = transition.to
        if (toChapter != null) {
            logcat { "Request preload destination chapter because we're on the transition" }
            activity.requestPreloadChapter(toChapter)
        }
    }

    /**
     * Tells this viewer to set the given [chapters] as active.
     */
    override fun setChapters(chapters: ViewerChapters) {
        val forceTransition = config.alwaysShowChapterTransition || currentPage is ChapterTransition
        adapter.setChapters(chapters, forceTransition)

        if (recycler.isGone) {
            logcat { "Recycler first layout" }
            val pages = chapters.currChapter.pages ?: return
            moveToPage(
                pages[
                    // KMK --> 69 mod S5: never start on a hidden page
                    eu.kanade.tachiyomi.ui.reader.Mod69HiddenPages.nearestShown(pages, min(chapters.currChapter.requestedPage, pages.lastIndex)),
                    // KMK <--
                ],
            )
            recycler.isVisible = true
        }
    }

    /**
     * Tells this viewer to move to the given [page].
     */
    override fun moveToPage(page: ReaderPage) {
        val position = adapter.items.indexOf(page)
        if (position != -1) {
            layoutManager.scrollToPositionWithOffset(position, 0)
            if (layoutManager.findLastEndVisibleItemPosition() == -1) {
                onScrolled(pos = position)
            }
        } else {
            logcat { "Page $page not found in adapter" }
        }
    }

    fun onScrolled(pos: Int? = null) {
        val position = pos ?: layoutManager.findLastEndVisibleItemPosition()
        val item = adapter.items.getOrNull(position)
        val allowPreload = checkAllowPreload(item as? ReaderPage)
        if (item != null && currentPage != item) {
            currentPage = item
            when (item) {
                is ReaderPage -> onPageSelected(item, allowPreload)
                is ChapterTransition -> onTransitionSelected(item)
            }
        }
    }

    /**
     * Scrolls up by [scrollDistance].
     */
    fun /* KMK: was private */ scrollUp() {
        // KMK --> 69 mod P2
        if (mod69Sideways != null) {
            if (config.usePageTransitions) {
                recycler.smoothScrollBy(-scrollDistance * mod69Direction, 0)
            } else {
                recycler.scrollBy(-scrollDistance * mod69Direction, 0)
            }
            return
        }
        // KMK <--
        if (config.usePageTransitions) {
            recycler.smoothScrollBy(0, -scrollDistance)
        } else {
            recycler.scrollBy(0, -scrollDistance)
        }
    }

    /**
     * Scrolls one screen over a period of time
     */
    fun linearScroll(duration: Duration) {
        recycler.smoothScrollBy(
            0,
            activity.resources.displayMetrics.heightPixels,
            LinearInterpolator(),
            duration.inWholeMilliseconds.toInt(),
        )
    }

    /**
     * Scrolls down by [scrollDistance].
     */
    /* [EXH] private */
    // KMK --> 69 mod R14: zoom button
    fun mod69ZoomBy(factor: Float) = recycler.mod69ZoomBy(factor)

    private var mod69FitDone = false

    /**
     * 69 mod: a strip is never wider than the screen, so "fit height" and "original size" zoom the whole strip in until
     * the page that is read now has the wanted size. The zoom stays for the other pages of the strip.
     */
    fun mod69ApplyFit() {
        if (mod69Sideways != null) return
        val fit = config.mod69StripFit
        if (fit != 4 && fit != 5) {
            // only undo a zoom that came from here
            if (mod69FitDone) recycler.scaleTo(1f)
            mod69FitDone = false
            return
        }
        // the page in the middle of the screen; currentPage is already the next one when its top edge shows
        val middle = recycler.findChildViewUnder(recycler.width / 2f, recycler.originalHeight / 2f)
            ?.let(recycler::getChildAdapterPosition)
            ?.takeIf { adapter.items.getOrNull(it) is ReaderPage }
        val index = middle ?: adapter.items.indexOf(currentPage as? ReaderPage ?: return)
        val picture = (recycler.findViewHolderForAdapterPosition(index) as? WebtoonPageHolder)?.mod69PictureSize() ?: return
        val width = recycler.width.toFloat()
        if (width <= 0f || picture.width <= 0 || picture.height <= 0) return
        val rate = if (fit == 4) {
            recycler.originalHeight / (width * picture.height / picture.width)
        } else {
            picture.width / width
        }
        mod69FitDone = true
        recycler.scaleTo(rate.coerceAtLeast(1f))
        if (fit == 4 && rate > 1f) {
            // the page fills the screen exactly, so it starts at the top
            layoutManager.scrollToPositionWithOffset(index, 0)
            recycler.mod69ShowTop()
        }
    }

    /** Called when a page has its picture; the first one of a newly opened strip sets the zoom. */
    fun mod69PageReady(page: ReaderPage) {
        if (!mod69FitDone && page == currentPage) recycler.post { mod69ApplyFit() }
    }
    // KMK <--

    fun scrollDown() {
        // SY -->
        if (!isContinuous && tapByPage) {
            val currentPage = currentPage
            if (currentPage is ReaderPage) {
                val position = adapter.items.indexOf(currentPage)
                val nextItem = adapter.items.getOrNull(position + 1)
                if (nextItem is ReaderPage) {
                    if (config.usePageTransitions) {
                        recycler.smoothScrollToPosition(position + 1)
                    } else {
                        recycler.scrollToPosition(position + 1)
                    }
                    return
                }
            }
        }
        scrollDownBy()
    }

    private fun scrollDownBy() {
        // SY <--
        // KMK --> 69 mod P2
        if (mod69Sideways != null) {
            if (config.usePageTransitions) {
                recycler.smoothScrollBy(scrollDistance * mod69Direction, 0)
            } else {
                recycler.scrollBy(scrollDistance * mod69Direction, 0)
            }
            return
        }
        // KMK <--
        if (config.usePageTransitions) {
            recycler.smoothScrollBy(0, scrollDistance)
        } else {
            recycler.scrollBy(0, scrollDistance)
        }
    }

    /**
     * Called from the containing activity when a key [event] is received. It should return true
     * if the event was handled, false otherwise.
     */
    override fun handleKeyEvent(event: KeyEvent): Boolean {
        val isUp = event.action == KeyEvent.ACTION_UP

        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (!config.volumeKeysEnabled || activity.viewModel.state.value.menuVisible) {
                    return false
                } else if (isUp) {
                    if (!config.volumeKeysInverted) scrollDown() else scrollUp()
                }
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (!config.volumeKeysEnabled || activity.viewModel.state.value.menuVisible) {
                    return false
                } else if (isUp) {
                    if (!config.volumeKeysInverted) scrollUp() else scrollDown()
                }
            }
            KeyEvent.KEYCODE_MENU -> if (isUp) activity.toggleMenu()

            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_PAGE_UP,
            -> if (isUp) scrollUp()

            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_PAGE_DOWN,
            -> if (isUp) scrollDown()
            else -> return false
        }
        return true
    }

    /**
     * Called from the containing activity when a generic motion [event] is received. It should
     * return true if the event was handled, false otherwise.
     */
    override fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        return false
    }

    /**
     * Notifies adapter of changes around the current page to trigger a relayout in the recycler.
     * Used when an image configuration is changed.
     */
    private fun refreshAdapter() {
        // KMK -->
        mod69ApplyFit()
        // KMK <--
        val position = layoutManager.findLastEndVisibleItemPosition()
        adapter.refresh()
        adapter.notifyItemRangeChanged(
            max(0, position - 3),
            min(position + 3, adapter.itemCount - 1),
        )
    }
}

// Double the cache size to reduce rebinds/recycles incurred by the extra layout space on scroll direction changes
private const val RECYCLER_VIEW_CACHE_SIZE = 4
