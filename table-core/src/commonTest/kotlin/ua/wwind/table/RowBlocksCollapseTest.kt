package ua.wwind.table

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

/**
 * A header carrying the whole-block drag handle (`block-handle-<id>`), a toggle reading the collapsed
 * state (`toggle-<id>`, text `collapsed-<id>` / `expanded-<id>`) and the size of the row range the
 * header receives (`count-<id>-<n>`).
 */
internal val collapsibleHeader: @Composable context(RowBlockHeaderScope)
(blockId: Any, rows: IntRange) -> Unit =
    { blockId, rows ->
        Row {
            Box(
                Modifier
                    .size(24.dp)
                    .testTag("block-handle-$blockId")
                    .draggableHandle(),
            )
            Text(
                text = if (isBlockCollapsed) "collapsed-$blockId" else "expanded-$blockId",
                modifier =
                    Modifier
                        .testTag("toggle-$blockId")
                        .clickable { toggleBlockCollapsed() },
            )
            Text("count-$blockId-${rows.count()}")
        }
    }

@OptIn(ExperimentalTestApi::class)
class RowBlocksCollapseTest {
    private val rows =
        listOf(
            BlockRow(0, "a"),
            BlockRow(1, "a"),
            BlockRow(2, "a"),
            BlockRow(3, null),
            BlockRow(4, "b"),
            BlockRow(5, "b"),
        )

    @OptIn(ExperimentalTestApi::class)
    private fun ComposeUiTest.showTable(
        items: () -> List<BlockRow>,
        collapse: RowBlockCollapseState,
        embedded: Boolean = false,
        onCommit: (RowBlockMove) -> Unit = {},
        header: (
            @Composable context(RowBlockHeaderScope)
            (Any, IntRange) -> Unit
        )? = collapsibleHeader,
    ) {
        setContent {
            val columns = remember { blockColumns() }
            val state =
                rememberTableState(
                    columns = persistentListOf("handle", "name"),
                    settings = TableSettings(rowReorderEnabled = true),
                    dimensions = TableDefaults.compactDimensions(),
                )
            val blocks =
                remember {
                    RowBlocks<BlockRow>(
                        blockOf = { it.block },
                        onCommit = onCommit,
                        blockHeader = header,
                        collapse = collapse,
                    )
                }
            val list = items()
            Box(Modifier.size(400.dp, 640.dp)) {
                Table(
                    itemsCount = list.size,
                    itemAt = { list.getOrNull(it) },
                    state = state,
                    columns = columns,
                    rowKey = stableRowKey,
                    rowBlocks = blocks,
                    embedded = embedded,
                )
            }
        }
        waitForIdle()
    }

    @Test
    fun `a collapsed block shows its header and none of its rows`() =
        runComposeUiTest {
            showTable({ rows }, RowBlockCollapseState(setOf("a")))
            onNodeWithText("collapsed-a").assertIsDisplayed()
            onNodeWithText("name-0").assertDoesNotExist()
            onNodeWithText("name-2").assertDoesNotExist()
            onNodeWithText("name-3").assertIsDisplayed()
            onNodeWithText("expanded-b").assertIsDisplayed()
            onNodeWithText("name-4").assertIsDisplayed()
        }

    @Test
    fun `a collapsed block shows only its header in an embedded table`() =
        runComposeUiTest {
            showTable({ rows }, RowBlockCollapseState(setOf("a")), embedded = true)
            onNodeWithText("collapsed-a").assertIsDisplayed()
            onNodeWithText("name-1").assertDoesNotExist()
            onNodeWithText("name-3").assertIsDisplayed()
        }

    @Test
    fun `the header toggle collapses and expands its block`() =
        runComposeUiTest {
            val collapse = RowBlockCollapseState()
            showTable({ rows }, collapse)
            onNodeWithText("name-1").assertIsDisplayed()

            onNodeWithTag("toggle-a").performClick()
            waitForIdle()
            onNodeWithText("collapsed-a").assertIsDisplayed()
            onNodeWithText("name-1").assertDoesNotExist()
            assertThat(collapse.isCollapsed("a")).isTrue()

            onNodeWithTag("toggle-a").performClick()
            waitForIdle()
            onNodeWithText("expanded-a").assertIsDisplayed()
            onNodeWithText("name-1").assertIsDisplayed()
        }

    @Test
    fun `a collapsed header still receives the full row range`() =
        runComposeUiTest {
            showTable({ rows }, RowBlockCollapseState(setOf("a")))
            onNodeWithText("count-a-3").assertIsDisplayed()
        }

    @Test
    fun `the collapsed state survives an update of the row list`() =
        runComposeUiTest {
            var items by mutableStateOf(rows)
            showTable({ items }, RowBlockCollapseState(setOf("a")))
            items = listOf(BlockRow(9, null)) + rows
            waitForIdle()
            onNodeWithText("name-9").assertIsDisplayed()
            onNodeWithText("collapsed-a").assertIsDisplayed()
            onNodeWithText("name-0").assertDoesNotExist()
        }

    @Test
    fun `a block without a header never collapses`() =
        runComposeUiTest {
            showTable({ rows }, RowBlockCollapseState(setOf("a")), header = null)
            onNodeWithText("name-0").assertIsDisplayed()
            onNodeWithText("name-2").assertIsDisplayed()
        }

    /** Drags the node tagged [tag] [steps] times by [dy] px: an overshoot pins the landing at an end. */
    private fun ComposeUiTest.drag(
        tag: String,
        dy: Float,
        steps: Int = 60,
    ) {
        onNodeWithTag(tag, useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(steps) { moveBy(Offset(0f, dy)) }
            up()
        }
        waitForIdle()
    }

    @Test
    fun `a collapsed block drags whole and reports every row key`() =
        runDragUiTest {
            val moves = mutableListOf<RowBlockMove>()
            showTable({ rows }, RowBlockCollapseState(setOf("a")), onCommit = { moves += it })

            drag("block-handle-a", 15f)

            val move = moves.single()
            assertThat(move.blockId).isEqualTo("a")
            assertThat(move.movedKeys).isEqualTo(listOf<Any>(0, 1, 2))
            assertThat(move.afterKey).isEqualTo(5)
            assertThat(move.beforeKey).isNull()
        }

    @Test
    fun `a collapsed block drags whole in an embedded table`() =
        runDragUiTest {
            val moves = mutableListOf<RowBlockMove>()
            showTable({ rows }, RowBlockCollapseState(setOf("a")), embedded = true, onCommit = { moves += it })

            drag("block-handle-a", 15f)

            val move = moves.single()
            assertThat(move.movedKeys).isEqualTo(listOf<Any>(0, 1, 2))
            assertThat(move.afterKey).isEqualTo(5)
        }

    @Test
    fun `a standalone row dropped above a collapsed block lands before all of it`() =
        runDragUiTest {
            val moves = mutableListOf<RowBlockMove>()
            showTable({ rows }, RowBlockCollapseState(setOf("a")), onCommit = { moves += it })

            drag("handle-3", -15f)

            val move = moves.single()
            assertThat(move.blockId).isNull()
            assertThat(move.movedKeys).isEqualTo(listOf<Any>(3))
            assertThat(move.afterKey).isNull()
            assertThat(move.beforeKey).isEqualTo(0)
        }

    @Test
    fun `a standalone row dropped below a collapsed block lands after all of it`() =
        runDragUiTest {
            val moves = mutableListOf<RowBlockMove>()
            val source = listOf(BlockRow(7, null)) + rows
            showTable({ source }, RowBlockCollapseState(setOf("a", "b")), onCommit = { moves += it })

            drag("handle-7", 15f)

            val move = moves.single()
            assertThat(move.movedKeys).isEqualTo(listOf<Any>(7))
            // Anchored on the last, hidden row of the collapsed block "b".
            assertThat(move.afterKey).isEqualTo(5)
            assertThat(move.beforeKey).isNull()
            val applied = source.toMutableList()
            applied.applyRowBlockMove(move, keyOf = { it.id }, blockOf = { it.block })
            assertThat(applied.map { it.id }).isEqualTo(listOf(0, 1, 2, 3, 4, 5, 7))
        }

    @Test
    fun `a block dropped above a collapsed block lands before all of it`() =
        runDragUiTest {
            val moves = mutableListOf<RowBlockMove>()
            showTable({ rows }, RowBlockCollapseState(setOf("a")), onCommit = { moves += it })

            drag("block-handle-b", -15f)

            val move = moves.single()
            assertThat(move.blockId).isEqualTo("b")
            assertThat(move.movedKeys).isEqualTo(listOf<Any>(4, 5))
            assertThat(move.afterKey).isNull()
            assertThat(move.beforeKey).isEqualTo(0)
            val applied = rows.toMutableList()
            applied.applyRowBlockMove(move, keyOf = { it.id }, blockOf = { it.block })
            assertThat(applied.map { it.id }).isEqualTo(listOf(4, 5, 0, 1, 2, 3))
        }

    @Test
    fun `the height prefetcher never composes the rows of a collapsed block`() =
        runComposeUiTest {
            // Dynamic heights turn on the offscreen prefetcher, which measures the page past the
            // viewport row by row; the collapsed block sits right in that page.
            val composed = mutableSetOf<Int>()
            val columns =
                tableColumns<BlockRow, String, Unit> {
                    column("name", valueOf = { it.name }) {
                        header("Name")
                        width(120.dp, 120.dp)
                        cell { item, _ ->
                            SideEffect { composed += item.id }
                            Text(item.name)
                        }
                    }
                }
            val items = List(40) { id -> BlockRow(id, if (id in 8..10) "a" else null) }
            setContent {
                val state =
                    rememberTableState(
                        columns = persistentListOf("name"),
                        settings = TableSettings(rowHeightMode = RowHeightMode.Dynamic),
                        dimensions = TableDefaults.compactDimensions(),
                    )
                val blocks =
                    remember {
                        RowBlocks<BlockRow>(
                            blockOf = { it.block },
                            blockHeader = collapsibleHeader,
                            collapse = RowBlockCollapseState(setOf("a")),
                        )
                    }
                Box(Modifier.size(400.dp, 200.dp)) {
                    Table(
                        itemsCount = items.size,
                        itemAt = { items.getOrNull(it) },
                        state = state,
                        columns = columns,
                        rowKey = stableRowKey,
                        rowBlocks = blocks,
                    )
                }
            }
            waitForIdle()
            // The page past the block was measured, so the prefetcher did walk over it.
            assertThat(composed.contains(11)).isTrue()
            assertThat(composed.intersect(setOf(8, 9, 10))).isEmpty()
        }

    /** An editable table over [rows] whose row edits never complete, so ending one cancels it. */
    private fun ComposeUiTest.showEditableTable(
        collapse: RowBlockCollapseState,
        cancelled: MutableList<Int>,
    ): () -> TableState<String> {
        lateinit var state: TableState<String>
        setContent {
            val columns = remember { blockColumns() }
            state =
                rememberTableState(
                    columns = persistentListOf("handle", "name"),
                    settings = TableSettings(rowReorderEnabled = true, editingEnabled = true),
                    dimensions = TableDefaults.compactDimensions(),
                )
            val blocks =
                remember {
                    RowBlocks<BlockRow>(
                        blockOf = { it.block },
                        onCommit = {},
                        blockHeader = collapsibleHeader,
                        collapse = collapse,
                    )
                }
            Box(Modifier.size(400.dp, 640.dp)) {
                EditableTable(
                    itemsCount = rows.size,
                    itemAt = { rows.getOrNull(it) },
                    state = state,
                    columns = columns,
                    tableData = Unit,
                    rowKey = stableRowKey,
                    rowBlocks = blocks,
                    onRowEditComplete = { false },
                    onEditCancel = { cancelled += it },
                )
            }
        }
        waitForIdle()
        return { state }
    }

    @Test
    fun `collapsing a block ends an edit in one of its rows`() =
        runComposeUiTest {
            val collapse = RowBlockCollapseState()
            val cancelled = mutableListOf<Int>()
            val state = showEditableTable(collapse, cancelled)
            runOnIdle { state().editing.start(rows[1], 1, "name") }
            waitForIdle()

            runOnIdle { collapse.toggle("a") }
            waitForIdle()

            assertThat(state().editing.rowIndex).isNull()
            assertThat(cancelled).isEqualTo(listOf(1))
        }

    @Test
    fun `collapsing a block leaves an edit outside it alone`() =
        runComposeUiTest {
            val collapse = RowBlockCollapseState()
            val cancelled = mutableListOf<Int>()
            val state = showEditableTable(collapse, cancelled)
            runOnIdle { state().editing.start(rows[3], 3, "name") }
            waitForIdle()

            runOnIdle { collapse.toggle("a") }
            waitForIdle()

            assertThat(state().editing.rowIndex).isEqualTo(3)
            assertThat(cancelled).isEmpty()
        }
}
