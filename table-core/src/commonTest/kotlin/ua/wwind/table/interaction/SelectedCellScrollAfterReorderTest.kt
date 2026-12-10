package ua.wwind.table.interaction

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toPersistentList
import ua.wwind.table.ColumnSpec
import ua.wwind.table.Table
import ua.wwind.table.config.SelectionMode
import ua.wwind.table.config.TableSettings
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import ua.wwind.table.tableColumns
import kotlin.test.Test

/**
 * Selecting a cell scrolls the table to it by the columns as they are shown now: a column moved,
 * hidden or added after the table was first composed is found where it stands, not where it stood.
 */
@OptIn(ExperimentalTestApi::class)
class SelectedCellScrollAfterReorderTest {
    private val keys = listOf("a", "b", "c", "d", "e", "f")

    private fun columnsOf(shown: List<String>): ImmutableList<ColumnSpec<String, String, Unit>> =
        tableColumns {
            shown.forEach { key ->
                column(key, valueOf = { it }) {
                    header(key)
                    width(200.dp, 200.dp)
                    cell { item, _ -> Text("$item-$key") }
                }
            }
        }

    private class Fixture(
        val state: () -> TableState<String>,
        val horizontal: ScrollState,
        val show: (List<String>) -> Unit,
    )

    /** Six columns of 200 dp in a 400 dp viewport: the first two are in view, the last four are not. */
    private fun ComposeUiTest.showTable(initiallyShown: List<String> = keys): Fixture {
        lateinit var state: TableState<String>
        val horizontal = ScrollState(0)
        var shown by mutableStateOf(initiallyShown)
        setContent {
            state =
                rememberTableState(
                    columns = keys.toPersistentList(),
                    settings = TableSettings(selectionMode = SelectionMode.Single),
                )
            Box(Modifier.size(400.dp, 300.dp)) {
                Table(
                    itemsCount = 3,
                    itemAt = { "row-$it" },
                    state = state,
                    columns = columnsOf(shown),
                    horizontalState = horizontal,
                )
            }
        }
        waitForIdle()
        return Fixture({ state }, horizontal) { shown = it }
    }

    @Test
    fun `a cell of the last column scrolls the table to it`() =
        runComposeUiTest {
            val fixture = showTable()

            runOnIdle { fixture.state().selection.selectCell(0, "f") }
            waitForIdle()

            assertThat(fixture.horizontal.value).isGreaterThan(0)
        }

    @Test
    fun `a cell of a column moved into view does not scroll the table`() =
        runComposeUiTest {
            val fixture = showTable()
            runOnIdle { fixture.state().columns.setOrder(listOf("f", "a", "b", "c", "d", "e")) }
            waitForIdle()

            runOnIdle { fixture.state().selection.selectCell(0, "f") }
            waitForIdle()

            assertThat(fixture.horizontal.value).isEqualTo(0)
        }

    @Test
    fun `a cell of a column added after the first composition scrolls the table to it`() =
        runComposeUiTest {
            val fixture = showTable(initiallyShown = keys.dropLast(1))
            runOnIdle { fixture.show(keys) }
            waitForIdle()

            runOnIdle { fixture.state().selection.selectCell(0, "f") }
            waitForIdle()

            assertThat(fixture.horizontal.value).isGreaterThan(0)
        }
}
