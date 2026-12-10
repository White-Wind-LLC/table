# table-paging

The `table-paging` module provides an adapter on top of the core table for `PagingData` (`ua.wwind.paging`).

```kotlin
@Composable
fun PeoplePagingTable(paging: PagingData<Person>) {
    Table(
        items = paging,
        state = state,
        columns = columns,
    )
}
```

## Filter chips

The paged `Table` takes the same `filterChips: TableFilterChipStyle<C>` as the core table and passes it
through, so colors, `unknownTitle`, `unresolvedTitle` and the `chip` renderer apply to the active filters
row and the group popover of a paged table too — see [table-core](table-core.md).

## Load states

The paged `Table` renders every `LoadState` it receives:

| Situation | Slot | Default |
|---|---|---|
| no rows yet, first ones loading (`items == null`, or size 0 and `Loading`) | `loadingContent` | centred progress indicator |
| no rows, the first load failed | `errorContent` | "Couldn't load data" + **Retry** |
| loaded, no rows | `emptyContent` | "No data" / "No results" (see [Empty state](../guides/filters.md#empty-state)) |
| rows on screen, the ones being looked at still loading after 400 ms | `loadingIndicator` | linear progress bar under the header |
| rows on screen, loading the ones being looked at failed | `errorBar` | "Couldn't load some rows" + **Retry** at the bottom |

The table reads only `loadState`, which since `paging-core` 2.4.0 covers the accessed position. Preloading
the rest of the window is reported in `prefetchState`, and the table ignores it: scrolling over cached
rows shows no indicator, and a failed preload shows no error bar until the user reaches those rows.

`errorContent` and `errorBar` receive a `PagedTableErrorScope` with the `error` and a `retry()` that
reloads the failed position. Pass `null` as `loadingIndicator` or `errorBar` to turn them off. All
text goes through the table's `StringProvider` (`UiString.PagingLoading`, `PagingLoadError`,
`PagingLoadMoreError`, `PagingRetry`).

While the error bar is shown it overlays the bottom of the rows (the last row, or an unpinned footer
scrolled into view).

Collect the pager with an initial `null` so the first frame shows the loading state:

```kotlin
val items by pager.flow.collectAsState(initial = null)
Table(items = items, state = state, columns = columns)
```

`handleLoadState` is deprecated and removed in 4.0; the table covers what it did.

## Row keys never move the pager

`PagingMap.get` is what tells a pager where the viewport is, and a lazy list asks for row keys over a
range far wider than the viewport — Compose's nearest range is 130 rows from the top of the list,
against the twenty or so on screen. A table that resolved a row to build each key therefore reported
a viewport that wide, and the pager streamed and cached around it: with a window narrower than the
range being read, the two ends evicted each other and the table reloaded forever.

Nothing to configure — the adapter keys rows without touching the accessor the pager acts on:

- the default positional key needs no row at all;
- a `rowKey` of your own is answered from the rows already loaded in the paging map, so it sees
  exactly what the accessor would return, minus the access.

Keying the list no longer reports a viewport at all. The other half of that loop was a pager bug and
is fixed in `paging-core` 2.3.1 ([paging-kmp#45](https://github.com/White-Wind-LLC/paging-kmp/issues/45));
either fix alone stops the reload loop, and `table-paging` is built against 2.4.0.

## Pinned full-width rows

[Pinned full-width rows](../guides/full-width-rows.md#pinning) work in a paged table. To find the
open headings the table reads rows above the viewport; the adapter answers those reads from the rows
already loaded, like the keys above, so pinning never moves the pager. A heading on a page that is
not loaded pins once the page arrives.

The other side of this: a heading unpins in the middle of its section when the pager drops its page.
A pager keeps a window of pages around the viewport; deep in a long section the heading's page falls
out of that window, the table finds no heading above the rows on screen, and the pinned header goes
away until the page is loaded again. If a heading must stay pinned over its whole section, keep
enough pages loaded to span your longest section.

## Row blocks

The adapter forwards the same `rowBlocks: RowBlocks<T>?` parameter as the core table, with the same
declaration and the same commit event — see the
[row blocks guide](../guides/row-blocks.md).
What differs is what paging can and cannot know:

- **Bands derive over loaded runs.** Block extents are derived from loaded adjacent rows on each
  snapshot; an unloaded placeholder breaks a run, so a partially loaded block renders a partial
  band that extends as its pages arrive.
- **Display-only without `onCommit`.** Blocks render their bands; nothing drags as a block.
- **Paged drop policy.** With `onCommit` set, a drop commits only when the landing neighbours are
  loaded — their keys anchor the move. Against a placeholder the gesture cancels and the block
  snaps back to its origin; no event is emitted. Holding the drag over the landing spot is the
  natural retry: rendering the placeholders there is what makes their page load. Pages loading
  under the held pointer do not cancel the gesture.
- **A partially loaded block drags as its loaded fragment.** `RowBlockMove.movedKeys` carries
  loaded members only.
- **No client-side list apply.** `applyRowBlockMove` needs the materialized source list, which a
  paged consumer does not hold. The commit event is semantic — `blockId` plus key anchors — so
  forward it to your data layer and apply the move there by `blockId`: the data layer knows full
  block membership, including rows the client never loaded.

The adapter call has the same shape as the core table; only `onCommit` differs — it forwards to the
data layer instead of applying to a local list:

```kotlin
val rowBlocks =
    remember {
        RowBlocks<Person>(
            blockOf = { it.teamId },
            // No materialized list for applyRowBlockMove: the data layer relocates the whole
            // block by move.blockId — it knows full membership, including rows never loaded
            // here — and the new order arrives back as refreshed pages.
            onCommit = { move -> viewModel.moveBlock(move) },
            blockHeader = { blockId, _ -> Text(blockId.toString()) },
        )
    }

Table(
    items = paging,
    state = state,
    columns = columns,
    // Placeholder keys must not collide with loaded ids, so namespace the fallback.
    rowKey = { person, index -> person?.id?.toString() ?: "_$index" },
    rowBlocks = rowBlocks,
)
```

As in the core table, blocks require a stable `rowKey` (the default positional key triggers a
warning), and `RowBlocks` should be held in `remember`.

## Compose stability

`paging-core` is built without the Compose compiler plugin — that is what keeps it usable from
plain Kotlin and free of a Compose runtime dependency. The compiler only infers stability for
classes it compiles itself, so left alone it treats `PagingData` and everything around it as
**unstable**, and strong skipping then compares such a parameter by instance instead of by value.
The pagers publish a fresh snapshot per state change, so a composable taking one recomposes on
every emission however little of the window actually changed.

`table-paging` declares those types stable for its own compilation, so the `Table` overloads above
are already covered. A stability configuration only governs the module doing the compiling, so if
your own composables take a `PagingData` — a screen, a view-model-bound wrapper, a `LazyColumn`
using the deprecated `handleLoadState` — you need the same file in your build.

`paging-core` ships it as
[`compose_compiler_config.conf`](https://github.com/White-Wind-LLC/paging-kmp/blob/main/compose_compiler_config.conf)
since 2.3.0. Copy it into your repository and point the Compose compiler at it from every module
that touches a pager:

```kotlin
composeCompiler {
    stabilityConfigurationFiles.add(
        rootProject.layout.projectDirectory.file("compose_compiler_config.conf"),
    )
}
```

Your row type still has to be stable in its own right for a row to be skippable, which it is by
default for a `data class` of `val`s compiled in your own module. To check what the compiler makes
of it, set `composeCompiler { reportsDestination.set(...) }` and read the generated
`*-composables.txt`: `items` should read `stable items: PagingData<T>?`.
