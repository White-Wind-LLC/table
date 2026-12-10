package ua.wwind.table

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import ua.wwind.table.component.body.HeadingRef
import ua.wwind.table.component.body.MergedHold
import ua.wwind.table.component.body.ROW_NOT_LOADED
import ua.wwind.table.component.body.ROW_PLAIN
import ua.wwind.table.component.body.RowBox
import ua.wwind.table.component.body.holdsAt
import ua.wwind.table.component.body.mergedHeadings
import ua.wwind.table.component.body.nextMergedHold
import ua.wwind.table.component.body.openHeadings
import ua.wwind.table.component.body.stackedPinned
import kotlin.test.Test

private const val ROW = 40

/** A plain row in a list of levels. */
private val P: Int? = null

private val noGroups: (Int) -> Boolean = { false }

/** Levels by row; null is a plain row, and a row past the list is plain too. */
private fun levels(vararg levels: Int?): (Int) -> Int = { row -> levels.getOrNull(row) ?: ROW_PLAIN }

/** [count] contiguous rows of [ROW] px, scrolled up by [scrolledBy]; rows entirely above the top are left out. */
private fun rows(
    count: Int,
    scrolledBy: Int = 0,
): List<RowBox> =
    List(count) { index ->
        val top = index * ROW - scrolledBy
        RowBox(index = index, itemTop = top, top = top, bottom = top + ROW)
    }.filter { it.bottom > 0 }

/** Pinned copies as (row, top) pairs. */
private fun pinnedTops(
    rows: List<RowBox>,
    levelAt: (Int) -> Int,
    topInset: Int = 0,
    viewportHeight: Int = 320,
    startsGroup: (Int) -> Boolean = noGroups,
    heightOf: (Int) -> Int = { ROW },
): List<Pair<Int, Int>> =
    stackedPinned(rows, topInset, viewportHeight, levelAt, startsGroup, heightOf).map { it.heading.rowIndex to it.top }

class StickyRowsLayoutTest {
    @Test
    fun openHeadingsNested() {
        val levelAt = levels(0, P, 1, P, 2, P)
        assertThat(openHeadings(5, levelAt, noGroups))
            .containsExactly(HeadingRef(0, 0), HeadingRef(2, 1), HeadingRef(4, 2))
        assertThat(openHeadings(3, levelAt, noGroups)).containsExactly(HeadingRef(0, 0), HeadingRef(2, 1))
    }

    @Test
    fun openHeadingsSiblingClosesDeeper() {
        assertThat(openHeadings(5, levels(0, 1, 2, P, 1, P), noGroups))
            .containsExactly(HeadingRef(0, 0), HeadingRef(4, 1))
    }

    @Test
    fun openHeadingsSkippedLevels() {
        assertThat(openHeadings(2, levels(0, 2, P), noGroups)).containsExactly(HeadingRef(0, 0), HeadingRef(1, 2))
    }

    @Test
    fun openHeadingsStopsAtLevelZero() {
        val asked = mutableListOf<Int>()
        val levelAt = levels(0, P, 0, P)
        val headings =
            openHeadings(
                3,
                { row ->
                    asked += row
                    levelAt(row)
                },
                noGroups,
            )
        assertThat(headings).containsExactly(HeadingRef(2, 0))
        assertThat(asked).containsExactly(3, 2)
    }

    @Test
    fun openHeadingsStopsAtUnloadedRow() {
        val levelAt = levels(0, P, 1, P)
        val withGap: (Int) -> Int = { row -> if (row == 1) ROW_NOT_LOADED else levelAt(row) }
        assertThat(openHeadings(3, withGap, noGroups)).containsExactly(HeadingRef(2, 1))
    }

    @Test
    fun openHeadingsStopsAtGroupBoundary() {
        val levelAt = levels(0, P, P)
        val startsGroup: (Int) -> Boolean = { it == 2 }
        assertThat(openHeadings(2, levelAt, startsGroup)).isEmpty()
        assertThat(openHeadings(1, levelAt, startsGroup)).containsExactly(HeadingRef(0, 0))
    }

    @Test
    fun openHeadingsIncludesTheHeadingItself() {
        assertThat(openHeadings(1, levels(0, 1), noGroups)).containsExactly(HeadingRef(0, 0), HeadingRef(1, 1))
    }

    @Test
    fun stackedNothingAtRest() {
        assertThat(pinnedTops(rows(10), levels(0, 1, P))).isEmpty()
    }

    @Test
    fun stackedPinsOnceScrolledPastSlot() {
        val levelAt = levels(0, P, 1, P)
        assertThat(pinnedTops(rows(12, scrolledBy = 1), levelAt)).containsExactly(0 to 0)
        assertThat(pinnedTops(rows(12, scrolledBy = 41), levelAt)).containsExactly(0 to 0, 2 to 40)
    }

    @Test
    fun stackedSiblingPushes() {
        val levelAt = levels(0, P, P, 0, P)
        // Row 3 starts at 120; scrolled by 95 its top is 25.
        assertThat(pinnedTops(rows(12, scrolledBy = 95), levelAt)).containsExactly(0 to -15)
        // Resting in the slot, row 3 is not copied and has pushed the previous heading out.
        assertThat(pinnedTops(rows(12, scrolledBy = 120), levelAt)).isEmpty()
    }

    @Test
    fun stackedShallowerPushesDeeperFirst() {
        val levelAt = levels(0, 1, P, P, 1, P)
        // Row 4 at 60: under the level-1 slot (40..80), so only the level-1 copy moves.
        assertThat(pinnedTops(rows(12, scrolledBy = 100), levelAt)).containsExactly(0 to 0, 1 to 20)
        // Row 4 at 40: it rests in the level-1 slot; the old level-1 copy is gone.
        assertThat(pinnedTops(rows(12, scrolledBy = 120), levelAt)).containsExactly(0 to 0)
    }

    @Test
    fun stackedUsesMeasuredHeights() {
        val pinned =
            stackedPinned(
                rows = rows(12, scrolledBy = 41),
                topInset = 0,
                viewportHeight = 320,
                levelAt = levels(0, P, 1, P),
                startsGroup = noGroups,
                heightOf = { row -> if (row == 0) 70 else ROW },
            )
        assertThat(pinned.map { it.heading.rowIndex to it.slotTop }).containsExactly(0 to 0, 2 to 70)
    }

    @Test
    fun stackedStartsUnderTheTopInset() {
        assertThat(pinnedTops(rows(12, scrolledBy = 41), levels(0, P, P), topInset = 30)).containsExactly(0 to 30)
    }

    @Test
    fun stackedGroupBoundaryPushes() {
        // Row 3 opens a group: its lazy item starts with a 40 px inline group header.
        val rows =
            listOf(
                RowBox(index = 2, itemTop = -10, top = -10, bottom = 30),
                RowBox(index = 3, itemTop = 30, top = 70, bottom = 110),
                RowBox(index = 4, itemTop = 110, top = 110, bottom = 150),
            )
        assertThat(pinnedTops(rows, levels(0, P, P, P, P), startsGroup = { it == 3 })).containsExactly(0 to -10)
    }

    @Test
    fun stackedPinsOnlyTheHeadingsThatFitTheViewport() {
        val pinned = pinnedTops(rows(30, scrolledBy = 400), levels(0, 1, 2, 3, 4, P), viewportHeight = 100)
        assertThat(pinned).containsExactly(0 to 0, 1 to 40)
    }

    @Test
    fun stackedLeavesTheReserveFreeUnderTheStack() {
        val pinned =
            stackedPinned(
                rows = rows(30, scrolledBy = 400),
                topInset = 0,
                viewportHeight = 100,
                levelAt = levels(0, 1, 2, 3, 4, P),
                startsGroup = noGroups,
                heightOf = { ROW },
                reserve = ROW,
            )
        assertThat(pinned.map { it.heading.rowIndex }).containsExactly(0)
    }

    @Test
    fun openHeadingsStopsAtAKnownRow() {
        val asked = mutableListOf<Int>()
        val levelAt = levels(0, 1, P, 2, P, 1, P)
        val known = mapOf(4 to listOf(HeadingRef(0, 0), HeadingRef(1, 1), HeadingRef(3, 2)))
        val headings =
            openHeadings(
                row = 6,
                levelAt = { row ->
                    asked += row
                    levelAt(row)
                },
                startsGroup = noGroups,
                known = known::get,
            )
        // Row 5 closes the level-1 section known at row 4, and everything under it.
        assertThat(headings).containsExactly(HeadingRef(0, 0), HeadingRef(5, 1))
        assertThat(asked).containsExactly(6, 5)
    }

    @Test
    fun mergedNothingAtRest() {
        assertThat(mergedHeadings(rows(10), 0, ROW, levels(0, P, P), noGroups)).isEmpty()
    }

    @Test
    fun mergedAppearsWhenFirstHeadingLeavesTheTopEdge() {
        assertThat(mergedHeadings(rows(10, scrolledBy = 1), 0, ROW, levels(0, P, P), noGroups))
            .containsExactly(HeadingRef(0, 0))
    }

    @Test
    fun mergedAppearsBeforeItsHeightIsKnown() {
        assertThat(mergedHeadings(rows(10, scrolledBy = 1), 0, 0, levels(0, P, P), noGroups))
            .containsExactly(HeadingRef(0, 0))
    }

    @Test
    fun mergedNestedHeadingJoinsAtBottomEdge() {
        val levelAt = levels(0, P, P, 1, P)
        // Row 3 starts at 120: scrolled by 80 it touches the bottom edge (40), by 81 it is under it.
        assertThat(mergedHeadings(rows(12, scrolledBy = 80), 0, ROW, levelAt, noGroups))
            .containsExactly(HeadingRef(0, 0))
        assertThat(mergedHeadings(rows(12, scrolledBy = 81), 0, ROW, levelAt, noGroups))
            .containsExactly(HeadingRef(0, 0), HeadingRef(3, 1))
    }

    @Test
    fun mergedNeverHidesAHeadingWithoutListingIt() {
        val tree = arrayOf(0, P, 1, P, 2, P, P, 0, P, 1, P, P, P, P, P, P, P, P)
        val levelAt = levels(*tree)
        val edge = 50
        for (scrolledBy in 1..400) {
            val visible = rows(tree.size, scrolledBy)
            val listed = mergedHeadings(visible, 0, edge, levelAt, noGroups)
            if (listed.isEmpty()) continue
            val under = visible.filter { it.top < edge && levelAt(it.index) != ROW_PLAIN }
            under.forEach { heading ->
                val level = levelAt(heading.index)
                // A heading under the header is listed, unless a later heading under it closed its section.
                val closed = under.any { it.index > heading.index && levelAt(it.index) <= level }
                assertThat(closed || HeadingRef(heading.index, level) in listed, "scrolled by $scrolledBy").isTrue()
            }
        }
    }

    @Test
    fun mergedEmptyWhenGroupBoundaryUnderTheHeader() {
        // The sticky group header covers 0..40, the merged header 40..80; row 2 opens the next group.
        val rows =
            listOf(
                RowBox(index = 1, itemTop = 30, top = 30, bottom = 70),
                RowBox(index = 2, itemTop = 70, top = 110, bottom = 150),
            )
        assertThat(mergedHeadings(rows, 40, 80, levels(0, P, P), startsGroup = { it == 2 })).isEmpty()
    }

    /**
     * A cell over its rows, then two collapsed pallets at rows 4 and 5, scrolled so that row 4 is
     * one pixel under an edge at 130: the header that lists it is 80 tall, the one before it 130.
     */
    private val collapsedPallets = levels(0, P, P, P, 1, 1, P, P, P)

    private fun palletsScrolledBy(px: Int) = rows(9, scrolledBy = px)

    private val palletAtTheEdge = palletsScrolledBy(31)

    private fun palletHeadings(
        edge: Int,
        hold: MergedHold? = null,
        visible: List<RowBox> = palletAtTheEdge,
    ) = mergedHeadings(visible, topInset = 0, edge = edge, collapsedPallets, noGroups, hold = hold)

    @Test
    fun shorterHeaderHoldsTheRowItReadItsHeadingsAt() {
        val hold =
            nextMergedHold(palletAtTheEdge, topInset = 0, edge = 130, measured = 80, inForce = null) {
                palletHeadings(it)
            }
        assertThat(hold).isEqualTo(MergedHold(row = 4, edge = 130))
        // At its own edge the header would drop the pallet; the hold keeps it listed.
        assertThat(palletHeadings(edge = 80)).containsExactly(HeadingRef(0, 0))
        assertThat(palletHeadings(edge = 80, hold = hold)).containsExactly(HeadingRef(0, 0), HeadingRef(4, 1))
    }

    @Test
    fun noHoldWhenTheShorterHeaderListsTheSame() {
        val sameHeadings = { _: Int -> listOf(HeadingRef(0, 0)) }
        assertThat(nextMergedHold(palletAtTheEdge, 0, edge = 130, measured = 80, inForce = null, sameHeadings)).isNull()
        assertThat(nextMergedHold(palletAtTheEdge, 0, edge = 80, measured = 130, inForce = null) { palletHeadings(it) })
            .isNull()
    }

    @Test
    fun holdInForceStays() {
        val hold = MergedHold(row = 4, edge = 130)
        assertThat(nextMergedHold(palletAtTheEdge, 0, edge = 80, measured = 80, inForce = hold) { palletHeadings(it) })
            .isEqualTo(hold)
    }

    @Test
    fun holdIsForItsRowNotForTheNextOneToReachTheEdge() {
        val hold = MergedHold(row = 4, edge = 130)
        // Row 4 is at 85, still below the header, and row 5 at 125 has reached the edge row 4 joined at.
        val later = palletsScrolledBy(75)
        assertThat(hold.holdsAt(later, edge = 80)).isTrue()
        assertThat(palletHeadings(edge = 80, hold = hold, visible = later))
            .containsExactly(HeadingRef(0, 0), HeadingRef(4, 1))
        assertThat(palletHeadings(edge = 130, visible = later)).containsExactly(HeadingRef(0, 0), HeadingRef(5, 1))
    }

    @Test
    fun holdEndsUnderTheHeaderAndBelowTheEdgeItJoinedAt() {
        val hold = MergedHold(row = 4, edge = 130)
        // Under the header as it is now: the header reads at its own edge again.
        val under = palletsScrolledBy(81)
        assertThat(hold.holdsAt(under, edge = 80)).isFalse()
        assertThat(palletHeadings(edge = 80, hold = hold, visible = under))
            .containsExactly(HeadingRef(0, 0), HeadingRef(4, 1))
        // Back below the edge it joined at.
        val below = palletsScrolledBy(30)
        assertThat(hold.holdsAt(below, edge = 80)).isFalse()
        assertThat(palletHeadings(edge = 80, hold = hold, visible = below)).containsExactly(HeadingRef(0, 0))
    }
}
