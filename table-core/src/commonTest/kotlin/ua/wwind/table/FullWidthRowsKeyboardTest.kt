package ua.wwind.table

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.component.syncEditCellFocus
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableSettings
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

private data class KeyRow(
    val id: Int,
    val heading: Boolean = false,
)

private fun data(id: Int) = KeyRow(id)

private fun heading(id: Int) = KeyRow(id, heading = true)

/**
 * Keyboard selection and editing never land on a full-width row: it has no cells.
 *
 * Hardware-keyboard concern, so the tests run on non-mobile platforms only.
 */
@OptIn(ExperimentalTestApi::class)
class FullWidthRowsKeyboardTest {
    private val columns =
        editableTableColumns<KeyRow, String, Unit> {
            column("name", valueOf = { it.id }) {
                header("Name")
                cell { item, _ -> Text("name ${item.id}") }
            }
            column("flag", valueOf = { it.id }) {
                header("Flag")
                cell { item, _ -> Text("flag ${item.id}") }
                // A non-text editor: it takes focus but leaves Enter to the table.
                editCell { _, _, _ ->
                    Box(
                        Modifier
                            .syncEditCellFocus()
                            .size(20.dp)
                            .focusable()
                            .testTag("flag-editor"),
                    )
                }
            }
        }

    /**
     * Shows [items], headings drawn full-width, and focuses the body. [items] may be a snapshot list
     * the test changes; the table is composed while [shown] holds, its state outside it.
     */
    private fun ComposeUiTest.showTable(
        items: List<KeyRow>,
        verticalState: LazyListState? = null,
        shown: () -> Boolean = { true },
    ): () -> TableState<String> {
        lateinit var state: TableState<String>
        val before = FocusRequester()
        setContent {
            state =
                rememberTableState(
                    columns = persistentListOf("name", "flag"),
                    settings = TableSettings(selectionMode = SelectionMode.Single, editingEnabled = true),
                )
            val fullWidthRows =
                remember {
                    FullWidthRows<KeyRow>(
                        isFullWidth = { it.heading },
                        content = { _, item -> Text("heading ${item.id}") },
                    )
                }
            Column {
                Box(Modifier.size(10.dp).focusRequester(before).focusable())
                Box(Modifier.size(500.dp, 300.dp)) {
                    if (shown()) {
                        EditableTable(
                            itemsCount = items.size,
                            itemAt = { items[it] },
                            state = state,
                            columns = columns,
                            tableData = Unit,
                            verticalState = verticalState ?: rememberLazyListState(),
                            fullWidthRows = fullWidthRows,
                        )
                    }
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

    private fun ComposeUiTest.selectCell(
        state: () -> TableState<String>,
        row: Int,
        column: String = "flag",
    ) {
        runOnIdle {
            state().selection.selectCell(row, column)
            state().selection.focusRow(row)
        }
        waitForIdle()
    }

    private fun (() -> TableState<String>).selectedRow(): Int? = this().selection.selectedCell?.rowIndex

    private fun (() -> TableState<String>).selectedCell(): Pair<Int, String>? =
        this().selection.selectedCell?.let { it.rowIndex to it.column }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.pressWith(
        modifier: Key,
        key: Key,
    ) {
        onRoot().performKeyInput { withKeyDown(modifier) { pressKey(key) } }
        waitForIdle()
    }

    private fun desktopOnlyTest(block: suspend ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            if (getPlatform().isNonMobile()) block()
        }

    @Test
    fun arrowDownSkipsAFullWidthRow() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), heading(1), data(2)))
            selectCell(state, 0)

            press(Key.DirectionDown)

            assertThat(state.selectedRow()).isEqualTo(2)
            assertThat(state().selection.selectedIndex).isEqualTo(2)
        }

    @Test
    fun arrowUpSkipsAFullWidthRow() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), heading(1), data(2)))
            selectCell(state, 2)

            press(Key.DirectionUp)

            assertThat(state.selectedRow()).isEqualTo(0)
        }

    @Test
    fun ctrlHomeLandsOnTheFirstRowWithCells() =
        desktopOnlyTest {
            val state = showTable(listOf(heading(0), data(1), data(2)))
            selectCell(state, 2)

            pressWith(Key.CtrlLeft, Key.MoveHome)

            assertThat(state.selectedRow()).isEqualTo(1)
        }

    @Test
    fun ctrlEndLandsOnTheLastRowWithCells() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), data(1), heading(2)))
            selectCell(state, 0)

            pressWith(Key.CtrlLeft, Key.MoveEnd)

            assertThat(state.selectedRow()).isEqualTo(1)
        }

    @Test
    fun enteringTheBodyFromTheHeaderSkipsALeadingFullWidthRow() =
        desktopOnlyTest {
            val state = showTable(listOf(heading(0), data(1)))
            // ↓ from the header moves the selection only when a cell is selected.
            selectCell(state, 1)
            onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
            waitForIdle()
            assertThat(state().isHeaderFocused).isTrue()

            press(Key.DirectionDown)

            assertThat(state().isFocused).isTrue()
            assertThat(state.selectedRow()).isEqualTo(1)
        }

    @Test
    fun arrowUpFromTheFirstRowWithCellsLeavesForTheHeader() =
        desktopOnlyTest {
            val state = showTable(listOf(heading(0), data(1)))
            selectCell(state, 1)

            press(Key.DirectionUp)

            assertThat(state().isHeaderFocused).isTrue()
            assertThat(state.selectedRow()).isEqualTo(1)
        }

    @Test
    fun onlyFullWidthRowsKeepTheSelectionWhereItWas() =
        desktopOnlyTest {
            val state = showTable(listOf(heading(0), heading(1)))

            press(Key.DirectionDown)

            assertThat(state().selection.selectedCell).isNull()
            assertThat(state().selection.selectedIndex).isNull()
        }

    @Test
    fun commitAndMoveDownSkipsAFullWidthRow() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), heading(1), data(2)))
            selectCell(state, 0)
            press(Key.F2)
            onNodeWithTag("flag-editor", useUnmergedTree = true).assertIsFocused()

            press(Key.Enter)

            assertThat(state().editing.rowIndex).isNull()
            assertThat(state.selectedRow()).isEqualTo(2)
        }

    @Test
    fun clickingAFullWidthRowNeverSelectsIt() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), heading(1), data(2)))

            onNodeWithText("heading 1").performClick()
            waitForIdle()

            assertThat(state().selection.selectedCell).isNull()
            assertThat(state().selection.selectedIndex).isNull()
        }

    @Test
    fun pageDownLandingOnAFullWidthRowMovesOnToTheNextRowWithCells() =
        desktopOnlyTest {
            val items = mutableStateListOf<KeyRow>().apply { addAll(List(40) { data(it) }) }
            val verticalState = LazyListState()
            val state = showTable(items, verticalState)
            selectCell(state, 0)
            press(Key.PageDown)
            val landing = state.selectedRow()!!
            assertThat(landing).isGreaterThan(1)

            // Back to the same start, now with a heading where the page lands.
            runOnIdle { items[landing] = heading(landing) }
            pressWith(Key.CtrlLeft, Key.MoveHome)
            assertThat(state.selectedRow()).isEqualTo(0)
            assertThat(verticalState.firstVisibleItemIndex to verticalState.firstVisibleItemScrollOffset)
                .isEqualTo(0 to 0)

            press(Key.PageDown)

            assertThat(state.selectedRow()).isEqualTo(landing + 1)
        }

    @Test
    fun pageDownOntoATrailingFullWidthRowStaysOnTheLastRowWithCells() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), data(1), data(2), heading(3)))
            selectCell(state, 0)

            press(Key.PageDown)

            assertThat(state.selectedRow()).isEqualTo(2)
        }

    @Test
    fun pageUpOntoALeadingFullWidthRowLandsOnTheFirstRowWithCells() =
        desktopOnlyTest {
            val state = showTable(listOf(heading(0), data(1), data(2), data(3)))
            selectCell(state, 3)

            press(Key.PageUp)

            assertThat(state.selectedRow()).isEqualTo(1)
        }

    @Test
    fun arrowDownOnTheLastRowWithCellsBeforeATrailingFullWidthRowStaysPut() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), data(1), heading(2)))
            selectCell(state, 1)

            press(Key.DirectionDown)

            assertThat(state.selectedRow()).isEqualTo(1)
        }

    @Test
    fun ctrlArrowUpBelowOnlyFullWidthRowsStaysInTheBody() =
        desktopOnlyTest {
            val state = showTable(listOf(heading(0), heading(1), data(2)))
            selectCell(state, 2)

            // Ctrl+↑ jumps within the body and never leaves for the header, as on row 0.
            pressWith(Key.CtrlLeft, Key.DirectionUp)

            assertThat(state.selectedRow()).isEqualTo(2)
            assertThat(state().isFocused).isTrue()
            assertThat(state().isHeaderFocused).isFalse()
        }

    @Test
    fun homeAndEndKeepTheRowNextToAFullWidthRow() =
        desktopOnlyTest {
            val state = showTable(listOf(data(0), heading(1), data(2)))
            selectCell(state, 2, column = "flag")

            press(Key.MoveHome)
            assertThat(state.selectedCell()).isEqualTo(2 to "name")

            press(Key.MoveEnd)
            assertThat(state.selectedCell()).isEqualTo(2 to "flag")
        }

    @Test
    fun leavingTheCompositionResetsTheRowPredicateOfAHoistedState() =
        desktopOnlyTest {
            var shown by mutableStateOf(true)
            val state = showTable(listOf(data(0), heading(1)), shown = { shown })
            assertThat(runOnIdle { state().rowHasCells(1) }).isFalse()

            shown = false
            waitForIdle()

            assertThat(runOnIdle { state().rowHasCells(1) }).isTrue()
        }
}
