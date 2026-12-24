package tachiyomi.presentation.core.components

/**
 * How far a grid is scrolled, when its rows aren't all the same height (the Library's first row is the whole top card).
 * It remembers every row it has seen; the ones it hasn't count as an ordinary row. So the handle moves evenly, and never
 * back when a tall row leaves the screen.
 */
internal class GridMeter(private val columns: Int) {
    private val heights = HashMap<Int, Int>()
    private val starts = HashMap<Int, Int>()
    private val ends = HashMap<Int, Int>()
    private var rows = 0
    private var total = -1
    private var spacing = 0

    /** An ordinary row: the middle one of the rows that aren't only one wide item. */
    private var usual = 0

    /** One item on the screen. */
    fun see(row: Int, index: Int, height: Int) {
        heights[row] = if (starts[row].let { it == null || index <= it }) height else maxOf(heights[row] ?: 0, height)
        starts[row] = minOf(starts[row] ?: index, index)
    }

    /** After [see] for everything on the screen. [atEnd]: the heights of the wide items that come after the last ordinary row. */
    fun update(lastRow: Int, lastIndex: Int, itemCount: Int, spacing: Int, atEnd: List<Int> = emptyList()) {
        if (itemCount != total) {
            // other books: what's further down isn't known any more
            heights.keys.removeAll { it > lastRow }
            starts.keys.removeAll { it > lastRow }
            total = itemCount
        }
        this.spacing = spacing
        val seen = (starts.keys.maxOrNull() ?: 0).coerceAtLeast(lastRow)
        val from = if (seen > lastRow) starts.getValue(seen) else lastIndex + 1
        val wide = minOf(atEnd.size, itemCount - from).coerceAtLeast(0)
        rows = (if (seen > lastRow) seen else lastRow + 1) + (itemCount - from - wide + columns - 1).coerceAtLeast(0) / columns + wide
        ends.clear()
        atEnd.takeLast(wide).forEachIndexed { i, h -> ends[rows - wide + i] = h }
        val ordinary = heights.filterKeys { r -> starts[r + 1]?.let { it - starts.getValue(r) > 1 } ?: (r > 0) }.values.sorted()
        usual = ordinary.getOrNull(ordinary.size / 2) ?: heights.values.minOrNull() ?: 0
    }

    private fun height(row: Int) = (heights[row] ?: ends[row] ?: usual) + spacing

    fun before(row: Int): Float {
        var sum = 0f
        for (r in 0 until row) sum += height(r)
        return sum
    }

    /** The most it can be scrolled on a screen of [viewport]. */
    fun range(viewport: Int): Float = (before(rows) - spacing - viewport).coerceAtLeast(1f)

    /** The item to scroll to, and how far past its top, to be [scrolled] from the start. */
    fun find(scrolled: Float): Pair<Int, Int> {
        var left = scrolled.coerceAtLeast(0f)
        var row = 0
        while (row < rows - 1 && left >= height(row)) {
            left -= height(row)
            row++
        }
        val known = starts.keys.filter { it <= row }.maxOrNull() ?: 0
        val index = (starts[known] ?: 0) + if (row == known) 0 else {
            // after a row of one wide item comes the next one
            (if (starts[known + 1] == (starts[known] ?: 0) + 1) 1 else columns) + (row - known - 1) * columns
        }
        return index.coerceIn(0, (total - 1).coerceAtLeast(0)) to left.toInt()
    }
}
