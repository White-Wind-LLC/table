# Full-width rows

A **full-width row** is an item you draw yourself instead of as cells: one row as wide as the table's
viewport, with your own content. Use it for items that carry their own controls — a collapsible tree
heading between data rows, a section title, a note. You tell the table which items they are with a
`FullWidthRows` passed as `fullWidthRows` to `Table`, `EditableTable`, or the
[table-paging](../modules/table-paging.md) adapter:

```kotlin
@Stable
public class FullWidthRows<T>(
    /** Whether [item] is drawn as a full-width row rather than as cells. */
    public val isFullWidth: (item: T) -> Boolean,
    /** The row's content, laid out in a box as wide as the viewport; `rowIndex` is the item's index in the table. */
    public val content: @Composable (rowIndex: Int, item: T) -> Unit,
    /** How these rows pin to the top while their section scrolls; null pins nothing. See "Pinning" below. */
    public val sticky: StickyFullWidthRows<T>?,
) {
    /** Full-width rows that scroll with the other rows and never pin. */
    public constructor(
        isFullWidth: (item: T) -> Boolean,
        content: @Composable (rowIndex: Int, item: T) -> Unit,
    )
}
```

`sticky` has no default value: the two-argument constructor is the one that pins nothing.

Hold the instance in `remember`: it compares by identity, so a fresh instance per recomposition stops
the table from skipping. `isFullWidth` is asked for every loaded item each time its row composes, so
keep it cheap. A paging placeholder (an item still `null`) is never asked.

!!! note "Grouping instead?"
    A heading that only names a group of rows, one level deep, is what [Data grouping](grouping.md)
    does: use `groupBy` there. Full-width rows are for headings you own: several levels, your own
    expand/collapse state, your own controls.

## Example: a collapsible tree

The items are a flat list of nodes. The table has no notion of a tree: you flatten it, leaving out
the children of a collapsed section.

```kotlin
data class Person(val id: String, val name: String)
data class Section(val id: String, val title: String, val people: List<Person>, val children: List<Section>)

sealed interface Node {
    /** Stable across expand and collapse, unlike the node's position. */
    val key: String

    data class Heading(val id: String, val title: String, val depth: Int, val expanded: Boolean) : Node {
        override val key: String get() = "section:$id"
    }

    data class Item(val person: Person, val depth: Int) : Node {
        override val key: String get() = "person:${person.id}"
    }
}

fun flatten(sections: List<Section>, collapsed: Set<String>): List<Node> = buildList {
    fun visit(section: Section, depth: Int) {
        val expanded = section.id !in collapsed
        add(Node.Heading(section.id, section.title, depth, expanded))
        if (expanded) {
            section.people.forEach { add(Node.Item(it, depth + 1)) }
            section.children.forEach { visit(it, depth + 1) }
        }
    }
    sections.forEach { visit(it, 0) }
}

enum class NodeColumn { Name }
```

Draw the headings as full-width rows, and indent by depth both in the heading content and in the first
column's cell, so the two line up. Every toggle shifts the positions of the rows below it, so give the
table a `rowKey` that follows the node, not its index:

```kotlin
@Composable
fun SectionTree(sections: List<Section>) {
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    val nodes = remember(sections, collapsed) { flatten(sections, collapsed) }

    val columns = remember {
        tableColumns<Node, NodeColumn, Unit> {
            column(NodeColumn.Name, valueOf = { node -> (node as? Node.Item)?.person?.name.orEmpty() }) {
                header("Name")
                cell { node, _ ->
                    // Only items reach a cell: headings are full-width rows.
                    if (node is Node.Item) {
                        Text(node.person.name, Modifier.padding(start = (node.depth * 16).dp))
                    }
                }
            }
        }
    }
    val state = rememberTableState(columns = NodeColumn.entries.toImmutableList())

    val fullWidthRows = remember {
        FullWidthRows<Node>(
            isFullWidth = { it is Node.Heading },
            content = { _, node ->
                val section = node as Node.Heading
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (section.expanded) "Collapse" else "Expand",
                        ) {
                            collapsed =
                                if (section.id in collapsed) collapsed - section.id else collapsed + section.id
                        }
                        .semantics {
                            heading()
                            stateDescription = if (section.expanded) "Expanded" else "Collapsed"
                        }
                        .padding(start = (section.depth * 16).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The state is announced above; the glyph only draws it.
                    Text(if (section.expanded) "\u25BE " else "\u25B8 ", Modifier.clearAndSetSemantics {})
                    Text(section.title)
                }
            },
        )
    }

    Table(
        itemsCount = nodes.size,
        itemAt = { nodes.getOrNull(it) },
        state = state,
        columns = columns,
        rowKey = { node, index -> node?.key ?: index },
        fullWidthRows = fullWidthRows,
    )
}
```

## Behavior

**Layout**

- The width is the viewport's. The row stays put when the table scrolls horizontally (mirrored in RTL),
  so a heading never scrolls out of sight.
- The height is that of the content, at least `TableDimensions.rowHeight`. It is reported like any
  row's height.
- The content is measured to fill the row: shorter or narrower content is stretched to the row's
  size, so a background, a click target or a hover highlight on its root covers the whole row. Align
  what is inside it yourself, e.g. `verticalAlignment = Alignment.CenterVertically` on a `Row`.
- The table's row style applies as for any row.

**Input**

- A full-width row is never drawn as selected, and the table attaches no row click, long click or
  context menu to it. `content` handles its own input.
- `rowEmbedded` is not drawn for it.
- "Check all" in `SelectionMode.Multiple` checks every row, full-width rows included: filter
  `state.selection.checkedIndices` with your own predicate, e.g. `isFullWidth` of the item at each index.

**Accessibility**

- It is one node for screen readers, with `collectionItemInfo` spanning all the columns, and no cell
  nodes.

**Keyboard**

- Arrow keys, `PageUp`/`PageDown`, `Home`/`End` and "commit and move down" in an `EditableTable` skip
  full-width rows: they land on rows with cells.
- `↑` from the first row with cells goes to the header when only full-width rows are above it.
- While focus is inside a full-width row, on a text field or a button of `content`, its keys go to
  that control: the table neither moves the selection nor starts an edit until focus leaves the row.

## Pinning

Headings can stay at the top of the table while the rows of their section scroll under them. Pass
`sticky` and tell the table the **level** of each heading: 0 for the outermost, a larger number for
each level below. There are two modes.

**Stacked**: every open level is a pinned header of its own, outermost on top, drawn with the same
`content` as the row.

```kotlin
FullWidthRows<Node>(
    isFullWidth = { it is Node.Heading },
    content = { rowIndex, node -> /* as above */ },
    sticky = StickyFullWidthRows.Stacked(level = { (it as Node.Heading).depth }),
)
```

**Merged**: one pinned header for all open levels, which you draw from the open headings, outermost
first: a breadcrumb, for example.

```kotlin
sticky = StickyFullWidthRows.Merged(
    level = { (it as Node.Heading).depth },
    content = { headings ->
        Text(
            text = headings.joinToString(" \u203A ") { (it.item as Node.Heading).title },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    },
)
```

Each entry of `headings` is a `StickyFullWidthRow` with the heading's `item`, its `rowIndex` in the
table and its `level`.

**Levels**

- A full-width row with a level is a heading. Its section runs until the next heading of the same or
  a lower level; a deeper heading opens a section inside it.
- The table has no tree: it finds the open headings by walking back through the list from the top of
  the viewport. So list a section's own rows before its sub-sections, as `flatten` above does, and
  give the outermost headings level 0, where the walk stops.
- `level` returning `null` makes a full-width row that never pins and closes no section: a note
  between rows, for example.
- `level` is asked often, only for items `isFullWidth` accepted: keep it cheap.
- Rows before the first heading belong to no section: nothing is pinned over them, and a merged
  header is not drawn there.
- The first time a section is on screen the table reads every row from the top of the viewport back
  to the section's heading. It remembers the answer while the rows stay the same, but in a section of
  many thousands of rows that first read is long: split such a section with a sub-heading where you
  can.

**Behavior**

- A heading pins once its row has scrolled above its place at the top; at rest nothing is drawn twice.
- Stacked: the next heading of the same or a lower level pushes the pinned one out, and takes its
  place. Merged: the header stays where it is and its content changes as headings pass under it; it is
  as tall as its content, at least `TableDimensions.rowHeight`.
- In a table too short for every open heading, the stack pins the outermost ones that leave one row
  in view.
- Pinned headings keep still when the table scrolls horizontally, and take clicks like the rows do.
- A pinned heading is a second composition of the row's `content`: state it `remember`s is not shared
  with the row. Keep what a heading shows, such as the collapsed set, outside `content`.
- A pinned heading goes by the `rowKey` of its row. With a key that follows the item, it keeps its
  own state and the focus inside it when rows are added or removed above it; with the default key,
  the index, it is composed anew.
- Screen readers do not see pinned headings; the rows themselves are in the list. The exception is a
  pinned heading that holds the keyboard focus, on a button reached with `Tab` for example: it is
  announced for as long as the focus stays in it.

**Collapsing from a pinned heading**

When a section is collapsed from its pinned heading, the heading's own row is above the viewport. The
table does not scroll by itself: bring the row back with `ensureRowFullyVisible`, which stops below
whatever is pinned above that row.

```kotlin
val scope = rememberCoroutineScope()
val density = LocalDensity.current

fun toggle(section: Node.Heading, rowIndex: Int) {
    val collapsing = section.id !in collapsed
    collapsed = if (collapsing) collapsed + section.id else collapsed - section.id
    if (collapsing) scope.launch { ensureRowFullyVisible(rowIndex, verticalState, state, density) }
}
```

**Keyboard**

- A row reached with the arrow keys or `PageUp` stops below the pinned headings, and a page counts only
  the rows that are not under them.
- While focus is inside a pinned heading, its keys go to the control that holds it, as in the row. If
  that heading scrolls away, the focus goes back to the table.
- `PageUp`/`PageDown` take a page by height, so a row taller than the others is not passed over.

**Limits**

- Nothing pins in an embedded table (`embedded = true`): it has no viewport of its own.
- Nothing pins while [row blocks](row-blocks.md) are active, or while `rowReorderEnabled` is on.
- The table reads rows above the viewport to find the open headings. With a lazy source, reading must
  not load: pass `peekItemAt`, which returns a row only if it is already loaded. The
  [table-paging](../modules/table-paging.md) adapter does this for you; a heading on a page that is not
  loaded does not pin until it is.
- For the same reason a heading can unpin in the middle of its section: a pager that keeps a window
  of pages drops the heading's page once the user has scrolled far enough below it, and the table
  then finds no heading above the rows on screen. It pins again when the page is back. Keep enough
  pages loaded to span your longest section if the heading must stay.

## Combining with other features

- **Grouping** (`groupBy`) and [row blocks](row-blocks.md) work as before; a full-width row is one more
  item in the list they see.
- **Pinning with grouping**: pinned headings sit under the sticky group header, and a group boundary
  closes every level: a heading never stays pinned over the rows of the next group.
