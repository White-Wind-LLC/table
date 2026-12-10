package ua.wwind.table

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import ua.wwind.table.component.body.StickyRowsModel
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

    /**
     * Without `sticky` the table reads the rows it draws and their neighbours, as before pinning
     * existed. The table is grouped, so that the rows model exists and the keyboard asks it: with
     * neither `sticky` nor `groupBy` there is no model to read anything.
     */
    @Test
    fun noStickyReadsNoRowFarAboveTheViewport() =
        desktopOnlyTest {
            val reads = mutableListOf<Int>()
            // A heading every tenth row, none pinned.
            val rows = List(200) { TreeRow(it, "r$it", level = if (it % 10 == 0) 0 else null) }
            val table = mountSticky(rows, sticky = { null }, groupBy = true, focusBody = true, onRead = { reads += it })
            runOnIdle { table.verticalState.requestScrollToItem(100) }
            waitForIdle()
            select(table, 105)
            runOnIdle { reads.clear() }

            runOnIdle { table.verticalState.dispatchRawDelta(40f) }
            waitForIdle()
            listOf(Key.DirectionUp, Key.DirectionDown, Key.PageDown, Key.PageUp).forEach { press(it) }
            assertThat(table.selectedRow).isNotNull()
            // A page above the viewport is as far as paging looks.
            assertThat(reads.filter { it < 80 }).isEmpty()
        }
}
