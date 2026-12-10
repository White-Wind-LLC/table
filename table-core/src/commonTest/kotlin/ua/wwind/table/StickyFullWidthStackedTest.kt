package ua.wwind.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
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
import assertk.assertions.isGreaterThan
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isNotEmpty
import ua.wwind.table.config.RowHeightMode
import ua.wwind.table.config.TableSettings
import kotlin.math.roundToInt
import kotlin.test.Test

/** A mounted table with its probe; [rowsTop] is the top of the rows area in root pixels. */
internal class MountedSticky(
    val probe: HeadingProbe,
    val verticalState: LazyListState,
    val horizontalState: ScrollState,
    val rowsTop: Int,
) {
    /** Tops of the pinned copies relative to the rows area, as (row, top). */
    fun pinnedTops(): List<Pair<Int, Int>> = probe.pinnedRows().map { it to probe.pinnedTop(it) - rowsTop }
}

/** Mounts a tree and reads where the rows area starts from a heading on screen. */
@OptIn(ExperimentalTestApi::class)
@Suppress("LongParameterList")
internal fun ComposeUiTest.mountSticky(
    rows: List<TreeRow>,
    sticky: (HeadingProbe) -> StickyFullWidthRows<TreeRow>?,
    settings: TableSettings = TableSettings(),
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    heightOf: (TreeRow) -> Dp = { ROW_HEIGHT },
    groupBy: Boolean = false,
    onRowClick: ((TreeRow) -> Unit)? = null,
): MountedSticky {
    val probe = HeadingProbe()
    val verticalState = LazyListState()
    val horizontalState = ScrollState(0)
    setContent {
        val fullWidthRows = remember { probedRows(probe, sticky(probe), heightOf) }
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            StickyTable(
                rows = rows,
                fullWidthRows = fullWidthRows,
                verticalState = verticalState,
                horizontalState = horizontalState,
                settings = settings,
                groupBy = groupBy,
                onRowClick = onRowClick,
            )
        }
    }
    waitForIdle()
    val rowsTop =
        runOnIdle {
            val heading = verticalState.layoutInfo.visibleItemsInfo.first { probe.hasInline(it.index) }
            // With grouping the row sits under its inline group header, which the tests account for themselves.
            probe.inlineTop(heading.index) - heading.offset
        }
    return MountedSticky(probe, verticalState, horizontalState, rowsTop)
}

internal val stackedByLevel: (HeadingProbe) -> StickyFullWidthRows<TreeRow> =
    { StickyFullWidthRows.Stacked { it.level } }

/** Cell > pallet > box, each with rows, then a second box, pallet and cell. */
private fun warehouse(): List<TreeRow> = tree(0, 1, 2, -6, 2, -4, 1, -4, 0, -20)

/** Full-width rows pin as a stack: one copy per open level, pushed out by the next heading of its level. */
@OptIn(ExperimentalTestApi::class)
class StickyFullWidthStackedTest {
    @Test
    fun nothingIsCopiedAtRest() =
        runComposeUiTest {
            val table = mountSticky(warehouse(), stackedByLevel)
            assertThat(table.probe.pinnedRows()).isEmpty()
        }

    @Test
    fun eachLevelSitsInItsSlot() =
        runComposeUiTest {
            val table = mountSticky(warehouse(), stackedByLevel)
            scrollBodyTo(table.verticalState, 3 * pitch() + 10)
            assertThat(table.pinnedTops()).containsExactly(0 to 0, 1 to pitch(), 2 to 2 * pitch())
        }

    @Test
    fun siblingPushesThePinnedHeadingOut() =
        runComposeUiTest {
            // Row 6 is the next level-0 heading.
            val table = mountSticky(tree(0, -5, 0, -20), stackedByLevel)
            scrollBodyTo(table.verticalState, 6 * pitch() - 25)
            assertThat(table.pinnedTops()).containsExactly(0 to 25 - pitch())

            scrollBodyTo(table.verticalState, 6 * pitch())
            assertThat(table.probe.pinnedRows()).isEmpty()
        }

    @Test
    fun parentLevelHeadingPushesDeeperFirst() =
        runComposeUiTest {
            // Row 6 is the next level-1 heading under the same level-0 one.
            val table = mountSticky(tree(0, 1, -4, 1, -20), stackedByLevel)
            scrollBodyTo(table.verticalState, 6 * pitch() - 60)
            assertThat(table.pinnedTops()).containsExactly(0 to 0, 1 to 60 - pitch())

            // Resting in the level-1 slot, row 6 has replaced the copy above it.
            scrollBodyTo(table.verticalState, 5 * pitch())
            assertThat(table.pinnedTops()).containsExactly(0 to 0)
        }

    @Test
    fun pushedCopyStaysInsideTheRowsArea() =
        runComposeUiTest {
            val table = mountSticky(tree(0, -5, 0, -20), stackedByLevel)
            scrollBodyTo(table.verticalState, 6 * pitch() - 25)
            // boundsInRoot is clipped by the ancestors: nothing of the copy shows over the header.
            assertThat(
                table.probe
                    .pinnedBounds(0)
                    .top
                    .roundToInt(),
            ).isGreaterThanOrEqualTo(table.rowsTop)
        }

    @Test
    fun pinnedHeadersKeepStillOnHorizontalScroll() = runComposeUiTest { assertPinnedKeepStill(LayoutDirection.Ltr) }

    @Test
    fun pinnedHeadersKeepStillOnHorizontalScrollInRtl() =
        runComposeUiTest { assertPinnedKeepStill(LayoutDirection.Rtl) }

    private fun ComposeUiTest.assertPinnedKeepStill(layoutDirection: LayoutDirection) {
        val table = mountSticky(warehouse(), stackedByLevel, layoutDirection = layoutDirection)
        scrollBodyTo(table.verticalState, 3 * pitch() + 10)
        val before = runOnIdle { table.probe.pinnedRows().map { table.probe.pinnedBounds(it) } }
        val viewportWidth = with(density) { 400.dp.roundToPx() }
        assertThat(before.map { it.width.roundToInt() }).containsExactly(viewportWidth, viewportWidth, viewportWidth)

        runOnIdle { table.horizontalState.dispatchRawDelta(150f) }
        waitForIdle()

        assertThat(table.horizontalState.value).isEqualTo(150)
        assertThat(table.probe.pinnedRows().map { table.probe.pinnedBounds(it) }).isEqualTo(before)
    }

    @Test
    fun tallHeadingGrowsItsSlot() =
        runComposeUiTest {
            val table =
                mountSticky(
                    rows = tree(0, -3, 1, -20),
                    sticky = stackedByLevel,
                    heightOf = { if (it.level == 0) 70.dp else ROW_HEIGHT },
                )
            runOnIdle { table.verticalState.requestScrollToItem(5, 0) }
            waitForIdle()
            val tallSlot = with(density) { 70.dp.roundToPx() + 1.dp.roundToPx() }
            assertThat(table.pinnedTops()).containsExactly(0 to 0, 4 to tallSlot)
        }

    @Test
    fun dynamicRowHeightMode() =
        runComposeUiTest {
            // Data rows are as tall as their text here, so no sibling heading is near enough to push.
            val settings = TableSettings(rowHeightMode = RowHeightMode.Dynamic)
            val table = mountSticky(tree(0, 1, 2, -40), stackedByLevel, settings = settings)
            runOnIdle { table.verticalState.requestScrollToItem(3, 5) }
            waitForIdle()
            assertThat(table.pinnedTops()).containsExactly(0 to 0, 1 to pitch(), 2 to 2 * pitch())
        }

    @Test
    fun buttonInPinnedCopyReceivesTheClick() =
        runComposeUiTest {
            val table = mountSticky(warehouse(), stackedByLevel)
            scrollBodyTo(table.verticalState, 3 * pitch() + 10)
            val bounds = runOnIdle { table.probe.pinnedBounds(1) }
            onRoot().performTouchInput { click(Offset(bounds.left + 10f, bounds.top + 10f)) }
            waitForIdle()
            assertThat(table.probe.clicks).containsExactly(1 to true)
        }

    @Test
    fun clickOnEmptyPartOfPinnedHeaderDoesNotReachTheRowBelow() =
        runComposeUiTest {
            val rowClicks = mutableListOf<Int>()
            val table = mountSticky(warehouse(), stackedByLevel, onRowClick = { rowClicks += it.id })
            scrollBodyTo(table.verticalState, 3 * pitch() + 10)
            // The lowest copy hides a data row; the heading's own button ends 80 dp from the start.
            val bounds = runOnIdle { table.probe.pinnedBounds(2) }
            onRoot().performTouchInput { click(Offset(bounds.right - 20f, bounds.center.y)) }
            waitForIdle()
            assertThat(rowClicks).isEmpty()
            assertThat(table.probe.clicks).isEmpty()

            // A row in view still takes its click.
            onNodeWithText("r8").performClick()
            waitForIdle()
            assertThat(rowClicks).containsExactly(8)
        }

    @Test
    fun mouseWheelOverPinnedHeaderScrollsTheTable() =
        runComposeUiTest {
            val table = mountSticky(warehouse(), stackedByLevel)
            scrollBodyTo(table.verticalState, 3 * pitch() + 10)
            val bounds = runOnIdle { table.probe.pinnedBounds(1) }
            val before = runOnIdle { table.verticalState.firstVisibleItemIndex }
            onRoot().performMouseInput {
                moveTo(Offset(bounds.right - 20f, bounds.center.y))
                scroll(10f)
            }
            waitForIdle()
            assertThat(runOnIdle { table.verticalState.firstVisibleItemIndex }).isGreaterThan(before)
        }

    @Test
    fun collapseNearTheEndDoesNotReadPastTheLastRow() =
        runComposeUiTest {
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(0, -10, 0, -10)) }
            val readsPastTheEnd = mutableListOf<Int>()
            val probe = HeadingProbe()
            val verticalState = LazyListState()
            setContent {
                val fullWidthRows = remember { probedRows(probe, stackedByLevel(probe)) }
                StickyTable(
                    rows = rows,
                    fullWidthRows = fullWidthRows,
                    verticalState = verticalState,
                    // The footer is a lazy item right after the last row.
                    settings = TableSettings(showFooter = true, footerPinned = false),
                    peekItemAt = { index ->
                        if (index >= rows.size) readsPastTheEnd += index
                        rows.getOrNull(index)
                    },
                )
            }
            runOnIdle { verticalState.requestScrollToItem(rows.size, 0) }
            waitForIdle()
            assertThat(probe.pinnedRows()).containsExactly(11)

            // Collapse the last section while scrolled to the end.
            runOnIdle { repeat(10) { rows.removeAt(rows.lastIndex) } }
            waitForIdle()
            assertThat(readsPastTheEnd).isEmpty()
            assertThat(probe.pinnedRows().filter { it >= rows.size }).isEmpty()
        }

    @Test
    fun semanticsTreeIsTheSameWithAndWithoutPinning() =
        runComposeUiTest {
            val probe = HeadingProbe()
            val verticalState = LazyListState()
            var pin by mutableStateOf(true)
            val rows = warehouse()
            setContent {
                val fullWidthRows = remember(pin) { probedRows(probe, if (pin) stackedByLevel(probe) else null) }
                StickyTable(rows = rows, fullWidthRows = fullWidthRows, verticalState = verticalState)
            }
            scrollBodyTo(verticalState, 3 * pitch() + 10)
            assertThat(probe.pinnedRows()).isNotEmpty()
            val pinned = semanticsSummary()

            pin = false
            waitForIdle()
            assertThat(probe.pinnedRows()).isEmpty()
            assertThat(semanticsSummary()).isEqualTo(pinned)
        }

    /**
     * Every node that says something, with its text and place: a node added, removed or moved shows.
     * The merged tree is the one a screen reader walks; it drops what a node clears below itself.
     */
    private fun ComposeUiTest.semanticsSummary(): List<String> =
        onAllNodes(SemanticsMatcher("says something") { it.config.iterator().hasNext() })
            .fetchSemanticsNodes()
            .map { "${it.config.getOrNull(SemanticsProperties.Text)} ${it.boundsInRoot}" }

    @Test
    fun snapshotListChangeRecomputes() =
        runComposeUiTest {
            val rows = mutableStateListOf<TreeRow>().apply { addAll(tree(0, -20)) }
            val probe = HeadingProbe()
            val verticalState = LazyListState()
            setContent {
                val fullWidthRows = remember { probedRows(probe, stackedByLevel(probe)) }
                // The loader and the count never change: only the list behind them does.
                val itemAt = remember { { index: Int -> rows[index] } }
                StickyTable(
                    rows = rows,
                    fullWidthRows = fullWidthRows,
                    verticalState = verticalState,
                    itemAt = itemAt,
                    itemsCount = 21,
                )
            }
            scrollBodyTo(verticalState, 3 * pitch())
            assertThat(probe.pinnedRows()).containsExactly(0)

            runOnIdle { rows[0] = rows[0].copy(level = null) }
            waitForIdle()
            assertThat(probe.pinnedRows()).isEmpty()
        }
}
