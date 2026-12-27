package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.graphics.PointF
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams
import androidx.annotation.ColorInt
import androidx.core.view.children
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.viewpager.widget.ViewPager
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.InsertPage
import eu.kanade.tachiyomi.ui.reader.model.ReaderItem
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchGesture
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import kotlin.math.min

/**
 * Implementation of a [Viewer] to display pages with a [ViewPager].
 */
@Suppress("LeakingThis")
abstract class PagerViewer(
    val activity: ReaderActivity,
    // KMK -->
    @ColorInt private val seedColor: Int? = null,
    // KMK <--
) : Viewer {

    // KMK -->
    private val mod69Prefs by lazy {
        uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>()
    }
    // KMK <--

    val downloadManager: DownloadManager by injectLazy()

    val scope = MainScope()

    /**
     * View pager used by this viewer. It's abstract to implement L2R, R2L and vertical pagers on
     * top of this class.
     */
    val pager = createPager()

    /**
     * Configuration used by the pager, like allow taps, scale mode on images, page transitions...
     */
    val config = PagerConfig(this, scope)

    /**
     * Adapter of the pager.
     */
    private val adapter = PagerViewerAdapter(
        this,
        // KMK -->
        seedColor = seedColor,
        // KMK <--
    )

    /**
     * Currently active item. It can be a chapter page or a chapter transition.
     */
    /* [EXH] private */
    var currentPage: ReaderItem? = null

    /**
     * Viewer chapters to set when the pager enters idle mode. Otherwise, if the view was settling
     * or dragging, there'd be a noticeable and annoying jump.
     */
    private var awaitingIdleViewerChapters: ViewerChapters? = null

    /**
     * Whether the view pager is currently in idle mode. It sets the awaiting chapters if setting
     * this field to true.
     */
    private var isIdle = true
        set(value) {
            field = value
            if (value) {
                awaitingIdleViewerChapters?.let { viewerChapters ->
                    setChaptersInternal(viewerChapters)
                    awaitingIdleViewerChapters = null
                    if (viewerChapters.currChapter.pages?.size == 1) {
                        adapter.nextTransition?.to?.let(activity::requestPreloadChapter)
                    }
                }
            }
        }

    private val pagerListener = object : ViewPager.SimpleOnPageChangeListener() {
        override fun onPageSelected(position: Int) {
            // SY -->
            if (pager.isRestoring) return
            // SY <--
            if (!activity.isScrollingThroughPages) {
                activity.hideMenu()
            }
            onPageChange(position)
        }

        override fun onPageScrollStateChanged(state: Int) {
            isIdle = state == ViewPager.SCROLL_STATE_IDLE
        }
    }

    init {
        pager.isVisible = false // Don't layout the pager yet
        pager.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        pager.isFocusable = false
        pager.offscreenPageLimit = 1
        pager.id = R.id.reader_pager
        pager.adapter = adapter
        // KMK --> 69 mod R1: page turn animation
        Mod69PageTransformers.create(
            uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>()
                .mod69PageTransition().get(),
            horizontal = this !is VerticalPagerViewer,
            isRtl = this is R2LPagerViewer,
        )?.let { (reverse, transformer) -> pager.setPageTransformer(reverse, transformer) }
        // KMK <--
        pager.addOnPageChangeListener(pagerListener)
        pager.tapListener = tap@{ event ->
            // KMK -->
            val pos = mod69PositionOf(event)
            if (activity.mod69IsAtEdge(event)) return@tap
            activity.mod69Flash(pos)
            when (val action = config.navigator.getAction(pos)) {
                is NavigationRegion.FUNCTION -> activity.mod69RunFunction(action.function)
                // KMK <--
                NavigationRegion.MENU -> activity.toggleMenu()
                // KMK --> 69 mod R22: step through panels first when panel reading is on
                NavigationRegion.NEXT -> mod69Next()
                NavigationRegion.PREV -> mod69Previous()
                NavigationRegion.RIGHT -> mod69MoveRight()
                NavigationRegion.LEFT -> mod69MoveLeft()
                // KMK <--
            }
        }
        // KMK --> 69 mod P3 / P7
        mod69ReadGestures()
        pager.mod69SetTurnSpeed(mod69Prefs.mod69TurnSpeed().get())
        pager.mod69CanPan = { forward ->
            val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
            when {
                holder == null -> false
                this is VerticalPagerViewer -> if (forward) holder.canPanDown() else holder.canPanUp()
                else -> if (forward) holder.canPanRight() else holder.canPanLeft()
            }
        }
        pager.mod69SwipeListener = { forward ->
            pager.setCurrentItem(pager.currentItem + if (forward) 1 else -1, config.usePageTransitions)
        }
        // KMK <--
        // KMK --> 69 mod P2
        pager.mod69ZoomPage = { (currentPage as? ReaderPage)?.let(::getPageHolder) }
        pager.mod69DoubleTapFunction = { event ->
            config.mod69FunctionAt(mod69PositionOf(event), Mod69TouchGesture.DOUBLE)?.takeIf { !activity.mod69IsAtEdge(event) }?.let { function ->
                {
                    activity.mod69Flash(mod69PositionOf(event))
                    activity.mod69RunFunction(function)
                }
            }
        }
        // KMK <--
        pager.longTapListener = f@{ event ->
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
                val item = adapter.joinedItems.getOrNull(pager.currentItem)
                val firstPage = item?.first as? ReaderPage
                val secondPage = item?.second as? ReaderPage
                if (firstPage is ReaderPage) {
                    activity.onPageLongTap(firstPage, secondPage)
                    return@f true
                }
            }
            false
        }

        config.dualPageSplitChangedListener = { enabled ->
            if (!enabled) {
                cleanupPageSplit()
            }
        }

        config.reloadChapterListener = {
            activity.reloadChapters(it)
        }

        config.imagePropertyChangedListener = {
            refreshAdapter()
        }

        config.navigationModeChangedListener = {
            val showOnStart = config.navigationOverlayOnStart || config.forceNavigationOverlay
            // KMK -->
            activity.mod69ZoneRects = config.navigator.getRegions().map { it.rectF }
            // KMK <--
            activity.binding.navigationOverlay.setNavigation(config.navigator, showOnStart)
        }
    }

    override fun destroy() {
        super.destroy()
        scope.cancel()
    }

    /**
     * Creates a new ViewPager.
     */
    abstract fun createPager(): Pager

    /**
     * Returns the view this viewer uses.
     */
    override fun getView(): View {
        return pager
    }

    // KMK --> 69 mod P2: where the finger is, 0 to 1 across the reader
    private fun mod69PositionOf(event: MotionEvent): PointF {
        val viewPosition = IntArray(2)
        pager.getLocationOnScreen(viewPosition)
        val viewPositionRelativeToWindow = IntArray(2)
        pager.getLocationInWindow(viewPositionRelativeToWindow)
        return PointF(
            (event.rawX - viewPosition[0] + viewPositionRelativeToWindow[0]) / pager.width,
            (event.rawY - viewPosition[1] + viewPositionRelativeToWindow[1]) / pager.height,
        )
    }

    // P5: with "walk over the page" on, every way of turning pages walks first
    private val mod69Walks get() = mod69Prefs.mod69Walk().get() != "off"

    private fun mod69WalkStep(forward: Boolean): Boolean =
        mod69Walks && (currentPage as? ReaderPage)?.let(::getPageHolder)?.mod69WalkStep(forward) == true

    fun mod69Next() {
        if (!mod69PanelStep(true) && !mod69WalkStep(true)) moveToNext()
    }

    fun mod69Previous() {
        if (!mod69PanelStep(false) && !mod69WalkStep(false)) moveToPrevious()
    }

    fun mod69MoveLeft() = when {
        !mod69Walks -> moveLeft()
        this is R2LPagerViewer -> mod69Next()
        else -> mod69Previous()
    }

    fun mod69MoveRight() = when {
        !mod69Walks -> moveRight()
        this is R2LPagerViewer -> mod69Previous()
        else -> mod69Next()
    }

    /** P5: draws this page again after it was turned or mirrored. */
    fun mod69ReloadPage(page: ReaderPage) {
        getPageHolder(page)?.mod69Reload()
    }

    /** P3 / P7: finger gestures and the speed of the animation; read again when they change. */
    fun mod69ReadGestures() {
        pager.mod69Gesture = mod69Prefs.mod69Gesture().get()
        pager.mod69SwipeDistance = mod69Prefs.mod69SwipeDistance().get()
    }
    // KMK <--

    // KMK --> 69 mod R14: zoom button
    fun mod69ZoomBy(factor: Float) {
        val holder = (currentPage as? ReaderPage)?.let(::getPageHolder) ?: return
        holder.mod69ZoomBy(factor)
    }
    // KMK <--

    /**
     * Returns the PagerPageHolder for the provided page
     */
    // KMK --> 69 mod R22
    private val mod69PanelMode
        get() = uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>().mod69PanelMode().get()

    private fun mod69PanelStep(forward: Boolean): Boolean {
        if (!mod69PanelMode) return false
        val holder = (currentPage as? ReaderPage)?.let(::getPageHolder) ?: return false
        return runCatching { holder.mod69PanelStep(forward, rightToLeft = this is R2LPagerViewer) }.getOrDefault(false)
    }
    // KMK <--

    private fun getPageHolder(page: ReaderPage): PagerPageHolder? =
        pager.children
            .filterIsInstance<PagerPageHolder>()
            .firstOrNull { it.item.first == page || it.item.second == page }

    /**
     * Called when a new page (either a [ReaderPage] or [ChapterTransition]) is marked as active
     */
    fun onPageChange(position: Int) {
        val pagePair = adapter.joinedItems.getOrNull(position)
        val page = pagePair?.first
        if (page != null && currentPage != page) {
            val allowPreload = checkAllowPreload(page as? ReaderPage)
            val forward = when {
                currentPage is ReaderPage && page is ReaderPage -> {
                    // if both pages have the same number, it's a split page with an InsertPage
                    if (page.number == (currentPage as ReaderPage).number) {
                        // the InsertPage is always the second in the reading direction
                        page is InsertPage
                    } else {
                        page.number > (currentPage as ReaderPage).number
                    }
                }
                currentPage is ChapterTransition.Prev && page is ReaderPage ->
                    // KMK --> 69 mod P5: when taps walk over the page, it has to start at its first corner
                    mod69Walks
                // KMK <--
                else -> true
            }
            currentPage = page
            when (page) {
                is ReaderPage -> onReaderPageSelected(page, allowPreload, forward, pagePair.second != null)
                is ChapterTransition -> onTransitionSelected(page)
            }
        }
    }

    private fun checkAllowPreload(page: ReaderPage?): Boolean {
        // Page is transition page - preload allowed
        page ?: return true

        // Initial opening - preload allowed
        currentPage ?: return true

        // Allow preload for
        // 1. Going to next chapter from chapter transition
        // 2. Going between pages of same chapter
        // 3. Next chapter page
        return when (page.chapter) {
            (currentPage as? ChapterTransition.Next)?.to -> true
            (currentPage as? ReaderPage)?.chapter -> true
            adapter.nextTransition?.to -> true
            else -> false
        }
    }

    /**
     * Called when a [ReaderPage] is marked as active. It notifies the
     * activity of the change and requests the preload of the next chapter if this is the last page.
     */
    private fun onReaderPageSelected(page: ReaderPage, allowPreload: Boolean, forward: Boolean, hasExtraPage: Boolean) {
        val pages = page.chapter.pages ?: return
        logcat { "onReaderPageSelected: ${page.number}/${pages.size}" }
        activity.onPageSelected(page, hasExtraPage)

        // Notify holder of page change
        getPageHolder(page)?.onPageSelected(forward)

        // Skip preload on inserts it causes unwanted page jumping
        if (page is InsertPage) {
            return
        }

        // Preload next chapter once we're within the last 5 pages of the current chapter
        val inPreloadRange = pages.size - page.number < 5
        if (inPreloadRange && allowPreload && page.chapter == adapter.currentChapter) {
            logcat { "Request preload next chapter because we're at page ${page.number} of ${pages.size}" }
            adapter.nextTransition?.to?.let(activity::requestPreloadChapter)
        }
    }

    /**
     * Called when a [ChapterTransition] is marked as active. It request the
     * preload of the destination chapter of the transition.
     */
    private fun onTransitionSelected(transition: ChapterTransition) {
        logcat { "onTransitionSelected: $transition" }
        val toChapter = transition.to
        if (toChapter != null) {
            logcat { "Request preload destination chapter because we're on the transition" }
            activity.requestPreloadChapter(toChapter)
        } else if (transition is ChapterTransition.Next) {
            // No more chapters, show menu because the user is probably going to close the reader
            activity.showMenu()
        }
    }

    /**
     * Tells this viewer to set the given [chapters] as active. If the pager is currently idle,
     * it sets the chapters immediately, otherwise they are saved and set when it becomes idle.
     */
    override fun setChapters(chapters: ViewerChapters) {
        if (isIdle) {
            setChaptersInternal(chapters)
        } else {
            awaitingIdleViewerChapters = chapters
        }
    }

    /**
     * Sets the active [chapters] on this pager.
     */
    internal fun setChaptersInternal(chapters: ViewerChapters) {
        // Remove listener so the change in item doesn't trigger it
        // since we're about to change the size of the items
        // If we don't the size change could put us on a new chapter
        pager.removeOnPageChangeListener(pagerListener)

        val forceTransition = config.alwaysShowChapterTransition ||
            adapter.joinedItems.getOrNull(pager.currentItem)?.first is ChapterTransition
        adapter.setChapters(chapters, forceTransition)

        // Layout the pager once a chapter is being set
        if (pager.isGone) {
            logcat { "Pager first layout" }
            val pages = chapters.currChapter.pages ?: return
            moveToPage(
                pages[
                    // KMK --> 69 mod S5: never start on a hidden page
                    eu.kanade.tachiyomi.ui.reader.Mod69HiddenPages.nearestShown(pages, min(chapters.currChapter.requestedPage, pages.lastIndex)),
                    // KMK <--
                ],
            )
            pager.isVisible = true
        }

        pager.addOnPageChangeListener(pagerListener)
        // Since we removed the listener while shifting,
        // Manually call onPageChange to update the UI
        onPageChange(pager.currentItem)
    }

    /**
     * Tells this viewer to move to the given [page].
     */
    override fun moveToPage(page: ReaderPage) {
        val position = adapter.joinedItems.indexOfFirst { it.first == page || it.second == page }
        if (position != -1) {
            val currentPosition = pager.currentItem
            pager.setCurrentItem(position, true)
            // manually call onPageChange since ViewPager listener is not triggered in this case
            if (currentPosition == position) {
                onPageChange(position)
            } else {
                // Call this since with double shift onPageChange wont get called (it shouldn't)
                // Instead just update the page count in ui
                val joinedItem = adapter.joinedItems.firstOrNull { it.first == page || it.second == page }
                activity.onPageSelected(
                    joinedItem?.first as? ReaderPage ?: page,
                    joinedItem?.second != null,
                )
            }
        } else {
            logcat { "Page $page not found in adapter" }
        }
    }

    /**
     * Moves to the next page.
     */
    open fun moveToNext() {
        moveRight()
    }

    /**
     * Moves to the previous page.
     */
    open fun moveToPrevious() {
        moveLeft()
    }

    /**
     * Moves to the page at the right.
     */
    protected open fun moveRight() {
        if (pager.currentItem != adapter.count - 1) {
            val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
            if (holder != null && config.navigateToPan && holder.canPanRight()) {
                holder.panRight()
            } else {
                pager.setCurrentItem(pager.currentItem + 1, config.usePageTransitions)
            }
        }
    }

    /**
     * Moves to the page at the left.
     */
    protected open fun moveLeft() {
        if (pager.currentItem != 0) {
            val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
            if (holder != null && config.navigateToPan && holder.canPanLeft()) {
                holder.panLeft()
            } else {
                pager.setCurrentItem(pager.currentItem - 1, config.usePageTransitions)
            }
        }
    }

    /**
     * Pans to the top of the page or if already on the top moves to the previous page.
     */
    protected open fun moveUp() {
        // KMK -->
        val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
        if (holder != null && holder.canPanUp()) {
            holder.panUp()
        } else {
            // KMK <--
            moveToPrevious()
        }
    }

    /**
     * Pans to the bottom of the page or if already on the bottom moves to the next page.
     */
    protected open fun moveDown() {
        // KMK -->
        val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
        if (holder != null && holder.canPanDown()) {
            holder.panDown()
        } else {
            // KMK <--
            moveToNext()
        }
    }

    /**
     * Resets the adapter in order to recreate all the views. Used when a image configuration is
     * changed.
     */
    private fun refreshAdapter() {
        val currentItem = pager.currentItem
        adapter.refresh()
        pager.adapter = adapter
        pager.setCurrentItem(currentItem, false)
    }

    /**
     * Called from the containing activity when a key [event] is received. It should return true
     * if the event was handled, false otherwise.
     */
    override fun handleKeyEvent(event: KeyEvent): Boolean {
        val isUp = event.action == KeyEvent.ACTION_UP
        val ctrlPressed = event.metaState.and(KeyEvent.META_CTRL_ON) > 0

        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (!config.volumeKeysEnabled || activity.viewModel.state.value.menuVisible) {
                    return false
                } else if (isUp) {
                    if (!config.volumeKeysInverted) moveDown() else moveUp()
                }
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (!config.volumeKeysEnabled || activity.viewModel.state.value.menuVisible) {
                    return false
                } else if (isUp) {
                    if (!config.volumeKeysInverted) moveUp() else moveDown()
                }
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (isUp) {
                    if (ctrlPressed) moveToNext() else moveRight()
                }
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (isUp) {
                    if (ctrlPressed) moveToPrevious() else moveLeft()
                }
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (isUp) moveDown()
            KeyEvent.KEYCODE_DPAD_UP -> if (isUp) moveUp()
            KeyEvent.KEYCODE_PAGE_DOWN -> if (isUp) moveDown()
            KeyEvent.KEYCODE_PAGE_UP -> if (isUp) moveUp()
            KeyEvent.KEYCODE_MENU -> if (isUp) activity.toggleMenu()
            else -> return false
        }
        return true
    }

    /**
     * Called from the containing activity when a generic motion [event] is received. It should
     * return true if the event was handled, false otherwise.
     */
    override fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_CLASS_POINTER != 0) {
            when (event.action) {
                MotionEvent.ACTION_SCROLL -> {
                    if (event.getAxisValue(MotionEvent.AXIS_VSCROLL) < 0.0f) {
                        moveDown()
                    } else {
                        moveUp()
                    }
                    return true
                }
            }
        }
        return false
    }

    fun onPageSplit(currentPage: ReaderPage, newPage: InsertPage) {
        activity.runOnUiThread {
            // Need to insert on UI thread else images will go blank
            adapter.onPageSplit(currentPage, newPage)
        }
    }

    private fun cleanupPageSplit() {
        adapter.cleanupPageSplit()
    }

    // SY -->
    fun updateShifting(page: ReaderPage? = null) {
        adapter.pageToShift = page ?: adapter.joinedItems.getOrNull(pager.currentItem)?.first as? ReaderPage
    }

    fun splitDoublePages(currentPage: ReaderPage) {
        adapter.splitDoublePages(currentPage)
    }

    fun getShiftedPage(): ReaderPage? = adapter.pageToShift
    // SY <--
}
