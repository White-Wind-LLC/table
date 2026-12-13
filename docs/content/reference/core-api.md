# Core API reference

- **Composable `Table<T, C>`**: renders header and virtualized rows for read-only tables (tableData = Unit).
    - **Required**: `itemsCount`, `itemAt(index)`, `state: TableState<C>`, `columns: List<ColumnSpec<T, C, Unit>>`.
    - **Slots**: `placeholderRow()`, `emptyContent` (body shown while `itemsCount` is 0 — see
      [Empty state](../guides/filters.md#empty-state)).
    - `bodyOverlay: @Composable BoxScope.() -> Unit` — content drawn over the visible rows area (below
      the header, above a pinned footer). It stays in place while rows scroll and takes no input itself (its
      children, e.g. a button bar, do); align children with `Modifier.align`. The paged `Table` uses it for its loading indicator and
      error bar.
    - **UX**: `onRowClick`, `onRowLongClick`, `onRowMove`, `rowBlocks` (supersedes `onRowMove` — see Row blocks
      below), `contextMenu(item, pos, dismiss)`.
    - **Look**: `customization`, `colors = TableDefaults.colors()`, `typography = TableDefaults.typography()`, `icons = TableHeaderDefaults.icons()` (defaults
      from the public `TableIcons` set — see the [Custom header icons](../guides/custom-header-icons.md) guide),
      `strings`, `shape`, `border` (outer border; `null` = theme default, `TableDefaults.NoBorder` = no border).
    - **Scroll**: optional `verticalState`, `horizontalState`.
    - **Row identity**: `rowKey(item, index)` keys a row; it defaults to the row's position, and the table
      resolves no row to key one by position. `rowKeyAt(index)` is an optional key-by-index lookup that
      supersedes `rowKey` wherever a key is needed and must answer the same key — pass it when resolving a row
      has a side effect the table should not trigger for a key. A lazy list asks for keys over a range far wider
      than the viewport (130 rows from the top of the list), so a source that loads on access — a pager — reads
      keying through `itemAt` as a viewport many times the real one.
    - **Embedded content**: `embedded` flag and `rowEmbedded` slot let you render nested detail content or even a
      secondary table inside each row, while still reusing the same table state, filters and formatting rules.
- **Composable `Table<T, C, E>`**: overload that accepts custom table data for headers, footers, and edit cells.
    - **Additional parameter**: `tableData: E` - shared state accessible in headers, footers, custom filters, and edit
      cells.
    - All other parameters same as read-only variant.
- **Composable `EditableTable<T, C, E>`**: renders header and virtualized rows with editing support.
    - **Additional parameters**: `tableData: E`, `onRowMove`, `rowBlocks`, `onRowEditStart`, `onRowEditComplete`,
      `onEditCancel`.
    - Columns must use `ColumnSpec<T, C, E>` with `E` matching the tableData type.
- **Columns DSL**:
    - `tableColumns<T, C, E> { ... }` produces `List<ColumnSpec<T, C, E>>` for read-only tables.
    - `editableTableColumns<T, C, E> { ... }` produces `List<ColumnSpec<T, C, E>>` for editable tables.
    - Column configuration:
        - Cell: `cell { item, tableData -> ... }` for regular cell content with access to table data (use `_` if table
          data is not needed). Cell content uses `context(TableCellScope)`, enabling helpers such as
          `Modifier.draggableHandle()` and `Modifier.longPressDraggableHandle()`.
        - Header: `header("Text")` or `header(tableData) { ... }`; optional `title { "Name" }` for active filter chips.
        - Footer: `footer(tableData) { ... }` for custom footer cell content with access to table data.
        - Editing: `editCell { item, tableData, onComplete -> ... }` for custom edit UI.
        - Sorting: `sortable()`, `headerClickToSort(Boolean)`.
        - Filters UI: `filter(TableFilterType.*)`.
        - Filter chip content: `filterChipContent(leadingIcon, label) { node -> ... }` draws the content of this
          column's condition chips, in the row and in a group's popover. `node` is a
          `TableFilterChipNode.Condition` with `column`, `state`, `title`, `text`, `label`, `isOpen`, `canOpen`,
          `placement`, `strings` and `onOpen` / `onChange` / `onClear`. The table keeps the chip, its click, its ×
          and the panel. A group of conditions on this column alone is drawn as a group and does not use it.
        - Deprecated, removed in 4.0: `activeFilterChip { ctx -> ... }` with `TableFilterChipContext` and
          `DefaultActiveFilterChip`; use `filterChipContent` or `TableFilterChipStyle.chip`.
        - Sizing: `width(min, pref)`, `autoWidth(max)`, `measureHeader()` (fit to the declared header rather than the
          title text), `resizable(Boolean)`, `align(Alignment.Horizontal)`.
        - Row height hints: `rowHeight(min, max)` used when `rowHeightMode = Dynamic`.
        - Decorations: `headerDecorations(Boolean)` to hide built‑ins when fully customizing header.
- **Header customization**
    - When `headerDecorations = true` (default), the table places sort and filter icons automatically.
    - For a fully custom header, set `headerDecorations(false)` and use helpers inside `header { ... }`:

```kotlin
column(PersonField.Name, valueOf = { it.name }) {
    headerDecorations(false)
    header {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Name", modifier = Modifier.padding(end = 8.dp))
            TableHeaderSortIcon()
            TableHeaderFilterIcon()
        }
    }
    sortable()
    filter(TableFilterType.TextTableFilter())
}
```

- **State**: `rememberTableState(columns, initialSort?, initialOrder?, initialWidths?, settings?, dimensions?)`.
    - Compatibility normalization: when `settings.rowReorderEnabled = true`,
      `initialSort` is ignored and `state.setSort()` is a warning no-op — under an active sort a
      reorder would be unobservable, so the two features cannot both apply.
    - Sorting: `state.setSort(column, order?)`; current `state.sort`.
    - Grouping: `state.groupBy(column)` to enable grouping; `state.groupBy(null)` to disable.
    - Column layout, selection and editing live in holders of their own — `state.columns`,
      `state.selection` and `state.editing`. The members they took over in 2.1.0 were removed from
      `state` in 3.0.0; full mapping in the
      [3.0 migration guide](../getting-started/migration-3.0.md#tablestate-forwarders-are-gone).
    - Column order/size: `state.columns.setOrder(order)`, `state.columns.resize(column, Set/Reset)`,
      `state.columns.setWidths(map)`; current `state.columns.order`, `state.columns.widths` and
      `state.columns.explicitWidths` (widths not chosen by auto-width, for persisting).
    - Auto-width recalculation: `state.columns.recalculateAutoWidths()` to manually recompute column
      widths based on current content measurements. Useful for deferred/paginated data loading where initial auto-width
      calculation happened on empty data.
    - Filters: `state.setFilter(column, TableFilterState(...))`; current per‑column `state.filters`, a view of
      the simple top-level conditions of the filter tree. The whole tree is `state.filterExpression`;
      `state.setFilterExpression(root)` replaces it (a root that is not an AND is wrapped in one).
      `TableEmptyScope.isFiltered` and `clearFilters()` see the whole tree.
    - Unresolved conditions: `TableFilterNode.Unresolved(key, payload)` holds a stored condition the app cannot
      map to a column; the table keeps it in place with the same payload on every edit and lets the user only
      remove it. `state.unresolvedFilters` (or `node.unresolvedLeaves()`) lists them; while it is not empty, do
      not apply or send the filter at all. The active filters row shows them and a line saying the filter is not
      applied (`UiString.FilterUnresolvedBlocked`); an app that hides the row must check `unresolvedFilters` itself.
      Show no rows meanwhile: the default empty state then says the same (`TableEmptyScope.hasUnresolvedFilters`).
      An app that draws and applies some of them itself (say, through its own `chip`) marks them with
      `TableFilterChipStyle.unresolvedShown = { key, payload -> ... }`: they then raise no warning line, no empty
      state warning and no mark on their group's chip, though they stay in `unresolvedFilters`.
    - Filter chips: `Table(..., filterChips = TableFilterChipDefaults.style(colors = ..., unknownTitle = { key ->
      ... }, unresolvedTitle = { key, payload -> ... }, chip = { node -> ... }, unresolvedShown = { key, payload -> ... }))`, also accepted by
      `TableActiveFilters`. `node` is a `TableFilterChipNode` (`Condition`, `Group`, `Unknown` or `Unresolved`) with a `TableFilterChipPlacement` (`Row` or
      `Tree`). `chip` replaces every chip and can call `DefaultFilterChip(node, onClick, label, leadingIcon,
      colors, clearContentDescription)` to change one part. A filter key with no `ColumnSpec` in `columns` shows
      an unknown chip with `unknownTitle` of the key, or the key itself. A node whose `canOpen` is false (a column
      without a filter type, or a row without panels) has a chip that is not clickable; a `Group` node's
      `isGroup` is false for a NOT over a single condition, and `hasUnresolved` marks a group with an unresolved
      condition under it. `StringProvider.filterOperatorBadge(operator, count)` words a group's badge,
      `filterConditionDescription(title, text)` a condition in a group's description and
      `unresolvedFilterDescription(title)` an unresolved one.
    - Selection: `state.selection.toggleRow(index)`, `state.selection.toggleCheck(index)`,
      `state.selection.toggleCheckAll(count)`, `state.selection.selectCell(row, column)`; current
      `state.selection.selectedIndex`, `state.selection.checkedIndices`, `state.selection.selectedCell`.
      `state.selection.clear()` drops the focused row and the selected cell and keeps the checks — see
      [Selection](../guides/selection.md#clearing-the-selection).
    - Editing: `state.editing.start(item, rowIndex, column)`, `state.editing.tryComplete()`,
      `state.editing.cancel()`; current `state.editing.rowIndex` and `state.editing.column`.
- **Settings and geometry**
    - `TableSettings`: `rowReorderEnabled`, `autoApplyFilters`, `autoFilterDebounce`, `stripedRows`,
      `showActiveFiltersHeader`, `selectionMode: None/Single/Multiple`, `groupContentAlignment`,
      `rowHeightMode: Fixed/Dynamic`, `enableDragToScroll` (controls whether drag-to-scroll is enabled; when disabled,
      traditional scrollbars are used instead), `editingEnabled` (master switch for cell editing mode), `showFooter` (
      enable footer row display), `footerPinned` (pin footer at bottom or scroll with content),
      `enableTextSelection` (wrap table body in `SelectionContainer` to allow text selection; defaults to `false`),
      `showVerticalDividers` (show/hide vertical dividers between columns; defaults to `true`),
      `showRowDividers` (show/hide horizontal dividers between rows; defaults to `true`),
      `showHeaderDivider` (show/hide horizontal divider below header; defaults to `true`),
      `showFastFiltersDivider` (show/hide horizontal divider below fast filters row; defaults to `true`),
      `motion: System/Full/Reduced` (animations; `System`, the default, follows the platform's reduced-motion setting).
    - Row reorder mode notes: while `rowReorderEnabled = true`, sorting and grouping UI is disabled.
      Filtering stays available; fast filters and active filters header continue to work. With `rowBlocks`, note
      that dragging a partially hidden block still relocates the whole block in the source list — hidden members
      travel with it when the move is applied via `applyRowBlockMove` — see
      [Row blocks](../guides/row-blocks.md#filtering-hidden-members-travel-with-the-block).
    - `TableDimensions`: `defaultColumnWidth`, `rowHeight`, `headerHeight`, `footerHeight`, `fastFilterRowHeight`
      (40.dp), `dividerThickness`, `pinnedColumnDividerThickness`, `rowBlockSpacing`, `scaleWithFontSize` (true:
      heights grow above 1.0× font scale), and the pointer targets
      `columnResizeHandleWidth` (8.dp, 24.dp on touch), `headerIconTargetSize` (24.dp, 48.dp on touch) and
      `columnDragHandleSize` (24.dp), `selectionIndicatorWidth` (3.dp leading bar on the selected row; 0.dp
      hides it), `cellHorizontalPadding` (8.dp), `headerIconSpacing` (6.dp), `dragHandleIconSize` (16.dp),
      `focusIndicatorWidth` (2.dp), `pinnedColumnShadowWidth` (6.dp shadow over content scrolled under pinned
      columns; 0.dp hides it) and `dragElevation` (8.dp lift of a dragged row or column).
    - `TableColors`: via `TableDefaults.colors(...)`; the selected row uses `secondaryContainer` with a `primary`
      indicator bar (`rowSelectedIndicatorColor`), striped rows `surfaceContainerLow`. `dividerColor`,
      `pinnedDividerColor` and `borderColor` default to `outlineVariant`, `focusIndicatorColor` to `primary`,
      `hoverColor` (row state layer) to `onSurface`, `groupContentColor` to the content color of the group
      container, and `stickyGroupContainerColor` to `groupContainerColor`. `headerSortIconActiveColor` (sorted
      column's icon) defaults to `primary` and `headerFocusIndicatorColor` to `focusIndicatorColor`; each falls
      back to `headerContentColor` when under 3:1 contrast with the header, e.g. on a `primary` header. The
      table's default `shape` is `MaterialTheme.shapes.extraSmall`.
    - `TableTypography`: via `TableDefaults.typography(...)` — header `titleSmall`, body `bodyMedium`, footer
      `labelLarge`, group header `titleSmall`; a cell style's `textStyle` merges over the body style.
- **Full-width rows**: `fullWidthRows = FullWidthRows(isFullWidth, content)` draws chosen items as one row as wide as
  the viewport with your own content, instead of cells — see [Full-width rows](../guides/full-width-rows.md). Hold
  it in `remember`; the row takes no selection, click or `rowEmbedded`, and keyboard navigation skips it.
    - `sticky = StickyFullWidthRows.Stacked(level)` pins every open heading as its own header;
      `StickyFullWidthRows.Merged(level, content)` pins one header drawn from the open headings, each a
      `StickyFullWidthRow(rowIndex, item, level)`. `level` is 0 for the outermost headings, `null` for a row
      that never pins. Not in an embedded table, with active row blocks or while `rowReorderEnabled` is on.
    - `peekItemAt: ((index: Int) -> T?)?` on `Table` and `EditableTable` returns a row only if it is loaded.
      Pinning reads rows above the viewport through it; `null` (the default) uses `itemAt`.
- **Bottom content padding**: `bottomContentPadding: Dp` on `Table`, `EditableTable` and the paged `Table` (0.dp by
  default) adds room below the last row that scrolls with the rows. Use it for content laid over the bottom of the
  table, such as a floating action bar: the bar covers rows while they scroll, and at the end of the list the last row
  rests above it. Keyboard navigation and paging keep the focused row above the padding. Ignored by an embedded table.
- **Row blocks**: `rowBlocks = RowBlocks(blockOf, onCommit, blockHeader, onRowReorderWithinBlock, collapse)` makes adjacent
  rows sharing a non-null `blockOf` id render and drag as one unit — see
  [Row blocks](../guides/row-blocks.md).
    - Declared by identity: the table derives block extents itself from the snapshot it renders; there are no
      index ranges to maintain. Hold the `RowBlocks` in `remember` (identity equality); a stable `rowKey` is
      required (the default positional key triggers a warning).
    - `onCommit(move: RowBlockMove)`: one event per completed **whole-block** drag, expressed in stable row keys
      (`blockId`, `movedKeys`, `afterKey`, `beforeKey`); `null` disables whole-block drag (standalone rows do not
      drag either). Apply the event to an in-memory list with `MutableList<T>.applyRowBlockMove(move, keyOf,
      blockOf)` — it relocates the whole block, hidden members included, and never splits another block.
    - `onRowReorderWithinBlock(move: RowWithinBlockMove)`: one event per **within-block** row reorder
      (`blockId`, `movedKey`, `afterKey`, `beforeKey`); every row carries a handle and reorders only within its
      block. `null` disables within-block reorder. Apply with `MutableList<T>.applyRowReorderWithinBlock(move,
      keyOf, blockOf)`.
    - Supersedes `onRowMove`: while `rowBlocks` is passed, every whole-block/unit gesture reports through
      `onCommit` (a standalone move carries `blockId == null`), and `onRowMove` is never invoked.
    - `blockHeader(blockId, rows)`: optional band content above the block, pinned to the viewport. It runs in a
      `RowBlockHeaderScope`, so a `Modifier.draggableHandle()` there is the **whole-block** drag handle — a block
      needs one to be draggable as a whole.
    - `collapse: RowBlockCollapseState?` folds blocks to their header band (`rememberRowBlockCollapseState()`, or
      a `RowBlockCollapseState` held in a view model; `toggle`, `setCollapsed`, `collapseAll(ids)`, `expandAll()`).
      Inside `blockHeader`, `isBlockCollapsed` and `toggleBlockCollapsed()` read and flip the block's state. A
      collapsed block still drags whole (`movedKeys` names its hidden rows) and takes drops beside it; its rows
      are not composed and keyboard selection skips them. A block without a header never collapses.
    - Ordering helpers over consumer data: `List<T>.sortedWithinRowBlocks(blockOf, comparator)` (blocks never
      fragment) and `List<T>.filteredWholeRowBlocks(blockOf, predicate)` (a block survives whole when any member
      matches).
    - Suppressed while `groupBy` is active (warning logged; row drag is disabled entirely — `onCommit` is not
      invoked and `onRowMove` stays superseded); the read-only flag
      `TableState.rowBlocksSuppressedByGroupBy` surfaces the conflict, and the column menu's group-by item is
      disabled while blocks are present.
    - A cell `Modifier.draggableHandle()` reorders a block row within its block (or a standalone row among units);
      `TableRowContext.isInRowBlock` lets `TableCustomization` style block members;
      `TableColors.rowBlockContainerColor` tints the band.

For the full generated API, see the [API Reference](../api/).
