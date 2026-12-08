package com.neteinstein.donaclone.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.MotionDirection
import kotlin.math.roundToInt

/** The stretch of a horizontal 0..1 track from [start] to [end], measured from its start edge. */
data class TrackSpan(
    val start: Float,
    val end: Float,
)

/**
 * The part of a horizontal track a travelling shutter covers right now, as a lambda to read at
 * draw time so it redraws every frame without recomposing: the open part of the blind, from the
 * start edge to its estimated position, filling as it opens and emptying as it closes, as on the
 * project website. Null for a [motion] with no positions (a garage door).
 *
 * It sweeps from where the shutter started to where it's headed over the motion's travel time.
 * Without one from the device ([DeviceMotion.durationKnown]) that's a typical blind's, and the fill
 * then waits at the target until the hub reports the shutter stopped, which ends the motion
 * wherever the fill is.
 */
@Composable
fun rememberShutterTravelSpan(motion: DeviceMotion): (() -> TrackSpan)? {
    val from = motion.fromPercentage ?: return null
    val to = motion.toPercentage ?: return null
    val progress = rememberTimedProgress(motion.startedAtMillis, motion.durationMillis)
    return { TrackSpan(0f, ((from + (to - from) * progress.value) / 100f).coerceIn(0f, 1f)) }
}

/** [span] of this draw area, flipped so the start edge is on the right in an RTL layout. */
fun DrawScope.trackSpanRect(span: TrackSpan): Rect {
    val startX = size.width * span.start
    val endX = size.width * span.end
    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - endX else startX
    return Rect(Offset(left, 0f), Size(endX - startX, size.height))
}

/** "Opening…"/"Closing…"/"Moving…": what a device on the move is doing. */
fun MotionDirection.travelLabel(): String =
    when (this) {
        MotionDirection.OPENING -> "Opening…"
        MotionDirection.CLOSING -> "Closing…"
        MotionDirection.UNKNOWN -> "Moving…"
    }

/**
 * Stands in for a shutter's [PercentageSlider] while it travels, at the same size: a bar showing
 * where it's estimated to be (see [rememberShutterTravelSpan]), with that percentage beside it when
 * the travel time came from the device ([DeviceMotion.tracksPosition]). Draws nothing for a
 * [motion] with no positions.
 */
@Composable
fun ShutterTravelBar(
    motion: DeviceMotion,
    modifier: Modifier = Modifier,
) {
    val span = rememberShutterTravelSpan(motion) ?: return
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val fillColor = MaterialTheme.colorScheme.primary
    // As tall as the slider it stands in for, so swapping one for the other doesn't shift the screen.
    Row(modifier = modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .width(140.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(trackColor)
                    .drawBehind {
                        val rect = trackSpanRect(span())
                        drawRect(color = fillColor, topLeft = rect.topLeft, size = rect.size)
                    },
        )
        Text(
            text = if (motion.tracksPosition) "${(span().end * 100).roundToInt()}%" else "",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(40.dp),
        )
    }
}
