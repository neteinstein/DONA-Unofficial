package com.neteinstein.donaclone.core.domain.sun

import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.SunPeriod
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Sunrise and sunset times from the standard sunrise equation (the NOAA approximation: solar
 * mean anomaly, equation of center, ecliptic longitude, then the hour angle at which the sun's
 * upper limb touches the horizon, allowing for atmospheric refraction). Accurate to about a
 * minute away from the poles, which is far better than a phone alarm needs.
 *
 * Pure arithmetic on epoch millis, so it needs no network and no time zone: the result is an
 * instant, whatever zone the phone is in.
 */
object SunCalculator {
    /** How far ahead to look before giving up — far enough to get through a polar night. */
    private const val SEARCH_DAYS = 400

    /**
     * The first [event] at [location] that, once shifted by [offsetMinutes], falls strictly after
     * [afterMillis]. Null only if the sun never rises or sets there within [SEARCH_DAYS].
     */
    fun next(
        event: SunEvent,
        location: GeoPoint,
        offsetMinutes: Int,
        afterMillis: Long,
    ): Long? {
        val offsetMillis = offsetMinutes * 60_000L
        // Start a day early: with a large offset or a far-west longitude, the event belonging to
        // "yesterday" in UTC terms can still be ahead of us.
        val firstDay = floor(afterMillis / MILLIS_PER_DAY.toDouble()).toLong() - 1
        for (epochDay in firstDay..firstDay + SEARCH_DAYS) {
            val time = eventOn(epochDay, event, location) ?: continue
            val shifted = time + offsetMillis
            if (shifted > afterMillis) return shifted
        }
        return null
    }

    /** The last [event] at [location] that, once shifted by [offsetMinutes], falls at or before
     * [atMillis]. Null only if there was none within [SEARCH_DAYS]. */
    fun previous(
        event: SunEvent,
        location: GeoPoint,
        offsetMinutes: Int,
        atMillis: Long,
    ): Long? {
        val offsetMillis = offsetMinutes * 60_000L
        val lastDay = floor(atMillis / MILLIS_PER_DAY.toDouble()).toLong() + 1
        for (epochDay in lastDay downTo lastDay - SEARCH_DAYS) {
            val time = eventOn(epochDay, event, location) ?: continue
            val shifted = time + offsetMillis
            if (shifted <= atMillis) return shifted
        }
        return null
    }

    /**
     * Whether [atMillis] is within [period] at [location]: dark runs from sunset to sunrise,
     * daylight from sunrise to sunset, each narrowed at both ends by [offsetMinutes] (widened when
     * negative). Works by asking which of the period's two edges happened last, which also gets
     * the polar night and the midnight sun right: weeks since the last sunset is still dark.
     */
    fun isWithin(
        period: SunPeriod,
        location: GeoPoint,
        offsetMinutes: Int,
        atMillis: Long,
    ): Boolean {
        val (startEvent, endEvent) =
            when (period) {
                SunPeriod.DARK -> SunEvent.SUNSET to SunEvent.SUNRISE
                SunPeriod.DAYLIGHT -> SunEvent.SUNRISE to SunEvent.SUNSET
            }
        val lastStart = previous(startEvent, location, offsetMinutes, atMillis) ?: return false
        val lastEnd = previous(endEvent, location, -offsetMinutes, atMillis) ?: return true
        return lastStart > lastEnd
    }

    /** The [event] for the solar day closest to UTC day [epochDay], or null if the sun stays
     * up (or down) all that day. */
    internal fun eventOn(
        epochDay: Long,
        event: SunEvent,
        location: GeoPoint,
    ): Long? {
        val julianMidnight = epochDay + UNIX_EPOCH_JULIAN_DATE
        val n = ceil(julianMidnight - J2000 + 0.0008)
        val meanSolarTime = n - location.longitude / 360.0

        val meanAnomaly = (357.5291 + 0.98560028 * meanSolarTime).mod(360.0)
        val m = Math.toRadians(meanAnomaly)
        val center = 1.9148 * sin(m) + 0.0200 * sin(2 * m) + 0.0003 * sin(3 * m)
        val eclipticLongitude = Math.toRadians((meanAnomaly + center + 180.0 + 102.9372).mod(360.0))
        val transit = J2000 + meanSolarTime + 0.0053 * sin(m) - 0.0069 * sin(2 * eclipticLongitude)

        val sinDeclination = sin(eclipticLongitude) * sin(Math.toRadians(AXIAL_TILT_DEGREES))
        val cosDeclination = cos(asin(sinDeclination))
        val latitude = Math.toRadians(location.latitude)
        val cosHourAngle =
            (sin(Math.toRadians(HORIZON_DEGREES)) - sin(latitude) * sinDeclination) /
                (cos(latitude) * cosDeclination)
        if (cosHourAngle !in -1.0..1.0) return null
        val hourAngleDays = Math.toDegrees(acos(cosHourAngle)) / 360.0

        val julian =
            when (event) {
                SunEvent.SUNRISE -> transit - hourAngleDays
                SunEvent.SUNSET -> transit + hourAngleDays
            }
        return ((julian - UNIX_EPOCH_JULIAN_DATE) * MILLIS_PER_DAY).toLong()
    }

    private const val MILLIS_PER_DAY = 86_400_000L
    private const val UNIX_EPOCH_JULIAN_DATE = 2_440_587.5
    private const val J2000 = 2_451_545.0
    private const val AXIAL_TILT_DEGREES = 23.4397

    /** The sun's centre sits this far below the horizon at sunrise/sunset: its own radius plus
     * the atmosphere bending its light up over the edge. */
    private const val HORIZON_DEGREES = -0.833
}
