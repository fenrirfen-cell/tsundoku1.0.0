package eu.kanade.tachiyomi.ui.reader.viewer.pager

import uy.kohesive.injekt.api.get
import kotlinx.coroutines.launch
import android.graphics.PointF
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams
import androidx.core.view.children
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.viewpager.widget.ViewPager
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.InsertPage
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.injectLazy
import kotlin.math.min

/**
 * Implementation of a [Viewer] to display pages with a [ViewPager].
 */
@Suppress("LeakingThis")
abstract class PagerViewer(val activity: ReaderActivity) : Viewer {

    val downloadManager: DownloadManager by injectLazy()

    private val scope = MainScope()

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
    private val adapter = PagerViewerAdapter(this)

    /**
     * Currently active item. It can be a chapter page or a chapter transition.
     */
    private var currentPage: Any? = null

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
        pager.addOnPageChangeListener(pagerListener)
        scope.launch {
            uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>().pagerBookFlip.changes()
                .collect { setBookFlip(it) }
        }
        pager.tapListener = { event ->
            val viewPosition = IntArray(2)
            pager.getLocationOnScreen(viewPosition)
            val viewPositionRelativeToWindow = IntArray(2)
            pager.getLocationInWindow(viewPositionRelativeToWindow)
            val pos = PointF(
                (event.rawX - viewPosition[0] + viewPositionRelativeToWindow[0]) / pager.width,
                (event.rawY - viewPosition[1] + viewPositionRelativeToWindow[1]) / pager.height,
            )
            // MugiVerse: a tap on the chapter ending's own buttons doesn't also turn the page
            if (!eu.kanade.presentation.reader.MugiChapterEndState.tapZoneSuppressed(android.os.SystemClock.uptimeMillis())) when (config.navigator.getAction(pos)) {
                NavigationRegion.MENU -> activity.toggleMenu()
                NavigationRegion.NEXT -> moveToNext()
                NavigationRegion.PREV -> moveToPrevious()
                NavigationRegion.RIGHT -> moveRight()
                NavigationRegion.LEFT -> moveLeft()
            }
        }
        pager.longTapListener = f@{
            if (activity.viewModel.state.value.menuVisible || config.longTapEnabled) {
                val item = pageOf(adapter.items.getOrNull(pager.currentItem))
                if (item is ReaderPage) {
                    activity.onPageLongTap(item)
                    return@f true
                }
            }
            false
        }

        // MugiVerse: two pages switched on/off (or cover / shadow changed): lay the pages out again
        config.twoPagesChangedListener = {
            // the settings report their current value when the reader opens too: only lay the
            // pages out again when something actually changed (otherwise every page reloads)
            lastChapters?.takeIf { laidOut != layoutKey() }?.let { chapters ->
                val here = currentPage as? ReaderPage
                setChaptersInternal(chapters)
                here?.let(::moveToPage)
            }
        }

        config.dualPageSplitChangedListener = { enabled ->
            if (!enabled) {
                cleanupPageSplit()
            }
        }

        config.imagePropertyChangedListener = {
            refreshAdapter()
        }

        config.navigationModeChangedListener = {
            val requestShow = config.navigationOverlayOnStart || config.forceNavigationOverlay
            val showOnStart = requestShow && !activity.tapZonesShownInSession
            if (showOnStart) activity.tapZonesShownInSession = true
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

    /**
     * Returns the PagerPageHolder for the provided page
     */
    private fun getPageHolder(page: ReaderPage): PagerPageHolder? =
        pager.children
            .flatMap { if (it is PagerSpreadHolder) it.holders.asSequence() else sequenceOf(it) }
            .filterIsInstance(PagerPageHolder::class.java)
            .firstOrNull { it.item == page }

    /** MugiVerse: whether pages show two at a time (left/right paged modes on a wide screen). */
    fun twoPagesOn(): Boolean =
        this !is VerticalPagerViewer &&
            eu.kanade.tachiyomi.ui.reader.viewer.MugiTwoPages.wanted(config.twoPages, activity.resources.configuration)

    /** A spread stands for its later page (your place); anything else is itself. */
    private fun pageOf(item: Any?): Any? = (item as? ReaderSpread)?.later ?: item

    private var lastChapters: ViewerChapters? = null

    /** How the pages were last laid out (two pages, cover alone, shadow). */
    private var laidOut: Triple<Boolean, Boolean, Boolean>? = null
    private fun layoutKey() = Triple(twoPagesOn(), config.coverAlone, config.bookShadow)

    /**
     * Called when a new page (either a [ReaderPage] or [ChapterTransition]) is marked as active
     */
    private fun onPageChange(position: Int) {
        val page = pageOf(adapter.items.getOrNull(position))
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
                    false
                else -> true
            }
            currentPage = page
            when (page) {
                is ReaderPage -> onReaderPageSelected(page, allowPreload, forward)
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
    private fun onReaderPageSelected(page: ReaderPage, allowPreload: Boolean, forward: Boolean) {
        val pages = page.chapter.pages ?: return
        logcat { "onReaderPageSelected: ${page.number}/${pages.size}" }
        activity.onPageSelected(page)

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
    private fun setChaptersInternal(chapters: ViewerChapters) {
        lastChapters = chapters
        laidOut = layoutKey()
        // Remove listener so the change in item doesn't trigger it
        pager.removeOnPageChangeListener(pagerListener)

        val forceTransition = config.alwaysShowChapterTransition ||
            adapter.items.getOrNull(pager.currentItem) is ChapterTransition
        adapter.setChapters(chapters, forceTransition)

        // Layout the pager once a chapter is being set
        if (pager.isGone) {
            logcat { "Pager first layout" }
            val pages = chapters.currChapter.pages ?: return
            moveToPage(pages[min(chapters.currChapter.requestedPage, pages.lastIndex)])
            pager.isVisible = true
        }

        pager.addOnPageChangeListener(pagerListener)
        // Manually call onPageChange to update the UI
        onPageChange(pager.currentItem)
    }

    /**
     * Tells this viewer to move to the given [page].
     */
    override fun moveToPage(page: ReaderPage) {
        val position = adapter.items.indexOfFirst { it == page || (it is ReaderSpread && it.has(page)) }
        if (position != -1) {
            val currentPosition = pager.currentItem
            pager.setCurrentItem(position, true)
            // manually call onPageChange since ViewPager listener is not triggered in this case
            if (currentPosition == position) {
                onPageChange(position)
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
        if (handlePanelMove(this !is R2LPagerViewer)) return
        if (pager.currentItem != adapter.count - 1) {
            val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
            if (holder != null && config.navigateToPan && holder.canPanRight()) {
                holder.panRight()
            } else {
                turnTo(pager.currentItem + 1)
            }
        }
    }

    /**
     * Moves to the page at the left.
     */
    protected open fun moveLeft() {
        if (handlePanelMove(this is R2LPagerViewer)) return
        if (pager.currentItem != 0) {
            val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
            if (holder != null && config.navigateToPan && holder.canPanLeft()) {
                holder.panLeft()
            } else {
                turnTo(pager.currentItem - 1)
            }
        }
    }

    // ---- Fenrir: turn pages like a book -----------------------------------------------------
    private var bookFlipOn = false
    private var curlView: eu.kanade.tachiyomi.ui.reader.viewer.text.webview.PageCurlView? = null
    private var flipping = false

    private fun setBookFlip(on: Boolean) {
        bookFlipOn = on && this !is VerticalPagerViewer
        pager.bookFlipTouch = if (bookFlipOn) ::onFlipTouch else null
    }

    // Finger-following curl (like the novel reader): drag a page and it curls under your finger;
    // let go past the middle (or flick) to turn it, otherwise it falls back.
    private var flipDownX = 0f
    private var flipDownY = 0f
    private var flipLastX = 0f
    private var flipLastY = 0f
    private var flipVelocity: android.view.VelocityTracker? = null
    private var flipDrag = 0 // 0 none, 1 capturing, 2 dragging
    private var flipBase = 0
    private var flipForward = true
    private var flipPending: Boolean? = null
    private var flipMulti = false

    private val mirrored get() = this is R2LPagerViewer
    private fun localX(x: Float) = if (mirrored) pager.width - x else x

    private fun onFlipTouch(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                flipDownX = ev.x; flipDownY = ev.y; flipLastX = ev.x; flipLastY = ev.y
                flipMulti = false
                flipVelocity?.recycle()
                flipVelocity = android.view.VelocityTracker.obtain().also { it.addMovement(ev) }
                return flipping
            }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                flipMulti = true
                return flipDrag != 0
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                flipVelocity?.addMovement(ev)
                flipLastX = ev.x; flipLastY = ev.y
                if (flipDrag == 2) {
                    if (flipForward) curlView?.dragTo(localX(ev.x), ev.y) else curlView?.dragBackTo(localX(ev.x), ev.y)
                    return true
                }
                if (flipDrag == 1) return true
                if (flipping || flipMulti) return flipping
                val dx = ev.x - flipDownX
                val dy = ev.y - flipDownY
                val slop = android.view.ViewConfiguration.get(activity).scaledTouchSlop * 1.5f
                if (kotlin.math.abs(dx) < slop || kotlin.math.abs(dx) < kotlin.math.abs(dy) * 1.2f) return false
                // Dragging toward the left shows the page on the right, and the other way round.
                val towardRight = dx < 0
                val holder = (currentPage as? ReaderPage)?.let(::getPageHolder)
                if (holder != null && (if (towardRight) holder.canPanRight() else holder.canPanLeft())) return false
                val target = (pager.currentItem + if (towardRight) 1 else -1).let { if (it in 0 until adapter.count) skipTransition(it) else it }
                if (target !in 0 until adapter.count) return false
                startInteractiveFlip(target)
                return true
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                val vt = flipVelocity
                vt?.addMovement(ev)
                vt?.computeCurrentVelocity(1000)
                val vx = (vt?.xVelocity ?: 0f).let { if (mirrored) -it else it }
                vt?.recycle(); flipVelocity = null
                if (flipDrag == 0) return flipping
                val w = pager.width.toFloat()
                val x = localX(ev.x)
                val fling = kotlin.math.abs(vx) > 900f
                val commit = ev.actionMasked == android.view.MotionEvent.ACTION_UP && if (flipForward) {
                    if (fling) vx < 0 else x < w * 0.55f
                } else {
                    if (fling) vx > 0 else x > w * 0.45f
                }
                if (flipDrag == 1) flipPending = commit else finishInteractiveFlip(commit)
                return true
            }
        }
        return flipDrag != 0
    }

    /**
     * Book mode turns straight into the next (or previous) chapter: when the page you're turning
     * to is the "chapter finished" card and the other chapter's page is already there, go to it.
     */
    private fun skipTransition(target: Int): Int {
        val step = if (target > pager.currentItem) 1 else -1
        val item = adapter.items.getOrNull(target)
        if (item is ChapterTransition) {
            val beyond = adapter.items.getOrNull(target + step)
            if (beyond is ReaderPage || beyond is ReaderSpread) return target + step
        }
        return target
    }

    private fun ensureCurl(parent: android.view.ViewGroup, w: Int, h: Int): eu.kanade.tachiyomi.ui.reader.viewer.text.webview.PageCurlView {
        val v = curlView ?: eu.kanade.tachiyomi.ui.reader.viewer.text.webview.PageCurlView(activity).also { curlView = it }
        if (v.parent !== parent) {
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            parent.addView(v, parent.indexOfChild(pager) + 1, android.view.ViewGroup.LayoutParams(w, h))
        }
        v.x = pager.x
        v.y = pager.y
        v.scaleX = if (mirrored) -1f else 1f
        v.backColor = android.graphics.Color.rgb(226, 223, 214)
        return v
    }

    private fun mirroredShot(shot: android.graphics.Bitmap): android.graphics.Bitmap {
        if (!mirrored) return shot
        return android.graphics.Bitmap.createBitmap(shot.width, shot.height, android.graphics.Bitmap.Config.ARGB_8888).also { m ->
            android.graphics.Canvas(m).apply { scale(-1f, 1f, shot.width / 2f, 0f); drawBitmap(shot, 0f, 0f, null) }
            shot.recycle()
        }
    }

    private fun startInteractiveFlip(target: Int) {
        val parent = pager.parent as? android.view.ViewGroup ?: return
        val w = pager.width
        val h = pager.height
        if (w <= 0 || h <= 0) return
        flipping = true
        flipDrag = 1
        flipBase = pager.currentItem
        flipForward = if (mirrored) target < pager.currentItem else target > pager.currentItem
        flipPending = null
        val cornerTop = flipDownY < h / 2f
        capturePager { shot ->
            if (shot == null) {
                flipDrag = 0; flipping = false
                pager.setCurrentItem(target, false)
                return@capturePager
            }
            val bmp = mirroredShot(shot)
            val v = ensureCurl(parent, w, h)
            // Forward: the corner starts under your finger. Back: the page comes in from the spine side.
            // Forward: the corner starts under your finger. Back: the fold follows your finger.
            val sx = if (flipForward) localX(flipLastX) else 2f * localX(flipLastX) - w
            v.begin(bmp, flipForward, cornerTop, sx, flipLastY)
            v.visibility = View.VISIBLE
            pager.setCurrentItem(target, false)
            flipDrag = 2
            flipPending?.let { finishInteractiveFlip(it) }
        }
    }

    private fun finishInteractiveFlip(commit: Boolean) {
        val v = curlView
        flipDrag = 0
        if (v == null) { flipping = false; return }
        val w = v.pageWidth
        val turnedAway = if (flipForward) commit else !commit
        val tx = if (turnedAway) -w else w
        val lift = v.pageHeight * 0.08f
        val arc = if (!commit) 0f else if (v.cornerY == 0f) -lift else lift
        v.animateTo(tx, v.cornerY, arc, if (commit) 360L else 240L) {
            if (!commit) pager.setCurrentItem(flipBase, false)
            v.postDelayed({
                v.visibility = View.INVISIBLE
                v.clear()
                flipping = false
            }, if (commit) 0L else 60L)
        }
    }

    private fun turnTo(requested: Int) {
        val target = if (bookFlipOn && requested in 0 until adapter.count) skipTransition(requested) else requested
        if (!bookFlipOn || flipping || target !in 0 until adapter.count) {
            if (!flipping) pager.setCurrentItem(target, config.usePageTransitions)
            return
        }
        val forward = if (mirrored) target < pager.currentItem else target > pager.currentItem
        val parent = pager.parent as? android.view.ViewGroup
        val w = pager.width
        val h = pager.height
        if (parent == null || w <= 0 || h <= 0) {
            pager.setCurrentItem(target, false)
            return
        }
        flipping = true
        capturePager { shot ->
            if (shot == null) {
                flipping = false
                pager.setCurrentItem(target, false)
                return@capturePager
            }
            val bmp = mirroredShot(shot)
            val v = ensureCurl(parent, w, h)
            val fw = bmp.width.toFloat()
            val fh = bmp.height.toFloat()
            if (forward) {
                // Lift the bottom corner and turn the page over to the left.
                v.begin(bmp, true, false, fw - 1f, fh - 1f)
            } else {
                // Going back: the previous page lifts off the spine and lays down from the left.
                v.begin(bmp, false, false, -fw, fh - 1f)
            }
            v.visibility = View.VISIBLE
            pager.setCurrentItem(target, false)
            v.animateTo(if (forward) -fw else fw, fh, fh * 0.13f, 520L, smooth = true) {
                v.visibility = View.INVISIBLE
                v.clear()
                flipping = false
            }
        }
    }

    private fun capturePager(onResult: (android.graphics.Bitmap?) -> Unit) {
        val w = pager.width
        val h = pager.height
        val bmp = runCatching { android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888) }.getOrNull()
            ?: return onResult(null)
        val loc = IntArray(2)
        pager.getLocationInWindow(loc)
        try {
            android.view.PixelCopy.request(
                activity.window,
                android.graphics.Rect(loc[0], loc[1], loc[0] + w, loc[1] + h),
                bmp,
                { result ->
                    if (result == android.view.PixelCopy.SUCCESS) {
                        onResult(bmp)
                    } else {
                        bmp.recycle(); onResult(null)
                    }
                },
                android.os.Handler(android.os.Looper.getMainLooper()),
            )
        } catch (e: Throwable) {
            bmp.recycle()
            onResult(null)
        }
    }

    /**
     * Moves to the page at the top (or previous).
     */
    protected open fun moveUp() {
        moveToPrevious()
    }

    /**
     * Moves to the page at the bottom (or next).
     */
    protected open fun moveDown() {
        moveToNext()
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

    /**
     * Panel by panel: lets the current page step through its panels before the pager turns the page.
     * Returns true when the move was used for a panel.
     */
    private fun handlePanelMove(forward: Boolean): Boolean {
        if (!config.panelByPanel) return false
        val holder = (currentPage as? ReaderPage)?.let(::getPageHolder) ?: return false
        return if (forward) holder.panelNext() else holder.panelPrev()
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
}
