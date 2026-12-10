package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ua.wwind.table.component.body.StickyRowsModel
import ua.wwind.table.state.rememberTableState
import kotlin.test.Test

private data class Leveled(
    val level: Int?,
)

private fun model(
    levels: List<Int?>,
    sticky: StickyFullWidthRows<Any>,
    measured: Map<Int, Int> = emptyMap(),
    groupHeaderPx: Int = 0,
): StickyRowsModel {
    val items = levels.map { Leveled(it) }
    return StickyRowsModel(
        sticky = sticky,
        fullWidthRows = FullWidthRows(isFullWidth = { (it as Leveled).level != null }, content = { _, _ -> }, sticky),
        peek = { items.getOrNull(it) },
        itemsCount = items.size,
        groupValueOf = null,
        groupHeaderPx = groupHeaderPx,
        rowHeightPx = 40,
        dividerPx = 1,
        measuredRowHeights = measured,
    )
}

private val byLevel: (Any) -> Int? = { (it as Leveled).level }

@OptIn(ExperimentalTestApi::class)
class StickyRowsModelTest {
    @Test
    fun topInsetForStackedSumsOpenHeadingsAboveTheRow() {
        val model = model(listOf(0, 1, null), StickyFullWidthRows.Stacked(byLevel), measured = mapOf(0 to 50))
        assertThat(model.topInsetFor(2)).isEqualTo(51 + 41)
        assertThat(model.topInsetFor(1)).isEqualTo(51)
        assertThat(model.topInsetFor(0)).isEqualTo(0)
    }

    @Test
    fun topInsetForMergedIsTheHeaderWhenAHeadingIsOpenAbove() {
        val model = model(listOf(0, 1, null), StickyFullWidthRows.Merged(byLevel) {})
        model.mergedHeaderPx = 44
        assertThat(model.topInsetFor(2)).isEqualTo(44)
        assertThat(model.topInsetFor(1)).isEqualTo(44)
        assertThat(model.topInsetFor(0)).isEqualTo(0)
    }

    @Test
    fun topInsetForAddsTheGroupHeader() {
        val model = model(listOf(0, null), StickyFullWidthRows.Stacked(byLevel), groupHeaderPx = 41)
        assertThat(model.topInsetFor(0)).isEqualTo(41)
        assertThat(model.topInsetFor(1)).isEqualTo(41 + 41)
    }

    @Test
    fun levelAtAnswersNotLoadedPastTheListWithoutReadingIt() {
        val reads = mutableListOf<Int>()
        val model =
            StickyRowsModel(
                sticky = StickyFullWidthRows.Stacked(byLevel),
                fullWidthRows = FullWidthRows(isFullWidth = { true }, content = { _, _ -> }),
                peek = {
                    reads += it
                    Leveled(0)
                },
                itemsCount = 2,
                groupValueOf = null,
                groupHeaderPx = 0,
                rowHeightPx = 40,
                dividerPx = 1,
                measuredRowHeights = emptyMap(),
            )
        assertThat(model.levelAt(2)).isEqualTo(ua.wwind.table.component.body.ROW_NOT_LOADED)
        assertThat(model.levelAt(-1)).isEqualTo(ua.wwind.table.component.body.ROW_NOT_LOADED)
        assertThat(reads).isEmpty()
    }

    /** Without `sticky` the table reads the rows it draws and their neighbours, as before pinning existed. */
    @Test
    fun noStickyReadsNoRowFarAboveTheViewport() =
        runComposeUiTest {
            val rows = List(200) { it }
            val reads = mutableListOf<Int>()
            val verticalState = LazyListState()
            var scroll: (suspend () -> Unit) -> Unit = {}
            setContent {
                val columns =
                    remember {
                        tableColumns<Int, String, Unit> {
                            column("n", valueOf = { it }) {
                                header("N")
                                cell { item, _ -> Text("row $item") }
                            }
                        }
                    }
                val state = rememberTableState(columns = persistentListOf("n"))
                val fullWidthRows =
                    remember { FullWidthRows<Int>(isFullWidth = { it % 10 == 0 }, content = { _, n -> Text("h $n") }) }
                val scope = rememberCoroutineScope()
                scroll = { block -> scope.launch { block() } }
                Box(Modifier.size(400.dp, 320.dp)) {
                    Table(
                        itemsCount = rows.size,
                        itemAt = { index ->
                            reads += index
                            rows[index]
                        },
                        state = state,
                        columns = columns,
                        verticalState = verticalState,
                        fullWidthRows = fullWidthRows,
                        peekItemAt = { index -> rows.getOrNull(index) },
                    )
                }
            }
            scroll { verticalState.scrollToItem(100) }
            waitForIdle()
            reads.clear()
            scroll { verticalState.dispatchRawDelta(40f) }
            waitForIdle()
            assertThat(reads.filter { it < 90 }).isEmpty()
        }
}
