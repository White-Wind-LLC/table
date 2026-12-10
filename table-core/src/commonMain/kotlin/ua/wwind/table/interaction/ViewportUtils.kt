package ua.wwind.table.interaction

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.unit.Density
import ua.wwind.table.ColumnSpec
import ua.wwind.table.state.TableState
import ua.wwind.table.state.dividerWidthAfterColumn
import ua.wwind.table.state.pinnedSideAt

/**
 * Ensure that the given [index] row becomes fully visible in the viewport (supports dynamic row heights).
 *
 * [index] is a row index; the backing `LazyColumn` is indexed by *units* (a unit is a single row or a
 * declared group of adjacent rows), so it is translated once via [TableState.rowUnits] and the unit
 * index is used for every `layoutInfo` lookup and scroll call. Height estimates stay keyed by row
 * (`state.rowHeightsPx`): they under-count a group's internal gap, which is acceptable because every
 * branch fine-tunes the final scroll from the measured `info.offset` once the target unit is visible.
 */
public suspend fun <C> ensureRowFullyVisible(
    index: Int,
    verticalState: LazyListState,
    state: TableState<C>,
    density: Density,
    movement: Int = 0,
) {
    val unitIndex = state.rowUnits.unitOf(index)
    // The highest the row's lazy item may sit for the row itself to clear the pinned headers.
    val viewportHeight = verticalState.layoutInfo.viewportHeightPx()
    val minTop = state.topInsetForRow(index, viewportHeight) - state.rowTopOffset(index)
    val visible = verticalState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) {
        verticalState.animateScrollToItem(unitIndex, scrollOffset = -minTop)
        return
    }

    val targetInfo = visible.firstOrNull { it.index == unitIndex }
    val firstVisibleIndex = visible.first().index
    val lastVisibleIndex = visible.last().index
    when {
        targetInfo != null -> {
            verticalState.nudgeVisibleUnitIntoView(targetInfo, minTop)
        }

        // Moving upward onto the unit immediately above: scroll just enough to reveal it at the top.
        unitIndex < firstVisibleIndex -> {
            if (movement < 0 && unitIndex == firstVisibleIndex - 1) {
                verticalState.revealUnitAbove(index, unitIndex, state, density, minTop)
            } else {
                verticalState.jumpUpToUnit(unitIndex, minTop)
            }
        }

        // Moving downward onto the unit right after the last visible one: reveal just that unit.
        unitIndex > lastVisibleIndex -> {
            if (movement > 0 && unitIndex == lastVisibleIndex + 1) {
                verticalState.revealUnitBelow(index, unitIndex, state, density)
            } else {
                verticalState.jumpDownToUnit(index, unitIndex, state, density, minTop)
            }
        }
    }
}

/**
 * Pulls an already visible [info] fully inside the part of the viewport below [minTop], correcting a
 * covered top or a clipped bottom.
 */
private suspend fun LazyListState.nudgeVisibleUnitIntoView(
    info: LazyListItemInfo,
    minTop: Int,
) {
    val viewportHeight = layoutInfo.viewportHeightPx()
    val top = info.offset
    val bottom = info.offset + info.size
    val epsilon = 1 // px to avoid off-by-one clipping
    when {
        top < minTop -> animateScrollBy((top - minTop).toFloat())
        bottom > viewportHeight - epsilon -> animateScrollBy((bottom - viewportHeight).toFloat())
    }
}

/** Scrolls up by one estimated row height so that [unitIndex] lands at [minTop] from the top of the viewport. */
private suspend fun <C> LazyListState.revealUnitAbove(
    index: Int,
    unitIndex: Int,
    state: TableState<C>,
    density: Density,
    minTop: Int,
) {
    val firstTop = layoutInfo.visibleItemsInfo.first().offset
    val delta = firstTop - state.estimatedRowHeight(index, density) - minTop
    if (delta != 0) animateScrollBy(delta.toFloat())
    // Fine-tune once it becomes visible
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == unitIndex }
    if (info != null && info.offset < minTop) animateScrollBy((info.offset - minTop).toFloat())
}

/** Fallback for multi-row upward jumps (e.g. PageUp): lands [unitIndex] at [minTop] from the top of the viewport. */
private suspend fun LazyListState.jumpUpToUnit(
    unitIndex: Int,
    minTop: Int,
) {
    animateScrollToItem(unitIndex, scrollOffset = -minTop)
    // The pinned headers are known only roughly until the rows around the target are laid out.
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == unitIndex } ?: return
    if (info.offset < minTop) animateScrollBy((info.offset - minTop).toFloat())
}

/** Scrolls down by one estimated row height so that [unitIndex] lands at the bottom of the viewport. */
private suspend fun <C> LazyListState.revealUnitBelow(
    index: Int,
    unitIndex: Int,
    state: TableState<C>,
    density: Density,
) {
    val viewportHeight = layoutInfo.viewportHeightPx()
    val last = layoutInfo.visibleItemsInfo.last()
    val lastBottom = last.offset + last.size
    val desiredTop = (viewportHeight - state.estimatedRowHeight(index, density)).coerceAtLeast(0)
    val delta = (lastBottom - desiredTop).coerceAtLeast(0)
    if (delta != 0) animateScrollBy(delta.toFloat())
    // Fine-tune now that it's visible
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == unitIndex }
    val overflow = info?.let { it.offset + it.size - viewportHeight } ?: 0
    if (overflow > 0) animateScrollBy(overflow.toFloat())
}

/**
 * Fallback for multi-row downward jumps (e.g. PageDown): computes the exact delta from the
 * measured/estimated heights of every row between the last visible one and [index].
 */
private suspend fun <C> LazyListState.jumpDownToUnit(
    index: Int,
    unitIndex: Int,
    state: TableState<C>,
    density: Density,
    minTop: Int,
) {
    val viewportHeight = layoutInfo.viewportHeightPx()
    val last = layoutInfo.visibleItemsInfo.last()

    // Sum heights between the last visible row and the target (excluding the target).
    // `last.index` is a unit index, so translate it back to the last row it renders before
    // walking rows; with no groups this is exactly `last.index + 1`.
    var betweenSum = 0
    var i = state.rowUnits.rowsOf(last.index).last + 1
    while (i < index) {
        betweenSum += state.estimatedRowHeight(i, density)
        i++
    }

    val lastBottom = last.offset + last.size
    val desiredTop = (viewportHeight - state.estimatedRowHeight(index, density)).coerceAtLeast(0)
    val delta = (lastBottom + betweenSum) - desiredTop
    if (delta != 0) animateScrollBy(delta.toFloat())

    // Fine-tune once it becomes visible (avoid off-by-one and dynamic height adjustments)
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == unitIndex } ?: return
    val overflow = info.offset + info.size - viewportHeight
    when {
        overflow > 0 -> animateScrollBy(overflow.toFloat())
        info.offset < minTop -> animateScrollBy((info.offset - minTop).toFloat())
    }
}

/** Measured height of row [index], falling back to the configured default when it is not laid out yet. */
private fun <C> TableState<C>.estimatedRowHeight(
    index: Int,
    density: Density,
): Int = rowHeightsPx[index] ?: with(density) { effectiveDimensions.rowHeight.toPx() }.toInt()

internal fun LazyListLayoutInfo.viewportHeightPx(): Int = (viewportEndOffset - viewportStartOffset).coerceAtLeast(0)

/** Ensure that the given column becomes fully visible horizontally. */
public suspend fun <T : Any, C, E> ensureColumnFullyVisible(
    targetColIndex: Int,
    targetColKey: C,
    visibleColumns: List<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    horizontalState: ScrollState,
    density: Density,
) {
    val dimensions = state.effectiveDimensions
    val total = visibleColumns.size
    val pinned = state.columns.pinnedCounts.effective(total)

    // Content width of column [index] together with the divider drawn after it.
    fun spanPx(index: Int): Int =
        with(density) {
            val spec = visibleColumns[index]
            (
                state.columns.resolveWidth(spec.key, spec) +
                    dividerWidthAfterColumn(index, total, state.columns.pinnedCounts, state.settings, dimensions)
            ).toPx()
        }.toInt()

    val cellX1Px = (0 until targetColIndex).sumOf { spanPx(it) }
    val columnWidth = state.columns.resolveWidth(targetColKey, visibleColumns[targetColIndex])
    val cellX2Px = cellX1Px + with(density) { columnWidth.toPx() }.toInt()

    // The start block ends after its last column's pinned divider; the end block starts at the
    // pinned divider drawn before its first column.
    val startBlockPx = (0 until pinned.start).sumOf { spanPx(it) }
    val endBlockPx =
        if (pinned.end > 0) {
            val edgePx = with(density) { dimensions.pinnedColumnDividerThickness.toPx() }.toInt()
            edgePx + (total - pinned.end until total).sumOf { spanPx(it) }
        } else {
            0
        }

    val deltaPx =
        horizontalScrollDelta(
            cellStartPx = cellX1Px,
            cellEndPx = cellX2Px,
            viewportStartPx = horizontalState.value,
            viewportEndPx = horizontalState.value + horizontalState.viewportSize,
            startBlockPx = startBlockPx,
            endBlockPx = endBlockPx,
            targetPinned = pinnedSideAt(targetColIndex, total, pinned) != null,
        )

    if (deltaPx != 0) {
        horizontalState.animateScrollBy(deltaPx.toFloat())
    }
}

/**
 * Scroll needed to bring the cell `[cellStartPx, cellEndPx)` (content coordinates) into the part of
 * the viewport the pinned blocks leave free. A pinned cell is always on screen, so it needs none.
 */
internal fun horizontalScrollDelta(
    cellStartPx: Int,
    cellEndPx: Int,
    viewportStartPx: Int,
    viewportEndPx: Int,
    startBlockPx: Int,
    endBlockPx: Int,
    targetPinned: Boolean,
): Int {
    if (targetPinned) return 0
    val freeStart = viewportStartPx + startBlockPx
    val freeEnd = viewportEndPx - endBlockPx
    return when {
        cellStartPx < freeStart -> cellStartPx - freeStart
        cellEndPx > freeEnd -> cellEndPx - freeEnd
        else -> 0
    }
}

/** Ensure that the specified cell (row + column) becomes fully visible. */
public suspend fun <T : Any, C, E> ensureCellFullyVisible(
    rowIndex: Int,
    targetColIndex: Int,
    targetColKey: C,
    visibleColumns: List<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    verticalState: LazyListState,
    horizontalState: ScrollState,
    density: Density,
    movement: Int = 0,
) {
    ensureRowFullyVisible(
        index = rowIndex,
        verticalState = verticalState,
        state = state,
        density = density,
        movement = movement,
    )
    ensureColumnFullyVisible(
        targetColIndex = targetColIndex,
        targetColKey = targetColKey,
        visibleColumns = visibleColumns,
        state = state,
        horizontalState = horizontalState,
        density = density,
    )
}
