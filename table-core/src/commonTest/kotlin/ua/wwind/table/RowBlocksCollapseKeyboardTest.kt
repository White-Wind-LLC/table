package ua.wwind.table

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableSettings
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

/**
 * Keyboard selection never lands on a row of a collapsed block: its rows are not on screen.
 *
 * Hardware-keyboard concern, so the tests run on non-mobile platforms only.
 */
@OptIn(ExperimentalTestApi::class)
class RowBlocksCollapseKeyboardTest {
    /** 7 standalone, block a (0..2), 3 standalone, block b (4, 5). */
    private val rows =
        listOf(
            BlockRow(7, null),
            BlockRow(0, "a"),
            BlockRow(1, "a"),
            BlockRow(2, "a"),
            BlockRow(3, null),
            BlockRow(4, "b"),
            BlockRow(5, "b"),
        )

    private fun ComposeUiTest.showTable(collapsed: Set<Any>): () -> TableState<String> {
        lateinit var state: TableState<String>
        val before = FocusRequester()
        setContent {
            val columns = remember { blockColumns() }
            state =
                rememberTableState(
                    columns = persistentListOf("handle", "name"),
                    settings = TableSettings(selectionMode = SelectionMode.Single),
                )
            val blocks =
                remember {
                    RowBlocks<BlockRow>(
                        blockOf = { it.block },
                        blockHeader = collapsibleHeader,
                        collapse = RowBlockCollapseState(collapsed),
                    )
                }
            Column {
                Box(Modifier.size(10.dp).focusRequester(before).focusable())
                Box(Modifier.size(500.dp, 400.dp)) {
                    Table(
                        itemsCount = rows.size,
                        itemAt = { rows[it] },
                        state = state,
                        columns = columns,
                        rowKey = stableRowKey,
                        rowBlocks = blocks,
                    )
                }
            }
        }
        runOnIdle { before.requestFocus() }
        waitForIdle()
        // The header, then the body.
        press(Key.Tab)
        press(Key.Tab)
        return { state }
    }

    private fun ComposeUiTest.selectRow(
        state: () -> TableState<String>,
        row: Int,
    ) {
        runOnIdle {
            state().selection.selectCell(row, "name")
            state().selection.focusRow(row)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun (() -> TableState<String>).selectedRow(): Int? = this().selection.selectedCell?.rowIndex

    private fun desktopOnlyTest(block: suspend ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            if (getPlatform().isNonMobile()) block()
        }

    @Test
    fun arrowDownSkipsTheRowsOfACollapsedBlock() =
        desktopOnlyTest {
            val state = showTable(setOf("a"))
            selectRow(state, 0)

            press(Key.DirectionDown)

            assertThat(state.selectedRow()).isEqualTo(4)
        }

    @Test
    fun arrowUpSkipsTheRowsOfACollapsedBlock() =
        desktopOnlyTest {
            val state = showTable(setOf("a"))
            selectRow(state, 4)

            press(Key.DirectionUp)

            assertThat(state.selectedRow()).isEqualTo(0)
        }

    @Test
    fun jumpToTheEndStopsAtTheLastVisibleRow() =
        desktopOnlyTest {
            val state = showTable(setOf("b"))
            selectRow(state, 0)

            onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.DirectionDown) } }
            waitForIdle()

            assertThat(state.selectedRow()).isEqualTo(4)
        }

    @Test
    fun arrowDownEntersAnExpandedBlock() =
        desktopOnlyTest {
            val state = showTable(setOf("b"))
            selectRow(state, 0)

            press(Key.DirectionDown)

            assertThat(state.selectedRow()).isEqualTo(1)
        }
}
