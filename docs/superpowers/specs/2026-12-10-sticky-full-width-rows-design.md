# Sticky full-width rows — design

## Intent

Full-width rows (3.12.0) let an app draw a tree inside a table: headings across the whole row between the data
rows. They scroll away with the rows, so in a long section the user no longer sees which section the rows on
screen belong to. Grouping through `groupBy` keeps its one header pinned; a tree built from full-width rows has
several levels and gets nothing.

This change lets full-width rows pin to the top of the table while their section is on screen. A tree has
levels, and apps want one of two looks, so both are supported:

- **Stacked**: every level adds its own pinned header under the previous one.
- **Merged**: one pinned header; the app draws it from the list of open levels (a breadcrumb such as
  `B-01-03 › PAL-000123 › BOX-000431`).

The first consumer is a warehouse client showing an inventory count as cell › pallet › box in a wide table.

## Goals

- An app gives each full-width row a level and picks a mode; the table pins the open headings while scrolling.
- Works in `Table` (both overloads), `EditableTable` and the paged `Table`, in fixed and dynamic row height
  modes, in LTR and RTL, with horizontal scrolling.
- Pinned headings stay interactive: a chevron, menu or button inside one works as in the row itself.
- Keyboard navigation accounts for the area the pinned headings cover.
- A demo in the sample app shows a tree with such headings in both modes.
- Source compatible, default off. Lands under "Unreleased": the next release is cut separately.

## Non-goals and anti-goals

- No pinning in an embedded table (`embedded = true`): it has no viewport of its own. The parameter is accepted
  and the rows draw as plain full-width rows. Decided with the maintainer.
- No tree model, collapse state or parent links in the table. The app still flattens its tree; the table derives
  the open headings from levels and list order only.
- No change to how `groupBy` pins its header, beyond the keyboard fix below.
- Pinning must not add nodes for screen readers, and must not change the body's row count or row positions.
- A table that does not pass `sticky` must behave exactly as in 3.12.0, including the reads it makes of `itemAt`.

## Constraints

- The lazy list is indexed by drag units. Pinning needs one lazy item per row, which holds whenever row blocks
  are not active.
- `itemAt` of the paged table tells the pager a row is being viewed (`PagingMap.get` calls `onGet`). Reading
  rows far above the viewport through it would move the pager's window, so those reads need a path that does not
  load. `PagingMap.values` is public and gives one.
- A heading's height is its content's. The height of a pinned copy is known only after it has composed once;
  `TableState.rowHeightsPx` already holds the height of every row that has been laid out.

## Approaches

How the table learns which headings are open above the top row decides the public API.

1. **Level + backward scan (picked).** The app gives `level(item)` for a full-width row; the table walks back
   through the list to the nearest heading of each shallower level. One lambda for the app, and the row's own
   `content(rowIndex, item)` draws the pinned copy because the heading's index is known. Costs: the walk reads
   rows above the viewport, and in a paged table a level whose heading is not loaded does not pin.
2. **The app gives the path.** `path(item): List<T>` for every row. Exact and scan-free, also for paged data,
   but the app has to keep the ancestor chain in every node, path elements must equal list rows, and the pinned
   heading's index is unknown, so `content` cannot be reused. Rejected by the maintainer in favour of 1.
3. **Multi-level `groupBy`**, or `LazyColumn.stickyHeader`. The first ties headings to column values (rejected
   already in the 3.12.0 design); the second pins a single header. Neither fits.

The pinned headings are drawn as copies in a layer over the rows, as the `groupBy` header is today
(`GroupStickyOverlay`).

## Design

### Public API

```kotlin
@Stable
public class FullWidthRows<T>(
    public val isFullWidth: (item: T) -> Boolean,
    public val content: @Composable (rowIndex: Int, item: T) -> Unit,
    /** How full-width rows pin to the top while their section scrolls; null (the default) pins nothing. */
    public val sticky: StickyFullWidthRows<T>? = null,
)

/** Pins full-width rows to the top of the table while the rows of their section are on screen. */
@Stable
public sealed class StickyFullWidthRows<T> {
    /**
     * The level of a full-width row in the app's tree: 0 for the outermost headings, a larger number for each
     * level below. Null for a row that never pins; such a row does not close any section either.
     * Asked only for items `isFullWidth` accepted.
     */
    public abstract val level: (item: T) -> Int?

    /** Every open level is a pinned header of its own, outermost on top, drawn with the row's `content`. */
    public class Stacked<T>(override val level: (item: T) -> Int?) : StickyFullWidthRows<T>()

    /** One pinned header for all open levels, drawn by [content] from the open headings, outermost first. */
    public class Merged<T>(
        override val level: (item: T) -> Int?,
        public val content: @Composable (headings: ImmutableList<StickyFullWidthRow<T>>) -> Unit,
    ) : StickyFullWidthRows<T>()
}

/** An open heading: a full-width row, where it sits in the table and its level. */
@Immutable
public class StickyFullWidthRow<T>(public val rowIndex: Int, public val item: T, public val level: Int)
```

- The two-argument constructor of `FullWidthRows` stays, so code compiled against 3.12.0 keeps linking.
- A new optional parameter on the three core entry points, right after `embedded` (in `EditableTable` that is
  before the edit callbacks, so a trailing-lambda `onEditCancel` keeps compiling; a positional call past
  `embedded` must name its arguments, as with `fullWidthRows` in 3.12.0):
  `peekItemAt: ((index: Int) -> T?)? = null` — the row at `index` if it is already loaded, without asking the
  source to load it. The table reads rows outside the viewport through it; null means `itemAt`. The paged `Table`
  passes `items.data.values[index]`; apps with their own lazy loader can pass theirs. *(Builder's call, see
  "Calls made".)*

### Which headings are open

A full-width row with a non-null level is a **heading**. A heading of level L opens a section that runs until
the next heading of level ≤ L, or the end of the list. The **open headings** at a row are found by walking back
from it (the row itself included when it is a heading): take a heading whenever its level is lower than every
level taken so far; stop at a heading of level ≤ 0, at row 0, at a row that is not loaded, and at a group
boundary (below). Levels need not be contiguous: only their order matters.

Consequences, to be documented in the guide:

- A plain row after a nested section, with no heading in between, counts as part of that nested section. A
  flattened tree should list a section's own rows before its sub-sections, as the guide's example does.
- The walk is as long as the distance to the outermost heading, so the outermost pinned level should be 0.
- The walk re-runs when the row at the top changes or the data it read changes, not on every scroll frame.

### Stacked mode

- Slots are laid out downwards from the top of the rows area (under the `groupBy` header when there is one).
  Slot k holds the k-th open heading of the row that lies under the top edge of that slot.
- A heading pins once its own row has scrolled above its slot, even by a pixel. A heading resting exactly in its
  slot is not copied: the row itself is there.
- A pinned heading is pushed up by the next heading of the same or a shallower level: its bottom never goes
  below that heading's top. Pushed entirely out of its slot, it is not drawn. So a new sibling pushes one header
  out, and a new parent-level heading pushes out the deeper headers first, then its own level.
- If the open headings under a slot no longer start with the headings already pinned above it (the section of a
  pinned heading is ending), nothing deeper pins.
- Each pinned header is the row's `content(rowIndex, item)` in a container with the row's style
  (`TableCustomization.resolveRowStyle`), viewport-wide, at least `rowHeight` tall and growing with the content,
  followed by the row divider when `showRowDividers` is on. Shallower headers draw above deeper ones.

### Merged mode

- One pinned header at the top of the rows area, drawn by `Merged.content`.
- The header appears when a heading is open at the top edge of the rows area: a heading whose row has scrolled
  above that edge, even by a pixel. So at rest nothing covers the first heading.
- While the header is shown, it lists the headings open at its **bottom** edge: a heading joins as soon as its
  row starts to go under the header, and a section that ends there leaves. A heading is therefore never hidden
  under the header without being listed in it. The bottom edge is the header's last measured height (`rowHeight`
  before the first measure).
- Whether the header shows at all depends only on the top edge, never on its own height, so it cannot flicker
  on and off. A header that gets shorter when a level joins must not flip-flop either: a heading that has joined
  stays until its row is back below the edge it joined at.
- The content changes in place: nothing is pushed out. Decided with the maintainer: a push on every nested
  heading would make the header jump.
- With no open heading at the top edge (rows before the first heading), or none at the bottom edge (a group
  boundary under the header), nothing is drawn.
- The container is viewport-wide, at least `rowHeight` tall, on the table's row container colour, followed by
  the row divider when `showRowDividers` is on. The app owns everything inside.

### Common behaviour

- **Horizontal scroll and RTL.** Pinned headers keep still while the table scrolls sideways, like full-width
  rows.
- **Opaque.** A pinned header is drawn over the table's row container colour, so rows never show through a
  translucent row style.
- **Input.** Pointer input reaches the pinned copy. While focus is inside one, keys stay with its control, as
  for a full-width row (`fullWidthRowFocusOwner`). The table attaches no click of its own.
- **Semantics.** The layer is hidden from accessibility (`clearAndSetSemantics {}`), like the `groupBy` sticky
  header: the rows themselves are in the list. Pinning adds no nodes.
- **Local state.** A pinned copy is a second composition of `content`: state held in `remember` inside it is not
  shared with the row. Apps hoist what both must show (the guide says so).
- **Heights.** A slot's height is the measured height of its copy; before the first measure it is the row's
  known height (`rowHeightsPx`) or `rowHeight`. The copy reports its height like the row does.
- **Data changes.** Collapsing, expanding, a new `itemAt`, a snapshot-backed list and a row that finishes loading
  all recompute the pinned headings.

### Where pinning is off

- `embedded = true`.
- Row blocks are active (a lazy item then holds several rows). Documented; a debug warning in the style of
  `WarnRowBlocksMisuse`.
- The row-reorder interaction lock, as for the `groupBy` header.

### With `groupBy`

The `groupBy` sticky header keeps its place at the top; pinned full-width headings start under it. A group
boundary closes every level: the walk stops at the first row of a group, and the inline group header of the next
group pushes the stacked headers out like a level-0 heading (in merged mode the header goes away when the row at
the edge belongs to the next group). The first row of a group shares its lazy item with the inline group header,
so its top is the item's offset plus that header.

### Keyboard

- The area covered by pinned headers (the `groupBy` header included) is kept in `TableState` as the pinned top
  inset.
- `ensureRowFullyVisible` brings a row fully into view **below** the inset that applies to that row: the
  `groupBy` header plus, in stacked mode, the headings open above the row; in merged mode the merged header when
  any heading is open above it. Unknown heights are estimated, then corrected once laid out. Every branch
  honours the inset, the jump to a row far above included, and the target may be a full-width row: a heading
  lands right under its pinned ancestors, in its own slot.
- **Collapsing from a pinned copy.** The collapsed heading's row is above the viewport, and the list would show
  whatever follows the section. The table does not scroll by itself; the app calls the public
  `ensureRowFullyVisible(rowIndex, …)` after its toggle, which is a no-op when the heading is already in view.
  The guide and the sample demo do so.
- PageUp/PageDown count the rows fully visible below the current inset, so a page never skips rows hidden under
  the pinned headers.
- This also fixes today's `groupBy` behaviour, where a row reached with ↑ or PageUp lands under the sticky group
  header.

### Paged table

The walk uses `peekItemAt`, so it never asks the pager for rows above the viewport and stops at the first row
that is not loaded: only headings found before that row pin. A pager that drops pages far above the viewport
un-pins the headings on them. Documented as a limit of pinning in paged tables.

### Where it plugs in

- `StickyFullWidthRows.kt` next to `FullWidthRows.kt` (public API).
- A pure, UI-free part: the backward walk and the slot/offset computation, taking row geometry and heights as
  plain values, so it is unit-tested without Compose.
- `StickyFullWidthOverlay` next to `GroupStickyOverlay`, called from `TableBodySection` for a non-embedded
  table; it reads `LazyListState.layoutInfo` in a `snapshotFlow` / derived state, like the group overlay.
- The full-width row container in `TableRowItem.kt` is shared by the row and its pinned copy.
- `ViewportUtils.kt` and `KeyboardNavigation.kt` read the pinned top inset.

## Tests

Pure (commonTest):

1. Open headings: nested levels, skipped levels, a null level is transparent, the walk stops at level 0, at an
   unloaded row and at a group boundary.
2. Stacked layout: slots, pin threshold, push by a sibling, push by a shallower heading, a header pushed out of
   its slot is dropped, nothing deeper pins once the prefix breaks.

Compose UI (commonTest; pinned copies are told apart by `LocalPinnableContainer.current == null`, as in
`GroupStickyOverlayOffsetTest`):

3. Stacked: scrolled into a nested section, each level sits in its slot; at rest nothing is copied.
4. Stacked: offsets while a sibling and while a parent-level heading push.
5. Merged: `content` gets the open headings outermost first; nothing is drawn at rest or before the first
   heading; a nested heading joins when its row reaches the header's bottom edge and is never covered without
   being listed; the header changes in place.
6. Pinned headers keep still on horizontal scroll, in LTR and RTL; width equals the viewport.
7. A button inside a pinned copy receives the click; collapsing from it recomputes the headings, and
   `ensureRowFullyVisible` then shows the collapsed heading under its pinned ancestors.
8. Semantics: the node tree is the same with and without pinning.
9. Keyboard: ↑ into a row under the pinned headers leaves it fully visible below them; PageDown/PageUp neither
   skip nor repeat rows; the same for a `groupBy` header alone.
10. With `groupBy`: headings stack under the group header; a group boundary closes them.
11. Dynamic row height and a heading taller than `rowHeight`: slots follow the measured heights.
12. Paged table: headings pin from loaded rows; rows above the viewport are not requested from the pager; a
    heading on an unloaded page does not pin.
13. Embedded table and a table with active row blocks: rows draw, nothing pins.
14. `EditableTable`: focus inside a pinned copy keeps its keys; no edit starts.
15. No `sticky`: `itemAt` reads are unchanged from 3.12.0.

## Documentation and release

- `docs/content/guides/full-width-rows.md`: a "Pinning" section replacing "full-width rows do not pin" — both
  modes with the tree example, levels and the walk, the limits above (embedded, row blocks, paged, local state),
  and how to bring a heading collapsed from its pinned copy back into view (`ensureRowFullyVisible`).
  Grouping and table-paging guides: one line each. `docs/content/reference/core-api.md`: the new types.
- Sample app (asked for by the maintainer): a tree demo built from full-width rows — at least three levels of
  collapsible headings over data rows, wide enough to scroll sideways — with a switch between no pinning,
  stacked and merged, so both modes can be seen on desktop and in the web demo.
- `CHANGELOG.md`, a new "Unreleased" section: "Added" for `StickyFullWidthRows` and `peekItemAt`; "Fixed" for
  the keyboard under the `groupBy` header.
- No release in this change (decided by the maintainer: more changes are going into the next version). The
  version, installation and compatibility docs stay as they are.

## Calls made (to check while reading)

These were not decided in conversation; they are the author's calls.

1. `peekItemAt` as a new public parameter on the core tables, rather than a hidden channel between the paging
   adapter and the core. It follows `rowKeyAt`, which exists for the same reason.
2. Pinned copies are hidden from screen readers, as the `groupBy` header is.
3. Pinning is off while row blocks are active.
4. A heading pins once its row has scrolled past its slot (strictly), so nothing covers a heading at rest.
5. In merged mode the header appears by the top edge of the rows area and, once shown, lists the headings open
   at its bottom edge. Joining at the top edge only would hide a heading under the header without listing it —
   also as a resting state after ↑ onto the first row of a nested section.
6. A heading collapsed from its pinned copy is brought back into view by the app with the existing public
   `ensureRowFullyVisible`, which becomes aware of the pinned headers; the table does not scroll by itself.
7. In a paged table a partial chain pins (the headings found before the first unloaded row), rather than nothing.
8. The keyboard fix also applies to the `groupBy` sticky header alone.

## Follow-up after review

Decided while fixing the review's remarks; they refine the sections above.

1. **A copy goes by its row's key, not its index.** The overlay keys a stacked copy by `rowKey` / `rowKeyAt`, and
   hands it the item it read while measuring. A row added above a pinned heading then leaves the copy, its state
   and the focus inside it alone. With the default key, the index, the copy is composed anew.
2. **Slot heights are the overlay's own.** It remembers the height of every pinned copy by row key.
   `TableState.rowHeightsPx` is cleared on every change of the row count, so it only gives the first estimate.
3. **A focused pinned heading is announced.** Controls in a copy stay keyboard stops: a sighted keyboard user has
   no other way to them while the row is scrolled away, and Compose cannot take a subtree out of `Tab` order while
   keeping it focusable by pointer. So the overlay stays hidden from screen readers except for the heading that
   holds the focus, for as long as it holds it. This is the one case where pinning adds nodes.
4. **The table takes the focus back while measuring**, before the focused heading is let go, not in a coroutine
   afterwards: the keyboard is never without an owner, and a focus request made in between is not overridden.
5. **Merged: a heading that joined a taller header is held by its row.** When the header gets shorter by listing a
   heading, that heading's row keeps the list until it is under the header as drawn, or back below the edge it
   joined at. The bottom edge is otherwise always the measured height. Holding the old edge instead listed every
   later heading that reached it, while the header no longer reached that far.
6. **A jump asks for the inset again.** After `ensureRowFullyVisible` jumps to a row out of view, it waits a
   frame and re-reads the inset: the headings pinned over another section are measured only there.
7. **A page is a height.** `PageUp`/`PageDown` take the units that fit under the pinned headers, by their heights,
   instead of counting the units in view; a jump down asks the list for the target itself instead of summing
   estimated heights.

## Left to the builder

Internal names and file split; how the overlay measures and places the copies (a custom layout or offsets in a
graphics layer); whether the walk is recomputed in full or maintained incrementally; the exact estimate used for
the inset of a row not yet laid out; the wording of the debug warning; the look of the sample demo.
