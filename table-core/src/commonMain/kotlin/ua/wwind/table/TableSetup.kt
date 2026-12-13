package ua.wwind.table

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import co.touchlab.kermit.Logger
import kotlinx.collections.immutable.ImmutableList
import ua.wwind.table.component.body.OpenHeadingsCache
import ua.wwind.table.component.body.StickyRowsModel
import ua.wwind.table.config.isInteractionLockByRowReorderEnabled
import ua.wwind.table.state.RowBlocksState
import ua.wwind.table.state.TableState

// Setup helpers for the table entry points in Table.kt: what a caller declared, reconciled into
// what actually renders, plus the effects and diagnostics that ride alongside it.

/**
 * Developer-facing warnings for row-blocks misconfiguration.
 *
 * Diagnostics only: nothing here changes what renders. They live in one place so the table body
 * reads as layout rather than as a validation pass.
 */
@Composable
internal fun <T : Any> WarnRowBlocksMisuse(
    rowBlocks: RowBlocks<T>?,
    rowKey: (item: T?, index: Int) -> Any,
    rowKeyAt: ((index: Int) -> Any)?,
    rowBlocksSuppressed: Boolean,
) {
    LaunchedEffect(rowBlocksSuppressed) {
        if (rowBlocksSuppressed) Logger.w { "rowBlocks ignored while groupBy is active" }
    }
    // A declared rowKeyAt is the identity, so the default rowKey behind it says nothing.
    LaunchedEffect(rowBlocks, rowKey, rowKeyAt) {
        if (rowBlocks != null && rowKeyAt == null && rowKey === DefaultRowKey) {
            Logger.w {
                "rowBlocks requires a stable rowKey: RowBlockMove anchors are row keys, " +
                    "and the default positional key cannot survive a move"
            }
        }
    }
    LaunchedEffect(rowBlocks) {
        if (rowBlocks != null && rowBlocks.onCommit != null && rowBlocks.blockHeader == null) {
            Logger.w {
                "RowBlocks.onCommit is set but blockHeader is null: a block's whole-block drag " +
                    "handle lives in its header, so blocks cannot be dragged as a unit without one. " +
                    "Provide a blockHeader, or set onCommit = null for within-block-only reordering"
            }
        }
    }
}

/** What a table actually renders once `rowBlocks` and `groupBy` have been reconciled. */
internal class EffectiveRowSource<T : Any>(
    val blocks: RowBlocksState<T>?,
    val itemAt: (Int) -> T?,
    val rowKey: (item: T?, index: Int) -> Any,
    val rowKeyAt: ((index: Int) -> Any)?,
    val onRowMove: ((fromIndex: Int, toIndex: Int) -> Unit)?,
    val suppressedByGroupBy: Boolean,
)

/**
 * Reconciles the two structures a caller can declare over one list, and reports what to render.
 *
 * `groupBy` and row blocks describe incompatible structures. groupBy wins: blocks are suppressed
 * rather than both rendered, and the conflict is surfaced through [TableState] instead of thrown
 * from a menu click. The rendered list is then the blocks state's (possibly permuted) view while a
 * gesture or an optimistic post-drop hold is in flight, and the caller's list otherwise.
 */
@Composable
internal fun <T : Any, C> rememberEffectiveRowSource(
    state: TableState<C>,
    rowBlocks: RowBlocks<T>?,
    rowKey: (item: T?, index: Int) -> Any,
    rowKeyAt: ((index: Int) -> Any)?,
    onRowMove: ((fromIndex: Int, toIndex: Int) -> Unit)?,
    itemsCount: Int,
    itemAt: (Int) -> T?,
): EffectiveRowSource<T> {
    // rowKeyAt supersedes rowKey everywhere, block anchors included: one identity per table.
    val declaredRowKey: (item: T?, index: Int) -> Any =
        remember(rowKey, rowKeyAt) {
            if (rowKeyAt == null) rowKey else { _, index -> rowKeyAt(index) }
        }
    val blocksState =
        rowBlocks?.let { blocks ->
            remember(blocks, declaredRowKey) { RowBlocksState(blocks, declaredRowKey) }
        }
    // Feed the state the same snapshot this composition renders: block extents are derived here,
    // never declared, so they cannot lag behind an asynchronously filtered list.
    blocksState?.reconcile(itemsCount, itemAt)

    val suppressed = blocksState != null && state.groupBy != null
    val activeBlocks = if (suppressed) null else blocksState
    state.rowBlocksSuppressedByGroupBy = suppressed
    state.rowBlocksNonEmpty = blocksState != null && blocksState.hasBlocks

    return EffectiveRowSource(
        blocks = activeBlocks,
        itemAt =
            remember(activeBlocks, itemAt) {
                if (activeBlocks != null) activeBlocks::itemAt else itemAt
            },
        rowKey =
            remember(activeBlocks, declaredRowKey) {
                if (activeBlocks == null) {
                    declaredRowKey
                } else {
                    { item, viewIndex -> declaredRowKey(item, activeBlocks.upstreamIndexOf(viewIndex)) }
                }
            },
        // Same view-to-upstream translation as `rowKey` above.
        rowKeyAt =
            remember(activeBlocks, rowKeyAt) {
                if (activeBlocks == null || rowKeyAt == null) {
                    rowKeyAt
                } else {
                    { viewIndex -> rowKeyAt(activeBlocks.upstreamIndexOf(viewIndex)) }
                }
            },
        // Gate on blocksState, not activeBlocks: declaring rowBlocks retires onRowMove outright, and
        // the groupBy suppression must not resurrect it — per-row drag appearing under a grouped view
        // would silently swap move semantics. Suppressed blocks mean no row drag at all.
        onRowMove = if (blocksState == null) onRowMove else null,
        suppressedByGroupBy = suppressed,
    )
}

/**
 * Hands [state] the edit-mode callbacks, resolving row indices through the rendered order.
 *
 * The registered wrapper outlives this composition's resolver — [itemAt] is rebuilt whenever the
 * active blocks or the caller's loader change — so it is read through `rememberUpdatedState`
 * instead of re-registering (the same trampoline as the embedded settle path).
 */
@Composable
internal fun <T : Any, C> RegisterEditCallbacks(
    state: TableState<C>,
    itemAt: (Int) -> T?,
    onRowEditStart: ((item: T, rowIndex: Int) -> Unit)?,
    onRowEditComplete: ((rowIndex: Int) -> Boolean)?,
    onCancelEdit: ((rowIndex: Int) -> Unit)?,
) {
    val currentItemAt = rememberUpdatedState(itemAt)
    LaunchedEffect(state, onRowEditStart, onRowEditComplete, onCancelEdit) {
        state.editing.setCallbacks(
            onStart =
                onRowEditStart?.let { callback ->
                    { rowIndex: Int ->
                        // Edit indices are view positions, so resolve through the rendered order.
                        val item = currentItemAt.value(rowIndex)
                        if (item != null) callback(item, rowIndex)
                    }
                },
            onComplete = onRowEditComplete,
            onCancel = onCancelEdit,
        )
    }
}

/**
 * Hands [state] the "row has cells" predicate keyboard selection and editing go by: a row of
 * [fullWidthRows] has none, and neither has a row hidden in a block collapsed to its header, which
 * [TableState.rowHidden] reports on its own. Key handlers ask them outside composition, so they are
 * set once each composition applies, from that composition's [itemAt] (the rendered order). A
 * hoisted [state] can outlive the table, so leaving the composition puts the defaults back and lets
 * go of [itemAt].
 */
@Composable
internal fun <T : Any> KeepRowHasCellsCurrent(
    state: TableState<*>,
    itemAt: (Int) -> T?,
    fullWidthRows: FullWidthRows<T>?,
    blocks: RowBlocksState<T>?,
) {
    SideEffect {
        val hidden: (Int) -> Boolean =
            if (blocks?.config?.collapse == null) {
                { false }
            } else {
                blocks::isCollapsedAt
            }
        state.rowHidden = hidden
        state.rowHasCells =
            if (fullWidthRows == null) {
                { row -> !hidden(row) }
            } else {
                { row -> !hidden(row) && (itemAt(row)?.let { !fullWidthRows.isFullWidth(it) } ?: true) }
            }
    }
    DisposableEffect(state) {
        onDispose {
            state.rowHasCells = { true }
            state.rowHidden = { false }
        }
    }
}

/**
 * Keeps [TableState.topInsetForRow] and [TableState.rowTopOffset] answering from [model], so that
 * scrolling a row into view stops below the pinned headers. Like [KeepRowHasCellsCurrent], a hoisted
 * [state] gets its defaults back when the table leaves the composition.
 */
@Composable
internal fun KeepTopInsetCurrent(
    state: TableState<*>,
    model: StickyRowsModel?,
) {
    SideEffect {
        state.topInsetForRow = model?.let { it::topInsetFor } ?: { _, _ -> 0 }
        state.rowTopOffset = model?.let { it::rowTopOffset } ?: { 0 }
    }
    DisposableEffect(state) {
        onDispose {
            state.topInsetForRow = { _, _ -> 0 }
            state.rowTopOffset = { 0 }
        }
    }
}

/** Says once, to the developer, that pinning is off for as long as row blocks are in use. */
@Composable
private fun WarnStickyRowsWithRowBlocks(misused: Boolean) {
    LaunchedEffect(misused) {
        if (misused) Logger.w { "sticky full-width rows do not pin while rowBlocks are active" }
    }
}

/**
 * The rows model pinned headers are laid out from, or null when nothing pins: an embedded table (it
 * has no viewport), the row-reorder lock, or neither `groupBy` nor [FullWidthRows.sticky]. Full-width
 * rows do not pin while row blocks are active: a lazy item then holds several rows.
 *
 * [peekItemAt] reads a row without loading it; without one [itemAt] does. The grouped column, if it
 * is among [visibleColumns], matters twice: a group boundary closes every heading, and the sticky
 * group header sits above the pinned ones. A pinned copy goes by the key of its row: [rowKeyAt], or
 * [rowKey] of the row as peeked.
 */
@Composable
@Suppress("LongParameterList")
internal fun <T : Any, C, E> rememberStickyRowsModel(
    state: TableState<C>,
    fullWidthRows: FullWidthRows<T>?,
    peekItemAt: ((Int) -> T?)?,
    itemAt: (Int) -> T?,
    itemsCount: Int,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    embedded: Boolean,
    rowBlocks: RowBlocksState<T>?,
    rowKey: (item: T?, index: Int) -> Any,
    rowKeyAt: ((index: Int) -> Any)?,
): StickyRowsModel? {
    val sticky = fullWidthRows?.sticky
    val rowBlocksActive = rowBlocks != null
    WarnStickyRowsWithRowBlocks(misused = sticky != null && rowBlocksActive)
    val mergedHeaderHeight = remember { mutableIntStateOf(0) }
    val chains = remember { OpenHeadingsCache() }
    val copyHeights = remember { mutableStateMapOf<Any, Int>() }
    val pinned = sticky.takeUnless { rowBlocksActive }
    val groupSpec = state.groupBy?.let { groupKey -> visibleColumns.firstOrNull { it.key == groupKey } }
    val off = embedded || state.settings.isInteractionLockByRowReorderEnabled
    if (off || (pinned == null && groupSpec == null)) return null

    val peek = peekItemAt ?: itemAt
    // Not an input of the model: an app may pass a new lambda with every recomposition.
    val keyOf by rememberUpdatedState(rowKeyReader(rowKey, rowKeyAt, peek))
    val density = LocalDensity.current
    val dimensions = state.effectiveDimensions
    val rowHeightPx = with(density) { dimensions.rowHeight.roundToPx() }
    val dividerPx = if (state.settings.showRowDividers) with(density) { dimensions.dividerThickness.roundToPx() } else 0
    return remember(state, fullWidthRows, pinned, peek, itemsCount, groupSpec, rowHeightPx, dividerPx) {
        // Read only for this table's items, which are T, so erasing T is safe.
        @Suppress("UNCHECKED_CAST")
        StickyRowsModel(
            sticky = pinned as StickyFullWidthRows<Any>?,
            fullWidthRows = fullWidthRows as FullWidthRows<Any>?,
            peek = peek,
            itemsCount = itemsCount,
            groupValueOf = groupSpec?.let { spec -> { item -> spec.valueOf(item as T) } },
            groupHeaderPx = if (groupSpec != null) rowHeightPx + dividerPx else 0,
            rowHeightPx = rowHeightPx,
            dividerPx = dividerPx,
            measuredRowHeights = state.rowHeightsPx,
            mergedHeaderHeight = mergedHeaderHeight,
            chains = chains,
            keyOf = { row -> keyOf(row) },
            copyHeights = copyHeights,
        )
    }
}

/** The key of a row by its index, as the list keys it: [rowKeyAt], or [rowKey] of the row as peeked. */
private fun <T : Any> rowKeyReader(
    rowKey: (item: T?, index: Int) -> Any,
    rowKeyAt: ((index: Int) -> Any)?,
    peek: (Int) -> T?,
): (row: Int) -> Any =
    when {
        rowKeyAt != null -> rowKeyAt

        // The default key is the index: no need to read the row for it.
        rowKey === DefaultRowKey -> { row -> row }

        else -> { row -> rowKey(peek(row), row) }
    }

/**
 * Scrolls back to the first row whenever the sort actually changes.
 *
 * A re-ordered list read from wherever the user had scrolled to is disorienting, and the remembered
 * sort is saveable so a configuration change does not read as a change of sort and scroll them away
 * from where they were.
 */
@Composable
internal fun <C> ScrollToTopOnSortChange(
    state: TableState<C>,
    verticalState: LazyListState,
) {
    // The sort the list last scrolled to the top for, kept as a text key: a column may be of any type, and the saved
    // state takes only what an Android Bundle holds.
    var rememberedSortKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.sort) {
        val sortKey = state.sort?.let { "${it.column}|${it.order}" }
        if (sortKey == rememberedSortKey) return@LaunchedEffect
        rememberedSortKey = sortKey
        if (verticalState.canScrollBackward) {
            Logger.d { "state.sort performs scroll to top" }
            verticalState.scrollToItem(0)
        }
    }
}
