package io.github.nodyssey.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nodyssey.ui.common.GrowthProgressBar
import io.github.nodyssey.ui.common.NodeSeekIcons
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.comment_rewards_collapse
import io.github.nodyssey.ui.resources.comment_rewards_complete
import io.github.nodyssey.ui.resources.comment_rewards_pending
import io.github.nodyssey.ui.resources.comment_rewards_remaining
import io.github.nodyssey.ui.resources.comment_rewards_restore
import io.github.nodyssey.ui.resources.comment_rewards_title
import io.github.plaza.designsys.component.PlazaIcon
import io.github.plaza.designsys.theme.FloatingCapsuleShape
import io.github.plaza.designsys.theme.GlassSurfaceStyle
import io.github.plaza.designsys.theme.LocalLiquidGlassBackdrop
import io.github.plaza.designsys.theme.LocalPlazaDarkTheme
import io.github.plaza.designsys.theme.LocalPlazaLayers
import io.github.plaza.designsys.theme.Spacing
import io.github.plaza.designsys.theme.TABULAR_FIGURES
import io.github.plaza.designsys.theme.glassChromeSurface
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

internal val LocalCommentRewards = staticCompositionLocalOf<CommentRewardsViewModel?> { null }

// Leave room for the last reply to scroll above the button, independent of the temporary card.
internal val CommentRewardsHeight = 48.dp

@Composable
internal fun visibleCommentRewards(): CommentRewardsState? {
    val rewards = LocalCommentRewards.current ?: return null
    LifecycleResumeEffect(rewards) {
        rewards.enter()
        onPauseOrDispose { rewards.leave() }
    }
    val state by rewards.state.collectAsStateWithLifecycle()
    return state?.takeIf { it.visible }
}

@Composable
internal fun CommentRewardsPill(
    modifier: Modifier = Modifier,
    current: CommentRewardsState? = visibleCommentRewards(),
    controlsWidth: Int = 0,
    controlsHeight: Dp = 0.dp,
) {
    if (current == null) return
    val rewards = LocalCommentRewards.current ?: return
    val saved by rewards.position.collectAsStateWithLifecycle()
    val position = saved ?: return
    val title = stringResource(Res.string.comment_rewards_title)
    val pending = stringResource(Res.string.comment_rewards_pending)
    val count = current.quota?.label()
    val caption = when {
        count == null -> pending
        current.stale -> "$count ↻"
        else -> count
    }
    val label = listOfNotNull(title, count, pending.takeIf { current.stale }).joinToString(" ")

    // Only this reader owns the card. A late quota response can update the count on another
    // page, but cannot show a card there or restart the timeout.
    var details by remember(rewards, position) { mutableStateOf<Any?>(null) }
    if (details != null) {
        LifecycleResumeEffect(rewards) { onPauseOrDispose { details = null } }
        LaunchedEffect(details) {
            delay(3_000)
            details = null
        }
    }
    RewardOverlay(
        position = position,
        onMove = rewards::move,
        onDragStart = { details = null },
        controlsWidth = controlsWidth,
        controlsHeight = controlsHeight,
        modifier = modifier.imePadding().padding(vertical = Spacing.md),
        button = { gesture ->
            val left = position.x == 0f
            val shape = when {
                !position.collapsed -> FloatingCapsuleShape
                left -> RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
                else -> RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
            }
            val description = if (position.collapsed) stringResource(Res.string.comment_rewards_restore) else label
            // The native iOS glass button captures the whole gesture in UIKit. Use the shared
            // Compose glass surface here so the same touch can become either a tap or a drag.
            Surface(
                onClick = {
                    if (position.collapsed) {
                        rewards.move(position.copy(collapsed = false))
                    } else {
                        details = Any()
                        rewards.tap()
                    }
                },
                modifier = gesture
                    .heightIn(min = CommentRewardsHeight)
                    .glassChromeSurface(
                        layers = LocalPlazaLayers.current,
                        darkTheme = LocalPlazaDarkTheme.current,
                        shape = shape,
                        backdrop = LocalLiquidGlassBackdrop.current,
                        style = GlassSurfaceStyle.Navigation,
                    )
                    .semantics { contentDescription = description },
                shape = shape,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                if (position.collapsed) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(CommentRewardsHeight).padding(12.dp).rotate(if (left) 0f else 180f),
                    )
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        PlazaIcon(NodeSeekIcons.ChickenLeg, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(caption, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_FIGURES), maxLines = 1)
                    }
                }
            }
        },
        caption = { tucking ->
            if (tucking || details != null) {
                RewardDetails(current, title, pending, tucking)
            }
        },
    )
}

@Composable
private fun RewardDetails(state: CommentRewardsState, title: String, pending: String, tucking: Boolean) {
    val quota = state.quota
    // Even a non-clickable Material Surface consumes touches. Draw the card without a
    // pointer input node so a scroll can start on the caption itself.
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = Modifier
            .widthIn(max = 232.dp)
            .shadow(2.dp, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (tucking) {
            Text(stringResource(Res.string.comment_rewards_collapse), style = MaterialTheme.typography.labelLarge)
        } else {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (quota != null) GrowthProgressBar(quota.progress())
            val remaining = quota?.total?.let { total -> quota.used?.let { total - it } }
            val message = when {
                state.stale || remaining == null -> pending
                state.complete -> stringResource(Res.string.comment_rewards_complete)
                else -> stringResource(Res.string.comment_rewards_remaining, remaining)
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}
