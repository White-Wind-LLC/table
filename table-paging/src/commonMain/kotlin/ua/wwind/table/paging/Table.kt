package ua.wwind.table.paging

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import co.touchlab.kermit.Logger
import kotlinx.collections.immutable.ImmutableList
import ua.wwind.paging.core.PagingData
import ua.wwind.paging.core.getOrNull
import ua.wwind.table.ColumnSpec
import ua.wwind.table.FullWidthRows
import ua.wwind.table.RowBlocks
import ua.wwind.table.Table
import ua.wwind.table.TableEmptyScope
import ua.wwind.table.TableFilterChipDefaults
import ua.wwind.table.TableFilterChipStyle
import ua.wwind.table.component.ColumnMenuBuilder
import ua.wwind.table.component.ColumnMenuDefaults
import ua.wwind.table.component.TableHeaderDefaults
import ua.wwind.table.component.TableHeaderIcons
import ua.wwind.table.config.DefaultTableCustomization
import ua.wwind.table.config.TableColors
import ua.wwind.table.config.TableCustomization
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableTypography
import ua.wwind.table.state.TableState
import ua.wwind.table.strings.DefaultStrings
import ua.wwind.table.strings.StringProvider

/**
 * Shared default for `rowKey` across both paged entry points. The core table warns when a block
 * table runs on the default positional key, but it can only recognize its OWN default instance —
 * internal to another module — so the adapter must recognize its default and warn itself.
 */
private val DefaultPagedRowKey: (Any?, Int) -> Any = { _, index -> index }

/**
 * Mirrors the core table's rowKey guard on the paged surface: `RowBlockMove` anchors are row keys,
 * and a positional key cannot survive the move it describes — see [DefaultPagedRowKey] for why the
 * core guard cannot fire here.
 */
@Composable
private fun WarnOnDefaultRowKeyWithBlocks(
    rowBlocks: RowBlocks<*>?,
    rowKey: Any,
) {
    LaunchedEffect(rowBlocks, rowKey) {
        if (rowBlocks != null && rowKey === DefaultPagedRowKey) {
            Logger.w {
                "rowBlocks requires a stable rowKey: RowBlockMove anchors are row keys, " +
                    "and the default positional key cannot survive a move"
            }
        }
    }
}

/**
 * [rowKey] answered by index, without the access the pager acts on as a viewport position (#60).
 *
 * Loaded rows are already in the paging map, so reading `values` yields the same row the accessor
 * would; an unloaded one is `null` either way.
 */
@Composable
private fun <T : Any> rememberPagedRowKeyAt(
    items: PagingData<T>?,
    rowKey: (item: T?, index: Int) -> Any,
): (index: Int) -> Any {
    // Keyed on `items` this would be a new lookup per emission, rebuilding a block table's state.
    val currentItems by rememberUpdatedState(items)
    return remember<(Int) -> Any>(rowKey) {
        if (rowKey === DefaultPagedRowKey) {
            { index -> index }
        } else {
            { index -> rowKey(currentItems?.data?.values?.get(index), index) }
        }
    }
}

/**
 * Composable data table with paging support.
 *
 * This overload wraps [PagingData] and delegates to the core [Table] composable.
 *
 * - Columns are described by [columns] (`ColumnSpec`).
 * - Data is provided via [items] (`PagingData`).
 * - Sorting, filters, ordering and selection are controlled by [state].
 *
 * Generic parameters:
 * - [T] actual row item type.
 * - [C] column key type.
 * - [E] table data type - shared state accessible in headers, footers, and edit cells.
 *
 * @param items paging data container with loaded items
 * @param state mutable table state (sorting, filters, order, selection)
 * @param columns list of visible/available column specifications
 * @param tableData current table data instance - accessible in headers, footers, and edit cells
 * @param modifier layout modifier for the whole table
 * @param placeholderRow optional row content shown when an item is null
 * @param emptyContent body content shown once [items] has loaded with no rows. See [TableEmptyScope].
 * @param loadingContent body content shown while there are no rows yet and the first ones are
 * loading: [items] is null, or its size is 0 while the pager reports `Loading`.
 * @param errorContent body content shown when loading fails before any row exists; its
 * [PagedTableErrorScope] carries the failure and retries the failed position.
 * @param loadingIndicator shown at the top of the rows while more rows load, once loading has
 * lasted 400 ms (shorter pulses from scroll preloads never show it); `null` disables it.
 * @param errorBar shown at the bottom of the rows when a load fails while rows are on screen;
 * `null` disables it. While shown it overlays the bottom of the rows (the last row, or an unpinned
 * footer scrolled into view).
 * @param rowKey stable key for rows; defaults to index
 * @param onRowClick row primary action handler
 * @param onRowLongClick optional long-press handler
 * @param rowBlocks row blocks declared by identity ([RowBlocks.blockOf]); requires a stable
 * [rowKey]. Bands derive over loaded adjacent runs, so a placeholder breaks a band and a partially
 * loaded block extends as its pages arrive. Without [RowBlocks.onCommit] blocks are display-only;
 * with it a drop commits only when its landing neighbours are loaded — against a placeholder the
 * gesture snaps back and nothing is emitted. Apply commits in your data layer by
 * `RowBlockMove.blockId`: a paged consumer holds no materialized list for `applyRowBlockMove`,
 * and the data layer is what knows full block membership, including rows never loaded here.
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
 * @param bottomContentPadding room below the last row that scrolls with the rows, for content laid over
 * the bottom of the table, such as a floating action bar; see [ua.wwind.table.Table]
 */
@Composable
@Suppress("LongParameterList", "ktlint:standard:function-naming")
public fun <T : Any, C, E> Table(
    items: PagingData<T>?,
    state: TableState<C>,
    columns: ImmutableList<ColumnSpec<T, C, E>>,
    tableData: E,
    modifier: Modifier = Modifier,
    placeholderRow: (@Composable () -> Unit)? = null,
    emptyContent: @Composable TableEmptyScope.() -> Unit = TableDefaults.EmptyContent,
    loadingContent: @Composable () -> Unit = PagedTableDefaults.LoadingContent,
    errorContent: @Composable PagedTableErrorScope.() -> Unit = PagedTableDefaults.ErrorContent,
    loadingIndicator: (@Composable () -> Unit)? = PagedTableDefaults.LoadingIndicator,
    errorBar: (@Composable PagedTableErrorScope.() -> Unit)? = PagedTableDefaults.ErrorBar,
    rowKey: (item: T?, index: Int) -> Any = DefaultPagedRowKey,
    onRowClick: ((T) -> Unit)? = null,
    onRowLongClick: ((T) -> Unit)? = null,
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
    shape: Shape = RoundedCornerShape(4.dp),
    border: BorderStroke? = null,
    fullWidthRows: FullWidthRows<T>? = null,
    bottomContentPadding: Dp = 0.dp,
) {
    WarnOnDefaultRowKeyWithBlocks(rowBlocks, rowKey)
    val itemsCount = remember(items) { items?.data?.size ?: 0 }
    val itemAt = remember(items) { { index: Int -> items?.data?.get(index)?.getOrNull() } }
    val rowKeyAt = rememberPagedRowKeyAt(items, rowKey)
    val loadSlots = pagedLoadSlots(items, loadingContent, errorContent, emptyContent, loadingIndicator, errorBar)

    Table(
        itemsCount = itemsCount,
        itemAt = itemAt,
        state = state,
        columns = columns,
        tableData = tableData,
        modifier = modifier,
        placeholderRow = placeholderRow,
        emptyContent = loadSlots.emptyContent,
        bodyOverlay = loadSlots.bodyOverlay,
        rowKey = rowKey,
        rowKeyAt = rowKeyAt,
        onRowClick = onRowClick,
        onRowLongClick = onRowLongClick,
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
        fullWidthRows = fullWidthRows,
        // A paged read asks the pager to load; the loaded window answers without that.
        peekItemAt = remember(items) { { index: Int -> items?.data?.values?.get(index) } },
        bottomContentPadding = bottomContentPadding,
    )
}

/**
 * Composable data table with paging support.
 *
 * This overload wraps [PagingData] and delegates to the core [Table] composable.
 *
 * - Columns are described by [columns] (`ColumnSpec`).
 * - Data is provided via [items] (`PagingData`).
 * - Sorting, filters, ordering and selection are controlled by [state].
 *
 * Generic parameters:
 * - [T] actual row item type.
 * - [C] column key type.
 *
 * @param items paging data container with loaded items
 * @param state mutable table state (sorting, filters, order, selection)
 * @param columns list of visible/available column specifications
 * @param modifier layout modifier for the whole table
 * @param placeholderRow optional row content shown when an item is null
 * @param emptyContent body content shown once [items] has loaded with no rows. See [TableEmptyScope].
 * @param loadingContent body content shown while there are no rows yet and the first ones are
 * loading: [items] is null, or its size is 0 while the pager reports `Loading`.
 * @param errorContent body content shown when loading fails before any row exists; its
 * [PagedTableErrorScope] carries the failure and retries the failed position.
 * @param loadingIndicator shown at the top of the rows while more rows load, once loading has
 * lasted 400 ms (shorter pulses from scroll preloads never show it); `null` disables it.
 * @param errorBar shown at the bottom of the rows when a load fails while rows are on screen;
 * `null` disables it. While shown it overlays the bottom of the rows (the last row, or an unpinned
 * footer scrolled into view).
 * @param rowKey stable key for rows; defaults to index
 * @param onRowClick row primary action handler
 * @param onRowLongClick optional long-press handler
 * @param rowBlocks row blocks declared by identity ([RowBlocks.blockOf]); requires a stable
 * [rowKey]. Bands derive over loaded adjacent runs, so a placeholder breaks a band and a partially
 * loaded block extends as its pages arrive. Without [RowBlocks.onCommit] blocks are display-only;
 * with it a drop commits only when its landing neighbours are loaded — against a placeholder the
 * gesture snaps back and nothing is emitted. Apply commits in your data layer by
 * `RowBlockMove.blockId`: a paged consumer holds no materialized list for `applyRowBlockMove`,
 * and the data layer is what knows full block membership, including rows never loaded here.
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
 * @param bottomContentPadding room below the last row that scrolls with the rows, for content laid over
 * the bottom of the table, such as a floating action bar; see [ua.wwind.table.Table]
 */
@Composable
@Suppress("LongParameterList", "ktlint:standard:function-naming")
public fun <T : Any, C> Table(
    items: PagingData<T>?,
    state: TableState<C>,
    columns: ImmutableList<ColumnSpec<T, C, Unit>>,
    modifier: Modifier = Modifier,
    placeholderRow: (@Composable () -> Unit)? = null,
    emptyContent: @Composable TableEmptyScope.() -> Unit = TableDefaults.EmptyContent,
    loadingContent: @Composable () -> Unit = PagedTableDefaults.LoadingContent,
    errorContent: @Composable PagedTableErrorScope.() -> Unit = PagedTableDefaults.ErrorContent,
    loadingIndicator: (@Composable () -> Unit)? = PagedTableDefaults.LoadingIndicator,
    errorBar: (@Composable PagedTableErrorScope.() -> Unit)? = PagedTableDefaults.ErrorBar,
    rowKey: (item: T?, index: Int) -> Any = DefaultPagedRowKey,
    onRowClick: ((T) -> Unit)? = null,
    onRowLongClick: ((T) -> Unit)? = null,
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
    shape: Shape = RoundedCornerShape(4.dp),
    border: BorderStroke? = null,
    fullWidthRows: FullWidthRows<T>? = null,
    bottomContentPadding: Dp = 0.dp,
) {
    WarnOnDefaultRowKeyWithBlocks(rowBlocks, rowKey)
    val itemsCount = remember(items) { items?.data?.size ?: 0 }
    val itemAt = remember(items) { { index: Int -> items?.data?.get(index)?.getOrNull() } }
    val rowKeyAt = rememberPagedRowKeyAt(items, rowKey)
    val loadSlots = pagedLoadSlots(items, loadingContent, errorContent, emptyContent, loadingIndicator, errorBar)

    Table(
        itemsCount = itemsCount,
        itemAt = itemAt,
        state = state,
        columns = columns,
        modifier = modifier,
        placeholderRow = placeholderRow,
        emptyContent = loadSlots.emptyContent,
        bodyOverlay = loadSlots.bodyOverlay,
        rowKey = rowKey,
        rowKeyAt = rowKeyAt,
        onRowClick = onRowClick,
        onRowLongClick = onRowLongClick,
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
        fullWidthRows = fullWidthRows,
        // A paged read asks the pager to load; the loaded window answers without that.
        peekItemAt = remember(items) { { index: Int -> items?.data?.values?.get(index) } },
        bottomContentPadding = bottomContentPadding,
    )
}
