package ua.wwind.table

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import assertk.assertThat
import assertk.assertions.containsAll
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isNotNull
import kotlinx.coroutines.launch
import ua.wwind.table.interaction.ensureRowFullyVisible
import kotlin.test.Test

/** Keyboard moves leave the target row below the sticky `groupBy` header, with no full-width rows at all. */
@OptIn(ExperimentalTestApi::class)
class GroupStickyKeyboardTest {
    private val rows = List(60) { TreeRow(it, "r$it", group = if (it < 30) "a" else "b") }

    /** Distance from a row's lazy item top to the row: the inline header of the first row of a group. */
    private fun MountedSticky.rowTop(
        row: Int,
        groupHeader: Int,
    ): Int? = itemTop(row)?.let { it + if (row == 0 || row == 30) groupHeader else 0 }

    @Test
    fun arrowUpLeavesTheRowBelowTheStickyGroupHeader() =
        desktopOnlyTest {
            val table = mountSticky(rows, sticky = { null }, groupBy = true, focusBody = true)
            select(table, 50)
            repeat(25) {
                press(Key.DirectionUp)
                val row = checkNotNull(table.selectedRow)
                val top = runOnIdle { table.rowTop(row, pitch()) }
                assertThat(checkNotNull(top), "top of row $row").isGreaterThanOrEqualTo(pitch())
            }
            assertThat(table.selectedRow).isEqualTo(25)
        }

    @Test
    fun pageUpCountsOnlyTheRowsBelowTheStickyGroupHeader() =
        desktopOnlyTest {
            val table = mountSticky(rows, sticky = { null }, groupBy = true, focusBody = true)
            scrollBodyTo(table.verticalState, 60 * pitch())
            select(table, 59)

            // Rows lying wholly below the sticky header: what the user can read on this page.
            fun readable() =
                runOnIdle {
                    table.rowsInView(from = 0).count {
                        checkNotNull(table.rowTop(it, pitch())) >=
                            pitch()
                    }
                }
            while (table.selectedRow != 0) {
                val from = checkNotNull(table.selectedRow)
                val page = readable()
                press(Key.PageUp)
                val row = checkNotNull(table.selectedRow)
                // A longer step would pass over rows the header was covering.
                assertThat(from - row, "rows passed from row $from").isLessThanOrEqualTo(page)
                assertThat(checkNotNull(runOnIdle { table.rowTop(row, pitch()) }), "top of row $row")
                    .isGreaterThanOrEqualTo(pitch())
            }
        }

    /** Rows lying wholly below the sticky group header, the first row of a group under its inline one. */
    private fun MountedSticky.readable(groupHeader: Int): List<Int> =
        rowsInView(from = 0).filter { checkNotNull(rowTop(it, groupHeader)) >= groupHeader }

    @Test
    fun pagingPassesNoRowOverATallerGroupStart() =
        desktopOnlyTest {
            val table = mountSticky(rows, sticky = { null }, groupBy = true, focusBody = true)
            select(table, 0)
            val seen = mutableSetOf<Int>()

            fun look() = runOnIdle { seen += table.readable(pitch()) }

            // Pages until [last] is selected; a page that does not move would never end.
            fun page(
                key: Key,
                last: Int,
            ) {
                look()
                repeat(rows.size) {
                    if (table.selectedRow != last) {
                        press(key)
                        look()
                    }
                }
                assertThat(table.selectedRow).isEqualTo(last)
            }
            page(Key.PageDown, rows.lastIndex)
            assertThat(seen).containsAll(*rows.indices.toList().toTypedArray())

            seen.clear()
            page(Key.PageUp, 0)
            assertThat(seen).containsAll(*rows.indices.toList().toTypedArray())
        }

    private fun ComposeUiTest.assertComesIntoView(
        table: MountedSticky,
        row: Int,
    ) {
        runOnIdle { table.scope.launch { ensureRowFullyVisible(row, table.verticalState, table.state, density) } }
        waitForIdle()
        val top = runOnIdle { table.itemTop(row) }
        assertThat(top, "row $row is laid out").isNotNull()
        val viewport = runOnIdle { table.verticalState.layoutInfo.viewportSize.height }
        assertThat(checkNotNull(top) + pitch(), "bottom of row $row").isLessThanOrEqualTo(viewport)
    }

    @Test
    fun farJumpDownBringsTheRowIntoView() =
        desktopOnlyTest {
            // Far enough for the dividers between the rows to add up to more than a row.
            val table = mountSticky(List(200) { TreeRow(it, "r$it") }, sticky = { null })
            assertComesIntoView(table, 150)
        }

    @Test
    fun farJumpDownAcrossGroupsBringsTheRowIntoView() =
        desktopOnlyTest {
            // Every tenth row starts a group under an inline header.
            val grouped = List(200) { TreeRow(it, "r$it", group = "g${100 + it / 10}") }
            val table = mountSticky(grouped, sticky = { null }, groupBy = true)
            assertComesIntoView(table, 45)
        }
}
