package ua.wwind.table.sample.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import ua.wwind.table.sample.viewmodel.SampleViewModel
import kotlin.test.Test

/** The tree demo pins its headings, and a pinned heading collapses its section like the row does. */
@OptIn(ExperimentalTestApi::class)
class TreeDemoTest {
    private val treeRows = hasScrollToIndexAction() and hasAnyAncestor(hasTestTag("tree-demo"))

    /** Opens the tree demo in [mode] and scrolls to goods inside `Cell 1 > Pallet 1-1 > Box 1-1-1`. */
    private fun ComposeUiTest.openTreeDeepInTheFirstBox(mode: String) {
        setContent {
            Box(Modifier.size(1500.dp, 950.dp)) { SampleApp(viewModel = SampleViewModel()) }
        }
        onNodeWithText("Tree demo").performClick()
        waitForIdle()
        onNodeWithTag("tree-sticky-$mode").performClick()
        waitForIdle()
        onNodeWithText("Cell 1").assertIsDisplayed()

        // Cell 1, four goods of its own, Pallet 1-1, Box 1-1-1, then that box's goods.
        onNode(treeRows).performScrollToIndex(8)
        waitForIdle()
        // Its row is scrolled away, and a pinned heading is not in the accessibility tree.
        onNodeWithText("Cell 1").assertDoesNotExist()
        onNodeWithText("Item 1-1-1-2").assertIsDisplayed()
    }

    /** Clicks the start of the first pinned line, where the outermost heading's toggle is. */
    private fun ComposeUiTest.clickTheTopLeftOfTheRows() {
        val rows = onNode(treeRows).fetchSemanticsNode().boundsInRoot
        onRoot().performTouchInput { click(Offset(rows.left + 30f, rows.top + 26f)) }
        waitForIdle()
    }

    @Test
    fun stackedModeCollapsesFromThePinnedHeading() =
        runComposeUiTest {
            openTreeDeepInTheFirstBox("stacked")
            clickTheTopLeftOfTheRows()

            // The cell collapsed and its own row came back into view.
            onNodeWithText("Cell 1").assertIsDisplayed()
            onNodeWithText("Pallet 1-1").assertDoesNotExist()
            onNodeWithText("Cell 2").assertIsDisplayed()
        }

    @Test
    fun mergedModeCollapsesFromTheBreadcrumb() =
        runComposeUiTest {
            openTreeDeepInTheFirstBox("merged")
            clickTheTopLeftOfTheRows()

            onNodeWithText("Cell 1").assertIsDisplayed()
            onNodeWithText("Pallet 1-1").assertDoesNotExist()
            onNodeWithText("Cell 2").assertIsDisplayed()
        }

    @Test
    fun offModeScrollsTheHeadingsAway() =
        runComposeUiTest {
            openTreeDeepInTheFirstBox("off")
            clickTheTopLeftOfTheRows()

            // Nothing is pinned, so the click landed on a goods row and collapsed nothing.
            onNodeWithText("Item 1-1-1-2").assertIsDisplayed()
            onNodeWithText("Cell 1").assertDoesNotExist()
        }
}
