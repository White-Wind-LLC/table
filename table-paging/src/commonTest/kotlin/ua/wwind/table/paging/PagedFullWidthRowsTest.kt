package ua.wwind.table.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentMap
import ua.wwind.paging.core.LoadState
import ua.wwind.paging.core.PagingData
import ua.wwind.paging.core.PagingMap
import ua.wwind.table.FullWidthRows
import ua.wwind.table.state.rememberTableState
import ua.wwind.table.tableColumns
import kotlin.test.Test

private data class Entry(
    val name: String,
    val heading: Boolean = false,
)

private val entries = listOf(Entry("data 1"), Entry("Cell A", heading = true), Entry("data 2"))

private fun entriesData(): PagingData<Entry> =
    PagingData(
        data =
            PagingMap(
                size = entries.size,
                values = entries.withIndex().associate { it.index to it.value }.toPersistentMap(),
                onGet = {},
            ),
        loadState = LoadState.Success,
        prefetchState = LoadState.Success,
        retry = {},
    )

/** The paged `Table` passes full-width rows through to the core table. */
@OptIn(ExperimentalTestApi::class)
class PagedFullWidthRowsTest {
    @Test
    fun pagedTableDrawsAFullWidthRow() =
        runComposeUiTest {
            setContent {
                val columns =
                    remember {
                        tableColumns<Entry, String, Unit> {
                            column("name", valueOf = { it.name }) {
                                header("Name")
                                width(120.dp, 120.dp)
                                resizable(false)
                                cell { item, _ -> Text(item.name) }
                            }
                        }
                    }
                val state = rememberTableState(columns = persistentListOf("name"))
                val items = remember { entriesData() }
                val fullWidthRows =
                    remember {
                        FullWidthRows<Entry>(
                            isFullWidth = { it.heading },
                            content = { _, item -> Text(item.name, Modifier.testTag("heading")) },
                        )
                    }
                Box(Modifier.size(400.dp)) {
                    Table(items = items, state = state, columns = columns, fullWidthRows = fullWidthRows)
                }
            }
            onNodeWithTag("heading").assertIsDisplayed()
            assertThat(onAllNodesWithText("Cell A").fetchSemanticsNodes().size).isEqualTo(1)
            onNodeWithText("data 1").assertIsDisplayed()
            onNodeWithText("data 2").assertIsDisplayed()
        }
}
