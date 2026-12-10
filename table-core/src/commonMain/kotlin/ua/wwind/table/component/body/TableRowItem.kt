package ua.wwind.table.component.body

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Color.Companion.Unspecified
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.collections.immutable.ImmutableList
import ua.wwind.table.ColumnSpec
import ua.wwind.table.FullWidthRows
import ua.wwind.table.LocalFullWidthRows
import ua.wwind.table.MeasureCellMinWidth
import ua.wwind.table.TableCellScopeImpl
import ua.wwind.table.TableItemScope
import ua.wwind.table.canStartEditAt
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableCellContext
import ua.wwind.table.config.TableCellStyle
import ua.wwind.table.config.TableCustomization
import ua.wwind.table.config.TableDimensions
import ua.wwind.table.config.TableRowContext
import ua.wwind.table.config.TableRowStyle
import ua.wwind.table.config.TableSettings
import ua.wwind.table.config.currentTableColors
import ua.wwind.table.config.resolveRowSelectedIndicatorColor
import ua.wwind.table.interaction.LocalBubbledBodyKeyHandler
import ua.wwind.table.interaction.forwardContentKeysToTable
import ua.wwind.table.interaction.tableRowInteractions
import ua.wwind.table.physicalLeft
import ua.wwind.table.sign
import ua.wwind.table.state.PinnedColumnState
import ua.wwind.table.state.TableState
import ua.wwind.table.state.calculatePinnedColumnState
import ua.wwind.table.state.hasContentUnder

/**
 * Composition local providing the current edit cell context (row index and column key).
 */
public val LocalEditCellContext: ProvidableCompositionLocal<EditCellContext?> =
    compositionLocalOf { null }

/**
 * Composition local providing a FocusRequester that should be used by edit cells
 * to automatically request focus when transitioning between editable cells.
 */
public val LocalEditCellFocusRequester: ProvidableCompositionLocal<FocusRequester?> =
    compositionLocalOf { null }

@Composable
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
context(rowScope: TableItemScope)
internal fun <T : Any, C, E> TableRowItem(
    item: T?,
    index: Int,
    /** Whether [index] falls inside a row block; supplied by the caller from the same unit snapshot
     *  that produced [index], so it can never disagree with the rendered position. */
    isInRowBlock: Boolean,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    colors: ua.wwind.table.config.TableColors,
    customization: TableCustomization<T, C>,
    tableData: E,
    rowEmbedded: (@Composable (rowIndex: Int, item: T) -> Unit)?,
    placeholderRow: (@Composable () -> Unit)?,
    onRowClick: ((T) -> Unit)?,
    onRowLongClick: ((T) -> Unit)?,
    onContextMenu: ((T, Offset) -> Unit)?,
    requestTableFocus: () -> Unit,
    horizontalState: ScrollState,
) {
    val dimensions = state.effectiveDimensions
    // A placeholder is never asked: the app's predicate takes a loaded item.
    val fullWidthRows = LocalFullWidthRows.current
    val fullWidth = item?.let { loaded -> fullWidthRows?.takeIf { it.isFullWidth(loaded) } }
    // A full-width row cannot be selected, so it never looks selected either.
    val isSelected = fullWidth == null && state.selection.selectedIndex == index
    val isDynamicRowHeight = state.settings.rowHeightMode == RowHeightMode.Dynamic
    val settings = state.settings

    // isInRowBlock is passed in from the caller (RowUnit), derived from the same unit snapshot as
    // [index], so it can never disagree with the rendered position.

    val defaultRowBackgroundColor =
        when {
            isSelected -> colors.rowSelectedContainerColor
            state.settings.stripedRows && (index % 2 != 0) -> colors.stripedRowContainerColor
            else -> colors.rowContainerColor
        }

    val rowStyle: TableRowStyle? =
        item?.let { nonNull ->
            val ctx =
                TableRowContext<T, C>(
                    item = nonNull,
                    index = index,
                    isSelected = isSelected,
                    isStriped = state.settings.stripedRows && (index % 2 != 0),
                    isInRowBlock = isInRowBlock,
                    isDeleted = false,
                )
            customization.resolveRowStyle(ctx)
        }

    val finalRowColor =
        rowStyle?.containerColor?.takeUnless { it == Unspecified } ?: defaultRowBackgroundColor
    val finalRowContentColor =
        rowStyle?.contentColor?.takeUnless { it == Unspecified }
            ?: contentColorFor(finalRowColor)

    val tonalElevation = rowStyle?.elevation?.takeUnless { it == Dp.Unspecified } ?: 0.dp

    val layoutDirection = LocalLayoutDirection.current

    Surface(
        // A full-width row keeps still against the horizontal scroll, like an inline group header. The
        // shift goes on the Surface: it clips to its shape, so shifting the content alone would cut it off.
        // Surface passes a minimum width down, and the prefetcher measures at a fixed table width, so the
        // row lets go of it to keep its own width — the viewport's — and the height that width gives.
        modifier =
            if (fullWidth != null) {
                Modifier
                    .wrapContentWidth(align = Alignment.Start)
                    .graphicsLayer { translationX = layoutDirection.sign(horizontalState.value.toFloat()) }
            } else {
                Modifier
            },
        color = finalRowColor,
        contentColor = finalRowContentColor,
        shape = rowStyle?.shape ?: RectangleShape,
        border = rowStyle?.border,
        tonalElevation = tonalElevation,
    ) {
        val minRowHeight: Dp? =
            if (isDynamicRowHeight) {
                visibleColumns.mapNotNull { it.minRowHeight }.maxOrNull()
            } else {
                null
            }
        val maxRowHeight: Dp? =
            if (isDynamicRowHeight) {
                visibleColumns.mapNotNull { it.maxRowHeight }.minOrNull()
            } else {
                null
            }

        var rowModifier = Modifier.width(state.tableWidth).then(rowStyle?.modifier ?: Modifier)
        if (isDynamicRowHeight) {
            rowModifier = rowModifier.height(IntrinsicSize.Min)
            if (minRowHeight != null || maxRowHeight != null) {
                rowModifier =
                    rowModifier.heightIn(
                        min = minRowHeight ?: Dp.Unspecified,
                        max = maxRowHeight ?: Dp.Unspecified,
                    )
            }
        }

        val indicatorWidth = dimensions.selectionIndicatorWidth
        val indicatorModifier =
            if (isSelected && indicatorWidth > 0.dp) {
                Modifier.selectionIndicator(resolveRowSelectedIndicatorColor(colors), indicatorWidth, horizontalState)
            } else {
                Modifier
            }

        if (item != null && fullWidth != null) {
            FullWidthRow(
                fullWidthRows = fullWidth,
                item = item,
                index = index,
                columnCount = visibleColumns.size,
                state = state,
                minHeight = dimensions.rowHeight,
                horizontalState = horizontalState,
                modifier = rowStyle?.modifier ?: Modifier,
            )
        } else if (item != null) {
            Column {
                Column(modifier = Modifier.width(state.tableWidth).then(indicatorModifier)) {
                    RenderTableRowItem(
                        state = state,
                        index = index,
                        visibleColumns = visibleColumns,
                        dimensions = dimensions,
                        customization = customization,
                        item = item,
                        tableData = tableData,
                        isSelected = isSelected,
                        isInRowBlock = isInRowBlock,
                        settings = settings,
                        finalRowColor = finalRowColor,
                        isDynamicRowHeight = isDynamicRowHeight,
                        onRowClick = onRowClick,
                        onRowLongClick = onRowLongClick,
                        onContextMenu = onContextMenu,
                        requestTableFocus = requestTableFocus,
                        horizontalState = horizontalState,
                        modifier = rowModifier,
                    )
                }
                rowEmbedded?.invoke(index, item)
            }
        } else {
            Row(
                modifier =
                    if (isDynamicRowHeight) {
                        Modifier
                    } else {
                        Modifier.height(dimensions.rowHeight).width(state.tableWidth)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) { placeholderRow?.invoke() }
        }
    }
}

@Composable
context(rowScope: TableItemScope)
private fun <C, T : Any, E> RenderTableRowItem(
    state: TableState<C>,
    index: Int,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    dimensions: TableDimensions,
    customization: TableCustomization<T, C>,
    item: T,
    tableData: E,
    isSelected: Boolean,
    isInRowBlock: Boolean,
    settings: TableSettings,
    finalRowColor: Color,
    isDynamicRowHeight: Boolean,
    onRowClick: ((T) -> Unit)?,
    onRowLongClick: ((T) -> Unit)?,
    onContextMenu: ((T, Offset) -> Unit)?,
    requestTableFocus: () -> Unit,
    horizontalState: ScrollState,
    modifier: Modifier = Modifier,
) {
    // Every cell reports hover and press here, so the state layer spans the row rather than the cell.
    val rowInteractionSource = remember { MutableInteractionSource() }
    val bubbledKeyHandler = LocalBubbledBodyKeyHandler.current
    Row(
        modifier =
            modifier
                .onGloballyPositioned { coordinates ->
                    state.updateRowHeight(index, coordinates.size.height)
                }.indication(rowInteractionSource, ripple(color = currentTableColors().hoverColor))
                .rowSemantics(isSelected),
    ) {
        visibleColumns.forEachIndexed { colIndex, spec ->
            val width = state.columns.resolveWidth(spec.key, spec)
            var cellTopLeft by remember(spec.key, index) { mutableStateOf(Offset.Zero) }
            val cellStyle: TableCellStyle =
                customization.resolveCellStyle(
                    TableCellContext(
                        row =
                            TableRowContext(
                                item = item,
                                index = index,
                                isSelected = isSelected,
                                isStriped =
                                    state.settings.stripedRows &&
                                        (index % 2 != 0),
                                isInRowBlock = isInRowBlock,
                                isDeleted = false,
                            ),
                        column = spec.key,
                    ),
                )

            val isCellSelected =
                state.selection.selectedCell?.let { it.rowIndex == index && it.column == spec.key } ==
                    true

            val pinnedState =
                calculatePinnedColumnState(
                    columnIndex = colIndex,
                    totalVisibleColumns = visibleColumns.size,
                    pinned = state.columns.pinnedCounts,
                    horizontalState = horizontalState,
                    layoutDirection = LocalLayoutDirection.current,
                )

            val appearance =
                pinnedCellAppearance(
                    pinnedState = pinnedState,
                    cellStyle = cellStyle,
                    rowColor = finalRowColor,
                    dimensions = dimensions,
                    showVerticalDividers = state.settings.showVerticalDividers,
                )

            TableCell(
                width = width,
                height = if (isDynamicRowHeight) null else dimensions.rowHeight,
                dividerThickness = appearance.dividerThickness,
                cellStyle = appearance.cellStyle,
                alignment = spec.alignment,
                tabularFigures = spec.tabularFigures,
                isSelected = isCellSelected,
                isTableFocused = state.isFocused,
                showStartDivider = pinnedState.isFirstEndPinned,
                startDividerThickness = dimensions.pinnedColumnDividerThickness,
                showEndDivider = appearance.showEndDivider,
                isPinned = pinnedState.isPinned,
                pinnedEdge = pinnedState.edge,
                hasContentUnderEdge = pinnedState.edge.hasContentUnder(horizontalState),
                modifier =
                    Modifier
                        .cellSemantics(rowIndex = index, columnIndex = colIndex, isSelected = isCellSelected)
                        .zIndex(pinnedState.zIndex)
                        .graphicsLayer { this.translationX = pinnedState.translationX }
                        .onGloballyPositioned { coordinates ->
                            cellTopLeft = coordinates.positionInRoot()
                        }.then(
                            Modifier
                                .tableRowInteractions(
                                    item = item,
                                    interactionSource = rowInteractionSource,
                                    onFocus = {
                                        if (canMoveFocusTo(state, settings, index)) {
                                            requestTableFocus()
                                            state.selection.selectCell(index, spec.key)
                                            state.selection.focusRow(index)
                                        }
                                    },
                                    useSelectAsPrimary =
                                        state.settings.selectionMode !=
                                            SelectionMode.None,
                                    // Select, not toggle: onFocus has already selected the row, and a
                                    // double click delivers this twice.
                                    onSelect = { state.selection.focusRow(index) },
                                    onClick = { clicked ->
                                        onCellClick(state, settings, spec, item, index, clicked, onRowClick)
                                    },
                                    onLongClick = onRowLongClick,
                                    onContextMenu =
                                        onContextMenu?.let { handler ->
                                            { itemCtx, localPos ->
                                                handler(
                                                    itemCtx,
                                                    cellTopLeft + localPos,
                                                )
                                            }
                                        },
                                ).forwardContentKeysToTable(bubbledKeyHandler),
                        ),
            ) {
                // Determine if we should show edit UI for this cell
                val isRowEditing = state.editing.rowIndex == index
                val shouldShowEditUI = isRowEditing && spec.editable && spec.editCell != null

                if (spec.resizable || spec.autoWidth) {
                    Box(Modifier.size(0.dp)) {
                        MeasureCellMinWidth(
                            item = item,
                            tableData = tableData,
                            measureKey = Pair(spec.key, index),
                            onMeasure = { measuredMinWidth ->
                                val adjusted = maxOf(measuredMinWidth, spec.minWidth)
                                state.columns.updateMaxContentWidth(spec.key, adjusted, source = "Row[$index]")
                            },
                            content = spec.cell,
                        )
                    }
                }

                // Render edit UI or normal cell
                if (shouldShowEditUI) {
                    val focusRequester = remember { FocusRequester() }

                    LaunchedEffect(state.editing.column, state.editing.rowIndex) {
                        val isCurrentEditingCell = state.editing.column == spec.key && state.editing.rowIndex == index
                        if (isCurrentEditingCell) {
                            focusRequester.requestFocus()
                            // The editor composed already and took the typed text if it wanted it.
                            state.editing.typedInput.clear()
                        }
                    }

                    CompositionLocalProvider(
                        LocalEditCellContext provides EditCellContext(index, spec.key as Any),
                        LocalEditCellFocusRequester provides focusRequester,
                    ) {
                        spec.editCell.invoke(this, item, tableData) {
                            // onComplete callback - move to next editable cell
                            state.editing.completeCurrentCell(visibleColumns)
                        }
                    }
                } else {
                    val cellScope =
                        remember(rowScope) {
                            TableCellScopeImpl(rowScope)
                        }
                    context(cellScope) {
                        spec.cell(this@TableCell, item, tableData)
                    }
                }
            }
        }
    }
}

/**
 * Draws [item] with the app's full-width content instead of cells: as wide as the viewport, at least
 * [minHeight] tall and growing with the content, which is measured to fill both. No row click,
 * selection or `rowEmbedded`: the content handles its own input. The height is reported like any row's.
 *
 * For screen readers it is one row spanning all [columnCount] columns, so the body's row count and
 * the row positions around it stay right; the content's own nodes sit inside it.
 */
@Composable
@Suppress("LongParameterList")
private fun <T : Any, C> FullWidthRow(
    fullWidthRows: FullWidthRows<Any>,
    item: T,
    index: Int,
    columnCount: Int,
    state: TableState<C>,
    minHeight: Dp,
    horizontalState: ScrollState,
    modifier: Modifier = Modifier,
) {
    // The viewport is 0 until the horizontal scroll has measured once; the table's width stands in
    // for that frame rather than a zero width that would wrap the content into a very tall row.
    val density = LocalDensity.current
    val viewportPx = horizontalState.viewportSize
    val viewportWidth = if (viewportPx > 0) with(density) { viewportPx.toDp() } else state.tableWidth
    val keysOwner = rememberTableKeysOwner(state)
    Box(
        modifier =
            Modifier
                .width(viewportWidth)
                .heightIn(min = minHeight)
                .then(modifier)
                .onGloballyPositioned { coordinates -> state.updateRowHeight(index, coordinates.size.height) }
                .then(keysOwner)
                .semantics {
                    collectionItemInfo =
                        CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = columnCount)
                },
        // The row is the content's to fill: shorter content would leave a strip of the row under what
        // it draws, a hover or focus highlight for one.
        propagateMinConstraints = true,
    ) {
        fullWidthRows.content(index, item)
    }
}

/**
 * A modifier for content with controls of its own: while focus is inside it the table leaves keys
 * to them. A token, not a row index, marks the owner: the index shifts while it holds focus when
 * rows are added or removed above it. Losing focus clears the mark; leaving the composition clears
 * it too, in case no focus event comes with the removal.
 */
@Composable
internal fun <C> rememberTableKeysOwner(state: TableState<C>): Modifier {
    val focusToken = remember { Any() }
    DisposableEffect(state) {
        onDispose { if (state.fullWidthRowFocusOwner === focusToken) state.fullWidthRowFocusOwner = null }
    }
    return Modifier.onFocusChanged { focus ->
        if (focus.hasFocus) {
            state.fullWidthRowFocusOwner = focusToken
        } else if (state.fullWidthRowFocusOwner === focusToken) {
            state.fullWidthRowFocusOwner = null
        }
    }
}

/** Announces the selected row, which is otherwise only a background colour and an indicator. */
private fun Modifier.rowSemantics(isSelected: Boolean): Modifier =
    if (isSelected) semantics { selected = true } else this

/**
 * Gives screen readers the cell's grid position, and its selection, which is otherwise only a border.
 * [columnIndex] counts visible columns, matching the body's column count.
 */
private fun Modifier.cellSemantics(
    rowIndex: Int,
    columnIndex: Int,
    isSelected: Boolean,
): Modifier =
    semantics {
        collectionItemInfo =
            CollectionItemInfo(rowIndex = rowIndex, rowSpan = 1, columnIndex = columnIndex, columnSpan = 1)
        if (isSelected) selected = true
    }

/**
 * Whether focus may move to a cell of row [index].
 *
 * An edit in flight on ANOTHER row has to be completed first, and completing it can fail: an invalid
 * row stays in edit mode rather than losing what the user typed to a stray click elsewhere.
 */
private fun <C> canMoveFocusTo(
    state: TableState<C>,
    settings: TableSettings,
    index: Int,
): Boolean =
    !settings.editingEnabled ||
        state.editing.rowIndex == null ||
        state.editing.rowIndex == index ||
        state.editing.tryComplete()

/**
 * Decides what a click on a cell does: start editing it, or fall through to the row's own action.
 *
 * Editing wins only when [canStartEditAt] allows it, and a refusal is a plain row click rather than
 * nothing at all. Enter on the selected cell makes the same choice.
 */
@Suppress("LongParameterList")
private fun <T : Any, C, E> onCellClick(
    state: TableState<C>,
    settings: TableSettings,
    spec: ColumnSpec<T, C, E>,
    item: T,
    index: Int,
    clicked: T,
    onRowClick: ((T) -> Unit)?,
) {
    if (!canMoveFocusTo(state, settings, index)) return
    if (spec.canStartEditAt(item, index, settings.editingEnabled)) {
        state.editing.start(item, index, spec.key)
    } else {
        onRowClick?.invoke(clicked)
    }
}

/**
 * Draws the selection bar over the cells at the viewport's start edge (left in LTR, right in RTL): the
 * row spans the whole scrollable width, so the bar follows the horizontal scroll offset, read at draw
 * time only.
 */
private fun Modifier.selectionIndicator(
    color: Color,
    width: Dp,
    horizontalState: ScrollState,
): Modifier =
    drawWithContent {
        drawContent()
        val barWidth = width.toPx()
        val left = selectionIndicatorLeft(layoutDirection, horizontalState.value.toFloat(), barWidth, size.width)
        drawRect(
            color = color,
            topLeft = Offset(left, 0f),
            size = Size(barWidth, size.height),
        )
    }

/** Physical left of the selection bar, which sits at the start edge of the visible part of a [rowWidth] row. */
internal fun selectionIndicatorLeft(
    layoutDirection: LayoutDirection,
    scroll: Float,
    barWidth: Float,
    rowWidth: Float,
): Float = layoutDirection.physicalLeft(scroll, barWidth, rowWidth)

/** How a cell renders, given where it sits relative to the pinned run. */
private class PinnedCellAppearance(
    val cellStyle: TableCellStyle,
    val dividerThickness: Dp,
    val showEndDivider: Boolean,
)

/**
 * Resolves a cell's background and dividers against its pinned position.
 *
 * A pinned cell scrolls over its neighbours, so it must be opaque — it falls back to the row colour
 * whenever the style leaves the background unspecified. The divider between the pinned run and the
 * rest is thicker than an ordinary one and is drawn even when vertical dividers are off, since it is
 * the only thing marking the seam; the last cell before a right-pinned run leaves it to that run.
 */
private fun pinnedCellAppearance(
    pinnedState: PinnedColumnState,
    cellStyle: TableCellStyle,
    rowColor: Color,
    dimensions: TableDimensions,
    showVerticalDividers: Boolean,
): PinnedCellAppearance =
    PinnedCellAppearance(
        cellStyle =
            if (pinnedState.isPinned) {
                cellStyle.copy(
                    background = cellStyle.background.takeUnless { it == Unspecified } ?: rowColor,
                )
            } else {
                cellStyle
            },
        dividerThickness =
            if (pinnedState.isLastStartPinned) {
                dimensions.pinnedColumnDividerThickness
            } else {
                dimensions.dividerThickness
            },
        showEndDivider =
            !pinnedState.isLastBeforeEndPinned &&
                (showVerticalDividers || pinnedState.isLastStartPinned),
    )
