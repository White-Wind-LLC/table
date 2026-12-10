package ua.wwind.table.component

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Draws a thumb at the end edge showing where [state] is scrolled, while its content overflows; nothing
 * otherwise. Put it before the `verticalScroll(state)` it describes, so it draws over the viewport.
 *
 * It only draws: it takes no part in measuring (menus query their content's intrinsic size) and no input.
 *
 * @param color the thumb's color
 * @param thickness the thumb's width
 * @param minThumbLength the shortest the thumb gets on a long content
 * @param edgePadding the gap between the thumb and the end edge
 */
public fun Modifier.verticalScrollIndicator(
    state: ScrollState,
    color: Color,
    thickness: Dp = 4.dp,
    minThumbLength: Dp = 24.dp,
    edgePadding: Dp = 2.dp,
): Modifier =
    drawWithContent {
        drawContent()
        val max = state.maxValue
        // Int.MAX_VALUE until the scroll container is first measured.
        if (max <= 0 || max == Int.MAX_VALUE) return@drawWithContent
        val track = size.height
        val viewport = state.viewportSize.toFloat().takeIf { it > 0f } ?: track
        val thumbLength = (track * viewport / (viewport + max)).coerceIn(minOf(minThumbLength.toPx(), track), track)
        val top = (track - thumbLength) * state.value / max
        val width = thickness.toPx()
        val inset = edgePadding.toPx()
        val left = if (layoutDirection == LayoutDirection.Ltr) size.width - inset - width else inset
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(width, thumbLength),
            cornerRadius = CornerRadius(width / 2),
        )
    }
