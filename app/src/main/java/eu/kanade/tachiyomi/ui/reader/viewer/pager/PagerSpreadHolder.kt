package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Space
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.ViewPagerAdapter
import eu.kanade.tachiyomi.util.system.dpToPx

/** MugiVerse: two pages shown together like an open book ([second] is null for a page on its own). */
class ReaderSpread(val first: ReaderPage, val second: ReaderPage?) {
    /** The later of the two (used for your place and progress). */
    val later: ReaderPage get() = second ?: first

    fun has(page: Any?) = page === first || page === second
}

/**
 * MugiVerse: an open-book spread in the paged reader. Right-to-left books put the earlier page on
 * the right, like a printed volume; left-to-right ones on the left. A page on its own (the cover)
 * sits in the middle. Each page keeps its own zoom and loading.
 */
@SuppressLint("ViewConstructor")
class PagerSpreadHolder(
    readerThemedContext: Context,
    val viewer: PagerViewer,
    val spread: ReaderSpread,
) : FrameLayout(readerThemedContext), ViewPagerAdapter.PositionableView {

    override val item: Any
        get() = spread

    /** The page views inside (for finding a page's view). */
    val holders: List<PagerPageHolder>

    init {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val rtl = viewer is R2LPagerViewer
        val pages = listOfNotNull(spread.first, spread.second).let { if (rtl) it.reversed() else it }
        val made = pages.map { PagerPageHolder(context, viewer, it) }
        if (made.size == 1) {
            row.addView(Space(context), LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 0.5f))
            row.addView(made[0], LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            row.addView(Space(context), LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 0.5f))
        } else {
            made.forEach { row.addView(it, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)) }
        }
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        holders = made
        // where the pages meet: a soft shadow, like the fold of a book
        if (made.size == 2 && viewer.config.bookShadow) {
            val shade = View(context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0x00000000, 0x4D000000, 0x00000000),
                )
                isClickable = false
                isFocusable = false
            }
            addView(shade, LayoutParams(28.dpToPx, LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
        }
    }
}
