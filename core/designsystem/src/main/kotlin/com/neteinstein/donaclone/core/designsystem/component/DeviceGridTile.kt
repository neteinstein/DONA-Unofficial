package com.neteinstein.donaclone.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.MotionDirection
import com.neteinstein.donaclone.core.model.shutterStateLabel

/**
 * Visual/interaction state driving a [DeviceGridTile]'s fill and label — mirrors the Home tab's
 * click-behavior rule table: on/off devices ([Toggle]) fill solid when on, shutters/dimmers
 * ([FillLevel]) fill proportionally to how open/bright they are, sensors ([ReadOnly]) never fill
 * and only ever display a subtitle.
 */
sealed interface DeviceTileVisualState {
    data class Toggle(
        val isOn: Boolean,
    ) : DeviceTileVisualState

    /**
     * [showPercentageLabel] controls whether the subtitle reads "N%" (shutters, where the open
     * amount is the point) or just "On"/"Off" (lights/dimmers — Google Home style: the tile is a
     * light switch first, the exact brightness lives in the device detail screen, not cluttering
     * the Home tab with a second control).
     */
    data class FillLevel(
        val percentage: Int,
        val showPercentageLabel: Boolean = true,
    ) : DeviceTileVisualState

    data class ReadOnly(
        val subtitle: String?,
    ) : DeviceTileVisualState
}

/**
 * A pill-shaped, Google-Home-style device tile: icon + name + state in a horizontal row, tap for
 * the primary action, long-press to open the device detail screen. [onClick] should be a no-op
 * (not null — Compose's `combinedClickable` still needs a click handler) for read-only sensor
 * tiles.
 *
 * When [online] is false the tile is disabled outright (no tap, no long-press, dimmed content)
 * rather than showing a colored online/offline indicator — an unreachable device has no action to
 * offer, so the disabled affordance communicates that more directly than a status dot would.
 *
 * While [motion] is set the device is physically on its way somewhere because of a tap: the icon
 * pulses, the subtitle says which way it's going, a [FillLevel][DeviceTileVisualState.FillLevel]
 * fill sweeps toward where it's headed, and a trailing [InterruptibleProgress] ring shows what the
 * next tap does. The tile stays tappable throughout, since that next tap is how the user stops or
 * reverses it.
 *
 * Content colors always come from the "on" role of the surface right beneath them. Wallpaper-derived
 * palettes vary (a monochrome one makes `primaryContainer` light gray in dark theme), so a fill
 * tile's content changes color where the fill passes under it; see [clipToFill].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DeviceGridTile(
    name: String,
    icon: ImageVector,
    online: Boolean,
    visualState: DeviceTileVisualState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    motion: DeviceMotion? = null,
) {
    val activeMotion = motion?.takeIf { online }
    val interrupt = activeMotion?.let { if (it.tapReverses) InterruptAction.REVERSE else InterruptAction.STOP }
    // A moving on/off tile (a garage door) takes the "on" look too: it's busy, whatever its
    // contact reported last.
    val isOn = visualState is DeviceTileVisualState.Toggle && (visualState.isOn || activeMotion != null)
    val containerColor by animateColorAsState(
        targetValue =
            when {
                !online -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                isOn -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        label = "device-tile-color",
    )
    val contentColor =
        when {
            !online -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            isOn -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                .height(72.dp)
                .combinedClickable(
                    enabled = online,
                    onClickLabel = interrupt?.label(),
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        shape = RoundedCornerShape(percent = 50),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Hoisted out of TileContent so both copies of a fill tile's content pulse in step.
            val iconPulse =
                if (activeMotion != null) {
                    rememberInfiniteTransition(label = "device-tile-motion").animateFloat(
                        initialValue = 1f,
                        targetValue = MOTION_ICON_SCALE,
                        animationSpec = infiniteRepeatable(animation = tween(MOTION_PULSE_MILLIS), repeatMode = RepeatMode.Reverse),
                        label = "device-tile-motion-scale",
                    )
                } else {
                    null
                }
            val subtitle =
                when {
                    !online -> "Offline"
                    activeMotion != null -> motionLabel(activeMotion.direction)
                    visualState is DeviceTileVisualState.Toggle -> if (visualState.isOn) "On" else "Off"
                    visualState is DeviceTileVisualState.FillLevel ->
                        if (visualState.showPercentageLabel) {
                            shutterStateLabel(visualState.percentage)
                        } else if (visualState.percentage > 0) {
                            "On"
                        } else {
                            "Off"
                        }
                    visualState is DeviceTileVisualState.ReadOnly -> visualState.subtitle
                    else -> null
                }

            @Composable
            fun content(
                color: Color,
                modifier: Modifier,
            ) = TileContent(
                name = name,
                subtitle = subtitle,
                icon = icon,
                iconScale = { iconPulse?.value ?: 1f },
                color = color,
                motion = activeMotion,
                interrupt = interrupt,
                modifier = modifier.fillMaxSize(),
            )

            if (visualState is DeviceTileVisualState.FillLevel && online) {
                val fillColor = MaterialTheme.colorScheme.primaryContainer
                val fillFraction = fillFractionOf(visualState, activeMotion)
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            // Read in the draw phase, so a sweeping fill redraws each frame
                            // without recomposing the tile.
                            .drawBehind {
                                val fill = fillRect(fillFraction())
                                drawRect(color = fillColor, topLeft = fill.topLeft, size = fill.size)
                            },
                )
                // The fill and the track beside it are different color roles, so no one content
                // color reads on both in every palette. The content is drawn twice instead, each
                // copy colored for and clipped to its own side of the fill's edge. Only the first
                // copy is exposed to accessibility services.
                content(contentColor, Modifier.clipToFill(fillFraction, insideFill = false))
                content(
                    MaterialTheme.colorScheme.onPrimaryContainer,
                    Modifier.clearAndSetSemantics {}.clipToFill(fillFraction, insideFill = true),
                )
            } else {
                content(contentColor, Modifier)
            }
        }
    }
}

/** A tile's icon, name, subtitle and (while [motion] is set) trailing progress ring, all in [color]. */
@Composable
private fun TileContent(
    name: String,
    subtitle: String?,
    icon: ImageVector,
    iconScale: () -> Float,
    color: Color,
    motion: DeviceMotion?,
    interrupt: InterruptAction?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier =
                Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        val scale = iconScale()
                        scaleX = scale
                        scaleY = scale
                    },
        )
        Column(
            modifier =
                Modifier
                    .padding(start = 12.dp)
                    .weight(1f),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
        if (motion != null && interrupt != null) {
            InterruptibleProgress(
                startedAtMillis = motion.startedAtMillis,
                durationMillis = motion.durationMillis.takeIf { motion.durationKnown },
                action = interrupt,
                color = color,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * How much of a [FillLevel][DeviceTileVisualState.FillLevel] tile to fill, as a lambda so it's
 * read at draw time. A travelling shutter sweeps linearly from where it started to where it's
 * headed over the motion's own timing. Otherwise the fill eases to [visualState]'s percentage.
 * That animation is only created once the motion is over, so it starts from wherever the sweep
 * left off rather than from a target it was quietly chasing meanwhile.
 */
@Composable
private fun fillFractionOf(
    visualState: DeviceTileVisualState.FillLevel,
    motion: DeviceMotion?,
): () -> Float {
    val from = motion?.fromPercentage
    val to = motion?.toPercentage
    if (motion != null && from != null && to != null) {
        val progress = rememberTimedProgress(motion.startedAtMillis, motion.durationMillis)
        return { (from + (to - from) * progress.value).div(100f).coerceIn(0f, 1f) }
    }
    val animated =
        animateFloatAsState(
            targetValue = (visualState.percentage / 100f).coerceIn(0f, 1f),
            label = "device-tile-fill",
        )
    return { animated.value }
}

/** The part of the tile a [fraction] fill covers. It grows from the start edge, which is the right
 * in an RTL layout. */
private fun DrawScope.fillRect(fraction: Float): Rect {
    val width = size.width * fraction
    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
    return Rect(Offset(left, 0f), Size(width, size.height))
}

/** Draws only the part of this content inside the fill ([insideFill]) or only the part outside it. */
private fun Modifier.clipToFill(
    fillFraction: () -> Float,
    insideFill: Boolean,
): Modifier =
    drawWithContent {
        val fill = fillRect(fillFraction())
        clipRect(
            left = fill.left,
            top = fill.top,
            right = fill.right,
            bottom = fill.bottom,
            clipOp = if (insideFill) ClipOp.Intersect else ClipOp.Difference,
        ) {
            this@drawWithContent.drawContent()
        }
    }

private fun motionLabel(direction: MotionDirection): String =
    when (direction) {
        MotionDirection.OPENING -> "Opening…"
        MotionDirection.CLOSING -> "Closing…"
        MotionDirection.UNKNOWN -> "Moving…"
    }

private const val MOTION_ICON_SCALE = 1.15f
private const val MOTION_PULSE_MILLIS = 700
