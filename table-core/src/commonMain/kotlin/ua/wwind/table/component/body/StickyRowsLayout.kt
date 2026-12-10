package ua.wwind.table.component.body

import kotlin.math.max
import kotlin.math.min

/** Answer of a level lookup for a row that is not loaded: the walk cannot see past it. */
internal const val ROW_NOT_LOADED: Int = Int.MIN_VALUE

/** Answer of a level lookup for a row that is not a heading. */
internal const val ROW_PLAIN: Int = Int.MIN_VALUE + 1

/** A heading found by the walk: a full-width row with a level. */
internal data class HeadingRef(
    val rowIndex: Int,
    val level: Int,
)

/**
 * A visible row. [itemTop] is the top of its lazy item, which for the first row of a group starts
 * with the inline group header; [top] is the row's own top. Offsets are relative to the rows area.
 */
internal data class RowBox(
    val index: Int,
    val itemTop: Int,
    val top: Int,
    val bottom: Int,
)

/** A pinned copy to draw. [slotTop] is where it rests; [top] is where it is now, pushed or not. */
internal data class PinnedHeading(
    val heading: HeadingRef,
    val slotTop: Int,
    val top: Int,
    val height: Int,
)

/**
 * Headings open at [row], outermost first, [row] itself included when it is a heading.
 *
 * Walks back from [row], taking each heading shallower than every one taken so far. It stops at a
 * heading of level 0 or below, at a row that is not loaded and at the first row of a group: nothing
 * above those can be open here. [levelAt] answers a level, [ROW_PLAIN] or [ROW_NOT_LOADED].
 */
internal fun openHeadings(
    row: Int,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
): List<HeadingRef> {
    val taken = ArrayList<HeadingRef>()
    var shallowest = Int.MAX_VALUE
    for (index in row downTo 0) {
        val level = levelAt(index)
        if (level == ROW_NOT_LOADED) break
        if (level != ROW_PLAIN && level < shallowest) {
            taken += HeadingRef(index, level)
            shallowest = level
            if (level <= 0) break
        }
        if (startsGroup(index)) break
    }
    taken.reverse()
    return taken
}

/**
 * The pinned copies of stacked mode, outermost first.
 *
 * Slots go down from [topInset]. Slot k holds the k-th open heading of the row under that slot's top
 * edge, once that heading's own row has scrolled above the slot; a heading resting exactly in its
 * slot is not copied. A copy is pushed up by the next heading of its level or a shallower one, or by
 * a group boundary, and left out once it is pushed out of its slot entirely.
 */
internal fun stackedPinned(
    rows: List<RowBox>,
    topInset: Int,
    viewportHeight: Int,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
    heightOf: (row: Int) -> Int,
): List<PinnedHeading> {
    val slots = ArrayList<PinnedHeading>()
    var y = topInset
    while (y < viewportHeight) {
        val under = rows.firstOrNull { it.itemTop <= y && y < it.bottom } ?: break
        val open = openHeadings(under.index, levelAt, startsGroup)
        // A deeper slot belongs to the headings already pinned; once they differ, a section is ending.
        if (open.size <= slots.size || !open.startsWith(slots)) break
        val heading = open[slots.size]
        if (heading.rowIndex == under.index && under.top >= y) break
        // A zero height would never move the edge down.
        val height = max(1, heightOf(heading.rowIndex))
        slots += PinnedHeading(heading, slotTop = y, top = y, height = height)
        y += height
    }
    return slots.mapNotNull { slot ->
        val boundary = sectionEndTop(slot.heading, rows, levelAt, startsGroup) ?: return@mapNotNull slot
        val push = min(0, boundary - (slot.slotTop + slot.height))
        if (push <= -slot.height) null else slot.copy(top = slot.slotTop + push)
    }
}

private fun List<HeadingRef>.startsWith(slots: List<PinnedHeading>): Boolean =
    slots.indices.all { this[it] == slots[it].heading }

/** Top of the first visible row that ends [heading]'s section, or null when none is in view. */
private fun sectionEndTop(
    heading: HeadingRef,
    rows: List<RowBox>,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
): Int? {
    for (row in rows) {
        if (row.index <= heading.rowIndex) continue
        if (startsGroup(row.index)) return row.itemTop
        val level = levelAt(row.index)
        if (level != ROW_PLAIN && level != ROW_NOT_LOADED && level <= heading.level) return row.top
    }
    return null
}

/**
 * The headings a merged header lists, outermost first; empty when it is not shown.
 *
 * It shows when a heading is open at the top edge of the rows area ([topInset]) with its own row
 * scrolled above that edge, so nothing covers a heading at rest. Once shown, it lists the headings
 * open at its bottom [edge]: a heading joins as its row starts to go under the header, and is never
 * covered without being listed.
 */
internal fun mergedHeadings(
    rows: List<RowBox>,
    topInset: Int,
    edge: Int,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
): List<HeadingRef> {
    val atTop = rows.firstOrNull { it.itemTop <= topInset && topInset < it.bottom } ?: return emptyList()
    val shown =
        openHeadings(atTop.index, levelAt, startsGroup).any { it.rowIndex != atTop.index || atTop.top < topInset }
    if (!shown) return emptyList()
    // Before the header has been measured the edge is the top one.
    val bottomEdge = max(edge, topInset + 1)
    val atEdge = rows.last { it.itemTop < bottomEdge }
    val open = openHeadings(atEdge.index, levelAt, startsGroup)
    // The first row of a group may have only its inline group header under the edge.
    return if (atEdge.top >= bottomEdge) open.filter { it.rowIndex != atEdge.index } else open
}

/**
 * The bottom edge to lay the merged header out with: [measured], unless the header got shorter and
 * the shorter edge would drop a heading it lists. Keeping [previous] then stops a header whose
 * content shrinks as a level joins from flipping between the two.
 */
internal fun stableMergedEdge(
    previous: Int,
    measured: Int,
    headingsAt: (edge: Int) -> List<HeadingRef>,
): Int =
    when {
        measured >= previous -> measured
        headingsAt(measured) == headingsAt(previous) -> measured
        else -> previous
    }
