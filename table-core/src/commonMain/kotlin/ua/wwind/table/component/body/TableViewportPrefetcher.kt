package ua.wwind.table.component.body

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged
import ua.wwind.table.ColumnSpec
import ua.wwind.table.DefaultTableItemScope
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.TableColors
import ua.wwind.table.config.TableCustomization
import ua.wwind.table.state.RowUnitIndex
import ua.wwind.table.state.TableState

/**
 * Offscreen prefetcher that measures the next "page" of rows equal to the current viewport height.
 * It subcomposes rows sequentially starting from the first index after the last visible item and
 * accumulates their heights in pixels until the total meets/exceeds the viewport height. Measured
 * heights are stored into [TableState.rowHeightsPx] via [TableState.updateRowHeight].
 */
@Composable
@Suppress("LongParameterList")
internal fun <T : Any, C, E> TableViewportPrefetcher(
    itemsCount: Int,
    itemAt: (Int) -> T?,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    colors: TableColors,
    customization: TableCustomization<T, C>,
    tableData: E,
    placeholderRow: (@Composable () -> Unit)?,
    verticalState: LazyListState,
    requestTableFocus: () -> Unit,
    horizontalState: ScrollState,
    modifier: Modifier = Modifier,
) {
    // Only meaningful for dynamic row heights
    if (state.settings.rowHeightMode != RowHeightMode.Dynamic) return
    if (itemsCount <= 0) return

    val density = LocalDensity.current

    // Viewport metrics updated via snapshotFlow to avoid reading layoutInfo in composition
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var startIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(verticalState, itemsCount) {
        snapshotFlow<Pair<Int, Int>> {
            val li = verticalState.layoutInfo
            val viewport = (li.viewportEndOffset - li.viewportStartOffset).coerceAtLeast(0)
            // Lazy items are units; the prefetch loop below walks rows, so translate back to rows.
            val lastVisibleUnit = li.visibleItemsInfo.maxByOrNull { it.index }?.index ?: -1
            val nextRow = nextPrefetchRow(lastVisibleUnit, state.rowUnits, itemsCount)
            Pair(viewport, nextRow.coerceAtMost(itemsCount))
        }.distinctUntilChanged()
            .collect { pair ->
                val (vp, start) = pair
                viewportHeightPx = vp
                startIndex = start
            }
    }

    // We perform subcomposition inside a size(0) layout; we then apply updates via a LaunchedEffect
    var pendingUpdates by remember { mutableStateOf(emptyList<Pair<Int, Int>>()) }

    SubcomposeLayout(modifier.size(0.dp)) { _ ->
        pendingUpdates = emptyList()
        if (viewportHeightPx <= 0) {
            return@SubcomposeLayout layout(0, 0) {}
        }

        val widthPx = with(density) { state.tableWidth.roundToPx() }
        val constraints = Constraints.fixedWidth(widthPx)

        var total = 0
        val updates = ArrayList<Pair<Int, Int>>()
        var i = startIndex

        while (i < itemsCount && total < viewportHeightPx) {
            // A row of a collapsed block is never on screen: composing it here would be pure waste.
            if (state.rowHidden(i)) {
                i++
                continue
            }
            // Skip if already known
            val known = state.rowHeightsPx[i]
            val h =
                known ?: measureRowHeight(i, constraints) {
                    // In-block flag from the same units this row is measured against. Offscreen
                    // measurement, no live gesture, so state.rowUnits is the right source.
                    val pfUnits = state.rowUnits
                    context(DefaultTableItemScope) {
                        TableRowItem(
                            item = itemAt(i),
                            index = i,
                            isInRowBlock = pfUnits.isGroup(pfUnits.unitOf(i)),
                            visibleColumns = visibleColumns,
                            state = state,
                            colors = colors,
                            customization = customization,
                            tableData = tableData,
                            rowEmbedded = null,
                            placeholderRow = placeholderRow,
                            onRowClick = null,
                            onRowLongClick = null,
                            onContextMenu = null,
                            requestTableFocus = requestTableFocus,
                            horizontalState = horizontalState,
                        )
                    }
                }.also { measured -> updates += i to measured }

            total += h
            i++
        }

        pendingUpdates = updates
        layout(0, 0) {}
    }

    LaunchedEffect(pendingUpdates) {
        if (pendingUpdates.isEmpty()) return@LaunchedEffect
        pendingUpdates.forEach { (index, heightPx) -> state.updateRowHeight(index, heightPx) }
    }
}

/**
 * First row past the visible area — where prefetching picks up.
 *
 * [lastVisibleUnit] is a lazy item index, and lazy items are units rather than rows, so it has to be
 * translated back. A negative index means nothing is laid out yet.
 */
private fun nextPrefetchRow(
    lastVisibleUnit: Int,
    units: RowUnitIndex,
    itemsCount: Int,
): Int =
    when {
        lastVisibleUnit < 0 -> 0

        // The footer is an extra lazy item at index == unitCount; it has no rows.
        lastVisibleUnit >= units.unitCount -> itemsCount

        else -> units.rowsOf(lastVisibleUnit).last + 1
    }

/** Subcomposes [content] offscreen under [constraints] and reports the height it measured. */
private fun SubcomposeMeasureScope.measureRowHeight(
    index: Int,
    constraints: Constraints,
    content: @Composable () -> Unit,
): Int =
    subcompose(slotId = index, content = content)
        .map { it.measure(constraints) }
        .maxOfOrNull { it.height } ?: 0
