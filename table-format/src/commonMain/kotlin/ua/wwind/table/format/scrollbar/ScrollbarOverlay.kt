package ua.wwind.table.format.scrollbar

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints

/**
 * Draws [renderer]'s scrollbar over the Box at its end edge, sized to the Box.
 *
 * A menu measures its content with `width(IntrinsicSize.Max)` over `verticalScroll`, which asks every child for
 * its intrinsic height under an unbounded height; a scrollbar laid out at the max height then throws. This
 * overlay answers every intrinsic query with 0, so those queries never reach the scrollbar and it adds nothing
 * to the menu's width.
 */
@Composable
internal fun BoxScope.ScrollbarOverlay(
    renderer: VerticalScrollbarRenderer,
    state: ScrollState,
) {
    Layout(
        content = { renderer.Render(Modifier.fillMaxHeight(), VerticalScrollbarState.Scroll(state)) },
        modifier = Modifier.matchParentSize(),
        measurePolicy = EndEdgeOverlayPolicy,
    )
}

private object EndEdgeOverlayPolicy : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        return layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEach { it.placeRelative(constraints.maxWidth - it.width, 0) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = 0
}
