@file:Suppress("ktlint:standard:max-line-length")

package eu.kanade.tachiyomi.ui.reader.viewer.text.textview

import androidx.compose.foundation.layout.fillMaxWidth
import android.graphics.Canvas
import android.graphics.text.LineBreaker
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.data.database.models.toDomainChapter
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.text.NovelConfig
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.ChapterQueue
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.ContentConfig
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.ContentPipeline
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.ErrorFormatter
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelPageLoader
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelProgress
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.ProcessedContent
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.RenderTarget
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.ThemeUtils
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.TtsController
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.TtsHandoffState
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.handleNovelFlingGesture
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.localized
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import logcat.LogPriority
import logcat.logcat
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.novel.TDMR
import uy.kohesive.injekt.injectLazy
import kotlin.math.roundToInt

class NovelViewer(val activity: ReaderActivity) : Viewer {

    private val container = FrameLayout(activity)
    private lateinit var scrollView: NestedScrollView
    private lateinit var contentContainer: LinearLayout
    private val inlineFeedback by lazy {
        NovelTextViewInlineFeedback(activity, contentContainer, scope)
    }
    private val textRenderer by lazy {
        NovelTextRenderer(activity, preferences, scope)
    }
    private val preferences: ReaderPreferences by injectLazy()
    private val libraryPreferences: tachiyomi.domain.library.service.LibraryPreferences by injectLazy()
    private val contentPipeline = ContentPipeline(preferences)
    private var isAutoScrolling = false
    private var autoScrollJob: Job? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val config = NovelConfig(scope)
    private val navigator get() = config.navigator

    private var loadJob: Job? = null
    private var attachListener: View.OnAttachStateChangeListener? = null
    private var currentPage: ReaderPage? = null
    private var currentChapters: ViewerChapters? = null
    private var renderGeneration = 0L

    private data class LoadedChapter(
        val chapter: ReaderChapter,
        val block: ChapterTextBlock,
        val headerView: TextView,
        var separatorView: View? = null,
        var isLoaded: Boolean = false,
        // True once the chunk views received text - guards against false short-chapter
        // marks when the empty block has a smaller height than scrollView.
        var isTextSet: Boolean = false,
        // Holds pre-processed content to be rendered once the view is attached.
        var pendingContent: ProcessedContent? = null,
    )

    private val chapterQueue = ChapterQueue<LoadedChapter> { it.chapter.chapter.id }

    // Property accessors backed by chapterQueue so existing call sites keep
    // working. Mutations should go through chapterQueue's methods (append /
    // prepend / removeFirst / clear) so the cursor and id-set stay in sync.
    private val loadedChapters: List<LoadedChapter> get() = chapterQueue.all
    private var isLoadingNext: Boolean
        get() = chapterQueue.isLoadingNext
        set(value) {
            chapterQueue.isLoadingNext = value
        }
    private var isRestoringScroll = false
    private var currentChapterIndex: Int
        get() = chapterQueue.currentIndex
        set(value) {
            chapterQueue.currentIndex = value
        }
    private var disableScrollbarForSession = false

    private var lastSavedProgress = 0f

    // Set by restoreProgress, consumed by onChapterTextSet once the matching chapter's text is laid out.
    private var pendingRestoreChapterId: Long? = null
    private var pendingRestoreProgress = 0f

    // Cache the last resolved custom-font so content:// URIs are not re-copied on every style refresh.
    private var cachedFontUri: String? = null
    private var cachedTypeface: android.graphics.Typeface? = null

    // Debounce chapter transitions: require at least 350 ms between chapter index changes
    // to prevent oscillation when the scroll center hovers at a chapter boundary.
    private var lastChapterSwitchTime = 0L

    // Timestamp of the last chapter entry OR cleanup scroll adjustment.
    // Progress and threshold checks are suppressed for CHAPTER_ENTRY_GRACE_MS after this.
    // This handles two cases:
    //   1. Chapter boundary scroll positions compute ~50% before the user has scrolled in.
    //   2. cleanupDistantChapters() adjusts scrollY and fires a scroll event with stale
    //      layout coordinates, causing a ~50% reading.
    private var chapterEntryTime = 0L

    // Latched once the novel has no further chapter to append.
    private var reachedNovelEnd = false

    // Set after a failed infinite-scroll append; blocks auto-append retries until the user taps
    // the inline error banner (never auto-retries on its own).
    private var nextLoadRequiresManualRetry = false

    // Blocks flushing the backward-entry 1f baseline until a real scroll sample replaces it.
    private var awaitingFirstScrollSample = false
    private companion object {
        const val CHAPTER_ENTRY_GRACE_MS = 800L
        const val MUGI_ADD_PROMPT_TAG = "mugi_add_to_library_prompt"
        const val NEXT_CHAPTER_BUTTON_TAG = "next_chapter_button"
        const val PROGRESS_SAVE_DEBOUNCE_MS = 500L
    }

    private val gestureDetector = GestureDetector(
        activity,
        object : GestureDetector.SimpleOnGestureListener() {

            override fun onDown(e: MotionEvent): Boolean = true

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float,
            ): Boolean {
                if (!preferences.novelSwipeNavigation.get()) return false
                return handleNovelFlingGesture(
                    e1,
                    e2,
                    velocityX,
                    velocityY,
                    onPrevious = { activity.loadPreviousChapter() },
                    onNext = { activity.loadNextChapter() },
                )
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                // A hold ≥ long-press threshold means the user was selecting text, not tapping.
                // Without this guard, releasing after a long-press (which starts text selection)
                // also fires onSingleTapConfirmed and toggles the app bars.
                if (e.eventTime - e.downTime >= android.view.ViewConfiguration.getLongPressTimeout()) return true
                // MugiVerse: a tap on the chapter ending's own buttons isn't also a page/menu tap
                if (eu.kanade.presentation.reader.MugiChapterEndState.tapZoneSuppressed(android.os.SystemClock.uptimeMillis())) return true
                // Never toggle menu while text is selected
                if (loadedChapters.any { it.block.hasSelection() }) return false

                val pos = android.graphics.PointF(
                    e.x / container.width.toFloat(),
                    e.y / container.height.toFloat(),
                )

                if (preferences.navigationModeNovel.get() in ReaderPreferences.TAPZONE_ZONE_ONLY_MODES) {
                    val menuZone = navigator.getRegions().firstOrNull()?.rectF
                    if (menuZone != null && menuZone.contains(pos.x, pos.y)) {
                        activity.toggleMenu()
                        return true
                    }
                    return false
                }

                when (navigator.getAction(pos)) {
                    eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion.MENU -> {
                        activity.toggleMenu()
                    }
                    eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion.NEXT,
                    eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion.RIGHT,
                    -> {
                        if (isTextPagedMode()) textPageTurner.turn(true) else scrollView.smoothScrollBy(0, (container.height * 0.8).toInt())
                    }
                    eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion.PREV,
                    eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion.LEFT,
                    -> {
                        if (isTextPagedMode()) textPageTurner.turn(false) else scrollView.smoothScrollBy(0, -(container.height * 0.8).toInt())
                    }
                }

                return true
            }
        },
    ).apply {
        // Disable long press handling so TextView can handle text selection
        setIsLongpressEnabled(false)
    }

    init {
        config.navigationModeChangedListener = {
            activity.binding.navigationOverlay.setNavigation(config.navigator, true)
        }
        if (config.forceNavigationOverlay && !activity.tapZonesShownInSession) {
            activity.tapZonesShownInSession = true
            activity.binding.navigationOverlay.setNavigation(config.navigator, true)
        }
        initViews()
        container.addView(scrollView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        scrollView.post { installPageMasks() }
        observePreferences()
        setupScrollListener()
    }

    // ---- Paged reading for TextView ("Sliding" / "Page flip") -------------------------------
    // One page = one screen of text, cut at a whole line. TextPageTurner animates the turn.
    private fun isTextPagedMode(): Boolean = preferences.novelPagedMode.get() && !isAutoScrolling

    /** True while pages are turned (the status bar and menu then show "page / pages"). */
    fun isPagedModeActive(): Boolean = isTextPagedMode()

    // Fenrir: which page of the current chapter is showing, and how many it has, from the chapter's
    // title down to the end of its text, one screen of text per page.
    private var lastPageInfo = -1 to -1
    private fun publishTextPageInfo(scrollY: Int) {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return
        val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        if (vh <= 0 || !loaded.isTextSet) return
        val start = contentTopOf(loaded.headerView) ?: loaded.block.container.top
        val end = loaded.block.container.bottom
        if (end <= start) return
        val count = ((end - start + vh - 1) / vh).coerceAtLeast(1)
        val index = ((scrollY - start + vh / 3).coerceAtLeast(0) / vh).coerceIn(0, count - 1)
        if (lastPageInfo != index to count) {
            lastPageInfo = index to count
            activity.onNovelPageInfoChanged(index, count)
        }
    }

    private val textPageTurner by lazy {
        TextPageTurner(
            activity = activity,
            container = container,
            targetView = { if (spreadOn) container else scrollView },
            isCurl = { preferences.novelPagedFlipEffect.get() },
            swipeEnabled = { preferences.novelPagedSwipeEnabled.get() },
            commitFraction = { preferences.novelPagedDragCommitPercent.get() / 100f },
            backColor = { textPaperBackColor() },
            getPos = { scrollView.scrollY },
            setPos = { y -> scrollView.scrollTo(0, y); updatePageMasks() },
            nextPos = { forward -> textPageTarget(forward) },
            onEdge = { forward -> onTextPageEdge(forward) },
        )
    }

    private fun textPaperBackColor(): Int {
        val theme = preferences.novelTheme.get()
        val customBg = preferences.novelBackgroundColor.get()
        val (themeBg, _) = getThemeColors(theme)
        val bg = if (theme == "custom" && customBg != 0) customBg else themeBg
        return androidx.core.graphics.ColorUtils.blendARGB(bg, android.graphics.Color.BLACK, 0.07f)
    }

    private fun onTextPageEdge(forward: Boolean) {
        if (forward) activity.loadNextChapter() else activity.loadPreviousChapter()
    }

    // Top/bottom (in scroll-content coordinates) of the text line at content y, if any.
    private fun textLineAt(y: Int): Pair<Int, Int>? {
        val root = scrollView.getChildAt(0) ?: return null
        var view: View = root
        var absTop = 0
        while (view is android.view.ViewGroup) {
            val group: android.view.ViewGroup = view
            var next: View? = null
            for (i in 0 until group.childCount) {
                val c = group.getChildAt(i)
                if (c.visibility != View.VISIBLE) continue
                val t = absTop + c.top
                if (y >= t && y < t + c.height) {
                    next = c
                    absTop = t
                    break
                }
            }
            view = next ?: return null
        }
        val tv = view as? TextView ?: return null
        val layout = tv.layout ?: return null
        val base = absTop + tv.totalPaddingTop
        val local = y - base
        if (local < 0 || local >= layout.height) return null
        val line = layout.getLineForVertical(local)
        return (base + layout.getLineTop(line)) to (base + layout.getLineBottom(line))
    }

    // Top of [v] in scroll-content coordinates (the same ones as scrollY), or null if it isn't laid out.
    private fun contentTopOf(v: View): Int? {
        val root = scrollView.getChildAt(0) ?: return null
        if (v.visibility != View.VISIBLE || !v.isLaidOut) return null
        var y = 0
        var c: View = v
        while (c !== root) {
            y += c.top
            c = c.parent as? View ?: return null
        }
        return y
    }

    // Fenrir: each chapter starts a new page with its title at the top. For every chapter after
    // the first: where its break starts (the ─── line, or the title) and where its title starts.
    private fun chapterBreaks(): List<Pair<Int, Int>> = loadedChapters.mapNotNull { lc ->
        val title = contentTopOf(lc.headerView) ?: return@mapNotNull null
        if (title <= 0) return@mapNotNull null
        val start = lc.separatorView?.let { contentTopOf(it) }?.takeIf { it < title } ?: title
        start to title
    }

    // The next chapter's break that begins inside the page [cur, bottom), if any.
    private fun breakInside(cur: Int, bottom: Int): Pair<Int, Int>? =
        chapterBreaks().filter { (_, title) -> title > cur && title < bottom + 1 }.minByOrNull { it.second }
            ?.takeIf { (start, _) -> start < bottom }

    // Scroll position of the next/previous page, or null at the end/start of the loaded text.
    private fun textPageTarget(forward: Boolean): Int? {
        // Fenrir: two pages side by side turn two at a time
        if (spreadOn) {
            val cur = scrollView.scrollY
            val first = textPageTarget(forward, cur) ?: return null
            return textPageTarget(forward, first) ?: first
        }
        return textPageTarget(forward, scrollView.scrollY)
    }

    private fun textPageTarget(forward: Boolean, cur: Int): Int? {
        val raw = textPageTargetRaw(forward, cur)
        val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        return if (forward) {
            // The next chapter's title on this page: the next page starts at that title.
            val br = if (vh > 0) chapterBreaks().filter { (_, title) -> title > cur && title <= cur + vh }.minByOrNull { it.second } else null
            br?.second ?: raw
        } else {
            raw ?: return null
            // Going back past the start of this chapter's title: stop at the title.
            val br = chapterBreaks().filter { (_, title) -> title in (raw + 1) until cur }.maxByOrNull { it.second }
            br?.second ?: raw
        }
    }

    private fun textPageTargetRaw(forward: Boolean, cur: Int = scrollView.scrollY): Int? {
        applyPagedPadding(true)
        val child = scrollView.getChildAt(0) ?: return null
        val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        if (vh <= 0) return null
        // with two pages side by side the right page may start past the last scroll position
        val range = (child.height - vh).coerceAtLeast(0) + (if (spreadOn) vh else 0)
        return if (forward) {
            if (cur >= range) return null
            val bottom = cur + vh
            var to = bottom
            // A line cut by the bottom edge starts the next page instead.
            textLineAt(bottom - 1)?.let { (top, lineBottom) ->
                if (lineBottom > bottom && top > cur) to = top
            }
            to.coerceAtMost(range).takeIf { it > cur }
        } else {
            if (cur <= 0) return null
            var to = cur - vh
            if (to > 0) {
                // Don't start the previous page with a half-cut line.
                textLineAt(to)?.let { (top, lineBottom) ->
                    if (top < to && lineBottom < cur) to = lineBottom
                }
            }
            to.coerceAtLeast(0).takeIf { it < cur }
        }
    }

    // ---- Two pages side by side (wide screens held sideways) ---------------------------------
    // The text takes the left half; the right half draws the same text again, one page further on,
    // so it reads like an open book. Pages then turn two at a time.
    private val mugiReaderPrefs: ReaderPreferences by injectLazy()
    private var spreadOn = false
    private var spreadMirror: SpreadMirror? = null

    private fun wantSpread(): Boolean {
        if (!isTextPagedMode()) return false
        val w = container.width
        val h = container.height
        if (w <= 0 || h <= 0) return false
        // Reader settings → Two pages (Auto also covers an unfolded Fold held normally)
        val d = activity.resources.displayMetrics.density
        val mode = runCatching {
            mugiReaderPrefs.twoPages.get()
        }.getOrDefault(0)
        return eu.kanade.tachiyomi.ui.reader.viewer.MugiTwoPages.wanted(mode, (w / d).toInt(), (h / d).toInt())
    }

    private fun applySpread() {
        val want = wantSpread()
        if (want == spreadOn) return
        spreadOn = want
        val lp = scrollView.layoutParams ?: return
        if (want) {
            val half = container.width / 2
            lp.width = half
            scrollView.layoutParams = lp
            val mirror = spreadMirror ?: SpreadMirror().also { m ->
                spreadMirror = m
                container.addView(m, FrameLayout.LayoutParams(half, FrameLayout.LayoutParams.MATCH_PARENT).apply { leftMargin = half })
            }
            (mirror.layoutParams as FrameLayout.LayoutParams).let { p ->
                p.width = half
                p.leftMargin = half
                mirror.layoutParams = p
            }
            mirror.visibility = View.VISIBLE
        } else {
            lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT
            scrollView.layoutParams = lp
            spreadMirror?.visibility = View.GONE
        }
    }

    private fun updateSpreadMirror() {
        val m = spreadMirror ?: return
        if (!spreadOn) return
        val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        val cur = scrollView.scrollY
        m.startY = textPageTarget(true, cur) ?: (cur + vh)
        m.invalidate()
    }

    private inner class SpreadMirror : View(activity) {
        var startY = 0
        private val paint = android.graphics.Paint()

        init {
            isClickable = false
            isFocusable = false
        }

        // Dec 17 (owner, Fold unfolded: "the novel wouldn't turn pages at all"): this right-hand page took no touches,
        // so taps and swipes there did nothing, and the tap zones (measured against the whole reader) never saw the
        // right side, where "next page" usually is. Its touches now go through the text page's own handling, moved
        // into the reader's coordinates (taps, page turns, menu).
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (!spreadOn) return false
            val moved = MotionEvent.obtain(ev)
            moved.offsetLocation((left - scrollView.left).toFloat(), (top - scrollView.top).toFloat())
            try {
                scrollView.dispatchTouchEvent(moved)
            } finally {
                moved.recycle()
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            val root = scrollView.getChildAt(0) ?: return
            val top = scrollView.top + scrollView.paddingTop
            val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
            val bg = pageMaskColor()
            canvas.drawColor(bg)
            if (vh <= 0) return
            val pageEnd = startY + vh
            canvas.save()
            canvas.clipRect(0, top, width, top + vh)
            canvas.translate(root.left.toFloat(), (top - startY).toFloat())
            root.draw(canvas)
            canvas.restore()
            // only whole lines, and the next chapter starts on its own page
            var cut = 0
            textLineAt(pageEnd - 1)?.let { (lineTop, lineBottom) ->
                if (lineBottom > pageEnd && lineTop > startY) cut = pageEnd - lineTop
            }
            breakInside(startY, pageEnd)?.let { (start, _) -> if (start > startY) cut = maxOf(cut, pageEnd - start) }
            if (cut > 0) {
                paint.color = bg
                canvas.drawRect(0f, (top + vh - cut).toFloat(), width.toFloat(), (top + vh).toFloat(), paint)
            }
            // the fold down the middle of the book
            val fold = 14f * resources.displayMetrics.density
            paint.shader = android.graphics.LinearGradient(
                0f, 0f, fold, 0f,
                android.graphics.Color.argb(70, 0, 0, 0), android.graphics.Color.TRANSPARENT,
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, fold, height.toFloat(), paint)
            paint.shader = null
        }
    }

    // ---- Page masks for TextView paging -----------------------------------------------------
    // Cover a half-cut line at the top/bottom edge with the page color, so each page shows only
    // whole lines (the cut line starts the next page anyway).
    private var pageMaskTop: View? = null
    private var pageMaskBottom: View? = null

    private fun installPageMasks() {
        if (pageMaskTop != null) return
        val top = View(activity).apply {
            visibility = View.GONE
            isClickable = false
            isFocusable = false
        }
        // Fenrir: the bottom mask also carries "Next · Chapter 2: title" when a chapter ends on
        // this page (turning the page goes straight into it; no button)
        val bottom = android.widget.TextView(activity).apply {
            visibility = View.GONE
            isClickable = false
            isFocusable = false
            gravity = android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.BOTTOM
            textSize = 12.5f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            val pad = (24 * activity.resources.displayMetrics.density).toInt()
            setPadding(pad, 0, pad, (14 * activity.resources.displayMetrics.density).toInt())
        }
        container.addView(top, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0))
        container.addView(bottom, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0))
        pageMaskTop = top
        pageMaskBottom = bottom
        scrollView.viewTreeObserver.addOnScrollChangedListener { updatePageMasks() }
        scrollView.viewTreeObserver.addOnGlobalLayoutListener { updatePageMasks() }
        updatePageMasks()
    }

    private fun pageMaskColor(): Int {
        val theme = preferences.novelTheme.get()
        val customBg = preferences.novelBackgroundColor.get()
        val (themeBg, _) = getThemeColors(theme)
        return if (theme == "custom" && customBg != 0) customBg else themeBg
    }

    private fun setPageMask(v: View, top: Int, height: Int) {
        val show = height > 0
        if (show) {
            val lp = v.layoutParams as FrameLayout.LayoutParams
            // Only touch layout when something changed, so the layout listener can't loop.
            // with two pages side by side the masks only cover the left page
            val w = if (spreadOn) scrollView.width else FrameLayout.LayoutParams.MATCH_PARENT
            if (lp.topMargin != top || lp.height != height || lp.width != w) {
                lp.topMargin = top
                lp.height = height
                lp.width = w
                v.layoutParams = lp
            }
        }
        val vis = if (show) View.VISIBLE else View.GONE
        if (v.visibility != vis) v.visibility = vis
    }

    private fun updatePageMasks() {
        applyPagedPadding(isTextPagedMode())
        applySpread()
        updateSpreadMirror()
        val topMask = pageMaskTop ?: return
        val bottomMask = pageMaskBottom ?: return
        if (!isTextPagedMode()) {
            setPageMask(topMask, 0, 0)
            setPageMask(bottomMask, 0, 0)
            return
        }
        val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        if (vh <= 0) return
        val cur = scrollView.scrollY
        val bottom = cur + vh
        val screenTop = scrollView.top + scrollView.paddingTop
        var topH = 0
        textLineAt(cur)?.let { (lineTop, lineBottom) ->
            if (lineTop < cur && lineBottom > cur) topH = lineBottom - cur
        }
        var bottomH = 0
        textLineAt(bottom - 1)?.let { (lineTop, lineBottom) ->
            if (lineBottom > bottom && lineTop > cur) bottomH = bottom - lineTop
        }
        // Never hide a big part of the page (e.g. a tall image straddling the edge).
        if (topH > vh / 4) topH = 0
        if (bottomH > vh / 4) bottomH = 0
        // Fenrir: the next chapter (its ─── line and title) never shows at the bottom of a page;
        // it starts on its own page, title at the top.
        var nextTitle: String? = null
        breakInside(cur, bottom)?.let { (start, title) ->
            if (start > cur) {
                bottomH = maxOf(bottomH, bottom - start)
                nextTitle = loadedChapters.firstOrNull { lc -> contentTopOf(lc.headerView) == title }?.chapter?.chapter?.name
            }
        }
        val color = pageMaskColor()
        topMask.setBackgroundColor(color)
        bottomMask.setBackgroundColor(color)
        (bottomMask as? android.widget.TextView)?.let { tv ->
            val minH = (52 * activity.resources.displayMetrics.density).toInt()
            val hint = if (nextTitle != null && bottomH >= minH) "Next · $nextTitle\nturn the page to keep reading ›" else ""
            if (tv.text.toString() != hint) tv.text = hint
            val (_, fg) = getThemeColors(preferences.novelTheme.get())
            tv.setTextColor((fg and 0x00FFFFFF) or 0x99000000.toInt())
        }
        setPageMask(topMask, screenTop, topH)
        setPageMask(bottomMask, screenTop + vh - bottomH, bottomH)
    }
    // ---- Safe area for TextView paging -------------------------------------------------------
    // In Sliding / Page flip, pad the scroll view so pages start below the camera cutout / status
    // bar and end above the navigation bar. Scroll mode keeps its original padding.
    private var basePadTop = -1
    private var basePadBottom = -1
    private var baseClipToPadding: Boolean? = null

    private fun applyPagedPadding(paged: Boolean) {
        if (basePadTop < 0) {
            basePadTop = scrollView.paddingTop
            basePadBottom = scrollView.paddingBottom
            baseClipToPadding = scrollView.clipToPadding
        }
        var top = basePadTop
        var bottom = basePadBottom
        if (paged) {
            val density = activity.resources.displayMetrics.density
            val gap = (6 * density).toInt()
            var insetTop = 0
            var insetBottom = 0
            val insets = androidx.core.view.ViewCompat.getRootWindowInsets(scrollView)
            if (insets != null) {
                val cut = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.displayCutout())
                val status = insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                val nav = insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
                insetTop = maxOf(cut.top, status.top)
                insetBottom = maxOf(cut.bottom, nav.bottom)
            }
            // Only the part of those bars that actually overlaps this view.
            val loc = IntArray(2)
            scrollView.getLocationInWindow(loc)
            val windowH = scrollView.rootView.height
            val overlapTop = (insetTop - loc[1]).coerceAtLeast(0)
            val overlapBottom = (insetBottom - (windowH - (loc[1] + scrollView.height))).coerceAtLeast(0)
            top = maxOf(basePadTop, overlapTop + gap)
            bottom = maxOf(basePadBottom, overlapBottom + gap)
        }
        if (scrollView.paddingTop != top || scrollView.paddingBottom != bottom) {
            scrollView.setPadding(scrollView.paddingLeft, top, scrollView.paddingRight, bottom)
        }
        val clip = if (paged) true else (baseClipToPadding ?: true)
        if (scrollView.clipToPadding != clip) scrollView.clipToPadding = clip
    }
    private fun initViews() {
        scrollView = object : NestedScrollView(activity) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (isTextPagedMode()) {
                    val wasTracking = textPageTurner.isTracking
                    if (textPageTurner.onTouch(ev)) {
                        if (!wasTracking) {
                            // The page turn just took over this touch: cancel taps, long-press and selection.
                            val cancel = MotionEvent.obtain(ev)
                            cancel.action = MotionEvent.ACTION_CANCEL
                            gestureDetector.onTouchEvent(cancel)
                            super.dispatchTouchEvent(cancel)
                            cancel.recycle()
                        }
                        return true
                    }
                    gestureDetector.onTouchEvent(ev)
                    // Paged: no free scrolling - only taps, long-press and page turns.
                    if (ev.actionMasked == MotionEvent.ACTION_MOVE) return true
                    return super.dispatchTouchEvent(ev)
                }
                gestureDetector.onTouchEvent(ev)
                return super.dispatchTouchEvent(ev)
            }

            // Dec 17 crash (owner's log, Fold): a second finger lifting (POINTER_UP) whose pointer NestedScrollView
            // never saw, because the page turner / gesture handling above took part of the touch, made getY(-1) throw
            // "invalid pointerIndex -1" and closed the app. Such a touch is dropped instead.
            override fun onTouchEvent(ev: MotionEvent): Boolean =
                try {
                    super.onTouchEvent(ev)
                } catch (_: IllegalArgumentException) {
                    false
                }

            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
                try {
                    super.onInterceptTouchEvent(ev)
                } catch (_: IllegalArgumentException) {
                    false
                }

            override fun draw(canvas: Canvas) {
                try {
                    super.draw(canvas)
                } catch (_: NullPointerException) {
                    disableScrollbarForSession = true
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                }
            }
        }.apply {
            isFillViewport = true
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
            isScrollbarFadingEnabled = false
            isHorizontalScrollBarEnabled = false
        }

        contentContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        scrollView.addView(contentContainer)
        applyNovelScrollbarSettings()

        // Allow descendants to receive focus so TextView text selection works.
        // The reader container typically sets FOCUS_BLOCK_DESCENDANTS which prevents
        // the TextView's Editor from initializing properly for selection.
        attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                (container.parent as? ViewGroup)?.descendantFocusability =
                    ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            override fun onViewDetachedFromWindow(v: View) {}
        }.also(container::addOnAttachStateChangeListener)
    }

    private fun setupScrollListener() {
        scrollView.setOnScrollChangeListener { _: NestedScrollView, _: Int, scrollY: Int, _: Int, _: Int ->
            val child = scrollView.getChildAt(0) ?: return@setOnScrollChangeListener
            val totalHeight = child.height - scrollView.height
            if (totalHeight <= 0) return@setOnScrollChangeListener

            val previousChapterIndex = currentChapterIndex

            // Suppress chapter detection and progress saves for a grace period after
            // chapter entry or view-hierarchy changes (displayChapter / cleanup).
            // Stale textView.bottom coordinates after addView/removeView would cause
            // updateCurrentChapterFromScroll to detect the wrong chapter.
            val inGracePeriod = System.currentTimeMillis() - chapterEntryTime < CHAPTER_ENTRY_GRACE_MS

            if (!isRestoringScroll && !inGracePeriod) {
                updateCurrentChapterFromScroll(scrollY)
            }

            val chapterChanged = previousChapterIndex != currentChapterIndex
            if (chapterChanged) return@setOnScrollChangeListener

            val chapterProgress = calculateCurrentChapterProgress(scrollY)

            // While TTS is reading the visible chapter it owns progress for that chapter (chunk-based,
            // persisted by saveTtsProgressForChunk and mirrored to the slider). Letting the scroll path
            // also write would race the same page's last_page_read with a different percent.
            if (!inGracePeriod && !isTtsDrivingVisibleChapter()) {
                scheduleProgressSave(chapterProgress)
                activity.onNovelProgressChanged(chapterProgress)
                reportCompanionViewport(scrollY)
            }
            // Fenrir: "3 / 11" for page mode (pages of the chapter you're in)
            if (isTextPagedMode()) publishTextPageInfo(scrollY)

            if (!inGracePeriod && preferences.novelInfiniteScroll.get()) {
                val autoLoadAt = preferences.novelAutoLoadNextChapterAt.get()
                val effectiveThreshold = if (autoLoadAt > 0) autoLoadAt / 100f else 0.95f

                val onLastLoaded = currentChapterIndex == (loadedChapters.size - 1).coerceAtLeast(0)
                // Use `isTtsAutoPlay` alone - `isSpeaking()` can briefly return false between
                // chunks and during pause/resume, causing the scroll listener to start a
                // visible chapter fetch while TTS still owns the chapter transition.
                val ttsIsDrivingChapterHandoff = ttsController.isTtsAutoPlay
                if (!isRestoringScroll && !ttsIsDrivingChapterHandoff && chapterProgress >= effectiveThreshold &&
                    !isLoadingNext &&
                    !reachedNovelEnd &&
                    !nextLoadRequiresManualRetry &&
                    onLastLoaded
                ) {
                    logcat(LogPriority.DEBUG) {
                        "NovelViewer: scroll threshold hit (progress=$chapterProgress >= $effectiveThreshold, currentIdx=$currentChapterIndex, loadedCount=${loadedChapters.size})"
                    }
                    loadNextChapterIfAvailable()
                } else if (!isRestoringScroll && ttsIsDrivingChapterHandoff && chapterProgress >= effectiveThreshold &&
                    onLastLoaded
                ) {
                    preFetchNextChapterForTts()
                }
            }
        }
    }

    /** Companion (opt-in, background): the part of the current chapter on screen, as fractions of its text height. */
    private fun reportCompanionViewport(scrollY: Int) {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return
        if (!loaded.isTextSet) return
        val top = loaded.block.container.top
        val h = loaded.block.container.bottom - top
        if (h <= 0) return
        val page = loaded.chapter.pages?.firstOrNull() ?: return
        activity.reportNovelViewport(page, (scrollY - top).toFloat() / h, (scrollY + scrollView.height - top).toFloat() / h)
    }

    private fun calculateCurrentChapterProgress(scrollY: Int): Float {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return 0f
        val textTop = loaded.block.container.top
        val textBottom = loaded.block.container.bottom
        val textHeight = textBottom - textTop

        // Guard: if the textView hasn't been laid out yet, its height will be 0.
        // Returning 1f (100%) here would cause a spurious progress jump; keep last known progress.
        if (textHeight <= 0) return lastSavedProgress.coerceIn(0f, 1f)
        // An empty textView has a small but non-zero layout height that would produce a bogus ratio
        // before content arrives.
        if (!loaded.isTextSet) return lastSavedProgress.coerceIn(0f, 1f)

        // Only the last loaded chapter has an unreachable trailing viewport (nothing below it to
        // scroll into), so subtract the viewport and let a short one auto-mark. Middle chapters flow
        // straight into the next in infinite scroll, so progress runs the full chapter height and
        // hits 100% exactly as the chapter scrolls past - matching the WebView model, no safe zone.
        val isLast = currentChapterIndex >= loadedChapters.size - 1
        if (isLast) {
            if (textHeight <= scrollView.height) {
                val page = loaded.chapter.pages?.firstOrNull()
                return if (shouldAutoMarkShortChapter(page)) 1f else lastSavedProgress.coerceIn(0f, 1f)
            }
            val scrollableHeight = (textHeight - scrollView.height).coerceAtLeast(1)
            val scrollInText = (scrollY - textTop).coerceIn(0, scrollableHeight)
            return (scrollInText.toFloat() / scrollableHeight).coerceIn(0f, 1f)
        }

        val scrollInText = (scrollY - textTop).coerceIn(0, textHeight)
        return (scrollInText.toFloat() / textHeight).coerceIn(0f, 1f)
    }

    private var progressSaveJob: Job? = null
    private fun scheduleProgressSave(progress: Float) {
        val snapped = NovelProgress.snapProgress(progress)
        val intPercent = NovelProgress.progressToPercent(snapped)
        val lastIntPercent = NovelProgress.progressToPercent(lastSavedProgress)
        awaitingFirstScrollSample = false
        if (intPercent == lastIntPercent) return

        lastSavedProgress = snapped
        progressSaveJob?.cancel()
        // Persist the finished state immediately, debounce intermediate saves so a fast scroll
        // doesn't fire a DB write on every 1% tick (parity with the WebView save path).
        if (intPercent >= 100) {
            saveProgress(snapped)
            return
        }
        progressSaveJob = scope.launch {
            delay(PROGRESS_SAVE_DEBOUNCE_MS)
            saveProgress(snapped)
        }
    }

    /**
     * Persist the latest progress immediately, skipping the debounce. Called from the activity's
     * onPause so a background/kill can't lose the pending save.
     */
    fun flushProgress() {
        progressSaveJob?.cancel()
        if (awaitingFirstScrollSample) return
        if (lastSavedProgress > 0f) saveProgress(lastSavedProgress)
    }

    private fun saveProgress(progress: Float) {
        currentPage?.let { page ->
            val progressValue = (progress * 100f).roundToInt().coerceIn(0, 100)
            activity.saveNovelProgress(page, progressValue)
            logcat(LogPriority.DEBUG) { "NovelViewer: Saving progress $progressValue% for chapter" }
        }
    }

    /**
     * Persists progress for the chapter currently being spoken by TTS based on
     * chunk index. The scroll-based save path does not fire when the activity
     * is in the background (no scroll events), so TTS sessions running under
     * the foreground service would lose progress until the user returns. This
     * hook runs on every chunk advance and is independent of scroll.
     */
    private var lastSavedTtsChunkIndex: Int = -1

    /** True when TTS autoplay is speaking the chapter currently on screen. */
    private fun isTtsDrivingVisibleChapter(): Boolean =
        ttsController.isTtsAutoPlay &&
            !ttsController.ttsPaused &&
            ttsController.ttsPlaybackChapterId != null &&
            loadedChapters.getOrNull(currentChapterIndex)?.chapter?.chapter?.id == ttsController.ttsPlaybackChapterId

    private fun saveTtsProgressForChunk(chunkIndex: Int) {
        if (chunkIndex == lastSavedTtsChunkIndex) return
        lastSavedTtsChunkIndex = chunkIndex
        val total = ttsController.ttsChunks.size
        if (total <= 0) return
        // Prefer the chapter id over the index: trimming read chapters shifts indices, so an id
        // lookup can't save progress against the wrong chapter if the index is momentarily stale.
        val loaded = (
            ttsController.ttsPlaybackChapterId?.let { id ->
                loadedChapters.firstOrNull { it.chapter.chapter.id == id }
            } ?: loadedChapters.getOrNull(ttsController.ttsPlaybackChapterIndex)
            ) ?: return
        val page = loaded.chapter.pages?.firstOrNull() ?: return
        val percent = (((chunkIndex + 1) * 100f) / total).roundToInt().coerceIn(0, 100)
        activity.saveNovelProgress(page, percent)
        // Companion: the chunk TTS just spoke counts as read
        activity.reportNovelViewport(page, chunkIndex.toFloat() / total, (chunkIndex + 1f) / total, spoken = true)
        // Keep the slider in sync with TTS when the spoken chapter is on screen, since the scroll
        // path is suppressed for it (see isTtsDrivingVisibleChapter).
        if (isTtsDrivingVisibleChapter()) activity.onNovelProgressChanged(percent / 100f)
    }

    private fun shouldAutoMarkShortChapter(page: ReaderPage?): Boolean {
        if (!preferences.novelMarkShortChapterAsRead.get()) return false
        val chapter = page?.chapter?.chapter ?: return false
        return !chapter.read && chapter.last_page_read <= 0
    }

    private fun syncShortChapterProgressIfNeeded() {
        val page = currentPage ?: return
        if (!shouldAutoMarkShortChapter(page)) return
        if (page.status != Page.State.Ready || page.text.isNullOrBlank()) return

        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return
        // Don't mark while the block still shows empty layout (text set hasn't completed yet).
        if (!loaded.isTextSet) return
        val textHeight = loaded.block.container.height
        if (textHeight <= 0 || textHeight > scrollView.height) return

        lastSavedProgress = 1f
        saveProgress(1f)
        activity.onNovelProgressChanged(1f)

        // Trigger infinite scroll append manually.
        val onLastLoaded = currentChapterIndex == (loadedChapters.size - 1).coerceAtLeast(0)
        if (preferences.novelInfiniteScroll.get() && !ttsController.isTtsAutoPlay && onLastLoaded) {
            loadNextChapterIfAvailable()
        }
    }

    private fun updateCurrentChapterFromScroll(scrollY: Int) {
        if (loadedChapters.size <= 1) return

        // Find the FIRST chapter whose text has not yet been completely scrolled past.
        // By using the block bottom (not headerView.top), the separator belongs to neither chapter:
        // while the separator is visible, scrollY is below prev chapter's text and above next
        // chapter's text → next chapter is detected (progress = 0% since scrollY < textTop).
        for ((index, loaded) in loadedChapters.withIndex()) {
            if (loaded.block.container.bottom > scrollY) {
                if (currentChapterIndex != index) {
                    onChapterChanged(oldIndex = currentChapterIndex, newIndex = index)
                }
                break
            }
        }
    }

    private fun onChapterChanged(oldIndex: Int, newIndex: Int) {
        val now = System.currentTimeMillis()
        if (now - lastChapterSwitchTime < 50L) return
        lastChapterSwitchTime = now

        currentChapterIndex = newIndex

        // Drop any debounced save still pending for the outgoing chapter, currentPage is about to
        // advance and the old progress must not be written against the new chapter's page.
        progressSaveJob?.cancel()

        val initialProgress = if (newIndex > oldIndex) 0f else 1f
        lastSavedProgress = initialProgress
        awaitingFirstScrollSample = true
        chapterEntryTime = now

        NovelProgress.forwardChaptersToMarkRead(oldIndex, newIndex, loadedChapters.size).forEach { idx ->
            loadedChapters.getOrNull(idx)?.chapter?.pages?.firstOrNull()?.let { page ->
                activity.saveNovelProgress(page, 100)
                logcat(LogPriority.DEBUG) {
                    "NovelViewer: Marking chapter $idx as 100% (moved forward)"
                }
            }
        }

        val loadedChapter = loadedChapters.getOrNull(newIndex) ?: return
        loadedChapter.chapter.pages?.firstOrNull()?.let { page ->
            currentPage = page
            activity.viewModel.setNovelVisibleChapter(loadedChapter.chapter.chapter)
            activity.onPageSelected(page)
            logcat(LogPriority.DEBUG) {
                "NovelViewer: Chapter changed from index $oldIndex to $newIndex (${loadedChapter.chapter.chapter.name})"
            }
            activity.onNovelProgressChanged(initialProgress)
        }
    }

    private fun loadNextChapterIfAvailable() {
        val anchor = loadedChapters.getOrNull(currentChapterIndex)?.chapter
            ?: currentChapters?.currChapter ?: run {
            logcat(LogPriority.ERROR) {
                "NovelViewer: loadNext failed, no anchor (loadedCount=${loadedChapters.size})"
            }
            inlineFeedback.showInlineError(
                activity.stringResource(TDMR.strings.novel_error_no_anchor_chapter),
                isPrepend = false,
            )
            return
        }

        if (isLoadingNext) {
            logcat(LogPriority.DEBUG) { "NovelViewer: loadNext ignored, already loading" }
            return
        }
        isLoadingNext = true
        logcat(LogPriority.DEBUG) {
            "NovelViewer: loadNext starting from anchor=${anchor.chapter.id}/${anchor.chapter.name}"
        }

        val retry = {
            nextLoadRequiresManualRetry = false
            loadNextChapterIfAvailable()
        }
        var loadFailed = false

        scope.launch {
            try {
                val preparedChapter = activity.viewModel.prepareNextChapterForInfiniteScroll(anchor) ?: run {
                    logcat(LogPriority.WARN) { "NovelViewer: No next chapter after ${anchor.chapter.name}" }
                    // Surface once, then latch so the scroll listener stops re-triggering.
                    if (!reachedNovelEnd) {
                        inlineFeedback.showInlineError(
                            activity.stringResource(TDMR.strings.novel_error_no_next_chapter_available),
                            isPrepend = false,
                        )
                    }
                    reachedNovelEnd = true
                    return@launch
                }
                logcat(LogPriority.DEBUG) {
                    "NovelViewer: prepared next=${preparedChapter.chapter.id}/${preparedChapter.chapter.name}"
                }

                if (loadedChapters.any { it.chapter.chapter.id == preparedChapter.chapter.id }) {
                    logcat(LogPriority.DEBUG) {
                        "NovelViewer: next chapter ${preparedChapter.chapter.id} already loaded"
                    }
                    return@launch
                }
                val page = preparedChapter.pages?.firstOrNull() ?: run {
                    val prepareError = (preparedChapter.state as? ReaderChapter.State.Error)?.error
                    logcat(LogPriority.ERROR) { "NovelViewer: No page in prepared next chapter, prepareError=$prepareError" }
                    loadFailed = true
                    if (prepareError != null) {
                        inlineFeedback.showInlineError(prepareError, isPrepend = false, onRetry = retry)
                    } else {
                        inlineFeedback.showInlineError(
                            activity.stringResource(TDMR.strings.novel_error_no_page_in_next_chapter),
                            isPrepend = false,
                            onRetry = retry,
                        )
                    }
                    return@launch
                }
                val loader = page.chapter.pageLoader ?: run {
                    logcat(LogPriority.ERROR) { "NovelViewer: No loader for next chapter" }
                    loadFailed = true
                    inlineFeedback.showInlineError(
                        activity.stringResource(TDMR.strings.novel_error_no_loader_next_chapter),
                        isPrepend = false,
                        onRetry = retry,
                    )
                    return@launch
                }

                inlineFeedback.showInlineLoading(isPrepend = false)
                logcat(LogPriority.DEBUG) {
                    "NovelViewer: loading page for next ${preparedChapter.chapter.id}, state=${page.status}"
                }

                val loadError: Throwable? = try {
                    val loaded = awaitPageText(page = page, loader = loader, timeoutMs = 30_000)
                    if (loaded) {
                        null
                    } else {
                        (page.status as? Page.State.Error)?.error
                            ?: Exception(activity.stringResource(TDMR.strings.novel_error_couldnt_load_next_chapter))
                    }
                } catch (_: TimeoutCancellationException) {
                    logcat(LogPriority.ERROR) { "NovelViewer: Timed out loading next chapter page after 30s" }
                    java.util.concurrent.TimeoutException(
                        activity.stringResource(TDMR.strings.novel_error_timeout_next_chapter),
                    )
                } catch (_: CancellationException) {
                    logcat(LogPriority.DEBUG) { "NovelViewer: loadNext cancelled" }
                    return@launch
                } catch (e: Exception) {
                    logcat(LogPriority.ERROR) { "NovelViewer: Error loading next chapter page: ${e.message}" }
                    e
                }

                if (loadError != null) {
                    loadFailed = true
                    inlineFeedback.showInlineError(
                        loadError,
                        isPrepend = false,
                        onRetry = retry,
                    )
                    return@launch
                }

                logcat(LogPriority.DEBUG) { "NovelViewer: appending chapter ${preparedChapter.chapter.id}" }
                displayChapter(preparedChapter, page)
                logcat(LogPriority.INFO) {
                    "NovelViewer: Successfully appended next chapter ${preparedChapter.chapter.name}"
                }
            } finally {
                inlineFeedback.hideInlineLoading()
                isLoadingNext = false
                // displayChapter's own usability check can still set this back to true afterward.
                nextLoadRequiresManualRetry = loadFailed
            }
        }
    }

    private suspend fun awaitPageText(
        page: ReaderPage,
        loader: eu.kanade.tachiyomi.ui.reader.loader.PageLoader,
        timeoutMs: Long,
    ): Boolean = NovelPageLoader.awaitPageText("NovelViewer", page, loader, timeoutMs, scope)

    private fun reloadContent() {
        activity.runOnUiThread {
            currentChapters?.let {
                contentContainer.removeAllViews()
                chapterQueue.clear()
                setChapters(it)
            }
        }
    }

    private fun observePreferences() {
        NovelTextViewPreferenceObserver(
            preferences = preferences,
            scope = scope,
            onStylePrefChanged = ::refreshAllChapterStyles,
            onContentReloadRequested = ::reloadContent,
            onTtsSettingsChanged = {
                if (ttsController.ttsInitialized) ttsController.onSettingsChanged()
            },
        ).observe()
    }

    private fun applyNovelScrollbarSettings() {
        scrollView.isVerticalScrollBarEnabled = false
        scrollView.isHorizontalScrollBarEnabled = false
        scrollView.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        scrollView.isScrollbarFadingEnabled = false
        scrollView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        contentContainer.layoutDirection = View.LAYOUT_DIRECTION_LTR
    }

    private fun createSelectableTextView(): TextView {
        return TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            applyTextSelectionPreference(this)

            if (preferences.novelTextSelectable.get() &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
            ) {
                setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP)
            }

            // Set custom action mode callback for text selection
            if (preferences.novelTextSelectable.get()) {
                customSelectionActionModeCallback = object : android.view.ActionMode.Callback {
                    override fun onCreateActionMode(mode: android.view.ActionMode, menu: Menu): Boolean {
                        val rememberItem = menu.add(
                            Menu.NONE,
                            1,
                            Menu.NONE,
                            activity.stringResource(TDMR.strings.action_remember),
                        )
                        rememberItem.setIcon(android.R.drawable.ic_menu_save)
                        rememberItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                        return true
                    }

                    override fun onPrepareActionMode(mode: android.view.ActionMode, menu: Menu): Boolean {
                        return false
                    }

                    override fun onActionItemClicked(mode: android.view.ActionMode, item: MenuItem): Boolean {
                        return when (item.itemId) {
                            1 -> {
                                onRememberSelectedText()
                                mode.finish()
                                true
                            }
                            else -> false
                        }
                    }

                    override fun onDestroyActionMode(mode: android.view.ActionMode) {
                    }
                }
            }
        }
    }

    private fun createChapterBlock(): ChapterTextBlock =
        ChapterTextBlock(activity) { createSelectableTextView().also(::applyTextViewStyles) }

    private fun applyTextSelectionPreference(textView: TextView) {
        val selectable = preferences.novelTextSelectable.get()
        textView.setTextIsSelectable(selectable)
        textView.linksClickable = false
        if (!selectable) {
            textView.movementMethod = LinkOnlyMovementMethod
        } else {
            // Explicitly set the movement method required for text selection
            textView.movementMethod = android.text.method.ArrowKeyMovementMethod.getInstance()
        }
    }

    private fun refreshAllChapterStyles() {
        loadedChapters.forEach { loaded ->
            if (loaded.isLoaded) {
                loaded.block.chunkViews.forEach(::applyTextViewStyles)
            }
        }
        applyBackgroundColor()
    }

    private var pendingTtsAutoStart = false

    // Set when an inf-scroll TTS handoff found nothing prefetched and kicked a prefetch.
    // The prefetch completion retries the handoff.
    private var pendingTtsHandoffAfterPrefetch = false

    @Volatile private var handoffState: TtsHandoffState<LoadedChapter> = TtsHandoffState.Idle

    private val ttsController = TtsController(
        context = activity,
        preferences = preferences,
        scope = scope,
        callbacks = object : TtsController.Callbacks {
            override fun onInitialized(pendingRequest: TtsController.StartRequest?) {
                when (pendingRequest) {
                    TtsController.StartRequest.NORMAL -> startTts()
                    TtsController.StartRequest.VIEWPORT -> startTtsFromViewport()
                    null -> {}
                }
            }

            override fun getCurrentPage(): ReaderPage? = currentPage

            override fun onHighlightChunk(chunkIndex: Int, chunk: String, startOffset: Int, paragraphIndex: Int) {
                applyTtsHighlight(chunk, startOffset, paragraphIndex)
                saveTtsProgressForChunk(chunkIndex)
            }

            override fun onClearHighlights() {
                clearAllTtsHighlights()
            }

            override fun onLastChunkDone() {
                syncCurrentChapterIndexWithCurrentPage()
                loadNextChapterForTts(currentChapterIndex)
            }

            override fun runOnUiThread(action: () -> Unit) {
                activity.runOnUiThread(action)
            }
        },
    )

    /** Must be called on the UI thread. */
    private fun clearTtsSpansInLoadedChapters() {
        loadedChapters.forEach { loaded ->
            if (!loaded.isLoaded) return@forEach
            loaded.block.chunkViews.forEach { chunkView ->
                val spanned = chunkView.text as? android.text.Spannable ?: return@forEach
                val len = spanned.length
                spanned.getSpans(0, len, BackgroundColorSpan::class.java).forEach { spanned.removeSpan(it) }
                spanned.getSpans(0, len, ForegroundColorSpan::class.java).forEach { spanned.removeSpan(it) }
                spanned.getSpans(0, len, UnderlineSpan::class.java).forEach { spanned.removeSpan(it) }
                spanned.getSpans(0, len, RoundedOutlineSpan::class.java).forEach { spanned.removeSpan(it) }
            }
        }
    }

    private fun clearAllTtsHighlights() {
        activity.runOnUiThread { clearTtsSpansInLoadedChapters() }
    }

    private fun applyTtsHighlight(chunk: String, startOffset: Int, paragraphIndex: Int) {
        activity.runOnUiThread {
            val highlightColor = preferences.novelTtsHighlightColor.get()
            val highlightTextColor = preferences.novelTtsHighlightTextColor.get()
            val highlightStyle = preferences.novelTtsHighlightStyle.get()
            val keepInView = preferences.novelTtsKeepHighlightInView.get()

            clearTtsSpansInLoadedChapters()

            val targetLoaded = (
                ttsController.ttsPlaybackChapterId?.let { id ->
                    loadedChapters.firstOrNull { it.chapter.chapter.id == id }
                } ?: loadedChapters.getOrNull(ttsController.ttsPlaybackChapterIndex)
                ) ?: return@runOnUiThread
            if (!targetLoaded.isLoaded || !targetLoaded.isTextSet) return@runOnUiThread
            val block = targetLoaded.block
            val text = block.fullText ?: return@runOnUiThread

            val chunkStartIndex = text.indexOf(chunk, startOffset.coerceAtLeast(0))
            // The paragraph fallback only stands in for a chunk that is the whole paragraph;
            // otherwise every chunk of a long paragraph would light up the entire paragraph.
            val (startIndex, endIndex) = when {
                chunkStartIndex >= 0 ->
                    chunkStartIndex to (chunkStartIndex + chunk.length).coerceAtMost(text.length)
                ttsController.ttsChunkParagraphIndexes.count { it == paragraphIndex } == 1 ->
                    block.paragraphBoundsByNewline().getOrNull(paragraphIndex) ?: return@runOnUiThread
                else -> return@runOnUiThread
            }

            var firstChunkView: TextView? = null
            var firstChunkLocalStart = 0
            for ((i, chunkView) in block.chunkViews.withIndex()) {
                val chunkStart = block.chunkStarts.getOrNull(i) ?: break
                val chunkEnd = chunkStart + chunkView.text.length
                if (chunkEnd <= startIndex) continue
                if (chunkStart >= endIndex) break
                val spanned = chunkView.text as? android.text.Spannable ?: continue
                val localStart = (startIndex - chunkStart).coerceAtLeast(0)
                val localEnd = (endIndex - chunkStart).coerceAtMost(spanned.length)
                if (localEnd <= localStart) continue
                if (firstChunkView == null) {
                    firstChunkView = chunkView
                    firstChunkLocalStart = localStart
                }
                when (highlightStyle) {
                    "underline" -> spanned.setSpan(
                        UnderlineSpan(),
                        localStart,
                        localEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                    "outline" -> {
                        spanned.setSpan(
                            RoundedOutlineSpan(highlightColor),
                            localStart,
                            localEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                        spanned.setSpan(
                            ForegroundColorSpan(highlightTextColor),
                            localStart,
                            localEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                    }
                    else -> {
                        spanned.setSpan(
                            BackgroundColorSpan(highlightColor),
                            localStart,
                            localEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                        spanned.setSpan(
                            ForegroundColorSpan(highlightTextColor),
                            localStart,
                            localEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                    }
                }
            }

            if (keepInView) {
                val scrollTarget = firstChunkView ?: return@runOnUiThread
                val localStart = firstChunkLocalStart
                fun doScroll() {
                    val layout = scrollTarget.layout ?: return
                    val line = layout.getLineForOffset(localStart.coerceAtMost(layout.text.length - 1).coerceAtLeast(0))
                    val targetInChunk = layout.getLineTop(line)
                    val targetInScroll =
                        block.container.top + scrollTarget.top + targetInChunk - (scrollView.height / 3)
                    scrollView.smoothScrollTo(0, targetInScroll.coerceAtLeast(0))
                }
                if (scrollTarget.layout != null) doScroll() else scrollTarget.post { doScroll() }
            }
        }
    }

    private fun loadNextChapterForTts(anchorChapterIndex: Int = currentChapterIndex) {
        logcat(LogPriority.DEBUG) {
            "TTS: Auto-loading next chapter ts=${System.currentTimeMillis()} ttsPlaybackChapterIndex=${ttsController.ttsPlaybackChapterIndex} ttsPlaybackChapterId=${ttsController.ttsPlaybackChapterId}"
        }

        if (preferences.novelInfiniteScroll.get()) {
            if (moveToLoadedNextChapterForTts(anchorChapterIndex)) {
                // Free chapters well behind the playback head so a long unattended autoplay run
                // doesn't keep every read chapter's views + precomputed text in memory.
                trimReadChaptersForTts()
                // For already-loaded chapters, text is ready - start immediately.
                // For pre-fetched chapters, moveToLoadedNextChapterForTts sets pendingTtsAutoStart
                // and fires setChapterContent; startTts() will be called once the chunks are ready.
                if (!pendingTtsAutoStart) {
                    startTts()
                }
            } else {
                // Nothing prefetched: TTS reads in place, so the scroll-driven prefetch never
                // fired. Fetch the next chapter now and retry the handoff once it's cached.
                logcat(LogPriority.DEBUG) { "TTS: next chapter not ready, prefetching for handoff" }
                pendingTtsHandoffAfterPrefetch = true
                preFetchNextChapterForTts()
            }
            return
        }

        val chapters = currentChapters ?: return
        if (chapters.nextChapter == null) {
            // End of novel: stop so the background service tears down instead of
            // lingering with isTtsAutoPlay stuck true.
            stopTts()
            return
        }

        pendingTtsAutoStart = true
        scope.launch {
            // Must NOT use activity.loadNextChapter(): it stops TTS (manual-nav)
            // and clears pendingTtsAutoStart, so playback never resumes.
            activity.loadNextChapterForTtsHandoff()
        }
    }

    private fun preFetchNextChapterForTts() {
        if (!handoffState.isIdle) return
        handoffState = TtsHandoffState.PreFetching(
            anchorChapterId = (loadedChapters.lastOrNull()?.chapter ?: currentChapters?.currChapter)?.chapter?.id,
        )

        scope.launch {
            try {
                val anchor = loadedChapters.lastOrNull()?.chapter ?: currentChapters?.currChapter ?: return@launch
                val preparedChapter = activity.viewModel.prepareNextChapterForInfiniteScroll(anchor) ?: return@launch
                val nextId = preparedChapter.chapter.id ?: return@launch
                if (loadedChapters.any { it.chapter.chapter.id == nextId }) return@launch
                val page = preparedChapter.pages?.firstOrNull() ?: return@launch
                val loader = page.chapter.pageLoader ?: return@launch

                logcat(LogPriority.DEBUG) { "TTS: Pre-fetching next chapter ${preparedChapter.chapter.name}" }

                val textLoaded = try {
                    awaitPageText(page = page, loader = loader, timeoutMs = 30_000)
                } catch (e: Exception) {
                    logcat(LogPriority.WARN) { "TTS: Pre-fetch failed: ${e.message}" }
                    return@launch
                }
                if (!textLoaded) return@launch

                val rawContent = page.text ?: return@launch
                val cfg = ContentConfig.from(
                    preferences,
                    RenderTarget.TEXT_VIEW,
                    preparedChapter.chapter.url,
                    preparedChapter.chapter.name,
                )
                val translator: (suspend (String) -> String)? =
                    if (activity.isTranslationEnabled() && !preferences.novelShowRawHtml.get()) {
                        { activity.translateContentIfEnabled(it) }
                    } else {
                        null
                    }
                val finalContent = withContext(Dispatchers.Default) {
                    contentPipeline.process(rawContent, cfg, translator)
                }

                withContext(Dispatchers.Main) {
                    if (handoffState.cachedOrNull != null) return@withContext
                    if (loadedChapters.any { it.chapter.chapter.id == nextId }) return@withContext

                    val headerView = TextView(activity).apply {
                        text = preparedChapter.chapter.name
                        textSize = 18f
                        setTextColor(0xFF888888.toInt())
                        gravity = Gravity.CENTER
                        setPadding(16, 32, 16, 16)
                        isVisible = false
                    }
                    val cachedChapter = LoadedChapter(
                        chapter = preparedChapter,
                        block = createChapterBlock(),
                        headerView = headerView,
                        isLoaded = true,
                        isTextSet = false,
                        pendingContent = finalContent,
                    )
                    handoffState = TtsHandoffState.Cached(cachedChapter)
                    logcat(LogPriority.DEBUG) { "TTS: Cached next chapter ${preparedChapter.chapter.name}" }

                    if (pendingTtsHandoffAfterPrefetch) {
                        pendingTtsHandoffAfterPrefetch = false
                        loadNextChapterForTts(currentChapterIndex)
                    }
                }
            } finally {
                if (handoffState.isPreFetching) handoffState = TtsHandoffState.Idle
                // Flag still set: prefetch ended without caching (fetch failed or no next
                // chapter). Stop instead of leaving isTtsAutoPlay stuck true.
                if (pendingTtsHandoffAfterPrefetch) {
                    pendingTtsHandoffAfterPrefetch = false
                    stopTts()
                }
            }
        }
    }

    private fun syncCurrentChapterIndexWithCurrentPage(): Boolean {
        val targetChapterId = currentPage?.chapter?.chapter?.id
            ?: currentChapters?.currChapter?.chapter?.id
            ?: return false
        val targetIndex = loadedChapters.indexOfFirst { it.chapter.chapter.id == targetChapterId }
        if (targetIndex < 0) return false
        currentChapterIndex = targetIndex
        return true
    }

    private fun moveToLoadedNextChapterForTts(anchorChapterIndex: Int = currentChapterIndex): Boolean {
        logcat(LogPriority.DEBUG) {
            "TTS: moveToLoadedNextChapterForTts anchor=$anchorChapterIndex ts=${System.currentTimeMillis()} ttsCurrentChunkIndex=${ttsController.ttsCurrentChunkIndex} ttsResumeChunkIndex=${ttsController.ttsResumeChunkIndex} ttsPlaybackChapterIndex=${ttsController.ttsPlaybackChapterIndex} ttsPlaybackChapterId=${ttsController.ttsPlaybackChapterId}"
        }
        val nextIndex = anchorChapterIndex + 1
        val nextLoaded = loadedChapters.getOrNull(nextIndex)

        if (nextLoaded == null) {
            val cached = handoffState.cachedOrNull ?: return false
            handoffState = TtsHandoffState.Idle

            isRestoringScroll = true
            val separator = TextView(activity).apply {
                text = "──────────"
                textSize = 16f
                setTextColor(0xFF888888.toInt())
                gravity = Gravity.CENTER
                setPadding(16, 48, 16, 48)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            contentContainer.addView(separator)
            cached.separatorView = separator
            contentContainer.addView(cached.headerView)
            contentContainer.addView(cached.block.container)
            chapterQueue.append(cached)
            scrollView.post { isRestoringScroll = false }

            currentChapterIndex = loadedChapters.size - 1
            cached.chapter.pages?.firstOrNull()?.let { page ->
                currentPage = page
                activity.viewModel.setNovelVisibleChapter(cached.chapter.chapter)
                activity.onPageSelected(page)
                activity.onNovelProgressChanged(0f)
            }
            logcat(LogPriority.DEBUG) {
                "TTS: used pre-fetched chapter ${cached.chapter.chapter.name} ts=${System.currentTimeMillis()}"
            }

            // View is now attached - render the stored content. setChapterContent's coroutine
            // will set pendingTtsAutoStart → startTts() once the chunks are ready.
            val content = cached.pendingContent
            if (content != null) {
                cached.pendingContent = null
                pendingTtsAutoStart = true
                setChapterContent(cached, content)
            }
            return true
        }

        currentChapterIndex = nextIndex
        logcat(LogPriority.DEBUG) { "TTS: moved to loaded nextIndex=$nextIndex ts=${System.currentTimeMillis()}" }

        nextLoaded.chapter.pages?.firstOrNull()?.let { page ->
            currentPage = page
            activity.viewModel.setNovelVisibleChapter(nextLoaded.chapter.chapter)
            activity.onPageSelected(page)
            activity.onNovelProgressChanged(0f)
        }

        return true
    }

    // Read chapters kept behind the TTS head for back-scroll; older ones unloaded to bound memory.
    private val ttsKeepBehindChapters = 1

    // Drops chapters far behind the TTS head and scrolls back their height so the read chapter
    // doesn't jump. Autoplay only. Decrements currentChapterIndex and ttsPlaybackChapterIndex by
    // removeCount to match the now-shorter loadedChapters, else reads/progress saves point at the
    // wrong chapter.
    private fun trimReadChaptersForTts() {
        if (!ttsController.isTtsAutoPlay) return
        val removeCount = currentChapterIndex - ttsKeepBehindChapters
        if (removeCount <= 0) return
        val toRemove = loadedChapters.take(removeCount)
        if (toRemove.isEmpty()) return

        var removedHeight = 0
        isRestoringScroll = true
        toRemove.forEach { lc ->
            lc.separatorView?.let { sep ->
                removedHeight += sep.height
                contentContainer.removeView(sep)
            }
            removedHeight += lc.headerView.height
            contentContainer.removeView(lc.headerView)
            removedHeight += lc.block.container.height
            contentContainer.removeView(lc.block.container)
        }
        chapterQueue.removeFirstN(removeCount)
        currentChapterIndex = (currentChapterIndex - removeCount).coerceAtLeast(0)
        ttsController.shiftPlaybackChapterIndex(removeCount)
        // Removed views were above the viewport; compensate so the read chapter stays put.
        // Post the scrollBy so it runs after the layout pass that follows removeView - a
        // synchronous call here reads stale ScrollView content height and can be re-clamped
        // by the deferred layout, causing a visible jump. isRestoringScroll stays true until
        // after the scroll so the listener doesn't fire chapter detection mid-adjustment.
        scrollView.post {
            if (removedHeight > 0) scrollView.scrollBy(0, -removedHeight)
            isRestoringScroll = false
        }
        logcat(LogPriority.DEBUG) {
            "TTS: trimmed $removeCount read chapter(s), now ${loadedChapters.size} loaded, currentIndex=$currentChapterIndex"
        }
    }

    fun startTts() {
        ttsController.ensureInitialized()
        if (!ttsController.ttsInitialized) {
            logcat(LogPriority.WARN) { "TTS: Not initialized yet, waiting..." }
            ttsController.pendingStartRequest = TtsController.StartRequest.NORMAL
            return
        }
        ttsController.pendingStartRequest = null
        ttsController.isTtsAutoPlay = true
        syncCurrentChapterIndexWithCurrentPage()
        val text = loadedChapters.getOrNull(currentChapterIndex)?.block?.fullText
            ?: loadedChapters.firstOrNull()?.block?.fullText
        if (text.isNullOrEmpty()) {
            // Chapter text hasn't rendered yet; defer so onChapterTextSet starts playback
            // once it's ready instead of failing the start silently.
            logcat(LogPriority.WARN) {
                "TTS: text not ready, deferring start. loadedChapters=${loadedChapters.size}, currentIndex=$currentChapterIndex"
            }
            pendingTtsAutoStart = true
            return
        }
        logcat(LogPriority.DEBUG) { "TTS: Starting to speak ${text.length} characters" }
        ttsController.speak(
            text,
            chapterIndex = currentChapterIndex,
            chapterId = currentPage?.chapter?.chapter?.id ?: currentChapters?.currChapter?.chapter?.id,
        )

        // Inf-scroll TTS reads in place, so the scroll listener that normally kicks the
        // prefetch may never reach the load threshold (keep-in-view off, or a chapter shorter
        // than the viewport). Start the prefetch when playback begins on the last loaded
        // chapter so the next chapter is cached before onLastChunkDone hands off; otherwise
        // the handoff stalls on a cold fetch and playback fails to advance. Idempotent: the
        // prefetch no-ops unless handoffState is Idle.
        if (preferences.novelInfiniteScroll.get() &&
            currentChapterIndex == (loadedChapters.size - 1).coerceAtLeast(0)
        ) {
            preFetchNextChapterForTts()
        }
    }

    fun stopTts() {
        logcat(LogPriority.DEBUG) {
            "TTS: stopTts called ts=${System.currentTimeMillis()} currentChapterIndex=$currentChapterIndex ttsCurrentChunkIndex=${ttsController.ttsCurrentChunkIndex} ttsPlaybackChapterIndex=${ttsController.ttsPlaybackChapterIndex} ttsPlaybackChapterId=${ttsController.ttsPlaybackChapterId}"
        }
        pendingTtsAutoStart = false
        handoffState = TtsHandoffState.Idle
        ttsController.stop()
    }

    /**
     * A deferred TTS start ([pendingTtsAutoStart]) waits for [onChapterTextSet], which
     * never fires when the chapter fails to load. Clear the pending session so
     * isTtsAutoPlay doesn't stay stuck true (which would keep the background
     * notification/service alive with nothing playing).
     */
    private fun abortPendingTtsOnLoadFailure() {
        if (pendingTtsAutoStart || ttsController.isTtsAutoPlay) {
            stopTts()
        }
    }

    fun pauseTts() {
        logcat(LogPriority.DEBUG) {
            "TTS: pauseTts called ts=${System.currentTimeMillis()} ttsCurrentChunkIndex=${ttsController.ttsCurrentChunkIndex}"
        }
        ttsController.pause()
    }

    fun resumeTts() {
        ttsController.resume()
    }

    fun ttsNextParagraph() {
        ttsController.stepParagraph(1) { startTtsFromViewport() }
    }

    fun ttsPreviousParagraph() {
        ttsController.stepParagraph(-1) { startTtsFromViewport() }
    }

    fun isTtsPaused(): Boolean = ttsController.isPaused()
    fun isTtsSpeaking(): Boolean = ttsController.isSpeaking()

    /**
     * High-level "TTS session active" flag for the background-notification
     * sync. Stays `true` across the brief stop/restart gap inside
     * `stepParagraph` so the periodic sync doesn't tear down the foreground
     * service mid-step.
     */
    fun isTtsActive(): Boolean =
        ttsController.isTtsAutoPlay || ttsController.isSpeaking() ||
            ttsController.isPaused() || ttsController.isStarting()

    /** (paragraphIndex, paragraphCount) for the media notification's "paragraph N of M". */
    fun getTtsParagraphProgress(): Pair<Int, Int> = ttsController.getParagraphProgress()

    /** Media-notification seek-bar drag: jump straight to [paragraphIndex]. */
    fun seekTtsToParagraph(paragraphIndex: Int) = ttsController.seekToParagraph(paragraphIndex)

    fun startTtsFromViewport() {
        ttsController.ensureInitialized()
        if (!ttsController.ttsInitialized) {
            logcat(LogPriority.WARN) { "TTS: Not initialized yet" }
            ttsController.pendingStartRequest = TtsController.StartRequest.VIEWPORT
            return
        }
        ttsController.pendingStartRequest = null
        ttsController.isTtsAutoPlay = true
        syncCurrentChapterIndexWithCurrentPage()
        val text = loadedChapters.getOrNull(currentChapterIndex)?.block?.fullText
            ?: loadedChapters.firstOrNull()?.block?.fullText
        if (text.isNullOrEmpty()) {
            // Chapter text not rendered yet; defer to onChapterTextSet rather than no-op.
            logcat(LogPriority.WARN) { "TTS: text not ready for viewport start, deferring" }
            pendingTtsAutoStart = true
            return
        }
        val firstVisibleParagraphIndex = findFirstVisibleParagraphIndex(text)
        logcat(LogPriority.DEBUG) { "TTS: Starting from viewport paragraph $firstVisibleParagraphIndex" }
        ttsController.ttsViewportParagraphIndex = firstVisibleParagraphIndex.coerceAtLeast(0)
        ttsController.hasViewportStartOverride = true
        ttsController.speak(
            text,
            chapterIndex = currentChapterIndex,
            chapterId = currentPage?.chapter?.chapter?.id ?: currentChapters?.currChapter?.chapter?.id,
        )
    }

    /**
     * Finds the index of the first paragraph visible in the current viewport.
     * Paragraph indexing MUST match speak()'s split (single \n, filter blank) so that
     * ttsViewportParagraphIndex aligns with ttsChunkParagraphIndexes.
     */
    private fun findFirstVisibleParagraphIndex(text: String): Int {
        val viewportTop = scrollView.scrollY
        val viewportBottom = viewportTop + scrollView.height

        // Only the chapter being spoken: char offsets from another chapter's views would index
        // into the wrong paragraph list.
        val loaded = loadedChapters.firstOrNull { it.isLoaded && it.block.fullText === text } ?: return 0
        val paragraphOffsets = loaded.block.paragraphBoundsByNewline().map { it.first }
        if (paragraphOffsets.isEmpty()) return 0

        val containerTop = loaded.block.container.top
        for ((i, chunkView) in loaded.block.chunkViews.withIndex()) {
            val chunkTop = containerTop + chunkView.top
            val chunkBottom = chunkTop + chunkView.height

            if (chunkBottom > viewportTop && chunkTop < viewportBottom) {
                val layout = chunkView.layout ?: return 0
                if (layout.lineCount > 0) {
                    val chunkRelativeY = (viewportTop - chunkTop).coerceAtLeast(0)
                    val lineAtViewportTop = layout.getLineForVertical(chunkRelativeY.coerceAtMost(layout.height))
                    val chunkStart = loaded.block.chunkStarts.getOrNull(i) ?: 0
                    val charOffset = (chunkStart + layout.getLineStart(lineAtViewportTop)).coerceAtLeast(0)
                    val pIdx = paragraphOffsets.indexOfLast { it <= charOffset }
                    return if (pIdx >= 0) pIdx else 0
                }
            }
        }

        return 0
    }

    override fun destroy() {
        // Save the live per-chapter progress, not a recomputed whole-document ratio.
        // lastSavedProgress is 0 until restore/scroll, and a teardown before that (orientation
        // lock recreates the activity) must not persist 0 and wipe the saved progress.
        // Flush synchronously, cancel the debounce first so scope.cancel() can't drop a pending save.
        progressSaveJob?.cancel()
        if (lastSavedProgress > 0f && !awaitingFirstScrollSample) saveProgress(lastSavedProgress)

        ttsController.destroy()
        scope.cancel() // cancels loadJob and all other child coroutines
        chapterQueue.clear()
        attachListener?.let(container::removeOnAttachStateChangeListener)
        attachListener = null
    }

    override fun getView(): View {
        return container
    }

    fun reloadWithTranslation() {
        val generation = ++renderGeneration
        loadedChapters.forEach { loadedChapter ->
            val page = loadedChapter.chapter.pages?.firstOrNull() ?: return@forEach
            val content = page.text ?: return@forEach
            val block = loadedChapter.block
            val cfg = ContentConfig.from(
                preferences,
                RenderTarget.TEXT_VIEW,
                loadedChapter.chapter.chapter.url,
                loadedChapter.chapter.chapter.name,
            )

            scope.launch {
                val pre = withContext(Dispatchers.Default) { contentPipeline.preTranslate(content, cfg) }
                val processed = if (activity.isTranslationEnabled()) {
                    val chapterId = loadedChapter.chapter.chapter.id
                    val labelRes = if (activity.hasCachedTranslation(chapterId)) {
                        TDMR.strings.novel_chapter_translating_from_cache
                    } else {
                        TDMR.strings.novel_chapter_translating_from_api
                    }
                    block.showPlaceholder(activity.stringResource(labelRes))
                    withContext(Dispatchers.Default) {
                        contentPipeline.finalize(pre, cfg) { activity.translateContentIfEnabled(it, chapterId) }
                    }
                } else {
                    withContext(Dispatchers.Default) { contentPipeline.finalize(pre, cfg) }
                }
                if (generation != renderGeneration) return@launch
                if (!block.container.isAttachedToWindow) return@launch
                setChapterContent(loadedChapter, processed)
            }
        }
    }

    override fun setChapters(chapters: ViewerChapters) {
        renderGeneration++
        // A getPageList failure leaves the chapter in Error state with no pages - must be checked
        // before the null-pages early return below, which would otherwise swallow it silently.
        val chapterLoadError = (chapters.currChapter.state as? ReaderChapter.State.Error)?.error
        if (chapterLoadError != null) {
            hideLoadingIndicator()
            abortPendingTtsOnLoadFailure()
            displayError(chapterLoadError)
            return
        }
        val page = chapters.currChapter.pages?.firstOrNull() ?: return

        loadJob?.cancel()
        currentPage = page
        currentChapters = chapters

        val isAlreadyLoaded = loadedChapters.any { it.chapter.chapter.id == chapters.currChapter.chapter.id }

        if (preferences.novelInfiniteScroll.get() && loadedChapters.isNotEmpty() && isAlreadyLoaded) {
            return
        }

        if (!preferences.novelInfiniteScroll.get() || !isAlreadyLoaded) {
            contentContainer.removeAllViews()
            chapterQueue.clear()
        }

        if (page.status == Page.State.Ready && !page.text.isNullOrEmpty()) {
            hideLoadingIndicator()
            displayChapter(chapters.currChapter, page)
            restoreProgress(page)
            activity.viewModel.setNovelVisibleChapter(page.chapter.chapter)
            return
        }

        showLoadingIndicator()

        loadJob = scope.launch {
            val loader = page.chapter.pageLoader
            if (loader == null) {
                logcat(LogPriority.ERROR) { "NovelViewer: No page loader available" }
                hideLoadingIndicator()
                return@launch
            }

            launch(Dispatchers.IO) { loader.loadPage(page) }

            val state = try {
                withTimeout(30_000L) {
                    page.statusFlow.first { it == Page.State.Ready || it is Page.State.Error }
                }
            } catch (e: TimeoutCancellationException) {
                hideLoadingIndicator()
                abortPendingTtsOnLoadFailure()
                displayError(e)
                return@launch
            }
            when (state) {
                Page.State.Ready -> {
                    hideLoadingIndicator()
                    displayChapter(chapters.currChapter, page)
                    restoreProgress(page)
                    activity.viewModel.setNovelVisibleChapter(page.chapter.chapter)
                }
                is Page.State.Error -> {
                    hideLoadingIndicator()
                    abortPendingTtsOnLoadFailure()
                    displayError(state.error)
                }
                else -> {}
            }
        }
    }

    private fun displayChapter(chapter: ReaderChapter, page: ReaderPage) {
        val rawContent = page.text
        if (rawContent.isNullOrBlank()) {
            logcat(LogPriority.ERROR) { "NovelViewer: Page text is null or blank for chapter ${chapter.chapter.name}" }
            abortPendingTtsOnLoadFailure()
            displayError(Exception(activity.stringResource(TDMR.strings.novel_error_empty_chapter)))
            return
        }

        val existingIndex = loadedChapters.indexOfFirst { it.chapter.chapter.id == chapter.chapter.id }
        if (existingIndex >= 0) {
            logcat(LogPriority.DEBUG) {
                "NovelViewer: Chapter ${chapter.chapter.id} already in loadedChapters at index $existingIndex, skipping display"
            }
            currentChapterIndex = existingIndex
            return
        }

        logcat(LogPriority.DEBUG) {
            "NovelViewer: Displaying chapter ${chapter.chapter.id}, infinite scroll enabled: ${preferences.novelInfiniteScroll.get()}, loaded count: ${loadedChapters.size}"
        }

        val headerView = TextView(activity).apply {
            text = chapter.chapter.name
            textSize = 18f
            setTextColor(0xFF888888.toInt())
            gravity = Gravity.CENTER
            setPadding(16, 32, 16, 16)
            // Never show a chapter boundary indicator during infinite scroll.
            isVisible = false
        }

        val block = createChapterBlock()

        val loadedChapter = LoadedChapter(
            chapter = chapter,
            block = block,
            headerView = headerView,
            isLoaded = true,
        )

        val isAppend = loadedChapters.isNotEmpty() && preferences.novelInfiniteScroll.get()

        reachedNovelEnd = false
        // A fresh chapter load (toolbar next/prev) clears a prior auto-append failure latch that
        // would otherwise stick forever once its inline retry banner is destroyed. On an append the
        // caller's finally block owns this flag.
        if (!isAppend) nextLoadRequiresManualRetry = false

        chapterQueue.append(loadedChapter)

        if (!isAppend) {
            currentChapterIndex = loadedChapters.size - 1
        }

        // Suppress scroll events for the entire view-hierarchy modification.
        // addView/removeView trigger layout recalculation whose scroll events would see
        // stale textView.bottom coordinates → wrong chapter detection.
        // Reset is deferred to scrollView.post{} so it happens AFTER the layout pass.
        isRestoringScroll = true

        if (isAppend) {
            val separator = TextView(activity).apply {
                text = "──────────"
                textSize = 16f
                setTextColor(0xFF888888.toInt())
                gravity = Gravity.CENTER
                setPadding(16, 48, 16, 48)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            contentContainer.addView(separator)
            loadedChapter.separatorView = separator
        }

        contentContainer.addView(headerView)
        contentContainer.addView(block.container)

        val cfg = ContentConfig.from(
            preferences,
            RenderTarget.TEXT_VIEW,
            chapter.chapter.url,
            chapter.chapter.name,
        )
        scope.launch {
            val pre = withContext(Dispatchers.Default) { contentPipeline.preTranslate(rawContent, cfg) }
            val finalProcessed = if (activity.isTranslationEnabled() && !preferences.novelShowRawHtml.get()) {
                val chapterId = chapter.chapter.id
                val labelRes = if (activity.hasCachedTranslation(chapterId)) {
                    TDMR.strings.novel_chapter_translating_from_cache
                } else {
                    TDMR.strings.novel_chapter_translating_from_api
                }
                block.showPlaceholder(activity.stringResource(labelRes))
                withContext(Dispatchers.Default) {
                    contentPipeline.finalize(pre, cfg) { activity.translateContentIfEnabled(it, chapterId) }
                }
            } else {
                withContext(Dispatchers.Default) { contentPipeline.finalize(pre, cfg) }
            }

            // Raw HTML wasn't blank, but the pipeline's selectors can still extract it to nothing;
            // header/block were already attached above, so undo that instead of displaying it empty.
            if (!NovelProgress.isUsableChapterText(finalProcessed.text)) {
                logcat(LogPriority.ERROR) {
                    "NovelViewer: Chapter ${chapter.chapter.name} extracted to unusable content"
                }
                contentContainer.removeView(headerView)
                contentContainer.removeView(block.container)
                loadedChapter.separatorView?.let { contentContainer.removeView(it) }
                chapterQueue.removeById(chapter.chapter.id)
                if (!isAppend) {
                    currentChapterIndex = (loadedChapters.size - 1).coerceAtLeast(0)
                }
                if (isAppend) {
                    nextLoadRequiresManualRetry = true
                    inlineFeedback.showInlineError(
                        activity.stringResource(TDMR.strings.novel_error_empty_chapter),
                        isPrepend = false,
                        onRetry = { nextLoadRequiresManualRetry = false; loadNextChapterIfAvailable() },
                    )
                } else {
                    abortPendingTtsOnLoadFailure()
                    displayError(Exception(activity.stringResource(TDMR.strings.novel_error_empty_chapter)))
                }
                return@launch
            }

            setChapterContent(loadedChapter, finalProcessed)
        }

        applyBackgroundColor()

        if (!preferences.novelInfiniteScroll.get()) {
            addNextChapterButton()
        } else {
            // infinite scroll: the add-to-library card once, after this chapter
            currentChapters?.let { addMugiLibraryPrompt(it) }
        }

        cleanupDistantChapters()

        // Defer re-enabling scroll events until AFTER the layout pass completes.
        // This ensures textView.bottom coordinates are up-to-date before
        // updateCurrentChapterFromScroll can run again.
        scrollView.post {
            isRestoringScroll = false
            chapterEntryTime = System.currentTimeMillis()
            syncShortChapterProgressIfNeeded()
        }
    }

    /**
     * Adds a "Next Chapter" navigation button at the bottom of the content
     * when infinite scroll is off.
     */
    private fun addNextChapterButton() {
        contentContainer.findViewWithTag<View>(NEXT_CHAPTER_BUTTON_TAG)?.let {
            contentContainer.removeView(it)
        }

        val chapters = currentChapters ?: return
        val hasNext = chapters.nextChapter != null

        // MugiVerse: the chapter ending (same panel and rules as the comic reader). Its "Next" line is the
        // way on (tap, or the reader's own swipe/paging), so the old separate Next button isn't added.
        addMugiLibraryPrompt(chapters)

        if (!hasNext || eu.kanade.tachiyomi.EmbeddedHost.isMugi) return

        val buttonContainer = LinearLayout(activity).apply {
            tag = NEXT_CHAPTER_BUTTON_TAG
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val nextButton = android.widget.Button(activity).apply {
            text = activity.stringResource(TDMR.strings.novel_chapter_next)
            isAllCaps = false
            textSize = 16f
            setTextColor(android.graphics.Color.BLACK)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor("#ADD8E6".toColorInt())
                setStroke(2, android.graphics.Color.BLACK)
                cornerRadius = 12f
            }
            setPadding(32, 24, 32, 24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setOnClickListener { activity.loadNextChapter() }
        }
        buttonContainer.addView(nextButton)

        contentContainer.addView(buttonContainer)
    }

    private fun addMugiLibraryPrompt(chapters: eu.kanade.tachiyomi.ui.reader.model.ViewerChapters) {
        contentContainer.findViewWithTag<View>(MUGI_ADD_PROMPT_TAG)?.let { contentContainer.removeView(it) }
        if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) return
        val manga = activity.viewModel.manga ?: return
        val finished = runCatching { chapters.currChapter.chapter.toDomainChapter() }.getOrNull() ?: return
        val next = runCatching { chapters.nextChapter?.chapter?.toDomainChapter() }.getOrNull()
        // infinite scroll appends the next chapter by itself: there only the library row sits between chapters;
        // the full ending is shown at a chapter end you move on from yourself, and after the last chapter
        val fullEnding = !preferences.novelInfiniteScroll.get() || next == null
        val direction = if (isTextPagedMode()) {
            eu.kanade.presentation.reader.MugiChapterEndState.Direction.LTR
        } else {
            eu.kanade.presentation.reader.MugiChapterEndState.Direction.VERTICAL_SCROLL
        }
        val light = runCatching {
            val theme = preferences.novelTheme.get()
            val customBg = preferences.novelBackgroundColor.get()
            val bg = if (theme == "custom" && customBg != 0) customBg else getThemeColors(theme).first
            androidx.core.graphics.ColorUtils.calculateLuminance(bg) > 0.5
        }.getOrDefault(false)
        val gap = tachiyomi.domain.chapter.service.calculateChapterGap(next, finished)
        val view = androidx.compose.ui.platform.ComposeView(activity).apply {
            tag = MUGI_ADD_PROMPT_TAG
            setPadding(32, 24, 32, 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setContent {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxWidth(),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    if (fullEnding) {
                        eu.kanade.presentation.reader.MugiChapterEnd(
                            manga = manga,
                            finished = finished,
                            next = next,
                            gap = gap,
                            onContinue = if (next != null) ({ activity.loadNextChapter() }) else null,
                            direction = direction,
                            lightSurface = light,
                        )
                    } else {
                        eu.kanade.presentation.reader.MugiAddToLibraryPrompt(manga, finished, lightSurface = light)
                    }
                }
            }
        }
        contentContainer.addView(view)
    }

    private fun cleanupDistantChapters() {
        val maxChapters = 3
        while (loadedChapters.size > maxChapters && currentChapterIndex > 0) {
            val toRemove = loadedChapters.first()
            var removedHeight = toRemove.headerView.height + toRemove.block.container.height

            toRemove.separatorView?.let { sep ->
                removedHeight += sep.height
                contentContainer.removeView(sep)
            }

            contentContainer.removeView(toRemove.headerView)
            contentContainer.removeView(toRemove.block.container)
            chapterQueue.removeFirst()

            if (loadedChapters.isNotEmpty()) {
                loadedChapters.first().separatorView?.let { sep ->
                    removedHeight += sep.height
                    contentContainer.removeView(sep)
                    loadedChapters.first().separatorView = null
                }
            }

            scrollView.scrollBy(0, -removedHeight)

            logcat(LogPriority.DEBUG) { "NovelViewer: Removed distant chapter, adjusted scroll by -$removedHeight" }
        }
    }

    private fun restoreProgress(page: ReaderPage) {
        val savedProgress = page.chapter.chapter.last_page_read
        val isRead = page.chapter.chapter.read
        logcat(LogPriority.DEBUG) {
            "NovelViewer: Restoring progress, savedProgress=$savedProgress, isRead=$isRead for ${page.chapter.chapter.name}"
        }

        val shouldRestore = if (!isRead) {
            savedProgress in 1..100
        } else {
            libraryPreferences.novelReadProgress100.get() && savedProgress in 1..100
        }
        if (shouldRestore) {
            val progress = (savedProgress / 100f).coerceIn(0f, 1f)
            lastSavedProgress = progress
            // Chapter content renders async (displayChapter -> setChapterContent -> onChapterTextSet).
            // Defer the scroll to onChapterTextSet so it runs against the rendered height instead of
            // the empty block seen during the recreate that a rotation triggers.
            pendingRestoreChapterId = page.chapter.chapter.id
            pendingRestoreProgress = progress
        } else {
            lastSavedProgress = 0f
            scrollView.post {
                isRestoringScroll = true
                scrollView.scrollTo(0, 0)
                isRestoringScroll = false
            }
        }
    }

    private fun applyTextViewStyles(textView: TextView) {
        val fontSize = preferences.novelFontSize.get()
        val lineHeight = preferences.novelLineHeight.get()
        val marginLeft = preferences.novelMarginLeft.get()
        val marginRight = preferences.novelMarginRight.get()
        val marginTop = preferences.novelMarginTop.get()
        val marginBottom = preferences.novelMarginBottom.get()
        val fontColor = preferences.novelFontColor.get()
        val theme = preferences.novelTheme.get()
        val textAlign = preferences.novelTextAlign.get()
        val fontFamily = preferences.novelFontFamily.get()

        val density = activity.resources.displayMetrics.density
        val leftPx = (marginLeft * density).toInt()
        val rightPx = (marginRight * density).toInt()
        val topPx = (marginTop * density).toInt()
        val bottomPx = (marginBottom * density).toInt()
        textView.setPadding(leftPx, topPx, rightPx, bottomPx)

        textView.textSize = fontSize.toFloat()
        textView.setLineSpacing(0f, lineHeight)
        // Drop the font's leading pad on the first/last line so spacing matches the WebView, which
        // has no such padding.
        textView.includeFontPadding = false

        textView.typeface = when {
            fontFamily.startsWith("file://") || fontFamily.startsWith("content://") -> {
                if (fontFamily == cachedFontUri && cachedTypeface != null) {
                    cachedTypeface!!
                } else {
                    try {
                        val fontUri = fontFamily.toUri()
                        val fontFile = if (fontFamily.startsWith("content://")) {
                            val tempFile = java.io.File(activity.cacheDir, "custom_font.ttf")
                            activity.contentResolver.openInputStream(fontUri)?.use { input ->
                                tempFile.outputStream().use { output -> input.copyTo(output) }
                            }
                            tempFile
                        } else {
                            java.io.File(fontUri.path ?: fontFamily.removePrefix("file://"))
                        }
                        android.graphics.Typeface.createFromFile(fontFile).also {
                            cachedFontUri = fontFamily
                            cachedTypeface = it
                        }
                    } catch (e: Exception) {
                        logcat(LogPriority.ERROR) { "Failed to load custom font: ${e.message}" }
                        android.graphics.Typeface.SANS_SERIF
                    }
                }
            }
            fontFamily.contains("serif", ignoreCase = true) && !fontFamily.contains("sans", ignoreCase = true) ->
                android.graphics.Typeface.SERIF
            fontFamily.contains("monospace", ignoreCase = true) ->
                android.graphics.Typeface.MONOSPACE
            else -> android.graphics.Typeface.SANS_SERIF
        }

        textView.gravity = when (textAlign) {
            "center" -> Gravity.CENTER_HORIZONTAL
            "right" -> Gravity.END
            "justify" -> Gravity.START // Android doesn't have justify, fallback to start
            else -> Gravity.START
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            textView.justificationMode = if (textAlign == "justify") {
                LineBreaker.JUSTIFICATION_MODE_INTER_WORD
            } else {
                LineBreaker.JUSTIFICATION_MODE_NONE
            }
        }

        val (_, themeTextColor) = getThemeColors(theme)
        val finalTextColor = if (fontColor != 0) fontColor else themeTextColor
        textView.setTextColor(finalTextColor)

        // textSize/typeface above can drift from the metrics baked into an existing
        // PrecomputedText, and the framework's own drag-thumbnail path (long-press to
        // select) re-sets that stale PrecomputedText without a param check, crashing with
        // IllegalArgumentException. Strip it back to a plain Spannable so TextView measures
        // against the live paint instead.
        PlatformPrecomputedText.toPlainSpannable(textView.text)?.let { textView.text = it }
    }

    private fun applyBackgroundColor() {
        val theme = preferences.novelTheme.get()
        val backgroundColor = preferences.novelBackgroundColor.get()

        val (themeBgColor, _) = getThemeColors(theme)
        val finalBgColor = if (theme == "custom" && backgroundColor != 0) backgroundColor else themeBgColor
        scrollView.setBackgroundColor(finalBgColor)
    }

    private fun getThemeColors(theme: String): Pair<Int, Int> =
        ThemeUtils.getThemeColors(activity, preferences, theme)

    private fun setChapterContent(loaded: LoadedChapter, processed: ProcessedContent) {
        textRenderer.render(
            block = loaded.block,
            processed = processed,
            onTextSet = { onChapterTextSet(loaded) },
        )
    }

    private fun onChapterTextSet(loaded: LoadedChapter) {
        loaded.isTextSet = true

        if (loaded.chapter.chapter.id == pendingRestoreChapterId) {
            pendingRestoreChapterId = null
            val progress = pendingRestoreProgress
            // doOnPreDraw fires once, after measure and layout, so setScrollProgress uses the final
            // content height rather than the empty block height present when restoreProgress ran.
            scrollView.doOnPreDraw {
                isRestoringScroll = true
                setScrollProgress(progress)
                logcat(LogPriority.DEBUG) { "NovelViewer: Scroll restored to ${(progress * 100).toInt()}%" }
                isRestoringScroll = false
                lastSavedProgress = progress
                activity.onNovelProgressChanged(progress)
            }
        }

        if (pendingTtsAutoStart) {
            pendingTtsAutoStart = false
            val loadedIdx = loadedChapters.indexOf(loaded)
            if (loadedIdx >= 0) {
                currentChapterIndex = loadedIdx
                loaded.chapter.pages?.firstOrNull()?.let { page ->
                    currentPage = page
                    activity.viewModel.setNovelVisibleChapter(loaded.chapter.chapter)
                    activity.onPageSelected(page)
                    activity.onNovelProgressChanged(0f)
                }
            }
            startTts()
        }
    }

    private var initialLoadingView: TextView? = null

    private fun showLoadingIndicator() {
        contentContainer.removeAllViews()

        initialLoadingView = TextView(activity).apply {
            text = activity.stringResource(TDMR.strings.novel_chapter_loading)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(32, 64, 32, 64)
            setTextColor(0xFF888888.toInt())
        }

        contentContainer.addView(initialLoadingView)
        applyBackgroundColor()
    }

    private fun hideLoadingIndicator() {
        initialLoadingView?.let { view ->
            contentContainer.removeView(view)
        }
        initialLoadingView = null
    }

    private fun displayError(error: Throwable) {
        val fmt = ErrorFormatter.format(error)
        logcat(LogPriority.ERROR) { "NovelViewer: Chapter load failed\n${fmt.stackTrace}" }

        val errorContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f,
            )
            setPadding(48, 64, 48, 64)
        }

        val categoryView = TextView(activity).apply {
            text = fmt.category.localized(activity)
            textSize = 16f
            setTextColor(0xFFFF5555.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 12 }
        }

        val summaryView = TextView(activity).apply {
            text = fmt.summary
            textSize = 14f
            setTextColor(0xFF888888.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 32 }
        }

        val buttonRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val retryButton = android.widget.Button(activity).apply {
            text = activity.stringResource(TDMR.strings.novel_error_retry)
            isAllCaps = false
            textSize = 14f
            setTextColor(0xFF4A90D9.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = 16 }
            setOnClickListener { activity.viewModel.reloadChapter(fromSource = false) }
        }

        val copyButton = android.widget.Button(activity).apply {
            text = activity.stringResource(TDMR.strings.novel_error_copy_details)
            isAllCaps = false
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setOnClickListener {
                val cm = activity.getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("error", fmt.stackTrace))
                activity.toast(activity.stringResource(TDMR.strings.novel_error_copied))
            }
        }

        buttonRow.addView(retryButton)
        buttonRow.addView(copyButton)

        errorContainer.addView(categoryView)
        errorContainer.addView(summaryView)
        errorContainer.addView(buttonRow)

        contentContainer.removeAllViews()
        contentContainer.addView(errorContainer)
    }

    fun startAutoScroll() {
        // Pref is half-steps (speed x2); level is 1.0..10.0 in 0.5 increments.
        val level = preferences.novelAutoScrollLevel()
        isAutoScrolling = true

        autoScrollJob?.cancel()
        autoScrollJob = scope.launch {
            // Accumulate the fractional per-tick amount so half-step speeds (and levels below 1px per
            // tick) still scroll smoothly instead of truncating to 0. Instant per-tick scroll matches
            // the WebView path; smoothScrollBy re-arms a ~250ms animation every 50ms and juddered.
            var acc = 0f
            while (isActive && isAutoScrolling) {
                acc += level
                val step = acc.toInt()
                if (step > 0) {
                    scrollView.scrollBy(0, step)
                    acc -= step
                }
                delay(50L)
            }
        }
    }

    fun stopAutoScroll() {
        isAutoScrolling = false
        autoScrollJob?.cancel()
    }

    fun toggleAutoScroll() {
        if (isAutoScrolling) {
            stopAutoScroll()
        } else {
            startAutoScroll()
        }
    }

    fun isAutoScrollActive(): Boolean = isAutoScrolling

    fun scrollToTop() {
        scrollView.scrollTo(0, 0)
    }

    fun getProgressPercent(): Int {
        val scrollY = scrollView.scrollY
        if (loadedChapters.size > 1 && preferences.novelInfiniteScroll.get()) {
            val progress = calculateCurrentChapterProgress(scrollY)
            return NovelProgress.progressToPercent(NovelProgress.snapProgress(progress))
        }
        val child = scrollView.getChildAt(0)
        val totalHeight = if (child != null) child.height - scrollView.height else 0
        if (totalHeight <= 0) {
            return if (shouldAutoMarkShortChapter(currentPage)) {
                100
            } else {
                NovelProgress.progressToPercent(lastSavedProgress)
            }
        }
        val progress = scrollY.toFloat() / totalHeight
        return NovelProgress.progressToPercent(NovelProgress.snapProgress(progress))
    }

    fun setScrollProgress(progress: Float) {
        if (loadedChapters.size <= 1 || !preferences.novelInfiniteScroll.get()) {
            val child = scrollView.getChildAt(0) ?: return
            val totalHeight = child.height - scrollView.height
            val scrollY = (totalHeight * progress).toInt()
            scrollView.scrollTo(0, scrollY)
            return
        }

        var accumulatedHeight = 0
        for ((index, loadedChapter) in loadedChapters.withIndex()) {
            val separatorHeight = loadedChapter.separatorView?.height ?: 0
            if (index == currentChapterIndex) {
                val chapterHeight =
                    loadedChapter.headerView.height + loadedChapter.block.container.height + separatorHeight
                val visibleHeight = scrollView.height
                val effectiveChapterHeight = (chapterHeight - visibleHeight).coerceAtLeast(1)
                val chapterScrollY = accumulatedHeight + (effectiveChapterHeight * progress).toInt()
                scrollView.scrollTo(0, chapterScrollY)
                return
            }
            accumulatedHeight +=
                loadedChapter.headerView.height + loadedChapter.block.container.height + separatorHeight
        }
    }

    fun setProgressPercent(percent: Int) {
        activity.markDeliberateNovelSeek(percent.coerceIn(0, 100))
        // Fenrir: in page mode the slider jumps to a whole page of the chapter
        if (isTextPagedMode() && jumpToPage(percent)) return
        val progress = percent.coerceIn(0, 100) / 100f
        setScrollProgress(progress)
        maybeLoadNextChapterFromSlider()
    }

    private fun jumpToPage(percent: Int): Boolean {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return false
        val vh = scrollView.height - scrollView.paddingTop - scrollView.paddingBottom
        if (vh <= 0 || !loaded.isTextSet) return false
        val start = contentTopOf(loaded.headerView) ?: loaded.block.container.top
        val end = loaded.block.container.bottom
        if (end <= start) return false
        val count = ((end - start + vh - 1) / vh).coerceAtLeast(1)
        val page = ((percent.coerceIn(0, 100) / 100f) * (count - 1)).roundToInt()
        var y = start + page * vh
        // start the page on a whole line
        textLineAt(y)?.let { (lineTop, lineBottom) -> if (lineTop < y && lineBottom > y) y = lineTop }
        scrollView.scrollTo(0, y)
        updatePageMasks()
        return true
    }

    private fun maybeLoadNextChapterFromSlider() {
        if (!preferences.novelInfiniteScroll.get()) return
        if (ttsController.isTtsAutoPlay || isLoadingNext || isRestoringScroll) return
        scrollView.post {
            if (ttsController.isTtsAutoPlay) return@post
            val onLastLoaded = currentChapterIndex == (loadedChapters.size - 1).coerceAtLeast(0)
            if (!onLastLoaded) return@post
            val autoLoadAt = preferences.novelAutoLoadNextChapterAt.get()
            val effectiveThreshold = if (autoLoadAt > 0) autoLoadAt / 100f else 0.95f
            val chapterProgress = calculateCurrentChapterProgress(scrollView.scrollY)
            if (chapterProgress >= effectiveThreshold && !isLoadingNext) {
                logcat(LogPriority.DEBUG) { "NovelViewer: slider jump hit threshold ($chapterProgress), loading next" }
                loadNextChapterIfAvailable()
            }
        }
    }

    override fun moveToPage(page: ReaderPage) {
    }

    override fun handleKeyEvent(event: KeyEvent): Boolean {
        val isUp = event.action == KeyEvent.ACTION_UP

        when (event.keyCode) {
            KeyEvent.KEYCODE_MENU -> {
                if (isUp) activity.toggleMenu()
                return true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (preferences.novelVolumeKeysScroll.get() && !activity.viewModel.state.value.menuVisible) {
                    if (!isUp) scrollView.pageScroll(View.FOCUS_DOWN)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (preferences.novelVolumeKeysScroll.get() && !activity.viewModel.state.value.menuVisible) {
                    if (!isUp) scrollView.pageScroll(View.FOCUS_UP)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_SPACE -> {
                if (!isUp) {
                    if (event.isShiftPressed) {
                        scrollView.pageScroll(View.FOCUS_UP)
                    } else {
                        scrollView.pageScroll(View.FOCUS_DOWN)
                    }
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                if (!isUp) scrollView.pageScroll(View.FOCUS_UP)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                if (!isUp) scrollView.pageScroll(View.FOCUS_DOWN)
                return true
            }
        }
        return false
    }

    override fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        return false
    }

    fun getSelectedText(): String? {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return null
        return loaded.block.selectedText()
    }

    fun getSelectedParagraphIndex(): Int? {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return null
        return loaded.block.selectedParagraphIndex()
    }

    fun getCurrentChapterName(): String? {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return null
        return loaded.chapter.chapter.name
    }

    fun clearTextSelection() {
        val loaded = loadedChapters.getOrNull(currentChapterIndex) ?: return
        loaded.block.clearSelections()
    }

    private fun onRememberSelectedText() {
        val selectedText = getSelectedText()
        val chapterName = getCurrentChapterName()

        if (selectedText != null && chapterName != null) {
            activity.onRememberSelectedText()
            clearTextSelection()
        } else {
            activity.toast("No text selected")
        }
    }
}
