package ua.wwind.table

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotNull
import kotlin.test.Test

/** Pinning in long sections, in a table too short for its headings, and in one opened scrolled. */
@OptIn(ExperimentalTestApi::class)
class StickyFullWidthScaleTest {
    /** One heading over 200 rows, with every non-loading read recorded. */
    private class LongSection {
        val rows = tree(0, -200)
        val reads = mutableListOf<Int>()
        val probe = HeadingProbe()
        val verticalState = LazyListState()
    }

    private fun ComposeUiTest.showLongSection(): LongSection {
        val section = LongSection()
        setContent {
            val fullWidthRows = remember { probedRows(section.probe, stackedByLevel(section.probe)) }
            StickyTable(
                rows = section.rows,
                fullWidthRows = fullWidthRows,
                verticalState = section.verticalState,
                peekItemAt = { index ->
                    section.reads += index
                    section.rows.getOrNull(index)
                },
            )
        }
        scrollBodyTo(section.verticalState, 100 * pitch())
        assertThat(section.probe.pinnedRows()).containsExactly(0)
        runOnIdle { section.reads.clear() }
        return section
    }

    @Test
    fun scrollingWithinARowDoesNotWalkTheSectionAgain() =
        runComposeUiTest {
            val section = showLongSection()
            scrollBodyTo(section.verticalState, 100 * pitch() + 3)
            assertThat(section.probe.pinnedRows()).containsExactly(0)
            // Row 0 is the pinned heading, read for its copy; the rows between are the walk.
            assertThat(runOnIdle { section.reads.filter { it in 1 until 100 } }).isEmpty()
        }

    @Test
    fun scrollingToTheNextRowsDoesNotWalkTheSectionAgain() =
        runComposeUiTest {
            val section = showLongSection()
            scrollBodyTo(section.verticalState, 103 * pitch())
            scrollBodyTo(section.verticalState, 99 * pitch())
            assertThat(section.probe.pinnedRows()).containsExactly(0)
            assertThat(runOnIdle { section.reads.filter { it in 1 until 99 } }).isEmpty()
        }

    @Test
    fun aRowTurnedIntoAHeadingAboveTheViewportPins() =
        runComposeUiTest {
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(0, -200)) }
            val probe = HeadingProbe()
            val verticalState = LazyListState()
            setContent {
                val fullWidthRows = remember { probedRows(probe, stackedByLevel(probe)) }
                // The same count and the same accessor: only the row itself tells of the change.
                StickyTable(rows = rows, fullWidthRows = fullWidthRows, verticalState = verticalState)
            }
            scrollBodyTo(verticalState, 100 * pitch())
            assertThat(probe.pinnedRows()).containsExactly(0)

            runOnIdle { rows[50] = rows[50].copy(label = "H50", level = 1) }
            waitForIdle()
            assertThat(probe.pinnedRows()).containsExactly(0, 50)

            runOnIdle { rows[50] = rows[50].copy(label = "r50", level = null) }
            waitForIdle()
            assertThat(probe.pinnedRows()).containsExactly(0)
        }

    @Test
    fun aShortTablePinsOnlyTheHeadingsThatLeaveARowInView() =
        runComposeUiTest {
            val table = mountSticky(tree(0, 1, 2, 3, -40), stackedByLevel, height = 180.dp)
            scrollBodyTo(table.verticalState, 20 * pitch())
            val viewport = runOnIdle { table.verticalState.layoutInfo.viewportSize.height }
            val fitting = viewport / pitch() - 1
            // The table is short enough for the test to mean something.
            assertThat(fitting).isLessThanOrEqualTo(3)
            assertThat(table.probe.pinnedRows()).isEqualTo((0 until fitting).toList())
            assertThat(runOnIdle { table.rowsInView(from = table.stackBottom()) }).isNotEmpty()
        }

    @Test
    fun arrowUpInAShortTableKeepsTheSelectedRowInView() =
        desktopOnlyTest {
            val table = mountSticky(tree(0, 1, 2, 3, -40), stackedByLevel, focusBody = true, height = 180.dp)
            select(table, 30)
            repeat(5) {
                press(Key.DirectionUp)
                val row = checkNotNull(table.selectedRow)
                val top = runOnIdle { table.itemTop(row) }
                val viewport = runOnIdle { table.verticalState.layoutInfo.viewportSize.height }
                assertThat(top, "row $row is laid out").isNotNull()
                assertThat(checkNotNull(top), "top of row $row").isGreaterThanOrEqualTo(table.stackBottom())
                assertThat(checkNotNull(top) + pitch(), "bottom of row $row").isLessThanOrEqualTo(viewport)
            }
            assertThat(table.selectedRow).isEqualTo(25)
        }

    @Test
    fun mergedHeaderOfATableOpenedScrolledListsTheHeadingsAtItsEdge() =
        runComposeUiTest {
            // A cell, then pallets of three rows each.
            val rows = tree(0, 1, -3, 1, -3, 1, -3, 1, -3, 1, -3, 1, -3, 1, -3, 1, -3)
            var listed = emptyList<Int>()
            val sticky =
                StickyFullWidthRows.Merged<TreeRow>({ it.level }) { headings ->
                    SideEffect { listed = headings.map { it.rowIndex } }
                    // Long enough to wrap into many lines if it were ever laid out with no width.
                    Text(headings.joinToString(" > ") { "${it.item.label} and a long tail" })
                }
            val probe = HeadingProbe()
            setContent {
                val fullWidthRows =
                    remember {
                        FullWidthRows<TreeRow>(
                            isFullWidth = { it.level != null },
                            content = { rowIndex, item -> ProbedHeading(rowIndex, item, probe) },
                            sticky = sticky,
                        )
                    }
                // Opened where it was left: row 10, inside the pallet that starts at row 9.
                StickyTable(
                    rows = rows,
                    fullWidthRows = fullWidthRows,
                    verticalState = remember { LazyListState(firstVisibleItemIndex = 10) },
                )
            }
            waitForIdle()
            assertThat(runOnIdle { listed }).containsExactly(0, 9)
        }
}
