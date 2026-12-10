package ua.wwind.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf

/**
 * Full-width rows: items the app chooses to draw with its own [content] instead of cells, as one
 * row as wide as the table's viewport that keeps still while the table scrolls horizontally — a
 * collapsible tree header between data rows, a section title, a note.
 *
 * [isFullWidth] is asked for every loaded item each time its row composes, so keep it cheap; a
 * placeholder (an item still null) is never asked. The row is at least `TableDimensions.rowHeight`
 * tall and grows with its content. The table attaches no click, long click, context menu or
 * selection to it, and draws no `rowEmbedded` under it: [content] handles its own input. The
 * full-width rows guide (https://white-wind-llc.github.io/table/guides/full-width-rows/) shows a tree
 * built this way and how it combines with grouping and row blocks.
 *
 * Hold the instance in `remember`: it compares by identity, so a fresh instance per recomposition
 * stops the table from skipping.
 */
@Stable
public class FullWidthRows<T>(
    /** Whether [item] is drawn as a full-width row rather than as cells. */
    public val isFullWidth: (item: T) -> Boolean,
    /** The row's content, laid out in a box as wide as the viewport; `rowIndex` is the item's index in the table. */
    public val content: @Composable (rowIndex: Int, item: T) -> Unit,
    /** How these rows pin to the top while their section scrolls; null pins nothing. */
    public val sticky: StickyFullWidthRows<T>?,
) {
    /** Full-width rows that scroll with the other rows and never pin. */
    public constructor(
        isFullWidth: (item: T) -> Boolean,
        content: @Composable (rowIndex: Int, item: T) -> Unit,
    ) : this(isFullWidth, content, null)
}

/** The full-width rows of the table being composed; read only for items of that table. */
internal val LocalFullWidthRows: ProvidableCompositionLocal<FullWidthRows<Any>?> = compositionLocalOf { null }
