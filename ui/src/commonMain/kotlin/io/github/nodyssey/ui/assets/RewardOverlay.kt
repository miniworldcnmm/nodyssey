package io.github.nodyssey.ui.assets

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import io.github.nodyssey.data.settings.CommentRewardsPosition
import io.github.plaza.designsys.theme.Spacing
import kotlin.math.roundToInt

private class RewardDrag(private val origin: CommentRewardsPosition) {
    var travel = IntSize.Zero
    var gutter = 0
    var startY = 0f
    var delta by mutableStateOf(Offset.Zero)

    // Keep the unbounded displacement until release. Crossing the gutter arms the edge,
    // moving back inside cancels it. Vertical drags along a side must not tuck the pill.
    fun target(): CommentRewardsPosition {
        if (delta == Offset.Zero) return origin
        val x = origin.x * travel.width + delta.x
        val atEdge = travel.width > 0 && (x <= -gutter || x >= travel.width + gutter)
        return CommentRewardsPosition(
            x = if (travel.width > 0) (x / travel.width).coerceIn(0f, 1f) else origin.x,
            y = if (travel.height > 0) ((startY + delta.y) / travel.height).coerceIn(0f, 1f) else origin.y,
            collapsed = atEdge,
        )
    }
}

/**
 * Only the button participates in hit testing. A Box aligned to one corner cannot place
 * the caption on either side of the measured pill without moving it as the caption changes.
 */
@Composable
internal fun RewardOverlay(
    position: CommentRewardsPosition,
    onMove: (CommentRewardsPosition) -> Unit,
    onDragStart: () -> Unit,
    controlsWidth: Int,
    controlsHeight: Dp,
    modifier: Modifier,
    button: @Composable (Modifier) -> Unit,
    caption: @Composable (tucking: Boolean) -> Unit,
) {
    val drag = remember(position) { RewardDrag(position) }
    val tucking by remember(drag) { derivedStateOf { !position.collapsed && drag.target().collapsed } }
    val gesture = if (position.collapsed) {
        Modifier
    } else {
        Modifier.pointerInput(drag) {
            // Unlike draggable2D's onDragStopped, cancellation must never save a new position.
            detectDragGestures(
                onDragStart = { onDragStart() },
                onDragCancel = { drag.delta = Offset.Zero },
                onDragEnd = {
                    onMove(drag.target())
                    drag.delta = Offset.Zero
                },
                onDrag = { _, amount -> drag.delta += amount },
            )
        }
    }
    Layout(
        modifier = modifier,
        content = {
            button(gesture)
            if (!position.collapsed) caption(tucking)
        },
    ) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gutter = if (position.collapsed) 0 else Spacing.md.roundToPx()
        val gap = Spacing.sm.roundToPx()
        val available = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = (width - 2 * gutter).coerceAtLeast(0))
        val pill = children.first().measure(available)
        val info = children.getOrNull(1)?.measure(available)
        val travel = IntSize(available.maxWidth - pill.width, (height - pill.height).coerceAtLeast(0))
        drag.travel = travel
        drag.gutter = gutter
        val railStart = width - controlsWidth - Spacing.lg.roundToPx() - gap
        val railTop = height - (controlsHeight + Spacing.lg).roundToPx() - gap
        fun bottom(right: Int) = if (controlsWidth > 0 && right > railStart) railTop.coerceAtLeast(0) else height
        fun leftFor(fraction: Float) = gutter + (fraction * travel.width).roundToInt()
        fun maxY(left: Int) = (bottom(left + pill.width) - pill.height).coerceAtLeast(0)
        // Start at the actual drawn position even when the page rail temporarily lifts the pill.
        drag.startY = minOf(position.y * travel.height, maxY(leftFor(position.x)).toFloat())
        layout(width, height) {
            val target = drag.target()
            val x = leftFor(target.x)
            val y = (target.y * travel.height).roundToInt().coerceAtMost(maxY(x))
            pill.place(x, y)
            if (info != null) {
                val left = x.coerceAtMost(width - gutter - info.width)
                val above = y - gap - info.height
                val below = y + pill.height + gap
                val limit = bottom(left + info.width)
                when {
                    above >= 0 && y <= limit -> info.place(left, above)
                    below + info.height <= limit -> info.place(left, below)
                    else -> info.place(left, (minOf(y, limit) - gap - info.height).coerceAtLeast(0))
                }
            }
        }
    }
}
