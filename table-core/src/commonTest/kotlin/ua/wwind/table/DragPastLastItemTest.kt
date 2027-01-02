package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import ua.wwind.table.config.TableSettings
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import ua.wwind.table.state.TableState
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

/**
 * A row or a column thrown into the empty space after the last one lands at the end, even when the
 * pointer jumps there without crossing the items in between. A footer or an end-pinned column after
 * it is not a drop target and keeps its place.
 */
@OptIn(ExperimentalTestApi::class)
class DragPastLastItemTest {
    private fun rowTest(
        showFooter: Boolean,
        steps: Int,
    ) = runDragUiTest {
        val items = mutableStateListOf(BlockRow(0, null), BlockRow(1, null), BlockRow(2, null))
        setContent {
            val columns = remember { blockColumns() }
            val state =
                rememberTableState(
                    columns = persistentListOf("handle", "name"),
                    settings =
                        TableSettings(
                            rowReorderEnabled = true,
                            showFooter = showFooter,
                            footerPinned = false,
                        ),
                )
            Box(Modifier.size(400.dp, 640.dp)) {
                Table(
                    itemsCount = items.size,
                    itemAt = { items.getOrNull(it) },
                    state = state,
                    columns = columns,
                    rowKey = stableRowKey,
                    onRowMove = { from, to -> items.add(to, items.removeAt(from)) },
                )
            }
        }
        waitForIdle()

        onNodeWithTag("handle-0", useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, viewConfiguration.touchSlop + 1f))
            repeat(steps) { moveBy(Offset(0f, 400.dp.toPx() / steps)) }
            up()
        }
        waitForIdle()

        assertThat(items.map { it.id }).isEqualTo(listOf(1, 2, 0))
    }

    @Test
    fun `a row thrown below the last row in one jump lands last`() = rowTest(showFooter = false, steps = 1)

    @Test
    fun `a row dragged below the footer lands last among the rows`() = rowTest(showFooter = true, steps = 40)

    private fun ComposeUiTest.throwColumnPastLast(endPinned: Int): List<String> {
        lateinit var state: TableState<String>
        val columns =
            tableColumns<String, String, Unit> {
                listOf("a", "b", "c").forEach { key ->
                    column(key, valueOf = { it }) {
                        header(key.uppercase())
                        width(100.dp, 100.dp)
                        cell { _, _ -> Text("cell-$key") }
                    }
                }
            }
        setContent {
            state =
                rememberTableState(
                    columns = persistentListOf("a", "b", "c"),
                    settings = TableSettings(pinnedEndCount = endPinned),
                )
            Box(Modifier.size(900.dp, 300.dp)) {
                Table(itemsCount = 1, itemAt = { "row-$it" }, state = state, columns = columns)
            }
        }
        waitForIdle()
        onRoot().performMouseInput { moveTo(onNodeWithText("A").fetchSemanticsNode().boundsInRoot.center) }
        waitForIdle()
        val handle = onNodeWithContentDescription("Drag column").fetchSemanticsNode().boundsInRoot.center
        onRoot().performMouseInput {
            moveTo(handle)
            press()
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(500.dp.toPx(), 0f))
            release()
        }
        waitForIdle()
        return state.columns.order.toList()
    }

    @Test
    fun `a column thrown past the last column lands last`() =
        runDragUiTest {
            if (!getPlatform().isNonMobile()) return@runDragUiTest
            assertThat(throwColumnPastLast(endPinned = 0)).isEqualTo(listOf("b", "c", "a"))
        }

    @Test
    fun `a column thrown past an end-pinned column does not displace it`() =
        runDragUiTest {
            if (!getPlatform().isNonMobile()) return@runDragUiTest
            assertThat(throwColumnPastLast(endPinned = 1).last()).isEqualTo("c")
        }
}
