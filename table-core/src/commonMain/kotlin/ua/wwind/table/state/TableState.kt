package ua.wwind.table.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import co.touchlab.kermit.Logger
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentList
import ua.wwind.table.ColumnSpec
import ua.wwind.table.component.header.ColumnMenuContext
import ua.wwind.table.config.PinnedSide
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableDimensions
import ua.wwind.table.config.TableSettings
import ua.wwind.table.data.SortOrder
import ua.wwind.table.filter.data.TableFilterNode
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.asRoot
import ua.wwind.table.filter.data.unresolvedLeaves

private val settingsLogger = Logger.withTag("TableSettings")

/** Current sort state: which [column] is sorted and in which [order]. */
@Immutable
public data class SortState<C>(
    val column: C,
    val order: SortOrder,
)

/** Column width change request used by resizing logic. */
public sealed interface ColumnWidthAction {
    public data class Set(
        val width: Dp,
    ) : ColumnWidthAction

    public data object Reset : ColumnWidthAction
}

/**
 * Mutable state holder for a table instance.
 *
 * Three clusters of that state live in holders of their own, reached through this one:
 * [columns] (order, widths, auto-fit measurements), [selection] (focused row, checked rows,
 * selected cell) and [editing] (edited row and column, edit callbacks). What shapes the data —
 * [sort], [groupBy], [filters] — stays here, because it is what a table is asked for most and it
 * belongs to the table as a whole rather than to one of the three.
 *
 * The members those holders took over remain here as deprecated forwarders for one release, each
 * naming its replacement, so existing call sites keep compiling; they are removed in the next major.
 */
@Suppress("TooManyFunctions") // The filter-tree setter belongs next to setFilter; tree operations live outside.
@Stable
public class TableState<C>
    internal constructor(
        initialColumns: List<C>,
        initialSort: SortState<C>?,
        initialOrder: List<C>,
        initialWidths: Map<C, Dp>,
        public val settings: TableSettings,
        public val dimensions: TableDimensions,
    ) {
        /** Column order, width overrides and the measurements auto-fit works from. */
        public val columns: TableColumnsState<C> =
            TableColumnsState(
                initialOrder = initialOrder.ifEmpty { initialColumns },
                initialWidths = initialWidths,
                dimensions = dimensions,
                initialPinned = settings.initialPinnedCounts(),
                legacySide = settings.legacyPinnedSide(),
            )

        /** Focused row, checked rows and the selected cell. */
        public val selection: TableSelectionState<C> = TableSelectionState(settings)

        /** Edited row and column, and the consumer's edit callbacks. */
        public val editing: TableEditingState<C> = TableEditingState(columns, selection)

        /**
         * Current visible columns list. Must be set externally before tableWidth is accessed.
         *
         * Snapshot state, because [tableWidth] derives from it: a plain field would be an untracked
         * read, leaving the derived width frozen at whatever the first composition computed until
         * some *other* tracked read — a [TableColumnsState.widths] write — happened to invalidate it.
         */
        internal var visibleColumns: List<ColumnSpec<*, C, *>> by mutableStateOf(emptyList())

        /**
         * [dimensions] with heights grown for the font scale; set by the table root on every
         * composition, read by everything the table draws.
         */
        internal var effectiveDimensions: TableDimensions by mutableStateOf(dimensions)

        /**
         * Row-to-unit mapping for the current data set. Identity unless the consumer passed
         * `rowBlocks`. Assigned by `Table` during composition, read by scroll/keyboard effects.
         *
         * Snapshot state, because the prefetcher reads it inside a `snapshotFlow`, which re-evaluates
         * only on a tracked read. As a plain field it would be carried along by the `layoutInfo` read
         * next to it — correct only for as long as something else keeps scrolling.
         *
         * `Table` holds the index in `remember`, and [RowUnitIndex] compares by identity, so
         * re-assigning the same instance each recomposition is a no-op and only a genuine rebuild
         * notifies.
         */
        internal var rowUnits: RowUnitIndex by mutableStateOf(RowUnitIndex.identity(0))

        /**
         * Whether the row at an index draws cells, so keyboard selection and editing may land on it;
         * false for a full-width row. Kept current by the table root after each composition and read
         * only by key handlers, so a plain field: nothing recomposes when it changes. A row still
         * loading counts as having cells.
         */
        internal var rowHasCells: (row: Int) -> Boolean = { true }

        /**
         * Whether the row at an index is not on screen because its block is collapsed to its header
         * ([ua.wwind.table.RowBlocks.collapse]). Kept current by the table root like [rowHasCells] and
         * read outside composition (offscreen height prefetch, unit height estimates), so a plain field.
         */
        internal var rowHidden: (row: Int) -> Boolean = { false }

        /**
         * Height the pinned headers (the sticky group header, pinned full-width headings) cover above
         * a row once it sits right under them. Kept current by the table root, like [rowHasCells], and
         * read only while scrolling a row into view, so a plain field.
         */
        internal var topInsetForRow: (row: Int, viewportHeight: Int) -> Int = { _, _ -> 0 }

        /** Distance from the top of a row's lazy item to the row itself: its inline group header. */
        internal var rowTopOffset: (row: Int) -> Int = { 0 }

        /**
         * The full-width row that holds focus, as a token of its composition, or null. While set, the
         * body's key handler leaves keys to the controls inside that row. Set and cleared by the row
         * itself, and cleared when it leaves the composition; read only by key handlers, so a plain field.
         */
        internal var fullWidthRowFocusOwner: Any? = null

        /**
         * True while a non-null `rowBlocks` declaration is being ignored because [groupBy] is
         * active. The two features describe incompatible structures over the same rows, so the
         * library suppresses blocks instead of rendering both; this flag exists so consumers can
         * surface that conflict in their own UI rather than have blocks vanish unexplained.
         */
        public var rowBlocksSuppressedByGroupBy: Boolean by mutableStateOf(false)
            internal set

        /**
         * True while the table derives at least one row block. The column menu reads it to disable
         * the group-by action: activating `groupBy` would silently suppress visible blocks, and a
         * disabled item surfaces that instead of letting the feature disappear on a menu click.
         */
        internal var rowBlocksNonEmpty: Boolean by mutableStateOf(false)

        /**
         * True while the body's focus target holds focus — the body is a Tab stop of its own (after
         * the header), so this is when the arrow keys drive the selection and the selected cell shows
         * a focus ring. An edit field focused inside a cell does not count: it draws its own indicator.
         */
        internal var isFocused: Boolean by mutableStateOf(false)

        /** The column whose header holds keyboard focus within the header Tab stop. */
        internal var focusedHeaderColumn: C? by mutableStateOf(null)

        /** True while the header Tab stop holds focus. */
        internal var isHeaderFocused: Boolean by mutableStateOf(false)

        /**
         * Focus-visible for the header: false while the header holds focus a pointer gave it, true
         * once it is reached or driven from the keyboard. Only keyboard focus draws the focus ring
         * and scrolls the focused column into view.
         */
        internal var isHeaderFocusFromKeyboard: Boolean by mutableStateOf(true)

        /** Whether [column]'s header cell shows the keyboard focus ring. */
        internal fun showsHeaderFocusRing(column: C): Boolean =
            isHeaderFocused && isHeaderFocusFromKeyboard && focusedHeaderColumn == column

        /**
         * True while [focusHeaderFromPointer] requests focus, so the header's focus listener knows
         * the arrival is not a keyboard one.
         */
        internal var isPointerFocusingHeader: Boolean = false
            private set

        /**
         * The pointer whose press started on a column's resize or drag handle. The header's press
         * listener sees the same press after the handle and leaves header focus alone for it.
         */
        internal var handlePressPointer: PointerId? = null

        /**
         * A pointer on [column]'s header: move the header Tab stop there without the focus ring.
         * Does nothing while a row is edited, so the edit field keeps focus.
         */
        internal fun focusHeaderFromPointer(column: C) {
            if (editing.rowIndex != null) return
            focusedHeaderColumn = column
            isPointerFocusingHeader = true
            try {
                headerFocusRequester.requestFocus()
            } finally {
                isPointerFocusingHeader = false
            }
            // Only a request that landed hides the ring; after one that did not, the next arrival
            // is still a keyboard one.
            if (isHeaderFocused) isHeaderFocusFromKeyboard = false
        }

        /** Focus requester of the header Tab stop. */
        internal val headerFocusRequester: FocusRequester = FocusRequester()

        /** Whether the menu closed last was opened from the keyboard; read when a filter opened from it closes. */
        internal var lastColumnMenuFromKeyboard: Boolean = false

        /** The open column menu, if any. One menu is open per table at a time. */
        internal var columnMenuRequest: ColumnMenuRequest<C>? by mutableStateOf(null)

        /** Open [column]'s header menu anchored under its cell, as Shift+F10 / Menu do. */
        internal fun openColumnMenuFromKeyboard(column: C) {
            focusedHeaderColumn = column
            columnMenuRequest = ColumnMenuRequest(column, ColumnMenuContext.Header, offset = null, fromKeyboard = true)
        }

        /** Closes the open menu; one opened from the keyboard hands focus back to the header. */
        internal fun closeColumnMenu() {
            val closed = columnMenuRequest
            columnMenuRequest = null
            lastColumnMenuFromKeyboard = closed?.fromKeyboard == true
            if (lastColumnMenuFromKeyboard) headerFocusRequester.requestFocus()
        }

        /**
         * Current table width computed from visible columns and their widths.
         * Automatically recalculates when column order, widths, or visibleColumns change.
         */
        public val tableWidth: Dp by derivedStateOf {
            computeTableWidth(visibleColumns)
        }

        private fun computeTableWidth(columnSpecs: List<ColumnSpec<*, C, *>>): Dp =
            columnSpecs.foldIndexed(0.dp) { index, acc, spec ->
                acc + columns.resolveWidth(spec.key, spec) +
                    dividerWidthAfterColumn(index, columnSpecs.size, columns.pinnedCounts, settings, dimensions)
            }

        // Sorting
        public var sort: SortState<C>? by mutableStateOf(initialSort)
            private set

        // Grouping by column
        public var groupBy: C? by mutableStateOf(null)
            private set

        private var filterRoot: TableFilterNode.Group<C> by mutableStateOf(
            TableFilterNode.Group(TableFilterNode.Operator.AND, emptyList()),
        )

        /**
         * The whole filter tree; always an AND group. Snapshot-backed: observe with snapshotFlow.
         * Internal writes are normalized as [setFilterExpression] does.
         */
        public var filterExpression: TableFilterNode.Group<C>
            get() = filterRoot
            internal set(value) {
                filterRoot = value.asRoot()
            }

        /** Replaces the tree. A root that is not an AND group becomes the single child of an AND root. */
        public fun setFilterExpression(root: TableFilterNode<C>) {
            filterRoot = root.asRoot()
        }

        /**
         * The [TableFilterNode.Unresolved] leaves of [filterExpression], in tree order; empty when the
         * expression is resolved. While it is not empty, do not apply or send the filter at all, not even with
         * these leaves left out. The table shows them only in the active filters row, so an app that hides the
         * row must check this itself. Snapshot-backed: observe with snapshotFlow.
         */
        public val unresolvedFilters: List<TableFilterNode.Unresolved>
            get() = filterRoot.unresolvedLeaves()

        /**
         * Per-column filters: a mutable view of the first top-level condition of each column in
         * [filterExpression]. Writes leave groups and nots untouched.
         */
        public val filters: MutableMap<C, TableFilterState<*>> =
            FilterExpressionMap({ filterExpression }, { filterExpression = it })

        // Cell selection
        public data class SelectedCell<C>(
            val rowIndex: Int,
            val column: C,
        )

        /**
         * Toggle or set sorting for a [column]. If [order] is null, cycles ASC -> DESC -> none.
         *
         * A no-op while row reorder is enabled, mirroring the `initialSort` normalization in
         * [rememberTableState]: under an active sort the view is invariant to source permutations,
         * so drag history would be unobservable — the two features cannot both apply.
         */
        public fun setSort(
            column: C,
            order: SortOrder? = null,
        ) {
            if (settings.rowReorderEnabled) {
                settingsLogger.w { "rowReorderEnabled is incompatible with sorting; setSort is ignored." }
                return
            }
            sort =
                if (order != null) {
                    SortState(column, order)
                } else {
                    val current = sort
                    if (current == null || current.column != column) {
                        SortState(column, SortOrder.ASCENDING)
                    } else {
                        when (current.order) {
                            SortOrder.ASCENDING -> SortState(column, SortOrder.DESCENDING)
                            SortOrder.DESCENDING -> null
                        }
                    }
                }
        }

        /** Remove sorting. A no-op while row reorder is enabled, matching [setSort]. */
        public fun clearSort() {
            if (settings.rowReorderEnabled) return
            sort = null
        }

        /** Enable or disable grouping by a [column] */
        public fun groupBy(column: C?) {
            groupBy = column
        }

        /** Set or clear filter [state] for [column]. Pass null to remove. */
        @Suppress("UNCHECKED_CAST")
        public fun <T> setFilter(
            column: C,
            state: TableFilterState<T>?,
        ) {
            if (state == null) {
                filters.remove(column)
            } else {
                filters[column] = state as TableFilterState<*>
            }
        }

        /** Tracks measured row heights in raw pixels for dynamic, precise scrolling. */
        public val rowHeightsPx: SnapshotStateMap<Int, Int> = mutableStateMapOf()

        /** Record measured row height (in px) for [index]. */
        public fun updateRowHeight(
            index: Int,
            heightPx: Int,
        ) {
            val current = rowHeightsPx[index]
            if (current == null || current != heightPx) {
                rowHeightsPx[index] = heightPx
            }
        }

        /**
         * Internal helper for selecting a cell from contexts where the column type is erased. Used by
         * [ua.wwind.table.component.TableCellTextField] when updating selectedCell on focus change.
         *
         * Coordination between two holders, so it lives here rather than in either of them.
         */
        internal fun selectCellUnchecked(
            rowIndex: Int,
            column: Any,
        ) {
            selection.selectCellUnchecked(rowIndex, column)
            editing.followSelectedColumn()
        }

        /**
         * Follows a committed block drag: positional runtime state must keep pointing at the rows
         * it pointed at before the permutation, or selection and editing silently jump to whichever
         * rows landed on the old positions.
         */
        internal fun remapRowPositions(remap: (Int) -> Int) {
            selection.remapPositions(remap)
            editing.remapRow(remap)
        }
    }

public inline fun <T, R : Any> Iterable<T>.mapNotNullToImmutable(transform: (T) -> R?): ImmutableList<R> =
    buildList {
        for (item in this@mapNotNullToImmutable) {
            transform(item)?.let(::add)
        }
    }.toPersistentList()

/**
 * Remember and create a [TableState] tied to the composition. Initial parameters are used only
 * once; runtime mutations will not recreate the state.
 */
@Composable
@Suppress("LongParameterList")
public fun <C> rememberTableState(
    columns: ImmutableList<C>,
    initialSort: SortState<C>? = null,
    initialOrder: ImmutableList<C> = columns,
    initialWidths: ImmutableMap<C, Dp> = persistentMapOf(),
    settings: TableSettings = TableSettings(),
    dimensions: TableDimensions = TableDefaults.standardDimensions(),
): TableState<C> {
    // Important: Do not include initialOrder/initialWidths/initialSort in the remember keys.
    // These parameters should only be used for initial state, not for triggering state recreation
    // on every reorder/resize/sort. Recreating the state would wipe runtime data such as filters.
    return remember(columns, settings, dimensions) {
        val normalized = normalizeTableStateInput(settings, initialSort)
        if (normalized.warnings.isNotEmpty()) {
            settingsLogger.w { normalized.warnings.joinToString("; ") }
        }
        TableState(
            initialColumns = columns,
            initialSort = normalized.initialSort,
            initialOrder = initialOrder,
            initialWidths = initialWidths,
            settings = normalized.settings,
            dimensions = dimensions,
        )
    }
}

private data class NormalizedTableStateInput<C>(
    val settings: TableSettings,
    val initialSort: SortState<C>?,
    val warnings: List<String>,
)

private fun <C> normalizeTableStateInput(
    settings: TableSettings,
    initialSort: SortState<C>?,
): NormalizedTableStateInput<C> {
    if (!settings.rowReorderEnabled) {
        return NormalizedTableStateInput(settings = settings, initialSort = initialSort, warnings = emptyList())
    }

    val warnings = mutableListOf<String>()
    var normalizedInitialSort = initialSort

    if (initialSort != null) {
        normalizedInitialSort = null
        warnings += "rowReorderEnabled is incompatible with initialSort; initialSort is ignored."
    }

    return NormalizedTableStateInput(
        settings = settings,
        initialSort = normalizedInitialSort,
        warnings = warnings,
    )
}

/** Seeds of both pinned blocks: the new counts plus the deprecated count on its own side. */
@Suppress("DEPRECATION")
private fun TableSettings.initialPinnedCounts(): PinnedCounts {
    val legacy = pinnedColumnsCount.coerceAtLeast(0)
    val start = pinnedStartCount.coerceAtLeast(0)
    val end = pinnedEndCount.coerceAtLeast(0)
    return when (pinnedColumnsSide) {
        PinnedSide.Start -> PinnedCounts(start + legacy, end)
        PinnedSide.End -> PinnedCounts(start, end + legacy)
    }
}

@Suppress("DEPRECATION")
private fun TableSettings.legacyPinnedSide(): PinnedSide = pinnedColumnsSide
