package ua.wwind.table.interaction

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlinx.collections.immutable.toPersistentList
import ua.wwind.table.Table
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableSettings
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import ua.wwind.table.tableColumns
import kotlin.test.Test

/**
 * A host that replaces the rows under one [TableState], e.g. opening a folder of a hierarchical list,
 * clears the selection so it does not land on whatever row now sits at the old position.
 *
 * Mouse clicks and Enter are a desktop concern, so the tests run on non-mobile platforms only.
 */
@OptIn(ExperimentalTestApi::class)
class SelectionClearOnRowsChangeTest {
    private val columns =
        tableColumns<String, String, Unit> {
            column("name", valueOf = { it }) {
                header("Name")
                cell { item, _ -> Text(item) }
            }
        }

    private class Fixture(
        val state: () -> TableState<String>,
        val opened: List<String>,
        /** Every value `snapshotFlow { selection.selectedCell }` gave, the way a host would follow it. */
        val selectedCells: List<TableState.SelectedCell<String>?>,
        val openFolder: () -> Unit,
    )

    /** Shows `[A, B, C]`; [Fixture.openFolder] swaps them for `[D, E, F]` and clears the selection. */
    private fun ComposeUiTest.showFolders(): Fixture {
        lateinit var state: TableState<String>
        var rows by mutableStateOf(listOf("A", "B", "C"))
        val opened = mutableListOf<String>()
        val selectedCells = mutableListOf<TableState.SelectedCell<String>?>()
        setContent {
            state =
                rememberTableState(
                    columns = columns.map { it.key }.toPersistentList(),
                    settings = TableSettings(selectionMode = SelectionMode.Single),
                )
            LaunchedEffect(state) {
                snapshotFlow { state.selection.selectedCell }.collect { selectedCells += it }
            }
            Box(Modifier.size(400.dp, 400.dp)) {
                Table(
                    itemsCount = rows.size,
                    itemAt = { rows.getOrNull(it) },
                    state = state,
                    columns = columns,
                    onRowClick = { opened += it },
                )
            }
        }
        waitForIdle()
        return Fixture(
            state = { state },
            opened = opened,
            selectedCells = selectedCells,
            openFolder = {
                rows = listOf("D", "E", "F")
                state.selection.clear()
            },
        )
    }

    private fun ComposeUiTest.clickRow(text: String) {
        onNodeWithText(text).performMouseInput { click() }
        waitForIdle()
    }

    private fun desktopOnlyTest(block: suspend ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            if (getPlatform().isNonMobile()) block()
        }

    @Test
    fun `no row or cell stays selected after the rows are replaced and the selection cleared`() =
        desktopOnlyTest {
            val fixture = showFolders()
            clickRow("B")

            runOnIdle { fixture.openFolder() }
            waitForIdle()

            assertThat(fixture.state().selection.selectedIndex).isNull()
            assertThat(fixture.state().selection.selectedCell).isNull()
        }

    @Test
    fun `enter opens no row after the selection is cleared`() =
        desktopOnlyTest {
            val fixture = showFolders()
            clickRow("B")
            runOnIdle { fixture.openFolder() }
            waitForIdle()

            onRoot().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()

            assertThat(fixture.opened).isEmpty()
        }

    @Test
    fun `a host following the selected cell hears a click at the cleared position`() =
        desktopOnlyTest {
            val fixture = showFolders()
            clickRow("B")
            runOnIdle { fixture.openFolder() }
            waitForIdle()

            clickRow("E")

            val cellOfRow1 = TableState.SelectedCell(1, "name")
            assertThat(fixture.selectedCells).isEqualTo(listOf(null, cellOfRow1, null, cellOfRow1))
        }
}
