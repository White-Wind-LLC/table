package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isGreaterThan
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

private data class LoadingRow(
    val id: Int,
    val name: String?,
)

private const val LOADED_NAME = "a name far wider than the placeholder shown while it loads"

private fun loadingColumns() =
    tableColumns<LoadingRow, String, Unit> {
        column("name", valueOf = { it.id }) {
            header("N")
            width(8.dp)
            autoWidth()
            cell { item, _ -> Text(item.name ?: "…") }
        }
    }

/**
 * A row whose value arrives after it is first shown, such as a name resolved from a reference: the
 * cell is measured again with the new item, so its column can fit the value rather than the
 * placeholder it showed first.
 */
@OptIn(ExperimentalTestApi::class)
class AutoWidthLoadedValueTest {
    @Test
    fun `a cell is measured again when its row's item changes`() =
        runComposeUiTest {
            lateinit var state: TableState<String>
            var loaded by mutableStateOf(false)
            setContent {
                val columns = remember { loadingColumns() }
                state = rememberTableState(columns = persistentListOf("name"))
                Box(Modifier.size(1200.dp, 320.dp)) {
                    Table(
                        itemsCount = 5,
                        itemAt = { index -> LoadingRow(index, LOADED_NAME.takeIf { loaded }) },
                        state = state,
                        columns = columns,
                    )
                }
            }
            waitUntil { state.columns.autoWidthAppliedForData }
            waitForIdle()
            val placeholderWidth: Dp = state.columns.contentMaxWidths.getValue("name")

            loaded = true
            waitUntil { state.columns.contentMaxWidths.getValue("name") > placeholderWidth }

            assertThat(state.columns.contentMaxWidths.getValue("name")).isGreaterThan(placeholderWidth)
        }
}
