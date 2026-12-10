package ua.wwind.table.component.body

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import ua.wwind.table.FullWidthRows
import ua.wwind.table.StickyFullWidthRows

/**
 * What pinning reads about the rows of one table: levels, group boundaries and heights. The overlay
 * lays the pinned headings out from it, and keyboard scrolling asks it how much they cover.
 *
 * Without [sticky] it describes a table whose only pinned header is the `groupBy` one.
 *
 * Rows are read through [peek], which never asks a lazy source to load one. Rebuilt by the table
 * root when an input changes. What the overlay measured outlives a rebuild, so a data change does not
 * lay the headings out from estimates again: [mergedHeaderHeight], and [copyHeights] by [keyOf], the
 * key of a row. [chains] outlives it so that its observer has one lifetime.
 */
@Stable
@Suppress("LongParameterList")
internal class StickyRowsModel(
    val sticky: StickyFullWidthRows<Any>?,
    val fullWidthRows: FullWidthRows<Any>?,
    val peek: (row: Int) -> Any?,
    val itemsCount: Int,
    /** The grouped column's value of an item; null while the table is not grouped. */
    private val groupValueOf: ((item: Any) -> Any?)?,
    /** Height of a group header with its divider, inline or sticky; 0 while the table is not grouped. */
    val groupHeaderPx: Int,
    private val rowHeightPx: Int,
    val dividerPx: Int,
    private val measuredRowHeights: Map<Int, Int>,
    private val mergedHeaderHeight: MutableIntState = mutableIntStateOf(0),
    private val chains: OpenHeadingsCache = OpenHeadingsCache(),
    /** The key of a row, which follows the row when rows are added or removed above it. */
    val keyOf: (row: Int) -> Any = { it },
    private val copyHeights: MutableMap<Any, Int> = HashMap(),
) {
    private val levelOf: (Int) -> Int = ::levelAt
    private val groupStartOf: (Int) -> Boolean = ::startsGroup

    /** Height the stack leaves free at the bottom of the viewport: one row. */
    val stackReservePx: Int get() = rowHeightPx + dividerPx

    /** Measured height of the merged header with its divider; 0 until it has been laid out once. */
    var mergedHeaderPx: Int
        get() = mergedHeaderHeight.intValue
        set(value) {
            mergedHeaderHeight.intValue = value
        }

    /** Height to take the merged header for: the measured one, or one row until it has been laid out. */
    val mergedEdgePx: Int
        get() = mergedHeaderPx.takeIf { it > 0 } ?: (rowHeightPx + dividerPx)

    /** The level of [row] when it is a heading, else [ROW_PLAIN], or [ROW_NOT_LOADED]. */
    fun levelAt(row: Int): Int {
        if (row !in 0 until itemsCount) return ROW_NOT_LOADED
        val item = peek(row) ?: return ROW_NOT_LOADED
        val level = sticky?.level?.takeIf { fullWidthRows?.isFullWidth(item) == true }?.invoke(item)
        return level ?: ROW_PLAIN
    }

    /** Whether [row] is the first of its group, drawn under an inline group header. */
    fun startsGroup(row: Int): Boolean {
        val valueOf = groupValueOf ?: return false
        if (row !in 0 until itemsCount) return false
        val item = peek(row) ?: return false
        return row == 0 || valueOf(item) != peek(row - 1)?.let(valueOf)
    }

    /**
     * Height of the slot a pinned copy of heading [row] takes, its divider included: that of the copy
     * while it is pinned, else what is known of the row.
     */
    fun slotHeight(row: Int): Int = copyHeights[keyOf(row)] ?: ((measuredRowHeights[row] ?: rowHeightPx) + dividerPx)

    /** Remembers the [heights] the pinned copies were measured with, by row key, and forgets the others. */
    fun keepCopyHeights(heights: Map<Any, Int>) {
        // Written only on a change: the overlay lays itself out from this map.
        if (copyHeights.keys.any { it !in heights }) copyHeights.keys.retainAll(heights.keys)
        heights.forEach { (key, height) -> if (copyHeights[key] != height) copyHeights[key] = height }
    }

    /** Distance from the top of [row]'s lazy item to the row itself: its inline group header. */
    fun rowTopOffset(row: Int): Int = if (startsGroup(row)) groupHeaderPx else 0

    /** Headings open at [row], outermost first, [row] included when it is one. */
    fun openHeadingsAt(row: Int): List<HeadingRef> = chains.chainAt(row, this, levelOf, groupStartOf)

    /**
     * Height the pinned headers cover above [row] once it sits right under them, in a viewport
     * [viewportHeight] tall: a stack too tall for it is cut as the overlay cuts it.
     */
    fun topInsetFor(
        row: Int,
        viewportHeight: Int = Int.MAX_VALUE,
    ): Int {
        // Without pinned headings there is nothing to walk the rows for.
        val above = if (sticky == null) emptyList() else openHeadingsAt(row).filter { it.rowIndex != row }
        val headings =
            when {
                above.isEmpty() -> 0
                sticky is StickyFullWidthRows.Stacked -> stackHeight(above, viewportHeight)
                else -> mergedEdgePx
            }
        return groupHeaderPx + headings
    }

    private fun stackHeight(
        headings: List<HeadingRef>,
        viewportHeight: Int,
    ): Int {
        var height = 0
        for (heading in headings) {
            val slot = slotHeight(heading.rowIndex)
            if (groupHeaderPx + height + slot + stackReservePx > viewportHeight) break
            height += slot
        }
        return height
    }
}
