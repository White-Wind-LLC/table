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
 *
 * It also stops at a row whose open headings are [known]: the ones shallower than those taken so far
 * are the rest of the answer.
 */
internal fun openHeadings(
    row: Int,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
    known: (row: Int) -> List<HeadingRef>? = { null },
): List<HeadingRef> {
    val taken = ArrayList<HeadingRef>()
    var outer = emptyList<HeadingRef>()
    var shallowest = Int.MAX_VALUE
    var index = row
    var open = index >= 0
    while (open) {
        val answered = known(index)
        if (answered != null) {
            outer = answered.filter { it.level < shallowest }
            open = false
        } else {
            val level = levelAt(index)
            val loaded = level != ROW_NOT_LOADED
            if (loaded && level != ROW_PLAIN && level < shallowest) {
                taken += HeadingRef(index, level)
                shallowest = level
            }
            open = loaded && shallowest > 0 && index > 0 && !startsGroup(index)
            index--
        }
    }
    taken.reverse()
    return outer + taken
}

/**
 * The pinned copies of stacked mode, outermost first.
 *
 * Slots go down from [topInset]. Slot k holds the k-th open heading of the row under that slot's top
 * edge, once that heading's own row has scrolled above the slot; a heading resting exactly in its
 * slot is not copied. A copy is pushed up by the next heading of its level or a shallower one, or by
 * a group boundary, and left out once it is pushed out of its slot entirely.
 *
 * The stack ends with the last slot that leaves [reserve] of the viewport free under it, so that the
 * headings of a deep tree never cover a short table entirely. [openAt] answers [openHeadings].
 */
@Suppress("LongParameterList")
internal fun stackedPinned(
    rows: List<RowBox>,
    topInset: Int,
    viewportHeight: Int,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
    heightOf: (row: Int) -> Int,
    reserve: Int = 0,
    openAt: (row: Int) -> List<HeadingRef> = { openHeadings(it, levelAt, startsGroup) },
): List<PinnedHeading> {
    val slots = ArrayList<PinnedHeading>()
    val slotAt = { y: Int ->
        headingForSlot(rows, y, slots.map { it.heading }, openAt)
            // A zero height would never move the edge down.
            ?.let { PinnedHeading(it, slotTop = y, top = y, height = max(1, heightOf(it.rowIndex))) }
            ?.takeIf { y + it.height + reserve <= viewportHeight }
    }
    var next = slotAt(topInset)
    while (next != null) {
        slots += next
        next = slotAt(next.slotTop + next.height)
    }
    return slots.mapNotNull { slot ->
        val boundary = sectionEndTop(slot.heading, rows, levelAt, startsGroup) ?: return@mapNotNull slot
        val push = min(0, boundary - (slot.slotTop + slot.height))
        if (push <= -slot.height) null else slot.copy(top = slot.slotTop + push)
    }
}

/** The heading to pin in the slot whose top edge is [y], below the [pinned] ones; null ends the stack. */
private fun headingForSlot(
    rows: List<RowBox>,
    y: Int,
    pinned: List<HeadingRef>,
    openAt: (row: Int) -> List<HeadingRef>,
): HeadingRef? {
    val under = rows.firstOrNull { it.itemTop <= y && y < it.bottom } ?: return null
    val open = openAt(under.index)
    // A deeper slot belongs to the headings already pinned; once they differ, a section is ending.
    val next = open.getOrNull(pinned.size)?.takeIf { open.subList(0, pinned.size) == pinned }
    // A heading resting in its slot is not copied: it has to scroll above the slot first.
    return next?.takeUnless { it.rowIndex == under.index && under.top >= y }
}

/** Top of the first visible row that ends [heading]'s section, or null when none is in view. */
private fun sectionEndTop(
    heading: HeadingRef,
    rows: List<RowBox>,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
): Int? =
    rows.firstNotNullOfOrNull { row ->
        when {
            row.index <= heading.rowIndex -> null

            startsGroup(row.index) -> row.itemTop

            // A level, not one of the two markers below every level.
            levelAt(row.index) in (ROW_PLAIN + 1)..heading.level -> row.top

            else -> null
        }
    }

/**
 * The row a merged header keeps reading its headings at: one that went under the header when it
 * reached down to [edge], and that the header, shorter since it lists that row's headings, no longer
 * reaches.
 */
internal data class MergedHold(
    val row: Int,
    val edge: Int,
)

/**
 * The headings a merged header lists, outermost first; empty when it is not shown.
 *
 * It shows when a heading is open at the top edge of the rows area ([topInset]) with its own row
 * scrolled above that edge, so nothing covers a heading at rest. Once shown, it lists the headings
 * open at its bottom [edge]: a heading joins as its row starts to go under the header, and is never
 * covered without being listed.
 *
 * While the row of [hold] lies between [edge] and the edge it joined at, the headings are those open
 * at that row: they stay listed until the row is back below the edge it joined at, or under the
 * header as it is now.
 */
@Suppress("LongParameterList")
internal fun mergedHeadings(
    rows: List<RowBox>,
    topInset: Int,
    edge: Int,
    levelAt: (row: Int) -> Int,
    startsGroup: (row: Int) -> Boolean,
    openAt: (row: Int) -> List<HeadingRef> = { openHeadings(it, levelAt, startsGroup) },
    hold: MergedHold? = null,
): List<HeadingRef> {
    val atTop = rows.firstOrNull { it.itemTop <= topInset && topInset < it.bottom } ?: return emptyList()
    val shown = openAt(atTop.index).any { it.rowIndex != atTop.index || atTop.top < topInset }
    if (!shown) return emptyList()
    // Before the header has been measured the edge is the top one.
    val bottomEdge = max(edge, topInset + 1)
    val held = hold?.let { rows.firstOrNull { row -> row.index == it.row && row.itemTop in bottomEdge until it.edge } }
    val atEdge = held ?: rows.last { it.itemTop < bottomEdge }
    val open = openAt(atEdge.index)
    // The first row of a group may have only its inline group header under the edge it is read at.
    val readAt = if (held != null) hold.edge else bottomEdge
    return if (atEdge.top >= readAt) open.filter { it.rowIndex != atEdge.index } else open
}

/**
 * The hold to lay the merged header out with next, given that it listed the headings at [edge] and
 * came out [measured] tall.
 *
 * A header that got shorter no longer reaches the row it read them at, and would list other headings
 * at its new edge: taller again, it would be back where it started, and flip between the two. The
 * row holds its headings instead. A hold [inForce] stays; null when nothing needs holding.
 */
@Suppress("LongParameterList")
internal fun nextMergedHold(
    rows: List<RowBox>,
    topInset: Int,
    edge: Int,
    measured: Int,
    inForce: MergedHold?,
    headingsAt: (edge: Int) -> List<HeadingRef>,
): MergedHold? {
    val bottomEdge = max(edge, topInset + 1)
    return when {
        inForce != null -> inForce
        measured >= bottomEdge -> null
        headingsAt(measured) == headingsAt(bottomEdge) -> null
        else -> rows.lastOrNull { it.itemTop < bottomEdge }?.let { MergedHold(it.index, bottomEdge) }
    }
}

/** Whether the row of this hold still lies between [edge], the header as it is now, and the edge it joined at. */
internal fun MergedHold.holdsAt(
    rows: List<RowBox>,
    edge: Int,
): Boolean = rows.any { it.index == row && it.itemTop in edge until this.edge }
