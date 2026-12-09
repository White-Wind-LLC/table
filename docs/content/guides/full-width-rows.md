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
)
```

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
data class Person(val name: String)
data class Section(val id: String, val title: String, val people: List<Person>, val children: List<Section>)

sealed interface Node {
    data class Heading(val id: String, val title: String, val depth: Int, val expanded: Boolean) : Node
    data class Item(val person: Person, val depth: Int) : Node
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
column's cell, so the two line up:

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
                val heading = node as Node.Heading
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            collapsed =
                                if (heading.id in collapsed) collapsed - heading.id else collapsed + heading.id
                        }
                        .padding(start = (heading.depth * 16).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (heading.expanded) "\u25BE " else "\u25B8 ")
                    Text(heading.title)
                }
            },
        )
    }

    Table(
        itemsCount = nodes.size,
        itemAt = { nodes.getOrNull(it) },
        state = state,
        columns = columns,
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
- The table's row style applies as for any row.

**Input**

- A full-width row is never drawn as selected, and the table attaches no row click, long click or
  context menu to it. `content` handles its own input.
- `rowEmbedded` is not drawn for it.

**Accessibility**

- It is one node for screen readers, with `collectionItemInfo` spanning all the columns, and no cell
  nodes.

**Keyboard**

- Arrow keys, `PageUp`/`PageDown`, `Home`/`End` and "commit and move down" in an `EditableTable` skip
  full-width rows: they land on rows with cells.
- `↑` from the first row with cells goes to the header when only full-width rows are above it.

## Combining with other features

- **Grouping** (`groupBy`) and [row blocks](row-blocks.md) work as before; a full-width row is one more
  item in the list they see.
- **Pinning**: full-width rows do not pin (sticky) while scrolling. This is planned separately.
