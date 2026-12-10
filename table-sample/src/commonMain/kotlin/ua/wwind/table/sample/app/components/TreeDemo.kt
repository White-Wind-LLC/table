package ua.wwind.table.sample.app.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import ua.wwind.table.FullWidthRows
import ua.wwind.table.StickyFullWidthRow
import ua.wwind.table.StickyFullWidthRows
import ua.wwind.table.Table
import ua.wwind.table.interaction.ensureRowFullyVisible
import ua.wwind.table.sample.icon.SampleIcons
import ua.wwind.table.state.rememberTableState
import ua.wwind.table.tableColumns

private const val CELLS = 6
private const val PALLETS_PER_CELL = 3
private const val BOXES_PER_PALLET = 2
private const val GOODS_PER_PARENT = 4

/**
 * One row of the flattened warehouse tree: a heading when [level] is set (0 a cell, 1 a pallet, 2 a
 * box), else goods. [ancestors] are the ids of the headings it sits under, outermost first.
 */
private data class TreeNode(
    val id: String,
    val title: String,
    val level: Int? = null,
    val ancestors: List<String> = emptyList(),
    val quantity: Int = 0,
    val weightKg: Int = 0,
    val lot: String = "",
    val status: String = "",
)

private fun goods(
    path: String,
    ancestors: List<String>,
): List<TreeNode> =
    List(GOODS_PER_PARENT) { index ->
        val number = index + 1
        TreeNode(
            id = "item-$path-$number",
            title = "Item $path-$number",
            ancestors = ancestors,
            quantity = number * (path.length + 2),
            weightKg = number * 3 + path.length,
            lot = "LOT-${path.replace("-", "")}$number",
            status = if (number % 2 == 0) "Reserved" else "Available",
        )
    }

/** Cells holding goods of their own and pallets; pallets holding boxes; boxes holding goods. */
private fun warehouseTree(): List<TreeNode> =
    buildList {
        for (cell in 1..CELLS) {
            val cellId = "cell-$cell"
            add(TreeNode(cellId, "Cell $cell", level = 0))
            addAll(goods("$cell", listOf(cellId)))
            for (pallet in 1..PALLETS_PER_CELL) {
                val palletId = "pallet-$cell-$pallet"
                add(TreeNode(palletId, "Pallet $cell-$pallet", level = 1, ancestors = listOf(cellId)))
                for (box in 1..BOXES_PER_PALLET) {
                    val boxId = "box-$cell-$pallet-$box"
                    val boxAncestors = listOf(cellId, palletId)
                    add(TreeNode(boxId, "Box $cell-$pallet-$box", level = 2, ancestors = boxAncestors))
                    addAll(goods("$cell-$pallet-$box", boxAncestors + boxId))
                }
            }
        }
    }

@Composable
private fun TreeCell(text: String) {
    Text(text, modifier = Modifier.padding(horizontal = 8.dp))
}

/** Wide enough together to need horizontal scrolling: the headings keep still while the cells move. */
private fun treeColumns() =
    tableColumns<TreeNode, String, Unit> {
        column("title", valueOf = { it.title }) {
            header("Item")
            width(280.dp, 280.dp)
            cell { node, _ -> TreeCell(node.title) }
        }
        column("lot", valueOf = { it.lot }) {
            header("Lot")
            width(260.dp, 260.dp)
            cell { node, _ -> TreeCell(node.lot) }
        }
        column("quantity", valueOf = { it.quantity }) {
            header("Quantity")
            width(240.dp, 240.dp)
            cell { node, _ -> TreeCell(node.quantity.toString()) }
        }
        column("weight", valueOf = { it.weightKg }) {
            header("Weight, kg")
            width(240.dp, 240.dp)
            cell { node, _ -> TreeCell(node.weightKg.toString()) }
        }
        column("status", valueOf = { it.status }) {
            header("Status")
            width(260.dp, 260.dp)
            cell { node, _ -> TreeCell(node.status) }
        }
        column("id", valueOf = { it.id }) {
            header("Id")
            width(280.dp, 280.dp)
            cell { node, _ -> TreeCell(node.id) }
        }
    }

private enum class StickyMode(
    val label: String,
    val tag: String,
) {
    Off("Off", "tree-sticky-off"),
    Stacked("Stacked", "tree-sticky-stacked"),
    Merged("Merged", "tree-sticky-merged"),
}

/**
 * A tree built from full-width rows: cells, pallets and boxes are headings that collapse, goods are
 * ordinary rows. The switch picks how the open headings pin while their section scrolls — not at
 * all, one pinned heading per level, or a single breadcrumb the demo draws itself.
 */
@Composable
fun TreeDemo(modifier: Modifier = Modifier) {
    val tree = remember { warehouseTree() }
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    var mode by remember { mutableStateOf(StickyMode.Stacked) }
    val rows = remember(tree, collapsed) { tree.filter { node -> node.ancestors.none { it in collapsed } } }

    val columns = remember { treeColumns() }
    val state = rememberTableState(columns = persistentListOf("title", "lot", "quantity", "weight", "status", "id"))
    val verticalState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // A pinned heading is a second composition of the row, so what it shows lives here, not in it.
    val onToggle by rememberUpdatedState { node: TreeNode, rowIndex: Int ->
        val collapsing = node.id !in collapsed
        collapsed = if (collapsing) collapsed + node.id else collapsed - node.id
        // Collapsed from a pinned heading, the row itself is above the viewport: bring it back.
        if (collapsing) scope.launch { ensureRowFullyVisible(rowIndex, verticalState, state, density) }
    }
    val isCollapsed by rememberUpdatedState { node: TreeNode -> node.id in collapsed }
    val fullWidthRows =
        remember(mode) {
            FullWidthRows<TreeNode>(
                isFullWidth = { it.level != null },
                content = { rowIndex, node ->
                    TreeHeading(node, collapsed = isCollapsed(node), onToggle = { onToggle(node, rowIndex) })
                },
                sticky =
                    when (mode) {
                        StickyMode.Off -> {
                            null
                        }

                        StickyMode.Stacked -> {
                            StickyFullWidthRows.Stacked { it.level }
                        }

                        StickyMode.Merged -> {
                            StickyFullWidthRows.Merged({ it.level }) { headings ->
                                TreeBreadcrumb(headings, onCollapse = { onToggle(it.item, it.rowIndex) })
                            }
                        }
                    },
            )
        }

    Column(modifier.testTag("tree-demo")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Pinned headings", style = MaterialTheme.typography.labelLarge)
            StickyMode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    onClick = { mode = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag(option.tag),
                )
            }
        }
        Table(
            itemsCount = rows.size,
            itemAt = { index -> rows.getOrNull(index) },
            state = state,
            columns = columns,
            modifier = Modifier.fillMaxSize(),
            rowKey = { node, index -> node?.id ?: index },
            verticalState = verticalState,
            fullWidthRows = fullWidthRows,
        )
    }
}

/** A heading row: indented by its level, with a chevron for its collapsed state; a click toggles it. */
@Composable
private fun TreeHeading(
    node: TreeNode,
    collapsed: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(start = 12.dp + 20.dp * (node.level ?: 0), end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(if (collapsed) SampleIcons.ExpandMore else SampleIcons.ExpandLess),
            contentDescription = if (collapsed) "Expand ${node.title}" else "Collapse ${node.title}",
            modifier = Modifier.size(20.dp),
        )
        Text(node.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

/** The merged pinned header: the open headings as a breadcrumb; a click on one collapses it. */
@Composable
private fun TreeBreadcrumb(
    headings: ImmutableList<StickyFullWidthRow<TreeNode>>,
    onCollapse: (StickyFullWidthRow<TreeNode>) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        headings.forEachIndexed { index, heading ->
            if (index > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = heading.item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (index == headings.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                modifier =
                    Modifier
                        .clickable { onCollapse(heading) }
                        .padding(horizontal = 8.dp, vertical = 14.dp),
            )
        }
    }
}
