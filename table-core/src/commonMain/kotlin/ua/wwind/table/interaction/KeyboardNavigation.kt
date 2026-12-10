package ua.wwind.table.interaction

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import ua.wwind.table.ColumnSpec
import ua.wwind.table.canStartEditAt
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.state.TableState

/** The arrow as if the layout were LTR: in RTL ← means "toward the end" and → "toward the start". */
internal fun Key.logicalArrow(layoutDirection: LayoutDirection): Key =
    when {
        layoutDirection == LayoutDirection.Ltr -> this
        this == Key.DirectionLeft -> Key.DirectionRight
        this == Key.DirectionRight -> Key.DirectionLeft
        else -> this
    }

@Suppress("LongParameterList")
internal fun <T : Any, C> Modifier.tableKeyboardNavigation(
    focusRequester: FocusRequester,
    itemsCount: Int,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    visibleColumns: List<ColumnSpec<T, C, *>>,
    verticalState: LazyListState,
    onRowClick: ((T) -> Unit)?,
    onExitToHeader: (column: C?) -> Unit,
    onOpenColumnMenu: (column: C?) -> Unit,
    layoutDirection: LayoutDirection,
    density: Density,
): Modifier =
    this
        .focusRequester(focusRequester)
        .onFocusChanged { state.isFocused = it.isFocused }
        .focusTarget()
        .onPreviewKeyEvent { event ->
            when {
                // Before the key-down filter: the desktop types characters in an event of its own.
                handleTypedKey(event, itemAt, state, visibleColumns) -> {
                    true
                }

                event.type != KeyEventType.KeyDown -> {
                    false
                }

                // While editing, the edit field owns cursor movement — only end the edit here.
                state.editing.rowIndex != null -> {
                    handleEditingKey(event, state, visibleColumns) {
                        commitAndMoveDown(state, itemsCount, visibleColumns, focusRequester)
                    }
                }

                // Focus is on a control inside a full-width row: a text field, a button, a menu.
                // Preview events reach the table first, so leave the keys to that control.
                state.fullWidthRowFocusOwner != null -> {
                    false
                }

                event.isColumnMenuKey() -> {
                    onOpenColumnMenu(state.selection.selectedCell?.column ?: visibleColumns.firstOrNull()?.key)
                    true
                }

                event.exitsToHeader(state) -> {
                    onExitToHeader(state.selection.selectedCell?.column)
                    true
                }

                else -> {
                    handleCellActionKey(event, itemAt, state, visibleColumns, onRowClick) ||
                        handleNavigationKey(
                            event,
                            itemsCount,
                            state,
                            visibleColumns,
                            verticalState,
                            layoutDirection,
                            density,
                        )
                }
            }
        }.onKeyEvent { event -> state.handleBubbledBodyKey(event, itemsCount, visibleColumns, focusRequester) }

/**
 * Keys the body's content left unhandled, delivered either to the table's own focus target or, from
 * an edit cell, through [LocalBubbledBodyKeyHandler] — the cell's clickable would take them otherwise.
 */
internal val LocalBubbledBodyKeyHandler: ProvidableCompositionLocal<(KeyEvent) -> Boolean> =
    compositionLocalOf { { false } }

/**
 * Handles a key the editor did not use. Plain Enter belongs to the editor first — a line break, a
 * picked option, an IME action — and only when the editor leaves it does it commit the row.
 */
internal fun <C> TableState<C>.handleBubbledBodyKey(
    event: KeyEvent,
    itemsCount: Int,
    visibleColumns: List<ColumnSpec<*, C, *>>,
    focusRequester: FocusRequester,
): Boolean =
    if (event.type == KeyEventType.KeyDown && event.isPlainEnter() && editing.rowIndex != null) {
        commitAndMoveDown(this, itemsCount, visibleColumns, focusRequester)
    } else {
        false
    }

/**
 * A plain ↑ with no selection, or on the first row with cells (no row above it has any), leaves the
 * body for the header.
 */
private fun KeyEvent.exitsToHeader(state: TableState<*>): Boolean {
    if (key != Key.DirectionUp || isCtrlPressed || isMetaPressed) return false
    val row = state.selection.selectedCell?.rowIndex ?: return true
    return (row - 1 downTo 0).none(state.rowHasCells)
}

private fun <C> handleEditingKey(
    event: KeyEvent,
    state: TableState<C>,
    visibleColumns: List<ColumnSpec<*, C, *>>,
    commitAndMoveDown: () -> Boolean,
): Boolean =
    when {
        event.key == Key.Escape -> {
            state.editing.cancel()
            true
        }

        event.key == Key.Tab && event.isShiftPressed -> {
            state.editing.moveToPreviousCell(visibleColumns)
            true
        }

        event.key == Key.Tab -> {
            state.editing.completeCurrentCell(visibleColumns)
            true
        }

        // Ctrl/Cmd+Enter commits from any editor, a multi-line one included.
        event.isEnter() && (event.isCtrlPressed || event.isMetaPressed) -> {
            commitAndMoveDown()
        }

        else -> {
            false
        }
    }

/**
 * Completes the row edit and moves the selection to the next row with cells, keeping the column. A refused
 * completion keeps the row in edit mode and the selection where it is.
 *
 * The edit field that held focus leaves the composition, so the table takes focus back for the
 * keys that follow.
 */
private fun <C> commitAndMoveDown(
    state: TableState<C>,
    itemsCount: Int,
    visibleColumns: List<ColumnSpec<*, C, *>>,
    focusRequester: FocusRequester,
): Boolean {
    val row = state.editing.rowIndex ?: return false
    val column = state.selection.selectedCell?.column ?: state.editing.column
    if (!state.editing.tryComplete()) return true
    val colKeys = visibleColumns.map { it.key }
    state.moveSelectionTo(row + 1, colKeys.indexOf(column).coerceAtLeast(0), itemsCount, colKeys, from = row)
    focusRequester.requestFocus()
    return true
}

/**
 * Keys that act on the selected cell rather than move it: Enter and F2 start editing it, Enter opens
 * a row that cannot be edited there, Space toggles the row's selection. None acts on a full-width row.
 */
private fun <T : Any, C> handleCellActionKey(
    event: KeyEvent,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    visibleColumns: List<ColumnSpec<T, C, *>>,
    onRowClick: ((T) -> Unit)?,
): Boolean {
    if (event.hasModifiers()) return false
    val cell = state.selection.selectedCell ?: return false
    // A selection left by index on a row that has since become full-width: nothing to edit, open or toggle.
    if (!state.rowHasCells(cell.rowIndex)) return false
    return when {
        event.isEnter() || event.key == Key.F2 -> activateCell(event, cell, itemAt, state, visibleColumns, onRowClick)
        event.key == Key.Spacebar -> state.toggleRowSelection(cell.rowIndex)
        else -> false
    }
}

/**
 * A printable character starts editing the selected cell with it, as in a spreadsheet; one typed while
 * that text still waits for its editor joins it. Space is not one: it toggles the row's selection.
 *
 * Only while the table itself holds focus: a focused editor, or a control in embedded content, types
 * its own characters.
 */
private fun <T : Any, C> handleTypedKey(
    event: KeyEvent,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    visibleColumns: List<ColumnSpec<T, C, *>>,
): Boolean {
    if (!state.isFocused) return false
    val text = event.typedText() ?: return false
    if (state.editing.rowIndex != null) return state.editing.typedInput.append(text)
    if (state.fullWidthRowFocusOwner != null) return false
    val cell = state.selection.selectedCell ?: return false
    if (!state.rowHasCells(cell.rowIndex)) return false
    val item = itemAt(cell.rowIndex) ?: return false
    val spec = visibleColumns.firstOrNull { it.key == cell.column } ?: return false
    if (!spec.canStartEditAt(item, cell.rowIndex, state.settings.editingEnabled)) return false
    return state.editing.startWithInput(item, cell.rowIndex, cell.column, text)
}

/** Enter or F2 on [cell]: edit it when it can be edited, otherwise Enter opens the row. */
@Suppress("LongParameterList")
private fun <T : Any, C> activateCell(
    event: KeyEvent,
    cell: TableState.SelectedCell<C>,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    visibleColumns: List<ColumnSpec<T, C, *>>,
    onRowClick: ((T) -> Unit)?,
): Boolean {
    // A row still loading has nothing to edit or open.
    val item = itemAt(cell.rowIndex) ?: return false
    val spec = visibleColumns.firstOrNull { it.key == cell.column }
    return when {
        spec != null && spec.canStartEditAt(item, cell.rowIndex, state.settings.editingEnabled) -> {
            state.editing.start(item, cell.rowIndex, cell.column)
        }

        event.key == Key.F2 || onRowClick == null -> {
            false
        }

        else -> {
            onRowClick(item)
            true
        }
    }
}

/** Space on a row: flips its checkmark in [SelectionMode.Multiple], its selection in [SelectionMode.Single]. */
private fun TableState<*>.toggleRowSelection(row: Int): Boolean =
    when (settings.selectionMode) {
        SelectionMode.None -> {
            false
        }

        SelectionMode.Single -> {
            selection.toggleRow(row)
            true
        }

        SelectionMode.Multiple -> {
            selection.toggleCheck(row)
            true
        }
    }

private fun KeyEvent.isEnter(): Boolean = key == Key.Enter || key == Key.NumPadEnter

private fun KeyEvent.isPlainEnter(): Boolean = isEnter() && !hasModifiers()

private fun KeyEvent.hasModifiers(): Boolean = isCtrlPressed || isMetaPressed || isAltPressed || isShiftPressed

@Suppress("LongParameterList")
private fun <T : Any, C> handleNavigationKey(
    event: KeyEvent,
    itemsCount: Int,
    state: TableState<C>,
    visibleColumns: List<ColumnSpec<T, C, *>>,
    verticalState: LazyListState,
    layoutDirection: LayoutDirection,
    density: Density,
): Boolean {
    val colKeys = visibleColumns.map { it.key }
    val cell = state.selection.selectedCell
    val (targetRow, targetColIndex) =
        navigationTarget(
            event = event,
            itemsCount = itemsCount,
            currentRow = cell?.rowIndex ?: 0,
            currentColIndex = cell?.let { colKeys.indexOf(it.column) }?.takeIf { it >= 0 } ?: 0,
            lastColIndex = colKeys.lastIndex,
            // Ctrl/Cmd turns a step into a jump to the far edge.
            jumpToEdge = event.isCtrlPressed || event.isMetaPressed,
            pagedRow = { forward -> state.pagedRow(verticalState, cell?.rowIndex ?: 0, forward, density) },
            layoutDirection = layoutDirection,
        ) ?: return false
    state.moveSelectionTo(targetRow, targetColIndex, itemsCount, colKeys, from = cell?.rowIndex)
    return true
}

/**
 * The (row, column index) the selection moves to, or null when [event] is not a navigation key.
 *
 * Both coordinates are unclamped — [moveSelectionTo] owns the bounds.
 */
@Suppress("LongParameterList")
private fun navigationTarget(
    event: KeyEvent,
    itemsCount: Int,
    currentRow: Int,
    currentColIndex: Int,
    lastColIndex: Int,
    jumpToEdge: Boolean,
    pagedRow: (forward: Boolean) -> Int,
    layoutDirection: LayoutDirection,
): Pair<Int, Int>? =
    when (event.key.logicalArrow(layoutDirection)) {
        Key.DirectionRight -> currentRow to currentColIndex + 1
        Key.DirectionLeft -> currentRow to currentColIndex - 1
        Key.DirectionDown -> (if (jumpToEdge) itemsCount - 1 else currentRow + 1) to currentColIndex
        Key.DirectionUp -> (if (jumpToEdge) 0 else currentRow - 1) to currentColIndex
        Key.PageDown -> pagedRow(true) to currentColIndex
        Key.PageUp -> pagedRow(false) to currentColIndex
        Key.MoveHome -> if (jumpToEdge) 0 to currentColIndex else currentRow to 0
        Key.MoveEnd -> if (jumpToEdge) itemsCount - 1 to currentColIndex else currentRow to lastColIndex
        else -> null
    }

/** Clamps [colIndex] into range and moves the selection to that column of [row] — see the overload by column. */
@Suppress("LongParameterList")
private fun <C> TableState<C>.moveSelectionTo(
    row: Int,
    colIndex: Int,
    itemsCount: Int,
    colKeys: List<C>,
    from: Int?,
) {
    val targetColIndex = colIndex.coerceIn(0, (colKeys.size - 1).coerceAtLeast(0))
    val targetColKey = colKeys.getOrNull(targetColIndex) ?: return
    moveSelectionTo(row, targetColKey, itemsCount, from)
}

/**
 * Clamps [row] into range and moves both the selected cell and the focused row to [column] of the
 * nearest row with cells ([TableState.rowHasCells]): first in the direction of travel from [from],
 * then the other way. [from] is the row the selection leaves; null (entering from the header, or no
 * cell selected yet) counts as a move down. With no row with cells the selection stays where it was.
 */
internal fun <C> TableState<C>.moveSelectionTo(
    row: Int,
    column: C,
    itemsCount: Int,
    from: Int?,
) {
    val clamped = row.coerceIn(0, itemsCount.coerceAtLeast(1) - 1)
    val targetRow =
        if (itemsCount <= 0) clamped else nearestRowWithCells(clamped, forward = clamped > (from ?: -1), itemsCount)
    if (targetRow == null) return
    selection.selectCell(targetRow, column)
    // If selection is enabled, keep selected row in sync with focused row
    selection.focusRow(targetRow)
}

/** [row] when it has cells, else the nearest row with cells, looked for [forward] first; null when none has. */
private fun TableState<*>.nearestRowWithCells(
    row: Int,
    forward: Boolean,
    itemsCount: Int,
): Int? {
    if (rowHasCells(row)) return row
    val below = (row + 1 until itemsCount).asSequence()
    val above = (row - 1 downTo 0).asSequence()
    return (if (forward) below + above else above + below).firstOrNull(rowHasCells)
}

/**
 * Row to land on after PageDown/PageUp.
 *
 * A page is what the viewport shows below the pinned headers, measured in lazy items, and a lazy
 * item is a *unit* (a single row or a declared group of adjacent rows). So paging happens in units
 * and resolves back to the target unit's first row. The units are taken by height, not counted: one
 * taller than the others, the first row of a group under its inline header for instance, takes more
 * of the page, and none on the way is left without having been in full view.
 *
 * Paging down, the target lands at the bottom, so the units after the current one have to fit under
 * what is pinned over the first of them. Paging up, it lands at the top, under what is pinned over
 * it, and the units down to the current one have to fit below it. A page is at least one unit.
 */
private fun <C> TableState<C>.pagedRow(
    verticalState: LazyListState,
    currentRow: Int,
    forward: Boolean,
    density: Density,
): Int {
    val units = rowUnits
    if (units.unitCount <= 0) return currentRow
    val layoutInfo = verticalState.layoutInfo
    val viewportHeight = layoutInfo.viewportHeightPx()
    val laidOut = layoutInfo.visibleItemsInfo.associate { it.index to it.size }
    val currentUnit = units.unitOf(currentRow)
    val step = if (forward) 1 else -1
    var targetUnit = currentUnit
    var taken = 0
    var fits = true
    while (fits && targetUnit + step in 0 until units.unitCount) {
        val next = targetUnit + step
        taken += laidOut[next] ?: estimatedUnitHeight(next, density)
        fits = taken <= viewportHeight - minTopOf(if (forward) currentUnit + 1 else next, viewportHeight)
        if (fits || targetUnit == currentUnit) targetUnit = next
    }
    return units.rowsOf(targetUnit).first
}

/**
 * The highest the lazy item [unit] may sit without the pinned headers covering its first row. The
 * footer, a lazy item past the last unit, is covered by none.
 */
private fun TableState<*>.minTopOf(
    unit: Int,
    viewportHeight: Int,
): Int {
    if (unit !in 0 until rowUnits.unitCount) return 0
    val row = rowUnits.rowsOf(unit).first
    return topInsetForRow(row, viewportHeight) - rowTopOffset(row)
}
