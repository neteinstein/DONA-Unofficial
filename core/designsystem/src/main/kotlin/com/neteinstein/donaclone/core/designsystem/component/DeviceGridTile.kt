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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
                                val width = size.width * fillFraction()
                                // Grow from the start edge, which is the right in an RTL layout.
                                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                                drawRect(color = fillColor, topLeft = Offset(left, 0f), size = Size(width, size.height))
                            },
                )
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier =
                        Modifier
                            .size(28.dp)
                            .graphicsLayer {
                                val scale = iconPulse?.value ?: 1f
                                scaleX = scale
                                scaleY = scale
                            },
                )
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
                Column(
                    modifier =
                        Modifier
                            .padding(start = 12.dp)
                            .weight(1f),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = contentColor)
                    }
                }
                if (activeMotion != null && interrupt != null) {
                    InterruptibleProgress(
                        startedAtMillis = activeMotion.startedAtMillis,
                        durationMillis = activeMotion.durationMillis.takeIf { activeMotion.durationKnown },
                        action = interrupt,
                        color = contentColor,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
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

private fun motionLabel(direction: MotionDirection): String =
    when (direction) {
        MotionDirection.OPENING -> "Opening…"
        MotionDirection.CLOSING -> "Closing…"
        MotionDirection.UNKNOWN -> "Moving…"
    }

private const val MOTION_ICON_SCALE = 1.15f
private const val MOTION_PULSE_MILLIS = 700
