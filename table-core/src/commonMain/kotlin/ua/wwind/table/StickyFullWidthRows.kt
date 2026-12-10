package ua.wwind.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlinx.collections.immutable.ImmutableList

/**
 * Pins full-width rows to the top of the table while the rows of their section are on screen, so a
 * tree built from full-width rows keeps its open headings in view. Passed as [FullWidthRows.sticky].
 *
 * A full-width row with a non-null [level] is a heading. It opens a section that runs until the next
 * heading of the same or a lower level. The table finds the open headings by walking back through
 * the list from the row at the top, so list a section's own rows before its sub-sections, and give
 * the outermost headings level 0: the walk stops there.
 *
 * Pinned headings are copies drawn over the rows: they take pointer input, are hidden from screen
 * readers (the rows themselves are in the list) and do not share `remember`ed state with the row.
 * Nothing pins in an embedded table or while row blocks are active. The full-width rows guide
 * (https://white-wind-llc.github.io/table/guides/full-width-rows/) shows both modes.
 *
 * Hold the instance in `remember`, like [FullWidthRows].
 */
@Stable
public sealed class StickyFullWidthRows<T> {
    /**
     * The level of a full-width row in the app's tree: 0 for the outermost headings, a larger number
     * for each level below. Null for a row that never pins; such a row closes no section either.
     * Asked only for items [FullWidthRows.isFullWidth] accepted, and often: keep it cheap.
     */
    public abstract val level: (item: T) -> Int?

    /**
     * Every open level is a pinned header of its own, outermost on top, drawn with
     * [FullWidthRows.content]. The next heading of the same or a lower level pushes it out.
     */
    public class Stacked<T>(
        override val level: (item: T) -> Int?,
    ) : StickyFullWidthRows<T>()

    /**
     * One pinned header for all open levels, drawn by [content] from the open headings, outermost
     * first: a breadcrumb, for example. It changes in place as headings pass under it. Laid out in a
     * box as wide as the viewport and at least `TableDimensions.rowHeight` tall.
     */
    public class Merged<T>(
        override val level: (item: T) -> Int?,
        public val content: @Composable (headings: ImmutableList<StickyFullWidthRow<T>>) -> Unit,
    ) : StickyFullWidthRows<T>()
}

/**
 * An open heading handed to [StickyFullWidthRows.Merged.content]: a full-width row, its index in the
 * table and its level.
 */
@Immutable
public class StickyFullWidthRow<T>(
    public val rowIndex: Int,
    public val item: T,
    public val level: Int,
) {
    override fun equals(other: Any?): Boolean =
        other is StickyFullWidthRow<*> && rowIndex == other.rowIndex && level == other.level && item == other.item

    override fun hashCode(): Int = 31 * (31 * rowIndex + level) + item.hashCode()

    override fun toString(): String = "StickyFullWidthRow(rowIndex=$rowIndex, level=$level, item=$item)"
}
