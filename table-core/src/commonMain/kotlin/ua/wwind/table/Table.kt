package ua.wwind.table

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import co.touchlab.kermit.Logger
import kotlinx.collections.immutable.ImmutableList
import ua.wwind.table.component.ActiveFiltersHeader
import ua.wwind.table.component.ColumnMenuBuilder
import ua.wwind.table.component.ColumnMenuDefaults
import ua.wwind.table.component.ContextMenuHost
import ua.wwind.table.component.LocalColumnMenuBuilder
import ua.wwind.table.component.TableHeader
import ua.wwind.table.component.TableHeaderDefaults
import ua.wwind.table.component.TableHeaderIcons
import ua.wwind.table.component.body.GroupStickyOverlay
import ua.wwind.table.component.body.StickyFullWidthOverlay
import ua.wwind.table.component.body.StickyRowsModel
import ua.wwind.table.component.body.TableBody
import ua.wwind.table.component.body.TableBodyEmbedded
import ua.wwind.table.component.erased
import ua.wwind.table.component.footer.TableFooter
import ua.wwind.table.config.DefaultTableCustomization
import ua.wwind.table.config.LocalTableColors
import ua.wwind.table.config.LocalTableTypography
import ua.wwind.table.config.TableColors
import ua.wwind.table.config.TableCustomization
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableTypography
import ua.wwind.table.config.isInteractionLockByRowReorderEnabled
import ua.wwind.table.config.mergedOver
import ua.wwind.table.config.resolve
import ua.wwind.table.config.scaledForFont
import ua.wwind.table.interaction.ApplyAutoWidthEffect
import ua.wwind.table.interaction.ApplyAutoWidthEmbeddedEffect
import ua.wwind.table.interaction.ContextMenuState
import ua.wwind.table.interaction.EnsureSelectedCellVisibleEffect
import ua.wwind.table.interaction.LocalBubbledBodyKeyHandler
import ua.wwind.table.interaction.draggableTable
import ua.wwind.table.interaction.enterBodyFromHeader
import ua.wwind.table.interaction.focusHeaderFromBody
import ua.wwind.table.interaction.handleBubbledBodyKey
import ua.wwind.table.interaction.openColumnMenuFromBody
import ua.wwind.table.interaction.tableKeyboardNavigation
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isMobile
import ua.wwind.table.state.LocalTableState
import ua.wwind.table.state.RowBlocksState
import ua.wwind.table.state.RowUnitIndex
import ua.wwind.table.state.SortState
import ua.wwind.table.state.TableState
import ua.wwind.table.state.buildRowUnitIndex
import ua.wwind.table.state.mapNotNullToImmutable
import ua.wwind.table.strings.DefaultStrings
import ua.wwind.table.strings.LocalStringProvider
import ua.wwind.table.strings.StringProvider
import kotlin.math.roundToInt

/**
 * Shared default for `rowKey` across every table entry point, so a block table can recognize it:
 * [RowBlockMove] anchors are row keys, and a positional key cannot survive the move it describes.
 */
internal val DefaultRowKey: (Any?, Int) -> Any = { _, index -> index }

/**
 * Composable editable data table that renders a header and a virtualized list of rows.
 *
 * - Columns are described by [columns] (`ColumnSpec`).
 * - Data is provided via [itemsCount] and [itemAt] loader.
 * - Sorting, filters, ordering and selection are controlled by [state].
 *
 * Generic parameters:
 * - [T] actual row item type.
 * - [C] column key type.
 * - [E] table data type - shared state accessible in headers, footers, and edit cells.
 *
 * @param itemsCount total number of rows to display
 * @param itemAt loader that returns an item for the given index; may return null while loading
 * @param state mutable table state (sorting, filters, order, selection)
 * @param columns list of visible/available column specifications
 * @param tableData current table data instance - accessible in headers, footers, and edit cells
 * @param modifier layout modifier for the whole table
 * @param placeholderRow optional row content shown when an item is null
 * @param emptyContent body content shown while [itemsCount] is 0; header, fast filters and footer
 * stay visible. Its [TableEmptyScope] tells whether filters are active and can clear them. Pass `{}`
 * for a blank body — also while data is still loading, which an empty count cannot tell apart.
 * @param bodyOverlay content drawn over the visible rows area — below the header, above a pinned
 * footer — that stays in place while the rows scroll in either direction. Align children through
 * [BoxScope]. The box itself takes no input, so rows under its empty parts stay clickable. Content
 * aligned to the bottom draws over the last rows, or an unpinned footer scrolled into view.
 * @param rowKey stable key for rows; defaults to index
 * @param onRowClick row primary action handler
 * @param onRowLongClick optional long-press handler
 * @param contextMenu optional context menu host, invoked with item and absolute position
 * @param customization styling hooks for rows and cells
 * @param colors container/content colors
 * @param typography text styles of the header, body, footer and group rows
 * @param strings string provider for UI text
 * @param filterChips how the chips of the active filters row are drawn
 * @param verticalState list scroll state
 * @param horizontalState horizontal scroll state of the whole table
 * @param icons header icons used for sort and filter affordances
 * @param columnMenu shapes the column header menu; receives the default sections per column
 * @param shape surface shape of the table
 * @param border outer border stroke; `null` uses theme default, [TableDefaults.NoBorder] disables border
 * @param fullWidthRows items drawn across the viewport with their own content instead of cells;
 * hold the instance in `remember` — see [FullWidthRows]
 * @param embedded When `true`, the table renders at its full intrinsic height with no internal
 * vertical scrolling — every row is laid out at once. Use this when embedding the table inside an
 * already-scrollable container (e.g. a row of another table). When `false` (default), the table
 * occupies a bounded area and scrolls its rows internally.
 * @param peekItemAt the row at an index if it is already loaded, without asking the source to load
 * it. The table reads rows outside the viewport through it, to find the pinned headings of
 * [FullWidthRows.sticky]; null means [itemAt], which suits a list held in memory
 * @param bottomContentPadding room below the last row that scrolls with the rows, for content laid
 * over the bottom of the table, such as a floating action bar: the bar covers rows while they scroll,
 * and the last row clears it at the end of the list. Keyboard navigation keeps the focused row above
 * it. Ignored when [embedded]
 */
@Suppress("LongParameterList")
@Composable
public fun <T : Any, C, E> EditableTable(
    itemsCount: Int,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    columns: ImmutableList<ColumnSpec<T, C, E>>,
    tableData: E,
    modifier: Modifier = Modifier,
    placeholderRow: (@Composable () -> Unit)? = null,
    emptyContent: @Composable TableEmptyScope.() -> Unit = TableDefaults.EmptyContent,
    bodyOverlay: @Composable BoxScope.() -> Unit = {},
    rowKey: (item: T?, index: Int) -> Any = DefaultRowKey,
    /**
     * Row key by index, superseding [rowKey] wherever a key is needed; it must answer the same key.
     *
     * Pass it when resolving a row has a side effect: a lazy list asks for keys over ~130 rows from
     * the top of the list, and a paged source reads every one of those as a viewport position.
     */
    rowKeyAt: ((index: Int) -> Any)? = null,
    onRowClick: ((T) -> Unit)? = null,
    onRowLongClick: ((T) -> Unit)? = null,
    onRowMove: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    /**
     * Row blocks declared by identity: adjacent rows with equal [RowBlocks.blockOf] ids render and
     * drag as one unit. Supersedes [onRowMove], which is never invoked while blocks are declared.
     * Requires a stable [rowKey]; hold the instance in `remember` — see [RowBlocks].
     */
    rowBlocks: RowBlocks<T>? = null,
    contextMenu: (@Composable (item: T, pos: Offset, dismiss: () -> Unit) -> Unit)? = null,
    customization: TableCustomization<T, C> = DefaultTableCustomization(),
    colors: TableColors = TableDefaults.colors(),
    typography: TableTypography = TableDefaults.typography(),
    strings: StringProvider = DefaultStrings,
    filterChips: TableFilterChipStyle<C> = TableFilterChipDefaults.style(),
    verticalState: LazyListState = rememberLazyListState(),
    horizontalState: ScrollState = rememberScrollState(),
    icons: TableHeaderIcons = TableHeaderDefaults.icons(),
    columnMenu: ColumnMenuBuilder<C> = ColumnMenuDefaults.builder(),
    shape: Shape = MaterialTheme.shapes.extraSmall,
    border: BorderStroke? = null,
    rowEmbedded: (@Composable (rowIndex: Int, item: T) -> Unit)? = null,
    fullWidthRows: FullWidthRows<T>? = null,
    embedded: Boolean = false,
    peekItemAt: ((index: Int) -> T?)? = null,
    bottomContentPadding: Dp = 0.dp,
    /** Callback when row editing starts. Receives non-null item and row index. */
    onRowEditStart: ((item: T, rowIndex: Int) -> Unit)? = null,
    /**
     * Callback to validate row edit completion. Returns true to allow exit, false to stay in
     * edit mode.
     */
    onRowEditComplete: ((rowIndex: Int) -> Boolean)? = null,
    /** Callback when editing is cancelled */
    onEditCancel: ((rowIndex: Int) -> Unit)? = null,
) {
    val density = LocalDensity.current
    // Each band renders its style merged over the ambient one, so a weight-only style still has a size.
    val ambientTextStyle = LocalTextStyle.current
    val dimensions =
        remember(state.dimensions, typography, ambientTextStyle, density.density, density.fontScale) {
            state.dimensions.scaledForFont(typography.mergedOver(ambientTextStyle), density)
        }
    state.effectiveDimensions = dimensions
    val resolvedColors = colors.resolve()
    val visibleColumns by remember(columns, state.columns.order) {
        derivedStateOf {
            state.columns.order.mapNotNullToImmutable { key ->
                columns.find { it.key == key && it.isShownIn(state) }
            }
        }
    }

    state.visibleColumns = visibleColumns
    state.columns.specVisibleKeys = remember(columns) { columns.filter { it.visible }.mapTo(HashSet()) { it.key } }

    val source = rememberEffectiveRowSource(state, rowBlocks, rowKey, rowKeyAt, onRowMove, itemsCount, itemAt)
    val activeBlocks = source.blocks
    val effectiveOnRowMove = source.onRowMove
    val effectiveItemAt = source.itemAt
    val effectiveRowKey = source.rowKey
    val effectiveRowKeyAt = source.rowKeyAt
    WarnRowBlocksMisuse(rowBlocks, rowKey, rowKeyAt, source.suppressedByGroupBy)

    val rowUnits = activeBlocks?.units ?: remember(itemsCount) { buildRowUnitIndex(itemsCount, null) }
    state.rowUnits = rowUnits

    // An embedded table has no bounded area to pin a footer against, so it always scrolls with the
    // rows instead. Read once — the header and the body both need the same answer.
    val showPinnedFooter = !embedded && state.settings.footerPinned && state.settings.showFooter

    var contextMenuState by remember { mutableStateOf(ContextMenuState<T>()) }
    val currentFilterChips by rememberUpdatedState(filterChips)
    val emptyScope = remember(state) { TableStateEmptyScope(state) { currentFilterChips } }
    val emptyBody: @Composable () -> Unit = { emptyScope.emptyContent() }
    // Where the rows start inside the surface, for the empty state overlay.
    var scrollAreaTopPx by remember { mutableIntStateOf(0) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val tableFocusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    val blockParentScrollConnection = rememberBlockParentScrollConnection()
    val nestedScrollDispatcher = remember { NestedScrollDispatcher() }

    // Cached heights are pixels for one dataset size, density and font scale.
    LaunchedEffect(itemsCount, density.density, density.fontScale, dimensions) { state.rowHeightsPx.clear() }
    ScrollToTopOnSortChange(state, verticalState)

    RegisterEditCallbacks(state, effectiveItemAt, onRowEditStart, onRowEditComplete, onEditCancel)

    // Read only for this table's items, which are T, so erasing T is safe.
    @Suppress("UNCHECKED_CAST")
    val erasedFullWidthRows = fullWidthRows as FullWidthRows<Any>?
    KeepRowHasCellsCurrent(state, effectiveItemAt, fullWidthRows, activeBlocks)
    val stickyRows =
        rememberStickyRowsModel(
            state = state,
            fullWidthRows = fullWidthRows,
            peekItemAt = peekItemAt,
            itemAt = effectiveItemAt,
            itemsCount = itemsCount,
            visibleColumns = visibleColumns,
            embedded = embedded,
            rowBlocks = activeBlocks,
            rowKey = effectiveRowKey,
            rowKeyAt = effectiveRowKeyAt,
        )
    KeepTopInsetCurrent(state, stickyRows)

    CompositionLocalProvider(
        LocalTableState provides state,
        LocalStringProvider provides strings,
        LocalColumnMenuBuilder provides columnMenu.erased(),
        LocalTableTypography provides typography,
        LocalTableColors provides resolvedColors,
        LocalFullWidthRows provides erasedFullWidthRows,
    ) {
        EnsureSelectedCellVisibleEffect(
            visibleColumns = visibleColumns,
            verticalState = verticalState,
            horizontalState = horizontalState,
        )

        val enableScrolling = remember { !getPlatform().isMobile() && !embedded }
        val resolvedBorder = resolveBorderStroke(border, dimensions.dividerThickness, resolvedColors.borderColor)

        Surface(shape = shape, border = resolvedBorder, modifier = modifier) {
            val innerModifier =
                Modifier
                    .tableInteractionModifiers(
                        embedded = embedded,
                        horizontalState = horizontalState,
                        verticalState = verticalState,
                        blockParentScrollConnection = blockParentScrollConnection,
                        nestedScrollDispatcher = nestedScrollDispatcher,
                        enableScrolling = enableScrolling,
                        enableDragToScroll = state.settings.enableDragToScroll,
                        coroutineScope = coroutineScope,
                    ).clipToBounds()

            val pinnedFooterHeight =
                if (showPinnedFooter) {
                    dimensions.footerHeight + (
                        if (state.settings.showRowDividers) dimensions.dividerThickness else 0.dp
                    )
                } else {
                    0.dp
                }

            val onContextMenuHandler: ((item: T, pos: Offset) -> Unit)? =
                contextMenu?.let {
                    { item: T, pos: Offset ->
                        contextMenuState = contextMenuState.copy(visible = true, position = pos, item = item)
                    }
                }

            Box(propagateMinConstraints = true) {
                Column {
                    if (state.settings.showActiveFiltersHeader) {
                        ActiveFiltersHeader(
                            columns = columns,
                            state = state,
                            tableData = tableData,
                            strings = strings,
                            filterChips = filterChips,
                            modifier = activeFiltersModifier(embedded, state.tableWidth),
                        )
                    }

                    val scrollAreaPlacement =
                        Modifier.onPlaced { scrollAreaTopPx = it.positionInParent().y.roundToInt() }
                    Box(modifier = scrollAreaModifier(embedded, scrollAreaPlacement.then(innerModifier))) {
                        Column {
                            Box(Modifier.onSizeChanged { headerHeightPx = it.height }) {
                                TableHeader(
                                    columns = columns,
                                    state = state,
                                    tableData = tableData,
                                    headerColor = resolvedColors.headerContainerColor,
                                    headerContentColor = resolvedColors.headerContentColor,
                                    rowContainerColor = resolvedColors.rowContainerColor,
                                    dimensions = dimensions,
                                    strings = strings,
                                    icons = icons,
                                    horizontalState = horizontalState,
                                    onEnterBody = { state.enterBodyFromHeader(itemsCount, tableFocusRequester) },
                                )
                            }

                            val bodyContent: @Composable () -> Unit = {
                                ProvideTextStyle(typography.body) {
                                    TableBodySection(
                                        embedded = embedded,
                                        itemsCount = itemsCount,
                                        itemAt = effectiveItemAt,
                                        rowKey = effectiveRowKey,
                                        rowKeyAt = effectiveRowKeyAt,
                                        visibleColumns = visibleColumns,
                                        state = state,
                                        colors = resolvedColors,
                                        customization = customization,
                                        tableData = tableData,
                                        rowEmbedded = rowEmbedded,
                                        placeholderRow = placeholderRow,
                                        emptyContent = emptyBody,
                                        onRowClick = onRowClick,
                                        onRowLongClick = onRowLongClick,
                                        onRowMove = effectiveOnRowMove,
                                        blocks = activeBlocks,
                                        onContextMenu = onContextMenuHandler,
                                        rowUnits = rowUnits,
                                        verticalState = verticalState,
                                        horizontalState = horizontalState,
                                        requestTableFocus = { tableFocusRequester.requestFocus() },
                                        enableScrolling = enableScrolling,
                                        pinnedFooterHeight = pinnedFooterHeight,
                                        bottomContentPadding = bottomContentPadding,
                                        stickyRows = stickyRows,
                                    )
                                }
                            }

                            // SelectionContainer is disabled while a row is in edit mode to avoid
                            // cross-hierarchy text selection issues with popup-based editors on Desktop.
                            Box(
                                Modifier.tableKeyboardNavigation(
                                    focusRequester = tableFocusRequester,
                                    itemsCount = itemsCount,
                                    itemAt = effectiveItemAt,
                                    state = state,
                                    visibleColumns = visibleColumns,
                                    verticalState = verticalState,
                                    onRowClick = onRowClick,
                                    onExitToHeader = state::focusHeaderFromBody,
                                    onOpenColumnMenu = state::openColumnMenuFromBody,
                                    layoutDirection = LocalLayoutDirection.current,
                                    density = density,
                                ),
                            ) {
                                val bubbledKeyHandler =
                                    remember(state, itemsCount, visibleColumns) {
                                        { event: KeyEvent ->
                                            state.handleBubbledBodyKey(
                                                event,
                                                itemsCount,
                                                visibleColumns,
                                                tableFocusRequester,
                                            )
                                        }
                                    }
                                CompositionLocalProvider(LocalBubbledBodyKeyHandler provides bubbledKeyHandler) {
                                    if (state.settings.enableTextSelection && state.editing.rowIndex == null) {
                                        SelectionContainer { bodyContent() }
                                    } else {
                                        bodyContent()
                                    }
                                }
                            }
                        }

                        if (showPinnedFooter) {
                            PinnedFooterOverlay(
                                state = state,
                                visibleColumns = visibleColumns,
                                columns = columns,
                                tableData = tableData,
                                colors = resolvedColors,
                                horizontalState = horizontalState,
                                modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                    }
                }

                BodyOverlay(
                    embedded = embedded,
                    itemsCount = itemsCount,
                    headerBottomPx = scrollAreaTopPx + headerHeightPx,
                    state = state,
                    showPinnedFooter = showPinnedFooter,
                    emptyContent = emptyBody,
                    overlay = bodyOverlay,
                )
            }
        }

        ContextMenuHost(
            contextMenuState = contextMenuState,
            contextMenu = contextMenu,
            onDismiss = { contextMenuState = contextMenuState.copy(visible = false) },
        )

        if (embedded) {
            ApplyAutoWidthEmbeddedEffect(visibleColumns, itemsCount, state)
        } else {
            ApplyAutoWidthEffect(visibleColumns, itemsCount, verticalState, state)
        }
    }
}

/**
 * Composable read-only data table that renders a header and a virtualized list of rows.
 *
 * This is a convenience wrapper around [EditableTable] for tables without editing support.
 *
 * - Columns are described by [columns] (`ColumnSpec`).
 * - Data is provided via [itemsCount] and [itemAt] loader.
 * - Sorting, filters, ordering and selection are controlled by [state].
 *
 * Generic parameters:
 * - [T] actual row item type.
 * - [C] column key type.
 *
 * @param itemsCount total number of rows to display
 * @param itemAt loader that returns an item for the given index; may return null while loading
 * @param state mutable table state (sorting, filters, order, selection)
 * @param columns list of visible/available column specifications
 * @param modifier layout modifier for the whole table
 * @param placeholderRow optional row content shown when an item is null
 * @param emptyContent body content shown while [itemsCount] is 0; header, fast filters and footer
 * stay visible. Its [TableEmptyScope] tells whether filters are active and can clear them. Pass `{}`
 * for a blank body — also while data is still loading, which an empty count cannot tell apart.
 * @param bodyOverlay content drawn over the visible rows area — below the header, above a pinned
 * footer — that stays in place while the rows scroll in either direction. Align children through
 * [BoxScope]. The box itself takes no input, so rows under its empty parts stay clickable. Content
 * aligned to the bottom draws over the last rows, or an unpinned footer scrolled into view.
 * @param rowKey stable key for rows; defaults to index
 * @param onRowClick row primary action handler
 * @param onRowLongClick optional long-press handler
 * @param contextMenu optional context menu host, invoked with item and absolute position
 * @param customization styling hooks for rows and cells
 * @param colors container/content colors
 * @param typography text styles of the header, body, footer and group rows
 * @param strings string provider for UI text
 * @param filterChips how the chips of the active filters row are drawn
 * @param verticalState list scroll state
 * @param horizontalState horizontal scroll state of the whole table
 * @param icons header icons used for sort and filter affordances
 * @param columnMenu shapes the column header menu; receives the default sections per column
 * @param shape surface shape of the table
 * @param border outer border stroke; `null` uses theme default, [TableDefaults.NoBorder] disables border
 * @param fullWidthRows items drawn across the viewport with their own content instead of cells;
 * hold the instance in `remember` — see [FullWidthRows]
 * @param embedded When `true`, the table renders at its full intrinsic height with no internal
 * vertical scrolling — every row is laid out at once. Use this when embedding the table inside an
 * already-scrollable container (e.g. a row of another table). When `false` (default), the table
 * occupies a bounded area and scrolls its rows internally.
 * @param peekItemAt the row at an index if it is already loaded, without asking the source to load
 * it. The table reads rows outside the viewport through it, to find the pinned headings of
 * [FullWidthRows.sticky]; null means [itemAt], which suits a list held in memory
 * @param bottomContentPadding room below the last row that scrolls with the rows, for content laid
 * over the bottom of the table, such as a floating action bar: the bar covers rows while they scroll,
 * and the last row clears it at the end of the list. Keyboard navigation keeps the focused row above
 * it. Ignored when [embedded]
 */
@Suppress("LongParameterList")
@Composable
public fun <T : Any, C> Table(
    itemsCount: Int,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    columns: ImmutableList<ColumnSpec<T, C, Unit>>,
    modifier: Modifier = Modifier,
    placeholderRow: (@Composable () -> Unit)? = null,
    emptyContent: @Composable TableEmptyScope.() -> Unit = TableDefaults.EmptyContent,
    bodyOverlay: @Composable BoxScope.() -> Unit = {},
    rowKey: (item: T?, index: Int) -> Any = DefaultRowKey,
    /**
     * Row key by index, superseding [rowKey] wherever a key is needed; it must answer the same key.
     *
     * Pass it when resolving a row has a side effect: a lazy list asks for keys over ~130 rows from
     * the top of the list, and a paged source reads every one of those as a viewport position.
     */
    rowKeyAt: ((index: Int) -> Any)? = null,
    onRowClick: ((T) -> Unit)? = null,
    onRowLongClick: ((T) -> Unit)? = null,
    onRowMove: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    /**
     * Row blocks declared by identity: adjacent rows with equal [RowBlocks.blockOf] ids render and
     * drag as one unit. Supersedes [onRowMove], which is never invoked while blocks are declared.
     * Requires a stable [rowKey]; hold the instance in `remember` — see [RowBlocks].
     */
    rowBlocks: RowBlocks<T>? = null,
    contextMenu: (@Composable (item: T, pos: Offset, dismiss: () -> Unit) -> Unit)? = null,
    customization: TableCustomization<T, C> = DefaultTableCustomization(),
    colors: TableColors = TableDefaults.colors(),
    typography: TableTypography = TableDefaults.typography(),
    strings: StringProvider = DefaultStrings,
    filterChips: TableFilterChipStyle<C> = TableFilterChipDefaults.style(),
    verticalState: LazyListState = rememberLazyListState(),
    horizontalState: ScrollState = rememberScrollState(),
    icons: TableHeaderIcons = TableHeaderDefaults.icons(),
    columnMenu: ColumnMenuBuilder<C> = ColumnMenuDefaults.builder(),
    shape: Shape = MaterialTheme.shapes.extraSmall,
    border: BorderStroke? = null,
    rowEmbedded: (@Composable (rowIndex: Int, item: T) -> Unit)? = null,
    fullWidthRows: FullWidthRows<T>? = null,
    embedded: Boolean = false,
    peekItemAt: ((index: Int) -> T?)? = null,
    bottomContentPadding: Dp = 0.dp,
) {
    EditableTable(
        itemsCount = itemsCount,
        itemAt = itemAt,
        state = state,
        columns = columns,
        tableData = Unit,
        modifier = modifier,
        placeholderRow = placeholderRow,
        emptyContent = emptyContent,
        bodyOverlay = bodyOverlay,
        rowKey = rowKey,
        rowKeyAt = rowKeyAt,
        onRowClick = onRowClick,
        onRowLongClick = onRowLongClick,
        onRowMove = onRowMove,
        rowBlocks = rowBlocks,
        contextMenu = contextMenu,
        customization = customization,
        colors = colors,
        typography = typography,
        strings = strings,
        filterChips = filterChips,
        verticalState = verticalState,
        horizontalState = horizontalState,
        icons = icons,
        columnMenu = columnMenu,
        shape = shape,
        border = border,
        rowEmbedded = rowEmbedded,
        fullWidthRows = fullWidthRows,
        embedded = embedded,
        peekItemAt = peekItemAt,
        bottomContentPadding = bottomContentPadding,
        onRowEditStart = null,
        onRowEditComplete = null,
        onEditCancel = null,
    )
}

/**
 * Composable data table with custom table data state.
 *
 * This overload allows passing custom table data that will be accessible in headers, footers, and edit cells.
 *
 * - Columns are described by [columns] (`ColumnSpec`).
 * - Data is provided via [itemsCount] and [itemAt] loader.
 * - Sorting, filters, ordering and selection are controlled by [state].
 *
 * Generic parameters:
 * - [T] actual row item type.
 * - [C] column key type.
 * - [E] table data type - shared state accessible in headers, footers, and edit cells.
 *
 * @param itemsCount total number of rows to display
 * @param itemAt loader that returns an item for the given index; may return null while loading
 * @param state mutable table state (sorting, filters, order, selection)
 * @param columns list of visible/available column specifications
 * @param tableData current table data instance - accessible in headers, footers, and edit cells
 * @param modifier layout modifier for the whole table
 * @param placeholderRow optional row content shown when an item is null
 * @param emptyContent body content shown while [itemsCount] is 0; header, fast filters and footer
 * stay visible. Its [TableEmptyScope] tells whether filters are active and can clear them. Pass `{}`
 * for a blank body — also while data is still loading, which an empty count cannot tell apart.
 * @param bodyOverlay content drawn over the visible rows area — below the header, above a pinned
 * footer — that stays in place while the rows scroll in either direction. Align children through
 * [BoxScope]. The box itself takes no input, so rows under its empty parts stay clickable. Content
 * aligned to the bottom draws over the last rows, or an unpinned footer scrolled into view.
 * @param rowKey stable key for rows; defaults to index
 * @param onRowClick row primary action handler
 * @param onRowLongClick optional long-press handler
 * @param contextMenu optional context menu host, invoked with item and absolute position
 * @param customization styling hooks for rows and cells
 * @param colors container/content colors
 * @param typography text styles of the header, body, footer and group rows
 * @param strings string provider for UI text
 * @param filterChips how the chips of the active filters row are drawn
 * @param verticalState list scroll state
 * @param horizontalState horizontal scroll state of the whole table
 * @param icons header icons used for sort and filter affordances
 * @param columnMenu shapes the column header menu; receives the default sections per column
 * @param shape surface shape of the table
 * @param border outer border stroke; `null` uses theme default, [TableDefaults.NoBorder] disables border
 * @param fullWidthRows items drawn across the viewport with their own content instead of cells;
 * hold the instance in `remember` — see [FullWidthRows]
 * @param embedded When `true`, the table renders at its full intrinsic height with no internal
 * vertical scrolling — every row is laid out at once. Use this when embedding the table inside an
 * already-scrollable container (e.g. a row of another table). When `false` (default), the table
 * occupies a bounded area and scrolls its rows internally.
 * @param peekItemAt the row at an index if it is already loaded, without asking the source to load
 * it. The table reads rows outside the viewport through it, to find the pinned headings of
 * [FullWidthRows.sticky]; null means [itemAt], which suits a list held in memory
 * @param bottomContentPadding room below the last row that scrolls with the rows, for content laid
 * over the bottom of the table, such as a floating action bar: the bar covers rows while they scroll,
 * and the last row clears it at the end of the list. Keyboard navigation keeps the focused row above
 * it. Ignored when [embedded]
 */
@Suppress("LongParameterList")
@Composable
public fun <T : Any, C, E> Table(
    itemsCount: Int,
    itemAt: (Int) -> T?,
    state: TableState<C>,
    columns: ImmutableList<ColumnSpec<T, C, E>>,
    tableData: E,
    modifier: Modifier = Modifier,
    placeholderRow: (@Composable () -> Unit)? = null,
    emptyContent: @Composable TableEmptyScope.() -> Unit = TableDefaults.EmptyContent,
    bodyOverlay: @Composable BoxScope.() -> Unit = {},
    rowKey: (item: T?, index: Int) -> Any = DefaultRowKey,
    /**
     * Row key by index, superseding [rowKey] wherever a key is needed; it must answer the same key.
     *
     * Pass it when resolving a row has a side effect: a lazy list asks for keys over ~130 rows from
     * the top of the list, and a paged source reads every one of those as a viewport position.
     */
    rowKeyAt: ((index: Int) -> Any)? = null,
    onRowClick: ((T) -> Unit)? = null,
    onRowLongClick: ((T) -> Unit)? = null,
    onRowMove: ((fromIndex: Int, toIndex: Int) -> Unit)? = null,
    /**
     * Row blocks declared by identity: adjacent rows with equal [RowBlocks.blockOf] ids render and
     * drag as one unit. Supersedes [onRowMove], which is never invoked while blocks are declared.
     * Requires a stable [rowKey]; hold the instance in `remember` — see [RowBlocks].
     */
    rowBlocks: RowBlocks<T>? = null,
    contextMenu: (@Composable (item: T, pos: Offset, dismiss: () -> Unit) -> Unit)? = null,
    customization: TableCustomization<T, C> = DefaultTableCustomization(),
    colors: TableColors = TableDefaults.colors(),
    typography: TableTypography = TableDefaults.typography(),
    strings: StringProvider = DefaultStrings,
    filterChips: TableFilterChipStyle<C> = TableFilterChipDefaults.style(),
    verticalState: LazyListState = rememberLazyListState(),
    horizontalState: ScrollState = rememberScrollState(),
    icons: TableHeaderIcons = TableHeaderDefaults.icons(),
    columnMenu: ColumnMenuBuilder<C> = ColumnMenuDefaults.builder(),
    shape: Shape = MaterialTheme.shapes.extraSmall,
    border: BorderStroke? = null,
    rowEmbedded: (@Composable (rowIndex: Int, item: T) -> Unit)? = null,
    fullWidthRows: FullWidthRows<T>? = null,
    embedded: Boolean = false,
    peekItemAt: ((index: Int) -> T?)? = null,
    bottomContentPadding: Dp = 0.dp,
) {
    EditableTable(
        itemsCount = itemsCount,
        itemAt = itemAt,
        state = state,
        columns = columns,
        tableData = tableData,
        modifier = modifier,
        placeholderRow = placeholderRow,
        emptyContent = emptyContent,
        bodyOverlay = bodyOverlay,
        rowKey = rowKey,
        rowKeyAt = rowKeyAt,
        onRowClick = onRowClick,
        onRowLongClick = onRowLongClick,
        onRowMove = onRowMove,
        rowBlocks = rowBlocks,
        contextMenu = contextMenu,
        customization = customization,
        colors = colors,
        typography = typography,
        strings = strings,
        filterChips = filterChips,
        verticalState = verticalState,
        horizontalState = horizontalState,
        icons = icons,
        columnMenu = columnMenu,
        shape = shape,
        border = border,
        rowEmbedded = rowEmbedded,
        fullWidthRows = fullWidthRows,
        embedded = embedded,
        peekItemAt = peekItemAt,
        bottomContentPadding = bottomContentPadding,
        onRowEditStart = null,
        onRowEditComplete = null,
        onEditCancel = null,
    )
}

// region Internal Helper Functions

/**
 * Creates a NestedScrollConnection that blocks parent containers from scrolling
 * while dragging inside the table.
 */
@Composable
private fun rememberBlockParentScrollConnection(): NestedScrollConnection =
    remember {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset.Zero

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (source == NestedScrollSource.UserInput) available else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity = Velocity.Zero

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = available
        }
    }

/**
 * Lays [overlay], and the empty state while there are no rows, over the rows' area of the surface:
 * below [headerBottomPx] and above a pinned footer. The rows scroll horizontally inside an
 * unbounded width, so both live outside them to stay in view. An embedded table has no viewport;
 * its body renders the empty state inline instead, but still gets the overlay.
 */
@Composable
private fun BoxScope.BodyOverlay(
    embedded: Boolean,
    itemsCount: Int,
    headerBottomPx: Int,
    state: TableState<*>,
    showPinnedFooter: Boolean,
    emptyContent: @Composable () -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val showEmpty = !embedded && itemsCount == 0
    val dimensions = state.effectiveDimensions
    val footerHeight =
        dimensions.footerHeight + if (state.settings.showRowDividers) dimensions.dividerThickness else 0.dp
    val headerBottom = with(LocalDensity.current) { headerBottomPx.toDp() }
    val modifier =
        when {
            // A pinned footer holds the bottom edge; an unpinned one follows the rows, which an
            // empty table does not have.
            showPinnedFooter -> Modifier.padding(top = headerBottom, bottom = footerHeight)

            showEmpty && state.settings.showFooter -> Modifier.padding(top = headerBottom + footerHeight)

            else -> Modifier.padding(top = headerBottom)
        }
    Box(Modifier.matchParentSize().then(modifier)) {
        if (showEmpty) TableEmptyStateBox(Modifier.matchParentSize(), emptyContent)
        overlay()
    }
}

/** Viewport-wide, except when embedded: that parent measures with an unbounded width. */
private fun activeFiltersModifier(
    embedded: Boolean,
    tableWidth: Dp,
): Modifier = if (embedded) Modifier.width(tableWidth) else Modifier.fillMaxWidth()

/** An embedded table renders at its intrinsic height; a scrolling one claims what the header left. */
private fun ColumnScope.scrollAreaModifier(
    embedded: Boolean,
    innerModifier: Modifier,
): Modifier = if (embedded) innerModifier else Modifier.weight(1f).then(innerModifier)

/**
 * Resolves the border stroke based on the provided border parameter and table defaults.
 */
private fun resolveBorderStroke(
    border: BorderStroke?,
    dividerThickness: Dp,
    color: Color,
): BorderStroke? =
    when {
        border == TableDefaults.NoBorder -> null
        border != null -> border
        else -> BorderStroke(dividerThickness, color)
    }

/**
 * Creates a modifier chain for drag-to-scroll; keyboard navigation lives on the header and body focus targets.
 */
@Composable
private fun Modifier.tableInteractionModifiers(
    embedded: Boolean,
    horizontalState: ScrollState,
    verticalState: LazyListState,
    blockParentScrollConnection: NestedScrollConnection,
    nestedScrollDispatcher: NestedScrollDispatcher,
    enableScrolling: Boolean,
    enableDragToScroll: Boolean,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
): Modifier =
    this
        .then(
            if (embedded) {
                Modifier
            } else {
                Modifier.draggableTable(
                    horizontalState = horizontalState,
                    verticalState = verticalState,
                    blockParentScrollConnection = blockParentScrollConnection,
                    nestedScrollDispatcher = nestedScrollDispatcher,
                    enableScrolling = enableScrolling,
                    enableDragToScroll = enableDragToScroll,
                    coroutineScope = coroutineScope,
                    layoutDirection = LocalLayoutDirection.current,
                )
            },
        )

/**
 * Renders the table body content with optional selection container wrapper.
 */
@Composable
private fun <T : Any, C, E> TableBodySection(
    embedded: Boolean,
    itemsCount: Int,
    itemAt: (Int) -> T?,
    rowKey: (item: T?, index: Int) -> Any,
    rowKeyAt: ((index: Int) -> Any)?,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    state: TableState<C>,
    colors: TableColors,
    customization: TableCustomization<T, C>,
    tableData: E,
    rowEmbedded: (@Composable (rowIndex: Int, item: T) -> Unit)?,
    placeholderRow: (@Composable () -> Unit)?,
    emptyContent: @Composable () -> Unit,
    onRowClick: ((T) -> Unit)?,
    onRowLongClick: ((T) -> Unit)?,
    onRowMove: ((fromIndex: Int, toIndex: Int) -> Unit)?,
    blocks: RowBlocksState<T>?,
    onContextMenu: ((item: T, pos: Offset) -> Unit)?,
    rowUnits: RowUnitIndex,
    verticalState: LazyListState,
    horizontalState: ScrollState,
    requestTableFocus: () -> Unit,
    enableScrolling: Boolean,
    pinnedFooterHeight: Dp,
    bottomContentPadding: Dp,
    stickyRows: StickyRowsModel?,
) {
    Box(
        modifier = if (embedded) Modifier else Modifier.padding(bottom = pinnedFooterHeight),
    ) {
        if (embedded) {
            TableBodyEmbedded(
                itemsCount = itemsCount,
                itemAt = itemAt,
                rowKey = rowKey,
                rowKeyAt = rowKeyAt,
                visibleColumns = visibleColumns,
                state = state,
                colors = colors,
                customization = customization,
                tableData = tableData,
                rowEmbedded = rowEmbedded,
                placeholderRow = placeholderRow,
                emptyContent = emptyContent,
                onRowClick = onRowClick,
                onRowLongClick = onRowLongClick,
                onRowMove = onRowMove,
                blocks = blocks,
                onContextMenu = onContextMenu,
                rowUnits = rowUnits,
                horizontalState = horizontalState,
                requestTableFocus = requestTableFocus,
            )
        } else {
            TableBody(
                itemsCount = itemsCount,
                itemAt = itemAt,
                rowKey = rowKey,
                rowKeyAt = rowKeyAt,
                visibleColumns = visibleColumns,
                state = state,
                colors = colors,
                customization = customization,
                tableData = tableData,
                placeholderRow = placeholderRow,
                onRowClick = onRowClick,
                onRowLongClick = onRowLongClick,
                onRowMove = onRowMove,
                blocks = blocks,
                onContextMenu = onContextMenu,
                rowUnits = rowUnits,
                rowEmbedded = rowEmbedded,
                verticalState = verticalState,
                horizontalState = horizontalState,
                requestTableFocus = requestTableFocus,
                enableScrolling = enableScrolling,
                bottomContentPadding = bottomContentPadding,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (stickyRows?.sticky != null) {
            StickyFullWidthOverlay(
                model = stickyRows,
                visibleColumns = visibleColumns,
                state = state,
                colors = colors,
                customization = customization,
                tableData = tableData,
                verticalState = verticalState,
                horizontalState = horizontalState,
                enableScrolling = enableScrolling,
                requestTableFocus = requestTableFocus,
            )
        }
        // Drawn after the pinned headings: one pushed out by the next group slides under this header.
        if (state.groupBy != null && !state.settings.isInteractionLockByRowReorderEnabled) {
            GroupStickyOverlay(
                itemsCount = itemsCount,
                itemAt = itemAt,
                tableData = tableData,
                visibleColumns = visibleColumns,
                customization = customization,
                colors = colors,
                verticalState = verticalState,
                horizontalState = horizontalState,
            )
        }
    }
}

/**
 * Renders the pinned footer overlay at the bottom of the table.
 */
@Composable
private fun <T : Any, C, E> PinnedFooterOverlay(
    state: TableState<C>,
    visibleColumns: ImmutableList<ColumnSpec<T, C, E>>,
    columns: ImmutableList<ColumnSpec<T, C, E>>,
    tableData: E,
    colors: TableColors,
    horizontalState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val dimensions = state.effectiveDimensions
    Column(modifier = modifier) {
        if (state.settings.showRowDividers) {
            HorizontalDivider(modifier = Modifier.width(state.tableWidth), color = colors.dividerColor)
        }
        TableFooter(
            visibleColumns = visibleColumns,
            widthResolver = { key ->
                val spec = columns.firstOrNull { it.key == key }
                state.columns.resolveWidth(key, spec)
            },
            tableData = tableData,
            footerColor = colors.footerContainerColor,
            footerContentColor = colors.footerContentColor,
            dimensions = dimensions,
            horizontalState = horizontalState,
            tableWidth = state.tableWidth,
            pinned = state.columns.pinnedCounts,
            showVerticalDividers = state.settings.showVerticalDividers,
        )
    }
}

// endregion

private fun <T : Any, C, E> ColumnSpec<T, C, E>.isShownIn(state: TableState<C>): Boolean =
    visible && key !in state.columns.hidden
