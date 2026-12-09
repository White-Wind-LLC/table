package ua.wwind.table

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isNotNull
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
        onRowClick: ((KeyRow) -> Unit)? = null,
        headingContent: @Composable (rowIndex: Int, item: KeyRow) -> Unit = { _, item -> Text("heading ${item.id}") },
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
                        content = { rowIndex, item -> headingContent(rowIndex, item) },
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
                            onRowClick = onRowClick,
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

    /**
     * A heading holding a text field, "ab" with the caret at the end; the field's value is in [value],
     * and the keys that reached it, pressed down, in [keysReceived].
     */
    private class HeadingField {
        var value by mutableStateOf(TextFieldValue("ab", TextRange(2)))
        val keysReceived = mutableListOf<Key>()
        val focus = FocusRequester()
        val content: @Composable (Int, KeyRow) -> Unit = { _, _ ->
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier =
                    Modifier
                        .focusRequester(focus)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) keysReceived += event.key
                            false
                        }.testTag("heading-field"),
            )
        }
    }

    @Test
    fun keysTypedIntoATextFieldInAFullWidthRowStayInTheField() =
        desktopOnlyTest {
            val field = HeadingField()
            val state = showTable(listOf(data(0), heading(1), data(2)), headingContent = field.content)
            selectCell(state, 0)
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            onNodeWithTag("heading-field").assertIsFocused()

            press(Key.DirectionLeft)
            assertThat(field.value.selection).isEqualTo(TextRange(1))
            press(Key.DirectionRight)
            assertThat(field.value.selection).isEqualTo(TextRange(2))
            press(Key.MoveHome)
            assertThat(field.value.selection).isEqualTo(TextRange(0))
            press(Key.Backspace)
            press(Key.Delete)
            assertThat(field.value.text).isEqualTo("b")
            // The test input sends no typed character, so Space shows only as a key that reached the field.
            press(Key.Spacebar)
            press(Key.DirectionDown)
            press(Key.DirectionUp)

            assertThat(field.keysReceived).isEqualTo(
                listOf(
                    Key.DirectionLeft,
                    Key.DirectionRight,
                    Key.MoveHome,
                    Key.Backspace,
                    Key.Delete,
                    Key.Spacebar,
                    Key.DirectionDown,
                    Key.DirectionUp,
                ),
            )
            onNodeWithTag("heading-field").assertIsFocused()
            assertThat(state().isHeaderFocused).isFalse()
            assertThat(state.selectedCell()).isEqualTo(0 to "flag")
            assertThat(state().selection.selectedIndex).isEqualTo(0)
        }

    @Test
    fun arrowsInAFullWidthRowWithNoSelectionNeitherLeaveItNorSelect() =
        desktopOnlyTest {
            val field = HeadingField()
            val state = showTable(listOf(data(0), heading(1), data(2)), headingContent = field.content)
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()

            press(Key.DirectionUp)
            onNodeWithTag("heading-field").assertIsFocused()
            assertThat(state().isHeaderFocused).isFalse()

            press(Key.DirectionDown)
            onNodeWithTag("heading-field").assertIsFocused()
            assertThat(state().selection.selectedCell).isNull()
            assertThat(state().selection.selectedIndex).isNull()
        }

    @Test
    fun spaceAndEnterOnAButtonInAFullWidthRowClickItAndLeaveTheSelectedCellAlone() =
        desktopOnlyTest {
            var clicks = 0
            val buttonFocus = FocusRequester()
            val state =
                showTable(
                    listOf(data(0), heading(1), data(2)),
                    headingContent = { _, _ ->
                        Button(
                            onClick = { clicks++ },
                            modifier = Modifier.focusRequester(buttonFocus).testTag("heading-button"),
                        ) { Text("toggle") }
                    },
                )
            selectCell(state, 0)
            runOnIdle { buttonFocus.requestFocus() }
            waitForIdle()

            press(Key.Spacebar)
            assertThat(clicks).isEqualTo(1)
            press(Key.Enter)
            assertThat(clicks).isEqualTo(2)
            press(Key.F2)

            assertThat(state().editing.rowIndex).isNull()
            assertThat(state().selection.selectedIndex).isEqualTo(0)
            assertThat(state.selectedCell()).isEqualTo(0 to "flag")
            onNodeWithTag("heading-button").assertIsFocused()
        }

    @Test
    fun aFocusedFullWidthRowLeavingTheCompositionGivesTheKeysBack() =
        desktopOnlyTest {
            val field = HeadingField()
            val items = mutableStateListOf(data(0), heading(1), data(2))
            val state = showTable(items, headingContent = field.content)
            selectCell(state, 0)
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            assertThat(runOnIdle { state().fullWidthRowFocusOwner }).isNotNull()

            runOnIdle { items.removeAt(1) }
            waitForIdle()

            assertThat(runOnIdle { state().fullWidthRowFocusOwner }).isNull()
        }

    @Test
    fun aTableLeavingTheCompositionWithAFocusedFullWidthRowResetsAHoistedState() =
        desktopOnlyTest {
            val field = HeadingField()
            var shown by mutableStateOf(true)
            val state = showTable(listOf(data(0), heading(1)), shown = { shown }, headingContent = field.content)
            runOnIdle { field.focus.requestFocus() }
            waitForIdle()
            assertThat(runOnIdle { state().fullWidthRowFocusOwner }).isNotNull()

            shown = false
            waitForIdle()

            assertThat(runOnIdle { state().fullWidthRowFocusOwner }).isNull()
        }

    @Test
    fun aStaleSelectionOnAFullWidthRowNeitherEditsNorOpensNorTogglesIt() =
        desktopOnlyTest {
            val clicked = mutableListOf<KeyRow>()
            val items = mutableStateListOf(data(0), data(1), data(2), data(3))
            val state = showTable(items, onRowClick = { clicked += it })
            selectCell(state, 2, column = "flag")
            // A section above collapses: the selected index now points at a heading.
            runOnIdle { items[2] = heading(2) }
            waitForIdle()

            press(Key.F2)
            assertThat(state().editing.rowIndex).isNull()
            press(Key.Enter)
            assertThat(state().editing.rowIndex).isNull()
            assertThat(state.selectedRow()).isEqualTo(2)

            runOnIdle { state().selection.selectCell(2, "name") }
            press(Key.Enter)
            assertThat(clicked).isEqualTo(emptyList<KeyRow>())

            press(Key.Spacebar)
            assertThat(state().selection.selectedIndex).isEqualTo(2)
            assertThat(state().editing.rowIndex).isNull()

            press(Key.DirectionDown)
            assertThat(state.selectedRow()).isEqualTo(3)
        }
}
