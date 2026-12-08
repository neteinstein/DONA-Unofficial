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
     * device itself (a travel time measured on an earlier move, or the hub's `processDuration`).
     * The UI then shows open-ended progress instead of a countdown it can't back. */
    val durationKnown: Boolean,
    /** True when tapping mid-motion sends the device back the other way (a door with separate
     * open and close relays has no stop relay, so reversing is the only interruption it offers);
     * false when the tap stops it where it is. */
    val tapReverses: Boolean = false,
    val fromPercentage: Int? = null,
    val toPercentage: Int? = null,
    /** True when there's no travel time to end this motion by (a native shutter without a usable
     * one), so it lasts until the hub reports where the shutter got to (see [isSettledBy]). It
     * still gives up after [UNREPORTED_TRAVEL_TIMEOUT_MILLIS], in case the report never comes. */
    val awaitsPositionReport: Boolean = false,
) {
    /** When the device should get there by the travel-time estimate. */
    val endsAtMillis: Long get() = startedAtMillis + durationMillis

    /** When this motion stops being shown: on arrival by the estimate, or for one that
     * [awaitsPositionReport], once waiting for the hub's report has gone on too long. */
    val expiresAtMillis: Long
        get() = if (awaitsPositionReport) startedAtMillis + maxOf(durationMillis, UNREPORTED_TRAVEL_TIMEOUT_MILLIS) else endsAtMillis

    fun isActiveAt(nowMillis: Long): Boolean = nowMillis < expiresAtMillis

    /** Whether the app can vouch for where along the way a travelling shutter is: it has a start
     * and an end position and a travel time that came from the device. Without one, the UI still
     * sweeps the shutter's fill by [FALLBACK_TRAVEL_MILLIS] but shows no percentage. */
    val tracksPosition: Boolean get() = durationKnown && fromPercentage != null && toPercentage != null

    /** Whether [reportedPercentage], a position the hub pushed for this shutter at [atMillis],
     * means this motion is over: it got where it was sent, or stopped somewhere else (a wall
     * switch, an obstacle). The hub pushes a shutter's position when it stops moving (protocol
     * notes §8), and that beats any travel-time estimate, which can be wrong. Two reports aren't
     * arrivals: the position it started from (the hub repeating what it knew before the motor
     * started), and the target sooner than any real blind could get there (the hub echoing the
     * command). A motion without positions (a garage door) is never settled this way. */
    fun isSettledBy(
        reportedPercentage: Int,
        atMillis: Long,
    ): Boolean {
        val from = fromPercentage ?: return false
        val to = toPercentage ?: return false
        if (reportedPercentage == from) return false
        return reportedPercentage != to || fullTravelMillisAt(atMillis, abs(to - from)) >= PLAUSIBLE_FULL_TRAVEL_MILLIS.first
    }

    /** How long a full 0-100% travel takes, judging by this motion having arrived at [atMillis]:
     * the time it took, scaled up from the distance it covered. Null when that can't be trusted:
     * a motion without positions, a hop too short to time (motor start-up and the push's own
     * delay swamp it), or a result no real blind could produce. */
    fun measuredFullTravelMillisAt(atMillis: Long): Long? {
        val from = fromPercentage ?: return null
        val to = toPercentage ?: return null
        val distance = abs(to - from)
        if (distance < MIN_MEASURED_DISTANCE) return null
        return fullTravelMillisAt(atMillis, distance).takeIf { it in PLAUSIBLE_FULL_TRAVEL_MILLIS }
    }

    /** The time from the start to [atMillis], scaled from [distance] percentage points up to a
     * full 0-100% travel. */
    private fun fullTravelMillisAt(
        atMillis: Long,
        distance: Int,
    ): Long = if (distance == 0) 0 else (atMillis - startedAtMillis) * FULL_TRAVEL / distance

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

/** How long a shutter with no known travel time is shown moving while the hub hasn't yet reported
 * where it got to. Well past a full travel of any residential blind, so it only cuts in when the
 * report never comes, and then the tile settles on the position it was sent to. */
const val UNREPORTED_TRAVEL_TIMEOUT_MILLIS = 120_000L

/** The full 0-100% travel times a real blind or shutter could have. Anything outside isn't
 * believed: neither a `processDuration` read in seconds (its unit is unconfirmed, protocol notes
 * §4) nor a measurement thrown off by, say, the hub pushing the target the moment it's sent. */
val PLAUSIBLE_FULL_TRAVEL_MILLIS = 2_000L..UNREPORTED_TRAVEL_TIMEOUT_MILLIS

/** The shortest move, in percentage points, worth timing to learn a shutter's speed from. */
private const val MIN_MEASURED_DISTANCE = 20

/**
 * Tracks [shutter] travelling from where it is now to [toPercentage], starting at [nowMillis].
 * It takes the distance's share of the shutter's full 0 -> 100% travel time: [learnedFullTravelMillis]
 * (how long it really took last time, see [DeviceMotion.measuredFullTravelMillisAt]) when there is
 * one, else the hub's `processDuration` read as seconds, if that's plausible. Without either, how
 * long it takes is unknown: the motion then lasts until the hub reports the shutter's position
 * ([DeviceMotion.awaitsPositionReport]), timed meanwhile by [FALLBACK_TRAVEL_MILLIS]. Any motion
 * ends early once the hub reports the shutter stopped ([DeviceMotion.isSettledBy]).
 */
fun shutterMotion(
    shutter: Device.Shutter,
    toPercentage: Int,
    nowMillis: Long,
    learnedFullTravelMillis: Long? = null,
): DeviceMotion {
    val fullTravelMillis =
        learnedFullTravelMillis?.takeIf { it in PLAUSIBLE_FULL_TRAVEL_MILLIS }
            ?: shutter.processDurationSeconds
                ?.let { it * MILLIS_PER_SECOND }
                ?.takeIf { it in PLAUSIBLE_FULL_TRAVEL_MILLIS }
    val from = shutter.percentage
    return DeviceMotion(
        direction =
            when {
                toPercentage > from -> MotionDirection.OPENING
                toPercentage < from -> MotionDirection.CLOSING
                else -> MotionDirection.UNKNOWN
            },
        startedAtMillis = nowMillis,
        durationMillis = (fullTravelMillis ?: FALLBACK_TRAVEL_MILLIS) * abs(toPercentage - from) / FULL_TRAVEL,
        durationKnown = fullTravelMillis != null,
        fromPercentage = from,
        toPercentage = toPercentage,
        awaitsPositionReport = fullTravelMillis == null,
    )
}

private const val MILLIS_PER_SECOND = 1000L

/** Percentage points in a full 0 -> 100% travel. */
private const val FULL_TRAVEL = 100
