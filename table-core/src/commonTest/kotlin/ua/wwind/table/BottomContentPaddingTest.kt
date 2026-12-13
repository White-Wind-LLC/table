package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isNotNull
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ua.wwind.table.interaction.ensureRowFullyVisible
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

/** `bottomContentPadding`: room below the last row for a bar laid over the bottom of the table. */
@OptIn(ExperimentalTestApi::class)
class BottomContentPaddingTest {
    private val rowCount = 50
    private val padding = 64.dp

    private class Mounted(
        val state: TableState<String>,
        val verticalState: LazyListState,
        val scope: CoroutineScope,
    )

    private fun ComposeUiTest.mount(): Mounted {
        lateinit var mounted: Mounted
        setContent {
            val columns =
                remember {
                    tableColumns<String, String, Unit> {
                        column("name", valueOf = { it }) {
                            header("Name")
                            width(120.dp, 120.dp)
                            cell { item, _ -> Text(item) }
                        }
                    }
                }
            val state = rememberTableState(columns = persistentListOf("name"))
            val verticalState = remember { LazyListState() }
            mounted = Mounted(state, verticalState, rememberCoroutineScope())
            Box(Modifier.size(400.dp)) {
                Table(
                    itemsCount = rowCount,
                    itemAt = { "row $it" },
                    state = state,
                    columns = columns,
                    verticalState = verticalState,
                    bottomContentPadding = padding,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        waitForIdle()
        return mounted
    }

    /** Bottom of [row]'s lazy item, in px from the top of the viewport, once it is laid out. */
    private fun Mounted.rowBottom(row: Int = rowCount - 1): Int? =
        verticalState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == row }
            ?.let { it.offset + it.size }

    private fun Mounted.viewportHeight(): Int = verticalState.layoutInfo.viewportSize.height

    @Test
    fun `the last row rests above the padding at the end of the list`() =
        runComposeUiTest {
            val table = mount()
            runOnIdle { table.verticalState.requestScrollToItem(rowCount - 1) }
            waitForIdle()
            val paddingPx = with(density) { padding.roundToPx() }
            val bottom = runOnIdle { table.rowBottom() }
            assertThat(bottom, "last row is laid out").isNotNull()
            assertThat(runOnIdle { table.verticalState.layoutInfo.afterContentPadding }).isEqualTo(paddingPx)
            assertThat(checkNotNull(bottom), "bottom of the last row")
                .isEqualTo(runOnIdle { table.viewportHeight() } - paddingPx)
        }

    @Test
    fun `a row brought into view from below rests above the padding`() =
        desktopOnlyTest {
            val table = mount()
            // Far from the end, so the list is not held at its end and the row lands where it is asked to.
            val row = 30
            runOnIdle {
                table.scope.launch { ensureRowFullyVisible(row, table.verticalState, table.state, density) }
            }
            waitForIdle()
            val paddingPx = with(density) { padding.roundToPx() }
            val bottom = runOnIdle { table.rowBottom(row) }
            assertThat(bottom, "row $row is laid out").isNotNull()
            assertThat(checkNotNull(bottom), "bottom of row $row")
                .isLessThanOrEqualTo(runOnIdle { table.viewportHeight() } - paddingPx)
        }
}
