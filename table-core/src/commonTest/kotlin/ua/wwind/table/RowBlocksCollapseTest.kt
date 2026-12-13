package ua.wwind.table

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isTrue
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.TableDefaults
import ua.wwind.table.config.TableSettings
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
                        onCommit = {},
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
}
