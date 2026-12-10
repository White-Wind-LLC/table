package ua.wwind.table.interaction

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import kotlinx.collections.immutable.toPersistentList
import ua.wwind.table.EditableTable
import ua.wwind.table.component.TableCellTextField
import ua.wwind.table.component.rememberEditCellInitialInput
import ua.wwind.table.component.syncEditCellFocus
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableSettings
import ua.wwind.table.editableTableColumns
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

/**
 * A printable character typed on a selected editable cell starts editing it with that character.
 *
 * Hardware-keyboard concern, so the tests run on non-mobile platforms only.
 */
@OptIn(ExperimentalTestApi::class)
class TypeToEditTest {
    private val names = mutableStateMapOf<Int, String>()
    private val cities = mutableStateMapOf<Int, String>()
    private val notes = mutableStateMapOf<Int, String>()
    private val flagKeys = mutableListOf<Key>()

    private val columns =
        editableTableColumns<String, String, Unit> {
            column("id", valueOf = { it }) {
                header("Id")
                cell { item, _ -> Text(item) }
            }
            column("name", valueOf = { it }) {
                header("Name")
                cell { item, _ -> Text("$item name") }
                editCell { item, _, _ ->
                    val row = item.row()
                    TableCellTextField(
                        value = names[row] ?: "name $row",
                        onValueChange = { names[row] = it },
                        modifier = Modifier.testTag("name-editor"),
                        singleLine = true,
                    )
                }
            }
            column("city", valueOf = { it }) {
                header("City")
                cell { item, _ -> Text("$item city") }
                editCell { item, _, _ ->
                    val row = item.row()
                    TableCellTextField(
                        value = cities[row] ?: "city $row",
                        onValueChange = { cities[row] = it },
                        modifier = Modifier.testTag("city-editor"),
                        singleLine = true,
                    )
                }
            }
            column("note", valueOf = { it }) {
                header("Note")
                cell { item, _ -> Text("$item note") }
                // The documented pattern for an editor that owns its text.
                editCell { item, _, _ ->
                    val row = item.row()
                    val typed = rememberEditCellInitialInput()
                    var text by remember { mutableStateOf(typed ?: "note $row") }
                    DisposableEffect(Unit) {
                        typed?.let { notes[row] = it }
                        onDispose {}
                    }
                    Box(
                        Modifier
                            .syncEditCellFocus()
                            .size(20.dp)
                            .focusable()
                            .testTag("note-editor:$text"),
                    )
                }
            }
            column("flag", valueOf = { it }) {
                header("Flag")
                cell { item, _ -> Text("$item flag") }
                // An editor that takes no text and never asks for it.
                editCell { _, _, _ ->
                    Box(
                        Modifier
                            .syncEditCellFocus()
                            .size(20.dp)
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) flagKeys += event.key
                                false
                            }.focusable()
                            .testTag("flag-editor"),
                    )
                }
            }
        }

    private fun String.row(): Int = removePrefix("row-").toInt()

    private fun ComposeUiTest.showTable(editingEnabled: Boolean = true): () -> TableState<String> {
        lateinit var state: TableState<String>
        val before = FocusRequester()
        setContent {
            state =
                rememberTableState(
                    columns = columns.map { it.key }.toPersistentList(),
                    settings = TableSettings(selectionMode = SelectionMode.Single, editingEnabled = editingEnabled),
                )
            Column {
                Box(Modifier.size(10.dp).focusRequester(before).focusable())
                Box(Modifier.size(800.dp, 300.dp)) {
                    EditableTable(
                        itemsCount = 4,
                        itemAt = { "row-$it" },
                        state = state,
                        columns = columns,
                        tableData = Unit,
                    )
                }
            }
        }
        runOnIdle { before.requestFocus() }
        waitForIdle()
        // The header, then the body.
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        return { state }
    }

    private fun ComposeUiTest.selectCell(
        state: () -> TableState<String>,
        row: Int,
        column: String,
    ) {
        runOnIdle {
            state().selection.selectCell(row, column)
            state().selection.focusRow(row)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.type(key: Key) = type(listOf(key))

    private fun ComposeUiTest.type(keys: List<Key>) {
        onRoot().performKeyInput { keys.forEach { pressKey(it) } }
        waitForIdle()
    }

    private fun TableState<String>.editingCell(): Pair<Int, String>? = editing.rowIndex?.let { it to editing.column!! }

    private fun desktopOnlyTest(block: suspend ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            if (getPlatform().isNonMobile()) block()
        }

    @Test
    fun `typing a letter starts editing the cell with that letter`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "name")

            type(Key.X)

            assertThat(state().editingCell()).isEqualTo(1 to "name")
            assertThat(names[1]).isEqualTo("x")
            onNodeWithTag("name-editor").assertIsFocused()
        }

    @Test
    fun `the cursor follows the typed letter`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 0, "name")

            type(Key.X)
            // Synthesized key events do not type into a focused text field on the desktop.
            onNodeWithTag("name-editor").performTextInput("y")
            waitForIdle()

            assertThat(names[0]).isEqualTo("xy")
        }

    @Test
    fun `shift gives the uppercase letter`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 2, "name")

            onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.A) } }
            waitForIdle()

            assertThat(names[2]).isEqualTo("A")
        }

    @Test
    fun `characters typed before the editor appears are all kept`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "city")

            // What the key handler does for keys that arrive before the editor composes.
            runOnIdle {
                state().editing.startWithInput("row-1", 1, "city", "a")
                state().editing.typedInput.append("b")
                state().editing.typedInput.append("3")
            }
            waitForIdle()

            assertThat(cities[1]).isEqualTo("ab3")
        }

    @Test
    fun `other cells of the row keep their values`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "name")

            type(Key.X)
            type(Key.Tab)

            assertThat(state().editingCell()).isEqualTo(1 to "city")
            assertThat(cities[1]).isNull()
            assertThat(names[1]).isEqualTo("x")
        }

    @Test
    fun `a custom editor reads the typed text once`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 3, "note")

            type(Key.Q)

            assertThat(notes[3]).isEqualTo("q")
            onNodeWithTag("note-editor:q", useUnmergedTree = true).assertIsFocused()
        }

    @Test
    fun `keys typed into an editor that ignores the typed text reach it`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "flag")

            type(Key.X)
            onNodeWithTag("flag-editor", useUnmergedTree = true).assertIsFocused()
            type(Key.Y)

            assertThat(flagKeys).containsExactly(Key.Y)
            assertThat(state().editing.typedInput.append("z")).isFalse()
        }

    @Test
    fun `enter right after the typed character commits it`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "name")

            onRoot().performKeyInput {
                pressKey(Key.X)
                pressKey(Key.Enter)
            }
            waitForIdle()

            assertThat(names[1]).isEqualTo("x")
            assertThat(state().editingCell()).isNull()
        }

    @Test
    fun `typing on a read-only column does not edit`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "id")

            type(Key.X)

            assertThat(state().editingCell()).isNull()
        }

    @Test
    fun `typing does not edit when editing is disabled`() =
        desktopOnlyTest {
            val state = showTable(editingEnabled = false)
            selectCell(state, 1, "name")

            type(Key.X)

            assertThat(state().editingCell()).isNull()
        }

    @Test
    fun `ctrl with a letter does not edit`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "name")

            onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.X) } }
            waitForIdle()

            assertThat(state().editingCell()).isNull()
            assertThat(names[1]).isNull()
        }

    @Test
    fun `space still toggles the row instead of editing`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "name")

            type(Key.Spacebar)

            assertThat(state().editingCell()).isNull()
            assertThat(state().selection.selectedIndex).isNull()
        }

    @Test
    fun `editing the cell again does not apply the typed text twice`() =
        desktopOnlyTest {
            val state = showTable()
            selectCell(state, 1, "city")

            type(Key.X)
            runOnIdle { state().editing.cancel() }
            waitForIdle()
            cities.remove(1)
            runOnIdle { state().editing.start("row-1", 1, "city") }
            waitForIdle()

            assertThat(state().editingCell()).isEqualTo(1 to "city")
            assertThat(cities[1]).isNull()
        }
}
