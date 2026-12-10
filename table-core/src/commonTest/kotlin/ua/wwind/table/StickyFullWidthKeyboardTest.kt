package ua.wwind.table

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsAll
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import kotlinx.coroutines.launch
import ua.wwind.table.interaction.ensureRowFullyVisible
import ua.wwind.table.platform.getPlatform
import ua.wwind.table.platform.isNonMobile
import kotlin.math.roundToInt
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal fun desktopOnlyTest(block: suspend ComposeUiTest.() -> Unit) =
    runComposeUiTest {
        if (getPlatform().isNonMobile()) block()
    }

/** Keyboard moves and `ensureRowFullyVisible` leave the target row below the pinned headings. */
@OptIn(ExperimentalTestApi::class)
class StickyFullWidthKeyboardTest {
    /** Three nested headings, then data rows: deep in them all three are pinned. */
    private fun nested(): List<TreeRow> = tree(0, 1, 2, -40)

    private fun ComposeUiTest.assertArrowUpStaysBelow(
        table: MountedSticky,
        covered: () -> Int,
    ) {
        select(table, 30)
        repeat(20) {
            press(Key.DirectionUp)
            val row = checkNotNull(table.selectedRow)
            val top = runOnIdle { table.itemTop(row) }
            assertThat(top, "row $row is laid out").isNotNull()
            assertThat(checkNotNull(top), "top of row $row").isGreaterThanOrEqualTo(runOnIdle { covered() })
        }
        assertThat(table.selectedRow).isEqualTo(10)
    }

    @Test
    fun arrowUpLeavesTheSelectedRowBelowThePinnedStack() =
        desktopOnlyTest {
            val table = mountSticky(nested(), stackedByLevel, focusBody = true)
            assertArrowUpStaysBelow(table) { table.stackBottom() }
        }

    @Test
    fun arrowUpLeavesTheSelectedRowBelowTheMergedHeader() =
        desktopOnlyTest {
            val merged = MergedProbe()
            val table = mountSticky(nested(), mergedByLevel(merged), focusBody = true)
            assertArrowUpStaysBelow(table) {
                if (merged.isShown) merged.bounds().bottom.roundToInt() - table.rowsTop + 1 else 0
            }
        }

    @Test
    fun arrowUpToTheFirstRowsBringsTheHeadingsBackInline() =
        desktopOnlyTest {
            val table = mountSticky(nested(), stackedByLevel, focusBody = true)
            select(table, 30)
            repeat(40) { press(Key.DirectionUp) }
            // Row 3 is the first with cells; under its three headings nothing is left to pin.
            assertThat(table.selectedRow).isEqualTo(3)
            assertThat(runOnIdle { table.itemTop(3) }).isEqualTo(3 * pitch())
            assertThat(table.probe.pinnedRows().isEmpty()).isTrue()
        }

    @Test
    fun pagingSkipsNoRowUnderThePinnedHeadings() =
        desktopOnlyTest {
            val rows = tree(0, 1, -60)
            val table = mountSticky(rows, stackedByLevel, focusBody = true)
            select(table, 2)
            val seen = mutableSetOf<Int>()

            fun look() = runOnIdle { seen += table.rowsInView(from = table.stackBottom()) }
            look()
            while (table.selectedRow != rows.lastIndex) {
                press(Key.PageDown)
                look()
            }
            assertThat(seen).containsAll(*(2..rows.lastIndex).toList().toTypedArray())

            seen.clear()
            look()
            while (table.selectedRow != 2) {
                press(Key.PageUp)
                look()
            }
            assertThat(seen).containsAll(*(2..rows.lastIndex).toList().toTypedArray())
        }

    @Test
    fun pagingSkipsNoRowUnderTheMergedHeader() =
        desktopOnlyTest {
            val rows = tree(0, 1, -60)
            val merged = MergedProbe()
            val table = mountSticky(rows, mergedByLevel(merged), focusBody = true)
            select(table, 2)
            val seen = mutableSetOf<Int>()

            fun look() =
                runOnIdle {
                    // The header and its divider.
                    val covered = if (merged.isShown) merged.bounds().bottom.roundToInt() - table.rowsTop + 1 else 0
                    seen += table.rowsInView(from = covered)
                }
            look()
            while (table.selectedRow != rows.lastIndex) {
                press(Key.PageDown)
                look()
            }
            assertThat(seen).containsAll(*(2..rows.lastIndex).toList().toTypedArray())

            seen.clear()
            look()
            while (table.selectedRow != 2) {
                press(Key.PageUp)
                look()
            }
            assertThat(seen).containsAll(*(2..rows.lastIndex).toList().toTypedArray())
        }

    @Test
    fun jumpIntoASectionWithTallHeadingsStopsBelowThem() =
        desktopOnlyTest {
            val tall: (TreeRow) -> Dp = { if (it.level != null) 70.dp else ROW_HEIGHT }
            // Opened inside the second section: the headings of the first have never been laid out.
            val table =
                mountSticky(
                    rows = tree(0, 1, -20, 0, 1, -40),
                    sticky = stackedByLevel,
                    heightOf = tall,
                    verticalState = LazyListState(firstVisibleItemIndex = 50),
                )
            assertThat(table.probe.pinnedRows()).containsExactly(22, 23)

            runOnIdle {
                table.scope.launch { ensureRowFullyVisible(8, table.verticalState, table.state, density) }
            }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).containsExactly(0, 1)
            val slot = with(density) { 70.dp.roundToPx() + 1.dp.roundToPx() }
            assertThat(runOnIdle { table.itemTop(8) }).isEqualTo(2 * slot)
        }

    @Test
    fun ensureRowFullyVisibleBringsAHeadingUnderItsAncestors() =
        desktopOnlyTest {
            // Row 1 is a level-1 heading under row 0.
            val table = mountSticky(tree(0, 1, -60), stackedByLevel)
            scrollBodyTo(table.verticalState, 30 * pitch())

            runOnIdle {
                table.scope.launch { ensureRowFullyVisible(1, table.verticalState, table.state, density) }
            }
            waitForIdle()
            // Under its parent's slot, where it rests uncovered.
            assertThat(runOnIdle { table.itemTop(1) }).isEqualTo(pitch())

            val before = runOnIdle { table.verticalState.firstVisibleItemScrollOffset }
            runOnIdle {
                table.scope.launch { ensureRowFullyVisible(1, table.verticalState, table.state, density) }
            }
            waitForIdle()
            assertThat(runOnIdle { table.verticalState.firstVisibleItemScrollOffset }).isEqualTo(before)
            assertThat(runOnIdle { table.itemTop(1) }).isEqualTo(pitch())
        }

    @Test
    fun collapseFromPinnedCopyThenEnsureVisible() =
        desktopOnlyTest {
            // Two pallets of ten rows in one cell; row 1 is the first pallet.
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(0, 1, -10, 1, -10, 0, -30)) }
            val table = mountSticky(rows, stackedByLevel)
            table.probe.onClick = { row ->
                // The app collapses the section and brings its heading back into view.
                repeat(10) { rows.removeAt(row + 1) }
                table.scope.launch { ensureRowFullyVisible(row, table.verticalState, table.state, density) }
            }
            scrollBodyTo(table.verticalState, 6 * pitch())
            assertThat(table.probe.pinnedRows()).containsExactly(0, 1)

            val bounds = runOnIdle { table.probe.pinnedBounds(1) }
            onRoot().performTouchInput { click(Offset(bounds.left + 10f, bounds.top + 10f)) }
            waitForIdle()

            assertThat(table.probe.clicks).containsExactly(1 to true)
            assertThat(runOnIdle { table.probe.hasInline(1) }).isTrue()
            assertThat(
                runOnIdle { table.probe.inlineTop(1) } - table.rowsTop,
            ).isGreaterThanOrEqualTo(table.stackBottom())
        }
}
