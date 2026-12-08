package com.neteinstein.donaclone.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * A tappable scene card (rounded icon square, name, "Tap to run", round play button); while [isPlaying] the icon pulses, the card tints toward
 * primary and a trailing [InterruptibleProgress] ring around a Stop glyph shows the run is in
 * progress and that a tap stops it. A long press (e.g. to open the scene's details for editing)
 * is optional via [onLongClick].
 *
 * [runStartedAtMillis]/[runDurationMillis] describe a run this app started and how long it
 * should take. With both, the ring fills over that time and the subtitle counts down. Without
 * them (a run started elsewhere, or a scene that fires everything at once) the ring just spins.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SceneCard(
    name: String,
    icon: ImageVector,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    runStartedAtMillis: Long? = null,
    runDurationMillis: Long? = null,
) {
    val containerColor by animateColorAsState(
        targetValue =
            if (isPlaying) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        label = "scene-card-color",
    )
    // Paired with the target container, not read off the animated one: contentColorFor() only
    // recognizes exact scheme colors, and the in-between frames of the fade are neither.
    val contentColor =
        if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    // The icon's rounded square and the trailing play button sit on a step-up surface when idle,
    // and on a faint wash of the content color while the scene runs.
    val chipColor =
        if (isPlaying) contentColor.copy(alpha = CHIP_PLAYING_ALPHA) else MaterialTheme.colorScheme.surfaceContainerHigh

    val transition = rememberInfiniteTransition(label = "scene-icon-pulse")
    val iconScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isPlaying) 1.15f else 1f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "scene-icon-scale",
    )
    // Only a run with a known start and a real (non-zero) length gets a determinate ring/countdown.
    val timedRunStart = runStartedAtMillis?.takeIf { runDurationMillis != null && runDurationMillis > 0 }
    val timedRunDuration = runDurationMillis?.takeIf { timedRunStart != null }

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .combinedClickable(
                    onClickLabel = if (isPlaying) "Stop" else "Run",
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .background(chipColor, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    // The accent reads on the idle surface, but not on primaryContainer in every
                    // palette (a monochrome one makes both near-white in dark theme).
                    tint = if (isPlaying) contentColor else MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .size(22.dp)
                            .scale(if (isPlaying) iconScale else 1f),
                )
            }
            Column(
                modifier =
                    Modifier
                        .padding(horizontal = 12.dp)
                        .weight(1f),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isPlaying) runningLabel(timedRunStart, timedRunDuration) else "Tap to run",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = if (isPlaying) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isPlaying) {
                InterruptibleProgress(
                    startedAtMillis = timedRunStart ?: 0L,
                    durationMillis = timedRunDuration,
                    action = InterruptAction.STOP,
                    color = contentColor,
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(34.dp)
                            .background(chipColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Run",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** "Running · 1:23 left" while a timed run's estimate lasts, ticking once a second, and plain
 * "Running…" otherwise, including once the estimate has run out but the hub still says it's
 * playing. */
@Composable
private fun runningLabel(
    startedAtMillis: Long?,
    durationMillis: Long?,
): String {
    if (startedAtMillis == null || durationMillis == null) return "Running…"
    var remainingSeconds by remember(startedAtMillis, durationMillis) {
        mutableLongStateOf(remainingSecondsOf(startedAtMillis, durationMillis))
    }
    LaunchedEffect(startedAtMillis, durationMillis) {
        while (remainingSeconds > 0) {
            delay(SECOND_MILLIS)
            remainingSeconds = remainingSecondsOf(startedAtMillis, durationMillis)
        }
    }
    return if (remainingSeconds > 0) "Running · ${formatSeconds(remainingSeconds)} left" else "Running…"
}

private fun remainingSecondsOf(
    startedAtMillis: Long,
    durationMillis: Long,
): Long = ((startedAtMillis + durationMillis - System.currentTimeMillis() + SECOND_MILLIS - 1) / SECOND_MILLIS).coerceAtLeast(0)

/** 75 -> "1:15", 3725 -> "1:02:05". */
private fun formatSeconds(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    fun twoDigits(value: Long) = value.toString().padStart(2, '0')
    return if (hours > 0) "$hours:${twoDigits(minutes)}:${twoDigits(seconds)}" else "$minutes:${twoDigits(seconds)}"
}

private const val SECOND_MILLIS = 1000L
private const val CHIP_PLAYING_ALPHA = 0.12f
