package ua.wwind.table

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isLessThanOrEqualTo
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
}
