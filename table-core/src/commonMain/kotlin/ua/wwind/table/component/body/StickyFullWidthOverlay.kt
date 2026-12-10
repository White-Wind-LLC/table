package ua.wwind.table.component.body

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import ua.wwind.table.ColumnSpec
import ua.wwind.table.DefaultTableItemScope
import ua.wwind.table.StickyFullWidthRow
import ua.wwind.table.StickyFullWidthRows
import ua.wwind.table.config.TableColors
import ua.wwind.table.config.TableCustomization
import ua.wwind.table.config.currentTableColors
import ua.wwind.table.sign
import ua.wwind.table.state.TableState

/**
 * The pinned full-width headings of [model], drawn over the top of the rows area: a stack of row
 * copies or the app's one merged header.
 *
 * What is pinned is worked out while measuring, from the list's layout of the same frame, and the
 * content is composed there: a copy shows up in the frame its row passes the slot, not one later.
 * Measuring also runs after the table has recomposed, so a list that shrank is never read at a row
 * it no longer has.
 *
 * The headings are a second view of rows the list already holds, so screen readers do not see them,
 * but for the one that holds the keyboard focus. They sit above the list, which is a sibling and so
 * gets none of their pointer events: the overlay scrolls the list itself for a wheel or a drag over
 * a pinned heading.
 */
@Composable
@Suppress("LongParameterList")
internal fun <T : Any, C, E> StickyFullWidthOverlay(
    model: StickyRowsModel,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    colors: TableColors,
    customization: TableCustomization<T, C>,
    tableData: E,
    verticalState: LazyListState,
    horizontalState: ScrollState,
    enableScrolling: Boolean,
    requestTableFocus: () -> Unit,
) {
    val sticky = model.sticky ?: return
    val focus = remember { PinnedFocus() }
    val mergedHold = remember { MergedHoldRef() }
    val reverseScroll = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, Orientation.Vertical, false)
    SubcomposeLayout(
        modifier =
            Modifier
                .then(if (focus.isInside) Modifier else Modifier.clearAndSetSemantics {})
                .clipToBounds()
                .scrollable(verticalState, Orientation.Vertical, enableScrolling, reverseScroll),
    ) { constraints ->
        val info = verticalState.layoutInfo
        val rows = visibleRows(model, info)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else scrolledContentWidth(horizontalState)
        // Before the table knows its width a heading would be laid out with none, and its height then
        // says nothing about how much it covers.
        if (width <= 0) return@SubcomposeLayout layout(0, 0) {}
        // A heading that goes away with the focus inside it would take the keyboard with it. The table
        // takes the focus here, while that heading still holds it: later, it could take it from
        // whoever asked for it in between.
        val onShown = { slots: List<Any> -> if (focus.isLostWith(slots)) requestTableFocus() }
        when (sticky) {
            is StickyFullWidthRows.Stacked -> {
                measureStacked(model, rows, info.viewportSize.height, width, onShown) { slot, row, item ->
                    PinnedSlot(slot, focus) {
                        PinnedRowCopy(
                            item,
                            row,
                            visibleColumns,
                            state,
                            colors,
                            customization,
                            tableData,
                            horizontalState,
                        )
                    }
                }
            }

            is StickyFullWidthRows.Merged -> {
                measureMerged(model, rows, width, mergedHold, onShown) { headings ->
                    PinnedSlot(MergedSlot, focus) {
                        MergedHeader(sticky, headings, state, colors, horizontalState)
                    }
                }
            }
        }
    }
}

/**
 * One pinned heading, known to [focus] by its [slot]. Screen readers do not see it: the row itself
 * is in the list. While the keyboard focus is inside it they do, or the focus would rest on a
 * control they cannot announce.
 */
@Composable
private fun PinnedSlot(
    slot: Any,
    focus: PinnedFocus,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .onFocusChanged { focus.track(slot, it.hasFocus) }
            .then(if (focus.isIn(slot)) Modifier else Modifier.clearAndSetSemantics {}),
    ) { content() }
}

/**
 * Which pinned heading holds the keyboard focus. A heading leaves when its section scrolls away, and
 * the focus inside it would be lost with it: the overlay then hands the focus back to the table.
 */
@Stable
private class PinnedFocus {
    private var slot: Any? by mutableStateOf(null)

    /** Whether the focus is inside a pinned heading. */
    val isInside: Boolean get() = slot != null

    fun isIn(slot: Any): Boolean = this.slot == slot

    fun track(
        slot: Any,
        focused: Boolean,
    ) {
        if (focused) {
            this.slot = slot
        } else if (this.slot == slot) {
            this.slot = null
        }
    }

    /** True, once, when the heading holding the focus is not among the [shown] ones. */
    fun isLostWith(shown: List<Any>): Boolean {
        val lost = slot != null && slot !in shown
        if (lost) slot = null
        return lost
    }
}

/**
 * Lays the stack out: one [copy] per pinned heading, each in its slot or pushed up out of it. A copy
 * goes by the key of its row, so it stays the same composition, with its state and the focus inside
 * it, when rows are added or removed above the heading.
 *
 * [onShown] hears which headings are pinned in this pass, by key, before the others are let go.
 */
@Suppress("LongParameterList")
private fun SubcomposeMeasureScope.measureStacked(
    model: StickyRowsModel,
    rows: List<RowBox>,
    viewportHeight: Int,
    width: Int,
    onShown: (slots: List<Any>) -> Unit,
    copy: @Composable (slot: Any, row: Int, item: Any?) -> Unit,
): MeasureResult {
    val pinned =
        stackedPinned(
            rows = rows,
            topInset = model.groupHeaderPx,
            viewportHeight = viewportHeight,
            levelAt = model::levelAt,
            startsGroup = model::startsGroup,
            heightOf = model::slotHeight,
            reserve = model.stackReservePx,
            openAt = model::openHeadingsAt,
        )
    val slots = pinned.map { model.keyOf(it.heading.rowIndex) }
    onShown(slots)
    val copyConstraints = Constraints(maxWidth = width)
    val copies =
        pinned.mapIndexed { depth, heading ->
            val slot = slots[depth]
            val row = heading.heading.rowIndex
            // Read here, not by the copy: between a change of the rows and this pass the copy would
            // read another row at its old index, and compose that one in the heading's place.
            val item = if (row < model.itemsCount) model.peek(row) else null
            subcompose(slot) { copy(slot, row, item) }.map { it.measure(copyConstraints) }
        }
    // The slots of the next pass, and what keyboard scrolling takes the stack for, come from the
    // copies as measured: the heights the list reports go away with every change of the row count.
    val heights = HashMap<Any, Int>()
    copies.forEachIndexed { depth, placeables ->
        val measured = placeables.maxOfOrNull { it.height } ?: 0
        if (measured > 0) heights[slots[depth]] = measured
    }
    model.keepCopyHeights(heights)
    val height = pinned.maxOfOrNull { it.top + it.height } ?: 0
    return layout(width, height.coerceAtLeast(0)) {
        copies.forEachIndexed { depth, placeables ->
            // An outer heading covers the deeper one sliding out under it.
            placeables.forEach { it.placeRelative(0, pinned[depth].top, zIndex = -depth.toFloat()) }
        }
    }
}

/**
 * Lays the merged [header] out under the sticky group header, listing the headings open at its
 * bottom edge. That edge comes from the height the header had when it was last measured; the height
 * it has now is stored for the next pass, which settles what a taller or shorter header lists.
 *
 * A header that got shorter by listing a heading keeps listing it through [hold], see
 * [nextMergedHold].
 */
@Suppress("LongParameterList")
private fun SubcomposeMeasureScope.measureMerged(
    model: StickyRowsModel,
    rows: List<RowBox>,
    width: Int,
    hold: MergedHoldRef,
    onShown: (slots: List<Any>) -> Unit,
    header: @Composable (headings: ImmutableList<StickyFullWidthRow<Any>>) -> Unit,
): MeasureResult {
    val top = model.groupHeaderPx
    val headingsAt = { edge: Int, held: MergedHold? ->
        mergedHeadings(rows, top, edge, model::levelAt, model::startsGroup, model::openHeadingsAt, held)
    }
    val edge = top + model.mergedEdgePx
    val inForce = hold.value?.takeIf { it.holdsAt(rows, edge) }
    val headings =
        headingsAt(edge, inForce)
            .mapNotNull { ref -> model.peek(ref.rowIndex)?.let { StickyFullWidthRow(ref.rowIndex, it, ref.level) } }
            .toImmutableList()
    onShown(if (headings.isEmpty()) emptyList() else listOf(MergedSlot))
    if (headings.isEmpty()) {
        hold.value = null
        return layout(width, 0) {}
    }

    val placeables = subcompose(MergedSlot) { header(headings) }.map { it.measure(Constraints(maxWidth = width)) }
    val height = placeables.maxOfOrNull { it.height } ?: 0
    hold.value = nextMergedHold(rows, top, edge, top + height, inForce) { headingsAt(it, null) }
    if (height != model.mergedHeaderPx) model.mergedHeaderPx = height
    return layout(width, top + height) { placeables.forEach { it.placeRelative(0, top) } }
}

private object MergedSlot

/** The hold of the merged header between two measure passes; read and written only while measuring. */
private class MergedHoldRef {
    var value: MergedHold? = null
}

/**
 * Width of the content the table scrolls horizontally, which measures this layout unbounded. A copy
 * keeps still by moving with the scroll, so the clip has to span everything it can move over.
 */
private fun scrolledContentWidth(horizontalState: ScrollState): Int {
    // Until the scroll has measured once it reports no limit.
    val scrollRange = horizontalState.maxValue.takeIf { it != Int.MAX_VALUE } ?: 0
    return horizontalState.viewportSize + scrollRange
}

/** The visible rows of the list as [RowBox]es; the footer, a lazy item past the last row, is left out. */
internal fun visibleRows(
    model: StickyRowsModel,
    info: LazyListLayoutInfo,
): List<RowBox> =
    info.visibleItemsInfo.mapNotNull { item ->
        if (item.index !in 0 until model.itemsCount) return@mapNotNull null
        RowBox(
            index = item.index,
            itemTop = item.offset,
            top = item.offset + model.rowTopOffset(item.index),
            bottom = item.offset + item.size,
        )
    }

/**
 * A pinned copy of the heading [item] of [row]: the row as the list draws it, on an opaque backing
 * so that a translucent row colour does not show the rows scrolling under it.
 */
@Composable
@Suppress("LongParameterList")
private fun <T : Any, C, E> PinnedRowCopy(
    item: Any?,
    row: Int,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    colors: TableColors,
    customization: TableCustomization<T, C>,
    tableData: E,
    horizontalState: ScrollState,
) {
    // The empty pointer input keeps a click on a plain part of the heading from the row under it.
    Column(Modifier.fillMaxWidth().background(colors.rowContainerColor).pointerInput(Unit) {}) {
        // The model reads only this table's items, which are T.
        @Suppress("UNCHECKED_CAST")
        val heading = item as T? ?: return@Column
        context(DefaultTableItemScope) {
            TableRowItem(
                item = heading,
                index = row,
                isInRowBlock = false,
                visibleColumns = visibleColumns,
                state = state,
                colors = colors,
                customization = customization,
                tableData = tableData,
                rowEmbedded = null,
                placeholderRow = null,
                onRowClick = null,
                onRowLongClick = null,
                onContextMenu = null,
                requestTableFocus = {},
                horizontalState = horizontalState,
            )
        }
        if (state.settings.showRowDividers) {
            HorizontalDivider(
                thickness = state.effectiveDimensions.dividerThickness,
                color = currentTableColors().dividerColor,
            )
        }
    }
}

/**
 * The app's merged header for [headings]: as wide as the viewport and keeping still against the
 * horizontal scroll, on a surface of the row colour that also takes the clicks its content leaves.
 */
@Composable
private fun <C> MergedHeader(
    sticky: StickyFullWidthRows.Merged<Any>,
    headings: ImmutableList<StickyFullWidthRow<Any>>,
    state: TableState<C>,
    colors: TableColors,
    horizontalState: ScrollState,
) {
    val layoutDirection = LocalLayoutDirection.current
    val viewportPx = horizontalState.viewportSize
    val viewportWidth = if (viewportPx > 0) with(LocalDensity.current) { viewportPx.toDp() } else state.tableWidth
    Column(
        Modifier
            .width(viewportWidth)
            .graphicsLayer { translationX = layoutDirection.sign(horizontalState.value.toFloat()) },
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = state.effectiveDimensions.rowHeight)
                    .then(rememberTableKeysOwner(state)),
            color = colors.rowContainerColor,
        ) {
            sticky.content(headings)
        }
        if (state.settings.showRowDividers) {
            HorizontalDivider(
                thickness = state.effectiveDimensions.dividerThickness,
                color = currentTableColors().dividerColor,
            )
        }
    }
}
