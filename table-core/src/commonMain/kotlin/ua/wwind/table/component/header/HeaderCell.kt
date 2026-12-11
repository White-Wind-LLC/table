package ua.wwind.table.component.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ua.wwind.table.ColumnSpec
import ua.wwind.table.MeasureCellMinWidth
import ua.wwind.table.component.LocalTableHeaderCellInfo
import ua.wwind.table.component.LocalTableHeaderIcons
import ua.wwind.table.component.TableHeaderCellInfo
import ua.wwind.table.config.TableDimensions
import ua.wwind.table.config.currentTableColors
import ua.wwind.table.config.isInteractionLockByRowReorderEnabled
import ua.wwind.table.data.SortOrder
import ua.wwind.table.filter.component.main.FilterPanel
import ua.wwind.table.filter.data.TableFilterState
import ua.wwind.table.filter.data.TableFilterType
import ua.wwind.table.filter.data.isActive
import ua.wwind.table.state.PinnedEdge
import ua.wwind.table.state.TableState
import ua.wwind.table.state.currentTableState
import ua.wwind.table.strings.StringProvider
import ua.wwind.table.strings.UiString

@Composable
internal fun <T : Any, C, E> HeaderCell(
    spec: ColumnSpec<T, C, E>,
    state: TableState<C>,
    tableData: E,
    strings: StringProvider,
    width: Dp,
    dividerThickness: Dp,
    isFilterOpen: Boolean,
    onOpenFilter: () -> Unit,
    onDismissFilter: () -> Unit,
    onToggleSort: () -> Unit,
    showStartDivider: Boolean = false,
    startDividerThickness: Dp = dividerThickness,
    showEndDivider: Boolean = true,
    /** The pinned-run edge this cell sits on; its end divider then takes the pinned color. */
    pinnedEdge: PinnedEdge = PinnedEdge.None,
    onOpenMenu: (() -> Unit)? = null,
) {
    val colors = currentTableColors()
    val interactionLocked = state.settings.isInteractionLockByRowReorderEnabled
    val sortOrder: SortOrder? = state.sort?.takeIf { it.column == spec.key }?.order
    val isFilterActive: Boolean = state.filters[spec.key]?.isActive() == true

    val info =
        TableHeaderCellInfo(
            columnKey = spec.key as Any?,
            isSortable = spec.sortable && !interactionLocked,
            sortOrder = sortOrder,
            hasFilter = spec.filter != null,
            isFilterActive = isFilterActive,
            toggleSort = onToggleSort,
            sortIcon = {
                SortButton(
                    enabled = spec.sortable && !interactionLocked,
                    order = sortOrder,
                    icons = LocalTableHeaderIcons.current,
                    strings = strings,
                    onToggle = onToggleSort,
                    clickable = !spec.headerClickToSort,
                    targetSize = state.effectiveDimensions.headerIconTargetSize,
                )
            },
            filterIcon = {
                FilterButton(
                    enabled = spec.filter != null,
                    active = isFilterActive,
                    icons = LocalTableHeaderIcons.current,
                    strings = strings,
                    isOpen = isFilterOpen,
                    onOpen = onOpenFilter,
                    onDismiss = onDismissFilter,
                    targetSize = state.effectiveDimensions.headerIconTargetSize,
                )
            },
        )

    // Measure header content minimal width to contribute to max content width for resizable or auto-width columns
    if (spec.resizable || spec.autoWidth) {
        // Include title text in measureKey so that when localized strings load, re-measurement is triggered
        val titleText = spec.title?.invoke()
        MeasureCellMinWidth(
            item = Unit,
            tableData = tableData,
            measureKey = listOf(spec.key, "header", titleText, onOpenMenu != null),
            // A declared header can change while its title stays the same.
            followContent = spec.measureHeader,
            onMeasure = { measuredMinWidth -> reportHeaderWidth(spec, state, measuredMinWidth) },
        ) { _, data ->
            HeaderMeasureContent(
                spec,
                info,
                tableData = data,
                showMenuButton = onOpenMenu != null,
                dimensions = state.effectiveDimensions,
            )
        }
    }

    Row {
        if (showStartDivider) {
            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                thickness = startDividerThickness,
                color = colors.pinnedDividerColor,
            )
        }
        Box(
            modifier =
                Modifier
                    .width(width)
                    .fillMaxHeight(),
            contentAlignment = spec.headerAlignment ?: spec.alignment,
        ) {
            HeaderContent(
                spec = spec,
                info = info,
                isFilterOpen = isFilterOpen,
                state = state,
                tableData = tableData,
                onDismissFilter = onDismissFilter,
                strings = strings,
                onOpenMenu = onOpenMenu,
            )
            // Without decorations there is no filter icon to anchor the panel to, so it opens at the
            // end of the cell. This keeps "Filter…" in the column menu and custom filter icons working.
            if (isFilterOpen && !spec.headerDecorations) {
                Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
                    ColumnFilterPanel(spec, state, tableData, strings, onDismissFilter)
                }
            }
        }
        if (showEndDivider) {
            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                thickness = dividerThickness,
                color = if (pinnedEdge == PinnedEdge.End) colors.pinnedDividerColor else colors.dividerColor,
            )
        }
    }
}

/**
 * Records the measured width of [spec]'s header. A header measured by `measureHeader` that grows after the fit
 * also widens its auto-fitted column, up to its cap.
 */
private fun <C> reportHeaderWidth(
    spec: ColumnSpec<*, C, *>,
    state: TableState<C>,
    measured: Dp,
) {
    val adjusted = maxOf(measured, spec.minWidth)
    state.columns.updateMaxContentWidth(spec.key, adjusted, source = "Header")
    if (spec.measureHeader && spec.autoWidth) {
        state.columns.widenAutoFit(spec.key, spec.autoMaxWidth?.let { minOf(adjusted, it) } ?: adjusted)
    }
}

@Composable
private fun DefaultFilterIcon(info: TableHeaderCellInfo<Any?>) {
    Box(
        modifier = Modifier.padding(end = currentTableState().effectiveDimensions.headerIconSpacing),
    ) {
        info.filterIcon.invoke()
    }
}

@OptIn(ExperimentalTextApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TruncationTooltipBox(
    title: (@Composable () -> String)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val movableContent = remember(content) { movableContentOf { content() } }
    val titleText = title?.invoke()
    if (titleText == null) {
        Box(modifier) { movableContent() }
        return
    }
    val textMeasurer = rememberTextMeasurer()
    val textStyle = LocalTextStyle.current
    var availableWidthPx by remember { mutableIntStateOf(0) }
    val measuredTitleWidthPx = textMeasurer.measure(text = titleText, style = textStyle, maxLines = 1).size.width
    val isTruncated = availableWidthPx in 1 until measuredTitleWidthPx

    val tooltipState = rememberTooltipState(isPersistent = false)
    val positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above)

    // The caller's modifier sits on a box that survives the switch to and from the tooltip, so
    // layout parent data such as a row weight keeps applying while the title is truncated.
    Box(modifier) {
        if (isTruncated) {
            TooltipBox(
                positionProvider = positionProvider,
                state = tooltipState,
                focusable = false,
                enableUserInput = true,
                tooltip = { PlainTooltip { Text(titleText) } },
            ) {
                Box(modifier = Modifier.onSizeChanged { availableWidthPx = it.width }) {
                    movableContent()
                }
            }
        } else {
            Box(modifier = Modifier.onSizeChanged { availableWidthPx = it.width }) {
                movableContent()
            }
        }
    }
}

@Composable
private fun <C, E> HeaderContent(
    spec: ColumnSpec<*, C, E>,
    info: TableHeaderCellInfo<Any?>,
    isFilterOpen: Boolean,
    state: TableState<C>,
    tableData: E,
    onDismissFilter: () -> Unit,
    strings: StringProvider,
    onOpenMenu: (() -> Unit)?,
) {
    val arrangement = (spec.headerAlignment ?: spec.alignment).horizontalArrangement(LocalLayoutDirection.current)
    // In an end-aligned header the icon leads, so the title's end lines up with the cells below.
    val sortIconFirst = arrangement == Arrangement.End
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val padding = state.effectiveDimensions.cellHorizontalPadding
        Row(
            modifier = if (spec.headerDecorations) Modifier.weight(1f).padding(horizontal = padding) else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = arrangement,
        ) {
            CompositionLocalProvider(
                LocalTableHeaderCellInfo provides info,
            ) {
                if (spec.headerDecorations && sortIconFirst) info.sortIcon.invoke()
                // The title takes only the space the icon leaves, so it truncates instead of the icon
                // shrinking; the tooltip attaches only when it is truncated.
                TruncationTooltipBox(title = spec.title, modifier = Modifier.weight(1f, fill = false)) {
                    spec.header(tableData)
                }
                if (spec.headerDecorations && !sortIconFirst) info.sortIcon.invoke()
            }
        }
        if (spec.headerDecorations) {
            if (onOpenMenu != null) {
                val title = spec.title?.invoke()
                val options = strings.get(UiString.ColumnMenuOptions)
                ColumnMenuButton(
                    contentDescription = if (title != null) "$options: $title" else options,
                    targetSize = state.effectiveDimensions.headerIconTargetSize,
                    onClick = onOpenMenu,
                )
            }
            Box {
                DefaultFilterIcon(info)

                if (isFilterOpen) ColumnFilterPanel(spec, state, tableData, strings, onDismissFilter)
            }
        }
    }
}

/**
 * The filter dropdown of [spec]'s column, anchored to the enclosing layout. It edits [filter] through
 * [onChange], by default the column's entry in [TableState.filters].
 */
@Composable
@Suppress("LongParameterList")
internal fun <C, E> ColumnFilterPanel(
    spec: ColumnSpec<*, C, E>,
    state: TableState<C>,
    tableData: E,
    strings: StringProvider,
    onDismissFilter: () -> Unit,
    filter: TableFilterState<*>? = state.filters[spec.key],
    onChange: (TableFilterState<*>?) -> Unit = { newState -> state.setFilter(spec.key, newState) },
) {
    @Suppress("UNCHECKED_CAST")
    FilterPanel(
        type = spec.filter as? TableFilterType<Any?>,
        state = filter as? TableFilterState<Any?>,
        tableData = tableData,
        expanded = true,
        onDismissRequest = onDismissFilter,
        strings = strings,
        autoApplyFilters = state.settings.autoApplyFilters,
        autoFilterDebounce = state.settings.autoFilterDebounce,
        onChange = onChange,
    )
}

@Composable
private fun <E> HeaderMeasureContent(
    spec: ColumnSpec<*, *, E>,
    info: TableHeaderCellInfo<Any?>,
    tableData: E,
    showMenuButton: Boolean,
    dimensions: TableDimensions,
) {
    // Do not render any popups inside measured content!
    val padding = dimensions.cellHorizontalPadding
    Row(
        modifier = if (spec.headerDecorations) Modifier.padding(horizontal = padding) else Modifier,
    ) {
        if (spec.measureHeader) {
            // The copy is never placed: it keeps out of the semantics tree, which holds the shown header.
            Box(Modifier.clearAndSetSemantics {}) {
                CompositionLocalProvider(LocalTableHeaderCellInfo provides info) { spec.header(tableData) }
            }
        } else {
            spec.title?.invoke()?.let { Text(it) }
        }
        if (spec.headerDecorations) {
            info.sortIcon.invoke()
            if (showMenuButton) Spacer(Modifier.width(dimensions.headerIconTargetSize))
            DefaultFilterIcon(info)
        }
    }
}

/**
 * The horizontal part of this alignment as a relative row arrangement in [layoutDirection]. An absolute
 * alignment keeps its physical side, so an absolutely right-aligned title stays on the right in RTL.
 */
internal fun Alignment.horizontalArrangement(layoutDirection: LayoutDirection): Arrangement.Horizontal {
    // Aligning a zero-width item in a 2px space yields the physical position: 0 left, 1 centre, 2 right.
    val x = align(IntSize.Zero, IntSize(2, 0), layoutDirection).x
    return when {
        x == 1 -> Arrangement.Center
        (x <= 0) == (layoutDirection == LayoutDirection.Ltr) -> Arrangement.Start
        else -> Arrangement.End
    }
}
