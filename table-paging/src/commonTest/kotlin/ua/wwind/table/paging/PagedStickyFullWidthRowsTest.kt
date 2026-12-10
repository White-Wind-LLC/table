package ua.wwind.table.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentMap
import ua.wwind.paging.core.LoadState
import ua.wwind.paging.core.PagingData
import ua.wwind.paging.core.PagingMap
import ua.wwind.table.FullWidthRows
import ua.wwind.table.StickyFullWidthRows
import ua.wwind.table.state.rememberTableState
import ua.wwind.table.tableColumns
import kotlin.test.Test

private data class Node(
    val name: String,
    val level: Int? = null,
)

private const val TOTAL = 200

/** Rows 80..139 are loaded; row 90 is a level-1 heading whose level-0 parent is far above, not loaded. */
private fun windowData(asked: MutableList<Int>): PagingData<Node> =
    PagingData(
        data =
            PagingMap(
                size = TOTAL,
                values =
                    (80 until 140)
                        .associateWith { if (it == 90) Node("Pallet", level = 1) else Node("row $it") }
                        .toPersistentMap(),
                onGet = { asked += it },
            ),
        loadState = LoadState.Success,
        prefetchState = LoadState.Success,
        retry = {},
    )

/** Pinning in the paged `Table` reads the loaded window and never makes the pager load a row. */
@OptIn(ExperimentalTestApi::class)
class PagedStickyFullWidthRowsTest {
    @Test
    fun walkDoesNotAskThePagerForRowsAboveTheViewport() =
        runComposeUiTest {
            val asked = mutableListOf<Int>()
            // Opened in the middle of the list: the rows at the top are never on screen.
            val verticalState = LazyListState(firstVisibleItemIndex = 100)
            setContent {
                val columns =
                    remember {
                        tableColumns<Node, String, Unit> {
                            column("name", valueOf = { it.name }) {
                                header("Name")
                                cell { item, _ -> Text(item.name) }
                            }
                        }
                    }
                val state = rememberTableState(columns = persistentListOf("name"))
                val items = remember { windowData(asked) }
                val fullWidthRows =
                    remember {
                        FullWidthRows<Node>(
                            isFullWidth = { it.level != null },
                            content = { _, item -> Text(item.name) },
                            sticky = StickyFullWidthRows.Stacked { it.level },
                        )
                    }
                Box(Modifier.size(400.dp, 320.dp)) {
                    Table(
                        items = items,
                        state = state,
                        columns = columns,
                        verticalState = verticalState,
                        fullWidthRows = fullWidthRows,
                    )
                }
            }
            waitForIdle()

            // The heading's row is scrolled away, so the one on screen is its pinned copy: the part of
            // the chain that is loaded pins.
            assertThat(onAllNodesWithText("Pallet", useUnmergedTree = true).fetchSemanticsNodes().size).isEqualTo(1)
            // The walk back from the viewport passed rows 99..80 and stopped at row 79 without asking for it.
            assertThat(asked.filter { it < 95 }).isEmpty()
        }
}
