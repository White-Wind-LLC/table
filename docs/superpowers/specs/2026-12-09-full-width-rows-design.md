# Full-width rows — design

## Intent

An app wants some rows of a table to be headings drawn across the whole row: a tree inside a table, where
nested sections have their own interactive headers (a chevron, a status menu, buttons, a counter) between the
ordinary data rows. The first consumer is a warehouse client that shows an inventory count as cell › pallet ›
box, each level with a collapsible header above its goods rows.

Today a row is always a set of cells. The closest tools do not fit: `groupBy` gives one level of headers that
the table derives from a column value, of a fixed row height, wrapped in the column menu and merged into one
heading for screen readers, so buttons inside it do not work well; `rowEmbedded` draws under a row, never
instead of it; `RowBlocks.blockHeader` is about drag units.

## Goals

- An app marks any item as a full-width row and draws its content itself. The table draws no cells for it.
- Works in `Table` (both overloads), `EditableTable`, the embedded body and the paged `Table`, in fixed and
  dynamic row height modes.
- Interactive content: buttons, menus and text fields inside the row work as in any composable.
- Source compatible: a new optional parameter, default off. Ships as a minor release (3.12.0).

## Non-goals and anti-goals

- No nesting model, tree state or collapse logic in the table. The app flattens its tree into the list and
  decides which rows to show; the table only draws a row across its width.
- No change to `groupBy`, row blocks, sorting or filtering. A full-width row is an ordinary item to all of them.
- No pinning: a full-width row scrolls with the rows. Pinning full-width rows at several levels (merged into one
  pinned header or stacked as extra pinned headers) is a later feature (WMS-5049).
- A full-width row must never become an editable or selectable cell row: no cell, no cell focus, no edit mode.

## Approaches

1. **Full-width row as a mode of an item (picked).** A config `FullWidthRows<T>(isFullWidth, content)` passed
   to the table; the row renders `content` instead of cells. Each item is still one row: keys, indices, units,
   dividers, prefetch and paging stay as they are.
2. Multi-level `groupBy`. Ties headers to column values and to the table's own grouping, which the app wants
   to drive itself (collapse, counters, actions); larger change to the sticky overlay; rejected.
3. Leave it to apps: a row whose cells collapse to zero height with the heading drawn in `rowEmbedded`. Works
   without a release, but leaves empty cell nodes for screen readers and keyboard focus; rejected by the
   maintainer for the first consumer.

## Design

### Public API

```kotlin
/** Items the table draws as one row across its width, with content the app provides, instead of cells. */
public class FullWidthRows<T>(
    /** True for an item drawn as a full-width row. Called often: keep it cheap. */
    public val isFullWidth: (item: T) -> Boolean,
    /** The row's content; `rowIndex` is the item's index in the table. */
    public val content: @Composable (rowIndex: Int, item: T) -> Unit,
)
```

A new parameter `fullWidthRows: FullWidthRows<T>? = null` on both `Table` overloads, `EditableTable` and the
paged `Table`, placed after `rowEmbedded`.

### Behaviour

- **Layout.** The row is as wide as the table's viewport and keeps still while the table scrolls horizontally,
  like an inline group header; its height is its content's, at least `TableDimensions.rowHeight`, in either row
  height mode. Its height is reported like any row's, so paging keys and the viewport prefetch stay exact.
- **Look.** The row's container takes `TableCustomization.resolveRowStyle` like any row (color, shape, border,
  elevation, modifier); striping and dividers are unchanged.
- **Semantics.** One row node; the content brings its own semantics. No cell nodes, no `collectionItemInfo`
  for cells; the row keeps its row position.
- **Interaction.** The table attaches no row click, long click or context menu to it, and it cannot be
  selected; the content handles its own input. Arrow keys and page keys move cell selection past it to the
  next row with cells; Home/End and Ctrl+Home/End land on the nearest row with cells.
- **Editing.** Never in edit mode; "commit and move down" skips it.
- **`rowEmbedded`** is not drawn for a full-width row.
- **Grouping and row blocks.** Unchanged: the group header logic reads the item's group value as for any row,
  and a full-width row inside a block moves with it. Documented as working, not as a recommended mix.
- **Placeholder.** An item that is still null (paging) is a placeholder row, as today.

### Where it plugs in

`TableRowItem` branches on `fullWidthRows?.isFullWidth(item)` before rendering cells; the parameter travels the
same path as `rowEmbedded` (`Table` → `TableBodySection` → `TableBody` / `TableBodyEmbedded` → `RowUnit` →
`TableBodyRow` → `TableRowItem`, and the viewport prefetcher). Keyboard navigation gets a predicate "row has
cells" from the same config.

## Tests (commonTest, Compose UI test)

1. A full-width item shows its content and no cell of any column; other rows keep their cells.
2. Its width equals the viewport and it does not move when the table scrolls horizontally.
3. Content taller than the row height grows the row, in fixed and dynamic modes.
4. A button inside the content receives the click; `onRowClick` is not called.
5. Arrow down from the row above lands on the row below; the full-width row is never selected.
6. Semantics: no cell `collectionItemInfo` on the full-width row; its content is reachable.
7. `rowEmbedded` is not drawn for it; `EditableTable` does not start editing on it.
8. Paged and embedded tables render it.

## Documentation and release

- Guide `docs/content/guides/full-width-rows.md` (with a tree example: flatten, collapse, indentation), linked
  from the guides index and `mkdocs.yml`; a line in the core API reference.
- `CHANGELOG.md` "Unreleased": "Added: `FullWidthRows` …"; the release commit turns it into 3.12.0.
- Release as for 3.11.0: a release PR (version, date, changelog, installation docs), merged by the maintainer,
  then the `v3.12.0` tag runs the Maven Central publish.

## Left to the builder

Exact parameter order beyond "after `rowEmbedded`", internal names, how navigation finds the next row with cells
(a scan through `itemAt` bounded by the item count), sample app screen (optional).
