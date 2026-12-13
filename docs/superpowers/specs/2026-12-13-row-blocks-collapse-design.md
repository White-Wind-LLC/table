# Row blocks: collapse a block to its header

**Status:** approved (backlog ticket #5, issue #184).

## Intent

A list with a few large blocks cannot be reordered at block level without scrolling through every
row. A block must collapse to its header band and expand again, while still dragging as a whole and
still accepting drops next to it. The caller cannot emulate this by removing the rows from `items`:
a block with no rendered rows has no header and no drop anchors.

## Goals

- Collapse / expand a block from its header; the state is owned by the caller, survives updates of
  the row list, and supports "collapse all" / "expand all".
- A collapsed block drags as a whole from the header handle; `RowBlockMove.movedKeys` names every
  row of the block present in the rendered list, collapsed ones included.
- Drops before / after a collapsed block land before / after the whole block (unit-level swap).
- Rows of a collapsed block are not composed, are skipped by keyboard navigation and the offscreen
  height prefetcher, and take no part in within-block reorder (nothing is rendered to drag).
- `blockHeader` keeps receiving the full row range, so a collapsed header can show a count.

## Non-goals

- No persistence (`rememberSaveable`): block ids are `Any`, the caller persists if needed.
- No change to selection: a selected / checked row that becomes hidden stays selected; select-all
  still covers hidden rows (the library has no range selection).
- No built-in chevron: the header content draws its own from `RowBlockHeaderScope`.

## Approaches

1. **State holder `RowBlockCollapseState`** passed as `RowBlocks(collapse = …)` — *picked*.
   Snapshot-backed, so recomposition is guaranteed; creatable in composition
   (`rememberRowBlockCollapseState()`) or in a ViewModel (public constructor).
2. Predicate + callback on `RowBlocks` — flexible, but a predicate over non-snapshot state silently
   never updates the UI.
3. `collapsedBlocks: Set<Any>` parameter on `Table` / `EditableTable` / paging `Table` — fully
   controlled, but widens three signatures, and a `Set` inside `RowBlocks` is impossible because a
   new `RowBlocks` instance resets the drag state.

## Design

```kotlin
@Stable
public class RowBlockCollapseState(initiallyCollapsed: Set<Any> = emptySet()) {
    public val collapsedIds: Set<Any>
    public fun isCollapsed(blockId: Any): Boolean
    public fun setCollapsed(blockId: Any, collapsed: Boolean)
    public fun toggle(blockId: Any)
    public fun collapseAll(blockIds: Iterable<Any>)
    public fun expandAll()
}

@Composable
public fun rememberRowBlockCollapseState(initiallyCollapsed: Set<Any> = emptySet()): RowBlockCollapseState

RowBlocks(..., collapse: RowBlockCollapseState? = null)

interface RowBlockHeaderScope : TableItemScope {
    val isCollapsed: Boolean          // false when collapsing is not configured
    fun toggleCollapsed()             // no-op when collapsing is not configured
}
```

- **A block without `blockHeader` never collapses** (decided): it would otherwise be an invisible
  band the user cannot expand.
- `RowUnit` draws the header and skips the rows when its block is collapsed; the band keeps its
  bottom gap rules.
- `RowBlocksState` exposes `isCollapsedAt(viewIndex)`; the table root publishes a
  `TableState.rowHidden` predicate (plain field, like `rowHasCells`) used by `rowHasCells`, the
  prefetcher (skips hidden rows) and `estimatedUnitHeight` (a collapsed unit estimates one row
  height for its header).
- Drag needs no change: units are unchanged, `settle()` builds `movedKeys` from the full run.
- `RowBlockMove.movedKeys` KDoc: keys of the moved rows in the rendered list — collapsed rows
  included, rows filtered out excluded (`applyRowBlockMove` relocates those by `blockOf`).

## Left to the builder

Header scope wiring, tests (state unit tests, Compose UI tests for collapse/expand, drag of a
collapsed block, drops beside it in both directions), the guide section, the sample chevron.
