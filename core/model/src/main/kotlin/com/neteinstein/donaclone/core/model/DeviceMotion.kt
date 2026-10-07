package com.neteinstein.donaclone.core.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Which way a [DeviceMotion] is travelling, as far as this app can tell. */
enum class MotionDirection { OPENING, CLOSING, UNKNOWN }

/**
 * A device physically on the move because this app just sent it a command: a blind travelling,
 * a garage door opening. The hub never reports "moving" itself (a shutter's position is only
 * pushed once it gets somewhere, a garage door's contact only says open or closed), so this is
 * the app's own estimate, stamped when the command goes out and timed from the best travel-time
 * information available.
 *
 * [fromPercentage]/[toPercentage] are set for a native [Device.Shutter] only, whose position the
 * hub tracks; anything else just has a direction and a time window.
 */
data class DeviceMotion(
    val direction: MotionDirection,
    val startedAtMillis: Long,
    val durationMillis: Long,
    /** False when [durationMillis] is [FALLBACK_TRAVEL_MILLIS] rather than derived from the
     * device itself. The UI then shows open-ended progress instead of a countdown it can't back. */
    val durationKnown: Boolean,
    /** True when tapping mid-motion sends the device back the other way (a door with separate
     * open and close relays has no stop relay, so reversing is the only interruption it offers);
     * false when the tap stops it where it is. */
    val tapReverses: Boolean = false,
    val fromPercentage: Int? = null,
    val toPercentage: Int? = null,
) {
    val endsAtMillis: Long get() = startedAtMillis + durationMillis

    fun isActiveAt(nowMillis: Long): Boolean = nowMillis < endsAtMillis

    /** Linear estimate of where a travelling shutter is at [nowMillis]; null for a motion that
     * has no position (see [fromPercentage]). */
    fun estimatedPercentageAt(nowMillis: Long): Int? {
        val from = fromPercentage ?: return null
        val to = toPercentage ?: return null
        if (durationMillis <= 0) return to
        val fraction = ((nowMillis - startedAtMillis).toDouble() / durationMillis).coerceIn(0.0, 1.0)
        return (from + (to - from) * fraction).roundToInt()
    }
}

/** Travel window for something that carries no travel time of its own: a garage door (its relay
 * only has a pulse length) or a shutter whose hub entry lacks `processDuration`. Residential
 * garage doors and blinds typically take 10-25 s end to end. */
const val FALLBACK_TRAVEL_MILLIS = 20_000L

/**
 * Tracks [shutter] travelling from where it is now to [toPercentage], starting at [nowMillis].
 * It takes the distance's share of the shutter's full-travel `processDuration`, since 0 -> 100%
 * is what that field times.
 */
fun shutterMotion(
    shutter: Device.Shutter,
    toPercentage: Int,
    nowMillis: Long,
): DeviceMotion {
    val fullTravelMillis = shutter.processDurationSeconds?.takeIf { it > 0 }?.let { it * MILLIS_PER_SECOND }
    val from = shutter.percentage
    return DeviceMotion(
        direction =
            when {
                toPercentage > from -> MotionDirection.OPENING
                toPercentage < from -> MotionDirection.CLOSING
                else -> MotionDirection.UNKNOWN
            },
        startedAtMillis = nowMillis,
        durationMillis = (fullTravelMillis ?: FALLBACK_TRAVEL_MILLIS) * abs(toPercentage - from) / 100,
        durationKnown = fullTravelMillis != null,
        fromPercentage = from,
        toPercentage = toPercentage,
    )
}

private const val MILLIS_PER_SECOND = 1000L
