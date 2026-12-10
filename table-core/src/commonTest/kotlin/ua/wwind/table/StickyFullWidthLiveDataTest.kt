package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.math.roundToInt
import kotlin.test.Test

/** Pinned copies across a change of the rows: a copy follows its row, not an index, and keeps its slot. */
@OptIn(ExperimentalTestApi::class)
class StickyFullWidthLiveDataTest {
    @Test
    fun rowInsertedAboveAPinnedHeadingKeepsItsCopy() =
        runComposeUiTest {
            // Row 2 is the heading.
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(-2, 0, -40)) }
            var copiesComposed = 0
            val table =
                mountSticky(rows, stackedByLevel) {
                    if (LocalPinnableContainer.current == null) {
                        DisposableEffect(Unit) {
                            copiesComposed++
                            onDispose {}
                        }
                    }
                }
            scrollBodyTo(table.verticalState, 10 * pitch())
            assertThat(table.probe.pinnedRows()).containsExactly(2)
            assertThat(copiesComposed).isEqualTo(1)

            // Live data: a row arrives above the heading, whose index moves on.
            runOnIdle { rows.add(0, TreeRow(id = 1000, label = "new")) }
            waitForIdle()
            assertThat(table.probe.pinnedRows()).hasSize(1)
            assertThat(copiesComposed).isEqualTo(1)
        }

    @Test
    fun tallPinnedHeadingsKeepTheirSlotsWhenTheRowCountChanges() =
        runComposeUiTest {
            val tall: (TreeRow) -> Dp = { if (it.level != null) 70.dp else ROW_HEIGHT }
            // A cell and a pallet, both pinned over the pallet's rows.
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(0, 1, -40)) }
            val palletTops = mutableListOf<Int>()
            val table =
                mountSticky(rows, stackedByLevel, heightOf = tall) { rowIndex ->
                    if (rowIndex == 1 && LocalPinnableContainer.current == null) {
                        // Every place the pallet's copy is laid out at, frame by frame.
                        val record = Modifier.onGloballyPositioned { palletTops += it.positionInRoot().y.roundToInt() }
                        Box(Modifier.size(1.dp).then(record))
                    }
                }
            runOnIdle { table.verticalState.requestScrollToItem(12, 10) }
            waitForIdle()
            val slot = with(density) { 70.dp.roundToPx() + 1.dp.roundToPx() }
            assertThat(table.pinnedTops()).containsExactly(0 to 0, 1 to slot)

            // Rows go away below the viewport: only the row count tells.
            runOnIdle {
                palletTops.clear()
                repeat(5) { rows.removeAt(rows.lastIndex) }
            }
            waitForIdle()
            assertThat(table.pinnedTops()).containsExactly(0 to 0, 1 to slot)
            assertThat(palletTops.filter { it != table.rowsTop + slot }).isEmpty()
        }
}
