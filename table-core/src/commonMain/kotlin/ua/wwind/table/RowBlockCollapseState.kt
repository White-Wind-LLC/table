package ua.wwind.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember

/**
 * Which row blocks are collapsed to their header band, keyed by block id — the same id
 * [RowBlocks.blockOf] returns. Pass it as [RowBlocks.collapse].
 *
 * The state is keyed by identity, not by position, so it survives every update of the rendered list:
 * a collapsed id that is absent from the current data is simply ignored, and applies again when the
 * block comes back. Snapshot-backed: reads in composition recompose on change, so the state can live
 * in [rememberRowBlockCollapseState] or in a longer-lived holder such as a view model.
 *
 * A block collapses only when [RowBlocks.blockHeader] is set: without a header there would be nothing
 * left on screen to expand it from.
 */
@Stable
public class RowBlockCollapseState(
    initiallyCollapsed: Set<Any> = emptySet(),
) {
    private val collapsed = mutableStateSetOf<Any>().apply { addAll(initiallyCollapsed) }

    /** The collapsed block ids, as a copy that later changes leave alone. */
    public val collapsedIds: Set<Any> get() = collapsed.toSet()

    /** Whether the block [blockId] is collapsed. */
    public fun isCollapsed(blockId: Any): Boolean = blockId in collapsed

    /** Collapses or expands the block [blockId]; setting the state it already has changes nothing. */
    public fun setCollapsed(
        blockId: Any,
        collapsed: Boolean,
    ) {
        if (collapsed) this.collapsed += blockId else this.collapsed -= blockId
    }

    /** Collapses the block [blockId] when expanded, expands it when collapsed. */
    public fun toggle(blockId: Any) {
        setCollapsed(blockId, !isCollapsed(blockId))
    }

    /** Collapses every block of [blockIds]; blocks already collapsed stay so. */
    public fun collapseAll(blockIds: Iterable<Any>) {
        collapsed.addAll(blockIds)
    }

    /** Expands every block. */
    public fun expandAll() {
        collapsed.clear()
    }
}

/** Remembers a [RowBlockCollapseState] that starts with [initiallyCollapsed] collapsed. */
@Composable
public fun rememberRowBlockCollapseState(initiallyCollapsed: Set<Any> = emptySet()): RowBlockCollapseState =
    remember { RowBlockCollapseState(initiallyCollapsed) }
