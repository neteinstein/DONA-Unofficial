package com.neteinstein.donaclone.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** What tapping a busy tile does right now: [STOP] holds the device where it is, [REVERSE] sends
 * it back the other way. */
enum class InterruptAction { STOP, REVERSE }

/** The tap's accessibility label for [action]. */
fun InterruptAction.label(): String =
    when (this) {
        InterruptAction.STOP -> "Stop"
        InterruptAction.REVERSE -> "Reverse"
    }

/**
 * 0..1 progress through a timed activity that began at [startedAtMillis] and should take
 * [durationMillis]. [startedAtMillis] is wall-clock time, the same `System.currentTimeMillis()` a
 * ViewModel's `DefaultClock` stamps.
 *
 * Advances smoothly on its own, so the caller doesn't need to emit new state every frame. It
 * picks up mid-way if the composable enters composition late (scrolled back into view), and
 * holds at 1 once the time is up. It reads the clock on every frame rather than running an
 * animation, so it keeps real time even with system animations turned off or slowed down, which
 * would otherwise make an animation jump straight to its end.
 */
@Composable
fun rememberTimedProgress(
    startedAtMillis: Long,
    durationMillis: Long,
): State<Float> {
    val progress = remember(startedAtMillis, durationMillis) { mutableFloatStateOf(timedFraction(startedAtMillis, durationMillis)) }
    LaunchedEffect(progress) {
        while (progress.floatValue < 1f) {
            withFrameMillis { progress.floatValue = timedFraction(startedAtMillis, durationMillis) }
        }
    }
    return progress
}

/**
 * Where a repeating cycle of [periodMillis] is at, 0..1, counted from [startedAtMillis]: the phase
 * of a "busy, no idea how long" loop. Read from the clock each frame like [rememberTimedProgress],
 * so it keeps moving with system animations off.
 */
@Composable
fun rememberLoopPhase(
    startedAtMillis: Long,
    periodMillis: Long,
): State<Float> {
    val phase = remember(startedAtMillis, periodMillis) { mutableFloatStateOf(loopFraction(startedAtMillis, periodMillis)) }
    LaunchedEffect(phase) {
        while (true) {
            withFrameMillis { phase.floatValue = loopFraction(startedAtMillis, periodMillis) }
        }
    }
    return phase
}

private fun loopFraction(
    startedAtMillis: Long,
    periodMillis: Long,
): Float = Math.floorMod(System.currentTimeMillis() - startedAtMillis, periodMillis).toFloat() / periodMillis

private fun timedFraction(
    startedAtMillis: Long,
    durationMillis: Long,
): Float =
    if (durationMillis <= 0) {
        1f
    } else {
        ((System.currentTimeMillis() - startedAtMillis).toFloat() / durationMillis).coerceIn(0f, 1f)
    }

/**
 * The "busy, tap to interrupt" affordance shared by device tiles (a blind travelling, a garage
 * door moving) and scene cards (a scenario running): a progress ring around the glyph for what a
 * tap does right now.
 *
 * The ring fills over [durationMillis] when the caller has a real estimate. It spins
 * indeterminately when there is none (null), and also once an estimate runs out while the
 * activity is still going, since the hub (not the estimate) decides when it's done.
 */
@Composable
fun InterruptibleProgress(
    startedAtMillis: Long,
    durationMillis: Long?,
    action: InterruptAction,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(32.dp)) {
        val progress = if (durationMillis != null && durationMillis > 0) rememberTimedProgress(startedAtMillis, durationMillis) else null
        val estimateRunning by remember(progress) { derivedStateOf { progress != null && progress.value < 1f } }
        if (progress != null && estimateRunning) {
            CircularProgressIndicator(
                progress = { progress.value },
                color = color,
                trackColor = color.copy(alpha = TRACK_ALPHA),
                strokeWidth = 3.dp,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CircularProgressIndicator(color = color, strokeWidth = 3.dp, modifier = Modifier.fillMaxSize())
        }
        Icon(
            imageVector =
                when (action) {
                    InterruptAction.STOP -> Icons.Filled.Stop
                    InterruptAction.REVERSE -> Icons.Filled.SwapVert
                },
            // Decorative: the tile/card carrying this sets the tap's own accessibility label.
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
    }
}

private const val TRACK_ALPHA = 0.2f
