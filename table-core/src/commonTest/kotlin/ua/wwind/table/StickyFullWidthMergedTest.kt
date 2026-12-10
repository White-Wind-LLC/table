package ua.wwind.table

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import kotlin.math.roundToInt
import kotlin.test.Test

/** A merged sticky spec whose content is [ProbedMergedHeader] reporting to [probe]. */
internal fun mergedByLevel(
    probe: MergedProbe,
    lineHeight: Dp = ROW_HEIGHT,
): (HeadingProbe) -> StickyFullWidthRows<TreeRow> =
    {
        StickyFullWidthRows.Merged({ it.level }) { headings -> ProbedMergedHeader(headings, probe, lineHeight) }
    }

/** Full-width rows pin as one header the app draws from the open headings; it changes in place. */
@OptIn(ExperimentalTestApi::class)
class StickyFullWidthMergedTest {
    @Test
    fun nothingIsDrawnAtRestOrBeforeTheFirstHeading() =
        runComposeUiTest {
            val merged = MergedProbe()
            // Row 3 is the first heading.
            val table = mountSticky(tree(-3, 0, -20), mergedByLevel(merged))
            assertThat(merged.isShown).isFalse()

            scrollBodyTo(table.verticalState, 2 * pitch())
            assertThat(merged.isShown).isFalse()

            // Resting at the top edge, the heading is in full view.
            scrollBodyTo(table.verticalState, 3 * pitch())
            assertThat(merged.isShown).isFalse()

            scrollBodyTo(table.verticalState, 3 * pitch() + 1)
            assertThat(merged.rows()).containsExactly(3)
        }

    @Test
    fun contentGetsTheOpenHeadingsOutermostFirst() =
        runComposeUiTest {
            val merged = MergedProbe()
            val table = mountSticky(tree(0, 1, 2, -6, 2, -4, 1, -4, 0, -20), mergedByLevel(merged))
            scrollBodyTo(table.verticalState, 3 * pitch() + 10)
            val listed = runOnIdle { merged.listed() }
            assertThat(listed.map { it.rowIndex }).containsExactly(0, 1, 2)
            assertThat(listed.map { it.level }).containsExactly(0, 1, 2)
            assertThat(listed.map { it.item.label }).containsExactly("H0", "H1", "H2")
            assertThat(table.probe.pinnedRows()).isEmpty()
        }

    @Test
    fun nestedHeadingJoinsAtTheBottomEdge() =
        runComposeUiTest {
            val merged = MergedProbe()
            // Row 4 is a level-1 heading; the header is one row and its divider tall.
            val table = mountSticky(tree(0, -3, 1, -20), mergedByLevel(merged))
            scrollBodyTo(table.verticalState, 4 * pitch() - pitch())
            assertThat(merged.rows()).containsExactly(0)

            scrollBodyTo(table.verticalState, 4 * pitch() - pitch() + 1)
            assertThat(merged.rows()).containsExactly(0, 4)
        }

    @Test
    fun headerChangesInPlace() =
        runComposeUiTest {
            val merged = MergedProbe()
            // Row 6 is the next level-0 heading.
            val table = mountSticky(tree(0, -5, 0, -20), mergedByLevel(merged))
            scrollBodyTo(table.verticalState, 6 * pitch() - pitch())
            assertThat(merged.rows()).containsExactly(0)
            assertThat(merged.top()).isEqualTo(table.rowsTop)

            // The sibling goes under the header: the header lists it and does not move.
            scrollBodyTo(table.verticalState, 6 * pitch() - 25)
            assertThat(merged.rows()).containsExactly(6)
            assertThat(merged.top()).isEqualTo(table.rowsTop)

            scrollBodyTo(table.verticalState, 6 * pitch() + 5)
            assertThat(merged.rows()).containsExactly(6)
            assertThat(merged.top()).isEqualTo(table.rowsTop)
        }

    @Test
    fun headerHeightFollowsContent() =
        runComposeUiTest {
            val merged = MergedProbe()
            // Level-1 heading at row 4, level-2 at row 8; the header is 30 dp per listed heading.
            val table = mountSticky(tree(0, -3, 1, -3, 2, -20), mergedByLevel(merged, lineHeight = 30.dp))
            val twoLines = with(density) { 60.dp.roundToPx() + 1.dp.roundToPx() }
            scrollBodyTo(table.verticalState, 8 * pitch() - twoLines)
            assertThat(merged.rows()).containsExactly(0, 4)
            assertThat(merged.bounds().height.roundToInt()).isEqualTo(with(density) { 60.dp.roundToPx() })

            // One row tall, the header would not reach row 8 for another 20 px.
            scrollBodyTo(table.verticalState, 8 * pitch() - twoLines + 1)
            assertThat(merged.rows()).containsExactly(0, 4, 8)
        }

    @Test
    fun buttonInMergedHeaderReceivesTheClick() =
        runComposeUiTest {
            val merged = MergedProbe()
            val table = mountSticky(tree(0, -30), mergedByLevel(merged))
            scrollBodyTo(table.verticalState, 3 * pitch())
            val bounds = runOnIdle { merged.bounds() }
            onRoot().performTouchInput { click(Offset(bounds.left + 10f, bounds.top + 10f)) }
            waitForIdle()
            assertThat(merged.clicks).isEqualTo(1)
        }

    @Test
    fun clickOnEmptyPartOfMergedHeaderDoesNotReachTheRowBelow() =
        runComposeUiTest {
            val merged = MergedProbe()
            val rowClicks = mutableListOf<Int>()
            val table = mountSticky(tree(0, -30), mergedByLevel(merged), onRowClick = { rowClicks += it.id })
            scrollBodyTo(table.verticalState, 3 * pitch())
            val bounds = runOnIdle { merged.bounds() }
            onRoot().performTouchInput { click(Offset(bounds.right - 20f, bounds.center.y)) }
            waitForIdle()
            assertThat(rowClicks).isEmpty()
            assertThat(merged.clicks).isEqualTo(0)

            onNodeWithText("r6").performClick()
            waitForIdle()
            assertThat(rowClicks).containsExactly(6)
        }

    @Test
    fun mouseWheelOverMergedHeaderScrollsTheTable() =
        runComposeUiTest {
            val merged = MergedProbe()
            val table = mountSticky(tree(0, -60), mergedByLevel(merged))
            scrollBodyTo(table.verticalState, 3 * pitch())
            val bounds = runOnIdle { merged.bounds() }
            onRoot().performMouseInput {
                moveTo(Offset(bounds.right - 20f, bounds.center.y))
                scroll(10f)
            }
            waitForIdle()
            assertThat(runOnIdle { table.verticalState.firstVisibleItemIndex }).isGreaterThan(3)
        }

    @Test
    fun mergedHeaderKeepsStillOnHorizontalScroll() = runComposeUiTest { assertMergedKeepsStill(LayoutDirection.Ltr) }

    @Test
    fun mergedHeaderKeepsStillOnHorizontalScrollInRtl() =
        runComposeUiTest { assertMergedKeepsStill(LayoutDirection.Rtl) }

    private fun ComposeUiTest.assertMergedKeepsStill(layoutDirection: LayoutDirection) {
        val merged = MergedProbe()
        val table = mountSticky(tree(0, -30), mergedByLevel(merged), layoutDirection = layoutDirection)
        scrollBodyTo(table.verticalState, 3 * pitch())
        val before = runOnIdle { merged.bounds() }
        assertThat(before.width.roundToInt()).isEqualTo(with(density) { 400.dp.roundToPx() })

        runOnIdle { table.horizontalState.dispatchRawDelta(150f) }
        waitForIdle()

        assertThat(table.horizontalState.value).isEqualTo(150)
        assertThat(merged.bounds()).isEqualTo(before)
    }
}
