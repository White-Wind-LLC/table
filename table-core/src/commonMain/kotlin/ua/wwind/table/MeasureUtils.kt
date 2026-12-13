package ua.wwind.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import ua.wwind.table.state.LocalTableState

/**
 * Measures the minimal intrinsic width of [content] and reports it via [onMeasure].
 *
 * This is used for both table body cells and header cells to compute a column's
 * max content width. The measurement is deferred to the next frame to avoid
 * feedback loops with composition and measurement.
 *
 * A width is reported once per [measureKey] and [item]: a row whose item changes in place, such as a
 * value that arrives after the row is first shown, is measured again. With [followContent] it is
 * reported again whenever the measured width changes, for content that can change without either.
 *
 * The measured copy is composed but never placed, so it is kept out of any enclosing
 * SelectionContainer - see [DisableSelection] below - and out of the semantics tree.
 */
@Composable
internal fun <T, E> MeasureCellMinWidth(
    item: T,
    tableData: E,
    measureKey: Any,
    onMeasure: (Dp) -> Unit,
    followContent: Boolean = false,
    content: @Composable context(TableCellScope) BoxScope.(T, E) -> Unit,
) {
    val density = LocalDensity.current
    val state = LocalTableState.current
    // Lightweight mutable box shared between measure (SubcomposeLayout) and effect scopes,
    // without introducing Compose state or recompositions.
    // Two slots: holder[0] = latest measured px; holder[1] = last dispatched px (for de-dup).
    val holder = remember(state) { IntArray(2) { -1 } }
    val currentOnMeasure = rememberUpdatedState(onMeasure)
    // The latest measured px as state, kept only when the content is followed.
    val followed = remember(state, followContent) { if (followContent) mutableIntStateOf(-1) else null }
    SubcomposeLayout {
        val measurables =
            subcompose("measure") {
                // Never placed, so this copy has no coordinates to sort selectables by: an enclosing
                // SelectionContainer would file its text at offset zero, ahead of every real row. Its
                // semantics are cleared too, or a row that merges descendants would read it twice.
                DisableSelection {
                    Box(Modifier.clearAndSetSemantics {}) {
                        context(DefaultTableCellScope) { content(item, tableData) }
                    }
                }
            }
        holder[0] = measurables.maxOfOrNull { it.maxIntrinsicWidth(0) } ?: 0
        followed?.intValue = holder[0]
        layout(0, 0) {}
    }
    if (followed != null) {
        val currentDensity = rememberUpdatedState(density)
        LaunchedEffect(state) {
            // Collected after each frame applies, so it reads the width the latest measure produced.
            snapshotFlow { followed.intValue }.collect { px ->
                if (px > 0 && px != holder[1]) {
                    holder[1] = px
                    currentOnMeasure.value(with(currentDensity.value) { px.toDp() })
                }
            }
        }
    } else {
        LaunchedEffect(measureKey, item, state) {
            // Defer to the next UI frame (after the current composition/measure/layout pass).
            // This ensures SubcomposeLayout has already produced up-to-date intrinsic measurements,
            // so the value in holder[0] is valid. Triggering on the next frame avoids running too
            // early (e.g., in SideEffect) and prevents feedback loops between composition and measurement.
            // We ignore the frame timestamp; we only use this as a synchronization point with the UI frame.
            withFrameNanos {
                val px = holder[0]
                if (px > 0 && px != holder[1]) {
                    holder[1] = px
                    currentOnMeasure.value(with(density) { px.toDp() })
                }
            }
        }
    }
}
